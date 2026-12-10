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
  private boolean gatesInstalled, gatesOpen;
  private long departureAt;
  private boolean requestedUp;
  private final Map<UUID, PlayerCall> playerCalls = new LinkedHashMap<>();
  private final Map<UUID, Vec3> playerOffsets = new LinkedHashMap<>();
  private final GatePart[] gates = {new GatePart(this), new GatePart(this)};
  private boolean dataReady;
  private String blockedReason = "";
  private boolean maintenanceDescent;
  private int maintenanceWait;
  private final Map<UUID, Call> calls = new LinkedHashMap<>();
  private final Map<UUID, Integer> seats = new LinkedHashMap<>();
  private final Set<UUID> exiting = new HashSet<>();
  private final Map<UUID, Long> boardingStarted = new HashMap<>(), retryBoarding = new HashMap<>();

  private record Call(boolean up, long touched) {}
  private record PlayerCall(boolean upperDock, long requestedAt) {}

  public QuarryElevator(EntityType<? extends QuarryElevator> type, Level level) {
    super(type, level);
    setNoGravity(true);
    setId(ENTITY_COUNTER.getAndAdd(gates.length + 1) + 1);
  }

  @Override
  public boolean isMultipartEntity() {
    return true;
  }

  @Override
  public GatePart[] getParts() {
    return gates;
  }

  @Override
  public void setId(int id) {
    super.setId(id);
    if (gates != null) for (int i = 0; i < gates.length; i++) gates[i].setId(id + i + 1);
  }

  public static final class GatePart extends net.minecraftforge.entity.PartEntity<QuarryElevator> {
    GatePart(QuarryElevator parent) {
      super(parent);
    }

    @Override
    protected void defineSynchedData() {}

    @Override
    protected void addAdditionalSaveData(CompoundTag n) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag n) {}

    @Override
    public boolean canBeCollidedWith() {
      return getParent().gatesInstalled && !getParent().gatesOpen;
    }

    @Override
    public boolean canCollideWith(Entity e) {
      return canBeCollidedWith() && e != getParent() && !getParent().hasPassenger(e);
    }

    @Override
    public boolean isPickable() {
      return false;
    }

    @Override
    public boolean shouldBeSaved() {
      return false;
    }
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
        && (other instanceof net.minecraft.world.entity.player.Player player && supported(player)
            || other instanceof Lumberton w
                && w.job() == WorkerJob.QUARRYTON
                && Objects.equals(w.totemId, site));
  }

  @Override
  public boolean shouldRiderSit() {
    return false;
  }

  public boolean moving() {
    return duration > 0;
  }

  public boolean ascending() {
    return to > from;
  }

  public boolean atUpper() {
    return !moving() && upper;
  }

  public boolean atLower() {
    return !moving() && !upper && Math.abs(getY() - lowerY()) < .01;
  }

  public String riderStatus() {
    return !blockedReason.isEmpty()
        ? blockedReason
        : moving() ? "Riding quarry elevator" : "Waiting to leave elevator";
  }

  public int lowerY() {
    if (level().isClientSide) return entityData.get(MOTION).getInt("Lower");
    Station station = station();
    if (layout != null && station != null && station.mine != null && station.mine.quarry != null)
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
            .anyMatch(
                pos -> !level.hasChunkAt(pos) || !level.getBlockState(pos).is(Blocks.OAK_PLANKS))
        || geometry.gates.stream()
            .anyMatch(
                pos ->
                    !level.hasChunkAt(pos) || !level.getBlockState(pos).is(Blocks.OAK_FENCE_GATE)))
      return false;
    QuarryElevator lift = Automatons.QUARRY_ELEVATOR.get().create(level);
    lift.site = station.identity;
    lift.layout = geometry;
    lift.anchor = p.anchor;
    lift.front = p.front;
    lift.lastLower = geometry.top;
    lift.gatesInstalled = true;
    lift.setPos(geometry.center(geometry.top));
    lift.from = lift.to = geometry.top;
    lift.dockedAt = level.getGameTime();
    lift.publish();
    if (!level.addFreshEntity(lift)) return false;
    p.elevatorId = lift.getUUID();
    for (BlockPos pos : geometry.floor) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
    for (BlockPos pos : geometry.gates) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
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

  private double clientHeight() {
    double next = height(level().getGameTime());
    if (!moving()) return next;
    // Time-sync packets can move the client world clock backwards under load. Keep the
    // synchronized trip monotonic; the server still owns its endpoints and arrival.
    double previous = Math.max(Math.min(from, to), Math.min(Math.max(from, to), getY()));
    return ascending() ? Math.max(previous, next) : Math.min(previous, next);
  }

  private void publish() {
    CompoundTag n = new CompoundTag();
    n.putDouble("From", from);
    n.putDouble("To", to);
    n.putLong("Started", started);
    n.putInt("Duration", duration);
    n.putInt("Lower", lowerY());
    n.putBoolean("Upper", upper);
    n.putBoolean("GatesInstalled", gatesInstalled);
    n.putBoolean("GatesOpen", gatesOpen);
    n.putLong("Departure", departureAt);
    n.putInt("GateFacing", layout.facing.get2DDataValue());
    ListTag gateOffsets = new ListTag();
    for (BlockPos gate : layout.gates) {
      CompoundTag g = new CompoundTag();
      g.putDouble("X", gate.getX() - getX());
      g.putDouble("Z", gate.getZ() - getZ());
      gateOffsets.add(g);
    }
    n.put("Gates", gateOffsets);
    // Each approach is ordered by row, starting with the two cells nearest its entrance.
    n.putLongArray("UpperApproach", layout.upper.stream().limit(4).mapToLong(BlockPos::asLong).toArray());
    n.putLongArray("LowerApproach", layout.lower.stream().limit(4).mapToLong(BlockPos::asLong).toArray());
    ListTag players = new ListTag();
    playerOffsets.forEach(
        (id, offset) -> {
          CompoundTag v = new CompoundTag();
          v.putUUID("Player", id);
          v.putDouble("X", offset.x);
          v.putDouble("Z", offset.z);
          players.add(v);
        });
    n.put("Players", players);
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
      readShared(n);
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
    if (gates != null)
      for (int i = 0; i < gates.length; i++) {
        Vec3 at = gatePosition(i);
        gates[i].setPos(at);
        boolean alongZ = gateFacing().getAxis() == net.minecraft.core.Direction.Axis.Z;
        gates[i].setBoundingBox(
            gatesInstalled && !gatesOpen
                ? new AABB(
                    at.x + (alongZ ? 0 : .375),
                    at.y,
                    at.z + (alongZ ? .375 : 0),
                    at.x + (alongZ ? 1 : .625),
                    at.y + 1.5,
                    at.z + (alongZ ? .625 : 1))
                : new AABB(at, at));
      }
  }

  @Override
  public void setPos(double x, double y, double z) {
    super.setPos(x, y, z);
    if (dataReady) refreshDeck();
  }

  @Override
  public void lerpTo(
      double x, double y, double z, float yaw, float pitch, int steps, boolean teleport) {
    // Advance the synchronized trajectory only in tick(), before passengers tick. A movement
    // packet between ticks must not move the deck alone: that gives its render interpolation
    // different previous/current heights from the rider's camera and makes the deck shake.
    setPos(x, entityData.get(MOTION).isEmpty() ? y : getY(), z);
  }

  @Override
  protected void addPassenger(Entity passenger) {
    super.addPassenger(passenger);
    // Passenger packets can arrive after the deck has already advanced this client tick.
    // Anchor immediately, so the first rendered riding frame uses the same trajectory.
    positionRider(passenger, Entity::setPos);
  }

  @Override
  protected void positionRider(Entity rider, MoveFunction move) {
    if (!hasPassenger(rider)) return;
    if (rider instanceof net.minecraft.world.entity.player.Player) {
      Vec3 offset = playerOffsets.getOrDefault(rider.getUUID(), Vec3.ZERO);
      move.accept(rider, getX() + offset.x, getY() + 1, getZ() + offset.z);
      alignRiderHistory(rider, offset.x, offset.z);
      rider.setDeltaMovement(Vec3.ZERO);
      rider.fallDistance = 0;
      return;
    }
    ListTag offsets = entityData.get(MOTION).getList("Offsets", Tag.TAG_COMPOUND);
    int slot = seats.getOrDefault(rider.getUUID(), Math.max(0, getPassengers().indexOf(rider)));
    if (slot >= offsets.size()) return;
    CompoundTag offset = offsets.getCompound(slot);
    move.accept(rider, getX() + offset.getDouble("X"), getY() + 1, getZ() + offset.getDouble("Z"));
    alignRiderHistory(rider, offset.getDouble("X"), offset.getDouble("Z"));
    rider.setDeltaMovement(Vec3.ZERO);
    rider.fallDistance = 0;
  }

  private void alignRiderHistory(Entity rider, double x, double z) {
    if (!level().isClientSide) return;
    // The camera interpolates xo/yo/zo, but entity rendering uses xOld/yOld/zOld.
    // Both rider histories must follow the deck's rendered history, including boarding frames.
    rider.xo = xOld + x;
    rider.yo = yOld + 1;
    rider.zo = zOld + z;
    rider.xOld = xOld + x;
    rider.yOld = yOld + 1;
    rider.zOld = zOld + z;
  }

  public void alignClientPassengers() {
    if (!level().isClientSide) return;
    // Passenger and position packets can run between world ticks. Reconcile the attachment
    // before the camera is calculated, without advancing the platform or changing its path.
    for (Entity passenger : getPassengers()) positionRider(passenger, Entity::setPos);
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
    return exitLandings(up, y).stream().anyMatch(p -> safe(p, null));
  }

  private List<BlockPos> landings(boolean up, int y) {
    return layout.landing(up, y);
  }

  private List<BlockPos> exitLandings(boolean up, int y) {
    List<BlockPos> result = new ArrayList<>(landings(up, y));
    if (!up) {
      for (BlockPos pos : landings(false, y - 1))
        if (level().hasChunkAt(pos.above(2))
            && level()
                .getBlockState(pos.above(2))
                .getCollisionShape(level(), pos.above(2))
                .isEmpty()) result.add(pos);
    }
    return result;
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
    return clearTravel(next, null);
  }

  private boolean clearTravel(double next, QuarryPlan repair) {
    // Include headroom and the complete six-cell swept deck. Never force a chunk.
    AABB sweep = getBoundingBox().minmax(layout.box(next)).expandTowards(0, 2, 0).deflate(.001);
    for (BlockPos p :
        BlockPos.betweenClosed(
            BlockPos.containing(sweep.minX, sweep.minY, sweep.minZ),
            BlockPos.containing(sweep.maxX, sweep.maxY, sweep.maxZ))) {
      if (!level().hasChunkAt(p)) return false;
      if (repair != null && (repair.plugs.contains(p.asLong())
          || !level().getFluidState(p).isEmpty() && level().getBlockState(p).getCollisionShape(level(), p).isEmpty())) continue;
      if (!level().getFluidState(p).isEmpty()) return false;
      if (!level().getBlockState(p).getCollisionShape(level(), p).isEmpty()) return false;
    }
    return true;
  }

  private void depart(boolean up) {
    if (project() != null && project().elevatorUpgrade) return;
    boolean approachBreach = false;
    if (!up) {
      Station site = station();
      if (site == null || site.mine == null || site.mine.quarry == null) return;
      int floor = layout.lowerFloor((ServerLevel) level(), site.mine.quarry);
      if (floor == Integer.MIN_VALUE || floor < lowerY()) {
        blockedReason = "Waiting for shaft excavation";
        if (floor != Integer.MIN_VALUE) QuarryElevatorAccess.requestExtension(site, layout, floor);
        return;
      }
      // Check the complete route before leaving, not just the next movement increment.
      if (!clearTravel(lowerY())) {
        // A repair crew can approach a flooded section. Actual movement still checks every
        // swept cell and stops on the dry side, within reach of the leaking wall.
        approachBreach = getPassengers().stream().anyMatch(e ->
            e instanceof Lumberton w && w.mining.repairRide(site))
            && clearTravel(lowerY(), site.mine.quarry);
        if (!approachBreach) {
          blockedReason = "Elevator shaft blocked";
          return;
        }
      }
    }
    if (up && !thresholdClear()) {
      blockedReason = "Clear elevator gate threshold";
      return;
    }
    double destination = up ? layout.top : lowerY();
    if (Math.abs(destination - getY()) < .01) {
      upper = up;
      dockedAt = level().getGameTime();
      exiting.addAll(seats.keySet());
      if (!up && gatesInstalled && !gatesOpen) {
        gatesOpen = true;
        level()
            .playSound(
                null,
                getX(),
                getY() + 1,
                getZ(),
                net.minecraft.sounds.SoundEvents.FENCE_GATE_OPEN,
                net.minecraft.sounds.SoundSource.BLOCKS,
                1,
                1);
      } else if (up) gatesOpen = false;
      departureAt = 0;
      publish();
      return;
    }
    if (!landingReady(up, (int) destination)) {
      blockedReason = "Elevator landing blocked";
      return;
    }
    var standingPlayers =
        level()
            .getEntitiesOfClass(
                net.minecraft.world.entity.player.Player.class,
                getBoundingBox().expandTowards(0, 2, 0))
            .stream()
            .filter(p -> !p.isSpectator() && !p.isPassenger() && supported(p))
            .toList();
    if (standingPlayers.size() + getPassengers().size() > 4) {
      blockedReason = "Elevator capacity: four riders";
      return;
    }
    for (var player : standingPlayers) {
      if (!player.isSpectator() && supported(player) && !player.isPassenger()) {
        playerOffsets.put(
            player.getUUID(), new Vec3(player.getX() - getX(), 0, player.getZ() - getZ()));
        if (!player.startRiding(this, true)) playerOffsets.remove(player.getUUID());
        else playerCalls.remove(player.getUUID());
      }
    }
    gatesOpen = false;
    maintenanceDescent = approachBreach;
    maintenanceWait = 0;
    departureAt = 0;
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
      setPos(getX(), clientHeight(), getZ());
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
      if (gatesInstalled)
        spawnAtLocation(
            new net.minecraft.world.item.ItemStack(
                net.minecraft.world.item.Items.OAK_FENCE_GATE, 2));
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
        if (maintenanceDescent && ++maintenanceWait >= 100 && clearTravel(layout.top)) {
          // Return the crew to storage if an obstruction or shortage persists.
          from = getY();
          to = layout.top;
          started = now;
          duration = Math.max(1, travelTicks(to - from));
          upper = true;
          maintenanceDescent = false;
        }
        publish();
        blockedReason = "Elevator travel blocked";
        return;
      }
      AABB sweptDeck = getBoundingBox().minmax(layout.box(y)).deflate(.0001);
      for (Entity occupant :
          level()
              .getEntities(
                  this,
                  sweptDeck,
                  e ->
                      e instanceof LivingEntity
                          && e.isAlive()
                          && !e.isSpectator()
                          && !hasPassenger(e))) {
        if (occupant instanceof Lumberton worker) recoverStranded(worker);
        if (occupant.getBoundingBox().intersects(sweptDeck)) {
          started++;
          publish();
          blockedReason = "Clear elevator shaft";
          return;
        }
      }
      setPos(getX(), y, getZ());
      maintenanceWait = 0;
      // Keep server positions attached even before vanilla reaches each passenger's tick.
      for (Entity passenger : getPassengers()) positionRider(passenger, Entity::setPos);
      if (now - started >= duration) {
        duration = 0;
        dockedAt = now;
        exiting.addAll(seats.keySet());
        if (!upper && gatesInstalled && !gatesOpen) {
          gatesOpen = true;
          level()
              .playSound(
                  null,
                  getX(),
                  getY() + 1,
                  getZ(),
                  net.minecraft.sounds.SoundEvents.FENCE_GATE_OPEN,
                  net.minecraft.sounds.SoundSource.BLOCKS,
                  1,
                  1);
        }
        for (Entity passenger : List.copyOf(getPassengers())) {
          if (!(passenger instanceof net.minecraft.world.entity.player.Player)) continue;
          positionRider(passenger, Entity::setPos);
          passenger.stopRiding();
          passenger.setDeltaMovement(Vec3.ZERO);
          passenger.fallDistance = 0;
          passenger.setOnGround(true);
        }
        playerOffsets.clear();
        publish();
      }
      return;
    }
    if (!orphan && p.elevatorUpgrade) {
      publish();
      return;
    }
    if (level().getGameTime() % 20 == 0) publish();
    playerCalls.entrySet().removeIf(e -> now - e.getValue().requestedAt > 400
        || !waitingPlayer(e.getKey(), e.getValue().upperDock));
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
          exitLandings(upper, (int) getY()).stream()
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
                  || w.elevatorExit == null
                      && !w.getBoundingBox().intersects(getBoundingBox().expandTowards(0, 2, 0)));
      if (!exiting.isEmpty()) {
        // Mining may lower the landing while this trip is in progress. Riders cannot
        // disembark into the old empty level; carry them to the new cleared stop.
        // A worker already walking off the deck must finish crossing first.
        if (!upper && getY() > lowerY() && !landingReady(false, (int) getY())
            && exiting.stream().allMatch(id -> getPassengers().stream().anyMatch(e -> e.getUUID().equals(id)))) {
          depart(false);
          if (moving()) exiting.clear();
        }
        return;
      }
      dockedAt = now;
    }
    // Finish disembarking before following a newly excavated lower stop.
    if (!upper && Math.abs(getY() - lowerY()) > .01) {
      depart(false);
      return;
    }
    boolean destinationUp = !upper;
    boolean waiting = calls.values().stream().anyMatch(c -> c.up == destinationUp);
    if (now - dockedAt < BOARD_TICKS || !boardingStarted.isEmpty()) return;
    if (orphan) {
      exiting.addAll(seats.keySet());
      return;
    }
    if (departureAt > 0) {
      if (now >= departureAt) depart(requestedUp);
      return;
    }
    if (!getPassengers().isEmpty()) {
      depart(destinationUp);
      return;
    }
    boolean aboard =
        level()
            .getEntitiesOfClass(
                net.minecraft.world.entity.player.Player.class,
                getBoundingBox().expandTowards(0, 2, 0))
            .stream()
            .anyMatch(this::supported);
    if (aboard || playerCalls.values().stream().anyMatch(call -> call.upperDock == upper)) return;
    if (!playerCalls.isEmpty()
        || (upper ? calls.values().stream().anyMatch(Call::up) : !waiting || now - dockedAt >= EMPTY_RETURN_TICKS))
      depart(destinationUp);
  }

  private boolean eligible(UUID id) {
    return ((ServerLevel) level()).getEntity(id) instanceof Lumberton w
        && w.isAlive()
        && !w.packing
        && w.job() == WorkerJob.QUARRYTON
        && Objects.equals(w.totemId, site);
  }

  boolean boarding(Lumberton worker) {
    return !moving()
        && boardingStarted.containsKey(worker.getUUID())
        && Math.abs(worker.getY() - getY() - 1) < .2;
  }

  boolean controlled(Lumberton worker) {
    return worker.getVehicle() == this
        || boarding(worker)
        || !moving()
            && exiting.contains(worker.getUUID())
            && worker.elevatorExit != null
            && Math.abs(worker.getY() - getY() - 1) < .2;
  }

  boolean recoverStranded(Lumberton worker) {
    if (layout == null
        || !eligible(worker.getUUID())
        || controlled(worker)
        || !layout.column(worker.blockPosition())
        || worker.getY() > layout.top + 2
        || worker.getY() < lowerY() - 1.2) return false;
    // Never lift a miner through the shaft. Only repair a trapped position beside a dock
    // by moving to nearby verified solid ground, preserving the job and every item.
    QuarryElevatorAccess.stopMotion(worker);
    List<BlockPos> candidates = new ArrayList<>();
    candidates.addAll(landings(false, lowerY()));
    candidates.addAll(landings(true, layout.top));
    candidates.sort(
        Comparator.comparingDouble(p -> worker.distanceToSqr(Vec3.atBottomCenterOf(p))));
    for (BlockPos pos : candidates) {
      Vec3 point = Vec3.atBottomCenterOf(pos);
      if (Math.abs(point.y - worker.getY()) > 1.2
          || point.subtract(worker.position()).horizontalDistanceSqr() > 25
          || !safe(pos, worker)
          || !level()
              .getEntities(
                  worker,
                  worker.getDimensions(worker.getPose()).makeBoundingBox(point),
                  e -> e instanceof LivingEntity)
              .isEmpty()) continue;
      worker.elevatorExit = null;
      calls.remove(worker.getUUID());
      seats.remove(worker.getUUID());
      boardingStarted.remove(worker.getUUID());
      retryBoarding.remove(worker.getUUID());
      exiting.remove(worker.getUUID());
      worker.resetWorkPath();
      worker.teleportTo(point.x, point.y, point.z);
      worker.setDeltaMovement(Vec3.ZERO);
      worker.setNoGravity(false);
      worker.setOnGround(true);
      worker.fallDistance = 0;
      worker.state("Moved clear of elevator shaft");
      publish();
      return true;
    }
    worker.state("Elevator recovery: clear the solid landing");
    return true;
  }

  /**
   * Returns true while a physical visit is still required. Called by mining and lifecycle trips.
   */
  public boolean travel(Lumberton w, boolean up) {
    Station site = station();
    if (up && site != null && site.mine != null && site.mine.quarry != null
        && !site.mine.quarry.needsRideUp(site.mine, w)) {
      // Hills outside the fenced pit can be lower than the upper dock.
      cancelBoarding(w);
      return false;
    }
    if (project() != null && project().elevatorUpgrade) {
      QuarryElevatorAccess.stopMotion(w);
      w.state("Waiting for Builder elevator upgrade");
      return true;
    }
    if (w.getVehicle() == this || w.elevatorExit != null) return true;
    if (layout == null) return true;
    if (!up
        && !layout.column(w.blockPosition())
        && station() != null
        && station().mine != null
        && station().mine.quarry.contains(w.blockPosition())
        && (w.getY() >= station().mine.quarry.y() - .2
            || w.getY() >= lowerY() + 1 - .2
                && MiningRules.supported((ServerLevel) level(), w.blockPosition()))
        && (w.getY() <= station().mine.quarry.y() + 1.2 || station().mine.quarry.hasRefills())) {
      // Cut and uncut work surfaces are valid. A lower, supported landing is also valid
      // when terrain was cleared ahead of the saved layer; resume checking those cells
      // instead of sending a miner already in the pit back to the upper boarding queue.
      cancelBoarding(w);
      return false;
    }
    // A return can interrupt mining just after both entrance cells were lowered.
    // Finish the existing access job before trying to board at its obsolete height.
    if (up && station() != null && station().mine != null) {
      int floor = layout.lowerFloor((ServerLevel) level(), station().mine.quarry);
      if (floor != Integer.MIN_VALUE
          && floor < lowerY()
          && !QuarryElevatorAccess.extend(w, station(), true)) return true;
    }
    int origin = up ? lowerY() : layout.top;
    if (seats.containsKey(w.getUUID()) && Math.abs(w.getY() - origin - 1) > .2) cancelBoarding(w);
    // Queue cells farther from the platform can still contain this layer's unmined blocks.
    // Use clear, supported landings and retry as miners move, without entering the shaft.
    int nextSeat = seats.getOrDefault(w.getUUID(), -1);
    if (nextSeat < 0) {
      nextSeat = 0;
      while (seats.containsValue(nextSeat) && nextSeat < layout.seats.size() - 1) nextSeat++;
    }
    Vec3 nextStanding = Vec3.atBottomCenterOf(layout.seats.get(nextSeat).atY(origin + 1));
    // A clear queue-to-deck approach remains usable during shared traffic. If terrain
    // intervenes, commit the approach to the actual entrance rather than a rear queue cell.
    List<BlockPos> waiting = landings(!up, origin);
    if (!clearBoardingPath(w, nextStanding)) waiting = waiting.subList(0, 2);
    if (!seats.containsKey(w.getUUID()))
      waiting = waiting.stream().filter(p -> safe(p, w)).toList();
    if (waiting.isEmpty()) {
      QuarryElevatorAccess.stopMotion(w);
      w.state("Waiting for clear elevator landing");
      return true;
    }
    BlockPos wait =
        waiting.stream()
            .min(Comparator.comparingDouble(p -> w.distanceToSqr(Vec3.atBottomCenterOf(p))))
            .orElseThrow();
    if (calls.containsKey(w.getUUID())) calls.put(w.getUUID(), new Call(up, level().getGameTime()));
    if (!seats.containsKey(w.getUUID())
        && !approachLanding(w, wait, "Walking to quarry elevator")) {
      return true;
    }
    calls.put(w.getUUID(), new Call(up, level().getGameTime()));
    if (moving()
        || departureAt > 0
        || upper == up
        || !exiting.isEmpty()
        || retryBoarding.getOrDefault(w.getUUID(), 0L) > level().getGameTime()
        || !seats.containsKey(w.getUUID()) && seats.size() >= 4) {
      QuarryElevatorAccess.stopMotion(w);
      w.state("Waiting for quarry elevator");
      return true;
    }
    int slot = seats.getOrDefault(w.getUUID(), -1);
    if (slot < 0) {
      slot = 0;
      while (seats.containsValue(slot)) slot++;
    }
    Vec3 standing = Vec3.atBottomCenterOf(layout.seats.get(slot).atY(origin + 1));
    if (!layout.column(w.blockPosition()) && !clearBoardingPath(w, standing)) {
      if (seats.remove(w.getUUID()) != null) {
        boardingStarted.remove(w.getUUID());
        publish();
      }
      // Nearby queue cells are not boarding positions when uncut terrain is in the way.
      var entrances = landings(!up, origin).subList(0, 2);
      BlockPos entry =
          entrances.stream()
              .filter(p -> safe(p, w))
              .min(Comparator.comparingDouble(p -> w.distanceToSqr(Vec3.atBottomCenterOf(p))))
              .orElse(null);
      if (entry != null) approachLanding(w, entry, "Walking to elevator entrance");
      else {
        QuarryElevatorAccess.stopMotion(w);
        w.state("Elevator entrance blocked");
      }
      return true;
    }
    if (!seats.containsKey(w.getUUID())) {
      seats.put(w.getUUID(), slot);
      boardingStarted.put(w.getUUID(), level().getGameTime());
      publish();
    }
    QuarryElevatorAccess.stopMotion(w);
    Vec3 delta = standing.subtract(w.position());
    if (delta.lengthSqr() > .015) {
      w.setNoGravity(false);
      QuarryElevatorAccess.step(w, this, delta.normalize().scale(Math.min(.12, delta.length())));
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

  private void cancelBoarding(Lumberton worker) {
    calls.remove(worker.getUUID());
    boardingStarted.remove(worker.getUUID());
    if (seats.remove(worker.getUUID()) != null) publish();
  }

  private boolean clearBoardingPath(Lumberton worker, Vec3 destination) {
    Vec3 delta = destination.subtract(worker.position());
    int steps = Math.max(1, (int) Math.ceil(delta.length() / .2));
    // Sweep the body along the route, not the entire diagonal bounding rectangle.
    for (int i = 0; i < steps; i++) {
      AABB segment =
          worker
              .getBoundingBox()
              .move(delta.scale((double) i / steps))
              .expandTowards(delta.scale(1.0 / steps))
              .deflate(.001);
      if (level().getBlockCollisions(worker, segment).iterator().hasNext()) return false;
    }
    return true;
  }

  boolean approachLanding(Lumberton worker, BlockPos landing, String activity) {
    Vec3 point = Vec3.atBottomCenterOf(landing);
    Vec3 delta = point.subtract(worker.position());
    if (Math.abs(delta.y) <= .2 && delta.horizontalDistanceSqr() <= .0025) return true;
    // Finish a short step outside the well, including a one-block drop. Preserve gravity.
    Vec3 horizontal = new Vec3(delta.x, 0, delta.z);
    if (delta.y >= -1.05
        && delta.y <= .2
        && delta.horizontalDistanceSqr() < 2.25
        && clearBoardingPath(worker, worker.position().add(horizontal))) {
      worker.getNavigation().stop();
      ((WorkerMoveControl) worker.getMoveControl()).stop();
      worker.setNoGravity(false);
      worker.setDeltaMovement(0, worker.getDeltaMovement().y, 0);
      if (horizontal.lengthSqr() > .0001)
        worker.move(
            net.minecraft.world.entity.MoverType.SELF,
            horizontal.normalize().scale(Math.min(.1, horizontal.length())));
      worker.state(activity);
    } else WorkerMovement.walk(worker, landing, activity);
    return false;
  }

  private void readShared(CompoundTag n) {
    upper = n.getBoolean("Upper");
    gatesInstalled = n.getBoolean("GatesInstalled");
    gatesOpen = n.getBoolean("GatesOpen");
    departureAt = n.getLong("Departure");
    playerOffsets.clear();
    for (Tag t : n.getList("Players", Tag.TAG_COMPOUND)) {
      CompoundTag c = (CompoundTag) t;
      playerOffsets.put(c.getUUID("Player"), new Vec3(c.getDouble("X"), 0, c.getDouble("Z")));
    }
  }

  public boolean gatesInstalled() {
    return gatesInstalled;
  }

  public boolean gatesOpen() {
    return gatesOpen;
  }

  public net.minecraft.core.Direction gateFacing() {
    return net.minecraft.core.Direction.from2DDataValue(
        entityData.get(MOTION).getInt("GateFacing"));
  }

  public Vec3 gatePosition(int index) {
    CompoundTag c = entityData.get(MOTION).getList("Gates", Tag.TAG_COMPOUND).getCompound(index);
    return new Vec3(getX() + c.getDouble("X"), getY() + 1, getZ() + c.getDouble("Z"));
  }

  boolean thresholdClear() {
    for (int i = 0; i < 2; i++) {
      Vec3 at = gatePosition(i);
      if (!level()
          .getEntities(
              this,
              new AABB(at.x, at.y, at.z, at.x + 1, at.y + 1.8, at.z + 1),
              e -> e instanceof LivingEntity && e.isAlive() && !e.isSpectator())
          .isEmpty()) return false;
    }
    return true;
  }

  public boolean supported(Entity player) {
    AABB b = getBoundingBox(), p = player.getBoundingBox();
    return player.isAlive()
        && p.maxX > b.minX + .01
        && p.minX < b.maxX - .01
        && p.maxZ > b.minZ + .01
        && p.minZ < b.maxZ - .01
        && Math.abs(p.minY - b.maxY) < .15;
  }

  private boolean inCallZone(Entity player, boolean upperDock) {
    BlockPos feet = player.blockPosition();
    if (Math.abs(player.getY() - feet.getY()) >= .2 || !upperDock && feet.getY() != lowerY() + 1)
      return false;
    for (long packed : entityData.get(MOTION).getLongArray(upperDock ? "UpperApproach" : "LowerApproach")) {
      BlockPos cell = BlockPos.of(packed);
      if (feet.getX() == cell.getX() && feet.getZ() == cell.getZ()
          && (!upperDock || feet.getY() == cell.getY())) return true;
    }
    return false;
  }

  private boolean waitingPlayer(UUID id, boolean upperDock) {
    Entity e = ((ServerLevel) level()).getEntity(id);
    return e instanceof net.minecraft.world.entity.player.Player p
        && p.isAlive()
        && !p.isSpectator()
        && (inCallZone(p, upperDock) || upper == upperDock && supported(p));
  }

  /** 0 none, 1 call, 2 lower, 3 raise, 4 committed departure. */
  public int playerAction(net.minecraft.world.entity.player.Player player) {
    if (player.isSpectator() || !gatesInstalled) return 0;
    if ((supported(player) || player.getVehicle() == this) && (moving() || departureAt > 0))
      return 4;
    if (!moving() && supported(player)) return upper ? 2 : 3;
    if (!atUpper() && inCallZone(player, true)) return 1;
    return !atLower() && inCallZone(player, false) ? 1 : 0;
  }

  public void request(net.minecraft.server.level.ServerPlayer player) {
    if (project() == null || project().elevatorUpgrade) return;
    int action = playerAction(player);
    if (action == 1) {
      boolean upperDock = inCallZone(player, true);
      PlayerCall previous = playerCalls.get(player.getUUID());
      if (previous == null || previous.upperDock != upperDock)
        playerCalls.put(player.getUUID(), new PlayerCall(upperDock, level().getGameTime()));
    } else if ((action == 2 || action == 3) && departureAt == 0) {
      requestedUp = action == 3;
      departureAt = level().getGameTime() + 20;
      playerCalls.remove(player.getUUID());
      publish();
    }
  }

  /** Existing paid deck stays parked during the one-time Builder upgrade. */
  public boolean installGates() {
    if (gatesInstalled) return true;
    if (moving() || !atUpper() || !getPassengers().isEmpty()) return false;
    for (BlockPos p : layout.gates)
      if (!level().getBlockState(p).is(Blocks.OAK_FENCE_GATE)) return false;
    gatesInstalled = true;
    gatesOpen = false;
    for (BlockPos p : layout.gates) level().setBlock(p, Blocks.AIR.defaultBlockState(), 3);
    publish();
    return true;
  }

  public boolean parkForUpgrade() {
    if (!getPassengers().isEmpty()) return false;
    if (atUpper()) return true;
    // Upgrade runs after the one-time worker recall. Move only through a verified clear shaft.
    if (layout == null || !clearTravel(layout.top)) return false;
    duration = 0;
    from = to = layout.top;
    upper = true;
    gatesOpen = false;
    departureAt = 0;
    setPos(layout.center(layout.top));
    publish();
    return true;
  }

  @Override
  protected void addAdditionalSaveData(CompoundTag n) {
    n.putBoolean("MaintenanceDescent", maintenanceDescent);
    if (anchor != null) n.putLong("Anchor", anchor.asLong());
    if (front != null) n.putInt("Facing", front.get2DDataValue());
    n.putInt("Lower", lastLower);
    if (site != null) n.putUUID("Site", site);
    n.put("Motion", entityData.get(MOTION).copy());
    n.putInt("Elapsed", duration == 0 ? 0 : (int) Math.max(0, level().getGameTime() - started));
    n.putBoolean("Upper", upper);
    n.putLong("DepartureAt", departureAt);
    n.putBoolean("RequestedUp", requestedUp);
    ListTag waitingPlayers = new ListTag();
    playerCalls.forEach(
        (id, call) -> {
          CompoundTag c = new CompoundTag();
          c.putUUID("Player", id);
          c.putBoolean("UpperDock", call.upperDock);
          c.putLong("At", call.requestedAt);
          waitingPlayers.add(c);
        });
    n.put("PlayerCalls", waitingPlayers);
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
    maintenanceDescent = n.getBoolean("MaintenanceDescent");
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
    readShared(m);
    departureAt = n.getLong("DepartureAt");
    requestedUp = n.getBoolean("RequestedUp");
    for (Tag t : n.getList("PlayerCalls", Tag.TAG_COMPOUND)) {
      CompoundTag c = (CompoundTag) t;
      // Older saves only had calls from the lower landing.
      playerCalls.put(c.getUUID("Player"), new PlayerCall(c.getBoolean("UpperDock"), c.getLong("At")));
    }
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
