package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;

/** A fixed footprint, one complete horizontal layer at a time, with expiring cell leases. */
public final class QuarryPlan {
  private static final int BEDROCK_BUFFER = 3;
  private int checkedCutY = Integer.MAX_VALUE;
  private long nextBedrockCheck = Long.MIN_VALUE;
  public int bedrockY = Integer.MIN_VALUE;

  boolean bedrockComplete() {
    return bedrockY != Integer.MIN_VALUE;
  }

  /** Check the next excavation and three intact layers below it, shared by all miners. */
  boolean canExcavate(Station site, int lowestCutY) {
    if (bedrockComplete()) return false;
    var level = (ServerLevel) site.getLevel();
    if (checkedCutY == lowestCutY && level.getGameTime() < nextBedrockCheck) return true;
    List<BlockPos> columns = new ArrayList<>(231);
    for (int i = 0; i < 225; i++) columns.add(cell(site.mine, i));
    columns.addAll(elevatorFootprint);
    // Never cache an incomplete survey or force-load a chunk to inspect it.
    if (columns.stream().anyMatch(p -> !level.hasChunkAt(p))) return false;
    for (int height = Math.max(y(), lowestCutY);
        height >= Math.max(level.getMinBuildHeight(), lowestCutY - BEDROCK_BUFFER);
        height--)
      for (BlockPos column : columns)
        if (level.getBlockState(column.atY(height)).is(Blocks.BEDROCK)) {
          finishAtBedrock(site, height);
          return false;
        }
    checkedCutY = lowestCutY;
    nextBedrockCheck = level.getGameTime() + 20;
    return true;
  }

  void finishAtBedrock(Station site, int height) {
    if (bedrockComplete()) return;
    bedrockY = height;
    complete = true;
    completionReason = "Quarry complete: bedrock safety limit";
    refilled.clear();
    claims.clear();
    expires.clear();
    rows.clear();
    rowExpires.clear();
    extensionWorker = null;
    extensionUntil = 0;
    site.mine.reason = completionReason;
    site.mine.revision++;
    site.changed();
    WorldData.get((ServerLevel) site.getLevel()).setDirty();
  }

  private long nextRefillCheck = Long.MIN_VALUE;
  private final Map<Integer, BlockPos> refilled = new HashMap<>();

  /** Native heightmaps make the usual open-pit check one lookup per column, once a second. */
  void refreshRefills(ServerLevel level, MinePlan mine, boolean force) {
    if (bedrockComplete()) return;
    if (!force && level.getGameTime() < nextRefillCheck) return;
    nextRefillCheck = level.getGameTime() + 20;
    boolean previouslyEmpty = refilled.isEmpty();
    for (int i = 0; i < 225; i++) {
      BlockPos p = highest(level, mine, i);
      if (p != null && (p.getY() > y() || done.get(i) && !unbreakable.get(i))) refilled.put(i, p);
      else if (level.hasChunkAt(cell(mine, i))) refilled.remove(i);
    }
    if (previouslyEmpty && !refilled.isEmpty()) {
      claims.clear();
      rows.clear();
    }
  }

  static boolean ignored(net.minecraft.world.level.block.state.BlockState state) {
    return state.getBlock() instanceof net.minecraft.world.level.block.TorchBlock;
  }

  private BlockPos highest(ServerLevel level, MinePlan mine, int index) {
    BlockPos column = cell(mine, index);
    if (!level.hasChunkAt(column)) return null;
    var chunk = level.getChunkAt(column);
    int highest =
        Math.min(
            topY + 1,
            chunk.getHeight(
                net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,
                column.getX(),
                column.getZ()));
    // A roof outside the excavation is not part of the pit. Bound any fallback to its depth.
    for (int height = highest; height >= Math.max(y(), bottomY); height--) {
      BlockPos p = column.atY(height);
      var state = chunk.getBlockState(p);
      if (!state.isAir()
          && !ignored(state)
          && !mine.supports.contains(p.asLong())
          && state.getDestroySpeed(level, p) >= 0) return p;
    }
    return null;
  }

  boolean hasRefills() {
    return !refilled.isEmpty();
  }

  /** Do not cut beneath a block added since the last shared sweep. */
  boolean refilledAbove(ServerLevel level, MinePlan mine, int index) {
    BlockPos p = highest(level, mine, index);
    if (p == null || p.getY() <= y()) return false;
    refilled.put(index, p);
    return true;
  }

  BlockPos claimRefill(Lumberton worker, Station site) {
    long now = worker.level().getGameTime();
    var level = (ServerLevel) worker.level();
    claims
        .keySet()
        .removeIf(
            i ->
                expires.getOrDefault(i, 0L) <= now
                    || !site.workers.contains(claims.get(i))
                    || !(level.getEntity(claims.get(i)) instanceof Lumberton live)
                    || !live.isAlive());
    int highest =
        refilled.values().stream().mapToInt(BlockPos::getY).max().orElse(Integer.MIN_VALUE);
    var choices =
        refilled.entrySet().stream()
            .filter(e -> e.getValue().getY() == highest)
            .sorted(
                Comparator.<Map.Entry<Integer, BlockPos>>comparingInt(
                        e -> worker.getUUID().equals(claims.get(e.getKey())) ? 0 : 1)
                    .thenComparingDouble(
                        e ->
                            worker.distanceToSqr(
                                net.minecraft.world.phys.Vec3.atCenterOf(e.getValue()))))
            .toList();
    for (var entry : choices) {
      UUID owner = claims.get(entry.getKey());
      if (owner != null && !owner.equals(worker.getUUID())) continue;
      if (occupied(worker, entry.getValue())) {
        requestClear(worker, entry.getValue());
        continue;
      }
      release(worker.getUUID());
      claims.put(entry.getKey(), worker.getUUID());
      expires.put(entry.getKey(), now + 100);
      return entry.getValue();
    }
    return null;
  }

  void finishRefill(BlockPos p) {
    refilled
        .entrySet()
        .removeIf(
            e -> {
              if (!e.getValue().equals(p)) return false;
              claims.remove(e.getKey());
              return true;
            });
    nextRefillCheck = Long.MIN_VALUE;
  }

  public BlockPos minimum, maximum;
  public int topY, layer, bottomY;
  public boolean complete, excavatedLayer, excavatedAny;
  public String completionReason = "";
  public boolean recovered;
  public int elevatorDepth;
  public List<BlockPos> elevatorFootprint = List.of();
  public UUID extensionWorker;
  public long extensionUntil;
  public final BitSet done = new BitSet(225), unbreakable = new BitSet(225);
  public final Set<Long> plugs = new HashSet<>();
  private final Map<Integer, UUID> claims = new HashMap<>();
  private final Map<Integer, Long> expires = new HashMap<>();
  private final Map<Integer, UUID> rows = new HashMap<>();
  private final Map<Integer, Long> rowExpires = new HashMap<>();

  /** Preserve saved cell indices while visiting physical rows in alternating directions. */
  static int rowCell(int row, int step) {
    int side = row % 2 == 0 ? step - 7 : 7 - step;
    return row * 15 + (side < 0 ? -side * 2 - 1 : side * 2);
  }

  public static final List<Item> FILLERS =
      List.of(
          Items.COBBLESTONE,
          Items.DIRT,
          Items.COBBLED_DEEPSLATE,
          Items.DEEPSLATE,
          Items.TUFF,
          Items.ANDESITE,
          Items.DIORITE,
          Items.GRANITE,
          Items.STONE);

  public static QuarryPlan create(ServerLevel level, BuildingProject project) {
    QuarryPlan plan = new QuarryPlan();
    var bounds = new SiteLayout(project, level).quarry();
    plan.minimum = new BlockPos((int) bounds.minX, 0, (int) bounds.minZ);
    plan.maximum = new BlockPos((int) bounds.maxX - 1, 0, (int) bounds.maxZ - 1);
    if (plan.maximum.getX() - plan.minimum.getX() != 14
        || plan.maximum.getZ() - plan.minimum.getZ() != 14)
      throw new IllegalStateException("Quarry blueprint must define a 15 by 15 excavation");
    plan.topY = (int) bounds.minY - 1;
    plan.recovered = true;
    plan.elevatorFootprint = new QuarryElevatorLayout(project, level).floor;
    plan.bottomY = level.getMinBuildHeight();
    return plan;
  }

  public int y() {
    return topY - layer;
  }

  public boolean contains(BlockPos p) {
    return p.getX() >= minimum.getX()
        && p.getX() <= maximum.getX()
        && p.getZ() >= minimum.getZ()
        && p.getZ() <= maximum.getZ();
  }

  public boolean accessCell(MinePlan mine, BlockPos p) {
    return elevatorFootprint.stream()
        .anyMatch(cell -> cell.getX() == p.getX() && cell.getZ() == p.getZ());
  }

  private long nextShaftCheck = Long.MIN_VALUE;
  private BlockPos shaftRepair;

  // Use the saved deck coordinates so the wall follows the actual shaft in older villages.
  private List<BlockPos> casingColumns;

  void restoreMissingFootprint(Station site) {
    if (!elevatorFootprint.isEmpty() || site.project() == null) return;
    var level = (ServerLevel) site.getLevel();
    if (!site.project().template(level).worksite().has("elevator")) return;
    elevatorFootprint = new QuarryElevatorLayout(site.project(), level).floor;
    casingColumns = null;
    site.changed();
  }
  List<BlockPos> casingColumns() {
    if (casingColumns == null) {
      Set<BlockPos> outside = new LinkedHashSet<>();
      for (var deck : elevatorFootprint)
        for (var side : Direction.Plane.HORIZONTAL) {
          var p = deck.relative(side);
          if (!contains(p) && !elevatorFootprint.contains(p)) outside.add(p);
        }
      casingColumns = List.copyOf(outside);
    }
    return casingColumns;
  }

  boolean casingColumn(BlockPos p) {
    return !elevatorFootprint.isEmpty()
        && casingColumns().contains(p.atY(elevatorFootprint.get(0).getY()));
  }

  static boolean casingGap(ServerLevel level, BlockPos p) {
    var state = level.getBlockState(p);
    return state.isAir() || !state.getFluidState().isEmpty();
  }

  private long nextCasingCheck = Long.MIN_VALUE;
  private int checkedDepth = -1;
  private final List<BlockPos> casingGaps = new ArrayList<>();

  // Share the survey across the crew. The world is authoritative after reload or a denied placement.
  List<BlockPos> casingGaps(ServerLevel level) {
    if (elevatorFootprint.isEmpty()) return List.of();
    int top = elevatorFootprint.get(0).getY();
    if (level.getGameTime() >= nextCasingCheck || checkedDepth != elevatorDepth) {
      casingGaps.clear();
      int bottom = Math.max(level.getMinBuildHeight(), top - elevatorDepth);
      for (var column : casingColumns()) {
        if (!level.hasChunkAt(column)) continue;
        for (int y = bottom; y < top; y++) {
          var p = column.atY(y);
          if (casingGap(level, p)) casingGaps.add(p);
        }
      }
      if (bottom > level.getMinBuildHeight())
        for (var deck : elevatorFootprint) {
          var p = deck.atY(bottom - 1);
          if (level.hasChunkAt(p) && casingGap(level, p)) casingGaps.add(p);
        }
      checkedDepth = elevatorDepth;
      nextCasingCheck = level.getGameTime() + 20;
    }
    return casingGaps;
  }

  // A saved quarry may already have published this stop before water reached the shaft.
  BlockPos shaftRepair(ServerLevel level) {
    if (shaftRepair != null && level.hasChunkAt(shaftRepair)
        && (!level.getFluidState(shaftRepair).isEmpty()
            || plugs.contains(shaftRepair.asLong()) && !level.isEmptyBlock(shaftRepair))) return shaftRepair;
    shaftRepair = null;
    if (elevatorFootprint.isEmpty() || level.getGameTime() < nextShaftCheck) return null;
    nextShaftCheck = level.getGameTime() + 20;
    int top = elevatorFootprint.get(0).getY();
    for (int y = top + 1; y >= top - elevatorDepth; y--)
      for (var column : elevatorFootprint) {
        var cell = column.atY(y);
        if (level.hasChunkAt(cell) && (!level.getFluidState(cell).isEmpty()
            || plugs.contains(cell.asLong()) && !level.isEmptyBlock(cell))) {
          shaftRepair = cell;
          return cell;
        }
      }
    return null;
  }

  boolean needsRideUp(MinePlan mine, Lumberton worker) {
    var feet = worker.blockPosition();
    return worker.getVehicle() instanceof QuarryElevator || worker.elevatorExit != null
        || accessCell(mine, feet) || contains(feet) && worker.getY() < topY + .8;
  }

  // A solid face contains the neighboring deposit until the miner opens this cut.
  boolean containsFluidBehind(ServerLevel level, BlockPos cut, Direction face) {
    var state = level.getBlockState(cut);
    return face != Direction.UP && contains(cut) && state.getFluidState().isEmpty()
        && state.isFaceSturdy(level, cut, face);
  }

  public BlockPos cell(MinePlan mine, int index) {
    int offset = index % 15;
    int side = offset == 0 ? 0 : (offset + 1) / 2 * (offset % 2 == 1 ? -1 : 1);
    return mine.entrance
        .relative(mine.forward, index / 15 + 1)
        .relative(mine.forward.getClockWise(), side)
        .atY(y());
  }

  public int claim(Lumberton worker, Station site) {
    long now = worker.level().getGameTime();
    var level = (ServerLevel) worker.level();
    rows.keySet()
        .removeIf(
            row ->
                rowExpires.getOrDefault(row, 0L) <= now
                    || !site.workers.contains(rows.get(row))
                    || !(level.getEntity(rows.get(row)) instanceof Lumberton live)
                    || !live.isAlive()
                    || java.util.stream.IntStream.range(0, 15)
                        .allMatch(step -> done.get(rowCell(row, step))));
    claims
        .keySet()
        .removeIf(
            i ->
                done.get(i)
                    || expires.getOrDefault(i, 0L) <= now
                    || !site.workers.contains(claims.get(i))
                    || !(level.getEntity(claims.get(i)) instanceof Lumberton live)
                    || !live.isAlive());
    claims
        .keySet()
        .removeIf(
            i -> claims.get(i).equals(worker.getUUID()) && occupied(worker, cell(site.mine, i)));
    for (var entry : claims.entrySet())
      if (entry.getValue().equals(worker.getUUID())) {
        expires.put(entry.getKey(), now + 100);
        rowExpires.put(entry.getKey() / 15, now + 100);
        return entry.getKey();
      }
    Integer assigned =
        rows.entrySet().stream()
            .filter(e -> e.getValue().equals(worker.getUUID()))
            .map(Map.Entry::getKey)
            .findFirst()
            .orElse(null);
    List<Integer> choices = new ArrayList<>();
    for (int row = 0; row < 15; row++) if (!rows.containsKey(row)) choices.add(row);
    choices.sort(
        Comparator.comparingDouble(
            row -> {
              double score =
                  worker.distanceToSqr(
                      net.minecraft.world.phys.Vec3.atCenterOf(cell(site.mine, rowCell(row, 0))));
              for (int busy : rows.keySet()) score += 500.0 / (1 + Math.abs(busy - row));
              return score;
            }));
    if (assigned != null) choices.add(0, assigned);
    for (int row : choices) {
      for (int step = 0; step < 15; step++) {
        int i = rowCell(row, step);
        if (!done.get(i) && !claims.containsKey(i) && !occupied(worker, cell(site.mine, i))) {
          rows.values().removeIf(worker.getUUID()::equals);
          rows.put(row, worker.getUUID());
          rowExpires.put(row, now + 100);
          claims.put(i, worker.getUUID());
          expires.put(i, now + 100);
          return i;
        }
      }
    }
    // No alternative remains. Ask a same-worksite miner to leave the block intact and move aside.
    for (int row : choices)
      for (int step = 0; step < 15; step++) {
        int i = rowCell(row, step);
        if (!done.get(i) && !claims.containsKey(i)) requestClear(worker, cell(site.mine, i));
      }
    return -1;
  }

  private List<net.minecraft.world.entity.LivingEntity> occupants(Lumberton worker, BlockPos cell) {
    var box = new net.minecraft.world.phys.AABB(cell);
    return worker
        .level()
        .getEntitiesOfClass(
            net.minecraft.world.entity.LivingEntity.class,
            box.expandTowards(0, 1.1, 0),
            e ->
                e != worker
                    && e.isAlive()
                    && !e.isSpectator()
                    && (e.getBoundingBox().intersects(box)
                        || e.getBoundingBox().move(0, -.1, 0).intersects(box)));
  }

  private boolean occupied(Lumberton worker, BlockPos cell) {
    return !occupants(worker, cell).isEmpty();
  }

  private void requestClear(Lumberton worker, BlockPos cell) {
    for (var occupant : occupants(worker, cell))
      if (occupant instanceof Lumberton other
          && other.job() == WorkerJob.QUARRYTON
          && Objects.equals(other.owner, worker.owner)
          && Objects.equals(other.totemId, worker.totemId)) other.mining.clearWorkPosition(cell);
  }

  public void defer(Lumberton worker, BlockPos cell) {
    claims.values().removeIf(worker.getUUID()::equals);
    requestClear(worker, cell);
  }

  public void release(UUID worker) {
    claims.values().removeIf(worker::equals);
    rows.values().removeIf(worker::equals);
  }

  public void finish(int index, boolean bedrock) {
    done.set(index);
    if (bedrock) unbreakable.set(index);
    claims.remove(index);
    expires.remove(index);
  }

  public void next() {
    layer++;
    excavatedLayer = false;
    done.clear();
    unbreakable.clear();
    claims.clear();
    expires.clear();
    rows.clear();
    rowExpires.clear();
  }

  /** Recheck obsolete automatic warnings using the current lining rules. */
  boolean clearLegacyHazardPause(MinePlan mine) {
    if (!mine.paused || !(mine.reason.startsWith("Void detected")
        || mine.reason.startsWith("Fluid outside the quarry boundary"))) return false;
    mine.paused = false;
    mine.reason = "Quarry ready";
    mine.revision++;
    return true;
  }

  static String pauseAction(MinePlan mine) {
    return !mine.paused
        ? "Pause Excavation"
        : mine.reason.equals("Quarry paused") ? "Resume Excavation" : "Clear Warning & Resume";
  }

  /** A cell owns only its directly adjacent outside wall positions. */
  List<BlockPos> walls(BlockPos cell) {
    if (!contains(cell)) return List.of();
    int dx = cell.getX() == minimum.getX() ? -1 : cell.getX() == maximum.getX() ? 1 : 0;
    int dz = cell.getZ() == minimum.getZ() ? -1 : cell.getZ() == maximum.getZ() ? 1 : 0;
    List<BlockPos> result = new ArrayList<>(2);
    if (dx != 0) result.add(cell.offset(dx, 0, 0));
    if (dz != 0) result.add(cell.offset(0, 0, dz));
    return result;
  }

  boolean ring(BlockPos p) {
    boolean xInside = p.getX() >= minimum.getX() && p.getX() <= maximum.getX();
    boolean zInside = p.getZ() >= minimum.getZ() && p.getZ() <= maximum.getZ();
    return zInside && (p.getX() == minimum.getX() - 1 || p.getX() == maximum.getX() + 1)
        || xInside && (p.getZ() == minimum.getZ() - 1 || p.getZ() == maximum.getZ() + 1);
  }

  boolean liningAccess(Station site, BlockPos p) {
    if (accessCell(site.mine, p) || site.mine.supports.contains(p.asLong())) return true;
    if (site.project() == null) return false;
    var layout = new QuarryElevatorLayout(site.project(), (ServerLevel) site.getLevel());
    return java.util.stream.Stream.of(layout.upper, layout.lower, layout.gates)
        .flatMap(Collection::stream)
        .anyMatch(v -> v.getX() == p.getX() && v.getZ() == p.getZ());
  }

  // Underground shaft casing borders the six deck columns. The open landing is inside the pit.
  boolean fluidWall(Station site, BlockPos p) {
    if (contains(p) || accessCell(site.mine, p) || site.getLevel().getFluidState(p).isEmpty())
      return false;
    if (p.getY() < topY && casingColumn(p)) return true;
    return ring(p) && !liningAccess(site, p);
  }

  boolean wallOre(Station site, BlockPos pos) {
    return pos.getY() == y() && ring(pos) && !liningAccess(site, pos)
        && site.getLevel().getBlockState(pos).is(net.minecraftforge.common.Tags.Blocks.ORES);
  }

  /** Only the first water block directly behind an intact side wall belongs to this repair. */
  boolean backingWater(Station site, BlockPos water) {
    var level = site.getLevel();
    if (water.getY() != y() || !level.getFluidState(water).is(net.minecraft.tags.FluidTags.WATER))
      return false;
    for (var inward : Direction.Plane.HORIZONTAL) {
      var wall = water.relative(inward);
      if (!ring(wall) || !contains(wall.relative(inward)) || liningAccess(site, wall)) continue;
      return level.getBlockState(wall).isFaceSturdy(level, wall, inward);
    }
    return false;
  }

  boolean wallPlacement(Station site, MinePlan.Task task) {
    if (task.activity().equals("Sealing water behind quarry wall"))
      return task.placement() && task.place().is(Blocks.COBBLESTONE) && backingWater(site, task.pos());
    if (task.activity().equals("Lining quarry elevator shaft") && task.placement()
        && task.place().is(Blocks.COBBLESTONE) && !elevatorFootprint.isEmpty()) {
      int top = elevatorFootprint.get(0).getY();
      var p = task.pos();
      int bottom = top - elevatorDepth;
      // A pending extension may cover more than one layer when upgrading an old shaft.
      int nextBottom = extensionWorker == null ? bottom : Math.min(bottom, y() - 2);
      return casingGap((ServerLevel) site.getLevel(), p)
          && (p.getY() < top && p.getY() >= nextBottom && casingColumn(p)
              || p.getY() < bottom && p.getY() >= nextBottom - 1 && accessCell(site.mine, p));
    }
    return task.placement()
        && task.activity().equals("Lining quarry wall")
        && task.place().is(Blocks.COBBLESTONE)
        && (task.pos().getY() == y() && ring(task.pos()) && !liningAccess(site, task.pos())
            || task.pos().getY() <= topY + 1 && fluidWall(site, task.pos()));
  }

  public CompoundTag save() {
    CompoundTag n = new CompoundTag();
    n.putLong("Minimum", minimum.asLong());
    n.putLong("Maximum", maximum.asLong());
    n.putInt("TopY", topY);
    n.putInt("Layer", layer);
    n.putInt("BottomY", bottomY);
    n.putBoolean("Complete", complete);
    if (bedrockComplete()) n.putInt("BedrockY", bedrockY);
    n.putBoolean("Recovered", recovered);
    n.putBoolean("FloorAligned", true);
    n.putInt("ElevatorDepth", elevatorDepth);
    n.putLongArray(
        "ElevatorFootprint", elevatorFootprint.stream().mapToLong(BlockPos::asLong).toArray());
    if (extensionWorker != null) n.putUUID("ExtensionWorker", extensionWorker);
    n.putLong("ExtensionUntil", extensionUntil);
    n.putBoolean("ExcavatedLayer", excavatedLayer);
    n.putBoolean("ExcavatedAny", excavatedAny);
    n.putString("CompletionReason", completionReason);
    n.putLongArray("Done", done.toLongArray());
    n.putLongArray("Unbreakable", unbreakable.toLongArray());
    n.putLongArray("Plugs", plugs.stream().mapToLong(Long::longValue).toArray());
    return n;
  }

  public static QuarryPlan load(CompoundTag n) {
    QuarryPlan plan = new QuarryPlan();
    plan.minimum = BlockPos.of(n.getLong("Minimum"));
    plan.maximum = BlockPos.of(n.getLong("Maximum"));
    plan.topY = n.getInt("TopY");
    plan.layer = Math.max(0, n.getInt("Layer"));
    plan.bottomY = n.getInt("BottomY");
    plan.complete = n.getBoolean("Complete");
    if (n.contains("BedrockY")) plan.bedrockY = n.getInt("BedrockY");
    plan.recovered = n.getBoolean("Recovered") && n.getBoolean("FloorAligned");
    plan.elevatorDepth = Math.max(0, n.getInt("ElevatorDepth"));
    plan.elevatorFootprint =
        Arrays.stream(n.getLongArray("ElevatorFootprint")).mapToObj(BlockPos::of).toList();
    if (n.hasUUID("ExtensionWorker")) plan.extensionWorker = n.getUUID("ExtensionWorker");
    plan.extensionUntil = n.getLong("ExtensionUntil");
    plan.excavatedLayer = n.getBoolean("ExcavatedLayer");
    plan.excavatedAny = n.getBoolean("ExcavatedAny");
    plan.completionReason = n.getString("CompletionReason");
    plan.done.or(BitSet.valueOf(n.getLongArray("Done")));
    plan.unbreakable.or(BitSet.valueOf(n.getLongArray("Unbreakable")));
    for (long p : n.getLongArray("Plugs")) plan.plugs.add(p);
    return plan;
  }
}
