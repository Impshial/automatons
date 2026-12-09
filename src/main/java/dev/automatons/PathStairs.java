package dev.automatons;

import java.util.List;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

/** Saved stair states are shared by construction, route use and repair. */
final class PathStairs {
  /** Both lanes must cross the ledge together, with a landing beyond the high tread. */
  static boolean aligned(List<TownPaths.Step> steps, int i) {
    var a = steps.get(i - 1);
    var b = steps.get(i);
    int rise = b.feet.getY() - a.feet.getY();
    if (rise == 0) return true;
    var high = rise > 0 ? b : a;
    var low = rise > 0 ? a : b;
    int dx = high.feet.getX() - low.feet.getX();
    int dz = high.feet.getZ() - low.feet.getZ();
    Direction uphill = Direction.fromDelta(dx, 0, dz);
    if (Math.abs(rise) != 1 || uphill == null || high.side != low.side
        || high.width != low.width || high.side.getAxis() == uphill.getAxis()) return false;
    int onward = Integer.signum(rise);
    for (int j = rise > 0 ? i + 1 : i - 2; j >= 0 && j < steps.size(); j += onward) {
      var landing = steps.get(j);
      if (landing.feet.equals(high.feet)) {
        if (landing.side != high.side) return false;
        continue;
      }
      return landing.feet.getX() == high.feet.getX() + dx
          && landing.feet.getZ() == high.feet.getZ() + dz
          && landing.feet.getY() >= high.feet.getY();
    }
    return true;
  }

  static int misaligned(List<TownPaths.Step> steps) {
    for (int i = 1; i < steps.size(); i++) if (!aligned(steps, i)) return i;
    return -1;
  }

  static boolean plan(ServerLevel level,List<TownPaths.Step> steps) {
    return conflict(level,steps)<0;
  }
  static int conflict(ServerLevel level,List<TownPaths.Step> steps) {
    int bad = misaligned(steps);
    if (bad >= 0) return bad;
    for(int i=1;i<steps.size();i++) {
      var previous=steps.get(i-1);var next=steps.get(i);
      int rise=next.feet.getY()-previous.feet.getY();
      if(rise==0)continue;
      if(Math.abs(rise)!=1)return i;
      Direction travel=Direction.fromDelta(Integer.signum(next.feet.getX()-previous.feet.getX()),0,
          Integer.signum(next.feet.getZ()-previous.feet.getZ()));
      if(travel==null)return i;
      var upper=rise>0?next:previous;
      Direction facing=rise>0?travel:travel.getOpposite();
      if(upper.stair!=null && upper.stair.getValue(StairBlock.FACING)!=facing)return i;
      BlockState old=level.getBlockState(upper.feet.below());
      Block block=Blocks.COBBLESTONE_STAIRS;
      if(upper.bridge)block=Blocks.OAK_STAIRS;
      else if(old.is(BlockTags.PLANKS)) {
        var name=BuiltInRegistries.BLOCK.getKey(old.getBlock());
        var matching=BuiltInRegistries.BLOCK.get(new ResourceLocation(name.getNamespace(),name.getPath().replace("_planks","_stairs")));
        if(matching instanceof StairBlock)block=matching;
      } else if(old.getBlock() instanceof StairBlock)block=old.getBlock();
      upper.stair=block.defaultBlockState().setValue(StairBlock.FACING,facing)
          .setValue(StairBlock.HALF,Half.BOTTOM).setValue(StairBlock.SHAPE,StairsShape.STRAIGHT);
    }
    return -1;
  }
  static boolean matches(BlockState actual,BlockState expected) {
    return actual.getBlock()==expected.getBlock() && actual.getValue(StairBlock.FACING)==expected.getValue(StairBlock.FACING)
        && actual.getValue(StairBlock.HALF)==Half.BOTTOM && !actual.getValue(StairBlock.WATERLOGGED);
  }
}
