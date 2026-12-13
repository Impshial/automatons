package dev.automatons;

import dev.luminancy.Luminall;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_quarry_coordination")
@PrefixGameTestTemplate(false)
public final class GuardTowerUpdateGameTests {
  private static Lumberton openGround(GameTestHelper h) {
    BlockPos origin = h.absolutePos(BlockPos.ZERO);
    for (int x = origin.getX() >> 4; x <= (origin.getX() + 32) >> 4; x++)
      for (int z = origin.getZ() >> 4; z <= (origin.getZ() + 32) >> 4; z++)
        h.getLevel().setChunkForced(x, z, true);
    for (int x = 0; x < 32; x++)
      for (int z = 0; z < 32; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
    var w = Automatons.GUARDINGTON.get().create(h.getLevel());
    w.owner = java.util.UUID.randomUUID();
    w.setJob(WorkerJob.GUARDINGTON);
    w.operating(WorkerEnergy.CAPACITY);
    w.setNoAi(true);
    w.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 1, 4))));
    w.setOnGround(true);
    h.getLevel().addFreshEntity(w);
    return w;
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void charge_healing_reserve_events_cadence_and_reload(GameTestHelper h) {
    var w = openGround(h);
    w.setHealth(10);
    w.operating(20_000);
    h.assertTrue(
        w.towerVisit.healWithCharge() == 0 && w.getHealth() == 10,
        "Healing spent the retained twenty charge");
    w.operating(25_000);
    h.assertTrue(
        w.towerVisit.healWithCharge() == 1 && w.operating() == 20_000,
        "One health point must cost exactly five charge");
    w.operating(22_500);
    w.towerVisit.load(w.towerVisit.save());
    h.assertTrue(w.towerVisit.healWithCharge() == 0, "Reload bypassed healing cadence");
    h.runAfterDelay(
        20,
        () -> {
          h.assertTrue(
              w.towerVisit.healWithCharge() == .5f
                  && w.operating() == 20_000
                  && w.getHealth() == 11.5f,
              "Partial healing crossed the reserve or lost charge");
          w.operating(40_000);
        });
    h.runAfterDelay(
        40,
        () -> {
          java.util.function.Consumer<net.minecraftforge.event.entity.living.LivingHealEvent>
              cancel =
                  event -> {
                    if (event.getEntity() == w) event.setCanceled(true);
                  };
          net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(cancel);
          try {
            h.assertTrue(
                w.towerVisit.healWithCharge() == 0 && w.operating() == 40_000,
                "Rejected healing consumed charge");
          } finally {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(cancel);
          }
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void injured_guard_leaves_hole_and_recovers_in_tower(GameTestHelper h) {
    var r = GuardTowerGameTests.rig(h, Direction.NORTH);
    var entrance = BuildingEntrances.settlement(r.project(), h.getLevel()).door();
    var position = GuardDoor.seam(entrance, h.getLevel().getBlockState(entrance)).add(0, -1, -5);
    position = new Vec3(Math.floor(position.x), position.y, Math.floor(position.z));
    for (int x = -1; x <= 0; x++)
      for (int z = -1; z <= 0; z++) {
        var at = BlockPos.containing(position).offset(x, 0, z);
        h.getLevel().setBlock(at, Blocks.AIR.defaultBlockState(), 3);
        h.getLevel().setBlock(at.below(), Blocks.STONE.defaultBlockState(), 3);
      }
    var w = GuardTowerGameTests.guard(h, r, position);
    h.assertTrue(
        h.getLevel().noCollision(w, w.getBoundingBox()),
        "Recovery fixture spawned inside the hole wall");
    w.setHealth(10);
    w.operating(WorkerEnergy.CAPACITY);
    var stock = Storage.handler(h.getLevel(), r.project().chests(h.getLevel()).get(0), r.site());
    stock.insertItem(30, new ItemStack(Luminall.BOTTLE.get()), false);
    boolean[] entered = {false};
    h.getLevel().setDayTime(6000);
    h.onEachTick(
        () -> {
          if (r.project().bounds(h.getLevel()).contains(w.position())) entered[0] = true;
          if (!entered[0])
            h.assertTrue(w.getHealth() <= 10, "Available tower bypassed for outdoor healing");
          h.assertTrue(w.operating() >= 20_000, "Healing spent reserve");
          if (entered[0] && !w.towerVisit.active && w.getHealth() >= 60 && w.operating() >= 200_000)
            h.succeed();
          if (h.getTick() % 300 == 0)
            System.out.println(
                "TOWER_HOLE "
                    + w.position()
                    + " "
                    + w.status()
                    + " "
                    + w.getHealth()
                    + " "
                    + w.operating()
                    + " path="
                    + w.getNavigation().getPath()
                    + " next="
                    + (w.getNavigation().getPath() == null || w.getNavigation().getPath().isDone()
                        ? "none"
                        : w.getNavigation().getPath().getNextEntityPos(w))
                    + " control="
                    + w.getMoveControl().getWantedX()
                    + ","
                    + w.getMoveControl().getWantedY()
                    + ","
                    + w.getMoveControl().getWantedZ()
                    + " collision="
                    + w.horizontalCollision);
        });
  }

  @GameTest(template = "empty", timeoutTicks = 300)
  public static void guard_arrows_wait_for_range_and_hit_reachable_target(GameTestHelper h) {
    var w = openGround(h);
    w.tools.setStackInSlot(0, new ItemStack(Items.BOW));
    w.cargo.setStackInSlot(0, new ItemStack(Items.ARROW, 16));
    var target = net.minecraft.world.entity.EntityType.HUSK.create(h.getLevel());
    target.setNoAi(true);
    target.setPos(w.position().add(23, 0, 0));
    h.getLevel().addFreshEntity(target);
    h.assertTrue(!w.combat.shotClear(target), "Unreachable bow range accepted");
    for (int tick = 0; tick < 80; tick++) {
      w.tickCount++;
      w.combat.fight(target);
    }
    h.assertTrue(
        w.cargo.getStackInSlot(0).getCount() == 16
            && w.tools.getStackInSlot(0).getDamageValue() == 0,
        "Out-of-range shot consumed arrows or bow durability");
    w.getNavigation().stop();
    ((WorkerMoveControl) w.getMoveControl()).stop();
    target.setPos(w.position().add(12, 0, 0));
    h.assertTrue(w.combat.shotClear(target), "Reachable target rejected");
    float health = target.getHealth();
    h.onEachTick(
        () -> {
          w.combat.fight(target);
          w.tickCount += 20;
          w.combat.fight(target);
          if (h.getTick() % 50 == 0)
            System.out.println(
                "BOW_TEST ammo="
                    + w.cargo.getStackInSlot(0).getCount()
                    + " hp="
                    + target.getHealth()
                    + " state="
                    + w.status()
                    + " arrows="
                    + h
                        .getLevel()
                        .getEntitiesOfClass(
                            net.minecraft.world.entity.projectile.AbstractArrow.class,
                            w.getBoundingBox().inflate(25))
                        .stream()
                        .map(a -> a.position().toString())
                        .toList());
          if (target.getHealth() < health) {
            h.assertTrue(
                w.cargo.getStackInSlot(0).getCount() < 16,
                "Real arrow hit did not consume ammunition");
            h.succeed();
          }
        });
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void wide_guard_smooths_open_diagonal_without_cutting_solid_corner(
      GameTestHelper h) {
    var w = openGround(h);
    var goal = h.absolutePos(new BlockPos(16, 1, 16));
    var path = w.getNavigation().createPath(goal, 0);
    h.assertTrue(path != null && path.canReach(), "Open diagonal route missing");
    w.getNavigation().moveTo(path, 1);
    w.getNavigation().tick();
    h.assertTrue(
        path.getNextNodeIndex() > 1, "Guard retained one-block left/right stair-step route");
    var obstacle = h.absolutePos(new BlockPos(7, 1, 7));
    for (int y = 0; y < 3; y++)
      h.getLevel().setBlock(obstacle.above(y), Blocks.STONE.defaultBlockState(), 3);
    w.getNavigation().stop();
    path = w.getNavigation().createPath(goal, 0);
    h.assertTrue(path != null && path.canReach(), "Guard cannot route around corner");
    w.getNavigation().moveTo(path, 1);
    w.getNavigation().tick();
    Vec3 next = path.getNextEntityPos(w);
    h.assertTrue(
        !h.getLevel()
            .getBlockCollisions(w, w.getBoundingBox().expandTowards(next.subtract(w.position())))
            .iterator()
            .hasNext(),
        "Smoothed route clipped a solid corner");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 300)
  public static void diagonal_guard_trip_does_not_repeat_left_right_turns(GameTestHelper h) {
    var w = openGround(h);
    var goal = h.absolutePos(new BlockPos(16, 1, 16));
    var path = w.getNavigation().createPath(goal, 0);
    h.assertTrue(path != null && path.canReach(), "Diagonal path missing");
    w.getNavigation().moveTo(path, 1);
    float[] yaw = {w.getYRot()};
    int[] turns = {0};
    h.onEachTick(
        () -> {
          w.getNavigation().tick();
          w.getMoveControl().tick();
          if (h.getTick() > 4
              && Math.abs(net.minecraft.util.Mth.wrapDegrees(w.getYRot() - yaw[0])) > 45)
            turns[0]++;
          yaw[0] = w.getYRot();
          // Real collision/friction travel without the patrol brain choosing another destination.
          w.setNoAi(false);
          w.travel(new Vec3(w.xxa, w.yya, w.zza));
          w.setNoAi(true);
          if (w.position().distanceToSqr(Vec3.atBottomCenterOf(goal)) < 1.5) {
            h.assertTrue(turns[0] <= 3, "Guard repeatedly alternated direction: " + turns[0]);
            System.out.println("GUARD_DIAGONAL turns=" + turns[0] + " ticks=" + h.getTick());
            h.succeed();
          }
        });
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void first_paid_chest_is_single_then_merges_at_all_rotations(GameTestHelper h) {
    for (Direction front : Direction.Plane.HORIZONTAL) {
      var r = GuardTowerGameTests.rig(h, front);
      var w = GuardTowerGameTests.guard(h, r, Vec3.atBottomCenterOf(r.site().getBlockPos()));
      w.setNoAi(true);
      var chests = r.project().chests(h.getLevel());
      var first = chests.get(0);
      var second = chests.get(1);
      var firstState = h.getLevel().getBlockState(first);
      var secondState = h.getLevel().getBlockState(second);
      h.getLevel().setBlock(first, Blocks.AIR.defaultBlockState(), 3);
      h.getLevel().setBlock(second, Blocks.AIR.defaultBlockState(), 3);
      h.assertTrue(MiningRules.place(w, first, firstState), "First chest placement rejected");
      h.assertTrue(
          h.getLevel().getBlockState(first).getValue(ChestBlock.TYPE) == ChestType.SINGLE,
          "Incomplete pair rendered as half chest at " + front);
      var original = (ChestBlockEntity) h.getLevel().getBlockEntity(first);
      original.setItem(0, new ItemStack(Items.DIAMOND, 7));
      h.assertTrue(MiningRules.place(w, second, secondState), "Second chest placement rejected");
      var joined = Storage.handler(h.getLevel(), first, r.site());
      h.assertTrue(joined != null && joined.getSlots() == 54, "Paid pair did not join at " + front);
      int diamonds = 0;
      for (int i = 0; i < joined.getSlots(); i++)
        if (joined.getStackInSlot(i).is(Items.DIAMOND))
          diamonds += joined.getStackInSlot(i).getCount();
      h.assertTrue(
          diamonds == 7 && h.getLevel().getBlockEntity(first) == original,
          "Joining replaced chest contents");
      w.discard();
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void broken_sword_and_bow_are_replaced_from_tower_after_reload(GameTestHelper h) {
    var r = GuardTowerGameTests.rig(h, Direction.NORTH);
    var entrance = BuildingEntrances.settlement(r.project(), h.getLevel()).door();
    var state = h.getLevel().getBlockState(entrance);
    var w = GuardTowerGameTests.guard(h, r, GuardDoor.seam(entrance, state).add(0, 0, -3));
    w.setHealth(w.getMaxHealth());
    w.operating(WorkerEnergy.CAPACITY);
    w.tools.setStackInSlot(0, new ItemStack(Items.IRON_SWORD));
    w.tools.setStackInSlot(1, new ItemStack(Items.BOW));
    var stock = Storage.handler(h.getLevel(), r.project().chests(h.getLevel()).get(0), r.site());
    stock.insertItem(30, new ItemStack(Items.IRON_SWORD), false);
    stock.insertItem(31, new ItemStack(Items.BOW), false);
    stock.insertItem(32, new ItemStack(Items.IRON_SWORD), false);
    stock.insertItem(33, new ItemStack(Items.BOW), false);
    int[] stage = {0};
    h.getLevel().setDayTime(6000);
    h.onEachTick(
        () -> {
          int sword = -1, bow = -1, count = 0;
          for (int i = 0; i < 3; i++) {
            var tool = w.tools.getStackInSlot(i);
            if (!tool.isEmpty()) count++;
            if (tool.getItem() instanceof SwordItem) sword = i;
            if (tool.getItem() instanceof BowItem) bow = i;
          }
          h.assertTrue(count <= 2, "Guard took duplicate weapon kinds");
          if (sword >= 0 && bow >= 0 && !w.towerVisit.active) {
            if (stage[0] == 2) {
              int remaining = 0;
              for (int i = 0; i < stock.getSlots(); i++)
                if (Inventories.tool(WorkerJob.GUARDINGTON, stock.getStackInSlot(i))) remaining++;
              h.assertTrue(remaining == 2, "Guard did not consume exactly two replacements");
              h.succeed();
              return;
            }
            int broken = stage[0]++ == 0 ? sword : bow;
            var tool = w.tools.getStackInSlot(broken);
            tool.setDamageValue(tool.getMaxDamage() - 1);
            w.activateTool(broken);
            w.wear(1);
            var saved = w.towerVisit.save();
            w.towerVisit.load(saved);
          }
          if (h.getTick() % 300 == 0)
            System.out.println("TOWER_WEAPONS " + stage[0] + " " + w.position() + " " + w.status());
        });
  }
}
