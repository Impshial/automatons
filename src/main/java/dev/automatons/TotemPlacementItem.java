package dev.automatons;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

/** New player-placed Totems are held in escrow until the inspected plan is confirmed. */
public final class TotemPlacementItem extends BlockItem {
  public TotemPlacementItem(Block block, Properties properties) { super(block, properties); }

  @Override
  public InteractionResult place(BlockPlaceContext context) {
    if (context.getPlayer() == null) return InteractionResult.FAIL;
    if (context.getLevel().isClientSide) return InteractionResult.SUCCESS;
    return context.getPlayer() instanceof ServerPlayer player
            && TotemPlacement.begin(player, context.getItemInHand(), context.getClickedPos(),
                context.getHorizontalDirection().getOpposite())
        ? InteractionResult.CONSUME : InteractionResult.FAIL;
  }
}
