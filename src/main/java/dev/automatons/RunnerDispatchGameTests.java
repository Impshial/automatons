package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_dispatch")
@PrefixGameTestTemplate(false)
public final class RunnerDispatchGameTests {
  @GameTest(template = "mine_test", timeoutTicks = 60)
  public static void warehouse_three_tiers_open_and_old_blueprint_stays_complete(GameTestHelper h) {
    var r=rig(h);var level=h.getLevel();
    for(var front:net.minecraft.core.Direction.Plane.HORIZONTAL) {
      var p=RunningGameTests.built(h,r,front);
      var positions=p.chests(level).stream().map(at->Storage.canonical(level,at)).distinct().toList();
      h.assertTrue(positions.size()==14,"Warehouse does not contain fourteen double chests: "+front);
      h.assertTrue(p.template(level).materials.get(Items.CHEST)==29,"Build bill needs 28 chest blocks plus the display item");
      for(var at:positions) {
        var inventory=Storage.handler(level,at,r.anchor());
        h.assertTrue(inventory!=null&&inventory.getSlots()==54,"Chest lid blocked or pair inaccessible at "+front+" "+at);
        h.assertTrue(Storage.inRange(r.anchor(),at)&&Storage.logisticsChest(level,r.anchor(),at),"Chest outside usable warehouse storage");
        var state=level.getBlockState(at);
        var twin=at.relative(net.minecraft.world.level.block.ChestBlock.getConnectedDirection(state));
        var other=Storage.handler(level,twin,r.anchor());
        h.assertTrue(other!=null&&other.getSlots()==54,"Other half inaccessible");
        inventory.insertItem(0,new ItemStack(Items.COBBLESTONE),false);
        inventory.insertItem(53,new ItemStack(Items.DIAMOND,2),false);
        h.assertTrue(other.extractItem(0,1,false).is(Items.COBBLESTONE)
            &&other.extractItem(53,2,false).getCount()==2,"Both halves do not expose the same 54 slots");
      }
      for(int version:new int[]{11,12}) {
        var tag=p.save();tag.putInt("BlueprintVersion",version);
        var old=BuildingProject.load(tag);
        h.assertTrue(old.template(level).cells.stream().filter(c->c.state().is(Blocks.CHEST)).count()==(version==11?16:24),
            "Existing approved warehouse bill changed");
        old.completed.clear();old.chests(level).forEach(at->h.assertTrue(old.handler(level,at)!=null,"Completed legacy warehouse ignored added chest"));
        h.assertTrue(old.ready&&old.remaining(level).isEmpty(),"Added chest reopened completed warehouse");
      }
    }
    h.succeed();
  }

  @GameTest(template = "mine_test", timeoutTicks = 80)
  public static void legacy_warehouse_runner_uses_added_tier_without_reopening_construction(GameTestHelper h) {
    var r=rig(h);var level=h.getLevel();var tag=r.anchor().project().save();tag.putInt("BlueprintVersion",11);
    var p=BuildingProject.load(tag);WorldData.get(level).buildings.put(p.totem,p);
    p.ready=false;
    var original=p.chests(level);h.assertTrue(original.size()==16,"Old construction now requires an extra row");
    p.completed.clear();original.forEach(at->p.completed.add(at.asLong()));
    p.ready=true;
    var added=p.chests(level).stream().filter(at->!original.contains(at)).toList();
    h.assertTrue(added.size()==12,"Storage cache did not add the six new chest pairs");
    for(var at:original.stream().map(pos->Storage.canonical(level,pos)).distinct().toList()) {
      var stock=p.handler(level,at);
      for(int slot=0;slot<stock.getSlots();slot++)stock.insertItem(slot,new ItemStack(Items.STONE,64),false);
    }
    h.assertTrue(p.remaining(level).isEmpty()&&p.ready,"Storage upgrade reopened construction");
    var unrelated=r.anchor().getBlockPos().south(7);level.setBlock(unrelated,Blocks.CHEST.defaultBlockState(),3);
    h.assertTrue(p.handler(level,unrelated)==null,"Unrelated chest became warehouse storage");
    var site=output(h,r);var source=site.project().chests(level).get(0);
    var stock=Storage.handler(level,source,site);
    stock.insertItem(0,new ItemStack(Items.IRON_ORE,64),false);stock.insertItem(1,new ItemStack(Items.IRON_ORE,64),false);
    var network=LogisticsNetwork.get(r.runner());scan(h,network);var parcel=network.claim(r.runner());
    h.assertTrue(parcel!=null&&added.stream().anyMatch(at->Storage.canonical(level,at).equals(parcel.destination.pos())),
        "Runner did not choose extra tier after old tiers filled");
    var w=r.runner();w.moveTo(Vec3.atBottomCenterOf(source.north()));w.setOnGround(true);w.running.tick(r.anchor());
    h.assertTrue(w.mining.carried(Items.IRON_ORE)==128,"Runner did not pick up the reserved load");
    var destination=parcel.destination.pos();
    var facing=level.getBlockState(destination).getValue(net.minecraft.world.level.block.ChestBlock.FACING);
    w.moveTo(Vec3.atBottomCenterOf(destination.relative(facing).atY(p.anchor.getY())));w.setOnGround(true);
    h.assertTrue(w.inReach(destination),"Delivery fixture cannot see chest: "+destination+" from "+w.position());
    h.onEachTick(()->{
      w.running.tick(r.anchor());
      if(w.mining.carried(Items.IRON_ORE)>0){
        if(h.getTick()==60)h.assertTrue(false,"Delivery stalled: "+w.status()+" at "+w.position()+" destination="+parcel.destination);
        return;
      }
      var delivered=p.handler(level,destination);int count=0;
      for(int slot=0;slot<delivered.getSlots();slot++)if(delivered.getStackInSlot(slot).is(Items.IRON_ORE))count+=delivered.getStackInSlot(slot).getCount();
      h.assertTrue(count==128,"Extra tier did not receive the physical cargo");
      h.assertTrue(BuildingProject.load(p.save()).handler(level,destination)!=null,"Reload forgot added storage");
      w.discard();h.succeed();
    });
  }

  private static RunningGameTests.Rig rig(GameTestHelper h) {
    var r = RunningGameTests.rig(h);
    RunningGameTests.built(h, r);
    r.runner().setNoAi(true);
    return r;
  }

  private static Lumberton runner(GameTestHelper h, RunningGameTests.Rig r) {
    var w = RunningGameTests.worker(h.getLevel(), r.home(), r.anchor(), r.runner().blockPosition().east(2));
    w.setNoAi(true);
    WorkerIdentity.update(w, "Deployed");
    return w;
  }

  private static Station output(GameTestHelper h, RunningGameTests.Rig r) {
    var level = h.getLevel();
    var at = h.absolutePos(new BlockPos(5, 20, 12));
    level.setBlock(at, Automatons.TOTEM.get().defaultBlockState(), 3);
    var site = (Station) level.getBlockEntity(at);
    site.owner = r.home().owner;
    var member = RunningGameTests.worker(level, r.home(), site, at.south(2));
    member.setJob(WorkerJob.LUMBERTON);
    member.setNoAi(true); member.setNoGravity(true);
    member.tools.setStackInSlot(0, new ItemStack(Items.IRON_AXE));
    WorkerIdentity.update(member, "Deployed");
    var project = site.project(); project.home = r.home().identity;
    var t = project.template(level);
    for (var cell : t.cells) if (cell.state().is(Blocks.CHEST)) {
      var pos = t.world(project.anchor, project.front, cell.local());
      level.setBlock(pos, cell.state().rotate(t.rotationFor(project.front)), 3);
      project.completed.add(pos.asLong());
    }
    site.chests.addAll(project.chests(level)); site.storageComplete = true;
    return site;
  }

  private static void scan(GameTestHelper h, LogisticsNetwork network) {
    for (int i = 0; i < 16; i++) { network.changed(h.getLevel()); network.refresh(h.getLevel()); }
  }

  @GameTest(template = "mine_test", timeoutTicks = 60)
  public static void different_chests_at_one_worksite_can_be_collected_together(GameTestHelper h) {
    var r = rig(h); var second = runner(h, r); var site = output(h, r); var level = h.getLevel();
    var chests = site.project().chests(level).stream().map(p -> Storage.canonical(level, p)).distinct().toList();
    h.assertTrue(chests.size() > 1, "Fixture needs separate inventories");
    for (int i = 0; i < 2; i++) {
      var stock = Storage.handler(level, chests.get(i), site);
      stock.insertItem(0, new ItemStack(Items.IRON_ORE, 64), false);
      stock.insertItem(1, new ItemStack(Items.IRON_ORE, 64), false);
    }
    var network = LogisticsNetwork.get(r.runner()); scan(h, network);
    var first = network.claim(r.runner()); var other = network.claim(second);
    h.assertTrue(first != null && other != null && first.source.totem().equals(other.source.totem())
        && !first.source.pos().equals(other.source.pos()), "One collection blocked another chest at the same building");
    h.succeed();
  }

  @GameTest(template = "mine_test", timeoutTicks = 60)
  public static void first_runner_fills_both_rows_and_second_takes_the_remaining_output(GameTestHelper h) {
    var r = rig(h); var second = runner(h, r); var third = runner(h, r); var site = output(h, r);
    var level = h.getLevel(); var chest = site.project().chests(level).get(0);
    var stock = Storage.handler(level, chest, site);
    // The first Runner has five ore stacks and four coal stacks to pick up. The
    // other Runner already has a routine claim on the fourteen cobblestone stacks.
    for (int i = 0; i < 23; i++)
      stock.insertItem(i, new ItemStack(i < 5 ? Items.IRON_ORE : i < 19 ? Items.COBBLESTONE : Items.COAL, 64), false);
    var network = LogisticsNetwork.get(r.runner()); scan(h, network);
    var first = network.claim(r.runner()); var other = network.claim(second);
    h.assertTrue(first != null && first.item.is(Items.IRON_ORE) && other != null && other.item.is(Items.COBBLESTONE),
        "Expected two routine claims on the same inventory");
    var restored = LogisticsNetwork.load(network.save());
    WorldData.get(level).logistics.put(r.home().identity, restored);
    scan(h, restored);
    var worker = r.runner();
    worker.moveTo(Vec3.atBottomCenterOf(chest.north())); worker.setOnGround(true);
    worker.running.tick(r.anchor());
    h.assertTrue(worker.cargo.getSlots() == 18 && !worker.cargo.getStackInSlot(17).isEmpty()
        && worker.mining.carried(Items.IRON_ORE) == 320 && worker.mining.carried(Items.COBBLESTONE) > 0,
        "Runner did not use its spare slots for the other collection: " + worker.cargo.serializeNBT());
    other = restored.parcels.get(second.getUUID());
    // Either the arriving Runner took the entire cobble claim or the second runner takes its balance.
    if (other == null) { scan(h, restored); other = restored.claim(second); }
    h.assertTrue(other != null, "Remaining output had no collection");
    second.moveTo(Vec3.atBottomCenterOf(chest.north())); second.setOnGround(true); second.running.tick(r.anchor());
    for (var item : List.of(Items.IRON_ORE, Items.COBBLESTONE, Items.COAL)) {
      int expected = item == Items.IRON_ORE ? 320 : item == Items.COAL ? 256 : 896;
      h.assertTrue(worker.mining.carried(item) + second.mining.carried(item) == expected, "Unbalanced mixed collection: " + item);
    }
    var saved = LogisticsNetwork.load(restored.save());
    h.assertTrue(saved.shipments().stream().mapToInt(LogisticsNetwork.Parcel::outstanding).sum() == 23 * 64,
        "Saved delivery quantities differ from the contents of the two backpacks");
    stock.insertItem(0, new ItemStack(Items.DIAMOND, 64), false);
    stock.insertItem(1, new ItemStack(Items.DIAMOND, 64), false);
    scan(h, restored);
    h.assertTrue(restored.claim(third) != null, "Returning Runners locked newly produced output");
    h.succeed();
  }

  @GameTest(template = "mine_test", timeoutTicks = 60)
  public static void large_same_item_backlog_splits_without_overbooking_stock_or_destination(GameTestHelper h) {
    var r = rig(h); var second = runner(h, r); var third = runner(h, r); var site = output(h, r);
    var level = h.getLevel(); var stock = Storage.handler(level, site.project().chests(level).get(0), site);
    int slots = r.runner().cargo.getSlots();
    for (int i = 0; i < slots + 2; i++) stock.insertItem(i, new ItemStack(Items.IRON_ORE, 64), false);
    var network = LogisticsNetwork.get(r.runner()); scan(h, network);
    var first = network.claim(r.runner()); var other = network.claim(second);
    h.assertTrue(first != null && other != null && first.quantity == slots * 64 && other.quantity == 128,
        "Large backlog was not split into disjoint cargo-sized quantities");
    h.assertTrue(network.claim(third) == null, "Claim exceeded physical stock");
    // Restrict warehouse space to one stack; existing reservations must still block a new claim.
    var warehouse = r.anchor().project();
    for (var p : warehouse.chests(level).stream().map(p -> Storage.canonical(level, p)).distinct().toList()) {
      var destination = warehouse.handler(level, p);
      for (int i = 0; i < destination.getSlots(); i++) destination.insertItem(i, new ItemStack(Items.STONE, 64), false);
    }
    var destination = network.handler(level, first.destination, first.item);
    destination.extractItem(0, 64, false);
    h.assertTrue(network.capacity(level, first.destination, first.item, third.getUUID()) == 0,
        "Outstanding deliveries did not reserve destination capacity");
    h.succeed();
  }

  @GameTest(template = "mine_test", timeoutTicks = 60)
  public static void separate_worker_requests_at_one_building_are_concurrent_but_each_request_is_exclusive(GameTestHelper h) {
    var r = rig(h); var second = runner(h, r); var third = runner(h, r); var site = output(h, r);
    var level = h.getLevel();
    var recipient = site.loadedWorkers().get(0); recipient.tools.setStackInSlot(0, ItemStack.EMPTY);
    var peer = RunningGameTests.worker(level, r.home(), site, site.getBlockPos().south(3));
    peer.setJob(WorkerJob.LUMBERTON); peer.setNoAi(true); peer.setNoGravity(true);
    peer.tools.setStackInSlot(0, ItemStack.EMPTY); WorkerIdentity.update(peer, "Deployed");
    var stock = r.anchor().project().handler(level, r.anchor().project().chests(level).get(0));
    stock.insertItem(0, new ItemStack(Items.IRON_AXE), false);
    stock.insertItem(1, new ItemStack(Items.IRON_AXE), false);
    stock.insertItem(2, new ItemStack(Items.IRON_AXE), false);
    var network = LogisticsNetwork.get(r.runner()); scan(h, network);
    var first = network.claim(r.runner()); var other = network.claim(second);
    h.assertTrue(first != null && other != null && first.destination.totem().equals(other.destination.totem())
        && !first.request.equals(other.request), "Separate requests at one building blocked each other");
    h.assertTrue(network.claim(third) == null, "One explicit request was assigned to two Runners");
    h.succeed();
  }
}
