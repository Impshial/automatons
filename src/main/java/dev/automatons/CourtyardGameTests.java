package dev.automatons;

import dev.luminancy.DeadVegetation;
import dev.luminancy.LuminaCollection;
import dev.luminancy.Luminall;
import dev.luminancy.LuminallTankBlockEntity;
import dev.luminancy.SourceReserves;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_courtyard")
@PrefixGameTestTemplate(false)
public final class CourtyardGameTests {
  @GameTest(template = "empty", timeoutTicks = 60)
  public static void shed_protects_master_material_list_for_runners(GameTestHelper h) {
    RunningGameTests.builder_shed_reserves_master_materials_but_supplies_requested_other_items(h);
  }
  @GameTest(template = "empty", timeoutTicks = 40)
  public static void workers_retreat_but_guards_hold_ground_when_targeted(GameTestHelper h) {
    var level = h.getLevel();
    for (int job = 0; job <= WorkerJob.GUARDINGTON; job++) {
      var worker =
          (job == WorkerJob.GUARDINGTON ? Automatons.GUARDINGTON : Automatons.LUMBERTON)
              .get()
              .create(level);
      worker.owner = UUID.randomUUID();
      worker.setJob(job);
      if (worker.isGuard()) worker.setHealth(3);
      worker.setNoAi(true);
      worker.operating(200000);
      worker.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8, 1, 8))));
      level.addFreshEntity(worker);
      var mob = EntityType.HUSK.create(level);
      mob.setNoAi(true);
      mob.moveTo(worker.position().add(3, 0, 0));
      mob.setTarget(worker);
      level.addFreshEntity(mob);
      worker.threats.tick();
      h.assertTrue(worker.threats.escaping != worker.isGuard(), "Incorrect retreat behavior for profession: " + job);
      worker.discard();
      mob.discard();
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void camouflage_reduces_hostile_acquisition_only(GameTestHelper h) {
    var hunter = Automatons.LUMBERTON.get().create(h.getLevel());
    hunter.setJob(WorkerJob.HUNTERTON);
    var zombie = EntityType.ZOMBIE.create(h.getLevel());
    h.assertTrue(
        Math.abs(hunter.getVisibilityPercent(zombie) - .75) < .001,
        "Camouflage did not reduce hostile detection by 25 percent");
    zombie.setTarget(hunter);
    h.assertTrue(
        hunter.getVisibilityPercent(zombie) == 1, "Camouflage erased an existing engagement");
    zombie.setTarget(null);
    hunter.setJob(WorkerJob.BUILDINGTON);
    h.assertTrue(hunter.getVisibilityPercent(zombie) == 1, "Other profession inherited camouflage");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 500)
  public static void workers_hide_in_unregistered_house_and_close_door(GameTestHelper h) {
    var level = h.getLevel();
    for (int x = 2; x <= 25; x++)
      for (int z = 2; z <= 25; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
    for (int x = 14; x <= 20; x++)
      for (int z = 12; z <= 19; z++)
        for (int y = 1; y <= 4; y++)
          h.setBlock(
              new BlockPos(x, y, z),
              y == 4 || x == 14 || x == 20 || z == 12 || z == 19 ? Blocks.OAK_PLANKS : Blocks.AIR);
    BlockPos door = h.absolutePos(new BlockPos(17, 1, 12));
    level.setBlock(
        door, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH), 3);
    level.setBlock(
        door.above(),
        Blocks.OAK_DOOR
            .defaultBlockState()
            .setValue(DoorBlock.FACING, Direction.SOUTH)
            .setValue(
                DoorBlock.HALF,
                net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER),
        3);
    var worker = Automatons.LUMBERTON.get().create(level);
    worker.owner = UUID.randomUUID();
    worker.setJob(WorkerJob.HUNTERTON);
    worker.operating(200000);
    worker.moveTo(Vec3.atBottomCenterOf(door.north(2)));
    level.addFreshEntity(worker);
    var enemy = EntityType.ZOMBIE.create(level);
    enemy.moveTo(worker.position().add(0, 0, -4));
    enemy.setNoAi(true);
    enemy.setInvulnerable(true);
    enemy.setTarget(worker);
    level.addFreshEntity(enemy);
    long[] arrived = {-1};
    h.onEachTick(
        () -> {
          if (h.getTick() == 480)
            h.fail("Shelter stalled: " + worker.status() + " at " + worker.position());
          if (worker.status().equals("Sheltering from danger")) {
            h.assertTrue(
                worker.getZ() > door.getZ() + 1
                    && !level.getBlockState(door).getValue(DoorBlock.OPEN),
                "Worker did not enter and close the unregistered house");
            if (arrived[0] < 0) {
              arrived[0] = h.getTick();
              enemy.setTarget(null);
            }
            h.assertTrue(
                !DoorSafety.safeToOpen(worker, door),
                "Worker would open the door into a waiting mob");
            if (h.getTick() - arrived[0] < 100) return;
            enemy.setPos(enemy.position().add(40, 0, 0));
            h.assertTrue(DoorSafety.safeToOpen(worker, door), "Clear exit remained blocked");
            worker.discard();
            enemy.discard();
            h.succeed();
          }
        });
  }

  @GameTest(template = "empty", timeoutTicks = 300)
  public static void hunter_roams_and_names_food_prey(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos pos = h.absolutePos(new BlockPos(20, 1, 20));
    level.setBlock(pos, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) level.getBlockEntity(pos);
    site.owner = UUID.randomUUID();
    BlockPos pedestal = pos.west(16);
    level.setBlock(pedestal, Automatons.PEDESTAL.get().defaultBlockState(), 3);
    Station home = (Station) level.getBlockEntity(pedestal);
    home.owner = site.owner;
    home.registerHome();
    site.logisticsHome = home.identity;
    WorksiteGameTests.readyFixture(site, WorksitePurpose.HUNT);
    var hunter = Automatons.LUMBERTON.get().create(level);
    hunter.owner = site.owner;
    hunter.home = pedestal;
    hunter.homeId = home.identity;
    hunter.assign(site);
    hunter.setJob(WorkerJob.HUNTERTON);
    hunter.authorized = true;
    hunter.operating(200000);
    hunter.tools.setStackInSlot(0, new ItemStack(Items.IRON_SWORD));
    hunter.moveTo(Vec3.atBottomCenterOf(pos.east(3)));
    hunter.setOnGround(true);
    for (var type :
        List.of(
            EntityType.COW,
            EntityType.SHEEP,
            EntityType.PIG,
            EntityType.CHICKEN,
            EntityType.RABBIT)) {
      var prey = (net.minecraft.world.entity.animal.Animal) type.create(level);
      prey.moveTo(Vec3.atBottomCenterOf(pedestal.west(96)));
      h.assertTrue(Hunting.eligible(prey, site), "Passive prey rejected at six chunks: " + type);
      prey.moveTo(Vec3.atBottomCenterOf(pedestal.west(97)));
      h.assertTrue(!Hunting.eligible(prey, site), "Hunting range exceeds six chunks");
      prey.moveTo(hunter.position().add(2, 0, 0));
      hunter.combat.fight(prey, "Hunting " + prey.getName().getString());
      h.assertTrue(
          hunter.status().startsWith("Hunting ") && !hunter.status().contains("Defending"),
          "Hunting mislabeled as defense");
    }
    level.addFreshEntity(hunter);
    WorkerIdentity.update(hunter, "Deployed");
    Vec3 start = hunter.position();
    h.onEachTick(
        () -> {
          hunter.hunting.tick(site);
          if (h.getTick() == 290)
            h.fail("Hunter did not roam: " + hunter.status() + " at " + hunter.position());
          if (hunter.position().distanceToSqr(start) > 25) {
            h.assertTrue(hunter.status().contains("Roaming"), "Hunter left without hunting patrol");
            hunter.discard();
            h.succeed();
          }
        });
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void coordinated_construction_supplies(GameTestHelper h) {
    WorksiteGameTests.construction_supply_reservations_coordinate_builder_and_runner(h);
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void courier_physically_stocks_construction(GameTestHelper h) {
    WorksiteGameTests.runnerton_stocks_construction_chest_without_collecting_it(h);
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void generated_dark_oak_leaf_access_recovers(GameTestHelper h) {
    RedesignGameTests.grown_dark_oak(h);
  }

  @GameTest(template = "empty", timeoutTicks = 2400)
  public static void full_volume_is_cleared_before_placement(GameTestHelper h) {
    WorksiteGameTests.builder_clears_entire_volume_before_any_new_placement(h);
  }

  @GameTest(template = "empty", timeoutTicks = 900)
  public static void builder_escapes_enclosure_without_removing_authored_beam(GameTestHelper h) {
    WorksiteGameTests.builder_clears_natural_enclosure_and_keeps_authored_beam(h);
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void mature_batch_preserves_destination_reservations(GameTestHelper h) {
    RunningGameTests.runnerton_source_and_capacity_reservations_survive_save(h);
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void guard_reaches_dry_service_south(GameTestHelper h) {
    guardHealing(h, Direction.SOUTH);
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void guard_reaches_dry_service_north(GameTestHelper h) {
    guardHealing(h, Direction.NORTH);
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void guard_reaches_dry_service_east(GameTestHelper h) {
    guardHealing(h, Direction.EAST);
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void guard_reaches_dry_service_west(GameTestHelper h) {
    guardHealing(h, Direction.WEST);
  }

  private static void guardHealing(GameTestHelper h, Direction front) {
    Rig r = courtyard(h);
    var level = h.getLevel();
    // GameTest's structure ticket does not keep every entity chunk in this large
    // rotated courtyard ticking after neighboring tests finish. Keep the physical
    // route and its ticking margin loaded for the disposable server's lifetime.
    BlockPos origin = h.absolutePos(BlockPos.ZERO);
    for (int cx = (origin.getX() >> 4) - 1; cx <= ((origin.getX() + 64) >> 4) + 1; cx++)
      for (int cz = (origin.getZ() >> 4) - 1; cz <= ((origin.getZ() + 64) >> 4) + 1; cz++)
        level.setChunkForced(cx, cz, true);
    r.project.front = front;
    r.project.ready = true;
    var t = r.project.template(level);
    for (var c : t.placements()) {
      BlockPos p = t.world(r.project.anchor, front, c.local());
      if (!p.equals(r.project.anchor)) level.setBlock(p, c.state().rotate(t.rotationFor(front)), 3);
    }
    BlockPos homePos = h.absolutePos(new BlockPos(1, 1, 1));
    level.setBlock(homePos, Automatons.PEDESTAL.get().defaultBlockState(), 3);
    var home = (Station) level.getBlockEntity(homePos);
    home.owner = r.site.owner;
    home.registerHome();
    r.site.logisticsHome = r.project.home = home.identity;
    SiteLayout layout = new SiteLayout(r.project, level);
    var mage = Automatons.LUMBERTON.get().create(level);
    mage.owner = r.site.owner;
    mage.homeId = home.identity;
    mage.home = homePos;
    mage.setNoAi(true);
    mage.assign(r.site);
    mage.authorized = true;
    mage.operating(200000);
    mage.serviceReserve(400000);
    mage.moveTo(WorkerMovement.standingPoint(mage, layout.feature("healing_position")));
    level.addFreshEntity(mage);
    var guard = Automatons.GUARDINGTON.get().create(level);
    guard.owner = r.site.owner;
    guard.homeId = home.identity;
    guard.home = homePos;
    guard.setJob(WorkerJob.GUARDINGTON);
    guard.authorized = true;
    guard.operating(200000);
    guard.setHealth(3);
    guard.moveTo(WorkerMovement.standingPoint(guard, layout.logical(new BlockPos(12, 0, 8))));
    level.addFreshEntity(guard);
    guard.guarding.protect(r.site);
    h.onEachTick(
        () -> {
          h.assertTrue(
              !guard.isInWater() && !SiteLayout.blocksFountain(level, guard.getBoundingBox()),
              "Guard entered fountain");
          mage.luminaService.healNearby();
          if (guard.getHealth() > 3) {
            h.assertTrue(guard.distanceToSqr(mage) <= 16, "Healing bypassed physical route");
            guard.discard();
            mage.discard();
            WorldData.get(level).buildings.remove(r.site.identity);
            h.succeed();
          }
          if (h.getTick() == 1150)
            h.fail(
                "Guard service route stalled: "
                    + guard.diagnostic()
                    + " next="
                    + (guard.getNavigation().isDone()
                        ? "none"
                        : guard.getNavigation().getPath().getNextEntityPos(guard))
                    + " mage="
                    + mage.position());
        });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void find_worker_requires_current_owned_roster(GameTestHelper h) {
    Rig r = courtyard(h);
    var player =
        net.minecraftforge.common.util.FakePlayerFactory.get(
            h.getLevel(), new com.mojang.authlib.GameProfile(r.site.owner, "FindWorkerOwner"));
    player.setPos(Vec3.atCenterOf(r.site.getBlockPos()));
    r.worker.moveTo(Vec3.atBottomCenterOf(r.site.getBlockPos().east(3)));
    h.getLevel().addFreshEntity(r.worker);
    r.worker.totemId = r.site.identity;
    r.site.workers.add(r.worker.getUUID());
    WorkMenu menu = new WorkMenu(61, player.getInventory(), r.site, null);
    player.containerMenu = menu;
    String id = r.worker.getUUID().toString();
    WorkActions.handle(player, new WorkActions.Action(60, "find", id));
    h.assertTrue(!r.worker.isCurrentlyGlowing(), "Stale menu located worker");
    WorkActions.handle(player, new WorkActions.Action(61, "find", id));
    h.assertTrue(r.worker.isCurrentlyGlowing(), "Owned roster worker was not highlighted");
    r.worker.removeAllEffects();
    r.site.workers.clear();
    WorkActions.handle(player, new WorkActions.Action(61, "find", id));
    h.assertTrue(!r.worker.isCurrentlyGlowing(), "Unlisted worker was highlighted");
    r.site.workers.add(r.worker.getUUID());
    r.worker.owner = UUID.randomUUID();
    WorkActions.handle(player, new WorkActions.Action(61, "find", id));
    h.assertTrue(!r.worker.isCurrentlyGlowing(), "Foreign worker was highlighted");
    r.worker.discard();
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 100)
  public static void fountain_uses_one_real_bucket_after_masonry_and_reload(GameTestHelper h) {
    Rig r = courtyard(h);
    var level = h.getLevel();
    var t = r.project.template(level);
    for (var c : t.placements()) {
      BlockPos p = t.world(r.project.anchor, r.project.front, c.local());
      if (!p.equals(r.project.anchor) && !c.state().is(Blocks.WATER))
        level.setBlock(p, c.state().rotate(t.rotationFor(r.project.front)), 3);
    }
    SiteLayout layout = new SiteLayout(r.project, level);
    BlockPos water = layout.logical(new BlockPos(12, 3, 19));
    BlockPos rim = layout.logical(new BlockPos(11, 0, 17));
    level.setBlock(rim, Blocks.AIR.defaultBlockState(), 3);
    var box = r.project.bounds(level);
    r.worker.moveTo(box.minX - 1.5, r.project.anchor.getY(), box.getCenter().z);
    r.worker.setOnGround(true);
    r.worker.cargo.setStackInSlot(0, new ItemStack(Items.WATER_BUCKET));
    // Keep the real construction chest path available while masonry is missing.
    BlockPos chest = r.project.anchor.north(2);
    level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
    level
        .getBlockEntity(chest)
        .getPersistentData()
        .putUUID("AutomatonsConstructionChest", r.project.id);
    r.project.supplies.chest = chest;
    final BuildingProject[] current = {r.project};
    h.onEachTick(
        () -> {
          current[0].tick(r.worker, r.site);
          if (h.getTick() == 10) {
            h.assertTrue(
                level.getBlockState(water).isAir()
                    && r.worker.mining.carried(Items.WATER_BUCKET) == 1,
                "Water released before masonry was complete");
            level.setBlock(rim, Blocks.STONE_BRICKS.defaultBlockState(), 3);
            current[0] = BuildingProject.load(current[0].save());
            WorldData.get(level).buildings.put(r.site.identity, current[0]);
          }
          if (level.getFluidState(water).isSource()) {
            h.assertTrue(
                r.worker.mining.carried(Items.WATER_BUCKET) == 0
                    && r.worker.mining.carried(Items.BUCKET) == 1,
                "Water placement lost or duplicated its bucket");
            current[0] = BuildingProject.load(current[0].save());
            WorldData.get(level).buildings.put(r.site.identity, current[0]);
            current[0].tick(r.worker, r.site);
            h.assertTrue(
                r.worker.mining.carried(Items.BUCKET) == 1, "Reload repeated water payment");
            h.succeed();
          }
          if (h.getTick() == 90)
            h.fail(
                "Paid fountain placement stalled: "
                    + r.worker.status()
                    + " / "
                    + current[0].reason);
        });
  }

  @GameTest(template = "empty", timeoutTicks = 2600)
  public static void complete_tree_preflight_and_reload(GameTestHelper h) {
    WorksiteGameTests.whole_tree_preflight_preserves_structural_wood_then_resumes_after_reload(h);
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void tree_cleanup_claim_survives_world_data_reload(GameTestHelper h) {
    Rig r = courtyard(h);
    var level = h.getLevel();
    BlockPos root = r.project.anchor.south(10);
    level.setBlock(root.below(), Blocks.DIRT.defaultBlockState(), 3);
    for (int y = 0; y < 6; y++)
      level.setBlock(root.above(y), Blocks.OAK_LOG.defaultBlockState(), 3);
    for (int x = -1; x <= 1; x++)
      for (int z = -1; z <= 1; z++)
        level.setBlock(
            root.offset(x, 6, z),
            Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1),
            2);
    r.project.trees.intercept(r.worker, root, level.getBlockState(root));
    h.assertTrue(r.project.trees.active(), "No cleanup journal");
    WorldData loaded =
        WorldData.load(WorldData.get(level).save(new net.minecraft.nbt.CompoundTag()));
    h.assertTrue(
        r.project.id.equals(loaded.reservations.get(root.asLong())),
        "World reload discarded tree cleanup claim");
    h.assertTrue(
        !loaded.reserve(List.of(root), UUID.randomUUID()),
        "Another worker claimed interrupted cleanup");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 100)
  public static void wand_drops_filled_tank_in_world(GameTestHelper h) {
    PortableFluidGameTests.tank_wand_preserves_fluid_ordinary_break_spills_and_evaporates(h);
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void flower_planting_requires_both_plant_tag_and_source_eligibility(
      GameTestHelper h) {
    Rig r = courtyard(h);
    var level = h.getLevel();
    var layout = new SiteLayout(r.project, level);
    List<Item> candidates =
        List.of(
            Items.DANDELION,
            Items.POPPY,
            Items.BLUE_ORCHID,
            Items.ALLIUM,
            Items.AZURE_BLUET,
            Items.RED_TULIP,
            Items.ORANGE_TULIP,
            Items.WHITE_TULIP,
            Items.PINK_TULIP,
            Items.OXEYE_DAISY,
            Items.CORNFLOWER,
            Items.LILY_OF_THE_VALLEY,
            Items.TORCHFLOWER,
            Items.SUNFLOWER,
            Items.LILAC,
            Items.ROSE_BUSH,
            Items.PEONY,
            Items.PITCHER_PLANT,
            Items.PINK_PETALS);
    List<String> eligible = new ArrayList<>();
    for (Item item : candidates)
      if (LuminaService.plantingStock(new ItemStack(item))) eligible.add(item.toString());
    System.out.println("COURTYARD_ELIGIBLE_FLOWERS " + eligible);
    h.assertTrue(eligible.size() == 19, "Vanilla eligibility changed: " + eligible);
    for (Item item :
        List.of(
            Items.WITHER_ROSE,
            Items.FLOWERING_AZALEA,
            Items.FLOWERING_AZALEA_LEAVES,
            Items.CHERRY_LEAVES,
            Items.MANGROVE_PROPAGULE,
            Items.OAK_SAPLING,
            PlantingTestFixtures.OTHER.get()))
      h.assertTrue(
          !LuminaService.plantingStock(new ItemStack(item)), "Invalid planting stock " + item);
    BlockPos pos = layout.plantingCells().get(0);
    level.setBlock(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState(), 3);
    r.worker.setJob(WorkerJob.LUMINARITON);
    r.worker.moveTo(Vec3.atBottomCenterOf(pos.east()));
    r.worker.setOnGround(true);
    for (Item item :
        List.of(
            PlantingTestFixtures.FLOWER.get(),
            PlantingTestFixtures.SEEDS.get(),
            Items.SUNFLOWER,
            Items.PINK_PETALS)) {
      r.worker.cargo.setStackInSlot(0, new ItemStack(item, 2));
      h.assertTrue(LuminaService.plant(r.worker, layout, pos, 0), "Plant failed " + item);
      h.assertTrue(r.worker.cargo.getStackInSlot(0).getCount() == 1, "Plant item debit incorrect");
      var state = level.getBlockState(pos);
      h.assertTrue(
          LuminaCollection.category(level, pos, state).equals("flowers"),
          "No actual source after placement");
      if (item == Items.SUNFLOWER)
        h.assertTrue(
            level.getBlockState(pos.above()).is(Blocks.SUNFLOWER), "Tall upper half missing");
      SourceReserves.get(level).debit(level, pos, state, "flowers", 1000000);
      h.assertTrue(DeadVegetation.isDead(level.getBlockState(pos)), "Flower did not exhaust");
      h.assertTrue(
          Block.getDrops(level.getBlockState(pos), level, pos, null).isEmpty(),
          "Dead flower produced drops");
      level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
      level.setBlock(pos.above(), Blocks.AIR.defaultBlockState(), 3);
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void runner_batches_routine_collections_and_keeps_single_item_requests(
      GameTestHelper h) {
    RunningGameTests.collection_waits_for_batch_and_takes_mixed_chest_contents(h);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void lumberton_clears_only_natural_leaf_blocking_adjacent_log(GameTestHelper h) {
    var level = h.getLevel();
    Lumberton worker = Automatons.LUMBERTON.get().create(level);
    worker.owner = UUID.randomUUID();
    worker.setJob(WorkerJob.LUMBERTON);
    worker.setNoAi(true);
    worker.tools.setStackInSlot(0, new ItemStack(Items.IRON_AXE));
    worker.activateTool(0);
    BlockPos ground = h.absolutePos(new BlockPos(4, 0, 5));
    level.setBlock(ground, Blocks.GRASS_BLOCK.defaultBlockState(), 3);
    worker.moveTo(Vec3.atBottomCenterOf(ground.above()).add(.4, 0, 0));
    worker.setOnGround(true);
    BlockPos log = ground.offset(2, 1, 0), leaf = ground.offset(1, 2, 0);
    level.setBlock(log, Blocks.OAK_LOG.defaultBlockState(), 3);
    var foliage = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1);
    level.setBlock(leaf, foliage, 2);
    h.assertTrue(!worker.inReach(log), "Fixture leaves do not obstruct reach");
    for (int i = 0; i < 4; i++) worker.forestryFoliage.tick(log);
    h.assertTrue(
        level.getBlockState(leaf).isAir() && worker.inReach(log),
        "Natural leaf did not clear to restore reach: " + worker.status());
    level.setBlock(leaf, foliage.setValue(LeavesBlock.PERSISTENT, true), 2);
    for (int i = 0; i < 5; i++) worker.forestryFoliage.tick(log);
    h.assertTrue(
        level.getBlockState(leaf).is(Blocks.OAK_LEAVES) && !worker.workIssue.isEmpty(),
        "Player foliage removed or not explained");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void tank_above_collector_conserves_fluid_through_capacity_and_reload(
      GameTestHelper h) {
    var level = h.getLevel();
    BlockPos at = h.absolutePos(new BlockPos(4, 1, 4));
    level.setBlock(at, Luminall.COLLECTOR.get().defaultBlockState(), 3);
    level.setBlock(at.above(), Luminall.TANK.get().defaultBlockState(), 3);
    LuminallTankBlockEntity collector = (LuminallTankBlockEntity) level.getBlockEntity(at),
        tank = (LuminallTankBlockEntity) level.getBlockEntity(at.above());
    collector.tank.fill(
        new net.minecraftforge.fluids.FluidStack(Luminall.SOURCE.get(), 37),
        net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
    collector.fillTankAbove();
    h.assertTrue(
        tank.tank.getFluidAmount() == 5 && collector.tank.getFluidAmount() == 32,
        "Wrong tank transfer rate");
    tank.load(tank.saveWithoutMetadata());
    collector.load(collector.saveWithoutMetadata());
    for (int i = 0; i < 10; i++) collector.fillTankAbove();
    h.assertTrue(
        tank.tank.getFluidAmount() == 37 && collector.tank.isEmpty(),
        "Reload lost or duplicated fluid");
    collector.tank.fill(
        new net.minecraftforge.fluids.FluidStack(Luminall.SOURCE.get(), 20),
        net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
    tank.tank.setFluid(
        new net.minecraftforge.fluids.FluidStack(Luminall.SOURCE.get(), tank.capacity() - 2));
    collector.fillTankAbove();
    collector.fillTankAbove();
    h.assertTrue(
        tank.tank.getFluidAmount() == tank.capacity() && collector.tank.getFluidAmount() == 18,
        "Full tank destroyed fluid");
    tank.tank.setFluid(
        new net.minecraftforge.fluids.FluidStack(
            net.minecraft.world.level.material.Fluids.WATER, 100));
    collector.fillTankAbove();
    h.assertTrue(
        tank.tank.getFluidAmount() == 100 && collector.tank.getFluidAmount() == 18,
        "Incompatible fluids mixed");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void all_professions_route_around_obstacles_on_lower_path_surfaces(
      GameTestHelper h) {
    for (int x = 0; x < 20; x++)
      for (int z = 0; z < 20; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.DIRT_PATH);
    for (int z = 0; z < 10; z++)
      for (int y = 1; y < 5; y++) h.setBlock(new BlockPos(8, y, z), Blocks.STONE);
    for (int job = 0; job <= WorkerJob.GUARDINGTON; job++) {
      Lumberton worker =
          (job == WorkerJob.GUARDINGTON ? Automatons.GUARDINGTON : Automatons.LUMBERTON)
              .get()
              .create(h.getLevel());
      worker.owner = UUID.randomUUID();
      worker.setJob(job);
      worker.setNoAi(true);
      BlockPos start = h.absolutePos(new BlockPos(4, 1, 5)),
          goal = h.absolutePos(new BlockPos(12, 1, 5));
      Vec3 point = WorkerMovement.standingPoint(worker, start);
      h.assertTrue(
          point != null && Math.abs(point.y - (start.getY() - .0625)) < .001,
          "Path floor mismatch");
      worker.moveTo(point);
      worker.setOnGround(true);
      var path = worker.getNavigation().createPath(goal, 0);
      h.assertTrue(path != null && path.canReach(), WorkerJob.name(job) + " failed detour");
      h.assertTrue(WorkerMovement.advances(worker, path, goal), "Usable path rejected");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void supply_trip_collects_needed_materials_from_multiple_shed_chests(
      GameTestHelper h) {
    WorksiteGameTests.builder_collects_multi_chest_load_before_returning(h);
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void cleanup_trip_fills_existing_partial_load(GameTestHelper h) {
    WorksiteGameTests.builder_cleanup_tops_up_cargo_before_home_trip(h);
  }

  @GameTest(template = "empty", timeoutTicks = 2200)
  public static void high_leaves_need_no_climbing_stock(GameTestHelper h) {
    WorksiteGameTests.builder_clears_sixteen_high_from_ground_without_climbing_blocks(h);
  }

  @GameTest(template = "empty", timeoutTicks = 2400)
  public static void idle_builder_returns_to_distant_shed(GameTestHelper h) {
    WorksiteGameTests.idle_builder_returns_from_distant_home_with_segmented_path(h);
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void coverage_rotates_and_old_saved_sites_keep_layout(GameTestHelper h) {
    for (Direction direction : Direction.Plane.HORIZONTAL) {
      BuildingProject p = new BuildingProject();
      p.anchor = h.absolutePos(new BlockPos(32, 1, 32));
      p.purpose = WorksitePurpose.LUMINA;
      p.front = direction;
      var layout = new SiteLayout(p, h.getLevel());
      h.assertTrue(
          layout.gardenCells().size() == 288 && layout.plantingCells().size() == 288,
          "Rotated coverage changed");
      for (var cell : layout.plantingCells())
        h.assertTrue(
            layout.collectors().stream().filter(c -> LuminaCollection.includes(c, cell, 4)).count()
                >= 1,
            "Missing source cell");
      p.approved = true;
      p.ready = true;
      p.totem = UUID.randomUUID();
      p.owner = UUID.randomUUID();
      WorldData.get(h.getLevel()).buildings.put(p.totem, p);
      h.assertTrue(
          layout.gardenCells().stream().allMatch(c -> SiteLayout.protectedBed(h.getLevel(), c)),
          "Bare decorative gardens unprotected");
      p.blueprintVersion = 3;
      var legacy = BuildingProject.load(p.save());
      h.assertTrue(
          new SiteLayout(legacy, h.getLevel()).beds().size() == 12,
          "Saved completed courtyard was replaced");
      p.blueprintVersion = 4;
      p.approved = false;
      p.completed.clear();
      h.assertTrue(
          BuildingProject.load(p.save()).blueprintVersion == 4,
          "Pending new courtyard reverted to legacy layout on reload");
      WorldData.get(h.getLevel()).buildings.remove(p.totem);
    }
    h.succeed();
  }

  private record Rig(Station site, BuildingProject project, Lumberton worker) {}

  private static Rig courtyard(GameTestHelper h) {
    for (int x = 0; x < 64; x++)
      for (int z = 0; z < 64; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.DIRT);
    BlockPos anchor = h.absolutePos(new BlockPos(32, 1, 32));
    h.getLevel().setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) h.getLevel().getBlockEntity(anchor);
    site.owner = UUID.randomUUID();
    site.logisticsHome = UUID.randomUUID();
    WorksiteGameTests.readyFixture(site, WorksitePurpose.LUMINA);
    var p = site.project();
    p.ready = false;
    p.approved = true;
    p.front = Direction.SOUTH;
    Lumberton worker = Automatons.LUMBERTON.get().create(h.getLevel());
    worker.owner = site.owner;
    worker.homeId = site.logisticsHome;
    worker.setJob(WorkerJob.BUILDINGTON);
    worker.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get()));
    worker.activateTool(0);
    worker.setNoAi(true);
    worker.setOnGround(true);
    h.assertTrue(p.claim(worker), "Builder claim failed");
    return new Rig(site, p, worker);
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void terrain_reuses_soil_pays_missing_fill_and_resumes_at_half_speed(
      GameTestHelper h) {
    Rig r = courtyard(h);
    var level = h.getLevel();
    var t = r.project.template(level);
    for (var e : t.terrain.entrySet()) {
      BlockPos pos = t.world(r.project.anchor, r.project.front, e.getKey());
      level.setBlock(
          pos,
          (e.getValue() == BuildingTemplate.Terrain.PATH ? Blocks.DIRT_PATH : Blocks.GRASS_BLOCK)
              .defaultBlockState(),
          2);
    }
    SiteLayout layout = new SiteLayout(r.project, level);
    BlockPos path = layout.logical(new BlockPos(11, -1, 10));
    BlockPos garden = layout.logical(new BlockPos(10, -1, 10));
    level.setBlock(path, Blocks.DIRT.defaultBlockState(), 2);
    level.setBlock(garden, Blocks.AIR.defaultBlockState(), 2);
    r.worker.moveTo(Vec3.atBottomCenterOf(path.above().south()));
    r.worker.setOnGround(true);
    r.worker.cargo.setStackInSlot(0, new ItemStack(Items.DIRT, 3));
    h.assertTrue(
        r.project.remaining(level).getOrDefault(Items.DIRT, 0) == 1,
        "Survey charged reusable soil");
    final BuildingProject[] current = {r.project};
    final long[] last = {-100};
    final int[] wear = {0};
    h.onEachTick(
        () -> {
          BuildingTerrain.prepare(current[0], r.worker, r.site);
          int damage = r.worker.activeTool().getDamageValue();
          if (damage != wear[0]) {
            h.assertTrue(damage == wear[0] + 1, "Multiple terrain actions in one tick");
            h.assertTrue(
                h.getTick() - last[0] >= 4,
                "Builder construction interval is faster than four ticks");
            last[0] = h.getTick();
            wear[0] = damage;
          }
          if (h.getTick() == 30) {
            h.assertTrue(
                level.getBlockState(path).is(Blocks.DIRT_PATH)
                    && level.getBlockState(garden).is(Blocks.GRASS_BLOCK),
                "Terrain unfinished: " + r.worker.status());
            h.assertTrue(
                r.worker.mining.carried(Items.DIRT) == 2 && damage == 3,
                "Fill or Hammer accounting incorrect");
            current[0] = BuildingProject.load(current[0].save());
            WorldData.get(level).buildings.put(r.site.identity, current[0]);
          }
          if (h.getTick() == 40) {
            h.assertTrue(
                r.worker.mining.carried(Items.DIRT) == 2 && damage == 3,
                "Reload repeated paid terrain work");
            h.succeed();
          }
        });
  }

  @GameTest(template = "empty", timeoutTicks = 200)
  public static void fountain_flows_into_basin_and_keeps_paths_dry(GameTestHelper h) {
    Rig r = courtyard(h);
    var level = h.getLevel();
    var t = r.project.template(level);
    for (var c : t.placements()) {
      BlockPos p = t.world(r.project.anchor, r.project.front, c.local());
      if (!p.equals(r.project.anchor))
        level.setBlock(p, c.state().rotate(t.rotationFor(r.project.front)), 3);
    }
    SiteLayout layout = new SiteLayout(r.project, level);
    h.runAtTickTime(
        120,
        () -> {
          h.assertTrue(
              level.getFluidState(layout.logical(new BlockPos(12, 3, 19))).isSource(),
              "Fountain source lost");
          for (int x = 11; x <= 13; x++)
            for (int z = 18; z <= 20; z++)
              if (x != 12 || z != 19)
                h.assertTrue(
                    !level.getFluidState(layout.logical(new BlockPos(x, 0, z))).isEmpty(),
                    "Fountain basin not filled");
          for (var e : t.terrain.entrySet()) {
            BlockPos p = t.world(r.project.anchor, r.project.front, e.getKey()).above();
            h.assertTrue(level.getFluidState(p).isEmpty(), "Fountain leaked onto ground at " + p);
          }
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 50)
  public static void combat_eyes_follow_weapon_engagement_and_power(GameTestHelper h) {
    var level = h.getLevel();
    Lumberton guard = Automatons.GUARDINGTON.get().create(level);
    guard.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5, 1, 5))));
    var first = EntityType.ZOMBIE.create(level);
    var second = EntityType.ZOMBIE.create(level);
    first.moveTo(guard.position().add(0, 0, 10));
    second.moveTo(guard.position().add(0, 0, 12));
    first.setInvulnerable(true);
    second.setInvulnerable(true);
    for (Item weapon : List.of(Items.BOW, Items.IRON_SWORD, Items.AIR)) {
      guard.tools.setStackInSlot(0, new ItemStack(weapon));
      guard.cargo.setStackInSlot(0, new ItemStack(Items.ARROW, 64));
      for (int i = 0; i < 24; i++) {
        guard.tickCount++;
        guard.combat.fight(i < 12 ? first : second);
        guard.combat.endTick();
        h.assertTrue(guard.combatEyes(), "Combat eyes flickered in pursuit, cooldown or retarget");
      }
    }
    second.discard();
    guard.combat.endTick();
    h.assertTrue(!guard.combatEyes(), "Removed target left red eyes");
    guard.combat.fight(first);
    guard.operating(0);
    guard.combat.endTick();
    h.assertTrue(!guard.combatEyes(), "Powered-down guard retained combat eyes");
    guard.operating(200);
    guard.tickCount++;
    guard.combat.endTick();
    h.assertTrue(!guard.combatEyes(), "Ended combat resumed on power restoration");
    h.succeed();
  }
}
