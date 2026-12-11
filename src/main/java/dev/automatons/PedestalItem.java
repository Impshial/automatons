package dev.automatons;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

public final class PedestalItem extends BlockItem {
  public PedestalItem(Block block) {
    super(block, new Item.Properties().stacksTo(1));
  }

  @Override
  public InteractionResult place(BlockPlaceContext context) {
    if (!context.getItemInHand().hasTag() || !context.getItemInHand().getTag().hasUUID("PedestalNetwork")) {
      if (context.getLevel().isClientSide) return InteractionResult.SUCCESS;
      return context.getPlayer() instanceof ServerPlayer player && TotemPlacement.begin(player,
          context.getItemInHand(), context.getClickedPos(), context.getHorizontalDirection())
          ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }
    if (context.getPlayer() instanceof ServerPlayer p) {
      String issue =
          PedestalNetworks.placementIssue(
              p.serverLevel(), p.getUUID(), context.getClickedPos(), context.getItemInHand());
      if (!issue.isEmpty()) {
        p.displayClientMessage(Component.literal(issue), true);
        return InteractionResult.FAIL;
      }
    }
    return super.place(context);
  }
}
