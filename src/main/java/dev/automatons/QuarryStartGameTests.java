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

  @GameTest(template = "empty", timeoutTicks = 12000)
  public static void lower_landing_ahead_of_saved_layer_mines_and_returns_north(GameTestHelper h) {
    recoveredFloor(h, Direction.NORTH);
  }

  @GameTest(template = "empty", timeoutTicks = 12000)
  public static void lower_landing_ahead_of_saved_layer_mines_and_returns_south(GameTestHelper h) {
    recoveredFloor(h, Direction.SOUTH);
  }

  @GameTest(template = "empty", timeoutTicks = 12000)
  public static void lower_landing_ahead_of_saved_layer_mines_and_returns_east(GameTestHelper h) {
    recoveredFloor(h, Direction.EAST);
  }

  @GameTest(template = "empty", timeoutTicks = 12000)
  public static void lower_landing_ahead_of_saved_layer_mines_and_returns_west(GameTestHelper h) {
    recoveredFloor(h, Direction.WEST);
  }

  private static void recoveredFloor(GameTestHelper h, Direction front) {
    var r = QuarryElevatorGameTests.rig(h, front, 8);
    var site = r.site();
    var q = site.mine.quarry;
    int floor = q.topY - 8;
    for (int i = 0; i < 225; i++) {
      BlockPos at = q.cell(site.mine, i).atY(floor);
      h.getLevel().setBlock(at, Blocks.STONE.defaultBlockState(), 18);
      // Old mining recorded the six upper layers; the next two were cleared afterward.
      for (int y = q.topY; y > floor + 2; y--) site.mine.passage.add(at.atY(y).asLong());
    }
    // A real elevator extension records every cut shaft block; mirror that saved state.
    for (BlockPos column : r.layout().floor)
      for (int y = q.topY - 1; y >= floor; y--) site.mine.passage.add(column.atY(y).asLong());
    q.layer = 6;
    q.done.set(0, 22);
    site.mine = MinePlan.load(site.mine.save());
    var worker = QuarryElevatorGameTests.worker(h, r, 0);
    worker.tools.setStackInSlot(
        0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE));
    worker.tools.setStackInSlot(
        1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE_SHOVEL));
    worker.cargo.setStackInSlot(
        0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TORCH, 16));
    // The 203 unfinished air cells now need paid footing before the next pass mines it.
    for (int slot = 1; slot <= 4; slot++)
      worker.cargo.setStackInSlot(
          slot,
          new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COBBLESTONE, 64));
    var saved = new net.minecraft.nbt.CompoundTag();
    worker.addAdditionalSaveData(saved);
    worker.readAdditionalSaveData(saved);
    worker.setNoAi(false);
    boolean[] rodeDown = {false}, checkedFloor = {false}, recalled = {false};
    boolean[] sawCheckingStatus = {false};
    h.onEachTick(
        () -> {
          var lift = QuarryElevator.get(site);
          sawCheckingStatus[0] |= worker.status().equals("Checking cleared quarry layer");
          if (worker.isPassenger() && !recalled[0]) rodeDown[0] = true;
          if (rodeDown[0]
              && !checkedFloor[0]
              && !worker.isPassenger()
              && worker.elevatorExit == null
              && site.mine.quarry.contains(worker.blockPosition())
              && Math.abs(worker.getY() - floor - 1) < .2) {
            h.assertTrue(
                site.mine.quarry.y() > worker.getY(),
                "Fixture lost the saved-layer/landing mismatch");
            h.assertTrue(
                !lift.travel(worker, false),
                "Worker on a supported lower floor was sent to the upper queue");
            checkedFloor[0] = true;
          }
          h.assertTrue(worker.getHealth() == 30, "Recovery injured the miner");
          h.assertTrue(
              !site.mine.paused, "Cleared layers caused a new void pause: " + site.mine.reason);
          if (!worker.isPassenger() && !lift.controlled(worker))
            h.assertTrue(
                !r.layout().column(worker.blockPosition()), "Ordinary walking entered the shaft");
          int cobble = worker.mining.carried(net.minecraft.world.item.Items.COBBLESTONE);
          if (!recalled[0] && cobble >= 259) {
            h.assertTrue(
                checkedFloor[0] && site.mine.quarry.layer == 8,
                "Worker did not finish checking both cleared layers before mining");
            h.assertTrue(cobble == 259, "Mined stone duplicated drops");
            h.assertTrue(
                worker.tools.getStackInSlot(0).getDamageValue() >= 206,
                "Recovered footing and three stone drops were not backed by actual tool use");
            // Reproduce recall after the doorway is lowered, regardless of where the new
            // lining pass left the worker. These fixture edits are not worker-mined drops.
            for (BlockPos entrance : r.layout().lower.subList(0, 2))
              h.getLevel().setBlock(entrance.atY(floor), Blocks.AIR.defaultBlockState(), 18);
            recalled[0] = true;
            site.recalled = true;
          }
          if (recalled[0]
              && !worker.isPassenger()
              && worker.elevatorExit == null
              && worker.getY() >= r.layout().top + .8
              && !r.layout().column(worker.blockPosition())) {
            h.assertTrue(
                worker.mining.carried(net.minecraft.world.item.Items.COBBLESTONE) == 259,
                "Return trip lost cargo");
            h.assertTrue(
                site.mine.quarry.elevatorDepth == 9,
                "Recall did not finish the lowered entrance's access job");
            h.assertTrue(
                worker.mining.carried(net.minecraft.world.item.Items.DIRT) == 6,
                "Return access excavation lost or duplicated its six shaft blocks");
            h.assertTrue(
                sawCheckingStatus[0], "Cleared layers retained a misleading elevator status");
            worker.setNoAi(true);
            h.succeed();
          }
          if (h.getTick() % 200 == 0) {
            System.out.println(
                "LOWER_FLOOR_RECOVERY "
                    + front
                    + " layer="
                    + site.mine.quarry.layer
                    + " done="
                    + site.mine.quarry.done.cardinality()
                    + " cobble="
                    + cobble
                    + " "
                    + worker.position()
                    + " "
                    + worker.status());
          }
        });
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
