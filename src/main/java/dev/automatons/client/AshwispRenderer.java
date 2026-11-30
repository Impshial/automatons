package dev.automatons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.automatons.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;

public final class AshwispRenderer extends EntityRenderer<Ashwisp> {
  public AshwispRenderer(EntityRendererProvider.Context c){super(c);shadowRadius=.35f;}
  @Override public ResourceLocation getTextureLocation(Ashwisp w){return Automatons.id("textures/misc/lumina_light.png");}
  @Override public void render(Ashwisp w,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light) {
    float t=w.tickCount+partial;pose.pushPose();pose.translate(0,.6+Math.sin(t*.09)*.06,0);
    // Crossed pixel flame item, with an emissive core and several separately orbiting fragments.
    pose.pushPose();pose.mulPose(Axis.YP.rotationDegrees(t*2));float scale=w.flare()>0?1.6f:1.2f;pose.scale(scale,scale,scale);
    Minecraft.getInstance().getItemRenderer().renderStatic(new ItemStack(TownContent.EMBER.get()),ItemDisplayContext.FIXED,15728880,OverlayTexture.NO_OVERLAY,pose,buffers,w.level(),w.getId());pose.popPose();
    TownEffects.sphere(pose,buffers,w.flare()>0?.36f:.2f,.8f,.4f,1,.4f);
    for(int i=0;i<5;i++) {
      double a=t*.04+i*Math.PI*2/5;pose.pushPose();pose.translate(Math.cos(a)*.57,Math.sin(a*1.7)*.25,Math.sin(a)*.57);
      pose.mulPose(Axis.YP.rotationDegrees(t*2+i*55));pose.mulPose(Axis.ZP.rotationDegrees(i*43));pose.scale(.2f,.2f,.2f);pose.translate(-.5,-.5,-.5);
      Minecraft.getInstance().getBlockRenderer().renderSingleBlock(Blocks.BLACKSTONE.defaultBlockState(),pose,buffers,light,OverlayTexture.NO_OVERLAY);pose.popPose();
    }
    pose.popPose();super.render(w,yaw,partial,pose,buffers,light);
  }
}
