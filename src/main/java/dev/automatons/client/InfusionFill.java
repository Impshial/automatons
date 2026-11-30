package dev.automatons.client;

import com.mojang.blaze3d.vertex.*;
import dev.automatons.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.*;

/** Clip the actual empty/full item meshes at a shared height; never overlay coplanar faces. */
final class InfusionFill {
  private static BakedModel emptyModel, fullModel;
  private static final Map<Integer, List<BakedQuad>> meshes = new HashMap<>();

  static void render(ItemStack shard, PoseStack pose, MultiBufferSource buffers, int light) {
    var mc = Minecraft.getInstance();
    var renderer = mc.getItemRenderer();
    BakedModel empty = renderer.getModel(new ItemStack(Automatons.LUMITE_SHARD.get()), mc.level, null, 0);
    BakedModel full = renderer.getModel(new ItemStack(Automatons.INFUSED_LUMITE.get()), mc.level, null, 0);
    if (emptyModel != empty || fullModel != full) {
      emptyModel = empty; fullModel = full; meshes.clear();
    }
    int charge = LumiteShardItem.paid(shard);
    var mesh = meshes.computeIfAbsent(charge, paid -> mesh(empty, full, paid));
    pose.pushPose();
    empty.applyTransform(ItemDisplayContext.FIXED, pose, false);
    pose.translate(-.5, -.5, -.5);
    VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(InventoryMenu.BLOCK_ATLAS));
    for (var quad : mesh)
      out.putBulkData(pose.last(), quad, 1, 1, 1, light, OverlayTexture.NO_OVERLAY);
    pose.popPose();
  }

  private static List<BakedQuad> quads(BakedModel model) {
    List<BakedQuad> result = new ArrayList<>();
    for (int side = 0; side <= 6; side++)
      result.addAll(model.getQuads(null, side == 6 ? null : Direction.from3DDataValue(side),
          RandomSource.create(42)));
    return result;
  }

  private static List<BakedQuad> mesh(BakedModel empty, BakedModel full, int charge) {
    var raw = quads(empty); var filled = quads(full);
    if (charge <= 0) return raw;
    if (charge >= LumiteShardItem.CAPACITY) return filled;
    float low = Float.POSITIVE_INFINITY, high = Float.NEGATIVE_INFINITY;
    for (var quad : raw) {
      int[] data = quad.getVertices(); int stride = data.length / 4;
      for (int i = 0; i < 4; i++) {
        float y = Float.intBitsToFloat(data[i * stride + 1]);
        low = Math.min(low, y); high = Math.max(high, y);
      }
    }
    float cut = low + (high - low) * charge / LumiteShardItem.CAPACITY;
    List<BakedQuad> result = new ArrayList<>();
    for (var quad : raw) clip(quad, cut, false, result);
    for (var quad : filled) clip(quad, cut, true, result);
    return List.copyOf(result);
  }

  private static void clip(BakedQuad quad, float cut, boolean below, List<BakedQuad> out) {
    int[] data = quad.getVertices(); int stride = data.length / 4;
    List<int[]> polygon = new ArrayList<>();
    int[] previous = Arrays.copyOfRange(data, 3 * stride, 4 * stride);
    for (int i = 0; i < 4; i++) {
      int[] current = Arrays.copyOfRange(data, i * stride, (i + 1) * stride);
      float a = Float.intBitsToFloat(previous[1]), b = Float.intBitsToFloat(current[1]);
      boolean wasInside = below ? a <= cut : a >= cut;
      boolean inside = below ? b <= cut : b >= cut;
      if (wasInside != inside) {
        float fraction = (cut - a) / (b - a);
        int[] edge = previous.clone();
        // Interpolate positions and texture coordinates; color/light/normal remain unchanged.
        for (int slot : new int[] {0, 1, 2, 4, 5}) {
          float av = Float.intBitsToFloat(previous[slot]), bv = Float.intBitsToFloat(current[slot]);
          edge[slot] = Float.floatToRawIntBits(av + (bv - av) * fraction);
        }
        polygon.add(edge);
      }
      if (inside) polygon.add(current);
      previous = current;
    }
    if (polygon.size() < 3) return;
    if (polygon.size() <= 4) emit(quad, polygon, out);
    else for (int i = 1; i < polygon.size() - 1; i++)
      emit(quad, List.of(polygon.get(0), polygon.get(i), polygon.get(i + 1)), out);
  }

  private static void emit(BakedQuad source, List<int[]> vertices, List<BakedQuad> out) {
    int stride = vertices.get(0).length;
    int[] data = new int[stride * 4];
    for (int i = 0; i < 4; i++)
      System.arraycopy(vertices.get(Math.min(i, vertices.size() - 1)), 0, data, i * stride, stride);
    out.add(new BakedQuad(data, source.getTintIndex(), source.getDirection(), source.getSprite(), source.isShade()));
  }
}
