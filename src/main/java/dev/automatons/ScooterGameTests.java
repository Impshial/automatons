package dev.automatons;

import dev.luminancy.EmptyTankIngredient;
import dev.luminancy.Luminall;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_scooters")
@PrefixGameTestTemplate(false)
public final class ScooterGameTests {
  private static int serial;
  record Rig(ServerLevel level,BlockPos origin,ServerPlayer player) {}
  private static Rig rig(GameTestHelper h) {
    var l=h.getLevel();var p=new BlockPos(16000+200*++serial,190,16000);
    for(int x=-2;x<=9;x++)for(int z=-2;z<=2;z++)l.setChunkForced((p.getX()>>4)+x,(p.getZ()>>4)+z,true);
    for(int x=-6;x<=145;x++)for(int z=-6;z<=6;z++) {
      l.setBlock(p.offset(x,-1,z),Blocks.STONE.defaultBlockState(),18);
      for(int y=0;y<=4;y++)l.setBlock(p.offset(x,y,z),Blocks.AIR.defaultBlockState(),18);
    }
    var player=FakePlayerFactory.get(l,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"ScooterTest"));player.setGameMode(GameType.SURVIVAL);player.getAbilities().mayBuild=true;
    player.moveTo(Vec3.atBottomCenterOf(p));return new Rig(l,p,player);
  }
  private static Scooter vehicle(Rig r) {
    var s=ScooterContent.ENTITY.get().create(r.level);s.owner=r.player.getUUID();s.moveTo(Vec3.atBottomCenterOf(r.origin));s.setYRot(-90);s.fuel(Scooter.CAPACITY);r.level.addFreshEntity(s);return s;
  }
  @GameTest(template="empty",timeoutTicks=100)
  public static void refuel_dye_pack_redeploy_and_reload_preserve_vehicle(GameTestHelper h) {
    var r=rig(h);var s=vehicle(r);s.fuel(0);s.assigned=UUID.randomUUID();s.assignedName="Test worker";
    var tank=new ItemStack(Luminall.TANK_ITEM.get());tank.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).orElseThrow(IllegalStateException::new).fill(new FluidStack(Luminall.SOURCE.get(),1500),IFluidHandler.FluidAction.EXECUTE);
    var emptied=s.refuel(tank);h.assertTrue(s.fuel()==1_500_000&&EmptyTankIngredient.empty(emptied),"Fuel transfer duplicated or lost fluid");
    r.player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.RED_DYE,2));s.mobInteract(r.player,InteractionHand.MAIN_HAND);
    h.assertTrue(s.paint()==DyeColor.RED.getTextColor()&&s.fuel()==1_500_000&&r.player.getMainHandItem().getCount()==1,"Dye changed contents or was not consumed");
    var id=s.getUUID();var stack=s.packed();s.discard();var redeployed=ScooterItem.place(r.level,r.player.getUUID(),stack,r.origin,-90);
    h.assertTrue(redeployed!=null&&stack.isEmpty()&&redeployed.getUUID().equals(id)&&redeployed.assigned.equals(s.assigned)&&redeployed.paint()==s.paint()&&redeployed.fuel()==s.fuel(),"Packed vehicle lost identity/contents");
    var saved=redeployed.saveWithoutId(new CompoundTag());redeployed.discard();var restored=ScooterContent.ENTITY.get().create(r.level);restored.load(saved);
    h.assertTrue(restored.paint()==s.paint()&&restored.fuel()==s.fuel()&&restored.assigned.equals(s.assigned)&&!restored.ignition(),"Reload lost parked state");
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=250)
  public static void player_accelerates_to_fixed_speed_and_coasts_more_than_one_block(GameTestHelper h) {
    var r=rig(h);var s=vehicle(r);r.player.startRiding(s);double[] stopX={0};boolean[] stop={false};
    h.onEachTick(()->{
      if(h.getTick()<70){s.input(1,0,h.getTick()==1);if(h.getTick()==65)h.assertTrue(s.roadSpeed()>.55&&s.roadSpeed()<=Scooter.TOP_SPEED+.001,"Incorrect top speed: "+s.roadSpeed());}
      else if(!stop[0]){stop[0]=true;stopX[0]=s.getX();s.stop();}
      else if(s.stopped()) {
        h.assertTrue(s.getX()-stopX[0]>=1,"Stop failed to coast a block: "+(s.getX()-stopX[0]));
        h.assertTrue(s.fuel()<Scooter.CAPACITY&&s.fuel()>0,"Trip did not consume real fuel");
        r.player.stopRiding();s.discard();h.succeed();
      }
    });
  }
  @GameTest(template="empty",timeoutTicks=650)
  public static void worker_deploys_rides_parks_full_reloads_and_physically_retrieves(GameTestHelper h) {
    var r=rig(h);var w=Automatons.LUMBERTON.get().create(r.level);w.owner=r.player.getUUID();w.setJob(WorkerJob.RUNNERTON);w.operating(400000);w.authorized=true;w.packing=true;w.moveTo(Vec3.atBottomCenterOf(r.origin));w.setYRot(-90);w.speed.set(5);
    var s=ScooterContent.ENTITY.get().create(r.level);s.owner=w.owner;s.assigned=w.getUUID();s.assignedName="Runner";s.paint(0x426d93);s.fuel(2_000_000);var id=s.getUUID();w.cargo.setStackInSlot(0,s.packed());w.scooterId=id;r.level.addFreshEntity(w);
    int[] stage={0};double[] departure={0};
    h.onEachTick(()->{
      if(h.getTick()%20==0)System.out.println("SCOOTER_WORKER tick="+h.getTick()+" stage="+stage[0]+" worker="+w.position()+" riding="+w.isPassenger()+" vehicle="+(r.level.getEntity(id) instanceof Scooter v?v.position()+" speed="+v.roadSpeed()+" ignition="+v.ignition():"absent"));
      h.assertTrue(w.getY()>=r.origin.getY()-1,"Worker fell below road in stage "+stage[0]+" at "+w.position());
      if(stage[0]==0&&h.getTick()>3) {
        h.assertTrue(w.scooter.offer(r.origin.east(50)),"Worker failed to deploy on clear road");
        h.assertTrue(w.getVehicle() instanceof Scooter,"Worker did not mount");
        for(int i=0;i<w.cargo.getSlots();i++)w.cargo.setStackInSlot(i,new ItemStack(Items.COBBLESTONE,64));stage[0]=1;
      } else if(stage[0]==1&&!(w.getVehicle() instanceof Scooter)) {
        var parked=(Scooter)r.level.getEntity(id);
        h.assertTrue(parked!=null&&parked.stopped()&&parked.getX()>r.origin.getX()+35,"Full worker did not park near destination");
        h.assertTrue(parked.fuel()<2_000_000&&parked.paint()==0x426d93,"Travel changed paint or did not consume fuel");
        var saved=parked.saveWithoutId(new CompoundTag());parked.discard();var copy=ScooterContent.ENTITY.get().create(r.level);copy.load(saved);r.level.addFreshEntity(copy);
        var workerData=new CompoundTag();w.addAdditionalSaveData(workerData);w.readAdditionalSaveData(workerData);
        w.moveTo(copy.getX()-8,copy.getY(),copy.getZ());departure[0]=w.getX();w.cargo.setStackInSlot(0,ItemStack.EMPTY);stage[0]=2;
      } else if(stage[0]==2&&r.level.getEntity(id)==null) {
        h.assertTrue(WorkerScooter.personal(w,w.cargo.getStackInSlot(0))&&w.cargo.getStackInSlot(0).getCount()==1,"Retrieval lost/duplicated scooter");
        h.assertTrue(w.getX()>departure[0]+4,"Parked scooter retrieved remotely");
        for(int i=1;i<w.cargo.getSlots();i++)h.assertTrue(w.cargo.getStackInSlot(i).getCount()==64,"Retrieval lost cargo");
        w.discard();h.succeed();
      }
    });
  }
  @GameTest(template="empty",timeoutTicks=450)
  public static void worker_rides_around_opposing_walls_without_circling(GameTestHelper h) {
    var r=rig(h);
    for (int z=-6; z<=2; z++) for (int y=0; y<4; y++)
      r.level.setBlock(r.origin.offset(14,y,z), Blocks.STONE.defaultBlockState(),18);
    for (int z=-2; z<=6; z++) for (int y=0; y<4; y++)
      r.level.setBlock(r.origin.offset(30,y,z), Blocks.STONE.defaultBlockState(),18);
    var w=Automatons.LUMBERTON.get().create(r.level);
    w.owner=r.player.getUUID(); w.setJob(WorkerJob.RUNNERTON); w.operating(400000);
    w.authorized=true; w.packing=true; w.moveTo(Vec3.atBottomCenterOf(r.origin));
    r.level.addFreshEntity(w);
    var s=vehicle(r); s.assigned=w.getUUID(); w.scooterId=s.getUUID(); s.setOnGround(true);
    s.setYRot(90);
    h.assertTrue(w.startRiding(s) && s.driveTo(r.origin.east(45)), "No route around opposing walls");
    float[] previousYaw={90}, steering={0};
    int[] impacts={0};
    h.onEachTick(()->{
      steering[0]+=Math.abs(net.minecraft.util.Mth.wrapDegrees(s.getYRot()-previousYaw[0]));
      previousYaw[0]=s.getYRot();
      if (s.horizontalCollision) impacts[0]++;
      h.assertTrue(s.getY() >= r.origin.getY()-.5, "Rider went off road");
      if (!s.tripComplete && w.isPassenger()) return;
      h.assertTrue(s.position().distanceToSqr(Vec3.atBottomCenterOf(r.origin.east(45)))<6.25,
          "Gave up before arriving: "+s.position());
      h.assertTrue(steering[0]<650 && impacts[0]==0, "Excess steering or collision: "+steering[0]+"/"+impacts[0]);
      w.discard(); s.discard(); h.succeed();
    });
  }

  @GameTest(template="empty",timeoutTicks=300)
  public static void scooter_climbs_one_block_steps_and_stops_at_wall(GameTestHelper h) {
    var r=rig(h);var s=vehicle(r);r.player.startRiding(s);
    for(int x=8;x<50;x++)for(int z=-2;z<=2;z++)r.level.setBlock(r.origin.offset(x,0,z),Blocks.STONE.defaultBlockState(),3);
    for(int y=1;y<=3;y++)for(int z=-2;z<=2;z++)r.level.setBlock(r.origin.offset(36,y,z),Blocks.STONE.defaultBlockState(),3);
    h.onEachTick(()->{
      s.input(1,0,h.getTick()==1);
      if(h.getTick()>100){h.assertTrue(s.getY()>r.origin.getY()+.9,"Scooter did not step up");h.assertTrue(s.getX()<r.origin.getX()+36,"Scooter crossed solid wall");
        if(h.getTick()==150){h.assertTrue(s.roadSpeed()==0,"Scooter failed to stop at wall");r.player.stopRiding();s.discard();h.succeed();}}
    });
  }

  @GameTest(template="empty",timeoutTicks=600)
  public static void blocked_rider_packs_own_scooter_and_walks_around_parked_vehicle(GameTestHelper h) {
    var r=rig(h);var w=Automatons.LUMBERTON.get().create(r.level);
    w.owner=r.player.getUUID();w.setJob(WorkerJob.RUNNERTON);w.operating(400000);
    w.authorized=true;w.packing=true;w.speed.set(1);w.moveTo(Vec3.atBottomCenterOf(r.origin));
    r.level.addFreshEntity(w);
    var s=vehicle(r);s.assigned=w.getUUID();s.paint(0x426d93);w.scooterId=s.getUUID();
    var id=s.getUUID();s.setOnGround(true);
    h.assertTrue(w.startRiding(s)&&s.driveTo(r.origin.east(60)),"No initial scooter trip");
    Scooter[] obstruction={null};int[] dismounted={-1};
    h.onEachTick(()->{
      if(obstruction[0]==null&&s.getX()>r.origin.getX()+6) {
        var other=ScooterContent.ENTITY.get().create(r.level);other.owner=w.owner;
        other.assigned=UUID.randomUUID();other.fuel(123000);other.paint(0xff8800);
        other.moveTo(s.position().add(2,0,0));r.level.addFreshEntity(other);obstruction[0]=other;
      }
      if(obstruction[0]==null)return;
      if(dismounted[0]<0&&!w.isPassenger()) {
        dismounted[0]=(int)h.getTick();
        h.assertTrue(r.level.getEntity(id)==null,"Blocked scooter was not packed");
        ItemStack packed=ItemStack.EMPTY;int count=0;
        for(int i=0;i<w.cargo.getSlots();i++)if(WorkerScooter.personal(w,w.cargo.getStackInSlot(i))){packed=w.cargo.getStackInSlot(i);count+=packed.getCount();}
        var data=ScooterItem.vehicle(packed);
        h.assertTrue(count==1&&data.getUUID("Vehicle").equals(id)&&data.getInt("Paint")==0x426d93
            &&data.getInt("Fuel")>0&&data.getInt("Fuel")<Scooter.CAPACITY,"Recovery lost/duplicated scooter or its contents");
        h.assertTrue(!w.scooter.offer(r.origin.east(60)),"Redeployed at the obstruction");
      }
      if(dismounted[0]>=0) {
        h.assertTrue(!w.isPassenger(),"Remounted before walking clear");
        if(WorkerMovement.walkGround(w,r.origin.east(22),"Walking around parked scooter")) {
          h.assertTrue(obstruction[0].isAlive()&&obstruction[0].fuel()==123000
              &&obstruction[0].paint()==0xff8800,"Changed somebody else's parked scooter");
          w.discard();obstruction[0].discard();h.succeed();
        }
      }
      if(h.getTick()==550)h.fail("Scooter recovery stalled: "+w.status()+" "+w.position()+" riding="+w.isPassenger());
    });
  }
}
