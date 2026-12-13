package dev.automatons;

import dev.luminancy.DeadVegetation;
import dev.luminancy.SourceReserves;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.*;

/** Pick at most one reachable flower along an existing route; never create a detour. */
public final class OpportunisticFlowers {
  public static void tick(Lumberton worker) {
    if (worker.tickCount % 10 != 0
        || worker.owner == null
        || !worker.authorized
        || worker.job() == WorkerJob.HEALERTON
        || worker.job() == WorkerJob.LANDSCAPER
        || worker.job() == 0
        || worker.operating() <= WorkerEnergy.LOW
        || worker.threats.escaping
        || worker.combat.busy()
        || worker.onClimbable()
        || worker.isPassenger()
        || worker.mining.travelControlled()
        || !worker.getNavigation().isInProgress()) return;
    collectNearby(worker);
  }

  static boolean collectNearby(Lumberton worker) {
    if (worker.isGuard()) return false;
    List<BlockPos> candidates = new ArrayList<>();
    for (BlockPos p :
        BlockPos.betweenClosed(
            worker.blockPosition().offset(-2, -1, -2), worker.blockPosition().offset(2, 1, 2)))
      if (worker.position().distanceToSqr(Vec3.atCenterOf(p)) <= 4) candidates.add(p.immutable());
    candidates.sort(
        Comparator.comparingDouble(p -> worker.position().distanceToSqr(Vec3.atCenterOf(p))));
    for (BlockPos pos : candidates) if (collectAt(worker, pos)) return true;
    return false;
  }

  static boolean collectAt(Lumberton worker, BlockPos pos) {
    ServerLevel level = (ServerLevel) worker.level();
    if (!level.hasChunkAt(pos) || TownPaths.get(level).decorations.containsKey(pos.asLong()))
      return false;
    var state = level.getBlockState(pos);
    if (!FlowerPlanting.flower(state)
        || DeadVegetation.isDead(state)
        || state.hasProperty(DoublePlantBlock.HALF)
            && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER) return false;
    var hit =
        level.clip(
            new net.minecraft.world.level.ClipContext(
                worker.getEyePosition(),
                Vec3.atCenterOf(pos),
                net.minecraft.world.level.ClipContext.Block.COLLIDER,
                net.minecraft.world.level.ClipContext.Fluid.NONE,
                worker));
    if (hit.getType() != HitResult.Type.MISS && !hit.getBlockPos().equals(pos)) return false;
    List<ItemStack> drops = Block.getDrops(state, level, pos, null, worker, ItemStack.EMPTY);
    if (drops.isEmpty()
        || !Inventories.fits(worker.cargo, drops)
        || !Permissions.allowed(level, pos, worker.owner, Permissions.Action.CUT)) return false;
    var top = pos.above();
    var upper = level.getBlockState(top);
    boolean tall = state.hasProperty(DoublePlantBlock.HALF) && upper.is(state.getBlock());
    // Keep the lower half in place until its one inventory transaction is committed.
    int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    if (tall && (!Permissions.allowed(level, top, worker.owner, Permissions.Action.CUT)
        || !level.setBlock(top, Blocks.AIR.defaultBlockState(), quiet))) return false;
    if (!level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL)) {
      if (tall) level.setBlock(top, upper, quiet);
      return false;
    }
    if (tall) {
      level.updateNeighborsAt(top, upper.getBlock());
      SourceReserves.get(level).forget(top);
    }
    SourceReserves.get(level).forget(pos);
    for (ItemStack drop : drops) {
      if (!Inventories.insert(worker.cargo, drop, false).isEmpty())
        throw new IllegalStateException("Flower inventory changed during server-thread commit");
    }
    worker.swing(InteractionHand.MAIN_HAND);
    return true;
  }
}
