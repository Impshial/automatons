package dev.automatons;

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
  @GameTest(template="empty",batch="landscaper_paving",timeoutTicks=600)
  public static void landscaper_paves_a_planned_ten_row_path_in_one_pass(GameTestHelper h) {
    var rig = TownExpansionGameTests.rig(h, WorksitePurpose.LANDSCAPE, WorkerJob.LANDSCAPER);
    var worker = rig.worker();
    var level = h.getLevel();
    BlockPos start = worker.blockPosition().south();
    BlockPos[] rows = new BlockPos[10];
    for (int i = 0; i < rows.length; i++) rows[i] = start.east(i);
    var route = TownExpansionGameTests.route(rig, rows);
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
