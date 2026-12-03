package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_quarry_storage")
@PrefixGameTestTemplate(false)
public final class QuarryStartGameTests {
  @GameTest(template = "empty", timeoutTicks = 1800)
  public static void partial_layer_and_ledge_boarding_north(GameTestHelper h) {
    partial(h, Direction.NORTH);
  }

  @GameTest(template = "empty", timeoutTicks = 1800)
  public static void partial_layer_and_ledge_boarding_south(GameTestHelper h) {
    partial(h, Direction.SOUTH);
  }

  @GameTest(template = "empty", timeoutTicks = 1800)
  public static void partial_layer_and_ledge_boarding_east(GameTestHelper h) {
    partial(h, Direction.EAST);
  }

  @GameTest(template = "empty", timeoutTicks = 1800)
  public static void partial_layer_and_ledge_boarding_west(GameTestHelper h) {
    partial(h, Direction.WEST);
  }

  private static void partial(GameTestHelper h, Direction front) {
    var r = QuarryElevatorGameTests.rig(h, front, 2);
    var quarry = r.site().mine.quarry;
    quarry.layer = 1;
    // Only the two boarding cells have been mined. Other workers still stand on
    // this layer's uncut blocks, one block above the lowered platform's walking level.
    for (int i = 0; i < 225; i++)
      h.getLevel().setBlock(quarry.cell(r.site().mine, i), Blocks.DIRT.defaultBlockState(), 18);
    var lift = QuarryElevator.get(r.site());
    for (BlockPos p : r.layout().lower.subList(0, 2))
      h.getLevel().setBlock(p.atY(lift.lowerY() + 1), Blocks.AIR.defaultBlockState(), 18);
    List<Lumberton> workers = new ArrayList<>();
    for (int i = 0; i < 4; i++) {
      var worker = QuarryElevatorGameTests.worker(h, r, i);
      BlockPos raised = r.layout().lower.get(i + 2).atY(lift.lowerY() + 2);
      worker.setPos(Vec3.atBottomCenterOf(raised));
      h.assertTrue(
          !lift.travel(worker, false),
          "Worker already on the active quarry layer was incorrectly sent to the surface elevator");
      workers.add(worker);
    }
    quarry.complete = true;
    quarry.completionReason = "Test return from partial floor";
    h.getLevel().setDayTime(6000);
    for (int i = 0; i < 2; i++) {
      var approach = r.layout().lower.get(i).atY(lift.lowerY() + 1);
      // Reproduce navigation stopping while the body still rests on the one-block ledge.
      workers
          .get(i)
          .setPos(
              Vec3.atBottomCenterOf(approach)
                  .add(r.layout().facing.getStepX() * .5, 1, r.layout().facing.getStepZ() * .5));
    }
    for (var worker : workers) worker.setNoAi(false);
    Set<UUID> rode = new HashSet<>(), returned = new HashSet<>();
    h.onEachTick(
        () -> {
          for (var worker : workers) {
            h.assertTrue(
                worker.getHealth() == 30, "Worker injured during landing approach or ride");
            if (worker.getVehicle() == lift) rode.add(worker.getUUID());
            if (rode.contains(worker.getUUID())
                && !worker.isPassenger()
                && worker.elevatorExit == null
                && !r.layout().column(worker.blockPosition())
                && worker.getY() >= r.layout().top + .8) returned.add(worker.getUUID());
            if (!worker.isPassenger() && !lift.controlled(worker))
              h.assertTrue(
                  !r.layout().column(worker.blockPosition()), "Worker walked into empty shaft");
          }
          if (returned.size() == 4) h.succeed();
          if (h.getTick() % 200 == 0)
            System.out.println(
                "PARTIAL_QUARRY "
                    + front
                    + " "
                    + lift.diagnostic()
                    + " "
                    + workers.stream().map(w -> w.position() + " " + w.status()).toList());
        });
  }
}
