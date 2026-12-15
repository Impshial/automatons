package dev.automatons;

import dev.luminancy.Infuser;
import dev.luminancy.Luminall;
import dev.luminancy.Luminancy;
import dev.luminancy.LumiteShardItem;
import dev.luminancy.LuminallTankBlockEntity;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.gametest.*;
import net.minecraftforge.fluids.*;

@GameTestHolder("automatons_landscape")
@PrefixGameTestTemplate(false)
public final class TownServiceGameTests {
  private record Rig(Station home,Station site,Lumberton w) {}
  private static Rig rig(GameTestHelper h,WorksitePurpose purpose,int job) {
    TownExpansionGameTests.ground(h);h.setBlock(new BlockPos(1,1,1),Automatons.PEDESTAL.get());h.setBlock(new BlockPos(6,1,6),Automatons.TOTEM.get());
    var home=(Station)h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(1,1,1)));home.owner=UUID.randomUUID();home.registerHome();
    var site=(Station)h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(6,1,6)));site.owner=home.owner;site.logisticsHome=home.identity;WorksiteGameTests.readyFixture(site,purpose);
    var w=Automatons.LUMBERTON.get().create(h.getLevel());w.setJob(job);w.owner=home.owner;w.homeId=home.identity;w.home=home.getBlockPos();w.homeDimension=h.getLevel().dimension().location().toString();w.setNoAi(true);w.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(16,1,16))));h.getLevel().addFreshEntity(w);w.assign(site);w.authorized=true;
    return new Rig(home,site,w);
  }
  private static Station site(GameTestHelper h,Rig r,BlockPos at) {
    h.setBlock(at,Automatons.TOTEM.get());var s=(Station)h.getLevel().getBlockEntity(h.absolutePos(at));s.owner=r.home.owner;s.logisticsHome=r.home.identity;WorksiteGameTests.readyFixture(s,WorksitePurpose.LANDSCAPE);s.project().created=h.getLevel().getGameTime();return s;
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void legacy_routes_recover_missing_entrance_and_root_from_saved_rows(GameTestHelper h) {
    var r=rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);
    var l=h.getLevel();var data=TownPaths.get(l);
    var oldRoot=r.site.project();
    var site=site(h,r,new BlockPos(23,1,6)).project();
    var rootDoor=BuildingEntrances.settlement(oldRoot,l);
    var door=BuildingEntrances.settlement(site,l);
    var first=door.outside();
    var other=rootDoor.outside();
    var gate=other.relative(rootDoor.outward(),2);
    var rootCorridor=new TownPaths.Corridor();
    rootCorridor.owner=r.w.owner;rootCorridor.home=r.w.homeId;rootCorridor.building=oldRoot.id;
    for(int i=0;i<=2;i++)rootCorridor.steps.add(new TownPaths.Step(other.relative(rootDoor.outward(),i),rootDoor.outward().getClockWise(),false));
    data.corridors.put(oldRoot.id,rootCorridor);
    var branch=new TownPaths.Route();branch.owner=r.w.owner;branch.home=r.w.homeId;branch.building=site.id;
    for(var p:List.of(first,first.relative(door.outward()),first.relative(door.outward()),gate))
      branch.steps.add(new TownPaths.Step(p,door.outward().getClockWise(),false));
    branch.cursor=branch.steps.size();branch.blockedAt=first;branch.issue="Planning another path";
    data.routes.put(branch.id,branch);data.index();
    PathNetworkPlanning.tick(r.w);
    h.assertTrue(oldRoot.id.equals(data.roots.get(r.w.homeId)) && data.corridors.get(site.id).steps.get(0).feet.equals(first),
        "Failed to recover both endpoints of the saved road");
    h.assertTrue(data.routes.get(branch.id)==branch && branch.cursor==4 && branch.blockedAt==null
        && branch.steps.get(branch.steps.size()-1).feet.equals(other),
        "Lost the old route or its progress while restoring the root entrance");
    var saved=TownPaths.load(data.save(new net.minecraft.nbt.CompoundTag()));
    h.assertTrue(saved.roots.get(r.w.homeId).equals(oldRoot.id) && saved.routes.get(branch.id).cursor==4,
        "Recovered road did not survive reload");
    h.succeed();
  }

  @GameTest(template="empty",timeoutTicks=40)
  public static void fishing_side_door_and_surface_validation_all_rotations(GameTestHelper h) {
    var l=h.getLevel();int i=0;
    for(Direction front:Direction.Plane.HORIZONTAL) {
      var p=new BuildingProject();p.purpose=WorksitePurpose.FISH;p.anchor=h.absolutePos(new BlockPos(16,10+i++*6,16));p.front=front;
      var t=p.template(l);var layout=new SiteLayout(p,l);
      for(int x=2;x<=8;x++)for(int z=7;z<=16;z++) {
        var water=layout.logical(new BlockPos(x,-2,z));l.setBlock(water,Blocks.WATER.defaultBlockState(),2);l.setBlock(water.below(),Blocks.STONE.defaultBlockState(),2);
      }
      h.assertTrue(layout.waterValid(),"Shallow valid dock rejected at "+front+": "+layout.waterIssue());
      for(int x=2;x<=8;x++)for(int z=7;z<=16;z++)for(int y=3;y<=5;y++)l.setBlock(layout.logical(new BlockPos(x,-y,z)),Blocks.WATER.defaultBlockState(),2);
      h.assertTrue(layout.waterValid(),"Deep valid dock rejected at "+front);
      var deck=layout.logical(new BlockPos(5,-1,9));l.setBlock(deck,Blocks.WATER.defaultBlockState(),2);
      h.assertTrue(layout.waterIssue().equals("Dock floor must be above the water surface"),"Submerged deck accepted at "+front);l.setBlock(deck,Blocks.AIR.defaultBlockState(),2);
      var entrances=BuildingEntrances.of(p,l);h.assertTrue(entrances.size()==2,"Missing fishing door");
      var land=BuildingEntrances.settlement(p,l);h.assertTrue(land.door().equals(layout.feature("settlement_door"))&&land.outward()==t.rotationFor(front).rotate(Direction.EAST),"Side entrance incorrectly rotated");
      h.assertTrue(p.contains(l,land.outside()),"Side-door approach omitted from reserved boundary");
    }
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=1000)
  public static void three_buildings_form_two_connections_with_shared_network(GameTestHelper h) {
    var r=rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);site(h,r,new BlockPos(23,1,6));site(h,r,new BlockPos(23,1,23));
    var data=TownPaths.get(h.getLevel());
    var original=new LinkedHashMap<UUID,List<net.minecraft.nbt.CompoundTag>>();
    var helper=TownExpansionGameTests.hireLandscaper(r.site,r.w);
    helper.landscaping.tick(r.site);
    var savedBeforeSurvey=TownPaths.load(data.save(new CompoundTag()));
    h.assertTrue(r.w.getUUID().equals(savedBeforeSurvey.surveyors.get(r.w.homeId))
        && !data.roots.containsKey(r.w.homeId),"Second hire started the initial survey");
    boolean[] drafted={false};UUID[] addition={null};
    h.onEachTick(()->{
      r.w.landscaping.tick(r.site);
      helper.landscaping.tick(r.site);
      var roads=data.routes.values().stream().filter(q->q.home.equals(r.home.identity)).toList();
      if(h.getTick()==999)h.fail("Network plan stalled: "+r.w.status());
      if(addition[0]==null) {
        if(roads.stream().anyMatch(route->route.draft)){
          drafted[0]=true;
          h.assertTrue(roads.stream().allMatch(route->route.draft && route.worker==null && route.cursor==0),
              "A worker took a partial network plan");
          var saved=TownPaths.load(data.save(new net.minecraft.nbt.CompoundTag()));
          h.assertTrue(saved.roots.get(r.home.identity).equals(data.roots.get(r.home.identity))
              && roads.stream().allMatch(route->saved.routes.get(route.id).draft),"Reload published an unfinished plan");
          return;
        }
        if(roads.size()!=2)return;
        h.assertTrue(data.surveyedHomes.contains(r.w.homeId) && roads.stream().map(road->road.worker).distinct().count()==2,
            "Crew did not take separate branches of the published plan");
        h.assertTrue(drafted[0] && roads.stream().allMatch(route->route.treesSurveyed),"Missing initial survey");
        h.assertTrue(data.corridors.values().stream().filter(c->c.home.equals(r.home.identity)).count()==3,
            "Network plan omitted an entrance");
        var first=new HashSet<BlockPos>();roads.get(0).steps.forEach(step->first.add(step.feet));
        h.assertTrue(first.contains(roads.get(1).steps.get(roads.get(1).steps.size()-1).feet),
            "Second branch did not meet the first");
        for(var road:roads) {
          original.put(road.id,road.steps.stream().map(TownPaths.Step::save).toList());
          for(var step:road.steps)for(var floor:step.floors())h.getLevel().setBlock(floor,Blocks.DIRT_PATH.defaultBlockState(),2);
          road.complete=true;road.cursor=road.steps.size();road.worker=null;
        }
        data.index();addition[0]=site(h,r,new BlockPos(6,1,23)).project().id;
        return;
      }
      for(var road:roads)if(original.containsKey(road.id))
        h.assertTrue(road.complete && original.get(road.id).equals(road.steps.stream().map(TownPaths.Step::save).toList()),
            "Added building reopened an existing road");
      if(roads.size()!=3 || roads.stream().anyMatch(road->road.draft))return;
      var branch=roads.stream().filter(road->road.building.equals(addition[0])).findFirst().orElseThrow();
      var join=branch.steps.get(branch.steps.size()-1).feet;
      h.assertTrue(roads.stream().filter(road->original.containsKey(road.id)).flatMap(road->road.steps.stream())
          .anyMatch(step->step.feet.equals(join)), "Addition missed the existing paths");
      h.succeed();
    });
  }
  @GameTest(template="empty",timeoutTicks=600)
  public static void landscaper_replaces_surface_only_after_material_arrives(GameTestHelper h) {
    var r=rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);var w=r.w;var l=h.getLevel();var at=w.blockPosition().east();l.setBlock(at.below(),Blocks.STONE.defaultBlockState(),2);
    var data=TownPaths.get(l);var route=new TownPaths.Route();route.owner=w.owner;route.home=w.homeId;route.building=r.site.project().id;route.steps.add(new TownPaths.Step(at,Direction.SOUTH,false));data.routes.put(route.id,route);data.index();
    w.tools.setStackInSlot(0,new ItemStack(Items.DIAMOND_PICKAXE));w.tools.setStackInSlot(1,new ItemStack(Items.IRON_SHOVEL));
    h.onEachTick(()->{
      w.landscaping.tick(r.site);
      if(h.getTick()==20){h.assertTrue(l.getBlockState(at.below()).is(Blocks.STONE),"Removed surface before receiving replacement dirt");w.cargo.setStackInSlot(0,new ItemStack(Items.DIRT));}
      if(route.complete){
        h.assertTrue(l.getBlockState(at.below()).is(Blocks.DIRT_PATH)&&w.mining.carried(Items.DIRT)==0&&w.mining.carried(Items.COBBLESTONE)==1,"Surface accounting: block="+l.getBlockState(at.below())+" dirt="+w.mining.carried(Items.DIRT)+" cobble="+w.mining.carried(Items.COBBLESTONE));
        h.assertTrue(w.tools.getStackInSlot(0).getDamageValue()==1&&w.tools.getStackInSlot(1).getDamageValue()==2,"Wrong tools or durability accounting");h.succeed();
      }
    });
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void wizard_availability_and_shared_infuser_preserve_operating_charge(GameTestHelper h) {
    var r=rig(h,WorksitePurpose.LUMINA,WorkerJob.LUMINARITON);var w=r.w;w.serviceReserve(200000);w.operating(150000);
    var at=w.blockPosition().east();h.getLevel().setBlock(at,Luminancy.INFUSER.get().defaultBlockState(),3);var infuser=(Infuser)h.getLevel().getBlockEntity(at);
    h.assertTrue(w.luminaService.available(),"Ready Wizard unavailable");r.site.project().paused=true;h.assertTrue(!w.luminaService.available(),"Paused Wizard offered healing");r.site.project().paused=false;r.site.recalled=true;h.assertTrue(!w.luminaService.available(),"Recalled Wizard offered healing");r.site.recalled=false;
    h.assertTrue(infuser.place(0,new ItemStack(Luminancy.LUMITE_SHARD.get()),w.getUUID()),"Raw shard rejected");h.assertTrue(!infuser.place(0,new ItemStack(Luminancy.LUMITE_SHARD.get()),w.getUUID()),"Duplicate placement accepted");
    h.assertTrue(infuser.infuseFrom(w,0),"Wizard could not infuse");int paid=LumiteShardItem.paid(infuser.shards[0]);int reserve=w.serviceReserve();
    h.assertTrue(!infuser.infuseFrom(w,0)&&w.serviceReserve()==reserve&&LumiteShardItem.paid(infuser.shards[0])==paid,"Same-tick infusion charged twice");
    h.assertTrue(reserve==199000&&w.operating()==150000,"Infusion mixed service and operating energy");
    w.setHealth(w.getMaxHealth()-1);h.assertTrue(w.luminaService.healNearby()&&w.getHealth()==w.getMaxHealth()&&w.serviceReserve()==197000,"Wizard self healing/accounting failed");
    var n=new CompoundTag();w.addAdditionalSaveData(n);var old=Automatons.LUMBERTON.get().create(h.getLevel());old.readAdditionalSaveData(n);h.assertTrue(old.job()==12&&old.serviceReserve()==197000&&old.homeId.equals(w.homeId),"Legacy Wizard identity or reserve changed on reload");h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=1400)
  public static void wizard_combined_bottling_gardening_infusion_and_refill_cycle(GameTestHelper h) {
    var r=rig(h,WorksitePurpose.LUMINA,WorkerJob.LUMINARITON);var w=r.w;var l=h.getLevel();var project=r.site.project();var layout=new SiteLayout(project,l);var infuserPos=layout.feature("infuser");
    // Install the completed schematic directly; this is a service test, not a build playthrough.
    for(var cell:project.template(l).cells){BlockPos at=project.template(l).world(project.anchor,project.front,cell.local());if(at.equals(project.anchor))continue;l.setBlock(at,cell.state().rotate(project.template(l).rotationFor(project.front)),2);project.completed.add(at.asLong());}
    r.site.chests.addAll(project.chests(l));w.setNoGravity(true);w.fallDistance=0;
    // The fixture moves between committed destinations; the real service controller handles stocks and priorities.
    for(var pos:List.of(infuserPos,layout.feature("healing_position")))l.setBlock(pos.below(),Blocks.STONE.defaultBlockState(),2);
    l.setBlock(infuserPos,Luminancy.INFUSER.get().defaultBlockState(),3);var infuser=(Infuser)l.getBlockEntity(infuserPos);
    var tankPos=project.template(l).cells.stream().filter(c->c.state().is(Luminall.TANK.get())).map(c->project.template(l).world(project.anchor,project.front,c.local())).findFirst().orElseThrow();
    l.setBlock(tankPos,Luminall.TANK.get().defaultBlockState(),3);var tank=(LuminallTankBlockEntity)l.getBlockEntity(tankPos);tank.tank.setFluid(new FluidStack(Luminall.SOURCE.get(),4000));
    for(var p:layout.plantingCells())l.setBlock(p.below(),Blocks.DIRT.defaultBlockState(),2);
    w.serviceReserve(200000);w.cargo.setStackInSlot(0,new ItemStack(Items.GLASS_BOTTLE,8));w.cargo.setStackInSlot(1,new ItemStack(Luminancy.LUMITE_SHARD.get(),2));w.cargo.setStackInSlot(2,new ItemStack(Items.DANDELION,16));
    boolean[] observed={false,false,false};int[] firstCharge={-1};
    h.onEachTick(()->{
      // Follow the committed travel target in a controlled fixture, without waiting for tower construction.
      int task=w.luminaService.save().getInt("TaskCursor");
      BlockPos service=switch(task){case 0->infuserPos;case 1->tankPos;case 2->layout.plantingCells().get(Math.floorMod(w.luminaService.save().getInt("PlantCursor"),layout.plantingCells().size()));default->tankPos;};
      w.worksiteAccess.release();w.getNavigation().stop();w.setNoGravity(true);w.fallDistance=0;
      boolean stood=false;
      for(int dy=0;dy>=-1&&!stood;dy--)for(Direction side:Direction.Plane.HORIZONTAL)for(int distance=1;distance<=3&&!stood;distance++) {
        var point=WorkerMovement.standingPoint(w,service.relative(side,distance).above(dy));
        if(point!=null){w.setPos(point);if(w.inReach(service))stood=true;}
      }
      h.assertTrue(stood,"No valid service stance at "+service+" task="+task);
      w.luminaService.tick(r.site);
      observed[0]|=tank.tank.getFluidAmount()<4000;
      observed[1]|=layout.plantingCells().stream().anyMatch(p->l.getBlockState(p).is(Blocks.DANDELION));
      int storedRaw=0,storedFull=0;for(var chest:r.site.chests){var stock=Storage.handler(l,chest,r.site);if(stock!=null)for(int i=0;i<stock.getSlots();i++){var item=stock.getStackInSlot(i);if(item.is(Luminancy.INFUSED_LUMITE.get()))storedFull+=item.getCount();if(item.is(Luminancy.LUMITE_SHARD.get()))storedRaw+=item.getCount();}}
      observed[2]|=w.mining.carried(Luminancy.INFUSED_LUMITE.get())+storedFull>0;
      if(h.getTick()==1399)h.fail("Service stalled: "+w.status()+" pos="+w.blockPosition()+" nav="+w.getNavigation().getTargetPos()+" "+w.luminaService.save()+" observed="+Arrays.toString(observed)+" reserve="+w.serviceReserve()+" shards="+Arrays.toString(infuser.shards));
      if(h.getTick()%200==0)System.out.println("WIZARD_CYCLE "+h.getTick()+" "+w.status()+" "+w.luminaService.save()+" plants="+w.mining.carried(Items.DANDELION));
      if(h.getTick()==500){var saved=w.luminaService.save();w.luminaService.load(saved);}
      if(observed[0]&&observed[1]&&observed[2]) {
        h.assertTrue(w.operating()>190000,"Service work consumed operating reserve");
        h.assertTrue(storedRaw+storedFull+w.mining.carried(Luminancy.LUMITE_SHARD.get())+w.mining.carried(Luminancy.INFUSED_LUMITE.get())+Arrays.stream(infuser.shards).filter(s->!s.isEmpty()).count()==2,"Combined service cycle lost or duplicated shards");h.succeed();
      }
    });
  }
}
