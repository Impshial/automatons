package dev.automatons;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Fallen timber is rendered as an entity, but must still obstruct every route node. */
public final class LumbertonNavigation extends GroundPathNavigation {
  private PathFinder planningFinder;
  private float planningMultiplier = 1;
  private boolean drySearch, encounteredWater;
  private final java.util.Set<Path> dryPaths = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());
  private final java.util.Map<Path, Integer> accuracies = new java.util.WeakHashMap<>();
  private java.util.function.Predicate<BlockPos> transit = p -> true;
  private BlockPos committedTarget;
  private int committedAccuracy;
  private java.util.List<AABB> parkedScooters = java.util.List.of();

  public LumbertonNavigation(Lumberton worker, Level level) {
    super(worker, level);
    setMaxVisitedNodesMultiplier(2);
  }

  @Override
  protected PathFinder createPathFinder(int maximumNodes) {
    nodeEvaluator =
        new WalkNodeEvaluator() {
          private final it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<BlockPathTypes> types =
              new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<>();

          @Override
          public void prepare(net.minecraft.world.level.PathNavigationRegion region, Mob mob) {
            types.clear();
            super.prepare(region, mob);
          }

          @Override
          public void done() {
            types.clear();
            super.done();
          }

          @Override
          public int getNeighbors(Node[] nodes, Node from) {
            int count = super.getNeighbors(nodes, from);
            if (mob instanceof Lumberton w && !PathTravel.emergency(w))
              for (int i = 0; i < count; i++)
                if (!level
                    .getBlockState(nodes[i].asBlockPos().below())
                    .is(net.minecraft.world.level.block.Blocks.DIRT_PATH))
                  nodes[i].costMalus = Math.max(nodes[i].costMalus, 1.5f);
            int accepted = 0;
            for (int i = 0; i < count; i++) {
              var next=nodes[i];
              if (drySearch && wetColumn(level, next.asBlockPos())) {
                encounteredWater = true;
                continue;
              }
              if(next.x!=from.x && next.z!=from.z){
                if(mob.getBbWidth()>1)continue;
                if (level.getBlockState(from.asBlockPos()).getBlock() instanceof net.minecraft.world.level.block.DoorBlock
                    || level.getBlockState(next.asBlockPos()).getBlock() instanceof net.minecraft.world.level.block.DoorBlock) continue;
                if(drySearch && (wetColumn(level,new BlockPos(next.x,from.y,from.z))
                    || wetColumn(level,new BlockPos(from.x,from.y,next.z)))){encounteredWater=true;continue;}
              }
              nodes[accepted++]=next;
            }
            return accepted;
          }

          @Override
          public BlockPathTypes getBlockPathType(BlockGetter world, int x, int y, int z) {
            long key = BlockPos.asLong(x, y, z);
            BlockPathTypes known = types.get(key);
            if (known != null) return known;
            BlockPos pos = new BlockPos(x, y, z);
            var state = world.getBlockState(pos);
            BlockPathTypes result;
            if (drySearch && wetColumn(world, pos)) {
              encounteredWater = true;
              result = BlockPathTypes.BLOCKED;
            } else if (state.getBlock() instanceof GuardDoor) {
              result = mob instanceof Lumberton worker && !DoorSafety.safeToOpen(worker, pos)
                  ? BlockPathTypes.BLOCKED : state.getValue(GuardDoor.OPEN)
                      ? BlockPathTypes.DOOR_OPEN : BlockPathTypes.DOOR_WOOD_CLOSED;
            } else result = super.getBlockPathType(world, x, y, z);
            types.put(key, result);
            return result;
          }

          @Override
          public BlockPathTypes getBlockPathType(BlockGetter world, int x, int y, int z, Mob mob) {
            if (mob instanceof Lumberton worker
                && (worker.navigationBlocked(new BlockPos(x, y, z))
                    || worker.threats.blocksEscape(new BlockPos(x, y, z))
                    || scooterBlocks(worker, new BlockPos(x, y, z))
                    || !transit.test(new BlockPos(x, y, z)))) return BlockPathTypes.BLOCKED;
            return super.getBlockPathType(world, x, y, z, mob);
          }
        };
    nodeEvaluator.setCanPassDoors(true);
    nodeEvaluator.setCanOpenDoors(true);
    planningFinder = new PathFinder(nodeEvaluator, maximumNodes);
    return planningFinder;
  }

  // A solid bridge deck over water is a dry walking surface. Air immediately above open water is not.
  private static boolean wetColumn(BlockGetter world, BlockPos feet) {
    if (world.getFluidState(feet).is(FluidTags.WATER)) return true;
    var floor = feet.below();
    return world.getFluidState(floor).is(FluidTags.WATER)
        && !world.getBlockState(floor).isFaceSturdy(world, floor, Direction.UP);
  }

  static boolean dryShortcut(Lumberton worker, Vec3 end) {
    var delta = end.subtract(worker.position());
    int steps = Math.max(1, (int) Math.ceil(delta.horizontalDistance() * 4));
    double radius = worker.getBbWidth() / 2 - .001;
    for (int i = 1; i <= steps; i++) {
      var point = worker.position().add(delta.scale(i / (double) steps));
      for (double x = -radius; x <= radius; x += 2 * radius)
        for (double z = -radius; z <= radius; z += 2 * radius)
          if (wetColumn(worker.level(), BlockPos.containing(point.x + x, point.y + .01, point.z + z))) return false;
    }
    return true;
  }

  private boolean scooterBlocks(Lumberton worker, BlockPos pos) {
    if (parkedScooters.isEmpty()) return false;
    AABB body = worker.getDimensions(worker.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(pos));
    for (AABB scooter : parkedScooters) if (scooter.intersects(body)) return true;
    return false;
  }

  @Override
  public void setMaxVisitedNodesMultiplier(float multiplier) {
    super.setMaxVisitedNodesMultiplier(multiplier);
    planningMultiplier = multiplier;
  }

  @Override
  public void resetMaxVisitedNodesMultiplier() {
    super.resetMaxVisitedNodesMultiplier();
    planningMultiplier = 1;
  }

  /** Reachability checks must not replace the active goal or reset its stuck timer. */
  @Override
  protected Path createPath(
      java.util.Set<BlockPos> targets, int padding, boolean above, int accuracy, float range) {
    if (targets.isEmpty() || mob.getY() < level.getMinBuildHeight() || !canUpdatePath())
      return null;
    if (path != null && !path.isDone() && targets.contains(path.getTarget()) && quarrySafe(path))
      return path;
    BlockPos origin = above ? mob.blockPosition().above() : mob.blockPosition();
    float detourRange = Math.max(range, Math.min(128, range * 2));
    int radius = (int) (detourRange + padding);
    var region =
        new net.minecraft.world.level.PathNavigationRegion(
            level, origin.offset(-radius, -radius, -radius), origin.offset(radius, radius, radius));
    transit = mob instanceof Lumberton w ? PathTravel.transit(w, targets) : p -> true;
    // Snapshot entity obstacles once per route search, not once per explored node.
    parkedScooters = level.getEntitiesOfClass(Scooter.class, mob.getBoundingBox().inflate(radius),
        scooter -> scooter.stopped() && !mob.isPassengerOfSameVehicle(scooter))
        .stream().map(Scooter::getBoundingBox).toList();
    level.getProfiler().push("pathfind");
    try {
      drySearch = true;
      encounteredWater = false;
      Path dry = planningFinder.findPath(region, mob, targets, range, accuracy, planningMultiplier);
      if (encounteredWater && (dry == null || !dry.canReach()))
        dry = planningFinder.findPath(region, mob, targets, detourRange, accuracy, Math.max(4, planningMultiplier * 2));
      Path result = dry;
      if (encounteredWater && (dry == null || !dry.canReach())) {
        drySearch = false;
        Path crossing = planningFinder.findPath(region, mob, targets, range, accuracy, planningMultiplier);
        boolean dryProgress = dry != null && dry.getNodeCount() > 1 && dry.getEndNode() != null
            && dry.getTarget().distSqr(dry.getEndNode().asBlockPos()) + 1 < dry.getTarget().distSqr(origin);
        if (crossing != null && (crossing.canReach() || !dryProgress))
          result = crossing;
      }
      if (result != null) {
        if (result == dry) dryPaths.add(result);
        accuracies.put(result, accuracy);
      }
      return result;
    } finally {
      drySearch = false;
      transit = p -> true;
      parkedScooters = java.util.List.of();
      level.getProfiler().pop();
    }
  }

  @Override
  public boolean moveTo(Path route, double speed) {
    if (!quarrySafe(route)) {
      stopQuarryRoute();
      return false;
    }
    boolean different = route != path;
    boolean moving = super.moveTo(route, speed);
    if (moving) {
      committedTarget = route.getTarget();
      committedAccuracy = accuracies.getOrDefault(route, 0);
      if (different) {
        timeoutCachedNode = net.minecraft.core.Vec3i.ZERO;
        timeoutTimer = 0;
        timeoutLimit = 0;
      }
    } else if (route == null) committedTarget = null;
    return moving;
  }

  @Override
  public BlockPos getTargetPos() {
    return committedTarget;
  }

  private boolean quarrySafe(Path route) {
    if (route == null) return true;
    for (int i = route.getNextNodeIndex(); i < route.getNodeCount(); i++)
      if (QuarryAccess.forbiddenNode((Lumberton) mob, route.getNode(i).asBlockPos())
          || QuarryElevatorAccess.unsafeShaft((Lumberton) mob, route.getNode(i).asBlockPos()))
        return false;
    return true;
  }

  private void stopQuarryRoute() {
    var worker = (Lumberton) mob;
    if (worker.job() == WorkerJob.QUARRYTON) {
      QuarryElevatorAccess.stopMotion(worker);
      worker.state("Waiting clear of quarry elevator shaft");
    } else QuarryAccess.stop(worker);
  }

  @Override
  public void tick() {
    // Recheck an already committed route when a new quarry is registered or a job changes.
    if (path != null
        && !path.isDone()
        && (QuarryAccess.forbiddenNode((Lumberton) mob, path.getNextNodePos())
            || QuarryElevatorAccess.unsafeShaft((Lumberton) mob, path.getNextNodePos())
            || mob.tickCount % 5 == 0 && !quarrySafe(path))) {
      stopQuarryRoute();
      return;
    }
    super.tick();
  }

  @Override
  public void recomputePath() {
    if (committedTarget == null) {
      hasDelayedRecomputation = false;
      return;
    }
    if (level.getGameTime() - timeLastRecompute <= 20) {
      hasDelayedRecomputation = true;
      return;
    }
    path = null;
    path = createPath(committedTarget, committedAccuracy);
    timeLastRecompute = level.getGameTime();
    hasDelayedRecomputation = false;
  }

  @Override
  public void stop() {
    super.stop();
    committedTarget = null;
    hasDelayedRecomputation = false;
  }

  @Override
  public boolean canCutCorner(BlockPathTypes type) {
    if (mob.getBbWidth() > 1 || !super.canCutCorner(type)) return false;
    return path == null || !dryPaths.contains(path) || path.getNextNodeIndex() + 1 >= path.getNodeCount()
        || dryShortcut((Lumberton) mob, path.getEntityPosAtNode(mob, path.getNextNodeIndex() + 1));
  }

  @Override
  protected void followThePath() {
    if (mob.getBbWidth() <= 1) {
      // Forge checks a width-based center here, but Path sends MoveControl to the
      // block center. Door-panel clearance can leave a narrow mob outside that
      // mismatched arrival tolerance indefinitely. Use the actual movement target.
      var next = path.getNextEntityPos(mob);
      float tolerance = .75f - mob.getBbWidth() / 2;
      if(dryPaths.contains(path) && path.getNextNodeIndex()+1<path.getNodeCount()
          && !dryShortcut((Lumberton)mob,path.getEntityPosAtNode(mob,path.getNextNodeIndex()+1)))
        tolerance=.12f;
      if (Math.abs(mob.getX() - next.x) < tolerance
          && Math.abs(mob.getZ() - next.z) < tolerance
          && Math.abs(mob.getY() - next.y) < 1) {
        path.advance();
        doStuckDetection(getTempMobPos());
        return;
      }
      if(tolerance==.12f)doStuckDetection(getTempMobPos());
      else super.followThePath();
      return;
    }
    // The wide-body planner uses cardinal nodes to protect corners. Skip those stair-step
    // turns only when the whole body has a clear, supported, permitted straight approach.
    for (int i = Math.min(path.getNodeCount() - 1, path.getNextNodeIndex() + 8);
        i > path.getNextNodeIndex();
        i--) {
      if (clearGuardApproach(path.getEntityPosAtNode(mob, i))) {
        path.setNextNodeIndex(i);
        break;
      }
    }
    // Reach each remaining turn before advancing; width-based tolerance clips solid corners.
    var point = getTempMobPos();
    var next = path.getNextEntityPos(mob);
    if (Math.abs(point.x - next.x) < .15
        && Math.abs(point.z - next.z) < .15
        // Ground navigation rounds its temporary Y up on dirt paths. Compare the actual
        // feet instead, otherwise a 15/16-high path can never complete this node.
        && Math.abs(mob.getY() - next.y) < 1) path.advance();
    doStuckDetection(point);
  }

  private boolean clearGuardApproach(net.minecraft.world.phys.Vec3 end) {
    var worker = (Lumberton) mob;
    var start = mob.position();
    var delta = end.subtract(start);
    if (Math.abs(delta.y) > .05
        || level
            .getBlockCollisions(mob, mob.getBoundingBox().expandTowards(delta))
            .iterator()
            .hasNext()) return false;
    var allowed = PathTravel.transit(worker, java.util.Set.of(path.getTarget()));
    int steps = Math.max(1, (int) Math.ceil(delta.horizontalDistance() * 2));
    double half = mob.getBbWidth() / 2 - .05;
    for (int step = 1; step <= steps; step++) {
      var at = start.add(delta.scale(step / (double) steps));
      var feet = BlockPos.containing(at);
      if (!level.hasChunkAt(feet) || worker.navigationBlocked(feet) || !allowed.test(feet))
        return false;
      for (double x : new double[] {-half, half})
        for (double z : new double[] {-half, half}) {
          var floor = BlockPos.containing(at.add(x, -.05, z));
          if (!level.hasChunkAt(floor) || !level.getFluidState(floor).isEmpty()) return false;
          var shape = level.getBlockState(floor).getCollisionShape(level, floor);
          double localX = at.x + x - floor.getX(), localZ = at.z + z - floor.getZ();
          if (shape.toAabbs().stream()
              .noneMatch(
                  box ->
                      localX >= box.minX
                          && localX <= box.maxX
                          && localZ >= box.minZ
                          && localZ <= box.maxZ
                          && Math.abs(floor.getY() + box.maxY - at.y) < .06)) return false;
        }
    }
    return true;
  }
}
