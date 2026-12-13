package dev.automatons;

import dev.luminancy.Luminall;
import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.*;
import net.minecraftforge.items.IItemHandler;

@GameTestHolder("automatons_couriers")
@PrefixGameTestTemplate(false)
public final class RunnerSupplyGameTests {
  record Rig(ServerLevel level, Station home, Station source, Station warehouse,
      Station recipientSite, Lumberton runner, Lumberton recipient,
      BlockPos chest, IItemHandler stock, LogisticsNetwork network) {
    void refresh() {
      // Inventory reports deliberately rotate through a bounded scan budget.
      for (int i = 0; i < 8; i++) { network.changed(level); network.refresh(level); }
    }
    void finish(GameTestHelper h) { runner.discard(); recipient.discard(); h.succeed(); }
  }

  private static Station site(GameTestHelper h, Station home, BlockPos local, WorksitePurpose purpose) {
    var level = h.getLevel();
    BlockPos at = h.absolutePos(local);
    level.setBlock(at, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) level.getBlockEntity(at);
    site.owner = home.owner; site.logisticsHome = home.identity;
    WorksiteGameTests.readyFixture(site, purpose);
    var project = site.project();
    var template = project.template(level);
    for (var cell : template.cells) if (cell.state().is(Blocks.CHEST)) {
      BlockPos pos = template.world(at, project.front, cell.local());
      level.setBlock(pos, cell.state().rotate(template.rotationFor(project.front)), 2);
      project.completed.add(pos.asLong());
    }
    for (BlockPos pos : project.chests(level))
      if (Storage.canonical(level, pos).equals(pos)) site.chests.add(pos);
    site.storageComplete = true;
    return site;
  }

  static Lumberton worker(ServerLevel level, Station home, Station site) {
    Lumberton worker = Automatons.LUMBERTON.get().create(level);
    worker.owner = home.owner; worker.homeId = home.identity; worker.home = home.getBlockPos();
    worker.homeDimension = level.dimension().location().toString();
    worker.moveTo(Vec3.atBottomCenterOf(site.getBlockPos().south(2)));
    worker.setNoAi(true); level.addFreshEntity(worker); worker.assign(site);
    worker.cargo.setStackInSlot(0, new ItemStack(Luminall.BOTTLE.get()));
    worker.moveTo(Vec3.atBottomCenterOf(site.getBlockPos().south(2)));
    if (site.purpose == WorksitePurpose.LUMBER)
      worker.tools.setStackInSlot(0, new ItemStack(Items.IRON_AXE));
    WorkerIdentity.update(worker, "Deployed");
    return worker;
  }

  static Rig rig(GameTestHelper h, WorksitePurpose purpose) {
    var level = h.getLevel();
    h.setBlock(new BlockPos(3, 3, 3), Automatons.PEDESTAL.get());
    Station home = (Station) level.getBlockEntity(h.absolutePos(new BlockPos(3, 3, 3)));
    home.owner = UUID.randomUUID(); home.registerHome();
    Station source = site(h, home, new BlockPos(22, 3, 12), purpose);
    Station warehouse = site(h, home, new BlockPos(50, 3, 12), WorksitePurpose.WAREHOUSE);
    Station recipientSite = site(h, home, new BlockPos(77, 3, 12), WorksitePurpose.LUMBER);
    Lumberton runner = worker(level, home, warehouse), recipient = worker(level, home, recipientSite);
    BlockPos chest = source.chests.get(0);
    var stock = Storage.handler(level, chest, source);
    h.assertTrue(stock != null, "Fixture must use real schematic storage");
    var network = LogisticsNetwork.get(runner);
    var rig = new Rig(level, home, source, warehouse, recipientSite, runner, recipient, chest, stock, network);
    rig.refresh(); return rig;
  }

  @GameTest(template="empty", batch="priorityPickup", timeoutTicks=80)
  public static void arriving_runner_loads_a_new_worker_request_before_surplus(GameTestHelper h) {
    var r = rig(h, WorksitePurpose.LUMBER);
    r.stock.insertItem(0, new ItemStack(Items.IRON_AXE), false);
    for (int i = 1; i < 23; i++) r.stock.insertItem(i, new ItemStack(Items.IRON_ORE, 64), false);
    r.refresh();
    oldParcel(r, Items.IRON_ORE, 0);
    r.recipient.tools.setStackInSlot(0, ItemStack.EMPTY);
    r.refresh();
    standAt(r, r.chest);
    r.runner.running.tick(r.warehouse);
    var first = r.network.parcels.get(r.runner.getUUID());
    h.assertTrue(first != null && first.item.is(Items.IRON_AXE) && first.destination.worker().equals(r.recipient.getUUID()),
        "An arriving Runner failed to put the new tool request first");
    h.assertTrue(!r.runner.cargo.getStackInSlot(17).isEmpty() && r.runner.mining.carried(Items.IRON_ORE) >= 15 * 64,
        "Spare backpack slots did not fill with output");
    standAt(r, r.recipient.blockPosition());
    r.runner.running.tick(r.warehouse);
    h.assertTrue(Inventories.axe(r.recipient.activeTool()), "Requested tool did not reach the recipient");
    r.finish(h);
  }

  @GameTest(template="empty", batch="flowerPriority", timeoutTicks=80)
  public static void wizard_receives_scarce_flowers_before_the_landscapers_shack(GameTestHelper h) {
    var r = rig(h, WorksitePurpose.LANDSCAPE);
    var landscaper = worker(r.level, r.home, r.source);
    r.source.landscapeFlowers = true;
    var tower = site(h, r.home, new BlockPos(100, 3, 12), WorksitePurpose.LUMINA);
    var wizard = worker(r.level, r.home, tower);
    var stock = siteStock(r, r.warehouse);
    stock.insertItem(0, new ItemStack(Items.POPPY, 9), false);
    r.refresh();
    var order = r.network.demands.values().stream().filter(d -> d.kind.equals("site_flowers")).findFirst().orElse(null);
    h.assertTrue(order != null && order.totem.equals(r.source.identity), "No flower request for the shack");
    order.born -= 10000;
    var parcel = r.network.claim(r.runner);
    h.assertTrue(parcel != null && wizard.getUUID().equals(parcel.destination.worker()) && parcel.item.is(Items.POPPY),
        "Older landscaping request displaced the Wizard");
    standAt(r, parcel.source.pos()); r.runner.running.tick(r.warehouse);
    h.assertTrue(r.runner.mining.carried(Items.POPPY) == 9 && parcel.freight.isEmpty(), "Promised flowers were counted twice");
    landscaper.discard(); wizard.discard(); r.finish(h);
  }

  private static LogisticsNetwork.Endpoint endpoint(Rig r) {
    return new LogisticsNetwork.Endpoint(r.source.identity, r.chest, null);
  }

  static void standAt(Rig r, BlockPos target) {
    BlockPos feet = target.north();
    r.level.setBlock(feet.below(), Blocks.STONE.defaultBlockState(), 2);
    r.level.setBlock(feet, Blocks.AIR.defaultBlockState(), 2);
    r.level.setBlock(feet.above(), Blocks.AIR.defaultBlockState(), 2);
    r.runner.moveTo(Vec3.atBottomCenterOf(feet)); r.runner.setOnGround(true); r.runner.resetWorkPath();
  }

  private static int count(IItemHandler stock, Item item) {
    int result = 0;
    if (stock == null) return -1;
    for (int i = 0; i < stock.getSlots(); i++) if (stock.getStackInSlot(i).is(item)) result += stock.getStackInSlot(i).getCount();
    return result;
  }

  private static LogisticsNetwork.Parcel oldParcel(Rig r, Item item, int picked) {
    var p = new LogisticsNetwork.Parcel();
    p.runner = r.runner.getUUID(); p.request = "collect:legacy"; p.source = endpoint(r);
    p.destination = new LogisticsNetwork.Endpoint(r.warehouse.identity, r.warehouse.chests.get(0), null);
    p.item = new ItemStack(item); p.quantity = Math.max(1, picked); p.picked = picked;
    p.touched = r.level.getGameTime(); r.network.parcels.put(p.runner, p); return p;
  }

  @GameTest(template="empty", timeoutTicks=80)
  public static void landscaper_chest_accepts_deliveries_and_retains_all_materials(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.LANDSCAPE);
    r.stock.insertItem(0, new ItemStack(Items.DIRT, 64), false);
    r.stock.insertItem(1, new ItemStack(Items.POPPY, 32), false);
    r.stock.insertItem(2, new ItemStack(Items.IRON_AXE), false);
    r.recipient.tools.setStackInSlot(0, ItemStack.EMPTY);
    r.refresh();
    h.assertTrue(r.network.claim(r.runner) == null, "Shack stock offered for collection or an equipment request");
    oldParcel(r, Items.DIRT, 0);
    var loaded = LogisticsNetwork.load(r.network.save());
    WorldData.get(r.level).logistics.put(r.home.identity, loaded);
    standAt(r, r.chest);
    r.runner.running.tick(r.warehouse);
    h.assertTrue(!loaded.parcels.containsKey(r.runner.getUUID()) && count(r.stock, Items.DIRT) == 64
        && count(r.stock, Items.POPPY) == 32 && count(r.stock, Items.IRON_AXE) == 1,
        "Old pickup removed supplies from the shack");

    var wizard = site(h, r.home, new BlockPos(100, 3, 12), WorksitePurpose.LUMINA);
    bottles(siteStock(r, wizard), 2);
    bottles(siteStock(r, r.warehouse), 1);
    bottles(siteStock(r, r.recipientSite), 1);
    for (int i = 0; i < 8; i++) { loaded.changed(r.level); loaded.refresh(r.level); }
    var delivery = loaded.claim(r.runner);
    h.assertTrue(delivery != null && r.source.identity.equals(delivery.destination.totem())
        && delivery.item.is(Luminall.BOTTLE.get()), "Shack could not receive its supplies");
    standAt(r, delivery.source.pos());
    r.runner.running.tick(r.warehouse);
    standAt(r, delivery.destination.pos());
    r.runner.running.tick(r.warehouse);
    h.assertTrue(count(r.stock, Luminall.BOTTLE.get()) == 1 && count(r.stock, Items.DIRT) == 64
        && count(r.stock, Items.POPPY) == 32, "Delivery to the shack removed stored materials");
    r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=80)
  public static void workshop_collects_only_crafted_stock_and_requested_items(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.CRAFT);
    r.stock.insertItem(0, new ItemStack(Items.COAL, 64), false);
    r.stock.insertItem(1, new ItemStack(Items.STICK, 24), false);
    var crafter = worker(r.level, r.home, r.source);
    crafter.cargo.setStackInSlot(1, new ItemStack(Items.OAK_PLANKS, 2));
    standAt(r, r.chest);
    crafter.moveTo(r.runner.position());
    crafter.setOnGround(true);
    var plan = CraftingPlan.next(r.level, Items.STICK, 4, CraftingPlan.contents(crafter.cargo),
        List.of(), Set.of());
    h.assertTrue(plan.step() != null && crafter.crafting.craft(r.level, plan.step()), "Stick recipe failed");
    var saved = crafter.crafting.save();
    crafter.crafting.load(saved);
    WorkSupplies.deposit(crafter, r.source, Map.of(Luminall.BOTTLE.get(), 1));
    h.assertTrue(count(r.stock, Items.STICK) == 28, "Finished craft never reached workshop storage");
    var chestState = r.level.getBlockState(r.chest);
    for (var half : List.of(r.chest, r.chest.relative(ChestBlock.getConnectedDirection(chestState)))) {
      var chest = r.level.getBlockEntity(half);
      var data = chest.saveWithFullMetadata();
      chest.load(data);
    }
    r.refresh();
    var stale = oldParcel(r, Items.COAL, 0);
    r.runner.running.tick(r.warehouse);
    h.assertTrue(!r.network.parcels.containsKey(stale.runner) && count(r.stock, Items.COAL) == 64,
        "Old bulk pickup took player fuel");
    r.recipient.tools.setStackInSlot(0, ItemStack.EMPTY);
    r.stock.insertItem(2, new ItemStack(Items.IRON_AXE), false);
    r.refresh();
    var requested = r.network.claim(r.runner);
    h.assertTrue(requested != null && requested.item.is(Items.IRON_AXE), "Requested axe was unavailable");
    r.runner.running.tick(r.warehouse);
    h.assertTrue(requested.picked == 1 && count(r.stock, Items.COAL) == 64
        && count(r.stock, Items.STICK) == 24 && r.runner.mining.carried(Items.STICK) == 4,
        "Workshop visit took fuel, missed crafted sticks, or took manually supplied sticks");
    crafter.discard();
    r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void other_workers_bottles_are_neither_requested_nor_bulk_collected(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.LUMBER);
    for (int i=0; i<5; i++) r.stock.insertItem(i, new ItemStack(Luminall.BOTTLE.get()), false);
    r.recipient.cargo.setStackInSlot(0, ItemStack.EMPTY); r.refresh();
    h.assertTrue(r.network.claim(r.runner) == null, "Courier stole another worksite's bottles for a request");
    h.assertTrue(!r.network.pickupSourceAllowed(r.level,
        new LogisticsNetwork.Endpoint(r.recipientSite.identity, null, r.recipient.getUUID()),
        new ItemStack(Luminall.BOTTLE.get())), "Worker backpack became a bottle source");
    var old = oldParcel(r, Luminall.BOTTLE.get(), 0);
    h.assertTrue(r.network.pickupAllowance(r.level, old) == 0, "Live pickup guard accepted old source");
    // Restore an old saved queue, then execute its actual pickup path.
    var loaded = LogisticsNetwork.load(r.network.save());
    WorldData.get(r.level).logistics.put(r.home.identity, loaded);
    standAt(r, r.chest); r.runner.running.tick(r.warehouse);
    h.assertTrue(!loaded.parcels.containsKey(r.runner.getUUID()) && count(r.stock,Luminall.BOTTLE.get())==5
        && r.runner.mining.carried(Luminall.BOTTLE.get())==1, "Reloaded pickup moved or duplicated bottles");
    r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void wizard_bottle_is_physically_delivered_once_to_worker(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.LUMINA);
    r.stock.insertItem(0, new ItemStack(Luminall.BOTTLE.get()), false);
    r.stock.insertItem(1, new ItemStack(Luminall.BOTTLE.get()), false);
    r.recipient.cargo.setStackInSlot(0, ItemStack.EMPTY); r.refresh();
    var parcel = r.network.claim(r.runner);
    h.assertTrue(parcel != null && parcel.source.equals(endpoint(r))
        && r.recipient.getUUID().equals(parcel.destination.worker()), "Wizard supply did not satisfy worker request: " + r.network.demands.keySet() + " reports=" + r.network.reports.values().stream().map(report -> report.endpoint + ":" + report.loaded + ":" + count(r.network.handler(r.level,report.endpoint,ItemStack.EMPTY), Luminall.BOTTLE.get())).toList());
    standAt(r,r.chest); r.runner.running.tick(r.warehouse);
    int extra = parcel.freight.stream().mapToInt(LogisticsNetwork.Parcel::outstanding).sum();
    h.assertTrue(parcel.outstanding() == 1 && count(r.stock, Luminall.BOTTLE.get()) == 1 - extra
        && parcel.freight.stream().noneMatch(p -> p.request.startsWith("collect:")),
        "Bottles left the Wizard without a matching request");
    standAt(r,r.recipient.blockPosition()); r.runner.running.tick(r.warehouse);
    h.assertTrue(r.recipient.mining.carried(Luminall.BOTTLE.get()) == 1
        && r.runner.mining.carried(Luminall.BOTTLE.get()) == 1 + extra, "Personal delivery lost or duplicated a bottle");
    if (extra > 0) {
      var nextStop = r.network.parcels.get(r.runner.getUUID());
      h.assertTrue(nextStop != null && nextStop.destination.pos() != null && nextStop.outstanding() == extra,
          "Second delivery lacks its own manifest");
      standAt(r, nextStop.destination.pos()); r.runner.running.tick(r.warehouse);
      h.assertTrue(r.runner.mining.carried(Luminall.BOTTLE.get()) == 1 && !r.network.parcels.containsKey(r.runner.getUUID()),
          "Second delivery did not leave the Runner's personal bottle");
    }
    r.refresh();
    var next = r.network.claim(r.runner);
    h.assertTrue(next == null || !next.request.startsWith("collect:"), "Idle Wizard bottles became bulk freight");
    r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void mixed_output_and_empty_bottles_leave_filled_bottles_in_place(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.LUMBER);
    r.stock.insertItem(0,new ItemStack(Items.IRON_ORE,64),false);
    r.stock.insertItem(1,new ItemStack(Items.GOLD_ORE,64),false);
    r.stock.insertItem(2,new ItemStack(Luminall.BOTTLE.get()),false);
    r.stock.insertItem(3,new ItemStack(Items.GLASS_BOTTLE,4),false); r.refresh();
    standAt(r,r.chest); r.runner.running.tick(r.warehouse);
    h.assertTrue(r.runner.mining.carried(Items.IRON_ORE)==64 && r.runner.mining.carried(Items.GOLD_ORE)==64
        && r.runner.mining.carried(Items.GLASS_BOTTLE)==4, "Ordinary mixed collection broke: "+r.runner.status());
    h.assertTrue(count(r.stock,Luminall.BOTTLE.get())==1 && r.runner.mining.carried(Luminall.BOTTLE.get())==1,
        "Opportunistic freight took a filled bottle");
    r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void nearby_personal_chests_and_player_backpacks_are_not_endpoints(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.LUMBER);
    BlockPos personal = r.source.getBlockPos().north(4);
    r.level.setBlock(personal,Blocks.CHEST.defaultBlockState(),3);
    r.source.chests.add(personal); // Simulate an old radius scan, not permission to use this chest.
    var stock=Storage.handler(r.level,personal,r.source);
    h.assertTrue(stock!=null,"Fixture is not a nearby scanned chest");
    stock.insertItem(0,new ItemStack(Items.IRON_AXE),false);
    stock.insertItem(1,new ItemStack(Items.IRON_ORE,64),false);
    r.recipient.tools.setStackInSlot(0,ItemStack.EMPTY); r.refresh();
    var source=new LogisticsNetwork.Endpoint(r.source.identity,personal,null);
    h.assertTrue(r.network.handler(r.level,source,new ItemStack(Items.IRON_AXE))==null
        && r.network.reports.values().stream().noneMatch(report->personal.equals(report.endpoint.pos()))
        && r.network.claim(r.runner)==null,"Nearby player chest entered the supply network");
    var old=oldParcel(r,Items.IRON_ORE,0);old.source=source;
    standAt(r,personal);r.runner.running.tick(r.warehouse);
    h.assertTrue(!r.network.parcels.containsKey(r.runner.getUUID()) && count(stock,Items.IRON_ORE)==64,
        "Old reservation stole personal stock");
    var player=FakePlayerFactory.get(r.level,new GameProfile(r.home.owner,"CourierOwner"));
    player.getInventory().setItem(0,new ItemStack(Luminall.BOTTLE.get()));
    var carried=new LogisticsNetwork.Endpoint(r.home.identity,null,player.getUUID());
    h.assertTrue(!r.network.pickupSourceAllowed(r.level,carried,new ItemStack(Luminall.BOTTLE.get()))
        && r.network.handler(r.level,carried,new ItemStack(Items.IRON_AXE))==null
        && player.getInventory().getItem(0).is(Luminall.BOTTLE.get()),"Player backpack was exposed");
    r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void wizard_reassignment_revokes_old_bottle_reservations(GameTestHelper h) {
    Rig r=rig(h,WorksitePurpose.LUMINA);
    r.stock.insertItem(0,new ItemStack(Luminall.BOTTLE.get()),false);
    r.recipient.cargo.setStackInSlot(0,ItemStack.EMPTY);r.refresh();
    h.assertTrue(r.network.claim(r.runner)!=null,"No initial Wizard delivery");
    r.source.purpose=WorksitePurpose.LUMBER;
    standAt(r,r.chest);r.runner.running.tick(r.warehouse);
    h.assertTrue(!r.network.parcels.containsKey(r.runner.getUUID()) && count(r.stock,Luminall.BOTTLE.get())==1,
        "Changed source purpose was not revalidated");
    r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void cancelled_bottle_delivery_returns_real_cargo_to_wizard_after_reload(GameTestHelper h) {
    Rig r=rig(h,WorksitePurpose.LUMINA);
    r.runner.cargo.setStackInSlot(1,new ItemStack(Luminall.BOTTLE.get()));
    oldParcel(r,Luminall.BOTTLE.get(),1);
    var loaded=LogisticsNetwork.load(r.network.save());
    WorldData.get(r.level).logistics.put(r.home.identity,loaded);
    standAt(r,r.chest);r.runner.running.tick(r.warehouse);
    h.assertTrue(count(r.stock,Luminall.BOTTLE.get()) + r.runner.mining.carried(Luminall.BOTTLE.get()) == 2,
        "Cargo changed while restored inventory reports were warming up");
    for (int i=0;i<8;i++) { loaded.changed(r.level);loaded.refresh(r.level); }
    if (loaded.parcels.containsKey(r.runner.getUUID())) r.runner.running.tick(r.warehouse);
    h.assertTrue(count(r.stock,Luminall.BOTTLE.get())==1 && r.runner.mining.carried(Luminall.BOTTLE.get())==1
        && !loaded.parcels.containsKey(r.runner.getUUID()),"Legacy cargo lost or returned to warehouse: "+r.runner.status());
    h.assertTrue(count(Storage.handler(r.level,r.warehouse.chests.get(0),r.warehouse),Luminall.BOTTLE.get())==0,
        "Bottle was dumped in warehouse");
    r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void double_chest_cannot_expose_unregistered_personal_half(GameTestHelper h) {
    Rig r=rig(h,WorksitePurpose.LUMBER);
    BlockPos pos=r.chest;
    var state=r.level.getBlockState(pos);
    // Point the registered half toward a different, unregistered adjoining chest.
    var swapped=state.setValue(ChestBlock.TYPE,state.getValue(ChestBlock.TYPE)==ChestType.LEFT?ChestType.RIGHT:ChestType.LEFT);
    BlockPos other=pos.relative(ChestBlock.getConnectedDirection(swapped));
    h.assertTrue(!r.source.project().chests(r.level).contains(other),"Fixture's alternate half is registered");
    r.level.setBlock(other,Blocks.CHEST.defaultBlockState(),2);r.level.setBlock(pos,swapped,2);
    h.assertTrue(!Storage.logisticsChest(r.level,r.source,pos)
        && r.network.handler(r.level,endpoint(r),new ItemStack(Items.IRON_ORE))==null,
        "Mixed personal/worksite double chest was accepted");
    r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void low_charge_runner_does_not_help_itself_to_other_workers_bottles(GameTestHelper h) {
    Rig r=rig(h,WorksitePurpose.LUMBER);
    r.runner.cargo.setStackInSlot(0,ItemStack.EMPTY);r.runner.operating(2000);
    r.stock.insertItem(0,new ItemStack(Luminall.BOTTLE.get()),false);
    var warehouse=Storage.handler(r.level,r.warehouse.chests.get(0),r.warehouse);
    r.refresh();
    standAt(r,r.warehouse.chests.get(0));r.runner.energy.tick();
    h.assertTrue(r.runner.cargoEmpty() && count(warehouse,Luminall.BOTTLE.get())==0
        && count(r.stock,Luminall.BOTTLE.get())==1,"Emergency recharge bypassed Wizard source rule");
    r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void wizard_service_reserve_is_not_removed_for_delivery(GameTestHelper h) {
    Rig r=rig(h,WorksitePurpose.LUMINA);
    var wizard=worker(r.level,r.home,r.source);
    wizard.cargo.setStackInSlot(0,ItemStack.EMPTY);
    for(int i=0;i<4;i++)r.stock.insertItem(i,new ItemStack(Luminall.BOTTLE.get()),false);
    r.recipient.cargo.setStackInSlot(0,ItemStack.EMPTY);r.refresh();
    var parcel=r.network.claim(r.runner);
    h.assertTrue(parcel!=null && r.network.pickupAllowance(r.level,parcel)==1,"Wizard reserve was not retained");
    standAt(r,r.chest);r.runner.running.tick(r.warehouse);
    h.assertTrue(count(r.stock,Luminall.BOTTLE.get())==3 && parcel.outstanding()==1,
        "Courier took the Wizard's reserved bottles");
    wizard.discard();r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void low_charge_runner_can_refill_from_wizard(GameTestHelper h) {
    Rig r=rig(h,WorksitePurpose.LUMINA);
    r.runner.cargo.setStackInSlot(0,ItemStack.EMPTY);r.runner.operating(2000);
    r.stock.insertItem(0,new ItemStack(Luminall.BOTTLE.get()),false);r.refresh();
    standAt(r,r.chest);r.runner.energy.tick();
    h.assertTrue(r.runner.mining.carried(Luminall.BOTTLE.get())==1 && count(r.stock,Luminall.BOTTLE.get())==0,
        "Emergency Wizard refill failed: "+r.runner.status());
    r.finish(h);
  }

  private static IItemHandler siteStock(Rig r, Station site) {
    return Storage.handler(r.level, site.chests.get(0), site);
  }

  private static void bottles(IItemHandler stock, int count) {
    ItemStack remaining = new ItemStack(Luminall.BOTTLE.get(), count);
    for (int slot = 0; slot < stock.getSlots() && !remaining.isEmpty(); slot++)
      remaining = stock.insertItem(slot, remaining, false);
    if (!remaining.isEmpty()) throw new IllegalStateException("Bottle fixture does not fit");
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void houses_skip_bottle_reserves_and_clear_saved_orders(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.LUMINA);
    Station house = site(h, r.home, new BlockPos(8, 3, 26), WorksitePurpose.HOUSE);
    String key = "site:" + house.identity + ":energy";
    r.refresh();
    h.assertTrue(r.network.siteBottleTarget(r.level, house.identity) == 0
        && !r.network.demands.containsKey(key), "Empty house requested a bottle");
    house.project().residents[0] = r.recipient.getUUID();
    r.refresh();
    h.assertTrue(!r.network.demands.containsKey(key)
        && r.network.demands.containsKey("site:" + r.recipientSite.identity + ":energy"),
        "Resident must keep the bottle reserve at the workplace");

    var legacy = new LogisticsNetwork.Demand();
    legacy.id = key;
    legacy.kind = "site_energy";
    legacy.totem = house.identity;
    legacy.quantity = 1;
    legacy.item = Luminall.BOTTLE.get();
    r.network.demands.put(key, legacy);
    r.network.orders.reconcile(r.level, List.of(house));
    var restored = LogisticsNetwork.load(r.network.save());
    h.assertTrue(restored.orders.forDemand(key) != null, "Missing saved house order");
    var project = house.project();
    project.anchor = project.anchor.offset(100000, 0, 0);
    h.assertTrue(!r.level.hasChunkAt(project.anchor), "Expected an unloaded house");
    restored.refresh(r.level);
    h.assertTrue(!restored.demands.containsKey(key) && restored.orders.forDemand(key) == null
        && !r.level.hasChunkAt(project.anchor), "Saved house order survived refresh or loaded the house");
    project.anchor = house.getBlockPos();
    r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void building_reserve_matches_workforce_and_refills_after_use(GameTestHelper h) {
    Rig r=rig(h,WorksitePurpose.LUMINA);
    var second=worker(r.level,r.home,r.recipientSite);
    var third=worker(r.level,r.home,r.recipientSite);
    bottles(r.stock,10);bottles(siteStock(r,r.warehouse),1);r.refresh();
    var parcel=r.network.claim(r.runner);
    h.assertTrue(parcel!=null && LogisticsNetwork.siteEnergy(r.network.demands.get(parcel.request))
        && parcel.quantity==3 && parcel.destination.worker()==null
        && parcel.destination.totem().equals(r.recipientSite.identity),"Missing three-worker building reserve");
    standAt(r,r.chest);r.runner.running.tick(r.warehouse);
    h.assertTrue(parcel.outstanding()==3 && count(r.stock,Luminall.BOTTLE.get())==7,"Reserve was not batched into one pickup");
    standAt(r,parcel.destination.pos());r.runner.running.tick(r.warehouse);
    var stored=siteStock(r,r.recipientSite);
    h.assertTrue(count(stored,Luminall.BOTTLE.get())==3 && r.runner.mining.carried(Luminall.BOTTLE.get())==1,
        "Building reserve delivery lost items or used the courier's spare");
    stored.extractItem(0,1,false);r.refresh();
    var refill=r.network.claim(r.runner);
    h.assertTrue(refill!=null && refill.quantity==1 && refill.destination.totem().equals(r.recipientSite.identity),
        "Using a building bottle did not request a replacement");
    h.assertTrue(!r.network.pickupSourceAllowed(r.level,refill.destination,new ItemStack(Luminall.BOTTLE.get())),
        "Delivered reserve became a redistribution source");
    second.discard();third.discard();r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void building_request_has_one_courier_and_survives_reload(GameTestHelper h) {
    Rig r=rig(h,WorksitePurpose.LUMINA);
    var other=worker(r.level,r.home,r.warehouse);
    bottles(siteStock(r,r.warehouse),2);bottles(r.stock,2);r.refresh();
    var parcel=r.network.claim(r.runner);
    h.assertTrue(parcel!=null && r.network.claim(other)==null,"Two couriers reserved the same building shortage");
    standAt(r,r.chest);r.runner.running.tick(r.warehouse);
    var saved=LogisticsNetwork.load(r.network.save());WorldData.get(r.level).logistics.put(r.home.identity,saved);
    for(int i=0;i<8;i++){saved.changed(r.level);saved.refresh(r.level);}
    standAt(r,parcel.destination.pos());r.runner.running.tick(r.warehouse);
    h.assertTrue(count(siteStock(r,r.recipientSite),Luminall.BOTTLE.get())==1
        && count(r.stock,Luminall.BOTTLE.get())==1 && r.runner.mining.carried(Luminall.BOTTLE.get())==1,
        "Reloaded building delivery lost or duplicated bottles");
    other.discard();r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void player_restock_during_delivery_is_rechecked_before_insertion(GameTestHelper h) {
    Rig r=rig(h,WorksitePurpose.LUMINA);
    bottles(siteStock(r,r.warehouse),1);bottles(r.stock,3);r.refresh();
    var parcel=r.network.claim(r.runner);standAt(r,r.chest);r.runner.running.tick(r.warehouse);
    r.refresh();bottles(siteStock(r,r.recipientSite),1); // Reports deliberately still show zero.
    standAt(r,parcel.destination.pos());r.runner.running.tick(r.warehouse);
    h.assertTrue(count(siteStock(r,r.recipientSite),Luminall.BOTTLE.get())==1
        && parcel.returning && parcel.outstanding()==1,"Stale reports overstocked the building or lost cargo");
    standAt(r,r.chest);r.runner.running.tick(r.warehouse);
    h.assertTrue(count(r.stock,Luminall.BOTTLE.get())==3 && r.runner.mining.carried(Luminall.BOTTLE.get())==1,
        "Unneeded bottle was not safely returned to Wizard stock");
    r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void workforce_count_retains_unloaded_workers_and_tracks_reassignment(GameTestHelper h) {
    Rig r=rig(h,WorksitePurpose.LUMINA);
    var second=worker(r.level,r.home,r.recipientSite);var third=worker(r.level,r.home,r.recipientSite);
    r.refresh();h.assertTrue(r.network.siteBottleTarget(r.level,r.recipientSite.identity)==3,"Wrong workforce target");
    second.remove(net.minecraft.world.entity.Entity.RemovalReason.UNLOADED_TO_CHUNK);
    h.assertTrue(r.network.siteBottleTarget(r.level,r.recipientSite.identity)==3,"Unload shrank the building reserve");
    third.assign(r.warehouse);
    h.assertTrue(r.network.siteBottleTarget(r.level,r.recipientSite.identity)==2,"Reassignment left a stale requirement");
    Ledger.get(r.level.getServer()).workers.get(second.getUUID()).putString("State","Packed");
    h.assertTrue(r.network.siteBottleTarget(r.level,r.recipientSite.identity)==1,"Packed worker kept demanding reserve stock");
    third.discard();r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void full_building_storage_keeps_cargo_until_space_returns(GameTestHelper h) {
    Rig r=rig(h,WorksitePurpose.LUMINA);
    bottles(siteStock(r,r.warehouse),1);bottles(r.stock,1);r.refresh();
    var parcel=r.network.claim(r.runner);standAt(r,r.chest);r.runner.running.tick(r.warehouse);
    for(BlockPos pos:r.recipientSite.chests){var stock=Storage.handler(r.level,pos,r.recipientSite);
      for(int i=0;i<stock.getSlots();i++)stock.insertItem(i,new ItemStack(Items.COBBLESTONE,64),false);}
    r.refresh();standAt(r,parcel.destination.pos());r.runner.running.tick(r.warehouse);
    h.assertTrue(parcel.outstanding()==1 && !parcel.returning && r.runner.mining.carried(Luminall.BOTTLE.get())==2,
        "Full storage discarded or rerouted the reserve");
    siteStock(r,r.recipientSite).extractItem(0,64,false);r.refresh();r.runner.running.tick(r.warehouse);
    h.assertTrue(count(siteStock(r,r.recipientSite),Luminall.BOTTLE.get())==1,"Freed storage did not receive the held bottle");
    r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void personal_worker_bottle_is_supplied_even_with_building_reserve(GameTestHelper h) {
    Rig r=rig(h,WorksitePurpose.LUMINA);
    bottles(siteStock(r,r.warehouse),1);bottles(siteStock(r,r.recipientSite),1);bottles(r.stock,1);
    r.recipient.cargo.setStackInSlot(0,ItemStack.EMPTY);r.refresh();
    var parcel=r.network.claim(r.runner);
    h.assertTrue(parcel!=null && r.recipient.getUUID().equals(parcel.destination.worker()),
        "Building reserve suppressed the worker's personal bottle request");
    r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void courier_can_use_its_own_building_reserve_to_recharge(GameTestHelper h) {
    Rig r=rig(h,WorksitePurpose.LUMBER);
    r.runner.cargo.setStackInSlot(0,ItemStack.EMPTY);r.runner.operating(2000);
    bottles(siteStock(r,r.warehouse),1);standAt(r,r.warehouse.chests.get(0));r.runner.energy.tick();
    h.assertTrue(r.runner.mining.carried(Luminall.BOTTLE.get())==1
        && count(siteStock(r,r.warehouse),Luminall.BOTTLE.get())==0,"Runner could not use its own recharge reserve");
    h.assertTrue(!r.network.pickupSourceAllowed(r.level,
        new LogisticsNetwork.Endpoint(r.warehouse.identity,r.warehouse.chests.get(0),null),
        new ItemStack(Luminall.BOTTLE.get())),"Self-recharge permitted hauling other buildings' bottles");
    r.finish(h);
  }
}
