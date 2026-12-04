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
    boolean[] repair={false};
    h.onEachTick(()->{
      w.landscaping.tick(r.site());
      if(!route.complete)return;
      if(!repair[0]) {
        h.assertTrue(w.mining.carried(Items.COBBLESTONE_STAIRS)==2,"Stair supply charged incorrectly");
        h.assertTrue(step.walking().stream().allMatch(p->PathStairs.matches(level.getBlockState(p.below()),step.stair)),"Stair lane missing");
        var broken=step.feet.below();level.setBlock(broken,Blocks.AIR.defaultBlockState(),3);
        TownPaths.get(level).damaged(step.feet);
        level.setBlock(broken,step.stair,3);repair[0]=true;
      } else {
        h.assertTrue(w.mining.carried(Items.COBBLESTONE_STAIRS)==2,"Player repair paid twice");
        w.discard();h.succeed();
      }
    });
  }
}
