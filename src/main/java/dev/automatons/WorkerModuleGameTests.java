package dev.automatons;

import java.util.UUID;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_modules")
@PrefixGameTestTemplate(false)
public final class WorkerModuleGameTests {
  @GameTest(template="empty",timeoutTicks=500)
  public static void speed_module_reduces_actual_quarry_cut_time(GameTestHelper h) {
    var workers=new Lumberton[3];var targets=new net.minecraft.core.BlockPos[3];
    long[] started={-1,-1,-1},finished={-1,-1,-1};
    var r=QuarryLiningGameTests.rig(h,net.minecraft.core.Direction.SOUTH,112);
    int layer=r.site().mine.quarry.layer;
    for(int i=0;i<3;i++) {
      int cell=new int[]{112,118,190}[i];
      targets[i]=r.site().mine.quarry.cell(r.site().mine,cell);
      if(i==0)h.getLevel().setBlock(targets[i],net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(),18);
      workers[i]=QuarryLiningGameTests.worker(h,r,targets[i]);workers[i].speed.set(1);
      if(i>0)workers[i].modules.setStackInSlot(0,new ItemStack(Automatons.SPEED_MODULE.get()));
      if(i==2)workers[i].speed.set(2);
      workers[i].setNoAi(i!=0);
    }
    h.onEachTick(()->{
      // Run one timer at a time so shared quarry claims cannot swap the test blocks.
      for(int i=0;i<3;i++)if(finished[i]<0&&(i==0||finished[i-1]>=0)) {
        if(started[i]<0&&workers[i].chopTarget()!=null)started[i]=h.getTick();
        if(h.getLevel().getBlockState(targets[i]).isAir()) {
          finished[i]=h.getTick();workers[i].setNoAi(true);
          h.assertTrue(started[i]>=0&&workers[i].mining.carried(Items.COBBLESTONE)==1,"Cut "+i+" started="+started[i]+" drops="+workers[i].mining.carried(Items.COBBLESTONE)+" "+workers[i].diagnostic());
          if(i<2) {
            var q=r.site().mine.quarry;q.layer=layer;q.done.set(0,225);q.done.clear(new int[]{112,118,190}[i+1]);
            h.getLevel().setBlock(targets[i+1],net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(),18);
            workers[i+1].setNoAi(false);
          }
        }
      }
      if(finished[0]>=0&&finished[1]>=0&&finished[2]>=0) {
        long normal=finished[0]-started[0]+1,fast=finished[1]-started[1]+1;
        h.assertTrue(fast==Math.ceil(normal/1.5),"Actual cut times were "+normal+" / "+fast);
        h.assertTrue(finished[2]-started[2]+1==Math.ceil(normal/2.0),"Command override did not halve actual cut time");
        workers[2].speed.set(1);
        h.assertTrue(workers[2].speed.multiplier()==1.5,"Returning to setting 1 lost the equipped rate");
        h.succeed();
      }
    });
  }
  @GameTest(template="empty",timeoutTicks=100)
  public static void equipped_and_command_rates_scale_actual_walking(GameTestHelper h) {
    for(int x=0;x<32;x++)for(int z=0;z<16;z++)h.setBlock(new net.minecraft.core.BlockPos(x,0,z),net.minecraft.world.level.block.Blocks.STONE);
    var workers=new Lumberton[4];double[] start=new double[4];
    for(int i=0;i<4;i++) {
      var w=Automatons.LUMBERTON.get().create(h.getLevel());workers[i]=w;
      w.owner=UUID.randomUUID();w.packing=true;w.operating(400000);w.speed.set(1);
      if(i>0)w.modules.setStackInSlot(0,new ItemStack(Automatons.SPEED_MODULE.get()));
      if(i>=2)w.speed.set(2);if(i==3)w.speed.set(1);
      w.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new net.minecraft.core.BlockPos(3,1,2+i*3))));
      w.setYRot(-90);h.getLevel().addFreshEntity(w);
    }
    h.onEachTick(()->{
      for(int i=0;i<4;i++) {
        var w=workers[i];var end=h.absolutePos(new net.minecraft.core.BlockPos(29,1,2+i*3));
        w.getMoveControl().setWantedPosition(end.getX()+.5,end.getY(),end.getZ()+.5,1);
        if(h.getTick()==15)start[i]=w.getX();
      }
      if(h.getTick()==35) {
        double normal=workers[0].getX()-start[0];
        h.assertTrue(normal>1,"Normal worker did not walk");
        for(int i=1;i<4;i++) {
          double expected=i==2?2:1.5,actual=(workers[i].getX()-start[i])/normal;
          h.assertTrue(Math.abs(actual-expected)<.03,"Walking rate "+i+" was "+actual+", expected "+expected);
        }
        for(var w:workers)w.discard();h.succeed();
      }
    });
  }
  @GameTest(template="empty",timeoutTicks=60)
  public static void hunter_speed_health_orders_reload_and_independent_removal(GameTestHelper h) {
    for (boolean reverse : new boolean[]{false,true}) {
      var w = Automatons.LUMBERTON.get().create(h.getLevel());
      w.owner=UUID.randomUUID(); w.setJob(WorkerJob.HUNTERTON); w.setHealth(19);
      int speed=reverse?1:0, health=1-speed;
      w.modules.insertItem(speed,new ItemStack(Automatons.SPEED_MODULE.get()),false);
      w.modules.insertItem(health,new ItemStack(Automatons.HEALTH_MODULE.get()),false);
      h.assertTrue(w.getHealth()==19 && w.getMaxHealth()==50,"Health module healed or failed");
      h.assertTrue(w.speed.multiplier()==1.5 && w.speed.duration(30)==20
          && Math.abs(w.getAttributeValue(Attributes.MOVEMENT_SPEED)-Balance.WALK.get()*1.5)<.000001,
          "Fractional speed or rounding failed");
      h.assertTrue(!w.modules.insertItem(health,new ItemStack(Automatons.SPEED_MODULE.get()),true).isEmpty(),
          "Duplicate speed module accepted");
      w.speed.set(2);
      h.assertTrue(w.speed.duration(30)==15 && w.speed.multiplier()==2,"Command did not override module");
      w.speed.set(1);
      w.setHealth(43);
      CompoundTag saved=new CompoundTag(); w.save(saved);
      var copy=(Lumberton)EntityType.loadEntityRecursive(saved,h.getLevel(),e->e);
      h.assertTrue(copy.getHealth()==43 && copy.getMaxHealth()==50 && copy.speed.multiplier()==1.5,
          "Reload lost health or modules");
      copy.modules.extractItem(speed,1,false);
      h.assertTrue(copy.speed.multiplier()==1 && copy.getMaxHealth()==50 && copy.getHealth()==43,
          "Removing Speed changed Health");
      copy.modules.extractItem(health,1,false);
      h.assertTrue(copy.getMaxHealth()==30 && copy.getHealth()==30,"Health removal did not clamp");
      var packed=WorkerIdentity.portable(w);
      var deployed=Automatons.LUMBERTON.get().create(h.getLevel());
      WorkerIdentity.apply(deployed,packed);
      h.assertTrue(deployed.getMaxHealth()==50 && deployed.getHealth()==43
          && deployed.speed.multiplier()==1.5,"Packed worker lost modules");
    }
    h.succeed();
  }

  @GameTest(template="empty",timeoutTicks=60)
  public static void quarry_inventory_charge_shrink_is_transactional_and_swaps_do_not_refill(GameTestHelper h) {
    for (boolean reverse : new boolean[]{false,true}) {
      var w=Automatons.LUMBERTON.get().create(h.getLevel());
      w.setJob(WorkerJob.QUARRYTON); w.operating(123_000);
      int inventory=reverse?1:0, charge=1-inventory;
      w.modules.insertItem(inventory,new ItemStack(Automatons.INVENTORY_MODULE.get()),false);
      w.modules.insertItem(charge,new ItemStack(Automatons.CHARGE_MODULE.get()),false);
      h.assertTrue(w.cargo.getSlots()==Inventories.cargoSlots(w.job())+9
          && w.chargeCapacity()==800_000 && w.operating()==123_000,"Wrong capacity or charge granted");
      for (int i=0;i<w.cargo.getSlots();i++) w.cargo.setStackInSlot(i,new ItemStack(Items.DIRT,64));
      var before=w.cargo.serializeNBT();
      h.assertTrue(w.modules.extractItem(inventory,1,false).isEmpty() && before.equals(w.cargo.serializeNBT()),
          "Inventory removal discarded cargo");
      for (int i=0;i<9;i++) w.cargo.setStackInSlot(i,ItemStack.EMPTY);
      h.assertTrue(!w.modules.extractItem(inventory,1,false).isEmpty()
          && w.cargo.getSlots()==Inventories.cargoSlots(w.job())
          && w.mining.carried(Items.DIRT)==Inventories.cargoSlots(w.job())*64,
          "Shrink failed to repack bonus slots");
      h.assertTrue(w.chargeCapacity()==800_000 && w.operating()==123_000,"Inventory removal changed Charge");
      w.operating(700_000); w.modules.extractItem(charge,1,false);
      h.assertTrue(w.operating()==400_000,"Charge removal did not clamp");
      w.modules.insertItem(charge,new ItemStack(Automatons.CHARGE_MODULE.get()),false);
      h.assertTrue(w.operating()==400_000,"Charge swap refilled battery");
    }
    h.succeed();
  }

  @GameTest(template="empty",timeoutTicks=60)
  public static void runner_fractional_speed_and_legacy_items_survive_profession_change(GameTestHelper h) {
    var w=Automatons.LUMBERTON.get().create(h.getLevel()); w.setJob(WorkerJob.RUNNERTON);
    var retired=Automatons.UPGRADES.values().iterator().next().get();
    w.cargo.setStackInSlot(0,new ItemStack(retired));
    w.modules.insertItem(0,new ItemStack(Automatons.SPEED_MODULE.get()),false);
    w.modules.insertItem(1,new ItemStack(Automatons.INVENTORY_MODULE.get()),false);
    h.assertTrue(Math.abs(w.getAttributeValue(Attributes.MOVEMENT_SPEED)-Balance.RUNNER_WALK.get()*1.5)<.000001,
        "Runner base speed replaced");
    h.assertTrue(w.setJob(WorkerJob.LUMBERTON) && w.cargo.getSlots()==Inventories.cargoSlots(w.job())+9
        && w.cargo.getStackInSlot(0).is(retired) && w.speed.multiplier()==1.5,"Reassignment lost old item or module");
    h.succeed();
  }
}
