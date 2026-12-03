package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;
import net.minecraftforge.items.IItemHandler;

@GameTestHolder("automatons_quarry_storage")
@PrefixGameTestTemplate(false)
public final class QuarryStorageGameTests {
  @GameTest(template = "empty", timeoutTicks = 2400)
  public static void restock_from_every_shack_chest_north(GameTestHelper h) {
    everyChest(h, Direction.NORTH);
  }

  @GameTest(template = "empty", timeoutTicks = 2400)
  public static void restock_from_every_shack_chest_south(GameTestHelper h) {
    everyChest(h, Direction.SOUTH);
  }

  @GameTest(template = "empty", timeoutTicks = 2400)
  public static void restock_from_every_shack_chest_east(GameTestHelper h) {
    everyChest(h, Direction.EAST);
  }

  @GameTest(template = "empty", timeoutTicks = 2400)
  public static void restock_from_every_shack_chest_west(GameTestHelper h) {
    everyChest(h, Direction.WEST);
  }

  private static void everyChest(GameTestHelper h, Direction front) {
    var r = QuarryElevatorGameTests.rig(h, front, 0);
    var site = r.site();
    var worker = QuarryElevatorGameTests.worker(h, r, 0);
    var chests =
        site.project().chests(h.getLevel()).stream()
            .map(p -> Storage.canonical(h.getLevel(), p))
            .distinct()
            .sorted()
            .toList();
    h.assertTrue(chests.size() == 8, "Expected eight separate double chests");
    int[] index = {-1};
    long[] started = {0};
    site.refreshStorage();
    h.onEachTick(
        () -> {
          if (!site.chests.containsAll(chests)) {
            h.assertTrue(
                h.getTick() < 100, "Shack chest discovery omitted a chest: " + site.chests);
            return;
          }
          boolean supplied =
              worker.mining.carried(Items.TORCH) == 16
                  && worker.mining.carried(Items.COBBLESTONE) == 32;
          if (index[0] < 0 || supplied) {
            if (index[0] >= 0) {
              int torches = 0, stone = 0, sparePicks = 0, spareShovels = 0;
              for (BlockPos p : chests) {
                var inventory = Storage.handler(h.getLevel(), p, site);
                for (int i = 0; i < inventory.getSlots(); i++) {
                  var stack = inventory.getStackInSlot(i);
                  if (stack.is(Items.TORCH)) torches += stack.getCount();
                  if (stack.is(Items.COBBLESTONE)) stone += stack.getCount();
                  if (stack.is(Items.IRON_PICKAXE)) sparePicks += stack.getCount();
                  if (stack.is(Items.IRON_SHOVEL)) spareShovels += stack.getCount();
                }
              }
              h.assertTrue(torches == 48 && stone == 32, "Restocking lost or duplicated supplies");
              h.assertTrue(
                  sparePicks == 8 && spareShovels == 8 && worker.tools.getStackInSlot(2).isEmpty(),
                  "Worker took duplicate tool types");
            }
            if (++index[0] == chests.size()) {
              h.succeed();
              return;
            }
            // Each case puts the useful stock in a different upper/lower double chest.
            // All other chests retain spare tools that this worker cannot take.
            for (BlockPos p : chests) {
              var inventory = Storage.handler(h.getLevel(), p, site);
              h.assertTrue(
                  inventory != null && inventory.getSlots() == 54, "Unavailable shack chest " + p);
              clear(inventory);
              inventory.insertItem(0, new ItemStack(Items.IRON_PICKAXE), false);
              inventory.insertItem(1, new ItemStack(Items.IRON_SHOVEL), false);
              if (p.equals(chests.get(index[0]))) {
                // Stock the second half as well, to exercise double-chest inventory access.
                inventory.insertItem(30, new ItemStack(Items.TORCH, 64), false);
                inventory.insertItem(40, new ItemStack(Items.COBBLESTONE, 64), false);
              }
            }
            clear(worker.cargo);
            worker.mining.release();
            worker.resetWorkPath();
            ((WorkerMoveControl) worker.getMoveControl()).stop();
            worker.setPos(
                Vec3.atBottomCenterOf(
                    new SiteLayout(site.project(), h.getLevel()).logical(new BlockPos(7, 0, 3))));
            worker.setDeltaMovement(Vec3.ZERO);
            started[0] = h.getTick();
          }
          h.assertTrue(
              h.getTick() - started[0] < 250,
              "Restock stuck on chest "
                  + index[0]
                  + " "
                  + chests.get(index[0])
                  + ": "
                  + worker.mining.diagnostic());
          worker.mining.tick(site);
          worker.getNavigation().tick();
          worker.getMoveControl().tick();
        });
  }

  private static void clear(IItemHandler inventory) {
    for (int i = 0; i < inventory.getSlots(); i++) inventory.extractItem(i, 64, false);
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void duplicate_tools_do_not_count_as_restock_supplies(GameTestHelper h) {
    for (int job : List.of(WorkerJob.MININGTON, WorkerJob.QUARRYTON)) {
      var worker = Automatons.LUMBERTON.get().create(h.getLevel());
      worker.setJob(job);
      worker.tools.setStackInSlot(0, new ItemStack(Items.IRON_PICKAXE));
      worker.tools.setStackInSlot(1, new ItemStack(Items.IRON_SHOVEL));
      h.assertTrue(
          !worker.mining.wants(new ItemStack(Items.DIAMOND_PICKAXE)),
          "Spare pickaxe was considered useful despite duplicate-kind restriction");
      h.assertTrue(
          !worker.mining.wants(new ItemStack(Items.IRON_SHOVEL)),
          "Spare shovel was considered useful despite duplicate-kind restriction");
      worker.tools.setStackInSlot(0, ItemStack.EMPTY);
      h.assertTrue(
          worker.mining.wants(new ItemStack(Items.IRON_PICKAXE)),
          "Missing pickaxe must still be collected");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void one_tool_per_kind_still_preserves_items(GameTestHelper h) {
    WorkerFixGameTests.one_tool_per_kind_preserves_rejected_items_and_existing_saves(h);
  }
}
