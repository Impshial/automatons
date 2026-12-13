package dev.automatons.compat.journeymap;

import dev.luminancy.Luminancy;
import dev.automatons.*;
import dev.automatons.client.RangeOverlay;
import dev.automatons.client.SettlementMapClient;
import java.nio.file.*;
import java.util.*;
import journeymap.api.v2.client.*;
import journeymap.api.v2.client.display.*;
import journeymap.api.v2.client.event.MappingEvent;
import journeymap.api.v2.client.model.*;
import journeymap.api.v2.common.*;
import journeymap.api.v2.common.event.*;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.loading.FMLPaths;

/** Only JourneyMap discovers/loads this class. Nothing on the server links the optional API. */
@JourneyMapPlugin(apiVersion = "2.0.0")
public final class AutomatonsJourneyMap implements IClientPlugin {
  private static AutomatonsJourneyMap reviewInstance;
  private journeymap.api.v2.client.fullscreen.IThemeButton reviewButton;
  private PolygonOverlay reviewPerimeter;
  private record Entry(Overlay overlay, CompoundTag data) {}
  private final Map<String, Entry> entries = new HashMap<>();
  // JourneyMap may update its entity radar from its own mapping thread.
  private final Map<UUID, MarkerOverlay> workers = new java.util.concurrent.ConcurrentHashMap<>();
  private final Map<UUID, CompoundTag> workerData = new HashMap<>();
  private IClientAPI api;
  private boolean mapping, warned;
  private volatile boolean labels = true;
  private Object connection;
  private String dimension = "";
  private int ticks;
  private long nextRequest, findUntil;
  private UUID found;
  private MarkerOverlay findMarker;
  private BlockPos perimeterCenter;
  private PolygonOverlay perimeter;
  private static final ResourceLocation HEAD = Automatons.id("textures/item/automaton_head.png");
  private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("automatons.journeymap");

  @Override public String getModId() { return Automatons.ID; }

  @Override public void initialize(IClientAPI api) {
    this.api = api;
    if (Boolean.getBoolean("automatons.journeyMapReview")) reviewInstance = this;
    labels = readLabels();
    SettlementMapClient.snapshot = this::receive;
    SettlementMapClient.find = this::find;
    MinecraftForge.EVENT_BUS.addListener(this::tick);
    ClientEventRegistry.MAPPING_EVENT.subscribe(Automatons.ID, event -> {
      Minecraft.getInstance().execute(() -> {
        clear();
        mapping = event.getStage() == MappingEvent.Stage.MAPPING_STARTED;
        nextRequest = 0;
      });
    });
    FullscreenEventRegistry.ADDON_BUTTON_DISPLAY_EVENT.subscribe(Automatons.ID, event -> {
      var button = event.getThemeButtonDisplay().addThemeToggleButton(
          "Automaton On", "Automaton Off", HEAD, labels, b -> {
            // Do not depend on whether a particular JM theme toggles before or after its callback.
            labels = !labels;
            b.setToggled(labels);
            saveLabels();
            refreshLabels();
          });
      if (Boolean.getBoolean("automatons.journeyMapReview")) reviewButton = button;
      button.setTooltip("Automaton On/Off", "Show or hide Automaton and building labels.",
          "Icons and hover details remain visible.", "Purple: plots • green: ranges • red: protection/problems");
    });
    ClientEventRegistry.ENTITY_RADAR_UPDATE_EVENT.subscribe(Automatons.ID, event -> {
      var wrapped = event.getWrappedEntity();
      if (!(wrapped.getEntityRef().get() instanceof Lumberton worker)) return;
      // Replace our workers' native radar entries, avoiding duplicate names/icons. Leave other
      // players' ordinary JourneyMap radar alone; the server never shares their settlement data.
      MarkerOverlay replacement = workers.get(worker.getUUID());
      if (replacement != null && api.exists(replacement)) event.cancel();
      else if (!labels) wrapped.setCustomName("");
    });
    LOG.info("Optional JourneyMap integration initialized (API 2.0.0)");
  }

  private Path preferenceFile() { return FMLPaths.CONFIGDIR.get().resolve("automatons-journeymap.properties"); }
  private boolean readLabels() {
    var p = new Properties();
    if (!Files.isRegularFile(preferenceFile())) return true;
    try (var in = Files.newBufferedReader(preferenceFile())) {
      p.load(in); return Boolean.parseBoolean(p.getProperty("labels", "true"));
    } catch (java.io.IOException e) { LOG.warn("Cannot read JourneyMap label preference", e); return true; }
  }
  private void saveLabels() {
    var p = new Properties();
    if (Files.isRegularFile(preferenceFile())) try (var in = Files.newBufferedReader(preferenceFile())) {p.load(in);}
    catch (java.io.IOException e) {LOG.warn("Cannot read JourneyMap preferences", e);}
    p.setProperty("labels", Boolean.toString(labels));
    try (var out = Files.newBufferedWriter(preferenceFile())) { p.store(out, "Automatons JourneyMap label visibility"); }
    catch (java.io.IOException e) { LOG.warn("Cannot save JourneyMap label preference", e); }
  }

  private void tick(TickEvent.ClientTickEvent event) {
    if (event.phase != TickEvent.Phase.END) return;
    var mc = Minecraft.getInstance();
    String current = mc.level == null ? "" : mc.level.dimension().location().toString();
    if (connection != mc.getConnection() || !dimension.equals(current)) {
      clear(); connection = mc.getConnection(); dimension = current; nextRequest = 0;
    }
    if (!mapping || mc.level == null || mc.player == null || mc.getConnection() == null) return;
    updatePerimeter(RangeOverlay.visiblePerimeterCenter());
    if (++ticks % 10 != 0) return;
    long now = Util.getMillis();
    if (now >= nextRequest && Network.CHANNEL.isRemotePresent(mc.getConnection().getConnection())) {
      // Different clients drift apart instead of synchronizing all settlement projections.
      nextRequest = now + SettlementMap.UPDATE_TICKS * 50L
          + Math.floorMod(mc.player.getUUID().hashCode(), 10) * 50L;
      Network.CHANNEL.sendToServer(new SettlementMap.Query());
    }
    if (found != null && now >= findUntil) {
      found = null;
      if (findMarker != null) api.remove(findMarker);
      findMarker = null;
    }
    // Only touch known client entities, twice per second. No world or inventory scans.
    for (var entry : workers.entrySet()) {
      var data = workerData.get(entry.getKey());
      var entity = mc.level.getEntity(data.getInt("EntityId"));
      if (data.getBoolean("Live") && entity instanceof Lumberton live && live.isAlive()
          && entry.getKey().equals(live.getUUID())) {
        entry.getValue().setPoint(live.blockPosition());
        entry.getValue().flagForRerender();
      }
      if (entry.getKey().equals(found) && findMarker != null) {
        findMarker.setPoint(entry.getValue().getPoint()); findMarker.flagForRerender();
      }
    }
  }

  private void receive(CompoundTag snapshot) {
    var mc = Minecraft.getInstance();
    if (!mapping || mc.level == null || !snapshot.getString("Dimension").equals(dimension)) return;
    Set<String> keep = new HashSet<>();
    workers.clear(); workerData.clear();
    for (Tag tag : snapshot.getList("Markers", 10)) {
      var data = (CompoundTag) tag;
      String id = data.getString("Id"); keep.add(id);
      Entry old = entries.get(id);
      MarkerOverlay overlay;
      if (old != null && old.data.equals(data)) overlay = (MarkerOverlay) old.overlay;
      else {
        if (old != null) api.remove(old.overlay);
        overlay = marker(data);
        entries.put(id, new Entry(overlay, data.copy())); show(overlay);
      }
      if (data.hasUUID("Worker")) {
        workers.put(data.getUUID("Worker"), overlay); workerData.put(data.getUUID("Worker"), data);
      }
    }
    for (Tag tag : snapshot.getList("Areas", 10)) {
      var data = (CompoundTag) tag;
      String id = data.getString("Id"); keep.add(id);
      Entry old = entries.get(id);
      if (old != null && old.data.equals(data)) continue;
      if (old != null) api.remove(old.overlay);
      Overlay overlay = area(data);
      entries.put(id, new Entry(overlay, data.copy())); show(overlay);
    }
    entries.entrySet().removeIf(e -> {
      if (keep.contains(e.getKey())) return false;
      api.remove(e.getValue().overlay); return true;
    });
    if (snapshot.getBoolean("Limited") && !warned) {
      warned = true;
      mc.player.displayClientMessage(net.minecraft.network.chat.Component.literal(
          "Automatons map display limit reached (512 markers / 512 areas)."), false);
    }
  }

  private MapImage icon(ResourceLocation texture, int color, float opacity, int size) {
    return new MapImage(texture, 0, 0, 16, 16, color, opacity)
        .setDisplayWidth(size).setDisplayHeight(size).centerAnchors();
  }
  private MarkerOverlay marker(CompoundTag n) {
    boolean worker = n.hasUUID("Worker");
    ResourceLocation texture = worker ? HEAD : n.getBoolean("Construction")
        ? Automatons.id("textures/item/hammer.png") : "home".equals(n.getString("Kind"))
        ? Automatons.id("textures/item/automaton_core.png") : new ResourceLocation("minecraft", "textures/item/oak_door.png");
    var marker = new MarkerOverlay(Automatons.ID, BlockPos.of(n.getLong("Position")),
        icon(texture, n.getBoolean("Problem") ? 0xFF7777 : 0xFFFFFF, n.getBoolean("Live") ? 1 : .65f, worker ? 18 : 20));
    marker.setDimension(Minecraft.getInstance().level.dimension()).setDisplayOrder(worker ? 30 : 20);
    marker.setTitle(details(n));
    marker.setLabel(labels ? label(n) : "");
    marker.setTextProperties(new TextProperties().setColor(n.getBoolean("Problem") ? 0xFF7777 : 0xFFFFFF)
        .setBackgroundColor(0x18121F).setBackgroundOpacity(.65f).setFontShadow(true));
    return marker;
  }
  private String label(CompoundTag n) {
    return (n.getBoolean("Problem") ? "! " : "") + n.getString("Name")
        + (n.getBoolean("Live") ? "" : " [last known]");
  }
  private String details(CompoundTag n) {
    String title = n.getString("Name") + " — " + n.getString("Profession");
    if (!n.getBoolean("Live")) title += "\nUnloaded — last-known position and status";
    if (n.hasUUID("Worker")) title += String.format(Locale.ROOT, "\nHealth: %.1f / %.1f · Charge: %.1f / %.0f",
        n.getFloat("Health"), n.getFloat("MaxHealth"), n.getFloat("Charge"), n.getFloat("MaxCharge"));
    title += "\n" + n.getString("Status");
    if (!n.getString("Issue").isBlank()) title += "\n! " + n.getString("Issue");
    return title + "\n" + BlockPos.of(n.getLong("Position")).toShortString();
  }
  private PolygonOverlay area(CompoundTag n) {
    BlockPos min = BlockPos.of(n.getLong("Position")), max = BlockPos.of(n.getLong("Max"));
    int color = switch (n.getString("Kind")) {
      case "range" -> 0x61C78D; case "protected" -> 0xF06464;
      case "quarry" -> 0xF2AB50; default -> 0xB787E8;
    };
    var shape = new ShapeProperties().setStrokeColor(color).setStrokeWidth(1.5f).setStrokeOpacity(.7f)
        .setFillColor(color).setFillOpacity(.025f);
    var polygon = new MapPolygon(min, new BlockPos(max.getX(), min.getY(), min.getZ()),
        new BlockPos(max.getX(), min.getY(), max.getZ()), new BlockPos(min.getX(), min.getY(), max.getZ()));
    var overlay = new PolygonOverlay(Automatons.ID, Minecraft.getInstance().level.dimension(), shape, polygon);
    overlay.setTitle(n.getString("Name")).setDisplayOrder(0)
        .setActiveUIs(Context.UI.Fullscreen).setOverlayGroupName("Automatons work areas");
    return overlay;
  }

  private void updatePerimeter(BlockPos center) {
    if (Objects.equals(center, perimeterCenter)) return;
    if (perimeter != null) api.remove(perimeter);
    perimeter = null;
    perimeterCenter = center;
    if (center == null) return;
    var chunk = new net.minecraft.world.level.ChunkPos(center);
    int radius = PedestalNetworks.RADIUS;
    var min = new BlockPos(chunk.getMinBlockX() - radius, center.getY(), chunk.getMinBlockZ() - radius);
    var max = new BlockPos(chunk.getMaxBlockX() + 1 + radius, center.getY(), chunk.getMaxBlockZ() + 1 + radius);
    var shape = new ShapeProperties().setStrokeColor(0xFFFF00).setStrokeOpacity(1)
        .setStrokeWidth(2).setFillOpacity(0);
    var outline = journeymap.api.v2.client.util.PolygonHelper.createBlockRect(min, max);
    perimeter = new PolygonOverlay(Automatons.ID, Minecraft.getInstance().level.dimension(), shape, outline);
    perimeter.setTitle("Pedestal perimeter").setDisplayOrder(1)
        .setActiveUIs(Context.UI.Fullscreen, Context.UI.Minimap);
    show(perimeter);
  }

  private void find(CompoundTag data) {
    if (!mapping || !dimension.equals(data.getString("Dimension"))) return;
    if (findMarker != null) api.remove(findMarker);
    found = data.getUUID("Worker"); findUntil = Util.getMillis() + 30_000;
    findMarker = new MarkerOverlay(Automatons.ID, BlockPos.of(data.getLong("Position")),
        icon(Luminancy.id("textures/item/lumina_core.png"), 0xFFFFFF, 1, 30));
    findMarker.setDimension(Minecraft.getInstance().level.dimension()).setDisplayOrder(40)
        .setLabel("Find Worker: " + data.getString("Name")).setTitle("Temporary 30-second highlight");
    show(findMarker);
  }
  private void refreshLabels() {
    for (Entry entry : entries.values()) if (entry.overlay instanceof MarkerOverlay) {
      entry.overlay.setLabel(labels ? label(entry.data) : ""); entry.overlay.flagForRerender();
    }
  }
  private void show(Overlay overlay) {
    try { api.show(overlay); }
    catch (Exception e) { if (!warned) { warned = true; LOG.warn("JourneyMap rejected an Automatons overlay", e); } }
  }
  private void clear() {
    api.removeAll(Automatons.ID); entries.clear(); workers.clear(); workerData.clear();
    found = null; findMarker = null; warned = false;
    perimeter = null; perimeterCenter = null;
  }

  /** Explicit packaged-client review only; ordinary sessions never call this hook. */
  public static void review(int stage) {
    if (!Boolean.getBoolean("automatons.journeyMapReview")) return;
    var p = Objects.requireNonNull(reviewInstance, "JourneyMap plugin did not initialize");
    if (p.reviewButton == null || p.entries.isEmpty() || p.workers.isEmpty())
      throw new IllegalStateException("Missing toolbar, snapshot or worker markers");
    if (stage == 0 || stage == 2) {
      var corners = List.of(new BlockPos(-160,64,144), new BlockPos(112,64,144),
          new BlockPos(112,64,-128), new BlockPos(-160,64,-128));
      if (p.perimeter == null || !p.api.exists(p.perimeter)
          || !p.perimeter.getOuterArea().getPoints().equals(corners)
          || !p.perimeter.getActiveUIs().containsAll(List.of(Context.UI.Minimap, Context.UI.Fullscreen))
          || p.perimeter.getShapeProperties().getFillOpacity() != 0)
        throw new IllegalStateException("Pedestal map perimeter missing or misaligned");
      p.reviewPerimeter = p.perimeter;
    }
    if (stage == 0) {
      if (!p.entries.values().stream().allMatch(e -> p.api.exists(e.overlay)))
        throw new IllegalStateException("JourneyMap did not accept overlays");
      if (!p.labels) p.reviewButton.getButton().onPress();
      System.out.println("JOURNEYMAP_REVIEW overlays=" + p.entries.size() + " workers=" + p.workers.size());
    } else if (stage == 1) {
      if (p.perimeter != null || p.api.exists(p.reviewPerimeter))
        throw new IllegalStateException("Hide Perimeter left the map outline visible");
      p.reviewButton.getButton().onPress();
      if (p.labels || p.readLabels() || p.reviewButton.getToggled())
        throw new IllegalStateException("Off toggle or persisted preference failed");
      if (p.entries.values().stream().anyMatch(e -> e.overlay instanceof MarkerOverlay && !e.overlay.getLabel().isEmpty()))
        throw new IllegalStateException("Labels did not hide");
    } else if (stage == 2) {
      p.reviewButton.getButton().onPress();
      if (!p.labels || !p.readLabels() || !p.reviewButton.getToggled())
        throw new IllegalStateException("On toggle or persisted preference failed");
      if (p.entries.values().stream().anyMatch(e -> e.overlay instanceof MarkerOverlay && e.overlay.getLabel().isEmpty()))
        throw new IllegalStateException("Labels did not return");
    } else if (stage == 3) {
      if (p.findMarker == null || !p.api.exists(p.findMarker))
        throw new IllegalStateException("Find Worker marker missing");
      p.findUntil = 0;
    } else if (stage == 4) {
      if (p.findMarker != null) throw new IllegalStateException("Find Worker marker did not expire");
      var previous = List.copyOf(p.entries.values()); p.clear();
      if (p.api.exists(p.reviewPerimeter) || previous.stream().anyMatch(e -> p.api.exists(e.overlay)))
        throw new IllegalStateException("Session cleanup left map overlays");
    }
  }
}
