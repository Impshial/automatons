package dev.automatons;

import java.util.*;
import java.util.function.Consumer;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_quarry_lining")
@PrefixGameTestTemplate(false)
public final class QuarryBoundaryGameTests {
  @GameTest(template = "empty", timeoutTicks = 600)
  public static void canceled_wall_placement_keeps_cell_pending_and_does_not_consume(
      GameTestHelper h) {
    var r = QuarryLiningGameTests.rig(h, Direction.SOUTH, 224);
    var s = r.site();
    var q = s.mine.quarry;
    var p = q.cell(s.mine, 224);
    var wall = q.walls(p).get(0);
    h.getLevel().setBlock(wall, Blocks.AIR.defaultBlockState(), 18);
    var w = QuarryLiningGameTests.worker(h, r, p);
    w.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 2));
    int[] denied = {0};
    boolean[] removed = {false};
    Consumer<BlockEvent.EntityPlaceEvent> deny =
        e -> {
          if (e.getPos().equals(wall)) {
            e.setCanceled(true);
            denied[0]++;
          }
        };
    MinecraftForge.EVENT_BUS.addListener(deny);
    h.onEachTick(
        () -> {
          if (!removed[0] && (denied[0] > 0 || h.getTick() > 200)) {
            MinecraftForge.EVENT_BUS.unregister(deny);
            removed[0] = true;
            h.assertTrue(
                denied[0] > 0
                    && !q.done.get(224)
                    && w.mining.carried(Items.COBBLESTONE) == 2
                    && h.getLevel().getBlockState(wall).isAir(),
                "Denied wall consumed stock or completed cell");
            s.mine = MinePlan.load(s.mine.save());
            w.mining.release();
          }
          if (s.mine.quarry.done.get(224)) {
            h.assertTrue(
                removed[0]
                    && w.mining.carried(Items.COBBLESTONE) == 1
                    && h.getLevel().getBlockState(wall).is(Blocks.COBBLESTONE),
                "Resumed placement cost wrong");
            w.setNoAi(true);
            h.succeed();
          }
        });
  }

  @GameTest(template = "empty", timeoutTicks = 500)
  public static void two_workers_fill_distinct_claims_once(GameTestHelper h) {
    var r = QuarryLiningGameTests.rig(h, Direction.SOUTH, 112);
    var s = r.site();
    var q = s.mine.quarry;
    q.done.clear(157);
    var a = q.cell(s.mine, 112);
    var b = q.cell(s.mine, 157);
    for (var p : List.of(a, b)) {
      h.getLevel().setBlock(p, Blocks.STONE.defaultBlockState(), 18);
      h.getLevel().setBlock(p.below(), Blocks.AIR.defaultBlockState(), 18);
    }
    var first = QuarryLiningGameTests.worker(h, r, a);
    var second = QuarryLiningGameTests.worker(h, r, b);
    first.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 2));
    second.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 2));
    h.onEachTick(
        () -> {
          if (!q.done.get(112) || !q.done.get(157)) return;
          h.assertTrue(
              h.getLevel().getBlockState(a.below()).is(Blocks.COBBLESTONE)
                  && h.getLevel().getBlockState(b.below()).is(Blocks.COBBLESTONE),
              "Shared claims left a hole");
          h.assertTrue(
              first.mining.carried(Items.COBBLESTONE) + second.mining.carried(Items.COBBLESTONE)
                      == 4
                  && first.tools.getStackInSlot(0).getDamageValue()
                          + second.tools.getStackInSlot(0).getDamageValue()
                      == 2,
              "Shared work duplicated material/drop/wear");
          first.setNoAi(true);
          second.setNoAi(true);
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void unloaded_wall_remains_unloaded_and_is_not_authorized_for_breaking(
      GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 0);
    var s = r.site();
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    var p = new BlockPos(2000000, 40, 2000000);
    h.assertTrue(!h.getLevel().hasChunkAt(p), "Expected unloaded test cell");
    var task = new MinePlan.Task(p, Blocks.COBBLESTONE.defaultBlockState(), "Lining quarry wall");
    h.assertTrue(
        "Area unloaded".equals(MiningRules.hazard(w, s, task))
            && h.getLevel().getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) == null,
        "Boundary force-loaded");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 500)
  public static void minimum_height_cut_never_places_below_build_limit(GameTestHelper h) {
    var level = h.getLevel();
    var anchor = h.absolutePos(new BlockPos(44, 20, 44)).atY(level.getMinBuildHeight() + 1);
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 0, anchor);
    var s = r.site();
    var q = s.mine.quarry;
    h.assertTrue(q.y() == level.getMinBuildHeight(), "Fixture must put the whole quarry at minimum height");
    q.done.set(0, 225);
    q.done.clear(112);
    q.unbreakable.set(0, 225);
    q.unbreakable.clear(112);
    var p = q.cell(s.mine, 112);
    for (int i = 0; i < 225; i++) {
      var cell = q.cell(s.mine, i);
      h.getLevel().setBlock(cell, Blocks.STONE.defaultBlockState(), 18);
      for (int dy = 1; dy <= 4; dy++)
        h.getLevel().setBlock(cell.above(dy), Blocks.AIR.defaultBlockState(), 18);
    }
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    w.cargo.setStackInSlot(0, new ItemStack(Items.TORCH, 16));
    w.setPos(Vec3.atBottomCenterOf(p.east().above()));
    w.setNoAi(false);
    h.onEachTick(
        () -> {
          if (!q.done.get(112)) return;
          h.assertTrue(
              h.getLevel().getBlockState(p).isAir() && w.mining.carried(Items.COBBLESTONE) == 1,
              "Minimum cut failed or consumed an impossible floor");
          w.setNoAi(true);
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 600)
  public static void water_at_the_wall_is_sealed_after_legacy_warning_reload(GameTestHelper h) {
    sealWall(h, Blocks.WATER);
  }

  @GameTest(template = "empty", timeoutTicks = 600)
  public static void lava_at_the_wall_is_sealed_after_legacy_warning_reload(GameTestHelper h) {
    sealWall(h, Blocks.LAVA);
  }

  @GameTest(template = "empty", timeoutTicks = 600)
  public static void modded_luminall_at_the_wall_is_sealed(GameTestHelper h) {
    sealWall(h, Luminall.SOURCE.get().defaultFluidState().createLegacyBlock().getBlock());
  }

  private static void sealWall(GameTestHelper h, Block fluid) {
    var r = QuarryLiningGameTests.rig(h, Direction.SOUTH, 224);
    var s = r.site();
    var p = s.mine.quarry.cell(s.mine, 224);
    var wall = s.mine.quarry.walls(p).get(0);
    var outside = wall.offset(wall.subtract(p));
    var floor = p.below();
    h.getLevel().setBlock(p, Blocks.STONE.defaultBlockState(), 18);
    for (var pos : List.of(wall, outside, floor))
      h.getLevel().setBlock(pos, fluid.defaultBlockState(), 18);
    s.mine.paused = true;
    s.mine.reason = "Fluid outside the quarry boundary — contain it before resuming";
    s.mine = MinePlan.load(s.mine.save());
    h.assertTrue(!s.mine.paused, "Existing quarry retained its obsolete warning");
    var w = QuarryLiningGameTests.worker(h, r, p);
    w.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 8));
    h.onEachTick(() -> {
      h.assertTrue(!s.mine.paused, "Fluid recalled the workers");
      if (!s.mine.quarry.done.get(224)) return;
      h.assertTrue(h.getLevel().getBlockState(wall).is(Blocks.COBBLESTONE)
          && h.getLevel().getBlockState(floor).is(Blocks.COBBLESTONE)
          && h.getLevel().getBlockState(outside).is(fluid)
          && h.getLevel().isEmptyBlock(p), "Pit, wall, floor or external deposit incorrect");
      w.setNoAi(true);
      h.succeed();
    });
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void upper_refills_do_not_rebuild_old_cave_floors(GameTestHelper h) {
    QuarryRevisionGameTests.replaced_upper_blocks_are_mined_top_down_before_deeper_layer(h);
  }
}
