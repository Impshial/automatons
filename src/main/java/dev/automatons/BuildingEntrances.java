package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** Entrances carry their own facing; a side door does not face the Totem's main orientation. */
public final class BuildingEntrances {
  public record Entrance(BlockPos door, Direction outward, boolean settlement) {
    public BlockPos outside() { return door.relative(outward); }
  }
  public static List<Entrance> of(BuildingProject project, ServerLevel level) {
    if(project.bridge!=null)return List.of(new Entrance(project.bridge.start,project.bridge.direction.getOpposite(),true),
        new Entrance(project.bridge.end,project.bridge.direction,true));
    var t = project.template(level);
    List<Entrance> result = new ArrayList<>();
    if (t.worksite().has("entrances")) {
      for (var entry : t.worksite().getAsJsonArray("entrances")) {
        var e = entry.getAsJsonObject();
        BlockPos door = t.feature(project.anchor, project.front, e.get("feature").getAsString(), project.anchor);
        Direction face = t.rotationFor(project.front).rotate(Direction.byName(e.get("outward").getAsString()));
        result.add(new Entrance(door, face, e.get("role").getAsString().equals("settlement")));
      }
    } else for (var cell : t.cells) {
      if (cell.state().getBlock() instanceof DoorBlock && cell.state().getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER)
        result.add(new Entrance(t.world(project.anchor, project.front, cell.local()),
            t.rotationFor(project.front).rotate(cell.state().getValue(DoorBlock.FACING)), true));
    }
    if (result.isEmpty()) result.add(new Entrance(project.entrance(level), project.front, true));
    return result;
  }
  public static Entrance settlement(BuildingProject project, ServerLevel level) {
    return of(project, level).stream().filter(Entrance::settlement).findFirst().orElseThrow();
  }
  /** Start a Hall path on the two cells directly outside the selected double door. */
  static TownPaths.Step hallThreshold(BuildingProject hall, ServerLevel level, boolean rear) {
    var entrances = of(hall, level);
    var primary = hall.entrance(level);
    var front = entrances.stream().filter(e -> e.door().equals(primary)).findFirst().orElse(entrances.get(0)).outward();
    var outward = rear ? front.getOpposite() : front;
    var side = outward.getClockWise();
    for (var leaf : entrances) {
      if (leaf.outward() == outward && entrances.stream().anyMatch(mate ->
          mate.outward() == outward && mate.door().equals(leaf.door().relative(side))))
        return new TownPaths.Step(leaf.outside(), side, false);
    }
    return entrances.stream().filter(e -> e.outward() == outward).findFirst()
        .map(e -> new TownPaths.Step(e.outside(), side, false)).orElse(null);
  }
  /** Exit the complete footprint through the land-facing door, including courtyards. */
  public static BlockPos exitWaypoint(BuildingProject project, ServerLevel level) {
    Entrance entrance = settlement(project, level);
    BlockPos outside = entrance.door().relative(entrance.outward(), 3);
    if (!project.contains(level, outside)) return outside;
    var bounds = project.bounds(level);
    return switch (entrance.outward()) {
      case NORTH -> new BlockPos(outside.getX(), outside.getY(), (int) bounds.minZ - 2);
      case SOUTH -> new BlockPos(outside.getX(), outside.getY(), (int) bounds.maxZ + 1);
      case WEST -> new BlockPos((int) bounds.minX - 2, outside.getY(), outside.getZ());
      default -> new BlockPos((int) bounds.maxX + 1, outside.getY(), outside.getZ());
    };
  }
}
