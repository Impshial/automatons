package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** All lift geometry is authored in the same logical coordinate system as the quarry. */
public final class QuarryElevatorLayout {
  public final List<BlockPos> floor, seats, upper, lower, gates;
  public final net.minecraft.core.Direction facing;
  public final AABB deck;
  public final int top;

  public QuarryElevatorLayout(BuildingProject project, ServerLevel level) {
    var data = project.template(level).worksite().getAsJsonObject("elevator");
    var layout = new SiteLayout(project, level);
    java.util.function.Function<String, List<BlockPos>> points =
        key -> {
          List<BlockPos> result = new ArrayList<>();
          for (var value : data.getAsJsonArray(key))
            result.add(layout.logical(BuildingTemplate.point(value)));
          return List.copyOf(result);
        };
    floor = points.apply("platform");
    seats = points.apply("seats");
    upper = points.apply("upper_wait");
    lower = points.apply("lower_wait");
    gates = points.apply("gates");
    facing =
        project
            .template(level)
            .rotationFor(project.front)
            .rotate(net.minecraft.core.Direction.SOUTH);
    top = floor.get(0).getY();
    AABB bounds = new AABB(floor.get(0));
    for (BlockPos cell : floor) bounds = bounds.minmax(new AABB(cell));
    deck = bounds;
  }

  public boolean column(BlockPos pos) {
    return floor.stream().anyMatch(p -> p.getX() == pos.getX() && p.getZ() == pos.getZ());
  }

  public Vec3 center(double y) {
    return new Vec3((deck.minX + deck.maxX) / 2, y, (deck.minZ + deck.maxZ) / 2);
  }

  public AABB box(double y) {
    return deck.move(0, y - top, 0);
  }

  public List<BlockPos> landing(boolean atUpper, int floorY) {
    return (atUpper ? upper : lower).stream().map(p -> p.atY(floorY + 1)).toList();
  }

  /** Actual supported entrance positions; excavation may leave them one layer apart. */
  public List<BlockPos> lowerLandings(ServerLevel level, QuarryPlan quarry) {
    List<BlockPos> result = new ArrayList<>();
    for (BlockPos approach : lower.subList(0, 2)) {
      int surface = Integer.MIN_VALUE;
      for (int y = top; y >= Math.max(level.getMinBuildHeight(), quarry.y() - 2); y--) {
        BlockPos block = approach.atY(y);
        if (!level.hasChunkAt(block)) return List.of();
        if (MiningRules.supported(level, block.above())
            && level.getBlockState(block.above()).getCollisionShape(level, block.above()).isEmpty()
            && level
                .getBlockState(block.above(2))
                .getCollisionShape(level, block.above(2))
                .isEmpty()) {
          surface = y;
          break;
        }
      }
      if (surface == Integer.MIN_VALUE) return List.of();
      result.add(approach.atY(surface + 1));
    }
    return result;
  }

  /** Lower the remaining entrance block with the well, rather than stranding the lower lane. */
  public int lowerFloor(ServerLevel level, QuarryPlan quarry) {
    return lowerLandings(level, quarry).stream()
        .mapToInt(p -> p.getY() - 1)
        .min()
        .orElse(Integer.MIN_VALUE);
  }
}
