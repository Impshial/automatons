package dev.automatons.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.automatons.*;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;


/** Local preview: terrain outlines for Pedestal networks and worksite ranges. */
@Mod.EventBusSubscriber(modid = Automatons.ID, value = Dist.CLIENT)
public final class RangeOverlay {
  private static TerrainOutline perimeter, building, placement;
  public static boolean forestry = true, mining = true;

  public static boolean available(Station station) {
    return station != null && station.isTotem() && switch (station.purpose) {
      case FARM, LUMBER, MINE, QUARRY -> true;
      default -> false;
    };
  }

  public static boolean shown(Station station) {
    if (station == null) return false;
    TerrainOutline outline = station.isTotem() ? building : perimeter;
    return outline != null && outline.matches(station);
  }

  public static void toggle(Station station) {
    if (station == null || station.getLevel() == null) return;
    if (station.isTotem()) {
      if (!available(station)) return;
      building = shown(station) ? null : new TerrainOutline(station);
      forestry = mining = true;
    } else {
      perimeter = shown(station) ? null : new TerrainOutline(station);
    }
  }

  @SubscribeEvent
  public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
    perimeter = building = placement = null;
  }

  static void placementPerimeter(net.minecraft.nbt.CompoundTag data) {
    var level = Minecraft.getInstance().level;
    placement = level != null && data.contains("Center")
        && level.dimension().location().toString().equals(data.getString("Dimension"))
        ? new TerrainOutline(level, BlockPos.of(data.getLong("Center"))) : null;
  }

  /** The same territory the player sees in the world, including Totem placement previews. */
  public static BlockPos visiblePerimeterCenter() {
    var level = Minecraft.getInstance().level;
    TerrainOutline outline = GhostPlacement.showFootprints() ? placement : perimeter;
    return outline != null && outline.valid(level) ? outline.center : null;
  }

  @SubscribeEvent
  public static void render(RenderLevelStageEvent event) {
    var mc = Minecraft.getInstance();
    if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS
        && mc.level != null
        && mc.player != null
        && (mc.player.getMainHandItem().is(Automatons.WAND.get())
            || mc.player.getOffhandItem().is(Automatons.WAND.get()))
        && mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit
        && mc.level.getBlockEntity(hit.getBlockPos()) instanceof Reservoir machine
        && machine.collector) {
      var pose = event.getPoseStack();
      var camera = event.getCamera().getPosition();
      pose.pushPose();
      pose.translate(-camera.x, -camera.y, -camera.z);
      RenderSystem.enableBlend();
      RenderSystem.defaultBlendFunc();
      RenderSystem.disableDepthTest();
      RenderSystem.depthMask(false);
      RenderSystem.setShader(GameRenderer::getPositionColorShader);
      var lines = Tesselator.getInstance().getBuilder();
      lines.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
      var bounds = LuminaCollection.bounds(hit.getBlockPos(), Balance.COLLECTOR_HEIGHT.get());
      lineBox(pose, lines, bounds, .85f, .73f, .96f, .9f);
      lineBox(
          pose,
          lines,
          new net.minecraft.world.phys.AABB(
              bounds.minX,
              hit.getBlockPos().getY() + .03,
              bounds.minZ,
              bounds.maxX,
              hit.getBlockPos().getY() + .03,
              bounds.maxZ),
          .85f,
          .73f,
          .96f,
          1);
      BufferUploader.drawWithShader(lines.end());
      RenderSystem.depthMask(true);
      RenderSystem.enableDepthTest();
      RenderSystem.disableBlend();
      pose.popPose();
    }
    if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || mc.level == null || mc.player == null)
      return;
    if (GhostPlacement.showFootprints()) {
      if (placement != null && placement.refresh(mc.level)) {
        var buffers = mc.renderBuffers().bufferSource();
        placement.draw(event.getPoseStack().last(), buffers.getBuffer(RenderType.lines()), event.getCamera().getPosition());
        buffers.endBatch(RenderType.lines());
      }
      return;
    }
    if (perimeter != null && !perimeter.refresh(mc.level)) perimeter = null;
    if (building != null && !building.refresh(mc.level)) building = null;
    if (perimeter == null && building == null) return;
    var buffers = mc.renderBuffers().bufferSource();
    var lines = buffers.getBuffer(RenderType.lines());
    var pose = event.getPoseStack().last();
    var camera = event.getCamera().getPosition();
    if (perimeter != null) perimeter.draw(pose, lines, camera);
    if (building != null && forestry) building.draw(pose, lines, camera);
    buffers.endBatch(RenderType.lines());
    if (building != null && mining && mc.level.hasChunkAt(building.center)
        && mc.level.getBlockEntity(building.center) instanceof Station station
        && station.mine != null && station.owns(mc.player)) renderMine(event, station);
  }

  private static void renderMine(RenderLevelStageEvent event, Station station) {
    var mc = Minecraft.getInstance();
    var pose = event.getPoseStack();
    var camera = event.getCamera().getPosition();
    pose.pushPose();
    pose.translate(-camera.x, -camera.y, -camera.z);
    RenderSystem.enableBlend();
    RenderSystem.defaultBlendFunc();
    RenderSystem.disableDepthTest();
    RenderSystem.depthMask(false);
    RenderSystem.setShader(GameRenderer::getPositionColorShader);
    var lines = Tesselator.getInstance().getBuilder();
    lines.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
    MinePlan m = station.mine;
    if (mining && m != null && m.quarry != null && m.quarry.minimum != null && m.quarry.maximum != null) {
      var q = m.quarry;
      lineBox(pose, lines, new net.minecraft.world.phys.AABB(
          q.minimum.getX(), q.bottomY, q.minimum.getZ(),
          q.maximum.getX() + 1, q.topY + 1, q.maximum.getZ() + 1), .7f, .55f, 1, .8f);
    }
    if (mining && m != null && m.entrance != null) {
      // Only declared mine geometry is visible; no world/ore scan occurs here.
      lineBox(
          pose,
          lines,
          new net.minecraft.world.phys.AABB(
              m.entrance.offset(-2, 0, -2), m.entrance.offset(3, 6, 3)),
          1,
          .7f,
          .2f,
          .8f);
      lineBox(
          pose,
          lines,
          new net.minecraft.world.phys.AABB(m.entrance.below(m.shaftDepth))
              .expandTowards(0, m.shaftDepth, 0),
          .7f,
          .55f,
          1,
          .8f);
      if (m.mode == MinePlan.Mode.TUNNEL) {
        int side = m.lateral == 0 ? 1 : m.lateral;
        for (int lane = Math.max(0, m.lane - 1); lane <= m.lane + 1; lane++) {
          BlockPos a = m.workAt(lane * 3 * side, -m.shaftDepth, 3),
              b = m.workAt(lane * 3 * side, 1 - m.shaftDepth, 34);
          if (MinePlan.inBounds(station, a) && MinePlan.inBounds(station, b))
            lineBox(pose, lines, box(a, b), 1, .65f, .15f, .75f);
        }
        lineBox(
            pose,
            lines,
            new net.minecraft.world.phys.AABB(m.tunnelColumn()).expandTowards(0, 1, 0),
            1,
            .95f,
            .55f,
            1);
      } else if (m.quarrySide != 0) {
        BlockPos q = m.quarryOrigin();
        lineBox(
            pose,
            lines,
            new net.minecraft.world.phys.AABB(q.offset(-2, -m.quarryLayer, -2), q.offset(3, 2, 3)),
            1,
            .65f,
            .15f,
            .8f);
        for (int d = Math.max(0, m.quarryLayer - 32); d <= m.quarryLayer; d++)
          lineBox(
              pose, lines, new net.minecraft.world.phys.AABB(m.step(d).below()), .7f, .55f, 1, .8f);
      }
    }
    BufferUploader.drawWithShader(lines.end());
    RenderSystem.depthMask(true);
    RenderSystem.enableDepthTest();
    RenderSystem.disableBlend();
    pose.popPose();
  }

  private static void lineBox(
      PoseStack pose,
      BufferBuilder b,
      net.minecraft.world.phys.AABB box,
      float r,
      float g,
      float blue,
      float a) {
    double[][] corners = {
      {box.minX, box.minY, box.minZ},
      {box.maxX, box.minY, box.minZ},
      {box.minX, box.maxY, box.minZ},
      {box.maxX, box.maxY, box.minZ},
      {box.minX, box.minY, box.maxZ},
      {box.maxX, box.minY, box.maxZ},
      {box.minX, box.maxY, box.maxZ},
      {box.maxX, box.maxY, box.maxZ}
    };
    for (int i = 0; i < 8; i++)
      for (int bit : new int[] {1, 2, 4})
        if ((i & bit) == 0) {
          for (int index : new int[] {i, i | bit}) {
            double[] p = corners[index];
            b.vertex(pose.last().pose(), (float) p[0], (float) p[1], (float) p[2])
                .color(r, g, blue, a)
                .endVertex();
          }
        }
  }

  private static net.minecraft.world.phys.AABB box(BlockPos a, BlockPos b) {
    return new net.minecraft.world.phys.AABB(
        Math.min(a.getX(), b.getX()),
        Math.min(a.getY(), b.getY()),
        Math.min(a.getZ(), b.getZ()),
        Math.max(a.getX(), b.getX()) + 1,
        Math.max(a.getY(), b.getY()) + 1,
        Math.max(a.getZ(), b.getZ()) + 1);
  }
}
