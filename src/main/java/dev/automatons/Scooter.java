package dev.automatons;

import dev.luminancy.Luminall;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

/** Server-authoritative steering; fuel remains in this entity or its one packed item. */
public final class Scooter extends PathfinderMob {
  public static final double TOP_SPEED=.5612; // 2 × unmodified player sprint (5.612 m/s).
  public static final int CAPACITY=4_000_000; // thousandths of one mB; 4,000 mB physical tank.
  private static final EntityDataAccessor<Integer> FUEL=SynchedEntityData.defineId(Scooter.class,EntityDataSerializers.INT);
  private static final EntityDataAccessor<Integer> PAINT=SynchedEntityData.defineId(Scooter.class,EntityDataSerializers.INT);
  private static final EntityDataAccessor<Boolean> IGNITION=SynchedEntityData.defineId(Scooter.class,EntityDataSerializers.BOOLEAN);
  public UUID owner,assigned;
  public String assignedName="";
  private double speed,coastDeceleration;
  private float throttle,steer,desiredYaw;
  private static final float RIDER_BRAKE = .12f;
  private double waypointDistance;
  private int inputAt,startTicks;
  private boolean consumed;
  public BlockPos destination;
  public boolean tripComplete;

  public Scooter(EntityType<? extends Scooter> type,Level level) {
    super(type,level);setMaxUpStep(1);setPersistenceRequired();blocksBuilding=true;
    moveControl=new MoveControl(this) {
      @Override public void tick() {
        if (!(getFirstPassenger() instanceof Lumberton)) return;
        if (operation != Operation.MOVE_TO) {
          throttle = 0;
          desiredYaw = getYRot();
          waypointDistance = 0;
          return;
        }
        operation = Operation.WAIT;
        Vec3 aim = new Vec3(wantedX, wantedY, wantedZ);
        var path = getNavigation().getPath();
        if (path != null && !path.isDone()) {
          int index = path.getNextNodeIndex();
          for (int i = Math.min(path.getNodeCount() - 1, index + 5); i > index; i--) {
            var point = path.getEntityPosAtNode(Scooter.this, i);
            if (!clearRideSegment(point)) continue;
            path.setNextNodeIndex(i);
            aim = point;
            break;
          }
        }
        Vec3 offset = aim.subtract(position());
        waypointDistance = offset.horizontalDistance();
        if (waypointDistance < .03) { throttle = 0; return; }
        desiredYaw = (float)Math.toDegrees(Math.atan2(-offset.x, offset.z));
        float turn = Math.abs(Mth.wrapDegrees(desiredYaw - getYRot()));
        double cornerSpeed = Math.sqrt(2 * RIDER_BRAKE * Math.max(0, waypointDistance - .15));
        throttle = turn > 55 ? 0 : (float)(Math.min(TOP_SPEED, cornerSpeed) / TOP_SPEED * Math.cos(Math.toRadians(turn)));
      }
    };
  }
  /** Shortcut small waypoint zigzags only when the whole scooter fits on supported road. */
  private boolean clearRideSegment(Vec3 end) {
    var delta = end.subtract(position());
    if (Math.abs(delta.y) > .12 || !(getFirstPassenger() instanceof Lumberton rider)) return false;
    int steps = Math.max(1, (int)Math.ceil(delta.horizontalDistance() / .4));
    for (int i = 1; i <= steps; i++) {
      var offset = delta.scale(i / (double)steps);
      var previous = delta.scale((i - 1) / (double)steps);
      var box = getBoundingBox().move(previous).expandTowards(offset.subtract(previous)).inflate(.08, 0, .08);
      var feet = BlockPos.containing(position().add(offset));
      if (!level().hasChunksAt(BlockPos.containing(box.minX, box.minY - 1, box.minZ),
                               BlockPos.containing(box.maxX, box.maxY, box.maxZ))
          || !level().getWorldBorder().isWithinBounds(box) || !level().getFluidState(feet).isEmpty()
          || !level().getBlockState(feet.below()).isFaceSturdy(level(), feet.below(), Direction.UP)
          || !level().noCollision(this, box) || QuarryAccess.forbidden(rider, box)
          || QuarryElevatorAccess.unsafeShaft(rider, feet)) return false;
    }
    return true;
  }
  @Override protected net.minecraft.world.entity.ai.navigation.PathNavigation createNavigation(Level level) {
    return new net.minecraft.world.entity.ai.navigation.GroundPathNavigation(this, level) {
      @Override protected void followThePath() {
        // The scooter is wider than a block. Track the center calculated for its hitbox
        // and reach each corner before steering towards the following segment.
        var point = path.getNextEntityPos(Scooter.this);
        if (position().subtract(point).horizontalDistanceSqr() <= .35 * .35
            && Math.abs(getY() - point.y) < 1) path.advance();
        doStuckDetection(getTempMobPos());
      }
    };
  }
  public static AttributeSupplier.Builder attributes(){return createMobAttributes().add(Attributes.MAX_HEALTH,20).add(Attributes.MOVEMENT_SPEED,TOP_SPEED).add(Attributes.FOLLOW_RANGE,128);}
  @Override protected void registerGoals(){}
  @Override protected void defineSynchedData(){super.defineSynchedData();entityData.define(FUEL,0);entityData.define(PAINT,0xb8d9ce);entityData.define(IGNITION,false);}
  public int fuel(){return entityData.get(FUEL);}
  public void fuel(int value){entityData.set(FUEL,Mth.clamp(value,0,CAPACITY));}
  public float fuelFraction(){return fuel()/(float)CAPACITY;}
  public int paint(){return entityData.get(PAINT);}
  public void paint(int rgb){entityData.set(PAINT,rgb&0xffffff);}
  public boolean ignition(){return entityData.get(IGNITION);}
  public boolean stopped(){return Math.abs(speed)<.001&&getDeltaMovement().horizontalDistanceSqr()<.00001;}
  public double roadSpeed(){return speed;}
  public boolean owns(Player player){return owner==null||owner.equals(player.getUUID());}
  @Override public boolean isControlledByLocalInstance(){return !level().isClientSide;}
  // Mob.getNavigation/MoveControl otherwise redirect the rider's controls to the mount.
  // Scooter travel owns its navigator; the worker only chooses the trip destination.
  @Override public LivingEntity getControllingPassenger(){return null;}
  @Override public boolean removeWhenFarAway(double distance){return false;}
  @Override public boolean canBeLeashed(Player player){return false;}
  @Override public boolean canPickUpLoot(){return false;}
  @Override public boolean isPushable(){return false;}
  @Override public boolean isPickable(){return !isRemoved();}
  @Override public boolean canBeCollidedWith(){return isAlive();}
  @Override public boolean canCollideWith(Entity other){return !isPassengerOfSameVehicle(other)&&other.canBeCollidedWith();}
  @Override protected boolean canAddPassenger(Entity entity){return getPassengers().isEmpty()&&(entity instanceof Player||entity instanceof Lumberton w&&w.getUUID().equals(assigned));}

  public boolean start() {
    if(level().isClientSide||fuel()==0||!isAlive())return false;
    if(!ignition()){entityData.set(IGNITION,true);startTicks=8;coastDeceleration=0;playSound(ScooterContent.START.get(),.35f,1);}
    return true;
  }
  public void stop() {
    if(level().isClientSide)return;
    if(ignition()||speed>.005&&coastDeceleration==0) {
      entityData.set(IGNITION,false);throttle=0;getNavigation().stop();
      coastDeceleration=speed>.005?speed*speed/(2*Math.max(1.12,speed*12)):0;
      playSound(ScooterContent.COAST.get(),.3f,1);
    }
  }
  public void input(float forward,float turning,boolean toggle) {
    if(toggle){if(ignition())stop();else start();}
    throttle=Mth.clamp(forward,0,1);steer=Mth.clamp(turning,-1,1);inputAt=tickCount;
    if(forward<0)stop();
  }
  public boolean driveTo(BlockPos target) {
    destination=target.immutable();tripComplete=false;if(!start())return false;
    var path=getNavigation().createPath(target,0);
    if(path==null||!path.canReach()){stop();return false;}
    getNavigation().moveTo(path,1);return true;
  }
  @Override public void tick() {
    if(!level().isClientSide) {
      if(getFirstPassenger() instanceof Player&&tickCount-inputAt>15)throttle=steer=0;
      if(getFirstPassenger() instanceof Lumberton w&&w.operating()==0){stop();speed=0;setDeltaMovement(Vec3.ZERO);}
      if(getPassengers().isEmpty()&&ignition())stop();
      if(destination!=null&&getFirstPassenger() instanceof Lumberton&&distanceToSqr(Vec3.atBottomCenterOf(destination))<2.25){tripComplete=true;stop();}
    }
    super.tick();
    if(!level().isClientSide&&ignition()) {
      fuel(fuel()-(speed>.01?100:10));if(fuel()==0)stop();
    }
  }
  @Override public void travel(Vec3 ignored) {
    if(level().isClientSide)return;
    if(getFirstPassenger() instanceof Player)setYRot(getYRot()-steer*(float)(1.2+3.2*Math.min(1,speed/TOP_SPEED)));
    boolean workerRiding = getFirstPassenger() instanceof Lumberton;
    if (workerRiding && ignition())
      setYRot(Mth.approachDegrees(getYRot(), desiredYaw, speed < .12 ? 24 : 14));
    if(startTicks>0){startTicks--;throttle=0;}
    double desired=ignition()?TOP_SPEED*throttle:0;
    if(!workerRiding&&!ignition()&&coastDeceleration>0)speed=Math.max(0,speed-coastDeceleration);
    else speed=Mth.approach((float)speed,(float)desired,desired>speed?.018f:workerRiding?RIDER_BRAKE:.014f);
    if (workerRiding && ignition()) {
      speed = Math.min(speed, waypointDistance);
      if (Math.abs(Mth.wrapDegrees(desiredYaw - getYRot())) > 45) speed = 0;
    }
    if(speed<.0005){speed=0;coastDeceleration=0;}
    double yaw=Math.toRadians(getYRot());Vec3 delta=new Vec3(-Math.sin(yaw)*speed,Math.max(-.8,getDeltaMovement().y-.08),Math.cos(yaw)*speed);
    var next=blockPosition().offset((int)Math.signum(delta.x),0,(int)Math.signum(delta.z));
    boolean denied=!level().hasChunkAt(next)||!level().getWorldBorder().isWithinBounds(next);
    if(getFirstPassenger() instanceof Lumberton w) {
      var box=w.getDimensions(Pose.STANDING).makeBoundingBox(w.position().add(delta));
      denied|=QuarryAccess.forbidden(w,box)||QuarryElevatorAccess.clip(w,delta)!=delta;
    }
    if (workerRiding && !denied && speed > 0 && !clearNextStep(delta)) {
      // The intended segment can be clear while the scooter is still turning toward it.
      // Align before advancing; if the road changed, give navigation a fresh route.
      denied = true;
      if (Math.abs(Mth.wrapDegrees(desiredYaw - getYRot())) < 1 && ignition() && tickCount % 15 == 0)
        getNavigation().recomputePath();
      setYRot(desiredYaw);
    }
    if(denied){speed=0;delta=new Vec3(0,delta.y,0);}
    setDeltaMovement(delta);move(MoverType.SELF,delta);
    if(horizontalCollision){speed=0;coastDeceleration=0;}
    setDeltaMovement(0,onGround()?0:delta.y,0);yBodyRot=getYRot();yHeadRot=getYRot();
  }
  private boolean clearNextStep(Vec3 motion) {
    var swept = getBoundingBox().expandTowards(motion.x, 0, motion.z);
    if (level().noCollision(this, swept)) return true;
    var path = getNavigation().getPath();
    return onGround() && path != null && !path.isDone() && path.getNextNode().y > getY() + .1
        && level().noCollision(this, swept.move(0, maxUpStep(), 0));
  }

  @Override protected void positionRider(Entity passenger,MoveFunction move) {
    if(!hasPassenger(passenger))return;
    Vec3 back=new Vec3(0,0,-.36).yRot(-getYRot()*Mth.DEG_TO_RAD);
    double hip=passenger instanceof Lumberton w?(w.isGuard()?.75:.5*WorkerAppearance.height(w.appearance())):.703125;
    move.accept(passenger,getX()+back.x,getY()+1.24-hip,getZ()+back.z);
    if(passenger instanceof Lumberton w){w.setYRot(getYRot());w.yBodyRot=getYRot();w.yHeadRot=getYRot();w.setXRot(0);}
  }
  @Override public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
    for(int r=1;r<=3;r++)for(Direction d:Direction.Plane.HORIZONTAL)for(int dy=1;dy>=-1;dy--) {
      var pos=blockPosition().relative(d,r).above(dy);var point=Vec3.atBottomCenterOf(pos);var box=passenger.getDimensions(Pose.STANDING).makeBoundingBox(point);
      if(level().hasChunkAt(pos)&&level().getBlockState(pos.below()).isFaceSturdy(level(),pos.below(),Direction.UP)
          &&level().noCollision(passenger,box)&&!(passenger instanceof Lumberton w&&QuarryAccess.forbidden(w,box)))return point;
    }
    return position().add(0,1.3,0);
  }
  @Override protected void removePassenger(Entity passenger){super.removePassenger(passenger);if(!level().isClientSide){destination=null;stop();}}
  @Override public boolean hurt(DamageSource source,float amount) {
    if(source.getEntity() instanceof Player p&&owns(p)&&p.isShiftKeyDown()&&getPassengers().isEmpty()&&stopped())return pack(p);
    return false; // Packing preserves the paid vehicle and tank; attacks never spill/delete it.
  }
  @Override public InteractionResult mobInteract(Player player,InteractionHand hand) {
    var held=player.getItemInHand(hand);
    if(player.isSpectator()||!player.mayBuild())return InteractionResult.FAIL;
    if(held.getItem() instanceof DyeItem dye) {
      if(!owns(player))return InteractionResult.FAIL;
      if(!level().isClientSide){paint(dye.getDyeColor().getTextColor());if(!player.isCreative())held.shrink(1);}
      return InteractionResult.sidedSuccess(level().isClientSide);
    }
    if(held.getItem() instanceof WandItem) {
      if(!owns(player))return InteractionResult.FAIL;
      if(!level().isClientSide) {
        if(player.isShiftKeyDown()&&WandItem.mode(held)==3)pack(player);
        else if(WandItem.mode(held)==0&&held.hasTag()&&held.getTag().hasUUID("Worker")) {
          var n=held.getTag();var worker=((ServerLevel)level()).getEntity(n.getUUID("Worker"));
          if(worker instanceof Lumberton w&&w.owns(player)&&getPassengers().isEmpty()&&stopped()) {
            assigned=w.getUUID();assignedName=w.getName().getString();owner=player.getUUID();w.scooterId=getUUID();
            setCustomName(Component.literal("Utility Scooter — "+assignedName));setCustomNameVisible(true);WandItem.cancel(held);
            player.displayClientMessage(Component.literal("Scooter assigned to "+assignedName),true);
          }
        }
      }
      return InteractionResult.sidedSuccess(level().isClientSide);
    }
    var container=held.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).orElse(null);
    if(container!=null&&!container.drain(new FluidStack(Luminall.SOURCE.get(),Integer.MAX_VALUE),IFluidHandler.FluidAction.SIMULATE).isEmpty()) {
      if(!level().isClientSide){player.setItemInHand(hand,refuel(held));playSound(SoundEvents.BOTTLE_EMPTY,.5f,1);}
      return InteractionResult.sidedSuccess(level().isClientSide);
    }
    if(!getPassengers().isEmpty())return InteractionResult.FAIL;
    if(!level().isClientSide){destination=null;player.startRiding(this);desiredYaw=getYRot();}
    return InteractionResult.sidedSuccess(level().isClientSide);
  }
  public ItemStack refuel(ItemStack original) {
    var copy=original.copy();var h=copy.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).orElse(null);if(h==null)return original;
    var available=h.drain(new FluidStack(Luminall.SOURCE.get(),(CAPACITY-fuel())/1000),IFluidHandler.FluidAction.SIMULATE);
    if(available.isEmpty())return original;
    var moved=h.drain(available,IFluidHandler.FluidAction.EXECUTE);
    if(moved.getFluid().isSame(Luminall.SOURCE.get()))fuel(fuel()+moved.getAmount()*1000);
    return h.getContainer();
  }
  public ItemStack packed() {
    var item=new ItemStack(ScooterContent.ITEM.get());var n=new CompoundTag();writeVehicle(n);n.putUUID("Vehicle",getUUID());item.getOrCreateTag().put("Scooter",n);return item;
  }
  public boolean pack(Player player) {
    if(consumed||!owns(player)||!getPassengers().isEmpty()||!stopped())return false;
    var item=packed();if(!player.getInventory().add(item))player.drop(item,false);consumed=true;discard();return true;
  }
  public boolean stow(Lumberton w) {
    if(consumed||!w.getUUID().equals(assigned)||!getPassengers().isEmpty()||!stopped()||distanceToSqr(w)>9)return false;
    var stack=packed();if(!Inventories.insert(w.cargo,stack,true).isEmpty())return false;
    Inventories.insert(w.cargo,stack,false);consumed=true;discard();return true;
  }
  private void writeVehicle(CompoundTag n){if(owner!=null)n.putUUID("Owner",owner);if(assigned!=null)n.putUUID("Assigned",assigned);n.putString("AssignedName",assignedName);n.putInt("Fuel",fuel());n.putInt("Paint",paint());}
  public void readVehicle(CompoundTag n){owner=n.hasUUID("Owner")?n.getUUID("Owner"):null;assigned=n.hasUUID("Assigned")?n.getUUID("Assigned"):null;assignedName=n.getString("AssignedName");fuel(n.getInt("Fuel"));if(n.contains("Paint"))paint(n.getInt("Paint"));if(assigned!=null){setCustomName(Component.literal("Utility Scooter — "+assignedName));setCustomNameVisible(true);}}
  @Override public void addAdditionalSaveData(CompoundTag n){super.addAdditionalSaveData(n);writeVehicle(n);if(destination!=null)n.putLong("Destination",destination.asLong());n.putBoolean("TripComplete",tripComplete);}
  @Override public void readAdditionalSaveData(CompoundTag n){super.readAdditionalSaveData(n);readVehicle(n);destination=n.contains("Destination")?BlockPos.of(n.getLong("Destination")):null;tripComplete=n.getBoolean("TripComplete");entityData.set(IGNITION,false);speed=0;}
}
