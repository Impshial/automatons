package dev.automatons.client;

import dev.luminancy.Luminall;
import dev.automatons.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.network.NetworkHooks;

/** Opt-in review fixture in the disposable Lab. Never enabled in ordinary play. */
public final class ExpansionVisualReview {
  private static final BlockPos HOME = new BlockPos(-3, 64, 0), SITE = new BlockPos(6, 64, 0);
  private static UUID shownWorker;

  private static void server(Consumer<ServerPlayer> action) {
    var mc = Minecraft.getInstance();
    mc.getSingleplayerServer()
        .execute(
            () -> {
              var p = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
              if (p != null) action.accept(p);
            });
  }

  private static void shot(String name) {
    var mc = Minecraft.getInstance();
    if (!(mc.screen instanceof ProfessionScreen))
      throw new IllegalStateException(
          "Missing expansion menu for "
              + name
              + ": screen="
              + mc.screen
              + ", menu="
              + mc.player.containerMenu
              + ", feet="
              + mc.player.position());
    Screenshot.grab(
        mc.gameDirectory,
        "automatons-expansion-" + name + ".png",
        mc.getMainRenderTarget(),
        c -> System.out.println("AUTOMATONS_EXPANSION_IMAGE " + name));
  }

  private static void press(String label) {
    var mc = Minecraft.getInstance();
    if (mc.screen == null) throw new IllegalStateException("Missing screen for " + label);
    mc.screen.children().stream()
        .filter(c -> c instanceof Button b && b.getMessage().getString().equals(label) && b.active)
        .map(c -> (Button) c)
        .findFirst()
        .orElseThrow(() -> new IllegalStateException("Missing button " + label))
        .onPress();
  }

  private static void checkTotemSettings(WorksitePurpose purpose, boolean ready) {
    var mc = Minecraft.getInstance();
    if (!(mc.screen instanceof ProfessionScreen screen)
        || screen.getMenu().view != 2
        || screen.getMenu().snapshot.getInt("Purpose") != purpose.ordinal()
        || screen.getMenu().snapshot.getBoolean("WorksiteReady") != ready
        || screen.children().stream().anyMatch(c -> c instanceof Button b
            && b.getMessage().getString().equalsIgnoreCase("Change profession")))
      throw new IllegalStateException("Unexpected Settings for " + purpose + ", ready=" + ready);
  }

  private static void checkOverview(WorksitePurpose purpose, boolean ready) {
    var screen = (ProfessionScreen)Minecraft.getInstance().screen;
    var snapshot = screen.getMenu().snapshot;
    var buttons = new HashSet<String>();
    for (var widget : screen.children())
      if (widget instanceof Button b && b.visible) buttons.add(b.getMessage().getString());
    boolean house = purpose == WorksitePurpose.HOUSE;
    boolean range = EnumSet.of(WorksitePurpose.MINE, WorksitePurpose.LUMBER, WorksitePurpose.FARM,
        WorksitePurpose.QUARRY).contains(purpose);
    if (snapshot.getInt("Purpose") != purpose.ordinal() || snapshot.getBoolean("WorksiteReady") != ready
        || screen.getMenu().view != 0 || buttons.contains("Build List") != !ready
        || buttons.contains("Workers") != !house || buttons.contains("Settings") != !house
        || buttons.contains("Pause Work") != (ready && !house) || buttons.contains("Show Range") != range
        || Boolean.getBoolean("automatons.buildingMenuReview") && !snapshot.getString("Name").equals(purpose.label))
      throw new IllegalStateException("Unexpected " + purpose + " overview, ready=" + ready + ": " + buttons);
  }

  private static void site(ServerPlayer p, WorksitePurpose purpose) {
    var l = p.serverLevel();
    p.closeContainer();
    if (l.getBlockEntity(SITE) instanceof Station old) {
      if (old.mine != null) WorldData.get(l).mines.remove(old.mine.id);
      WorldData.get(l).buildings.remove(old.identity);
      WorldData.get(l).farms.remove(old.identity);
      old.workers.clear();
      old.guards.clear();
    }
    l.setBlock(SITE, Blocks.AIR.defaultBlockState(), 3);
    l.setBlock(SITE, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station s = (Station) l.getBlockEntity(SITE), home = (Station) l.getBlockEntity(HOME);
    s.owner = p.getUUID();
    s.logisticsHome = home.identity;
    s.purpose = purpose;
    if (!Boolean.getBoolean("automatons.buildingMenuReview"))
      s.customName = purpose == WorksitePurpose.UNCONFIGURED ? "New Worksite" : purpose.label + " at Eastfield";
    if (purpose != WorksitePurpose.UNCONFIGURED) {
      BuildingProject project = new BuildingProject();
      project.owner = p.getUUID();
      project.home = home.identity;
      project.totem = s.identity;
      project.anchor = SITE;
      project.front = Direction.SOUTH;
      project.purpose = purpose;
      if (purpose == WorksitePurpose.BRIDGE) project.bridge(BridgePlan.create(SITE, SITE.south(9), 3, true));
      project.approved = true;
      project.reason = "Waiting for construction supplies";
      WorldData.get(l).buildings.put(s.identity, project);
      if (purpose == WorksitePurpose.FARM) {
        s.farm = new FarmPlan();
        s.farm.select(0, new ItemStack(Items.WHEAT));
        s.farm.select(1, new ItemStack(Items.CARROT));
      }
      if (purpose == WorksitePurpose.CRAFT) {
        s.craftOrders.put(Items.IRON_PICKAXE, 2);
        s.craftOrders.put(Items.TORCH, 32);
        s.craftOrders.put(Items.OAK_PLANKS, 48);
      }
      if (purpose == WorksitePurpose.MINE) {
        s.mine = new MinePlan();
        s.mine.entrance = SITE;
        s.mine.forward = Direction.SOUTH;
        s.mine.strip = new StripMine();
        s.mine.stage = MinePlan.Stage.READY;
        s.mine.depotBuilt = true;
        s.mine.strip.current().corridor = 150;
        s.mine.strip.current().branches.get(0).cell = 48;
        s.mine.strip.current().branches.get(1).stopped = "Water at passage 2";
        s.mine.reason = "Mining fixed passages";
      }
      if (purpose == WorksitePurpose.QUARRY) {
        s.mine = new MinePlan();
        s.mine.entrance = new SiteLayout(project, l).shaft();
        s.mine.forward = Direction.SOUTH;
        s.mine.quarry = QuarryPlan.create(l, project);
        s.mine.quarry.layer = 4;
        s.mine.quarry.done.set(0, 37);
        s.mine.shaftDepth = 5;
        s.mine.stage = MinePlan.Stage.READY;
        s.mine.reason = "Waiting for ladders";
      }
    }
    s.changed();
    p.teleportTo(l, 7.5, 64, 2.5, 140, 10);
    p.getInventory().setItem(9, new ItemStack(Items.WHEAT));
    p.getInventory().setItem(10, new ItemStack(Items.CARROT));
    p.getInventory().setItem(11, new ItemStack(Items.POTATO));
    p.getInventory().setItem(12, new ItemStack(Items.BEETROOT));
  }

  private static void openSite(ServerPlayer p) {
    Station s = (Station) p.serverLevel().getBlockEntity(SITE);
    NetworkHooks.openScreen(
        p,
        s,
        b -> {
          b.writeBoolean(false);
          b.writeBlockPos(SITE);
        });
    System.out.println(
        "EXPANSION_REVIEW_OPEN "
            + s.purpose
            + " menu="
            + p.containerMenu.containerId
            + " valid="
            + p.containerMenu.stillValid(p));
  }

  private static void worker(ServerPlayer p, int job) {
    var l = p.serverLevel();
    p.closeContainer();
    if (shownWorker != null && l.getEntity(shownWorker) instanceof Lumberton old) {
      old.unassign();
      old.discard();
    }
    Station home = (Station) l.getBlockEntity(HOME);
    Lumberton w =
        (job == WorkerJob.GUARDINGTON ? Automatons.GUARDINGTON : Automatons.LUMBERTON)
            .get()
            .create(l);
    w.owner = p.getUUID();
    w.homeId = home.identity;
    w.home = HOME;
    w.setJob(job);
    w.setNoAi(true);
    w.authorized = true;
    w.operating(148500);
    w.serviceReserve(job == WorkerJob.LUMINARITON ? 287000 : 0);
    w.setHealth(w.getMaxHealth() * .7f);
    w.moveTo(6.5, 64, 2.5, 180, 0);
    w.state(
        job == WorkerJob.GUARDINGTON
            ? "Patrolling network"
            : job == WorkerJob.LUMINARITON ? "Filling service reserve" : "Waiting for assignment");
    w.cargo.setStackInSlot(0, new ItemStack(Luminall.BOTTLE.get()));
    w.cargo.setStackInSlot(1, new ItemStack(Items.GLASS_BOTTLE, 7));
    if (job == WorkerJob.MININGTON) w.tools.setStackInSlot(0, new ItemStack(Items.IRON_PICKAXE));
    l.addFreshEntity(w);
    WorkerIdentity.update(w, "Deployed");
    shownWorker = w.getUUID();
    p.teleportTo(l, 8.5, 64, 2.5, 90, 0);
  }

  private static void openWorker(ServerPlayer p) {
    Lumberton w = (Lumberton) p.serverLevel().getEntity(shownWorker);
    NetworkHooks.openScreen(
        p,
        w,
        b -> {
          b.writeBoolean(true);
          b.writeInt(w.getId());
          b.writeVarInt(w.cargo.getSlots());
        });
  }

  private static void roster(ServerPlayer p) {
    site(p, WorksitePurpose.LUMINA);
    Station s = (Station) p.serverLevel().getBlockEntity(SITE),
        home = (Station) p.serverLevel().getBlockEntity(HOME);
    for (int i = 0; i < 8; i++) {
      Lumberton w =
          (i < 6 ? Automatons.LUMBERTON : Automatons.GUARDINGTON).get().create(p.serverLevel());
      w.owner = p.getUUID();
      w.homeId = home.identity;
      w.home = HOME;
      w.setNoAi(true);
      w.moveTo(6.5 + i, 64, 4.5);
      p.serverLevel().addFreshEntity(w);
      w.assign(s);
      w.operating(120000 + i * 7000);
      w.state(i < 6 ? "Ready for service" : "Protecting Eastfield");
      WorkerIdentity.update(w, "Deployed");
    }
  }

  public static void tick(int tick) {
    var mc = Minecraft.getInstance();
    if (tick == 5)
      server(
          p -> {
            var l = p.serverLevel();
            l.getEntitiesOfClass(
                    Lumberton.class, new net.minecraft.world.phys.AABB(-20, 60, -20, 30, 85, 30))
                .forEach(
                    w -> {
                      w.unassign();
                      w.discard();
                    });
            WorldData.get(l).buildings.clear();
            WorldData.get(l).farms.clear();
            for (int x = 0; x < 14; x++)
              for (int z = -5; z < 10; z++) {
                l.setBlock(new BlockPos(x, 63, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
                for (int y = 64; y < 76; y++)
                  l.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2);
              }
            Station home = (Station) l.getBlockEntity(HOME);
            home.owner = p.getUUID();
            home.workers.clear();
            home.registerHome();
            site(p, WorksitePurpose.UNCONFIGURED);
          });
    if (tick < 300) return;
    tick -= 300;
    if (tick == 60) server(ExpansionVisualReview::openSite);
    if (tick == 90) shot("00-choose-profession");
    for (int i = 1; i < WorksitePurpose.values().length; i++) {
      final int index = i;
      int start = 120 + (i - 1) * 80;
      if (tick == start) server(p -> site(p, WorksitePurpose.of(index)));
      if (tick == start + 10) server(ExpansionVisualReview::openSite);
      var purpose = WorksitePurpose.of(i);
      boolean house = purpose == WorksitePurpose.HOUSE;
      if (tick == start + 25) {
        checkOverview(purpose, false);
        shot(
            String.format(
                Locale.ROOT,
                "%02d-%s-overview",
                i,
                purpose.name().toLowerCase(Locale.ROOT)));
      }
      if (tick == start + 28) press(house ? "Build List" : "Settings");
      if (tick == start + 32 && !house) checkTotemSettings(purpose, false);
      if (tick == start + 35) {
        if (!house) press("Overview");
        server(p -> {
          var station = (Station) p.serverLevel().getBlockEntity(SITE);
          station.project().ready = true;
          station.project().reason = "Worksite ready";
          station.changed();
        });
      }
      if (tick == start + 54) {
        checkOverview(purpose, true);
        if (((ProfessionScreen)mc.screen).buildPopup) throw new IllegalStateException("Completed build list stayed open");
        shot(String.format(Locale.ROOT, "%02d-operational-overview", index));
      }
      if (tick == start + 58) press(house ? "Rename…" : "Settings");
      if (tick == start + 65 && house) {
        var field = mc.screen.children().stream().filter(EditBox.class::isInstance)
            .map(EditBox.class::cast).findFirst().orElseThrow();
        field.setValue("Bilal's House");
        press("Save name");
      }
      if (tick == start + 76 && house) {
        if (!((ProfessionScreen)mc.screen).getMenu().snapshot.getString("Name").equals("Bilal's House"))
          throw new IllegalStateException("Building rename did not reach the open menu");
        shot("renamed-house");
        if (Boolean.getBoolean("automatons.buildingMenuReview")) {
          System.out.println("BUILDING_MENU_REVIEW_COMPLETE");
          mc.stop();
        }
      }
      if (tick == start + 65 && !house) {
        checkTotemSettings(WorksitePurpose.of(i), true);
        shot(
            String.format(
                Locale.ROOT,
                "%02d-%s-settings",
                i,
                WorksitePurpose.of(i).name().toLowerCase(Locale.ROOT)));
      }
    }
    int start = 120 + (WorksitePurpose.values().length - 1) * 80;
    if (tick == start) server(p -> worker(p, WorkerJob.MININGTON));
    if (tick == start + 10) server(ExpansionVisualReview::openWorker);
    if (tick == start + 30) shot("worker-status");
    if (tick == start + 40) press("Inventory");
    if (tick == start + 60) shot("worker-inventory");
    if (tick == start + 80) server(p -> worker(p, WorkerJob.GUARDINGTON));
    if (tick == start + 90) server(ExpansionVisualReview::openWorker);
    if (tick == start + 110) shot("guard-patrol");
    if (tick == start + 140) server(p -> worker(p, WorkerJob.LUMINARITON));
    if (tick == start + 150) server(ExpansionVisualReview::openWorker);
    if (tick == start + 170) shot("mage-reserves");
    if (tick == start + 200) server(ExpansionVisualReview::roster);
    if (tick == start + 210) server(ExpansionVisualReview::openSite);
    if (tick == start + 230) press("Workers");
    if (tick == start + 250) shot("roster-production-and-guards");
    if (tick == start + 260) press("Assign…");
    if (tick == start + 280) shot("assignment-candidates");
    if (tick == start + 285) press("Cancel");
    if (tick == start + 290) press("Rename…");
    if (tick == start + 310)
      mc.screen.children().stream()
          .filter(c -> c instanceof EditBox)
          .map(c -> (EditBox) c)
          .findFirst()
          .orElseThrow()
          .setValue("Eastfield Service");
    if (tick == start + 320) shot("rename-worksite");
    if (tick == start + 330) press("Save name");
    if (tick == start + 350) shot("renamed-roster");
    if (tick == start + 540) {
      mc.player.closeContainer();
      mc.setScreen(new AppearanceReviewScreen(false));
    }
    if (tick == start + 560)
      Screenshot.grab(
          mc.gameDirectory,
          "automatons-expansion-profession-appearances.png",
          mc.getMainRenderTarget(),
          c -> {});
    if (tick == start + 580) mc.setScreen(new AppearanceReviewScreen(true));
    if (tick == start + 600)
      Screenshot.grab(
          mc.gameDirectory,
          "automatons-expansion-powered-down-and-seated.png",
          mc.getMainRenderTarget(),
          c -> {});
    if (tick == start + 620) {
      CurrentRunVisualSmoke.validate();
      server(
          p ->
              guideme.GuidesCommon.openGuide(
                  p,
                  HandbookItem.GUIDE_ID,
                  guideme.PageAnchor.page(Automatons.id("professions/luminariton.md"))));
    }
    if (tick == start + 650) {
      if (!(mc.screen instanceof guideme.ui.GuideUiHost))
        throw new IllegalStateException("Expansion handbook did not open");
      Screenshot.grab(
          mc.gameDirectory,
          "automatons-expansion-mage-handbook.png",
          mc.getMainRenderTarget(),
          c -> {});
      server(
          p ->
              guideme.GuidesCommon.openGuide(
                  p,
                  HandbookItem.GUIDE_ID,
                  guideme.PageAnchor.page(Automatons.id("items/components.md"))));
    }
    if (tick == start + 680) {
      Screenshot.grab(
          mc.gameDirectory,
          "automatons-expansion-armored-handbook.png",
          mc.getMainRenderTarget(),
          c -> {});
    }
    if (tick == start + 700)
      server(
          p -> {
            site(p, WorksitePurpose.LUMBER);
            worker(p, WorkerJob.BUILDINGTON);
            Station s = (Station) p.serverLevel().getBlockEntity(SITE);
            Lumberton w = (Lumberton) p.serverLevel().getEntity(shownWorker);
            s.project().claim(w);
            BlockPos chest = SITE.south(3);
            p.serverLevel().setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
            var stock =
                (net.minecraft.world.level.block.entity.ChestBlockEntity)
                    p.serverLevel().getBlockEntity(chest);
            stock.getPersistentData().putUUID("AutomatonsConstructionChest", s.project().id);
            for (int i = 0; i < stock.getContainerSize(); i++)
              stock.setItem(i, new ItemStack(Items.DIRT, 64));
            s.project().supplies.chest = chest;
            s.project().supplies.prepare(w, s);
            if (!w.status().contains("chest full"))
              throw new IllegalStateException("Full chest fixture did not block: " + w.status());
          });
    if (tick == start + 710) server(ExpansionVisualReview::openWorker);
    if (tick == start + 735) shot("builder-assigned-building");
    if (tick == start + 745) press("Build List");
    if (tick == start + 765) shot("builder-assigned-build-list");
    if (tick == start + 768) {
      var screen = mc.screen;
      screen.mouseClicked((screen.width - 320) / 2.0 + 230, (screen.height - 216) / 2.0 + 35, 0);
    }
    if (tick == start + 772) shot("builder-missing-only");
    if (tick == start + 775) mc.screen.keyPressed(256, 0, 0);
    if (tick == start + 785) press("Details");
    if (tick == start + 805) shot("builder-full-chest-details");
    if (tick == start + 815) server(ExpansionVisualReview::openSite);
    if (tick == start + 835) {
      var screen = mc.screen;
      screen.keyPressed(69, 18, 0);
      if (mc.screen != screen) throw new IllegalStateException("Inventory key closed Totem");
      press("Build List");
    }
    if (tick == start + 855) shot("totem-shared-build-list");
    if (tick == start + 865) {
      mc.screen.keyPressed(69, 18, 0);
      if (!(mc.screen instanceof ProfessionScreen screen) || !screen.buildPopup)
        throw new IllegalStateException("Inventory key closed build dialog");
      mc.screen.keyPressed(256, 0, 0);
      press("Rename…");
    }
    if (tick == start + 885) {
      var field =
          mc.screen.children().stream()
              .filter(c -> c instanceof EditBox)
              .map(c -> (EditBox) c)
              .findFirst()
              .orElseThrow();
      field.setValue("");
      mc.screen.setFocused(field);
      field.setFocused(true);
      mc.screen.keyPressed(69, 18, 0);
      mc.screen.charTyped('e', 0);
      if (!field.getValue().equals("e"))
        throw new IllegalStateException("Totem name cannot type e");
      System.out.println("AUTOMATONS_BUILDER_GUI_VALID");
    }
    if (tick == start + 905) {
      shot("totem-name-e-keeps-dialog-open");
    }
    if (tick == start + 915) {
      mc.player.closeContainer();
      mc.setScreen(new AppearanceReviewScreen(false, -40, -24));
    }
    if (tick == start + 935)
      Screenshot.grab(
          mc.gameDirectory,
          "automatons-profession-shoulders-left.png",
          mc.getMainRenderTarget(),
          c -> {});
    if (tick == start + 945) mc.setScreen(new AppearanceReviewScreen(false, 40, -24));
    if (tick == start + 965)
      Screenshot.grab(
          mc.gameDirectory,
          "automatons-profession-shoulders-right.png",
          mc.getMainRenderTarget(),
          c -> {});
    if (tick == start + 975)
      server(
          p -> {
            site(p, WorksitePurpose.UNCONFIGURED);
            var s = (Station) p.serverLevel().getBlockEntity(SITE);
            WorldData.get(p.serverLevel())
                .protection
                .put(new net.minecraft.world.level.ChunkPos(SITE).toLong(), p.getUUID());
            if (s.configure(WorksitePurpose.BUILDER) || s.setupConflicts.isEmpty())
              throw new IllegalStateException("Missing placement conflict");
            Network.buildConflicts(p, s);
            openSite(p);
          });
    if (tick == start + 1000) shot("protected-placement-rejected");
    if (tick == start + 1010)
      server(
          p -> {
            p.closeContainer();
            p.teleportTo(p.serverLevel(), 21.5, 67, 20.5, 135, 24);
          });
    if (tick == start + 1040)
      Screenshot.grab(
          mc.gameDirectory,
          "automatons-protected-placement-green-outline.png",
          mc.getMainRenderTarget(),
          c -> {});
    if (tick == start + 1050)
      server(
          p -> {
            WorldData.get(p.serverLevel()).protection.clear();
            site(p, WorksitePurpose.BUILDER);
            var s = (Station) p.serverLevel().getBlockEntity(SITE);
            Network.buildConflicts(p, s);
            p.teleportTo(p.serverLevel(), 13.5, 65, 13.5, 120, 32);
          });
    if (tick == start + 1080)
      Screenshot.grab(
          mc.gameDirectory,
          "automatons-perimeter-turn-left.png",
          mc.getMainRenderTarget(),
          c -> {});
    if (tick == start + 1090) server(p -> p.teleportTo(p.serverLevel(), 13.5, 65, 13.5, 185, 32));
    if (tick == start + 1120) {
      Screenshot.grab(
          mc.gameDirectory,
          "automatons-perimeter-turn-right.png",
          mc.getMainRenderTarget(),
          c -> {});
    }
    if (tick == start + 1140) server(p -> {
      site(p, WorksitePurpose.CRAFT); worker(p, WorkerJob.CRAFTERTON);
      var w=(Lumberton)p.serverLevel().getEntity(shownWorker);
      var goal=new net.minecraft.nbt.CompoundTag(); goal.put("Goal",new ItemStack(Items.IRON_PICKAXE).save(new net.minecraft.nbt.CompoundTag()));
      w.crafting.load(goal); w.crafting.requested.put(Items.IRON_INGOT,3); w.crafting.requested.put(Items.STICK,2);
      w.cargo.setStackInSlot(2,new ItemStack(Items.IRON_INGOT)); w.tools.setStackInSlot(0,new ItemStack(Automatons.WRENCH.get()));
      w.state("Needs ingredients: Iron Pickaxe");
    });
    if (tick == start + 1150) server(ExpansionVisualReview::openWorker);
    if (tick == start + 1170) shot("crafter-order-status");
    if (tick == start + 1180) press("Ingredients");
    if (tick == start + 1200) shot("crafter-ingredients");
    if (tick == start + 1210) mc.screen.keyPressed(256,0,0);
    if (tick == start + 1220) server(p -> ((Lumberton)p.serverLevel().getEntity(shownWorker)).blocked(SITE,
        "Unsupported recipe: Bedrock", "Requested output: Bedrock. No ordinary crafting-table, smelting or blasting recipe produces this item."));
    if (tick == start + 1240) press("Details");
    if (tick == start + 1260) shot("crafter-unsupported-details");
    if (tick == start + 1280) mc.screen.keyPressed(256,0,0);
    if (tick > start + 1320) CourtyardVisualReview.tick(tick - start - 1320);
  }
}
