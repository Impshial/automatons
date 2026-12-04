package dev.automatons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.world.item.*;

public final class PackedScooterRenderer extends BlockEntityWithoutLevelRenderer {
  public PackedScooterRenderer(){super(Minecraft.getInstance().getBlockEntityRenderDispatcher(),Minecraft.getInstance().getEntityModels());}
  @Override public void renderByItem(ItemStack stack,ItemDisplayContext context,PoseStack p,MultiBufferSource b,int light,int overlay) {
    var n=stack.hasTag()?stack.getTag().getCompound("Scooter"):new net.minecraft.nbt.CompoundTag();
    p.pushPose();p.translate(.5,.05,.5);p.scale(.43f,.43f,.43f);p.mulPose(Axis.YP.rotationDegrees(145));
    ScooterRenderer.draw(p,b,light,n.contains("Paint")?n.getInt("Paint"):0xb8d9ce,0,false);p.popPose();
  }
}
