package dev.automatons;

import java.util.BitSet;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;

/** Read-only, one-layer-per-tick reconciliation of an existing excavation. */
final class QuarryRecovery {
  private int layer = -1;
  private long lastTick = Long.MIN_VALUE;

  boolean tick(ServerLevel level, MinePlan mine) {
    QuarryPlan quarry = mine.quarry;
    if (quarry.complete) return true;
    if (lastTick == level.getGameTime()) return false;
    lastTick = level.getGameTime();
    // Never load chunks or interpret unloaded air as an excavated layer.
    for (int x = quarry.minimum.getX() >> 4; x <= quarry.maximum.getX() >> 4; x++)
      for (int z = quarry.minimum.getZ() >> 4; z <= quarry.maximum.getZ() >> 4; z++)
        if (level.getChunkSource().getChunkNow(x, z) == null) return false;
    if (!level.hasChunkAt(mine.entrance)
        || !level.hasChunkAt(mine.entrance.relative(mine.forward.getOpposite()))) return false;
    if (!WorldEvents.budget(225)) return false;
    if (layer < 0) layer = quarry.layer;
    int y = quarry.topY - layer;
    BitSet cleared = new BitSet(225);
    if (y >= Math.max(level.getMinBuildHeight(), quarry.bottomY)) {
      for (int i = 0; i < 225; i++) {
        BlockPos pos = quarry.cell(mine, i).atY(y);
        var state = level.getBlockState(pos);
        boolean torch = state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH);
        if (state.isAir() || torch) {
          cleared.set(i);
          mine.passage.add(pos.asLong());
          if (torch) {
            mine.torches.add(pos.asLong());
            mine.torchSupports.add((state.is(Blocks.WALL_TORCH)
                ? pos.relative(state.getValue(WallTorchBlock.FACING).getOpposite()) : pos.below()).asLong());
          }
        }
      }
      if (cleared.cardinality() == 225) { layer++; return false; }
    }
    // Preserve a partially worked layer, but never skip any remaining solid or fluid cell.
    if (layer != quarry.layer) {
      quarry.done.clear(); quarry.unbreakable.clear(); quarry.excavatedLayer = false;
    }
    quarry.layer = layer;
    quarry.done.or(cleared);
    int targetDepth = quarry.ladderDepth(mine);
    int usable = 0;
    for (int depth = 1; depth <= targetDepth; depth++) {
      BlockPos rung = mine.ladder(depth), backing = rung.relative(mine.forward.getOpposite());
      if (!level.getBlockState(rung).equals(mine.ladderState())
          || !level.getBlockState(backing).isFaceSturdy(level, backing, mine.forward)) break;
      usable = depth;
      mine.passage.add(rung.asLong()); mine.supports.add(backing.asLong());
    }
    mine.shaftDepth = Math.min(targetDepth, usable + 1);
    mine.stage = usable >= targetDepth ? MinePlan.Stage.READY : MinePlan.Stage.SHAFT;
    mine.construction = 0;
    mine.builder = mine.traveller = null;
    mine.revision++;
    // A previous cave acknowledgement still belongs to the player. Do not unpause or
    // acknowledge air below the surveyed floor or outside the excavation footprint.
    return true;
  }
}
