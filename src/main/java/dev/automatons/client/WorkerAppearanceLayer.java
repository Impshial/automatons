package dev.automatons.client;

import com.mojang.blaze3d.vertex.*;
import dev.automatons.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;

/**
 * Vanilla plank grain only on exposed wood; separate pixel-aligned eyes and personal accessories.
 */
final class WorkerAppearanceLayer extends RenderLayer<Lumberton, LumbertonModel> {
  private static final ResourceLocation PIXEL =
      Automatons.id("textures/entity/appearance_pixel.png");

  WorkerAppearanceLayer(RenderLayerParent<Lumberton, LumbertonModel> parent) {
    super(parent);
  }

  @Override
  public void render(
      PoseStack pose,
      MultiBufferSource buffers,
      int light,
      Lumberton w,
      float swing,
      float amount,
      float partial,
      float age,
      float yaw,
      float pitch) {
    if (w.isGuard() || w.isInvisible()) return;
    var n = w.appearance();
    var m = getParentModel();
    int overlay = LivingEntityRenderer.getOverlayCoords(w, 0);
    if (WorkerAppearance.modern(n)) {
      var wood =
          new ResourceLocation(
              "minecraft", "textures/block/" + n.getString("Wood") + "_planks.png");
      m.renderWood(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(wood)), light, overlay);
    }
    pose.pushPose();
    m.root.translateAndRotate(pose);
    m.head.translateAndRotate(pose);
    var out = buffers.getBuffer(RenderType.entityCutoutNoCull(PIXEL));
    int shape = WorkerAppearance.value(n, "EyeShape");
    int h = EyeArtwork.opening(shape, WorkerAppearance.value(n, "EyeHeight"));
    float center = -8 + WorkerAppearance.value(n, "EyeY") + 1.5f;
    float top = center - h / 2f;
    float gap = WorkerAppearance.value(n, "EyeSpacing");
    boolean blink = Math.floorMod(w.tickCount + w.getId() * 17, 100) < 3;
    if (WorkerAppearance.modern(n)) {
      int color = w.combatEyes() ? 0xf379ba : WorkerDyes.eyes(n);
      for (int side : new int[] {-1, 1}) {
        float x = side < 0 ? -gap / 2 - 2 : gap / 2;
        boolean closed = w.mourningPose() || blink || w.face() == 3;
        String[] mask = EyeArtwork.mask(shape, h, side < 0, closed);
        float visible = closed ? 1 : h, dy = visible / mask.length, dx = 2f / mask[0].length();
        for (int row = 0; row < mask.length; row++)
          for (int col = 0; col < mask[row].length(); col++) {
            char pixel = mask[row].charAt(col);
            if (pixel == '.') continue;
            quad(
                pose,
                out,
                x + col * dx,
                center - visible / 2 + row * dy,
                dx,
                dy,
                -4.035f,
                w.operating() == 0 ? 0x17151d : blink ? 0x45333e : pixel == 'C' ? color : 0xece8f1,
                light,
                overlay);
          }
        if (!closed && w.operating() > 0 && w.face() != 0)
          quad(
              pose,
              out,
              x,
              top - .75f + (w.face() == 5 && side > 0 ? .35f : 0),
              2,
              .25f,
              -4.05f,
              0x483946,
              light,
              overlay);
      }
    }
    // Quarry work goggles cover personal eyewear; the saved choice remains intact.
    if (n.getInt("Glasses") == 1 && w.job() != WorkerJob.QUARRYTON) {
      for (int side : new int[] {-1, 1}) {
        float x = side < 0 ? -gap / 2 - 2.3f : gap / 2 - .3f;
        quad(
            pose,
            out,
            x,
            top - .3f,
            2.6f,
            h + .6f,
            -4.14f,
            WorkerDyes.color(n, "GlassesDye", 0x171b25),
            light,
            overlay);
        quad(pose, out, x + .3f, top + .1f, .6f, .3f, -4.15f, 0x688190, light, overlay);
      }
      quad(
          pose,
          out,
          -gap / 2,
          top + .3f,
          gap,
          .3f,
          -4.14f,
          WorkerDyes.color(n, "GlassesDye", 0x25222a),
          light,
          overlay);
    }
    if (n.getInt("Flower") > 0) {
      // Attach above the brim of each authored hat, including the tall Wizard hat.
      float y =
          switch (w.job()) {
            case 1, 2, 3, 7, 11 -> -8;
            case 5, 9, 10, 14 -> -9.5f;
            case 12 -> -8.2f;
            default -> -6.5f;
          };
      float z =
          switch (w.job()) {
            case 12 -> -5.56f;
            case 1, 2, 3, 5, 7, 9, 10, 11, 14 -> -4.7f;
            default -> -4.15f;
          };
      int c = WorkerDyes.color(n, "FlowerDye", n.getInt("Flower") == 1 ? 0xf1e7d7 : 0xc74758);
      quad(pose, out, 2.5f, y - .8f, 1, 2.6f, z, c, light, overlay);
      quad(pose, out, 1.7f, y, 2.6f, 1, z - .01f, c, light, overlay);
      quad(pose, out, 2.5f, y, 1, 1, z - .02f, 0xe8be4d, light, overlay);
    }
    pose.popPose();
  }

  private static void quad(
      PoseStack p,
      VertexConsumer v,
      float x,
      float y,
      float w,
      float h,
      float z,
      int color,
      int light,
      int overlay) {
    var t = p.last();
    float r = (color >> 16 & 255) / 255f, g = (color >> 8 & 255) / 255f, b = (color & 255) / 255f;
    for (float[] a :
        new float[][] {{x + w, y, 1, 0}, {x, y, 0, 0}, {x, y + h, 0, 1}, {x + w, y + h, 1, 1}})
      v.vertex(t.pose(), a[0] / 16, a[1] / 16, z / 16)
          .color(r, g, b, 1)
          .uv(a[2], a[3])
          .overlayCoords(overlay)
          .uv2(light)
          .normal(t.normal(), 0, 0, -1)
          .endVertex();
  }
}
