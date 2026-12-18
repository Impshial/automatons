package dev.automatons;

import dev.luminancy.Luminall;
import dev.luminancy.Luminancy;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;

/** Persistent identities, quantity claims and dismissals. Items remain in real inventories. */
public final class NetworkOrders {
  public static final class Claim {
    public UUID worker, site;
    public int quantity, produced;
    public long touched;
    public String status = "Planning ingredients";
    public final Map<Item, Integer> inputs = new LinkedHashMap<>(),
        deliveries = new LinkedHashMap<>();

    CompoundTag save() {
      var n = new CompoundTag();
      n.putUUID("Worker", worker);
      n.putUUID("Site", site);
      n.putInt("Quantity", quantity);
      n.putInt("Produced", produced);
      n.putLong("Touched", touched);
      n.putString("Status", status);
      n.put("Inputs", items(inputs));
      n.put("Deliveries", items(deliveries));
      return n;
    }

    static Claim load(CompoundTag n) {
      var c = new Claim();
      c.worker = n.getUUID("Worker");
      c.site = n.getUUID("Site");
      c.quantity = n.getInt("Quantity");
      c.produced = n.getInt("Produced");
      c.touched = n.getLong("Touched");
      c.status = n.getString("Status");
      readItems(n.getList("Inputs", 10), c.inputs);
      readItems(n.getList("Deliveries", 10), c.deliveries);
      return c;
    }
  }

  public static final class Order {
    public UUID id = UUID.randomUUID(), recipient, site;
    public String key, kind, status = "Waiting for available supplies", displaySlot = "";
    public Item output = Items.AIR;
    public int quantity, priority, job;
    public long born;
    public boolean dismissed, stockTarget;
    public final Map<UUID, Claim> claims = new LinkedHashMap<>();

    CompoundTag save() {
      var n = new CompoundTag();
      n.putUUID("Id", id);
      n.putString("Key", key);
      n.putString("Kind", kind);
      n.putString("Status", status);
      n.putString("DisplaySlot", displaySlot);
      n.putString("Output", BuiltInRegistries.ITEM.getKey(output).toString());
      n.putInt("Quantity", quantity);
      n.putInt("Priority", priority);
      n.putInt("Job", job);
      n.putLong("Born", born);
      if (recipient != null) n.putUUID("Recipient", recipient);
      if (site != null) n.putUUID("Site", site);
      n.putBoolean("Dismissed", dismissed);
      n.putBoolean("StockTarget", stockTarget);
      var list = new ListTag();
      claims.values().forEach(c -> list.add(c.save()));
      n.put("Claims", list);
      return n;
    }

    static Order load(CompoundTag n) {
      var o = new Order();
      o.id = n.getUUID("Id");
      o.key = n.getString("Key");
      o.kind = n.getString("Kind");
      o.status = n.getString("Status");
      o.displaySlot = n.getString("DisplaySlot");
      o.output =
          BuiltInRegistries.ITEM.get(
              new net.minecraft.resources.ResourceLocation(dev.luminancy.FuelPieceItem.canonical(n.getString("Output"))));
      o.quantity = n.getInt("Quantity");
      o.priority = n.getInt("Priority");
      o.job = n.getInt("Job");
      o.born = n.getLong("Born");
      o.recipient = n.hasUUID("Recipient") ? n.getUUID("Recipient") : null;
      o.site = n.hasUUID("Site") ? n.getUUID("Site") : null;
      o.dismissed = n.getBoolean("Dismissed");
      o.stockTarget = n.getBoolean("StockTarget");
      for (Tag t : n.getList("Claims", 10)) {
        Claim c = Claim.load((CompoundTag) t);
        o.claims.put(c.worker, c);
      }
      return o;
    }
  }

  private final LogisticsNetwork network;
  public final Map<UUID, Order> all = new LinkedHashMap<>();

  public NetworkOrders(LogisticsNetwork network) {
    this.network = network;
  }

  private static ListTag items(Map<Item, Integer> values) {
    ListTag list = new ListTag();
    values.forEach(
        (item, count) -> {
          var n = new CompoundTag();
          n.putString("Item", BuiltInRegistries.ITEM.getKey(item).toString());
          n.putInt("Count", count);
          list.add(n);
        });
    return list;
  }

  private static void readItems(ListTag list, Map<Item, Integer> values) {
    for (Tag tag : list) {
      var n = (CompoundTag) tag;
      Item item =
          BuiltInRegistries.ITEM.get(
              new net.minecraft.resources.ResourceLocation(dev.luminancy.FuelPieceItem.canonical(n.getString("Item"))));
      if (item != Items.AIR) values.put(item, Math.max(0, n.getInt("Count")));
    }
  }

  public CompoundTag save() {
    var n = new CompoundTag();
    var list = new ListTag();
    all.values().forEach(o -> list.add(o.save()));
    n.put("Orders", list);
    var ovens = new ListTag();
    batches.values().forEach(b -> ovens.add(b.save()));
    n.put("Batches", ovens);
    return n;
  }

  public void load(CompoundTag n) {
    all.clear();
    for (Tag tag : n.getList("Orders", 10)) {
      Order o = Order.load((CompoundTag) tag);
      all.put(o.id, o);
    }
    batches.clear();
    for (Tag tag : n.getList("Batches", 10)) {
      Batch b = Batch.load((CompoundTag) tag);
      batches.put(b.pos.asLong(), b);
    }
  }

  public Order forDemand(String key) {
    return all.values().stream().filter(o -> o.key.equals(key)).findFirst().orElse(null);
  }

  public Order assigned(UUID worker) {
    return all.values().stream()
        .filter(o -> !o.dismissed && o.claims.containsKey(worker))
        .findFirst()
        .orElse(null);
  }

  private Order upsert(
      String key,
      String kind,
      Item item,
      int amount,
      int priority,
      UUID recipient,
      UUID site,
      int job,
      long now) {
    Order o = forDemand(key);
    if (o == null || o.job != job || o.output != (item == null ? Items.AIR : item)) {
      if (o != null) all.remove(o.id);
      o = new Order();
      o.key = key;
      o.kind = kind;
      o.output = item == null ? Items.AIR : item;
      o.recipient = recipient;
      o.site = site;
      o.job = job;
      o.born = now;
      all.put(o.id, o);
    }
    o.quantity = amount;
    o.priority = priority;
    return o;
  }

  /** Called only after the network has built fresh demands and loaded-site telemetry. */
  public void reconcile(ServerLevel level, Collection<Station> sites) {
    Set<String> seen = new HashSet<>();
    for (var d : new ArrayList<>(network.demands.values())) {
      if (d.kind == null || d.kind.equals("craft_input")) continue;
      int job = d.worker != null && level.getEntity(d.worker) instanceof Lumberton w ? w.job() : 0;
      Item output = d.item;
      if (output == null
          && d.kind.equals("tool")
          && level.getEntity(d.worker) instanceof Lumberton w) output = tool(w);
      Order o =
          upsert(d.id, d.kind, output, d.quantity, d.priority, d.worker, d.totem, job, d.born);
      seen.add(o.key);
      if (o.dismissed) network.demands.remove(d.id);
    }
    for (Station site : sites)
      if (site.purpose == WorksitePurpose.CRAFT)
        for (var target : site.craftOrders.entrySet()) {
          String key =
              "stock:" + site.identity + ":" + BuiltInRegistries.ITEM.getKey(target.getKey());
          Order o =
              upsert(
                  key,
                  "stock",
                  target.getKey(),
                  target.getValue(),
                  3,
                  null,
                  site.identity,
                  0,
                  level.getGameTime());
          o.stockTarget = true;
          seen.add(key);
        }
    for (Station site : sites)
      if (site.purpose == WorksitePurpose.CRAFT && display(level, site) != null) {
        var stand = display(level, site);
        for (var slot :
            List.of(
                net.minecraft.world.entity.EquipmentSlot.HEAD,
                net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS,
                net.minecraft.world.entity.EquipmentSlot.FEET))
          if (stand.getItemBySlot(slot).isEmpty()) {
            Item item =
                switch (slot) {
                  case HEAD -> Items.IRON_HELMET;
                  case CHEST -> Items.IRON_CHESTPLATE;
                  case LEGS -> Items.IRON_LEGGINGS;
                  default -> Items.IRON_BOOTS;
                };
            Order o =
                upsert(
                    "display:" + site.identity + ":" + slot.getName(),
                    "display",
                    item,
                    1,
                    4,
                    null,
                    site.identity,
                    0,
                    level.getGameTime());
            o.displaySlot = slot.getName();
            seen.add(o.key);
          }
      }
    // A paused/unloaded worker is not evidence that a dismissed shortage has been resolved.
    all.values().removeIf(o -> !seen.contains(o.key) && resolved(level, o, sites));
    for (Order o : all.values()) {
      o.claims
          .values()
          .removeIf(
              c -> {
                if (!(level.getEntity(c.worker) instanceof Lumberton w)) {
                  var record = Ledger.get(level.getServer()).workers.get(c.worker);
                  return record == null
                      || !record.getString("State").equals("Deployed")
                      || record.getInt("Job") != WorkerJob.CRAFTERTON;
                }
                return !network.member(w)
                    || !w.isAlive()
                    || w.packing
                    || w.job() != WorkerJob.CRAFTERTON
                    || w.station() == null
                    || !w.station().identity.equals(c.site);
              });
    }
  }

  private boolean resolved(ServerLevel level, Order o, Collection<Station> sites) {
    if (o.recipient != null) {
      if (!(level.getEntity(o.recipient) instanceof Lumberton w)) {
        var n = Ledger.get(level.getServer()).workers.get(o.recipient);
        return n == null
            || n.getString("State").equals("Destroyed")
            || n.getString("State").equals("Packed")
            || n.getInt("Job") != o.job;
      }
      if (!network.member(w) || w.job() != o.job) return true;
      if (o.kind.equals("tool")) return !WorkerStock.needsTool(w);
      return WorkerStock.carried(w, o.output) >= WorkerStock.required(w).getOrDefault(o.output, 0);
    }
    if (o.kind.equals("display")) {
      Station site = network.station(o.site);
      var stand = site == null ? null : display(level, site);
      return site != null
          && (stand == null
              || !stand
                  .getItemBySlot(net.minecraft.world.entity.EquipmentSlot.byName(o.displaySlot))
                  .isEmpty());
    }
    if (o.stockTarget)
      return sites.stream()
          .anyMatch(s -> s.identity.equals(o.site) && !s.craftOrders.containsKey(o.output));
    if (o.kind.equals("site_energy")) {
      // A saved house reserve can be retired even while its anchor chunk is unloaded.
      var building = WorldData.get(level).buildings.get(o.site);
      if (building != null && building.purpose == WorksitePurpose.HOUSE) return true;
    }
    if (o.kind.startsWith("site_")) return network.station(o.site) != null;
    return o.key.startsWith("collect:")
        && network.reports.values().stream()
            .anyMatch(
                r ->
                    r.loaded
                        && Objects.equals(r.endpoint.totem(), o.site)
                        && r.contents.stream().noneMatch(s -> s.is(o.output)));
  }

  static Item tool(Lumberton w) {
    if (w.excavator()) {
      for (Item item :
          List.of(
              Items.IRON_PICKAXE,
              Items.IRON_SHOVEL,
              Items.DIAMOND_PICKAXE,
              Items.DIAMOND_SHOVEL,
              Items.NETHERITE_PICKAXE,
              Items.NETHERITE_SHOVEL))
        if (w.mining.acceptsNeededTool(new ItemStack(item))) return item;
    }
    return switch (w.job()) {
      case WorkerJob.LUMBERTON -> Items.IRON_AXE;
      case WorkerJob.MININGTON, WorkerJob.QUARRYTON -> Items.IRON_PICKAXE;
      case WorkerJob.FARMINGTON -> Items.IRON_HOE;
      case WorkerJob.BUILDINGTON -> Automatons.HAMMER.get();
      case WorkerJob.CRAFTERTON -> Automatons.WRENCH.get();
      case WorkerJob.HUNTERTON, WorkerJob.GUARDINGTON -> Items.IRON_SWORD;
      case WorkerJob.FISHERTON -> Items.FISHING_ROD;
      case WorkerJob.RANCHERTON -> Items.SHEARS;
      case WorkerJob.LANDSCAPER -> w.landscaping.needsPick()
          ? Items.IRON_PICKAXE
          : Items.IRON_SHOVEL;
      default -> Items.AIR;
    };
  }

  static net.minecraft.world.entity.decoration.ArmorStand display(ServerLevel level, Station site) {
    if (site.project() == null) return null;
    BlockPos pos = new SiteLayout(site.project(), level).feature("armor_stand");
    return level
        .getEntitiesOfClass(
            net.minecraft.world.entity.decoration.ArmorStand.class,
            new net.minecraft.world.phys.AABB(pos).inflate(.7))
        .stream()
        .findFirst()
        .orElse(null);
  }

  public int localStock(ServerLevel level, UUID siteId, Item item) {
    Station site = network.station(siteId);
    if (site == null) return 0;
    int count = 0;
    Set<BlockPos> seen = new HashSet<>();
    for (BlockPos pos : site.chests)
      if (seen.add(Storage.canonical(level, pos))) {
        var h = Storage.handler(level, pos, site);
        if (h != null)
          for (int i = 0; i < h.getSlots(); i++)
            if (h.getStackInSlot(i).is(item)) count += h.getStackInSlot(i).getCount();
      }
    return count;
  }

  public static final class Batch {
    public BlockPos pos;
    public UUID worker, order, site;
    public int pending, quota = 1;
    public ItemStack input = ItemStack.EMPTY, output = ItemStack.EMPTY;

    CompoundTag save() {
      var n = new CompoundTag();
      n.putLong("Pos", pos.asLong());
      n.putUUID("Worker", worker);
      n.putUUID("Order", order);
      n.putUUID("Site", site);
      n.put("Input", input.save(new CompoundTag()));
      n.put("Output", output.save(new CompoundTag()));
      n.putInt("Pending", pending);
      n.putInt("Quota", quota);
      return n;
    }

    static Batch load(CompoundTag n) {
      var b = new Batch();
      b.pos = BlockPos.of(n.getLong("Pos"));
      b.worker = n.getUUID("Worker");
      b.order = n.getUUID("Order");
      b.site = n.getUUID("Site");
      b.input = ItemStack.of(n.getCompound("Input"));
      b.output = ItemStack.of(n.getCompound("Output"));
      b.pending = n.getInt("Pending");
      b.quota = Math.max(1, n.getInt("Quota"));
      return b;
    }
  }

  public final Map<Long, Batch> batches = new LinkedHashMap<>();

  public void reconcileBatches(ServerLevel level) {
    batches
        .values()
        .removeIf(
            b -> {
              if (!level.hasChunkAt(b.pos)) return false;
              if (!(level.getBlockEntity(b.pos)
                  instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity f))
                return true;
              b.pending =
                  (ItemStack.isSameItemSameTags(f.getItem(0), b.input)
                          ? f.getItem(0).getCount() * b.output.getCount()
                          : 0)
                      + (ItemStack.isSameItemSameTags(f.getItem(2), b.output)
                          ? f.getItem(2).getCount()
                          : 0);
              return b.pending == 0;
            });
  }

  public List<ItemStack> committed(ServerLevel level, UUID order) {
    return committed(level, order, null);
  }

  public List<ItemStack> committed(ServerLevel level, UUID order, UUID worker) {
    reconcileBatches(level);
    // An unloaded oven retains its last observed commitment until its actual inventory is
    // available.
    return batches.values().stream()
        .filter(
            b ->
                b.order.equals(order)
                    && (worker == null || b.worker.equals(worker))
                    && b.pending > 0)
        .map(b -> b.output.copyWithCount(b.pending))
        .toList();
  }

  public void loaded(
      Lumberton worker, Order order, BlockPos pos, ItemStack input, ItemStack output) {
    Batch b = new Batch();
    b.pos = pos.immutable();
    b.worker = worker.getUUID();
    b.order = order.id;
    b.site = worker.station().identity;
    b.input = input.copyWithCount(1);
    b.output = output.copy();
    Claim claim = order.claims.get(b.worker);
    b.quota = claim == null ? 1 : Math.max(1, claim.quantity - claim.produced);
    batches.put(pos.asLong(), b);
    reconcileBatches((ServerLevel) worker.level());
    network.changed((ServerLevel) worker.level());
  }

  private boolean recoverBatch(Lumberton worker, Order order, int shortage) {
    List<Batch> abandoned =
        batches.values().stream()
            .filter(b -> b.order.equals(order.id) && !order.claims.containsKey(b.worker))
            .toList();
    if (abandoned.isEmpty()) return true;
    var batch =
        abandoned.stream()
            .filter(b -> b.site.equals(worker.station().identity))
            .findFirst()
            .orElse(null);
    if (batch == null) {
      order.status = "Waiting for unfinished work at original workshop";
      return false;
    }
    UUID former = batch.worker;
    Claim claim =
        order.claims.computeIfAbsent(
            worker.getUUID(),
            id -> {
              Claim c = new Claim();
              c.worker = id;
              c.site = batch.site;
              c.quantity = Math.min(shortage, batch.quota);
              return c;
            });
    for (Batch b : abandoned)
      if (b.worker.equals(former) && b.site.equals(claim.site)) b.worker = worker.getUUID();
    network.changed((ServerLevel) worker.level());
    return true;
  }

  public int productionNeed(ServerLevel level, Order target) {
    int stock = 0;
    Set<String> counted = new HashSet<>();
    for (var r : network.reports.values())
      if (r.loaded
          && r.supply
          && r.endpoint.worker() == null
          && counted.add(r.endpoint.toString())) {
        var h = network.handler(level, r.endpoint, new ItemStack(target.output));
        if (h == null) continue;
        var demand = network.demands.get(target.key);
        Set<Item> types = new HashSet<>();
        for (int slot = 0; slot < h.getSlots(); slot++) {
          ItemStack item = h.getStackInSlot(slot);
          if (types.add(item.getItem())
              && (demand != null ? network.matches(level, demand, item) : item.is(target.output)))
            stock += network.availableForCrafting(level, r, item);
        }
      }
    for (Lumberton crafter : network.crafters(level))
      stock += crafter.mining.carried(target.output);
    for (var p : network.shipments())
      if (!p.returning && p.item.is(target.output)) stock += Math.max(0, p.quantity - p.delivered);
    for (Order o : production(level)) {
      if (o.output != target.output) continue;
      int needed =
          o.stockTarget || o.kind.equals("display")
              ? o.quantity
              : network.demands.containsKey(o.key) ? network.demands.get(o.key).quantity : 0;
      int used = Math.min(stock, needed);
      stock -= used;
      if (o == target) return Math.max(0, needed - used);
    }
    return 0;
  }

  private final Map<String, LogisticsNetwork.Demand> workshopInputs = new LinkedHashMap<>();
  private final Map<UUID, RecipeQuantities.Purchases> shoppingByCrafter = new HashMap<>();
  private boolean assignmentsChanged;

  static String workshopInput(UUID worker, Item item) {
    return "input:workshop:" + worker + ":" + BuiltInRegistries.ITEM.getKey(item);
  }

  /** Each producer buys only for its own claims. Allocate shared chest stock once per workshop. */
  void planWorkshopInputs(ServerLevel level) {
    assignmentsChanged = false;
    workshopInputs.clear();
    shoppingByCrafter.clear();
    var workers = network.crafters(level).stream().filter(NetworkOrders::canProduce)
        .sorted(Comparator.comparing(Lumberton::getUUID)).toList();
    if (workers.isEmpty()) return;
    reconcileBatches(level);
    Map<UUID, List<ItemStack>> chestStock = new HashMap<>();
    var queue = production(level);
    Map<UUID, Integer> shortages = new HashMap<>();
    for (var order : queue)
      if (!order.claims.isEmpty()) shortages.put(order.id, productionNeed(level, order));
    var initialShortages = Map.copyOf(shortages);
    for (var crafter : workers) {
      Station site = crafter.station();
      Map<Item, Integer> outputs = new LinkedHashMap<>(), finished = new HashMap<>();
      Order first = null;
      for (var order : queue) {
        var claim = order.claims.get(crafter.getUUID());
        if (claim == null || !site.identity.equals(claim.site)) continue;
        int shortage = shortages.get(order.id);
        int quantity = Math.min(shortage, Math.max(0, claim.quantity - claim.produced));
        if (quantity == 0) continue;
        if (first == null) first = order;
        outputs.merge(order.output, quantity, Integer::sum);
        finished.merge(order.output, Math.max(0, order.quantity - initialShortages.get(order.id)), Integer::sum);
        shortages.put(order.id, shortage - quantity);
      }
      if (first == null) continue;
      var shared = chestStock.computeIfAbsent(site.identity, id -> CraftProduction.chestContents(crafter, site));
      var shopping = CraftProduction.purchases(level, network, site, crafter, shared, outputs, finished);
      shoppingByCrafter.put(crafter.getUUID(), shopping);
      for (var entry : shopping.needed().entrySet()) {
        var d = new LogisticsNetwork.Demand();
        d.worker = crafter.getUUID();
        d.totem = site.identity;
        d.item = entry.getKey();
        d.id = workshopInput(d.worker, d.item);
        d.kind = "craft_input";
        d.quantity = entry.getValue() + localStock(level, site.identity, d.item);
        d.priority = first.priority;
        d.born = first.born;
        workshopInputs.put(d.id, d);
      }
    }
  }

  private static boolean canProduce(Lumberton worker) {
    Station site = worker.station();
    return worker.authorized && !worker.packing && site != null && site.purpose == WorksitePurpose.CRAFT
        && !site.recalled && site.project() != null && site.project().ready && !site.project().paused;
  }

  ListTag ingredientRows(Lumberton crafter) {
    var plan = shoppingByCrafter.get(crafter.getUUID());
    if (plan == null) return crafter.crafting.ingredientRows();
    var items = new LinkedHashSet<>(plan.localUsed().keySet());
    items.addAll(plan.needed().keySet());
    var result = new ListTag();
    for (var item : items) {
      int have = plan.localUsed().getOrDefault(item, 0);
      int needed = plan.needed().getOrDefault(item, 0);
      int inTransit = network.shipments().stream()
          .filter(p -> !p.returning && p.request.equals(workshopInput(crafter.getUUID(), item)))
          .mapToInt(p -> p.outstanding()).sum();
      var row = new CompoundTag();
      row.put("Item", new ItemStack(item).save(new CompoundTag()));
      row.putInt("Left", have + needed);
      row.putInt("Total", have + needed);
      row.putInt("Have", have);
      row.putInt("Missing", Math.max(0, needed - inTransit));
      if (inTransit > 0) row.putString("Note", "In transit: " + inTransit);
      result.add(row);
    }
    return result;
  }

  int ingredientReserve(Lumberton crafter, Item item) {
    var plan = shoppingByCrafter.get(crafter.getUUID());
    return plan == null ? 0 : plan.localUsed().getOrDefault(item, 0);
  }

  public void publishInputs(ServerLevel level) {
    if (assignmentsChanged) planWorkshopInputs(level);
    reconcileBatches(level);
    network.demands.values().removeIf(d -> d.kind.equals("craft_input"));
    network.demands.putAll(workshopInputs);
    for (Order o : all.values())
      if (o.stockTarget && !o.dismissed) {
        var d = new LogisticsNetwork.Demand();
        d.id = o.key;
        d.kind = "stock";
        d.totem = o.site;
        d.item = o.output;
        d.quantity = o.quantity;
        d.priority = o.priority;
        d.born = o.born;
        network.demands.put(d.id, d);
      }
    for (Order o : all.values())
      if (!o.dismissed)
        for (Claim c : o.claims.values()) {
          if (!(level.getEntity(c.worker) instanceof Lumberton w)
              || !network.member(w)
              || w.station() == null
              || !w.station().identity.equals(c.site)) continue;
          for (var need : c.deliveries.entrySet()) {
            String grouped = workshopInput(c.worker, need.getKey());
            var d = new LogisticsNetwork.Demand();
            d.id =
                "input:"
                    + o.id
                    + ":"
                    + c.worker
                    + ":"
                    + BuiltInRegistries.ITEM.getKey(need.getKey());
            d.kind = "craft_input";
            if (workshopInputs.containsKey(grouped)) {
              for (var parcel : network.shipments())
                if (parcel.request.equals(d.id) && !parcel.returning) parcel.request = grouped;
              continue;
            }
            d.worker = c.worker;
            d.totem = c.site;
            d.item = need.getKey();
            d.quantity = need.getValue();
            d.priority = o.priority;
            d.born = o.born;
            network.demands.put(d.id, d);
          }
        }
  }

  public int inputNeed(ServerLevel level, LogisticsNetwork.Demand d) {
    if (d.id.startsWith("input:workshop:"))
      return Math.max(0, d.quantity - localStock(level, d.totem, d.item));
    for (Order o : all.values())
      if (!o.dismissed && d.id.startsWith("input:" + o.id + ":")) {
        Claim c = o.claims.get(d.worker);
        if (c == null) return 0;
        int local = 0;
        Set<BlockPos> seen = new HashSet<>();
        Station site = network.station(c.site);
        if (site == null) return 0;
        for (BlockPos pos : site.chests)
          if (seen.add(Storage.canonical(level, pos))) {
            var h = Storage.handler(level, pos, site);
            if (h != null)
              for (int i = 0; i < h.getSlots(); i++)
                if (h.getStackInSlot(i).is(d.item)) local += h.getStackInSlot(i).getCount();
          }
        local = Math.max(0, local - reserved(c.site, d.item, c.worker));
        return Math.max(0, c.deliveries.getOrDefault(d.item, 0) - local);
      }
    return 0;
  }

  private boolean deliveryFor(Order order, LogisticsNetwork.Parcel parcel) {
    if (parcel.request.equals(order.key) || parcel.request.startsWith("input:" + order.id + ":")) return true;
    var input = workshopInputs.get(parcel.request);
    return input != null && order.claims.containsKey(input.worker)
        && order.claims.get(input.worker).deliveries.containsKey(input.item);
  }

  public ListTag describe(ServerLevel level, UUID viewer) {
    ListTag rows = new ListTag();
    for (Order o :
        all.values().stream()
            .filter(o -> !o.dismissed && !o.key.startsWith("collect:"))
            .sorted(Comparator.comparing((Order o) -> viewer == null || !viewer.equals(o.recipient))
                .thenComparing(o -> !o.claims.containsKey(viewer))
                .thenComparingLong(o -> o.priority * 600L + o.born)
                .thenComparing(o -> o.id))
            .limit(128)
            .toList()) {
      var n = new CompoundTag();
      n.putUUID("Id", o.id);
      n.putBoolean("PersonalRequest", viewer != null && (viewer.equals(o.recipient) || o.claims.containsKey(viewer)));
      n.put("Item", new ItemStack(o.output).save(new CompoundTag()));
      n.putString(
          "Output",
          o.output == Items.AIR ? (o.kind.equals("site_flowers") || o.kind.equals("flowers") ? "Flowers" : o.kind) : new ItemStack(o.output).getHoverName().getString());
      String recipient = o.recipient != null ? workerName(level, o.recipient) : siteName(o.site);
      n.putString("Recipient", recipient);
      var demand = network.demands.get(o.key);
      n.putInt(
          "Remaining",
          demand != null && !o.key.startsWith("collect:")
              ? network.neededNow(level, demand)
              : o.quantity);
      n.putString(
          "Assigned",
          o.claims.isEmpty()
              ? "Unassigned"
              : String.join(
                  ", ", o.claims.values().stream().map(c -> workerName(level, c.worker)).toList()));
      var trips =
          network.shipments().stream()
              .filter(p -> deliveryFor(o, p))
              .toList();
      n.putString(
          "Next",
          o.claims.isEmpty() && !trips.isEmpty()
              ? trips.get(0).phase.name().toLowerCase(Locale.ROOT).replace('_', ' ')
              : o.status);
      if (o.claims.isEmpty() && !trips.isEmpty())
        n.putString(
            "Assigned",
            String.join(
                ", ", trips.stream().map(p -> workerName(level, p.runner)).distinct().toList()));
      n.putBoolean(
          "SelectedWorker",
          Objects.equals(o.recipient, viewer)
              || o.claims.containsKey(viewer)
              || network.shipments().stream()
                  .anyMatch(
                      p ->
                          p.runner.equals(viewer)
                              && deliveryFor(o, p)));
      ListTag detail = new ListTag();
      for (Claim c : o.claims.values()) {
        detail.add(
            StringTag.valueOf(
                workerName(level, c.worker)
                    + " at "
                    + siteName(c.site)
                    + ": "
                    + c.quantity
                    + " output"));
        detail.add(StringTag.valueOf(c.status));
        for (var input : c.deliveries.entrySet())
          detail.add(
              StringTag.valueOf(
                  "Warehouse → "
                      + siteName(c.site)
                      + ": "
                      + input.getValue()
                      + " "
                      + new ItemStack(input.getKey()).getHoverName().getString()));
      }
      for (var p : network.shipments())
        if (deliveryFor(o, p)) {
          detail.add(
              StringTag.valueOf(
                  workerName(level, p.runner)
                      + ": "
                      + p.outstanding()
                      + " carried / "
                      + p.quantity
                      + " reserved; "
                      + p.phase.name().toLowerCase(java.util.Locale.ROOT)));
          detail.add(
              StringTag.valueOf(
                  siteName(p.source.totem()) + " → " + siteName(p.destination.totem())));
        }
      for (Batch b : batches.values())
        if (b.order.equals(o.id)) {
          String progress = "unloaded";
          if (level.hasChunkAt(b.pos)
              && level.getBlockEntity(b.pos)
                  instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity f)
            progress =
                f.getItem(0).getCount() + " cooking, " + f.getItem(2).getCount() + " finished";
          detail.add(StringTag.valueOf("Furnace " + b.pos.toShortString() + ": " + progress));
        }
      n.put("Details", detail);
      rows.add(n);
    }
    return rows;
  }

  private String siteName(UUID id) {
    Station site = network.station(id);
    return site == null ? "Unavailable worksite" : site.buildingName();
  }

  private String workerName(ServerLevel level, UUID id) {
    var e = level.getEntity(id);
    if (e != null) return e.getDisplayName().getString();
    var n = Ledger.get(level.getServer()).workers.get(id);
    return n == null ? "Unavailable worker" : WorkerNames.recordName(n);
  }

  public boolean deleted(String request) {
    Order o = forDemand(request);
    return o != null && o.dismissed;
  }

  public boolean delete(ServerLevel level, UUID player, UUID id) {
    if (!Objects.equals(network.owner, player)) return false;
    Order o = all.get(id);
    if (o == null) return true;
    if (o.dismissed) return true;
    o.dismissed = true;
    o.claims.clear();
    o.status = "Deleted";
    Set<String> cancelled = new HashSet<>();
    cancelled.add(o.key);
    for (var d : network.demands.values())
      if (d.id.startsWith("input:" + id + ":")) cancelled.add(d.id);
    cancelled.forEach(network.demands::remove);
    network
        .parcels
        .values()
        .removeIf(
            p -> {
              if (!cancelled.contains(p.request) && !p.request.startsWith("input:" + id + ":"))
                return false;
              if (p.outstanding() > 0 || !p.freight.isEmpty()) {
                p.returning = true;
                return false;
              }
              return true;
            });
    if (o.stockTarget) {
      Station site = network.station(o.site);
      if (site != null) {
        site.craftOrders.remove(o.output);
        site.changed();
      }
    }
    planWorkshopInputs(level);
    publishInputs(level);
    for (var parcel : network.shipments())
      if (parcel.request.startsWith("input:workshop:") && !workshopInputs.containsKey(parcel.request))
        parcel.returning = true;
    network.changed(level);
    return true;
  }

  public List<Order> production(ServerLevel level) {
    return all.values().stream()
        .filter(
            o ->
                !o.dismissed
                    && o.output != Items.AIR
                    && o.quantity > 0
                    && !o.kind.startsWith("site_")
                    && !o.key.startsWith("collect:")
                    && o.output != Luminall.BOTTLE.get()
                    && o.output != Luminancy.INFUSED_LUMITE.get())
        .sorted(
            Comparator.comparingLong((Order o) -> o.priority * 600L + o.born)
                .thenComparing(o -> o.id))
        .toList();
  }

  public Claim claim(Lumberton w, Order o, int shortage) {
    if (o.dismissed || !network.member(w) || w.station() == null || shortage <= 0) return null;
    if (!recoverBatch(w, o, shortage)) return null;
    Claim old = o.claims.get(w.getUUID());
    if (old != null && old.produced < old.quantity) return old;
    if (old != null) {
      o.claims.remove(w.getUUID());
      old = null;
    }
    int assigned =
        o.claims.values().stream()
            .filter(c -> !c.worker.equals(w.getUUID()))
            .mapToInt(c -> Math.max(0, c.quantity - c.produced))
            .sum();
    int remaining = Math.max(0, shortage - assigned);
    if (remaining == 0) return null;
    if (old == null) {
      old = new Claim();
      old.worker = w.getUUID();
      old.site = w.station().identity;
      o.claims.put(old.worker, old);
    }
    long producers = network.crafters((ServerLevel) w.level()).stream()
        .filter(NetworkOrders::canProduce)
        .filter(other -> !o.claims.containsKey(other.getUUID()) || other == w)
        .filter(other -> !(o.stockTarget || o.kind.equals("display")) || other.station().identity.equals(o.site))
        .count();
    old.quantity = (int) ((remaining - 1L) / Math.max(1L, producers) + 1);
    assignmentsChanged = true;
    old.touched = w.level().getGameTime();
    return old;
  }

  /** Reserve actual delivered inputs for their producer before another worker ticks. */
  public void received(LogisticsNetwork.Parcel parcel, int amount) {
    for (Order order : all.values())
      if (!order.dismissed && parcel.request.startsWith("input:" + order.id + ":"))
        for (Claim claim : order.claims.values())
          if (parcel.request.startsWith("input:" + order.id + ":" + claim.worker + ":")) {
            claim.inputs.merge(parcel.item.getItem(), amount, Integer::sum);
            return;
          }
  }

  public void release(UUID worker) {
    for (var order : all.values())
      if (order.claims.remove(worker) != null) assignmentsChanged = true;
  }

  public int reserved(UUID site, Item item, UUID except) {
    return all.values().stream()
        .filter(o -> !o.dismissed)
        .flatMap(o -> o.claims.values().stream())
        .filter(c -> c.site.equals(site) && !c.worker.equals(except))
        .mapToInt(c -> c.inputs.getOrDefault(item, 0))
        .sum();
  }
}
