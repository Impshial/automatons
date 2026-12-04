package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_quarry_revision")
@PrefixGameTestTemplate(false)
public final class QuarryRevisionGameTests {
  private static void cleared(QuarryElevatorGameTests.Rig r) {
    var q = r.site().mine.quarry;
    for (int i = 0; i < 225; i++)
      for (int y = q.topY; y > q.y(); y--)
        r.site().mine.passage.add(q.cell(r.site().mine, i).atY(y).asLong());
    for (BlockPos p : r.layout().floor)
      for (int y = q.topY; y >= q.topY - q.elevatorDepth; y--)
        r.site().mine.passage.add(p.atY(y).asLong());
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void replaced_upper_blocks_are_mined_top_down_before_deeper_layer(
      GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 3);
    cleared(r);
    var s = r.site();
    var q = s.mine.quarry;
    BlockPos base = q.cell(s.mine, 105);
    var blocks = List.of(base.above(2), base.above(), q.cell(s.mine, 106).above());
    h.getLevel().setBlock(blocks.get(0), Blocks.OAK_PLANKS.defaultBlockState(), 3);
    h.getLevel().setBlock(blocks.get(1), Blocks.DEEPSLATE.defaultBlockState(), 3);
    h.getLevel().setBlock(blocks.get(2), Blocks.COBBLESTONE.defaultBlockState(), 3);
    s.mine = MinePlan.load(s.mine.save());
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    w.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 32));
    w.setPos(Vec3.atBottomCenterOf(base.relative(s.mine.forward).above()));
    w.setNoAi(false);
    h.onEachTick(
        () -> {
          h.assertTrue(
              s.mine.quarry.layer == 3 && s.mine.quarry.done.isEmpty(),
              "Worker dug deeper before clearing restored blocks");
          if (!h.getLevel().isEmptyBlock(blocks.get(0)))
            h.assertTrue(
                !h.getLevel().isEmptyBlock(blocks.get(1))
                    && !h.getLevel().isEmptyBlock(blocks.get(2)),
                "Lower refill mined before top refill");
          if (blocks.stream().allMatch(h.getLevel()::isEmptyBlock)) {
            h.assertTrue(
                w.mining.carried(Items.OAK_PLANKS) == 1
                    && w.mining.carried(Items.COBBLED_DEEPSLATE) == 1
                    && w.mining.carried(Items.COBBLESTONE) == 33,
                "Refill drops were lost or duplicated");
            h.assertTrue(
                w.tools.getStackInSlot(0).getDamageValue() == 3,
                "Refills bypassed real mining/tool wear");
            w.setNoAi(true);
            h.succeed();
          }
          if (h.getTick() % 200 == 0)
            System.out.println("REFILL_PROGRESS " + w.mining.diagnostic());
        });
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void shared_refills_detect_external_changes_done_cells_and_reload(
      GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.EAST, 3);
    var s = r.site();
    var q = s.mine.quarry;
    var a = QuarryElevatorGameTests.worker(h, r, 0);
    var b = QuarryElevatorGameTests.worker(h, r, 1);
    BlockPos done = q.cell(s.mine, 100), upper = q.cell(s.mine, 101).above(2);
    q.done.set(100);
    h.getLevel().setBlock(done, Blocks.AIR.defaultBlockState(), 3);
    q.refreshRefills(h.getLevel(), s.mine, false);
    h.assertTrue(!q.hasRefills(), "Empty old layers created refill work");
    // setBlock models commands/mods/falling blocks without a player-placement event.
    h.getLevel().setBlock(done, Blocks.COBBLED_DEEPSLATE.defaultBlockState(), 3);
    h.getLevel().setBlock(upper, Blocks.DEEPSLATE.defaultBlockState(), 3);
    h.runAfterDelay(
        21,
        () -> {
          q.refreshRefills(h.getLevel(), s.mine, false);
          h.assertTrue(upper.equals(q.claimRefill(a, s)), "Highest refill was not first");
          h.assertTrue(q.claimRefill(b, s) == null, "Two workers claimed the same refill");
          h.getLevel().setBlock(upper, Blocks.AIR.defaultBlockState(), 3);
          q.finishRefill(upper);
          h.assertTrue(done.equals(q.claimRefill(b, s)), "Previously completed cell was skipped");
          q.complete = true;
          s.mine = MinePlan.load(s.mine.save());
          s.mine.quarry.refreshRefills(h.getLevel(), s.mine, false);
          h.assertTrue(
              done.equals(s.mine.quarry.claimRefill(a, s)), "Reload/completion forgot refill");
          h.assertTrue(
              s.mine.quarry.layer == 3 && s.mine.quarry.done.get(100), "Recheck rewound progress");
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void completed_quarry_mines_a_refilled_done_cell_without_rewinding(
      GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 3);
    var s = r.site();
    var q = s.mine.quarry;
    cleared(r);
    for (int i = 0; i < 225; i++) {
      BlockPos p = q.cell(s.mine, i);
      h.getLevel().setBlock(p, Blocks.AIR.defaultBlockState(), 18);
      s.mine.passage.add(p.asLong());
    }
    q.done.set(0, 225);
    q.complete = true;
    q.bottomY = q.y();
    BlockPos refill = q.cell(s.mine, 105);
    h.getLevel().setBlock(refill, Blocks.DEEPSLATE.defaultBlockState(), 3);
    s.mine = MinePlan.load(s.mine.save());
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    w.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 32));
    w.setPos(Vec3.atBottomCenterOf(refill.relative(s.mine.forward)));
    w.speed.set(5);
    w.setNoAi(false);
    h.onEachTick(
        () -> {
          h.assertTrue(
              s.mine.quarry.layer == 3 && s.mine.quarry.done.cardinality() == 225,
              "Refilled done cell rewound completed excavation");
          if (h.getLevel().isEmptyBlock(refill)) {
            h.assertTrue(
                w.mining.carried(Items.COBBLED_DEEPSLATE) == 1
                    && w.tools.getStackInSlot(0).getDamageValue() == 1,
                "Completed quarry did not mine the refill normally");
            w.setNoAi(true);
            h.succeed();
          }
        });
  }

  @GameTest(template = "empty", timeoutTicks = 1800)
  public static void uneven_entrance_pair_returns_north(GameTestHelper h) {
    entrance(h, Direction.NORTH);
  }

  @GameTest(template = "empty", timeoutTicks = 1800)
  public static void uneven_entrance_pair_returns_south(GameTestHelper h) {
    entrance(h, Direction.SOUTH);
  }

  @GameTest(template = "empty", timeoutTicks = 1800)
  public static void uneven_entrance_pair_returns_east(GameTestHelper h) {
    entrance(h, Direction.EAST);
  }

  @GameTest(template = "empty", timeoutTicks = 1800)
  public static void uneven_entrance_pair_returns_west(GameTestHelper h) {
    entrance(h, Direction.WEST);
  }

  private static void entrance(GameTestHelper h, Direction front) {
    var r = QuarryElevatorGameTests.rig(h, front, 3);
    var s = r.site();
    var q = s.mine.quarry;
    cleared(r);
    var lift = QuarryElevator.get(s);
    // Most of this layer is already cut, including just one of the two entrance cells.
    BlockPos high = r.layout().lower.get(0).atY(q.y());
    for (int i = 0; i < 225; i++) {
      BlockPos cell = q.cell(s.mine, i);
      if (!cell.equals(high)) {
        h.getLevel().setBlock(cell, Blocks.AIR.defaultBlockState(), 18);
        s.mine.passage.add(cell.asLong());
        q.done.set(i);
      }
    }
    List<Lumberton> workers = new ArrayList<>();
    for (int i = 0; i < 2; i++) {
      var w = QuarryElevatorGameTests.worker(h, r, i);
      w.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 32));
      w.setPos(Vec3.atBottomCenterOf(r.layout().lower.get(i).atY(q.y() + (i == 0 ? 1 : 0))));
      w.setNoAi(false);
      workers.add(w);
    }
    // Bind the existing mining plan before recall interrupts the work brain.
    workers.forEach(w -> w.mining.tick(s));
    s.recalled = true;
    Set<UUID> rode = new HashSet<>(), returned = new HashSet<>();
    boolean[] corners = {false};
    h.onEachTick(
        () -> {
          if (!corners[0] && q.elevatorDepth == 4 && lift.atUpper()) {
            // Reproduce both stone corners: ordinary navigation can stop this close
            // to the entry while the body still cannot take a direct line to its seat.
            Vec3 side =
                Vec3.atBottomCenterOf(r.layout().lower.get(1))
                    .subtract(Vec3.atBottomCenterOf(r.layout().lower.get(0)));
            for (int i = 0; i < 2; i++) {
              var w = workers.get(i);
              w.getNavigation().stop();
              ((WorkerMoveControl) w.getMoveControl()).stop();
              w.setDeltaMovement(Vec3.ZERO);
              w.setPos(
                  Vec3.atBottomCenterOf(r.layout().lower.get(i).atY(q.y()))
                      .add(side.scale(i == 0 ? -.7 : .7)));
            }
            corners[0] = true;
          }
          for (var w : workers) {
            if (w.isPassenger()) rode.add(w.getUUID());
            if (rode.contains(w.getUUID())
                && !w.isPassenger()
                && w.elevatorExit == null
                && !r.layout().column(w.blockPosition())
                && w.getY() >= r.layout().top + .8) returned.add(w.getUUID());
            h.assertTrue(w.getHealth() == 30, "Entrance repair injured a worker");
            if (!w.isPassenger() && !lift.controlled(w))
              h.assertTrue(!r.layout().column(w.blockPosition()), "Worker walked into empty shaft");
          }
          if (returned.size() == 2) {
            h.assertTrue(q.elevatorDepth == 4, "Elevator was not lowered flush with the floor");
            h.assertTrue(h.getLevel().isEmptyBlock(high), "Higher entrance block was not removed");
            int dirt = workers.stream().mapToInt(w -> w.mining.carried(Items.DIRT)).sum();
            h.assertTrue(dirt == 7, "Expected six well blocks and one entrance block, got " + dirt);
            workers.forEach(w -> w.setNoAi(true));
            h.succeed();
          }
          if (h.getTick() % 200 == 0)
            System.out.println(
                "UNEVEN_ENTRANCE "
                    + front
                    + " "
                    + lift.diagnostic()
                    + " "
                    + workers.stream().map(w -> w.position() + " " + w.status()).toList());
        });
  }
}
