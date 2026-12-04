package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_quarry_storage")
@PrefixGameTestTemplate(false)
public final class QuarryFillGameTests {
  private static void recordCleared(QuarryElevatorGameTests.Rig r) {
    var mine = r.site().mine;
    var q = mine.quarry;
    for (int i = 0; i < 225; i++)
      for (int y = q.topY; y > q.y(); y--) mine.passage.add(q.cell(mine, i).atY(y).asLong());
    for (BlockPos p : r.layout().floor)
      for (int y = q.topY; y >= q.topY - q.elevatorDepth; y--) mine.passage.add(p.atY(y).asLong());
  }

  private static Lumberton equipped(GameTestHelper h, QuarryElevatorGameTests.Rig r) {
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    w.tools.setStackInSlot(0, new ItemStack(Items.IRON_PICKAXE));
    w.tools.setStackInSlot(1, new ItemStack(Items.STONE_SHOVEL));
    w.cargo.setStackInSlot(0, new ItemStack(Items.TORCH, 16));
    w.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 32));
    return w;
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void new_worker_mines_player_cobblestone_fill_after_plan_reload(GameTestHelper h) {
    filledFloor(h, Blocks.COBBLESTONE, Items.COBBLESTONE, 32);
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void new_worker_mines_player_deepslate_fill_after_plan_reload(GameTestHelper h) {
    filledFloor(h, Blocks.COBBLED_DEEPSLATE, Items.COBBLED_DEEPSLATE, 0);
  }

  private static void filledFloor(GameTestHelper h, Block fill, Item drop, int reserve) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 2);
    var s = r.site();
    for (int i = 0; i < 225; i++)
      h.getLevel().setBlock(s.mine.quarry.cell(s.mine, i), fill.defaultBlockState(), 18);
    recordCleared(r);
    s.mine = MinePlan.load(s.mine.save());
    h.assertTrue(
        s.mine.quarry.plugs.isEmpty(), "Fixture accidentally registered player fill as plugs");
    var w = equipped(h, r);
    w.setNoAi(false);
    h.onEachTick(
        () -> {
          h.assertTrue(!w.status().equals("Structure excluded"), "Player fill was rejected");
          h.assertTrue(w.getHealth() == 30 && !s.mine.paused, "Mining fill became unsafe");
          int count = w.mining.carried(drop) - reserve;
          if (count >= 3) {
            long removed =
                java.util.stream.IntStream.range(0, 225)
                    .filter(i -> h.getLevel().isEmptyBlock(s.mine.quarry.cell(s.mine, i)))
                    .count();
            h.assertTrue(
                count == 3 && removed == 3,
                "Fill drops differ from blocks actually removed from the pit");
            h.assertTrue(
                w.tools.getStackInSlot(0).getDamageValue() == 3
                    && w.tools.getStackInSlot(1).getDamageValue() == w.mining.carried(Items.DIRT),
                "Fill or elevator excavation used the wrong tool or durability");
            w.setNoAi(true);
            h.succeed();
          }
        });
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void fill_exception_preserves_structure_container_and_support_protection(
      GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 0);
    var s = r.site();
    var w = equipped(h, r);
    BlockPos p = s.mine.quarry.cell(s.mine, 0);
    for (Item filler : QuarryPlan.FILLERS) {
      h.getLevel().setBlock(p, Block.byItem(filler).defaultBlockState(), 18);
      h.assertTrue(
          MiningRules.hazard(w, s, new MinePlan.Task(p, null, "Quarrying")) == null,
          "Quarry rejected its standard filler: " + filler);
    }
    h.getLevel().setBlock(p, Blocks.COBBLESTONE.defaultBlockState(), 18);
    s.mine.supports.add(p.asLong());
    expect(h, w, s, p, "Reserved access support");
    s.mine.supports.remove(p.asLong());
    s.mine.torchSupports.add(p.asLong());
    expect(h, w, s, p, "Reserved access support");
    s.mine.torchSupports.remove(p.asLong());
    var data = WorldData.get(h.getLevel());
    long chunk = new ChunkPos(p).toLong();
    data.protection.put(chunk, s.owner);
    try {
      expect(h, w, s, p, "Protected area");
    } finally {
      data.protection.remove(chunk);
    }
    h.getLevel().setBlock(p, Blocks.CHEST.defaultBlockState(), 18);
    expect(h, w, s, p, "Container or machine excluded");
    h.getLevel().setBlock(p, Blocks.OAK_PLANKS.defaultBlockState(), 18);
    h.assertTrue(
        MiningRules.hazard(w, s, new MinePlan.Task(p, null, "Quarrying")) == null,
        "Ordinary planks inside the excavation were rejected");
    h.getLevel().setBlock(p, Blocks.COBBLESTONE.defaultBlockState(), 18);
    var quarry = s.mine.quarry;
    s.mine.quarry = null;
    expect(h, w, s, p, "Structure excluded");
    s.mine.quarry = quarry;
    BlockPos above = p.above(3);
    h.getLevel().setBlock(above, Blocks.COBBLESTONE.defaultBlockState(), 18);
    expect(h, w, s, above, "Structure excluded");
    BlockPos authored = r.layout().floor.get(0);
    h.getLevel().setBlock(authored, Blocks.COBBLESTONE.defaultBlockState(), 18);
    expect(h, w, s, authored, "Worksite structure excluded");
    h.succeed();
  }

  private static void expect(GameTestHelper h, Lumberton w, Station s, BlockPos p, String reason) {
    String actual = MiningRules.hazard(w, s, new MinePlan.Task(p, null, "Quarrying"));
    h.assertTrue(reason.equals(actual), "Expected " + reason + ", got " + actual);
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void isolated_row_is_mined_from_beside_north(GameTestHelper h) {
    row(h, Direction.NORTH);
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void isolated_row_is_mined_from_beside_south(GameTestHelper h) {
    row(h, Direction.SOUTH);
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void isolated_row_is_mined_from_beside_east(GameTestHelper h) {
    row(h, Direction.EAST);
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void isolated_row_is_mined_from_beside_west(GameTestHelper h) {
    row(h, Direction.WEST);
  }

  private static void row(GameTestHelper h, Direction front) {
    var r = QuarryElevatorGameTests.rig(h, front, 2);
    var s = r.site();
    var q = s.mine.quarry;
    q.elevatorDepth = 3;
    q.done.set(0, 225);
    q.done.clear(7 * 15, 8 * 15);
    for (int i = 0; i < 225; i++) {
      BlockPos p = q.cell(s.mine, i);
      h.getLevel().setBlock(p, (q.done.get(i) ? Blocks.AIR : Blocks.STONE).defaultBlockState(), 18);
      if (q.done.get(i)) s.mine.passage.add(p.asLong());
    }
    for (BlockPos p : r.layout().floor)
      h.getLevel().setBlock(p.atY(q.topY - 3), Blocks.AIR.defaultBlockState(), 18);
    recordCleared(r);
    var w = equipped(h, r);
    BlockPos first = q.cell(s.mine, QuarryPlan.rowCell(7, 0));
    w.setPos(Vec3.atBottomCenterOf(first.above()));
    w.setNoAi(false);
    int[] turns = {0}, workTicks = {0};
    float[] yaw = {w.getYRot()};
    h.onEachTick(
        () -> {
          if (Math.abs(net.minecraft.util.Mth.wrapDegrees(w.getYRot() - yaw[0])) > 120) turns[0]++;
          yaw[0] = w.getYRot();
          if (w.chopTarget() != null && w.status().equals("Mining")) {
            workTicks[0]++;
            h.assertTrue(
                w.mining.besideQuarryRow(w.chopTarget(), w.blockPosition()),
                "Worker returned to the top of its mining row");
          }
          h.assertTrue(w.getHealth() == 30, "Row mining caused a fall or injury");
          int mined = w.mining.carried(Items.COBBLESTONE) - 32;
          if (mined >= 15) {
            h.assertTrue(
                mined == 15 && workTicks[0] > 15, "Missing actual row mining or duplicated drops");
            h.assertTrue(turns[0] <= 2, "Repeated about-faces while mining one row: " + turns[0]);
            System.out.println(
                "QUARRY_SIDE_ROW " + front + " drops=" + mined + " aboutFaces=" + turns[0]);
            w.setNoAi(true);
            h.succeed();
          }
          if (h.getTick() % 200 == 0)
            System.out.println(
                "QUARRY_SIDE_PROGRESS " + front + " drops=" + mined + " " + w.mining.diagnostic());
        });
  }
}
