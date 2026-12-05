package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.shapes.*;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.registries.RegistryObject;

/** A durable recovery journal owns the inventory before any grave blocks are placed. */
public final class Graves extends SavedData {
  public static final RegistryObject<Block> STONE = Automatons.BLOCKS.register("gravestone", GravestoneBlock::new);
  public static void register() { Automatons.ITEMS.register("gravestone", () -> new BlockItem(STONE.get(), new Item.Properties())); }
  private final Map<UUID, CompoundTag> pending = new LinkedHashMap<>();
  private final Set<UUID> completed = new HashSet<>();
  private final Set<Long> played = new HashSet<>();
  final Map<Long, Funeral> funerals = new LinkedHashMap<>();
  private int retryCursor;
  final Map<UUID, List<Visit>> visits = new LinkedHashMap<>();

  static final class Funeral {
    final UUID town;
    long soundUntil;
    Funeral(UUID town) { this.town = town; }
  }

  /** A separate countdown per visitor; an unloaded worker does not consume its silence time. */
  static final class Visit {
    final BlockPos grave;
    long morning;
    BlockPos spot;
    int remaining = 500;
    boolean arrived;
    Visit(BlockPos grave, long morning) { this.grave = grave; this.morning = morning; }
  }

  Visit next(Lumberton worker) {
    var queue = visits.get(worker.getUUID());
    if (queue == null) return null;
    // Older saves only contained individual visits. Reconstruct their town queue once.
    for (Visit visit : queue) if (!funerals.containsKey(visit.grave.asLong()) && worker.homeId != null) {
      funerals.put(visit.grave.asLong(), new Funeral(worker.homeId));
      setDirty();
    }
    Long first = null;
    for (var entry : funerals.entrySet())
      if (entry.getValue().town.equals(worker.homeId)) { first = entry.getKey(); break; }
    for (Visit visit : queue)
      if (first == null || first == visit.grave.asLong()) {
        if (visit.morning >= 0) {
          if (Threats.afterDusk((ServerLevel) worker.level())) return null;
          visit.morning = -1;
          setDirty();
        }
        return visit;
      }
    return null;
  }

  void finish(UUID worker, Visit visit) {
    var queue = visits.get(worker);
    if (queue != null) { queue.remove(visit); if (queue.isEmpty()) visits.remove(worker); setDirty(); }
  }

  public void cancel(ServerLevel level, BlockPos grave) {
    if (funerals.remove(grave.asLong()) != null) setDirty();
    if (played.remove(grave.asLong())) {
      sound(level, grave, false);
      setDirty();
    }
    var affected = new ArrayList<UUID>();
    visits.forEach((id, queue) -> { if (queue.removeIf(v -> v.grave.equals(grave))) affected.add(id); });
    visits.entrySet().removeIf(e -> e.getValue().isEmpty());
    if (!affected.isEmpty()) setDirty();
    for (UUID id : affected)
      if (level.getEntity(id) instanceof Lumberton worker) worker.mourning.cancel(grave);
  }

  /** The performance belongs to the grave, not to any visitor's shorter countdown. */
  void firstBow(ServerLevel level, BlockPos grave) {
    if (!played.add(grave.asLong())) return;
    Funeral funeral = funerals.get(grave.asLong());
    if (funeral != null) funeral.soundUntil = level.getGameTime() + 800;
    setDirty();
    sound(level, grave, true);
  }

  private static void sound(ServerLevel level, BlockPos grave, boolean start) {
    CompoundTag data = new CompoundTag();
    data.putString("Dimension", level.dimension().location().toString());
    data.putLong("Grave", grave.asLong());
    data.putBoolean("Start", start);
    Network.CHANNEL.send(net.minecraftforge.network.PacketDistributor.DIMENSION.with(level::dimension),
        new Network.ClientData(13, 0, data));
  }

  private void schedule(CompoundTag record, BlockPos grave) {
    if (record.hasUUID("Town")) funerals.putIfAbsent(grave.asLong(), new Funeral(record.getUUID("Town")));
    for (Tag value : record.getList("Audience", Tag.TAG_INT_ARRAY)) {
      UUID id = NbtUtils.loadUUID(value);
      var queue = visits.computeIfAbsent(id, key -> new ArrayList<>());
      if (queue.stream().noneMatch(v -> v.grave.equals(grave)))
        queue.add(new Visit(grave, record.contains("Morning") ? record.getLong("Morning") : -1));
    }
  }

  private static boolean sameTown(Lumberton dead, CompoundTag worker) {
    return dead.homeId != null && worker.hasUUID("HomeId") && dead.homeId.equals(worker.getUUID("HomeId"))
        && dead.owner != null && worker.hasUUID("Owner") && dead.owner.equals(worker.getUUID("Owner"))
        && dead.homeDimension.equals(worker.getString("HomeDimension"));
  }
  public static Graves get(ServerLevel level) {
    return level.getDataStorage().computeIfAbsent(Graves::load, Graves::new, "automatons_graves");
  }

  public static int recoveredCount(int percentile) {
    return percentile < 30 ? 3 : percentile < 65 ? 4 : percentile < 95 ? 5 : 6;
  }

  public void capture(Lumberton worker) {
    UUID id = worker.getUUID();
    if (completed.contains(id) || pending.containsKey(id)) return;
    CompoundTag record = new CompoundTag();
    record.putUUID("Worker", id);
    if (worker.homeId != null) record.putUUID("Town", worker.homeId);
    if (worker.owner != null) record.putUUID("Owner", worker.owner);
    record.putString("Name", worker.getDisplayName().getString());
    record.putLong("Death", worker.blockPosition().asLong());
    record.putLong("Support", BlockPos.containing(worker.getX(), worker.getY() - .01, worker.getZ()).asLong());
    record.putString("Facing", worker.getDirection().getName());
    var level = (ServerLevel) worker.level();
    if (Threats.afterDusk(level)) record.putLong("Morning", (Math.floorDiv(level.getDayTime(), 24000) + 1) * 24000);
    var audience = new LinkedHashSet<UUID>();
    Ledger.get(level.getServer()).workers.forEach((other, data) -> {
      if (!other.equals(id) && data.getString("State").equals("Deployed") && sameTown(worker, data)) audience.add(other);
    });
    // Include newly deployed workers before their next ledger refresh.
    for (var entity : level.getAllEntities())
      if (entity instanceof Lumberton other && other != worker && other.isAlive()
          && sameTown(worker, WorkerIdentity.portable(other))) audience.add(other.getUUID());
    ListTag recipients = new ListTag(); audience.forEach(other -> recipients.add(NbtUtils.createUUID(other)));
    record.put("Audience", recipients);
    ListTag stacks = new ListTag();
    for (int i = 0; i < worker.tools.getSlots(); i++) saveStack(stacks, worker.tools.getStackInSlot(i));
    for (int i = 0; i < worker.cargo.getSlots(); i++) saveStack(stacks, worker.cargo.getStackInSlot(i));
    for (int i = 0; i < worker.modules.getSlots(); i++) saveStack(stacks, worker.modules.getStackInSlot(i));
    for (var slot : net.minecraft.world.entity.EquipmentSlot.values())
      if (slot != net.minecraft.world.entity.EquipmentSlot.MAINHAND) saveStack(stacks, worker.getItemBySlot(slot));
    boolean armored = worker.isGuard();
    saveStack(stacks, new ItemStack((armored ? Automatons.ARMORED_BODY : Automatons.BODY).get()));
    List<Item> parts = new ArrayList<>(List.of(
        (armored ? Automatons.ARMORED_HEAD : Automatons.HEAD).get(),
        (armored ? Automatons.ARMORED_ARM : Automatons.ARM).get(),
        (armored ? Automatons.ARMORED_ARM : Automatons.ARM).get(),
        (armored ? Automatons.ARMORED_LEG : Automatons.LEG).get(),
        (armored ? Automatons.ARMORED_LEG : Automatons.LEG).get()));
    Collections.shuffle(parts, new Random(worker.getRandom().nextLong()));
    int count = recoveredCount(worker.getRandom().nextInt(100));
    for (int i = 0; i < count - 1; i++) saveStack(stacks, new ItemStack(parts.get(i)));
    record.put("Items", stacks);
    pending.put(id, record);
    setDirty();
    // The journal now owns these exact stacks, including NBT, even if placement is deferred.
    for (int i = 0; i < worker.tools.getSlots(); i++) worker.tools.setStackInSlot(i, ItemStack.EMPTY);
    for (int i = 0; i < worker.cargo.getSlots(); i++) worker.cargo.setStackInSlot(i, ItemStack.EMPTY);
    for (var slot : net.minecraft.world.entity.EquipmentSlot.values())
      if (slot != net.minecraft.world.entity.EquipmentSlot.MAINHAND) worker.setItemSlot(slot, ItemStack.EMPTY);
    for (int i = 0; i < worker.modules.getSlots(); i++) worker.modules.setStackInSlot(i, ItemStack.EMPTY);
    visits.remove(id);
    place((ServerLevel)worker.level(), id, record);
  }

  private static void saveStack(ListTag stacks, ItemStack stack) {
    if (!stack.isEmpty()) stacks.add(stack.copy().save(new CompoundTag()));
  }

  public int pendingCount() { return pending.size(); }

  private static boolean empty(ServerLevel level, BlockPos pos) {
    return level.hasChunkAt(pos) && !level.isOutsideBuildHeight(pos) && level.getBlockState(pos).isAir()
        && level.getFluidState(pos).isEmpty();
  }

  private static boolean valid(ServerLevel level, BlockPos chest) {
    BlockPos support = chest.below();
    if (!empty(level, chest) || !empty(level, chest.above()) || !level.hasChunkAt(support)) return false;
    BlockState floor = level.getBlockState(support);
    if (floor.getBlock() instanceof FallingBlock || !floor.getFluidState().isEmpty()
        || !floor.isFaceSturdy(level, support, Direction.UP)) return false;
    if (!level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,
        new net.minecraft.world.phys.AABB(chest).expandTowards(0, 1, 0), e -> e.isAlive()).isEmpty()) return false;
    for (Direction side : Direction.Plane.HORIZONTAL)
      if (level.hasChunkAt(chest.relative(side)) && level.getBlockState(chest.relative(side)).is(Blocks.CHEST)) return false;
    return true;
  }

  private static BlockPos findSpot(ServerLevel level, CompoundTag record) {
    BlockPos death = BlockPos.of(record.getLong("Death"));
    BlockPos preferred = record.contains("Support") ? BlockPos.of(record.getLong("Support")).above() : death;
    if (valid(level, preferred)) return preferred;
    // Bounded, loaded terrain only. A failed search remains in the durable retry journal.
    var candidates = new ArrayList<BlockPos>();
    for (BlockPos p : BlockPos.betweenClosed(death.offset(-8, -8, -8), death.offset(8, 8, 8)))
      candidates.add(p.immutable());
    candidates.sort(Comparator.comparingDouble(p -> p.distSqr(death)));
    for (BlockPos candidate : candidates) if (valid(level, candidate)) return candidate;
    return null;
  }

  public void retry(ServerLevel level) {
    advance(level);
    var entries = new ArrayList<>(pending.entrySet());
    for (int i = 0; i < Math.min(8, entries.size()); i++) {
      var entry = entries.get(Math.floorMod(retryCursor++, entries.size()));
      place(level, entry.getKey(), entry.getValue());
    }
  }

  void advance(ServerLevel level) {
    var waiting = new HashSet<Long>();
    boolean daylight = !Threats.afterDusk(level);
    visits.values().forEach(queue -> queue.forEach(visit -> {
      // Daytime can move backwards with /time set. Observe dawn, not an absolute deadline.
      // Release queued visitors too, so an earlier funeral cannot make them miss that dawn.
      if (daylight && visit.morning >= 0) { visit.morning = -1; setDirty(); }
      waiting.add(visit.grave.asLong());
    }));
    if (funerals.entrySet().removeIf(entry -> !waiting.contains(entry.getKey())
        && level.getGameTime() >= entry.getValue().soundUntil)) setDirty();
  }

  private void place(ServerLevel level, UUID id, CompoundTag record) {
    ItemStackHandler inventory = new ItemStackHandler(27);
    for (Tag value : record.getList("Items", 10))
      if (!Inventories.insert(inventory, ItemStack.of((CompoundTag)value), false).isEmpty()) {
        record.putString("Deferred", "Recovery inventory exceeds one chest; all items retained in journal"); setDirty(); return;
      }
    BlockPos death = BlockPos.of(record.getLong("Death"));
    if (!level.hasChunkAt(death)) return;
    BlockPos target = null;
    if (record.contains("Target")) {
      BlockPos previous = BlockPos.of(record.getLong("Target"));
      if (level.getBlockEntity(previous) instanceof ChestBlockEntity existing
          && existing.getPersistentData().hasUUID("AutomatonsGrave")
          && id.equals(existing.getPersistentData().getUUID("AutomatonsGrave"))) {
        // The chest commit won an interrupted save; never replenish a recovered chest.
        if (level.getBlockState(previous.above()).is(STONE.get())) schedule(record, previous.above());
        completed.add(id); pending.remove(id); setDirty(); return;
      }
    }
    target = findSpot(level, record);
    if (target == null) { record.putString("Deferred", "No safe grave position nearby"); setDirty(); return; }
    record.putLong("Target", target.asLong()); setDirty();
    BlockState lower = level.getBlockState(target), upper = level.getBlockState(target.above());
    Direction facing = Direction.byName(record.getString("Facing"));
    if (facing == null || facing.getAxis() == Direction.Axis.Y) facing = Direction.NORTH;
    BlockState marker = STONE.get().defaultBlockState().setValue(GravestoneBlock.FACING, facing);
    if (!level.setBlock(target, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing), 2)) return;
    if (!(level.getBlockEntity(target) instanceof ChestBlockEntity chest)
        || !level.setBlock(target.above(), marker, 2)) {
      level.setBlock(target, lower, 2); level.setBlock(target.above(), upper, 2); return;
    }
    for (int i = 0; i < 27; i++) chest.setItem(i, inventory.getStackInSlot(i).copy());
    chest.setCustomName(Component.literal(record.getString("Name") + "'s belongings"));
    chest.getPersistentData().putUUID("AutomatonsGrave", id);
    chest.setChanged();
    schedule(record, target.above());
    completed.add(id); pending.remove(id); setDirty();
    level.sendBlockUpdated(target, lower, level.getBlockState(target), 3);
    level.sendBlockUpdated(target.above(), upper, marker, 3);
  }

  @Override public CompoundTag save(CompoundTag tag) {
    tag.putLongArray("Played", played.stream().mapToLong(Long::longValue).toArray());
    ListTag ceremonies = new ListTag();
    funerals.forEach((grave, funeral) -> {
      CompoundTag f = new CompoundTag(); f.putLong("Grave", grave); f.putUUID("Town", funeral.town);
      f.putLong("SoundUntil", funeral.soundUntil); ceremonies.add(f);
    });
    tag.put("Funerals", ceremonies);
    ListTag records = new ListTag(); pending.values().forEach(p -> records.add(p.copy())); tag.put("Pending", records);
    ListTag done = new ListTag(); completed.forEach(id -> { CompoundTag n = new CompoundTag(); n.putUUID("Worker", id); done.add(n); });
    tag.put("Completed", done);
    ListTag appointments = new ListTag();
    visits.forEach((worker, queue) -> queue.forEach(visit -> {
      CompoundTag v = new CompoundTag(); v.putUUID("Visitor", worker); v.putLong("Grave", visit.grave.asLong());
      v.putLong("Morning", visit.morning); v.putInt("Remaining", visit.remaining); v.putBoolean("Arrived", visit.arrived);
      if (visit.spot != null) v.putLong("Spot", visit.spot.asLong());
      appointments.add(v);
    }));
    tag.put("Visits", appointments); return tag;
  }
  public static Graves load(CompoundTag tag) {
    Graves graves = new Graves();
    for (long pos : tag.getLongArray("Played")) graves.played.add(pos);
    for (Tag value : tag.getList("Funerals", Tag.TAG_COMPOUND)) {
      CompoundTag f = (CompoundTag) value; Funeral funeral = new Funeral(f.getUUID("Town"));
      funeral.soundUntil = f.getLong("SoundUntil"); graves.funerals.put(f.getLong("Grave"), funeral);
    }
    for (Tag value : tag.getList("Pending", 10)) { CompoundTag record = (CompoundTag)value; graves.pending.put(record.getUUID("Worker"), record.copy()); }
    for (Tag value : tag.getList("Completed", 10)) graves.completed.add(((CompoundTag)value).getUUID("Worker"));
    for (Tag value : tag.getList("Visits", 10)) {
      CompoundTag v = (CompoundTag) value;
      Visit visit = new Visit(BlockPos.of(v.getLong("Grave")), v.getLong("Morning"));
      visit.remaining = Math.max(1, Math.min(500, v.getInt("Remaining")));
      visit.arrived = v.getBoolean("Arrived");
      // Existing in-progress funerals must not start another performance after loading.
      if (visit.arrived) graves.played.add(visit.grave.asLong());
      visit.spot = v.contains("Spot") ? BlockPos.of(v.getLong("Spot")) : null;
      graves.visits.computeIfAbsent(v.getUUID("Visitor"), key -> new ArrayList<>()).add(visit);
    }
    return graves;
  }
}
