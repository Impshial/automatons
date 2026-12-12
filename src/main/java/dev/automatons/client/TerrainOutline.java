package dev.automatons.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.automatons.PedestalNetworks;
import dev.automatons.Station;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraftforge.common.IPlantable;

/** A clockwise walk along the exposed edges of the blocks inside a range. */
final class TerrainOutline {
  final Level level;
  final BlockPos center;
  private final UUID identity;
  private final boolean pedestal;
  private final List<Edge> edges = new ArrayList<>();
  private int radius = -1, cursor;
  private long nextScan;

  TerrainOutline(Station station) {
    level = station.getLevel();
    center = station.getBlockPos();
    identity = station.identity;
    pedestal = !station.isTotem();
    setRadius(pedestal ? PedestalNetworks.RADIUS : station.workRange());
  }

  // The server supplies the network center even when the Pedestal chunk is outside view distance.
  TerrainOutline(Level level, BlockPos center) {
    this.level = level;
    this.center = center;
    identity = null;
    pedestal = true;
    setRadius(PedestalNetworks.RADIUS);
  }

  boolean matches(Station station) {
    return station != null && station.getLevel() == level && center.equals(station.getBlockPos())
        && identity.equals(station.identity) && pedestal == !station.isTotem();
  }

  boolean valid(Level current) {
    if (current != level) return false;
    if (identity != null && level.hasChunkAt(center)) {
      if (!(level.getBlockEntity(center) instanceof Station station) || !matches(station)) return false;
      if (!pedestal && !RangeOverlay.available(station)) return false;
    }
    return true;
  }

  boolean refresh(Level current) {
    if (!valid(current)) return false;
    if (!pedestal && level.hasChunkAt(center) && level.getBlockEntity(center) instanceof Station station)
      setRadius(station.workRange());
    long now = level.getGameTime();
    if (now >= nextScan) {
      int stop = Math.min(cursor + 64, edges.size());
      while (cursor < stop) edges.get(cursor++).sample(level);
      nextScan = now + 1;
      if (cursor == edges.size()) {
        cursor = 0;
        nextScan = now + 10;
      }
    }
    return true;
  }

  private boolean contains(BlockPos cell) {
    if (pedestal) return PedestalNetworks.contains(center, cell);
    return Math.abs(cell.getX() - center.getX()) <= radius && Math.abs(cell.getZ() - center.getZ()) <= radius;
  }

  private void setRadius(int value) {
    if (radius == value) return;
    radius = value;
    edges.clear();
    cursor = 0;
    nextScan = Long.MIN_VALUE;
    var chunk = new net.minecraft.world.level.ChunkPos(center);
    BlockPos start = pedestal ? new BlockPos(chunk.getMinBlockX() - radius, center.getY(),
        chunk.getMinBlockZ() - radius) : center.north(radius);
    BlockPos cell = start;
    Direction outside = Direction.NORTH;
    do {
      edges.add(new Edge(cell, outside));
      Direction forward = outside.getClockWise();
      BlockPos ahead = cell.relative(forward);
      if (!contains(ahead)) {
        outside = forward;
      } else if (contains(ahead.relative(outside))) {
        cell = ahead.relative(outside);
        outside = outside.getCounterClockWise();
      } else {
        cell = ahead;
      }
    } while (!cell.equals(start) || outside != Direction.NORTH);
  }

  private static boolean vegetation(BlockState state) {
    Block b = state.getBlock();
    return state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.is(BlockTags.CROPS)
        || state.is(BlockTags.SAPLINGS) || state.is(BlockTags.FLOWERS) || state.is(BlockTags.WART_BLOCKS)
        || b instanceof IPlantable || b instanceof BushBlock || b instanceof GrowingPlantBlock
        || b instanceof HugeMushroomBlock || b instanceof BigDripleafBlock || b instanceof BigDripleafStemBlock
        || b instanceof CactusBlock || b instanceof BambooStalkBlock || b instanceof CocoaBlock
        || b instanceof ChorusPlantBlock || b instanceof ChorusFlowerBlock || b instanceof VineBlock
        || b == Blocks.MANGROVE_ROOTS || b == Blocks.SHROOMLIGHT || b == Blocks.MOSS_CARPET
        || b == Blocks.MELON || b == Blocks.PUMPKIN;
  }

  private static final int SAMPLES = 16;

  static final class Edge {
    final BlockPos cell;
    final int x, z, dx, dz;
    final Direction outside;
    final double[] heights = new double[SAMPLES], ends = new double[SAMPLES];

    Edge(BlockPos cell, Direction outside) {
      this.cell = cell;
      this.outside = outside;
      x = cell.getX() + (outside == Direction.EAST || outside == Direction.SOUTH ? 1 : 0);
      z = cell.getZ() + (outside == Direction.SOUTH || outside == Direction.WEST ? 1 : 0);
      Direction forward = outside.getClockWise();
      dx = forward.getStepX();
      dz = forward.getStepZ();
      Arrays.fill(heights, Double.NaN);
      Arrays.fill(ends, Double.NaN);
    }

    void sample(Level level) {
      Arrays.fill(heights, Double.NaN);
      Arrays.fill(ends, Double.NaN);
      var chunk = level.getChunk(cell.getX() >> 4, cell.getZ() >> 4, ChunkStatus.FULL, false);
      if (chunk == null) return;
      var pos = cell.mutable();
      int missing = SAMPLES;
      int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, cell.getX(), cell.getZ());
      for (int y = top; missing > 0 && y >= level.getMinBuildHeight(); y--) {
        pos.setY(y);
        BlockState state = chunk.getBlockState(pos);
        if (state.isAir()) continue;
        var shape = vegetation(state) ? Shapes.empty() : state.getCollisionShape(level, pos);
        var fluid = state.getFluidState();
        if (shape.isEmpty() && fluid.isEmpty()) continue;
        if (missing == SAMPLES && shape == Shapes.block()) {
          Arrays.fill(heights, y + 1);
          Arrays.fill(ends, y + 1);
          break;
        }
        double startFluid = Double.NEGATIVE_INFINITY, endFluid = Double.NEGATIVE_INFINITY;
        if (!fluid.isEmpty()) {
          var type = fluid.getType();
          var forward = outside.getClockWise();
          startFluid = cornerHeight(level, pos, type, outside, forward.getOpposite());
          endFluid = cornerHeight(level, pos, type, outside, forward);
        }
        for (int i = 0; i < SAMPLES; i++) {
          if (!Double.isNaN(heights[i])) continue;
          double t = (i + .5) / SAMPLES;
          double localX = Math.max(.001, Math.min(.999, x - cell.getX() + dx * t));
          double localZ = Math.max(.001, Math.min(.999, z - cell.getZ() + dz * t));
          // VoxelShape takes the other axes in cyclic order (Z, X for height).
          double surface = shape.max(Direction.Axis.Y, localZ, localX);
          double start = surface, end = surface;
          if (!fluid.isEmpty()) {
            start = Math.max(start, startFluid + (endFluid - startFluid) * i / SAMPLES);
            end = Math.max(end, startFluid + (endFluid - startFluid) * (i + 1) / SAMPLES);
          }
          if (Double.isFinite(start)) {
            heights[i] = y + start;
            ends[i] = y + end;
            missing--;
          }
        }
      }
    }
  }

  // The liquid renderer shares each surface corner with the three neighboring cells.
  static double cornerHeight(Level level, BlockPos pos, Fluid type, Direction side, Direction across) {
    double center = liquidHeight(level, pos, type);
    double a = liquidHeight(level, pos.relative(side), type);
    double b = liquidHeight(level, pos.relative(across), type);
    if (center >= 1 || a >= 1 || b >= 1) return 1;
    double diagonal = a > 0 || b > 0 ? liquidHeight(level, pos.relative(side).relative(across), type) : -1;
    if (diagonal >= 1) return 1;
    double sum = 0, weights = 0;
    for (double value : new double[]{center, a, b, diagonal}) {
      if (value < 0) continue;
      int weight = value >= .8 ? 10 : 1;
      sum += value * weight;
      weights += weight;
    }
    return sum / weights;
  }

  private static double liquidHeight(Level level, BlockPos pos, Fluid fluid) {
    if (!level.hasChunkAt(pos)) return -1;
    var state = level.getBlockState(pos);
    var here = state.getFluidState();
    if (fluid.isSame(here.getType())) return here.getHeight(level, pos);
    return state.isSolid() ? -1 : 0;
  }

  void draw(PoseStack.Pose pose, VertexConsumer vertices, Vec3 camera) {
    Edge last = edges.get(edges.size() - 1);
    double previous = level.hasChunkAt(last.cell) ? last.ends[SAMPLES - 1] : Double.NaN;
    for (Edge edge : edges) {
      if (!level.hasChunkAt(edge.cell)) {
        previous = Double.NaN;
        continue;
      }
      for (int start = 0, end; start < SAMPLES; start = end) {
        double height = edge.heights[start];
        end = start + 1;
        while (end < SAMPLES && Double.compare(edge.ends[end - 1], height) == 0
            && Double.compare(edge.heights[end], height) == 0 && Double.compare(edge.ends[end], height) == 0) end++;
        if (Double.isFinite(height)) {
          double x = edge.x - camera.x + edge.dx * start / (double) SAMPLES;
          double z = edge.z - camera.z + edge.dz * start / (double) SAMPLES;
          double y = height - camera.y + .012;
          if (Double.isFinite(previous) && previous != height)
            line(pose, vertices, x, previous - camera.y + .012, z, 0, height - previous, 0);
          double length = (end - start) / (double) SAMPLES;
          line(pose, vertices, x, y, z, edge.dx * length, edge.ends[end - 1] - height, edge.dz * length);
        }
        previous = edge.ends[end - 1];
      }
    }
  }

  private static void line(PoseStack.Pose pose, VertexConsumer out, double x, double y, double z,
      double dx, double dy, double dz) {
    double length = Math.sqrt(dx * dx + dy * dy + dz * dz);
    float nx = (float)(dx / length), ny = (float)(dy / length), nz = (float)(dz / length);
    out.vertex(pose.pose(), (float)x, (float)y, (float)z).color(255, 255, 0, 255)
        .normal(pose.normal(), nx, ny, nz).endVertex();
    out.vertex(pose.pose(), (float)(x + dx), (float)(y + dy), (float)(z + dz)).color(255, 255, 0, 255)
        .normal(pose.normal(), nx, ny, nz).endVertex();
  }
}
