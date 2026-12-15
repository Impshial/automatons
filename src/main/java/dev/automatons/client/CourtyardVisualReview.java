package dev.automatons.client;

import dev.luminancy.Luminall;
import dev.luminancy.LuminallTankBlockEntity;
import dev.automatons.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.network.NetworkHooks;

/** Additional opt-in, disposable packaged-client evidence for the courtyard update. */
public final class CourtyardVisualReview {
  private static final BlockPos SITE = new BlockPos(82, 64, 70), HOME = new BlockPos(68, 64, 70);
  private static volatile int guardId, enemyId;

  private static void server(Consumer<ServerPlayer> work) {
    var mc = Minecraft.getInstance();
    mc.getSingleplayerServer()
        .execute(
            () ->
                work.accept(
                    mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID())));
  }

  private static void capture(String name) {
    var mc = Minecraft.getInstance();
    Screenshot.grab(
        mc.gameDirectory,
        "automatons-courtyard-" + name + ".png",
        mc.getMainRenderTarget(),
        c -> {});
  }

  private static void press(String text) {
    Minecraft.getInstance().screen.children().stream()
        .filter(c -> c instanceof Button b && b.active && b.getMessage().getString().equals(text))
        .map(c -> (Button) c)
        .findFirst()
        .orElseThrow(() -> new IllegalStateException("Missing " + text))
        .onPress();
  }

  private static void openSite(ServerPlayer p) {
    var site = (Station) p.serverLevel().getBlockEntity(SITE);
    p.teleportTo(p.serverLevel(), 82.5, 64, 68.5, 0, 0);
    NetworkHooks.openScreen(
        p,
        site,
        b -> {
          b.writeBoolean(false);
          b.writeBlockPos(SITE);
        });
  }

  private static void setup(ServerPlayer p) {
    p.closeContainer();
    var level = p.serverLevel();
    p.teleportTo(level, 82.5, 80, 88.5, 0, 60);
    for (int x = 65; x <= 110; x++)
      for (int z = 65; z <= 115; z++) {
        level.setBlock(new BlockPos(x, 63, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
        for (int y = 64; y < 88; y++)
          level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
      }
    level.setBlock(HOME, Automatons.PEDESTAL.get().defaultBlockState(), 3);
    var home = (Station) level.getBlockEntity(HOME);
    home.owner = p.getUUID();
    home.registerHome();
    level.setBlock(SITE, Automatons.TOTEM.get().defaultBlockState(), 3);
    var site = (Station) level.getBlockEntity(SITE);
    site.owner = p.getUUID();
    site.logisticsHome = home.identity;
    site.purpose = WorksitePurpose.LUMINA;
    site.customName = "Courtyard Service and Garden Supply Hub";
    BuildingProject project = new BuildingProject();
    project.anchor = SITE;
    project.owner = p.getUUID();
    project.home = home.identity;
    project.totem = site.identity;
    project.front = Direction.SOUTH;
    project.purpose = site.purpose;
    project.approved = project.ready = true;
    WorldData.get(level).buildings.put(site.identity, project);
    var template = project.template(level);
    for (var cell : template.cells) {
      var pos = template.world(SITE, project.front, cell.local());
      if (!pos.equals(SITE))
        level.setBlock(pos, cell.state().rotate(template.rotationFor(project.front)), 3);
      project.completed.add(pos.asLong());
    }
    var layout = new SiteLayout(project, level);
    int i = 0;
    var flowers = List.of(Blocks.DANDELION, Blocks.POPPY, Blocks.CORNFLOWER, Blocks.ALLIUM);
    for (var pos : layout.plantingCells())
      level.setBlock(pos, flowers.get(i++ % flowers.size()).defaultBlockState(), 3);
    site.chests.addAll(project.chests(level));
    site.changed();
    BlockPos tank = new BlockPos(99, 64, 104);
    level.setBlock(tank, Luminall.COLLECTOR.get().defaultBlockState(), 3);
    level.setBlock(tank.above(), Luminall.TANK.get().defaultBlockState(), 3);
    ((LuminallTankBlockEntity) level.getBlockEntity(tank))
        .tank.fill(
            new net.minecraftforge.fluids.FluidStack(Luminall.SOURCE.get(), 1000),
            net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
    var guard = Automatons.GUARDINGTON.get().create(level);
    guard.owner = p.getUUID();
    guard.home = HOME;
    guard.homeId = home.identity;
    guard.authorized = true;
    guard.setNoAi(true);
    guard.setJob(WorkerJob.GUARDINGTON);
    guard.operating(200000);
    guard.moveTo(99.5, 64, 100.5);
    level.addFreshEntity(guard);
    guard.guarding.protect(site);
    guardId = guard.getId();
    p.getAbilities().flying = true;
    p.onUpdateAbilities();
    p.teleportTo(level, 107.5, 91, 112.5, 137, 53);
  }

  private static Lumberton guard() {
    var entity = Minecraft.getInstance().level.getEntity(guardId);
    if (!(entity instanceof Lumberton worker))
      throw new IllegalStateException("Guard not synchronized to client");
    return worker;
  }

  private static final class GuardView extends Screen {
    GuardView() {
      super(Component.literal("Guardian — synchronized game entity"));
    }

    @Override
    public boolean isPauseScreen() {
      return false;
    }

    @Override
    public void render(GuiGraphics g, int x, int y, float partial) {
      g.fill(0, 0, width, height, 0xffb8b8b8);
      var w = guard();
      g.drawCenteredString(font, title, width / 2, 12, 0xff303030);
      g.drawCenteredString(
          font,
          w.operating() == 0 ? "Powered down" : w.combatEyes() ? "In combat" : "At rest",
          width / 2,
          30,
          0xff303030);
      InventoryScreen.renderEntityInInventoryFollowsMouse(
          g, width / 2, height - 30, Math.min(75, (height - 60) / 3), 18, -2, w);
    }
  }

  public static void tick(int tick) {
    var mc = Minecraft.getInstance();
    if (tick == 1) server(CourtyardVisualReview::setup);
    if (tick == 40) capture("garden-overview");
    if (tick == 50) server(p -> p.teleportTo(p.serverLevel(), 82.5, 67, 108.5, 180, 12));
    if (tick == 75) capture("fountain-and-open-tower");
    if (tick == 85) server(p -> p.teleportTo(p.serverLevel(), 102.5, 65, 107.5, 135, 12));
    if (tick == 110) capture("purple-tank-on-collector");
    if (tick == 120) mc.setScreen(new GuardView());
    if (tick == 140) {
      if (guard().combatEyes()) throw new IllegalStateException("Idle guard red");
      capture("guard-normal");
    }
    if (tick == 150)
      server(
          p -> {
            var w = (Lumberton) p.serverLevel().getEntity(guardId);
            w.setNoAi(false);
            var mob = EntityType.ZOMBIE.create(p.serverLevel());
            mob.setNoAi(true);
            mob.setInvulnerable(true);
            mob.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            mob.moveTo(w.position().add(3, 0, 0));
            p.serverLevel().addFreshEntity(mob);
            enemyId = mob.getId();
          });
    if (tick == 190) {
      if (!guard().combatEyes()) throw new IllegalStateException("Combat eyes not synchronized");
      capture("guard-combat-red");
    }
    if (tick == 200) server(p -> p.serverLevel().getEntity(enemyId).discard());
    if (tick == 225) {
      if (guard().combatEyes()) throw new IllegalStateException("Combat eyes did not clear");
      capture("guard-combat-ended");
    }
    if (tick == 235) server(p -> ((Lumberton) p.serverLevel().getEntity(guardId)).operating(0));
    if (tick == 260) {
      if (guard().operating() != 0 || guard().combatEyes())
        throw new IllegalStateException("Powered-down eye precedence failed");
      capture("guard-powered-down");
    }
    if (tick == 270) server(p -> {
      var site = (Station)p.serverLevel().getBlockEntity(SITE);
      site.project().ready = false;
      openSite(p);
    });
    if (tick == 300) {
      capture("totem-overview");
      press("Build List");
    }
    if (tick == 320) capture("terrain-build-list");
    if (tick == 330) {
      org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 640, 480);
      mc.options.guiScale().set(4);
      mc.resizeDisplay();
    }
    if (tick == 350) capture("small-window-build-list");
    if (tick == 360) {
      mc.screen.keyPressed(256, 0, 0);
      server(p -> ((Station)p.serverLevel().getBlockEntity(SITE)).project().ready = true);
      press("Workers");
    }
    if (tick == 395) press("Find Worker");
    if (tick == 415) {
      if (!guard().isCurrentlyGlowing())
        throw new IllegalStateException("Find Worker did not reach server");
      capture("small-window-find-worker");
    }
    if (tick == 425)
      server(
          p -> {
            var w = (Lumberton) p.serverLevel().getEntity(guardId);
            p.teleportTo(p.serverLevel(), w.getX() + 2, w.getY(), w.getZ(), 90, 0);
            NetworkHooks.openScreen(
                p,
                w,
                b -> {
                  b.writeBoolean(true);
                  b.writeInt(w.getId());
                  b.writeVarInt(w.cargo.getSlots());
                });
          });
    if (tick == 450) {
      capture("small-window-worker-status");
      press("Inventory");
    }
    if (tick == 470) capture("small-window-worker-inventory");
    if (tick == 480)
      server(
          p -> {
            p.closeContainer();
            p.teleportTo(p.serverLevel(), 102.5, 64, 108.5, 180, 0);
            var m = MachineParts.ENTITY.get().create(p.serverLevel());
            m.owner = p.getUUID();
            m.homeId = ((Station) p.serverLevel().getBlockEntity(HOME)).identity;
            m.home = HOME;
            m.grid = new BlockPos(102, 64, 105);
            m.heading = Direction.SOUTH;
            m.fuel = 18000;
            ItemStack card = new ItemStack(MachineParts.item("program"));
            card.getOrCreateTag().putString("ProgramName", "Courtyard supply route");
            card.getOrCreateTag().putString("Text", "N10\nE5\nDROPOFF\nS10\nW5");
            m.equipment.setStackInSlot(1, card);
            m.cargo.setStackInSlot(0, new ItemStack(Items.STONE_BRICKS, 64));
            m.snap();
            m.sync();
            p.serverLevel().addFreshEntity(m);
            m.open(p);
          });
    if (tick == 505) {
      capture("small-window-machine-controls");
      press("Select pedestal");
    }
    if (tick == 525) {
      capture("small-window-machine-chooser");
      mc.screen.keyPressed(256, 0, 0);
      press("Program");
    }
    if (tick == 545) {
      capture("small-window-machine-program");
      press("Storage");
    }
    if (tick == 565) capture("small-window-machine-storage");
    if (tick == 575)
      server(
          p -> {
            p.closeContainer();
            p.teleportTo(p.serverLevel(), 68.5, 64, 68.5, 0, 0);
            var home = (Station) p.serverLevel().getBlockEntity(HOME);
            NetworkHooks.openScreen(
                p,
                home,
                b -> {
                  b.writeBoolean(false);
                  b.writeBlockPos(HOME);
                });
          });
    if (tick == 600) {
      capture("small-window-pedestal");
      mc.screen.children().stream()
          .filter(
              c ->
                  c instanceof Button b
                      && b.active
                      && b.getMessage().getString().startsWith("Build Lists"))
          .map(c -> (Button) c)
          .findFirst()
          .orElseThrow()
          .onPress();
    }
    if (tick == 620) {
      capture("small-window-pedestal-build-lists");
      mc.screen.keyPressed(258, 0, 0);
      mc.screen.keyPressed(257, 0, 0);
    }
    if (tick == 640) capture("small-window-pedestal-keyboard-selection");
    if (tick == 650) {
      var screen = (WorkScreen) mc.screen;
      screen.buildPopup = false;
      press("Town");
      server(p -> {
        var home = (Station) p.serverLevel().getBlockEntity(HOME);
        var site = (Station) p.serverLevel().getBlockEntity(SITE);
        var worker = Automatons.LUMBERTON.get().create(p.serverLevel());
        worker.owner = p.getUUID(); worker.home = HOME; worker.homeId = home.identity;
        worker.totem = SITE; worker.totemId = site.identity; worker.setJob(WorkerJob.LUMINARITON);
        worker.setCustomName(Component.literal("Mira")); worker.setNoAi(true);
        worker.setHealth(23); worker.operating(148000); worker.moveTo(83.5, 64, 75.5);
        p.serverLevel().addFreshEntity(worker); site.workers.add(worker.getUUID());
        worker.blocked(SITE.east(3), "Storage chest is full", "Make room in the chest so supplies can be stored.");
        WorkerIdentity.update(worker, "Deployed");
        WorkerIdentity.update((Lumberton)p.serverLevel().getEntity(guardId), "Deployed");
      });
    }
    if (tick == 680) capture("small-window-town-buildings");
    if (tick == 690) ((WorkScreen)mc.screen).townDialog.tab = 1;
    if (tick == 710) capture("small-window-town-guards");
    if (tick == 720) ((WorkScreen)mc.screen).townDialog.tab = 2;
    if (tick == 740) capture("small-window-town-errors");
    if (tick == 750) {
      org.lwjgl.glfw.GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1280, 960);
      mc.options.guiScale().set(2); mc.resizeDisplay();
    }
    if (tick == 780) capture("town-errors");
    if (tick == 790) ((WorkScreen)mc.screen).townDialog.tab = 0;
    if (tick == 810) capture("town-buildings");
    if (tick == 820) {
      System.out.println("AUTOMATONS_TOWN_VISUAL_COMPLETE");
      System.out.println("AUTOMATONS_COURTYARD_VISUAL_COMPLETE");
      System.out.println("AUTOMATONS_WORKSITE_VISUAL_COMPLETE");
      mc.stop();
    }
  }
}
