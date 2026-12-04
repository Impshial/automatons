package dev.automatons.client;

import dev.automatons.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/** Packaged-client evidence, enabled only by the disposable visual smoke harness. */
public final class MourningReview {
  private static final BlockPos GRAVE = new BlockPos(80,80,0);
  private static final List<UUID> workers = new ArrayList<>();
  private static int ticks, arrivalChecks;
  private static volatile boolean ready;
  private static void server(java.util.function.Consumer<ServerPlayer> action) {
    var mc=Minecraft.getInstance();mc.getSingleplayerServer().execute(()->{
      try { action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID())); }
      catch(Throwable ex){ex.printStackTrace();mc.execute(mc::stop);}
    });
  }
  private static void shot(String name) {
    var mc=Minecraft.getInstance();Screenshot.grab(mc.gameDirectory,"automatons-0181-"+name+".png",mc.getMainRenderTarget(),c->{});
    System.out.println("MOURNING_IMAGE "+name);
  }
  private static void camera(ServerPlayer p,double x,double y,double z,float yaw,float pitch) {
    p.teleportTo(p.serverLevel(),x,y,z,yaw,pitch);
  }
  private static void faceView(ServerPlayer p, int index) {
    var w=(Lumberton)p.serverLevel().getEntity(workers.get(index));
    var direction=net.minecraft.world.phys.Vec3.atCenterOf(GRAVE).subtract(w.position()).multiply(1,0,1).normalize();
    p.setGameMode(GameType.SPECTATOR);
    camera(p,w.getX()+direction.x*2.6,w.getY()+(w.isGuard()?.15:-.55),w.getZ()+direction.z*2.6,w.getYRot()+180,-3);
  }
  public static void tick() {
    var mc=Minecraft.getInstance();if(ticks>0&&!ready)return;int t=++ticks;
    try {
      if(t==1) {mc.options.guiScale().set(2);mc.options.fov().set(65);mc.options.hideGui=true;mc.resizeDisplay();server(p->{
        var l=p.serverLevel();l.setDayTime(6000);l.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false,l.getServer());
        for(var e:l.getEntitiesOfClass(Entity.class,new net.minecraft.world.phys.AABB(GRAVE).inflate(40)))if(e!=p)e.discard();
        for(int x=-18;x<=24;x++)for(int z=-18;z<=18;z++) {
          l.setBlock(GRAVE.offset(x,-1,z),Blocks.STONE_BRICKS.defaultBlockState(),2);
          for(int y=0;y<7;y++)l.setBlock(GRAVE.offset(x,y,z),Blocks.AIR.defaultBlockState(),2);
        }
        p.setGameMode(GameType.CREATIVE);p.getAbilities().flying=true;p.onUpdateAbilities();p.getInventory().clearContent();camera(p,84,82,7,150,22);
        UUID town=UUID.randomUUID();
        for(int i=0;i<3;i++) {
          var w=(i==2?Automatons.GUARDINGTON:Automatons.LUMBERTON).get().create(l);
          w.owner=p.getUUID();w.homeId=town;w.homeDimension=l.dimension().location().toString();
          w.setPos(77.5+i*3,80,5.5);w.authorized=false;
          if(i<2)w.appearance(WorkerAppearance.initial(900+i));
          l.addFreshEntity(w);workers.add(w.getUUID());
        }
        var dead=Automatons.LUMBERTON.get().create(l);dead.owner=p.getUUID();dead.homeId=town;dead.homeDimension=l.dimension().location().toString();
        dead.setNoAi(true);dead.setPos(80.5,80,.5);dead.setYRot(180);l.addFreshEntity(dead);
        l.setBlock(GRAVE.below(),Blocks.DIAMOND_BLOCK.defaultBlockState(),2);
        dead.hurt(l.damageSources().genericKill(),Float.MAX_VALUE);
        if(!l.getBlockState(GRAVE.below()).is(Blocks.DIAMOND_BLOCK)||!(l.getBlockEntity(GRAVE)instanceof ChestBlockEntity))
          throw new IllegalStateException("Death changed original support or missed chest");
        int i=0;for(Direction facing:Direction.Plane.HORIZONTAL) {
          var at=GRAVE.offset(10+i++*3,0,0);
          l.setBlock(at,Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING,facing),3);
          l.setBlock(at.above(),Graves.STONE.get().defaultBlockState().setValue(GravestoneBlock.FACING,facing),3);
        }
        ready=true;
      });}
      if(t==175) {ready=false;server(p->{
        boolean arrived=true;
        for(UUID id:workers) {
          var w=(Lumberton)p.serverLevel().getEntity(id);
          System.out.println("MOURNING_ARRIVAL "+w.getName().getString()+" "+w.status()+" "+w.position());
          arrived &= w.mourningPose();
        }
        if(!arrived) {
          if(++arrivalChecks>=8)throw new IllegalStateException("Mourners did not finish approach");
          ticks=135;
        }
        ready=true;
      });}
      if(t==180)shot("independent-mourners");
      if(t==185)server(p->{
        for(UUID id:workers)if(!(p.serverLevel().getEntity(id)instanceof Lumberton w)||!w.mourningPose())throw new IllegalStateException("Mourner failed to arrive");
        faceView(p,0);
      });
      if(t==220)shot("bow-and-closed-eyes");
      if(t==225)server(p->faceView(p,2));
      if(t==250)shot("guard-bow-and-closed-eyes");
      if(t==260)server(p->{p.setGameMode(GameType.CREATIVE);p.getAbilities().flying=true;p.onUpdateAbilities();camera(p,82,81,4,153,22);p.openMenu((ChestBlockEntity)p.serverLevel().getBlockEntity(GRAVE));});
      if(t==290)shot("recovery-chest-open");
      if(t==300)server(p->{p.closeContainer();camera(p,84,82,7,150,22);p.serverLevel().removeBlock(GRAVE.above(),false);
        for(UUID id:workers)if(p.serverLevel().getEntity(id)instanceof Lumberton w){
          if(w.mourningPose()||w.mourning.active())throw new IllegalStateException("Removal did not cancel pose");w.setNoAi(true);
        }
      });
      if(t==330)shot("marker-removed-visits-cancelled");
      if(t==340)server(p->camera(p,95,83,8,180,25));
      if(t==370)shot("four-marker-rotations");
      if(t==400){System.out.println("MOURNING_REVIEW_COMPLETE");mc.stop();}
    }catch(Throwable ex){ex.printStackTrace();shot("failed");mc.stop();}
  }
}
