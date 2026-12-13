package dev.automatons;

import dev.luminancy.SourceReserves;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_work_recovery")
@PrefixGameTestTemplate(false)
public final class WorkRecoveryGameTests {
  @GameTest(template = "empty", timeoutTicks = 500)
  public static void guard_resumes_patrol_from_saved_wait_without_tower(GameTestHelper h) {
    guardWithoutTower(h, false);
  }

  @GameTest(template = "empty", timeoutTicks = 500)
  public static void emergency_guard_patrols_without_losing_recovery_state(GameTestHelper h) {
    guardWithoutTower(h, true);
  }

  private static void guardWithoutTower(GameTestHelper h, boolean emergency) {
    var r = GuardTowerGameTests.rig(h, Direction.NORTH);
    WorldData.get(h.getLevel()).buildings.remove(r.site().identity);
    var start = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8, 1, 8)));
    var w = GuardTowerGameTests.guard(h, r, start);
    w.setHealth(60);
    w.operating(156_900);
    var saved = new CompoundTag();
    saved.putBoolean("Active", true);
    w.towerVisit.load(saved);
    w.emergency.recovering = emergency;
    h.succeedWhen(() -> {
      h.assertTrue(!w.towerVisit.active, "Unavailable tower still owns the guard's task");
      h.assertTrue(w.status().startsWith("Patrolling"), "Not patrolling: " + w.status());
      h.assertTrue(w.position().distanceToSqr(start) > 9, "Patrol did not physically move");
      h.assertTrue(w.emergency.recovering == emergency, "Emergency state was dismissed");
      w.discard();
    });
  }

  @GameTest(template = "empty", timeoutTicks = 1000)
  public static void blocked_tower_is_rejected_and_guard_patrols(GameTestHelper h) {
    var r = GuardTowerGameTests.rig(h, Direction.NORTH);
    var l = h.getLevel();
    var b = r.project().bounds(l).inflate(1, 0, 1);
    int minX = (int) b.minX, maxX = (int) b.maxX;
    int minZ = (int) b.minZ, maxZ = (int) b.maxZ;
    for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++)
      if (x == minX || x == maxX || z == minZ || z == maxZ)
        for (int y = r.site().getBlockPos().getY(); y < r.site().getBlockPos().getY() + 5; y++)
          l.setBlock(new BlockPos(x, y, z), Blocks.BEDROCK.defaultBlockState(), 18);
    var w = GuardTowerGameTests.guard(h, r,
        Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(6, 1, 6))));
    w.setHealth(60);
    w.operating(156_900);
    w.towerVisit.active = true;
    boolean[] attempted = {false};
    Vec3[] resumed = {null};
    h.onEachTick(() -> {
      if (w.towerVisit.save().hasUUID("Tower")) attempted[0] = true;
      if (attempted[0] && !w.towerVisit.active && w.status().startsWith("Patrolling")) {
        if (resumed[0] == null) resumed[0] = w.position();
        if (w.position().distanceToSqr(resumed[0]) > 4) {
          w.discard();
          h.succeed();
        }
      }
      if (h.getTick() == 990) h.fail("Blocked tower held guard: " + w.status());
    });
  }

  private record Yard(Station home, Station site) {}

  private static Yard yard(GameTestHelper h) {
    h.getLevel().setDayTime(1000);
    for (int x = 0; x < 32; x++) for (int z = 0; z < 32; z++)
      h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
    h.setBlock(new BlockPos(3, 1, 3), Automatons.PEDESTAL.get());
    h.setBlock(new BlockPos(14, 1, 14), Automatons.TOTEM.get());
    var home = (Station) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(3, 1, 3)));
    var site = (Station) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(14, 1, 14)));
    home.owner = UUID.randomUUID();
    home.registerHome();
    site.owner = home.owner;
    site.logisticsHome = home.identity;
    WorksiteGameTests.readyFixture(site, WorksitePurpose.LUMBER);
    var chest = new BlockPos(13, 1, 14);
    h.setBlock(chest, Blocks.CHEST);
    site.chests.add(h.absolutePos(chest));
    site.storageComplete = true;
    return new Yard(home, site);
  }

  private static Lumberton lumberton(GameTestHelper h, Yard r, BlockPos at) {
    var w = Automatons.LUMBERTON.get().create(h.getLevel());
    w.owner = r.home.owner;
    w.home = r.home.getBlockPos();
    w.homeId = r.home.identity;
    w.homeDimension = h.getLevel().dimension().location().toString();
    w.moveTo(Vec3.atBottomCenterOf(h.absolutePos(at)));
    h.getLevel().addFreshEntity(w);
    w.tools.setStackInSlot(0, new ItemStack(Items.IRON_AXE));
    w.assign(r.site);
    return w;
  }

  private static BlockPos acacia(GameTestHelper h, boolean severed) {
    return acacia(h, severed, new BlockPos(20, 1, 20));
  }

  private static BlockPos acacia(GameTestHelper h, boolean severed, BlockPos base) {
    for (int y = severed ? 2 : 0; y < 5; y++) h.setBlock(base.above(y), Blocks.ACACIA_LOG);
    h.setBlock(base.offset(1, 5, 0), Blocks.ACACIA_LOG);
    h.setBlock(base.offset(2, 6, 0), Blocks.ACACIA_LOG);
    h.setBlock(base.offset(3, 6, 0), Blocks.ACACIA_LOG);
    for (int x = 0; x <= 5; x++) for (int z = -2; z <= 2; z++)
      h.setBlock(base.offset(x, 7, z), Blocks.ACACIA_LEAVES.defaultBlockState()
          .setValue(LeavesBlock.PERSISTENT, false).setValue(LeavesBlock.DISTANCE, 1));
    return h.absolutePos(base.above(severed ? 2 : 0));
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void angled_acacia_with_two_missing_logs_falls_as_one_tree(GameTestHelper h) {
    var r = yard(h);
    var root = acacia(h, true);
    var result = TreeFinder.work(h.getLevel(), root, r.site);
    h.assertTrue(result.tree() != null && !TreeFinder.loose(result.tree()),
        "Severed acacia not recognized: " + result.reason());
    h.assertTrue(result.tree().logs().size() == 6 && result.tree().baseCount() == 1,
        "Angled branches counted as separate trunks");
    var w = lumberton(h, r, new BlockPos(17, 1, 20));
    h.succeedWhen(() -> {
      var falls = h.getLevel().getEntitiesOfClass(Timber.class, new AABB(root).inflate(40),
          t -> w.owner.equals(t.owner));
      h.assertTrue(!falls.isEmpty(), "Severed acacia did not fall: " + w.diagnostic());
      h.assertTrue(falls.get(0).wood.size() == 6, "Acacia fall lost branches");
      w.setNoAi(true);
    });
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void severed_acacia_on_hillside_is_reached_and_felled(GameTestHelper h) {
    var r = yard(h);
    for (int x = 17; x < 32; x++) for (int z = 15; z < 27; z++)
      for (int y = 1; y <= Math.min(2, x - 16); y++)
        h.setBlock(new BlockPos(x, y, z), Blocks.GRASS_BLOCK);
    var root = acacia(h, true, new BlockPos(20, 3, 20));
    var tree = TreeFinder.work(h.getLevel(), root, r.site).tree();
    h.assertTrue(tree != null && tree.logs().size() == 6, "Hillside tree recognition failed");
    var w = lumberton(h, r, new BlockPos(14, 1, 20));
    h.succeedWhen(() -> {
      var falls = h.getLevel().getEntitiesOfClass(Timber.class, new AABB(root).inflate(40),
          t -> w.owner.equals(t.owner));
      h.assertTrue(!falls.isEmpty(), "Hillside tree did not fall: " + w.diagnostic());
      h.assertTrue(falls.get(0).wood.size() == 6, "Hillside fall lost wood");
      w.setNoAi(true);
    });
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void vanilla_grown_acacia_falls(GameTestHelper h) {
    RedesignGameTests.grown_acacia(h);
  }

  @GameTest(template = "empty", timeoutTicks = 5000)
  public static void high_loose_log_is_climbed_and_supports_recovered(GameTestHelper h) {
    RedesignGameTests.lumberton_climbs_to_high_log_and_recovers_blocks_after_reload(h);
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void loose_logs_are_harvested_and_building_logs_preserved(GameTestHelper h) {
    var r = yard(h);
    var low = new BlockPos(21, 1, 14);
    var floating = new BlockPos(20, 4, 18);
    var protectedLog = new BlockPos(18, 1, 10);
    h.setBlock(low, Blocks.STRIPPED_OAK_LOG);
    h.setBlock(floating, Blocks.ACACIA_LOG);
    h.setBlock(protectedLog, Blocks.OAK_LOG);
    SourceReserves.get(h.getLevel()).setPlacedLog(h.absolutePos(protectedLog).asLong(), true);
    var w = lumberton(h, r, new BlockPos(17, 1, 14));
    h.succeedWhen(() -> {
      h.assertTrue(h.getBlockState(low).isAir() && h.getBlockState(floating).isAir(),
          "Loose logs not harvested: " + w.diagnostic());
      h.assertTrue(h.getBlockState(protectedLog).is(Blocks.OAK_LOG), "Building log removed");
      w.setNoAi(true);
    });
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void touching_grounded_trees_are_not_merged(GameTestHelper h) {
    var r = yard(h);
    var root = acacia(h, false);
    for (int y = 0; y < 5; y++) h.setBlock(new BlockPos(21, 1 + y, 20), Blocks.ACACIA_LOG);
    h.assertTrue(TreeFinder.inspect(h.getLevel(), root, r.site).tree() == null,
        "Separate grounded trunks were merged");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 1000)
  public static void stalled_leaf_approach_releases_tree_and_harvests_other_logs(GameTestHelper h) {
    var r = yard(h);
    var root = acacia(h, false);
    for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++)
      if (Math.abs(x) == 2 || Math.abs(z) == 2)
        for (int y = 0; y <= 3; y++)
          h.getLevel().setBlock(root.offset(x, y, z), Blocks.ACACIA_LEAVES.defaultBlockState()
              .setValue(LeavesBlock.PERSISTENT, false).setValue(LeavesBlock.DISTANCE, 1), 18);
    var w = lumberton(h, r, new BlockPos(8, 1, 20));
    // Let selection succeed, then simulate a body jam that does not change the block path.
    // After the reservation is released, remove the jam and offer another reachable log.
    Vec3[] stuckAt = {null};
    boolean[] claimed = {false}, released = {false}, approachedLeaf = {false};
    var other = new BlockPos(16, 1, 18);
    h.onEachTick(() -> {
      var data = WorldData.get(h.getLevel());
      if (w.getUUID().equals(data.reservations.get(root.asLong()))) {
        claimed[0] = true;
        if (stuckAt[0] == null) {
          stuckAt[0] = w.position();
          // Seed the reported leaf-access state after normal tree selection/claiming.
          // Partial paths can otherwise select a trunk cut before its blocking leaves.
          try {
            var action = Lumberton.class.getDeclaredField("pendingAction");
            action.setAccessible(true);
            action.set(w, root.west(2));
          } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
          }
          w.resetWorkPath();
        }
      }
      if (w.status().equals("Travelling to obstructing leaves")) approachedLeaf[0] = true;
      if (!released[0] && claimed[0] && !w.getUUID().equals(data.reservations.get(root.asLong()))) {
        released[0] = true;
        h.setBlock(other, Blocks.STRIPPED_OAK_LOG);
        r.site.invalidateTrees();
      }
      if (claimed[0] && !released[0]) {
        w.setPos(stuckAt[0].x, w.getY(), stuckAt[0].z);
        w.setDeltaMovement(0, w.getDeltaMovement().y, 0);
      }
      if (released[0] && h.getBlockState(other).isAir()) {
        h.assertTrue(approachedLeaf[0], "Fixture did not exercise leaf approach");
        h.assertTrue(h.getLevel().getBlockState(root).is(Blocks.ACACIA_LOG),
            "Blocked tree felled before moving to other work");
        w.discard();
        h.succeed();
      }
      if (h.getTick() == 990) h.fail("Tree claim was not released: claimed=" + claimed[0] + " released=" + released[0]
          + " ground=" + w.onGround() + " " + w.diagnostic());
    });
  }
  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void courier_rounds_wizard_courtyard_corner(GameTestHelper h) {
    var r = yard(h);
    var l = h.getLevel();
    var anchor = h.absolutePos(new BlockPos(16, 1, 4));
    l.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 18);
    var site = (Station) l.getBlockEntity(anchor);
    site.owner = r.home.owner;
    site.logisticsHome = r.home.identity;
    WorksiteGameTests.readyFixture(site, WorksitePurpose.LUMINA);
    var p = site.project();
    p.front = Direction.SOUTH;
    for (var c : p.template(l).cells) if (!c.state().isAir()) {
      var pos = p.template(l).world(anchor, p.front, c.local());
      if (!pos.equals(anchor)) l.setBlock(pos, c.state().rotate(p.template(l).rotationFor(p.front)), 18);
    }
    var w = Automatons.LUMBERTON.get().create(l);
    w.owner = r.home.owner; w.homeId = r.home.identity; w.home = r.home.getBlockPos();
    w.setJob(WorkerJob.RUNNERTON);
    w.moveTo(Vec3.atBottomCenterOf(anchor.offset(-4, 0, 6)).add(-.166, 0, -.008));
    w.setOnGround(true);
    var target = p.chests(l).get(0);
    h.onEachTick(() -> {
      w.tickCount++;
      if (w.tickCount % 5 == 0) w.travelTo(target, "Fetching supplies", "Collecting supplies");
      w.worksiteAccess.motionTick();
      w.getNavigation().tick(); w.getMoveControl().tick();
      w.travel(new Vec3(w.xxa, w.yya, w.zza));
      if (w.getY() >= new SiteLayout(p, l).feature("upper_dismount").getY() - .1) h.succeed();
      if (h.getTick() == 1190) h.fail("Wizard corner stalled: " + w.position() + " " + w.status());
    });
  }

}
