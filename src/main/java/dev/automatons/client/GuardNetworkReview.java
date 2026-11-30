package dev.automatons.client;

import dev.automatons.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;

/** Opt-in real menu/packet review, only after the disposable handbook review. */
public final class GuardNetworkReview {
  private static final BlockPos ORIGIN = new BlockPos(100, 64, 100);
  private static UUID crafter, runner;

  private static void server(java.util.function.Consumer<ServerPlayer> action) {
    var mc = Minecraft.getInstance();
    mc.getSingleplayerServer()
        .execute(
            () -> {
              try {
                action.accept(
                    mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()));
              } catch (Throwable error) {
                error.printStackTrace();
                System.out.println("HANDBOOK_CATALOG_REVIEW_FAILED " + error);
                mc.execute(mc::stop);
              }
            });
  }

  private static Lumberton worker(ServerPlayer p, Station home, Station site, int job) {
    var w = Automatons.LUMBERTON.get().create(p.serverLevel());
    w.owner = p.getUUID();
    w.homeId = home.identity;
    w.home = home.getBlockPos();
    w.homeDimension = p.serverLevel().dimension().location().toString();
    w.moveTo(101.5, 64, 102.5);
    p.serverLevel().addFreshEntity(w);
    w.assign(site);
    w.setNoAi(true);
    w.authorized = true;
    WorkerIdentity.update(w, "Deployed");
    return w;
  }

  private static void setup(ServerPlayer p) {
    var l = p.serverLevel();
    p.closeContainer();
    for (int x = -5; x < 24; x++)
      for (int z = -5; z < 16; z++) {
        l.setBlock(ORIGIN.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 2);
        for (int y = 0; y < 5; y++)
          l.setBlock(ORIGIN.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
      }
    l.setBlock(ORIGIN, Automatons.PEDESTAL.get().defaultBlockState(), 3);
    var home = (Station) l.getBlockEntity(ORIGIN);
    home.owner = p.getUUID();
    home.registerHome();
    List<Station> sites = new ArrayList<>();
    int x = 5;
    for (var purpose :
        List.of(WorksitePurpose.CRAFT, WorksitePurpose.WAREHOUSE, WorksitePurpose.MINE)) {
      var pos = ORIGIN.offset(x, 0, 5);
      x += 6;
      l.setBlock(pos, Automatons.TOTEM.get().defaultBlockState(), 3);
      var site = (Station) l.getBlockEntity(pos);
      site.owner = p.getUUID();
      site.logisticsHome = home.identity;
      WorksiteGameTests.readyFixture(site, purpose);
      sites.add(site);
    }
    var c = worker(p, home, sites.get(0), WorkerJob.CRAFTERTON);
    c.tools.setStackInSlot(0, new ItemStack(Automatons.WRENCH.get()));
    crafter = c.getUUID();
    var r = worker(p, home, sites.get(1), WorkerJob.RUNNERTON);
    runner = r.getUUID();
    worker(p, home, sites.get(2), WorkerJob.MININGTON);
    var network = LogisticsNetwork.get(c);
    for (int i = 0; i < 6; i++) {
      network.changed(l);
      network.refresh(l);
    }
    for (var o : network.orders.production(l))
      if (o.kind.equals("tool")) {
        var claim = network.orders.claim(c, o, 1);
        if (claim != null) {
          claim.deliveries.put(Items.RAW_IRON, 3);
          claim.status = o.status = "Waiting for 3 Raw Iron from Warehouse";
        }
        break;
      }
    network.orders.publishInputs(l);
    p.teleportTo(l, 101.5, 64, 103.5, 180, 0);
  }

  private static void open(ServerPlayer p, UUID id) {
    p.closeContainer();
    // The copied lab save carries a Wand, whose normal interaction deliberately skips this menu.
    p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    var w = (Lumberton) p.serverLevel().getEntity(id);
    w.mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
  }

  private static ProfessionScreen screen() {
    if (!(Minecraft.getInstance().screen instanceof ProfessionScreen s))
      throw new IllegalStateException("Worker menu did not open");
    return s;
  }

  private static void requests() {
    screen().children().stream()
        .filter(c -> c instanceof Button b && b.getMessage().getString().equals("Requests"))
        .map(c -> (Button) c)
        .findFirst()
        .orElseThrow()
        .onPress();
  }

  private static void row(boolean delete) {
    var s = screen();
    s.clickFitted((s.width - 360) / 2 + (delete ? 320 : 50), (s.height - 280) / 2 + 40, 0);
  }

  private static void shot(String label) {
    var mc = Minecraft.getInstance();
    Screenshot.grab(
        mc.gameDirectory, "automatons-0150-" + label + ".png", mc.getMainRenderTarget(), c -> {});
  }

  public static void tick(int t) {
    var mc = Minecraft.getInstance();
    if (t == 1) {
      mc.options.guiScale().set(2);
      mc.resizeDisplay();
      server(GuardNetworkReview::setup);
    }
    if (t == 30) server(p -> open(p, crafter));
    if (t == 55) {
      if (screen().getMenu().snapshot.getList("Requests", 10).isEmpty())
        throw new IllegalStateException("No automatic request in live menu");
      shot("crafter-status");
      requests();
      row(false);
    }
    if (t == 70) shot("crafter-requests-scale2");
    if (t == 80) server(p -> open(p, runner));
    if (t == 105) {
      requests();
      row(false);
    }
    if (t == 120) {
      shot("runner-requests-scale2");
      mc.options.guiScale().set(3);
      mc.resizeDisplay();
    }
    if (t == 140) {
      shot("runner-requests-scale3");
      row(true);
    }
    if (t == 160) {
      shot("runner-after-delete");
      server(p -> open(p, crafter));
    }
    if (t == 185) {
      requests();
      row(false);
    }
    if (t == 205) {
      shot("crafter-after-delete");
      System.out.println("GUARD_NETWORK_MENU_REVIEW_COMPLETE");
      System.out.println("HANDBOOK_CATALOG_REVIEW_COMPLETE");
      mc.stop();
    }
  }
}
