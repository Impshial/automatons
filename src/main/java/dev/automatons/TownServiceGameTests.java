package dev.automatons;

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
    boolean[] firstConnection = {true};
    h.onEachTick(()->{
      String status=PathNetworkPlanning.tick(r.w);
      // This checks autonomous planning and journal transitions, not a construction playthrough.
      for(var route:data.routes.values()) {if(!route.home.equals(r.home.identity))continue;route.complete=true;for(var s:route.steps)for(var floor:s.floors())h.getLevel().setBlock(floor,Blocks.DIRT_PATH.defaultBlockState(),2);}
      data.index();
      var own=data.routes.values().stream().filter(q->q.home.equals(r.home.identity)).toList();
      if(firstConnection[0] && !own.isEmpty()) {
        long entrances = data.corridors.values().stream().filter(c->c.home.equals(r.home.identity)).count();
        h.assertTrue(entrances == 2, "Surveyed the third entrance before issuing the first path");
        firstConnection[0] = false;
      }
      if(h.getTick()==999)h.fail("Planning stalled: "+status+" corridors="+data.corridors.size()+" routes="+own.size());
      if(own.size()==2) {
        h.assertTrue(data.corridors.values().stream().filter(c->c.home.equals(r.home.identity)).count()==3,"Missing unique entrance corridors: "+status);
        var routes=new ArrayList<>(own);var first=new HashSet<BlockPos>();for(var s:routes.get(0).steps)first.add(s.feet);
        h.assertTrue(routes.get(1).steps.stream().anyMatch(s->first.contains(s.feet)),"Second branch failed to join established network");h.succeed();
      }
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
    var at=w.blockPosition().east();h.getLevel().setBlock(at,Automatons.INFUSER.get().defaultBlockState(),3);var infuser=(Infuser)h.getLevel().getBlockEntity(at);
    h.assertTrue(w.luminaService.available(),"Ready Wizard unavailable");r.site.project().paused=true;h.assertTrue(!w.luminaService.available(),"Paused Wizard offered healing");r.site.project().paused=false;r.site.recalled=true;h.assertTrue(!w.luminaService.available(),"Recalled Wizard offered healing");r.site.recalled=false;
    h.assertTrue(infuser.place(0,new ItemStack(Automatons.LUMITE_SHARD.get()),w.getUUID()),"Raw shard rejected");h.assertTrue(!infuser.place(0,new ItemStack(Automatons.LUMITE_SHARD.get()),w.getUUID()),"Duplicate placement accepted");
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
    l.setBlock(infuserPos,Automatons.INFUSER.get().defaultBlockState(),3);var infuser=(Infuser)l.getBlockEntity(infuserPos);
    var tankPos=project.template(l).cells.stream().filter(c->c.state().is(Luminall.TANK.get())).map(c->project.template(l).world(project.anchor,project.front,c.local())).findFirst().orElseThrow();
    l.setBlock(tankPos,Luminall.TANK.get().defaultBlockState(),3);var tank=(Reservoir)l.getBlockEntity(tankPos);tank.tank.setFluid(new FluidStack(Luminall.SOURCE.get(),4000));
    for(var p:layout.plantingCells())l.setBlock(p.below(),Blocks.DIRT.defaultBlockState(),2);
    w.serviceReserve(200000);w.cargo.setStackInSlot(0,new ItemStack(Items.GLASS_BOTTLE,8));w.cargo.setStackInSlot(1,new ItemStack(Automatons.LUMITE_SHARD.get(),2));w.cargo.setStackInSlot(2,new ItemStack(Items.DANDELION,16));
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
      int storedRaw=0,storedFull=0;for(var chest:r.site.chests){var stock=Storage.handler(l,chest,r.site);if(stock!=null)for(int i=0;i<stock.getSlots();i++){var item=stock.getStackInSlot(i);if(item.is(Automatons.INFUSED_LUMITE.get()))storedFull+=item.getCount();if(item.is(Automatons.LUMITE_SHARD.get()))storedRaw+=item.getCount();}}
      observed[2]|=w.mining.carried(Automatons.INFUSED_LUMITE.get())+storedFull>0;
      if(h.getTick()==1399)h.fail("Service stalled: "+w.status()+" pos="+w.blockPosition()+" nav="+w.getNavigation().getTargetPos()+" "+w.luminaService.save()+" observed="+Arrays.toString(observed)+" reserve="+w.serviceReserve()+" shards="+Arrays.toString(infuser.shards));
      if(h.getTick()%200==0)System.out.println("WIZARD_CYCLE "+h.getTick()+" "+w.status()+" "+w.luminaService.save()+" plants="+w.mining.carried(Items.DANDELION));
      if(h.getTick()==500){var saved=w.luminaService.save();w.luminaService.load(saved);}
      if(observed[0]&&observed[1]&&observed[2]) {
        h.assertTrue(w.operating()>190000,"Service work consumed operating reserve");
        h.assertTrue(storedRaw+storedFull+w.mining.carried(Automatons.LUMITE_SHARD.get())+w.mining.carried(Automatons.INFUSED_LUMITE.get())+Arrays.stream(infuser.shards).filter(s->!s.isEmpty()).count()==2,"Combined service cycle lost or duplicated shards");h.succeed();
      }
    });
  }
}
