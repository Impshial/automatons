package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_elevator_safety")
@PrefixGameTestTemplate(false)
public final class QuarryBedrockGameTests {
  @GameTest(template = "empty", timeoutTicks = 80)
  public static void buffer_checks_highest_bedrock_in_pit_and_shaft_for_every_rotation(GameTestHelper h) {
    for (Direction direction : Direction.Plane.HORIZONTAL) {
      var r = QuarryElevatorGameTests.rig(h, direction, 6);
      var q = r.site().mine.quarry;
      int cut = q.y() - 1;
      // The highest bedrock can be under the shaft, outside the 15 x 15 pit.
      var pit = q.cell(r.site().mine, 224).atY(cut - 5);
      var shaft = r.layout().floor.get(5).atY(cut - 4);
      h.getLevel().setBlock(pit, Blocks.BEDROCK.defaultBlockState(), 18);
      h.getLevel().setBlock(shaft, Blocks.BEDROCK.defaultBlockState(), 18);
      h.assertTrue(q.canExcavate(r.site(), cut), "Stopped before the three-layer buffer");
      q.next();
      h.assertTrue(!q.canExcavate(r.site(), q.y() - 1) && q.complete && q.bedrockY == shaft.getY(),
          "Next layer would consume the buffer or ignored shaft bedrock: " + direction);
      h.assertTrue(cut - q.bedrockY == 4, "Last permitted shaft cut did not leave three intact levels");
      var saved = QuarryPlan.load(q.save());
      r.site().mine.quarry = saved;
      h.getLevel().setBlock(q.cell(r.site().mine, 0).above(2), Blocks.STONE.defaultBlockState(), 18);
      saved.refreshRefills(h.getLevel(), r.site().mine, true);
      h.assertTrue(saved.bedrockComplete() && saved.complete && !saved.hasRefills()
          && !saved.canExcavate(r.site(), saved.y() - 1), "Reload or refill restarted completed quarry");
      h.getLevel().removeBlock(pit, false); h.getLevel().removeBlock(shaft, false);
      QuarryElevator.get(r.site()).discard();
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void bedrock_buffer_recalls_all_miners_without_lowering_the_stop(GameTestHelper h) {
    recall(h, false);
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void existing_shaft_bedrock_restores_return_landing_and_recalls_miners(GameTestHelper h) {
    recall(h, true);
  }

  private static void recall(GameTestHelper h, boolean existing) {
    var r = QuarryElevatorGameTests.rig(h, Direction.NORTH, 6);
    var site = r.site(); var q = site.mine.quarry; var lift = QuarryElevator.get(site);
    int originalDepth = q.elevatorDepth, stop = lift.lowerY(), layer = q.layer;
    BlockPos bedrock = (existing ? r.layout().floor.get(0) : q.cell(site.mine, 224))
        .atY(existing ? stop - 1 : q.y() - 4);
    h.getLevel().setBlock(bedrock, Blocks.BEDROCK.defaultBlockState(), 18);
    if (existing)
      for (var lane : r.layout().lower.subList(0, 2))
        h.getLevel().removeBlock(lane.atY(stop), false);
    List<Lumberton> workers = new ArrayList<>();
    for (int i = 0; i < 2; i++) {
      var w = QuarryElevatorGameTests.worker(h, r, i);
      w.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 32));
      w.setPos(Vec3.atBottomCenterOf(r.layout().lower.get(i + 2).atY(stop + 1)));
      workers.add(w);
    }
    int[] peak = {0};
    h.onEachTick(() -> {
      for (var w : workers) {
        if (!w.isPassenger() && w.elevatorExit == null) w.mining.tick(site);
        w.getNavigation().tick(); w.getMoveControl().tick();
      }
      peak[0] = Math.max(peak[0], lift.getPassengers().size());
      h.assertTrue(q.complete && q.bedrockComplete(), "Encounter did not complete shared quarry");
      h.assertTrue(q.layer == layer && q.elevatorDepth == originalDepth, "Completed quarry kept descending");
      h.assertTrue(h.getLevel().getBlockState(bedrock).is(Blocks.BEDROCK), "Bedrock changed");
      if (h.getTick() % 100 == 0)
        System.out.println("BEDROCK_RETURN existing=" + existing + " " + lift.diagnostic()
            + " workers=" + workers.stream().map(w -> w.position() + " " + w.status()).toList());
      if (h.getTick() > 30 && workers.stream().allMatch(w -> !w.isPassenger()
          && w.elevatorExit == null && w.getY() >= r.layout().top + .8)) {
        h.assertTrue(peak[0] > 0, "Workers did not use the elevator");
        if (existing) {
          h.assertTrue(r.layout().lower.subList(0, 2).stream()
              .allMatch(p -> h.getLevel().getBlockState(p.atY(stop)).is(Blocks.COBBLESTONE)),
              "Return landing was not physically rebuilt");
          h.assertTrue(workers.stream().mapToInt(w -> w.mining.carried(Items.COBBLESTONE)).sum() == 62,
              "Landing did not consume exactly two carried blocks");
        }
        h.succeed();
      }
    });
  }
}
