package dev.automatons;

import dev.luminancy.Luminall;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_network_orders")
@PrefixGameTestTemplate(false)
public final class NetworkOrderGameTests {
  @GameTest(template = "empty", timeoutTicks = 40)
  public static void pickaxe_chain_cooks_exact_shortage_and_counts_committed_outputs(
      GameTestHelper h) {
    for (int ingots : new int[] {0, 1, 3}) {
      List<ItemStack> stock =
          new ArrayList<>(
              List.of(
                  new ItemStack(Items.STICK, 2),
                  new ItemStack(Items.RAW_IRON, 3),
                  new ItemStack(Items.COAL, 2)));
      if (ingots > 0) stock.add(new ItemStack(Items.IRON_INGOT, ingots));
      var plan =
          CraftingPlan.next(
              h.getLevel(), Items.IRON_PICKAXE, 1, stock, List.of(), Set.of(RecipeType.SMELTING));
      h.assertTrue(plan.step() != null, "Missing plan: " + plan.reason() + " " + plan.missing());
      if (ingots < 3) {
        h.assertTrue(
            plan.step().cooking() && plan.step().batches() == 3 - ingots,
            "Wrong iron batch: " + plan.step());
        h.assertTrue(
            plan.step().ingredients().equals(Map.of(Items.RAW_IRON, 3 - ingots)),
            "Raw iron count wrong");
      } else
        h.assertTrue(
            !plan.step().cooking() && plan.step().output().is(Items.IRON_PICKAXE),
            "Existing ingots were smelted again");
    }
    var plan =
        CraftingPlan.next(
            h.getLevel(),
            Items.IRON_PICKAXE,
            1,
            List.of(
                new ItemStack(Items.STICK, 2),
                new ItemStack(Items.IRON_INGOT),
                new ItemStack(Items.RAW_IRON, 12)),
            List.of(new ItemStack(Items.IRON_INGOT, 2)),
            Set.of(RecipeType.SMELTING));
    h.assertTrue(
        plan.step() == null && plan.missing().isEmpty(),
        "Committed ingots double-counted: " + plan);
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void multi_output_and_non_ore_cooking_quantities(GameTestHelper h) {
    var sticks =
        CraftingPlan.next(
            h.getLevel(),
            Items.STICK,
            6,
            List.of(new ItemStack(Items.OAK_PLANKS, 4)),
            List.of(),
            Set.of());
    h.assertTrue(
        sticks.step() != null
            && sticks.step().batches() == 2
            && sticks.step().output().getCount() == 4,
        "Crafting output multiplicity ignored");
    var food =
        CraftingPlan.next(
            h.getLevel(),
            Items.COOKED_BEEF,
            6,
            List.of(new ItemStack(Items.BEEF, 6)),
            List.of(),
            Set.of(RecipeType.SMOKING));
    h.assertTrue(
        food.step() != null
            && food.step().batches() == 6
            && food.step().recipe().getType() == RecipeType.SMOKING,
        "Non-ore cooking/compatibility failed");
    h.succeed();
  }

  private record Rig(
      Station home,
      Station shop,
      Station warehouse,
      Station destination,
      Lumberton crafter,
      Lumberton runner,
      Lumberton recipient) {}

  private static Station site(GameTestHelper h, Station home, int x, WorksitePurpose purpose) {
    var l = h.getLevel();
    var at = h.absolutePos(new net.minecraft.core.BlockPos(x, 1, 16));
    l.setBlock(at, Automatons.TOTEM.get().defaultBlockState(), 3);
    var s = (Station) l.getBlockEntity(at);
    s.owner = home.owner;
    s.logisticsHome = home.identity;
    WorksiteGameTests.readyFixture(s, purpose);
    var t = s.project().template(l);
    for (var cell : t.cells)
      if (cell.state().is(net.minecraft.world.level.block.Blocks.CHEST)
          || cell.state().getBlock() instanceof net.minecraft.world.level.block.AbstractFurnaceBlock
          || cell.state().is(net.minecraft.world.level.block.Blocks.CRAFTING_TABLE)) {
        var pos = t.world(at, s.project().front, cell.local());
        var state = cell.state().rotate(t.rotationFor(s.project().front));
        if (state.getBlock() instanceof net.minecraft.world.level.block.AbstractFurnaceBlock)
          state = net.minecraft.world.level.block.Blocks.FURNACE.defaultBlockState();
        l.setBlock(pos, state, 2);
        s.project().completed.add(pos.asLong());
      }
    s.chests.addAll(s.project().chests(l));
    s.storageComplete = true;
    return s;
  }

  private static Lumberton worker(GameTestHelper h, Station home, Station site) {
    var w = Automatons.LUMBERTON.get().create(h.getLevel());
    w.owner = home.owner;
    w.homeId = home.identity;
    w.home = home.getBlockPos();
    w.homeDimension = h.getLevel().dimension().location().toString();
    w.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(site.getBlockPos().south(2)));
    h.getLevel().addFreshEntity(w);
    w.assign(site);
    w.authorized = true;
    w.cargo.setStackInSlot(0, new ItemStack(Luminall.BOTTLE.get()));
    WorkerIdentity.update(w, "Deployed");
    return w;
  }

  private static Rig rig(GameTestHelper h, int ingots) {
    var l = h.getLevel();
    // Vanilla GameTest only ticks four chunks from its origin; this delivery fixture is wider.
    var origin =
        new net.minecraft.world.level.ChunkPos(h.absolutePos(net.minecraft.core.BlockPos.ZERO));
    for (int cx = origin.x; cx <= origin.x + 6; cx++)
      for (int cz = origin.z; cz <= origin.z + 2; cz++) l.setChunkForced(cx, cz, true);
    for (int x = 0; x < 90; x++)
      for (int z = 0; z < 32; z++)
        h.setBlock(
            new net.minecraft.core.BlockPos(x, 0, z), net.minecraft.world.level.block.Blocks.STONE);
    h.setBlock(new net.minecraft.core.BlockPos(4, 1, 4), Automatons.PEDESTAL.get());
    var home = (Station) l.getBlockEntity(h.absolutePos(new net.minecraft.core.BlockPos(4, 1, 4)));
    home.owner = UUID.randomUUID();
    home.registerHome();
    var shop = site(h, home, 20, WorksitePurpose.CRAFT);
    var warehouse = site(h, home, 42, WorksitePurpose.WAREHOUSE);
    var dest = site(h, home, 65, WorksitePurpose.MINE);
    var crafter = worker(h, home, shop);
    crafter.tools.setStackInSlot(0, new ItemStack(Automatons.WRENCH.get()));
    var runner = worker(h, home, warehouse);
    var recipient = worker(h, home, dest);
    recipient.setNoAi(true);
    var stock = Storage.handler(l, warehouse.chests.get(0), warehouse);
    net.minecraftforge.items.ItemHandlerHelper.insertItem(
        stock, new ItemStack(Items.STICK, 2), false);
    if (ingots < 3)
      net.minecraftforge.items.ItemHandlerHelper.insertItem(
          stock, new ItemStack(Items.RAW_IRON, 3 - ingots), false);
    if (ingots > 0)
      net.minecraftforge.items.ItemHandlerHelper.insertItem(
          stock, new ItemStack(Items.IRON_INGOT, ingots), false);
    net.minecraftforge.items.ItemHandlerHelper.insertItem(
        stock, new ItemStack(Items.COAL, 2), false);
    var n = LogisticsNetwork.get(crafter);
    for (int j = 0; j < 8; j++) {
      n.changed(l);
      n.refresh(l);
    }
    return new Rig(home, shop, warehouse, dest, crafter, runner, recipient);
  }

  @GameTest(template = "empty", timeoutTicks = 2200)
  public static void warehouse_to_two_furnaces_to_pickaxe_to_recipient(GameTestHelper h) {
    cycle(h, 0, false);
  }

  @GameTest(template = "empty", timeoutTicks = 2200)
  public static void pickaxe_chain_with_one_existing_ingot(GameTestHelper h) {
    cycle(h, 1, false);
  }

  @GameTest(template = "empty", timeoutTicks = 1800)
  public static void pickaxe_chain_with_three_existing_ingots(GameTestHelper h) {
    cycle(h, 3, false);
  }

  @GameTest(template = "empty", timeoutTicks = 2400)
  public static void active_furnaces_and_workers_resume_after_network_reload(GameTestHelper h) {
    cycle(h, 0, true);
  }

  @GameTest(template="empty", batch="crafterWait", timeoutTicks=1200)
  public static void crafter_returns_to_workshop_while_waiting_for_raw_iron(GameTestHelper h) {
    var r = rig(h, 3);
    var level = h.getLevel();
    var stock = Storage.handler(level, r.warehouse.chests.get(0), r.warehouse);
    for (int i = 0; i < stock.getSlots(); i++) stock.extractItem(i, 64, false);
    r.shop.craftOrders.put(Items.IRON_INGOT, 4);
    r.runner.setNoAi(true);
    r.crafter.moveTo(r.warehouse.getBlockPos().south(2).getCenter());
    var network = LogisticsNetwork.get(r.crafter);
    network.changed(level);
    h.onEachTick(() -> {
      if (r.crafter.status().equals("Waiting for Raw Iron")
          && r.crafter.getBoundingBox().intersects(r.shop.project().bounds(level).deflate(1,0,1))) {
        r.crafter.discard(); r.runner.discard(); h.succeed();
      } else if (h.getTick() == 1100) h.fail(r.crafter.status() + " at " + r.crafter.position());
    });
  }

  private static void cycle(GameTestHelper h, int ingots, boolean reload) {
    Rig r = rig(h, ingots);
    var l = h.getLevel();
    boolean[] simultaneous = {false}, restored = {false}, transitRestored = {false};
    int[] ticks = {0};
    h.onEachTick(
        () -> {
          if (reload && !transitRestored[0]) {
            var network = LogisticsNetwork.get(r.crafter);
            if (network.parcels.values().stream()
                .anyMatch(p -> p.outstanding() > 0 && p.request.startsWith("input:"))) {
              var saved = network.save();
              r.runner.load(r.runner.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
              WorldData.get(l).logistics.put(r.home.identity, LogisticsNetwork.load(saved));
              transitRestored[0] = true;
            }
          }
          if (++ticks[0] % 10 == 0) {
            int busy = 0;
            for (var c : r.shop.project().template(l).cells)
              if (c.state().getBlock()
                  instanceof net.minecraft.world.level.block.AbstractFurnaceBlock) {
                var at =
                    r.shop
                        .project()
                        .template(l)
                        .world(r.shop.getBlockPos(), r.shop.project().front, c.local());
                if (l.getBlockEntity(at)
                        instanceof
                        net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity
                        f
                    && !f.getItem(0).isEmpty()
                    && f.getBlockState()
                        .getValue(net.minecraft.world.level.block.AbstractFurnaceBlock.LIT)) busy++;
              }
            simultaneous[0] |= busy >= 2;
            if (reload && busy >= 2 && !restored[0]) {
              var n = LogisticsNetwork.get(r.crafter);
              var saved = n.save();
              var cargo = r.crafter.cargo.serializeNBT();
              var runnerCargo = r.runner.cargo.serializeNBT();
              r.crafter.load(r.crafter.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
              r.runner.load(r.runner.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
              WorldData.get(l).logistics.put(r.home.identity, LogisticsNetwork.load(saved));
              h.assertTrue(
                  cargo.equals(r.crafter.cargo.serializeNBT())
                      && runnerCargo.equals(r.runner.cargo.serializeNBT()),
                  "Reload changed real cargo");
              restored[0] = true;
            }
          }
          if (!WorkerStock.needsTool(r.recipient)) {
            h.assertTrue(
                !reload || restored[0] && transitRestored[0], "No active batch reload performed");
            h.assertTrue(
                ingots == 3 || simultaneous[0],
                "One crafter never operated two furnaces concurrently");
            h.assertTrue(ingots != 3 || !simultaneous[0], "Unnecessary furnace processing");
            h.assertTrue(
                r.recipient.tools.getStackInSlot(0).is(Items.IRON_PICKAXE), "Wrong recipient tool");
            int iron = 0, extraTools = 0;
            for (Station site : List.of(r.shop, r.warehouse))
              for (var pos : site.project().chests(l))
                if (Storage.canonical(l, pos).equals(pos)) {
                  var stock = Storage.handler(l, pos, site);
                  if (stock != null)
                    for (ItemStack item : CraftingPlan.contents(stock)) {
                      if (item.is(Items.RAW_IRON) || item.is(Items.IRON_INGOT))
                        iron += item.getCount();
                      if (item.is(Items.IRON_PICKAXE)) extraTools += item.getCount();
                    }
                }
            for (var worker : List.of(r.crafter, r.runner)) {
              iron +=
                  worker.mining.carried(Items.RAW_IRON) + worker.mining.carried(Items.IRON_INGOT);
              extraTools += worker.mining.carried(Items.IRON_PICKAXE);
            }
            h.assertTrue(
                iron == 0 && extraTools == 0,
                "Ingredient/output count mismatch: iron=" + iron + " extra tools=" + extraTools);
            r.crafter.discard();
            r.runner.discard();
            r.recipient.discard();
            h.succeed();
          }
        });
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void shared_queue_distinct_workers_quantity_claims_and_dismissal_reload(
      GameTestHelper h) {
    Rig r = rig(h, 3);
    r.crafter.setNoAi(true);
    r.runner.setNoAi(true);
    var n = LogisticsNetwork.get(r.crafter);
    var l = h.getLevel();
    var peer = worker(h, r.home, r.shop);
    peer.setNoAi(true);
    peer.tools.setStackInSlot(0, new ItemStack(Automatons.WRENCH.get()));
    var recipient2 = worker(h, r.home, r.destination);
    recipient2.setNoAi(true);
    for (int j = 0; j < 6; j++) {
      n.changed(l);
      n.refresh(l);
    }
    var a =
        n.orders.all.values().stream()
            .filter(o -> o.kind.equals("tool") && r.recipient.getUUID().equals(o.recipient))
            .findFirst()
            .orElseThrow(
                () ->
                    new AssertionError(
                        "Missing fixture or request at test line: "
                            + Thread.currentThread().getStackTrace()[1]));
    var b =
        n.orders.all.values().stream()
            .filter(o -> o.kind.equals("tool") && recipient2.getUUID().equals(o.recipient))
            .findFirst()
            .orElseThrow(
                () ->
                    new AssertionError(
                        "Missing fixture or request at test line: "
                            + Thread.currentThread().getStackTrace()[1]));
    h.assertTrue(!a.id.equals(b.id), "Two recipients shared one request identity");
    h.assertTrue(
        n.orders.claim(r.crafter, a, 1) != null && n.orders.claim(peer, b, 1) != null,
        "Same output type globally locked");
    h.assertTrue(n.orders.claim(peer, a, 1) == null, "Single tool was claimed twice");
    n.changed(l);
    n.refresh(l);
    h.assertTrue(n.orders.forDemand(a.key).id.equals(a.id), "Refresh duplicated a need");
    h.assertTrue(!n.orders.delete(l, UUID.randomUUID(), a.id), "Foreign player deleted request");
    h.assertTrue(
        n.orders.delete(l, r.home.owner, a.id) && n.orders.delete(l, r.home.owner, a.id),
        "Delete not idempotent");
    var loaded = LogisticsNetwork.load(n.save());
    WorldData.get(l).logistics.put(r.home.identity, loaded);
    loaded.refresh(l);
    h.assertTrue(
        loaded.orders.all.get(a.id).dismissed && !loaded.demands.containsKey(a.key),
        "Dismissed request returned on reload");
    r.recipient.tools.setStackInSlot(0, new ItemStack(Items.IRON_PICKAXE));
    loaded.changed(l);
    loaded.refresh(l);
    h.assertTrue(!loaded.orders.all.containsKey(a.id), "Resolved dismissal retained");
    r.recipient.tools.setStackInSlot(0, ItemStack.EMPTY);
    loaded.changed(l);
    loaded.refresh(l);
    h.assertTrue(
        loaded.orders.forDemand(a.key) != null && !loaded.orders.forDemand(a.key).id.equals(a.id),
        "New broken tool cannot request a replacement");
    r.shop.craftOrders.put(Items.OAK_PLANKS, 32);
    loaded.changed(l);
    loaded.refresh(l);
    var batch =
        loaded.orders.production(l).stream()
            .filter(o -> o.stockTarget)
            .findFirst()
            .orElseThrow(
                () ->
                    new AssertionError(
                        "Missing fixture or request at test line: "
                            + Thread.currentThread().getStackTrace()[1]));
    var c1 = loaded.orders.claim(r.crafter, batch, 32);
    var c2 = loaded.orders.claim(peer, batch, 32);
    h.assertTrue(c1.quantity == 16 && c2.quantity == 16, "Two producers did not split the full outstanding order");
    for (var w : List.of(r.crafter, r.runner, r.recipient, peer, recipient2)) w.discard();
    h.succeed();
  }

  @GameTest(template = "empty", batch = "craftShopping", timeoutTicks = 650)
  public static void one_log_pickup_covers_only_this_crafters_assigned_orders(GameTestHelper h) {
    var r = rig(h, 3);
    var l = h.getLevel();
    var n = LogisticsNetwork.get(r.crafter);
    for (var worker : List.of(r.crafter, r.runner, r.recipient)) worker.setNoAi(true);
    r.shop.craftOrders.put(Items.OAK_DOOR, 12);
    r.shop.craftOrders.put(Items.CRAFTING_TABLE, 4);
    r.shop.craftOrders.put(Items.OAK_TRAPDOOR, 6);
    r.shop.craftOrders.put(Items.STONE_PRESSURE_PLATE, 2);
    var stock = Storage.handler(l, r.warehouse.chests.get(0), r.warehouse);
    net.minecraftforge.items.ItemHandlerHelper.insertItem(stock, new ItemStack(Items.OAK_LOG, 64), false);
    net.minecraftforge.items.ItemHandlerHelper.insertItem(stock, new ItemStack(Items.STONE, 16), false);
    var local = Storage.handler(l, r.shop.chests.get(0), r.shop);
    net.minecraftforge.items.ItemHandlerHelper.insertItem(local, new ItemStack(Items.OAK_PLANKS, 8), false);
    r.crafter.cargo.setStackInSlot(1, new ItemStack(Items.OAK_LOG));
    n.changed(l); n.refresh(l);
    for (var order : n.orders.production(l))
      if (order.output == Items.OAK_DOOR || order.output == Items.CRAFTING_TABLE)
        n.orders.claim(r.crafter, order, order.quantity);
    var peer = worker(h, r.home, r.shop);
    peer.setNoAi(true);
    var stone = n.orders.production(l).stream().filter(o -> o.output == Items.STONE_PRESSURE_PLATE).findFirst().orElseThrow();
    n.orders.claim(peer, stone, stone.quantity);
    n.changed(l); n.refresh(l);
    String id = NetworkOrders.workshopInput(r.crafter.getUUID(), Items.OAK_LOG);
    var logs = n.demands.get(id);
    h.assertTrue(logs != null && n.neededNow(l, logs) == 7,
        "Expected 7 logs for 12 doors and 4 tables after existing planks and carried log, got " + (logs == null ? "none" : n.neededNow(l, logs)));
    h.assertTrue(!n.demands.containsKey(NetworkOrders.workshopInput(r.crafter.getUUID(), Items.STONE)),
        "Crafter requested ingredients for a peer's job");
    var pickup = new LogisticsNetwork.Parcel();
    pickup.runner = r.runner.getUUID();
    pickup.request = id;
    pickup.source = n.reports.values().stream().filter(report -> report.loaded && report.warehouse
        && report.contents.stream().anyMatch(s -> s.is(Items.OAK_LOG))).findFirst().orElseThrow().endpoint;
    pickup.destination = n.rechargeDestination(l, r.shop.identity, new ItemStack(Items.OAK_LOG), null);
    pickup.item = new ItemStack(Items.OAK_LOG);
    pickup.quantity = 3;
    pickup.touched = l.getGameTime();
    n.parcels.put(pickup.runner, pickup);
    r.runner.setNoAi(false);
    h.onEachTick(() -> {
      if (pickup.picked == 0) {
        if (h.getTick() >= 600) h.fail("Runner never picked up logs: " + r.runner.status());
        return;
      }
      h.assertTrue(r.runner.mining.carried(Items.OAK_LOG) == 7, "Runner left with " + pickup.picked + " logs");
      n.changed(l); n.refresh(l);
      h.assertTrue(n.demands.containsKey(id) && !pickup.returning && pickup.outstanding() == 7, "In-flight supply lost its request");
      for (var worker : List.of(r.crafter, r.runner, r.recipient, peer)) worker.discard();
      h.succeed();
    });
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void delete_preserves_inflight_cargo_furnace_and_unrelated_claims(
      GameTestHelper h) {
    Rig r = rig(h, 0);
    for (var w : List.of(r.crafter, r.runner, r.recipient)) w.setNoAi(true);
    var l = h.getLevel();
    var n = LogisticsNetwork.get(r.crafter);
    var o =
        n.orders.all.values().stream()
            .filter(q -> q.kind.equals("tool") && r.recipient.getUUID().equals(q.recipient))
            .findFirst()
            .orElseThrow(
                () ->
                    new AssertionError(
                        "Missing fixture or request at test line: "
                            + Thread.currentThread().getStackTrace()[1]));
    var c = n.orders.claim(r.crafter, o, 1);
    c.deliveries.put(Items.RAW_IRON, 3);
    n.orders.publishInputs(l);
    var input =
        n.demands.values().stream()
            .filter(d -> d.kind.equals("craft_input"))
            .findFirst()
            .orElseThrow(
                () ->
                    new AssertionError(
                        "Missing fixture or request at test line: "
                            + Thread.currentThread().getStackTrace()[1]));
    var parcel = new LogisticsNetwork.Parcel();
    parcel.runner = r.runner.getUUID();
    parcel.request = input.id;
    parcel.source =
        new LogisticsNetwork.Endpoint(r.warehouse.identity, r.warehouse.chests.get(0), null);
    parcel.destination = new LogisticsNetwork.Endpoint(r.shop.identity, r.shop.chests.get(0), null);
    parcel.item = new ItemStack(Items.RAW_IRON);
    parcel.quantity = 3;
    parcel.picked = 1;
    r.runner.cargo.setStackInSlot(1, new ItemStack(Items.RAW_IRON));
    n.parcels.put(parcel.runner, parcel);
    var t = r.shop.project().template(l);
    var cell =
        t.cells.stream()
            .filter(
                q ->
                    q.state().getBlock()
                        instanceof net.minecraft.world.level.block.AbstractFurnaceBlock)
            .findFirst()
            .orElseThrow(
                () ->
                    new AssertionError(
                        "Missing fixture or request at test line: "
                            + Thread.currentThread().getStackTrace()[1]));
    var at = t.world(r.shop.getBlockPos(), r.shop.project().front, cell.local());
    var f =
        (net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity) l.getBlockEntity(at);
    f.setItem(0, new ItemStack(Items.RAW_IRON, 2));
    f.setItem(1, new ItemStack(Items.COAL));
    n.orders.loaded(
        r.crafter, o, at, new ItemStack(Items.RAW_IRON), new ItemStack(Items.IRON_INGOT));
    n.orders.delete(l, r.home.owner, o.id);
    h.assertTrue(
        parcel.returning
            && parcel.outstanding() == 1
            && r.runner.mining.carried(Items.RAW_IRON) == 1,
        "Deleted trip lost its cargo");
    h.assertTrue(
        f.getItem(0).getCount() == 2 && n.orders.batches.containsKey(at.asLong()),
        "Cancellation discarded furnace work");
    var saved = LogisticsNetwork.load(n.save());
    h.assertTrue(
        saved.orders.batches.containsKey(at.asLong()) && saved.parcels.get(parcel.runner).returning,
        "Interrupted work lost after reload");
    for (var w : List.of(r.crafter, r.runner, r.recipient)) w.discard();
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void crafting_containers_named_items_and_mixed_alternatives(GameTestHelper h) {
    var mixed =
        CraftingPlan.next(
            h.getLevel(),
            Items.STICK,
            4,
            List.of(new ItemStack(Items.OAK_PLANKS), new ItemStack(Items.BIRCH_PLANKS)),
            List.of(),
            Set.of());
    h.assertTrue(
        mixed.step() != null
            && mixed
                .step()
                .ingredients()
                .equals(Map.of(Items.OAK_PLANKS, 1, Items.BIRCH_PLANKS, 1)),
        "Mixed valid ingredient alternatives ignored");
    ExpansionGameTests.crafting_returns_containers_and_refuses_partial_commits_or_named_ingredients(
        h);
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void request_menus_share_delete_only_owner_authorized_queue(GameTestHelper h) {
    Rig r = rig(h, 0);
    for (var w : List.of(r.crafter, r.runner, r.recipient)) w.setNoAi(true);
    var l = h.getLevel();
    var n = LogisticsNetwork.get(r.crafter);
    var player =
        net.minecraftforge.common.util.FakePlayerFactory.get(
            l, new com.mojang.authlib.GameProfile(r.home.owner, "RequestOwner"));
    var cm = new WorkMenu(71, player.getInventory(), null, r.crafter);
    var rm = new WorkMenu(72, player.getInventory(), null, r.runner);
    var id =
        n.orders.all.values().stream()
            .filter(o -> r.recipient.getUUID().equals(o.recipient) && o.kind.equals("tool"))
            .findFirst()
            .orElseThrow()
            .id;
    var personal = n.orders.describe(l, r.recipient.getUUID());
    h.assertTrue(personal.getCompound(0).getBoolean("PersonalRequest")
        && personal.getCompound(0).getString("Recipient").equals(r.recipient.getDisplayName().getString()),
        "The selected worker's own requests must appear first");
    var crafterRows = cm.describe().getList("Requests", 10);
    var runnerRows = rm.describe().getList("Requests", 10);
    Set<UUID> ids = new HashSet<>();
    for (var row : crafterRows) {
      UUID key = ((net.minecraft.nbt.CompoundTag) row).getUUID("Id");
      h.assertTrue(!n.orders.all.get(key).key.startsWith("collect:"), "Routine pickup in request list");
      ids.add(key);
    }
    h.assertTrue(runnerRows.size() == ids.size() && runnerRows.stream().allMatch(tag ->
        ids.contains(((net.minecraft.nbt.CompoundTag) tag).getUUID("Id"))), "Worker menus expose different global requests");
    player.moveTo(r.runner.position());
    player.containerMenu = rm;
    WorkActions.handle(player, new WorkActions.Action(72, "delete_request", id.toString()));
    h.assertTrue(
        n.orders.all.get(id).dismissed
            && cm.describe().getList("Requests", 10).stream()
                .noneMatch(t -> ((net.minecraft.nbt.CompoundTag) t).getUUID("Id").equals(id)),
        "Runner deletion missing from Crafter menu");
    r.recipient.tools.setStackInSlot(0, new ItemStack(Items.IRON_PICKAXE));
    n.changed(l);
    n.refresh(l);
    r.recipient.tools.setStackInSlot(0, ItemStack.EMPTY);
    n.changed(l);
    n.refresh(l);
    var fresh =
        n.orders.all.values().stream()
            .filter(o -> r.recipient.getUUID().equals(o.recipient) && o.kind.equals("tool"))
            .findFirst()
            .orElseThrow();
    player.moveTo(r.crafter.position());
    player.containerMenu = cm;
    WorkActions.handle(player, new WorkActions.Action(71, "delete_request", fresh.id.toString()));
    h.assertTrue(
        rm.describe().getList("Requests", 10).stream()
            .noneMatch(t -> ((net.minecraft.nbt.CompoundTag) t).getUUID("Id").equals(fresh.id)),
        "Crafter deletion missing from Runner menu");
    var siteMenu = new WorkMenu(73, player.getInventory(), r.shop, null);
    player.moveTo(net.minecraft.world.phys.Vec3.atCenterOf(r.shop.getBlockPos()));
    player.containerMenu = siteMenu;
    player.setItemInHand(
        net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND));
    siteMenu.clickMenuButton(player, 230);
    siteMenu.clickMenuButton(player, 231);
    h.assertTrue(r.shop.craftOrders.isEmpty(), "Legacy player action created or edited an order");
    var foreign =
        net.minecraftforge.common.util.FakePlayerFactory.get(
            l, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "ForeignRequests"));
    var fm = new WorkMenu(74, foreign.getInventory(), null, r.runner);
    foreign.moveTo(r.runner.position());
    foreign.containerMenu = fm;
    h.assertTrue(!fm.describe().contains("Requests"), "Foreign player read queue");
    var retained = n.orders.all.values().stream().filter(o -> !o.dismissed).findFirst();
    if (retained.isPresent()) {
      WorkActions.handle(
          foreign, new WorkActions.Action(74, "delete_request", retained.get().id.toString()));
      h.assertTrue(!retained.get().dismissed, "Foreign menu deleted request");
    }
    for (var w : List.of(r.crafter, r.runner, r.recipient)) w.discard();
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void reassigned_crafter_batches_are_adopted_without_reissuing_materials(
      GameTestHelper h) {
    Rig r = rig(h, 0);
    for (var w : List.of(r.crafter, r.runner, r.recipient)) w.setNoAi(true);
    var l = h.getLevel();
    var n = LogisticsNetwork.get(r.crafter);
    var o =
        n.orders.all.values().stream()
            .filter(q -> q.kind.equals("tool") && r.recipient.getUUID().equals(q.recipient))
            .findFirst()
            .orElseThrow();
    n.orders.claim(r.crafter, o, 1);
    var t = r.shop.project().template(l);
    var cell =
        t.cells.stream()
            .filter(
                q ->
                    q.state().getBlock()
                        instanceof net.minecraft.world.level.block.AbstractFurnaceBlock)
            .findFirst()
            .orElseThrow();
    var pos = t.world(r.shop.getBlockPos(), r.shop.project().front, cell.local());
    var f =
        (net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity) l.getBlockEntity(pos);
    f.setItem(0, new ItemStack(Items.RAW_IRON, 3));
    f.setItem(1, new ItemStack(Items.COAL));
    n.orders.loaded(
        r.crafter, o, pos, new ItemStack(Items.RAW_IRON), new ItemStack(Items.IRON_INGOT));
    n.orders.release(r.crafter.getUUID());
    var peer = worker(h, r.home, r.shop);
    peer.setNoAi(true);
    peer.tools.setStackInSlot(0, new ItemStack(Automatons.WRENCH.get()));
    var claim = n.orders.claim(peer, o, 1);
    h.assertTrue(
        claim != null && n.orders.batches.get(pos.asLong()).worker.equals(peer.getUUID()),
        "Orphaned batch not adopted");
    var plan =
        CraftingPlan.next(
            l,
            Items.IRON_PICKAXE,
            1,
            List.of(new ItemStack(Items.STICK, 2)),
            n.orders.committed(l, o.id, peer.getUUID()),
            Set.of(RecipeType.SMELTING));
    h.assertTrue(
        plan.step() == null && plan.missing().isEmpty(),
        "Adopted furnace output was requested twice");
    h.assertTrue(
        LogisticsNetwork.load(n.save()).orders.batches.get(pos.asLong()).pending == 3,
        "Commitment did not persist");
    for (var w : List.of(r.crafter, r.runner, r.recipient, peer)) w.discard();
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 3600)
  public static void two_crafters_make_separate_pickaxes_for_two_real_recipients(GameTestHelper h) {
    Rig r = rig(h, 3);
    var l = h.getLevel();
    var peer = worker(h, r.home, r.shop);
    peer.tools.setStackInSlot(0, new ItemStack(Automatons.WRENCH.get()));
    peer.moveTo(r.crafter.position().add(2, 0, 0));
    var second = worker(h, r.home, r.destination);
    second.setNoAi(true);
    second.moveTo(r.recipient.position().add(2, 0, 0));
    var stock = Storage.handler(l, r.warehouse.chests.get(0), r.warehouse);
    net.minecraftforge.items.ItemHandlerHelper.insertItem(
        stock, new ItemStack(Items.IRON_INGOT, 3), false);
    net.minecraftforge.items.ItemHandlerHelper.insertItem(
        stock, new ItemStack(Items.STICK, 2), false);
    boolean[] shared = {false};
    long[] delivered = {-1};
    h.onEachTick(
        () -> {
          var network = LogisticsNetwork.get(r.crafter);
          if (h.getTick() > 3500)
            h.fail(
                "Two-worker chain: "
                    + r.crafter.status()
                    + " / "
                    + peer.status()
                    + " / "
                    + r.runner.status()
                    + " at "
                    + r.runner.position()
                    + "; tools="
                    + r.recipient.tools.serializeNBT()
                    + " / "
                    + second.tools.serializeNBT()
                    + "; orders="
                    + network.orders.save()
                    + "; cargo="
                    + r.crafter.cargo.serializeNBT()
                    + " / "
                    + peer.cargo.serializeNBT()
                    + " / "
                    + r.runner.cargo.serializeNBT()
                    + "; parcels="
                    + network.save().get("Parcels"));
          shared[0] |=
              network.orders.assigned(r.crafter.getUUID()) != null
                  && network.orders.assigned(peer.getUUID()) != null;
          if (!WorkerStock.needsTool(r.recipient) && !WorkerStock.needsTool(second)) {
            if (delivered[0] < 0) delivered[0] = h.getTick();
            if (h.getTick() - delivered[0] < 100) return;
            h.assertTrue(shared[0], "Two available crafters never shared the queue");
            int extra =
                r.crafter.mining.carried(Items.IRON_PICKAXE)
                    + peer.mining.carried(Items.IRON_PICKAXE)
                    + r.runner.mining.carried(Items.IRON_PICKAXE)
                    + network.orders.localStock(l, r.shop.identity, Items.IRON_PICKAXE)
                    + network.orders.localStock(l, r.warehouse.identity, Items.IRON_PICKAXE);
            h.assertTrue(extra == 0, "Duplicate finished tools: " + extra);
            for (var w : List.of(r.crafter, peer, r.runner, r.recipient, second)) w.discard();
            h.succeed();
          }
        });
  }
}
