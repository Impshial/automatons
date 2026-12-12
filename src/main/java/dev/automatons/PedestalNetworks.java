package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** All placement and relocation transactions execute on the logical server. */
@Mod.EventBusSubscriber(modid = Automatons.ID)
public final class PedestalNetworks {
  public static final int CHUNK_RADIUS = 8;
  public static final int RADIUS = CHUNK_RADIUS * 16;
  private static final Map<ServerPlayer, GlobalPos> previewCenters = new WeakHashMap<>();

  @SubscribeEvent
  public static void placementPerimeter(TickEvent.PlayerTickEvent e) {
    if (e.phase != TickEvent.Phase.END || !(e.player instanceof ServerPlayer player)) return;
    var session = TotemPlacement.session(player);
    if (!player.getMainHandItem().is(Automatons.TOTEM.get().asItem())
        && !(session != null && session.hotbarSlot == player.getInventory().selected
            && player.getMainHandItem().isEmpty())) {
      if (previewCenters.remove(player) != null) Network.placementPerimeter(player, null);
      return;
    }
    if (player.tickCount % 10 != 0) return;
    var level = player.serverLevel();
    var at = player.blockPosition();
    var center = WorldData.get(level).homes.values().stream()
        .filter(home -> home.exists() && player.getUUID().equals(home.owner()))
        .map(WorldData.Home::pos)
        .filter(pos -> withinChunks(pos, at, CHUNK_RADIUS + 2))
        .min(Comparator.comparing((BlockPos pos) -> !contains(pos, at))
            .thenComparingLong(pos -> horizontal(pos, at)))
        .map(pos -> GlobalPos.of(level.dimension(), pos)).orElse(null);
    if (Objects.equals(center, previewCenters.get(player))) return;
    if (center == null) previewCenters.remove(player);
    else previewCenters.put(player, center);
    Network.placementPerimeter(player, center == null ? null : center.pos());
  }

  private static boolean withinChunks(BlockPos a, BlockPos b, int radius) {
    return Math.abs((a.getX() >> 4) - (b.getX() >> 4)) <= radius
        && Math.abs((a.getZ() >> 4) - (b.getZ() >> 4)) <= radius;
  }

  public static boolean overlaps(BlockPos a, BlockPos b) {
    return withinChunks(a, b, 2 * CHUNK_RADIUS);
  }

  public static long horizontal(BlockPos a, BlockPos b) {
    long x = (long) a.getX() - b.getX(), z = (long) a.getZ() - b.getZ();
    return x * x + z * z;
  }

  public static boolean contains(BlockPos home, BlockPos site) {
    return withinChunks(home, site, CHUNK_RADIUS);
  }

  public static List<UUID> eligible(ServerLevel level, UUID owner, BlockPos pos) {
    return WorldData.get(level).homes.entrySet().stream()
        .filter(
            e ->
                e.getValue().exists()
                    && owner.equals(e.getValue().owner())
                    && contains(e.getValue().pos(), pos))
        .map(Map.Entry::getKey)
        .sorted()
        .toList();
  }

  public static String totemIssue(ServerLevel level, UUID owner, BlockPos pos, UUID home) {
    boolean any =
        WorldData.get(level).homes.values().stream()
            .anyMatch(h -> h.exists() && owner.equals(h.owner()));
    if (!any) return "Place an Automaton Pedestal first so you can assign Totems to it.";
    var ids = eligible(level, owner, pos);
    if (WorldData.get(level).homes.values().stream().filter(h -> h.exists() && contains(h.pos(), pos)).limit(2).count() > 1)
      return "This chunk belongs to overlapping Pedestal networks. Choose a location outside the shared chunks.";
    if (ids.isEmpty() || home != null && !ids.contains(home))
      return "Totem must be inside its Automaton Pedestal’s 17 × 17 chunk territory.";
    if (home == null && ids.size() > 1) return "Choose an Automaton Pedestal for this Totem.";
    return "";
  }

  public static String placementIssue(ServerLevel level, UUID actor, BlockPos pos, ItemStack item) {
    CompoundTag tag = item.getOrCreateTag();
    UUID id = tag.hasUUID("PedestalNetwork") ? tag.getUUID("PedestalNetwork") : null;
    CompoundTag move = id == null ? null : Ledger.get(level.getServer()).pedestalMoves.get(id);
    if (id != null
        && (move == null
            || !tag.hasUUID("MoveToken")
            || !tag.getUUID("MoveToken").equals(move.getUUID("MoveToken"))))
      return "This carried Pedestal is no longer valid.";
    if (move != null && !actor.equals(move.getCompound("Station").getUUID("Owner")))
      return "This Pedestal belongs to another player.";
    for (ServerLevel dimension : level.getServer().getAllLevels()) {
      WorldData data = WorldData.get(dimension);
      if (id != null && data.homes.containsKey(id) && data.homes.get(id).exists())
        return "This Pedestal network is already placed.";
      if (dimension == level)
        for (var e : data.homes.entrySet())
          if (e.getValue().exists()
              && !e.getKey().equals(id)
              && overlaps(pos, e.getValue().pos()))
            return "Cannot place Pedestal here. Its region would overlap another Pedestal’s"
                       + " region.";
      if (id != null) {
        for (var link : data.siteLinks.values())
          if (id.equals(link.home()) && (dimension != level || !contains(pos, link.pos())))
            return "Cannot move Pedestal: linked Totem at "
                + link.pos().toShortString()
                + " in "
                + dimension.dimension().location()
                + " would be outside its 17 × 17 chunk territory.";
        for (BuildingProject p : data.buildings.values())
          if (id.equals(p.home) && (dimension != level || !contains(pos, p.anchor)))
            return "Cannot move Pedestal: linked Totem at "
                + p.anchor.toShortString()
                + " would be outside its 17 × 17 chunk territory.";
      }
    }
    return "";
  }

  public static ItemStack pack(Station station) {
    ServerLevel level = (ServerLevel) station.getLevel();
    var ledger = Ledger.get(level.getServer());
    CompoundTag move = new CompoundTag();
    UUID token = UUID.randomUUID();
    move.putUUID("MoveToken", token);
    move.put("Station", station.saveWithoutMetadata());
    move.putString("Dimension", level.dimension().location().toString());
    ledger.pedestalMoves.put(station.identity, move);
    ledger.setDirty();
    station.relocating = true;
    LoaderTickets.remove(level, station.identity);
    WorldData.get(level)
        .setHome(station.identity, station.owner, station.getBlockPos(), station.recalled, false);
    ItemStack item = new ItemStack(Automatons.PEDESTAL.get());
    item.getOrCreateTag().putUUID("PedestalNetwork", station.identity);
    item.getOrCreateTag().putUUID("MoveToken", token);
    if (!station.customName.isEmpty()) item.setHoverName(Component.literal(station.customName));
    return item;
  }

  public static void placed(Station station, ServerPlayer player, ItemStack item) {
    ServerLevel level = player.serverLevel();
    var ledger = Ledger.get(level.getServer());
    var tag = item.getOrCreateTag();
    boolean moving = tag.hasUUID("PedestalNetwork");
    boolean newNetwork = !moving && !WorldData.get(level).homes.containsKey(station.identity);
    if (moving) {
      UUID id = tag.getUUID("PedestalNetwork");
      CompoundTag move = ledger.pedestalMoves.remove(id);
      if (move == null) throw new IllegalStateException("Validated Pedestal move disappeared");
      station.load(move.getCompound("Station").copy());
      ledger.setDirty();
      for (ServerLevel dimension : level.getServer().getAllLevels()) {
        if (dimension != level) {
          WorldData.get(dimension).homes.remove(id);
          WorldData.get(dimension).setDirty();
        }
        for (var entity : dimension.getAllEntities())
          if (entity instanceof Lumberton w && id.equals(w.homeId)) {
            w.home = station.getBlockPos();
            w.homeDimension = level.dimension().location().toString();
            WorkerIdentity.update(w, "Deployed");
          }
      }
      for (var record : ledger.workers.values())
        if (record.hasUUID("HomeId") && id.equals(record.getUUID("HomeId"))) {
          record.putLong("Home", station.getBlockPos().asLong());
          record.putString("HomeDimension", level.dimension().location().toString());
        }
    } else station.owner = player.getUUID();
    station.registerHome();
    station.changed();
    LoaderTickets.reconcile(station);
    if (newNetwork) {
      // Forge can still cancel the item placement after setPlacedBy returns.
      var server = level.getServer();
      server.tell(new net.minecraft.server.TickTask(server.getTickCount(), () -> {
        var home = WorldData.get(level).homes.get(station.identity);
        if (home != null && home.exists() && home.pos().equals(station.getBlockPos())
            && level.getBlockEntity(station.getBlockPos()) == station
            && server.getPlayerList().getPlayer(player.getUUID()) == player)
          Network.pedestalCreated(player);
      }));
    }
  }

  public static void track(Station station) {
    if (!(station.getLevel() instanceof ServerLevel level)
        || !station.isTotem()
        || station.logisticsHome == null
        || station.owner == null) return;
    WorldData data = WorldData.get(level);
    var link = new WorldData.SiteLink(station.logisticsHome, station.owner, station.getBlockPos());
    if (!link.equals(data.siteLinks.put(station.identity, link))) data.setDirty();
    var project = station.project();
    if (project != null && !station.logisticsHome.equals(project.home)) {
      project.home = station.logisticsHome;
      data.setDirty();
    }
  }

  @SubscribeEvent
  public static void protect(BlockEvent.BreakEvent e) {
    if (e.getState().is(Automatons.PEDESTAL.get()) && e.getLevel().hasChunkAt(e.getPos())
        && e.getLevel().getBlockEntity(e.getPos()) instanceof Station station
        && !station.isTotem()
        && !station.owns(e.getPlayer())) {
      e.setCanceled(true);
      e.getPlayer()
          .displayClientMessage(
              Component.literal("This Pedestal belongs to another player."), true);
    }
  }
}
