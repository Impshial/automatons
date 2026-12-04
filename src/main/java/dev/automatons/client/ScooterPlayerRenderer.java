package dev.automatons.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;

/** Retains the vanilla mounted renderer and layers, with limbs fitted to the scooter. */
final class ScooterPlayerRenderer extends PlayerRenderer {
  ScooterPlayerRenderer(EntityRendererProvider.Context context,boolean slim) {
    super(context,slim);
    model=new PlayerModel<>(context.bakeLayer(slim?ModelLayers.PLAYER_SLIM:ModelLayers.PLAYER),slim) {
      @Override public void setupAnim(AbstractClientPlayer player,float limb,float amount,float age,float yaw,float pitch) {
        super.setupAnim(player,limb,amount,age,yaw,pitch);
        rightLeg.xRot=leftLeg.xRot=-.55f;
        rightArm.xRot=leftArm.xRot=-.9f;
        rightArm.yRot=leftArm.yRot=rightArm.zRot=leftArm.zRot=0;
        rightSleeve.copyFrom(rightArm);leftSleeve.copyFrom(leftArm);
        rightPants.copyFrom(rightLeg);leftPants.copyFrom(leftLeg);
      }
    };
  }
}
