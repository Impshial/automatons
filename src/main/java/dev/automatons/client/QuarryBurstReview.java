package dev.automatons.client;

import dev.automatons.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;

/** Opt-in disposable client review. Never edits a user save. */
public final class QuarryBurstReview {
  private static int ticks, stage, firedAt, lastShot;
  private static java.util.UUID guard;
  private static void server(java.util.function.Consumer<ServerPlayer> action) {
    var mc=Minecraft.getInstance();mc.getSingleplayerServer().execute(()->{
      var p=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());if(p!=null)action.accept(p);
    });
  }
  private static void shot(String name) {
    var mc=Minecraft.getInstance();Screenshot.grab(mc.gameDirectory,"automatons-01410-"+name+".png",mc.getMainRenderTarget(),c->{});
    System.out.println("QUARRY_BURST_SHOT "+name+" age="+TownEffects.reviewAge()+" skyFlash="+mc.level.getSkyFlashTime());
  }
  public static void tick() {
    if(stage>=6)return;
    var mc=Minecraft.getInstance();int t=++ticks;
    if(t==1) {
      mc.setScreen(null);mc.options.hideGui=true;mc.options.fov().set(85);mc.options.hideLightningFlash().set(false);
      server(p->{var l=p.serverLevel();l.setDayTime(18000);l.setWeatherParameters(6000,0,false,false);
        for(Entity e:l.getEntitiesOfClass(Entity.class,new AABB(-45,60,-45,45,90,45),e->!(e instanceof net.minecraft.world.entity.player.Player)))e.discard();
        for(BlockPos b:BlockPos.betweenClosed(new BlockPos(-52,63,-52),new BlockPos(52,69,52)))l.setBlock(b,b.getY()==63?Blocks.GRASS_BLOCK.defaultBlockState():Blocks.AIR.defaultBlockState(),18);
        for(Direction d:Direction.Plane.HORIZONTAL)l.setBlock(new BlockPos(0,63,0).relative(d,16),Blocks.GOLD_BLOCK.defaultBlockState(),3);
        for(Direction d:Direction.Plane.HORIZONTAL)l.setBlock(new BlockPos(0,63,0).relative(d,48),Blocks.QUARTZ_BLOCK.defaultBlockState(),3);
        var g=Automatons.GUARDINGTON.get().create(l);g.owner=p.getUUID();g.setJob(WorkerJob.GUARDINGTON);g.setNoAi(true);g.operating(200000);g.setPos(0,64,0);l.addFreshEntity(g);guard=g.getUUID();
        p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);p.connection.teleport(40,84,40,135,19);
      });
    }
    if(t==130){shot("night-before");server(p->{var g=(Lumberton)p.serverLevel().getEntity(guard);g.setHealth(6);g.emergency.damaged(7);});firedAt=t;}
    int age=TownEffects.reviewAge();
    if(stage==0&&age>=6){shot("full-radius");stage++;}
    if(stage==1&&age>=18){shot("ring-three-chunks-and-fade");stage++;}
    if(stage==2&&age>=28){shot("runes-after-ball");stage++;}
    if(stage==3&&age<0&&t>firedAt+65){shot("after-night-restored");stage++;lastShot=t;
      server(p->{var l=p.serverLevel();l.setDayTime(6000);var g=l.getEntity(guard);if(g!=null)g.discard();
        var b=new BuildingProject();b.purpose=WorksitePurpose.QUARRY;b.anchor=new BlockPos(-7,64,-14);b.front=Direction.SOUTH;
        var template=b.template(l);
        for(var c:template.cells)l.setBlock(template.world(b.anchor,b.front,c.local()),c.state().rotate(template.rotationFor(b.front)),18);
        p.connection.teleport(22,79,25,143,34);
      });
    }
    if(stage==4&&t>lastShot+60){shot("quarry-fence-and-pit-door");stage++;lastShot=t;
      server(p->p.connection.teleport(10,69,-24,28,12));}
    if(stage==5&&t>lastShot+45){shot("quarry-rear-door");System.out.println("QUARRY_BURST_REVIEW_COMPLETE");stage=6;mc.stop();}
    if(t>500){System.out.println("QUARRY_BURST_REVIEW_FAILED stage="+stage);mc.stop();}
  }
}
