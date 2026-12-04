package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_quarry_coordination")
@PrefixGameTestTemplate(false)
public final class QuarryCoordinationGameTests {
  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void collect_both_tools_and_replace_each_broken_kind(GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 0);
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    w.tools.setStackInSlot(0, ItemStack.EMPTY);
    w.tools.setStackInSlot(1, ItemStack.EMPTY);
    w.cargo.setStackInSlot(0, new ItemStack(Items.TORCH, 16));
    w.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 32));
    w.setPos(
        Vec3.atBottomCenterOf(
            new SiteLayout(r.site().project(), h.getLevel()).logical(new BlockPos(7, 0, 3))));
    var chest = r.site().project().chests(h.getLevel()).get(0);
    var stock = Storage.handler(h.getLevel(), chest, r.site());
    for (int slot : new int[] {0, 1})
      stock.insertItem(slot, new ItemStack(Items.IRON_PICKAXE), false);
    for (int slot : new int[] {30, 31})
      stock.insertItem(slot, new ItemStack(Items.IRON_SHOVEL), false);
    r.site().refreshStorage();
    int[] stage = {0};
    h.onEachTick(
        () -> {
          int pick = -1, shovel = -1, count = 0;
          for (int i = 0; i < 3; i++) {
            ItemStack tool = w.tools.getStackInSlot(i);
            if (!tool.isEmpty()) count++;
            if (Inventories.pick(tool)) pick = i;
            if (Inventories.shovel(tool)) shovel = i;
          }
          h.assertTrue(count <= 2, "Worker collected duplicate tools");
          if (pick >= 0 && shovel >= 0) {
            if (stage[0] == 2) {
              int remaining = 0;
              for (int i = 0; i < stock.getSlots(); i++)
                if (Inventories.tool(WorkerJob.QUARRYTON, stock.getStackInSlot(i))) remaining++;
              h.assertTrue(
                  remaining == 0, "Replacement accounting differs from four supplied tools");
              h.succeed();
              return;
            }
            int broken = stage[0]++ == 0 ? shovel : pick;
            ItemStack tool = w.tools.getStackInSlot(broken);
            tool.setDamageValue(tool.getMaxDamage() - 1);
            w.activateTool(broken);
            w.wear(1);
            h.assertTrue(w.tools.getStackInSlot(broken).isEmpty(), "Durability did not break tool");
          }
          w.mining.tick(r.site());
          w.getNavigation().tick();
          w.getMoveControl().tick();
          if (h.getTick() % 300 == 0)
            System.out.println("QUARRY_TOOLS " + stage[0] + " " + w.mining.diagnostic());
        });
  }

  @GameTest(template = "empty", timeoutTicks = 300)
  public static void colleague_moves_when_only_remaining_cell_is_under_its_feet(GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 1);
    var q = r.site().mine.quarry;
    var miner = QuarryElevatorGameTests.worker(h, r, 0);
    var colleague = QuarryElevatorGameTests.worker(h, r, 1);
    q.done.set(1, 225);
    BlockPos target = q.cell(r.site().mine, 0);
    colleague.setPos(Vec3.atBottomCenterOf(target.above()));
    colleague.setNoAi(false);
    miner.setPos(Vec3.atBottomCenterOf(target.relative(r.layout().facing, 3).above()));
    h.onEachTick(
        () -> {
          int cell = q.claim(miner, r.site());
          if (!colleague
              .getBoundingBox()
              .move(0, -.1, 0)
              .intersects(new net.minecraft.world.phys.AABB(target))) {
            h.assertTrue(
                !h.getLevel().getBlockState(target).isAir(), "Block removed under colleague");
            h.assertTrue(colleague.getHealth() == 30, "Moving aside injured colleague");
            h.succeed();
            return;
          }
          if (h.getTick() % 80 == 0)
            System.out.println(
                "YIELD " + colleague.position() + " " + colleague.mining.diagnostic());
        });
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void raised_obstruction_north(GameTestHelper h) {
    obstruction(h, Direction.NORTH);
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void raised_obstruction_south(GameTestHelper h) {
    obstruction(h, Direction.SOUTH);
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void raised_obstruction_east(GameTestHelper h) {
    obstruction(h, Direction.EAST);
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void raised_obstruction_west(GameTestHelper h) {
    obstruction(h, Direction.WEST);
  }

  private static void obstruction(GameTestHelper h, Direction front) {
    var r = QuarryElevatorGameTests.rig(h, front, 4);
    var lift = QuarryElevator.get(r.site());
    r.site().mine.quarry.complete = true;
    r.site().mine.quarry.completionReason = "Test return";
    List<BlockPos> obstacles =
        r.layout().lower.subList(2, 4).stream().map(p -> p.atY(lift.lowerY() + 1)).toList();
    for (BlockPos p : obstacles) h.getLevel().setBlock(p, Blocks.STONE.defaultBlockState(), 18);
    List<Lumberton> workers = new ArrayList<>();
    for (int i = 0; i < 3; i++) {
      var worker = QuarryElevatorGameTests.worker(h, r, i);
      worker.setPos(
          Vec3.atBottomCenterOf(
              r.layout()
                  .lower
                  .get(4 + i % 2)
                  .atY(lift.lowerY() + 1)
                  .relative(r.layout().facing, i / 2)));
      worker.setNoAi(false);
      workers.add(worker);
    }
    // Test an explicit return, not normal work in a completed quarry. Normal work now
    // correctly removes these player-added upper blocks before returning to the surface.
    workers.forEach(w -> w.mining.tick(r.site()));
    r.site().recalled = true;
    h.getLevel().setDayTime(6000);
    Set<UUID> rode = new HashSet<>(), returned = new HashSet<>();
    h.onEachTick(
        () -> {
          for (var worker : workers) {
            h.assertTrue(worker.getHealth() == 30, "Obstructed boarding injured worker");
            if (worker.getVehicle() == lift) rode.add(worker.getUUID());
            if (rode.contains(worker.getUUID())
                && !worker.isPassenger()
                && worker.elevatorExit == null
                && !r.layout().column(worker.blockPosition())
                && worker.getY() >= r.layout().top + .8) returned.add(worker.getUUID());
            if (!worker.isPassenger() && !lift.controlled(worker))
              h.assertTrue(!r.layout().column(worker.blockPosition()), "Uncontrolled shaft entry");
          }
          for (BlockPos p : obstacles)
            h.assertTrue(
                h.getLevel().getBlockState(p).is(Blocks.STONE), "Return trip demolished obstacle");
          if (returned.size() == workers.size()) h.succeed();
          if (h.getTick() % 300 == 0)
            System.out.println(
                "OBSTRUCTED "
                    + front
                    + " "
                    + lift.diagnostic()
                    + " "
                    + workers.stream().map(w -> w.position() + " " + w.status()).toList());
        });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void missing_shovel_requests_supply_without_blocking_pick_fallback(
      GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 0);
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    w.tools.setStackInSlot(1, ItemStack.EMPTY);
    h.assertTrue(!w.mining.needsTool(), "Missing shovel should permit pickaxe fallback");
    h.assertTrue(WorkerStock.needsTool(w), "Missing shovel did not create logistics demand");
    h.assertTrue(
        w.mining.acceptsNeededTool(new ItemStack(Items.IRON_SHOVEL)),
        "Shovel request rejected shovel");
    h.assertTrue(
        !w.mining.acceptsNeededTool(new ItemStack(Items.IRON_PICKAXE)),
        "Shovel request accepted duplicate pick");
    h.assertTrue(NetworkOrders.tool(w) == Items.IRON_SHOVEL, "Crafter selected wrong tool");
    h.assertTrue(
        MiningRules.select(w, Blocks.DIRT.defaultBlockState()) == 0, "Pick fallback unavailable");
    w.tools.setStackInSlot(1, new ItemStack(Items.WOODEN_SHOVEL));
    h.assertTrue(
        MiningRules.select(w, Blocks.DIRT.defaultBlockState()) == 1,
        "Supplied shovel not preferred");
    h.assertTrue(!WorkerStock.needsTool(w), "Satisfied shovel request stayed active");
    w.tools.setStackInSlot(0, ItemStack.EMPTY);
    h.assertTrue(
        MiningRules.select(w, Blocks.RAIL.defaultBlockState()) == -1,
        "Shovel selected for pickaxe block that does not require a tool for drops");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void nearest_miner_claims_extension_even_when_far_miner_ticks_first(
      GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 2);
    var q = r.site().mine.quarry;
    q.layer = 1;
    q.elevatorDepth = 1;
    // Keep real excavation outstanding. An already clear shaft can now publish its stop
    // without making the replacement worker walk to an otherwise unnecessary landing.
    for (var column : r.layout().floor)
      h.getLevel().setBlock(column.below(2), Blocks.STONE.defaultBlockState(), 18);
    var far = QuarryElevatorGameTests.worker(h, r, 0);
    var near = QuarryElevatorGameTests.worker(h, r, 1);
    near.setPos(Vec3.atBottomCenterOf(r.layout().lower.get(0).atY(r.layout().top - 1)));
    far.setPos(
        near.position()
            .add(r.layout().facing.getStepX() * 10, 0, r.layout().facing.getStepZ() * 10));
    QuarryElevatorAccess.extend(far, r.site());
    h.assertTrue(
        near.getUUID().equals(q.extensionWorker),
        "First tick won excavation instead of nearest miner");
    near.authorized = false;
    QuarryElevatorAccess.extend(far, r.site());
    h.assertTrue(
        far.getUUID().equals(q.extensionWorker), "Unavailable miner kept excavation claim");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void occupied_cell_is_deferred_without_skipping_its_material(GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 0);
    var q = r.site().mine.quarry;
    var miner = QuarryElevatorGameTests.worker(h, r, 0);
    var colleague = QuarryElevatorGameTests.worker(h, r, 1);
    int first = q.claim(miner, r.site());
    BlockPos target = q.cell(r.site().mine, first);
    colleague.setPos(Vec3.atBottomCenterOf(target.above()));
    int alternative = q.claim(miner, r.site());
    h.assertTrue(alternative >= 0 && alternative != first, "Occupied claim prevented other work");
    h.assertTrue(!q.done.get(first), "Occupied block incorrectly marked complete");
    colleague.setPos(Vec3.atBottomCenterOf(r.layout().upper.get(1)));
    q.release(miner.getUUID());
    q.done.set(0, 225);
    q.done.clear(first);
    h.assertTrue(q.claim(miner, r.site()) == first, "Deferred cell was permanently forgotten");
    h.succeed();
  }
}
