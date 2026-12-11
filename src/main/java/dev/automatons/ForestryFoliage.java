package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;

/** Open only the nearby leaf obstruction between a lumber worker and their log. */
public final class ForestryFoliage {
  private final Lumberton worker;
  private BlockPos clearing;
  private int work;

  public ForestryFoliage(Lumberton worker) {
    this.worker = worker;
  }

  private BlockPos blocker(BlockPos log) {
    if (worker.job() != WorkerJob.LUMBERTON
        || worker.position().distanceToSqr(Vec3.atCenterOf(log)) > 36) return null;
    var level = worker.level();
    var hit =
        level.clip(
            new ClipContext(
                worker.getEyePosition(),
                Vec3.atCenterOf(log),
                ClipContext.Block.COLLIDER,
                ClipContext.Fluid.NONE,
                worker));
    if (hit.getType() == HitResult.Type.BLOCK
        && level.getBlockState(hit.getBlockPos()).is(BlockTags.LEAVES)
        && worker.inReach(hit.getBlockPos())) return hit.getBlockPos();
    // A low leaf beside the ray can still occupy the worker's approach/headroom.
    Vec3 toward = Vec3.atCenterOf(log).subtract(worker.position());
    if (toward.lengthSqr() > 9) toward = toward.normalize().scale(3);
    AABB corridor = worker.getBoundingBox().expandTowards(toward.x, 0, toward.z);
    return BlockPos.betweenClosedStream(corridor)
        .map(BlockPos::immutable)
        .filter(p -> level.getBlockState(p).is(BlockTags.LEAVES) && worker.inReach(p))
        .min(Comparator.comparingDouble(p -> worker.distanceToSqr(Vec3.atCenterOf(p))))
        .orElse(null);
  }

  public boolean canOpen(BlockPos log) {
    BlockPos leaf = blocker(log);
    return leaf != null && TreeFinder.cuttableFallFoliage((ServerLevel) worker.level(), leaf);
  }

  public boolean tick(BlockPos log) {
    if (worker.inReach(log)) {
      clearing = null;
      work = 0;
      return false;
    }
    BlockPos leaf = blocker(log);
    if (leaf == null) {
      clearing = null;
      work = 0;
      return false;
    }
    ServerLevel level = (ServerLevel) worker.level();
    if (!TreeFinder.cuttableFallFoliage(level, leaf)
        || !Permissions.allowed(level, leaf, worker.owner, Permissions.Action.CUT)) {
      worker.blocked(
          leaf,
          "Leaves block access to timber",
          "These leaves are player-placed or protected. Move them or permit removal; the Lumberjack"
              + " will preserve them until then.");
      return true;
    }
    if (!leaf.equals(clearing)) {
      clearing = leaf;
      work = 0;
    }
    worker.getNavigation().stop();
    worker.state("Clearing leaves blocking timber");
    worker.getLookControl().setLookAt(Vec3.atCenterOf(leaf));
    work += worker.speed.duration(5) * worker.speed.multiplier();
    worker.impact(leaf, work, 20);
    if (work < 20) return true;
    var state = level.getBlockState(leaf);
    var drops = Block.getDrops(state, level, leaf, null, worker, worker.activeTool());
    if (!Inventories.fits(worker.cargo, drops)) {
      worker.blocked(
          leaf,
          "Cargo full while clearing timber access",
          "Free cargo space or provide accessible Lumber Yard storage for leaf drops.");
      return true;
    }
    if (MiningRules.breakPermission(worker, leaf, state) < 0) return true;
    if (level.destroyBlock(leaf, false, worker)) {
      for (var drop : drops) Inventories.insert(worker.cargo, drop, false);
      worker.wear(1);
      WorldEvents.changedNear(level, leaf);
      worker.resetWorkPath();
    }
    clearing = null;
    work = 0;
    return true;
  }
}
