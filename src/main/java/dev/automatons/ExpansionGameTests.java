package dev.automatons;

import dev.luminancy.DeadVegetation;
import dev.luminancy.LuminaCollection;
import dev.luminancy.LuminaConfig;
import dev.luminancy.LuminaHarvest;
import dev.luminancy.Luminall;
import dev.luminancy.LuminallBottle;
import dev.luminancy.LuminallTankBlockEntity;
import dev.luminancy.SourceReserves;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_expansion")
@PrefixGameTestTemplate(false)
public final class ExpansionGameTests {
  @GameTest(template = "empty", timeoutTicks = 500)
  public static void rancher_recovers_distant_real_lead_and_products_after_reload(
      GameTestHelper h) {
    ServerLevel level = h.getLevel();
    for (int x = 0; x < 42; x++)
      for (int z = 0; z < 42; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
    BlockPos anchor = h.absolutePos(new BlockPos(12, 1, 10));
    level.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    level.setBlock(anchor.west(8), Automatons.PEDESTAL.get().defaultBlockState(), 3);
    Station site = (Station) level.getBlockEntity(anchor);
    Station home = (Station) level.getBlockEntity(anchor.west(8));
    home.owner = site.owner = UUID.randomUUID();
    home.registerHome();
    site.logisticsHome = home.identity;
    WorksiteGameTests.readyFixture(site, WorksitePurpose.RANCH);
    BuildingProject project = site.project();
    project.front = Direction.SOUTH;
    project.approved = true;
    for (var cell : project.template(level).cells) {
      BlockPos p = project.template(level).world(anchor, project.front, cell.local());
      if (!p.equals(anchor)) level.setBlock(p, cell.state(), 2);
      project.completed.add(p.asLong());
    }
    SiteLayout layout = new SiteLayout(project, level);
    BlockPos destination = layout.logical(new BlockPos(3, 0, 11));
    Lumberton rancher = Automatons.LUMBERTON.get().create(level);
    rancher.owner = site.owner;
    rancher.homeId = home.identity;
    rancher.home = home.getBlockPos();
    rancher.assign(site);
    rancher.authorized = true;
    Vec3 start = Vec3.atBottomCenterOf(layout.logical(new BlockPos(3, 0, 8)));
    rancher.moveTo(start);
    CompoundTag collection = new CompoundTag();
    collection.putLong("Drops", destination.asLong());
    collection.putLong("CollectUntil", level.getGameTime() + 100);
    rancher.ranching.load(collection);
    rancher.ranching.load(rancher.ranching.save());
    level.addFreshEntity(rancher);
    WorkerIdentity.update(rancher, "Deployed");
    List<ItemEntity> drops = new ArrayList<>();
    for (Item item : List.of(Items.LEAD, Items.LEATHER)) {
      ItemEntity drop =
          new ItemEntity(
              level,
              destination.getX() + .5,
              destination.getY(),
              destination.getZ() + .5,
              new ItemStack(item),
              0,
              0,
              0);
      drop.setNoPickUpDelay();
      level.addFreshEntity(drop);
      drops.add(drop);
    }
    h.succeedWhen(
        () -> {
          h.assertTrue(
              rancher.mining.carried(Items.LEAD) == 1 && rancher.mining.carried(Items.LEATHER) == 1,
              "Rancher did not recover actual drops: " + rancher.diagnostic());
          h.assertTrue(
              rancher.position().distanceToSqr(start) > 1
                  && drops.stream().allMatch(net.minecraft.world.entity.Entity::isRemoved),
              "Collection was remote or duplicated a drop");
          rancher.setNoAi(true);
        });
  }

  @GameTest(template = "empty", timeoutTicks = 2500)
  public static void forestry_clearing_remains_functional_after_expansion(GameTestHelper h) {
    TimberGameTests.lumberton_clears_fall_obstacles_and_finishes_tree(h);
  }

  @GameTest(template = "empty", timeoutTicks = 2400)
  public static void netherite_forestry_delivery_remains_functional_after_expansion(
      GameTestHelper h) {
    RedesignGameTests.netherite_axe_fells_processes_and_delivers(h);
  }

  @GameTest(template = "empty", timeoutTicks = 2200)
  public static void guards_spread_patrol_physically_and_restore_site_after_home_recall(
      GameTestHelper h) {
    ServerLevel level = h.getLevel();
    for (int x = 0; x < 64; x++)
      for (int z = 0; z < 64; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
    BlockPos homePos = h.absolutePos(new BlockPos(32, 2, 32));
    BlockPos sitePos = h.absolutePos(new BlockPos(14, 2, 14));
    level.setBlock(homePos, Automatons.PEDESTAL.get().defaultBlockState(), 3);
    level.setBlock(sitePos, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station home = (Station) level.getBlockEntity(homePos),
        site = (Station) level.getBlockEntity(sitePos);
    home.owner = site.owner = UUID.randomUUID();
    site.logisticsHome = home.identity;
    home.registerHome();
    WorksiteGameTests.readyFixture(site, WorksitePurpose.BUILDER);
    List<Lumberton> guards = new ArrayList<>();
    for (int i = 0; i < 2; i++) {
      Lumberton guard = Automatons.GUARDINGTON.get().create(level);
      guard.owner = site.owner;
      guard.homeId = home.identity;
      guard.home = homePos;
      guard.moveTo(Vec3.atBottomCenterOf(sitePos.south(3).east(i * 4)));
      guard.assign(site);
      guard.cargo.setStackInSlot(0, new ItemStack(Luminall.BOTTLE.get()));
      guard.tools.setStackInSlot(0, new ItemStack(Items.IRON_SWORD));
      level.addFreshEntity(guard);
      WorkerIdentity.update(guard, "Deployed");
      guards.add(guard);
    }
    boolean[] spread = {false}, far = {false};
    h.onEachTick(
        () -> {
          if (h.getTick() < 600) {
            spread[0] |= guards.get(0).distanceToSqr(guards.get(1)) > 36;
            far[0] |=
                guards.stream().anyMatch(g -> g.distanceToSqr(Vec3.atCenterOf(homePos)) > 225);
          }
          for (Lumberton guard : guards)
            h.assertTrue(
                guard.guarding.site.equals(site.identity) && !guard.guarding.circuit,
                "Recall replaced saved patrol mode or assignment");
        });
    h.runAfterDelay(
        600,
        () -> {
          h.assertTrue(
              spread[0] && far[0], "Guards did not spread beyond the home recall perimeter");
          home.recall(true);
        });
    h.runAfterDelay(
        1300,
        () -> {
          for (Lumberton guard : guards)
            h.assertTrue(
                guard.distanceToSqr(Vec3.atBottomCenterOf(homePos)) <= 110,
                "Guard failed to return to home perimeter: "
                    + guard.status()
                    + " "
                    + guard.position());
          home.recall(false);
        });
    h.runAfterDelay(
        2100,
        () -> {
          for (Lumberton guard : guards)
            h.assertTrue(
                guard.distanceToSqr(Vec3.atBottomCenterOf(sitePos)) < 150,
                "Guard failed to resume assigned-site patrol: "
                    + guard.status()
                    + " "
                    + guard.position());
          guards.forEach(Lumberton::discard);
          h.succeed();
        });
  }

  @GameTest(template = "mine_test", timeoutTicks = 5000)
  public static void rancher_leads_one_surplus_adult_closes_gate_and_recovers_lead(
      GameTestHelper h) {
    ServerLevel level = h.getLevel();
    BlockPos anchor = h.absolutePos(new BlockPos(12, 40, 10));
    for (int x = 0; x < 42; x++)
      for (int z = 0; z < 42; z++) {
        h.setBlock(new BlockPos(x, 39, z), Blocks.GRASS_BLOCK);
        for (int y = 40; y < 47; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
      }
    level.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) level.getBlockEntity(anchor);
    BlockPos homePos = anchor.west(8);
    level.setBlock(homePos, Automatons.PEDESTAL.get().defaultBlockState(), 3);
    Station home = (Station) level.getBlockEntity(homePos);
    home.owner = site.owner = UUID.randomUUID();
    site.logisticsHome = home.identity;
    home.registerHome();
    WorksiteGameTests.readyFixture(site, WorksitePurpose.RANCH);
    BuildingProject project = site.project();
    project.front = Direction.SOUTH;
    project.approved = true;
    for (var cell : project.template(level).cells) {
      BlockPos pos = project.template(level).world(anchor, project.front, cell.local());
      if (!pos.equals(anchor)) level.setBlock(pos, cell.state(), 2);
      project.completed.add(pos.asLong());
    }
    site.chests.addAll(project.chests(level));
    site.ranch.targets[1] = 2;
    SiteLayout layout = new SiteLayout(project, level);
    List<net.minecraft.world.entity.animal.Cow> cows = new ArrayList<>();
    int[][] places = {{8, 8}, {17, 10}, {17, 13}, {19, 13}};
    for (int i = 0; i < places.length; i++) {
      var cow = net.minecraft.world.entity.EntityType.COW.create(level);
      cow.moveTo(
          Vec3.atBottomCenterOf(layout.logical(new BlockPos(places[i][0], 0, places[i][1]))));
      if (i == 3) cow.setAge(-24000);
      if (i > 0) cow.setNoAi(true);
      cow.setPersistenceRequired();
      level.addFreshEntity(cow);
      cows.add(cow);
    }
    Ranching.stock(site, layout);
    site.ranch.handling = cows.get(0).getUUID();
    Lumberton rancher = Automatons.LUMBERTON.get().create(level);
    rancher.owner = site.owner;
    rancher.homeId = home.identity;
    rancher.home = homePos;
    rancher.assign(site);
    rancher.authorized = true;
    rancher.cargo.setStackInSlot(0, new ItemStack(Items.LEAD));
    rancher.moveTo(Vec3.atBottomCenterOf(layout.logical(new BlockPos(3, 0, 9))));
    level.addFreshEntity(rancher);
    WorkerIdentity.update(rancher, "Deployed");
    boolean[] led = {false}, opened = {false};
    h.runAfterDelay(
        4900,
        () ->
            h.fail(
                "Ranch route stalled: "
                    + rancher.status()
                    + " at "
                    + rancher.position()
                    + "; animal="
                    + cows.get(0).position()
                    + "; lead="
                    + cows.get(0).getLeashHolder()));
    h.onEachTick(
        () -> {
          if (h.getTick() % 200 == 0)
            org.apache.logging.log4j.LogManager.getLogger("au.test")
                .info(
                    "RANCH ROUTE tick={} worker={} status={} cow={} alive={} led={} gate={}"
                        + " adults={} cargo={}",
                    h.getTick(),
                    rancher.position(),
                    rancher.status(),
                    cows.get(0).position(),
                    cows.get(0).isAlive(),
                    cows.get(0).getLeashHolder() == rancher,
                    level.getBlockState(layout.feature("pen_gate")),
                    Ranching.stock(site, layout).size(),
                    rancher.cargo.serializeNBT());
          led[0] |= cows.get(0).getLeashHolder() == rancher;
          var gate = level.getBlockState(layout.feature("pen_gate"));
          opened[0] |= gate.getValue(FenceGateBlock.OPEN);
          if (cows.get(0).isAlive() || rancher.mining.carried(Items.LEAD) == 0) return;
          h.assertTrue(
              led[0] && opened[0] && !gate.getValue(FenceGateBlock.OPEN),
              "Dispatch bypassed lead or gate closure");
          h.assertTrue(
              cows.subList(1, 4).stream().allMatch(net.minecraft.world.entity.LivingEntity::isAlive)
                  && cows.get(3).isBaby(),
              "Dispatch harmed breeding pair or baby");
          int leads = rancher.mining.carried(Items.LEAD);
          for (var drop :
              level.getEntitiesOfClass(ItemEntity.class, project.bounds(level).inflate(2)))
            if (drop.getItem().is(Items.LEAD)) leads += drop.getItem().getCount();
          h.assertTrue(leads == 1, "Reusable lead duplicated");
          rancher.discard();
          cows.forEach(net.minecraft.world.entity.Entity::discard);
          WorldData.get(level).buildings.remove(site.identity);
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void profession_change_uses_linked_storage_and_rejects_full_storage_atomically(
      GameTestHelper h) {
    ServerLevel level = h.getLevel();
    BlockPos anchor = h.absolutePos(new BlockPos(5, 1, 5));
    level.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) level.getBlockEntity(anchor);
    site.owner = UUID.randomUUID();
    site.logisticsHome = UUID.randomUUID();
    WorksiteGameTests.readyFixture(site, WorksitePurpose.LUMBER);
    BlockPos pos = anchor.east(6);
    level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 3);
    site.chests.add(pos);
    site.storageComplete = true;
    var chest = Storage.handler(level, pos, site);
    for (int i = 0; i < chest.getSlots(); i++)
      chest.insertItem(i, new ItemStack(Items.STONE, 64), false);
    Lumberton worker = Automatons.LUMBERTON.get().create(level);
    worker.owner = site.owner;
    worker.homeId = site.logisticsHome;
    worker.home = anchor.south(8);
    worker.assign(site);
    worker.setNoAi(true);
    worker.setHealth(9);
    worker.operating(123456);
    ItemStack axe = new ItemStack(Items.DIAMOND_AXE);
    axe.setHoverName(net.minecraft.network.chat.Component.literal("Kept axe"));
    axe.setDamageValue(31);
    axe.enchant(Enchantments.UNBREAKING, 2);
    worker.tools.setStackInSlot(0, axe);
    for (int i = 0; i < worker.cargo.getSlots(); i++)
      worker.cargo.setStackInSlot(i, new ItemStack(Items.COBBLESTONE, 64));
    h.assertTrue(
        !worker.setJob(WorkerJob.MININGTON)
            && worker.job() == WorkerJob.LUMBERTON
            && ItemStack.isSameItemSameTags(worker.tools.getStackInSlot(0), axe)
            && worker.mining.carried(Items.COBBLESTONE) == 576,
        "Full storage partially changed worker");
    chest.extractItem(0, 64, false);
    h.assertTrue(
        worker.setJob(WorkerJob.MININGTON)
            && worker.tools.getStackInSlot(0).isEmpty()
            && ItemStack.isSameItemSameTags(chest.getStackInSlot(0), axe)
            && worker.mining.carried(Items.COBBLESTONE) == 576
            && worker.getHealth() == 9
            && worker.operating() == 123456,
        "Linked-storage reassignment lost inventory or identity state");
    h.succeed();
  }

  @GameTest(template = "mine_test", timeoutTicks = 4000)
  public static void mage_fetches_upper_glass_bottles_ground_fluid_and_returns_stock(
      GameTestHelper h) {
    mageRoute(h, Direction.SOUTH);
  }

  @GameTest(template = "mine_test", timeoutTicks = 4000)
  public static void mage_completes_north_facing_workshop_route(GameTestHelper h) {
    mageRoute(h, Direction.NORTH);
  }

  @GameTest(template = "mine_test", timeoutTicks = 4000)
  public static void mage_completes_east_facing_workshop_route(GameTestHelper h) {
    mageRoute(h, Direction.EAST);
  }

  @GameTest(template = "mine_test", timeoutTicks = 4000)
  public static void mage_completes_west_facing_workshop_route(GameTestHelper h) {
    mageRoute(h, Direction.WEST);
  }

  private static void mageRoute(GameTestHelper h, Direction front) {
    ServerLevel level = h.getLevel();
    BlockPos anchor = h.absolutePos(new BlockPos(32, 40, 32));
    for (int x = 0; x < 64; x++)
      for (int z = 0; z < 64; z++) {
        for (int y = 40; y < 51; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
        h.setBlock(new BlockPos(x, 39, z), Blocks.STONE);
      }
    level.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) level.getBlockEntity(anchor);
    BlockPos homePos = anchor.west(29).north(29);
    level.setBlock(homePos, Automatons.PEDESTAL.get().defaultBlockState(), 3);
    Station home = (Station) level.getBlockEntity(homePos);
    site.owner = home.owner = UUID.randomUUID();
    site.logisticsHome = home.identity;
    home.registerHome();
    WorksiteGameTests.readyFixture(site, WorksitePurpose.LUMINA);
    BuildingProject project = site.project();
    project.front = front;
    project.approved = true;
    for (var cell : project.template(level).cells) {
      BlockPos pos = project.template(level).world(anchor, project.front, cell.local());
      if (!pos.equals(anchor))
        level.setBlock(pos, cell.state().rotate(project.template(level).rotationFor(front)), 2);
      project.completed.add(pos.asLong());
    }
    SiteLayout layout = new SiteLayout(project, level);
    site.chests.addAll(project.chests(level));
    var stock = Storage.handler(level, site.chests.iterator().next(), site);
    h.assertTrue(stock != null, "Upper workshop chest inaccessible");
    stock.insertItem(0, new ItemStack(Items.GLASS_BOTTLE, 4), false);
    BlockPos collector = layout.collectors().get(0);
    LuminallTankBlockEntity source = (LuminallTankBlockEntity) level.getBlockEntity(collector);
    source.tank.fill(
        new net.minecraftforge.fluids.FluidStack(Luminall.SOURCE.get(), 1000),
        net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
    Lumberton mage = Automatons.LUMBERTON.get().create(level);
    mage.owner = site.owner;
    mage.homeId = home.identity;
    mage.home = homePos;
    mage.assign(site);
    mage.authorized = true;
    mage.serviceReserve(400000);
    mage.moveTo(Vec3.atBottomCenterOf(layout.feature("healing_position")));
    level.addFreshEntity(mage);
    WorkerIdentity.update(mage, "Deployed");
    boolean[] climbed = {false}, descended = {false};
    h.runAfterDelay(
        3900,
        () ->
            h.fail(
                "Mage route stalled: "
                    + mage.status()
                    + " at "
                    + mage.position()
                    + "; cargo="
                    + mage.cargo.serializeNBT()
                    + "; fluid="
                    + source.tank.getFluidAmount()));
    h.onEachTick(
        () -> {
          if (mage.getY() >= layout.feature("upper_dismount").getY() - .2) climbed[0] = true;
          if (climbed[0]
              && mage.getY() <= anchor.getY() + .2
              && mage.mining.carried(Items.GLASS_BOTTLE) > 0) descended[0] = true;
          int stored = 0;
          for (BlockPos pos : site.chests) {
            var chest = Storage.handler(level, pos, site);
            if (chest == null) continue;
            for (int i = 0; i < chest.getSlots(); i++)
              if (WorkerEnergy.fullBottle(chest.getStackInSlot(i))) stored++;
          }
          if (stored == 0) return;
          h.assertTrue(climbed[0] && descended[0], "Bottles bypassed physical ladder travel");
          h.assertTrue(source.tank.getFluidAmount() <= 500, "Bottling generated free fluid");
          mage.discard();
          WorldData.get(level).buildings.remove(site.identity);
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void quarry_uses_supplied_footprint_external_shaft_and_persistent_partial_cells(
      GameTestHelper h) {
    for (Direction front : Direction.Plane.HORIZONTAL) {
      BuildingProject project = new BuildingProject();
      project.purpose = WorksitePurpose.QUARRY;
      project.anchor = h.absolutePos(new BlockPos(10, 8, 10));
      project.front = front;
      QuarryPlan q = QuarryPlan.create(h.getLevel(), project);
      MinePlan mine = new MinePlan();
      mine.quarry = q;
      mine.entrance = new SiteLayout(project, h.getLevel()).shaft();
      mine.forward = front;
      mine.shaftDepth = 1;
      Set<BlockPos> cells = new HashSet<>();
      for (int i = 0; i < 225; i++) {
        var cell = q.cell(mine, i);
        h.assertTrue(q.contains(cell), "Quarry escaped authored footprint");
        cells.add(cell);
      }
      h.assertTrue(
          cells.size() == 225
              && !q.contains(mine.entrance)
              && !q.contains(mine.entrance.relative(front.getOpposite())),
          "Shaft or backing is part of excavation");
      h.assertTrue(
          q.bottomY == h.getLevel().getMinBuildHeight(), "Default bottom is not dimension-aware");
      q.finish(0, false);
      q.finish(17, true);
      var loaded = MinePlan.load(mine.save());
      h.assertTrue(
          loaded.quarry.done.cardinality() == 2
              && loaded.quarry.unbreakable.get(17)
              && !loaded.quarry.complete,
          "Partial quarry incorrectly completed or lost its progress on reload");
      h.assertTrue(
          !QuarryPlan.FILLERS.contains(Items.DIAMOND_BLOCK)
              && !QuarryPlan.FILLERS.contains(Items.IRON_ORE)
              && !QuarryPlan.FILLERS.contains(Items.SAND),
          "Unsafe or valuable filler accepted");
    }
    h.succeed();
  }

  @GameTest(template = "mine_test", timeoutTicks = 18000)
  public static void quarry_worker_plugs_liquids_lights_two_layers_unloads_and_returns_to_shed(
      GameTestHelper h) {
    var level = h.getLevel();
    for (int x = 2; x <= 32; x++)
      for (int z = 0; z <= 34; z++)
        for (int y = 6; y <= 11; y++) h.setBlock(new BlockPos(x, y, z), Blocks.STONE);
    BlockPos homePos = h.absolutePos(new BlockPos(5, 12, 5)),
        sitePos = h.absolutePos(new BlockPos(20, 12, 5));
    level.setBlock(homePos, Automatons.PEDESTAL.get().defaultBlockState(), 3);
    Station home = (Station) level.getBlockEntity(homePos);
    home.owner = UUID.randomUUID();
    home.registerHome();
    level.setBlock(sitePos, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) level.getBlockEntity(sitePos);
    site.owner = home.owner;
    site.logisticsHome = home.identity;
    WorksiteGameTests.readyFixture(site, WorksitePurpose.QUARRY);
    var project = site.project();
    project.front = Direction.SOUTH;
    var template = project.template(level);
    for (var cell : template.cells) {
      BlockPos p = template.world(project.anchor, project.front, cell.local());
      if (!p.equals(sitePos))
        level.setBlock(p, cell.state().rotate(template.rotationFor(project.front)), 2);
      project.completed.add(p.asLong());
    }
    var layout = new SiteLayout(project, level);
    BlockPos shaft = layout.shaft();
    site.quarryBottom = shaft.getY() - 2;
    var geometry = QuarryPlan.create(level, project);
    var geometryMine = new MinePlan();
    geometryMine.entrance = shaft;
    geometryMine.forward = project.front;
    BlockPos water = geometry.cell(geometryMine, 4), lava = geometry.cell(geometryMine, 150);
    level.setBlock(water, Blocks.WATER.defaultBlockState(), 2);
    level.setBlock(lava, Blocks.LAVA.defaultBlockState(), 2);
    site.chests.addAll(project.chests(level));
    site.storageComplete = true;
    Lumberton w = Automatons.LUMBERTON.get().create(level);
    w.owner = home.owner;
    w.home = homePos;
    w.homeId = home.identity;
    w.homeDimension = level.dimension().location().toString();
    w.moveTo(Vec3.atBottomCenterOf(shaft.north(2)));
    level.addFreshEntity(w);
    w.assign(site);
    w.tools.setStackInSlot(0, new ItemStack(Items.DIAMOND_PICKAXE));
    w.tools.getStackInSlot(0).enchant(Enchantments.BLOCK_EFFICIENCY, 5);
    w.cargo.setStackInSlot(0, new ItemStack(Items.TORCH, 64));
    w.cargo.setStackInSlot(1, new ItemStack(Items.LADDER, 4));
    w.cargo.setStackInSlot(2, new ItemStack(Items.COBBLESTONE, 32));
    boolean[] plugged = {false, false};
    int[] previousFiller = {32};
    h.onEachTick(
        () -> {
          MinePlan mine = site.mine;
          if (mine == null || mine.quarry == null) return;
          for (int i = 0; i < 2; i++)
            if (!plugged[i] && level.getBlockState(i == 0 ? water : lava).is(Blocks.COBBLESTONE)) {
              h.assertTrue(
                  w.mining.carried(Items.COBBLESTONE) == previousFiller[0] - 1,
                  "Fluid plug did not consume exactly one real block");
              plugged[i] = true;
            }
          previousFiller[0] = w.mining.carried(Items.COBBLESTONE);
          if (mine.paused) h.fail("Quarry paused: " + mine.reason + " " + w.mining.diagnostic());
          if (mine.quarry.complete && w.getY() >= shaft.getY() - .2 && !w.mining.hasOutput()) {
            h.assertTrue(
                mine.quarry.layer == 2
                    && plugged[0]
                    && plugged[1]
                    && mine.torches.size() > 0
                    && w.tools.getStackInSlot(0).getDamageValue() > 0,
                "Layer or liquid was skipped or was not lit with real tools");
            for (int i = 0; i < 225; i++) {
              BlockPos cell = mine.quarry.cell(mine, i).above();
              h.assertTrue(
                  !level.getBlockState(cell).is(Blocks.STONE)
                      && level.getBlockState(cell.below()).is(Blocks.STONE),
                  "Excavation left a cell or crossed selected bottom Y");
            }
            h.assertTrue(
                !mine.quarry.contains(w.blockPosition()), "Worker exited onto the open pit");
            w.discard();
            h.succeed();
          }
          if (h.getTick() == 17500)
            h.fail(
                w.mining.diagnostic()
                    + " stage="
                    + mine.stage
                    + " progress="
                    + mine.quarry.done.cardinality()
                    + " layer="
                    + mine.quarry.layer
                    + " reason="
                    + mine.reason);
        });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void quarry_claims_recover_and_legacy_void_pauses_resume(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos anchor = h.absolutePos(new BlockPos(1, 1, 1));
    level.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) level.getBlockEntity(anchor);
    site.owner = UUID.randomUUID();
    site.purpose = WorksitePurpose.QUARRY;
    BuildingProject project = new BuildingProject();
    project.anchor = anchor;
    project.purpose = WorksitePurpose.QUARRY;
    project.front = Direction.SOUTH;
    MinePlan mine = new MinePlan();
    mine.entrance = new SiteLayout(project, level).shaft();
    mine.forward = project.front;
    mine.quarry = QuarryPlan.create(level, project);
    site.mine = mine;
    QuarryPlan q = mine.quarry;
    Lumberton first = Automatons.LUMBERTON.get().create(level),
        second = Automatons.LUMBERTON.get().create(level);
    for (Lumberton worker : List.of(first, second)) {
      worker.owner = site.owner;
      worker.setNoAi(true);
      worker.moveTo(Vec3.atBottomCenterOf(anchor.above()));
      level.addFreshEntity(worker);
      site.workers.add(worker.getUUID());
    }
    int a = q.claim(first, site), b = q.claim(second, site);
    h.assertTrue(
        a >= 0 && b >= 0 && a != b && q.done.isEmpty(),
        "Claims overlapped or waiting marked a cell complete");
    first.discard();
    q.release(second.getUUID());
    h.assertTrue(q.claim(second, site) == a, "Dead worker retained a quarry cell");
    BlockPos cell = q.cell(mine, a);
    for (BlockPos p : BlockPos.betweenClosed(cell.offset(-2, -4, -2), cell.offset(2, 2, 2)))
      level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
    for (int depth = 1; depth <= 3; depth++)
      level.setBlock(cell.below(depth), Blocks.AIR.defaultBlockState(), 2);
    mine.paused = true;
    mine.reason = "Void detected at " + cell.toShortString();
    MinePlan restored = MinePlan.load(mine.save());
    h.assertTrue(
        !restored.paused && restored.quarry.done.isEmpty(),
        "Legacy air pause did not resume the unfinished cell");
    second.discard();
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void strip_geometry_matches_supplied_blueprint_at_every_rotation_and_level(
      GameTestHelper h) {
    var level = h.getLevel();
    for (Direction facing : Direction.Plane.HORIZONTAL) {
      MinePlan mine = new MinePlan();
      mine.strip = new StripMine();
      mine.entrance = h.absolutePos(new BlockPos(12, 35, 12));
      mine.forward = facing;
      StripMine plan = mine.strip;
      var shapes = plan.shapes(level);
      for (int i = 0; i < 20; i++) {
        var shape = shapes.get(i);
        h.assertTrue(
            shape.length() == (i < 4 ? 24 : 25)
                && Math.abs(shape.lastX()) == 26
                && shape.z() == 1 + 3 * (i / 2),
            "Incorrect supplied branch " + i);
      }
      for (int floor = 0; floor < 3; floor++) {
        var template = plan.blueprint(level);
        for (var cell : template.cells) {
          BlockPos logical =
              cell.local().offset(BuildingTemplate.point(template.metadata.get("logical_min")));
          h.assertTrue(
              plan.at(mine, logical.getX(), logical.getY(), logical.getZ())
                  .equals(template.world(mine.ladder(plan.depth()), facing, cell.local())),
              "Blueprint and runtime transforms differ");
        }
        h.assertTrue(
            plan.chests(mine).size() == 8 && new HashSet<>(plan.chests(mine)).size() == 8,
            "Landing lost a chest tier");
        h.assertTrue(
            plan.at(mine, 0, 0, 0).getY() == mine.entrance.getY() - 20 - floor * 4,
            "Level depth or offset drifted");
        h.assertTrue(
            !plan.planned(mine, plan.at(mine, 27, 0, 1))
                && !plan.planned(mine, plan.at(mine, 4, 0, 2)),
            "Mining includes unlisted ore or separator rows");
        plan.current().corridor = 150;
        plan.current().branches.get(0).cell = 17;
        plan.current().branches.get(1).stopped = "Water or lava";
        if (floor < 2) plan.floors.add(new StripMine.Floor());
      }
      MinePlan loaded = MinePlan.load(mine.save());
      h.assertTrue(
          loaded.shaftDepth == 28
              && loaded.strip.floors.size() == 3
              && loaded.strip.floors.get(0).branches.get(0).cell == 17
              && loaded.strip.floors.get(1).branches.get(1).stopped.equals("Water or lava"),
          "Reload lost depth, partial progress or hazard reason");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void strip_claims_are_exclusive_and_hazards_never_complete_waiting_passages(
      GameTestHelper h) {
    var level = h.getLevel();
    BlockPos anchor = h.absolutePos(new BlockPos(8, 2, 8));
    level.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station s = (Station) level.getBlockEntity(anchor);
    s.owner = UUID.randomUUID();
    s.purpose = WorksitePurpose.MINE;
    s.mine = new MinePlan();
    s.mine.strip = new StripMine();
    s.mine.entrance = anchor.above(20);
    s.mine.forward = Direction.SOUTH;
    Lumberton a = Automatons.LUMBERTON.get().create(level),
        b = Automatons.LUMBERTON.get().create(level);
    for (Lumberton w : List.of(a, b)) {
      w.owner = s.owner;
      w.setNoAi(true);
      w.moveTo(Vec3.atBottomCenterOf(anchor.east(3)));
      level.addFreshEntity(w);
      w.assign(s);
    }
    StripMine plan = s.mine.strip;
    int first = plan.claim(a, s), second = plan.claim(b, s);
    h.assertTrue(first != second && first >= 0 && second >= 0, "Two miners share a passage");
    plan.current().branches.get(first).cell = 7;
    h.assertTrue(
        plan.claim(a, s) == first && plan.current().branches.get(first).cell == 7,
        "Returning miner lost its progress");
    BlockPos target = anchor.east(5);
    for (BlockPos p : BlockPos.betweenClosed(target.offset(-1, -1, -1), target.offset(1, 1, 1)))
      level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
    h.assertTrue(
        plan.opening(level, s.mine, target, true).isEmpty(), "Solid rock mistaken for cave");
    level.setBlock(target.east(), Blocks.WATER.defaultBlockState(), 2);
    h.assertTrue(
        plan.opening(level, s.mine, target, true).equals("Water or lava"),
        "Liquid did not terminate branch planning");
    level.setBlock(target.east(), Blocks.AIR.defaultBlockState(), 2);
    h.assertTrue(
        plan.opening(level, s.mine, target, false).equals("Cave opening"), "New cave not reported");
    plan.acknowledge();
    h.assertTrue(
        plan.opening(level, s.mine, target, false).isEmpty(), "Acknowledged opening retriggered");
    level.setBlock(target.west(), Blocks.AIR.defaultBlockState(), 2);
    h.assertTrue(
        plan.opening(level, s.mine, target, false).equals("Cave opening"),
        "Acknowledgement hid a new cave");
    h.assertTrue(
        !plan.floorDone(level) && plan.current().branches.get(first).cell == 7,
        "Planning or waiting completed a passage");
    a.unassign();
    plan.release(a.getUUID());
    b.discard();
    a.discard();
    h.succeed();
  }

  @GameTest(template = "mine_test", timeoutTicks = 5000)
  public static void strip_miner_builds_four_double_chests_from_real_stock_and_opens_center(
      GameTestHelper h) {
    var rig = MiningGameTests.rig(h, true, 20);
    var w = rig.worker();
    var mine = rig.totem().mine;
    mine.strip = new StripMine();
    mine.stage = MinePlan.Stage.CHAMBER;
    mine.depotRequired = true;
    mine.depotBuilt = false;
    mine.construction = 0;
    // The reusable fixture already excavated a three-high chamber. Its known air belongs
    // in the journal, otherwise it correctly looks like an unacknowledged natural cave.
    for (int x = -1; x <= 1; x++)
      for (int z = 0; z <= 2; z++)
        for (int y = 0; y <= 2; y++) {
          BlockPos p = mine.at(x, -20 + y, z);
          if (h.getLevel().getBlockState(p).isAir()) mine.passage.add(p.asLong());
        }
    w.cargo.setStackInSlot(0, new ItemStack(Items.CHEST, 8));
    w.cargo.setStackInSlot(1, new ItemStack(Items.TORCH, 64));
    w.cargo.setStackInSlot(2, new ItemStack(Items.COBBLESTONE, 32));
    w.tools.getStackInSlot(0).enchant(Enchantments.BLOCK_EFFICIENCY, 5);
    h.onEachTick(
        () -> {
          if (mine.paused)
            h.fail("Strip construction paused: " + mine.reason + " " + w.mining.diagnostic());
          if (mine.depotBuilt && mine.strip.current().corridor >= 6) {
            Set<BlockPos> canonical = new HashSet<>();
            for (BlockPos chest : mine.depotPositions()) {
              var inventory = Storage.depotHandler(h.getLevel(), chest, mine);
              h.assertTrue(
                  inventory != null && inventory.getSlots() == 54,
                  "Chest tiers did not form accessible double chests");
              canonical.add(Storage.canonical(h.getLevel(), chest));
            }
            h.assertTrue(
                canonical.size() == 4
                    && w.mining.carried(Items.CHEST) == 0
                    && w.tools.getStackInSlot(0).getDamageValue() > 0,
                "Storage or excavation was free");
            h.assertTrue(
                h.getLevel().getBlockState(mine.strip.at(mine, 2, 0, 5)).is(Blocks.STONE),
                "Center corridor widened beyond three");
            w.discard();
            h.succeed();
          }
          if (h.getTick() == 4800)
            h.fail(
                w.mining.diagnostic()
                    + " construction="
                    + mine.construction
                    + " stage="
                    + mine.stage
                    + " reason="
                    + mine.reason);
        });
  }

  @GameTest(template = "mine_test", timeoutTicks = 12000)
  public static void strip_miner_unloads_returns_to_its_branch_and_builds_next_level_four_below(
      GameTestHelper h) {
    var rig = MiningGameTests.rig(h, true, 20);
    var mine = rig.totem().mine;
    var w = rig.worker();
    mine.strip = new StripMine();
    mine.stage = MinePlan.Stage.CHAMBER;
    mine.depotRequired = true;
    mine.depotBuilt = false;
    mine.construction = 0;
    for (int x = -1; x <= 1; x++)
      for (int z = 0; z <= 2; z++)
        for (int y = 0; y <= 2; y++) {
          BlockPos p = mine.at(x, -20 + y, z);
          if (h.getLevel().getBlockState(p).isAir()) mine.passage.add(p.asLong());
        }
    // Resume an existing level with nineteen recorded geological terminations.
    for (int i = 1; i < 20; i++)
      mine.strip.current().branches.get(i).stopped = "Previously recorded cave opening";
    for (int x = -27; x <= -3; x++)
      for (int z = 0; z <= 2; z++)
        for (int y = -1; y <= 2; y++)
          h.getLevel().setBlock(mine.strip.at(mine, x, y, z), Blocks.STONE.defaultBlockState(), 2);
    w.cargo.setStackInSlot(0, new ItemStack(Items.CHEST, 8));
    w.cargo.setStackInSlot(1, new ItemStack(Items.TORCH, 64));
    w.tools.getStackInSlot(0).enchant(Enchantments.BLOCK_EFFICIENCY, 5);
    rig.chest().setItem(8, new ItemStack(Items.CHEST, 8));
    int[] progress = {-1};
    boolean[] resumed = {false};
    List<BlockPos> firstChests = mine.strip.chests(mine);
    h.onEachTick(
        () -> {
          if (mine.paused)
            h.fail("Repeat mine paused: " + mine.reason + " " + w.mining.diagnostic());
          var first = mine.strip.floors.get(0).branches.get(0);
          if (progress[0] < 0 && first.cell >= 12 && mine.strip.floors.size() == 1) {
            progress[0] = first.cell;
            for (int i = 0; i < w.cargo.getSlots(); i++)
              if (!w.cargo.getStackInSlot(i).is(Items.TORCH)
                  && !w.cargo.getStackInSlot(i).is(Luminall.BOTTLE.get()))
                w.cargo.setStackInSlot(i, new ItemStack(Items.COBBLESTONE, 64));
          }
          if (progress[0] >= 0 && first.cell > progress[0] + 2) resumed[0] = true;
          if (mine.strip.floors.size() == 2 && mine.depotBuilt) {
            h.assertTrue(
                resumed[0] && first.cell == 48 && first.stopped.isEmpty(),
                "Miner did not finish its saved 24-block branch after unloading");
            h.assertTrue(
                mine.shaftDepth == 24
                    && mine.strip.at(mine, 0, 0, 0).getY() == mine.entrance.getY() - 24,
                "Repeated landing drifted or descended by the wrong interval");
            h.assertTrue(
                mine.placedChests.size() == 16
                    && firstChests.stream()
                        .allMatch(p -> Storage.depotHandler(h.getLevel(), p, mine) != null),
                "First level storage was lost on extension");
            h.assertTrue(
                rig.chest().getItem(8).isEmpty() && rig.chest().getItem(3).getCount() == 16,
                "Repeat landing did not consume eight chests and four ladders");
            w.discard();
            h.succeed();
          }
          if (h.getTick() == 11500)
            h.fail(
                w.mining.diagnostic()
                    + " entrance="
                    + mine.entrance
                    + " local="
                    + mine.strip.local(mine, w.blockPosition())
                    + " move="
                    + w.getMoveControl().getWantedX()
                    + ","
                    + w.getMoveControl().getWantedY()
                    + ","
                    + w.getMoveControl().getWantedZ()
                    + " stage="
                    + mine.stage
                    + " construction="
                    + mine.construction
                    + " corridor="
                    + mine.strip.current().corridor
                    + " first="
                    + first.cell);
        });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void unassigning_rancher_releases_handling_and_returns_one_real_lead(
      GameTestHelper h) {
    var level = h.getLevel();
    BlockPos pos = h.absolutePos(new BlockPos(5, 2, 5));
    level.setBlock(pos, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) level.getBlockEntity(pos);
    site.owner = UUID.randomUUID();
    site.purpose = WorksitePurpose.RANCH;
    Lumberton worker = Automatons.LUMBERTON.get().create(level);
    worker.owner = site.owner;
    worker.homeId = UUID.randomUUID();
    worker.setNoAi(true);
    worker.assign(site);
    worker.moveTo(Vec3.atBottomCenterOf(pos.south()));
    level.addFreshEntity(worker);
    var cow = net.minecraft.world.entity.EntityType.COW.create(level);
    cow.moveTo(worker.position().add(1, 0, 0));
    cow.setNoAi(true);
    level.addFreshEntity(cow);
    AnimalTasks.register(cow, site);
    AnimalTasks.claim(cow, worker, "Cull");
    cow.setLeashedTo(worker, false);
    site.ranch.handling = cow.getUUID();
    CompoundTag lease = new CompoundTag();
    lease.putUUID("Animal", cow.getUUID());
    lease.putLong("Site", pos.asLong());
    worker.ranching.load(lease);
    WorldEvents.leave(new net.minecraftforge.event.entity.EntityLeaveLevelEvent(worker, level));
    h.assertTrue(
        cow.getLeashHolder() == worker
            && site.ranch.handling.equals(cow.getUUID())
            && worker.ranching.save().getUUID("Animal").equals(cow.getUUID()),
        "Tracking unload destroyed the persisted handling route or spawned its lead early");
    worker.unassign();
    worker.ranching.release();
    h.assertTrue(
        site.ranch.handling == null && !cow.isLeashed() && AnimalTasks.managed(cow),
        "Unassignment retained a handling claim or removed livestock protection");
    int leads =
        level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(4)).stream()
            .filter(e -> e.getItem().is(Items.LEAD))
            .mapToInt(e -> e.getItem().getCount())
            .sum();
    h.assertTrue(leads == 1, "Repeated handling release duplicated or lost the lead");
    cow.discard();
    worker.discard();
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void configured_totems_reject_old_profession_actions(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos anchor = h.absolutePos(new BlockPos(8, 2, 8));
    level.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) level.getBlockEntity(anchor);
    var player =
        net.minecraftforge.common.util.FakePlayerFactory.get(
            level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "MenuOwner"));
    player.setPos(Vec3.atCenterOf(anchor));
    site.owner = player.getUUID();
    BlockPos marker = anchor.east();
    level.setBlock(marker, Blocks.CHEST.defaultBlockState(), 3);
    var chest =
        (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(marker);
    chest.setItem(0, new ItemStack(Items.DIAMOND, 7));
    WorkMenu menu = new WorkMenu(51, player.getInventory(), site, null);
    player.containerMenu = menu;
    var buildings = WorldData.get(level).buildings;
    menu.clickMenuButton(player, 160 + WorksitePurpose.FARM.ordinal());
    h.assertTrue(site.purpose == WorksitePurpose.FARM && site.project() != null,
        "A new Totem could not select its first building");
    buildings.remove(site.identity);
    WorldData.get(level).farms.remove(site.identity);
    for (WorksitePurpose purpose : WorksitePurpose.values()) {
      if (purpose == WorksitePurpose.UNCONFIGURED) continue;
      WorksiteGameTests.readyFixture(site, purpose);
      BuildingProject original = site.project();
      WorksitePurpose other = purpose == WorksitePurpose.FARM ? WorksitePurpose.MINE : WorksitePurpose.FARM;
      for (boolean ready : List.of(false, true)) {
        original.ready = ready;
        WorkActions.handle(player, new WorkActions.Action(51, "change", Integer.toString(other.ordinal())));
        WorkActions.handle(player, new WorkActions.Action(51, "confirm", ""));
        WorkActions.handle(player, new WorkActions.Action(51, "cancel", ""));
        h.assertTrue(!menu.clickMenuButton(player, 160 + other.ordinal())
                && !menu.clickMenuButton(player, 60 + other.ordinal()),
            "Configured Totem accepted a building selection: " + purpose);
        h.assertTrue(site.purpose == purpose && site.project() == original
                && original.purpose == purpose && original.ready == ready && !original.paused,
            "A retired action changed the " + purpose + " project");
      }
      buildings.remove(site.identity);
      h.assertTrue(!site.configure(other) && !menu.clickMenuButton(player, 60 + other.ordinal())
              && site.purpose == purpose && site.project() == null,
          "Missing project allowed the saved Totem to change from " + purpose);
    }
    h.assertTrue(level.getBlockEntity(marker) == chest && chest.getItem(0).is(Items.DIAMOND)
            && chest.getItem(0).getCount() == 7, "Retired action changed the worksite chest");
    WorksiteGameTests.readyFixture(site, WorksitePurpose.HOUSE);
    var house = site.project();
    h.assertTrue(menu.describe().getString("Name").equals("House"), "Missing default building name");
    WorkActions.handle(player, new WorkActions.Action(50, "name", "Wrong menu"));
    h.assertTrue(house.customName.isEmpty(), "Stale menu packet renamed the building");
    WorkActions.handle(player, new WorkActions.Action(51, "name", "Bilal's House"));
    h.assertTrue(menu.describe().getString("Name").equals("Bilal's House")
            && BuildingProject.load(house.save()).displayName().equals("Bilal's House")
            && site.saveWithoutMetadata().getString("CustomName").isEmpty(),
        "The name must persist on the building");
    h.assertTrue(!menu.clickMenuButton(player, 240) && !site.recalled, "House accepted Pause Work");
    site.owner = UUID.randomUUID();
    WorkActions.handle(player, new WorkActions.Action(51, "name", "Foreign name"));
    h.assertTrue(house.customName.equals("Bilal's House"), "Foreign owner changed building name");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void crafting_returns_containers_and_refuses_partial_commits_or_named_ingredients(
      GameTestHelper h) {
    var level = h.getLevel();
    var cargo = new net.minecraftforge.items.ItemStackHandler(9);
    for (int i = 0; i < 3; i++) cargo.setStackInSlot(i, new ItemStack(Items.MILK_BUCKET));
    cargo.setStackInSlot(3, new ItemStack(Items.SUGAR, 2));
    cargo.setStackInSlot(4, new ItemStack(Items.EGG));
    cargo.setStackInSlot(5, new ItemStack(Items.WHEAT, 3));
    var cake = CraftingPlan.next(level, Items.CAKE, CraftingPlan.contents(cargo));
    h.assertTrue(
        cake.step() != null
            && cake.step().output().is(Items.CAKE)
            && CraftingPlan.craft(level, cargo, cake.step()),
        "Available cake recipe did not commit");
    h.assertTrue(
        CraftingPlan.contents(cargo).stream()
                    .filter(s -> s.is(Items.BUCKET))
                    .mapToInt(ItemStack::getCount)
                    .sum()
                == 3
            && CraftingPlan.contents(cargo).stream()
                    .filter(s -> s.is(Items.CAKE))
                    .mapToInt(ItemStack::getCount)
                    .sum()
                == 1,
        "Craft lost bucket remainders or duplicated cake");
    for (int i = 0; i < 9; i++) cargo.setStackInSlot(i, new ItemStack(Items.COBBLESTONE, 64));
    cargo.setStackInSlot(0, new ItemStack(Items.HONEY_BOTTLE));
    var sugar = CraftingPlan.next(level, Items.SUGAR, CraftingPlan.contents(cargo));
    CompoundTag before = cargo.serializeNBT();
    h.assertTrue(
        sugar.step() != null
            && !CraftingPlan.craft(level, cargo, sugar.step())
            && before.equals(cargo.serializeNBT()),
        "Blocked glass remainder consumed an ingredient or produced output");
    ItemStack named = new ItemStack(Items.OAK_LOG);
    named.setHoverName(net.minecraft.network.chat.Component.literal("Keep this log"));
    h.assertTrue(
        CraftingPlan.next(level, Items.OAK_PLANKS, List.of(named)).step() == null,
        "Generic recipe consumed a named ingredient");
    h.assertTrue(
        CraftingPlan.next(level, Items.OAK_PLANKS, List.of(named, new ItemStack(Items.OAK_LOG)))
                .step()
            != null,
        "Ordinary alternative to named stock was ignored");
    var dependency =
        CraftingPlan.next(
            level,
            Items.IRON_PICKAXE,
            List.of(new ItemStack(Items.RAW_IRON, 3), new ItemStack(Items.STICK, 2)));
    h.assertTrue(
        dependency.step() != null
            && dependency.step().cooking()
            && dependency.held().getOrDefault(Items.IRON_INGOT, 0) == 3,
        "Dependency failed to preserve the final tool's iron reserve");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 1800)
  public static void workshop_processes_real_ore_fuel_and_sticks_into_one_tool(GameTestHelper h) {
    workshop(h, 1);
  }

  @GameTest(template = "empty", timeoutTicks = 1800)
  public static void two_crafters_share_an_order_without_producing_a_second_tool(GameTestHelper h) {
    workshop(h, 2);
  }

  @GameTest(template = "empty", timeoutTicks = 3000)
  public static void crafter_fetches_remote_stock_uses_bucket_fuel_and_delivers_without_courier(
      GameTestHelper h) {
    workshop(h, 1, true);
  }

  private static void workshop(GameTestHelper h, int workers) {
    workshop(h, workers, false);
  }

  private static void workshop(GameTestHelper h, int workers, boolean deliver) {
    var level = h.getLevel();
    BlockPos anchor = h.absolutePos(new BlockPos(12, 3, 10));
    for (int x = 0; x < 30; x++)
      for (int z = 0; z < 25; z++) h.setBlock(new BlockPos(x, 2, z), Blocks.STONE);
    level.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) level.getBlockEntity(anchor);
    BlockPos homePos = anchor.west(7);
    level.setBlock(homePos, Automatons.PEDESTAL.get().defaultBlockState(), 3);
    Station home = (Station) level.getBlockEntity(homePos);
    site.owner = home.owner = UUID.randomUUID();
    site.logisticsHome = home.identity;
    site.purpose = WorksitePurpose.CRAFT;
    home.registerHome();
    BuildingProject project = new BuildingProject();
    project.owner = site.owner;
    project.home = home.identity;
    project.totem = site.identity;
    project.purpose = WorksitePurpose.CRAFT;
    project.anchor = anchor;
    project.front = Direction.SOUTH;
    project.approved = project.ready = true;
    WorldData.get(level).buildings.put(site.identity, project);
    for (var cell : project.template(level).cells) {
      BlockPos pos = project.template(level).world(anchor, project.front, cell.local());
      if (!pos.equals(anchor)) level.setBlock(pos, cell.state(), 2);
      project.completed.add(pos.asLong());
    }
    site.chests.addAll(project.chests(level));
    if (!deliver) site.craftOrders.put(Items.IRON_PICKAXE, 1);
    Station source = site;
    Lumberton recipient = Automatons.LUMBERTON.get().create(level);
    if (deliver) {
      BlockPos sourcePos = h.absolutePos(new BlockPos(2, 3, 4));
      level.setBlock(sourcePos, Automatons.TOTEM.get().defaultBlockState(), 3);
      source = (Station) level.getBlockEntity(sourcePos);
      source.owner = site.owner;
      source.logisticsHome = home.identity;
      WorksiteGameTests.readyFixture(source, WorksitePurpose.HUNT);
      BlockPos chest = sourcePos.south(3);
      level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
      source.chests.add(chest);
      source.storageComplete = true;
      BlockPos targetPos = h.absolutePos(new BlockPos(27, 3, 21));
      level.setBlock(targetPos, Automatons.TOTEM.get().defaultBlockState(), 3);
      Station target = (Station) level.getBlockEntity(targetPos);
      target.owner = site.owner;
      target.logisticsHome = home.identity;
      WorksiteGameTests.readyFixture(target, WorksitePurpose.MINE);
      recipient.owner = site.owner;
      recipient.homeId = home.identity;
      recipient.home = homePos;
      recipient.assign(target);
      recipient.setNoAi(true);
      recipient.authorized = true;
      recipient.cargo.setStackInSlot(0, new ItemStack(Items.TORCH, 16));
      recipient.cargo.setStackInSlot(1, new ItemStack(Luminall.BOTTLE.get()));
      recipient.moveTo(Vec3.atBottomCenterOf(targetPos.north()));
      level.addFreshEntity(recipient);
      WorkerIdentity.update(recipient, "Deployed");
      LogisticsNetwork.get(recipient).refresh(level);
    }
    var stock = Storage.handler(level, source.chests.iterator().next(), source);
    h.assertTrue(stock != null, "Authored workshop storage unavailable");
    stock.insertItem(0, new ItemStack(Items.RAW_IRON, 3 * workers), false);
    stock.insertItem(1, new ItemStack(deliver ? Items.LAVA_BUCKET : Items.COAL), false);
    stock.insertItem(2, new ItemStack(Items.STICK, 2 * workers), false);
    Lumberton crafter = Automatons.LUMBERTON.get().create(level);
    crafter.owner = site.owner;
    crafter.homeId = home.identity;
    crafter.home = homePos;
    crafter.assign(site);
    crafter.authorized = true;
    crafter.moveTo(
        Vec3.atBottomCenterOf(new SiteLayout(project, level).feature("crafting_table").south()));
    crafter.cargo.setStackInSlot(0, new ItemStack(Luminall.BOTTLE.get()));
    level.addFreshEntity(crafter);
    WorkerIdentity.update(crafter, "Deployed");
    List<Lumberton> crafters = new ArrayList<>(List.of(crafter));
    if (workers == 2) {
      Lumberton peer = Automatons.LUMBERTON.get().create(level);
      peer.owner = site.owner;
      peer.homeId = home.identity;
      peer.home = homePos;
      peer.assign(site);
      peer.authorized = true;
      peer.moveTo(crafter.position().add(1, 0, 0));
      peer.cargo.setStackInSlot(0, new ItemStack(Luminall.BOTTLE.get()));
      level.addFreshEntity(peer);
      WorkerIdentity.update(peer, "Deployed");
      crafters.add(peer);
    }
    Lumberton courier = Automatons.LUMBERTON.get().create(level);
    courier.owner = site.owner;
    courier.homeId = home.identity;
    courier.home = homePos;
    courier.setJob(WorkerJob.RUNNERTON);
    courier.moveTo(Vec3.atBottomCenterOf(homePos.south()));
    courier.setNoAi(true);
    if (!deliver) {
      level.addFreshEntity(courier);
      WorkerIdentity.update(courier, "Deployed");
    }
    boolean[] heated = {false};
    h.runAfterDelay(
        deliver ? 2900 : 1700,
        () ->
            h.fail(
                "Workshop stalled: "
                    + crafter.status()
                    + " at "
                    + crafter.blockPosition()
                    + "; cargo="
                    + crafter.cargo.serializeNBT()
                    + "; requests="
                    + crafter.crafting.requested
                    + "; reserve="
                    + crafter.crafting.held));
    h.onEachTick(
        () -> {
          h.assertTrue(
              deliver || project.bounds(level).inflate(.5).contains(crafter.position()),
              "Crafter left workshop despite a courier");
          for (var cell : project.template(level).cells) {
            BlockPos pos = project.template(level).world(anchor, project.front, cell.local());
            if (level.getBlockEntity(pos)
                    instanceof
                    net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity
                    furnace
                && furnace.getItem(0).is(Items.RAW_IRON)
                && furnace.getBlockState().getValue(AbstractFurnaceBlock.LIT)) heated[0] = true;
          }
          int tools = crafters.stream().mapToInt(w -> w.mining.carried(Items.IRON_PICKAXE)).sum();
          if (deliver) {
            boolean received = false;
            for (int i = 0; i < recipient.tools.getSlots(); i++)
              received |= recipient.tools.getStackInSlot(i).is(Items.IRON_PICKAXE);
            if (!received) return;
            tools++;
            int buckets = crafter.mining.carried(Items.BUCKET);
            for (var cell : project.template(level).cells) {
              var furnace =
                  level.getBlockEntity(
                      project.template(level).world(anchor, project.front, cell.local()));
              if (furnace
                      instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity f
                  && f.getItem(1).is(Items.BUCKET)) buckets += f.getItem(1).getCount();
            }
            Set<BlockPos> countedChests = new HashSet<>();
            for (BlockPos chest : site.chests) {
              if (!countedChests.add(Storage.canonical(level, chest))) continue;
              var localStock = Storage.handler(level, chest, site);
              if (localStock != null)
                for (int i = 0; i < localStock.getSlots(); i++)
                  if (localStock.getStackInSlot(i).is(Items.BUCKET))
                    buckets += localStock.getStackInSlot(i).getCount();
            }
            h.assertTrue(buckets == 1, "Furnace lost or duplicated its actual fuel bucket");
          }
          for (int i = 0; i < stock.getSlots(); i++)
            if (stock.getStackInSlot(i).is(Items.IRON_PICKAXE))
              tools += stock.getStackInSlot(i).getCount();
          if (tools == 0) return;
          h.assertTrue(
              tools == 1 && heated[0], "Tool was duplicated or bypassed furnace processing");
          if (workers == 2 && h.getTick() < 1500) return;
          h.assertTrue(
              crafter.mining.carried(Items.RAW_IRON)
                      + crafter.mining.carried(Items.IRON_INGOT)
                      + crafter.mining.carried(Items.STICK)
                  == 0,
              "Tool left unconsumed carried ingredients");
          if (workers == 1) {
            for (int i = 0; i < stock.getSlots(); i++)
              h.assertTrue(
                  !stock.getStackInSlot(i).is(Items.RAW_IRON)
                      && !stock.getStackInSlot(i).is(Items.IRON_INGOT)
                      && !stock.getStackInSlot(i).is(Items.COAL)
                      && !stock.getStackInSlot(i).is(Items.STICK),
                  "Tool did not consume source ingredients and fuel");
          } else {
            int ore = crafters.stream().mapToInt(w -> w.mining.carried(Items.RAW_IRON)).sum();
            int sticks = crafters.stream().mapToInt(w -> w.mining.carried(Items.STICK)).sum();
            for (int i = 0; i < stock.getSlots(); i++) {
              ItemStack stack = stock.getStackInSlot(i);
              if (stack.is(Items.RAW_IRON)) ore += stack.getCount();
              if (stack.is(Items.STICK)) sticks += stack.getCount();
            }
            h.assertTrue(
                ore == 3 && sticks == 2,
                "A second crafter consumed ingredients for an already fulfilled order");
          }
          crafters.forEach(Lumberton::discard);
          courier.discard();
          recipient.discard();
          WorldData.get(level).buildings.remove(site.identity);
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void couriers_deliver_real_hunting_equipment_and_keep_their_recharge_bottle(
      GameTestHelper h) {
    var level = h.getLevel();
    for (int x = 0; x < 30; x++)
      for (int z = 0; z < 15; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
    BlockPos homePos = h.absolutePos(new BlockPos(2, 2, 2)),
        supplyPos = h.absolutePos(new BlockPos(5, 2, 5)),
        huntPos = h.absolutePos(new BlockPos(23, 2, 5));
    level.setBlock(homePos, Automatons.PEDESTAL.get().defaultBlockState(), 3);
    level.setBlock(supplyPos, Automatons.TOTEM.get().defaultBlockState(), 3);
    level.setBlock(huntPos, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station home = (Station) level.getBlockEntity(homePos),
        source = (Station) level.getBlockEntity(supplyPos),
        hunt = (Station) level.getBlockEntity(huntPos);
    UUID owner = UUID.randomUUID();
    home.owner = source.owner = hunt.owner = owner;
    source.purpose = WorksitePurpose.WAREHOUSE;
    hunt.purpose = WorksitePurpose.HUNT;
    source.logisticsHome = hunt.logisticsHome = home.identity;
    home.registerHome();
    BlockPos chest = supplyPos.south(2);
    level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
    source.chests.add(chest);
    var stock = Storage.handler(level, chest, source);
    ItemStack sword = new ItemStack(Items.IRON_SWORD);
    sword.setDamageValue(19);
    sword.setHoverName(net.minecraft.network.chat.Component.literal("Delivered hunter sword"));
    stock.insertItem(0, sword.copy(), false);
    stock.insertItem(1, new ItemStack(Items.ARROW, 32), false);
    List<Lumberton> couriers = new ArrayList<>();
    for (int i = 0; i < 2; i++) {
      Lumberton w = Automatons.LUMBERTON.get().create(level);
      w.owner = owner;
      w.homeId = home.identity;
      w.home = homePos;
      w.assign(source);
      w.moveTo(Vec3.atBottomCenterOf(supplyPos.south(4).east(i)));
      w.cargo.setStackInSlot(0, new ItemStack(Luminall.BOTTLE.get()));
      w.authorized = true;
      level.addFreshEntity(w);
      WorkerIdentity.update(w, "Deployed");
      couriers.add(w);
    }
    Lumberton recipient = Automatons.LUMBERTON.get().create(level);
    recipient.owner = owner;
    recipient.homeId = home.identity;
    recipient.home = homePos;
    recipient.assign(hunt);
    recipient.setNoAi(true);
    recipient.authorized = true;
    recipient.moveTo(Vec3.atBottomCenterOf(huntPos.south(2)));
    recipient.cargo.setStackInSlot(0, new ItemStack(Luminall.BOTTLE.get()));
    level.addFreshEntity(recipient);
    WorkerIdentity.update(recipient, "Deployed");
    boolean[] carried = {false};
    h.onEachTick(
        () -> {
          for (Lumberton courier : couriers)
            if (courier.mining.carried(Items.IRON_SWORD) > 0
                || courier.mining.carried(Items.ARROW) > 0) carried[0] = true;
          if (!(recipient.activeTool().getItem() instanceof SwordItem)
              || recipient.mining.carried(Items.ARROW) != 32) return;
          h.assertTrue(
              carried[0] && ItemStack.isSameItemSameTags(sword, recipient.activeTool()),
              "Equipment was copied remotely or lost metadata");
          h.assertTrue(
              stock.getStackInSlot(0).isEmpty() && stock.getStackInSlot(1).isEmpty(),
              "Delivery failed to consume source stock");
          int swords = 1, arrows = 32;
          for (Lumberton courier : couriers) {
            swords += courier.mining.carried(Items.IRON_SWORD);
            arrows += courier.mining.carried(Items.ARROW);
            h.assertTrue(
                courier.mining.carried(Luminall.BOTTLE.get()) == 1,
                "Courier unloaded its personal recharge supply");
          }
          h.assertTrue(
              swords == 1 && arrows == 32, "Two couriers duplicated shared hunting supplies");
          for (Lumberton courier : couriers) courier.discard();
          recipient.discard();
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void fishing_requires_full_source_area_and_reserves_six_distinct_slots(
      GameTestHelper h) {
    var level = h.getLevel();
    BlockPos anchor = h.absolutePos(new BlockPos(8, 3, 4));
    level.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) level.getBlockEntity(anchor);
    site.owner = UUID.randomUUID();
    site.purpose = WorksitePurpose.FISH;
    BuildingProject project = new BuildingProject();
    project.purpose = WorksitePurpose.FISH;
    project.anchor = anchor;
    project.front = Direction.SOUTH;
    SiteLayout layout = new SiteLayout(project, level);
    h.assertTrue(!layout.waterValid(), "Missing source area accepted");
    for (int x = 2; x <= 8; x++)
      for (int z = 7; z <= 16; z++)
        level.setBlock(layout.logical(new BlockPos(x, -2, z)), Blocks.WATER.defaultBlockState(), 2);
    h.assertTrue(layout.waterValid(), "Complete 70-cell source area rejected");
    level.setBlock(
        layout.logical(new BlockPos(2, -2, 7)),
        Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 1),
        2);
    h.assertTrue(!layout.waterValid(), "Flowing water accepted as a source");
    List<Lumberton> workers = new ArrayList<>();
    for (int i = 0; i < 7; i++) {
      Lumberton w = Automatons.LUMBERTON.get().create(level);
      w.owner = site.owner;
      w.totemId = site.identity;
      w.setJob(WorkerJob.FISHERTON);
      w.setNoAi(true);
      w.moveTo(Vec3.atBottomCenterOf(anchor));
      level.addFreshEntity(w);
      workers.add(w);
      h.assertTrue(
          w.fishing.reserve(site) == (i < 6 ? i : -1),
          "Dock slots overlapped or did not fill far end first");
    }
    workers.get(0).fishingPose(2);
    workers.get(0).fishing.release();
    h.assertTrue(
        workers.get(0).fishingPose() == 0 && workers.get(6).fishing.reserve(site) == 0,
        "Leaving slot retained its chair or claim");
    for (Lumberton w : workers) w.discard();
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 1300)
  public static void worker_hook_uses_vanilla_bites_loot_and_actual_rod_durability(
      GameTestHelper h) {
    var level = h.getLevel();
    for (int x = 3; x <= 13; x++)
      for (int z = 3; z <= 13; z++) {
        h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        for (int y = 1; y <= 3; y++) h.setBlock(new BlockPos(x, y, z), Blocks.WATER);
        for (int y = 4; y <= 6; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
      }
    BlockPos perch = h.absolutePos(new BlockPos(4, 4, 8));
    level.setBlock(perch.below(), Blocks.STONE.defaultBlockState(), 3);
    Lumberton worker = Automatons.LUMBERTON.get().create(level);
    worker.owner = UUID.randomUUID();
    worker.setNoAi(true);
    worker.setJob(WorkerJob.FISHERTON);
    worker.moveTo(Vec3.atBottomCenterOf(perch));
    ItemStack rod = new ItemStack(Items.FISHING_ROD);
    rod.enchant(Enchantments.FISHING_SPEED, 3);
    worker.tools.setStackInSlot(0, rod);
    worker.fishingPose(1);
    level.addFreshEntity(worker);
    Vec3 water = Vec3.atCenterOf(h.absolutePos(new BlockPos(8, 3, 8))).add(0, .2, 0);
    WorkerFishingHook hook = WorkerFishingHook.cast(worker, water);
    hook.setPos(water);
    hook.setDeltaMovement(Vec3.ZERO);
    level.addFreshEntity(hook);
    h.assertTrue(
        hook.getType() == Automatons.FISHING_HOOK.get()
            && hook.getPlayerOwner() != null
            && !hook.getPlayerOwner().getUUID().equals(worker.owner),
        "Fishing borrowed owner's player identity");
    h.onEachTick(
        () -> {
          h.assertTrue(hook.isAlive(), "Vanilla fishing hook stopped before a bite");
          if (!hook.bitingNow()) return;
          h.assertTrue(hook.isOpenWaterFishing(), "Vanilla open-water context lost");
          h.assertTrue(
              hook.reel() && worker.activeTool().getDamageValue() == 1,
              "Catch did not damage actual rod");
          long catches =
              level.getEntitiesOfClass(ItemEntity.class, new AABB(water, water).inflate(1)).stream()
                  .mapToInt(e -> e.getItem().getCount())
                  .sum();
          h.assertTrue(
              catches > 0 && !hook.reel(), "Fishing loot missing or duplicate retrieval allowed");
          worker.discard();
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void ranch_breeding_reserves_offspring_and_consumes_actual_food(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos anchor = h.absolutePos(new BlockPos(3, 3, 3));
    level.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) level.getBlockEntity(anchor);
    site.owner = UUID.randomUUID();
    site.purpose = WorksitePurpose.RANCH;
    site.ranch.targets[1] = 5;
    BuildingProject project = new BuildingProject();
    project.purpose = WorksitePurpose.RANCH;
    project.anchor = anchor;
    project.front = Direction.SOUTH;
    SiteLayout layout = new SiteLayout(project, level);
    Vec3 point = new Vec3(layout.pen().minX + 2, layout.pen().minY, layout.pen().minZ + 2);
    Lumberton worker = Automatons.LUMBERTON.get().create(level);
    worker.owner = site.owner;
    worker.setJob(WorkerJob.RANCHERTON);
    worker.moveTo(point);
    worker.cargo.setStackInSlot(0, new ItemStack(Items.WHEAT, 4));
    List<net.minecraft.world.entity.animal.Cow> cows = new ArrayList<>();
    for (int i = 0; i < 4; i++) {
      var cow = net.minecraft.world.entity.EntityType.COW.create(level);
      cow.setNoAi(true);
      cow.moveTo(point.add(i * .2, 0, 0));
      level.addFreshEntity(cow);
      cows.add(cow);
    }
    h.assertTrue(
        Ranching.stock(site, layout).size() == 4 && AnimalTasks.belongs(cows.get(0), site),
        "Pasture stock failed to register");
    h.assertTrue(
        Ranching.breedPair(worker, site, layout, cows.get(0), cows.get(1))
            && worker.mining.carried(Items.WHEAT) == 2,
        "Breeding did not consume two real food items");
    h.assertTrue(
        !Ranching.breedPair(worker, site, layout, cows.get(2), cows.get(3))
            && worker.mining.carried(Items.WHEAT) == 2,
        "Second rancher could exceed target using reserved offspring");
    RanchPlan restored = new RanchPlan();
    restored.load(site.ranch.save());
    h.assertTrue(
        restored.pending(level, 1) == 1 && restored.targets[1] == 5,
        "Birth reservation or target lost on reload");
    cows.get(0).setPos(point.x + 40, point.y, point.z);
    h.assertTrue(
        AnimalTasks.managed(cows.get(0)) && !Hunting.eligible(cows.get(0), site),
        "Escaped ranch cow lost protection");
    for (var cow : cows) cow.discard();
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void ranch_milk_uses_registered_fluid_bucket_and_persistent_elapsed_cooldown(
      GameTestHelper h) {
    var level = h.getLevel();
    BlockPos pos = h.absolutePos(new BlockPos(6, 2, 6));
    level.setBlock(pos, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) level.getBlockEntity(pos);
    site.owner = UUID.randomUUID();
    level.setBlock(pos.east(2), Luminall.TANK.get().defaultBlockState(), 3);
    LuminallTankBlockEntity tank = (LuminallTankBlockEntity) level.getBlockEntity(pos.east(2));
    Lumberton worker = Automatons.LUMBERTON.get().create(level);
    worker.owner = site.owner;
    worker.setJob(WorkerJob.RANCHERTON);
    worker.cargo.setStackInSlot(0, new ItemStack(Items.BUCKET));
    var cow = net.minecraft.world.entity.EntityType.COW.create(level);
    AnimalTasks.register(cow, site);
    h.assertTrue(
        net.minecraftforge.common.ForgeMod.MILK.isPresent(),
        "Compatible milk fluid not registered");
    h.assertTrue(
        Ranching.milk(worker, site, cow, tank)
            && worker.mining.carried(Items.MILK_BUCKET) == 1
            && worker.mining.carried(Items.BUCKET) == 0
            && tank.tank.getFluidAmount() == 0,
        "Milk was created without a real carried bucket or teleported to tank");
    worker.cargo.setStackInSlot(1, new ItemStack(Items.BUCKET));
    h.assertTrue(!Ranching.milk(worker, site, cow, tank), "Cow milked twice within cooldown");
    var loaded = net.minecraft.world.entity.EntityType.COW.create(level);
    loaded.load(cow.saveWithoutId(new CompoundTag()));
    h.assertTrue(!AnimalTasks.canMilk(loaded), "Reload replenished cow milk");
    tank.tank.fill(
        new net.minecraftforge.fluids.FluidStack(
            net.minecraft.world.level.material.Fluids.LAVA, 1000),
        net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
    var fresh = net.minecraft.world.entity.EntityType.COW.create(level);
    AnimalTasks.register(fresh, site);
    h.assertTrue(
        !Ranching.milk(worker, site, fresh, tank) && AnimalTasks.canMilk(fresh),
        "Incompatible tank consumed cow production");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void healing_charges_actual_health_and_keeps_operating_energy_separate(
      GameTestHelper h) {
    var level = h.getLevel();
    BlockPos pos = h.absolutePos(new BlockPos(8, 3, 8));
    Lumberton mage = Automatons.LUMBERTON.get().create(level),
        a = Automatons.LUMBERTON.get().create(level),
        b = Automatons.LUMBERTON.get().create(level),
        outsider = Automatons.LUMBERTON.get().create(level);
    UUID owner = UUID.randomUUID(), home = UUID.randomUUID();
    for (Lumberton w : List.of(mage, a, b, outsider)) {
      w.owner = owner;
      w.homeId = home;
      w.setNoAi(true);
      w.authorized = true;
      w.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
      level.addFreshEntity(w);
    }
    a.setPos(a.getX() + 1, a.getY(), a.getZ());
    b.setPos(b.getX() + 2, b.getY(), b.getZ());
    mage.setJob(WorkerJob.LUMINARITON);
    mage.serviceReserve(2500);
    mage.operating(150000);
    a.setHealth(1);
    b.setHealth(b.getMaxHealth() - .25f);
    outsider.owner = UUID.randomUUID();
    outsider.setHealth(1);
    h.assertTrue(mage.luminaService.healNearby(), "Funded mage failed to heal");
    h.assertTrue(
        a.getHealth() == 2 && b.getHealth() == b.getMaxHealth() && outsider.getHealth() == 1,
        "Healing priority, fraction, or ownership wrong");
    h.assertTrue(
        mage.serviceReserve() == 0 && mage.operating() == 150000,
        "Healing overcharged or used operating pool");
    mage.serviceReserve(5000);
    h.assertTrue(
        !mage.luminaService.healNearby() && a.getHealth() == 2,
        "Healing exceeded one pulse per second");
    mage.operating(0);
    h.assertTrue(!mage.luminaService.healNearby(), "Powered-down mage healed");
    for (Lumberton w : List.of(mage, a, b, outsider)) w.discard();
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void service_bottling_commits_exact_fluid_and_requires_output_space(
      GameTestHelper h) {
    var level = h.getLevel();
    BlockPos pos = h.absolutePos(new BlockPos(7, 2, 7));
    level.setBlock(pos, Luminall.COLLECTOR.get().defaultBlockState(), 3);
    LuminallTankBlockEntity source = (LuminallTankBlockEntity) level.getBlockEntity(pos);
    source.tank.fill(
        new net.minecraftforge.fluids.FluidStack(Luminall.SOURCE.get(), 300),
        net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
    Lumberton worker = Automatons.LUMBERTON.get().create(level);
    worker.setJob(WorkerJob.LUMINARITON);
    for (int i = 0; i < worker.cargo.getSlots(); i++)
      worker.cargo.setStackInSlot(i, new ItemStack(Items.COBBLESTONE, 64));
    worker.cargo.setStackInSlot(0, new ItemStack(Items.GLASS_BOTTLE, 64));
    h.assertTrue(
        !LuminaService.bottle(worker, source, 0)
            && source.tank.getFluidAmount() == 300
            && worker.mining.carried(Items.GLASS_BOTTLE) == 64,
        "Blocked bottling changed stock");
    worker.cargo.setStackInSlot(1, ItemStack.EMPTY);
    h.assertTrue(
        LuminaService.bottle(worker, source, 0)
            && source.tank.getFluidAmount() == 50
            && worker.mining.carried(Items.GLASS_BOTTLE) == 63
            && worker.mining.carried(Luminall.BOTTLE.get()) == 1,
        "Bottling violated 250mB conversion");
    h.assertTrue(
        !LuminaService.bottle(worker, source, 0) && source.tank.getFluidAmount() == 50,
        "Bottling overdrew source");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void mage_replants_real_stock_only_in_suitable_registered_cells(GameTestHelper h) {
    var level = h.getLevel();
    BuildingProject project = new BuildingProject();
    project.purpose = WorksitePurpose.LUMINA;
    project.anchor = h.absolutePos(new BlockPos(12, 3, 8));
    project.front = Direction.SOUTH;
    SiteLayout layout = new SiteLayout(project, level);
    BlockPos pos = layout.plantingCells().get(0);
    level.setBlock(pos.below(), Blocks.DIRT.defaultBlockState(), 3);
    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
    level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 3);
    Lumberton worker = Automatons.LUMBERTON.get().create(level);
    worker.owner = UUID.randomUUID();
    worker.setJob(WorkerJob.LUMINARITON);
    worker.cargo.setStackInSlot(0, new ItemStack(Items.OAK_SAPLING));
    h.assertTrue(!LuminaService.plant(worker, layout, pos, 0), "Mage planted a tree");
    worker.cargo.setStackInSlot(0, new ItemStack(Items.WHEAT_SEEDS));
    h.assertTrue(
        !LuminaService.plant(worker, layout, pos, 0), "Mage planted crop on unsuitable dirt");
    worker.cargo.setStackInSlot(0, new ItemStack(Items.SUNFLOWER, 2));
    level.setBlock(pos.above(), Blocks.STONE.defaultBlockState(), 3);
    h.assertTrue(
        !LuminaService.plant(worker, layout, pos, 0) && worker.mining.carried(Items.SUNFLOWER) == 2,
        "Tall placement consumed stock without clearance");
    level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 3);
    h.assertTrue(
        LuminaService.plant(worker, layout, pos, 0)
            && level.getBlockState(pos.above()).is(Blocks.SUNFLOWER)
            && worker.mining.carried(Items.SUNFLOWER) == 1,
        "Tall planting lost upper half or charged twice");
    h.assertTrue(
        !LuminaService.plant(worker, layout, project.anchor, 0),
        "Mage planted outside registered bed");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void hunting_excludes_protected_animals_and_claims_are_exclusive(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos pos = h.absolutePos(new BlockPos(8, 2, 8));
    level.setBlock(pos, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) level.getBlockEntity(pos);
    site.owner = UUID.randomUUID();
    var cow = net.minecraft.world.entity.EntityType.COW.create(level);
    cow.moveTo(pos.getX(), pos.getY(), pos.getZ());
    h.assertTrue(Hunting.eligible(cow, site), "Adult passive cow was excluded");
    cow.setAge(-24000);
    h.assertTrue(!Hunting.eligible(cow, site), "Baby accepted as prey");
    cow.setAge(0);
    cow.setPos(pos.getX() + 97, pos.getY(), pos.getZ());
    h.assertTrue(!Hunting.eligible(cow, site), "Hunt exceeded 96-block totem radius");
    cow.setPos(pos.getX(), pos.getY(), pos.getZ());
    AnimalTasks.register(cow, site);
    var restored = net.minecraft.world.entity.EntityType.COW.create(level);
    restored.load(cow.saveWithoutId(new CompoundTag()));
    h.assertTrue(
        AnimalTasks.belongs(restored, site) && !Hunting.eligible(restored, site),
        "Livestock protection lost on reload");
    for (var type :
        List.of(
            net.minecraft.world.entity.EntityType.HORSE,
            net.minecraft.world.entity.EntityType.DONKEY,
            net.minecraft.world.entity.EntityType.CAT,
            net.minecraft.world.entity.EntityType.WOLF)) {
      var animal = (net.minecraft.world.entity.animal.Animal) type.create(level);
      animal.moveTo(pos.getX(), pos.getY(), pos.getZ());
      h.assertTrue(!Hunting.eligible(animal, site), "Excluded animal became prey: " + type);
    }
    Lumberton a = Automatons.LUMBERTON.get().create(level),
        b = Automatons.LUMBERTON.get().create(level);
    a.setNoAi(true);
    b.setNoAi(true);
    a.moveTo(pos.getX(), pos.getY(), pos.getZ());
    b.moveTo(pos.getX(), pos.getY(), pos.getZ());
    level.addFreshEntity(a);
    level.addFreshEntity(b);
    h.assertTrue(
        AnimalTasks.claim(cow, a, "Milk") && !AnimalTasks.claim(cow, b, "Milk"),
        "Two workers acquired same animal");
    AnimalTasks.release(cow, a.getUUID());
    h.assertTrue(AnimalTasks.claim(cow, b, "Milk"), "Released task remained unavailable");
    AnimalTasks.milked(cow);
    var saved = cow.saveWithoutId(new CompoundTag());
    restored.load(saved);
    h.assertTrue(!AnimalTasks.canMilk(restored), "Reload replenished milk cooldown");
    a.discard();
    b.discard();
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void flowers_require_storage_and_preserve_registered_beds(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos pos = h.absolutePos(new BlockPos(5, 2, 5));
    level.setBlock(pos.below(), Blocks.DIRT.defaultBlockState(), 3);
    level.setBlock(pos, Blocks.DANDELION.defaultBlockState(), 3);
    Lumberton worker = Automatons.LUMBERTON.get().create(level);
    worker.owner = UUID.randomUUID();
    worker.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + 1.5);
    for (int i = 0; i < worker.cargo.getSlots(); i++)
      worker.cargo.setStackInSlot(i, new ItemStack(Items.COBBLESTONE, 64));
    h.assertTrue(
        !OpportunisticFlowers.collectNearby(worker)
            && level.getBlockState(pos).is(Blocks.DANDELION),
        "Full inventory destroyed a flower");
    worker.cargo.setStackInSlot(0, ItemStack.EMPTY);
    h.assertTrue(
        OpportunisticFlowers.collectNearby(worker)
            && level.isEmptyBlock(pos)
            && worker.mining.carried(Items.DANDELION) == 1,
        "Reachable flower was not collected exactly once");
    BuildingProject project = new BuildingProject();
    project.purpose = WorksitePurpose.LUMINA;
    project.anchor = h.absolutePos(new BlockPos(10, 3, 10));
    project.front = Direction.SOUTH;
    project.approved = true;
    UUID id = UUID.randomUUID();
    WorldData.get(level).buildings.put(id, project);
    BlockPos bed = new SiteLayout(project, level).plantingCells().get(0);
    level.setBlock(bed.below(), Blocks.DIRT.defaultBlockState(), 3);
    level.setBlock(bed, Blocks.POPPY.defaultBlockState(), 3);
    worker.moveTo(bed.getX() + .5, bed.getY(), bed.getZ() + 1.5);
    h.assertTrue(
        !OpportunisticFlowers.collectNearby(worker) && level.getBlockState(bed).is(Blocks.POPPY),
        "Opportunistic collection harvested protected bed");
    level.setBlock(bed, Blocks.AIR.defaultBlockState(), 3);
    h.assertTrue(SiteLayout.protectedBed(level, bed), "Empty bed lost persistent protection");
    WorldData.get(level).buildings.remove(id);
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void production_limit_excludes_guard_and_preserves_reassigned_worker(
      GameTestHelper h) {
    var level = h.getLevel();
    BlockPos local = new BlockPos(8, 2, 8);
    h.setBlock(local, Automatons.TOTEM.get());
    Station site = (Station) level.getBlockEntity(h.absolutePos(local));
    site.owner = UUID.randomUUID();
    site.logisticsHome = UUID.randomUUID();
    Lumberton first = Automatons.LUMBERTON.get().create(level);
    first.owner = site.owner;
    first.homeId = site.logisticsHome;
    first.assign(site);
    h.assertTrue(first.totemId == null, "Unconfigured totem accepted worker");
    site.purpose = WorksitePurpose.FARM;
    first.operating(87000);
    first.serviceReserve(72000);
    first.setHealth(13);
    ItemStack axe = new ItemStack(Items.DIAMOND_AXE);
    axe.setDamageValue(79);
    first.tools.setStackInSlot(0, axe.copy());
    first.assign(site);
    h.assertTrue(
        first.job() == WorkerJob.FARMINGTON && first.totemId.equals(site.identity),
        "Unbuilt configured site failed to assign profession");
    h.assertTrue(
        first.operating() == 87000 && first.serviceReserve() == 72000 && first.getHealth() == 13,
        "Reassignment replenished energy or health");
    h.assertTrue(
        first.tools.getStackInSlot(0).isEmpty()
            && ItemStack.isSameItemSameTags(first.cargo.getStackInSlot(0), axe),
        "Incompatible tool lost during assignment");
    for (int i = 1; i < 6; i++) {
      Lumberton worker = Automatons.LUMBERTON.get().create(level);
      worker.owner = site.owner;
      worker.homeId = site.logisticsHome;
      worker.assign(site);
    }
    Lumberton seventh = Automatons.LUMBERTON.get().create(level);
    seventh.owner = site.owner;
    seventh.homeId = site.logisticsHome;
    seventh.assign(site);
    h.assertTrue(
        seventh.totemId == null && Assignments.productionCount(site) == 6,
        "Totem exceeded six production workers");
    Lumberton guard = Automatons.GUARDINGTON.get().create(level);
    guard.owner = site.owner;
    guard.homeId = site.logisticsHome;
    h.assertTrue(
        guard.assign(site).equals("Protection assigned")
            && site.guards.contains(guard.getUUID())
            && !site.workers.contains(guard.getUUID()),
        "Protection consumed a production assignment");
    h.assertTrue(
        Assignments.productionCount(site) == 6
            && guard.job() == WorkerJob.GUARDINGTON
            && guard.totemId == null,
        "Guard changed production profession");
    h.assertTrue(
        !guard.setJob(WorkerJob.LUMBERTON) && !first.setJob(WorkerJob.GUARDINGTON),
        "Assignment changed body type");
    CompoundTag saved = guard.guarding.save();
    guard.guarding.load(saved);
    h.assertTrue(
        guard.guarding.assigned() == site && !guard.guarding.circuit,
        "Protection assignment lost on reload");
    guard.unassign();
    h.assertTrue(site.guards.isEmpty(), "Guard unassignment left stale roster entry");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 160)
  public static void zombie_targets_worker_but_creeper_and_drowned_do_not(GameTestHelper h) {
    var level = h.getLevel();
    for (int x = 2; x <= 18; x++)
      for (int z = 2; z <= 18; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
    Lumberton worker = Automatons.LUMBERTON.get().create(level);
    worker.setNoAi(true);
    worker.moveTo(
        net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8, 2, 8))));
    level.addFreshEntity(worker);
    var zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
    zombie.moveTo(
        net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(14, 2, 8))));
    level.addFreshEntity(zombie);
    var creeper = net.minecraft.world.entity.EntityType.CREEPER.create(level);
    creeper.moveTo(
        net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8, 2, 13))));
    level.addFreshEntity(creeper);
    var drowned = net.minecraft.world.entity.EntityType.DROWNED.create(level);
    drowned.moveTo(
        net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 2, 8))));
    level.addFreshEntity(drowned);
    h.succeedWhen(
        () -> {
          h.assertTrue(zombie.getTarget() == worker, "Zombie did not acquire automaton target");
          h.assertTrue(
              creeper.getTarget() != worker && drowned.getTarget() != worker,
              "Unspecified hostile acquired automaton target");
          zombie.discard();
          creeper.discard();
          drowned.discard();
          worker.discard();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void exhaustion_clears_tall_sources_without_healthy_drops(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos base = h.absolutePos(new BlockPos(6, 3, 6));
    level.setBlock(base.below(), Blocks.SAND.defaultBlockState(), 2);
    for (int y = 0; y < 3; y++) level.setBlock(base.above(y), Blocks.CACTUS.defaultBlockState(), 2);
    var reserves = SourceReserves.get(level);
    var cactus = Blocks.CACTUS.defaultBlockState();
    reserves.available(base, cactus, "stems", 1);
    reserves.debit(level, base, cactus, "stems", LuminaConfig.PLANT_RESERVE.get() * 2);
    h.assertTrue(
        level.getBlockState(base).is(DeadVegetation.PLANT.get())
            && level.isEmptyBlock(base.above())
            && level.isEmptyBlock(base.above(2)),
        "Exhausted cactus left unsupported living cells");
    h.assertTrue(
        level.getEntitiesOfClass(ItemEntity.class, new AABB(base).inflate(2, 4, 2)).isEmpty(),
        "Exhaustion produced healthy cactus drops");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void supplied_collector_beds_rotate_with_world_aligned_coverage(GameTestHelper h) {
    for (Direction front : Direction.Plane.HORIZONTAL) {
      BuildingProject project = new BuildingProject();
      project.purpose = WorksitePurpose.LUMINA;
      project.anchor = h.absolutePos(new BlockPos(12, 3, 12));
      project.front = front;
      var layout = new SiteLayout(project, h.getLevel());
      h.assertTrue(
          layout.beds().size() == 4
              && layout.gardenCells().size() == 288
              && layout.plantingCells().size() == 288,
          "Mage beds lost planting cells");
      var template = project.template(h.getLevel());
      Set<BlockPos> actual = new HashSet<>();
      for (var cell : template.cells)
        if (cell.state().is(Luminall.COLLECTOR.get()))
          actual.add(template.world(project.anchor, front, cell.local()));
      h.assertTrue(
          actual.equals(new HashSet<>(layout.collectors())),
          "Collector rotation no longer covers its authored bed");
      for (BlockPos cell : layout.plantingCells())
        h.assertTrue(
            actual.stream().filter(c -> LuminaCollection.includes(c, cell, 4)).count() >= 1,
            "Planted bed cell has no collector coverage");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void actual_death_keeps_exact_items_and_only_one_grave(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos pos = h.absolutePos(new BlockPos(8, 3, 8));
    level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), 2);
    Lumberton worker = Automatons.LUMBERTON.get().create(level);
    worker.owner = UUID.randomUUID();
    worker.setNoAi(true);
    worker.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
    ItemStack cargo = new ItemStack(Items.DIAMOND, 13);
    cargo.setHoverName(net.minecraft.network.chat.Component.literal("Exact recovery"));
    worker.cargo.setStackInSlot(0, cargo.copy());
    ItemStack tool = new ItemStack(Items.DIAMOND_AXE);
    tool.setDamageValue(57);
    worker.tools.setStackInSlot(0, tool.copy());
    level.addFreshEntity(worker);
    worker.hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
    h.assertTrue(
        level.getBlockEntity(pos)
            instanceof net.minecraft.world.level.block.entity.ChestBlockEntity,
        "Death did not create ordinary chest at death position");
    var chest = (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(pos);
    h.assertTrue(
        chest.getContainerSize() == 27 && level.getBlockState(pos.above()).is(Graves.STONE.get()),
        "Grave shape or capacity incorrect");
    int diamonds = 0, axes = 0, torso = 0, head = 0, arms = 0, legs = 0;
    for (int i = 0; i < 27; i++) {
      ItemStack stack = chest.getItem(i);
      if (stack.is(Items.DIAMOND)) {
        diamonds += stack.getCount();
        h.assertTrue(ItemStack.isSameItemSameTags(stack, cargo), "Cargo NBT lost");
      }
      if (stack.is(Items.DIAMOND_AXE)) {
        axes++;
        h.assertTrue(ItemStack.isSameItemSameTags(stack, tool), "Tool durability lost");
      }
      if (stack.is(Automatons.BODY.get())) torso += stack.getCount();
      if (stack.is(Automatons.HEAD.get())) head += stack.getCount();
      if (stack.is(Automatons.ARM.get())) arms += stack.getCount();
      if (stack.is(Automatons.LEG.get())) legs += stack.getCount();
    }
    h.assertTrue(
        diamonds == 13
            && axes == 1
            && torso == 1
            && head <= 1
            && arms <= 2
            && legs <= 2
            && torso + head + arms + legs >= 3
            && torso + head + arms + legs <= 6,
        "Recovery lost inventory or exceeded body part counts");
    CompoundTag before = chest.saveWithFullMetadata();
    worker.dropCustomDeathLoot(level.damageSources().genericKill(), 0, false);
    Graves.get(level).retry(level);
    h.assertTrue(
        before.equals(chest.saveWithFullMetadata()), "Repeated death callback duplicated recovery");
    h.assertTrue(
        level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3)).isEmpty(),
        "Death scattered duplicate loot");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void blocked_grave_retains_items_across_reload_without_replacing_lava(
      GameTestHelper h) {
    var level = h.getLevel();
    BlockPos pos = h.absolutePos(new BlockPos(20, 12, 20));
    for (BlockPos p : BlockPos.betweenClosed(pos.offset(-9, -9, -9), pos.offset(9, 10, 9)))
      level.setBlock(p, Blocks.BEDROCK.defaultBlockState(), 2);
    Lumberton worker = Automatons.GUARDINGTON.get().create(level);
    worker.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
    worker.cargo.setStackInSlot(0, new ItemStack(Items.EMERALD, 7));
    var journal = new Graves();
    journal.capture(worker);
    h.assertTrue(
        journal.pendingCount() == 1 && worker.cargoEmpty(),
        "Blocked recovery was lost instead of journaled");
    h.assertTrue(level.getBlockState(pos).is(Blocks.BEDROCK), "Recovery destroyed bedrock");
    var restored = Graves.load(journal.save(new CompoundTag()));
    level.setBlock(pos, Blocks.LAVA.defaultBlockState(), 2);
    level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 2);
    restored.retry(level);
    h.assertTrue(restored.pendingCount() == 1 && level.getBlockState(pos).is(Blocks.LAVA),
        "Recovery replaced a nonempty lava block");
    level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
    restored.retry(level);
    h.assertTrue(
        restored.pendingCount() == 0
            && level.getBlockEntity(pos)
                instanceof net.minecraft.world.level.block.entity.ChestBlockEntity,
        "Recovery did not use the cleared safe position");
    var chest = (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(pos);
    int emeralds = 0, torso = 0;
    for (int i = 0; i < 27; i++) {
      if (chest.getItem(i).is(Items.EMERALD)) emeralds += chest.getItem(i).getCount();
      if (chest.getItem(i).is(Automatons.ARMORED_BODY.get())) torso += chest.getItem(i).getCount();
      h.assertTrue(!chest.getItem(i).is(Automatons.BODY.get()), "Guard recovered ordinary torso");
    }
    h.assertTrue(emeralds == 7 && torso == 1, "Pending grave lost cargo or armored torso");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void loaded_energy_clock_and_whole_bottle_preserve_health(GameTestHelper h) {
    Lumberton worker = Automatons.LUMBERTON.get().create(h.getLevel());
    for (int i = 0; i < 1199; i++) worker.energy.tick();
    Lumberton restored = Automatons.LUMBERTON.get().create(h.getLevel());
    restored.energy.load(worker.energy.save());
    restored.energy.tick();
    h.assertTrue(restored.operating() == 199000, "Partial energy interval reset on reload");
    restored.operating(1000);
    restored.setHealth(7);
    var oldPartial = LuminallBottle.create(250);
    oldPartial.getOrCreateTag().putInt("Amount", 249);
    restored.cargo.setStackInSlot(0, oldPartial);
    h.assertTrue(!restored.energy.drink(false), "Worker consumed a partial bottle");
    restored.cargo.setStackInSlot(0, LuminallBottle.create(250));
    for (int i = 0; i < 32; i++) restored.energy.drink(false);
    h.assertTrue(
        restored.operating() == 126000
            && restored.getHealth() == 7
            && restored.cargo.getStackInSlot(0).is(Items.GLASS_BOTTLE),
        "Bottle did not return glass with exactly 125 Lumina and no healing");
    restored.operating(190000);
    restored.cargo.setStackInSlot(0, LuminallBottle.create(250));
    for (int i = 0; i < 32; i++) restored.energy.drink(false);
    h.assertTrue(
        restored.operating() == 200000 && restored.cargo.getStackInSlot(0).is(Items.GLASS_BOTTLE),
        "Bottle overflow did not consume the whole vessel");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void dead_vegetation_breaks_without_any_loot(GameTestHelper h) {
    var level = h.getLevel();
    int x = 3;
    for (Block block : List.of(DeadVegetation.PLANT.get(), DeadVegetation.CROP.get())) {
      BlockPos local = new BlockPos(x++, 2, 3), pos = h.absolutePos(local);
      h.setBlock(local.below(), block == DeadVegetation.CROP.get() ? Blocks.FARMLAND : Blocks.DIRT);
      h.setBlock(local, block);
      ItemStack shears = new ItemStack(Items.SHEARS);
      ItemStack silk = new ItemStack(Items.DIAMOND_HOE);
      silk.enchant(Enchantments.SILK_TOUCH, 1);
      ItemStack fortune = new ItemStack(Items.DIAMOND_HOE);
      fortune.enchant(Enchantments.BLOCK_FORTUNE, 3);
      for (ItemStack tool : List.of(ItemStack.EMPTY, shears, silk, fortune))
        h.assertTrue(
            Block.getDrops(block.defaultBlockState(), level, pos, null, null, tool).isEmpty(),
            "Dead vegetation yielded loot with " + tool);
      h.assertTrue(
          LuminaCollection.category(level, pos, block.defaultBlockState()).isEmpty(),
          "Dead vegetation fed a collector");
      h.assertTrue(
          LuminaHarvest.category(level, pos, block.defaultBlockState()).isEmpty(),
          "Dead vegetation produced harvest Lumina");
      h.assertTrue(!(block instanceof BonemealableBlock), "Dead vegetation accepts bone meal");
      level.destroyBlock(pos, true);
      h.assertTrue(level.isEmptyBlock(pos), "Broken dead vegetation remained");
      h.assertTrue(
          level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(.4)).isEmpty(),
          "Breaking dead vegetation spawned items");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void worker_clears_dead_crop_without_inventory_or_loot(GameTestHelper h) {
    BlockPos local = new BlockPos(3, 2, 3), pos = h.absolutePos(local);
    h.setBlock(local.below(), Blocks.FARMLAND);
    h.setBlock(local, DeadVegetation.CROP.get());
    Lumberton worker = Automatons.LUMBERTON.get().create(h.getLevel());
    worker.owner = UUID.randomUUID();
    worker.setJob(WorkerJob.FARMINGTON);
    worker.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + 1.5);
    h.assertTrue(WorkerLuminaHooks.clearDead(worker, pos), "Worker could not clear dead crop");
    h.assertTrue(h.getLevel().isEmptyBlock(pos), "Worker left dead crop behind");
    for (int i = 0; i < worker.cargo.getSlots(); i++)
      h.assertTrue(worker.cargo.getStackInSlot(i).isEmpty(), "Clearing manufactured an item");
    h.assertTrue(
        h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1)).isEmpty(),
        "Worker scattered dead crop loot");
    h.setBlock(local, Blocks.WHEAT);
    h.assertTrue(
        !WorkerLuminaHooks.clearDead(worker, pos), "Dead-clear operation destroyed a living crop");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void exhaustion_survives_growth_and_never_exhausts_trees(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos local = new BlockPos(4, 2, 4), pos = h.absolutePos(local);
    h.setBlock(local.below(), Blocks.FARMLAND);
    var mature = ((CropBlock) Blocks.WHEAT).getStateForAge(7);
    level.setBlock(pos, mature, 3);
    var reserves = SourceReserves.get(level);
    reserves.available(pos, mature, "crops", 4);
    reserves.debit(level, pos, mature, "crops", 1);
    int remaining = reserves.remaining(pos);
    var saved = SourceReserves.load(reserves.save(new CompoundTag()));
    var young = ((CropBlock) Blocks.WHEAT).getStateForAge(1);
    level.setBlock(pos, young, 3);
    saved.available(pos, young, "crops", 4);
    h.assertTrue(
        saved.remaining(pos) == remaining, "Age change or reload replenished crop reserve");
    saved.debit(level, pos, young, "crops", remaining);
    h.assertTrue(
        level.getBlockState(pos).is(DeadVegetation.CROP.get()),
        "Exhausted crop did not become dead crop");
    h.assertTrue(
        level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1)).isEmpty(),
        "Exhaustion paid living crop loot");
    level.setBlock(pos, Blocks.OAK_LOG.defaultBlockState(), 3);
    saved.available(pos, Blocks.OAK_LOG.defaultBlockState(), "logs", 4);
    saved.debit(level, pos, Blocks.OAK_LOG.defaultBlockState(), "logs", 100000);
    h.assertTrue(level.getBlockState(pos).is(Blocks.OAK_LOG), "Collector exhausted a tree");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void supplied_field_has_three_persistent_ghost_selected_strips(GameTestHelper h) {
    for (Direction front : Direction.Plane.HORIZONTAL) {
      FarmPlan f = new FarmPlan();
      BlockPos center = h.absolutePos(new BlockPos(10, 1, 10));
      f.defineField(h.getLevel(), center, front);
      h.assertTrue(
          f.cells.size() == 80 && !f.cells.contains(center.asLong()),
          "Field included irrigation or lost a cell");
      for (int i = 0; i < 3; i++) {
        final int strip = i;
        long count = f.strips.values().stream().filter(s -> s == strip).count();
        h.assertTrue(count == (i == 1 ? 26 : 27), "Incorrect strip geometry");
      }
      ItemStack sample = new ItemStack(Items.BEETROOT, 7);
      h.assertTrue(f.select(0, sample) && sample.getCount() == 7, "Ghost selector consumed sample");
      f.select(1, new ItemStack(Items.CARROT));
      h.assertTrue(
          !f.select(2, new ItemStack(Items.POISONOUS_POTATO)), "Unsupported sample accepted");
      FarmPlan restored = FarmPlan.load(f.save());
      for (var cell : restored.strips.entrySet()) {
        Item expected =
            cell.getValue() == 0
                ? Items.BEETROOT_SEEDS
                : cell.getValue() == 1 ? Items.CARROT : Items.AIR;
        h.assertTrue(
            restored.wanted(h.getLevel(), cell.getKey()) == expected,
            "Strip selection changed on reload");
      }
    }
    h.succeed();
  }
}
