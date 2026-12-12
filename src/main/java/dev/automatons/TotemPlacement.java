package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.*;

/**
 * Server-owned preview transactions. No Station or construction reservation exists before commit.
 */
@Mod.EventBusSubscriber(modid = Automatons.ID)
public final class TotemPlacement {
  static final String ESCROW = "AutomatonsTotemPlacement";
  public static final int SELECT = 0, MOVE = 1, PRESS = 2, RELEASE = 3, CANCEL = 4, NETWORK = 5, BRIDGE_OPTIONS=6;
  public static final double AIM_RANGE = 32;
  public static final int CYCLE_HOUSE = 7;
  private static final Map<UUID, Session> sessions = new HashMap<>();

  public static final class Session {
    public final UUID token;
    public final String dimension;
    public UUID home;
    public List<UUID> networks = List.of();
    public BlockPos anchor;
    public Direction front;
    public BlockPos endpoint;
    public int bridgeWidth=3;
    public boolean bridgeWood=true;
    public HouseDesign houseDesign = HouseDesign.OAK_GABLE;
    public WorksitePurpose purpose = WorksitePurpose.UNCONFIGURED;
    public boolean frozen, armed;
    public int revision;
    public long sequence;
    public String reason = "";
    private boolean placementDenied;
    int hotbarSlot = -1;
    private BuildingProject plan;

    Session(UUID token, String dimension, BlockPos anchor, Direction front) {
      this.token = token;
      this.dimension = dimension;
      this.anchor = anchor.immutable();
      this.front = front;
    }

    BuildingProject plan(ServerPlayer player) {
      if (plan == null || plan.purpose != purpose) {
        plan = new BuildingProject();
        plan.owner = player.getUUID();
        plan.totem = token;
        plan.purpose = purpose;
        plan.houseDesign = houseDesign;
      }
      // Keep the parsed schematic while moving; preview validation never uses build progress.
      plan.anchor = anchor;
      plan.front = front;
      plan.home = home;
      if(purpose==WorksitePurpose.BRIDGE&&plan.bridge==null) {
        plan.bridge(BridgePlan.create(anchor,endpoint==null?anchor.relative(front,8):endpoint,bridgeWidth,bridgeWood));
        plan.front=plan.bridge.direction;
      }
      return plan;
    }
  }

  public record Action(
      UUID token,
      long sequence,
      int revision,
      int operation,
      int purpose,
      BlockPos anchor,
      Direction front,
      boolean reposition, int bridgeWidth, boolean bridgeWood) {
    public Action(UUID token,long sequence,int revision,int operation,int purpose,BlockPos anchor,Direction front,boolean reposition) {
      this(token,sequence,revision,operation,purpose,anchor,front,reposition,3,true);
    }
    static void encode(Action a, FriendlyByteBuf b) {
      b.writeUUID(a.token);
      b.writeLong(a.sequence);
      b.writeVarInt(a.revision);
      b.writeVarInt(a.operation);
      b.writeVarInt(a.purpose);
      b.writeBlockPos(a.anchor);
      b.writeEnum(a.front);
      b.writeBoolean(a.reposition);
      b.writeVarInt(a.bridgeWidth);b.writeBoolean(a.bridgeWood);
    }

    static Action decode(FriendlyByteBuf b) {
      return new Action(
          b.readUUID(),
          b.readLong(),
          b.readVarInt(),
          b.readVarInt(),
          b.readVarInt(),
          b.readBlockPos(),
          b.readEnum(Direction.class),
          b.readBoolean(),b.readVarInt(),b.readBoolean());
    }
  }

  public static void register() {
    Network.CHANNEL.registerMessage(
        6,
        Action.class,
        Action::encode,
        Action::decode,
        (a, supplier) -> {
          var context = supplier.get();
          context.enqueueWork(
              () -> {
                if (context.getSender() != null) handle(context.getSender(), a);
              });
          context.setPacketHandled(true);
        },
        Optional.of(NetworkDirection.PLAY_TO_SERVER));
  }

  public static Session session(ServerPlayer player) {
    return sessions.get(player.getUUID());
  }

  private static CompoundTag persistent(Player player) {
    CompoundTag data = player.getPersistentData();
    if (!data.contains(Player.PERSISTED_NBT_TAG))
      data.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
    return data.getCompound(Player.PERSISTED_NBT_TAG);
  }

  public static boolean begin(
      ServerPlayer player, ItemStack held, BlockPos anchor, Direction front) {
    boolean hall = held.is(Automatons.PEDESTAL.get().asItem());
    if (sessions.containsKey(player.getUUID())) return false;
    recover(player);
    if (!player.isAlive()
        || player.isSpectator()
        || !player.mayBuild()
        || (!hall && !held.is(Automatons.TOTEM.get().asItem()))
        || front.getAxis().isVertical()) return false;
    String issue =
        PedestalNetworks.totemIssue(player.serverLevel(), player.getUUID(), anchor, null);
    var networks = PedestalNetworks.eligible(player.serverLevel(), player.getUUID(), anchor);
    if (hall) issue = PedestalNetworks.placementIssue(player.serverLevel(),player.getUUID(),anchor,held);
    if (!issue.isEmpty() && (hall || !issue.startsWith("Choose an Automaton Pedestal"))) {
      player.displayClientMessage(net.minecraft.network.chat.Component.literal(issue), true);
      return false;
    }
    Session s =
        new Session(
            UUID.randomUUID(), player.level().dimension().location().toString(), anchor, front);
    s.networks = networks;
    if (!hall && held == player.getMainHandItem()) s.hotbarSlot = player.getInventory().selected;
    if (networks.size() == 1) s.home = networks.get(0);
    if (hall) {
      s.purpose = WorksitePurpose.PEDESTAL_HALL;
      s.home = s.token;
      s.reason = validate(player, s);
    }
    CompoundTag escrow = new CompoundTag();
    escrow.putUUID("Token", s.token);
    escrow.putString("Dimension", s.dimension);
    escrow.put("Item", held.copyWithCount(1).save(new CompoundTag()));
    // Creative keeps its original item, including vanilla's own creative stack restoration.
    escrow.putBoolean("Debited", !player.getAbilities().instabuild);
    if (!player.getAbilities().instabuild) held.shrink(1);
    persistent(player).put(ESCROW, escrow);
    sessions.put(player.getUUID(), s);
    send(player, s);
    player.containerMenu.broadcastChanges();
    return true;
  }

  public static void handle(ServerPlayer player, Action a) {
    Session s = session(player);
    if (s == null || !s.token.equals(a.token) || a.sequence <= s.sequence) return;
    s.sequence = a.sequence;
    if (a.operation == CANCEL) {
      cancel(player);
      return;
    }
    if (!player.isAlive()
        || !player.mayBuild()
        || player.isSpectator()
        || !s.dimension.equals(player.level().dimension().location().toString())) {
      cancel(player);
      return;
    }
    CompoundTag escrow = persistent(player).getCompound(ESCROW);
    if (!escrow.hasUUID("Token")
        || !escrow.getUUID("Token").equals(s.token)
        || !ItemStack.of(escrow.getCompound("Item")).is((s.purpose == WorksitePurpose.PEDESTAL_HALL ? Automatons.PEDESTAL : Automatons.TOTEM).get().asItem())) {
      cancel(player);
      return;
    }
    // A release can arrive before the freeze acknowledgment, carrying the previous revision.
    if (a.operation == RELEASE) {
      s.armed = true;
      return;
    }
    if (a.revision != s.revision) {
      send(player, s);
      return;
    }
    if (a.operation == NETWORK
        && s.home == null
        && a.purpose >= 0
        && a.purpose < s.networks.size()) {
      UUID chosen = s.networks.get(a.purpose);
      String issue =
          PedestalNetworks.totemIssue(player.serverLevel(), player.getUUID(), s.anchor, chosen);
      if (!issue.isEmpty()) {
        s.reason = issue;
        send(player, s);
        return;
      }
      s.home = chosen;
      s.revision++;
      send(player, s);
      return;
    }
    if (s.home == null) {
      send(player, s);
      return;
    }
    if (a.operation == SELECT && s.purpose == WorksitePurpose.UNCONFIGURED) {
      WorksitePurpose purpose = WorksitePurpose.of(a.purpose);
      if (!WorksitePurpose.BUILD_CHOICES.contains(purpose)) return;
      s.purpose = purpose;
      if (purpose == WorksitePurpose.HOUSE)
        s.houseDesign = HouseDesign.of(player.getRandom().nextInt(HouseDesign.values().length));
      s.bridgeWidth=Math.max(3,Math.min(5,a.bridgeWidth));s.bridgeWood=a.bridgeWood;
      s.revision++;
      s.armed = false;
      s.reason = validate(player, s);
      send(player, s);
      return;
    }
    if (s.purpose == WorksitePurpose.UNCONFIGURED) return;
    if (a.operation == CYCLE_HOUSE && s.purpose == WorksitePurpose.HOUSE
        && (a.purpose == -1 || a.purpose == 1)) {
      s.houseDesign = s.houseDesign.cycle(a.purpose);
      s.plan = null;
      s.revision++;
      s.placementDenied = false;
      s.reason = validate(player, s);
      send(player, s);
      return;
    }
    if(a.operation==BRIDGE_OPTIONS&&s.purpose==WorksitePurpose.BRIDGE&&!s.frozen) {
      s.bridgeWidth=Math.max(3,Math.min(5,a.bridgeWidth));s.bridgeWood=a.bridgeWood;s.plan=null;
      s.revision++;s.armed=false;s.reason=validate(player,s);send(player,s);return;
    }
    if (a.operation == MOVE && !s.frozen) {
      double range=s.purpose==WorksitePurpose.BRIDGE?BridgePlan.MAX_SPAN:AIM_RANGE;
      if (a.front.getAxis().isVertical()
          || player.distanceToSqr(Vec3.atCenterOf(a.anchor)) > (range + 2) * (range + 2))
        return;
      if(s.purpose==WorksitePurpose.BRIDGE) {
        if(Math.abs(a.anchor.getX()-s.anchor.getX())>BridgePlan.MAX_SPAN+1
            ||Math.abs(a.anchor.getZ()-s.anchor.getZ())>BridgePlan.MAX_SPAN+1)return;
        s.endpoint=a.anchor.immutable();s.plan=null;
      } else {s.anchor = a.anchor.immutable();s.front = a.front;}
      s.placementDenied = false;
      s.reason = validate(player, s);
      send(player, s);
      return;
    }
    if (a.operation != PRESS || !s.armed) return;
    s.armed = false;
    if (!s.frozen) {
      s.frozen = true;
      s.revision++;
      s.reason = validate(player, s);
      send(player, s);
      return;
    }
    if (s.purpose!=WorksitePurpose.BRIDGE&&!hitsAnchor(player, s.anchor, s.purpose)) {
      send(player, s);
      return;
    }
    if (a.reposition) {
      s.frozen = false;
      s.placementDenied = false;
      s.reason = validate(player, s);
      s.revision++;
      send(player, s);
      return;
    }
    s.reason = validate(player, s);
    if (s.reason.isEmpty()) commit(player, s);
    else send(player, s);
  }

  /** Test the thin Totem silhouette, not the building or the anchor's entire block cube. */
  public static boolean hitsTotem(Player player, BlockPos anchor) {
    return hitsAnchor(player, anchor, WorksitePurpose.UNCONFIGURED);
  }

  public static boolean hitsAnchor(Player player, BlockPos anchor, WorksitePurpose purpose) {
    Vec3 eye = player.getEyePosition(), end = eye.add(player.getLookAngle().scale(6));
    var hit =
        (purpose == WorksitePurpose.PEDESTAL_HALL ? Automatons.PEDESTAL : Automatons.TOTEM)
            .get()
            .defaultBlockState()
            .getShape(player.level(), anchor)
            .clip(eye, end, anchor);
    if (hit == null) return false;
    var terrain =
        player
            .level()
            .clip(
                new ClipContext(
                    eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
    return terrain.getType() == HitResult.Type.MISS
        || eye.distanceToSqr(hit.getLocation()) <= eye.distanceToSqr(terrain.getLocation()) + .001;
  }

  static String validate(ServerPlayer player, Session s) {
    ServerLevel level = player.serverLevel();
    boolean hall = s.purpose == WorksitePurpose.PEDESTAL_HALL;
    String networkIssue = hall ? PedestalNetworks.placementIssue(level, player.getUUID(), s.anchor, new ItemStack(Automatons.PEDESTAL.get()))
        : PedestalNetworks.totemIssue(level, player.getUUID(), s.anchor, s.home);
    if (!networkIssue.isEmpty()) return networkIssue;
    BuildingProject plan = s.plan(player);
    if(plan.bridge!=null) {
      String bridgeIssue=plan.bridge.validate(level,player.getUUID());
      if(!bridgeIssue.isEmpty())return bridgeIssue;
    }
    var area = plan.bounds(level);
    if (area.minY < level.getMinBuildHeight() || area.maxY > level.getMaxBuildHeight())
      return "Outside build height";
    if (!level
            .getWorldBorder()
            .isWithinBounds(BlockPos.containing(area.minX, s.anchor.getY(), area.minZ))
        || !level
            .getWorldBorder()
            .isWithinBounds(BlockPos.containing(area.maxX - 1, s.anchor.getY(), area.maxZ - 1)))
      return "Outside world border";
    for (var door : BuildingEntrances.of(plan, level)) {
      BlockPos entrance = door.outside();
      if (!level.getWorldBorder().isWithinBounds(entrance)) return "Outside world border";
      if (!level.hasChunkAt(entrance)) return "Worksite area unloaded";
      if (!level.mayInteract(player, entrance)) return "Protected area";
    }
    // Check every column, including empty courtyard/pasture cells; never force-load chunks.
    for (int x = (int) area.minX; x < area.maxX; x++)
      for (int z = (int) area.minZ; z < area.maxZ; z++) {
        BlockPos p = new BlockPos(x, s.anchor.getY(), z);
        if (!level.hasChunkAt(p)) return "Worksite area unloaded";
        if (!level.mayInteract(player, p)) return "Protected area";
      }
    for (var c : BuildConflicts.find(level, plan)) {
      if (c.name().startsWith("Protected")) return "Protected area";
      return "Overlaps " + c.name().replaceFirst("^Reserved ", "").replaceFirst(" at .*$", "");
    }
    if (hall) {
      String issue = plan.hallObstruction(level, player);
      if (!issue.isEmpty()) return issue;
    }
    String waterIssue = new SiteLayout(plan, level).waterIssue();
    if (!waterIssue.isEmpty()) return waterIssue;
    if (!level.getBlockState(s.anchor).canBeReplaced()) return "Totem position is occupied";
    if (level.getBlockEntity(s.anchor) != null) return "Totem position contains storage";
    if (!plan.reserveForPlacement(level)) return plan.reason;
    return "";
  }

  private static void commit(ServerPlayer player, Session s) {
    ServerLevel level = player.serverLevel();
    var old = level.getBlockState(s.anchor);
    BlockSnapshot snapshot = BlockSnapshot.create(level.dimension(), level, s.anchor);
    boolean hall = s.purpose == WorksitePurpose.PEDESTAL_HALL;
    if (!level.setBlock(s.anchor, (hall ? Automatons.PEDESTAL : Automatons.TOTEM).get().defaultBlockState(), 3)) {
      s.reason = "Cannot place Totem here";
      send(player, s);
      return;
    }
    if (ForgeEventFactory.onBlockPlace(player, snapshot, Direction.UP)) {
      snapshot.restore(true, false);
      s.reason = "Protected area";
      s.placementDenied = true;
      send(player, s);
      return;
    }
    if (!(level.getBlockEntity(s.anchor) instanceof Station station)) {
      level.setBlock(s.anchor, old, 3);
      s.reason = "Cannot create Totem";
      send(player, s);
      return;
    }
    station.identity = s.token;
    station.owner = player.getUUID();
    station.orientation = s.front;
    if (!hall) station.logisticsHome = s.home;
    ItemStack item = ItemStack.of(persistent(player).getCompound(ESCROW).getCompound("Item"));
    if (item.hasCustomHoverName()) station.customName = item.getHoverName().getString();
    // configure() repeats the existing reservation checks in the same server tick as commit.
    if (hall) {
      BuildingProject project = s.plan(player);
      project.created = level.getGameTime();
      project.reason = "Build the Builder’s Workshop first";
      project.reuseExisting(level);
      WorldData.get(level).buildings.put(station.identity, project);
      WorldData.get(level).setDirty();
      PedestalNetworks.placed(station, player, item);
    } else if (!station.configure(s.purpose, s.plan(player).bridge, s.houseDesign)) {
      s.reason = station.setupIssue;
      level.setBlock(s.anchor, old, 3);
      send(player, s);
      return;
    }
    persistent(player).remove(ESCROW);
    sessions.remove(player.getUUID());
    station.changed();
    level.playSound(
        null,
        s.anchor,
        net.minecraft.sounds.SoundEvents.WOOD_PLACE,
        net.minecraft.sounds.SoundSource.BLOCKS,
        1,
        .8f);
    sendEnd(player, s.token, s.hotbarSlot);
  }

  public static void cancel(ServerPlayer player) {
    Session s = sessions.remove(player.getUUID());
    UUID token = s == null ? null : s.token;
    recover(player);
    if (token != null) sendEnd(player, token, -1);
  }

  /**
   * Durable escrow is refunded once after logout/death/reload; transient sessions are never
   * restored.
   */
  static void recover(ServerPlayer player) {
    CompoundTag saved = persistent(player);
    if (!saved.contains(ESCROW)) return;
    CompoundTag escrow = saved.getCompound(ESCROW).copy();
    saved.remove(
        ESCROW); // Clear before insertion/drop so repeated lifecycle events are idempotent.
    if (escrow.hasUUID("Token")) {
      for (ServerLevel level : player.server.getAllLevels())
        if (WorldData.get(level).buildings.containsKey(escrow.getUUID("Token"))) return;
    }
    if (!escrow.getBoolean("Debited")) return;
    ItemStack item = ItemStack.of(escrow.getCompound("Item"));
    if (!item.is(Automatons.TOTEM.get().asItem()) && !item.is(Automatons.PEDESTAL.get().asItem())) return;
    item.setCount(1);
    if (!player.getInventory().add(item)) player.drop(item, false);
    player.containerMenu.broadcastChanges();
  }

  private static void sendEnd(ServerPlayer player, UUID token, int placedSlot) {
    CompoundTag n = new CompoundTag();
    n.putUUID("Token", token);
    n.putBoolean("Ended", true);
    n.putInt("PlacedSlot", placedSlot);
    Network.CHANNEL.send(
        PacketDistributor.PLAYER.with(() -> player), new Network.ClientData(8, 0, n));
  }

  private static void send(ServerPlayer player, Session s) {
    CompoundTag n = new CompoundTag();
    n.putUUID("Token", s.token);
    n.putInt("Revision", s.revision);
    n.putInt("HotbarSlot", s.hotbarSlot);
    n.putLong("Sequence", s.sequence);
    n.putLong("Anchor", s.anchor.asLong());
    n.putInt("Front", s.front.get3DDataValue());
    n.putInt("Purpose", s.purpose.ordinal());
    if (s.purpose == WorksitePurpose.HOUSE) n.putInt("HouseDesign", s.houseDesign.ordinal());
    n.putBoolean("Frozen", s.frozen);
    n.putString("Reason", s.reason);
    n.putString("Dimension", s.dimension);
    if(s.purpose==WorksitePurpose.BRIDGE) {
      var bridge=s.plan(player).bridge;
      var b=new CompoundTag();b.putLong("Anchor",s.anchor.asLong());b.putLong("End",bridge.end.asLong());
      b.putInt("Width",s.bridgeWidth);b.putBoolean("Wood",s.bridgeWood);n.put("Bridge",b);
      var bill=new net.minecraft.nbt.ListTag();s.plan(player).remaining(player.serverLevel()).forEach((item,count)->{
        var row=new CompoundTag();row.putString("Item",net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString());row.putInt("Count",count);bill.add(row);
      });n.put("BridgeBill",bill);
    }
    n.putBoolean("ChooseNetwork", s.home == null);
    net.minecraft.nbt.ListTag choices = new net.minecraft.nbt.ListTag();
    for (UUID id : s.networks) {
      var home = WorldData.get(player.serverLevel()).homes.get(id);
      if (home == null) continue;
      CompoundTag c = new CompoundTag();
      c.putUUID("Id", id);
      c.putInt("Index", s.networks.indexOf(id));
      c.putString("Label", "Pedestal at " + home.pos().toShortString());
      choices.add(c);
    }
    n.put("Networks", choices);
    Network.CHANNEL.send(
        PacketDistributor.PLAYER.with(() -> player), new Network.ClientData(8, 0, n));
  }

  @SubscribeEvent
  public static void login(PlayerEvent.PlayerLoggedInEvent e) {
    if (e.getEntity() instanceof ServerPlayer p) {
      sessions.remove(p.getUUID());
      recover(p);
    }
  }

  @SubscribeEvent
  public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
    if (e.getEntity() instanceof ServerPlayer p) cancel(p);
  }

  @SubscribeEvent
  public static void death(LivingDeathEvent e) {
    if (e.getEntity() instanceof ServerPlayer p) cancel(p);
  }

  @SubscribeEvent
  public static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {
    if (e.getEntity() instanceof ServerPlayer p) cancel(p);
  }

  @SubscribeEvent
  public static void stopping(ServerStoppingEvent e) {
    for (ServerPlayer p : e.getServer().getPlayerList().getPlayers()) cancel(p);
    sessions.clear();
  }

  @SubscribeEvent
  public static void started(ServerStartedEvent e) {
    sessions.clear();
  }

  @SubscribeEvent
  public static void tick(TickEvent.PlayerTickEvent e) {
    if (e.phase != TickEvent.Phase.END
        || !(e.player instanceof ServerPlayer p)
        || p.tickCount % 10 != 0) return;
    Session s = session(p);
    if (s == null || s.purpose == WorksitePurpose.UNCONFIGURED) return;
    if (!p.isAlive()
        || !p.mayBuild()
        || p.isSpectator()
        || !s.dimension.equals(p.level().dimension().location().toString())) {
      cancel(p);
      return;
    }
    if (s.placementDenied) return;
    String reason = validate(p, s);
    if (!reason.equals(s.reason)) {
      s.reason = reason;
      send(p, s);
    }
  }
}
