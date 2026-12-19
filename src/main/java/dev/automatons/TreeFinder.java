package dev.automatons;

import dev.luminancy.NaturalTrees;
import dev.luminancy.SourceReserves;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

public final class TreeFinder {
  public record Tree(
      BlockPos root,
      List<BlockPos> logs,
      List<BlockPos> leaves,
      int baseCount,
      int minX,
      int maxX,
      int minZ,
      int maxZ) {
    public Tree(BlockPos root, List<BlockPos> logs, List<BlockPos> leaves, int baseCount) {
      this(
          root,
          logs,
          leaves,
          baseCount,
          logs.stream().mapToInt(BlockPos::getX).min().orElse(root.getX()) - 1,
          logs.stream().mapToInt(BlockPos::getX).max().orElse(root.getX()) + 1,
          logs.stream().mapToInt(BlockPos::getZ).min().orElse(root.getZ()) - 1,
          logs.stream().mapToInt(BlockPos::getZ).max().orElse(root.getZ()) + 1);
    }

    public double centerX() {
      return root.getX() + (baseCount == 4 ? 1 : .5);
    }

    public double centerZ() {
      return root.getZ() + (baseCount == 4 ? 1 : .5);
    }

    public double distanceFrom(Station s) {
      double x = centerX() - s.getBlockPos().getX() - .5,
          z = centerZ() - s.getBlockPos().getZ() - .5;
      return x * x + z * z;
    }
  }

  public record Result(Tree tree, String reason, BlockPos blocker) {
    public Result(Tree tree, String reason) {
      this(tree, reason, null);
    }
  }

  public record Landing(
      List<BlockPos> targets, Set<BlockPos> sweep, Direction direction, boolean segmented) {
    public Landing(List<BlockPos> targets, Set<BlockPos> sweep, Direction direction) {
      this(targets, sweep, direction, false);
    }
  }

  public static final TagKey<Block> SUPPORTED =
      TagKey.create(net.minecraft.core.registries.Registries.BLOCK, Automatons.id("tree_logs"));

  public static boolean supported(BlockState state) {
    return NaturalTrees.supported(state);
  }

  public static boolean soil(BlockState state) {
    return NaturalTrees.soil(state);
  }

  public static boolean isRoot(ServerLevel level, BlockPos pos) {
    return NaturalTrees.isRoot(level, pos);
  }

  public static boolean within(Station s, BlockPos p) {
    return Math.abs(p.getX() - s.getBlockPos().getX()) <= s.workRange()
        && Math.abs(p.getZ() - s.getBlockPos().getZ()) <= s.workRange();
  }

  public static boolean rootWithin(Station s, Tree t) {
    if (s != null && TownPaths.approvedTree(s, t.root())) return true;
    return Math.abs(t.centerX() - s.getBlockPos().getX() - .5) <= s.workRange()
        && Math.abs(t.centerZ() - s.getBlockPos().getZ() - .5) <= s.workRange()
        && Math.abs(t.root().getY() - s.getBlockPos().getY()) <= Balance.LUMBER_SCAN_HEIGHT;
  }

  private static boolean workFootprint(Station s, Tree t, BlockPos p) {
    // The root selects the job. A full-length tree may fall beyond its former upright
    // footprint.
    return (s == null || rootWithin(s, t))
        && Math.abs(p.getX() - t.root.getX()) <= 64
        && Math.abs(p.getZ() - t.root.getZ()) <= 64;
  }

  public static boolean loose(Tree tree) {
    return tree.logs.size() == 1 && tree.leaves.isEmpty();
  }

  /** Natural trees retain felling; other in-range logs are ordinary one-block jobs. */
  public static Result work(ServerLevel l, BlockPos at, Station station) {
    if (Timber.reserves(l, at, null)) return new Result(null, "Fallen logs already assigned");
    if (WorldData.get(l).buildingProtected(l, at)
        || SourceReserves.get(l).isPlacedLog(at.asLong())) return new Result(null, "Protected building log");
    if (!l.getBlockState(at).is(BlockTags.LOGS)) return new Result(null, "Not a log");
    ArrayDeque<BlockPos> queue = new ArrayDeque<>();
    Set<BlockPos> seen = new HashSet<>();
    SourceReserves reserves = SourceReserves.get(l);
    queue.add(at);
    while (!queue.isEmpty() && seen.size() < 512) {
      BlockPos p = queue.removeFirst();
      if (!seen.add(p) || !l.hasChunkAt(p) || reserves.isFallenLog(p.asLong())
          || !l.getBlockState(p).is(BlockTags.LOGS)) continue;
      if (isRoot(l, p)) {
        Result natural = inspect(l, p, station);
        if (natural.tree != null && natural.tree.logs.contains(at)) return natural;
      }
      // Use the same corner-connected wood as inspect(). Dark-oak and acacia branches
      // can join the trunk diagonally; discovering one first must still select its tree.
      for (int dx = -1; dx <= 1; dx++)
        for (int dy = -1; dy <= 1; dy++)
          for (int dz = -1; dz <= 1; dz++) {
            BlockPos q = p.offset(dx, dy, dz);
            if ((dx != 0 || dy != 0 || dz != 0)
                && Math.abs(q.getX() - at.getX()) <= 12
                && Math.abs(q.getZ() - at.getZ()) <= 12
                && Math.abs(q.getY() - at.getY()) <= 48
                && l.hasChunkAt(q)
                && l.getBlockState(q).is(BlockTags.LOGS)) queue.add(q);
          }
    }
    Tree single = new Tree(at.immutable(), List.of(at.immutable()), List.of(), 1);
    return rootWithin(station, single)
            && Permissions.allowed(l, at, station.owner, Permissions.Action.CUT)
        ? new Result(single, "Log")
        : new Result(null, "Log outside range or protected");
  }

  /** Only actual rooted columns in the detected footprint can initiate a whole-tree fall. */
  public static boolean trunkCut(ServerLevel level, Tree tree, BlockPos cut) {
    int height = cut.getY() - tree.root().getY();
    if (height < 0 || height > 2 || !tree.logs().contains(cut)) return false;
    BlockPos base = new BlockPos(cut.getX(), tree.root().getY(), cut.getZ());
    if (!tree.logs().contains(base) || !isRoot(level, base)) return false;
    for (int y = 0; y <= height; y++) if (!tree.logs().contains(base.above(y))) return false;
    return true;
  }

  /** Leave the lower trunk in the world and pivot the remaining section above its stump. */
  public static Tree fallingSection(Tree tree, BlockPos cut) {
    if (cut == null || !tree.logs().contains(cut)) return tree;
    int height = cut.getY() - tree.root().getY();
    if (height <= 0 || height > 2) return tree;
    return new Tree(tree.root().above(height),
        tree.logs().stream().filter(p -> p.getY() >= cut.getY()).toList(),
        tree.leaves().stream().filter(p -> p.getY() >= cut.getY()).toList(), tree.baseCount());
  }

  public static Result atTrunkCut(ServerLevel level, BlockPos cut, Station station) {
    for (int depth = 0; depth <= 2; depth++) {
      BlockPos base = cut.below(depth);
      if (!isRoot(level, base)) continue;
      Result result = inspect(level, base, station);
      if (result.tree() != null && trunkCut(level, result.tree(), cut)) return result;
    }
    return new Result(null, "Not within the lowest three rooted trunk levels");
  }

  public static Result inspect(ServerLevel l, BlockPos candidate, Station station) {
    return inspect(l, candidate, station, null);
  }

  /** Construction may inspect its own unfinished cells, never a matching built structure. */
  public static Result inspect(
      ServerLevel l, BlockPos candidate, Station station, BuildingProject construction) {
    var result = NaturalTrees.inspect(l, candidate, pos -> {
      if (structure(l, pos, construction)) return "Worksite structure";
      return station != null && WorldData.get(l).protectedAt(pos) ? "Protected tree" : null;
    });
    var crown = result.tree();
    if (crown == null) return new Result(null, result.reason(), result.blocker());
    Tree tree = new Tree(crown.root(), crown.logs(), crown.leaves(), crown.baseCount());
    if (station != null && !rootWithin(station, tree))
      return new Result(null, "Root outside work range");
    return new Result(tree, "Available");
  }

  static boolean structure(ServerLevel level, BlockPos pos, BuildingProject construction) {
    return WorldData.get(level).buildings.values().stream().anyMatch(
        p -> p.approved && p.structure(level, pos)
            && (p != construction || p.preserveDuringClearing(level, pos)));
  }

  public static boolean clearTimberSpace(BlockState state) {
    return state.isAir() || state.is(Blocks.WATER);
  }

  /** Solid terrain and placed leaves remain obstacles; natural foliage can be trimmed. */
  public static boolean cuttableFallFoliage(ServerLevel level, BlockPos pos) {
    if (!level.hasChunkAt(pos)) return false;
    BlockState state = level.getBlockState(pos);
    if (state.is(BlockTags.LEAVES))
      return !state.getValue(LeavesBlock.PERSISTENT)
          && !SourceReserves.get(level).isPlacedPlant(pos.asLong());
    return state.getBlock() instanceof BushBlock
        && !state.hasBlockEntity()
        && state.getCollisionShape(level, pos).isEmpty();
  }

  private static boolean clearFallSpace(ServerLevel level, BlockPos pos) {
    return clearTimberSpace(level.getBlockState(pos)) || cuttableFallFoliage(level, pos);
  }

  /** Collect permitted cover once, including both halves of a tall plant. */
  public static List<BlockPos> fallFoliage(ServerLevel level, Tree tree, Landing plan) {
    List<BlockPos> crown = exclusiveCrown(level, tree);
    if (crown == null) return null;
    Set<BlockPos> clearing = new LinkedHashSet<>(crown);
    for (BlockPos pos : plan.sweep()) {
      if (!cuttableFallFoliage(level, pos)) continue;
      clearing.add(pos);
      BlockState state = level.getBlockState(pos);
      if (state.getBlock() instanceof DoublePlantBlock) {
        BlockPos other =
            state.getValue(DoublePlantBlock.HALF)
                    == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER
                ? pos.above()
                : pos.below();
        if (!level.hasChunkAt(other)) return null;
        if (level.getBlockState(other).is(state.getBlock())) clearing.add(other);
      }
    }
    return clearing.size() > 4096 ? null : List.copyOf(clearing);
  }

  public static Landing landing(
      ServerLevel l,
      Tree tree,
      Station station,
      UUID owner,
      net.minecraft.world.entity.Entity worker) {
    return landing(l, tree, station, owner, worker, false);
  }

  public static Landing landingWithClearing(
      ServerLevel l, Tree tree, Station station, UUID owner, Lumberton worker) {
    return landing(l, tree, station, owner, worker, true);
  }

  public static boolean canClearFallBlock(ServerLevel l, BlockPos p, UUID owner) {
    return canPrepareFallBlock(l, p, owner) && !ForestryHelp.needsPickaxe(l.getBlockState(p));
  }

  public static boolean canPrepareFallBlock(ServerLevel l, BlockPos p, UUID owner) {
    if (!l.hasChunkAt(p) || l.isOutsideBuildHeight(p)) return false;
    BlockState state = l.getBlockState(p);
    return !state.hasBlockEntity()
        && state.getFluidState().isEmpty()
        && state.getDestroySpeed(l, p) >= 0
        && !SourceReserves.get(l).isPlacedLog(p.asLong())
        && !Timber.reserves(l, p, null)
        && Permissions.allowed(l, p, owner, Permissions.Action.CUT);
  }

  public static List<BlockPos> fallObstructions(ServerLevel l, Tree tree, Landing plan) {
    List<BlockPos> crown = exclusiveCrown(l, tree);
    if (crown == null) return List.of();
    Set<BlockPos> allowed = new HashSet<>(tree.logs());
    allowed.addAll(crown);
    Set<BlockPos> targets = new HashSet<>(plan.targets());
    return plan.sweep().stream()
        .filter(p -> !allowed.contains(p))
        .filter(
            p ->
                !clearFallSpace(l, p)
                    || targets.contains(p) && l.getBlockState(p).is(BlockTags.LEAVES))
        .toList();
  }

  private static Landing landing(
      ServerLevel l,
      Tree tree,
      Station station,
      UUID owner,
      net.minecraft.world.entity.Entity worker,
      boolean clearing) {
    List<BlockPos> crown = exclusiveCrown(l, tree);
    if (crown == null) {
      if (station != null) station.scanReason = "Canopy crosses unavailable area";
      return null;
    }
    for (BlockPos p : crown)
      if (!Permissions.allowed(l, p, owner, Permissions.Action.CUT)) {
        if (station != null) station.scanReason = "Protected tree attachments";
        return null;
      }
    Set<BlockPos> source = new HashSet<>(tree.logs), canopy = new HashSet<>(crown);
    String failure = "No resting support";
    Landing best = null;
    int bestCost = Integer.MAX_VALUE;
    // One rigid transform preserves trunk/branch offsets. Prefer the lowest clear resting
    // height.
    for (int lift = -8; lift <= 8; lift++)
      for (Direction d : Direction.Plane.HORIZONTAL) {
        List<BlockPos> targets = new ArrayList<>();
        Set<BlockPos> sweep = new HashSet<>();
        boolean valid = true, supported = false;
        for (BlockPos start : tree.logs) {
          BlockPos target = fallenPosition(start, tree.root, d, lift);
          if (!workFootprint(station, tree, target)
              || !Permissions.allowed(l, target, owner, Permissions.Action.FALL)
              || Timber.reserves(l, target, worker)
              || (!source.contains(target)
                  && !canopy.contains(target)
                  && !clearRestingSpace(l, target, worker)
                  && !(clearing && canPrepareFallBlock(l, target, owner)))) {
            valid = false;
            break;
          }
          targets.add(target);
          supported |=
              !source.contains(target.below())
                  && !canopy.contains(target.below())
                  && l.getBlockState(target.below()).isFaceSturdy(l, target.below(), Direction.UP);
        }
        if (!valid || !supported) continue;
        for (BlockPos start : tree.logs) {
          int steps = Math.max(16, (int) Math.ceil(Math.sqrt(start.distSqr(tree.root)) * 4));
          for (int step = 0; step <= steps && valid; step++) {
            AABB box = fallBounds(start, tree.root, d, lift, step / (double) steps);
            for (BlockPos q :
                BlockPos.betweenClosed(
                    BlockPos.containing(box.minX + .0001, box.minY + .0001, box.minZ + .0001),
                    BlockPos.containing(box.maxX - .0001, box.maxY - .0001, box.maxZ - .0001))) {
              BlockPos at = q.immutable();
              if (!sweep.add(at)) continue;
              if (!workFootprint(station, tree, at)
                  || !l.hasChunkAt(at)
                  || l.isOutsideBuildHeight(at)
                  || WorldData.get(l).protectedAt(at)
                  || (!source.contains(at)
                      && !canopy.contains(at)
                      && !clearFallSpace(l, at)
                      && !(clearing && canPrepareFallBlock(l, at, owner)))) {
                failure =
                    d
                        + " lift="
                        + lift
                        + " obstruction="
                        + l.getBlockState(at)
                        + " relative="
                        + at.subtract(tree.root);
                valid = false;
                break;
              }
            }
          }
          if (!valid) break;
        }
        if (valid) {
          Landing candidate = new Landing(targets, sweep, d);
          if (!clearing) return candidate;
          List<BlockPos> obstacles = fallObstructions(l, tree, candidate);
          // Do not excavate away the selected resting support or flatten an entire hillside.
          boolean supportRemains =
              targets.stream()
                  .anyMatch(
                      p ->
                          !source.contains(p.below())
                              && !canopy.contains(p.below())
                              && !obstacles.contains(p.below())
                              && l.getBlockState(p.below())
                                  .isFaceSturdy(l, p.below(), Direction.UP));
          // Prefer clearing at ground level to a smaller job on top of an inaccessible wall.
          int cost = obstacles.size() * 16 + Math.abs(lift) * 128;
          if (supportRemains && obstacles.size() <= 128 && cost < bestCost) {
            best = candidate;
            bestCost = cost;
          }
        }
      }
    if (best != null) return best;
    if (station != null) station.scanReason = "No clear connected fall: " + failure;
    return null;
  }

  public static BlockPos fallenPosition(
      BlockPos source, BlockPos root, Direction direction, int lift) {
    int x = source.getX() - root.getX(),
        y = source.getY() - root.getY(),
        z = source.getZ() - root.getZ();
    return direction.getAxis() == Direction.Axis.X
        ? root.offset(direction.getStepX() * y, lift - direction.getStepX() * x, z)
        : root.offset(x, lift - direction.getStepZ() * z, direction.getStepZ() * y);
  }

  public static double fallLift(int lift, double progress) {
    double angle = progress * Math.PI / 2;
    // Lift the rotating base's corner above the supporting ground, common to the entire tree.
    return lift * Math.sin(angle) + .5 * (Math.sin(angle) + Math.cos(angle) - 1);
  }

  public static Vec3 fallCenter(
      BlockPos source, BlockPos root, Direction d, int lift, double progress) {
    double angle = progress * Math.PI / 2, c = Math.cos(angle), s = Math.sin(angle);
    double x = source.getX() - root.getX(),
        y = source.getY() - root.getY(),
        z = source.getZ() - root.getZ();
    Vec3 offset =
        d.getAxis() == Direction.Axis.X
            ? new Vec3(x * c + d.getStepX() * y * s, y * c - d.getStepX() * x * s, z)
            : new Vec3(x, y * c - d.getStepZ() * z * s, z * c + d.getStepZ() * y * s);
    return Vec3.atCenterOf(root).add(offset).add(0, fallLift(lift, progress), 0);
  }

  public static AABB fallBounds(
      BlockPos source, BlockPos root, Direction d, int lift, double progress) {
    Vec3 center = fallCenter(source, root, d, lift, progress);
    double extent = (Math.sin(progress * Math.PI / 2) + Math.cos(progress * Math.PI / 2)) / 2;
    return AABB.ofSize(
        center,
        d.getAxis() == Direction.Axis.X ? extent * 2 : 1,
        extent * 2,
        d.getAxis() == Direction.Axis.Z ? extent * 2 : 1);
  }

  public static BlockState fallenState(BlockState state, Direction direction) {
    if (!state.hasProperty(RotatedPillarBlock.AXIS)) return state;
    Direction.Axis axis = state.getValue(RotatedPillarBlock.AXIS);
    return state.setValue(
        RotatedPillarBlock.AXIS,
        axis == Direction.Axis.Y
            ? direction.getAxis()
            : axis == direction.getAxis() ? Direction.Axis.Y : axis);
  }

  /** Only foliage with no other possible log support is transferred into the job. */
  public static List<BlockPos> exclusiveCrown(ServerLevel l, Tree tree) {
    if (tree.leaves.isEmpty()) return List.of();
    int minX = Integer.MAX_VALUE,
        minY = Integer.MAX_VALUE,
        minZ = Integer.MAX_VALUE,
        maxX = Integer.MIN_VALUE,
        maxY = Integer.MIN_VALUE,
        maxZ = Integer.MIN_VALUE;
    for (BlockPos p : tree.leaves) {
      minX = Math.min(minX, p.getX());
      minY = Math.min(minY, p.getY());
      minZ = Math.min(minZ, p.getZ());
      maxX = Math.max(maxX, p.getX());
      maxY = Math.max(maxY, p.getY());
      maxZ = Math.max(maxZ, p.getZ());
    }
    Set<BlockPos> own = new HashSet<>(tree.logs);
    List<BlockPos> otherLogs = new ArrayList<>();
    for (BlockPos p :
        BlockPos.betweenClosed(
            minX - 6,
            Math.max(l.getMinBuildHeight(), minY - 6),
            minZ - 6,
            maxX + 6,
            Math.min(l.getMaxBuildHeight() - 1, maxY + 6),
            maxZ + 6)) {
      if (!l.hasChunkAt(p)) return null;
      if (l.getBlockState(p).is(BlockTags.LOGS) && !own.contains(p)) otherLogs.add(p.immutable());
    }
    List<BlockPos> result = new ArrayList<>();
    for (BlockPos p : tree.leaves) {
      BlockState state = l.getBlockState(p);
      if (!NaturalTrees.naturalAttachment(l, p)) continue;
      if (state.is(BlockTags.LEAVES)) {
        if (state.getValue(LeavesBlock.PERSISTENT)) continue;
      } else if (!state.is(Blocks.VINE)
          && !state.is(Blocks.MANGROVE_ROOTS)
          && !state.is(Blocks.MUDDY_MANGROVE_ROOTS)
          && !state.is(Blocks.MOSS_CARPET)
          && !state.is(Blocks.MANGROVE_PROPAGULE)) continue;
      boolean shared = false;
      for (BlockPos q : otherLogs)
        if (p.distManhattan(q) <= 6) {
          shared = true;
          break;
        }
      if (!shared) result.add(p);
    }
    return result.size() > 4096 ? null : result;
  }

  public static boolean landingStillSafe(
      ServerLevel l,
      Tree tree,
      Landing plan,
      Station s,
      UUID owner,
      net.minecraft.world.entity.Entity worker) {
    if (new HashSet<>(plan.targets).size() != plan.targets.size()) return false;
    Set<BlockPos> source = new HashSet<>(tree.logs);
    List<BlockPos> owned = worker instanceof Lumberton ? exclusiveCrown(l, tree) : tree.leaves;
    if (owned == null) return false;
    Set<BlockPos> canopy = new HashSet<>(owned);
    for (BlockPos p : plan.sweep) {
      if (!workFootprint(s, tree, p) || !Permissions.allowed(l, p, owner, Permissions.Action.FALL))
        return false;
      if (!source.contains(p)
          && !clearFallSpace(l, p)
          && !(canopy.contains(p) && NaturalTrees.naturalAttachment(l, p))) return false;
    }
    boolean supported = false;
    for (BlockPos p : plan.targets) {
      if (!workFootprint(s, tree, p)
          || Timber.reserves(l, p, worker)
          || !Permissions.allowed(l, p, owner, Permissions.Action.FALL)
          || (!clearRestingSpace(l, p, worker)
              && !source.contains(p)
              && !(canopy.contains(p) && NaturalTrees.naturalAttachment(l, p)))) return false;
      supported |=
          !source.contains(p.below())
              && !canopy.contains(p.below())
              && l.getBlockState(p.below()).isFaceSturdy(l, p.below(), Direction.UP);
    }
    if (!supported) return false;
    return true;
  }

  private static boolean clearRestingSpace(
      ServerLevel l, BlockPos pos, net.minecraft.world.entity.Entity actor) {
    // Workers preserve neighboring canopy. A soft leaf can remain in the animated sweep,
    // but cannot occupy a section's final resting cell or the committed fall would stall.
    return clearFallSpace(l, pos)
        && (!(actor instanceof Lumberton) || !l.getBlockState(pos).is(BlockTags.LEAVES));
  }

  public static boolean revalidate(ServerLevel l, Tree tree, Station s, UUID owner) {
    if (loose(tree))
      return l.hasChunkAt(tree.root)
          && l.getBlockState(tree.root).is(BlockTags.LOGS)
          && !SourceReserves.get(l).isPlacedLog(tree.root.asLong())
          && !WorldData.get(l).buildingProtected(l, tree.root)
          && rootWithin(s, tree)
          && Permissions.allowed(l, tree.root, owner, Permissions.Action.CUT);
    if (!isRoot(l, tree.root) || !rootWithin(s, tree)) return false;
    long remainingLeaves =
        tree.leaves.stream()
            .filter(
                p ->
                    l.hasChunkAt(p)
                        && l.getBlockState(p).is(BlockTags.LEAVES)
                        && !l.getBlockState(p).getValue(LeavesBlock.PERSISTENT))
            .count();
    if (remainingLeaves < 4) return false;
    for (BlockPos p : tree.logs)
      if (!l.hasChunkAt(p)
          || !supported(l.getBlockState(p))
          || SourceReserves.get(l).isFallenLog(p.asLong())
          || SourceReserves.get(l).isPlacedLog(p.asLong())
          || !Permissions.allowed(l, p, owner, Permissions.Action.CUT)) return false;
    for (BlockPos p : tree.leaves) if (!l.hasChunkAt(p)) return false;
    return true;
  }
}
