package dev.automatons.client;

import dev.automatons.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraftforge.client.event.InputEvent;
import org.lwjgl.glfw.GLFW;

/** Opt-in preview-only visual fixture, in the isolated Automatons Lab world. */
public final class GhostVisualReview {
  private static int tick;
  private static volatile boolean ready;
  private static final BlockPos SITE = new BlockPos(256, 100, 256);
  private static BlockPos frozenAnchor;
  private static Direction frozenFront;
  private static void server(java.util.function.Consumer<ServerPlayer> action) {
    var mc = Minecraft.getInstance();
    mc.getSingleplayerServer().execute(() -> {
      var p = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
      if (p != null) action.accept(p);
    });
  }
  private static void camera(ServerPlayer p, BlockPos at, double x, double y, double z) {
    p.setNoGravity(true); p.getAbilities().flying = true; p.onUpdateAbilities();
    double dx = .5 - x, dz = .5 - z, dy = .55 - y - p.getEyeHeight();
    float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
    float pitch = (float) -Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
    p.teleportTo(p.serverLevel(), at.getX() + x, at.getY() + y, at.getZ() + z, yaw, pitch);
  }
  private static void begin(ServerPlayer p) {
    TotemPlacement.cancel(p);
    WorldData.get(p.serverLevel()).protection.clear();
    camera(p, SITE, 17, 10, 20);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Automatons.TOTEM.get(), 2));
    // Exercise the actual BlockItem entry point rather than directly creating a preview packet.
    var hit = new BlockHitResult(Vec3.atCenterOf(SITE.below()).add(0, .5, 0), Direction.UP, SITE.below(), false);
    p.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(p, InteractionHand.MAIN_HAND, hit));
  }
  private static void choose(WorksitePurpose purpose) {
    var mc = Minecraft.getInstance();
    if (!(mc.screen instanceof GhostPlacement.Selector)) throw new IllegalStateException("Placement selector did not open");
    for (var child : mc.screen.children()) if (child instanceof Button b && b.getMessage().getString().equals(purpose.label)) { b.onPress(); return; }
    throw new IllegalStateException("Missing selector choice: " + purpose);
  }
  private static void click(boolean shift) {
    Minecraft.getInstance().player.setShiftKeyDown(shift);
    Minecraft.getInstance().player.input.shiftKeyDown = shift;
    GhostPlacement.mouse(new InputEvent.MouseButton.Pre(GLFW.GLFW_MOUSE_BUTTON_RIGHT, GLFW.GLFW_RELEASE, 0));
    GhostPlacement.mouse(new InputEvent.MouseButton.Pre(GLFW.GLFW_MOUSE_BUTTON_RIGHT, GLFW.GLFW_PRESS, shift ? GLFW.GLFW_MOD_SHIFT : 0));
    GhostPlacement.mouse(new InputEvent.MouseButton.Pre(GLFW.GLFW_MOUSE_BUTTON_RIGHT, GLFW.GLFW_RELEASE, 0));
    Minecraft.getInstance().player.setShiftKeyDown(false);
    Minecraft.getInstance().player.input.shiftKeyDown = false;
  }
  private static void shot(String name) {
    var mc = Minecraft.getInstance();
    Screenshot.grab(mc.gameDirectory, "automatons-ghost-" + name + ".png", mc.getMainRenderTarget(), c -> {});
    System.out.println("AUTOMATONS_GHOST_IMAGE " + name);
  }
  public static void tick() {
    if (tick > 0 && !ready) return;
    var mc = Minecraft.getInstance(); int t = ++tick;
    mc.player.setNoGravity(true); mc.player.getAbilities().flying = true; mc.player.setDeltaMovement(Vec3.ZERO);
    try {
      if (t == 1) {
        mc.options.guiScale().set(2); mc.resizeDisplay();
        server(p -> {
          p.setGameMode(GameType.CREATIVE); p.getAbilities().flying = true; p.onUpdateAbilities();
          var level = p.serverLevel(); level.setDayTime(6000); level.setWeatherParameters(0, 100000, false, false);
          for (int x = -32; x <= 32; x++) for (int z = -32; z <= 32; z++) {
            level.setBlock(SITE.offset(x, -1, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            for (int y = 0; y < 30; y++) {
              BlockPos pos = SITE.offset(x, y, z);
              if (!level.getBlockState(pos).isAir()) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
          }
          // An ordinary tree must remain visible without becoming a protected-area error.
          level.setBlock(SITE.offset(6, 0, 4), Blocks.OAK_LOG.defaultBlockState(), 3);
          level.setBlock(SITE.offset(6, 1, 4), Blocks.OAK_LOG.defaultBlockState(), 3);
          level.setBlock(SITE.offset(6, 2, 4), Blocks.OAK_LEAVES.defaultBlockState(), 3);
          begin(p);
          ready = true;
        });
      }
      if (t == 60) shot("01-selector");
      if (t == 65) choose(WorksitePurpose.LUMBER);
      if (t == 85) shot("02-moving");
      if (t == 90) click(false);
      if (t == 110) {
        if (!GhostPlacement.frozen) throw new IllegalStateException("First click did not freeze");
        frozenAnchor = GhostPlacement.anchor; frozenFront = GhostPlacement.front; shot("03-frozen");
        server(p -> camera(p, frozenAnchor, -18, 8, 14));
      }
      if (t == 135) {
        if (!frozenAnchor.equals(GhostPlacement.anchor) || frozenFront != GhostPlacement.front) throw new IllegalStateException("Frozen preview moved during inspection");
        shot("04-inspect-other-side"); server(p -> camera(p, frozenAnchor, .5, 0, -3));
      }
      if (t == 160) {
        if (!TotemPlacement.hitsTotem(mc.player, GhostPlacement.anchor))
          throw new IllegalStateException("Inspection camera does not target the ghost Totem: " + mc.player.position());
        click(true);
      }
      if (t == 180) {
        if (GhostPlacement.frozen || GhostPlacement.purpose != WorksitePurpose.LUMBER) throw new IllegalStateException("Reposition lost the building or stayed frozen");
        server(p -> camera(p, SITE, 17, 10, 20));
      }
      if (t >= 200 && t <= 260 && (t - 200) % 20 == 0) {
        shot("05-rotation-" + GhostPlacement.front.getName());
        GhostPlacement.key(new InputEvent.Key(GLFW.GLFW_KEY_R, 0, GLFW.GLFW_PRESS, 0));
      }
      if (t == 280) {
        var at = GhostPlacement.anchor;
        server(p -> WorldData.get(p.serverLevel()).protection.put(new net.minecraft.world.level.ChunkPos(at).toLong(), p.getUUID()));
      }
      if (t == 300) click(false);
      if (t == 320) {
        if (!GhostPlacement.frozen || !GhostPlacement.reason.equals("Protected area")) throw new IllegalStateException("Protected placement not red/frozen");
        shot("06-protected"); mc.pauseGame(false);
      }
      if (t == 340 && GhostPlacement.active()) throw new IllegalStateException("Escape failed to cancel");
      // Render every current plan, including water, storage, courtyard and pasture boundaries.
      int index = (t - 360) / 80, step = (t - 360) % 80;
      if (t >= 360 && index < 11) {
        WorksitePurpose purpose = WorksitePurpose.of(index + 1);
        if (step == 0) server(GhostVisualReview::begin);
        if (step == 20) choose(purpose);
        if (step == 35) click(false);
        if (step == 55) shot("plan-" + purpose.name().toLowerCase(java.util.Locale.ROOT));
        if (step == 70) GhostPlacement.cancel();
      }
      if (t == 1250) {
        System.out.println("AUTOMATONS_GHOST_VISUAL_COMPLETE");
        mc.stop();
      }
    } catch (Throwable error) {
      error.printStackTrace(); System.out.println("AUTOMATONS_GHOST_VISUAL_FAILED " + error);
      mc.stop();
    }
  }
}
