package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraftforge.network.NetworkHooks;

/** A single paid six-block deck; one trajectory drives collision, rendering and passengers. */
public final class QuarryElevator extends Entity {
  public static final int BOARD_TICKS = 30, EMPTY_RETURN_TICKS = 30;
  public static final double SPEED = .16;
  private static final EntityDataAccessor<CompoundTag> MOTION =
      SynchedEntityData.defineId(QuarryElevator.class, EntityDataSerializers.COMPOUND_TAG);
  public UUID site;
  private QuarryElevatorLayout layout;
  private BlockPos anchor;
  private net.minecraft.core.Direction front;
  private int lastLower;
  private double from, to;
  private int duration;
  private long started, dockedAt;
  private boolean upper = true;
  private boolean dataReady;
  private String blockedReason = "";
  private final Map<UUID, Call> calls = new LinkedHashMap<>();
  private final Map<UUID, Integer> seats = new LinkedHashMap<>();
  private final Set<UUID> exiting = new HashSet<>();
  private final Map<UUID, Long> boardingStarted = new HashMap<>(), retryBoarding = new HashMap<>();

  private record Call(boolean up, long touched) {}

  public QuarryElevator(EntityType<? extends QuarryElevator> type, Level level) {
    super(type, level);
    setNoGravity(true);
  }

  @Override
  protected void defineSynchedData() {
    entityData.define(MOTION, new CompoundTag());
    dataReady = true;
  }

  @Override
  public Packet<ClientGamePacketListener> getAddEntityPacket() {
    return NetworkHooks.getEntitySpawningPacket(this);
  }

  @Override
  public boolean isPushable() {
    return false;
  }

  @Override
  public boolean canBeCollidedWith() {
    return true;
  }

  @Override
  public boolean canCollideWith(Entity other) {
    return !hasPassenger(other) && !other.isPassengerOfSameVehicle(this);
  }

  @Override
  public boolean isPickable() {
    return false;
  }

  @Override
  protected boolean canAddPassenger(Entity other) {
    return !moving()
        && getPassengers().size() < 4
        && other instanceof Lumberton w
        && w.job() == WorkerJob.QUARRYTON
        && Objects.equals(w.totemId, site);
  }

  @Override
  public boolean shouldRiderSit() {
    return false;
  }

  public boolean moving() {
    return duration > 0;
  }

  public boolean ascending() { return to > from; }

  public boolean atUpper() {
    return !moving() && upper;
  }

  public boolean atLower() {
    return !moving() && !upper;
  }

  public String riderStatus() {
    return !blockedReason.isEmpty()
        ? blockedReason
        : moving() ? "Riding quarry elevator" : "Waiting to leave elevator";
  }

  public int lowerY() {
    Station station = station();
    if (station != null && station.mine != null && station.mine.quarry != null)
      lastLower = layout.top - station.mine.quarry.elevatorDepth;
    return lastLower;
  }

  private BuildingProject project() {
    return WorldData.get((ServerLevel) level()).buildings.get(site);
  }

  private Station station() {
    if (!(level() instanceof ServerLevel)) return null;
    BuildingProject p = project();
    return p != null
            && level().hasChunkAt(p.anchor)
            && level().getBlockEntity(p.anchor) instanceof Station s
        ? s
        : null;
  }

  public static QuarryElevator get(Station station) {
    if (!(station.getLevel() instanceof ServerLevel level) || station.project() == null)
      return null;
    BuildingProject p = station.project();
    return p.elevatorId != null && level.getEntity(p.elevatorId) instanceof QuarryElevator lift
        ? lift
        : null;
  }

  /** Build completion converts the six paid authoring cells exactly once. */
  public static boolean initialize(Station station) {
    ServerLevel level = (ServerLevel) station.getLevel();
    BuildingProject p = station.project();
    if (p == null || !p.ready || p.purpose != WorksitePurpose.QUARRY) return false;
    if (p.elevatorId != null) return true;
    QuarryElevatorLayout geometry = new QuarryElevatorLayout(p, level);
    if (geometry.floor.stream()
        .anyMatch(pos -> !level.hasChunkAt(pos) || !level.getBlockState(pos).is(Blocks.OAK_PLANKS)))
      return false;
    QuarryElevator lift = Automatons.QUARRY_ELEVATOR.get().create(level);
    lift.site = station.identity;
    lift.layout = geometry;
    lift.anchor = p.anchor;
    lift.front = p.front;
    lift.lastLower = geometry.top;
    lift.setPos(geometry.center(geometry.top));
    lift.from = lift.to = geometry.top;
    lift.dockedAt = level.getGameTime();
    lift.publish();
    if (!level.addFreshEntity(lift)) return false;
    p.elevatorId = lift.getUUID();
    for (BlockPos pos : geometry.floor) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
    WorldData.get(level).setDirty();
    station.changed();
    return true;
  }

  // A short cosine ramp, constant middle speed, then the same deceleration in either direction.
  public static double fraction(double elapsed, int ticks) {
    if (ticks <= 0) return 1;
    double t = Math.max(0, Math.min(ticks, elapsed)), ramp = Math.min(10, ticks / 3.0);
    double distance = ticks - ramp;
    if (t < ramp) return (t / 2 - ramp * Math.sin(Math.PI * t / ramp) / (2 * Math.PI)) / distance;
    if (t > ticks - ramp) return 1 - fraction(ticks - t, ticks);
    return (t - ramp / 2) / distance;
  }

  public static int travelTicks(double distance) {
    return Math.max(12, (int) Math.ceil(Math.abs(distance) / SPEED) + 10);
  }

  private double height(double time) {
    return duration == 0 ? to : from + (to - from) * fraction(time - started, duration);
  }

  private void publish() {
    CompoundTag n = new CompoundTag();
    n.putDouble("From", from);
    n.putDouble("To", to);
    n.putLong("Started", started);
    n.putInt("Duration", duration);
    n.putDouble("Width", layout.deck.getXsize());
    n.putDouble("Depth", layout.deck.getZsize());
    ListTag offsets = new ListTag();
    for (BlockPos seat : layout.seats) {
      CompoundTag offset = new CompoundTag();
      offset.putDouble("X", seat.getX() + .5 - getX());
      offset.putDouble("Z", seat.getZ() + .5 - getZ());
      offsets.add(offset);
    }
    n.put("Offsets", offsets);
    ListTag occupied = new ListTag();
    seats.forEach(
        (id, slot) -> {
          CompoundTag entry = new CompoundTag();
          entry.putUUID("Worker", id);
          entry.putInt("Slot", slot);
          occupied.add(entry);
        });
    n.put("Seats", occupied);
    entityData.set(MOTION, n);
    refreshDeck();
  }

  @Override
  public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
    super.onSyncedDataUpdated(key);
    if (key.equals(MOTION) && level().isClientSide) {
      CompoundTag n = entityData.get(MOTION);
      from = n.getDouble("From");
      to = n.getDouble("To");
      started = n.getLong("Started");
      duration = n.getInt("Duration");
      seats.clear();
      for (Tag v : n.getList("Seats", Tag.TAG_COMPOUND)) {
        CompoundTag s = (CompoundTag) v;
        seats.put(s.getUUID("Worker"), s.getInt("Slot"));
      }
      refreshDeck();
    }
  }

  private void refreshDeck() {
    CompoundTag n = entityData.get(MOTION);
    double x = n.contains("Width") ? n.getDouble("Width") : 2,
        z = n.contains("Depth") ? n.getDouble("Depth") : 3;
    setBoundingBox(
        new AABB(
            getX() - x / 2, getY(), getZ() - z / 2, getX() + x / 2, getY() + 1, getZ() + z / 2));
  }

  @Override
  public void setPos(double x, double y, double z) {
    super.setPos(x, y, z);
    if (dataReady) refreshDeck();
  }

  @Override
  public void lerpTo(
      double x, double y, double z, float yaw, float pitch, int steps, boolean teleport) {
    // Vanilla packet interpolation would apply a second, delayed vertical trajectory.
    setPos(x, height(level().getGameTime()), z);
  }

  @Override
  protected void positionRider(Entity rider, MoveFunction move) {
    if (!hasPassenger(rider)) return;
    ListTag offsets = entityData.get(MOTION).getList("Offsets", Tag.TAG_COMPOUND);
    int slot = seats.getOrDefault(rider.getUUID(), Math.max(0, getPassengers().indexOf(rider)));
    if (slot >= offsets.size()) return;
    CompoundTag offset = offsets.getCompound(slot);
    move.accept(rider, getX() + offset.getDouble("X"), getY() + 1, getZ() + offset.getDouble("Z"));
    rider.setDeltaMovement(Vec3.ZERO);
    rider.fallDistance = 0;
  }

  @Override
  public Vec3 getDismountLocationForPassenger(LivingEntity rider) {
    return rider.position();
  }

  public String diagnostic() {
    return "moving="
        + moving()
        + " upper="
        + upper
        + " dockAge="
        + (level().getGameTime() - dockedAt)
        + " exit="
        + exiting
        + " calls="
        + calls
        + " seats="
        + seats
        + " boarders="
        + boardingStarted
        + " passengers="
        + getPassengers().size()
        + " upperReady="
        + (layout != null && landingReady(true, layout.top))
        + " lowerReady="
        + (layout != null && landingReady(false, lowerY()));
  }

  private boolean landingReady(boolean up, int y) {
    return landings(up, y).stream().anyMatch(p -> safe(p, null));
  }

  private List<BlockPos> landings(boolean up, int y) {
    return layout.landing(up, y).stream()
        .map(
            p ->
                !up
                        && !MiningRules.supported((ServerLevel) level(), p)
                        && MiningRules.supported((ServerLevel) level(), p.below())
                    ? p.below()
                    : p)
        .toList();
  }

  private boolean safe(BlockPos pos, Lumberton worker) {
    ServerLevel l = (ServerLevel) level();
    return MiningRules.supported(l, pos)
        && l.hasChunkAt(pos.above())
        && l.noCollision(
            worker,
            new AABB(
                pos.getX() + .15,
                pos.getY(),
                pos.getZ() + .15,
                pos.getX() + .85,
                pos.getY() + 1.95,
                pos.getZ() + .85));
  }

  private boolean clearTravel(double next) {
    // Include headroom and the complete six-cell swept deck. Never force a chunk.
    AABB sweep = getBoundingBox().minmax(layout.box(next)).expandTowards(0, 2, 0).deflate(.001);
    for (BlockPos p :
        BlockPos.betweenClosed(
            BlockPos.containing(sweep.minX, sweep.minY, sweep.minZ),
            BlockPos.containing(sweep.maxX, sweep.maxY, sweep.maxZ))) {
      if (!level().hasChunkAt(p) || !level().getFluidState(p).isEmpty()) return false;
      if (!level().getBlockState(p).getCollisionShape(level(), p).isEmpty()) return false;
    }
    return true;
  }

  private void depart(boolean up) {
    double destination = up ? layout.top : lowerY();
    if (Math.abs(destination - getY()) < .01) {
      upper = up;
      dockedAt = level().getGameTime();
      exiting.addAll(seats.keySet());
      return;
    }
    if (!landingReady(up, (int) destination)) {
      blockedReason = "Elevator landing blocked";
      return;
    }
    from = getY();
    to = destination;
    started = level().getGameTime();
    duration = travelTicks(to - from);
    upper = up;
    publish();
  }

  @Override
  public void tick() {
    super.tick();
    setNoGravity(true);
    setDeltaMovement(Vec3.ZERO);
    if (level().isClientSide) {
      setPos(getX(), height(level().getGameTime()), getZ());
      return;
    }
    BuildingProject p = project();
    boolean orphan = p == null;
    if (!orphan && !level().hasChunkAt(p.anchor)) {
      if (moving()) {
        started++;
        publish();
      }
      return;
    }
    if (layout == null) {
      if (orphan) {
        p = new BuildingProject();
        p.anchor = anchor;
        p.front = front;
        p.purpose = WorksitePurpose.QUARRY;
      }
      layout = new QuarryElevatorLayout(p, (ServerLevel) level());
      publish();
    }
    if (orphan && getPassengers().isEmpty() && exiting.isEmpty()) {
      spawnAtLocation(
          new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_PLANKS, 6));
      discard();
      return;
    }
    long now = level().getGameTime();
    blockedReason = "";
    if (moving()) {
      double y = height(now);
      if (!clearTravel(y)) {
        started++;
        publish();
        blockedReason = "Elevator travel blocked";
        return;
      }
      setPos(getX(), y, getZ());
      if (now - started >= duration) {
        duration = 0;
        dockedAt = now;
        exiting.addAll(seats.keySet());
        publish();
      }
      return;
    }
    calls.entrySet().removeIf(e -> now - e.getValue().touched > 80 || !eligible(e.getKey()));
    seats
        .keySet()
        .removeIf(
            id ->
                !getPassengers().stream().anyMatch(e -> e.getUUID().equals(id))
                    && (!calls.containsKey(id) || !eligible(id)));
    boardingStarted
        .entrySet()
        .removeIf(
            e -> {
              if (getPassengers().stream().anyMatch(pax -> pax.getUUID().equals(e.getKey())))
                return true;
              if (now - e.getValue() > 100) {
                seats.remove(e.getKey());
                calls.remove(e.getKey());
                retryBoarding.put(e.getKey(), now + 100);
                return true;
              }
              return !seats.containsKey(e.getKey());
            });
    for (Entity passenger : List.copyOf(getPassengers())) {
      if (!exiting.contains(passenger.getUUID())) continue;
      Lumberton worker = (Lumberton) passenger;
      BlockPos exit =
          landings(upper, (int) getY()).stream()
              .filter(pos -> safe(pos, worker))
              .filter(
                  pos ->
                      level()
                          .getEntitiesOfClass(Lumberton.class, getBoundingBox().inflate(5))
                          .stream()
                          .noneMatch(peer -> peer != worker && pos.equals(peer.elevatorExit)))
              .filter(
                  pos ->
                      level()
                          .getEntities(
                              worker,
                              new AABB(pos).expandTowards(0, 1, 0),
                              e -> e instanceof LivingEntity)
                          .isEmpty())
              .findFirst()
              .orElse(null);
      if (exit == null) {
        blockedReason = "Elevator exit blocked";
        worker.state(blockedReason);
        continue;
      }
      // Disembark continuously, keeping the deck parked until everyone has walked clear.
      worker.stopRiding();
      seats.remove(worker.getUUID());
      calls.remove(worker.getUUID());
      worker.getNavigation().stop();
      worker.setNoGravity(false);
      worker.elevatorExit = exit;
      worker.state("Leaving quarry elevator");
      publish();
    }
    if (!exiting.isEmpty()) {
      exiting.removeIf(
          id ->
              !(((ServerLevel) level()).getEntity(id) instanceof Lumberton w)
                  || !w.isAlive()
                  || !w.getBoundingBox().intersects(getBoundingBox().expandTowards(0, 2, 0)));
      if (!exiting.isEmpty()) return;
      dockedAt = now;
    }
    boolean destinationUp = !upper;
    boolean waiting = calls.values().stream().anyMatch(c -> c.up == destinationUp);
    if (now - dockedAt < BOARD_TICKS || !boardingStarted.isEmpty()) return;
    if (orphan) {
      exiting.addAll(seats.keySet());
      return;
    }
    if (!getPassengers().isEmpty()) {
      depart(destinationUp);
      return;
    }
    if (upper && calls.values().stream().anyMatch(Call::up)) depart(false);
    else if (!upper && (!waiting || now - dockedAt >= EMPTY_RETURN_TICKS)) depart(true);
  }

  private boolean eligible(UUID id) {
    return ((ServerLevel) level()).getEntity(id) instanceof Lumberton w
        && w.isAlive()
        && !w.packing
        && w.job() == WorkerJob.QUARRYTON
        && Objects.equals(w.totemId, site);
  }

  /**
   * Returns true while a physical visit is still required. Called by mining and lifecycle trips.
   */
  public boolean travel(Lumberton w, boolean up) {
    if (w.getVehicle() == this || w.elevatorExit != null) return true;
    if (layout == null) return true;
    if (up && !layout.column(w.blockPosition()) && w.getY() >= layout.top + 1 - .2) {
      calls.remove(w.getUUID());
      return false;
    }
    if (!up
        && !layout.column(w.blockPosition())
        && station() != null
        && station().mine != null
        && station().mine.quarry.contains(w.blockPosition())
        && w.getY() <= lowerY() + 1.2) {
      calls.remove(w.getUUID());
      return false;
    }
    int origin = up ? lowerY() : layout.top;
    List<BlockPos> waiting = landings(!up, origin);
    List<UUID> queue =
        calls.entrySet().stream()
            .filter(e -> e.getValue().up == up)
            .map(Map.Entry::getKey)
            .toList();
    int spot = queue.indexOf(w.getUUID());
    if (spot < 0) spot = queue.size();
    BlockPos wait = waiting.get(Math.min(spot, waiting.size() - 1));
    if (!safe(wait, w)) {
      w.state("Elevator landing blocked");
      return true;
    }
    if (!calls.containsKey(w.getUUID())
        && w.position().distanceToSqr(Vec3.atBottomCenterOf(wait)) > 1.3) {
      WorkerMovement.walk(w, wait, "Walking to quarry elevator");
      return true;
    }
    calls.put(w.getUUID(), new Call(up, level().getGameTime()));
    if (moving()
        || upper == up
        || !exiting.isEmpty()
        || retryBoarding.getOrDefault(w.getUUID(), 0L) > level().getGameTime()
        || !seats.containsKey(w.getUUID()) && seats.size() >= 4) {
      w.getNavigation().stop();
      w.state("Waiting for quarry elevator");
      return true;
    }
    int slot = seats.getOrDefault(w.getUUID(), -1);
    if (slot < 0) {
      slot = 0;
      while (seats.containsValue(slot)) slot++;
      seats.put(w.getUUID(), slot);
      boardingStarted.put(w.getUUID(), level().getGameTime());
      publish();
    }
    Vec3 standing = Vec3.atBottomCenterOf(layout.seats.get(slot).atY(origin + 1));
    w.getNavigation().stop();
    Vec3 delta = standing.subtract(w.position());
    if (delta.lengthSqr() > .015) {
      w.setNoGravity(false);
      w.move(MoverType.SELF, delta.normalize().scale(Math.min(.12, delta.length())));
      w.state("Boarding quarry elevator");
      return true;
    }
    seats.put(w.getUUID(), slot);
    if (!w.startRiding(this, true)) seats.remove(w.getUUID());
    else {
      boardingStarted.remove(w.getUUID());
      dockedAt = level().getGameTime();
      calls.remove(w.getUUID());
    }
    publish();
    return true;
  }

  @Override
  protected void addAdditionalSaveData(CompoundTag n) {
    if (anchor != null) n.putLong("Anchor", anchor.asLong());
    if (front != null) n.putInt("Facing", front.get2DDataValue());
    n.putInt("Lower", lastLower);
    if (site != null) n.putUUID("Site", site);
    n.put("Motion", entityData.get(MOTION).copy());
    n.putInt("Elapsed", duration == 0 ? 0 : (int) Math.max(0, level().getGameTime() - started));
    n.putBoolean("Upper", upper);
    n.putLong("Docked", dockedAt);
    ListTag list = new ListTag();
    calls.forEach(
        (id, c) -> {
          CompoundTag v = new CompoundTag();
          v.putUUID("Worker", id);
          v.putBoolean("Up", c.up);
          v.putLong("Touched", c.touched);
          list.add(v);
        });
    n.put("Calls", list);
    ListTag exits = new ListTag();
    exiting.forEach(id -> exits.add(NbtUtils.createUUID(id)));
    n.put("Exiting", exits);
  }

  @Override
  protected void readAdditionalSaveData(CompoundTag n) {
    anchor = BlockPos.of(n.getLong("Anchor"));
    front = net.minecraft.core.Direction.from2DDataValue(n.getInt("Facing"));
    lastLower = n.getInt("Lower");
    site = n.getUUID("Site");
    CompoundTag m = n.getCompound("Motion");
    entityData.set(MOTION, m);
    from = m.getDouble("From");
    to = m.getDouble("To");
    started = level().getGameTime() - n.getInt("Elapsed");
    duration = m.getInt("Duration");
    upper = n.getBoolean("Upper");
    dockedAt = n.getLong("Docked");
    for (Tag v : m.getList("Seats", Tag.TAG_COMPOUND)) {
      CompoundTag s = (CompoundTag) v;
      seats.put(s.getUUID("Worker"), s.getInt("Slot"));
    }
    for (Tag v : n.getList("Calls", Tag.TAG_COMPOUND)) {
      CompoundTag c = (CompoundTag) v;
      calls.put(c.getUUID("Worker"), new Call(c.getBoolean("Up"), c.getLong("Touched")));
    }
    for (Tag v : n.getList("Exiting", Tag.TAG_INT_ARRAY)) exiting.add(NbtUtils.loadUUID(v));
    for (UUID id : seats.keySet())
      if (calls.containsKey(id)) boardingStarted.put(id, level().getGameTime());
    refreshDeck();
  }
}
