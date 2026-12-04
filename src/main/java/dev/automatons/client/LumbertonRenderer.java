package dev.automatons.client;

import dev.automatons.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;

public class LumbertonRenderer extends MobRenderer<Lumberton, LumbertonModel> {
  public LumbertonRenderer(EntityRendererProvider.Context c) {
    this(c, false);
  }

  public LumbertonRenderer(EntityRendererProvider.Context c, boolean armored) {
    super(c, new LumbertonModel(c.bakeLayer(LumbertonModel.LAYER), armored), armored ? .7f : .4f);
    addLayer(new WorkerOutfitLayer(this));
    addLayer(new WorkerAppearanceLayer(this));
    addLayer(new ItemInHandLayer<>(this, c.getItemInHandRenderer()));
  }

  @Override
  protected void scale(Lumberton w,com.mojang.blaze3d.vertex.PoseStack pose,float partial) {
    if(!w.isGuard()) pose.scale(1,WorkerAppearance.height(w.appearance()),1);
  }

  @Override
  protected boolean shouldShowName(Lumberton worker) {
    return worker.showNames() && super.shouldShowName(worker);
  }

  @Override
  public ResourceLocation getTextureLocation(Lumberton w) {
    if (w.operating() == 0) return Automatons.id("textures/entity/lumberton_off.png");
    String expression =
        w.mourningPose() || Math.floorMod(w.tickCount + w.getId() * 17, 100) < 3
            ? "blink"
            : new String[] {"idle", "smile", "brow", "focused", "frown", "anger"}
                [Math.min(5, w.face())];
    return Automatons.id(
        "textures/entity/lumberton_" + expression + (w.combatEyes() ? "_combat" : "") + ".png");
  }
}
