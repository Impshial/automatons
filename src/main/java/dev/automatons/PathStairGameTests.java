package dev.automatons;

import dev.luminancy.SourceReserves;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_stairs")
@PrefixGameTestTemplate(false)
public final class PathStairGameTests {
  @GameTest(template="empty",batch="shack_idle",timeoutTicks=800)
  public static void idle_landscaper_walks_inside_its_shack(GameTestHelper h) {
    var r=TownExpansionGameTests.rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);
    var w=r.worker();var level=h.getLevel();var site=r.site();var building=site.project();
    var t=building.template(level);
    for(var cell:t.cells){
      var pos=t.world(building.anchor,building.front,cell.local());
      if(!pos.equals(building.anchor))level.setBlock(pos,cell.state().rotate(t.rotationFor(building.front)),2);
    }
    site.landscapeFlowers=false;
    var paths=TownPaths.get(level);paths.surveyedHomes.add(w.homeId);paths.roots.put(w.homeId,building.id);
    var entrance=BuildingEntrances.settlement(building,level);
    var corridor=new TownPaths.Corridor();corridor.home=w.homeId;corridor.owner=w.owner;corridor.building=building.id;
    corridor.steps.add(new TownPaths.Step(entrance.outside(),entrance.outward().getClockWise(),false));
    paths.corridors.put(building.id,corridor);paths.index();
    w.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(building.anchor.relative(entrance.outward().getOpposite(),2)));
    w.setNoAi(false);int[] indoors={0};
    h.onEachTick(()->{
      if(building.bounds(level).deflate(1,0,1).contains(w.position()) && w.status().equals("Waiting for new buildings or flowers"))indoors[0]++;
      else indoors[0]=0;
      if(indoors[0]>=20)h.succeed();
      if(h.getTick()==780)h.fail("Landscaper waiting at "+w.position()+" with "+w.status());
    });
  }

  @GameTest(template="empty",batch="legacy_lane",timeoutTicks=40)
  public static void flat_turns_and_legacy_soil_keep_both_lanes(GameTestHelper h) {
    var rig=TownExpansionGameTests.rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);
    var at=rig.worker().blockPosition().east(2);
    for(var heading:Direction.Plane.HORIZONTAL)for(boolean left:List.of(true,false)){
      var side=heading.getClockWise();
      var next=left?heading.getCounterClockWise():side;
      var first=new TownPaths.Step(at,side,false);
      var second=new TownPaths.Step(at.relative(next),next.getClockWise(),false);
      var corner=TownPaths.Step.withTurns(List.of(first,second)).get(0);
      h.assertTrue(corner.walking().containsAll(List.of(at,at.relative(side),at.relative(next.getClockWise()),
          at.relative(side).relative(next.getClockWise()))) && TownPaths.Step.load(corner.save()).walking().equals(corner.walking()),
          "Incomplete saved turn heading "+heading);
    }
    var road=TownExpansionGameTests.route(rig,at);
    var missed=at.south().below();
    h.getLevel().setBlock(at.below(),Blocks.DIRT_PATH.defaultBlockState(),3);
    h.getLevel().setBlock(missed,Blocks.GRASS_BLOCK.defaultBlockState(),3);
    WorldData.get(h.getLevel()).placedBlocks.add(missed.asLong());
    road.complete=true;
    var tag=road.save();tag.remove("WidthChecked");
    var old=TownPaths.Route.load(tag);
    var paths=new TownPaths();paths.routes.put(old.id,old);
    paths.maintain(h.getLevel());
    h.assertTrue(!old.complete && old.cursor==0 && !old.reviewOldWidth && old.id.equals(road.id),
        "Legacy review at "+old.reviewFrom+" for "+missed+" ("+h.getLevel().getBlockState(missed)
            +", eligible="+PathRules.needsPaving(h.getLevel(),missed,h.getLevel().getBlockState(missed))+", pending="+old.reviewOldWidth+")");
    h.succeed();
  }

  @GameTest(template="empty",batch="crew_paving",timeoutTicks=480)
  public static void second_hire_helps_finish_one_saved_road(GameTestHelper h) {
    var r=TownExpansionGameTests.rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);
    var first=r.worker();
    var rows=new BlockPos[10];
    for(int i=0;i<rows.length;i++)rows[i]=first.blockPosition().south().east(i);
    var route=TownExpansionGameTests.route(r,rows);
    var helper=TownExpansionGameTests.hireLandscaper(r.site(),first);
    helper.setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(rows[9].north()));
    for(var w:List.of(first,helper)){
      w.tools.setStackInSlot(0,new ItemStack(Items.IRON_SHOVEL));
      w.tools.setStackInSlot(1,new ItemStack(Items.IRON_PICKAXE));
    }
    first.setNoAi(false);
    var journal=TownPaths.get(h.getLevel());
    var snapshot=route.steps.stream().map(TownPaths.Step::save).toList();
    long[] finished={-1};
    h.onEachTick(()->{
      if(route.cursor>0 && !route.complete)helper.setNoAi(false);
      if(h.getTick()==470)h.fail(first.status()+" / "+helper.status()+" at row "+route.cursor);
      if(!route.complete)return;
      if(finished[0]<0){
        int a=first.tools.getStackInSlot(0).getDamageValue(),b=helper.tools.getStackInSlot(0).getDamageValue();
        h.assertTrue(a>0 && b>0 && a+b==20,"Expected shared exact shovel wear, got "+a+" and "+b);
        finished[0]=h.getTick();
        var third=TownExpansionGameTests.hireLandscaper(r.site(),first);third.setNoAi(false);
      }
      if(h.getTick()-finished[0]<=TownBalance.NETWORK_RECHECK_TICKS)return;
      h.assertTrue(journal.routes.values().stream().filter(p->p.home.equals(first.homeId)).count()==1
          && snapshot.equals(route.steps.stream().map(TownPaths.Step::save).toList())
          && TownPaths.load(journal.save(new CompoundTag())).surveyedHomes.contains(first.homeId),
          "Later hire changed the completed initial plan");
      h.succeed();
    });
  }

  @GameTest(template="empty",batch="wildflower_trip",timeoutTicks=440)
  public static void idle_landscaper_walks_to_a_wildflower_and_plants_it(GameTestHelper h) {
    var r=TownExpansionGameTests.rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);
    var w=r.worker();var level=h.getLevel();var paths=TownPaths.get(level);
    BlockPos start=w.blockPosition(),wild=start.east(9),planted=start.east(2),decoration=start.south(2);
    var road=TownExpansionGameTests.route(r,start.west());
    for(var floor:road.steps.get(0).floors())level.setBlock(floor,Blocks.DIRT_PATH.defaultBlockState(),3);
    road.complete=true;paths.index();
    for(var pos:List.of(wild,planted,decoration))level.setBlock(pos,Blocks.POPPY.defaultBlockState(),3);
    SourceReserves.get(level).setPlacedPlant(planted.asLong(), true);paths.decorations.put(decoration.asLong(),w.owner);
    r.site().landscapeFlowers=false;w.setNoAi(false);
    boolean[] carried={false};
    h.onEachTick(()->{
      if(h.getTick()==30){
        h.assertTrue(level.getBlockState(wild).is(Blocks.POPPY) && w.mining.carried(Items.POPPY)==0,"Collected while Flowers was off");
        r.site().landscapeFlowers=true;
      }
      if(w.mining.carried(Items.POPPY)==1 && level.isEmptyBlock(wild) && !start.closerThan(w.blockPosition(),3))carried[0]=true;
      if(h.getTick()==430)h.fail("Wildflower trip stalled at "+w.blockPosition()+" with "+w.status()+"; cargo "+w.mining.carried(Items.POPPY));
      if(paths.flowerBorders(w.homeId).stream().noneMatch(p->paths.decorations.containsKey(p.asLong()) && level.getBlockState(p).is(Blocks.POPPY)))return;
      h.assertTrue(carried[0] && w.mining.carried(Items.POPPY)==0 && level.isEmptyBlock(wild)
          && level.getBlockState(planted).is(Blocks.POPPY) && level.getBlockState(decoration).is(Blocks.POPPY),
          "Flower trip skipped travel, duplicated stock, or harvested a planted flower");
      h.succeed();
    });
  }

  @GameTest(template="empty",timeoutTicks=40)
  public static void picking_a_tall_wildflower_keeps_one_plant(GameTestHelper h) {
    var r=TownExpansionGameTests.rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);
    var w=r.worker();var level=h.getLevel();var flower=w.blockPosition().east();
    DoublePlantBlock.placeAt(level,Blocks.ROSE_BUSH.defaultBlockState(),flower,Block.UPDATE_ALL);
    for(int i=0;i<w.cargo.getSlots();i++)w.cargo.setStackInSlot(i,new ItemStack(Items.COBBLESTONE,64));
    h.assertTrue(!OpportunisticFlowers.collectAt(w,flower) && level.getBlockState(flower).is(Blocks.ROSE_BUSH)
        && level.getBlockState(flower.above()).is(Blocks.ROSE_BUSH),"Full cargo damaged the flower");
    w.cargo.setStackInSlot(0,ItemStack.EMPTY);
    h.assertTrue(OpportunisticFlowers.collectAt(w,flower) && w.mining.carried(Items.ROSE_BUSH)==1
        && level.isEmptyBlock(flower) && level.isEmptyBlock(flower.above())
        && !OpportunisticFlowers.collectAt(w,flower)
        && level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new net.minecraft.world.phys.AABB(flower).inflate(2)).isEmpty(),
        "Picked a tall flower more than once or left a half behind");
    h.succeed();
  }
  @GameTest(template="empty",batch="landscaper_paving",timeoutTicks=600)
  public static void landscaper_paves_a_planned_ten_row_path_in_one_pass(GameTestHelper h) {
    var rig = TownExpansionGameTests.rig(h, WorksitePurpose.LANDSCAPE, WorkerJob.LANDSCAPER);
    var worker = rig.worker();
    var level = h.getLevel();
    BlockPos start = worker.blockPosition().south();
    BlockPos[] rows = new BlockPos[10];
    for (int i = 0; i < rows.length; i++) rows[i] = start.east(i);
    var route = TownExpansionGameTests.route(rig, rows);
    for(var row:route.steps)WorldData.get(level).placedBlocks.add(row.walking().get(1).below().asLong());
    worker.tools.setStackInSlot(0, new ItemStack(Items.IRON_SHOVEL));
    worker.tools.setStackInSlot(1, new ItemStack(Items.IRON_PICKAXE));
    worker.setNoAi(false);
    boolean[] focused = {false};
    h.onEachTick(() -> {
      if (worker.landscaping.controlsLook()) focused[0] = true;
      if (!route.complete) {
        if (h.getTick() == 580) h.fail("Stopped at row " + route.cursor + " with " + worker.status());
        return;
      }
      worker.setNoAi(true);
      for (var row : route.steps)
        for (BlockPos floor : row.floors())
          h.assertTrue(level.getBlockState(floor).is(Blocks.DIRT_PATH), "Unpaved block at " + floor);
      h.assertTrue(worker.tools.getStackInSlot(0).getDamageValue() == 20, "Wrong shovel wear");
      h.assertTrue(focused[0], "Idle look goals retained control during path work");
      System.out.println("Landscaper paved 20 grass blocks in " + h.getTick() + " ticks");
      h.assertTrue(h.getTick() <= 160, "Too many pauses between paving steps");
      h.assertTrue(!TownPaths.get(level).corridors.containsKey(rig.site().project().id),
          "Started surveying another entrance while paving an assigned route");
      h.succeed();
    });
  }

  @GameTest(template="empty",batch="flower_paving",timeoutTicks=600)
  public static void landscaper_mixes_flowers_while_paving_and_returns_for_empty_borders(GameTestHelper h) {
    var r=TownExpansionGameTests.rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);
    var w=r.worker();var level=h.getLevel();var journal=TownPaths.get(level);
    var start=w.blockPosition().south();
    var rows=new BlockPos[12];
    for(int i=0;i<rows.length;i++)rows[i]=start.east(i);
    var road=TownExpansionGameTests.route(r,rows);
    r.site().landscapeFlowers=true;
    w.tools.setStackInSlot(0,new ItemStack(Items.IRON_SHOVEL));
    w.tools.setStackInSlot(1,new ItemStack(Items.IRON_PICKAXE));
    w.cargo.setStackInSlot(0,new ItemStack(Items.POPPY,32));
    w.cargo.setStackInSlot(3,new ItemStack(Items.DANDELION,32));
    w.cargo.setStackInSlot(5,new ItemStack(Items.CORNFLOWER,32));
    w.getRandom().setSeed(7321);
    w.setNoAi(false);
    Set<Item> mixed=new HashSet<>();
    int[] emptyAt={-1};
    h.onEachTick(()->{
      var planted=journal.decorations.entrySet().stream().filter(e->w.owner.equals(e.getValue()))
          .map(e->BlockPos.of(e.getKey())).toList();
      if(h.getTick()==580)h.fail("Row "+road.cursor+" of "+rows.length+", flowers "+mixed+", "+w.status());
      if(!road.complete && emptyAt[0]<0){
        for(var pos:planted){
          h.assertTrue(!journal.reserved(pos),"Flower in a walking lane");
          mixed.add(level.getBlockState(pos).getBlock().asItem());
        }
        if(mixed.size()<2 || road.cursor<4)return;
        int remaining=w.mining.carried(Items.POPPY)+w.mining.carried(Items.DANDELION)+w.mining.carried(Items.CORNFLOWER);
        h.assertTrue(remaining+planted.size()==96,"Paving consumed the wrong flower quantity");
        for(int i=0;i<w.cargo.getSlots();i++)if(Landscaping.decoration(w.cargo.getStackInSlot(i)))w.cargo.setStackInSlot(i,ItemStack.EMPTY);
        emptyAt[0]=planted.size();
      }
      if(!road.complete)return;
      h.assertTrue(emptyAt[0]>0,"No mix of flowers before completion");
      if(planted.size()==emptyAt[0]){
        w.cargo.setStackInSlot(0,new ItemStack(Items.ALLIUM));
        return;
      }
      h.assertTrue(planted.stream().anyMatch(p->level.getBlockState(p).is(Blocks.ALLIUM)),"Missed empty borders after restocking");
      h.succeed();
    });
  }

  @GameTest(template="empty",timeoutTicks=260)
  public static void landscaper_finishes_paving_from_a_lowered_dirt_path(GameTestHelper h) {
    var r=TownExpansionGameTests.rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);
    var w=r.worker();var level=h.getLevel();
    BlockPos feet=w.blockPosition(), target=feet.east(2).north();
    var route=TownExpansionGameTests.route(r,target);
    var row=route.steps.get(0);
    level.setBlock(feet.below(),Blocks.DIRT_PATH.defaultBlockState(),3);
    w.setPos(feet.getX()+.535,feet.getY()-1.0/16,feet.getZ()+.508);
    w.setOnGround(true);
    w.tools.setStackInSlot(0,new ItemStack(Items.IRON_SHOVEL));
    w.tools.setStackInSlot(1,new ItemStack(Items.IRON_PICKAXE));
    h.assertTrue(w.blockPosition().equals(feet.below()) && w.inReach(target.below()),"Wrong dirt-path stance");
    h.onEachTick(()->{
      w.landscaping.tick(r.site());
      if(h.getTick()==240)h.fail("Paving stalled: "+w.status()+" at "+w.position()+"; row "+route.cursor);
      if(!route.complete)return;
      h.assertTrue(row.floors().stream().allMatch(p->level.getBlockState(p).is(Blocks.DIRT_PATH)),
          "Worker left a lane unfinished");
      h.succeed();
    });
  }

  @GameTest(template="empty",timeoutTicks=60)
  public static void downhill_corner_is_replanned_as_a_two_lane_staircase(GameTestHelper h) {
    TownExpansionGameTests.ground(h);
    var level=h.getLevel();
    var high=h.absolutePos(new BlockPos(14,2,14));
    for(int x=4;x<28;x++)for(int z=14;z<28;z++)
      h.setBlock(new BlockPos(x,1,z),Blocks.GRASS_BLOCK);
    var turn=new TownPaths.Step(high,Direction.SOUTH,false);
    var bad=List.of(new TownPaths.Step(high.west(),Direction.SOUTH,false),turn,
        new TownPaths.Step(high.north().below(),Direction.EAST,false));
    h.assertTrue(!PathStairs.plan(level,bad),"Accepted two treads in line at the same height");
    var start=high.west(4).south(2);var goal=high.north(3).below();
    var planner=new PathPlanner(new PathRules(level,UUID.randomUUID(),UUID.randomUUID()),start,List.of(goal),null);
    TownExpansionGameTests.plan(planner);
    h.assertTrue(planner.result!=null,"Failed to find an aligned descent: "+planner.issue);
    var rows=planner.result.stream().filter(s->s.stair!=null).toList();
    h.assertTrue(rows.size()==1,"Expected one two-wide descent");
    var row=rows.get(0);
    h.assertTrue(row.stair.getValue(StairBlock.FACING)==Direction.SOUTH && row.side.getAxis()==Direction.Axis.X,
        "High treads are not side by side facing the upper terrace");
    h.succeed();
  }

  @GameTest(template="empty",timeoutTicks=700)
  public static void occupied_stair_cell_waits_without_spending_stock(GameTestHelper h) {
    var r=TownExpansionGameTests.rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);
    var w=r.worker();var level=h.getLevel();
    BlockPos feet=w.blockPosition().east(2);
    var route=TownExpansionGameTests.route(r,feet);
    route.steps.get(0).stair=Blocks.COBBLESTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.EAST);
    level.setBlock(feet.below(),Blocks.DIRT_PATH.defaultBlockState(),3);
    var cow=net.minecraft.world.entity.EntityType.COW.create(level);
    cow.setNoAi(true);cow.setNoGravity(true);
    cow.setPos(feet.getX()+.7,feet.getY()-1.0/16,feet.getZ()+.5);level.addFreshEntity(cow);
    w.tools.setStackInSlot(0,new ItemStack(Items.IRON_PICKAXE));
    w.tools.setStackInSlot(1,new ItemStack(Items.IRON_SHOVEL));
    w.cargo.setStackInSlot(0,new ItemStack(Items.COBBLESTONE_STAIRS,2));w.setOnGround(true);
    h.onEachTick(()->{
      w.landscaping.tick(r.site());
      if(route.blockedAt==null)return;
      h.assertTrue(route.blockedAt.equals(feet.below()) && level.getBlockState(feet.below()).is(Blocks.DIRT_PATH)
          && w.mining.carried(Items.COBBLESTONE_STAIRS)==2,"Occupied tread changed terrain or consumed stock");
      h.succeed();
    });
  }

  @GameTest(template="empty",timeoutTicks=700)
  public static void saved_corner_repairs_its_old_tread_and_preserves_player_stairs(GameTestHelper h) {
    var r=TownExpansionGameTests.rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);
    var w=r.worker();var level=h.getLevel();var paths=TownPaths.get(level);
    BlockPos high=w.blockPosition().east(2).above();
    var old=TownExpansionGameTests.route(r,high.west(),high);
    old.steps.add(new TownPaths.Step(high.north().below(),Direction.EAST,false));
    old.cursor=2;
    var row=old.steps.get(1);
    row.stair=Blocks.COBBLESTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.SOUTH);
    for(var pos:row.floors())level.setBlock(pos,row.stair,3);
    BlockPos playerStair=high.south().below();
    WorldData.get(level).placedBlocks.add(playerStair.asLong());
    var route=TownPaths.Route.load(old.save());
    h.assertTrue(route.blockedAt!=null && route.retiredStairs.size()==2,"Legacy turn was not queued for repair");
    // Resume after acceptance of a replacement flat approach.
    route.steps.clear();route.steps.add(new TownPaths.Step(high.below().north(2),Direction.WEST,false));
    route.blockedAt=null;route.cursor=0;
    route=TownPaths.Route.load(route.save());
    final var replacement=route;
    paths.routes.put(route.id,route);paths.index();
    w.tools.setStackInSlot(0,new ItemStack(Items.IRON_PICKAXE));
    w.tools.setStackInSlot(1,new ItemStack(Items.IRON_SHOVEL));
    w.cargo.setStackInSlot(0,new ItemStack(Items.DIRT,2));w.setOnGround(true);
    h.onEachTick(()->{
      w.landscaping.tick(r.site());
      if(h.getTick()==680)h.fail("Stair repair stalled: "+w.status()+" at "+w.position()+"; row "+replacement.cursor+"; repairs "+replacement.retiredStairs);
      if(!replacement.complete)return;
      h.assertTrue(level.getBlockState(high.below()).is(Blocks.DIRT) && level.getBlockState(playerStair).equals(row.stair),
          "Legacy tread or player stair was handled incorrectly");
      h.assertTrue(w.mining.carried(Items.COBBLESTONE_STAIRS)==1 && w.mining.carried(Items.DIRT)==1,
          "Repair did not recover exactly one tread and use one dirt");
      h.succeed();
    });
  }

  @GameTest(template="empty",timeoutTicks=60)
  public static void consecutive_stairs_have_same_uphill_facing_in_both_route_directions(GameTestHelper h) {
    for(boolean reverse:new boolean[]{false,true}) {
      List<TownPaths.Step> steps=new ArrayList<>();
      for(int i=0;i<4;i++)steps.add(new TownPaths.Step(h.absolutePos(new BlockPos(8+i,2+i,8)),Direction.SOUTH,false));
      if(reverse)Collections.reverse(steps);
      h.assertTrue(PathStairs.plan(h.getLevel(),steps),"Consecutive slope failed");
      for(var s:steps) if(s.feet.getY()!=h.absolutePos(new BlockPos(8,2,8)).getY()) {
        h.assertTrue(s.stair!=null&&s.stair.getValue(StairBlock.FACING)==Direction.EAST,"Wrong ascent facing");
        var copy=TownPaths.Step.load(s.save());
        h.assertTrue(copy.stair.equals(s.stair),"Saved route lost stair state");
        for(var p:s.floors())h.getLevel().setBlock(p,s.stair,3);
        h.assertTrue(PathRules.usable(h.getLevel(),s),"Completed stairs rejected");
      }
    }
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=500)
  public static void landscaper_pays_for_two_lane_stairs_and_reuses_player_repair(GameTestHelper h) {
    var r=TownExpansionGameTests.rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);
    var w=r.worker();var level=h.getLevel();var feet=w.blockPosition().east(2).above();
    var route=TownExpansionGameTests.route(r,feet);
    var step=route.steps.get(0);step.stair=Blocks.COBBLESTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING,Direction.EAST);
    for(var p:step.floors())level.setBlock(p,Blocks.STONE.defaultBlockState(),3);
    w.tools.setStackInSlot(0,new ItemStack(Items.IRON_PICKAXE));w.tools.setStackInSlot(1,new ItemStack(Items.IRON_SHOVEL));
    w.cargo.setStackInSlot(0,new ItemStack(Items.COBBLESTONE_STAIRS,4));
    w.setOnGround(true);
    int[] repairs={0};
    h.onEachTick(()->{
      w.landscaping.tick(r.site());
      if(!route.complete)return;
      h.assertTrue(w.mining.carried(Items.COBBLESTONE_STAIRS)==2,"Stair supply charged incorrectly");
      h.assertTrue(step.walking().stream().allMatch(p->PathStairs.matches(level.getBlockState(p.below()),step.stair)),"Stair lane missing");
      var broken=step.feet.below();
      if(repairs[0]++==0) {
        level.setBlock(broken,Blocks.AIR.defaultBlockState(),3);
        TownPaths.get(level).damaged(step.feet);
        level.setBlock(broken,step.stair,3);
      } else if(repairs[0]==2) {
        level.setBlock(broken,Blocks.AIR.defaultBlockState(),3);
        TownPaths.get(level).damaged(step.feet);
        level.setBlock(broken,step.stair,3);
      } else {
        h.assertTrue(w.mining.carried(Items.COBBLESTONE_STAIRS)==2,"Player repair paid twice");
        w.discard();h.succeed();
      }
    });
  }
}
