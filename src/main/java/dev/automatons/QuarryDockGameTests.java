package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_quarry_lining")
@PrefixGameTestTemplate(false)
public final class QuarryDockGameTests {
  @GameTest(template = "empty", batch = "quarry_house_return", timeoutTicks = 650)
  public static void paused_quarry_resident_walks_home_from_low_ground_outside_fence(GameTestHelper h) {
    var level = h.getLevel();
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 4);
    var mine = r.site().mine;
    var anchor = r.site().getBlockPos().west(18).atY(r.layout().top - 3);
    for (var pos : BlockPos.betweenClosed(anchor.offset(-9, -1, -9), anchor.offset(9, 6, 9)))
      level.setBlock(pos, (pos.getY() < anchor.getY() ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), 18);
    var house = HousingGameTests.house(h, r.home(), anchor, HouseDesign.OAK_GABLE, true).project();
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    w.setPos(Vec3.atBottomCenterOf(house.entrance(level).relative(house.front, 3)));
    w.setOnGround(true);
    w.operating(100000);
    WorkerIdentity.update(w, "Deployed");
    Housing.reconcile(level);
    h.assertTrue(Housing.residence(w) == house && w.getY() < r.layout().top
        && !mine.quarry.contains(w.blockPosition()), "Invalid hillside residence fixture");
    mine.paused = true;
    mine.reason = "Quarry paused";
    w.mining.tick(r.site());
    w.blocked(w.blockPosition(), "Cannot reach work destination", "Daytime work obstruction");
    level.setWeatherParameters(20000, 0, false, false);
    level.setDayTime(12500);
    w.setNoAi(false);
    h.onEachTick(() -> {
      h.assertTrue(!w.status().contains("elevator") && !(w.getVehicle() instanceof QuarryElevator),
          "Resident turned back to the quarry: " + w.status());
      if (w.threats.restingAtHome()) {
        h.assertTrue(house.contains(level, w.blockPosition()) && mine.paused, "Residence or pause lost");
        level.setDayTime(24000); w.discard(); h.succeed();
      }
      if (h.getTick() == 600) h.fail("Resident stopped at " + w.position() + " " + w.status());
    });
  }

  @GameTest(template = "empty", timeoutTicks = 700)
  public static void lower_docked_lift_does_not_block_excavation_and_tracks_the_new_stop(
      GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 3);
    var q = r.site().mine.quarry;
    var lift = QuarryElevator.get(r.site());
    for (int i = 0; i < 225; i++)
      h.getLevel().setBlock(q.cell(r.site().mine, i), Blocks.AIR.defaultBlockState(), 18);
    q.done.set(0, 225);
    int previous = lift.lowerY();
    var saved = lift.saveWithoutId(new net.minecraft.nbt.CompoundTag());
    saved.putBoolean("Upper", false);
    // Keep an already docked fixture below ground while its worker excavates.
    saved.putLong("Docked", h.getLevel().getGameTime() + 1000);
    var motion = saved.getCompound("Motion");
    motion.putDouble("From", previous);
    motion.putDouble("To", previous);
    motion.putInt("Duration", 0);
    lift.readAdditionalSaveData(saved);
    lift.setPos(r.layout().center(previous));
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    w.cargo.setStackInSlot(
        0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH, 16));
    w.setPos(Vec3.atBottomCenterOf(r.layout().lower.get(0).atY(q.y())));
    w.setNoAi(false);
    h.onEachTick(
        () -> {
          h.assertTrue(lift.getY() <= previous + .01, "Excavation forced a trip to the surface");
          if (q.elevatorDepth == 4) w.setNoAi(true);
          if (q.elevatorDepth == 4 && lift.atLower()) {
            h.assertTrue(
                lift.lowerY() == previous - 1
                    && w.mining.carried(net.minecraft.world.item.Items.DIRT) == 6,
                "Extension did not cut six blocks and lower the stop locally: "
                    + w.mining.diagnostic());
            w.setNoAi(true);
            h.succeed();
          }
        });
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void already_descending_riders_step_down_and_empty_lift_returns_to_top(
      GameTestHelper h) {
    dropExit(h, false);
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void new_lower_stop_waits_until_disembarking_workers_are_clear(GameTestHelper h) {
    dropExit(h, true);
  }

  private static void dropExit(GameTestHelper h, boolean extendDuringExit) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 3);
    var lift = QuarryElevator.get(r.site());
    var q = r.site().mine.quarry;
    var workers =
        List.of(QuarryElevatorGameTests.worker(h, r, 0), QuarryElevatorGameTests.worker(h, r, 1));
    Set<UUID> rode = new HashSet<>(), exited = new HashSet<>();
    boolean[] lowered = {false};
    boolean[] floorMined = {false};
    h.onEachTick(
        () -> {
          // A new descent now requires a finished shaft. Retain safe dismount coverage
          // for a landing mined after departure (or a saved trip already in progress).
          if (!floorMined[0] && lift.moving() && !lift.ascending()) {
            for (int i = 0; i < 225; i++)
              h.getLevel().setBlock(q.cell(r.site().mine, i), Blocks.AIR.defaultBlockState(), 18);
            floorMined[0] = true;
          }
          for (int i = 0; i < workers.size(); i++) {
            var w = workers.get(i);
            if (w.isPassenger()) rode.add(w.getUUID());
            if (rode.contains(w.getUUID())
                && !w.isPassenger()
                && w.elevatorExit == null
                && !r.layout().column(w.blockPosition())
                && w.getY() < q.y() + .2) exited.add(w.getUUID());
            if (!exited.contains(w.getUUID())) lift.travel(w, false);
            else
              WorkerMovement.walk(
                  w, r.layout().lower.get(0).atY(q.y()).south(4).east(i), "Returning to work");
            w.getNavigation().tick();
            w.getMoveControl().tick();
            h.assertTrue(w.getHealth() == 30, "One-block dismount injured worker");
          }
          if (extendDuringExit && workers.stream().anyMatch(w -> w.elevatorExit != null)) {
            h.assertTrue(!lift.moving(), "Platform moved while a worker was stepping off");
            if (!lowered[0]) {
              for (var column : r.layout().floor)
                h.getLevel().setBlock(column.atY(q.y() - 1), Blocks.AIR.defaultBlockState(), 18);
              q.elevatorDepth++;
              lowered[0] = true;
            }
          }
          if (exited.size() == 2 && lift.atUpper()) {
            h.assertTrue(q.elevatorDepth == (extendDuringExit ? 4 : 3), "Unexpected shaft depth");
            h.assertTrue(!extendDuringExit || lowered[0], "Extension did not overlap disembarking");
            h.succeed();
          }
          if (h.getTick() % 200 == 0)
            System.out.println(
                "DROP_EXIT "
                    + lift.diagnostic()
                    + " "
                    + workers.stream()
                        .map(w -> w.position() + " " + w.status() + " exit=" + w.elevatorExit)
                        .toList());
        });
  }
}
