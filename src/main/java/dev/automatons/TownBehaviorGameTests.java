package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_town")
@PrefixGameTestTemplate(false)
public final class TownBehaviorGameTests {
  @GameTest(template="empty", timeoutTicks=40)
  public static void quarry_rows_snake_and_colleagues_keep_separate_rows(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos anchor = h.absolutePos(new BlockPos(10, 2, 10));
    level.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station)level.getBlockEntity(anchor);
    site.owner = UUID.randomUUID(); site.mine = new MinePlan();
    site.mine.entrance = anchor; site.mine.forward = Direction.SOUTH;
    QuarryPlan q = new QuarryPlan(); q.minimum=anchor; q.maximum=anchor.offset(14,0,14); q.topY=anchor.getY();
    site.mine.quarry=q;
    Set<Integer> all = new HashSet<>(); BlockPos previous=null;
    for (int row=0;row<15;row++) for (int step=0;step<15;step++) {
      int index=QuarryPlan.rowCell(row,step); h.assertTrue(all.add(index), "Repeated quarry cell");
      BlockPos p=q.cell(site.mine,index);
      if (previous!=null) h.assertTrue(previous.distManhattan(p)==1,"Quarry doubles back between rows");
      previous=p;
    }
    List<Lumberton> workers=new ArrayList<>(); Set<Integer> claimedRows=new HashSet<>();
    for (int i=0;i<3;i++) {
      Lumberton worker=Automatons.LUMBERTON.get().create(level); worker.setNoAi(true);
      worker.owner=site.owner; worker.setJob(WorkerJob.QUARRYTON); worker.moveTo(Vec3.atBottomCenterOf(anchor));
      level.addFreshEntity(worker); site.workers.add(worker.getUUID()); workers.add(worker);
      int cell=q.claim(worker,site);
      h.assertTrue(claimedRows.add(cell/15),"Two Quarry Miners were assigned the same row");
      q.finish(cell,false);
      h.assertTrue(q.claim(worker,site)/15==cell/15,"Worker abandoned an unfinished row");
    }
    workers.forEach(Lumberton::discard); h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void quarry_shortages_name_materials_when_pickaxe_is_present(GameTestHelper h) {
    BlockPos anchor=h.absolutePos(new BlockPos(4,2,4));
    h.getLevel().setBlock(anchor,Automatons.TOTEM.get().defaultBlockState(),3);
    Station site=(Station)h.getLevel().getBlockEntity(anchor); site.owner=UUID.randomUUID();
    WorksiteGameTests.readyFixture(site,WorksitePurpose.QUARRY);
    Lumberton worker=Automatons.LUMBERTON.get().create(h.getLevel()); worker.owner=site.owner;
    worker.totem=anchor; worker.totemId=site.identity; worker.setJob(WorkerJob.QUARRYTON); worker.setNoAi(true);
    site.workers.add(worker.getUUID());
    site.mine=new MinePlan(); site.mine.quarry=QuarryPlan.create(h.getLevel(),site.project());
    site.mine.stage=MinePlan.Stage.READY; site.mine.entrance=anchor; site.mine.forward=Direction.SOUTH;
    worker.tools.setStackInSlot(0,new ItemStack(Items.IRON_PICKAXE));
    String missing=worker.mining.missingSupplies();
    h.assertTrue(!missing.contains("Pickaxe") && missing.contains("Cobblestone") && missing.contains("Ladder") && missing.contains("Torch"),missing);
    worker.cargo.setStackInSlot(0,new ItemStack(Items.COBBLESTONE,32));
    h.assertTrue(!worker.mining.missingSupplies().contains("Cobblestone"),"Delivered stock still reported missing");
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void wrench_and_ingredient_snapshot_use_real_inventory(GameTestHelper h) {
    Lumberton worker=Automatons.LUMBERTON.get().create(h.getLevel()); worker.setJob(WorkerJob.CRAFTERTON);
    h.assertTrue(Inventories.tool(WorkerJob.CRAFTERTON,new ItemStack(Automatons.WRENCH.get())),"Wrench rejected");
    h.assertTrue(!Inventories.tool(WorkerJob.CRAFTERTON,new ItemStack(Items.IRON_PICKAXE)),"Pickaxe accepted as crafter tool");
    worker.crafting.requested.put(Items.IRON_INGOT,3); worker.cargo.setStackInSlot(0,new ItemStack(Items.IRON_INGOT,1));
    var row=worker.crafting.ingredientRows().getCompound(0);
    h.assertTrue(row.getInt("Left")==3 && row.getInt("Have")==1 && row.getInt("Missing")==2,"Ingredient totals incorrect");
    var plan=CraftingPlan.next(h.getLevel(),Automatons.WRENCH.get(),List.of(new ItemStack(Items.IRON_INGOT,3),new ItemStack(Items.STICK)));
    h.assertTrue(plan.step()!=null && plan.step().output().is(Automatons.WRENCH.get()),"Wrench recipe not craftable");
    h.assertTrue(ConstructionMaterials.contains(new ItemStack(Automatons.WRENCH.get())),"Framed wrench omitted from construction master list");
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=80)
  public static void path_detours_all_professions(GameTestHelper h) {
    CourtyardGameTests.all_professions_route_around_obstacles_on_lower_path_surfaces(h);
  }
  @GameTest(template="empty", timeoutTicks=60)
  public static void builder_multi_chest_load(GameTestHelper h) { WorksiteGameTests.builder_collects_multi_chest_load_before_returning(h); }
  @GameTest(template="empty", timeoutTicks=60)
  public static void builder_cleanup_load(GameTestHelper h) { WorksiteGameTests.builder_cleanup_tops_up_cargo_before_home_trip(h); }

  @GameTest(template="empty", timeoutTicks=60)
  public static void builder_loads_chest_and_materials_before_clearing(GameTestHelper h) {
    var level=h.getLevel();
    for(int x=0;x<30;x++) for(int z=0;z<30;z++) h.setBlock(new BlockPos(x,0,z),Blocks.STONE);
    BlockPos anchor=h.absolutePos(new BlockPos(15,1,15));
    level.setBlock(anchor,Automatons.TOTEM.get().defaultBlockState(),3);
    Station site=(Station)level.getBlockEntity(anchor); site.owner=UUID.randomUUID(); site.logisticsHome=UUID.randomUUID();
    WorksiteGameTests.readyFixture(site,WorksitePurpose.BUILDER); var project=site.project(); project.ready=false;
    BlockPos source=project.entrance(level).relative(project.front,2); level.setBlock(source,Blocks.CHEST.defaultBlockState(),3); site.chests.add(source);
    var chest=Storage.handler(level,source,site); chest.insertItem(0,new ItemStack(Items.CHEST),false); chest.insertItem(1,new ItemStack(Items.COBBLESTONE,64),false);
    Lumberton worker=Automatons.LUMBERTON.get().create(level); worker.owner=site.owner; worker.homeId=site.logisticsHome;
    worker.totem=anchor; worker.totemId=site.identity; worker.authorized=true; worker.setJob(WorkerJob.BUILDINGTON); worker.setNoAi(true);
    site.workers.add(worker.getUUID()); worker.moveTo(Vec3.atBottomCenterOf(source.north())); worker.setOnGround(true);
    worker.tools.setStackInSlot(0,new ItemStack(Automatons.HAMMER.get())); level.addFreshEntity(worker); project.claim(worker);
    BlockPos leaves=anchor.above(3); level.setBlock(leaves,Blocks.OAK_LEAVES.defaultBlockState(),3);
    worker.building.tick(site);
    h.assertTrue(worker.mining.carried(Items.CHEST)==1 && worker.mining.carried(Items.COBBLESTONE)>0,"Builder left without the construction kit");
    h.assertTrue(level.getBlockState(leaves).is(Blocks.OAK_LEAVES),"Clearing ran before the initial supply pickup");
    BlockPos staging=source.north(3);
    level.setBlock(staging,Blocks.CHEST.defaultBlockState(),3);
    level.getBlockEntity(staging).getPersistentData().putUUID("AutomatonsConstructionChest",project.id);
    project.supplies.chest=staging; worker.moveTo(Vec3.atBottomCenterOf(staging.north()));
    h.assertTrue(project.supplies.stageDeparture(worker,site) && worker.cargoEmpty(),"Initial kit did not leave cargo space for clearing drops");
    worker.cargo.setStackInSlot(0,new ItemStack(Items.DIRT));
    h.assertTrue(project.supplies.stageDeparture(worker,site) && worker.mining.carried(Items.DIRT)==1,"Builder unloaded after every clearing drop");
    worker.cargo.setStackInSlot(0,ItemStack.EMPTY);
    var staged=project.supplies.handler(level);
    for(int slot=0;slot<staged.getSlots();slot++) staged.extractItem(slot,64,false);
    var reloaded=new ConstructionSupply(project); reloaded.chest=staging;
    h.assertTrue(reloaded.stageDeparture(worker,site),"Empty material stock prevented site clearing");
    worker.discard(); h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=1600)
  public static void two_runners_leave_upper_tower_and_deliver_without_ladder_deadlock(GameTestHelper h) {
    var level=h.getLevel();
    for(int x=0;x<64;x++) for(int z=0;z<64;z++) h.setBlock(new BlockPos(x,9,z),Blocks.STONE);
    BlockPos anchor=h.absolutePos(new BlockPos(30,10,20)), homePos=h.absolutePos(new BlockPos(3,10,3)), warehousePos=h.absolutePos(new BlockPos(8,10,8));
    level.setBlock(anchor,Automatons.TOTEM.get().defaultBlockState(),3);
    level.setBlock(homePos,Automatons.PEDESTAL.get().defaultBlockState(),3);
    level.setBlock(warehousePos,Automatons.TOTEM.get().defaultBlockState(),3);
    Station tower=(Station)level.getBlockEntity(anchor), home=(Station)level.getBlockEntity(homePos), warehouse=(Station)level.getBlockEntity(warehousePos);
    tower.owner=home.owner=warehouse.owner=UUID.randomUUID(); tower.logisticsHome=warehouse.logisticsHome=home.identity; home.registerHome();
    WorksiteGameTests.readyFixture(tower,WorksitePurpose.LUMINA);
    WorksiteGameTests.readyFixture(warehouse,WorksitePurpose.WAREHOUSE);
    var project=tower.project(); project.front=Direction.SOUTH;
    for(var cell:project.template(level).cells) {
      BlockPos pos=project.template(level).world(anchor,project.front,cell.local());
      if(!pos.equals(anchor)) level.setBlock(pos,cell.state(),2);
      if(!cell.state().isAir()) project.completed.add(pos.asLong());
    }
    tower.chests.addAll(project.chests(level));
    var warehouseProject=warehouse.project();
    var warehouseTemplate=warehouseProject.template(level);
    for(var cell:warehouseTemplate.cells) if(cell.state().is(Blocks.CHEST)) {
      BlockPos pos=warehouseTemplate.world(warehousePos,warehouseProject.front,cell.local());
      level.setBlock(pos,cell.state().rotate(warehouseTemplate.rotationFor(warehouseProject.front)),2);
      warehouseProject.completed.add(pos.asLong());
    }
    warehouse.chests.clear(); warehouse.chests.addAll(warehouseProject.chests(level));
    for(var chest:warehouse.chests) warehouse.chestFlags.put(chest.asLong(),3);
    warehouse.storageComplete=true;
    BlockPos destination=warehouse.chests.get(0);
    SiteLayout layout=new SiteLayout(project,level); List<Lumberton> runners=new ArrayList<>();
    for(int i=0;i<2;i++) {
      Lumberton worker=Automatons.LUMBERTON.get().create(level); worker.owner=home.owner; worker.homeId=home.identity; worker.home=homePos;
      worker.assign(warehouse); worker.authorized=true; worker.operating(200000);
      worker.moveTo(Vec3.atBottomCenterOf(layout.feature("upper_dismount").relative(Direction.NORTH,i+1)));
      level.addFreshEntity(worker); WorkerIdentity.update(worker,"Deployed"); runners.add(worker);
      worker.cargo.setStackInSlot(0,new ItemStack(Items.OXEYE_DAISY,8));
      var network=LogisticsNetwork.get(worker); network.refresh(level);
      var parcel=new LogisticsNetwork.Parcel(); parcel.runner=worker.getUUID(); parcel.request="collect:tower-fixture:"+worker.getUUID();
      parcel.source=new LogisticsNetwork.Endpoint(tower.identity,tower.chests.iterator().next(),null);
      parcel.destination=new LogisticsNetwork.Endpoint(warehouse.identity,destination,null);
      parcel.item=new ItemStack(Items.OXEYE_DAISY); parcel.quantity=parcel.picked=8; parcel.phase=LogisticsNetwork.Phase.CARRYING;
      parcel.touched=level.getGameTime(); network.parcels.put(worker.getUUID(),parcel);
    }
    h.onEachTick(()->{
      var storage=Storage.handler(level,destination,warehouse); int count=0;
      for(int slot=0;slot<storage.getSlots();slot++) if(storage.getStackInSlot(slot).is(Items.OXEYE_DAISY)) count+=storage.getStackInSlot(slot).getCount();
      if(count==16) {
        h.assertTrue(runners.stream().allMatch(w->w.getY()<layout.feature("upper_dismount").getY()-2),"Delivery bypassed physical descent");
        runners.forEach(Lumberton::discard); h.succeed();
      }
      if(h.getTick()==1550) h.fail("Tower traffic stalled: "+runners.stream().map(w->w.status()+" at "+w.position()).toList());
    });
  }
}
