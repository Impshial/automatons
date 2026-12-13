package dev.automatons;

import dev.luminancy.Luminancy;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.BlockHitResult;

public final class LuminaCampfireBlock extends CampfireBlock {
  public LuminaCampfireBlock() {
    super(
        true,
        1,
        BlockBehaviour.Properties.copy(Blocks.CAMPFIRE)
            .lightLevel(s -> s.getValue(LIT) ? TownBalance.LIGHT_LEVEL : 0));
  }

  @Override
  public BlockEntity newBlockEntity(BlockPos p, BlockState s) {
    return new LuminaCampfire(p, s);
  }

  @Override
  public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
      Level l, BlockState s, BlockEntityType<T> type) {
    return createTickerHelper(type, TownContent.CAMPFIRE_BE.get(), LuminaCampfire::tick);
  }

  @Override
  public InteractionResult use(
      BlockState s, Level l, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
    if (l.getBlockEntity(p) instanceof LuminaCampfire fire) {
      var held = player.getItemInHand(hand);
      if (held.is(Luminancy.INFUSED_LUMITE.get()) || held.isEmpty()) {
        if (!player.mayBuild() || player.isSpectator() || !l.mayInteract(player, p))
          return InteractionResult.FAIL;
        if (!l.isClientSide) {
          if (held.is(Luminancy.INFUSED_LUMITE.get()) && fire.fuel()) held.shrink(1);
          player.displayClientMessage(
              Component.literal("Lumina Campfire: " + fire.charge / 1000f + " / 200 Lumina"), true);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
      }
    }
    return super.use(s, l, p, player, hand, hit);
  }
}
