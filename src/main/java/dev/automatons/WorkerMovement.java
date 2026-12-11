package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Arrival at a floor position, rather than the longer reach used for block work. */
public final class WorkerMovement {
  private static final Map<Lumberton, Journey> journeys = new WeakHashMap<>();

  private static final class Journey {
    BlockPos target;
    Vec3 progress;
    long movedAt, retry;
  }

  /** Bounded partial paths are useful on long trips, but never count as arrival. */
  static boolean advances(
      Lumberton worker, net.minecraft.world.level.pathfinder.Path path, BlockPos target) {
    if (path == null || path.getEndNode() == null) return false;
    if (path.canReach()) return true;
    Vec3 end = Vec3.atBottomCenterOf(path.getEndNode().asBlockPos());
    Vec3 goal = Vec3.atBottomCenterOf(target);
    return path.getNodeCount() > 1
        && worker.position().distanceToSqr(end) > 1
        && end.distanceToSqr(goal) + 4 < worker.position().distanceToSqr(goal);
  }

  /** Dirt paths have a real floor one sixteenth below the authored standing level. */
  public static Vec3 standingPoint(Lumberton worker, BlockPos feet) {
    if (QuarryAccess.forbiddenFeet(worker, feet)) return null;
    var level = worker.level();
    if (!level.hasChunkAt(feet)
        || !level.hasChunkAt(feet.below())
        || !level.getFluidState(feet).isEmpty()) return null;
    var floor = level.getBlockState(feet.below());
    var shape = floor.getCollisionShape(level, feet.below());
    if (shape.isEmpty() || !level.getFluidState(feet.below()).isEmpty()) return null;
    double top =
        shape.toAabbs().stream()
            // A stair's upper tread supports only part of the foot area. Requiring one
            // box to cover the entire area chooses the lower tread inside the riser.
            .filter(box -> box.minX < .8 && box.maxX > .2 && box.minZ < .8 && box.maxZ > .2)
            .mapToDouble(box -> box.maxY)
            .max()
            .orElse(0);
    if (top <= 0 || top > 1) return null;
    Vec3 point = new Vec3(feet.getX() + .5, feet.getY() - 1 + top, feet.getZ() + .5);
    return level.noCollision(
            worker,
            worker.getDimensions(worker.getPose()).makeBoundingBox(point))
        ? point
        : null;
  }

  public static boolean walk(Lumberton worker, BlockPos feet, String activity) {
    if(worker.scooter.offer(feet))return false;
    if (QuarryAccess.forbiddenFeet(worker, feet)) { QuarryAccess.stop(worker); return false; }
    if (worker.isGuard() && worker.guarding.forbidden(feet)) return false;
    if (!worker.isGuard() && worker.worksiteAccess.travel(feet)) return false;
    if (PathTravel.follow(worker, feet, activity)) return false;
    return walkGround(worker, feet, activity);
  }

  static boolean walkGround(Lumberton worker, BlockPos feet, String activity) {
    if (QuarryAccess.forbiddenFeet(worker, feet)) { QuarryAccess.stop(worker); return false; }
    if (!(worker.level() instanceof ServerLevel level) || worker.operating() == 0) return false;
    worker.state(activity);
    Vec3 actual = standingPoint(worker, feet);
    Vec3 point = actual == null ? Vec3.atBottomCenterOf(feet) : actual;
    if (actual != null && worker.position().distanceToSqr(point) < .49) {
      worker.getNavigation().stop();
      ((WorkerMoveControl) worker.getMoveControl()).stop();
      journeys.remove(worker);
      return true;
    }
    if (!level.hasChunkAt(feet)) {
      worker.state("Destination unloaded");
      return false;
    }
    if (worker.isGuard() && worker.guarding.recovery.tick(feet)) return false;
    // Vanilla navigation may finish just outside this interaction's arrival tolerance.
    // Finish the short, level, collision-free approach through ordinary MoveControl.
    Vec3 remaining = point.subtract(worker.position());
    if (worker.getNavigation().isDone()
        && remaining.lengthSqr() < 2.25
        && Math.abs(remaining.y) < .2
        && actual != null
        && LumbertonNavigation.dryShortcut(worker, point)
        && !level
            .getBlockCollisions(worker, worker.getBoundingBox().expandTowards(remaining))
            .iterator()
            .hasNext()) {
      ((WorkerMoveControl) worker.getMoveControl()).approach(point);
      return false;
    }
    long now = level.getGameTime();
    Journey journey = journeys.computeIfAbsent(worker, w -> new Journey());
    if (!feet.equals(journey.target)) worker.getNavigation().stop();
    if (!feet.equals(journey.target)
        || journey.progress == null
        || worker.position().distanceToSqr(journey.progress) > .25) {
      if (!feet.equals(journey.target)) journey.retry = 0;
      journey.target = feet;
      journey.progress = worker.position();
      journey.movedAt = now;
    }
    // Leave a progressing route alone; retry completed segments and stalled routes promptly.
    if (!worker.getNavigation().isDone() && now - journey.movedAt < 40) return false;
    if (now < journey.retry) return false;
    if (!WorldEvents.pathBudget()) return false;
    journey.retry = now + 20;
    var path = worker.getNavigation().createPath(feet, 0);
    if (advances(worker, path, feet)) worker.getNavigation().moveTo(path, 1);
    else if (now - journey.movedAt >= 100)
      worker.blocked(
          feet,
          "Cannot reach walking destination",
          "No movement for five seconds. Worker at "
              + worker.blockPosition().toShortString()
              + ". Provide a supported route with enough headroom; they will retry automatically.");
    else worker.state("Waiting for clear access");
    return false;
  }

  /** Wait beside the assigned construction, clear of its footprint and doorway. */
  public static void waitOutside(Lumberton worker, Station site, String message) {
    var level = (ServerLevel) worker.level();
    var project = site.project();
    if (project == null) {
      worker.getNavigation().stop();
      ((WorkerMoveControl) worker.getMoveControl()).stop();
      worker.state(message);
      return;
    }
    var bounds = project.bounds(level);
    int preferred = Math.floorMod(worker.getUUID().hashCode(), 4);
    List<BlockPos> candidates = new ArrayList<>();
    for (int edge = 0; edge < 4; edge++) {
      int side = (preferred + edge) % 4;
      for (int offset = 2; offset < 12; offset += 2) {
        BlockPos p = switch (side) {
          case 0 -> new BlockPos((int) bounds.minX - 2, project.anchor.getY(), (int) bounds.minZ + offset);
          case 1 -> new BlockPos((int) bounds.maxX + 1, project.anchor.getY(), (int) bounds.minZ + offset);
          case 2 -> new BlockPos((int) bounds.minX + offset, project.anchor.getY(), (int) bounds.minZ - 2);
          default -> new BlockPos((int) bounds.minX + offset, project.anchor.getY(), (int) bounds.maxZ + 1);
        };
        for (int dy : new int[] {0, 1, -1, 2, -2})
          if (standingPoint(worker, p.above(dy)) != null) { candidates.add(p.above(dy)); break; }
      }
    }
    if (candidates.isEmpty()) {
      worker.getNavigation().stop(); worker.state(message); return;
    }
    // Stable personal preference prevents every worker from selecting the same corner.
    walk(worker, candidates.get(Math.floorMod(worker.getUUID().hashCode(), Math.min(5, candidates.size()))), message);
  }
}
