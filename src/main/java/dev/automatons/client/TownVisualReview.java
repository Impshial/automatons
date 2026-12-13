package dev.automatons.client;
import dev.automatons.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
/** Explicit isolated review of the new content; never runs in ordinary game sessions. */
public final class TownVisualReview {
  private static int ticks;private static java.util.UUID guard;
  private static void server(java.util.function.Consumer<ServerPlayer> action){var mc=Minecraft.getInstance();mc.getSingleplayerServer().execute(()->{var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());if(p!=null)action.accept(p);});}
  private static void shot(String name){var mc=Minecraft.getInstance();Screenshot.grab(mc.gameDirectory,"automatons-town-"+name+".png",mc.getMainRenderTarget(),c->{});}
  public static void tick(){var mc=Minecraft.getInstance();int t=++ticks;
    if(t==1){mc.setScreen(null);mc.options.hideGui=true;server(p->{var l=p.serverLevel();l.setDayTime(6000);l.setWeatherParameters(6000,0,false,false);
      for(Entity e:l.getEntitiesOfClass(Entity.class,new AABB(-15,60,-15,15,85,15),e->!(e instanceof net.minecraft.world.entity.player.Player)))e.discard();
      for(BlockPos b:BlockPos.betweenClosed(new BlockPos(-15,63,-15),new BlockPos(15,78,15)))l.setBlock(b,b.getY()==63?Blocks.GRASS_BLOCK.defaultBlockState():Blocks.AIR.defaultBlockState(),2);
      // l.setBlock(new BlockPos(-4,64,0),TownContent.LAMP.get().defaultBlockState(),3);l.setBlock(new BlockPos(-2,64,0),VillageEquipment.LANTERN.get().defaultBlockState(),3);l.setBlock(new BlockPos(0,64,0),TownContent.CAMPFIRE.get().defaultBlockState(),3);
      // l.setBlock(new BlockPos(-2,67,0),Blocks.OAK_PLANKS.defaultBlockState(),3);l.setBlock(new BlockPos(-2,66,0),VillageEquipment.LANTERN.get().defaultBlockState().setValue(LanternBlock.HANGING,true),3);
      for(int job:new int[]{12,14,13}){var w=(job==13?Automatons.GUARDINGTON:Automatons.LUMBERTON).get().create(l);w.setJob(job);w.setNoAi(true);w.setYRot(180);w.setPos(job==12?3:job==14?5:7,64,0);l.addFreshEntity(w);if(job==13)guard=w.getUUID();}
      // var wisp=TownContent.ASHWISP.get().create(l);wisp.setNoAi(true);wisp.setPos(0,66,2);l.addFreshEntity(wisp);
      p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);p.connection.teleport(2,66,13,180,8);
    });}
    if(t==50)shot("town-workers");
    if(t==60)server(p->{var g=(Lumberton)p.serverLevel().getEntity(guard);g.setHealth(6);g.emergency.damaged(7);});
    if(t==66)shot("guard-burst");
    if(t==90)shot("guard-purple-recovery");
    if(t==110){System.out.println("TOWN_VISUAL_REVIEW_COMPLETE");mc.stop();}
  }
}
