package dev.automatons;

import dev.luminancy.SourceReserves;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Paid dirt placements between existing ground and the underside of the planned floor. */
final class BuildingFoundation {
  private record Gap(BlockPos bottom, int topY) {
    int size() {
      return topY - bottom.getY() + 1;
    }
  }

  private final BuildingProject project;
  private final ArrayDeque<Gap> gaps = new ArrayDeque<>();
  private BlockPos anchor;
  private Direction front;
  private boolean surveyed;
  private int remaining;
  private int placed;
  private long nextCheck;

  BuildingFoundation(BuildingProject project) {
    this.project = project;
  }

  int total(ServerLevel level) {
    return remaining(level) + placed;
  }

  private Collection<BlockPos> foundationTops(ServerLevel level) {
    if (project.purpose == WorksitePurpose.BRIDGE || project.purpose == WorksitePurpose.UNCONFIGURED)
      return List.of();
    var template = project.template(level);
    var layout = new SiteLayout(project, level);
    var columns = new LinkedHashMap<Long, BlockPos>();
    for (var cell : template.cells) {
      if (cell.local().getY() >= template.anchor.getY() || cell.state().isAir()
          || cell.state().is(Blocks.LADDER) || !cell.state().getFluidState().isEmpty()) continue;
      var top = template.world(project.anchor, project.front, cell.local()).below();
      columns.merge(TownPaths.column(top), top, (a, b) -> a.getY() < b.getY() ? a : b);
    }
    if (project.purpose == WorksitePurpose.QUARRY) {
      // Inside the rim, natural ground supplies the floor at one below walking height.
      var pit = layout.quarry();
      for (int x = (int) pit.minX; x < pit.maxX; x++) {
        for (int z = (int) pit.minZ; z < pit.maxZ; z++) {
          var top = new BlockPos(x, (int) pit.minY - 1, z);
          columns.putIfAbsent(TownPaths.column(top), top);
        }
      }
      if (template.worksite().has("elevator")) {
        for (var p : new QuarryElevatorLayout(project, level).floor) columns.remove(TownPaths.column(p));
      } else {
        columns.remove(TownPaths.column(layout.shaft()));
      }
    }
    if (template.worksite().has("source_water_required")) {
      var bounds = template.worksite().getAsJsonObject("source_water_required").getAsJsonArray("bounds_inclusive");
      var water = new AABB(layout.logical(BuildingTemplate.point(bounds.get(0))))
          .minmax(new AABB(layout.logical(BuildingTemplate.point(bounds.get(1)))));
      columns.values().removeIf(p -> PathRules.xz(water, p));
    }
    return columns.values();
  }

  private static boolean fillable(BlockState state) {
    return state.isAir() || state.canBeReplaced() && state.getFluidState().isEmpty()
        && !state.hasBlockEntity() && (PathRules.small(state) || state.is(Blocks.SNOW));
  }

  private static boolean supports(ServerLevel level, BlockPos pos) {
    var state = level.getBlockState(pos);
    return state.getFluidState().isEmpty() && state.isFaceSturdy(level, pos, Direction.UP);
  }

  private void add(Gap gap) {
    gaps.addLast(gap);
    remaining += gap.size();
  }

  private void survey(ServerLevel level) {
    var tops = foundationTops(level);
    // Existing, unfinished saves enter here too. Persist the survey only once it is complete.
    if (tops.stream().anyMatch(p -> !level.hasChunkAt(p))) return;
    for (var top : tops) {
      var pos = top.mutable();
      while (pos.getY() >= level.getMinBuildHeight() && fillable(level.getBlockState(pos))) pos.move(Direction.DOWN);
      if (pos.getY() < top.getY() && pos.getY() >= level.getMinBuildHeight() && supports(level, pos))
        add(new Gap(pos.above(), top.getY()));
    }
    surveyed = true;
    WorldData.get(level).setDirty();
  }

  /** Credit ground supplied by the player, including when the crew has run out of dirt. */
  private void checkPending(ServerLevel level) {
    int before = remaining;
    int columns = gaps.size();
    for (int i = 0; i < columns; i++) {
      var gap = gaps.removeFirst();
      if (!level.hasChunkAt(gap.bottom())) {
        gaps.addLast(gap);
        continue;
      }
      remaining -= gap.size();
      var pos = gap.bottom().mutable();
      boolean supported = supports(level, pos.below());
      BlockPos start = null;
      for (; pos.getY() <= gap.topY(); pos.move(Direction.UP)) {
        if (fillable(level.getBlockState(pos))) {
          if (supported && start == null) start = pos.immutable();
        } else {
          if (start != null) add(new Gap(start, pos.getY() - 1));
          start = null;
          supported = supports(level, pos);
        }
      }
      if (start != null) add(new Gap(start, gap.topY()));
    }
    if (remaining != before) WorldData.get(level).setDirty();
  }

  void ensureSurvey(ServerLevel level) {
    if (project.ready || project.elevatorUpgrade) return;
    if (!project.anchor.equals(anchor) || project.front != front) {
      anchor = project.anchor;
      front = project.front;
      gaps.clear();
      remaining = placed = 0;
      surveyed = false;
      nextCheck = Long.MIN_VALUE;
    }
    if (!surveyed && level.getGameTime() >= nextCheck) {
      survey(level);
      nextCheck = level.getGameTime() + 20;
    }
  }

  int remaining(ServerLevel level) {
    if (project.ready || project.elevatorUpgrade) return 0;
    ensureSurvey(level);
    if (surveyed && remaining > 0 && level.getGameTime() >= nextCheck) {
      checkPending(level);
      nextCheck = level.getGameTime() + 20;
    }
    return remaining;
  }

  boolean complete(ServerLevel level) {
    return remaining(level) == 0 && surveyed;
  }

  void fill(Lumberton worker, Station station) {
    var level = (ServerLevel) worker.level();
    var gap = gaps.getFirst();
    var pos = gap.bottom();
    if (!level.hasChunkAt(pos)) {
      worker.state("Waiting for foundation chunks");
      return;
    }
    var before = level.getBlockState(pos);
    if (!fillable(before) || !supports(level, pos.below())) {
      nextCheck = Long.MIN_VALUE;
      return;
    }
    if (!project.approachWork(worker, pos, "Filling foundation with dirt")
        || !project.actionReady(worker) || !project.validate(worker, station)) return;
    var data = WorldData.get(level);
    if (!project.workAllowed(level, pos) || !before.isAir() && (data.placedBlocks.contains(pos.asLong())
        || SourceReserves.get(level).isPlacedPlant(pos.asLong()) || MiningRules.breakPermission(worker, pos, before) < 0)) {
      project.blocked(worker, pos, "Foundation protected", "Allow construction at this position.");
      return;
    }
    if (!MiningRules.place(worker, pos, Blocks.DIRT.defaultBlockState())) {
      worker.state("Waiting for safe foundation placement");
      return;
    }
    BuildingProject.consume(worker, Items.DIRT, 1);
    worker.wear(1);
    worker.swing(InteractionHand.MAIN_HAND);
    project.worked(worker);
    gaps.removeFirst();
    if (pos.getY() < gap.topY()) gaps.addFirst(new Gap(pos.above(), gap.topY()));
    remaining--;
    placed++;
    data.setDirty();
  }

  void save(CompoundTag projectTag) {
    if (!surveyed) return;
    var tag = new CompoundTag();
    tag.putLong("Anchor", anchor.asLong());
    tag.putInt("Front", front.get2DDataValue());
    tag.putInt("Placed", placed);
    var pending = new ListTag();
    for (var gap : gaps) {
      var entry = new CompoundTag();
      entry.putLong("Bottom", gap.bottom().asLong());
      entry.putInt("TopY", gap.topY());
      pending.add(entry);
    }
    tag.put("Pending", pending);
    projectTag.put("Foundation", tag);
  }

  void load(CompoundTag projectTag) {
    if (!projectTag.contains("Foundation", Tag.TAG_COMPOUND)) return;
    var tag = projectTag.getCompound("Foundation");
    anchor = BlockPos.of(tag.getLong("Anchor"));
    front = Direction.from2DDataValue(tag.getInt("Front"));
    placed = tag.getInt("Placed");
    for (var value : tag.getList("Pending", Tag.TAG_COMPOUND)) {
      var entry = (CompoundTag) value;
      add(new Gap(BlockPos.of(entry.getLong("Bottom")), entry.getInt("TopY")));
    }
    surveyed = true;
  }
}
