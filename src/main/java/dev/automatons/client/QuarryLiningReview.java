package dev.automatons.client;

import dev.automatons.*;
import java.util.UUID;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.network.NetworkHooks;

/** Opt-in cargo/menu review, restricted by the harness to its disposable lab. */
public final class QuarryLiningReview {
  private static final BlockPos POS = new BlockPos(60, 64, 0);
  private static UUID worker;
  private static int ticks;
  private static volatile boolean ready;

  private static void require(boolean ok, String reason) {
    if (!ok) throw new IllegalStateException(reason);
  }

  private static void server(java.util.function.Consumer<ServerPlayer> action) {
    var mc = Minecraft.getInstance();
    mc.getSingleplayerServer()
        .execute(
            () -> {
              try {
                action.accept(
                    mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()));
              } catch (Throwable e) {
                e.printStackTrace();
                mc.execute(mc::stop);
              }
            });
  }

  private static ProfessionScreen screen() {
    require(Minecraft.getInstance().screen instanceof ProfessionScreen, "Expected work menu");
    return (ProfessionScreen) Minecraft.getInstance().screen;
  }

  private static Button button(String name) {
    return screen().children().stream()
        .filter(c -> c instanceof Button b && b.getMessage().getString().equals(name))
        .map(c -> (Button) c)
        .findFirst()
        .orElseThrow(() -> new IllegalStateException("Missing button " + name));
  }

  private static void openWorker(ServerPlayer p) {
    var w = (Lumberton) p.serverLevel().getEntity(worker);
    NetworkHooks.openScreen(
        p,
        w,
        b -> {
          b.writeBoolean(true);
          b.writeInt(w.getId());
          b.writeVarInt(w.cargo.getSlots());
        });
  }

  private static void openSite(ServerPlayer p) {
    var s = (Station) p.serverLevel().getBlockEntity(POS);
    NetworkHooks.openScreen(
        p,
        s,
        b -> {
          b.writeBoolean(false);
          b.writeBlockPos(POS);
        });
  }

  private static void shot(String name) {
    var mc = Minecraft.getInstance();
    Screenshot.grab(
        mc.gameDirectory, "automatons-0179-" + name + ".png", mc.getMainRenderTarget(), c -> {});
    System.out.println("QUARRY_LINING_IMAGE " + name);
  }

  public static void tick() {
    if (ticks > 0 && !ready) return;
    var mc = Minecraft.getInstance();
    int t = ++ticks;
    try {
      if (t == 1) {
        mc.options.guiScale().set(2);
        mc.resizeDisplay();
        server(
            p -> {
              var l = p.serverLevel();
              for (int x = -6; x <= 6; x++)
                for (int z = -6; z <= 6; z++) {
                  l.setBlock(POS.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
                  for (int y = 0; y < 4; y++)
                    l.setBlock(POS.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
                }
              l.setBlock(POS, Automatons.TOTEM.get().defaultBlockState(), 3);
              var s = (Station) l.getBlockEntity(POS);
              s.owner = p.getUUID();
              s.purpose = WorksitePurpose.QUARRY;
              WorksiteGameTests.readyFixture(s, WorksitePurpose.QUARRY);
              s.mine = new MinePlan();
              s.mine.stage = MinePlan.Stage.READY;
              s.mine.entrance = POS;
              s.mine.reason = "Quarry ready";
              s.mine.quarry = new QuarryPlan();
              s.mine.quarry.minimum = POS.offset(-7, 0, -7);
              s.mine.quarry.maximum = POS.offset(7, 0, 7);
              s.mine.quarry.topY = 63;
              s.mine.quarry.bottomY = l.getMinBuildHeight();
              var w = Automatons.LUMBERTON.get().create(l);
              w.owner = p.getUUID();
              w.setJob(WorkerJob.QUARRYTON);
              w.setNoAi(true);
              w.setCustomName(Component.literal("Quarry Miner"));
              w.setPos(61.5, 64, 1.5);
              for (int i = 0; i < 18; i++)
                w.cargo.setStackInSlot(
                    i, new ItemStack(i % 2 == 0 ? Items.COBBLESTONE : Items.DIRT, i + 1));
              w.tools.setStackInSlot(0, new ItemStack(Items.IRON_PICKAXE));
              w.tools.setStackInSlot(1, new ItemStack(Items.IRON_SHOVEL));
              l.addFreshEntity(w);
              worker = w.getUUID();
              p.teleportTo(l, 60.5, 64, 3, 180, 15);
              p.getInventory().clearContent();
              ready = true;
            });
      }
      if (t == 20) server(QuarryLiningReview::openWorker);
      if (t == 40) button("Inventory").onPress();
      if (t == 60) {
        var menu = screen().getMenu();
        require(menu.ownSlots == 21 && menu.slots.get(20).isActive(), "Second row unavailable");
        shot("cargo-two-rows");
        mc.gameMode.handleInventoryMouseClick(
            menu.containerId, 20, 0, ClickType.QUICK_MOVE, mc.player);
      }
      if (t == 80) {
        require(screen().getMenu().slots.get(20).getItem().isEmpty(), "Client shift-click failed");
        server(QuarryLiningReview::openWorker);
      }
      if (t == 100) button("Inventory").onPress();
      if (t == 120) {
        require(
            screen().getMenu().slots.get(20).getItem().isEmpty(), "Reopen restored removed item");
        shot("cargo-reopened");
        server(QuarryLiningReview::openSite);
      }
      if (t == 140) button("Settings").onPress();
      if (t == 160) {
        button("Pause Excavation");
        shot("active");
        button("Pause Excavation").onPress();
      }
      if (t == 180) {
        button("Resume Excavation");
        shot("player-paused");
        button("Resume Excavation").onPress();
      }
      if (t == 200)
        server(
            p -> {
              var s = (Station) p.serverLevel().getBlockEntity(POS);
              s.mine.paused = true;
              s.mine.reason = "Fluid outside the quarry boundary";
              s.changed();
            });
      if (t == 220) {
        button("Clear Warning & Resume");
        shot("warning");
        button("Clear Warning & Resume").onPress();
      }
      if (t == 240) button("Overview").onPress();
      if (t == 260) {
        require(
            screen().getMenu().snapshot.getBoolean("WorksiteReady"),
            "Overview fixture is incomplete");
        require(
            screen().getMenu().snapshot.getString("QuarryReason").equals("Quarry ready"),
            "Stale Overview warning");
        shot("overview-resumed");
        server(QuarryLiningReview::openSite);
      }
      if (t == 280) button("Settings").onPress();
      if (t == 300) {
        button("Pause Excavation");
        shot("settings-reopened");
      }
      if (t == 320) {
        System.out.println("QUARRY_LINING_REVIEW_COMPLETE");
        mc.stop();
      }
    } catch (Throwable e) {
      e.printStackTrace();
      mc.stop();
    }
  }
}
