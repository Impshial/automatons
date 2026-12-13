package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** A carried vehicle is transferred atomically; a parked one is retrieved on foot. */
public final class WorkerScooter {
  private static final int MIN_TRIP_DISTANCE=12;
  private final Lumberton w;
  private BlockPos parked;
  private long retry,approachingSince;
  private Vec3 rideProgress, blockedAt;
  private long rideMovedAt;
  public WorkerScooter(Lumberton worker){w=worker;}
  public static boolean personal(Lumberton w,ItemStack stack) {
    if(!stack.is(ScooterContent.ITEM.get()))return false;
    var n=ScooterItem.vehicle(stack);return n.hasUUID("Assigned")&&n.getUUID("Assigned").equals(w.getUUID());
  }
  private Scooter deployed() {
    return w.scooterId!=null&&w.level() instanceof ServerLevel l&&l.getEntity(w.scooterId) instanceof Scooter s
        &&w.getUUID().equals(s.assigned)?s:null;
  }
  public boolean tick() {
    if(!(w.level() instanceof ServerLevel l))return w.getVehicle() instanceof Scooter;
    if(w.getVehicle() instanceof Scooter s) {
      w.getNavigation().stop();((WorkerMoveControl)w.getMoveControl()).stop();w.clearChop();
      if(rideProgress==null||s.position().distanceToSqr(rideProgress)>.25) {
        rideProgress=s.position();rideMovedAt=l.getGameTime();
      } else if(!s.tripComplete&&l.getGameTime()-rideMovedAt>=60) {
        blockedAt=s.position();s.tripComplete=true;s.stop();
      }
      if(Graves.get(l).next(w)!=null||w.threats.escaping||w.threats.hidingFromCreeper()||!w.isGuard()&&Threats.nightOrStorm(l)
          ||w.emergency.recovering||w.combat.busy()||w.guarding.responding()
          ||w.getLastHurtByMob()!=null&&w.getLastHurtByMob().isAlive()
              &&w.tickCount-w.getLastHurtByMobTimestamp()<100||!w.authorized){s.tripComplete=true;s.stop();}
      if(!s.ignition()&&s.stopped()) {
        if(!s.tripComplete&&s.destination!=null&&s.fuel()>0&&s.driveTo(s.destination))return true;
        parked=s.blockPosition();w.stopRiding();s.stow(w);rideProgress=null;
        retry=l.getGameTime()+(blockedAt==null?40:200);w.resetWorkPath();
        w.state(blockedAt==null?"Parking scooter":"Continuing on foot");return true;
      }
      w.state(s.ignition()?"Riding scooter":"Coasting to a stop");return true;
    }
    rideProgress=null;
    if(Graves.get(l).next(w)!=null||!w.isGuard()&&Threats.nightOrStorm(l))return false;
    var s=deployed();
    if(s==null||!s.getPassengers().isEmpty()||!s.stopped())return false;
    parked=s.blockPosition();
    if(!Inventories.insert(w.cargo,s.packed(),true).isEmpty()||PathTravel.emergency(w)||!w.authorized)return false;
    if(s.distanceToSqr(w)<=9){s.stow(w);approachingSince=0;return false;}
    if(l.getGameTime()<retry||w.distanceToSqr(Vec3.atCenterOf(parked))>128*128)return false;
    if(approachingSince==0)approachingSince=l.getGameTime();
    if(l.getGameTime()-approachingSince>200){retry=l.getGameTime()+200;approachingSince=0;return false;}
    BlockPos approach=null;
    for(Direction d:Direction.Plane.HORIZONTAL) {
      var pos=parked.relative(d,2);if(WorkerMovement.standingPoint(w,pos)!=null){approach=pos;break;}
    }
    if(approach==null){retry=l.getGameTime()+100;return false;}
    WorkerMovement.walkGround(w,approach,"Retrieving scooter");return true;
  }
  public boolean offer(BlockPos target) {
    if(!(w.level() instanceof ServerLevel l)||w.owner==null||w.isPassenger()||PathTravel.emergency(w)
        ||!w.isGuard()&&Threats.nightOrStorm(l)
        ||w.mourning.active()||!w.authorized||w.operating()==0||l.getGameTime()<retry
        ||w.distanceToSqr(Vec3.atCenterOf(target))<MIN_TRIP_DISTANCE*MIN_TRIP_DISTANCE||Math.abs(w.getY()-target.getY())>6)return false;
    if(blockedAt!=null) {
      if(w.position().distanceToSqr(blockedAt)<36)return false;
      blockedAt=null;
    }
    retry=l.getGameTime()+100;
    int slot=-1;for(int i=0;i<w.cargo.getSlots();i++)if(personal(w,w.cargo.getStackInSlot(i))&&ScooterItem.vehicle(w.cargo.getStackInSlot(i)).getInt("Fuel")>0){slot=i;break;}
    if(slot<0)return false;
    var candidates=new ArrayList<BlockPos>();
    for(int dx=-5;dx<=5;dx++)for(int dz=-5;dz<=5;dz++) {
      if(dx*dx+dz*dz<9||dx*dx+dz*dz>25)continue;
      for(int dy=1;dy>=-2;dy--){var p=target.offset(dx,dy,dz);if(clear(p)){candidates.add(p);break;}}
    }
    candidates.sort(Comparator.comparingDouble(p->w.distanceToSqr(Vec3.atCenterOf(p))));
    if(candidates.isEmpty())return false;
    Scooter s=null;
    for(Direction d:Direction.Plane.HORIZONTAL) {
      var pos=w.blockPosition().relative(d,2);if(!clear(pos))continue;
      s=ScooterItem.place(l,w.owner,w.cargo.getStackInSlot(slot),pos,w.getYRot());if(s!=null)break;
    }
    if(s==null)return false;
    w.scooterId=s.getUUID();parked=s.blockPosition();
    for(BlockPos candidate:candidates)if(s.driveTo(candidate)) {
      w.getNavigation().stop();((WorkerMoveControl)w.getMoveControl()).stop();
      if(w.startRiding(s)){w.state("Riding scooter");return true;}
      break;
    }
    s.stop();s.stow(w);return false;
  }
  private boolean clear(BlockPos pos) {
    if(!w.level().hasChunkAt(pos)||!w.level().getFluidState(pos).isEmpty()
        ||!w.level().getBlockState(pos.below()).isFaceSturdy(w.level(),pos.below(),Direction.UP))return false;
    var box=ScooterContent.ENTITY.get().getDimensions().makeBoundingBox(Vec3.atBottomCenterOf(pos));
    return !QuarryAccess.forbidden(w,box)&&!QuarryElevatorAccess.unsafeShaft(w,pos)&&w.level().noCollision(w,box);
  }
  public CompoundTag save(){var n=new CompoundTag();if(parked!=null)n.putLong("Parked",parked.asLong());return n;}
  public void load(CompoundTag n){parked=n.contains("Parked")?BlockPos.of(n.getLong("Parked")):null;}
}
