package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;

/** A fixed footprint, one complete horizontal layer at a time, with expiring cell leases. */
public final class QuarryPlan {
  static final int CAVE_MIN_HEIGHT = 3;
  static final int VOID_RECHECK_TICKS = 20;
  private static final String VOID_WARNING = "Void detected at ";
  private long nextVoidCheck = Long.MIN_VALUE;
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
  public final Set<Long> acknowledged = new HashSet<>(), discoveries = new HashSet<>();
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

  public void acknowledge(ServerLevel level) {
    ArrayDeque<BlockPos> todo = new ArrayDeque<>();
    discoveries.forEach(p -> todo.add(BlockPos.of(p)));
    int budget = 4096;
    while (!todo.isEmpty() && budget-- > 0) {
      BlockPos p = todo.removeFirst();
      if (!level.hasChunkAt(p)
          || p.getY() > topY
          || p.getY() < level.getMinBuildHeight()
          || !level.getBlockState(p).isAir()
          || !acknowledged.add(p.asLong())) continue;
      for (Direction d : Direction.values()) {
        BlockPos n = p.relative(d);
        if (n.getX() >= minimum.getX() - 16
            && n.getX() <= maximum.getX() + 16
            && n.getZ() >= minimum.getZ() - 16
            && n.getZ() <= maximum.getZ() + 16) todo.addLast(n);
      }
    }
    discoveries.clear();
  }

  public String cave(ServerLevel level, MinePlan mine, BlockPos target) {
    List<BlockPos> cells = new ArrayList<>(List.of(target, target.below()));
    for (Direction d : Direction.Plane.HORIZONTAL) cells.add(target.relative(d));
    return inspectVoid(level, mine, cells);
  }

  /** The warning belongs to the shared quarry, including workers assigned after it paused. */
  public boolean refreshVoidPause(ServerLevel level, MinePlan mine) {
    if (!mine.paused
        || !mine.reason.startsWith(VOID_WARNING)
        || discoveries.isEmpty()
        || level.getGameTime() < nextVoidCheck) return false;
    nextVoidCheck = level.getGameTime() + VOID_RECHECK_TICKS;
    Set<Long> previous = Set.copyOf(discoveries);
    String previousReason = mine.reason;
    String warning =
        inspectVoid(
            level,
            mine,
            previous.stream()
                .map(BlockPos::of)
                .sorted(
                    Comparator.comparingInt((BlockPos p) -> Math.abs(p.getY() - y()))
                        .thenComparing(Comparator.naturalOrder()))
                .toList());
    // An unloaded repair cannot be confirmed; preserve its saved warning and discoveries.
    if (warning.equals("Area unloaded")) return false;
    if (warning.isEmpty()) {
      mine.paused = false;
      mine.reason = "Quarry ready";
      mine.revision++;
    } else mine.reason = warning;
    return !mine.paused || !previousReason.equals(mine.reason) || !previous.equals(discoveries);
  }

  private String inspectVoid(ServerLevel level, MinePlan mine, Collection<BlockPos> cells) {
    for (BlockPos p : cells) if (!level.hasChunkAt(p)) return "Area unloaded";
    Set<Long> current = new HashSet<>(), columns = new HashSet<>();
    BlockPos found = null;
    for (BlockPos p : cells) {
      if (columns.contains(p.atY(0).asLong()) || !unknownAir(level, mine, p)) continue;
      List<BlockPos> column = new ArrayList<>(List.of(p));
      // Count the contiguous column in both directions: the first exposed cell can
      // be at its foot, middle or ceiling. Known excavation and surface sky do not
      // turn a one-block pocket into a cave. At most five cells are read per seed.
      for (Direction direction : List.of(Direction.DOWN, Direction.UP)) {
        for (int distance = 1;
            distance < CAVE_MIN_HEIGHT && column.size() < CAVE_MIN_HEIGHT;
            distance++) {
          BlockPos next = p.relative(direction, distance);
          if (!unknownAir(level, mine, next)) break;
          column.add(next);
        }
      }
      if (column.size() >= CAVE_MIN_HEIGHT) {
        // Keep one three-block witness per column; repeated checks must not grow into a cave scan.
        columns.add(p.atY(0).asLong());
        column.forEach(cell -> current.add(cell.asLong()));
        if (found == null) found = p;
      }
    }
    discoveries.clear();
    discoveries.addAll(current);
    return found == null ? "" : VOID_WARNING + found.toShortString() + " — inspect and resume";
  }

  private boolean unknownAir(ServerLevel level, MinePlan mine, BlockPos pos) {
    return pos.getY() <= topY
        && pos.getY() >= level.getMinBuildHeight()
        && !mine.passage.contains(pos.asLong())
        && !acknowledged.contains(pos.asLong())
        && level.getBlockState(pos).isAir();
  }

  public CompoundTag save() {
    CompoundTag n = new CompoundTag();
    n.putLong("Minimum", minimum.asLong());
    n.putLong("Maximum", maximum.asLong());
    n.putInt("TopY", topY);
    n.putInt("Layer", layer);
    n.putInt("BottomY", bottomY);
    n.putBoolean("Complete", complete);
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
    n.putLongArray("Acknowledged", acknowledged.stream().mapToLong(Long::longValue).toArray());
    n.putLongArray("Discoveries", discoveries.stream().mapToLong(Long::longValue).toArray());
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
    for (long p : n.getLongArray("Acknowledged")) plan.acknowledged.add(p);
    for (long p : n.getLongArray("Discoveries")) plan.discoveries.add(p);
    for (long p : n.getLongArray("Plugs")) plan.plugs.add(p);
    return plan;
  }
}
