package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;

/** Bounded, loaded-only doorway search, including ordinary player-built houses. */
public final class ShelterFinder {
  public record Place(BlockPos door, BlockPos inside) {}

  private final Lumberton worker;
  private BlockPos origin;
  private final List<BlockPos> scan = new ArrayList<>();
  private int cursor;
  private boolean emergencyScan;

  void restart() { release(); origin = null; }
  private static final Map<Lumberton, Place> claimed = new WeakHashMap<>();
  private final Map<BlockPos, Long> rejected = new HashMap<>();

  public void release() { claimed.remove(worker); }

  public void reject(Place place) {
    release();
    rejected.put(place.door(), worker.level().getGameTime() + 200);
    origin = null;
  }


  public ShelterFinder(Lumberton worker) {
    this.worker = worker;
  }

  public boolean valid(Place place) {
    var level = worker.level();
    return level.hasChunkAt(place.door)
        && DoorBlock.isWoodenDoor(level, place.door)
        && WorkerMovement.standingPoint(worker, place.inside) != null
        && enclosed(worker, place.inside);
  }

  /** An outside attacker does not invalidate shelter behind a closed door. */
  public Mob intruder(Place place) {
    Vec3 inside = Vec3.atBottomCenterOf(place.inside()).add(0, worker.getEyeHeight(), 0);
    Vec3 doorway = Vec3.atBottomCenterOf(place.door());
    Direction.Axis axis = worker.level().getBlockState(place.door()).getValue(DoorBlock.FACING).getAxis();
    double side = axis == Direction.Axis.X ? inside.x - doorway.x : inside.z - doorway.z;
    for (Mob mob : worker.level().getEntitiesOfClass(Mob.class, new AABB(place.inside()).inflate(8, 3, 8),
        m -> m.isAlive() && !(m instanceof Lumberton)
            && (m.getTarget() instanceof Lumberton
                || m == worker.getLastHurtByMob() && worker.tickCount-worker.getLastHurtByMobTimestamp()<100
                || Threats.supported(m) && HostileWorkerAI.aggressive(m, worker)))) {
      double other = axis == Direction.Axis.X ? mob.getX() - doorway.x : mob.getZ() - doorway.z;
      if (side * other <= 0 || !enclosed(worker, mob.blockPosition())) continue;
      if (worker.level().clip(new ClipContext(inside, mob.getEyePosition(), ClipContext.Block.COLLIDER,
          ClipContext.Fluid.NONE, worker)).getType() == HitResult.Type.MISS) return mob;
    }
    return null;
  }

  public Place find() {
    return find(false);
  }

  public Place find(boolean emergency) {
    ServerLevel level = (ServerLevel) worker.level();
    // Ground navigation cannot evaluate routes during the initial falling/spawn tick.
    // Keep the search cursor at the nearest doors until routes can actually be tested,
    // rather than skipping them and committing to a much more distant building.
    if (!worker.onGround() && !worker.isInWater() && !worker.isPassenger()) return null;
    if (origin == null || emergencyScan != emergency || origin.distSqr(worker.blockPosition()) > 64) {
      emergencyScan = emergency;
      origin = worker.blockPosition();
      cursor = 0;
      scan.clear();
      // Prefer known nearby doors; the worksite need not belong to this worker's profession.
      for (BuildingProject project : WorldData.get(level).buildings.values())
        if (project.ready && project.anchor.distSqr(origin) <= 160 * 160
            && (!emergency || Objects.equals(project.home, worker.homeId) && Objects.equals(project.owner, worker.owner)))
          for (var cell : project.template(level).cells)
            if (cell.state().getBlock() instanceof DoorBlock
                && cell.state().getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER)
              scan.add(project.template(level).world(project.anchor, project.front, cell.local()));
      scan.sort(Comparator.comparingDouble(origin::distSqr));
      int preferred = emergency ? scan.size() : 0;
      if (worker.home != null && level.hasChunkAt(worker.home))
        for (BlockPos p : BlockPos.betweenClosed(worker.home.offset(-8, -2, -8), worker.home.offset(8, 3, 8)))
          if (level.hasChunkAt(p) && DoorBlock.isWoodenDoor(level, p)) scan.add(p.immutable());
      // Near doors first. Scan at most 256 cells per call, sharing the global work budget.
      for (int radius = 0; radius <= 16; radius++)
        for (int x = -radius; x <= radius; x++)
          for (int z = -radius; z <= radius; z++) {
            if (Math.max(Math.abs(x), Math.abs(z)) != radius) continue;
            for (int y = -4; y <= 4; y++) scan.add(origin.offset(x, y, z));
          }
      scan.subList(preferred, scan.size()).sort(Comparator.comparingDouble(origin::distSqr));
    }
    int checked = 0;
    while (cursor < scan.size() && checked++ < 256) {
      if (!WorldEvents.budget(1)) return null;
      BlockPos door = scan.get(cursor++);
      if (!level.hasChunkAt(door) || !DoorBlock.isWoodenDoor(level, door)
          || rejected.getOrDefault(door, 0L) > level.getGameTime()) continue;
      var state = level.getBlockState(door);
      if (state.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER) continue;
      Direction facing = state.getValue(DoorBlock.FACING);
      List<BlockPos> insidePoints = new ArrayList<>();
      for (Direction side : List.of(facing, facing.getOpposite()))
        for (int distance = 2; distance <= 4; distance++)
          for (int offset : new int[] {0, -1, 1, -2, 2})
            insidePoints.add(door.relative(side, distance).relative(side.getClockWise(), offset));
      insidePoints.sort(Comparator.comparingDouble(p -> worker.distanceToSqr(Vec3.atCenterOf(p))));
      for (BlockPos inside : insidePoints) {
        Vec3 point = WorkerMovement.standingPoint(worker, inside);
        if (point == null || !enclosed(worker, inside)) continue;
        Place place = new Place(door, inside);
        if (intruder(place) != null) {
          rejected.put(door, level.getGameTime() + 200);
          break;
        }
        if (claimed.entrySet().stream().anyMatch(e -> e.getKey() != worker
            && e.getKey().isAlive() && e.getKey().level() == level && e.getKey().threats.escaping
            && e.getValue().inside().distSqr(inside) < 2)) continue;
        if (!level.getEntitiesOfClass(Lumberton.class,
                worker.getDimensions(worker.getPose()).makeBoundingBox(point).inflate(.1),
                other -> other != worker && other.isAlive()).isEmpty()) continue;
        if (!WorldEvents.pathBudget()) { cursor--; return null; }
        var path = worker.getNavigation().createPath(inside, 0);
        if (path != null && (path.canReach()
            || !emergency && worker.position().distanceToSqr(point) > 16 * 16
                && WorkerMovement.advances(worker, path, inside))) {
          claimed.put(worker, place);
          return place;
        }
      }
    }
    if (cursor >= scan.size()) {
      cursor = 0;
    }
    return null;
  }

  static boolean enclosed(Lumberton worker, BlockPos inside) {
    var level = worker.level();
    boolean roof = false;
    int height = (int) Math.ceil(worker.getDimensions(worker.getPose()).height);
    for (int y = height; y <= 6; y++) {
      BlockPos at = inside.above(y);
      if (!level.hasChunkAt(at)) return false;
      var roofState = level.getBlockState(at);
      // Top slabs also provide a roof; their underside is inside the block, so the
      // full-block DOWN-face support test incorrectly classifies them as open sky.
      if (!roofState.is(net.minecraft.tags.BlockTags.LEAVES)
          && roofState.getCollisionShape(level, at).toAabbs().stream().anyMatch(box ->
              box.minX <= 0 && box.maxX >= 1 && box.minZ <= 0 && box.maxZ >= 1)) {
        roof = true;
        break;
      }
    }
    if (!roof) return false;
    int walls = 0;
    for (Direction direction : Direction.Plane.HORIZONTAL)
      for (int distance = 1; distance <= 8; distance++) {
        BlockPos at = inside.above().relative(direction, distance);
        if (!level.hasChunkAt(at)) break;
        if (!level.getBlockState(at).is(net.minecraft.tags.BlockTags.LEAVES)
            && !level.getBlockState(at).getCollisionShape(level, at).isEmpty()) {
          walls++;
          break;
        }
      }
    return walls >= 3;
  }
}
