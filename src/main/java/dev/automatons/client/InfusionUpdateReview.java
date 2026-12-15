package dev.automatons.client;

import dev.luminancy.Infuser;
import dev.luminancy.Lumina;
import dev.luminancy.Luminall;
import dev.luminancy.Luminancy;
import dev.luminancy.LumiteShardItem;
import dev.luminancy.LuminallTankBlockEntity;
import dev.luminancy.client.InfuserRenderer;
import dev.automatons.*;
import net.minecraft.client.*;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkHooks;

/** Opt-in review in the disposable Automatons Lab only. */
@Mod.EventBusSubscriber(modid = Automatons.ID, value = Dist.CLIENT)
public final class InfusionUpdateReview {
  private static final BlockPos POS = new BlockPos(60, 64, 0);
  private static int tick, pulses, pops, xp;
  private static volatile boolean ready;

  private static void server(java.util.function.Consumer<net.minecraft.server.level.ServerPlayer> action) {
    var mc = Minecraft.getInstance();
    mc.getSingleplayerServer().execute(() -> action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID())));
  }

  @SubscribeEvent public static void sound(PlaySoundEvent event) {
    if (!Boolean.getBoolean("automatons.infusionUpdateReview") || event.getSound() == null) return;
    String id = event.getSound().getLocation().toString();
    if (id.equals("minecraft:block.amethyst_block.chime")) pulses++;
    if (id.equals("minecraft:entity.item.pickup")) pops++;
    if (id.contains("experience_orb") || id.contains("levelup")) xp++;
  }

  private static void shot(String name) {
    var mc = Minecraft.getInstance();
    Screenshot.grab(mc.gameDirectory, "automatons-0133-" + name + ".png", mc.getMainRenderTarget(), c -> {});
    System.out.println("INFUSION_UPDATE_IMAGE " + name);
  }

  private static void checkShardLighting() {
    for (int sky = 0; sky <= 15; sky++) {
      for (int ambient = 0; ambient <= 15; ambient++) {
        int previous = ambient;
        for (int charge = 0; charge <= LumiteShardItem.CAPACITY; charge++) {
          int packed = InfuserRenderer.shardLight(LightTexture.pack(ambient, sky), charge);
          int block = LightTexture.block(packed);
          if (block < previous || block > 15 || packed != LightTexture.pack(block, sky)
              || (charge == 0 && block != Math.max(5, ambient))
              || (charge == LumiteShardItem.CAPACITY && block != 15))
            throw new IllegalStateException("Invalid shard lighting at charge " + charge);
          previous = block;
        }
      }
    }
  }

  public static void tick() {
    if (tick > 0 && !ready) return;
    var mc = Minecraft.getInstance(); int t = ++tick;
    try {
      if (t == 1) {
        checkShardLighting();
        mc.options.guiScale().set(2); mc.resizeDisplay();
        server(p -> {
          var level = p.serverLevel(); level.setDayTime(6000);
          level.setWeatherParameters(0, 100000, false, false);
          for (int x = -6; x <= 6; x++) for (int z = -6; z <= 6; z++) {
            level.setBlock(POS.offset(x, -1, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
            for (int y = 0; y < 8; y++) level.setBlock(POS.offset(x, y, z), Blocks.AIR.defaultBlockState(), 2);
          }
          level.setBlock(POS, Luminancy.INFUSER.get().defaultBlockState(), 3);
          level.setBlock(POS.east(2), Luminall.COLLECTOR.get().defaultBlockState(), 3);
          level.setBlock(POS.west(3), Automatons.PEDESTAL.get().defaultBlockState(), 3);
          var home = (Station)level.getBlockEntity(POS.west(3)); home.owner = p.getUUID(); home.changed();
          var inf = (Infuser)level.getBlockEntity(POS);
          int capacity = LumiteShardItem.CAPACITY;
          int[] charges = {0, capacity / 2, 3 * capacity / 4, capacity};
          for (int i = 0; i < charges.length; i++)
            inf.shards[i] = LumiteShardItem.charge(new ItemStack(Luminancy.LUMITE_SHARD.get()), charges[i]);
          inf.changed();
          p.getInventory().clearContent(); Lumina.clear(p); Lumina.add(p, 149);
          p.teleportTo(level, 60.5, 64, 3.1, 180, 18);
          ready = true;
        });
      }
      if (t == 20) server(p -> {
        var home = (Station)p.serverLevel().getBlockEntity(POS.west(3));
        NetworkHooks.openScreen(p, home, b -> { b.writeBoolean(false); b.writeBlockPos(home.getBlockPos()); });
      });
      if (t == 40) {
        if (!(mc.screen instanceof WorkScreen)) throw new IllegalStateException("Pedestal screen did not open");
        shot("pedestal-scale2"); mc.options.guiScale().set(3); mc.resizeDisplay();
      }
      if (t == 60) { shot("pedestal-scale3"); mc.player.closeContainer(); }
      if (t == 70) {
        mc.gui.getChat().clearMessages(true);
        server(p -> p.teleportTo(p.serverLevel(), 62.7, 64.8, 3.1, 140, 26));
      }
      if (t == 90) shot("shards-0-50-75-100");
      if (t == 100) server(p -> {
        p.teleportTo(p.serverLevel(), 60.5, 64, 3.1, 180, 18);
        var inf = (Infuser)p.serverLevel().getBlockEntity(POS);
        inf.donors[0] = p.getUUID(); inf.changed();
      });
      if (t == 130) {
        var source = ((Infuser)mc.level.getBlockEntity(POS)).transferSource(0);
        if (source == null || source.entityId() != mc.player.getId())
          throw new IllegalStateException("Expected the player to supply the shard");
        shot("lumina-transfer");
      }
      if (t == 140) server(p -> {
        var collector = (LuminallTankBlockEntity)p.serverLevel().getBlockEntity(POS.east(2));
        collector.tank.fill(new net.minecraftforge.fluids.FluidStack(Luminall.SOURCE.get(), 100),
            net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
        p.teleportTo(p.serverLevel(), 62.5, 64, 6.2, 170, 9);
      });
      if (t == 168) {
        var source = ((Infuser)mc.level.getBlockEntity(POS)).transferSource(0);
        if (source == null || !POS.east(2).equals(source.block()))
          throw new IllegalStateException("Expected the Collector to supply the shard");
        shot("collector-to-shard");
      }
      if (t == 170) server(p -> {
        p.teleportTo(p.serverLevel(), 60.5, 64, 3.1, 180, 18);
      });
      if (t == 183) {
        var source = ((Infuser)mc.level.getBlockEntity(POS)).transferSource(0);
        if (source == null || source.entityId() != mc.player.getId())
          throw new IllegalStateException("Returning player did not resume supplying the shard");
      }
      if (t == 185) server(p -> {
        var inf = (Infuser)p.serverLevel().getBlockEntity(POS);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        inf.getBlockState().use(p.serverLevel(), p, InteractionHand.MAIN_HAND,
            new BlockHitResult(Vec3.atLowerCornerOf(POS).add(.25, 1, .25), Direction.UP, POS, false));
      });
      if (t == 210) {
        if (pulses < 1 || pops != 1 || xp != 0)
          throw new IllegalStateException("Unexpected sound counts: pulse=" + pulses + " pop=" + pops + " XP=" + xp);
        System.out.println("INFUSION_UPDATE_VISUAL_COMPLETE pulses=" + pulses + " pops=" + pops + " XP=" + xp);
        mc.stop();
      }
    } catch (Throwable failure) {
      failure.printStackTrace(); System.out.println("INFUSION_UPDATE_VISUAL_FAILED " + failure); mc.stop();
    }
  }
}
