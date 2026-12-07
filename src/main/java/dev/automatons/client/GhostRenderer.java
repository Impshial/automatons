package dev.automatons.client;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import dev.automatons.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.ArmorStandModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.blockentity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client-only geometry. No block entities, entities or schematic blocks are added to the world. */
@Mod.EventBusSubscriber(modid = Automatons.ID, value = Dist.CLIENT)
public final class GhostRenderer {
  private static final int LIGHT = 15728880, OVERLAY = OverlayTexture.NO_OVERLAY;
  private static final MultiBufferSource.BufferSource buffers = MultiBufferSource.immediate(new BufferBuilder(262144));
  private static final Map<ChestType, ModelPart> chests = new EnumMap<>(ChestType.class);
  private static ModelPart banner, bedHead, bedFoot;
  private static final ResourceLocation BED = new ResourceLocation("textures/entity/bed/white.png");
  private static ArmorStandModel standModel;
  private static final ResourceLocation STAND = new ResourceLocation("textures/entity/armorstand/wood.png");
  private static final ResourceLocation BANNER = new ResourceLocation("textures/entity/banner/base.png");
  private static final ModelResourceLocation FRAME = new ModelResourceLocation(new ResourceLocation("minecraft", "item_frame"), "map=false");
  private static BuildingTemplate cached;
  private static BlockPos cachedAnchor;
  private static Direction cachedFront;
  private static final List<PreviewBlock> blocks = new ArrayList<>();
  private record PreviewBlock(BlockPos pos, BlockState state) {}

  @SubscribeEvent
  public static void render(RenderLevelStageEvent event) {
    var mc = Minecraft.getInstance();
    BuildingTemplate template = GhostPlacement.template;
    if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || template == null
        || mc.level == null || mc.player == null || !GhostPlacement.active()) return;
    BlockPos anchor = GhostPlacement.anchor;
    Direction front = GhostPlacement.front;
    if (cached != template || !anchor.equals(cachedAnchor) || front != cachedFront) {
      cached = template; cachedAnchor = anchor; cachedFront = front; blocks.clear();
      for (var cell : template.cells)
        if (!cell.state().isAir()) blocks.add(new PreviewBlock(template.world(anchor, front, cell.local()), cell.state().rotate(template.rotationFor(front))));
      if (blocks.stream().noneMatch(b -> b.pos.equals(anchor)))
        blocks.add(new PreviewBlock(anchor, Automatons.TOTEM.get().defaultBlockState()));
    }
    boolean invalid = !GhostPlacement.reason.isEmpty() && !GhostPlacement.reason.equals("Checking placement…");
    var camera = event.getCamera().getPosition();
    // Sort in world space, never interpolate anchor coordinates or frustum-cull by the Totem alone.
    blocks.sort(Comparator.comparingDouble((PreviewBlock b) -> camera.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(b.pos))).reversed());
    PoseStack pose = event.getPoseStack();
    pose.pushPose(); pose.translate(-camera.x, -camera.y, -camera.z);
    for (PreviewBlock block : blocks) {
      pose.pushPose(); pose.translate(block.pos.getX(), block.pos.getY(), block.pos.getZ());
      if (block.state.is(Blocks.CHEST)) chest(block.state, pose, invalid);
      else if (block.state.getBlock() instanceof BedBlock) bed(block.state,pose,invalid);
      else if (block.state.getBlock() instanceof AbstractBannerBlock) banner(block.state, pose, invalid);
      else if (block.state.is(Blocks.WATER)) water(pose, invalid);
      else if (block.state.getRenderShape() == RenderShape.MODEL) {
        int tint = mc.getBlockColors().getColor(block.state, mc.level, block.pos, 0);
        if (tint == -1) tint = 0xffffff;
        var renderer = mc.getBlockRenderer();
        renderer.getModelRenderer().renderModel(pose.last(), vertices(InventoryMenu.BLOCK_ATLAS, invalid), block.state,
            renderer.getBlockModel(block.state), ((tint >> 16) & 255) / 255f, ((tint >> 8) & 255) / 255f, (tint & 255) / 255f, LIGHT, OVERLAY);
      }
      pose.popPose();
    }
    for (var frame : template.frames) {
      BlockPos pos = template.world(anchor, front, frame.local());
      Direction facing = template.rotationFor(front).rotate(frame.facing());
      pose.pushPose(); pose.translate(pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
      pose.mulPose(Axis.YP.rotationDegrees(180 - facing.toYRot()));
      pose.translate(0, 0, -.46875);
      pose.pushPose(); pose.translate(-.5, -.5, -.5);
      mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(), vertices(InventoryMenu.BLOCK_ATLAS, invalid),
          Blocks.OAK_PLANKS.defaultBlockState(), mc.getModelManager().getModel(FRAME), 1, 1, 1, LIGHT, OVERLAY);
      pose.popPose(); pose.translate(0, 0, .03); pose.scale(.5f, .5f, .5f);
      mc.getItemRenderer().renderStatic(new ItemStack(frame.item()), ItemDisplayContext.FIXED, LIGHT, OVERLAY,
          pose, ignored -> vertices(InventoryMenu.BLOCK_ATLAS, invalid), mc.level, 0);
      pose.popPose();
    }
    if (!template.stands.isEmpty()) {
      if (standModel == null) standModel = new ArmorStandModel(ArmorStandModel.createBodyLayer().bakeRoot());
      ArmorStand stand = new ArmorStand(mc.level, 0, 0, 0);
      standModel.setupAnim(stand, 0, 0, 0, 0, 0);
      for (BlockPos local : template.stands) {
        BlockPos pos = template.world(anchor, front, local);
        pose.pushPose(); pose.translate(pos.getX() + .5, pos.getY() + 1.5, pos.getZ() + .5);
        pose.mulPose(Axis.YP.rotationDegrees(-front.toYRot())); pose.scale(1, -1, -1);
        standModel.renderToBuffer(pose, vertices(STAND, invalid), LIGHT, OVERLAY, 1, 1, 1, 1);
        pose.popPose();
      }
    }
    buffers.endBatch();
    BlockPos a = template.world(anchor, front, BlockPos.ZERO), b = template.world(anchor, front, template.size.offset(-1, -1, -1));
    AABB bounds = new AABB(Math.min(a.getX(), b.getX()), anchor.getY() + .04, Math.min(a.getZ(), b.getZ()),
        Math.max(a.getX(), b.getX()) + 1, anchor.getY() + .08, Math.max(a.getZ(), b.getZ()) + 1);
    var lines = buffers.getBuffer(RenderType.lines());
    LevelRenderer.renderLineBox(pose, lines, bounds, 1, invalid ? .15f : .85f, invalid ? .15f : .25f, 1);
    LevelRenderer.renderLineBox(pose, lines, new AABB(anchor).inflate(.015), 1, invalid ? .2f : 1, invalid ? .2f : 1, 1);
    if(GhostPlacement.bridge!=null)LevelRenderer.renderLineBox(pose,lines,new AABB(GhostPlacement.bridge.end).inflate(.02),invalid?1:.2f,invalid?.2f:1,.2f,1);
    buffers.endBatch(); pose.popPose();
  }

  private static void bed(BlockState state, PoseStack pose, boolean invalid) {
    if (bedHead == null) {
      bedHead = BedRenderer.createHeadLayer().bakeRoot();
      bedFoot = BedRenderer.createFootLayer().bakeRoot();
    }
    pose.pushPose();
    pose.translate(0,.5625,0);
    pose.mulPose(Axis.XP.rotationDegrees(90));
    pose.translate(.5,.5,.5);
    pose.mulPose(Axis.ZP.rotationDegrees(180 + state.getValue(BedBlock.FACING).toYRot()));
    pose.translate(-.5,-.5,-.5);
    (state.getValue(BedBlock.PART) == net.minecraft.world.level.block.state.properties.BedPart.HEAD
        ? bedHead : bedFoot).render(pose,vertices(BED,invalid),LIGHT,OVERLAY);
    pose.popPose();
  }

  private static void chest(BlockState state, PoseStack pose, boolean invalid) {
    ChestType type = state.getValue(ChestBlock.TYPE);
    ModelPart model = chests.computeIfAbsent(type, key -> switch (key) {
      case SINGLE -> ChestRenderer.createSingleBodyLayer().bakeRoot();
      case LEFT -> ChestRenderer.createDoubleBodyLeftLayer().bakeRoot();
      case RIGHT -> ChestRenderer.createDoubleBodyRightLayer().bakeRoot();
    });
    String suffix = type == ChestType.SINGLE ? "" : type == ChestType.LEFT ? "_left" : "_right";
    pose.pushPose(); pose.translate(.5, .5, .5); pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(ChestBlock.FACING).toYRot())); pose.translate(-.5, -.5, -.5);
    model.render(pose, vertices(new ResourceLocation("textures/entity/chest/normal" + suffix + ".png"), invalid), LIGHT, OVERLAY);
    pose.popPose();
  }

  private static void banner(BlockState state, PoseStack pose, boolean invalid) {
    if (banner == null) banner = BannerRenderer.createBodyLayer().bakeRoot();
    pose.pushPose(); pose.translate(.5, -.166667, .5);
    if (state.hasProperty(WallBannerBlock.FACING)) pose.mulPose(Axis.YP.rotationDegrees(-state.getValue(WallBannerBlock.FACING).toYRot()));
    pose.translate(0, -.3125, -.4375); pose.scale(.666667f, -.666667f, -.666667f);
    banner.getChild("pole").visible = false;
    banner.getChild("flag").xRot = -.05f;
    float[] color = ((AbstractBannerBlock) state.getBlock()).getColor().getTextureDiffuseColors();
    banner.render(pose, vertices(BANNER, invalid), LIGHT, OVERLAY, color[0], color[1], color[2], 1);
    pose.popPose();
  }

  private static void water(PoseStack pose, boolean invalid) {
    var sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(new ResourceLocation("block/water_still"));
    VertexConsumer out = vertices(InventoryMenu.BLOCK_ATLAS, invalid);
    // Static source-water surface and sides: no fluid simulation is run for the preview.
    float[][][] faces = {
      {{0,.88f,0},{0,.88f,1},{1,.88f,1},{1,.88f,0}},
      {{0,0,0},{0,.88f,0},{1,.88f,0},{1,0,0}},
      {{1,0,1},{1,.88f,1},{0,.88f,1},{0,0,1}},
      {{0,0,1},{0,.88f,1},{0,.88f,0},{0,0,0}},
      {{1,0,0},{1,.88f,0},{1,.88f,1},{1,0,1}}
    };
    for (var face : faces) for (int i = 0; i < 4; i++) {
      float[] p = face[i];
      out.vertex(pose.last().pose(), p[0], p[1], p[2]).color(65, 118, 225, 255)
          .uv(i < 2 ? sprite.getU0() : sprite.getU1(), i == 0 || i == 3 ? sprite.getV0() : sprite.getV1())
          .overlayCoords(OVERLAY).uv2(LIGHT).normal(pose.last().normal(), 0, 1, 0).endVertex();
    }
  }

  private static VertexConsumer vertices(ResourceLocation texture, boolean invalid) {
    VertexConsumer out = buffers.getBuffer(GhostType.of(texture));
    return new VertexConsumer() {
      public VertexConsumer vertex(double x, double y, double z) { out.vertex(x,y,z); return this; }
      public VertexConsumer color(int r, int g, int b, int a) {
        out.color(invalid ? Math.max(r, 180) : r, invalid ? g / 5 : g, invalid ? b / 5 : b, a * 95 / 255); return this;
      }
      public VertexConsumer uv(float u,float v) { out.uv(u,v); return this; }
      public VertexConsumer overlayCoords(int u,int v) { out.overlayCoords(u,v); return this; }
      public VertexConsumer uv2(int u,int v) { out.uv2(u,v); return this; }
      public VertexConsumer normal(float x,float y,float z) { out.normal(x,y,z); return this; }
      public void endVertex() { out.endVertex(); }
      public void defaultColor(int r,int g,int b,int a) { out.defaultColor(invalid ? Math.max(r,180) : r, invalid ? g/5 : g, invalid ? b/5 : b, a*95/255); }
      public void unsetDefaultColor() { out.unsetDefaultColor(); }
    };
  }

  /** Entity-format texture shader with alpha blending and no depth writes: terrain remains visible. */
  private static final class GhostType extends RenderType {
    private static final Map<ResourceLocation, RenderType> types = new HashMap<>();
    private GhostType() { super("ghost", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, false, true, () -> {}, () -> {}); }
    static RenderType of(ResourceLocation texture) {
      return types.computeIfAbsent(texture, key -> create("automatons_ghost", DefaultVertexFormat.NEW_ENTITY,
          VertexFormat.Mode.QUADS, 262144, false, true, CompositeState.builder()
              .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_SHADER).setTextureState(new TextureStateShard(key, false, false))
              .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setCullState(NO_CULL).setLightmapState(LIGHTMAP)
              .setOverlayState(OVERLAY).setWriteMaskState(COLOR_WRITE).setDepthTestState(LEQUAL_DEPTH_TEST)
              .createCompositeState(false)));
    }
  }
}
