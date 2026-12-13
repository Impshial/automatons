package dev.automatons;

import dev.luminancy.DeadVegetation;
import dev.luminancy.LuminaHooks;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

final class WorkerLuminaHooks extends LuminaHooks {
  @Override
  public UUID owner(ServerLevel level, UUID donor) {
    var record = Ledger.get(level.getServer()).workers.get(donor);
    return record != null && record.hasUUID("Owner") ? record.getUUID("Owner") : donor;
  }

  @Override
  public boolean canDraw(ServerLevel level, BlockPos pos, UUID owner) {
    UUID claim = WorldData.get(level).protection.get(new ChunkPos(pos).toLong());
    return claim == null || claim.equals(owner);
  }

  @Override
  public boolean canProcess(ServerLevel level, BlockPos pos, UUID player) {
    return Permissions.allowed(level, pos, player, Permissions.Action.PROCESS);
  }

  @Override
  public boolean structure(ServerLevel level, BlockPos pos) {
    return TreeFinder.structure(level, pos, null);
  }

  @Override
  public boolean packingTool(ItemStack stack) {
    return stack.is(Automatons.WAND.get());
  }

  @Override
  public void placed(ServerLevel level, BlockPos pos, boolean grown) {
    var data = WorldData.get(level);
    if (grown) data.placedBlocks.remove(pos.asLong());
    else data.placedBlocks.add(pos.asLong());
    data.setDirty();
    WorldEvents.changedNear(level, pos);
  }

  @Override
  public void removed(ServerLevel level, BlockPos pos, BlockState before) {
    var data = WorldData.get(level);
    data.placedBlocks.remove(pos.asLong());
    if (before.is(Blocks.FARMLAND) && !level.getBlockState(pos).is(Blocks.FARMLAND))
      data.farms.values().forEach(farm -> farm.forget(pos));
    data.setDirty();
    WorldEvents.changedNear(level, pos);
  }

  @Override
  public void harvested(ServerPlayer player) {
    TownAdvancements.award(player, "harvest_lumina");
  }

  @Override
  public void infused(ServerPlayer player) {
    TownAdvancements.award(player, "spark");
  }
  /** Worker removal deliberately does not run a living plant's harvesting path. */
  public static boolean clearDead(Lumberton worker, BlockPos pos) {
    if (!(worker.level() instanceof net.minecraft.server.level.ServerLevel level)
        || !level.hasChunkAt(pos)) return false;
    BlockState state = level.getBlockState(pos);
    if (!DeadVegetation.isDead(state) || MiningRules.breakPermission(worker, pos, state) < 0) return false;
    return level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
  }
}
