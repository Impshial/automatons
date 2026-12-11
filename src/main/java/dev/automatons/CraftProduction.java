package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraftforge.items.IItemHandler;

/** Physical workshop scheduler. The network owns claims; furnaces and inventories own items. */
final class CraftProduction {
  private record Store(BlockPos pos, IItemHandler items) {}

  private static List<Store> stores(Lumberton w, Station site) {
    var result = new ArrayList<Store>();
    Set<BlockPos> seen = new HashSet<>();
    ServerLevel level = (ServerLevel) w.level();
    for (BlockPos pos : site.chests)
      if (!ConstructionSupply.reserved(level, pos) && seen.add(Storage.canonical(level, pos))) {
        var h = Storage.handler(level, pos, site);
        if (h != null) result.add(new Store(pos, h));
      }
    return result;
  }

  private static List<ItemStack> inventory(Lumberton w, List<Store> stores, NetworkOrders orders) {
    List<ItemStack> items = new ArrayList<>(CraftingPlan.contents(w.cargo));
    Map<Item, Integer> reserved = new HashMap<>();
    for (Store store : stores)
      for (ItemStack item : CraftingPlan.contents(store.items)) {
        int keep =
            reserved.computeIfAbsent(
                item.getItem(), i -> orders.reserved(w.station().identity, i, w.getUUID()));
        int subtract = Math.min(keep, item.getCount());
        reserved.put(item.getItem(), keep - subtract);
        if (item.getCount() > subtract) items.add(item.copyWithCount(item.getCount() - subtract));
      }
    return items;
  }

  private static List<AbstractFurnaceBlockEntity> furnaces(Lumberton w, Station site) {
    List<AbstractFurnaceBlockEntity> result = new ArrayList<>();
    ServerLevel level = (ServerLevel) w.level();
    if (site.project() != null)
      for (var cell : site.project().template(level).cells) {
        if (!(cell.state().getBlock() instanceof AbstractFurnaceBlock)) continue;
        BlockPos pos =
            site.project()
                .template(level)
                .world(site.project().anchor, site.project().front, cell.local());
        if (level.hasChunkAt(pos)
            && level.getBlockEntity(pos) instanceof AbstractFurnaceBlockEntity f) result.add(f);
      }
    return result;
  }

  private static RecipeType<?> type(AbstractFurnaceBlockEntity f) {
    return f instanceof BlastFurnaceBlockEntity
        ? RecipeType.BLASTING
        : f instanceof SmokerBlockEntity ? RecipeType.SMOKING : RecipeType.SMELTING;
  }

  private static int count(List<ItemStack> items, Item item) {
    return items.stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
  }

  private static boolean fuel(ItemStack item) {
    return CraftingPlan.ordinary(item)
        && !item.isDamageableItem()
        && AbstractFurnaceBlockEntity.isFuel(item);
  }

  private static ItemStack spareFuel(Lumberton w, List<Store> stores, NetworkOrders orders,
      boolean carriedOnly) {
    var available = inventory(w, stores, orders);
    return (carriedOnly ? CraftingPlan.contents(w.cargo) : available).stream()
        .filter(CraftProduction::fuel)
        .filter(s -> count(available, s.getItem()) > orders.ingredientReserve(w, s.getItem()))
        .min(Comparator.comparingInt(s -> s.is(Items.COAL) ? 0 : s.is(Items.CHARCOAL) ? 1 : 2))
        .orElse(ItemStack.EMPTY);
  }

  private static String label(Item item) {
    return new ItemStack(item).getHoverName().getString();
  }

  private static void state(
      Lumberton w, NetworkOrders.Order order, NetworkOrders.Claim claim, String text) {
    order.status = text;
    claim.status = text;
    w.state(text);
  }

  private static boolean fetch(
      Lumberton w, List<Store> stores, Item item, int target, NetworkOrders orders) {
    int needed = target - w.mining.carried(item);
    if (needed <= 0) return false;
    int available = count(inventory(w, stores, orders), item) - w.mining.carried(item);
    if (available <= 0) return false;
    for (Store store : stores)
      for (int slot = 0; slot < store.items.getSlots(); slot++)
        if (store.items.getStackInSlot(slot).is(item)
            && Storage.accepts(w.cargo, store.items.getStackInSlot(slot))
            && w.canReach(store.pos)) {
          if (w.travelTo(store.pos, "Collecting workshop supplies", "Collecting workshop supplies"))
            BuildingProject.move(store.items, slot, w.cargo, Math.min(needed, available));
          return true;
        }
    return false;
  }

  private static List<ItemStack> warehouse(Lumberton w, LogisticsNetwork network) {
    List<ItemStack> result = new ArrayList<>();
    ServerLevel level = (ServerLevel) w.level();
    for (var r : network.reports.values())
      if (r.loaded && r.warehouse) {
        var h = network.handler(level, r.endpoint, ItemStack.EMPTY);
        if (h == null) continue;
        Set<Item> seen = new HashSet<>();
        for (ItemStack item : CraftingPlan.contents(h))
          if (seen.add(item.getItem())) {
            int available = network.availableForCrafting(level, r, item);
            if (available > 0) result.add(item.copyWithCount(available));
          }
      }
    return result;
  }

  static List<ItemStack> chestContents(Lumberton crafter, Station site) {
    List<ItemStack> stock = new ArrayList<>();
    for (Store store : stores(crafter, site)) stock.addAll(CraftingPlan.contents(store.items));
    return stock;
  }

  static RecipeQuantities.Purchases purchases(ServerLevel level, LogisticsNetwork network, Station site,
      Lumberton crafter, List<ItemStack> shared, Map<Item, Integer> outputs, Map<Item, Integer> finishedStock) {
    var local = new ArrayList<>(CraftingPlan.contents(crafter.cargo));
    var cooking = new HashSet<RecipeType<?>>();
    for (var furnace : furnaces(crafter, site)) cooking.add(type(furnace));
    for (var batch : network.orders.batches.values())
      if (crafter.getUUID().equals(batch.worker) && batch.pending > 0) local.add(batch.output.copyWithCount(batch.pending));
    local.addAll(shared);
    List<ItemStack> external = warehouse(crafter, network);
    for (var parcel : network.shipments())
      if (!parcel.returning && site.identity.equals(parcel.destination.totem())
          && parcel.request.startsWith("input:") && parcel.request.contains(":" + crafter.getUUID() + ":"))
        external.add(0, parcel.item.copyWithCount(Math.max(0, parcel.quantity - parcel.delivered)));
    return new RecipeQuantities(level, cooking).purchases(outputs, local, external, finishedStock);
  }

  private static boolean fetchInput(
      Lumberton w, List<Store> stores, ItemStack input, int target, NetworkOrders orders) {
    int carried = CraftingPlan.contents(w.cargo).stream()
        .filter(s -> ItemStack.isSameItemSameTags(s, input)).mapToInt(ItemStack::getCount).sum();
    int needed = target - carried;
    if (needed <= 0) return false;
    int available = inventory(w, stores, orders).stream()
        .filter(s -> ItemStack.isSameItemSameTags(s, input)).mapToInt(ItemStack::getCount).sum() - carried;
    if (available <= 0) return false;
    for (Store store : stores)
      for (int slot = 0; slot < store.items.getSlots(); slot++)
        if (ItemStack.isSameItemSameTags(store.items.getStackInSlot(slot), input)
            && Storage.accepts(w.cargo, input) && w.canReach(store.pos)) {
          if (w.travelTo(store.pos, "Collecting workshop supplies", "Collecting workshop supplies"))
            BuildingProject.move(store.items, slot, w.cargo, Math.min(needed, available));
          return true;
        }
    return false;
  }

  static void tick(Lumberton w, Station site) {
    ServerLevel level = (ServerLevel) w.level();
    LogisticsNetwork network = LogisticsNetwork.get(w);
    network.refresh(level);
    var orders = network.orders;
    if (!network.member(w)
        || site.purpose != WorksitePurpose.CRAFT
        || site.project() == null
        || !site.project().ready
        || site.project().paused
        || site.recalled) {
      w.state("Workshop unavailable");
      return;
    }
    if (!WorkSupplies.tool(w, site)) {
      w.state("Needs a Wrench");
      return;
    }
    w.selectTool();
    if (!Inventories.tool(WorkerJob.CRAFTERTON, w.activeTool())) return;
    List<Store> stores = stores(w, site);
    List<AbstractFurnaceBlockEntity> furnaces = furnaces(w, site);
    orders.reconcileBatches(level);
    // A claimed furnace is collected by its producer. Cancelled/abandoned work becomes shared
    // stock.
    for (var f : furnaces) {
      var b = orders.batches.get(f.getBlockPos().asLong());
      var parent = b == null ? null : orders.all.get(b.order);
      if (b != null
          && parent != null
          && !parent.dismissed
          && !parent.claims.containsKey(b.worker)) {
        if (orders.claim(w, parent, Math.max(1, orders.productionNeed(level, parent))) == null)
          continue;
      }
      if (b != null
          && !b.worker.equals(w.getUUID())
          && parent != null
          && !parent.dismissed
          && parent.claims.containsKey(b.worker)) continue;
      if (!f.getItem(0).isEmpty()
          && !f.getBlockState().getValue(AbstractFurnaceBlock.LIT)
          && !fuel(f.getItem(1))) {
        if (!f.getItem(1).isEmpty()) {
          if (Inventories.fits(w.cargo, List.of(f.getItem(1)))
              && w.travelTo(
                  f.getBlockPos(), "Collecting fuel container", "Collecting fuel container")) {
            Inventories.insert(w.cargo, f.removeItem(1, f.getItem(1).getCount()), false);
            f.setChanged();
          }
          return;
        }
        ItemStack burn = spareFuel(w, stores, orders, true);
        if (burn.isEmpty()) {
          ItemStack local = spareFuel(w, stores, orders, false);
          if (!local.isEmpty() && fetch(w, stores, local.getItem(), 1, orders)) return;
          if (parent != null && !parent.dismissed && parent.claims.containsKey(w.getUUID())) {
            parent.claims.get(w.getUUID()).deliveries.put(Items.COAL, 1);
            orders.publishInputs(level);
          }
        } else if (w.travelTo(f.getBlockPos(), "Fueling furnace", "Fueling furnace")) {
          for (int slot = 0; slot < w.cargo.getSlots(); slot++)
            if (ItemStack.isSameItemSameTags(w.cargo.getStackInSlot(slot), burn)) {
              f.setItem(1, w.cargo.extractItem(slot, 1, false));
              f.setChanged();
              break;
            }
          return;
        } else return;
      }
      if (!f.getItem(2).isEmpty() && Inventories.fits(w.cargo, List.of(f.getItem(2)))) {
        if (w.travelTo(f.getBlockPos(), "Collecting furnace output", "Collecting furnace output")) {
          int made = f.getItem(2).getCount();
          Item produced = f.getItem(2).getItem();
          ItemStack result = f.getItem(2).copy();
          int[] before = w.crafting.output.beforeInsert(w.cargo, result);
          Inventories.insert(w.cargo, f.removeItem(2, made), false);
          w.crafting.output.inserted(w.cargo, result, made, before);
          if (parent != null && parent.output == produced && parent.claims.containsKey(w.getUUID()))
            parent.claims.get(w.getUUID()).produced += made;
          f.setChanged();
          orders.reconcileBatches(level);
          network.changed(level);
        }
        return;
      }
    }
    Set<RecipeType<?>> cooking = new HashSet<>();
    furnaces.forEach(f -> cooking.add(type(f)));
    w.crafting.requested.clear();
    w.crafting.held.clear();
    String waiting = null;
    List<ItemStack> warehouse = warehouse(w, network);
    for (var order : orders.production(level)) {
      if ((order.stockTarget || order.kind.equals("display")) && !site.identity.equals(order.site))
        continue;
      if (order.kind.equals("display")) {
        var stand = NetworkOrders.display(level, site);
        var slot = net.minecraft.world.entity.EquipmentSlot.byName(order.displaySlot);
        if (stand == null || !stand.getItemBySlot(slot).isEmpty()) continue;
        if (w.mining.carried(order.output) > 0) {
          w.crafting.held.put(order.output, 1);
          if (w.travelTo(
              stand.blockPosition(), "Restocking iron display", "Restocking iron display"))
            for (int i = 0; i < w.cargo.getSlots(); i++)
              if (w.cargo.getStackInSlot(i).is(order.output)) {
                stand.setItemSlot(slot, w.cargo.extractItem(i, 1, false));
                network.changed(level);
                break;
              }
          return;
        }
        if (fetch(w, stores, order.output, 1, orders)) {
          w.crafting.held.put(order.output, 1);
          return;
        }
      }
      int need = orders.productionNeed(level, order);
      if (need <= 0) {
        order.status = "Waiting for delivery";
        order.claims.remove(w.getUUID());
        continue;
      }
      if (!order.claims.containsKey(w.getUUID()) && orders.assigned(w.getUUID()) != null) {
        var possible =
            CraftingPlan.next(
                level, order.output, 1, inventory(w, stores, orders), List.of(), cooking);
        if (possible.step() == null) continue;
      }
      var claim = orders.claim(w, order, need);
      if (claim == null) continue;
      claim.touched = level.getGameTime();
      List<ItemStack> available = inventory(w, stores, orders);
      available.removeIf(s -> s.is(order.output));
      List<ItemStack> committed = orders.committed(level, order.id, w.getUUID());
      List<ItemStack> incoming = new ArrayList<>();
      for (var parcel : network.shipments())
        if (!parcel.returning
            && (parcel.request.startsWith("input:" + order.id + ":" + w.getUUID() + ":")
                || parcel.request.equals(NetworkOrders.workshopInput(w.getUUID(), parcel.item.getItem())))) {
          int left = Math.max(0, parcel.quantity - parcel.delivered);
          if (left > 0) incoming.add(parcel.item.copyWithCount(left));
        }
      var promised = new ArrayList<>(committed);
      promised.addAll(incoming);
      var plan =
          CraftingPlan.next(
              level,
              order.output,
              Math.max(1, claim.quantity - claim.produced),
              available,
              promised,
              cooking);
      var expanded = new ArrayList<>(available);
      expanded.addAll(warehouse);
      expanded.addAll(incoming);
      var sourcePlan =
          plan.step() == null
              ? CraftingPlan.next(
                  level,
                  order.output,
                  Math.max(1, claim.quantity - claim.produced),
                  expanded,
                  committed,
                  cooking)
              : plan;
      Map<Item, Integer> goals = new LinkedHashMap<>(plan.held());
      sourcePlan.held().forEach((i, n) -> goals.merge(i, n, Math::max));
      claim.inputs.clear();
      goals.forEach(
          (i, n) ->
              claim.inputs.put(
                  i,
                  Math.min(
                      Math.max(0, count(available, i) - w.mining.carried(i)),
                      Math.max(0, n - w.mining.carried(i) - count(committed, i)))));
      claim.deliveries.clear();
      Map<Item, Integer> supplies =
          sourcePlan.step() != null ? sourcePlan.step().ingredients() : sourcePlan.missing();
      supplies.forEach(
          (i, n) -> {
            if (n > count(available, i))
              claim.deliveries.put(i, Math.max(0, n - w.mining.carried(i)));
          });
      if (sourcePlan.step() != null && sourcePlan.step().cooking()) {
        ItemStack chosen =
            expanded.stream()
                .filter(CraftProduction::fuel)
                .filter(s -> count(expanded, s.getItem()) > goals.getOrDefault(s.getItem(), 0))
                .sorted(
                    Comparator.comparingInt(
                        s -> s.is(Items.COAL) ? 0 : s.is(Items.CHARCOAL) ? 1 : 2))
                .findFirst()
                .orElse(ItemStack.EMPTY);
        boolean canBurn =
            furnaces.stream()
                .anyMatch(
                    f ->
                        type(f) == sourcePlan.step().recipe().getType()
                            && (f.getBlockState().getValue(AbstractFurnaceBlock.LIT)
                                || fuel(f.getItem(1))));
        if (!canBurn) {
          Item wanted = chosen.isEmpty() ? Items.COAL : chosen.getItem();
          goals.merge(wanted, 1, Integer::sum);
          claim.inputs.merge(
              wanted,
              Math.min(
                  Math.max(0, count(available, wanted) - w.mining.carried(wanted)),
                  Math.max(0, 1 - w.mining.carried(wanted))),
              Math::max);
          if (count(available, wanted) == 0) claim.deliveries.put(wanted, 1);
        }
      }
      goals.forEach((i, n) -> w.crafting.held.merge(i, n, Math::max));
      claim.deliveries.forEach((i, n) -> w.crafting.requested.merge(i, n, Math::max));
      orders.publishInputs(level);
      if (plan.step() == null) {
        String message;
        if (!claim.deliveries.isEmpty()) {
          var first = claim.deliveries.entrySet().iterator().next();
          message = "Waiting for " + label(first.getKey());
        } else message = plan.reason();
        order.status = claim.status = message;
        if (waiting == null) {
          waiting = message;
          w.crafting.goal(order.output);
        }
        continue;
      }
      var step = plan.step();
      w.crafting.goal(order.output);
      w.crafting.requested.putAll(step.ingredients());
      for (var input : step.inputs())
        if (!input.isEmpty() && fetchInput(w, stores, input,
            step.inputs().stream().filter(s -> ItemStack.isSameItemSameTags(s, input))
                .mapToInt(ItemStack::getCount).sum() * step.batches(), orders)) {
          order.status = claim.status = "Collecting " + label(input.getItem());
          network.changed(level);
          return;
        }
      if (step.cooking()) {
        if (cook(w, site, stores, network, order, claim, furnaces, step)) return;
        if (waiting == null) waiting = claim.status;
        continue;
      }
      BlockPos table = new SiteLayout(site.project(), level).feature("crafting_table");
      if (!level.getBlockState(table).is(Blocks.CRAFTING_TABLE)) {
        state(w, order, claim, "Crafting table missing");
        if (waiting == null) waiting = claim.status;
        continue;
      }
      if (w.travelTo(
          table, "Working at crafting table", "Crafting " + label(step.output().getItem()))) {
        if (w.crafting.craft(level, step)) {
          if (step.output().is(order.output)) claim.produced += step.output().getCount();
          TownAdvancements.award(w, "crafter");
          w.wear(1);
          w.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
          network.changed(level);
          claim.status = order.status = "Crafted " + label(step.output().getItem());
        } else state(w, order, claim, "Crafting inputs changed or cargo full");
      }
      return;
    }
    // Finished and cancelled goods remain real cargo until a local storage transfer succeeds.
    if (WorkSupplies.deposit(w, site, w.crafting.keep())) {
      network.changed(level);
      return;
    }
    if (waiting == null && w.patientBed.idle()) return;
    w.running.idle(waiting == null ? "Waiting for network requests" : waiting);
  }

  private static boolean cook(
      Lumberton w,
      Station site,
      List<Store> stores,
      LogisticsNetwork network,
      NetworkOrders.Order order,
      NetworkOrders.Claim claim,
      List<AbstractFurnaceBlockEntity> furnaces,
      CraftingPlan.Step step) {
    ServerLevel level = (ServerLevel) w.level();
    ItemStack input = step.inputs().get(0);
    List<AbstractFurnaceBlockEntity> compatible =
        furnaces.stream().filter(f -> type(f) == step.recipe().getType()).toList();
    // Idle ovens first: a busy oven never blocks a second independent batch.
    for (var f :
        compatible.stream()
            .sorted(Comparator.comparingInt(f -> f.getItem(0).isEmpty() ? 0 : 1))
            .toList()) {
      var b = network.orders.batches.get(f.getBlockPos().asLong());
      if (b != null && (!b.worker.equals(w.getUUID()) || !b.order.equals(order.id))) continue;
      if (!f.getItem(0).isEmpty()) continue;
      if (!f.getItem(2).isEmpty()) continue;
      if (!f.getItem(1).isEmpty() && !fuel(f.getItem(1))) {
        if (!Inventories.fits(w.cargo, List.of(f.getItem(1)))) continue;
        if (w.travelTo(f.getBlockPos(), "Collecting fuel container", "Collecting fuel container")) {
          Inventories.insert(w.cargo, f.removeItem(1, f.getItem(1).getCount()), false);
          f.setChanged();
        }
        return true;
      }
      if (!f.getBlockState().getValue(AbstractFurnaceBlock.LIT) && !fuel(f.getItem(1))) {
        ItemStack burn = spareFuel(w, stores, network.orders, true);
        if (burn.isEmpty()) {
          ItemStack local = spareFuel(w, stores, network.orders, false);
          if (!local.isEmpty() && fetch(w, stores, local.getItem(), 1, network.orders)) return true;
          claim.deliveries.put(Items.COAL, 1);
          w.crafting.held.put(Items.COAL, 1);
          network.orders.publishInputs(level);
          state(w, order, claim, "Waiting for " + label(Items.COAL));
          return false;
        }
        if (!w.travelTo(f.getBlockPos(), "Fueling furnace", "Fueling furnace")) return true;
        for (int slot = 0; slot < w.cargo.getSlots(); slot++)
          if (ItemStack.isSameItemSameTags(w.cargo.getStackInSlot(slot), burn)) {
            f.setItem(1, w.cargo.extractItem(slot, 1, false));
            f.setChanged();
            break;
          }
      }
      if (!w.travelTo(f.getBlockPos(), "Loading furnace", "Loading furnace")) return true;
      int idle =
          (int)
              compatible.stream()
                  .filter(
                      o ->
                          o.getItem(0).isEmpty()
                              && o.getItem(2).isEmpty()
                              && !network.orders.batches.containsKey(o.getBlockPos().asLong()))
                  .count();
      int amount = Math.max(1, (step.batches() + Math.max(1, idle) - 1) / Math.max(1, idle));
      for (int slot = 0; slot < w.cargo.getSlots(); slot++)
        if (ItemStack.isSameItemSameTags(w.cargo.getStackInSlot(slot), input)) {
          ItemStack load = w.cargo.extractItem(slot, amount, false);
          if (load.isEmpty()) continue;
          f.setItem(0, load);
          f.setChanged();
          network.orders.loaded(w, order, f.getBlockPos(), input, step.output());
          state(w, order, claim, "Cooking " + label(step.output().getItem()));
          return true;
        }
    }
    state(
        w,
        order,
        claim,
        compatible.isEmpty() ? "No compatible furnace" : "Waiting for furnace processing");
    return false;
  }
}
