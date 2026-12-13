package dev.automatons.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.automatons.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * Blend a small amount of violet onto exposed faces reached by the lantern. Vanilla supplies
 * brightness.
 */
@Mod.EventBusSubscriber(modid = Automatons.ID, value = Dist.CLIENT)
public final class LanternLight {
  private record Face(BlockPos block, Direction normal) {}

  private static final Map<Face, List<BlockPos>> faces = new HashMap<>();
  private static ClientLevel previous;
  private static long refreshed;
  private static final int RANGE = 4;

  private static void index(ClientLevel level, BlockPos camera) {
    faces.clear();
    var lantern = VillageEquipment.LANTERN.get();
    for (int x = (camera.getX() - 24) >> 4; x <= (camera.getX() + 24) >> 4; x++)
      for (int z = (camera.getZ() - 24) >> 4; z <= (camera.getZ() + 24) >> 4; z++) {
        var chunk = level.getChunkSource().getChunkNow(x, z);
        if (chunk == null) continue;
        for (int y = Math.max(level.getMinSection(), (camera.getY() - 24) >> 4);
            y < Math.min(level.getMaxSection(), ((camera.getY() + 24) >> 4) + 1);
            y++) {
          var section = chunk.getSection(level.getSectionIndexFromSectionY(y));
          if (!section.maybeHas(s -> s.is(lantern))) continue;
          for (int i = 0; i < 4096; i++) {
            int bx = i & 15, by = i >> 8, bz = (i >> 4) & 15;
            if (section.getBlockState(bx, by, bz).is(lantern))
              surfaces(level, new BlockPos(x * 16 + bx, y * 16 + by, z * 16 + bz));
          }
        }
      }
  }

  private static void surfaces(ClientLevel level, BlockPos lamp) {
    var light = Vec3.atCenterOf(lamp);
    for (BlockPos p :
        BlockPos.betweenClosed(
            lamp.offset(-RANGE, -RANGE, -RANGE), lamp.offset(RANGE, RANGE, RANGE))) {
      var block = level.getBlockState(p);
      if (!block.isCollisionShapeFullBlock(level, p)) continue;
      for (Direction dir : Direction.values()) {
        var normal = Vec3.atLowerCornerOf(dir.getNormal());
        var surface = Vec3.atCenterOf(p).add(normal.scale(.502));
        var toLight = light.subtract(surface);
        if (toLight.dot(normal) <= 0
            || toLight.lengthSqr() > RANGE * RANGE
            || level.getBlockState(p.relative(dir)).isSolidRender(level, p.relative(dir))) continue;
        // Cast toward the source. A hit on the light's own frame is valid.
        var hit =
            level.clip(
                new ClipContext(
                    surface,
                    light,
                    ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE,
                    Minecraft.getInstance().player));
        if (hit.getType() == HitResult.Type.MISS || hit.getBlockPos().equals(lamp))
          faces.computeIfAbsent(new Face(p.immutable(), dir), f -> new ArrayList<>()).add(lamp);
      }
    }
  }

  @SubscribeEvent
  public static void render(RenderLevelStageEvent e) {
    var mc = Minecraft.getInstance();
    if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS
        || mc.level == null
        || mc.player == null) return;
    var camera = e.getCamera().getPosition();
    long now = mc.level.getGameTime();
    if (mc.level != previous || now >= refreshed + 10 || now < refreshed) {
      previous = mc.level;
      refreshed = now;
      index(mc.level, BlockPos.containing(camera));
    }
    if (faces.isEmpty()) return;
    var pose = e.getPoseStack();
    pose.pushPose();
    pose.translate(-camera.x, -camera.y, -camera.z);
    var matrix = pose.last().pose();
    RenderSystem.setShader(GameRenderer::getPositionColorShader);
    RenderSystem.enableBlend();
    RenderSystem.defaultBlendFunc();
    RenderSystem.disableCull();
    RenderSystem.depthMask(false);
    var mesh = Tesselator.getInstance().getBuilder();
    mesh.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
    faces.forEach(
        (face, sources) -> {
          var normal = Vec3.atLowerCornerOf(face.normal().getNormal());
          var center = Vec3.atCenterOf(face.block()).add(normal.scale(.502));
          var u =
              face.normal().getAxis() == Direction.Axis.X ? new Vec3(0, 0, .5) : new Vec3(.5, 0, 0);
          var v = normal.cross(u);
          corner(mesh, matrix, center.subtract(u).subtract(v), sources);
          corner(mesh, matrix, center.add(u).subtract(v), sources);
          corner(mesh, matrix, center.add(u).add(v), sources);
          corner(mesh, matrix, center.subtract(u).add(v), sources);
        });
    BufferUploader.drawWithShader(mesh.end());
    RenderSystem.depthMask(true);
    RenderSystem.enableCull();
    RenderSystem.disableBlend();
    pose.popPose();
  }

  private static void corner(BufferBuilder mesh, Matrix4f matrix, Vec3 p, List<BlockPos> sources) {
    double nearest = RANGE;
    for (var source : sources) nearest = Math.min(nearest, p.distanceTo(Vec3.atCenterOf(source)));
    int alpha = (int) (68 * (1 - nearest / RANGE));
    mesh.vertex(matrix, (float) p.x, (float) p.y, (float) p.z)
        .color(158, 80, 231, alpha)
        .endVertex();
  }
}
