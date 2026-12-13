package dev.automatons;

import dev.luminancy.SourceReserves;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;

/** Idle Landscapers look through loaded surface columns, then walk to a specific wild flower. */
final class FlowerForaging {
  private BlockPos home, target;
  private List<ChunkPos> chunks = List.of();
  private int chunkIndex;
  private long nextScan;
  private final Map<BlockPos, Long> skipped = new HashMap<>();

  void cancel() {
    target = null;
  }

  boolean tick(Lumberton worker) {
    var level = (ServerLevel) worker.level();
    long now = level.getGameTime();
    if (worker.home == null) return false;
    if (!worker.home.equals(home)) {
      home = worker.home;
      target = null;
      chunkIndex = 0;
      skipped.clear();
      var current = worker.blockPosition();
      chunks =
          ChunkPos.rangeClosed(new ChunkPos(home), (PedestalNetworks.RADIUS + 15) / 16)
              .sorted(
                  Comparator.comparingLong(
                      c -> PedestalNetworks.horizontal(current, c.getMiddleBlockPosition(0))))
              .toList();
    }
    if (target == null) {
      if (now < nextScan) return false;
      nextScan = now + 5;
      skipped.values().removeIf(expiry -> expiry <= now);
      var area = chunks.get(chunkIndex++);
      chunkIndex %= chunks.size();
      var chunk = level.getChunkSource().getChunkNow(area.x, area.z);
      if (chunk == null) return false;
      PathRules rules = null;
      double nearest = Double.MAX_VALUE;
      for (int x = area.getMinBlockX(); x <= area.getMaxBlockX(); x++)
        for (int z = area.getMinBlockZ(); z <= area.getMaxBlockZ(); z++) {
          var at =
              new BlockPos(
                  x, chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) + 1, z);
          if (!FlowerPlanting.flower(level.getBlockState(at)) || skipped.containsKey(at)) continue;
          if (rules == null) rules = new PathRules(level, worker.owner, worker.homeId);
          double distance = worker.blockPosition().distSqr(at);
          if (distance < nearest && wild(worker, level, at, rules)) {
            nearest = distance;
            target = at;
          }
        }
      if (target == null) return false;
    }
    if (!level.hasChunkAt(target) || !FlowerPlanting.flower(level.getBlockState(target))) {
      target = null;
      return false;
    }
    if (worker.travelStalled(target) && !worker.pathDeferred && !worker.inReach(target)) {
      skipped.put(target, now + 1200);
      target = null;
      worker.resetWorkPath();
      return false;
    }
    if (!worker.travelTo(target, "Walking to wildflowers", "Picking wildflowers")) return true;
    if (!wild(worker, level, target, new PathRules(level, worker.owner, worker.homeId))
        || !OpportunisticFlowers.collectAt(worker, target)) skipped.put(target, now + 1200);
    else chunkIndex = Math.floorMod(chunkIndex - 1, chunks.size());
    target = null;
    return true;
  }

  private boolean wild(Lumberton worker, ServerLevel level, BlockPos at, PathRules rules) {
    var state = level.getBlockState(at);
    var flower = new ItemStack(state.getBlock().asItem());
    var paths = TownPaths.get(level);
    if (!PedestalNetworks.contains(home, at)
        || !Landscaping.decoration(flower)
        || !Storage.accepts(worker.cargo, flower)
        || state.hasProperty(DoublePlantBlock.HALF)
            && state.getValue(DoublePlantBlock.HALF) == DoubleBlockHalf.UPPER
        || !rules.outsideAreas(at)
        || paths.reserved(at)
        || paths.flowerBorders(worker.homeId).contains(at)) return false;
    var data = WorldData.get(level);
    for (int i = 0; i < (state.getBlock() instanceof DoublePlantBlock ? 2 : 1); i++) {
      var cell = at.above(i);
      if (SourceReserves.get(level).isPlacedPlant(cell.asLong())
          || data.placedBlocks.contains(cell.asLong())
          || paths.decorations.containsKey(cell.asLong())
          || !Permissions.allowed(level, cell, worker.owner, Permissions.Action.CUT)) return false;
    }
    return true;
  }
}
