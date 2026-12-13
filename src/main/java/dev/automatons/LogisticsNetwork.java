package dev.automatons;

import dev.luminancy.Luminall;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraftforge.items.*;

/** Dimension-local telemetry and shared reservations. Items exist only in real handlers/cargo. */
public final class LogisticsNetwork {
  public enum Phase {
    QUEUED,
    RESERVED,
    TO_SOURCE,
    CARRYING,
    TO_DESTINATION,
    DELIVERING,
    BLOCKED,
    COMPLETED
  }

  public record Endpoint(UUID totem, BlockPos pos, UUID worker) {
    CompoundTag save() {
      CompoundTag n = new CompoundTag();
      if (totem != null) n.putUUID("Totem", totem);
      if (pos != null) n.putLong("Pos", pos.asLong());
      if (worker != null) n.putUUID("Worker", worker);
      return n;
    }

    static Endpoint load(CompoundTag n) {
      return new Endpoint(
          n.hasUUID("Totem") ? n.getUUID("Totem") : null,
          n.contains("Pos") ? BlockPos.of(n.getLong("Pos")) : null,
          n.hasUUID("Worker") ? n.getUUID("Worker") : null);
    }
  }

  public static final class Demand {
    public String id, kind;
    public Endpoint source;
    public UUID worker, totem;
    public Item item;
    public int quantity, priority;
    public long born;
  }

  public static final class Report {
    public Endpoint endpoint;
    public boolean loaded, warehouse, output, supply, workshop;
    public List<ItemStack> crafted = List.of();
    public int revision, usableSlots;
    public List<ItemStack> contents = List.of();
    public Map<Item, Integer> reserves = Map.of();
    public Set<UUID> sites = Set.of(), supplySites = Set.of();
  }

  public static final class Parcel {
    public UUID runner;
    public String request;
    public Endpoint source, destination;
    public ItemStack item = ItemStack.EMPTY;
    public int quantity, picked, delivered, rescueReserve;
    public long touched;
    public Phase phase = Phase.RESERVED;
    public boolean returning;
    // Extra output picked up during the same visit remains real cargo, with warehouse space
    // reserved.
    public final List<Parcel> freight = new ArrayList<>();
    public final Set<BlockPos> visited = new HashSet<>();
    public Endpoint nextPickup;

    public int outstanding() {
      return Math.max(0, picked - delivered);
    }

    CompoundTag save() {
      CompoundTag n = new CompoundTag();
      n.putUUID("Runner", runner);
      n.putString("Request", request);
      n.put("Source", source.save());
      n.put("Destination", destination.save());
      n.put("Item", item.save(new CompoundTag()));
      n.putInt("Quantity", quantity);
      n.putInt("Picked", picked);
      n.putInt("Delivered", delivered);
      n.putInt("RescueReserve", rescueReserve);
      n.putLong("Touched", touched);
      n.putString("Phase", phase.name());
      n.putBoolean("Returning", returning);
      ListTag extra = new ListTag();
      freight.forEach(load -> extra.add(load.save()));
      n.put("Deliveries", extra);
      if (nextPickup != null) {
        n.put("NextPickup", nextPickup.save());
        n.putLongArray("VisitedChests", visited.stream().mapToLong(BlockPos::asLong).toArray());
      }
      return n;
    }

    static Parcel load(CompoundTag n) {
      Parcel p = new Parcel();
      p.runner = n.getUUID("Runner");
      p.request = n.getString("Request");
      p.source = Endpoint.load(n.getCompound("Source"));
      p.destination = Endpoint.load(n.getCompound("Destination"));
      p.item = ItemStack.of(n.getCompound("Item"));
      p.quantity = n.getInt("Quantity");
      p.picked = n.getInt("Picked");
      p.delivered = n.getInt("Delivered");
      p.rescueReserve = n.getInt("RescueReserve");
      p.touched = n.getLong("Touched");
      try {
        p.phase = Phase.valueOf(n.getString("Phase"));
      } catch (Exception e) {
        p.phase = Phase.BLOCKED;
      }
      p.returning = n.getBoolean("Returning");
      for (Tag tag : n.getList("Deliveries", 10)) p.freight.add(load((CompoundTag) tag));
      // Older saves stored extra stacks with a single warehouse destination.
      for (Tag tag : n.getList("Freight", 10)) {
        var entry = (CompoundTag) tag;
        ItemStack stack = ItemStack.of(entry);
        var to = entry.contains("Destination") ? Endpoint.load(entry.getCompound("Destination"))
            : n.contains("FreightDestination") ? Endpoint.load(n.getCompound("FreightDestination")) : p.destination;
        if (!stack.isEmpty()) {
          var leg = makeParcel(p.runner, "collect:visit", p.source, to, stack, stack.getCount(), p.touched);
          leg.picked = leg.quantity;
          leg.phase = Phase.CARRYING;
          p.freight.add(leg);
        }
      }
      if (n.contains("NextPickup")) p.nextPickup = Endpoint.load(n.getCompound("NextPickup"));
      for (long pos : n.getLongArray("VisitedChests")) p.visited.add(BlockPos.of(pos));
      return p;
    }
  }

  public UUID home, owner;
  public final NetworkOrders orders = new NetworkOrders(this);
  public final Map<String, Demand> demands = new LinkedHashMap<>();
  public final Map<UUID, Parcel> parcels = new HashMap<>();
  public final Map<String, Report> reports = new LinkedHashMap<>();
  public final Map<Long, ForestryHelp.Request> obstacles = new LinkedHashMap<>();
  private final Map<UUID, Station> stations = new HashMap<>();
  private final Set<BlockPos> landscaperChests = new HashSet<>();

  public List<Lumberton> crafters(ServerLevel level) {
    return stations.values().stream()
        .flatMap(s -> s.loadedWorkers().stream())
        .filter(w -> w.isAlive() && member(w) && w.job() == WorkerJob.CRAFTERTON)
        .distinct()
        .toList();
  }

  private long nextRefresh;
  private int collectionTurn;
  private int reportCursor, scanSlots;

  private record ReportTarget(
      Station station, BlockPos pos, boolean warehouse, IItemHandler handler) {}

  /** Keep equipment and fixtures out of bulk collection; explicit supply requests may move them. */
  public static boolean leaveInChest(ItemStack stack) {
    return GuardTowerVisit.healingPotion(stack)
        || stack.is(Luminall.BOTTLE.get())
        || stack.is(Automatons.HAMMER.get())
        || stack.is(Automatons.WRENCH.get())
        || stack.is(net.minecraft.tags.ItemTags.TOOLS)
        || stack.getItem() instanceof TieredItem
        || stack.getItem() instanceof ShearsItem
        || stack.getItem() instanceof FishingRodItem
        || stack.getItem() instanceof FlintAndSteelItem
        || stack.getItem() instanceof BrushItem
        || stack.getItem() instanceof BowItem
        || stack.getItem() instanceof ArmorItem
        || stack.is(Items.TORCH)
        || stack.is(Items.SOUL_TORCH)
        || stack.is(Items.REDSTONE_TORCH)
        || stack.is(net.minecraft.tags.ItemTags.SAPLINGS);
  }

  public static LogisticsNetwork get(Lumberton w) {
    WorldData data = WorldData.get((ServerLevel) w.level());
    LogisticsNetwork n =
        data.logistics.computeIfAbsent(
            w.homeId,
            id -> {
              LogisticsNetwork created = new LogisticsNetwork();
              created.home = id;
              created.owner = w.owner;
              return created;
            });
    return n;
  }

  private void dirty(ServerLevel l) {
    WorldData.get(l).setDirty();
  }

  public void removeSite(UUID identity) {
    obstacles.values().removeIf(r -> identity.equals(r.site));
    stations.remove(identity);
    demands.values().removeIf(d -> identity.equals(d.totem));
    reports.values().removeIf(r -> identity.equals(r.endpoint.totem));
    parcels
        .values()
        .removeIf(
            p -> {
              if (!identity.equals(p.source.totem) && !identity.equals(p.destination.totem))
                return false;
              if (p.outstanding() == 0) return true;
              p.returning = true;
              return false;
            });
    nextRefresh = 0;
  }

  private static String key(Endpoint e) {
    if (e.worker != null) return "entity:" + e.worker;
    return "container:" + e.pos;
  }

  private static boolean sameInventory(Endpoint a, Endpoint b) {
    return a.worker != null || b.worker != null
        ? Objects.equals(a.worker, b.worker)
        : Objects.equals(a.pos, b.pos);
  }

  public boolean member(Lumberton w) {
    return Objects.equals(owner, w.owner)
        && Objects.equals(home, w.homeId)
        && (w.homeDimension.isEmpty()
            || w.homeDimension.equals(w.level().dimension().location().toString()));
  }

  public void refresh(ServerLevel l) {
    if (l.getGameTime() < nextRefresh) return;
    nextRefresh = l.getGameTime() + Balance.LOGISTICS_INTERVAL.get();
    stations.clear();
    List<Lumberton> workers = new ArrayList<>();
    Ledger ledger = Ledger.get(l.getServer());
    for (var entry : ledger.workers.entrySet()) {
      var n = entry.getValue();
      if (!n.hasUUID("HomeId")
          || !home.equals(n.getUUID("HomeId"))
          || !n.hasUUID("Owner")
          || !owner.equals(n.getUUID("Owner"))
          || !n.getString("Dimension").equals(l.dimension().location().toString())
          || !n.getString("State").equals("Deployed")) continue;
      if (l.getEntity(entry.getKey()) instanceof Lumberton w
          && member(w)
          && w.isAlive()
          && !w.packing) workers.add(w);
      if (n.contains("Totem") && n.hasUUID("TotemId")) {
        BlockPos p = BlockPos.of(n.getLong("Totem"));
        if (l.hasChunkAt(p)
            && l.getBlockEntity(p) instanceof Station s
            && s.identity.equals(n.getUUID("TotemId"))
            && owner.equals(s.owner)
            && (s.logisticsHome == null || home.equals(s.logisticsHome)))
          stations.put(s.identity, s);
      }
    }
    for (BuildingProject project : WorldData.get(l).buildings.values())
      if (home.equals(project.home)
          && owner.equals(project.owner)
          && l.hasChunkAt(project.anchor)
          && project.constructionStation(l) != null) stations.put(project.totem,project.constructionStation(l));
    Map<String, Demand> previous = new HashMap<>(demands);
    Map<String, Demand> next = new LinkedHashMap<>();
    for (Lumberton w : workers) {
      if (w.operating() == 0)
        demand(next, w, "rescue", Luminall.BOTTLE.get(), 1, -10, l);
      Station supplySite = WorkerStock.site(w);
      if (supplySite != null) stations.put(supplySite.identity, supplySite);
      if (!w.authorized || supplySite == null) continue;
      if (WorkerStock.needsTool(w)) demand(next, w, "tool", null, 1, 0, l);
      for (var need : WorkerStock.required(w).entrySet()) {
        if (w.job() == WorkerJob.CRAFTERTON && need.getKey() != Luminall.BOTTLE.get()) continue;
        int missing = need.getValue() - WorkerStock.carried(w, need.getKey());
        if (missing > 0)
          demand(
              next,
              w,
              need.getKey() == Luminall.BOTTLE.get()
                  ? "energy"
                  : need.getKey() == Items.TORCH ? "torch" : "supplies",
              need.getKey(),
              missing,
              need.getKey() == Luminall.BOTTLE.get() ? 0 : 1,
              l);
      }
      if (w.job() == WorkerJob.LUMINARITON && WorkerStock.plants(w) < 16)
        demand(next, w, "flowers", null, 16 - WorkerStock.plants(w), 2, l);
      if (w.job() == 0 || w.station() == null) continue;
      if (w.job() == WorkerJob.BUILDINGTON) {
        BuildingProject building = w.building.active();
        if (building != null && !building.ready && !building.loadedBuilders(l).isEmpty() && building.loadedBuilders(l).get(0) == w) {
          Map<Item, Integer> nearby = new HashMap<>();
          for (Lumberton builder : building.loadedBuilders(l)) BuildingProject.count(builder.cargo, nearby);
          var staged = building.supplies.handler(l);
          if (staged != null) BuildingProject.count(staged, nearby);
          for (var material : building.supplies.needed(l).entrySet()) {
            int missing = material.getValue() - nearby.getOrDefault(material.getKey(), 0);
            if (missing > 0) demand(next, w, "material", material.getKey(), missing, 0, l);
          }
        }
        continue;
      }
    }
    demands.clear();
    demands.putAll(next);
    // Reports remain explicitly unavailable across unloads; an unload never means an empty chest.
    reports
        .values()
        .forEach(
            r ->
                r.loaded =
                    r.loaded
                        && handler(l, r.endpoint, ItemStack.EMPTY) != null
                        && (r.endpoint.worker != null
                            || Storage.canonical(l, r.endpoint.pos).equals(r.endpoint.pos)));
    List<ReportTarget> targets = new ArrayList<>();
    for (Station s :
        stations.values().stream().sorted(Comparator.comparing(x -> x.identity)).toList()) {
      BuildingProject warehouse = WorldData.get(l).buildings.get(s.identity);
      if (warehouse != null && warehouse.ready && home.equals(warehouse.home)) {
        for (BlockPos p : warehouse.chests(l))
          targets.add(
              new ReportTarget(
                  s, p, warehouse.purpose == WorksitePurpose.WAREHOUSE, Storage.handler(l, p, s)));
      } else {
        for (BlockPos p : s.chests)
          targets.add(new ReportTarget(s, p, false, Storage.handler(l, p, s)));
      }
      if (warehouse != null && warehouse.supplies.chest != null)
        targets.add(
            new ReportTarget(s, warehouse.supplies.chest, false, warehouse.supplies.handler(l)));
      if (s.mine != null && (s.mine.depotBuilt || s.mine.strip != null))
        for (BlockPos p : s.mine.storagePositions())
          targets.add(new ReportTarget(s, p, false, Storage.depotHandler(l, p, s.mine)));
    }
    Map<BlockPos, List<ReportTarget>> groups = new LinkedHashMap<>();
    landscaperChests.clear();
    for (var site : stations.values()) if (site.purpose == WorksitePurpose.LANDSCAPE)
      for (var chest : site.chests) if (l.hasChunkAt(chest)) landscaperChests.add(Storage.canonical(l,chest));
    for (var target : targets) {
      if (target.station.purpose == WorksitePurpose.LANDSCAPE && l.hasChunkAt(target.pos))
        landscaperChests.add(Storage.canonical(l,target.pos));
      if (Storage.logisticsChest(l, target.station, target.pos)
          && Storage.canonical(l, target.pos).equals(target.pos)) {
        groups.computeIfAbsent(target.pos, p -> new ArrayList<>()).add(target);
      }
    }
    targets = new ArrayList<>();
    for (var group : groups.values())
      targets.add(group.stream().filter(t -> t.warehouse).findFirst().orElse(group.get(0)));
    scanSlots = Balance.LOGISTICS_SLOTS.get();
    int start = targets.isEmpty() ? 0 : Math.floorMod(reportCursor, targets.size());
    for (int i = 0; i < targets.size(); i++) {
      int index = (start + i) % targets.size();
      var target = targets.get(index);
      if (report(
          l,
          target.station,
          target.pos,
          target.warehouse,
          target.handler,
          workers,
          groups.get(target.pos))) reportCursor = (index + 1) % targets.size();
    }
    var machineHome = WorldData.get(l).homes.get(home);
    if (machineHome != null)
      for (var machine :
          l.getEntitiesOfClass(
              Machine.class,
              new net.minecraft.world.phys.AABB(machineHome.pos()).inflate(MachineRules.RANGE + 4)))
        if (Objects.equals(machine.homeId, home) && Objects.equals(machine.owner, owner))
          MachineHauling.publish(this, machine);
    reserveSiteStocks(l, workers);
    for (Station site : stations.values()) {
      if (!rechargeSite(l, site)) continue;
      int target = siteBottleTarget(l, site.identity);
      String id = "site:" + site.identity + ":energy";
      // Unknown reports retain a stable request but cannot authorize a pickup.
      if (siteBottleCount(l, site.identity, false) >= target) continue;
      Demand d = previous.getOrDefault(id, new Demand());
      d.id = id;
      d.kind = "site_energy";
      d.totem = site.identity;
      d.item = Luminall.BOTTLE.get();
      d.quantity = target;
      d.priority = 1;
      if (d.born == 0) d.born = l.getGameTime();
      demands.put(id, d);
    }
    for (Station site : stations.values()) {
      if (site.purpose != WorksitePurpose.LANDSCAPE || !rechargeSite(l, site)
          || site.recalled || site.project().paused || site.loadedWorkers().stream().noneMatch(w -> member(w) && w.job() == WorkerJob.LANDSCAPER)) continue;
      for (Item item : List.of(Items.OAK_FENCE, Items.TORCH)) {
        String key = "site:" + site.identity + ":path:" + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
        Demand d = previous.getOrDefault(key,new Demand());
        d.id=key; d.kind="site_path"; d.item=item; d.totem=site.identity; d.priority=2;
        int stock=requestedStock(l,d,false);
        if (stock<0) continue;
        d.quantity=Math.max(0,siteStockTarget(l,d)-stock);
        if (d.quantity==0) continue;
        if (d.born==0) d.born=l.getGameTime();
        demands.put(key,d);
      }
      if (!site.landscapeFlowers) continue;
      String id = "site:" + site.identity + ":flowers";
      Demand d = previous.getOrDefault(id, new Demand());
      d.id = id;
      d.kind = "site_flowers";
      d.totem = site.identity;
      d.priority = 3;
      int stock = requestedStock(l, d, false);
      if (stock < 0 || stock >= 16) continue;
      d.quantity = 16 - stock;
      if (d.born == 0) d.born = l.getGameTime();
      demands.put(id, d);
    }
    for (Station site : stations.values())
      if (site.purpose == WorksitePurpose.GUARD_TOWER && rechargeSite(l, site)) {
        String id = "site:" + site.identity + ":healing";
        int target = siteBottleTarget(l, site.identity) * GuardTowerVisit.POTION_STOCK_PER_GUARD;
        if (siteStockCount(l, site.identity, false, true) >= target) continue;
        Demand d = previous.getOrDefault(id, new Demand());
        d.id = id;
        d.kind = "site_healing";
        d.totem = site.identity;
        d.item = Items.POTION;
        d.quantity = target;
        d.priority = 1;
        if (d.born == 0) d.born = l.getGameTime();
        demands.put(id, d);
      }
    for (Station site : stations.values()) {
      if (site.purpose != WorksitePurpose.INFIRMARY || !rechargeSite(l,site) || site.recalled || site.project().paused) continue;
      for (var supply : Infirmary.Supply.values()) {
        if (Infirmary.count(site,supply::matches) >= supply.target) continue;
        String id = "site:" + site.identity + ":medical:" + supply.name();
        Demand d = previous.getOrDefault(id,new Demand());
        d.id=id; d.kind="site_medical"; d.item=supply.item; d.totem=site.identity;
        d.quantity=supply.target; d.priority=2;
        if (d.born==0) d.born=l.getGameTime();
        demands.put(id,d);
      }
    }
    // Output requests use the same stable queue and aging as shortages, but never
    // masquerade as a worker equipment request or as a second item inventory.
    for (Report r : reports.values())
      if (r.loaded && r.output && !r.warehouse) {
        Map<Item, Integer> counts = new LinkedHashMap<>();
        for (ItemStack stack : r.workshop ? r.crafted : r.contents)
          if (!stack.isEmpty() && (r.workshop || !leaveInChest(stack)))
            counts.merge(stack.getItem(), stack.getCount(), Integer::sum);
        for (var entry : counts.entrySet()) {
          int reserve = r.reserves.getOrDefault(entry.getKey(), 0);
          int stock = entry.getValue();
          if (r.workshop && reserve > 0)
            stock = r.contents.stream().filter(stack -> stack.is(entry.getKey())).mapToInt(ItemStack::getCount).sum();
          int quantity = Math.min(entry.getValue(), stock - reserve);
          if (quantity <= 0) continue;
          String id =
              "collect:"
                  + key(r.endpoint)
                  + ":"
                  + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(entry.getKey());
          Demand d = previous.getOrDefault(id, new Demand());
          d.id = id;
          d.kind = r.usableSlots == 0 ? "output_full" : "collectible";
          d.source = r.endpoint;
          d.totem = r.endpoint.totem;
          d.item = entry.getKey();
          d.quantity = quantity;
          d.priority = r.usableSlots == 0 ? 1 : 2;
          if (d.born == 0) d.born = l.getGameTime();
          demands.put(id, d);
        }
      }
    parcels
        .entrySet()
        .removeIf(
            e -> {
              Parcel p = e.getValue();
              CompoundTag record = ledger.workers.get(e.getKey());
              if (record == null) return false;
              // Packed/dead cargo follows worker inventory drops; never put its parcel back at the
              // source.
              if (!record.getString("State").equals("Deployed")
                  || (record.getInt("Job") != WorkerJob.RUNNERTON
                      && record.getInt("Job") != WorkerJob.CRAFTERTON)
                  || !record.hasUUID("HomeId")
                  || !home.equals(record.getUUID("HomeId"))) return true;
              return p.outstanding() == 0 && l.getGameTime() - p.touched > 200;
            });
    orders.reconcile(l, stations.values());
    orders.planWorkshopInputs(l);
    orders.publishInputs(l);
    dirty(l);
  }

  private void demand(
      Map<String, Demand> next,
      Lumberton w,
      String kind,
      Item item,
      int amount,
      int priority,
      ServerLevel l) {
    String id =
        w.getUUID()
            + ":"
            + kind
            + ":"
            + (item == null
                ? "tool"
                : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item));
    if (kind.equals("material") && w.building.active() != null) id += ":" + w.building.active().id;
    Demand d = demands.getOrDefault(id, new Demand());
    d.id = id;
    d.worker = w.getUUID();
    d.totem = WorkerStock.siteId(w);
    d.kind = kind;
    d.item = item;
    d.quantity = amount;
    d.priority = priority;
    if (d.born == 0) d.born = l.getGameTime();
    next.put(id, d);
  }

  /**
   * Allocate one physical reserve across the site's containers; never reserve a full field per
   * chest.
   */
  private void reserveSiteStocks(ServerLevel l, List<Lumberton> workers) {
    for (Station station : stations.values()) {
      Map<Item, Integer> required = new LinkedHashMap<>();
      if (station.farm != null) required.putAll(station.farm.reserves(l));
      for (Lumberton worker : workers)
        if (station.identity.equals(WorkerStock.siteId(worker))) {
          WorkerStock.required(worker)
              .forEach(
                  (item, count) -> {
                    if (item == Luminall.BOTTLE.get() || worker.job() != WorkerJob.FARMINGTON)
                      required.merge(
                          item,
                          Math.max(0, count - WorkerStock.carried(worker, item)),
                          Integer::sum);
                  });
          if (worker.job() == WorkerJob.CRAFTERTON)
            worker.crafting.held.forEach(
                (item, count) ->
                    required.merge(
                        item, Math.max(0, count - worker.mining.carried(item)), Math::max));
          if (worker.job() == WorkerJob.LUMINARITON && WorkerStock.plants(worker) < 16) {
            for (Report local : reports.values())
              if (local.loaded && local.sites.contains(station.identity))
                for (ItemStack stack : local.contents)
                  if (LuminaService.plantingStock(stack))
                    required.merge(stack.getItem(), 16, Math::max);
          }
          if (worker.job() == WorkerJob.FARMINGTON)
            required.replaceAll((item, count) -> Math.max(0, count - worker.mining.carried(item)));
          if (worker.job() == WorkerJob.BUILDINGTON && worker.building.active() != null)
            worker
                .building
                .active()
                .remaining(l)
                .forEach(
                    (item, count) ->
                        required.merge(
                            item, Math.max(0, count - worker.mining.carried(item)), Integer::sum));
        }
      var project = station.project();
      if (project != null && !project.ready && station.purpose != WorksitePurpose.BUILDER)
        project.remaining(l).forEach((item, count) -> required.merge(item, count, Math::max));
      for (Report report :
          reports.values().stream()
              .filter(r -> r.loaded && r.sites.contains(station.identity))
              .sorted(Comparator.comparing(r -> key(r.endpoint)))
              .toList()) {
        Map<Item, Integer> actual = new HashMap<>();
        var handler = handler(l, report.endpoint, ItemStack.EMPTY);
        if (handler == null) continue;
        BuildingProject.count(handler, actual);
        required.replaceAll(
            (item, count) -> {
              int reserved = Math.min(count, actual.getOrDefault(item, 0));
              report.reserves.merge(item, reserved, Math::max);
              return count - reserved;
            });
      }
    }
  }

  private boolean report(
      ServerLevel l,
      Station s,
      BlockPos p,
      boolean warehouse,
      IItemHandler handler,
      List<Lumberton> workers,
      List<ReportTarget> aliases) {
    if (!l.hasChunkAt(p)) return false;
    BlockPos canonical = Storage.canonical(l, p);
    if (!canonical.equals(p)) return false;
    Endpoint endpoint = new Endpoint(s.identity, canonical, null);
    Report report = reports.computeIfAbsent(key(endpoint), id -> new Report());
    report.endpoint = endpoint;
    report.warehouse = warehouse;
    Set<UUID> sites = new HashSet<>(), supplies = new HashSet<>();
    for (var alias : aliases) {
      sites.add(alias.station.identity);
      if (alias.warehouse || (alias.station.flags(p) & 2) != 0)
        supplies.add(alias.station.identity);
    }
    report.workshop = aliases.stream().anyMatch(a -> a.station.purpose == WorksitePurpose.CRAFT);
    report.sites = sites;
    report.supplySites = supplies;
    report.output =
        !warehouse
            && aliases.stream()
                .anyMatch(
                    a ->
                        (a.station.mine != null && a.station.mine.depotCell(p))
                            || (a.station.flags(p) & 1) != 0);
    if (landscaperChests.contains(p) || ConstructionSupply.reserved(l, p) || builderStorage(l, endpoint))
      report.output = false;
    report.supply = !supplies.isEmpty() && !ConstructionSupply.reserved(l, p);
    if (handler == null) {
      report.loaded = false;
      return false;
    }
    if (handler.getSlots() > scanSlots) return false;
    scanSlots -= handler.getSlots();
    List<ItemStack> contents = new ArrayList<>();
    List<ItemStack> crafted = new ArrayList<>();
    var output = report.workshop ? WorkshopOutputs.chest(l, p) : null;
    int fingerprint = 1, space = 0;
    for (int i = 0; i < handler.getSlots(); i++) {
      ItemStack stack = handler.getStackInSlot(i).copy();
      contents.add(stack);
      int made = output == null ? 0 : output.count(handler, i);
      if (made > 0) crafted.add(stack.copyWithCount(made));
      fingerprint = 31 * fingerprint + stack.save(new CompoundTag()).hashCode();
      if (stack.isEmpty()
          || stack.getCount() < Math.min(stack.getMaxStackSize(), handler.getSlotLimit(i))) space++;
    }
    report.contents = contents;
    report.crafted = crafted;
    report.revision = fingerprint;
    report.usableSlots = space;
    report.loaded = true;
    Map<Item, Integer> reserves = new HashMap<>();
    for (Lumberton w : workers)
      if (sites.contains(w.totemId) && w.excavator())
        w.mining.requiredStock().forEach((item, count) -> reserves.merge(item, count, Math::max));
    report.reserves = reserves;
    return true;
  }

  public IItemHandler handler(ServerLevel l, Endpoint e, ItemStack item) {
    if (e.worker != null) {
      if (l.getEntity(e.worker) instanceof Machine m)
        return Objects.equals(home, m.homeId) && Objects.equals(owner, m.owner) ? m.cargo : null;
      if (!(l.getEntity(e.worker) instanceof Lumberton w)
          || !member(w)
          || !w.isAlive()
          || w.packing
          || !Objects.equals(e.totem, WorkerStock.siteId(w))) return null;
      if (Inventories.tool(w.job(), item)) return w.tools;
      return WorkerStock.accepts(w, item)
              || w.excavator() && w.mining.wants(item)
              || w.job() == WorkerJob.FARMINGTON && w.farming.reserve().containsKey(item.getItem())
              || w.job() == WorkerJob.BUILDINGTON
                  && w.building.active() != null
                  && !w.building.active().ready
          ? w.cargo
          : null;
    }
    Station s = stations.get(e.totem);
    if (s == null
        || s.isRemoved()
        || !l.hasChunkAt(s.getBlockPos())
        || l.getBlockEntity(s.getBlockPos()) != s
        || !owner.equals(s.owner)
        || !Storage.logisticsChest(l, s, e.pos)
        || !Permissions.allowed(l, e.pos, owner, Permissions.Action.INVENTORY)) return null;
    BuildingProject warehouse = WorldData.get(l).buildings.get(e.totem);
    if (warehouse != null && e.pos.equals(warehouse.supplies.chest))
      return home.equals(warehouse.home) ? warehouse.supplies.handler(l) : null;
    if (s.mine != null && s.mine.depotCell(e.pos)) return Storage.depotHandler(l, e.pos, s.mine);
    if (warehouse != null && warehouse.ready && warehouse.chests(l).contains(e.pos))
      return home.equals(warehouse.home) ? Storage.handler(l, e.pos, s) : null;
    return Storage.handler(l, e.pos, s);
  }

  public Station station(UUID id) {
    return stations.get(id);
  }

  public BlockPos position(ServerLevel l, Endpoint e) {
    if (e.worker != null
        && l.getEntity(e.worker) instanceof Machine m
        && Objects.equals(home, m.homeId)
        && Objects.equals(owner, m.owner)) return m.grid.relative(m.heading.getClockWise(), 2);
    return e.worker == null
        ? e.pos
        : l.getEntity(e.worker) instanceof Lumberton w && member(w) ? w.blockPosition() : null;
  }

  public boolean matches(ServerLevel l, Demand d, ItemStack stack) {
    if (stack.isEmpty()) return false;
    if ("site_medical".equals(d.kind)) return medicalSupply(d).matches(stack);
    if (d.kind.equals("site_healing")) return GuardTowerVisit.healingPotion(stack);
    if ("site_flowers".equals(d.kind)) return Landscaping.decoration(stack);
    if (d.kind.equals("flowers")) return LuminaService.plantingStock(stack);
    if (d.item == Luminall.BOTTLE.get()) return WorkerEnergy.fullBottle(stack);
    if (d.item != null) return stack.is(d.item);
    return l.getEntity(d.worker) instanceof Lumberton w
        && member(w)
        && (w.job() == WorkerJob.LANDSCAPER
            ? w.landscaping.needsShovel() && Inventories.shovel(stack)
                || w.landscaping.needsPick() && Inventories.pick(stack)
            : w.excavator()
                ? w.mining.acceptsNeededTool(stack)
                : w.job() == 3 ? Inventories.pick(stack) : Inventories.tool(w.job(), stack));
  }

  public int neededNow(ServerLevel l, Demand d) {
    if (d != null && d.kind.equals("rescue"))
      return l.getEntity(d.worker) instanceof Lumberton w && w.isAlive() && member(w)
          && !w.packing && w.operating() == 0 ? 1 : 0;
    if (d != null && d.kind.equals("stock"))
      return Math.max(0, d.quantity - orders.localStock(l, d.totem, d.item));
    if (d != null && d.kind.equals("craft_input")) return orders.inputNeed(l, d);
    if (siteEnergy(d)) {
      int stock = requestedStock(l,d,false);
      return stock < 0 ? 0 : Math.max(0, siteStockTarget(l, d) - stock);
    }
    if (d == null
        || !(l.getEntity(d.worker) instanceof Lumberton w)
        || !member(w)
        || !w.authorized
        || w.packing
        || !Objects.equals(WorkerStock.siteId(w), d.totem)) return 0;
    if (d.kind.equals("material")) return constructionNeed(l, d, null, true);
    if (d.kind.equals("energy"))
      return Math.max(
          0,
          WorkerStock.required(w).getOrDefault(Luminall.BOTTLE.get(), 1)
              - WorkerStock.carried(w, Luminall.BOTTLE.get()));
    if (d.kind.equals("flowers")) return Math.max(0, 16 - WorkerStock.plants(w) - localStock(l, d));
    if (d.item != null && WorkerStock.required(w).containsKey(d.item))
      return Math.max(
          0,
          WorkerStock.required(w).get(d.item) - WorkerStock.carried(w, d.item) - localStock(l, d));
    if (d.item != null)
      return w.job() == WorkerJob.FARMINGTON
          ? Math.max(
              0,
              w.farming.reserve().getOrDefault(d.item, 0)
                  - w.mining.carried(d.item)
                  - localStock(l, d))
          : w.excavator()
              ? Math.max(
                  0,
                  w.mining.requiredStock().getOrDefault(d.item, 0)
                      - w.mining.carried(d.item)
                      - localStock(l, d))
              : w.job() == WorkerJob.BUILDINGTON
                      && w.building.active() != null
                      && !w.building.active().ready
                  ? Math.max(
                      0,
                      w.building.active().supplies.needed(l).getOrDefault(d.item, 0)
                          - w.mining.carried(d.item)
                          - w.building.active().supplies.count(l, d.item))
                  : 0;
    if (localStock(l, d) > 0) return 0;
    return WorkerStock.needsTool(w) ? 1 : 0;
  }

  private int localStock(ServerLevel l, Demand d) {
    int available = 0;
    for (Report r : reports.values())
      if (r.loaded && r.supply && r.supplySites.contains(d.totem))
        for (ItemStack item : r.contents) if (matches(l, d, item)) available += item.getCount();
    return available;
  }

  public static boolean siteEnergy(Demand demand) {
    return demand != null
        && ("site_path".equals(demand.kind) || "site_flowers".equals(demand.kind) || "site_energy".equals(demand.kind) || "site_medical".equals(demand.kind) || "site_healing".equals(demand.kind));
  }

  private boolean rechargeSite(ServerLevel level, Station site) {
    if (site == null
        || site.isRemoved()
        || !level.hasChunkAt(site.getBlockPos())
        || level.getBlockEntity(site.getBlockPos()) != site
        || !owner.equals(site.owner)
        || site.purpose == WorksitePurpose.LUMINA
        || site.purpose == WorksitePurpose.HOUSE) return false;
    BuildingProject project = site.project();
    return project != null
        && project.ready
        && owner.equals(project.owner)
        && home.equals(project.home);
  }

  int siteBottleTarget(ServerLevel level, UUID totem) {
    Station site = stations.get(totem);
    if (!rechargeSite(level, site)) return 0;
    if (site.purpose == WorksitePurpose.GUARD_TOWER)
      return Math.max(
          1,
          (int)
              Ledger.get(level.getServer()).workers.values().stream()
                  .filter(
                      n ->
                          n.getInt("Job") == WorkerJob.GUARDINGTON
                              && n.getString("State").equals("Deployed")
                              && n.hasUUID("Owner")
                              && owner.equals(n.getUUID("Owner"))
                              && n.hasUUID("HomeId")
                              && home.equals(n.getUUID("HomeId")))
                  .count());
    Set<UUID> assigned = new HashSet<>(site.workers);
    assigned.addAll(site.guards);
    int count = 0;
    var ledger = Ledger.get(level.getServer());
    for (UUID id : assigned) {
      if (level.getEntity(id) instanceof Lumberton worker) {
        if (member(worker)
            && worker.isAlive()
            && !worker.packing
            && (totem.equals(worker.totemId)
                || worker.isGuard() && site == worker.guarding.assigned())) count++;
      } else {
        // An unloaded assigned worker still needs a reserve; dead/packed/reassigned ones do not.
        CompoundTag record = ledger.workers.get(id);
        if (record == null
            || !record.getString("State").equals("Deployed")
            || !record.hasUUID("Owner")
            || !owner.equals(record.getUUID("Owner"))
            || !record.hasUUID("HomeId")
            || !home.equals(record.getUUID("HomeId"))) continue;
        CompoundTag guarding = record.getCompound("Guarding");
        if (record.hasUUID("TotemId") && totem.equals(record.getUUID("TotemId"))
            || guarding.hasUUID("Site") && totem.equals(guarding.getUUID("Site"))) count++;
      }
    }
    return Math.max(1, count);
  }

  /** -1 is unavailable information, not proof that a building is empty. */
  int siteStockTarget(ServerLevel level, Demand d) {
    if ("site_path".equals(d.kind)) {
      Station site=station(d.totem);
      if (site==null || site.purpose!=WorksitePurpose.LANDSCAPE || !site.worksiteReady()) return 0;
      return PathLights.needed(site,PathLights.current(level,site),d.item);
    }
    if ("site_flowers".equals(d.kind)) return 16;
    if ("site_medical".equals(d.kind)) return medicalSupply(d).target;
    return siteBottleTarget(level, d.totem)
        * (d.kind.equals("site_healing") ? GuardTowerVisit.POTION_STOCK_PER_GUARD : 1);
  }

  private static Infirmary.Supply medicalSupply(Demand d) {
    for (var supply : Infirmary.Supply.values()) if (supply.item == d.item) return supply;
    throw new IllegalArgumentException("Unknown medical supply " + d.item);
  }

  int requestedStock(ServerLevel level, Demand demand, boolean fresh) {
    if ("site_path".equals(demand.kind)) {
      Station site=station(demand.totem);
      if (!rechargeSite(level,site) || site.recalled || site.project().paused) return -1;
      return siteStockCount(level,demand.totem,fresh,s -> s.is(demand.item));
    }
    if ("site_flowers".equals(demand.kind)) {
      Station site = station(demand.totem);
      if (!rechargeSite(level, site) || !site.landscapeFlowers || site.recalled || site.project().paused) return -1;
      return siteStockCount(level, demand.totem, fresh, Landscaping::decoration);
    }
    if (!"site_medical".equals(demand.kind))
      return siteStockCount(level,demand.totem,fresh,"site_healing".equals(demand.kind));
    Station s=station(demand.totem);
    return !rechargeSite(level,s) || s.purpose!=WorksitePurpose.INFIRMARY || s.recalled || s.project().paused
        || Infirmary.storage(s).isEmpty() ? -1 : Infirmary.count(s,medicalSupply(demand)::matches);
  }

  int siteBottleCount(ServerLevel level, UUID totem, boolean fresh) {
    return siteStockCount(level, totem, fresh, false);
  }

  int siteStockCount(ServerLevel level, UUID totem, boolean fresh, boolean healing) {
    return siteStockCount(level, totem, fresh, healing ? GuardTowerVisit::healingPotion : WorkerEnergy::fullBottle);
  }

  private int siteStockCount(ServerLevel level, UUID totem, boolean fresh, java.util.function.Predicate<ItemStack> matches) {
    Station site = stations.get(totem);
    if (!rechargeSite(level, site)) return -1;
    int count = 0, containers = 0;
    for (BlockPos pos : site.project().chests(level)) {
      if (!level.hasChunkAt(pos)) return -1;
      if (!Storage.isChest(level, pos)) continue;
      if (!Storage.canonical(level, pos).equals(pos)) continue;
      Endpoint endpoint = new Endpoint(totem, pos, null);
      if (fresh) {
        IItemHandler stock = handler(level, endpoint, ItemStack.EMPTY);
        if (stock == null) return -1;
        for (int slot = 0; slot < stock.getSlots(); slot++)
          if (matches.test(stock.getStackInSlot(slot)))
            count += stock.getStackInSlot(slot).getCount();
      } else {
        Report report = reports.get(key(endpoint));
        if (report == null || !report.loaded || !report.supplySites.contains(totem)) return -1;
        for (ItemStack stack : report.contents)
          if (matches.test(stack))
            count += stack.getCount();
      }
      containers++;
    }
    return containers == 0 ? -1 : count;
  }

  public Endpoint rechargeDestination(ServerLevel level, UUID totem, ItemStack item, UUID runner) {
    Station site = stations.get(totem);
    if (!rechargeSite(level, site)) return null;
    for (BlockPos pos : site.project().chests(level)) {
      if (!level.hasChunkAt(pos) || !Storage.canonical(level, pos).equals(pos)) continue;
      Endpoint endpoint = new Endpoint(totem, pos, null);
      if (capacity(level, endpoint, item, runner) > 0) return endpoint;
    }
    return null;
  }

  /** Fresh inventory check at the transfer, not during every movement tick. */
  public int rechargeAllowance(ServerLevel level, Demand demand) {
    int stock = requestedStock(level,demand,true);
    return stock < 0 ? 0 : Math.max(0, siteStockTarget(level, demand) - stock);
  }

  /** Reservations survive reload and remain owned while cargo is in transit or suspended. */
  public int constructionIncoming(
      ServerLevel level, BuildingProject project, Item item, UUID except) {
    return shipments().stream()
        .filter(
            p ->
                !Objects.equals(p.runner, except)
                    && !p.returning
                    && p.phase != Phase.COMPLETED
                    && p.item.is(item)
                    && p.request.endsWith(":" + project.id)
                    && (p.outstanding() > 0 || level.getGameTime() - p.touched <= 200))
        .mapToInt(p -> Math.max(0, p.quantity - p.delivered))
        .sum();
  }

  private int constructionNeed(
      ServerLevel level, Demand demand, UUID except, boolean includeLocal) {
    BuildingProject project = construction(level, demand);
    if (project == null || !(level.getEntity(demand.worker) instanceof Lumberton builder)) return 0;
    return Math.max(
        0,
        project.supplies.needed(level).getOrDefault(demand.item, 0)
            - project.supplies.count(level, demand.item)
            - project.carried(level, demand.item)
            - constructionIncoming(level, project, demand.item, except)
            - (includeLocal ? project.supplies.localStock(builder, demand.item) : 0));
  }

  public int neededForParcel(ServerLevel level, Parcel parcel, Demand demand, boolean delivering) {
    return demand != null && "material".equals(demand.kind)
        ? constructionNeed(level, demand, parcel.runner, !delivering)
        : neededNow(level, demand);
  }

  List<Parcel> shipments() {
    List<Parcel> result = new ArrayList<>(parcels.values());
    for (Parcel parcel : parcels.values()) result.addAll(parcel.freight);
    return result;
  }

  private int reservedSource(Endpoint e, ItemStack item) {
    return reservedSource(e, item, null);
  }

  private int reservedSource(Endpoint e, ItemStack item, UUID except) {
    return parcels.values().stream()
        .filter(
            p ->
                !Objects.equals(p.runner, except)
                    && p.outstanding() == 0
                    && p.phase != Phase.COMPLETED
                    && sameInventory(p.source, e)
                    && ItemStack.isSameItemSameTags(p.item, item))
        .mapToInt(p -> p.quantity)
        .sum();
  }

  public int capacity(ServerLevel l, Endpoint e, ItemStack item, UUID except) {
    IItemHandler h = handler(l, e, item);
    if (h == null) return 0;
    ItemStackHandler copy = new ItemStackHandler(h.getSlots());
    for (int i = 0; i < h.getSlots(); i++) copy.setStackInSlot(i, h.getStackInSlot(i).copy());
    for (Parcel p : shipments())
      if (!(p.runner.equals(except) && parcels.get(except) == p)
          && p.phase != Phase.COMPLETED
          && (p.outstanding() > 0 || !p.freight.isEmpty() || l.getGameTime() - p.touched <= 200)) {
        if (sameInventory(p.destination, e))
          virtualInsert(copy, h, p.item.copyWithCount(Math.max(0, p.quantity - p.delivered)));
      }
    int total = 0;
    for (int i = 0; i < copy.getSlots(); i++) {
      ItemStack stored = copy.getStackInSlot(i);
      if (!h.isItemValid(i, item)
          || !stored.isEmpty() && !ItemStack.isSameItemSameTags(stored, item)) continue;
      int limit = Math.min(item.getMaxStackSize(), h.getSlotLimit(i));
      total += Math.max(0, limit - stored.getCount());
    }
    return total;
  }

  private static void virtualInsert(ItemStackHandler copy, IItemHandler real, ItemStack stack) {
    int left = stack.getCount();
    for (int i = 0; i < copy.getSlots() && left > 0; i++) {
      var old = copy.getStackInSlot(i);
      if (!real.isItemValid(i, stack)
          || !old.isEmpty() && !ItemStack.isSameItemSameTags(old, stack)) continue;
      int n =
          Math.min(
              left,
              Math.max(
                  0, Math.min(stack.getMaxStackSize(), real.getSlotLimit(i)) - old.getCount()));
      if (n > 0) {
        copy.setStackInSlot(i, stack.copyWithCount(old.getCount() + n));
        left -= n;
      }
    }
  }

  public Endpoint warehouseDestination(ServerLevel l, ItemStack item, UUID except) {
    return reports.values().stream()
        .filter(r -> r.loaded && (item.is(Luminall.BOTTLE.get()) ? bottleSource(l, r.endpoint) : r.warehouse))
        .sorted(Comparator.comparing(r -> key(r.endpoint)))
        .filter(r -> capacity(l, r.endpoint, item, except) > 0)
        .map(r -> r.endpoint)
        .findFirst()
        .orElse(null);
  }

  private boolean activeVisit(ServerLevel level, Parcel parcel) {
    return parcel.phase != Phase.COMPLETED && (parcel.outstanding() > 0
        || !parcel.freight.isEmpty() || level.getGameTime() - parcel.touched <= 200);
  }

  public Parcel claim(Lumberton runner) {
    ServerLevel l = (ServerLevel) runner.level();
    refresh(l);
    if (!member(runner) || parcels.containsKey(runner.getUUID()))
      return parcels.get(runner.getUUID());
    Parcel rescue = claimRescue(runner);
    if (rescue != null) return rescue;
    var requested = requestedPickup(runner, null);
    if (requested == null) return collect(runner);
    parcels.put(runner.getUUID(), requested);
    dirty(l);
    return requested;
  }

  private Parcel requestedPickup(Lumberton runner, Report atChest) {
    ServerLevel l = (ServerLevel) runner.level();
    UUID except = atChest == null ? runner.getUUID() : null;
    var assigned = shipments().stream().filter(p -> activeVisit(l, p)).map(p -> p.request)
        .collect(java.util.stream.Collectors.toSet());
    List<Demand> ordered =
        demands.values().stream()
            .filter(
                d ->
                    d.source == null && !d.kind.equals("rescue")
                        && (d.worker != null || siteEnergy(d) || d.kind.equals("stock")))
            .filter(d -> !assigned.contains(d.id))
            .sorted(
                Comparator.comparing((Demand d) -> "site_flowers".equals(d.kind))
                    .thenComparingLong(
                        (Demand d) -> d.priority * 600L - (l.getGameTime() - d.born))
                    .thenComparing(d -> d.id))
            .toList();
    for (Demand d : ordered) {
      int needed = neededNow(l, d);
      BuildingProject construction = construction(l, d);
      if (needed <= 0) continue;
      for (Report r : atChest == null ? reports.values() : List.of(atChest)) {
        if (!r.loaded
            || !(r.supply || atChest != null && r.output)
            || d.kind.equals("craft_input") && !(r.warehouse || atChest != null && r.output && !r.workshop)
            || construction == null && r.supplySites.contains(d.totem)) continue;
        for (ItemStack stack : r.contents)
          if (!stack.isEmpty() && matches(l, d, stack)) {
            if (GuardTowerVisit.healingPotion(stack) && !d.kind.equals("site_healing")
                && r.sites.stream().map(stations::get).anyMatch(s -> s != null && s.purpose == WorksitePurpose.INFIRMARY)) continue;
            Endpoint to =
                (siteEnergy(d) || d.kind.equals("craft_input") || d.kind.equals("stock"))
                    ? rechargeDestination(l, d.totem, stack, except)
                    : construction != null && construction.supplies.handler(l) != null
                        ? new Endpoint(construction.totem, construction.supplies.chest, null)
                        : new Endpoint(d.totem, null, d.worker);
            if (to == null) continue;
            int available = available(l, r, stack, null, true, construction);
            if (sameInventory(r.endpoint, to)) continue;
            if (atChest != null && builderStorage(l, r.endpoint) && ConstructionMaterials.contains(stack)) continue;
            int space = capacity(l, to, stack, except);
            if (space == 0 && construction == null)
              for (Report local : reports.values())
                if (local.loaded && local.supply && local.supplySites.contains(d.totem)) {
                  int capacity = capacity(l, local.endpoint, stack, except);
                  if (capacity > 0) {
                    to = local.endpoint;
                    space = capacity;
                    break;
                  }
                }
            ItemStack load = stack.copyWithCount(Math.min(needed, available));
            int carriedSpace =
                load.getCount() - Inventories.insert(runner.cargo, load, true).getCount();
            int quantity = Math.min(Math.min(needed, available), Math.min(space, carriedSpace));
            if (quantity > 0) return makeParcel(runner.getUUID(), d.id, r.endpoint, to, stack, quantity, l.getGameTime());
          }
      }
    }
    return null;
  }

  /** Rescue claims share the saved parcel identity and source reservation machinery. */
  Parcel claimRescue(Lumberton runner) {
    ServerLevel level = (ServerLevel) runner.level();
    if (parcels.containsKey(runner.getUUID()) || !member(runner)) return null;
    for (Demand d : demands.values().stream()
        .filter(v -> v.kind.equals("rescue") && neededNow(level, v) > 0)
        .sorted(Comparator.comparingLong(v -> v.born)).toList()) {
      if (parcels.values().stream().anyMatch(p -> p.request.equals(d.id)
          && !p.returning && activeVisit(level, p))) continue;
      var target = (Lumberton) level.getEntity(d.worker);
      Endpoint to = new Endpoint(d.totem, null, d.worker);
      int own = WorkerEnergy.bottleSlot(target);
      if (own >= 0) return reserve(runner, d.id, to, to, target.cargo.getStackInSlot(own), 1);
      for (Report report : reports.values()) {
        if (!report.loaded || !report.supply || !bottleSource(level, report.endpoint)) continue;
        for (ItemStack bottle : report.contents)
          if (WorkerEnergy.fullBottle(bottle)
              && available(level, report, bottle, null, true) > 0
              && Inventories.insert(runner.cargo, bottle.copyWithCount(1), true).isEmpty())
            return reserve(runner, d.id, report.endpoint, to, bottle, 1);
      }
    }
    return null;
  }

  public int availableForCrafting(ServerLevel level, Report report, ItemStack item) {
    return report == null ? 0 : available(level, report, item, null, true, null);
  }

  /** A crafter without couriers may physically deliver its already-existing output. */
  public boolean offerCarried(Lumberton worker) {
    if (parcels.containsKey(worker.getUUID())) return true;
    ServerLevel level = (ServerLevel) worker.level();
    for (Demand demand :
        demands.values().stream()
            .filter(d -> d.source == null && d.worker != null && !d.worker.equals(worker.getUUID())
                && !d.kind.equals("craft_input"))
            .sorted(Comparator.comparingInt(d -> d.priority))
            .toList()) {
      int needed = neededNow(level, demand);
      if (needed <= 0) continue;
      for (int i = 0; i < worker.cargo.getSlots(); i++) {
        ItemStack stack = worker.cargo.getStackInSlot(i);
        if (!matches(level, demand, stack)
            || worker.cargoKeep(stack) >= worker.mining.carried(stack.getItem())) continue;
        BuildingProject construction = construction(level, demand);
        Endpoint destination =
            construction != null && construction.supplies.handler(level) != null
                ? new Endpoint(construction.totem, construction.supplies.chest, null)
                : new Endpoint(demand.totem, null, demand.worker);
        int amount =
            Math.min(
                Math.min(needed, stack.getCount()),
                capacity(level, destination, stack, worker.getUUID()));
        if (amount <= 0) continue;
        Parcel parcel =
            reserve(
                worker,
                demand.id,
                new Endpoint(WorkerStock.siteId(worker), null, worker.getUUID()),
                destination,
                stack,
                amount);
        parcel.picked = amount;
        parcel.phase = Phase.CARRYING;
        dirty(level);
        return true;
      }
    }
    return false;
  }

  static int routineCollectionBatch() {
    return (Math.min(64, Balance.RUNNER_BATCH.get()) * 3 + 1) / 2;
  }

  private Parcel collect(Lumberton runner) {
    ServerLevel l = (ServerLevel) runner.level();
    List<Report> output =
        reports.values().stream()
            .filter(r -> r.loaded && r.output && !r.warehouse)
            .sorted(Comparator.comparingInt(r -> r.usableSlots == 0 ? 0 : 1))
            .toList();
    for (int turn = 0; turn < output.size(); turn++) {
      Report r = output.get(Math.floorMod(collectionTurn + turn, output.size()));
      // Reserve quantities and destination space, not the whole building. Other Runners
      // may collect its remaining stock or deliver a different request at the same time.
      int queued = 0;
      long oldest = l.getGameTime();
      Set<String> counted = new HashSet<>();
      for (ItemStack stack : r.workshop ? r.crafted : r.contents) {
        if (stack.isEmpty() || !r.workshop && leaveInChest(stack)) continue;
        String signature = stack.getItem().toString() + ":" + stack.getTag();
        if (counted.add(signature)) queued += collectible(l, r, stack, null);
      }
      for (Demand d : demands.values())
        if (d.source != null && sameInventory(d.source, r.endpoint))
          oldest = Math.min(oldest, d.born);
      // Do not dispatch routine one-item errands. Small loads get fifteen seconds to accumulate;
      // a stack and a half or a backed-up source is useful immediately. Explicit demands bypass
      // this gate.
      if (queued < (r.workshop ? 1 : 2)
          || (queued < routineCollectionBatch()
              && r.usableSlots > 0
              && l.getGameTime() - oldest < 300)) continue;
      for (ItemStack stack : r.workshop ? r.crafted : r.contents) {
        if (stack.isEmpty() || !r.workshop && leaveInChest(stack)) continue;
        int available = collectible(l, r, stack, null);
        if (available <= 0) continue;
        Endpoint to = warehouseDestination(l, stack, runner.getUUID());
        if (to == null) continue;
        int max = available;
        ItemStack probe = stack.copyWithCount(max);
        int quantity =
            Math.min(
                max - Inventories.insert(runner.cargo, probe, true).getCount(),
                capacity(l, to, stack, runner.getUUID()));
        if (quantity > 0) {
          collectionTurn += turn + 1;
          return reserve(
              runner,
              "collect:"
                  + key(r.endpoint)
                  + ":"
                  + net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()),
              r.endpoint,
              to,
              stack,
              quantity);
        }
      }
    }
    return null;
  }

  /** Called only after physically reaching and withdrawing the requested parcel. */
  public void collectMore(Lumberton runner, Parcel parcel) {
    ServerLevel level = (ServerLevel) runner.level();
    var from = parcel.nextPickup == null ? parcel.source : parcel.nextPickup;
    parcel.nextPickup = null;
    if (from.pos == null) return;
    parcel.visited.add(from.pos);
    Report report = reports.get(key(from));
    if (report == null || !report.loaded || builderStorage(level, from)) return;
    if (!report.output || report.warehouse) {
      var stock = handler(level, from, ItemStack.EMPTY);
      if (stock != null && report.supply) loadRequests(level, runner, parcel, report, stock);
      return;
    }
    IItemHandler source = handler(level, from, ItemStack.EMPTY);
    if (source == null) return;
    // Exchange unpicked routine claims only during the physical transfer. Restore each
    // remaining claim against live stock and warehouse space before the next Runner ticks.
    var routine = parcels.values().stream().filter(p -> p != parcel && p.picked == 0
        && p.request.startsWith("collect:") && sameInventory(p.source, from))
        .sorted(Comparator.comparingLong(p -> p.touched)).toList();
    routine.forEach(p -> parcels.remove(p.runner));
    try {
      loadRequests(level, runner, parcel, report, source);
      var crafted = report.workshop ? WorkshopOutputs.chest(level, from.pos) : null;
      for (int slot = 0; slot < source.getSlots(); slot++) {
        ItemStack stack = source.getStackInSlot(slot);
        if (stack.isEmpty() || (crafted == null ? leaveInChest(stack) : crafted.count(source, slot) == 0)) continue;
        while (!stack.isEmpty() && Inventories.insert(runner.cargo, stack, true).getCount() < stack.getCount()) {
          int available = collectible(level, report, stack, runner.getUUID());
          Endpoint to = available > 0 ? warehouseDestination(level, stack, null) : null;
          if (to == null) break;
          var item = stack.copyWithCount(1);
          int moved = withdraw(level, report, source, slot, runner, Math.min(available, capacity(level, to, stack, null)), true);
          if (moved == 0) break;
          Parcel leg = parcel.freight.stream().filter(p -> p.request.startsWith("collect:")
              && sameInventory(p.destination, to) && ItemStack.isSameItemSameTags(p.item, item)).findFirst().orElse(null);
          if (leg == null) {
            leg = makeParcel(runner.getUUID(), "collect:visit", from, to, item, 0, level.getGameTime());
            parcel.freight.add(leg);
          }
          leg.quantity += moved;
          leg.picked = leg.quantity;
          leg.phase = Phase.CARRYING;
          stack = source.getStackInSlot(slot);
        }
      }
    } finally {
      for (Parcel other : routine) {
        other.quantity = Math.min(other.quantity, Math.min(collectible(level, report, other.item, null),
            capacity(level, other.destination, other.item, null)));
        if (other.quantity > 0) parcels.put(other.runner, other);
      }
    }
    if (parcel.request.startsWith("collect:")) {
      parcel.nextPickup = reports.values().stream()
          .filter(r -> r.loaded && r.output && !r.warehouse && r.endpoint.pos != null
              && Objects.equals(r.endpoint.totem, from.totem) && !parcel.visited.contains(r.endpoint.pos))
          .filter(r -> (r.workshop ? r.crafted : r.contents).stream().anyMatch(stack ->
              !stack.isEmpty() && (r.workshop || !leaveInChest(stack))
                  && Inventories.insert(runner.cargo, stack, true).getCount() < stack.getCount()
                  && (collectible(level, r, stack, null) > 0 || parcels.values().stream().anyMatch(p ->
                      p.picked == 0 && p.request.startsWith("collect:") && sameInventory(p.source, r.endpoint)
                          && ItemStack.isSameItemSameTags(p.item, stack)))))
          .min(Comparator.comparingDouble(r -> runner.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(r.endpoint.pos))))
          .map(r -> r.endpoint).orElse(null);
    }
    changed(level);
  }

  private void loadRequests(ServerLevel level, Lumberton runner, Parcel parcel, Report report, IItemHandler stock) {
    Parcel leg;
    while ((leg = requestedPickup(runner, report)) != null) {
      int limit = Math.min(leg.quantity, pickupAllowance(level, leg));
      var demand = demands.get(leg.request);
      if (siteEnergy(demand)) limit = Math.min(limit, rechargeAllowance(level, demand));
      for (int slot = 0; slot < stock.getSlots() && leg.picked < limit; slot++)
        if (ItemStack.isSameItemSameTags(stock.getStackInSlot(slot), leg.item))
          leg.picked += withdraw(level, report, stock, slot, runner, limit - leg.picked, false);
      if (leg.picked == 0) break;
      leg.quantity = leg.picked;
      leg.phase = Phase.CARRYING;
      parcel.freight.add(leg);
    }
  }

  public void complete(Lumberton worker) {
    Parcel parcel = parcels.get(worker.getUUID());
    if (parcel == null || parcel.freight.isEmpty()) {
      release(worker);
      return;
    }
    Parcel next = parcel.freight.stream().filter(p -> !p.request.startsWith("collect:"))
        .findFirst().orElse(parcel.freight.get(0));
    parcel.freight.remove(next);
    next.freight.addAll(parcel.freight);
    next.nextPickup = parcel.nextPickup;
    next.visited.addAll(parcel.visited);
    parcels.put(worker.getUUID(), next);
    changed((ServerLevel) worker.level());
  }

  private int collectible(ServerLevel level, Report report, ItemStack item, UUID runner) {
    int limit = available(level, report, item, runner, true);
    if (!report.workshop || limit == 0) return limit;
    var stock = handler(level, report.endpoint, item);
    var output = WorkshopOutputs.chest(level, report.endpoint.pos);
    int made = 0;
    for (int slot = 0; slot < stock.getSlots(); slot++)
      if (ItemStack.isSameItemSameTags(stock.getStackInSlot(slot), item)) made += output.count(stock, slot);
    return Math.min(limit, Math.max(0, made - reservedSource(report.endpoint, item, runner)));
  }

  int withdraw(ServerLevel level, Report report, IItemHandler stock, int slot, Lumberton runner,
      int limit, boolean collecting) {
    if (!report.workshop) return BuildingProject.move(stock, slot, runner.cargo, limit);
    var output = WorkshopOutputs.chest(level, report.endpoint.pos);
    int made = output.count(stock, slot);
    int moved = BuildingProject.move(stock, slot, runner.cargo, collecting ? Math.min(limit, made) : limit);
    if (moved > 0 && made > 0) {
      output.extracted(stock, slot);
    }
    return moved;
  }

  Report sourceReport(Parcel parcel) {
    return reports.get(key(parcel.source));
  }

  /** Identify Builder storage through aliases as well as its physical building footprint. */
  public boolean builderStorage(ServerLevel level, Endpoint endpoint) {
    if (endpoint.worker != null)
      return level.getEntity(endpoint.worker) instanceof Lumberton w
          && w.job() == WorkerJob.BUILDINGTON;
    Station station = stations.get(endpoint.totem);
    if (station != null && station.purpose == WorksitePurpose.BUILDER) return true;
    BuildingProject own = WorldData.get(level).buildings.get(endpoint.totem);
    if (own != null && own.purpose == WorksitePurpose.BUILDER) return true;
    if (endpoint.pos == null) return false;
    BlockPos pos = Storage.canonical(level, endpoint.pos);
    for (Station site : stations.values())
      if (site.purpose == WorksitePurpose.BUILDER)
        for (BlockPos chest : site.chests)
          if (Storage.canonical(level, chest).equals(pos)) return true;
    for (BuildingProject project : WorldData.get(level).buildings.values())
      if (project.purpose == WorksitePurpose.BUILDER
          && project.bounds(level).contains(net.minecraft.world.phys.Vec3.atCenterOf(pos)))
        return true;
    return false;
  }

  public int pickupAllowance(ServerLevel l, Parcel parcel) {
    if (!pickupSourceAllowed(l, parcel.source, parcel.item)) return 0;
    Report report = sourceReport(parcel);
    if (report != null && report.workshop && report.loaded) {
      if (parcel.request.startsWith("collect:")) return collectible(l, report, parcel.item, parcel.runner);
      var demand = demands.get(parcel.request);
      if (demand == null || !matches(l, demand, parcel.item)) return 0;
    }
    return report == null || !report.loaded
        ? 0
        : available(
            l,
            report,
            parcel.item,
            parcel.runner,
            true,
            construction(l, demands.get(parcel.request)));
  }

  private BuildingProject construction(ServerLevel l, Demand demand) {
    if (demand == null
        || !"material".equals(demand.kind)
        || demand.worker == null
        || !(l.getEntity(demand.worker) instanceof Lumberton worker)
        || !member(worker)
        || worker.job() != WorkerJob.BUILDINGTON) return null;
    var project = worker.building.active();
    return project != null && !project.ready && demand.id.endsWith(":" + project.id)
        ? project
        : null;
  }

  private int available(ServerLevel l, Report r, ItemStack item, UUID except, boolean committing) {
    return available(l, r, item, except, committing, null);
  }

  private boolean constructionSource(ServerLevel level, Report report) {
    BlockPos pos = report.endpoint.pos;
    if (pos == null || !level.hasChunkAt(pos)) return false;
    for (UUID id : report.sites) {
      Station station = stations.get(id);
      if (station == null) continue;
      if (station.mine != null && station.mine.depotCell(pos)) return true;
      BuildingProject project = station.project();
      if (project == null || !project.ready || !Objects.equals(project.owner, owner)) continue;
      if (!project.bounds(level).contains(net.minecraft.world.phys.Vec3.atCenterOf(pos))) continue;
      var state = level.getBlockState(pos);
      if (state.getBlock() instanceof net.minecraft.world.level.block.ChestBlock
          && state.getValue(net.minecraft.world.level.block.ChestBlock.TYPE)
              != net.minecraft.world.level.block.state.properties.ChestType.SINGLE
          && !project
              .bounds(level)
              .contains(
                  net.minecraft.world.phys.Vec3.atCenterOf(
                      pos.relative(
                          net.minecraft.world.level.block.ChestBlock.getConnectedDirection(
                              state))))) continue;
      return true;
    }
    return false;
  }

  private int available(
      ServerLevel l,
      Report r,
      ItemStack item,
      UUID except,
      boolean committing,
      BuildingProject construction) {
    if (!pickupSourceAllowed(l, r.endpoint, item)) return 0;
    if (construction != null && r.endpoint.worker == null && !constructionSource(l, r)) return 0;
    if (ConstructionSupply.reserved(l, r.endpoint.pos)
        || builderStorage(l, r.endpoint) && ConstructionMaterials.contains(item)) return 0;
    if (construction != null
        && construction.loadedBuilders(l).stream()
            .anyMatch(builder -> construction.supplies.builderSource(builder, r.endpoint.pos))) return 0;
    IItemHandler h = handler(l, r.endpoint, item);
    if (h == null) return 0;
    int same = 0, total = 0;
    for (int i = 0; i < h.getSlots(); i++) {
      ItemStack s = h.getStackInSlot(i);
      if (s.is(item.getItem())) total += s.getCount();
      if (ItemStack.isSameItemSameTags(s, item)) same += s.getCount();
    }
    int keep = r.reserves.getOrDefault(item.getItem(), 0);
    if (construction != null) {
      // Moving a project's own reserved stock into its chest is permitted; all other
      // projects, farmers and miners retain their current physical reserves.
      keep = freshWorksiteReserve(l, r, item.getItem(), construction.id);
      for (UUID siteId : r.sites) {
        Station site = stations.get(siteId);
        if (site != null)
          for (Lumberton worker : site.loadedWorkers())
            if (member(worker) && worker.excavator())
              keep = Math.max(keep, worker.mining.requiredStock().getOrDefault(item.getItem(), 0));
      }
    } else if (committing) keep = Math.max(keep, freshWorksiteReserve(l, r, item.getItem(), null));
    int available = Math.max(0, Math.min(same, total - keep) - reservedSource(r.endpoint, item, except));
    if (available == 0 || r.endpoint.pos == null) return available;
    for (UUID id : r.sites) {
      Station site = stations.get(id);
      if (site == null || site.purpose != WorksitePurpose.INFIRMARY || !site.worksiteReady()
          || !site.project().chests(l).contains(r.endpoint.pos)) continue;
      java.util.function.Predicate<ItemStack> match;
      int reserve;
      if (GuardTowerVisit.healingPotion(item)) {
        var type=net.minecraft.world.item.alchemy.PotionUtils.getPotion(item);
        match=s -> Infirmary.potion(s,type);
        reserve=Infirmary.RESERVE;
      } else {
        var supply=Arrays.stream(Infirmary.Supply.values()).filter(s -> s.matches(item)).findFirst().orElse(null);
        if (supply == null) continue;
        match=supply::matches;
        reserve=supply.target;
      }
      var chests=site.project().chests(l);
      int promised=parcels.values().stream().filter(p -> !Objects.equals(p.runner,except)
          && p.picked==0 && activeVisit(l,p) && p.source.pos!=null && chests.contains(p.source.pos)
          && match.test(p.item)).mapToInt(p -> p.quantity).sum();
      available=Math.min(available, Math.max(0,Infirmary.count(site,match)-reserve-promised));
    }
    return available;
  }

  /** Rechecked when reserving and withdrawing, including jobs restored from older saves. */
  public boolean pickupSourceAllowed(ServerLevel level, Endpoint source, ItemStack item) {
    if (item.is(Luminall.BOTTLE.get()) && !bottleSource(level, source)) return false;
    if (source.worker == null
        && (GuardTowerVisit.healingPotion(item) || item.getItem() instanceof ArrowItem)
        && station(source.totem) != null
        && station(source.totem).purpose == WorksitePurpose.GUARD_TOWER) return false;
    if (source.worker != null) {
      var entity = level.getEntity(source.worker);
      return entity instanceof Machine machine
              && Objects.equals(home, machine.homeId)
              && Objects.equals(owner, machine.owner)
          || entity instanceof Lumberton worker
              && member(worker)
              && worker.job() == WorkerJob.LUMINARITON;
    }
    Station site = stations.get(source.totem);
    if (source.pos == null) return false;
    if (item.is(Items.OAK_FENCE) || item.is(Items.TORCH)) {
      BlockPos canonical=Storage.canonical(level,source.pos);
      for (var shack : stations.values()) if (shack.purpose == WorksitePurpose.LANDSCAPE)
        for (var chest : shack.chests)
          if (level.hasChunkAt(chest) && Storage.canonical(level,chest).equals(canonical)) return false;
      for (var shack:WorldData.get(level).buildings.values())
        if (shack.purpose==WorksitePurpose.LANDSCAPE && shack.ready && shack.bounds(level).inflate(1).contains(
            net.minecraft.world.phys.Vec3.atCenterOf(source.pos))
            && shack.chests(level).stream().anyMatch(p -> level.hasChunkAt(p) && Storage.canonical(level,p).equals(canonical))) return false;
    }
    return site != null && site.purpose != WorksitePurpose.LANDSCAPE
        && owner.equals(site.owner) && Storage.logisticsChest(level, site, source.pos)
        && !landscaperChests.contains(Storage.canonical(level, source.pos));
  }

  private boolean bottleSource(ServerLevel level, Endpoint source) {
    if (source.worker != null)
      return level.getEntity(source.worker) instanceof Lumberton worker
          && member(worker)
          && worker.job() == WorkerJob.LUMINARITON;
    Station site = stations.get(source.totem);
    return site != null
        && site.purpose == WorksitePurpose.LUMINA
        && owner.equals(site.owner)
        && Storage.logisticsChest(level, site, source.pos);
  }

  private int freshWorksiteReserve(ServerLevel l, Report source, Item item, UUID exceptProject) {
    int required = 0;
    Set<UUID> countedWorkers = new HashSet<>(), projects = new HashSet<>();
    for (UUID id : source.sites) {
      Station site = stations.get(id);
      if (site == null) continue;
      if (site.farm != null) required += site.farm.reserves(l).getOrDefault(item, 0);
      var local = site.project();
      if (local != null
          && !local.ready
          && !local.id.equals(exceptProject)
          && projects.add(local.id)) required += local.remaining(l).getOrDefault(item, 0);
      for (Lumberton worker : site.loadedWorkers()) {
        if (member(worker)
            && worker.job() != WorkerJob.FARMINGTON
            && worker.job() != WorkerJob.BUILDINGTON
            && countedWorkers.add(worker.getUUID())) {
          int keep = WorkerStock.required(worker).getOrDefault(item, 0);
          if (worker.job() == WorkerJob.CRAFTERTON)
            keep = Math.max(keep, worker.crafting.held.getOrDefault(item, 0));
          required += Math.max(0, keep - WorkerStock.carried(worker, item));
        }
        if (!member(worker)
            || worker.job() != WorkerJob.FARMINGTON && worker.job() != WorkerJob.BUILDINGTON
            || !countedWorkers.add(worker.getUUID())) continue;
        if (worker.job() == WorkerJob.BUILDINGTON) {
          var active = worker.building.active();
          if (active != null && active.id.equals(exceptProject)) continue;
          if (active != null && !active.ready && projects.add(active.id))
            required += active.remaining(l).getOrDefault(item, 0);
        }
        if (worker.job() == WorkerJob.FARMINGTON || worker.job() == WorkerJob.BUILDINGTON)
          required -= worker.mining.carried(item);
      }
    }
    for (Parcel parcel : shipments())
      if (!parcel.returning
          && parcel.item.is(item)
          && countedWorkers.contains(parcel.destination.worker)) required -= parcel.outstanding();
    // A bounded fresh scan can undercount distant stock, which conservatively keeps extra reserve.
    int budget = Balance.LOGISTICS_SLOTS.get();
    for (Report other : reports.values()) {
      if (required <= 0 || budget <= 0) break;
      if (!other.loaded
          || sameInventory(source.endpoint, other.endpoint)
          || Collections.disjoint(source.sites, other.sites)) continue;
      var stock = handler(l, other.endpoint, ItemStack.EMPTY);
      if (stock == null) continue;
      for (int slot = 0; slot < stock.getSlots() && budget-- > 0; slot++)
        if (stock.getStackInSlot(slot).is(item)) required -= stock.getStackInSlot(slot).getCount();
    }
    return Math.max(0, required);
  }

  private Parcel reserve(
      Lumberton w, String request, Endpoint source, Endpoint to, ItemStack stack, int count) {
    var p = makeParcel(w.getUUID(), request, source, to, stack, count, w.level().getGameTime());
    parcels.put(p.runner, p);
    dirty((ServerLevel) w.level());
    return p;
  }

  private static Parcel makeParcel(UUID runner, String request, Endpoint source, Endpoint to,
      ItemStack stack, int count, long now) {
    Parcel p = new Parcel();
    p.runner = runner;
    p.request = request;
    p.source = source;
    p.destination = to;
    p.item = stack.copyWithCount(1);
    p.quantity = count;
    p.touched = now;
    return p;
  }

  public void release(Lumberton w) {
    parcels.remove(w.getUUID());
    if (w.level() instanceof ServerLevel l) dirty(l);
  }

  public void changed(ServerLevel l) {
    nextRefresh = 0;
    dirty(l);
  }

  public CompoundTag save() {
    CompoundTag n = new CompoundTag();
    n.putUUID("Home", home);
    n.putUUID("Owner", owner);
    n.put("Orders", orders.save());
    n.putInt("CollectionTurn", collectionTurn);
    ListTag list = new ListTag();
    parcels.values().forEach(p -> list.add(p.save()));
    n.put("Parcels", list);
    ListTag aging = new ListTag();
    demands
        .values()
        .forEach(
            d -> {
              CompoundTag a = new CompoundTag();
              a.putString("Id", d.id);
              a.putLong("Born", d.born);
              aging.add(a);
            });
    n.put("Aging", aging);
    ListTag clearing = new ListTag();
    obstacles.values().forEach(r -> clearing.add(r.save()));
    n.put("ForestryObstacles", clearing);
    return n;
  }

  public static LogisticsNetwork load(CompoundTag n) {
    LogisticsNetwork network = new LogisticsNetwork();
    network.home = n.getUUID("Home");
    network.owner = n.getUUID("Owner");
    network.orders.load(n.getCompound("Orders"));
    network.collectionTurn = n.getInt("CollectionTurn");
    for (Tag tag : n.getList("ForestryObstacles", 10)) {
      ForestryHelp.Request r = ForestryHelp.Request.load((CompoundTag) tag);
      if (network.obstacles.size() < 256) network.obstacles.put(r.pos.asLong(), r);
    }
    for (Tag t : n.getList("Parcels", 10)) {
      Parcel p = Parcel.load((CompoundTag) t);
      network.parcels.put(p.runner, p);
    }
    for (Tag t : n.getList("Aging", 10)) {
      CompoundTag a = (CompoundTag) t;
      Demand d = new Demand();
      d.id = a.getString("Id");
      d.born = a.getLong("Born");
      network.demands.put(d.id, d);
    }
    return network;
  }
}
