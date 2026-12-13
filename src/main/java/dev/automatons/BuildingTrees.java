package dev.automatons;

import dev.luminancy.SourceReserves;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

/** A project-owned cleanup journal survives the worker, recall, and partial cuts. */
public final class BuildingTrees {
  private final BuildingProject project;
  private final LinkedHashMap<BlockPos, BlockState> remaining = new LinkedHashMap<>();
  private final Set<BlockPos> extent = new HashSet<>();
  private BlockPos root;
  private long retryAt;
  private BlockPos lastBlocker;
  private String lastReason;

  public BuildingTrees(BuildingProject project) {
    this.project = project;
  }

  public boolean active() {
    return root != null;
  }

  public boolean contains(BlockPos pos) {
    return extent.contains(pos);
  }

  void restoreReservations(WorldData data) {
    if (active() && !data.reserve(remaining.keySet(), project.id)) {
      project.paused = true;
      project.reason = "Saved tree cleanup overlaps another cleanup claim";
    }
  }

  public boolean accessArea(BlockPos pos) {
    return active()
        && extent.stream()
            .anyMatch(
                p ->
                    Math.abs(p.getX() - pos.getX()) <= 2
                        && Math.abs(p.getZ() - pos.getZ()) <= 2
                        && pos.getY() <= p.getY() + 2
                        && pos.getY() >= root.getY() - 3);
  }

  private static boolean treeBlock(BlockState state) {
    return state.is(BlockTags.LOGS)
        || state.is(BlockTags.LEAVES)
        || state.is(Blocks.MANGROVE_ROOTS);
  }

  private void blocked(Lumberton worker, BlockPos pos, String reason) {
    lastBlocker = pos.immutable();
    lastReason = reason;
    report(worker);
    retryAt = worker.level().getGameTime() + 40;
  }

  private void report(Lumberton worker) {
    if (lastBlocker == null) return;
    project.blocked(
        worker,
        lastBlocker,
        "Tree cleanup: " + lastReason,
        "Complete tree cleanup is required before building can continue. Check this block, its"
            + " protected area and loaded chunks. No other tree or player structure is authorized"
            + " for removal.");
  }

  /** Called before any construction break, including access and pillar headroom. */
  public boolean intercept(Lumberton worker, BlockPos at, BlockState state) {
    if (!treeBlock(state)) return false;
    if (active()) {
      if (remaining.containsKey(at)) return false;
      blocked(worker, at, "another tree blocks the current cleanup");
      return true;
    }
    ServerLevel level = (ServerLevel) worker.level();
    if (level.getGameTime() < retryAt) {
      report(worker);
      return true;
    }
    if (SourceReserves.get(level).isPlacedLog(at.asLong())
        || SourceReserves.get(level).isPlacedPlant(at.asLong())
        || state.is(BlockTags.LEAVES)
            && state.hasProperty(LeavesBlock.PERSISTENT)
            && state.getValue(LeavesBlock.PERSISTENT)) {
      blocked(worker, at, "player-placed wood or foliage");
      return true;
    }
    // Walk at most six foliage links to a supporting log, then bounded connected wood to its roots.
    ArrayDeque<BlockPos> queue = new ArrayDeque<>();
    Map<BlockPos, Integer> foliage = new HashMap<>();
    Set<BlockPos> logs = new LinkedHashSet<>();
    queue.add(at);
    foliage.put(at, 0);
    while (!queue.isEmpty()) {
      BlockPos p = queue.remove();
      if (!level.hasChunkAt(p)) {
        blocked(worker, p, "unloaded canopy");
        return true;
      }
      BlockState current = level.getBlockState(p);
      if (current.is(BlockTags.LOGS)) {
        logs.add(p);
        continue;
      }
      int depth = foliage.get(p);
      if (depth >= 7 || !treeBlock(current)) continue;
      for (Direction d : Direction.values()) {
        BlockPos q = p.relative(d);
        if (foliage.putIfAbsent(q, depth + 1) == null) queue.add(q);
      }
      if (foliage.size() > 8192) {
        blocked(worker, p, "canopy exceeds safe scan bound");
        return true;
      }
    }
    // Unsupported natural leaf remnants have no trunk to finish. Ordinary bounded clearing
    // can remove them; persistent/player-placed foliage was rejected above.
    if (logs.isEmpty() && state.is(BlockTags.LEAVES)) return false;
    Set<BlockPos> seen = new HashSet<>();
    queue.addAll(logs);
    String failure = "tree cannot be identified completely";
    BlockPos failureAt = at;
    while (!queue.isEmpty()) {
      BlockPos p = queue.remove();
      if (!seen.add(p)) continue;
      if (!level.hasChunkAt(p)) {
        blocked(worker, p, "unloaded trunk extent");
        return true;
      }
      if (!level.getBlockState(p).is(BlockTags.LOGS)) continue;
      if (Math.abs(p.getX() - at.getX()) > 24
          || Math.abs(p.getZ() - at.getZ()) > 24
          || Math.abs(p.getY() - at.getY()) > 64
          || seen.size() > 8192) {
        blocked(worker, p, "connected wood exceeds safe bounds");
        return true;
      }
      if (TreeFinder.isRoot(level, p)) {
        var found = TreeFinder.inspect(level, p, null, project);
        if (found.tree() != null) {
          var tree = found.tree();
          List<BlockPos> crown = TreeFinder.exclusiveCrown(level, tree);
          if (crown == null) {
            blocked(worker, p, "canopy support crosses unloaded chunks");
            return true;
          }
          Set<BlockPos> all = new HashSet<>(tree.logs());
          all.addAll(crown);
          if (all.contains(at)) {
            begin(worker, tree.root(), all);
            return true;
          }
          if (tree.leaves().contains(at))
            failure = "shared canopy is supported by a neighboring tree";
        } else {
          failure = found.reason();
          failureAt = found.blocker() == null ? p : found.blocker();
        }
      }
      for (int dx = -1; dx <= 1; dx++)
        for (int dy = -1; dy <= 1; dy++)
          for (int dz = -1; dz <= 1; dz++) {
            if (dx == 0 && dy == 0 && dz == 0) continue;
            BlockPos q = p.offset(dx, dy, dz);
            if (!seen.contains(q)) queue.add(q);
          }
    }
    // Truly loose one/two-block remnants have no tree identity. Clear both as one bounded job.
    List<BlockPos> loose =
        seen.stream().filter(p -> level.getBlockState(p).is(BlockTags.LOGS)).toList();
    if (state.is(BlockTags.LOGS)
        && loose.size() <= 2
        && !loose.isEmpty()
        && loose.stream().noneMatch(p -> TreeFinder.isRoot(level, p))) {
      begin(worker, at, new HashSet<>(loose));
      return true;
    }
    blocked(worker, failureAt, failure);
    return true;
  }

  private boolean safe(Lumberton worker, BlockPos pos, BlockState expected) {
    ServerLevel level = (ServerLevel) worker.level();
    if (!level.hasChunkAt(pos)) {
      blocked(worker, pos, "unloaded block");
      return false;
    }
    BlockState current = level.getBlockState(pos);
    if (current.isAir()) return true;
    if (current.getBlock() != expected.getBlock()
        || current.hasBlockEntity()
        || !current.getFluidState().isEmpty()
        || current.getDestroySpeed(level, pos) < 0
        || !project.workAllowed(level, pos)
        || project.preserveDuringClearing(level, pos)
        || SourceReserves.get(level).isPlacedLog(pos.asLong())
        || SourceReserves.get(level).isPlacedPlant(pos.asLong())
        || Timber.reserves(level, pos, null)
        || WorldData.get(level).reservations.containsKey(pos.asLong())
            && !project.id.equals(WorldData.get(level).reservations.get(pos.asLong()))
        || MiningRules.breakPermission(worker, pos, current) < 0) {
      blocked(worker, pos, "block changed, reserved, protected or unbreakable");
      return false;
    }
    return true;
  }

  private void begin(Lumberton worker, BlockPos base, Set<BlockPos> all) {
    ServerLevel level = (ServerLevel) worker.level();
    for (BlockPos p : all) if (!safe(worker, p, level.getBlockState(p))) return;
    // The whole authorized tree is cleared from the construction perimeter, without supports.
    root = base.immutable();
    extent.addAll(all);
    List<BlockPos> ordered =
        all.stream()
            .sorted(
                Comparator.comparingInt((BlockPos p) -> p.getY())
                    .reversed()
                    .thenComparingLong(BlockPos::asLong))
            .toList();
    for (BlockPos p : ordered) remaining.put(p.immutable(), level.getBlockState(p));
    if (!WorldData.get(level).reserve(all, project.id)) {
      blocked(worker, base, "tree is already reserved");
      remaining.clear();
      extent.clear();
      root = null;
      return;
    }
    WorldData.get(level).setDirty();
    worker.state("Preparing whole-tree construction cleanup");
  }

  public void tick(Lumberton worker) {
    ServerLevel level = (ServerLevel) worker.level();
    if (level.getGameTime() < retryAt) {
      report(worker);
      return;
    }
    // Recheck the remaining extent before each cut: changed protection pauses the journal.
    for (var entry : remaining.entrySet())
      if (!safe(worker, entry.getKey(), entry.getValue())) return;
    remaining.entrySet().removeIf(e -> level.getBlockState(e.getKey()).isAir());
    if (remaining.isEmpty()) {
      WorldData.get(level).reservations.values().removeIf(project.id::equals);
      extent.clear();
      root = null;
      WorldData.get(level).setDirty();
      return;
    }
    BlockPos target = remaining.keySet().iterator().next();
    if (!project.clearingStance(worker, target) || !project.actionReady(worker)) return;
    project.clearObstacle(worker, target, level.getBlockState(target));
    if (level.getBlockState(target).isAir()) {
      remaining.remove(target);
      WorldData.get(level).reservations.remove(target.asLong(), project.id);
      WorldData.get(level).setDirty();
      if (remaining.isEmpty()) {
        WorldData.get(level).reservations.values().removeIf(project.id::equals);
        extent.clear();
        root = null;
      }
    }
  }

  public CompoundTag save() {
    CompoundTag n = new CompoundTag();
    if (root != null) n.putLong("Root", root.asLong());
    ListTag blocks = new ListTag();
    remaining.forEach(
        (pos, state) -> {
          CompoundTag b = new CompoundTag();
          b.putLong("Pos", pos.asLong());
          b.put("State", NbtUtils.writeBlockState(state));
          blocks.add(b);
        });
    n.put("Remaining", blocks);
    n.putLongArray("Extent", extent.stream().mapToLong(BlockPos::asLong).toArray());
    return n;
  }

  public void load(CompoundTag n) {
    root = n.contains("Root") ? BlockPos.of(n.getLong("Root")) : null;
    remaining.clear();
    extent.clear();
    for (Tag value : n.getList("Remaining", Tag.TAG_COMPOUND)) {
      CompoundTag b = (CompoundTag) value;
      remaining.put(
          BlockPos.of(b.getLong("Pos")),
          NbtUtils.readBlockState(
              net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup(),
              b.getCompound("State")));
    }
    for (long p : n.getLongArray("Extent")) extent.add(BlockPos.of(p));
    if (root == null && !remaining.isEmpty()) root = remaining.keySet().iterator().next();
  }
}
