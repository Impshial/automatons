package dev.automatons;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.pathfinder.*;

/** Fallen timber is rendered as an entity, but must still obstruct every route node. */
public final class LumbertonNavigation extends GroundPathNavigation {
  private PathFinder planningFinder;
  private float planningMultiplier = 1;
  private final java.util.Map<Path, Integer> accuracies = new java.util.WeakHashMap<>();
  private java.util.function.Predicate<BlockPos> transit = p -> true;
  private BlockPos committedTarget;
  private int committedAccuracy;

  public LumbertonNavigation(Lumberton worker, Level level) {
    super(worker, level);
    setMaxVisitedNodesMultiplier(2);
  }

  @Override
  protected PathFinder createPathFinder(int maximumNodes) {
    nodeEvaluator =
        new WalkNodeEvaluator() {
          @Override
          public int getNeighbors(Node[] nodes, Node from) {
            int count = super.getNeighbors(nodes, from);
            if (mob instanceof Lumberton w && !PathTravel.emergency(w))
              for (int i = 0; i < count; i++)
                if (!level
                    .getBlockState(nodes[i].asBlockPos().below())
                    .is(net.minecraft.world.level.block.Blocks.DIRT_PATH))
                  nodes[i].costMalus = Math.max(nodes[i].costMalus, 1.5f);
            if (mob.getBbWidth() <= 1) return count;
            // A Guardington's wide body cannot cut diagonally across a solid corner.
            int accepted = 0;
            for (int i = 0; i < count; i++)
              if (nodes[i].x == from.x || nodes[i].z == from.z) nodes[accepted++] = nodes[i];
            return accepted;
          }

          @Override
          public BlockPathTypes getBlockPathType(BlockGetter world, int x, int y, int z) {
            BlockPos pos = new BlockPos(x, y, z);
            var state = world.getBlockState(pos);
            if (state.getBlock() instanceof GuardDoor) {
              if (mob instanceof Lumberton worker && !DoorSafety.safeToOpen(worker, pos))
                return BlockPathTypes.BLOCKED;
              return state.getValue(GuardDoor.OPEN)
                  ? BlockPathTypes.DOOR_OPEN
                  : BlockPathTypes.DOOR_WOOD_CLOSED;
            }
            return super.getBlockPathType(world, x, y, z);
          }

          @Override
          public BlockPathTypes getBlockPathType(BlockGetter world, int x, int y, int z, Mob mob) {
            if (mob instanceof Lumberton worker
                && (worker.navigationBlocked(new BlockPos(x, y, z))
                    || !transit.test(new BlockPos(x, y, z)))) return BlockPathTypes.BLOCKED;
            return super.getBlockPathType(world, x, y, z, mob);
          }
        };
    nodeEvaluator.setCanPassDoors(true);
    nodeEvaluator.setCanOpenDoors(true);
    planningFinder = new PathFinder(nodeEvaluator, maximumNodes);
    return planningFinder;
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
    int radius = (int) (range + padding);
    var region =
        new net.minecraft.world.level.PathNavigationRegion(
            level, origin.offset(-radius, -radius, -radius), origin.offset(radius, radius, radius));
    transit = mob instanceof Lumberton w ? PathTravel.transit(w, targets) : p -> true;
    level.getProfiler().push("pathfind");
    try {
      Path result =
          planningFinder.findPath(region, mob, targets, range, accuracy, planningMultiplier);
      if (result != null) accuracies.put(result, accuracy);
      return result;
    } finally {
      transit = p -> true;
      level.getProfiler().pop();
    }
  }

  @Override
  public boolean moveTo(Path route, double speed) {
    if (!quarrySafe(route)) {
      QuarryAccess.stop((Lumberton) mob);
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
      if (QuarryAccess.forbiddenNode((Lumberton) mob, route.getNode(i).asBlockPos())) return false;
    return true;
  }

  @Override
  public void tick() {
    // Recheck an already committed route when a new quarry is registered or a job changes.
    if (path != null
        && !path.isDone()
        && (QuarryAccess.forbiddenNode((Lumberton) mob, path.getNextNodePos())
            || mob.tickCount % 5 == 0 && !quarrySafe(path))) {
      QuarryAccess.stop((Lumberton) mob);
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
    return mob.getBbWidth() <= 1 && super.canCutCorner(type);
  }

  @Override
  protected void followThePath() {
    if (mob.getBbWidth() <= 1) {
      super.followThePath();
      return;
    }
    // Reach each turn before advancing; vanilla's width-based tolerance clips solid corners.
    var point = getTempMobPos();
    var next = path.getNextEntityPos(mob);
    if (Math.abs(point.x - next.x) < .15
        && Math.abs(point.z - next.z) < .15
        // Ground navigation rounds its temporary Y up on dirt paths. Compare the actual
        // feet instead, otherwise a 15/16-high path can never complete this node.
        && Math.abs(mob.getY() - next.y) < 1) path.advance();
    doStuckDetection(point);
  }
}
