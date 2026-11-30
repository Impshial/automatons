package dev.automatons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.automatons.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;

/** One static neutral atlas and one batched pass, independently tinted per garment surface. */
final class WorkerOutfitLayer extends RenderLayer<Lumberton, LumbertonModel> {
  private static final ResourceLocation MASK = Automatons.id("textures/entity/outfits/garments.png");

  WorkerOutfitLayer(RenderLayerParent<Lumberton, LumbertonModel> renderer) { super(renderer); }

  @Override
  public void render(PoseStack poses, MultiBufferSource buffers, int light, Lumberton worker,
      float swing, float amount, float partialTick, float age, float yaw, float pitch) {
    if (worker.isInvisible() || worker.outfitColors().isEmpty()) return;
    getParentModel().renderOutfit(poses, buffers.getBuffer(RenderType.entityCutoutNoCull(MASK)),
        light, LivingEntityRenderer.getOverlayCoords(worker, 0), worker.outfitColors());
  }
}
