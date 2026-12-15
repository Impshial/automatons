package dev.automatons.client;

import dev.luminancy.Luminall;
import dev.luminancy.LuminallBottle;
import dev.luminancy.Luminancy;
import dev.luminancy.LuminallTankBlockEntity;
import dev.automatons.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;

/** Explicit, disposable dark-room review; never enabled during normal gameplay. */
public final class OreGlowReview {
  private static final BlockPos POS = new BlockPos(60, 64, 0);
  private static int tick;
  private static volatile boolean ready;
  private static boolean purpleShot, lightPurpleShot;
  private static volatile String failure;

  private static void server(java.util.function.Consumer<net.minecraft.server.level.ServerPlayer> action) {
    var mc = Minecraft.getInstance();
    mc.getSingleplayerServer().execute(() -> {
      try { action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID())); }
      catch (Throwable t) { failure = t.toString(); ready = true; }
    });
  }

  private static void checkModels() {
    var mc = Minecraft.getInstance();
    for (Block block : new Block[] {Luminancy.LUMITE_ORE.get(), Luminancy.DEEPSLATE_LUMITE_ORE.get()}) {
      var state = block.defaultBlockState();
      var model = mc.getBlockRenderer().getBlockModel(state);
      for (Direction face : Direction.values()) {
        int glow = 0, ordinary = 0;
        for (var quad : model.getQuads(state, face, RandomSource.create(1))) {
          var vertices = quad.getVertices(); boolean full = true;
          for (int v = 0; v < 4; v++) full &= (vertices[v * 8 + 6] & 0x00F000F0) == 0x00F000F0;
          if (full) glow++; else ordinary++;
        }
        if (glow != 59 || ordinary != 1)
          throw new IllegalStateException(block + " " + face + " glow=" + glow + " ordinary=" + ordinary);
      }
    }
    System.out.println("ORE_GLOW_MODELS_VALID variants=2 faces=12 glowingPixelsPerFace=59 ordinaryBackgrounds=12");
  }

  private static void refreshScene(net.minecraft.server.level.ServerPlayer player) {
    var level=player.serverLevel();
    // Re-send the completed fixture after asynchronous light propagation. Setup may run while
    // the client is receiving its first chunk snapshots after joining the disposable world.
    for (int x=3;x<=4;x++) for (int z=-1;z<=0;z++)
      player.connection.send(new net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket(
          level.getChunk(x,z),level.getLightEngine(),null,null));
  }

  private static void shot(String name) {
    var mc = Minecraft.getInstance();
    Screenshot.grab(mc.gameDirectory, "automatons-ore-glow-" + name + ".png", mc.getMainRenderTarget(), c -> {});
  }

  public static void tick() {
    var mc = Minecraft.getInstance();
    if (tick > 0 && !ready) return;
    try {
      if (failure != null) throw new IllegalStateException(failure);
      int t = ++tick;
      if (t == 1) {
        mc.options.hideGui = true;
        checkModels();
        server(p -> {
          var level = p.serverLevel();
          level.setDayTime(6000); level.setWeatherParameters(0, 100000, false, false);
          for (int x = -6; x <= 6; x++) for (int y = -1; y <= 4; y++) for (int z = -2; z <= 7; z++) {
            boolean wall = Math.abs(x) == 6 || y == -1 || y == 4 || z == -2 || z == 7;
            level.setBlock(POS.offset(x,y,z), (wall ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 3);
          }
          level.setBlock(POS.offset(-1,1,0), Luminancy.LUMITE_ORE.get().defaultBlockState(), 3);
          level.setBlock(POS.offset(1,1,0), Luminancy.DEEPSLATE_LUMITE_ORE.get().defaultBlockState(), 3);
          p.getInventory().clearContent(); p.setGameMode(GameType.CREATIVE);
          p.teleportTo(level, 60.5,64,4.6,180,2);
          ready = true;
        });
      }
      if (t == 60) {
        ready = false;
        server(p -> {
          for (int x : new int[] {-1,1}) {
            BlockPos sample = POS.offset(x,1,1);
            if (p.serverLevel().getBrightness(LightLayer.BLOCK,sample) != 0
                || p.serverLevel().getBrightness(LightLayer.SKY,sample) != 0)
              throw new IllegalStateException("Dark-room fixture is lit");
          }
          System.out.println("ORE_GLOW_DARKNESS_VALID block=0 sky=0"); ready = true;
        });
      }
      if (t == 120 || t == 280 || t == 400) server(OreGlowReview::refreshScene);
      if (t == 240) {
        if (mc.level.getBrightness(LightLayer.BLOCK, POS.offset(-1,1,1)) != 0
            || mc.level.getBrightness(LightLayer.SKY, POS.offset(-1,1,1)) != 0)
          throw new IllegalStateException("Client dark-room lighting has not settled: block="
              + mc.level.getBrightness(LightLayer.BLOCK, POS.offset(-1,1,1)) + " sky="
              + mc.level.getBrightness(LightLayer.SKY, POS.offset(-1,1,1)));
        shot("darkness");
        server(p -> p.serverLevel().setBlock(POS.offset(0,3,3), Blocks.GLOWSTONE.defaultBlockState(), 3));
      }
      if (t == 340) {
        if (mc.level.getBrightness(LightLayer.BLOCK, POS.offset(0,1,1)) < 1)
          throw new IllegalStateException("Client never received fixture lighting");
        shot("lit");
      }
      if (t == 360) {
        ready = false;
        server(p -> {
          var level = p.serverLevel();
          level.setBlock(POS.offset(-1,1,0), Blocks.AIR.defaultBlockState(), 3);
          level.setBlock(POS.offset(1,1,0), Blocks.AIR.defaultBlockState(), 3);
          level.setBlock(POS.offset(0,0,0), Luminall.TANK.get().defaultBlockState(), 3);
          var tank = (LuminallTankBlockEntity)level.getBlockEntity(POS);
          tank.tank.setFluid(new net.minecraftforge.fluids.FluidStack(Luminall.SOURCE.get(),4000));
          tank.synchronize();
          for (int x : new int[] {-2,2}) {
            BlockPos at = POS.offset(x,0,0);
            level.setBlock(at, Luminall.COLLECTOR.get().defaultBlockState(), 3);
            var collector = (LuminallTankBlockEntity)level.getBlockEntity(at);
            collector.bottle = x < 0 ? new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GLASS_BOTTLE)
                : LuminallBottle.create(250);
            collector.synchronize();
          }
          p.teleportTo(level,60.5,64,5.6,180,5); ready=true;
        });
      }
      if (t >= 440 && t < 580) {
        int phase = (int)(mc.level.getGameTime() % 80);
        if (!purpleShot && phase < 3) {
          Screenshot.grab(mc.gameDirectory,"automatons-tank-purple.png",mc.getMainRenderTarget(),c->{});
          purpleShot=true;
        }
        if (!lightPurpleShot && phase >= 40 && phase < 43) {
          Screenshot.grab(mc.gameDirectory,"automatons-tank-light-purple.png",mc.getMainRenderTarget(),c->{});
          lightPurpleShot=true;
        }
      }
      if (t == 580) {
        if (!purpleShot || !lightPurpleShot) throw new IllegalStateException("Tank cycle screenshots missing");
        System.out.println("TANK_BOTTLE_VISUAL_COMPLETE");
        System.out.println("ORE_GLOW_VISUAL_COMPLETE"); mc.stop();
      }
    } catch (Throwable t) {
      t.printStackTrace(); System.out.println("ORE_GLOW_VISUAL_FAILED " + t); mc.stop();
    }
  }
}
