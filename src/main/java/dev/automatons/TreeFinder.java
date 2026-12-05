package dev.automatons;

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

  public static boolean supported(BlockState s) {
    return TreeSpecies.forLog(s.getBlock()) != null;
  }

  public static boolean soil(BlockState s) {
    return s.is(BlockTags.DIRT) || s.is(Blocks.MUD) || s.is(Blocks.MUDDY_MANGROVE_ROOTS);
  }

  private static boolean mangrove(BlockState state) {
    var d = TreeSpecies.forLog(state.getBlock());
    return d != null && d.logs().contains(Blocks.MANGROVE_LOG);
  }

  public static boolean isRoot(ServerLevel l, BlockPos p) {
    if (!l.hasChunkAt(p) || !supported(l.getBlockState(p))) return false;
    BlockState baseState = l.getBlockState(p);
    // Sideways logs left by a completed fall are harvested individually, even under a canopy.
    if (baseState.hasProperty(RotatedPillarBlock.AXIS)
        && baseState.getValue(RotatedPillarBlock.AXIS) != Direction.Axis.Y) return false;
    if (soil(l.getBlockState(p.below()))) return true;
    // A standing crown can survive a missing first/second log. Keep it a whole-tree job.
    for (int down = 1; down <= Balance.LUMBER_SCAN_HEIGHT; down++) {
      BlockPos below = p.below(down);
      if (!l.hasChunkAt(below)) return false;
      BlockState state = l.getBlockState(below);
      if (soil(state)) return true;
      if (!state.isAir() && !state.canBeReplaced()) break;
    }
    if (!mangrove(l.getBlockState(p)) || !l.getBlockState(p.below()).is(Blocks.MANGROVE_ROOTS))
      return false;
    ArrayDeque<BlockPos> pending = new ArrayDeque<>();
    Set<BlockPos> seen = new HashSet<>();
    pending.add(p.below());
    while (!pending.isEmpty() && seen.size() < 160) {
      BlockPos q = pending.removeFirst();
      if (!seen.add(q)
          || !l.hasChunkAt(q)
          || Math.abs(q.getX() - p.getX()) > 6
          || Math.abs(q.getZ() - p.getZ()) > 6
          || p.getY() - q.getY() > 8) continue;
      BlockState state = l.getBlockState(q);
      if (soil(state)) return true;
      if (!state.is(Blocks.MANGROVE_ROOTS)) continue;
      pending.add(q.below());
      for (Direction direction : Direction.Plane.HORIZONTAL) pending.add(q.relative(direction));
    }
    return false;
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
        || WorldData.get(l).placedLogs.contains(at.asLong())) return new Result(null, "Protected building log");
    if (!l.getBlockState(at).is(BlockTags.LOGS)) return new Result(null, "Not a log");
    ArrayDeque<BlockPos> queue = new ArrayDeque<>();
    Set<BlockPos> seen = new HashSet<>();
    queue.add(at);
    while (!queue.isEmpty() && seen.size() < 512) {
      BlockPos p = queue.removeFirst();
      if (!seen.add(p) || !l.hasChunkAt(p) || !l.getBlockState(p).is(BlockTags.LOGS)) continue;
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
    BlockPos root = candidate.immutable();
    if (!isRoot(l, root)) return new Result(null, "Not a rooted tree");
    var definition = TreeSpecies.forLog(l.getBlockState(root).getBlock());
    if (definition == null || !definition.supported())
      return new Result(null, "Unsupported tree species");
    boolean mangrove = definition.logs().contains(Blocks.MANGROVE_LOG);
    Set<BlockPos> logs = new HashSet<>(), leaves = new HashSet<>();
    List<BlockPos> roots = new ArrayList<>();
    ArrayDeque<BlockPos> pending = new ArrayDeque<>();
    pending.add(root);
    WorldData data = WorldData.get(l);
    while (!pending.isEmpty()) {
      BlockPos pos = pending.removeFirst();
      if (logs.contains(pos)) continue;
      if (!l.hasChunkAt(pos)) return new Result(null, "Tree crosses unloaded chunks", pos);
      if (!definition.logs().contains(l.getBlockState(pos).getBlock())) continue;
      if (pos.getY() < root.getY() - (mangrove ? 3 : 0)
          || pos.getY() > root.getY() + definition.height()
          || Math.abs(pos.getX() - root.getX()) > definition.spread()
          || Math.abs(pos.getZ() - root.getZ()) > definition.spread()
          || logs.size() >= definition.maximumLogs())
        return new Result(null, "Connected wood exceeds species bounds", pos);
      if (data.placedLogs.contains(pos.asLong()))
        return new Result(null, "Player-placed structural wood", pos);
      if (data.buildings.values().stream()
          .anyMatch(
              p ->
                  p.approved
                      && p.structure(l, pos)
                      && (p != construction || p.preserveDuringClearing(l, pos))))
        return new Result(null, "Worksite structure", pos);
      if (station != null && data.protectedAt(pos)) return new Result(null, "Protected tree", pos);
      if (isRoot(l, pos)) roots.add(pos);
      logs.add(pos.immutable());
      for (int x = -1; x <= 1; x++)
        for (int y = -1; y <= 1; y++)
          for (int z = -1; z <= 1; z++)
            if (x != 0 || y != 0 || z != 0) pending.add(pos.offset(x, y, z));
      for (BlockPos q : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, 2, 2))) {
        if (!l.hasChunkAt(q)) return new Result(null, "Canopy crosses unloaded chunks", q);
        BlockState state = l.getBlockState(q);
        if (definition.leaves().contains(state.getBlock())
            && state.hasProperty(LeavesBlock.PERSISTENT)
            && !state.getValue(LeavesBlock.PERSISTENT)
            && !data.placedPlants.contains(q.asLong())) leaves.add(q.immutable());
      }
    }
    if (logs.size() < 3 || leaves.size() < 4 || roots.isEmpty())
      return new Result(null, "No convincing natural canopy");
    // An angled branch can have air all the way down to soil. It is not another
    // trunk. Prefer grounded roots; a severed crown uses only its lowest log level.
    var grounded = roots.stream().filter(p -> soil(l.getBlockState(p.below()))).toList();
    if (!mangrove) {
      int lowest = logs.stream().mapToInt(BlockPos::getY).min().orElse(root.getY());
      roots.removeIf(p -> grounded.isEmpty() ? p.getY() != lowest : !grounded.contains(p));
    }
    if (roots.isEmpty()) return new Result(null, "No rooted trunk");
    roots.sort(
        Comparator.comparingInt((BlockPos p) -> p.getY())
            .thenComparingInt(BlockPos::getX)
            .thenComparingInt(BlockPos::getZ));
    BlockPos canonical = roots.get(0);
    if (!mangrove && roots.size() > 1) {
      int minX = roots.stream().mapToInt(BlockPos::getX).min().orElse(0),
          minZ = roots.stream().mapToInt(BlockPos::getZ).min().orElse(0);
      if (!definition.largeTrunk()
          || roots.size() != 4
          || roots.stream()
              .anyMatch(p -> p.getY() != root.getY() || p.getX() > minX + 1 || p.getZ() > minZ + 1))
        return new Result(null, "Separate rooted trunks touch");
      canonical = new BlockPos(minX, canonical.getY(), minZ);
    }
    if (mangrove
        && roots.stream()
            .anyMatch(
                p -> Math.abs(p.getX() - root.getX()) > 2 || Math.abs(p.getZ() - root.getZ()) > 2))
      return new Result(null, "Separate mangrove trunks touch");
    List<BlockPos> ordered = new ArrayList<>(logs);
    ordered.sort(
        Comparator.comparingInt((BlockPos p) -> p.getY()).thenComparingLong(BlockPos::asLong));
    // Vanilla crowns can extend six leaf connections from their supporting logs.
    // Collect the full crown before testing the rigid sweep; exclusivity is checked separately.
    Set<BlockPos> frontier = new HashSet<>(logs), visited = new HashSet<>(logs);
    for (int depth = 0; depth < 6; depth++) {
      Set<BlockPos> next = new HashSet<>();
      for (BlockPos from : frontier)
        for (Direction direction : Direction.values()) {
          BlockPos at = from.relative(direction);
          if (!visited.add(at)) continue;
          if (!l.hasChunkAt(at)) return new Result(null, "Canopy crosses unloaded chunks", at);
          BlockState state = l.getBlockState(at);
          if (definition.leaves().contains(state.getBlock())
              && !state.getValue(LeavesBlock.PERSISTENT)
              && !data.placedPlants.contains(at.asLong())) {
            leaves.add(at);
            next.add(at);
          }
        }
      if (leaves.size() > 4096) return new Result(null, "Canopy too large");
      frontier = next;
    }
    leaves.addAll(attachments(l, logs, leaves, definition.logs().contains(Blocks.MANGROVE_LOG)));
    Tree tree = new Tree(canonical, List.copyOf(ordered), List.copyOf(leaves), roots.size());
    if (station != null && !rootWithin(station, tree))
      return new Result(null, "Root outside work range");
    return new Result(tree, "Available");
  }

  private static boolean naturalAttachment(ServerLevel level, BlockPos pos) {
    WorldData data = WorldData.get(level);
    if (data.placedPlants.contains(pos.asLong()) || data.placedLogs.contains(pos.asLong()))
      return false;
    BlockState state = level.getBlockState(pos);
    if (state.is(BlockTags.LEAVES)) return !state.getValue(LeavesBlock.PERSISTENT);
    return state.is(Blocks.VINE)
        || state.is(Blocks.MANGROVE_ROOTS)
        || state.is(Blocks.MUDDY_MANGROVE_ROOTS)
        || state.is(Blocks.MOSS_CARPET)
        || state.is(Blocks.MANGROVE_PROPAGULE) && state.getValue(MangrovePropaguleBlock.HANGING);
  }

  private static Set<BlockPos> attachments(
      ServerLevel level, Set<BlockPos> logs, Set<BlockPos> foliage, boolean mangrove) {
    Set<BlockPos> result = new HashSet<>();
    WorldData data = WorldData.get(level);
    ArrayDeque<BlockPos> roots = new ArrayDeque<>();
    for (BlockPos log : logs) for (Direction d : Direction.values()) roots.add(log.relative(d));
    for (BlockPos leaf : foliage)
      for (Direction d : Direction.values()) roots.add(leaf.relative(d));
    Set<BlockPos> seen = new HashSet<>();
    int minY = logs.stream().mapToInt(BlockPos::getY).min().orElse(0);
    while (!roots.isEmpty() && result.size() < 512) {
      BlockPos p = roots.removeFirst();
      if (!seen.add(p)
          || !level.hasChunkAt(p)
          || data.placedPlants.contains(p.asLong())
          || data.placedLogs.contains(p.asLong())) continue;
      BlockState state = level.getBlockState(p);
      boolean root =
          mangrove && (state.is(Blocks.MANGROVE_ROOTS) || state.is(Blocks.MUDDY_MANGROVE_ROOTS));
      boolean vine = state.is(Blocks.VINE);
      boolean decoration =
          mangrove
              && (state.is(Blocks.MOSS_CARPET)
                      && (result.contains(p.below())
                          || level.getBlockState(p.below()).is(Blocks.MANGROVE_ROOTS))
                  || state.is(Blocks.MANGROVE_PROPAGULE)
                      && state.getValue(MangrovePropaguleBlock.HANGING)
                      && foliage.contains(p.above()));
      if (!root && !vine && !decoration) continue;
      if (p.getY() < minY - 10
          || logs.stream()
              .noneMatch(
                  log ->
                      Math.abs(log.getX() - p.getX()) <= 6 && Math.abs(log.getZ() - p.getZ()) <= 6))
        continue;
      result.add(p.immutable());
      if (root) for (Direction d : Direction.values()) roots.add(p.relative(d));
      else roots.add(p.below());
    }
    return result;
  }

  /** Shared structural recognition for player log rewards, before the source is removed. */
  public static boolean recognizeNatural(ServerLevel level, BlockPos source) {
    if (!supported(level.getBlockState(source))) return false;
    var definition = TreeSpecies.forLog(level.getBlockState(source).getBlock());
    java.util.Set<BlockPos> seen = new java.util.HashSet<>();
    java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
    queue.add(source);
    while (!queue.isEmpty() && seen.size() < definition.maximumLogs()) {
      BlockPos pos = queue.removeFirst();
      if (!seen.add(pos)
          || !level.hasChunkAt(pos)
          || !definition.logs().contains(level.getBlockState(pos).getBlock())) continue;
      if (isRoot(level, pos)) {
        Tree tree = inspect(level, pos, null).tree();
        if (tree != null && tree.logs().contains(source)) {
          WorldData data = WorldData.get(level);
          for (BlockPos log : tree.logs()) data.naturalLogs.add(log.asLong());
          data.setDirty();
          return true;
        }
      }
      for (int x = -1; x <= 1; x++)
        for (int z = -1; z <= 1; z++)
          for (int y = -1; y <= 1; y++)
            if (x != 0 || y != 0 || z != 0) {
              BlockPos q = pos.offset(x, y, z);
              if (level.hasChunkAt(q)
                  && definition.logs().contains(level.getBlockState(q).getBlock())) queue.add(q);
            }
    }
    return false;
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
          && !WorldData.get(level).placedPlants.contains(pos.asLong());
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
        && !WorldData.get(l).placedLogs.contains(p.asLong())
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
      if (!naturalAttachment(l, p)) continue;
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
          && !(canopy.contains(p) && naturalAttachment(l, p))) return false;
    }
    boolean supported = false;
    for (BlockPos p : plan.targets) {
      if (!workFootprint(s, tree, p)
          || Timber.reserves(l, p, worker)
          || !Permissions.allowed(l, p, owner, Permissions.Action.FALL)
          || (!clearRestingSpace(l, p, worker)
              && !source.contains(p)
              && !(canopy.contains(p) && naturalAttachment(l, p)))) return false;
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
          && !WorldData.get(l).placedLogs.contains(tree.root.asLong())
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
          || WorldData.get(l).placedLogs.contains(p.asLong())
          || !Permissions.allowed(l, p, owner, Permissions.Action.CUT)) return false;
    for (BlockPos p : tree.leaves) if (!l.hasChunkAt(p)) return false;
    return true;
  }
}
