package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_elevator_safety")
@PrefixGameTestTemplate(false)
public final class QuarryElevatorSafetyGameTests {
  @GameTest(template = "empty", timeoutTicks = 80)
  public static void ordinary_motion_cannot_enter_empty_shaft(GameTestHelper h) {
    for (Direction front : Direction.Plane.HORIZONTAL) {
      // Sequential rotations reuse the same bounded structure only after its prior entities leave.
      var r = QuarryElevatorGameTests.rig(h, front, 4);
      var w = QuarryElevatorGameTests.worker(h, r, 0);
      var lift = QuarryElevator.get(r.site());
      BlockPos wait = r.layout().lower.get(0).atY(lift.lowerY() + 1);
      w.setPos(Vec3.atBottomCenterOf(wait));
      Vec3 into =
          Vec3.atBottomCenterOf(r.layout().seats.get(0).atY(wait.getY())).subtract(w.position());
      w.move(MoverType.SELF, into);
      h.assertTrue(
          !r.layout().column(w.blockPosition()),
          "Direct movement entered the empty elevator shaft: " + front);
      h.assertTrue(w.getY() >= wait.getY() - .01, "Worker fell below lower approach");
      w.discard();
      lift.discard();
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void trapped_pair_recovers_then_boards_returning_deck(GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.NORTH, 5);
    var lift = QuarryElevator.get(r.site());
    List<Lumberton> workers = new ArrayList<>();
    List<CompoundTag> cargo = new ArrayList<>();
    for (int i = 0; i < 2; i++) {
      var w = QuarryElevatorGameTests.worker(h, r, i);
      // The empty well's solid base is one block below the actual walking surface.
      w.setPos(Vec3.atBottomCenterOf(r.layout().seats.get(i).atY(lift.lowerY())));
      workers.add(w);
      cargo.add(w.cargo.serializeNBT());
    }
    boolean[] recovered = {false};
    int[] peak = {0};
    h.onEachTick(
        () -> {
          for (var w : workers) {
            if (h.getTick() < 30) lift.travel(w, false);
            else lift.travel(w, true);
            w.getNavigation().tick();
            w.getMoveControl().tick();
          }
          if (h.getTick() == 20) {
            h.assertTrue(
                workers.stream()
                    .allMatch(
                        w ->
                            !r.layout().column(w.blockPosition())
                                && Math.abs(w.getY() - lift.lowerY() - 1) < .1),
                "Trapped miners did not return to the solid lower approach");
            recovered[0] = true;
          }
          peak[0] = Math.max(peak[0], lift.getPassengers().size());
          for (int i = 0; i < 2; i++) {
            var w = workers.get(i);
            h.assertTrue(
                w.getHealth() == 30 && w.cargo.serializeNBT().equals(cargo.get(i)),
                "Recovery changed health or cargo");
            if (!w.isPassenger() && r.layout().column(w.blockPosition()))
              h.assertTrue(
                  w.getY() >= lift.lowerY() + .8 || h.getTick() < 5,
                  "Worker remained below or embedded in the returning deck");
          }
          if (h.getTick() > 30
              && lift.atUpper()
              && workers.stream()
                  .allMatch(
                      w ->
                          !w.isPassenger()
                              && w.elevatorExit == null
                              && !r.layout().column(w.blockPosition())
                              && w.getY() >= r.layout().top + .8)) {
            h.assertTrue(
                recovered[0] && peak[0] == 2, "Pair did not share a successful upward trip");
            h.succeed();
          }
        });
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void stale_navigation_and_waiting_motion_are_cancelled(GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.WEST, 4);
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    var lift = QuarryElevator.get(r.site());
    var wait = r.layout().lower.get(0).atY(lift.lowerY() + 1);
    var shaft = r.layout().seats.get(0).atY(wait.getY());
    w.setPos(Vec3.atBottomCenterOf(wait));
    var route =
        new net.minecraft.world.level.pathfinder.Path(
            List.of(
                new net.minecraft.world.level.pathfinder.Node(
                    wait.getX(), wait.getY(), wait.getZ()),
                new net.minecraft.world.level.pathfinder.Node(
                    shaft.getX(), shaft.getY(), shaft.getZ())),
            shaft,
            true);
    h.assertTrue(!w.getNavigation().moveTo(route, 1), "Cached path into shaft was accepted");
    ((WorkerMoveControl) w.getMoveControl()).approach(Vec3.atBottomCenterOf(shaft));
    w.setDeltaMovement(Vec3.atBottomCenterOf(shaft).subtract(w.position()).normalize());
    lift.travel(w, true);
    w.getMoveControl().tick();
    h.assertTrue(
        !w.getMoveControl().hasWanted() && w.getDeltaMovement().lengthSqr() == 0,
        "Waiting left a pending approach or momentum active");
    w.move(MoverType.PISTON, Vec3.atBottomCenterOf(shaft).subtract(w.position()).scale(2));
    h.assertTrue(!r.layout().column(w.blockPosition()), "A push bypassed the shaft boundary");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 600)
  public static void returning_deck_waits_for_unmounted_occupant(GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.EAST, 5);
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    var lift = QuarryElevator.get(r.site());
    w.setPos(Vec3.atBottomCenterOf(r.layout().lower.get(0).atY(lift.lowerY() + 1)));
    var occupant = net.minecraft.world.entity.EntityType.PIG.create(h.getLevel());
    occupant.setNoAi(true);
    occupant.setPos(Vec3.atBottomCenterOf(r.layout().seats.get(2).atY(lift.lowerY())));
    h.getLevel().addFreshEntity(occupant);
    int[] stopped = {0};
    h.onEachTick(
        () -> {
          lift.travel(w, true);
          w.getNavigation().tick();
          w.getMoveControl().tick();
          h.assertTrue(
              occupant.getHealth() == occupant.getMaxHealth(), "Deck injured trapped occupant");
          if (lift.riderStatus().equals("Clear elevator shaft")) {
            h.assertTrue(
                !lift.getBoundingBox().deflate(.001).intersects(occupant.getBoundingBox()),
                "Deck overlapped an unmounted occupant");
            if (++stopped[0] == 10) occupant.discard();
          }
          if (stopped[0] >= 10 && lift.atLower()) h.succeed();
        });
  }
}
