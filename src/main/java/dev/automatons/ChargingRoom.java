package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** Find enclosed horizontal room slices in the authored template with all doors closed. */
final class ChargingRoom {
  static Set<BlockPos> cells(BuildingTemplate t, WorksitePurpose purpose) {
    if (purpose == WorksitePurpose.BRIDGE || purpose == WorksitePurpose.MINE) return Set.of();
    int width = t.size.getX(), height = t.size.getY(), depth = t.size.getZ();
    var solid = new HashSet<BlockPos>();
    var walls = new HashSet<BlockPos>();
    for (var cell : t.cells) {
      BlockState s = cell.state();
      if (s.isAir()) continue;
      if (s.isSolid() || s.getBlock() instanceof SlabBlock || s.getBlock() instanceof StairBlock)
        solid.add(cell.local());
      if (s.is(BlockTags.DOORS)
          || s.getBlock() instanceof IronBarsBlock
          || solid.contains(cell.local()) && !s.is(BlockTags.FENCES) && !s.is(BlockTags.WALLS))
        walls.add(cell.local());
    }
    walls.add(t.anchor);
    var result = new HashSet<BlockPos>();
    for (int y = 1; y < height - 1; y++) {
      var exterior = new HashSet<BlockPos>();
      var queue = new ArrayDeque<BlockPos>();
      for (int x = 0; x < width; x++) {
        queue.add(new BlockPos(x, y, 0));
        queue.add(new BlockPos(x, y, depth - 1));
      }
      for (int z = 1; z < depth - 1; z++) {
        queue.add(new BlockPos(0, y, z));
        queue.add(new BlockPos(width - 1, y, z));
      }
      while (!queue.isEmpty()) {
        var p = queue.removeFirst();
        if (p.getX() < 0
            || p.getX() >= width
            || p.getZ() < 0
            || p.getZ() >= depth
            || walls.contains(p)
            || !exterior.add(p)) continue;
        for (Direction dir : Direction.Plane.HORIZONTAL) queue.add(p.relative(dir));
      }
      for (int x = 1; x < width - 1; x++)
        for (int z = 1; z < depth - 1; z++) {
          var p = new BlockPos(x, y, z);
          // The authored Ranch barn shares one open side with the pen.
          boolean barn = purpose == WorksitePurpose.RANCH && x <= 5 && z >= 5 && z <= 11 && y <= 3;
          if (walls.contains(p) || exterior.contains(p) && !barn) continue;
          boolean roof = false, floor = false;
          for (int dy = y + 1; dy < height && !roof; dy++)
            roof = solid.contains(new BlockPos(x, dy, z));
          for (int dy = y - 1; dy >= 0 && !floor; dy--)
            floor = solid.contains(new BlockPos(x, dy, z));
          if (roof && floor) result.add(p);
        }
    }
    return Set.copyOf(result);
  }
}
