package dev.automatons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.automatons.QuarryElevator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Blocks;

public final class QuarryElevatorRenderer extends EntityRenderer<QuarryElevator> {
  public QuarryElevatorRenderer(EntityRendererProvider.Context context) {
    super(context);
    shadowRadius = 0;
  }

  @Override
  public ResourceLocation getTextureLocation(QuarryElevator lift) {
    return TextureAtlas.LOCATION_BLOCKS;
  }

  @Override
  public void render(
      QuarryElevator lift,
      float yaw,
      float partial,
      PoseStack pose,
      MultiBufferSource buffers,
      int light) {
    var box = lift.getBoundingBox();
    for (int x = 0; x < (int) Math.round(box.getXsize()); x++)
      for (int z = 0; z < (int) Math.round(box.getZsize()); z++) {
        pose.pushPose();
        pose.translate(x - box.getXsize() / 2, 0, z - box.getZsize() / 2);
        Minecraft.getInstance()
            .getBlockRenderer()
            .renderSingleBlock(
                Blocks.OAK_PLANKS.defaultBlockState(),
                pose,
                buffers,
                light,
                OverlayTexture.NO_OVERLAY);
        pose.popPose();
      }
    if (lift.gatesInstalled())
      for (int i = 0; i < 2; i++) {
        var at = lift.gatePosition(i);
        pose.pushPose();
        pose.translate(at.x - lift.getX(), 1, at.z - lift.getZ());
        Minecraft.getInstance()
            .getBlockRenderer()
            .renderSingleBlock(
                Blocks.OAK_FENCE_GATE
                    .defaultBlockState()
                    .setValue(
                        net.minecraft.world.level.block.FenceGateBlock.FACING, lift.gateFacing())
                    .setValue(
                        net.minecraft.world.level.block.FenceGateBlock.OPEN, lift.gatesOpen()),
                pose,
                buffers,
                light,
                OverlayTexture.NO_OVERLAY);
        pose.popPose();
      }
    super.render(lift, yaw, partial, pose, buffers, light);
  }
}
