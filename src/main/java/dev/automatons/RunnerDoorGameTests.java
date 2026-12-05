package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_dispatch")
@PrefixGameTestTemplate(false)
public final class RunnerDoorGameTests {
  private record Crossing(Lumberton worker,BlockPos target,String label) {}

  @GameTest(template="mine_test",timeoutTicks=360)
  public static void runners_cross_open_doors_at_every_facing_hinge_and_direction(GameTestHelper h) {
    var level=h.getLevel();var crossings=new ArrayList<Crossing>();int index=0;
    for(Direction facing:Direction.Plane.HORIZONTAL)for(DoorHingeSide hinge:DoorHingeSide.values())for(int sign:new int[]{-1,1}) {
      BlockPos door=new BlockPos(9400+(index++%4)*16,120,9400+(index/4)*16);
      for(int x=(door.getX()-6)>>4;x<=(door.getX()+6)>>4;x++)
        for(int z=(door.getZ()-6)>>4;z<=(door.getZ()+6)>>4;z++)level.setChunkForced(x,z,true);
      for(var p:BlockPos.betweenClosed(door.offset(-6,-1,-6),door.offset(6,2,6)))
        level.setBlock(p,p.getY()==119?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),18);
      Direction across=facing.getClockWise();
      for(int side=-6;side<=6;side++)for(int y=0;y<3;y++)
        level.setBlock(door.relative(across,side).above(y),Blocks.STONE.defaultBlockState(),18);
      var state=Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING,facing)
          .setValue(DoorBlock.HINGE,hinge).setValue(DoorBlock.OPEN,true);
      level.setBlock(door,state,18);level.setBlock(door.above(),state.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER),18);
      var worker=Automatons.LUMBERTON.get().create(level);worker.owner=UUID.randomUUID();worker.setJob(WorkerJob.RUNNERTON);
      worker.speed.set(1);worker.setPos(Vec3.atBottomCenterOf(door).add(Vec3.atLowerCornerOf(facing.getNormal()).scale(sign*1.3)));
      worker.setOnGround(true);
      BlockPos target=door.relative(facing,-sign*4);
      h.assertTrue(worker.getNavigation().moveTo(worker.getNavigation().createPath(target,0),1),"No doorway route");
      crossings.add(new Crossing(worker,target,facing+"/"+hinge+"/"+sign));
    }
    h.onEachTick(()->{
      var unfinished=new ArrayList<String>();
      for(var crossing:crossings) {
        var w=crossing.worker;var goal=Vec3.atBottomCenterOf(crossing.target);
        if(w.position().distanceToSqr(goal)<.64)continue;
        w.tickCount++;w.doors.tick();
        if(w.getNavigation().isDone())w.getNavigation().moveTo(w.getNavigation().createPath(crossing.target,0),1);
        w.getNavigation().tick();w.getMoveControl().tick();w.travel(new Vec3(w.xxa,w.yya,w.zza));
        var path=w.getNavigation().getPath();
        unfinished.add(crossing.label+" pos="+w.position()+" next="+(path==null||path.isDone()?null:path.getNextNodePos()));
      }
      if(unfinished.isEmpty())h.succeed();
      else if(h.getTick()==300)h.fail("Door crossings stalled: "+unfinished);
    });
  }
}
