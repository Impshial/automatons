package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_shelter")
@PrefixGameTestTemplate(false)
public final class ShelterGameTests {
  @GameTest(template = "empty", batch = "guard", timeoutTicks = 100)
  public static void enclosed_lumber_layout_keeps_storage_access_in_all_rotations(GameTestHelper h) {
    var level = h.getLevel();
    int index = 0;
    for (Direction front : Direction.Plane.HORIZONTAL) {
      BuildingProject project = new BuildingProject();
      project.purpose = WorksitePurpose.LUMBER; project.front = front;
      project.anchor = h.absolutePos(new BlockPos(20 + (index % 2) * 40, 1, 20 + (index / 2) * 40));
      index++;
      var template = project.template(level);
      for (BlockPos floor : BlockPos.betweenClosed(project.anchor.offset(-12, -1, -12), project.anchor.offset(12, -1, 12)))
        level.setBlock(floor, Blocks.GRASS_BLOCK.defaultBlockState(), 3);
      for (var cell : template.cells)
        level.setBlock(template.world(project.anchor, front, cell.local()), cell.state().rotate(template.rotationFor(front)), 3);
      BlockPos door = project.at(level, 4, 1, 1), inside = project.at(level, 4, 1, 4);
      Lumberton w = worker(h, WorkerJob.LUMBERTON, door.relative(front, 2));
      w.setNoAi(true); w.setOnGround(true);
      h.assertTrue(level.getBlockState(door).is(Blocks.OAK_DOOR),
          "Lumber Yard door missing: " + front + " " + level.getBlockState(door));
      h.assertTrue(ShelterFinder.enclosed(w, inside), "Lumber Yard is not enclosed: " + front);
      w.doors.open(door);
      var path = w.getNavigation().createPath(inside, 0);
      h.assertTrue(path != null && path.canReach(), "Lumber Yard entrance blocked: " + front);
      w.moveTo(Vec3.atBottomCenterOf(inside));
      for (BlockPos chest : project.chests(level))
        h.assertTrue(w.canReach(chest), "Lumber storage inaccessible: " + front + " " + chest);
      h.assertTrue(template.materials.getOrDefault(Items.OAK_DOOR, 0) == 1, "Wrong door material cost");
      w.discard();
    }
    BuildingProject old = new BuildingProject(); old.purpose = WorksitePurpose.LUMBER; old.blueprintVersion = 4;
    h.assertTrue(!old.template(level).materials.containsKey(Items.OAK_DOOR), "Saved Lumber Yard changed layout");
    h.succeed();
  }
  @GameTest(template = "empty", batch = "guard", timeoutTicks = 60)
  public static void master_material_table_matches_every_schematic_cost(GameTestHelper h) {
    Set<String> actual = new TreeSet<>();
    for (String blueprint : ConstructionMaterials.blueprints())
      for (var item : BuildingTemplate.load(h.getLevel(), blueprint).materials.keySet())
        actual.add(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString());
    h.assertTrue(actual.equals(ConstructionMaterials.items()),
        "Master list differs from actual construction costs: " + actual);
    h.assertTrue(ConstructionMaterials.contains(new ItemStack(Items.DIRT))
        && ConstructionMaterials.contains(new ItemStack(Items.WATER_BUCKET))
        && ConstructionMaterials.contains(new ItemStack(Items.STONE_AXE))
        && !ConstructionMaterials.contains(new ItemStack(Items.IRON_AXE)), "Incorrect reserve classification");
    h.succeed();
  }
  @GameTest(template = "empty", batch = "night", timeoutTicks = 100)
  public static void recalled_guard_stays_outdoors_at_night(GameTestHelper h) {
    BlockPos door = house(h);
    Lumberton guard = worker(h, WorkerJob.GUARDINGTON, door.north(4));
    guard.setNoAi(true);
    guard.home = door.south(5);
    guard.homeId = UUID.randomUUID();
    h.assertTrue(Threats.afterDusk(h.getLevel()), "Fixture is not at dusk");
    h.assertTrue(!guard.threats.tick() && !guard.threats.escaping, "Guard tried to shelter");
    h.assertTrue(guard.guarding.forbidden(door) && guard.guarding.forbidden(door.south(3)),
        "Guard permits indoor or doorway navigation");
    h.assertTrue(!DoorSafety.safeToOpen(guard, door), "Guard can open a door");
    guard.guarding.tick(true);
    var path = guard.getNavigation().getPath();
    if (path != null) for (int i = 0; i < path.getNodeCount(); i++)
      h.assertTrue(!guard.guarding.forbidden(path.getNode(i).asBlockPos()), "Recall route enters building");
    h.assertTrue(!guard.status().contains("indoors"), "Recall sent guard inside");
    guard.discard(); h.succeed();
  }

  @GameTest(template = "empty", batch = "guard", timeoutTicks = 100)
  public static void doors_close_after_entry_exit_and_wait_for_other_workers(GameTestHelper h) {
    BlockPos door = house(h);
    Lumberton w = worker(h, WorkerJob.LUMBERTON, door.north(2));
    w.setNoAi(true);
    w.doors.open(door);
    h.assertTrue(h.getLevel().getBlockState(door).getValue(DoorBlock.OPEN), "Entry door did not open");
    Lumberton following = worker(h, WorkerJob.MININGTON, door);
    following.setNoAi(true);
    w.moveTo(Vec3.atBottomCenterOf(door.south(2)));
    h.assertTrue(!w.doors.closeWhenClear(door), "Door closed on following worker");
    following.discard();
    h.runAtTickTime(WorkerDoors.CLOSE_DELAY + 5, () -> {
      h.assertTrue(!h.getLevel().getBlockState(door).getValue(DoorBlock.OPEN), "Door left open after entry");
      w.doors.open(door.above());
      h.assertTrue(h.getLevel().getBlockState(door).getValue(DoorBlock.OPEN), "Exit door did not open");
      w.moveTo(Vec3.atBottomCenterOf(door.north(2)));
      w.getNavigation().stop();
    });
    h.runAtTickTime(2 * WorkerDoors.CLOSE_DELAY + 10, () -> {
      h.assertTrue(!h.getLevel().getBlockState(door).getValue(DoorBlock.OPEN), "Door left open after exit");
      w.discard(); h.succeed();
    });
  }
  @BeforeBatch(batch = "defaultBatch")
  public static void daylight(net.minecraft.server.level.ServerLevel level) {
    level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
    level.setDayTime(6000);
  }
  @BeforeBatch(batch = "guard")
  public static void guardDaylight(net.minecraft.server.level.ServerLevel level) { daylight(level); }
  @BeforeBatch(batch = "night")
  public static void dusk(net.minecraft.server.level.ServerLevel level) {
    // Completed daytime tests leave live fixtures; they must not consume the next batch's
    // shelter claims/path budget or all migrate into its houses when time changes.
    List<Entity> previous = new ArrayList<>();
    level.getAllEntities().forEach(e -> { if (e instanceof Mob) previous.add(e); });
    previous.forEach(Entity::discard);
    level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
    level.setDayTime(12000);
  }

  @AfterBatch(batch = "night")
  public static void morning(net.minecraft.server.level.ServerLevel level) {
    level.setDayTime(6000);
    level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(true, level.getServer());
  }

  private static BlockPos house(GameTestHelper h) {
    for (int x = 3; x <= 26; x++) for (int z = 3; z <= 26; z++)
      h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
    for (int x = 13; x <= 22; x++) for (int z = 12; z <= 22; z++)
      for (int y = 1; y <= 4; y++)
        h.setBlock(new BlockPos(x, y, z), y == 4 || x == 13 || x == 22 || z == 12 || z == 22
            ? Blocks.OAK_PLANKS : Blocks.AIR);
    BlockPos door = h.absolutePos(new BlockPos(17, 1, 12));
    h.getLevel().setBlock(door, Blocks.OAK_DOOR.defaultBlockState()
        .setValue(DoorBlock.FACING, Direction.SOUTH), 3);
    h.getLevel().setBlock(door.above(), Blocks.OAK_DOOR.defaultBlockState()
        .setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 3);
    return door;
  }

  private static Lumberton worker(GameTestHelper h, int job, BlockPos at) {
    Lumberton w = (job == WorkerJob.GUARDINGTON ? Automatons.GUARDINGTON : Automatons.LUMBERTON)
        .get().create(h.getLevel());
    w.owner = UUID.randomUUID();
    w.setJob(job);
    w.operating(200000);
    w.moveTo(Vec3.atBottomCenterOf(at));
    h.getLevel().addFreshEntity(w);
    return w;
  }

  @GameTest(template = "empty", batch = "creeperSight", timeoutTicks = 400)
  public static void creeper_sight_interrupts_work_and_worker_takes_shelter(GameTestHelper h) {
    var level = h.getLevel();
    daylight(level);
    BlockPos door = house(h);
    var w = worker(h, WorkerJob.BUILDINGTON, door.north(2));
    var creeper = EntityType.CREEPER.create(level);
    creeper.moveTo(Vec3.atBottomCenterOf(door.north(9)));
    creeper.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
    level.addFreshEntity(creeper);
    var cow = EntityType.COW.create(level);
    cow.setNoAi(true);
    cow.moveTo(creeper.position().add(8, 0, 0));
    level.addFreshEntity(cow);
    creeper.setTarget(cow);
    var hidden = worker(h, WorkerJob.RUNNERTON, door.south(4).east(4));
    hidden.setNoAi(true);
    long[] entered = {-1};
    boolean[] ran = {false};
    h.onEachTick(() -> {
      h.assertTrue(!hidden.threats.hidingFromCreeper(), "Creeper saw through the shelter wall");
      ran[0] |= w.isSprinting() && w.threats.attackedRecently();
      if (entered[0] < 0 && w.threats.stayingInside() && w.getZ() > door.getZ() + 1) {
        h.assertTrue(ran[0] && w.getLastHurtByMob() == null, "Worker did not flee on sight before damage");
        entered[0] = h.getTick();
        creeper.discard();
      }
      if (entered[0] >= 0 && !w.threats.escaping && !w.isSprinting()) {
        hidden.discard(); cow.discard(); w.discard(); h.succeed();
      }
      if (h.getTick() == 375) h.fail("Worker at " + w.position() + " activity " + w.status());
    });
  }

  @GameTest(template = "empty", batch = "night", timeoutTicks = 2200)
  public static void non_guard_professions_enter_at_dusk_hold_and_resume(GameTestHelper h) {
    BlockPos door = house(h);
    var level = h.getLevel();
    for (int x = -1; x <= 3; x++) for (int z = -1; z <= 3; z++) {
      var chunk = new net.minecraft.world.level.ChunkPos(door.offset(x * 16, 0, z * 16));
      level.setChunkForced(chunk.x, chunk.z, true);
    }
    int[] job = {0};
    Lumberton[] current = {null};
    long[] entered = {-1}, started = {0};
    boolean[] dawn = {false};
    h.onEachTick(() -> {
      if (current[0] == null) {
        current[0] = worker(h, job[0], door.north(3));
        if (job[0] == WorkerJob.GUARDINGTON - 1) current[0].operating(1500);
        started[0] = h.getTick();
        entered[0] = -1;
      }
      Lumberton w = current[0];
      if (h.getTick() % 10 == 0) {
        var path = w.getNavigation().getPath();
        var control = w.getMoveControl();
        System.out.println("NIGHT_SHELTER job=" + job[0]
          + " door=" + door + " status=" + w.status() + " pos=" + w.position()
          + " target=" + w.getNavigation().getTargetPos()
          + " next=" + (path == null || path.isDone() ? "none" : path.getNextNodePos())
          + " wanted=" + control.getWantedX() + "," + control.getWantedY() + "," + control.getWantedZ()
          + " yaw=" + w.getYRot() + " velocity=" + w.getDeltaMovement());
      }
      if (h.getTick() - started[0] > 140)
        h.fail("Night shelter failed for profession " + job[0] + ": " + w.status() + " at " + w.position());
      if (!dawn[0] && w.threats.stayingInside()) {
        h.assertTrue(w.getZ() > door.getZ() + 1, "Claimed shelter before entering");
        h.assertTrue(!DoorSafety.safeToOpen(w, door), "Resting worker reopened door at night");
        if (entered[0] < 0) entered[0] = h.getTick();
        if (h.getTick() - entered[0] < WorkerDoors.CLOSE_DELAY + 5) return;
        h.assertTrue(!level.getBlockState(door).getValue(DoorBlock.OPEN), "Door left open overnight");
        if (job[0] < WorkerJob.GUARDINGTON - 1) {
          w.discard(); current[0] = null; job[0]++; return;
        }
        w.operating(200000);
        level.setDayTime(0);
        dawn[0] = true;
        started[0] = h.getTick();
      }
      if (dawn[0] && !w.threats.escaping) {
        h.assertTrue(!Threats.afterDusk(level), "Dawn still classified as night");
        w.discard(); h.succeed();
      }
    });
  }

  @GameTest(template = "empty", batch = "guard", timeoutTicks = 100)
  public static void guard_targets_mod_categories_player_attackers_and_clears_safe_block(GameTestHelper h) {
    var level = h.getLevel();
    Lumberton guard = worker(h, WorkerJob.GUARDINGTON, h.absolutePos(new BlockPos(10, 1, 10)));
    guard.setNoAi(true);
    var creeper = EntityType.CREEPER.create(level);
    var cow = EntityType.COW.create(level);
    var player = net.minecraftforge.common.util.FakePlayerFactory.get(level,
        new com.mojang.authlib.GameProfile(UUID.randomUUID(), "ShelterTest"));
    h.assertTrue(Threats.guardTarget(guard, creeper), "Guard still excludes hostile types");
    h.assertTrue(!Threats.guardTarget(guard, cow), "Guard attacks peaceful livestock");
    cow.setTarget(player);
    h.assertTrue(Threats.guardTarget(guard, cow), "Guard ignores a mob attacking a player");
    BlockPos obstacle = guard.blockPosition().east();
    level.setBlock(obstacle, Blocks.OAK_LEAVES.defaultBlockState(), 3);
    guard.guarding.recovery.tick(obstacle.east(4));
    h.runAtTickTime(45, () -> {
      guard.guarding.recovery.tick(obstacle.east(4));
      h.assertTrue(level.getBlockState(obstacle).isAir(), "Guard did not clear blocking natural leaves");
      level.setBlock(obstacle, Blocks.OAK_LEAVES.defaultBlockState(), 3);
      WorldData.get(level).placedBlocks.add(obstacle.asLong());
    });
    h.runAtTickTime(70, () -> {
      guard.guarding.recovery.tick(obstacle.east(4));
      h.assertTrue(level.getBlockState(obstacle).is(Blocks.OAK_LEAVES), "Guard damaged a player-placed block");
      WorldData.get(level).placedBlocks.remove(obstacle.asLong());
      guard.discard(); h.succeed();
    });
  }
  @GameTest(template = "empty", batch = "guard", timeoutTicks = 40)
  public static void town_snapshot_groups_live_workers_and_isolates_other_owners(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos homePos = h.absolutePos(new BlockPos(5, 1, 5));
    level.setBlock(homePos, Automatons.PEDESTAL.get().defaultBlockState(), 3);
    Station home = (Station) level.getBlockEntity(homePos);
    home.owner = UUID.randomUUID(); home.registerHome();
    BuildingProject project = new BuildingProject();
    project.anchor = homePos.east(8); project.owner = home.owner; project.home = home.identity;
    project.totem = UUID.randomUUID(); project.purpose = WorksitePurpose.HUNT; project.ready = true;
    WorldData.get(level).buildings.put(project.totem, project);
    Lumberton hunter = worker(h, WorkerJob.HUNTERTON, homePos.south(3));
    hunter.setNoAi(true); hunter.setNoGravity(true);
    hunter.owner = home.owner; hunter.homeId = home.identity; hunter.home = homePos; hunter.totemId = project.totem;
    hunter.setHealth(17); hunter.operating(123000);
    hunter.blocked(homePos, "Example obstruction", "Clear the marked obstruction.");
    WorkerIdentity.update(hunter, "Deployed");
    Lumberton guard = worker(h, WorkerJob.GUARDINGTON, homePos.south(7));
    guard.owner = home.owner; guard.homeId = home.identity; WorkerIdentity.update(guard, "Deployed");
    Lumberton stranger = worker(h, WorkerJob.HUNTERTON, homePos.south(9));
    stranger.homeId = home.identity; WorkerIdentity.update(stranger, "Deployed");
    var town = TownOverview.describe(home);
    h.assertTrue(town.getList("Buildings", 10).size() == 1, "Building missing");
    var workers = town.getList("Buildings", 10).getCompound(0).getList("Workers", 10);
    h.assertTrue(workers.size() == 1 && workers.getCompound(0).getFloat("Health") == 17
        && workers.getCompound(0).getInt("Operating") == 123000, "Live worker vitals incorrect");
    h.assertTrue(town.getList("Guards", 10).size() == 1 && town.getList("Errors", 10).size() == 1
        && town.getList("Unassigned", 10).isEmpty(), "Grouping, privacy or errors incorrect");
    hunter.setPos(hunter.position().add(3, 0, 0));
    var fresh = TownOverview.describe(home).getList("Buildings", 10).getCompound(0).getList("Workers", 10).getCompound(0);
    h.assertTrue(fresh.getString("Location").equals(hunter.blockPosition().toShortString()), "Location came from stale ledger");
    hunter.discard(); guard.discard(); stranger.discard();
    WorldData.get(level).buildings.remove(project.totem);
    h.succeed();
  }
  @GameTest(template = "empty", batch = "guard", timeoutTicks = 40)
  public static void hunter_keeps_partial_cargo_in_wilderness(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos pos = h.absolutePos(new BlockPos(8, 1, 8));
    level.setBlock(pos, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) level.getBlockEntity(pos);
    site.owner = UUID.randomUUID(); site.purpose = WorksitePurpose.HUNT;
    Lumberton hunter = worker(h, WorkerJob.HUNTERTON, pos.east(25));
    hunter.setNoAi(true); hunter.setNoGravity(true); hunter.owner = site.owner; hunter.home = pos;
    hunter.tools.setStackInSlot(0, new ItemStack(Items.IRON_SWORD));
    hunter.cargo.setStackInSlot(0, new ItemStack(Items.BEEF, 7));
    h.assertTrue(!hunter.hunting.nearBuilding(site), "Distant hunter considered near building");
    hunter.hunting.tick(site);
    h.assertTrue(hunter.cargo.getStackInSlot(0).getCount() == 7 && !hunter.status().equals("Storing cargo"),
        "Partial cargo caused a return trip");
    hunter.moveTo(Vec3.atBottomCenterOf(pos.east(20)));
    h.assertTrue(hunter.hunting.nearBuilding(site), "Twenty-block opportunistic deposit excluded");
    hunter.discard(); h.succeed();
  }
  @GameTest(template = "empty", batch = "guard", timeoutTicks = 100)
  public static void injured_guard_retaliates_instead_of_freezing(GameTestHelper h) {
    var level = h.getLevel();
    for (int x = 4; x <= 17; x++) for (int z = 4; z <= 17; z++)
      h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
    Lumberton guard = worker(h, WorkerJob.GUARDINGTON, h.absolutePos(new BlockPos(10, 1, 10)));
    guard.setHealth(3);
    guard.tools.setStackInSlot(0, new ItemStack(Items.IRON_SWORD));
    var attacker = EntityType.HUSK.create(level);
    attacker.setNoAi(true); attacker.moveTo(guard.position().add(2, 0, 0)); level.addFreshEntity(attacker);
    h.assertTrue(guard.hurt(level.damageSources().mobAttack(attacker), 1), "Fixture attack failed");
    h.succeedWhen(() -> {
      h.assertTrue(attacker.getHealth() < attacker.getMaxHealth(), "Guard failed to retaliate at low health");
      guard.discard(); attacker.discard();
    });
  }
}
