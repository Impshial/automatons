package dev.automatons.client;

import dev.automatons.*;
import net.minecraft.client.*;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;

/** Opt-in observation of the reported settlement in a disposable full-modpack world copy. */
public final class SettlementRecoveryReview {
  private static int ticks;
  private static double oldStop=Double.NaN;
  private static boolean sharedCollection, landed, checkedWorkshop;
  private static volatile boolean ready=true;
  private static boolean placementReview;
  public static void tick() {
    if(placementReview){SettlementPlacementReview.tick();return;}
    if(!ready)return;
    var mc=Minecraft.getInstance();int t=++ticks;ready=false;
    if(t==1)mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0);
    mc.getSingleplayerServer().execute(()->{
      try {
        var player=mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
        var level=player.serverLevel();
        if(t==1){player.setGameMode(GameType.SPECTATOR);player.teleportTo(level,-322,-46,183,-55,25);}
        var data=WorldData.get(level);
        var workshop=data.buildings.values().stream().filter(p->p.purpose==WorksitePurpose.BUILDER).findFirst().orElseThrow();
        if(t>40&&!checkedWorkshop) {
          if(!workshop.ready)throw new IllegalStateException("Workshop still incomplete: "+workshop.reason);
          workshop.repair(level);
          if(!workshop.ready)throw new IllegalStateException("Repair check reopened the workshop");
          checkedWorkshop=true;
          System.out.println("SETTLEMENT_WORKSHOP_READY completed="+workshop.completed.size());
        }
        var quarry=data.buildings.values().stream().filter(p->p.purpose==WorksitePurpose.QUARRY).findFirst().orElseThrow();
        var lift=quarry.elevatorId==null?null:level.getEntity(quarry.elevatorId) instanceof QuarryElevator e?e:null;
        var paloma=level.getEntitiesOfClass(Lumberton.class,new AABB(new BlockPos(-310,0,190)).inflate(160),
            w->w.getName().getString().equals("Paloma")).stream().findFirst().orElse(null);
        if(lift!=null&&Double.isNaN(oldStop))oldStop=lift.getY();
        if(paloma!=null&&!paloma.isPassenger()&&paloma.elevatorExit==null&&paloma.getY()<oldStop-2)landed=true;
        for(var network:data.logistics.values()) {
          var jobs=network.parcels.values().stream().filter(p->p.request.startsWith("collect:")
              &&quarry.totem.equals(p.source.totem())).toList();
          if(jobs.size()>1&&!sharedCollection) {
            sharedCollection=true;
            System.out.println("SETTLEMENT_SHARED_COLLECTION "+jobs.stream().map(p->p.runner+" "+p.source+" "+p.item+" quantity="+p.quantity+" picked="+p.picked).toList());
          }
        }
        if(t%100==0)System.out.println("SETTLEMENT_RECOVERY tick="+t+" lift="+(lift==null?"missing":lift.getY()+" "+lift.diagnostic())
            +" paloma="+(paloma==null?"missing":paloma.position()+" "+paloma.status())+" shared="+sharedCollection);
        if(checkedWorkshop&&sharedCollection&&landed) {
          System.out.println("SETTLEMENT_RECOVERY_COMPLETE tick="+t+" oldStop="+oldStop+" floor="+lift.lowerY());
          mc.execute(()->{Screenshot.grab(mc.gameDirectory,"automatons-0184-settlement-recovered.png",mc.getMainRenderTarget(),c->{});placementReview=true;});
          return;
        }
        if(t>=3000)throw new IllegalStateException("Settlement review incomplete: workshop="+checkedWorkshop+" shared="+sharedCollection+" landed="+landed);
        ready=true;
      }catch(Throwable error){error.printStackTrace();mc.execute(mc::stop);}
    });
  }
}
