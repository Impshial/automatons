package dev.automatons.client;

import dev.automatons.*;
import java.util.Arrays;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.network.NetworkHooks;

/** Opt-in client assertions and screenshots in the disposable Automatons Lab. */
public final class RangeSettingsReview {
  private static final BlockPos POS = new BlockPos(60, 64, 0);
  private static int tick;
  private static volatile boolean ready;

  private static void require(boolean value, String message) {
    if (!value) throw new IllegalStateException(message);
  }

  private static void server(java.util.function.Consumer<ServerPlayer> action) {
    var mc = Minecraft.getInstance();
    mc.getSingleplayerServer().execute(() -> {
      try { action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID())); }
      catch (Throwable failure) { failure.printStackTrace(); mc.execute(mc::stop); }
    });
  }

  private static ProfessionScreen screen() {
    var mc = Minecraft.getInstance();
    require(mc.screen instanceof ProfessionScreen, "Expected profession screen");
    return (ProfessionScreen) mc.screen;
  }

  private static Button button(String label) {
    return screen().children().stream().filter(c -> c instanceof Button b && b.getMessage().getString().equals(label))
        .map(c -> (Button)c).findFirst().orElseThrow(() -> new IllegalStateException("Missing button: " + label));
  }

  private static void noRangeButton() {
    require(screen().children().stream().noneMatch(c -> c instanceof Button b && b.getMessage().getString().contains("Range")),
        "Roamer has range button");
  }

  private static void sample(int strip, int mouseButton) {
    var s = screen();
    float scale = s.getXSize() / 360f;
    s.mouseClicked(s.getGuiLeft() + (36 + 52 * strip) * scale, s.getGuiTop() + 85 * scale, mouseButton);
  }

  private static void crops(int... expected) {
    require(Arrays.equals(screen().getMenu().snapshot.getIntArray("Crops"), expected), "Crop selection did not synchronize");
  }

  private static void carried(ItemStack value) {
    server(p -> { p.containerMenu.setCarried(value); p.containerMenu.broadcastChanges(); });
  }

  private static void open(ServerPlayer p) {
    var station = (Station)p.serverLevel().getBlockEntity(POS);
    NetworkHooks.openScreen(p, station, b -> { b.writeBoolean(false); b.writeBlockPos(POS); });
  }

  private static void shot(String name) {
    var mc = Minecraft.getInstance();
    Screenshot.grab(mc.gameDirectory, "automatons-0135-" + name + ".png", mc.getMainRenderTarget(), c -> {});
    System.out.println("RANGE_SETTINGS_IMAGE " + name);
  }

  public static void tick() {
    if (tick > 0 && !ready) return;
    var mc = Minecraft.getInstance(); int t = ++tick;
    try {
      if (t == 1) {
        mc.options.guiScale().set(2); mc.resizeDisplay();
        for (int job = 0; job <= 14; job++)
          require(WorkerJob.hasWorkRange(job) == (job > 0 && job < 15 && job != 6 && job != 7 && job != 13), "Wrong range eligibility");
        server(p -> {
          var level = p.serverLevel(); level.setDayTime(6000); level.setWeatherParameters(0, 100000, false, false);
          for (int x = -8; x <= 8; x++) for (int z = -8; z <= 8; z++) {
            level.setBlock(POS.offset(x, -1, z), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
            for (int y = 0; y < 5; y++) level.setBlock(POS.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
          }
          level.setBlock(POS, Automatons.TOTEM.get().defaultBlockState(), 3);
          var s = (Station)level.getBlockEntity(POS); s.owner = p.getUUID(); s.purpose = WorksitePurpose.FARM;
          s.farm = new FarmPlan(); WorldData.get(level).farms.put(s.identity, s.farm); s.changed();
          p.teleportTo(level, 60.5, 64, 3.1, 180, 18); p.getInventory().clearContent();
          ready = true;
        });
      }
      if (t == 20) server(RangeSettingsReview::open);
      if (t == 40) { button("Show Range").onPress(); }
      if (t == 60) { button("Hide Range"); shot("overview-scale2"); button("Settings").onPress(); }
      if (t == 80) {
        require(screen().children().stream().noneMatch(c -> c instanceof Button b && b.getMessage().getString().equals("Clear")), "Clear button remains");
        shot("farm-empty-scale2"); carried(new ItemStack(Items.WHEAT, 3));
      }
      if (t == 100) { sample(0, 0); sample(1, 0); sample(2, 1); }
      if (t == 120) {
        crops(1, 1, 1); require(screen().getMenu().getCarried().getCount() == 3, "Samples were consumed");
        shot("farm-wheat-scale2"); carried(new ItemStack(Items.CARROT, 2));
      }
      if (t == 140) sample(1, 0);
      if (t == 160) { crops(1, 2, 1); shot("farm-mixed-scale2"); carried(ItemStack.EMPTY); }
      if (t == 180) { sample(0, 0); sample(1, 1); sample(2, 0); }
      if (t == 200) { crops(0, 0, 0); mc.options.guiScale().set(3); mc.resizeDisplay(); }
      if (t == 220) { shot("farm-cleared-scale3"); button("Overview").onPress(); }
      if (t == 240) { button("Hide Range"); shot("overview-scale3"); mc.player.closeContainer(); }
      if (t == 250) server(p -> p.teleportTo(p.serverLevel(), 65, 69, 8, 140, 36));
      if (t == 280) {
        require(RangeOverlay.shown((Station)mc.level.getBlockEntity(POS)), "Range disappeared after closing menu");
        shot("range-world"); server(p -> { p.teleportTo(p.serverLevel(), 60.5, 64, 3.1, 180, 18); open(p); });
      }
      if (t == 300) {
        button("Hide Range").onPress(); require(!RangeOverlay.shown(screen().getMenu().station), "Hide Range did not hide");
        server(p -> { var s = (Station)p.serverLevel().getBlockEntity(POS); s.purpose = WorksitePurpose.HUNT; s.changed(); });
      }
      if (t == 320) { noRangeButton(); shot("hunter-no-range"); }
      if (t == 340) {
        for (WorksitePurpose purpose : WorksitePurpose.values()) {
          var s = screen().getMenu().station; var original = s.purpose; s.purpose = purpose;
          require(RangeOverlay.available(s) == (purpose != WorksitePurpose.UNCONFIGURED && purpose != WorksitePurpose.HUNT), "Wrong Totem range eligibility");
          s.purpose = original;
        }
        System.out.println("RANGE_SETTINGS_VISUAL_COMPLETE"); mc.stop();
      }
    } catch (Throwable failure) {
      failure.printStackTrace(); System.out.println("RANGE_SETTINGS_VISUAL_FAILED " + failure); mc.stop();
    }
  }
}
