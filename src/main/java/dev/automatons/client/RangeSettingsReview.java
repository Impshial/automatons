package dev.automatons.client;

import dev.luminancy.Luminall;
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

  private static final BlockPos HOME = new BlockPos(42, 90, 0), FARM = HOME.east(104);
  private static final BlockPos REGION_EDGE = new BlockPos(new net.minecraft.world.level.ChunkPos(HOME).getMaxBlockX()
      + PedestalNetworks.RADIUS, HOME.getY(), HOME.getZ());
  private static int farmRadius;

  private static Button menuButton(String text) {
    return Minecraft.getInstance().screen.children().stream()
        .filter(c -> c instanceof Button b && b.getMessage().getString().equals(text))
        .map(c -> (Button)c).findFirst().orElseThrow(() -> new IllegalStateException("Missing " + text));
  }

  private static void reviewMenu(ServerPlayer p, BlockPos pos) {
    p.teleportTo(p.serverLevel(), pos.getX()+.5, pos.getY()+1, pos.getZ()+2.5, 180, 25);
    var station = (Station)p.serverLevel().getBlockEntity(pos);
    NetworkHooks.openScreen(p, station, b -> { b.writeBoolean(false); b.writeBlockPos(pos); });
  }

  private static void terrainShot(String name) {
    var mc = Minecraft.getInstance();
    Screenshot.grab(mc.gameDirectory, "terrain-" + name + ".png", mc.getMainRenderTarget(), c -> {});
  }

  static void terrainReview() {
    if (tick > 0 && !ready) return;
    var mc = Minecraft.getInstance();
    try {
      switch (++tick) {
        case 1 -> server(p -> {
          var level = p.serverLevel();
          level.setDayTime(6000);
          p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
          p.getAbilities().mayfly = p.getAbilities().flying = true;
          p.onUpdateAbilities();
          level.setBlock(HOME, Automatons.PEDESTAL.get().defaultBlockState(), 3);
          var home = (Station)level.getBlockEntity(HOME);
          home.owner = p.getUUID(); home.registerHome(); home.changed();
          level.setBlock(FARM, Automatons.TOTEM.get().defaultBlockState(), 3);
          var farm = (Station)level.getBlockEntity(FARM);
          farm.owner = p.getUUID(); farm.purpose = WorksitePurpose.FARM;
          farm.farm = new FarmPlan(); farm.changed(); farmRadius = farm.workRange();
          for (var edge : java.util.List.of(REGION_EDGE, FARM.east(farmRadius))) {
            for (int x = -5; x <= 8; x++) for (int z = -9; z <= 9; z++) {
              for (int y = -2; y <= 6; y++)
                level.setBlock(edge.offset(x,y,z), (y < (z >= 0 ? 2 : 0) ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
              level.setBlock(edge.offset(x,z >= 0 ? 1 : -1,z), Blocks.GRASS_BLOCK.defaultBlockState(),2);
            }
            for (int x = -2; x <= 2; x++) {
              for (int z = -8; z <= -2; z++)
                level.setBlock(edge.offset(x,-1,z), (z >= -5 ? Blocks.WATER : Blocks.AIR).defaultBlockState(),3);
              for (int z = 6; z <= 8; z++)
                level.setBlock(edge.offset(x,1,z), Blocks.LAVA.defaultBlockState(),3);
            }
            level.setBlock(edge.offset(0,0,-1),Blocks.GRASS.defaultBlockState(),2);
            for (int y = 2; y <= 4; y++) level.setBlock(edge.offset(-1,y,4),Blocks.OAK_LOG.defaultBlockState(),2);
            level.setBlock(edge.offset(-1,5,4), Blocks.OAK_LEAVES.defaultBlockState(),2);
          }
          p.getInventory().setItem(0,new ItemStack(Luminall.CREATIVE_TANK_ITEM.get()));
          p.teleportTo(level, HOME.getX()+.5, HOME.getY()+1, 2.5, 180, 20);
          ready = true;
        });
        case 35 -> server(p -> reviewMenu(p, HOME));
        case 60 -> { menuButton("Show Perimeter").onPress(); menuButton("Hide Perimeter"); terrainShot("pedestal-menu"); }
        case 65 -> mc.player.closeContainer();
        case 80 -> server(p -> reviewMenu(p, FARM));
        case 105 -> menuButton("Show Range").onPress();
        case 114 -> { menuButton("Hide Range"); terrainShot("building-menu"); }
        case 115 -> mc.player.closeContainer();
        case 120 -> server(p -> p.teleportTo(p.serverLevel(), FARM.getX()+farmRadius+6, FARM.getY()+5, -4, 56, 32));
        case 190 -> terrainShot("building-boundary");
        case 200 -> server(p -> p.teleportTo(p.serverLevel(), REGION_EDGE.getX()+6, HOME.getY()+5,-4,56,32));
        case 275 -> {
          var bank = REGION_EDGE;
          for (int z : new int[]{-4, -7, 7}) {
            var cell = bank.offset(-1, z < 0 ? -1 : 1, z);
            var liquid = mc.level.getFluidState(cell);
            var edge = new TerrainOutline.Edge(cell, net.minecraft.core.Direction.EAST);
            edge.sample(mc.level);
            require(!liquid.isEmpty() && edge.heights[0] > cell.getY() && edge.ends[15] <= cell.getY()+1,
                "Boundary dropped below the fluid surface at " + cell);
            if (z == -7) require(!liquid.isSource() && edge.ends[15] > edge.heights[0], "Flowing water lost its slope");
            else require(Math.abs(edge.heights[0] - cell.getY() - liquid.getOwnHeight()) < .001, "Source height mismatch");
          }
          terrainShot("pedestal-boundary");
        }
        case 280 -> {
          var stack = new ItemStack(Luminall.CREATIVE_TANK_ITEM.get());
          var model = mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0);
          var passes = model.getRenderPasses(stack, true);
          long faces = passes.stream().flatMap(part -> part.getQuads(null, null,
              net.minecraft.util.RandomSource.create(1)).stream()).filter(q -> q.isTinted()
              && q.getTintIndex() == 0 && q.getSprite().contents().name().getPath().equals("block/water_still")).count();
          require(faces == 6 && mc.getItemColors().getColor(stack,0) == Luminall.COLOR, "Missing baked Luminall faces " + faces);
          mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
        }
        case 300 -> terrainShot("tank-inventory");
        case 310 -> { System.out.println("TERRAIN_REVIEW_COMPLETE"); mc.stop(); }
      }
    } catch (Throwable failure) { failure.printStackTrace(); mc.stop(); }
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
          require(RangeOverlay.available(s) == java.util.EnumSet.of(WorksitePurpose.FARM, WorksitePurpose.LUMBER,
              WorksitePurpose.MINE, WorksitePurpose.QUARRY).contains(purpose), "Wrong Totem range eligibility: " + purpose);
          s.purpose = original;
        }
        System.out.println("RANGE_SETTINGS_VISUAL_COMPLETE"); mc.stop();
      }
    } catch (Throwable failure) {
      failure.printStackTrace(); System.out.println("RANGE_SETTINGS_VISUAL_FAILED " + failure); mc.stop();
    }
  }
}
