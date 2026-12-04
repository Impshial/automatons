package dev.automatons.client;

import dev.automatons.*;
import net.minecraft.client.*;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;

/** Opt-in replay of the reported crash, only in a disposable copy of the affected save. */
public final class SurvivalRecoveryReview {
  private static int ticks, initialCargo=-1;
  private static boolean reachedSurface;
  private static volatile boolean ready=true;
  public static void tick() {
    if(!ready)return;
    var mc=Minecraft.getInstance();int t=++ticks;ready=false;
    if(t==1)mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0);
    mc.getSingleplayerServer().execute(()->{
      try {
        var player=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
        var level=player.serverLevel();
        if(t==1){player.setGameMode(GameType.SPECTATOR);player.teleportTo(level,-310,-25,191,90,25);}
        var paloma=level.getEntitiesOfClass(Lumberton.class,new AABB(new BlockPos(-316,-30,187)).inflate(140),
            w->w.getName().getString().equals("Paloma")).stream().findFirst().orElse(null);
        if(paloma!=null) {
          int count=0;for(int slot=0;slot<paloma.cargo.getSlots();slot++)count+=paloma.cargo.getStackInSlot(slot).getCount();
          if(initialCargo<0)initialCargo=count;
          if(paloma.getY()>=63.8)reachedSurface=true;
          if(t%100==0)System.out.println("SURVIVAL_RECOVERY tick="+t+" position="+paloma.position()+" status="+paloma.status()+" cargo="+count+" initial="+initialCargo);
          if(reachedSurface&&count<initialCargo&&paloma.isAlive()) {
            System.out.println("SURVIVAL_RECOVERY_COMPLETE tick="+t+" cargo="+count+" position="+paloma.position());
            mc.execute(()->{Screenshot.grab(mc.gameDirectory,"automatons-0182-survival-recovered.png",mc.getMainRenderTarget(),c->{});mc.stop();});
          }
        }
        if(t>=2400)throw new IllegalStateException("Survival recovery did not complete; found="+(paloma!=null)+" reachedSurface="+reachedSurface);
        ready=true;
      }catch(Throwable error){error.printStackTrace();mc.execute(mc::stop);}
    });
  }
}
