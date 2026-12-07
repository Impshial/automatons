package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_indoor")
@PrefixGameTestTemplate(false)
public final class WarehouseEquipmentGameTests {
  @GameTest(template="mine_test",batch="equipment",timeoutTicks=1800)
  public static void runner_physically_deposits_and_withdraws_from_all_fourteen_chests(GameTestHelper h) {
    var r=RunningGameTests.rig(h);var level=h.getLevel();level.setDayTime(6000);
    var p=RunningGameTests.built(h,r);var w=r.runner();w.setNoAi(false);w.packing=true;w.speed.set(1);
    for(int i=0;i<w.cargo.getSlots();i++)w.cargo.setStackInSlot(i,ItemStack.EMPTY);
    var chests=p.chests(level).stream().map(at->Storage.canonical(level,at)).distinct().toList();
    h.assertTrue(chests.size()==14,"Expected fourteen inventories");
    var network=LogisticsNetwork.get(w);int[] index={0},phase={0};
    h.onEachTick(()->{
      var at=chests.get(index[0]);var endpoint=new LogisticsNetwork.Endpoint(r.anchor().identity,at,null);
      if(phase[0]==0) {
        var parcel=new LogisticsNetwork.Parcel();parcel.runner=w.getUUID();parcel.request="collect:fixture";
        parcel.source=parcel.destination=endpoint;parcel.item=new ItemStack(Items.COBBLESTONE);
        parcel.quantity=parcel.picked=1;parcel.phase=LogisticsNetwork.Phase.CARRYING;
        w.cargo.setStackInSlot(0,new ItemStack(Items.COBBLESTONE));network.parcels.put(w.getUUID(),parcel);phase[0]=1;
      }
      w.running.tick(r.anchor());
      if(phase[0]==1&&w.cargoEmpty()) {
        var stock=p.handler(level,at);int total=0;
        for(int i=0;i<stock.getSlots();i++)total+=stock.getStackInSlot(i).getCount();
        h.assertTrue(total==1,"Delivery missed chest "+index[0]);
        for(int i=0;i<16;i++){network.changed(level);network.refresh(level);}
        var parcel=new LogisticsNetwork.Parcel();parcel.runner=w.getUUID();parcel.request="collect:fixture";
        parcel.source=endpoint;parcel.destination=new LogisticsNetwork.Endpoint(r.anchor().identity,chests.get((index[0]+1)%14),null);
        parcel.item=new ItemStack(Items.COBBLESTONE);parcel.quantity=1;network.parcels.put(w.getUUID(),parcel);phase[0]=2;
      } else if(phase[0]==2&&w.mining.carried(Items.COBBLESTONE)==1) {
        var stock=p.handler(level,at);
        for(int i=0;i<stock.getSlots();i++)h.assertTrue(stock.getStackInSlot(i).isEmpty(),"Pickup left stock or duplicated cargo");
        network.complete(w);for(int i=0;i<w.cargo.getSlots();i++)w.cargo.setStackInSlot(i,ItemStack.EMPTY);
        index[0]++;phase[0]=0;
        if(index[0]==14){w.discard();h.succeed();}
      }
      if(h.getTick()==1700)h.fail("Chest "+index[0]+" phase "+phase[0]+": "+w.status()+" at "+w.position());
    });
  }

  @GameTest(template="empty",batch="equipment",timeoutTicks=80)
  public static void tower_arrows_cannot_be_claimed_or_withdrawn_by_legacy_runner_jobs(GameTestHelper h) {
    var r=RunnerSupplyGameTests.rig(h,WorksitePurpose.GUARD_TOWER);
    var source=new LogisticsNetwork.Endpoint(r.source().identity,r.chest(),null);
    var destination=new LogisticsNetwork.Endpoint(r.warehouse().identity,r.warehouse().chests.get(0),null);
    int slot=0;
    for(Item arrow:List.of(Items.ARROW,Items.SPECTRAL_ARROW,Items.TIPPED_ARROW))r.stock().insertItem(slot++,new ItemStack(arrow,64),false);
    r.refresh();
    for(Item arrow:List.of(Items.ARROW,Items.SPECTRAL_ARROW,Items.TIPPED_ARROW)) {
      h.assertTrue(!r.network().pickupSourceAllowed(r.level(),source,new ItemStack(arrow)),"Tower arrows became a source");
      var parcel=new LogisticsNetwork.Parcel();parcel.runner=r.runner().getUUID();parcel.request="collect:legacy";
      parcel.source=source;parcel.destination=destination;parcel.item=new ItemStack(arrow);parcel.quantity=64;
      r.network().parcels.put(parcel.runner,parcel);
      h.assertTrue(r.network().pickupAllowance(r.level(),parcel)==0,"Saved pickup bypassed tower reserve");
      RunnerSupplyGameTests.standAt(r,r.chest());r.runner().running.tick(r.warehouse());
      h.assertTrue(!r.network().parcels.containsKey(parcel.runner)&&r.runner().mining.carried(arrow)==0,"Runner took tower arrows");
    }
    for(int i=0;i<3;i++)h.assertTrue(r.stock().getStackInSlot(i).getCount()==64,"Tower ammunition changed");
    r.stock().insertItem(3,new ItemStack(Items.IRON_ORE,64),false);r.stock().insertItem(4,new ItemStack(Items.IRON_ORE,64),false);r.refresh();
    var collected=r.network().claim(r.runner());
    h.assertTrue(collected!=null&&collected.item.is(Items.IRON_ORE),"Ammunition restriction stopped unrelated collection");
    r.runner().running.tick(r.warehouse());
    for(int i=0;i<3;i++)h.assertTrue(r.stock().getStackInSlot(i).getCount()==64,"Mixed pickup removed arrows");
    r.finish(h);
  }

  @GameTest(template="empty",batch="equipment",timeoutTicks=2200)
  public static void healthy_guard_collects_bow_and_arrows_across_towers_and_replenishes_ammo(GameTestHelper h) {
    var level=h.getLevel();level.setDayTime(6000);var r=GuardTowerGameTests.rig(h,Direction.NORTH);
    for(int x=32;x<64;x++)for(int z=0;z<32;z++)h.setBlock(new BlockPos(x,0,z),Blocks.STONE);
    var p=new BuildingProject();p.anchor=r.project().anchor.east(22);p.front=Direction.NORTH;
    level.setBlock(p.anchor,Automatons.TOTEM.get().defaultBlockState(),3);
    var site=(Station)level.getBlockEntity(p.anchor);site.owner=r.home().owner;site.logisticsHome=r.home().identity;site.purpose=WorksitePurpose.GUARD_TOWER;
    p.purpose=WorksitePurpose.GUARD_TOWER;p.home=r.home().identity;p.owner=r.home().owner;p.totem=site.identity;p.ready=p.approved=true;
    var template=p.template(level);
    for(var cell:template.cells) {
      var at=template.world(p.anchor,p.front,cell.local());if(!at.equals(p.anchor))level.setBlock(at,cell.state().rotate(template.rotationFor(p.front)),2);
      if(!cell.state().isAir())p.completed.add(at.asLong());
    }
    WorldData.get(level).buildings.put(p.totem,p);site.refreshStorage();site.changed();
    var door=BuildingEntrances.settlement(r.project(),level).door();
    var w=GuardTowerGameTests.guard(h,r,GuardDoor.seam(door,level.getBlockState(door)).add(0,0,-3));
    w.setHealth(w.getMaxHealth());w.operating(WorkerEnergy.CAPACITY);w.tools.setStackInSlot(0,new ItemStack(Items.IRON_SWORD));
    var first=Storage.handler(level,r.project().chests(level).get(0),r.site());
    var second=Storage.handler(level,p.chests(level).get(0),site);
    first.insertItem(30,new ItemStack(Items.ARROW,32),false);
    second.insertItem(30,new ItemStack(Items.BOW,1),false);second.insertItem(31,new ItemStack(Items.SPECTRAL_ARROW,32),false);
    int[] stage={0};
    h.onEachTick(()->{
      int swords=0,bows=0,arrows=0;
      for(int i=0;i<w.tools.getSlots();i++){var tool=w.tools.getStackInSlot(i);if(tool.getItem() instanceof SwordItem)swords++;if(tool.getItem() instanceof BowItem)bows++;}
      for(int i=0;i<w.cargo.getSlots();i++)if(w.cargo.getStackInSlot(i).getItem() instanceof ArrowItem)arrows+=w.cargo.getStackInSlot(i).getCount();
      h.assertTrue(swords==1&&bows<=1&&arrows<=32,"Guard collected duplicate equipment or excess arrows");
      if(bows==1&&arrows==32&&!w.towerVisit.active) {
        if(stage[0]++==0) {
          h.assertTrue(first.getStackInSlot(30).isEmpty()&&second.getStackInSlot(30).isEmpty(),"Guard did not use both towers");
          for(int i=0;i<w.cargo.getSlots();i++)if(w.cargo.getStackInSlot(i).getItem() instanceof ArrowItem)w.cargo.setStackInSlot(i,ItemStack.EMPTY);
          w.towerVisit.load(w.towerVisit.save());
        } else {h.assertTrue(second.getStackInSlot(31).isEmpty(),"Guard did not replenish arrows");w.discard();h.succeed();}
      }
      if(h.getTick()==2100)h.fail("Guard equipment trip stalled stage="+stage[0]+" "+w.status()+" "+w.position());
    });
  }

  @GameTest(template="empty",batch="equipment",timeoutTicks=1600)
  public static void guard_replaces_both_broken_weapons_after_reload(GameTestHelper h) {
    GuardTowerUpdateGameTests.broken_sword_and_bow_are_replaced_from_tower_after_reload(h);
  }
}
