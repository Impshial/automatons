package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_bridges")
@PrefixGameTestTemplate(false)
public final class BridgeGameTests {
  private static int serial;
  record Rig(ServerLevel level,BlockPos origin,ServerPlayer player,Station home,BridgePlan plan) {}
  private static Rig rig(GameTestHelper h,int width,int drop,boolean wood) {
    return rig(h,width,drop,wood,0);
  }
  private static Rig rig(GameTestHelper h,int width,int drop,boolean wood,int diagonal) {
    return rig(h,width,drop,wood,diagonal,19);
  }
  private static Rig rig(GameTestHelper h,int width,int drop,boolean wood,int diagonal,int span) {
    var level=h.getLevel();var origin=new BlockPos(14000+160*++serial,200,14000);
    var plan=BridgePlan.create(origin,origin.north(span).east(diagonal).below(drop),width,wood);
    for(int x=-3;x<=2;x++)for(int z=-3;z<=2;z++)level.setChunkForced((origin.getX()>>4)+x,(origin.getZ()>>4)+z,true);
    for(int x=-42;x<=35;x++)for(int z=-span-5;z<=10;z++) {
      var p=origin.offset(x,-1,z);
      for(int y=-6;y<=6;y++)level.setBlock(p.above(y),Blocks.AIR.defaultBlockState(),18);
      if(z>=0)level.setBlock(p,Blocks.STONE.defaultBlockState(),18);
      else if(z<=-span)level.setBlock(p.below(drop),Blocks.STONE.defaultBlockState(),18);
      else level.setBlock(p.below(Math.max(0,drop+1)),Blocks.WATER.defaultBlockState(),18);
    }
    var player=FakePlayerFactory.get(level,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"BridgeTest"));
    player.setGameMode(GameType.SURVIVAL);player.getAbilities().mayBuild=true;player.getInventory().clearContent();
    player.setPos(Vec3.atBottomCenterOf(origin.south(3)));
    player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Automatons.TOTEM.get(),2));
    var homePos=origin.west(30).south(5);level.setBlock(homePos,Automatons.PEDESTAL.get().defaultBlockState(),3);
    var home=(Station)level.getBlockEntity(homePos);home.owner=player.getUUID();home.registerHome();
    return new Rig(level,origin,player,home,plan);
  }
  @GameTest(template="empty",timeoutTicks=60)
  public static void geometry_bill_stair_counts_and_saved_plan(GameTestHelper h) {
    for(int width=3;width<=5;width++)for(int drop:List.of(0,3))for(Direction d:Direction.Plane.HORIZONTAL) {
      var origin=new BlockPos(-41,90,-38);var a=BridgePlan.create(origin,origin.relative(d,19).below(drop),width,true);
      h.assertTrue(a.geometryIssue().isEmpty(),"Valid geometry rejected");
      h.assertTrue(a.feet(0).getY()==90&&a.feet(3).getY()==92&&a.feet(a.length).getY()==90-drop,"Deck or landing height incorrect");
      long count=a.blocks.values().stream().filter(s->s.is(Blocks.OAK_STAIRS)).count();
      h.assertTrue(count==(4+drop)*width,"Stair count incorrect "+count);
      var b=BridgePlan.create(origin,origin.relative(d,20).below(drop),width,true);
      h.assertTrue(b.template().materials.get(Items.OAK_PLANKS)-a.template().materials.get(Items.OAK_PLANKS)==width+2,"One extra row has wrong deck bill");
      h.assertTrue(b.template().materials.get(Items.OAK_FENCE)-a.template().materials.get(Items.OAK_FENCE)==2,"One extra row has wrong rail bill");
      for (var plan : List.of(a, b, BridgePlan.create(origin, origin.relative(d, 20).relative(d.getClockWise(), 6).above(drop), width, false))) {
        int torchCount = 0;
        for (int row = 0; row <= plan.length; row++) {
          if (row % 6 != 0 && row != plan.length) continue;
          for (int col : List.of(-1, width)) {
            var post = plan.feet(row).relative(plan.side, col - width / 2);
            while (plan.blocks.getOrDefault(post.above(), Blocks.AIR.defaultBlockState()).is(Blocks.OAK_FENCE)) post = post.above();
            h.assertTrue(plan.blocks.get(post).is(Blocks.OAK_FENCE) && Blocks.TORCH.defaultBlockState().equals(plan.blocks.get(post.above())),
                "Missing torch on rail at " + post);
            torchCount++;
          }
        }
        h.assertTrue(plan.template().materials.getOrDefault(Items.TORCH, 0) == torchCount, "Incorrect bridge torch bill");
      }
      h.assertTrue(BridgePlan.load(a.save()).blocks.equals(a.blocks),"Saved bridge plan changed");
      for(var cell:a.template().cells)h.assertTrue(a.blocks.get(a.template().world(origin,d,cell.local())).equals(cell.state()),"Ghost coordinate differs from approved block plan");
    }
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=80)
  public static void banks_clearance_obstruction_and_existing_credit(GameTestHelper h) {
    var r=rig(h,3,0,true);var plan=r.plan();
    h.assertTrue(plan.validate(r.level(),r.player().getUUID()).isEmpty(),"Valid bridge rejected: "+plan.validate(r.level(),r.player().getUUID()));
    var p=new BuildingProject();p.owner=r.player().getUUID();p.home=r.home().identity;p.totem=UUID.randomUUID();p.purpose=WorksitePurpose.BRIDGE;p.anchor=r.origin();p.bridge(plan);
    var at=plan.feet(7).below();int original=p.remaining(r.level()).get(Items.OAK_PLANKS);
    r.level().setBlock(at,Blocks.OAK_PLANKS.defaultBlockState(),3);
    h.assertTrue(p.remaining(r.level()).get(Items.OAK_PLANKS)==original-1,"Existing correct block was charged again");
    r.level().setBlock(at.above(),Blocks.CHEST.defaultBlockState(),3);
    h.assertTrue(plan.validate(r.level(),p.owner).contains("headroom"),"Headroom container accepted");
    r.level().setBlock(at.above(),Blocks.AIR.defaultBlockState(),3);r.level().setBlock(at.below(),Blocks.WATER.defaultBlockState(),3);
    h.assertTrue(plan.validate(r.level(),p.owner).isEmpty(),"Water below the deck rejected");
    h.assertTrue(BridgePlan.create(r.origin(),r.origin().north(19).above(),3,true).geometryIssue().isEmpty(),"Higher landing rejected");
    h.assertTrue(BridgePlan.create(r.origin(),r.origin().north(5),3,true).geometryIssue().contains("short"),"Overlapping stairs accepted");
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=80)
  public static void bridge_preview_keeps_first_bank_and_requires_two_released_clicks(GameTestHelper h) {
    var r=rig(h,4,3,false,7);var player=r.player();long seq=0;
    h.assertTrue(TotemPlacement.begin(player,player.getMainHandItem(),r.origin(),Direction.NORTH),"Placement did not begin");
    var s=TotemPlacement.session(player);
    TotemPlacement.handle(player,new TotemPlacement.Action(s.token,++seq,s.revision,TotemPlacement.SELECT,WorksitePurpose.BRIDGE.ordinal(),r.origin(),Direction.NORTH,false,4,false));
    TotemPlacement.handle(player,new TotemPlacement.Action(s.token,++seq,s.revision,TotemPlacement.MOVE,0,r.plan().end,Direction.NORTH,false));
    h.assertTrue(s.anchor.equals(r.origin()),"First bank moved during aiming");
    h.assertTrue(s.plan(player).bridge.end.equals(r.origin().north(19).east(7).below(3)),"Endpoint snapped to a cardinal axis");
    h.assertTrue(s.reason.isEmpty(),"Bridge preview rejected: "+s.reason);
    TotemPlacement.handle(player,new TotemPlacement.Action(s.token,++seq,s.revision,TotemPlacement.RELEASE,0,r.origin(),Direction.NORTH,false));
    TotemPlacement.handle(player,new TotemPlacement.Action(s.token,++seq,s.revision,TotemPlacement.PRESS,0,r.origin(),Direction.NORTH,false));
    var frozen=s.plan(player).bridge.save();
    TotemPlacement.handle(player,new TotemPlacement.Action(s.token,++seq,s.revision,TotemPlacement.PRESS,0,r.origin(),Direction.NORTH,false));
    TotemPlacement.handle(player,new TotemPlacement.Action(s.token,++seq,s.revision,TotemPlacement.MOVE,0,r.origin().north(30),Direction.NORTH,false));
    h.assertTrue(s.frozen&&s.plan(player).bridge.save().equals(frozen)&&r.level().getBlockState(r.origin()).isAir(),"Held click confirmed or frozen preview moved");
    TotemPlacement.handle(player,new TotemPlacement.Action(s.token,++seq,s.revision,TotemPlacement.RELEASE,0,r.origin(),Direction.NORTH,false));
    TotemPlacement.handle(player,new TotemPlacement.Action(s.token,++seq,s.revision,TotemPlacement.PRESS,0,r.origin(),Direction.NORTH,false));
    h.assertTrue(TotemPlacement.session(player)==null,"Confirm failed: "+s.reason);
    var approved=((Station)r.level().getBlockEntity(r.origin())).project();
    h.assertTrue(approved.bridge.save().equals(frozen)&&player.getMainHandItem().getCount()==1,"Confirmed plan or Totem payment differs");
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=6500)
  public static void builder_walks_along_bridge_and_pays_exact_plan(GameTestHelper h) {
    buildBridge(h,3,0,true);
  }
  @GameTest(template="empty",timeoutTicks=6500)
  public static void builder_constructs_wide_bridge_to_lower_bank(GameTestHelper h) {
    buildBridge(h,5,3,false);
  }
  @GameTest(template="empty",timeoutTicks=6500)
  public static void builder_constructs_diagonal_bridge_from_shore_edge(GameTestHelper h) {
    buildBridge(h,3,0,true,19);
  }
  @GameTest(template="empty",timeoutTicks=6500)
  public static void builder_constructs_oblique_bridge_to_higher_land(GameTestHelper h) {
    buildBridge(h,4,-2,false,7);
  }
  @GameTest(template="empty",timeoutTicks=6500)
  public static void partial_bridge_restocks_stairs_before_advancing_and_returns_for_supplies(GameTestHelper h) {
    buildBridge(h,4,0,true,7,true);
  }
  @GameTest(template="empty",timeoutTicks=80)
  public static void arbitrary_endpoints_keep_connected_deck_rails_and_saved_geometry(GameTestHelper h) {
    var origin=new BlockPos(-63,90,-51);
    for(int dx:new int[]{-19,-7,0,7,19})for(int dz:new int[]{-19,-7,0,7,19}) {
      if(Math.max(Math.abs(dx),Math.abs(dz))!=19)continue;
      for(int width=3;width<=5;width++)for(int dy:new int[]{-3,0,3}) {
        var end=origin.offset(dx,dy,dz);var p=BridgePlan.create(origin,end,width,true);
        h.assertTrue(p.end.equals(end)&&p.feet(p.length).equals(end),"Endpoint was projected: "+end);
        var saved=BridgePlan.load(p.save());
        h.assertTrue(saved.end.equals(end)&&saved.blocks.equals(p.blocks),"Reload changed oblique geometry");
        for(int row=0;row<=p.length;row++) {
          for(int col=0;col<width;col++)for(int y=0;y<3;y++)
            h.assertTrue(!p.blocks.containsKey(p.feet(row).relative(p.side,col-width/2).above(y)),"Rail enters walking lane");
          if(row>0) {
            var shift=p.feet(row).subtract(p.feet(row-1));
            h.assertTrue(Math.abs(shift.getX())<=1&&Math.abs(shift.getZ())<=1&&Math.abs(shift.getY())<=1,"Disconnected deck rows");
          }
        }
        for(int edge:List.of(-1,width)) {
          var open=new ArrayDeque<BlockPos>();var seen=new HashSet<BlockPos>();
          open.add(p.feet(0).relative(p.side,edge-width/2));
          while(!open.isEmpty()) {
            var at=open.remove();if(!seen.add(at))continue;
            for(Direction d:Direction.values()) {
              var next=at.relative(d);var state=p.blocks.get(next);
              if(state!=null&&state.is(Blocks.OAK_FENCE)&&!seen.contains(next))open.add(next);
            }
          }
          h.assertTrue(seen.contains(p.feet(p.length).relative(p.side,edge-width/2)),"Railing has a diagonal gap: "+dx+","+dz+","+dy);
        }
        for(var cell:p.template().cells)h.assertTrue(p.blocks.get(p.template().world(origin,p.direction,cell.local())).equals(cell.state()),"Ghost differs from construction geometry");
      }
    }
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=80)
  public static void dry_ravine_and_shallow_ditch_need_no_water_or_underdeck_gap(GameTestHelper h) {
    var r=rig(h,5,0,true,11);var p=r.plan();
    for(int row=0;row<=p.length;row++)for(int col=-2;col<=p.width+1;col++) {
      var at=p.feet(row).relative(p.side,col-p.width/2).below();
      for(int y=1;y<=5;y++)r.level().setBlock(at.below(y),Blocks.AIR.defaultBlockState(),18);
    }
    // Reinstate the two chosen anchors after clearing the dry gap.
    r.level().setBlock(p.anchor.below(),Blocks.STONE.defaultBlockState(),18);
    r.level().setBlock(p.end.below(),Blocks.STONE.defaultBlockState(),18);
    h.assertTrue(p.validate(r.level(),r.player().getUUID()).isEmpty(),"Dry ravine rejected: "+p.validate(r.level(),r.player().getUUID()));
    r.level().setBlock(p.feet(8).below(2),Blocks.STONE.defaultBlockState(),18);
    h.assertTrue(p.validate(r.level(),r.player().getUUID()).isEmpty(),"Terrain directly below deck rejected");
    r.level().setBlock(p.feet(8).below(),Blocks.CHEST.defaultBlockState(),18);
    h.assertTrue(p.validate(r.level(),r.player().getUUID()).contains("obstructed"),"Actual deck obstruction ignored");
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=1800)
  public static void long_diagonal_bridge_returns_to_supply_chest_in_bounded_segments(GameTestHelper h) {
    var r=rig(h,4,1,true,23,34);var level=r.level();var plan=r.plan();
    level.setBlock(r.origin(),Automatons.TOTEM.get().defaultBlockState(),3);
    var site=(Station)level.getBlockEntity(r.origin());site.owner=r.player().getUUID();site.logisticsHome=r.home().identity;
    h.assertTrue(site.configure(WorksitePurpose.BRIDGE,plan),"Fixture bridge rejected: "+site.setupIssue);
    var p=site.project();
    plan.blocks.forEach((pos,state)->{if(!pos.equals(p.anchor))level.setBlock(pos,state,3);});
    var missing=plan.blocks.entrySet().stream().filter(e->e.getValue().is(Blocks.OAK_FENCE)).findFirst().orElseThrow().getKey();
    level.removeBlock(missing,false);
    var chest=p.anchor.west(2).south(2);var grass=chest.north();
    level.setBlock(grass.below(),Blocks.GRASS_BLOCK.defaultBlockState(),3);
    level.setBlock(grass,Blocks.GRASS.defaultBlockState(),3);
    level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);
    level.getBlockEntity(chest).getPersistentData().putUUID("AutomatonsConstructionChest",p.id);
    p.supplies.chest=chest;p.supplies.stocked=true;
    p.supplies.handler(level).insertItem(0,new ItemStack(Items.OAK_FENCE,16),false);
    var w=Automatons.LUMBERTON.get().create(level);w.owner=site.owner;w.homeId=r.home().identity;
    w.setJob(WorkerJob.BUILDINGTON);w.moveTo(Vec3.atBottomCenterOf(plan.feet(plan.length-1)));
    w.packing=true;w.operating(400000);w.speed.set(2);level.addFreshEntity(w);p.claim(w);
    h.assertTrue(w.building.access.chest(p,chest),"Long return route rejected before first segment: "+w.status());
    h.onEachTick(()->{
      p.supplies.refill(w,Items.OAK_FENCE);
      if(h.getTick()%200==0)System.out.println("BRIDGE_RETURN "+h.getTick()+" "+w.position()+" "+w.status());
      h.assertTrue(w.getY()>=plan.end.getY()-.1,"Supply return fell off bridge");
      if(w.mining.carried(Items.OAK_FENCE)>0) {
        h.assertTrue(w.inReach(chest)&&w.distanceToSqr(Vec3.atBottomCenterOf(plan.end))>30*30,"Supply pickup happened outside normal interaction reach");
        h.assertTrue(level.getBlockState(grass).is(Blocks.GRASS),"Nonblocking grass was removed");
        h.assertTrue(w.mining.carried(Items.OAK_FENCE)+p.supplies.count(level,Items.OAK_FENCE)==16,"Supply cargo was lost or duplicated");
        w.discard();h.succeed();
      }
    });
  }

  @GameTest(template="empty",timeoutTicks=1800)
  public static void completed_bridge_cleans_up_old_records_and_uses_normal_navigation(GameTestHelper h) {
    var r=rig(h,4,1,true,7);var level=r.level();var plan=r.plan();
    level.setBlock(r.origin(),Automatons.TOTEM.get().defaultBlockState(),3);
    var site=(Station)level.getBlockEntity(r.origin());site.owner=r.player().getUUID();site.logisticsHome=r.home().identity;
    h.assertTrue(site.configure(WorksitePurpose.BRIDGE,plan),"Fixture bridge rejected");var p=site.project();
    plan.blocks.forEach((pos,state)->{if(!pos.equals(p.anchor))level.setBlock(pos,state,3);});
    p.ready=true;
    var w=Automatons.LUMBERTON.get().create(level);w.owner=site.owner;w.homeId=r.home().identity;
    h.assertTrue(!Assignments.rejection(w,site).isEmpty(),"Bridge allowed a production assignment");
    w.setJob(WorkerJob.GUARDINGTON);
    h.assertTrue(!w.guarding.protect(site).equals("Protection assigned"),"Bridge allowed a guard assignment");
    w.setJob(WorkerJob.BUILDINGTON);
    var paths=TownPaths.get(level);var route=new TownPaths.Route();route.id=p.id;route.building=p.id;
    route.owner=p.owner;route.home=p.home;route.designated=route.complete=true;
    route.steps.add(new TownPaths.Step(plan.feet(5),plan.side,true));paths.routes.put(p.id,route);
    var corridor=new TownPaths.Corridor();corridor.building=p.id;corridor.owner=p.owner;corridor.home=p.home;
    corridor.steps.addAll(route.steps);paths.corridors.put(p.id,corridor);paths.index();
    var reports=RepairRequests.get(level);var repair=new RepairRequests.Request();repair.id=p.id;reports.requests.put(p.id,repair);
    var chest=p.anchor.west(3).south(2);level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);
    level.getBlockEntity(chest).getPersistentData().putUUID("AutomatonsConstructionChest",p.id);p.supplies.chest=chest;
    p.supplies.handler(level).insertItem(0,new ItemStack(Items.DIAMOND,7),false);
    WorksiteCleanup.scan(level);
    h.assertTrue(site.project()==p&&p.supplies.count(level,Items.DIAMOND)==7,"Completion abandoned the construction chest");
    w.moveTo(Vec3.atBottomCenterOf(chest.south()));w.packing=true;w.operating(400000);w.speed.set(2);level.addFreshEntity(w);p.claim(w);
    p.supplies.cleanup(w);
    h.assertTrue(level.getBlockState(chest).isAir()&&w.mining.carried(Items.DIAMOND)==7&&w.mining.carried(Items.CHEST)==1,"Cleanup lost supplies");
    h.assertTrue(level.getBlockState(p.anchor).isAir()&&!WorldData.get(level).buildings.containsKey(p.totem),"Bridge retained Totem or project");
    h.assertTrue(!paths.routes.containsKey(p.id)&&!paths.corridors.containsKey(p.id)&&!reports.requests.containsKey(p.id),"Bridge retained route or repair records");
    for(var cell:plan.blocks.entrySet())if(!cell.getKey().equals(p.anchor))
      h.assertTrue(Construction.matches(level.getBlockState(cell.getKey()),cell.getValue()),"Cleanup altered bridge blocks");
    // No construction or path registration assists this ordinary trip across the finished deck.
    h.onEachTick(()->{
      WorkerMovement.walkGround(w,plan.end,"Crossing finished bridge");
      if(w.distanceToSqr(Vec3.atBottomCenterOf(plan.end))<2.25){w.discard();h.succeed();}
    });
  }

  private static void buildBridge(GameTestHelper h,int width,int drop,boolean wood) {
    buildBridge(h,width,drop,wood,0);
  }
  private static void buildBridge(GameTestHelper h,int width,int drop,boolean wood,int diagonal) {
    buildBridge(h,width,drop,wood,diagonal,false);
  }
  private static void buildBridge(GameTestHelper h,int width,int drop,boolean wood,int diagonal,boolean restocking) {
    var r=rig(h,width,drop,wood,diagonal);var level=r.level();
    level.setBlock(r.origin(),Automatons.TOTEM.get().defaultBlockState(),3);var site=(Station)level.getBlockEntity(r.origin());
    site.owner=r.player().getUUID();site.logisticsHome=r.home().identity;site.orientation=Direction.NORTH;
    h.assertTrue(site.configure(WorksitePurpose.BRIDGE,r.plan()),"Bridge refused: "+site.setupIssue);var p=site.project();
    var shedPos=r.origin().west(30);level.setBlock(shedPos,Automatons.TOTEM.get().defaultBlockState(),3);var shed=(Station)level.getBlockEntity(shedPos);
    shed.owner=site.owner;shed.logisticsHome=r.home().identity;WorksiteGameTests.readyFixture(shed,WorksitePurpose.BUILDER);
    var w=Automatons.LUMBERTON.get().create(level);w.owner=site.owner;w.homeId=r.home().identity;w.home=r.home().getBlockPos();w.homeDimension=level.dimension().location().toString();
    w.setJob(WorkerJob.BUILDINGTON);w.assign(shed);w.moveTo(Vec3.atBottomCenterOf(r.origin().east(2)));w.tools.setStackInSlot(0,new ItemStack(Automatons.HAMMER.get()));w.operating(400000);w.speed.set(2);
    var bill=new LinkedHashMap<>(p.remaining(level));
    if(restocking) {
      // Resume the reported partial approach: edge planks/rails exist, its stairs do not.
      for(int row=0;row<3;row++)for(int col:List.of(-1,width))for(int dy=-1;dy<=1;dy++) {
        var pos=r.plan().feet(row).relative(r.plan().side,col-width/2).above(dy);
        var expected=r.plan().blocks.get(pos);
        if(expected!=null)level.setBlock(pos,expected,3);
      }
      p.cursor=p.template(level).placements().size()/2;
      var chest=r.origin().east(6).south(2);
      level.setBlock(chest,Blocks.CHEST.defaultBlockState(),3);
      level.getBlockEntity(chest).getPersistentData().putUUID("AutomatonsConstructionChest",p.id);
      p.supplies.chest=chest;p.supplies.stocked=true;
      var stock=p.supplies.handler(level);
      p.remaining(level).forEach((item,count)-> {
        if(item!=Items.OAK_STAIRS)net.minecraftforge.items.ItemHandlerHelper.insertItem(stock,new ItemStack(item,count),false);
      });
      // A small first load forces a physical return from the deck later.
      for(int slot=0;slot<stock.getSlots();slot++)if(stock.getStackInSlot(slot).is(Items.OAK_PLANKS)) {
        BuildingProject.move(stock,slot,w.cargo,width);break;
      }
    } else bill.forEach((item,count)->Inventories.insert(w.cargo,new ItemStack(item,count),false));
    w.selectTool();Map<Item,Integer> salvage=new HashMap<>();
    for(var cell:r.plan().blocks.entrySet()) {
      var old=level.getBlockState(cell.getKey());
      if(!old.isAir()&&!Construction.matches(old,cell.getValue())
          &&(!old.requiresCorrectToolForDrops()||w.activeTool().isCorrectToolForDrops(old)))
        for(var dropStack:Block.getDrops(old,level,cell.getKey(),null,w,w.activeTool()))
          salvage.merge(dropStack.getItem(),dropStack.getCount(),Integer::sum);
    }
    // Direct project execution isolates construction movement from the already-covered stock trip.
    w.packing=true;p.claim(w);level.addFreshEntity(w);
    h.onEachTick(()->{
      if(restocking&&h.getTick()==200) {
        h.assertTrue(level.getBlockState(r.plan().feet(3).below()).isAir(),"Builder skipped missing entrance stairs to build raised deck");
        h.assertTrue(w.getZ()>r.origin().getZ()-4,"Builder advanced beyond unfinished stairs");
        net.minecraftforge.items.ItemHandlerHelper.insertItem(p.supplies.handler(level),new ItemStack(Items.OAK_STAIRS,bill.get(Items.OAK_STAIRS)),false);
      }
      w.selectTool();p.tick(w,site);
      if(h.getTick()%200==0)System.out.println("BRIDGE "+h.getTick()+" "+w.position()+" "+w.status()+" cursor="+p.cursor+" left="+p.remaining(level));
      if(h.getTick()==400&&drop!=0) {
        var c=p.template(level).placements().get(p.cursor);var at=p.template(level).world(p.anchor,p.front,c.local());
        System.out.println("BRIDGE_TARGET "+at+" expected="+c.state()+" actual="+level.getBlockState(at)+" eye="+w.getEyePosition());
        for(Direction d:Direction.values())System.out.println("BRIDGE_NEIGHBOR "+d+" "+level.getBlockState(at.relative(d))+" reachable="+w.inReach(at.relative(d)));
        var path=w.getNavigation().getPath();
        System.out.println("BRIDGE_NAV "+(path==null?"null":path.getNextNodeIndex()+"/"+path.getNodeCount()+" end="+path.getTarget())+" wanted="+w.getMoveControl().getWantedX()+","+w.getMoveControl().getWantedY()+","+w.getMoveControl().getWantedZ()+" collision="+w.horizontalCollision);
      }
      h.assertTrue(w.getY()>=r.origin().getY()-Math.max(0,drop)-.1,"Builder fell below the landings");
      if(p.ready) {
        h.assertTrue(w.getZ()<r.origin().getZ()-8,"Builder remotely built entire bridge from bank");
        for(var cell:r.plan().blocks.entrySet())if(!cell.getKey().equals(p.anchor))h.assertTrue(Construction.matches(level.getBlockState(cell.getKey()),cell.getValue()),"Finished bridge differs from preview: "+cell.getKey());
        for(var item:bill.keySet())h.assertTrue(w.mining.carried(item)+(restocking?p.supplies.count(level,item):0)==salvage.getOrDefault(item,0),
            "Bridge material balance differs for "+item+": remaining="+w.mining.carried(item)+", recovered="+salvage.getOrDefault(item,0));
        h.assertTrue(!TownPaths.get(level).routes.containsKey(p.id),"Finished bridge retained a navigation record");
        if(!restocking)h.assertTrue(level.getBlockState(p.anchor).isAir()&&!WorldData.get(level).buildings.containsKey(p.totem),"Completed bridge retained its Totem or project");
        w.discard();h.succeed();
      }
    });
  }
}
