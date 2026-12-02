package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The excavation and its shaft are Quarryton-only, at every depth and in every work state. */
public final class QuarryAccess {
  private record Region(BlockPos anchor, Direction front, long generation, AABB pit, AABB shaft, AABB approach) {}
  private static final class Cache {
    long tick = Long.MIN_VALUE;
    long revision = Long.MIN_VALUE;
    int projects = -1;
    Map<UUID, Region> regions = Map.of();
  }
  private static final Map<ServerLevel, Cache> caches = new WeakHashMap<>();
  private static final Map<Lumberton, Long> recoveryRetries = new WeakHashMap<>();

  private static Collection<Region> regions(ServerLevel level) {
    Cache cache = caches.computeIfAbsent(level, l -> new Cache());
    var data = WorldData.get(level);
    var projects = data.buildings;
    if (cache.tick == level.getGameTime() && cache.projects == projects.size()
        && cache.revision == data.buildingsRevision)
      return cache.regions.values();
    Map<UUID, Region> next = new HashMap<>();
    for (var project : projects.values()) {
      if (project.purpose != WorksitePurpose.QUARRY || project.anchor == null) continue;
      Region region = cache.regions.get(project.id);
      if (region == null || !region.anchor.equals(project.anchor) || region.front != project.front
          || region.generation != project.generation) {
        SiteLayout layout = new SiteLayout(project, level);
        region = new Region(project.anchor, project.front, project.generation,
            layout.quarry(), project.template(level).worksite().has("elevator")
                ? new QuarryElevatorLayout(project, level).deck : new AABB(layout.shaft()), layout.quarryApproach());
      }
      next.put(project.id, region);
    }
    cache.regions = next;
    cache.projects = projects.size();
    cache.revision = data.buildingsRevision;
    cache.tick = level.getGameTime();
    return next.values();
  }

  private static boolean overlaps(AABB a, AABB b) {
    return a.maxX > b.minX && a.minX < b.maxX && a.maxZ > b.minZ && a.minZ < b.maxZ;
  }

  public static boolean forbidden(Lumberton worker, AABB body) {
    if (worker.job() == WorkerJob.QUARRYTON || !(worker.level() instanceof ServerLevel level))
      return false;
    for (Region region : regions(level))
      if (overlaps(body, region.pit) || overlaps(body, region.shaft) || overlaps(body, region.approach)) return true;
    return false;
  }

  public static boolean forbiddenFeet(Lumberton worker, BlockPos feet) {
    return forbidden(worker, worker.getDimensions(Pose.STANDING)
        .makeBoundingBox(Vec3.atBottomCenterOf(feet)));
  }

  public static boolean forbiddenNode(Lumberton worker, BlockPos node) {
    // Vanilla wide-mob path nodes use the center of the multi-block footprint.
    double offset = (int) (worker.getBbWidth() + 1) * .5;
    return forbidden(worker, worker.getDimensions(Pose.STANDING).makeBoundingBox(
        new Vec3(node.getX() + offset, node.getY(), node.getZ() + offset)));
  }

  /** Swept collision also covers short direct approaches, knockback and old cached paths. */
  public static Vec3 clip(Lumberton worker, Vec3 movement) {
    if (worker.job() == WorkerJob.QUARRYTON || !(worker.level() instanceof ServerLevel level)
        || movement.horizontalDistanceSqr() == 0) return movement;
    double fraction = 1;
    AABB body = worker.getBoundingBox();
    for (Region region : regions(level)) {
      fraction = Math.min(fraction, entry(body, movement, region.pit));
      fraction = Math.min(fraction, entry(body, movement, region.shaft));
      fraction = Math.min(fraction, entry(body, movement, region.approach));
    }
    return fraction == 1 ? movement : new Vec3(movement.x * fraction, movement.y, movement.z * fraction);
  }

  private static double entry(AABB body, Vec3 delta, AABB zone) {
    // Legacy occupants are recovered separately; do not obstruct their outward movement.
    if (overlaps(body, zone)) return 1;
    double enter = Double.NEGATIVE_INFINITY, leave = Double.POSITIVE_INFINITY;
    if (delta.x == 0) {
      if (body.maxX <= zone.minX || body.minX >= zone.maxX) return 1;
    } else {
      double a = (zone.minX - body.maxX) / delta.x, b = (zone.maxX - body.minX) / delta.x;
      enter = Math.max(enter, Math.min(a, b)); leave = Math.min(leave, Math.max(a, b));
    }
    if (delta.z == 0) {
      if (body.maxZ <= zone.minZ || body.minZ >= zone.maxZ) return 1;
    } else {
      double a = (zone.minZ - body.maxZ) / delta.z, b = (zone.maxZ - body.minZ) / delta.z;
      enter = Math.max(enter, Math.min(a, b)); leave = Math.min(leave, Math.max(a, b));
    }
    if (leave <= 0 || enter >= leave || enter >= 1) return 1;
    return Math.max(0, enter - 1.0e-6);
  }

  public static void stop(Lumberton worker) {
    worker.getNavigation().stop();
    ((WorkerMoveControl) worker.getMoveControl()).stop();
    worker.state("Quarry restricted to Quarrytons");
  }

  /** Recover old saves/reassignments inside a pit. No terrain, cargo or assignment is changed. */
  public static boolean recover(Lumberton worker) {
    if (!worker.isAlive() || worker.packing || !forbidden(worker, worker.getBoundingBox())) {
      recoveryRetries.remove(worker);
      return false;
    }
    ServerLevel level = (ServerLevel) worker.level();
    stop(worker);
    worker.setDeltaMovement(Vec3.ZERO);
    worker.fallDistance = 0;
    if (worker.getVehicle() instanceof Machine machine) machine.halt("Quarry restricted to Quarrytons");
    worker.stopRiding();
    if (level.getGameTime() < recoveryRetries.getOrDefault(worker, Long.MIN_VALUE)) {
      worker.state("Quarry exit blocked — clear safe ground outside the fence");
      return true;
    }
    recoveryRetries.put(worker, level.getGameTime() + 100);
    List<BlockPos> candidates = new ArrayList<>();
    for (Region region : regions(level)) {
      if (!overlaps(worker.getBoundingBox(), region.pit) && !overlaps(worker.getBoundingBox(), region.shaft) && !overlaps(worker.getBoundingBox(), region.approach)) continue;
      AABB pit = region.pit;
      int y = region.anchor.getY();
      // Outside the fence, with room for the Guardington's full body. Bounded to 64 columns.
      for (int x = (int) pit.minX - 2; x <= pit.maxX + 1; x += 2) {
        candidates.add(new BlockPos(x, y, (int) pit.minZ - 2));
        candidates.add(new BlockPos(x, y, (int) pit.maxZ + 1));
      }
      for (int z = (int) pit.minZ; z < pit.maxZ; z += 2) {
        candidates.add(new BlockPos((int) pit.minX - 2, y, z));
        candidates.add(new BlockPos((int) pit.maxX + 1, y, z));
      }
    }
    candidates.sort(Comparator.comparingDouble(p -> worker.distanceToSqr(Vec3.atBottomCenterOf(p))));
    for (BlockPos column : candidates.stream().limit(64).toList()) {
      if (!level.hasChunkAt(column)) continue;
      int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
      for (int y : new int[] {column.getY(), surface, column.getY()+1, column.getY()-1,
          column.getY()+2, column.getY()-2}) {
        BlockPos feet = new BlockPos(column.getX(), y, column.getZ());
        if (Math.abs(y - column.getY()) > 4 || !safeRecovery(worker, feet)) continue;
        Vec3 point = WorkerMovement.standingPoint(worker, feet);
        worker.mining.cancelTravel();
        worker.worksiteAccess.release();
        worker.resetWorkPath();
        worker.teleportTo(point.x, point.y, point.z);
        worker.setDeltaMovement(Vec3.ZERO);
        worker.fallDistance = 0;
        worker.state("Returned outside restricted quarry");
        recoveryRetries.remove(worker);
        return true;
      }
    }
    worker.state("Quarry exit blocked — clear safe ground outside the fence");
    return true;
  }

  private static boolean safeRecovery(Lumberton worker, BlockPos feet) {
    if (WorkerMovement.standingPoint(worker, feet) == null) return false;
    BlockPathTypes type = WalkNodeEvaluator.getBlockPathTypeStatic(worker.level(), feet.mutable());
    return (type == BlockPathTypes.WALKABLE || type == BlockPathTypes.OPEN)
        && (!worker.isGuard() || !worker.guarding.forbidden(feet));
  }
}
