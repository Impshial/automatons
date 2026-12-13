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
  private static HouseDesign selectedHouse;
  private static volatile boolean houseCommitted;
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
    for (var child : mc.screen.children()) if (child instanceof Button b && b.getMessage().getString().equals(ProfessionScreen.chooserLabel(purpose,mc.font,b.getWidth()))) { b.onPress(); return; }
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
    if (Boolean.getBoolean("automatons.footprintsReview")) {
      footprints();
      return;
    }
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
          if (Boolean.getBoolean("automatons.housingReview")) {
            BlockPos pos = SITE.west(28);
            level.setBlock(pos, Automatons.PEDESTAL.get().defaultBlockState(), 3);
            var pedestal = (Station) level.getBlockEntity(pos);
            pedestal.owner = p.getUUID();
            pedestal.registerHome();
          }
          if (Boolean.getBoolean("automatons.pedestalReview")) camera(p, SITE, .5, 1, 6);
          else begin(p);
          ready = true;
        });
      }
      if (Boolean.getBoolean("automatons.pedestalReview")) {
        pedestalReview(t);
        return;
      }
      if (Boolean.getBoolean("automatons.housingReview")) {
        housing(t);
        return;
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

  private static void footprintSite(ServerPlayer player, Station pedestal, BlockPos anchor, boolean finished) {
    var level = player.serverLevel();
    level.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    var site = (Station) level.getBlockEntity(anchor);
    site.owner = player.getUUID();
    site.logisticsHome = pedestal.identity;
    site.orientation = Direction.EAST;
    if (!site.configure(WorksitePurpose.HOUSE)) throw new IllegalStateException(site.setupIssue);
    var project = site.project();
    if (finished) {
      var template = project.template(level);
      for (var cell : template.cells) {
        var at = template.world(anchor, project.front, cell.local());
        if (!at.equals(anchor)) level.setBlock(at, cell.state().rotate(template.rotationFor(project.front)), 2);
      }
      project.reuseExisting(level);
      project.ready = true;
      site.changed();
    }
  }

  private static void footprintServer(java.util.function.Consumer<ServerPlayer> action) {
    ready = false;
    server(p -> {
      try { action.accept(p); ready = true; }
      catch (Throwable failure) {
        failure.printStackTrace();
        Minecraft.getInstance().execute(Minecraft.getInstance()::stop);
      }
    });
  }

  private static void footprints() {
    if (tick > 0 && !ready) return;
    int t = ++tick;
    var mc = Minecraft.getInstance();
    try {
      if (t == 1) {
        mc.setScreen(null);
        footprintServer(p -> {
          p.setGameMode(GameType.CREATIVE);
          var level = p.serverLevel();
          level.setDayTime(6000);
          for (var ground : BlockPos.betweenClosed(SITE.offset(-30,-1,-25), SITE.offset(30,-1,36)))
            level.setBlock(ground, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
          BlockPos home = SITE.east(112);
          level.setBlock(home, Automatons.PEDESTAL.get().defaultBlockState(), 3);
          var pedestal = (Station) level.getBlockEntity(home);
          pedestal.owner = p.getUUID();
          pedestal.registerHome();
          footprintSite(p, pedestal, SITE.west(7), true);
          footprintSite(p, pedestal, SITE.east(10), false);
          camera(p, SITE, 4, 16, 22);
          p.getInventory().setItem(0, new ItemStack(Automatons.TOTEM.get(), 2));
          p.getInventory().setItem(1, ItemStack.EMPTY);
          p.inventoryMenu.broadcastChanges();
        });
      }
      if (t == 25) { mc.setScreen(null); mc.player.getInventory().selected = 0; }
      if (t == 82) {
        for (var at : java.util.List.of(SITE.west(7), SITE.east(10))) {
          if (!(mc.level.getBlockEntity(at) instanceof Station s) || s.buildOutlineMin == null
              || s.buildOutlineMax == null) throw new IllegalStateException("Missing footprint at " + at);
        }
        if (!GhostPlacement.showFootprints() || GhostPlacement.active() || mc.screen != null)
          throw new IllegalStateException("Selecting a Totem did not show only the placement outlines");
        shot("hotbar-footprint");
        mc.player.getInventory().selected = 1;
      }
      if (t == 95) {
        if (GhostPlacement.showFootprints()) throw new IllegalStateException("Footprints survived deselection");
        shot("hotbar-deselected");
        mc.player.getInventory().selected = 0;
      }
      if (t == 108) {
        if (!GhostPlacement.showFootprints()) throw new IllegalStateException("Reselection did not restore outlines");
        footprintServer(p -> {
          var at = SITE.south(23);
          camera(p, at, .5, 0, -3);
          var ground = at.below();
          var hit = new BlockHitResult(Vec3.atCenterOf(ground).add(0,.5,0), Direction.UP, ground, false);
          p.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(p, InteractionHand.MAIN_HAND, hit));
          var session = TotemPlacement.session(p);
          if (session == null) throw new IllegalStateException("Totem did not enter placement");
          for (int action : new int[]{TotemPlacement.SELECT, TotemPlacement.RELEASE, TotemPlacement.PRESS,
              TotemPlacement.RELEASE, TotemPlacement.PRESS}) {
            TotemPlacement.handle(p, new TotemPlacement.Action(session.token, session.sequence + 1, session.revision,
                action, WorksitePurpose.BUILDER.ordinal(), at, session.front, false));
          }
          if (!(p.serverLevel().getBlockEntity(at) instanceof Station site) || site.project() == null)
            throw new IllegalStateException("Totem did not commit: " + session.reason);
        });
      }
      if (t == 135) {
        if (GhostPlacement.showFootprints() || GhostPlacement.active() ||
            !mc.player.getMainHandItem().is(Automatons.TOTEM.get().asItem()))
          throw new IllegalStateException("Placement from a retained stack left footprints visible");
        mc.player.getInventory().selected = 1;
      }
      if (t == 139) mc.player.getInventory().selected = 0;
      if (t == 145) {
        if (!GhostPlacement.showFootprints()) throw new IllegalStateException("Placed stack did not rearm");
        System.out.println("TOTEM_FOOTPRINT_REVIEW_COMPLETE");
        mc.stop();
      }
    } catch (Throwable error) { error.printStackTrace(); mc.stop(); }
  }

  private static int noticeStage, nextNoticeStep;
  private static volatile boolean moved;

  private static boolean placePedestal(ServerPlayer p, BlockPos pos, ItemStack item) {
    var level = p.serverLevel();
    level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 3);
    p.setItemInHand(InteractionHand.MAIN_HAND, item);
    var hit = new BlockHitResult(Vec3.atCenterOf(pos.below()).add(0, .5, 0), Direction.UP, pos.below(), false);
    return item.useOn(new net.minecraft.world.item.context.UseOnContext(p, InteractionHand.MAIN_HAND, hit)).consumesAction();
  }

  private static void checkBuildingButtons(net.minecraft.client.gui.screens.Screen screen) {
    var choices = WorksitePurpose.BUILD_CHOICES;
    var buttons = screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
        .filter(b -> choices.stream().anyMatch(p -> b.getMessage().getString().equals(
            ProfessionScreen.chooserLabel(p,Minecraft.getInstance().font,b.getWidth()))))
        .sorted(java.util.Comparator.comparingInt(Button::getY).thenComparingInt(Button::getX)).toList();
    if (buttons.size()!=choices.size()) throw new IllegalStateException("Missing building choices: "+buttons.size());
    var layout=new BuildingChooser(choices.size()-2,0);
    for (int i=0;i<buttons.size();i++) {
      var button=buttons.get(i);
      if(!button.getMessage().getString().equals(ProfessionScreen.chooserLabel(choices.get(i),Minecraft.getInstance().font,button.getWidth()))
          || button.getX()!=buttons.get(layout.visible(i).column()).getX()
          || (i>0 && ((button.getY()==buttons.get(i-1).getY()) != (layout.visible(i).row()==layout.visible(i-1).row()))))
        throw new IllegalStateException("Incorrect chooser position for "+choices.get(i));
    }
  }

  private static void pedestalReview(int t) {
    var mc = Minecraft.getInstance();
    float alpha = PedestalNotice.opacity();
    if (t > 600) throw new IllegalStateException("Pedestal review stalled at stage " + noticeStage + ", screen " + mc.screen);
    if (t == 40) server(p -> placePedestal(p, SITE, new ItemStack(Automatons.PEDESTAL.get())));
    if (noticeStage == 0 && alpha == 1) {
      noticeStage = 1;
      nextNoticeStep = t + 3;
    } else if (noticeStage == 1 && t >= nextNoticeStep && alpha == 1) {
      shot("pedestal-created");
      noticeStage++;
    } else if (noticeStage == 2 && alpha > 0 && alpha < .75f) {
      shot("pedestal-fading");
      noticeStage++;
    } else if (noticeStage == 3 && alpha == 0) {
      shot("pedestal-expired");
      noticeStage++;
      server(p -> {
        var level = p.serverLevel();
        var old = (Station) level.getBlockEntity(SITE);
        old.registerHome();
        var item = PedestalNetworks.pack(old);
        level.removeBlock(SITE, false);
        var next = SITE.east(3);
        moved = placePedestal(p, next, item)
            && level.getBlockEntity(next) instanceof Station restored && restored.identity.equals(old.identity)
            && !placePedestal(p, SITE.west(2), new ItemStack(Automatons.PEDESTAL.get()));
      });
    } else if (noticeStage == 4) {
      if (alpha > 0) throw new IllegalStateException("Relocating or rejecting a Pedestal repeated the title");
      if (moved) { noticeStage++; nextNoticeStep = t + 30; }
    } else if (noticeStage == 5) {
      if (alpha > 0) throw new IllegalStateException("Unexpected network creation notice");
      if (t >= nextNoticeStep) {
        noticeStage++;
        server(p -> placePedestal(p, SITE.east(300), new ItemStack(Automatons.PEDESTAL.get())));
      }
    } else if (noticeStage == 6 && alpha == 1) {
      noticeStage++;
      server(GhostVisualReview::begin);
    } else if (noticeStage == 7 && mc.screen instanceof GhostPlacement.Selector) {
      checkBuildingButtons(mc.screen);
      if (alpha > 0) return;
      shot("building-order");
      GhostPlacement.cancel();
      noticeStage++;
      server(p -> {
        var pos = SITE.north(3);
        var level = p.serverLevel();
        level.setBlock(pos, Automatons.TOTEM.get().defaultBlockState(), 3);
        var station = (Station) level.getBlockEntity(pos);
        station.owner = p.getUUID();
        station.changed();
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        camera(p, pos, .5, 1, 3);
      });
    } else if (noticeStage == 8 && mc.screen == null && mc.level.getBlockEntity(SITE.north(3)) instanceof Station
        && mc.player.distanceToSqr(Vec3.atCenterOf(SITE.north(3))) < 64) {
      var pos = SITE.north(3);
      mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
          new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false));
      noticeStage++;
    } else if (noticeStage == 9 && mc.screen instanceof ProfessionScreen) {
      checkBuildingButtons(mc.screen);
      noticeStage++;
      net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(GhostVisualReview::capturePlacedChooser);
    } else if (noticeStage == 11 && t >= nextNoticeStep) {
      noticeStage++;
      System.out.println("AUTOMATONS_PEDESTAL_REVIEW_COMPLETE");
      mc.stop();
    }
  }

  private static void capturePlacedChooser(net.minecraftforge.client.event.ScreenEvent.Render.Post event) {
    if (noticeStage != 10 || !(event.getScreen() instanceof ProfessionScreen)) return;
    event.getGuiGraphics().flush();
    shot("totem-building-order");
    noticeStage++;
    nextNoticeStep = tick + 5;
  }

  private static void housing(int t) {
    var mc = Minecraft.getInstance();
    if (t == 60) { shot("housing-selector"); choose(WorksitePurpose.HOUSE); }
    if (t == 85) {
      selectedHouse = GhostPlacement.houseDesign;
      GhostPlacement.key(new InputEvent.Key(GLFW.GLFW_KEY_R, 0, GLFW.GLFW_PRESS, 0));
    }
    if (t == 100) click(false);
    if (t == 120) {
      if (!GhostPlacement.frozen) throw new IllegalStateException("House did not freeze");
      frozenAnchor = GhostPlacement.anchor;
      frozenFront = GhostPlacement.front;
      server(p -> camera(p, frozenAnchor, .5 + 10 * frozenFront.getStepX(), 2.5, .5 + 10 * frozenFront.getStepZ()));
      GhostPlacement.key(new InputEvent.Key(GLFW.GLFW_KEY_B, 0, GLFW.GLFW_PRESS, 0));
    }
    if (t >= 140 && t < 300 && (t-140)%20 == 0) {
      if (!(mc.screen instanceof GhostPlacement.HouseOptions selector)
          || GhostPlacement.houseDesign != selectedHouse || !frozenAnchor.equals(GhostPlacement.anchor)
          || frozenFront != GhostPlacement.front) throw new IllegalStateException("House selector lost placement");
      shot("housing-" + selectedHouse.blueprint);
      if (selector.mouseScrolled(0, 0, -1)) throw new IllegalStateException("Off-selector scroll captured");
      selector.mouseScrolled(selector.width/2.0, selector.height-60, -1);
      selectedHouse = selectedHouse.cycle(1);
    }
    if (t == 310) {
      if (selectedHouse != GhostPlacement.houseDesign) throw new IllegalStateException("House scroll failed to wrap");
      mc.screen.onClose();
      server(p -> camera(p, frozenAnchor, .5, 0, -3));
    }
    if (t == 335) click(false);
    if (t == 355) server(p -> {
      var level = p.serverLevel();
      if (!(level.getBlockEntity(frozenAnchor) instanceof Station s) || s.project() == null
          || s.project().houseDesign != selectedHouse || s.project().front != frozenFront) return;
      var w = Automatons.LUMBERTON.get().create(level);
      BlockPos at = SITE.east(16);
      w.moveTo(Vec3.atBottomCenterOf(at));
      w.setNoAi(true);
      w.modules.setStackInSlot(0, new ItemStack(Automatons.CHARGE_MODULE.get()));
      w.operating(123_500);
      level.addFreshEntity(w);
      p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
      camera(p, at, .5, 0, -2.5);
      houseCommitted = true;
    });
    if (t == 415) {
      if (!houseCommitted || GhostPlacement.active()
          || !(mc.hitResult instanceof EntityHitResult hit) || !(hit.getEntity() instanceof Lumberton))
        throw new IllegalStateException("Committed house or charge tooltip target missing");
      shot("housing-charge");
    }
    if (t == 430) { System.out.println("AUTOMATONS_HOUSING_VISUAL_COMPLETE"); mc.stop(); }
  }
}
