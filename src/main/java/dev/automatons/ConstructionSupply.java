package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.items.*;

/** A real, paid-for site chest. The journal stores ownership, never a second item inventory. */
public final class ConstructionSupply {
  private static final String OWNER = "AutomatonsConstructionChest";
  private final BuildingProject project;
  public BlockPos chest;
  public boolean stocked;
  private static final class Trip {
    BlockPos planned, fetching, depositing;
    Item wanted;
    long loadGeneration = -1;
    int loadCrewSize;
    boolean gathering, collected, delivering, departureLoaded, departureStaged;
  }
  private final Map<UUID, Trip> trips = new HashMap<>();
  private CompoundTag legacyTrip;

  private Trip trip(Lumberton worker) {
    return trips.computeIfAbsent(worker.getUUID(), id -> {
      Trip trip = new Trip();
      if (legacyTrip != null && id.equals(project.builder)) {
        readTrip(trip, legacyTrip);
        legacyTrip = null;
      }
      return trip;
    });
  }

  public void release(UUID worker) {
    trips.remove(worker);
  }

  /** Load the chest first, then fill spare cargo with available project stock before clearing. */
  public boolean packDeparture(Lumberton worker, Station site) {
    if (trip(worker).departureLoaded || chest != null) return true;
    ServerLevel level = (ServerLevel) worker.level();
    if (project.remaining(level).isEmpty()) return true;
    if (worker.mining.carried(Items.CHEST) == 0) {
      trip(worker).wanted = Items.CHEST;
      if (WorkSupplies.full(worker) && depositHome(worker)) return false;
      if (!fetch(worker, site, needed(level))) waitFor(worker, Items.CHEST);
      return false;
    }
    trip(worker).wanted = null;
    if (fetch(worker, site, needed(level))) return false;
    trip(worker).departureLoaded = true;
    return true;
  }

  private boolean travel(Lumberton worker, BlockPos pos, String moving, String arrived) {
    worker.building.perimeterRoute(null);
    if (worker.building.access.active() && worker.building.access.advance(project)) return false;
    // A return to the same chest after a long build interval can have an old travel timer.
    if (worker.travelStalled(pos) && !worker.inReach(pos)
        && project.bounds((ServerLevel) worker.level()).inflate(4).contains(worker.position())
        && project.bounds((ServerLevel) worker.level()).inflate(4).contains(Vec3.atCenterOf(pos))) {
      if (worker.building.access.chest(project, pos)) return false;
      if (!worker.workIssue.isEmpty()) return false;
    }
    return worker.travelTo(pos, moving, arrived);
  }

  public ConstructionSupply(BuildingProject project) {
    this.project = project;
  }

  public IItemHandler handler(ServerLevel level) {
    if (chest == null
        || !level.hasChunkAt(chest)
        || !(level.getBlockEntity(chest) instanceof ChestBlockEntity entity)
        || !entity.getPersistentData().hasUUID(OWNER)
        || !project.id.equals(entity.getPersistentData().getUUID(OWNER))) return null;
    var state = level.getBlockState(chest);
    if (!state.is(Blocks.CHEST) || state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) return null;
    var container = ChestBlock.getContainer((ChestBlock) Blocks.CHEST, state, level, chest, false);
    return container == null ? null : new net.minecraftforge.items.wrapper.InvWrapper(container);
  }

  /** Reserved even when accessed through another overlapping Totem's chest scan. */
  public static boolean reserved(ServerLevel level, BlockPos pos) {
    return WorldData.get(level).buildings.values().stream()
        .anyMatch(
            p ->
                p.supplies.chest != null
                    && (pos.equals(p.supplies.chest)
                        || level.hasChunkAt(p.supplies.chest)
                            && Storage.canonical(level, pos)
                                .equals(Storage.canonical(level, p.supplies.chest))));
  }

  public int count(ServerLevel level, Item item) {
    var inventory = handler(level);
    int count = 0;
    if (inventory != null)
      for (int slot = 0; slot < inventory.getSlots(); slot++)
        if (inventory.getStackInSlot(slot).is(item))
          count += inventory.getStackInSlot(slot).getCount();
    return count;
  }

  public Map<Item, Integer> needed(ServerLevel level) {
    var result = project.remaining(level);
    if (!project.ready && chest == null && !result.isEmpty())
      result.merge(Items.CHEST, 1, Integer::sum);
    return result;
  }

  /** Only the assigned shed's stock; nearby chests at an unrelated project are not supplies. */
  private Map<BlockPos, Station> sources(Lumberton worker, Station site) {
    ServerLevel level = (ServerLevel) worker.level();
    Map<BlockPos, Station> result = new LinkedHashMap<>();
    Station shed = worker.station();
    if (shed != null && shed.purpose == WorksitePurpose.BUILDER)
      for (BlockPos pos : shed.chests)
        if (Storage.builderChest(level, shed, pos)) result.put(Storage.canonical(level, pos), shed);
    return result;
  }

  public int localStock(Lumberton worker, Item item) {
    ServerLevel level = (ServerLevel) worker.level();
    Station site = project.constructionStation(level);
    int count = 0;
    for (var entry : sources(worker, site).entrySet()) {
      if (reserved(level, entry.getKey()) || (entry.getValue().flags(entry.getKey()) & 2) == 0)
        continue;
      var stock = Storage.handler(level, entry.getKey(), entry.getValue());
      if (stock != null)
        for (int slot = 0; slot < stock.getSlots(); slot++)
          if (stock.getStackInSlot(slot).is(item)) count += stock.getStackInSlot(slot).getCount();
    }
    return count;
  }

  public boolean builderSource(Lumberton worker, BlockPos pos) {
    var level = (ServerLevel) worker.level();
    Station site = project.constructionStation(level);
    return pos != null && sources(worker, site).containsKey(Storage.canonical(level, pos));
  }

  public int incoming(ServerLevel level, Item item, UUID except) {
    var network = WorldData.get(level).logistics.get(project.home);
    return network == null ? 0 : network.constructionIncoming(level, project, item, except);
  }

  public int builderNeed(Lumberton worker, Item item, int required) {
    ServerLevel level = (ServerLevel) worker.level();
    return Math.max(
        0,
        required - count(level, item) - incoming(level, item, null) - project.carried(level, item));
  }

  private void changed(ServerLevel level) {
    WorldData.get(level).setDirty();
    WorldData.get(level).logistics.values().forEach(n -> n.changed(level));
  }

  public boolean stageDeparture(Lumberton worker, Station site) {
    if (trip(worker).departureStaged || project.siteCleared && chest != null) return true;
    trip(worker).departureStaged = prepare(worker, site, true);
    return trip(worker).departureStaged;
  }

  public boolean prepare(Lumberton worker, Station site) {
    return prepare(worker, site, false);
  }

  private boolean prepare(Lumberton worker, Station site, boolean stagingOnly) {
    ServerLevel level = (ServerLevel) worker.level();
    if (chest == null && project.remaining(level).isEmpty()) return true;
    project.issue = new CompoundTag();
    var stock = handler(level);
    if (chest != null && !level.hasChunkAt(chest)) {
      worker.state("Construction chest unloaded");
      return false;
    }
    if (chest != null && stock == null) {
      // A blocked lid or player-joined double chest is not a missing chest.
      if (level.getBlockEntity(chest) instanceof ChestBlockEntity entity
          && entity.getPersistentData().hasUUID(OWNER)
          && project.id.equals(entity.getPersistentData().getUUID(OWNER))) {
        project.blocked(
            worker,
            chest,
            "Construction materials chest cannot open",
            "Clear its lid and keep this temporary chest separate from adjacent chests.");
        return false;
      }
      chest = null;
      stocked = false;
      trips.values().forEach(t -> t.loadGeneration = -1);
      changed(level);
    }
    if (chest == null) {
      if (worker.mining.carried(Items.CHEST) == 0) {
        if (WorkSupplies.full(worker) && depositHome(worker)) return false;
        // Reserve a slot for the temporary chest, then bring useful construction stock too.
        Item previous = trip(worker).wanted;
        trip(worker).wanted = Items.CHEST;
        if (!fetch(worker, site, needed(level))) waitFor(worker, Items.CHEST);
        trip(worker).wanted = previous;
        return false;
      }
      if (trip(worker).planned == null || !validSpot(level, site, trip(worker).planned)) trip(worker).planned = chooseSpot(worker, site);
      if (trip(worker).planned == null) {
        worker.state("Needs clear ground outside construction for supply chest");
        return false;
      }
      if (!travel(
          worker,
          trip(worker).planned,
          "Placing construction supply chest",
          "Placing construction supply chest")) return false;
      if (!validSpot(level, site, trip(worker).planned)
          || !MiningRules.place(
              worker,
              trip(worker).planned,
              Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, project.front)))
        return false;
      BuildingProject.consume(worker, Items.CHEST, 1);
      chest = trip(worker).planned;
      trip(worker).planned = null;
      level.getBlockEntity(chest).getPersistentData().putUUID(OWNER, project.id);
      level.getBlockEntity(chest).setChanged();
      site.chests.add(chest);
      stocked = false;
      changed(level);
      return false;
    }
    if (stagingOnly) return stageCargo(worker, stock);
    Trip trip = trip(worker);
    int crewSize = project.loadedBuilders(level).size();
    if (stocked && !trip.gathering && !trip.delivering && trip.wanted == null
        && trip.loadGeneration == project.generation && trip.loadCrewSize == crewSize) return true;
    var required = project.remaining(level);
    if (trip(worker).gathering) {
      if (gatherLoad(worker, site)) return false;
    }
    if (trip.delivering) {
      if (!travel(worker, chest, "Delivering construction supplies", "Stocking construction chest"))
        return false;
      // Keep the Builder's own share on arrival. Only the surplus needs a chest slot.
      trip.wanted = null;
      stocked = true;
      if (!loadForCrew(worker, stock, crewSize)) return false;
      trip.delivering = false;
      changed(level);
      return true;
    }
    if (trip(worker).wanted != null) {
      // Retain the precise shortage across ticks. Unrelated stock must not send us
      // back through the same site-chest load/unload cycle.
      if (!required.containsKey(trip.wanted)
          || worker.mining.carried(trip.wanted) + count(level, trip.wanted)
              >= project.minimumWorkingAmount(level, trip.wanted)
          || canCollect(worker, stock, ConstructionLoad.forWorker(project, worker, stock, false, trip.wanted))) {
        trip(worker).wanted = null;
        stocked = true;
        changed(level);
        worker.state("Construction materials ready");
      } else if (builderNeed(worker, trip.wanted, required.get(trip.wanted)) > 0) {
        trip.gathering = true;
        if (!gatherLoad(worker, site)) waitFor(worker, trip.wanted);
        return false;
      } else {
        // A teammate or a courier already holds the outstanding stock.
        trip.wanted = null;
      }
    }
    if (stocked) return loadForCrew(worker, stock, crewSize);
    // Stage the arriving load, then work with it immediately. The full project bill
    // is a logistics request, not a prerequisite for placing the first blocks.
    Map<Item, Integer> missing = new LinkedHashMap<>();
    required.forEach(
        (item, amount) -> {
          int shortfall = amount - count(level, item) - worker.mining.carried(item);
          if (shortfall > 0) missing.put(item, shortfall);
        });
    if (missing.isEmpty()
        || required.keySet().stream()
            .anyMatch(item -> worker.mining.carried(item) + count(level, item)
                >= project.minimumWorkingAmount(level, item))) {
      stocked = true;
      changed(level);
      worker.state("Construction materials ready");
      return loadForCrew(worker, stock, crewSize);
    }
    if (!stageCargo(worker, stock)) return false;
    trip(worker).gathering = true;
    if (!gatherLoad(worker, site)) waitFor(worker, missing.keySet().iterator().next());
    return false;
  }

  private boolean stageCargo(Lumberton worker, IItemHandler stock) {
    if (worker.cargoEmpty()) return true;
    if (!travel(worker, chest, "Stocking construction chest", "Stocking construction chest"))
      return false;
    int moved = 0;
    for (int slot = 0; slot < worker.cargo.getSlots(); slot++)
      moved += BuildingProject.move(worker.cargo, slot, stock, 64);
    if (moved > 0) changed((ServerLevel) worker.level());
    if (!worker.cargoEmpty()) {
      chestFull(worker, Map.of());
      return false;
    }
    return true;
  }

  /** Finish one useful load across all eligible shed chests before returning to the site. */
  private boolean gatherLoad(Lumberton worker, Station site) {
    ServerLevel level = (ServerLevel) worker.level();
    Map<Item, Integer> required = project.remaining(level);
    required.replaceAll(
        (item, total) -> builderNeed(worker, item, total) + worker.mining.carried(item));
    if (fetch(worker, site, required)) return true;
    Trip trip = trip(worker);
    trip.gathering = false;
    // A Builder may still hold a working kit from an earlier trip.
    trip.delivering = trip.collected && !worker.cargoEmpty();
    trip.collected = false;
    if (trip.delivering) {
      changed(level);
      worker.state("Returning with construction supplies");
    }
    return trip.delivering;
  }

  private void waitFor(Lumberton worker, Item item) {
    worker.getNavigation().stop();
    ((WorkerMoveControl) worker.getMoveControl()).stop();
    worker.state(
        (incoming((ServerLevel) worker.level(), item, null) > 0
                ? "Runner bringing materials: "
                : "Waiting for materials: ")
            + new ItemStack(item).getHoverName().getString());
    worker.alerts = 0;
  }

  private boolean validSpot(ServerLevel level, Station site, BlockPos pos) {
    return Storage.inRange(site, pos)
        && level.hasChunkAt(pos)
        && level.getBlockState(pos).isAir()
        && level.getBlockState(pos.above()).isAir()
        && level.isUnobstructed(
            Blocks.CHEST.defaultBlockState(),
            pos,
            net.minecraft.world.phys.shapes.CollisionContext.empty())
        && MiningRules.supported(level, pos)
        && !WorldData.get(level).protectedAt(pos)
        && !WorldData.get(level).mineProtected(pos, null)
        && WorldData.get(level).buildings.values().stream().noneMatch(p -> p.contains(level, pos))
        && java.util.stream.StreamSupport.stream(Direction.Plane.HORIZONTAL.spliterator(), false)
            .noneMatch(d -> level.getBlockState(pos.relative(d)).getBlock() instanceof ChestBlock);
  }

  private BlockPos chooseSpot(Lumberton worker, Station site) {
    ServerLevel level = (ServerLevel) worker.level();
    var box = project.bounds(level);
    List<BlockPos> choices = new ArrayList<>();
    for (int x = (int) box.minX - 2; x <= (int) box.maxX + 1; x++)
      for (int z = (int) box.minZ - 2; z <= (int) box.maxZ + 1; z++)
        for (int y = project.anchor.getY() - 3; y <= project.anchor.getY() + 3; y++) {
          BlockPos pos = new BlockPos(x, y, z);
          if (validSpot(level, site, pos)) choices.add(pos);
        }
    choices.sort(Comparator.comparingDouble(p -> worker.distanceToSqr(Vec3.atCenterOf(p))));
    for (BlockPos pos : choices) {
      if (worker.canReach(pos)) return pos;
      if (worker.pathDeferred) break;
    }
    return null;
  }

  private boolean fetch(Lumberton worker, Station site, Map<Item, Integer> needed) {
    ServerLevel level = (ServerLevel) worker.level();
    Map<BlockPos, Station> candidates = sources(worker, site);
    List<BlockPos> ordered =
        candidates.keySet().stream()
            .sorted(
                Comparator.comparingInt(
                        (BlockPos pos) -> {
                          if (trip(worker).wanted == null
                              || worker.mining.carried(trip(worker).wanted)
                                  >= project.minimumWorkingAmount(level, trip(worker).wanted)) return 0;
                          var inventory = Storage.handler(level, pos, candidates.get(pos));
                          if (inventory != null)
                            for (int i = 0; i < inventory.getSlots(); i++)
                              if (inventory.getStackInSlot(i).is(trip(worker).wanted)) return 0;
                          return 1;
                        })
                    .thenComparingDouble(
                        (BlockPos pos) ->
                            pos.equals(trip(worker).fetching) ? -1 : worker.distanceToSqr(Vec3.atCenterOf(pos)))
                    .thenComparingLong(BlockPos::asLong))
            .toList();
    BlockPos inaccessible = null;
    for (BlockPos pos : ordered) {
      Station source = candidates.get(pos);
      if (reserved(level, pos) || (source.flags(pos) & 2) == 0) continue;
      var inventory = Storage.handler(level, pos, source);
      if (inventory == null) continue;
      boolean useful = false;
      for (int slot = 0; slot < inventory.getSlots(); slot++) {
        ItemStack item = inventory.getStackInSlot(slot);
        if (needed.getOrDefault(item.getItem(), 0) > worker.mining.carried(item.getItem())
            && Storage.accepts(worker.cargo, item)) useful = true;
      }
      if (!useful) continue;
      if (pos.equals(trip(worker).fetching)) {
        if (!travel(worker, pos, "Gathering construction kit", "Gathering construction kit"))
          return true;
      } else {
        if (!worker.canReach(pos)) {
          if (worker.pathDeferred) {
            worker.state("Planning construction supply route");
            return true;
          }
          if (inaccessible == null) inaccessible = pos;
          continue;
        }
        trip(worker).fetching = pos;
      }
      if (travel(worker, pos, "Gathering construction kit", "Gathering construction kit")) {
        // The current blocker gets capacity first, even when it is in a later chest slot.
        int moved = 0;
        if (trip(worker).wanted != null)
          for (int slot = 0; slot < inventory.getSlots(); slot++)
            if (inventory.getStackInSlot(slot).is(trip(worker).wanted))
              moved += BuildingProject.move(
                  inventory,
                  slot,
                  worker.cargo,
                  needed.getOrDefault(trip(worker).wanted, 0) - worker.mining.carried(trip(worker).wanted));
        for (int slot = 0; slot < inventory.getSlots(); slot++) {
          Item item = inventory.getStackInSlot(slot).getItem();
          moved += BuildingProject.move(
              inventory,
              slot,
              worker.cargo,
              needed.getOrDefault(item, 0) - worker.mining.carried(item));
        }
        if (moved > 0) {
          if (trip(worker).gathering) trip(worker).collected = true;
          changed(level);
        }
        trip(worker).fetching = null;
      }
      return true;
    }
    if (inaccessible != null) {
      trip(worker).fetching = inaccessible;
      travel(worker, inaccessible, "Gathering construction kit", "Gathering construction kit");
      return true;
    }
    trip(worker).fetching = null;
    return false;
  }

  private void chestFull(Lumberton worker, Map<Item, Integer> keep) {
    List<String> blocked = new ArrayList<>();
    Set<Item> seen = new HashSet<>();
    for (int slot = 0; slot < worker.cargo.getSlots(); slot++) {
      ItemStack stack = worker.cargo.getStackInSlot(slot);
      int excess = worker.mining.carried(stack.getItem()) - keep.getOrDefault(stack.getItem(), 0);
      if (!stack.isEmpty() && excess > 0 && seen.add(stack.getItem()))
        blocked.add(excess + " × " + stack.getHoverName().getString());
    }
    worker.getNavigation().stop();
    ((WorkerMoveControl) worker.getMoveControl()).stop();
    project.blocked(
        worker,
        chest,
        "Construction materials chest full — cannot store carried items",
        "Make space in this chest for "
            + String.join(", ", blocked)
            + ". The builder is keeping these items and will retry.");
  }

  public boolean refill(Lumberton worker, Item item) {
    ServerLevel level = (ServerLevel) worker.level();
    var stock = handler(level);
    var required = project.remaining(level);
    if (stock == null) {
      stocked = false;
      changed(level);
      return false;
    }
    var load = ConstructionLoad.forWorker(project, worker, stock, false, item);
    boolean pickup = canCollect(worker, stock, load);
    boolean surplus = hasSurplus(worker, load);
    if (pickup || surplus) {
      if (!travel(worker, chest, "Collecting from construction chest", "Collecting from construction chest"))
        return true;
      if (!returnSurplus(worker, stock, load)) return true;
      if (ConstructionLoad.collect(worker, stock, load, item) > 0) {
        changed(level);
        return true;
      }
    }
    Item shortage = item;
    if (builderNeed(worker, item, required.getOrDefault(item, 0)) == 0)
      shortage = required.entrySet().stream()
          .filter(e -> builderNeed(worker, e.getKey(), e.getValue()) > 0)
          .map(Map.Entry::getKey).findFirst().orElse(null);
    if (shortage != null) {
      trip(worker).wanted = shortage;
      changed(level);
    } else {
      // The matching job is already paid for in another Builder's cargo.
      worker.state("Waiting for crew materials");
      return true;
    }
    return false;
  }

  private static boolean canCollect(Lumberton worker, IItemHandler stock, Map<Item, Integer> load) {
    for (int slot = 0; slot < stock.getSlots(); slot++) {
      Item item = stock.getStackInSlot(slot).getItem();
      if (load.getOrDefault(item, 0) > worker.mining.carried(item)) return true;
    }
    return false;
  }

  private static boolean hasSurplus(Lumberton worker, Map<Item, Integer> load) {
    for (int slot = 0; slot < worker.cargo.getSlots(); slot++) {
      var stack = worker.cargo.getStackInSlot(slot);
      if (!stack.isEmpty() && worker.mining.carried(stack.getItem()) > load.getOrDefault(stack.getItem(), 0))
        return true;
    }
    return false;
  }

  private boolean returnSurplus(Lumberton worker, IItemHandler stock, Map<Item, Integer> load) {
    int moved = 0;
    for (int slot = 0; slot < worker.cargo.getSlots(); slot++) {
      Item held = worker.cargo.getStackInSlot(slot).getItem();
      int extra = worker.mining.carried(held) - load.getOrDefault(held, 0);
      moved += BuildingProject.move(worker.cargo, slot, stock, extra);
    }
    if (moved > 0) changed((ServerLevel) worker.level());
    if (!hasSurplus(worker, load)) return true;
    chestFull(worker, load);
    return false;
  }

  private boolean depositHome(Lumberton worker) {
    ServerLevel level = (ServerLevel) worker.level();
    Station site = worker.station();
    // The assigned Builder worksite is the builder's home storage. Never put cleanup
    // cargo back into this or another project's temporary supply chest.
    for (BlockPos pos :
        site.chests.stream()
            .sorted(
                Comparator.comparingDouble(
                        (BlockPos p) ->
                            p.equals(trip(worker).depositing) ? -1 : worker.distanceToSqr(Vec3.atCenterOf(p)))
                    .thenComparingLong(BlockPos::asLong))
            .toList()) {
      if (reserved(level, pos) || (site.flags(pos) & 1) == 0) continue;
      var stock = Storage.handler(level, pos, site);
      if (stock == null) continue;
      boolean fits = false;
      for (int slot = 0; slot < worker.cargo.getSlots(); slot++)
        if (!worker.cargo.getStackInSlot(slot).isEmpty()
            && Storage.accepts(stock, worker.cargo.getStackInSlot(slot))) fits = true;
      if (!fits) continue;
      if (!pos.equals(trip(worker).depositing) && !worker.canReach(pos)) {
        if (worker.pathDeferred) return true;
        continue;
      }
      trip(worker).depositing = pos;
      if (travel(
          worker, pos, "Returning construction supplies home", "Storing construction supplies")) {
        for (int slot = 0; slot < worker.cargo.getSlots(); slot++)
          BuildingProject.move(worker.cargo, slot, stock, 64);
        trip(worker).depositing = null;
      }
      return true;
    }
    return false;
  }

  public void cleanup(Lumberton worker) {
    ServerLevel level = (ServerLevel) worker.level();
    if (chest == null && !worker.cargoEmpty()) {
      if (!depositHome(worker)) worker.state("Needs home storage for construction leftovers");
      return;
    }
    if (chest != null) {
      if (!level.hasChunkAt(chest)) {
        worker.state("Construction chest unloaded");
        return;
      }
      var stock = handler(level);
      if (stock == null) {
        if (level.getBlockEntity(chest) instanceof ChestBlockEntity entity
            && entity.getPersistentData().hasUUID(OWNER)
            && project.id.equals(entity.getPersistentData().getUUID(OWNER))) {
          project.blocked(
              worker,
              chest,
              "Construction materials chest cannot open",
              "Clear its lid and keep this temporary chest separate from adjacent chests.");
          return;
        }
        chest = null;
        changed(level);
        return;
      }
      boolean fitsMore = false, emptyBefore = true;
      for (int slot = 0; slot < stock.getSlots(); slot++) {
        ItemStack stack = stock.getStackInSlot(slot);
        if (!stack.isEmpty()) {
          emptyBefore = false;
          if (Storage.accepts(worker.cargo, stack)) fitsMore = true;
        }
      }
      if (!worker.cargoEmpty()
          && !fitsMore
          && (!emptyBefore
              || !Inventories.fits(worker.cargo, List.of(new ItemStack(Items.CHEST))))) {
        if (!depositHome(worker))
          project.blocked(
              worker,
              chest,
              "Builder's Workshop storage cannot accept cleanup load",
              "Make room in an accessible Builder's Workshop storage chest. The builder is retaining all"
                  + " carried supplies and will collect the rest on their next trip.");
        return;
      }
      if (!travel(worker, chest, "Packing construction chest", "Packing construction chest"))
        return;
      for (int slot = 0; slot < stock.getSlots(); slot++)
        BuildingProject.move(stock, slot, worker.cargo, 64);
      boolean empty = true;
      for (int slot = 0; slot < stock.getSlots(); slot++)
        if (!stock.getStackInSlot(slot).isEmpty()) empty = false;
      if (empty && Inventories.fits(worker.cargo, List.of(new ItemStack(Items.CHEST)))) {
        var old = level.getBlockState(chest);
        if (WorldData.get(level).protectedAt(chest)
            || MiningRules.breakPermission(worker, chest, old) < 0) {
          worker.state("Construction chest removal protected");
          return;
        }
        if (level.setBlock(chest, Blocks.AIR.defaultBlockState(), 3)) {
          Inventories.insert(worker.cargo, new ItemStack(Items.CHEST), false);
          level.levelEvent(2001, chest, Block.getId(old));
          chest = null;
          changed(level);
          WorksiteCleanup.finishBridge(level, project);
        }
      }
      return;
    }
    worker.running.idle("Construction complete");
    if (worker.status().equals("Construction complete")) {
      project.release(worker.getUUID());
      changed(level);
    }
  }

  public void unloadClearing(Lumberton worker, BlockPos obstruction, List<ItemStack> drops) {
    ServerLevel level = (ServerLevel) worker.level();
    if (chest == null) {
      if (worker.station() == null || !WorkSupplies.deposit(worker, worker.station(), Map.of()))
        project.blocked(worker, obstruction, "Cargo full during construction clearing",
            "Make room in the Builder's Workshop for the clearing drops.");
      return;
    }
    var stock = handler(level);
    if (stock == null) {
      project.blocked(worker, chest, "Construction materials chest cannot open",
          "Clear the lid and restore access to the construction chest.");
      return;
    }
    if (!travel(worker, chest, "Unloading construction clearing drops", "Storing construction clearing drops"))
      return;
    // Keep as much of the kit as possible. Unloading the entire kit can leave the
    // Builder repeatedly collecting the same materials before clearing a single cell.
    for (int slot = worker.cargo.getSlots() - 1; slot >= 0; slot--) {
      if (BuildingProject.move(worker.cargo, slot, stock, 64) > 0) {
        changed(level);
        if (Inventories.fits(worker.cargo, drops)) return;
      }
    }
    chestFull(worker, Map.of());
  }

  public void abandon(ServerLevel level) {
    if (chest != null
        && level.hasChunkAt(chest)
        && level.getBlockEntity(chest) instanceof ChestBlockEntity entity
        && entity.getPersistentData().hasUUID(OWNER)
        && project.id.equals(entity.getPersistentData().getUUID(OWNER))) {
      entity.getPersistentData().remove(OWNER);
      entity.setChanged();
    }
  }

  private boolean loadForCrew(Lumberton worker, IItemHandler stock, int crewSize) {
    Trip trip = trip(worker);
    boolean crewChanged = trip.loadGeneration != project.generation || trip.loadCrewSize != crewSize;
    var load = ConstructionLoad.forWorker(project, worker, stock, crewChanged, null);
    if (canCollect(worker, stock, load) || hasSurplus(worker, load)) {
      if (!travel(worker, chest, "Collecting from construction chest", "Collecting from construction chest"))
        return false;
      if (!returnSurplus(worker, stock, load)) return false;
      ConstructionLoad.collect(worker, stock, load, null);
    }
    trip.loadGeneration = project.generation;
    trip.loadCrewSize = crewSize;
    changed((ServerLevel) worker.level());
    return true;
  }

  /** A reassigned Builder leaves the first project's paid stock with the remaining team. */
  public boolean handoff(Lumberton worker) {
    if (worker.cargoEmpty()) return true;
    ServerLevel level = (ServerLevel) worker.level();
    if (chest == null) {
      if (!depositHome(worker)) worker.state("Needs storage before changing construction site");
      return worker.cargoEmpty();
    }
    var stock = handler(level);
    if (stock == null) {
      worker.state("Waiting for construction chest access before reassignment");
      return false;
    }
    return stageCargo(worker, stock);
  }

  private static CompoundTag writeTrip(Trip trip) {
    CompoundTag tag = new CompoundTag();
    tag.putLong("LoadGeneration", trip.loadGeneration);
    tag.putInt("LoadCrewSize", trip.loadCrewSize);
    tag.putBoolean("Gathering", trip.gathering);
    tag.putBoolean("Collected", trip.collected);
    tag.putBoolean("Delivering", trip.delivering);
    tag.putBoolean("DepartureLoaded", trip.departureLoaded);
    tag.putBoolean("DepartureStaged", trip.departureStaged);
    if (trip.wanted != null) tag.putString("Wanted",
        net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(trip.wanted).toString());
    return tag;
  }

  private static void readTrip(Trip trip, CompoundTag tag) {
    trip.loadGeneration = tag.contains("LoadGeneration") ? tag.getLong("LoadGeneration") : -1;
    trip.loadCrewSize = tag.getInt("LoadCrewSize");
    trip.gathering = tag.getBoolean("Gathering");
    // Older saves did not distinguish a partly collected load from old cargo.
    trip.collected = tag.contains("Collected") ? tag.getBoolean("Collected") : trip.gathering;
    trip.delivering = tag.getBoolean("Delivering");
    trip.departureLoaded = tag.getBoolean("DepartureLoaded");
    trip.departureStaged = tag.getBoolean("DepartureStaged");
    var item = net.minecraft.resources.ResourceLocation.tryParse(tag.getString("Wanted"));
    trip.wanted = item == null ? null : net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(item).orElse(null);
  }

  public CompoundTag save() {
    CompoundTag tag = new CompoundTag();
    if (chest != null) tag.putLong("Chest", chest.asLong());
    tag.putBoolean("Stocked", stocked);
    net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
    trips.forEach((worker, trip) -> {
      CompoundTag entry = writeTrip(trip);
      entry.putUUID("Worker", worker);
      list.add(entry);
    });
    tag.put("Trips", list);
    if (legacyTrip != null) tag.put("LegacyTrip", legacyTrip.copy());
    return tag;
  }

  public void load(CompoundTag tag) {
    chest = tag.contains("Chest") ? BlockPos.of(tag.getLong("Chest")) : null;
    stocked = tag.getBoolean("Stocked");
    trips.clear();
    for (var entry : tag.getList("Trips", 10)) {
      CompoundTag record = (CompoundTag) entry;
      if (!record.hasUUID("Worker")) continue;
      Trip trip = new Trip();
      readTrip(trip, record);
      trips.put(record.getUUID("Worker"), trip);
    }
    legacyTrip = tag.contains("LegacyTrip") ? tag.getCompound("LegacyTrip").copy()
        : !tag.contains("Trips") ? tag.copy() : null;
  }
}
