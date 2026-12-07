package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_runner_access")
@PrefixGameTestTemplate(false)
public final class RunnerAccessGameTests {
  @BeforeBatch(batch="runnerAccess")
  public static void day(ServerLevel level) {
    level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,level.getServer());
    level.setDayTime(6000); level.setWeatherParameters(0,100000,false,false);
  }

  @GameTest(template="mine_test",batch="runnerAccess",timeoutTicks=3600)
  public static void legacy_warehouse_chests_from_rear_west(GameTestHelper h) { storage(h,Direction.WEST); }
  @GameTest(template="mine_test",batch="runnerAccess",timeoutTicks=3600)
  public static void legacy_warehouse_chests_from_rear_north(GameTestHelper h) { storage(h,Direction.NORTH); }
  @GameTest(template="mine_test",batch="runnerAccess",timeoutTicks=3600)
  public static void legacy_warehouse_chests_from_rear_east(GameTestHelper h) { storage(h,Direction.EAST); }
  @GameTest(template="mine_test",batch="runnerAccess",timeoutTicks=3600)
  public static void legacy_warehouse_chests_from_rear_south(GameTestHelper h) { storage(h,Direction.SOUTH); }

  private static void overlappingLumber(ServerLevel level, BuildingProject warehouse) {
    // Saved Survival layout: the lumber area's edge crosses the warehouse's north aisle.
    var lumber=new BuildingProject();lumber.purpose=WorksitePurpose.LUMBER;
    lumber.anchor=warehouse.at(level,-28,4,-6);lumber.owner=warehouse.owner;lumber.home=warehouse.home;
    lumber.totem=UUID.randomUUID();lumber.ready=lumber.approved=true;
    WorldData.get(level).buildings.put(lumber.totem,lumber);
    var paths=TownPaths.get(level);
    for(var b:List.of(lumber,warehouse)) {
      var c=new TownPaths.Corridor();c.building=b.id;c.owner=b.owner;c.home=b.home;
      var door=BuildingEntrances.settlement(b,level);
      for(int i=1;i<=4;i++)c.steps.add(new TownPaths.Step(door.door().relative(door.outward(),i),door.outward().getClockWise(),false));
      paths.corridors.put(b.id,c);
    }
    paths.index();
  }

  private static void storage(GameTestHelper h,Direction front) {
    var r=RunningGameTests.rig(h); var level=h.getLevel();
    var built=RunningGameTests.built(h,r,front); built.blueprintVersion=11;
    var p=BuildingProject.load(built.save());WorldData.get(level).buildings.put(p.totem,p);
    overlappingLumber(level,p);
    var w=r.runner(); w.setNoAi(false); w.packing=false; w.speed.set(1);
    var chests=p.chests(level).stream().map(at->Storage.canonical(level,at)).distinct().toList();
    h.assertTrue(chests.size()==14,"Expected all fourteen double chests");
    int[] next={0}; long[] started={0}; boolean[] travelling={false};
    var network=LogisticsNetwork.get(w);
    h.onEachTick(()->{
      if(next[0]==chests.size()) {w.discard();h.succeed();return;}
      var chest=chests.get(next[0]);
      if(!travelling[0]) {
        w.resetWorkPath();
        // The reported worker was behind the warehouse beside its back wall.
        w.moveTo(Vec3.atBottomCenterOf(p.at(level,5,1,9))); w.setOnGround(true);
        w.cargo.setStackInSlot(0,new ItemStack(Items.IRON_ORE));
        var parcel=new LogisticsNetwork.Parcel(); parcel.runner=w.getUUID();
        parcel.request="collect:access:"+next[0]; parcel.quantity=parcel.picked=1;
        parcel.item=new ItemStack(Items.IRON_ORE);
        parcel.source=parcel.destination=new LogisticsNetwork.Endpoint(r.anchor().identity,chest,null);
        network.parcels.put(w.getUUID(),parcel);
        travelling[0]=true;started[0]=h.getTick();
      }
      if(w.cargoEmpty()) {
        var stock=p.handler(level,chest);
        h.assertTrue(java.util.stream.IntStream.range(0,stock.getSlots()).map(i->stock.getStackInSlot(i).is(Items.IRON_ORE)?stock.getStackInSlot(i).getCount():0).sum()==1,"Delivery missing from requested chest");
        next[0]++;travelling[0]=false;
      } else if(h.getTick()-started[0]>230) {
        var path=w.getNavigation().getPath();
        h.fail("Chest "+next[0]+" "+chest+" runner="+w.position()+" status="+w.status()+" path="+path);
      }
    });
  }

  @GameTest(template="mine_test",batch="runnerAccess",timeoutTicks=900)
  public static void idle_runners_return_from_behind_legacy_warehouse(GameTestHelper h) {
    var r=RunningGameTests.rig(h); var level=h.getLevel();
    var built=RunningGameTests.built(h,r,Direction.WEST);built.blueprintVersion=11;
    var p=BuildingProject.load(built.save());WorldData.get(level).buildings.put(p.totem,p);
    overlappingLumber(level,p);
    var runners=new ArrayList<Lumberton>();runners.add(r.runner());
    for(int i=0;i<2;i++)runners.add(RunningGameTests.worker(level,r.home(),r.anchor(),p.at(level,2+i,1,10)));
    for(int i=0;i<runners.size();i++) {
      var w=runners.get(i);w.setNoAi(false);w.packing=false;w.speed.set(1);
      w.moveTo(Vec3.atBottomCenterOf(p.at(level,5,1,9+i*2)));w.setOnGround(true);
    }
    int[] settled={-1};
    h.onEachTick(()->{
      if(runners.stream().allMatch(w->w.status().equals("Waiting for deliveries"))) {
        for(var w:runners) h.assertTrue(ShelterFinder.enclosed(w,w.blockPosition())
            &&p.bounds(level).deflate(1,0,1).contains(w.position()),"Runner settled outside");
        if(settled[0]<0)settled[0]=(int)h.getTick();
        if(h.getTick()-settled[0]>=60){runners.forEach(Lumberton::discard);h.succeed();}
      } else settled[0]=-1;
      if(h.getTick()==850)h.fail("Idle runners stalled: "+runners.stream().map(w->w.status()+" "+w.position()).toList());
    });
  }
  @GameTest(template="mine_test",batch="runnerAccess",timeoutTicks=80)
  public static void guards_ignore_phantoms_except_personal_attackers(GameTestHelper h) {
    var r=RunningGameTests.rig(h); var level=h.getLevel();
    var guards=new ArrayList<Lumberton>();
    for(int i=0;i<2;i++) {
      var g=Automatons.GUARDINGTON.get().create(level);
      g.owner=r.home().owner;g.homeId=r.home().identity;g.home=r.home().getBlockPos();
      g.packing=true;g.operating(400000);g.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8+i*4,2,12))));
      g.setOnGround(true);g.tools.setStackInSlot(0,new ItemStack(Items.IRON_SWORD));
      level.addFreshEntity(g);WorkerIdentity.update(g,"Deployed");guards.add(g);
    }
    var first=guards.get(0);var other=guards.get(1);
    var phantom=net.minecraft.world.entity.EntityType.PHANTOM.create(level);
    phantom.setNoAi(true);phantom.moveTo(first.position().add(1,0,0));level.addFreshEntity(phantom);
    h.assertTrue(!Threats.guardTarget(first,phantom),"Idle phantom selected as hostile");
    phantom.setTarget(r.runner());r.runner().guarding.attacked(phantom);
    h.assertTrue(!first.guarding.responding()&&!other.guarding.responding(),"Help call recruited guards against someone else's phantom");
    phantom.setTarget(first);
    h.assertTrue(Threats.guardTarget(first,phantom)&&!Threats.guardTarget(other,phantom),"Phantom target was not limited to attacked guard");
    phantom.setTarget(null);
    first.hurt(level.damageSources().mobAttack(phantom),1);
    h.assertTrue(Threats.guardTarget(first,phantom)&&!Threats.guardTarget(other,phantom),"Damage retaliation ignored or spread to other guard");
    h.assertTrue(first.combat.guardTarget()==phantom&&!other.guarding.responding(),"Guard did not retain its personal attacker");
    phantom.discard();guards.forEach(Lumberton::discard);r.runner().discard();h.succeed();
  }

  @GameTest(template="mine_test",batch="runnerAccess",timeoutTicks=40)
  public static void overlapping_lumber_allows_warehouse_floor_but_not_shortcuts(GameTestHelper h) {
    var r=RunningGameTests.rig(h);var level=h.getLevel();
    var p=RunningGameTests.built(h,r,Direction.WEST);overlappingLumber(level,p);
    var w=r.runner();w.packing=true;w.moveTo(Vec3.atBottomCenterOf(p.at(level,5,1,9)));w.setOnGround(true);
    var inside=p.at(level,4,1,6);var shortcut=p.at(level,3,1,11);
    var transit=PathTravel.transit(w,Set.of(inside));
    h.assertTrue(transit.test(inside),"Overlapping Lumber Yard rejects a valid warehouse standing position");
    h.assertTrue(!transit.test(shortcut),"Warehouse destination allows arbitrary lumber shortcuts");
    p.owner=UUID.randomUUID();
    h.assertTrue(!PathTravel.transit(w,Set.of(inside)).test(inside),"Foreign warehouse bypasses work-area restriction");
    p.owner=w.owner;p.ready=false;
    h.assertTrue(!PathTravel.transit(w,Set.of(inside)).test(inside),"Unfinished building bypasses work-area restriction");
    w.discard();h.succeed();
  }

}
