package dev.automatons;

import dev.luminancy.Luminall;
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
  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void crew_repairs_open_cave_halfway_down_a_saved_shaft(GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.EAST, 13);
    var site = r.site();
    var level = h.getLevel();
    var saved = site.mine.save();
    saved.getCompound("Quarry").remove("ElevatorFootprint");
    site.mine = MinePlan.load(saved);
    var q = site.mine.quarry;
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    w.cargo.setStackInSlot(0, new ItemStack(Items.TORCH, 16));
    w.cargo.setStackInSlot(1, new ItemStack(Items.DIRT, 16));
    w.mining.tick(site);
    h.assertTrue(q.elevatorFootprint.equals(r.layout().floor), "Saved shaft footprint was not restored");
    int cave = r.layout().top - 7;
    var outside = q.casingColumns();
    h.assertTrue(outside.size() == 8, "Expected two side walls and the back of the shaft");
    for (var column : outside)
      for (int y = cave; y < cave + 2; y++) level.setBlock(column.atY(y), Blocks.CAVE_AIR.defaultBlockState(), 18);
    var back = r.layout().facing.getOpposite();
    var doorway = r.layout().floor.get(0).atY(cave).relative(back);
    var cavern = doorway.relative(back);
    level.setBlock(cavern, Blocks.CAVE_AIR.defaultBlockState(), 18);
    level.setBlock(cavern.above(), Blocks.CAVE_AIR.defaultBlockState(), 18);
    var mobBox = net.minecraft.world.entity.EntityType.ZOMBIE.getDimensions()
        .makeBoundingBox(Vec3.atBottomCenterOf(doorway));
    h.assertTrue(level.noCollision(mobBox), "Fixture did not open a mob-sized entrance");
    w.setNoAi(false);
    h.succeedWhen(() -> {
      for (var column : outside)
        for (int y = cave; y < cave + 2; y++)
          h.assertTrue(level.getBlockState(column.atY(y)).is(Blocks.DIRT),
              "Unsealed cave at " + column.atY(y) + " " + w.status() + " " + w.blockPosition());
      h.assertTrue(w.mining.carried(Items.DIRT) == 0, "Expected one carried block per opening");
      h.assertTrue(!level.noCollision(mobBox) && level.isEmptyBlock(cavern), "Cave entrance still passable");
      for (var deck : r.layout().floor)
        h.assertTrue(level.isEmptyBlock(deck.atY(cave)), "Wall encroached on the elevator");
      for (var lane : r.layout().lower.subList(0, 2))
        h.assertTrue(level.isEmptyBlock(lane.atY(cave)), "Wall encroached on the pit entrance");
      w.setNoAi(true);
    });
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void replacement_miner_seals_a_flooded_shaft_from_the_surface(GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.NORTH, 13);
    var l = h.getLevel();
    var back = r.layout().facing.getOpposite();
    var cut = r.layout().floor.get(0).below(7);
    var wall = cut.relative(back);
    var spring = wall.relative(back);
    var flowing = net.minecraft.world.level.material.Fluids.FLOWING_WATER;
    l.setBlock(spring, Blocks.WATER.defaultBlockState(), 3);
    l.setBlock(wall, flowing.getFlowing(7, false).createLegacyBlock(), 3);
    l.setBlock(cut, flowing.getFlowing(6, false).createLegacyBlock(), 3);
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    w.cargo.setStackInSlot(0, new ItemStack(Items.TORCH, 16));
    w.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 8));
    w.setNoAi(false);
    h.succeedWhen(() -> {
      h.assertTrue(l.getBlockState(wall).is(Blocks.COBBLESTONE) && l.getFluidState(cut).isEmpty()
          && l.getFluidState(spring).isSource(), "Flooded shaft at " + wall + " " + w.status() + " " + w.blockPosition());
      h.assertTrue(w.isAlive() && w.mining.carried(Items.COBBLESTONE) == 7, "Unexpected loss of worker or material");
      w.setNoAi(true);
    });
  }

  @GameTest(template = "empty", timeoutTicks = 600)
  public static void extension_closes_cave_and_floor_before_lowering_stop(GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.WEST, 5);
    var site = r.site();
    var level = h.getLevel();
    var q = site.mine.quarry;
    int next = r.layout().top - 6;
    for (var lane : r.layout().lower.subList(0, 2))
      level.setBlock(lane.atY(next + 1), Blocks.AIR.defaultBlockState(), 18);
    for (var deck : r.layout().floor)
      level.setBlock(deck.atY(next), Blocks.CAVE_AIR.defaultBlockState(), 18);
    var gap = r.layout().floor.get(0).atY(next - 1);
    level.setBlock(gap, Blocks.CAVE_AIR.defaultBlockState(), 18);
    var walls = q.casingColumns();
    for (var column : walls) level.setBlock(column.atY(next), Blocks.CAVE_AIR.defaultBlockState(), 18);
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    w.setPos(Vec3.atBottomCenterOf(r.layout().lower.get(0).atY(next + 1)));
    w.cargo.setStackInSlot(0, new ItemStack(Items.TORCH, 16));
    w.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 9));
    w.mining.tick(site);
    h.onEachTick(() -> {
      if (!QuarryElevatorAccess.extend(w, site)) return;
      h.assertTrue(q.elevatorDepth == 6 && level.getBlockState(gap).is(Blocks.COBBLESTONE),
          "Elevator lowered above an open cave");
      for (var column : walls)
        h.assertTrue(level.getBlockState(column.atY(next)).is(Blocks.COBBLESTONE), "Missing shaft wall");
      h.assertTrue(w.mining.carried(Items.COBBLESTONE) == 0, "Incorrect shaft lining cost");
      h.succeed();
    });
  }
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

  @GameTest(template = "empty", timeoutTicks = 400)
  public static void flowing_water_stays_out_of_reopened_elevator_shaft(GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 4);
    var site = r.site();
    var q = site.mine.quarry;
    var level = h.getLevel();
    var landing = r.layout().lower.get(0).atY(r.layout().top - 3);
    var cut = r.layout().floor.stream().map(p -> p.atY(landing.getY() - 1))
        .min(Comparator.comparingDouble(p -> p.distSqr(landing))).orElseThrow();
    Direction side = Direction.Plane.HORIZONTAL.stream().filter(d -> !q.contains(cut.relative(d))
        && !r.layout().column(cut.relative(d))).findFirst().orElseThrow();
    var wall = cut.relative(side);
    var source = wall.relative(side);
    // A narrow, roofed feeder from an underground spring. The side facing the pit is open.
    for (var p : List.of(source, wall, cut)) {
      level.setBlock(p.below(), Blocks.STONE.defaultBlockState(), 18);
      for (var face : Direction.Plane.HORIZONTAL)
        if (!List.of(source, wall, cut).contains(p.relative(face)))
          level.setBlock(p.relative(face), Blocks.STONE.defaultBlockState(), 18);
    }
    level.setBlock(source, Blocks.WATER.defaultBlockState(), 3);
    level.setBlock(wall, net.minecraft.world.level.material.Fluids.FLOWING_WATER.getFlowing(7, false).createLegacyBlock(), 3);
    level.setBlock(cut, net.minecraft.world.level.material.Fluids.FLOWING_WATER.getFlowing(6, false).createLegacyBlock(), 3);
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    w.setPos(Vec3.atBottomCenterOf(landing));
    w.setOnGround(true);
    w.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 8));
    w.mining.tick(site);
    long[] drySince = {-1};
    h.onEachTick(() -> {
      if (h.getTick() == 300 && drySince[0] == -1)
        h.fail("Shaft did not drain. " + w.mining.diagnostic() + " feet=" + w.blockPosition()
            + " cut=" + cut + " wall=" + wall + " seen=" + w.inReach(wall)
            + " wallState=" + level.getBlockState(wall) + " cutState=" + level.getBlockState(cut));
      if (drySince[0] == -1 && w.mining.elevatorCut(site, cut) && level.isEmptyBlock(cut)) {
        h.assertTrue(level.getBlockState(wall).is(Blocks.COBBLESTONE), "Shaft reopened before its inlet was sealed");
        drySince[0] = h.getTick();
      }
      if (drySince[0] >= 0) {
        h.assertTrue(level.getFluidState(source).isSource() && level.isEmptyBlock(cut),
            "External spring was removed or reflooded the shaft");
        if (h.getTick() - drySince[0] >= 40) h.succeed();
      }
    });
  }

  @GameTest(template = "empty", timeoutTicks = 600)
  public static void saved_plug_at_pit_corner_by_elevator_can_reopen(GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 3);
    var site = r.site();
    var q = site.mine.quarry;
    var level = h.getLevel();
    var deck = r.layout().floor.get(0);
    int index = java.util.stream.IntStream.range(0, 225).boxed()
        .filter(i -> q.walls(q.cell(site.mine, i)).size() == 2)
        .min(Comparator.comparingDouble(i -> q.cell(site.mine, i).distSqr(deck))).orElseThrow();
    QuarryLiningGameTests.select(h, site, index);
    var cut = q.cell(site.mine, index);
    var wall = q.walls(cut).stream().filter(p -> !r.layout().column(p))
        .min(Comparator.comparingDouble(p -> p.distSqr(deck))).orElseThrow();
    var outward = wall.subtract(cut);
    // The previous spring position can itself be part of the shaft casing.
    var spring = Direction.Plane.HORIZONTAL.stream().map(wall::relative)
        .filter(p -> !q.contains(p) && !q.casingColumn(p) && !r.layout().column(p) && !q.ring(p))
        .findFirst().orElse(wall.offset(outward));
    level.setBlock(cut, Blocks.DIRT.defaultBlockState(), 18);
    level.setBlock(spring, Blocks.WATER.defaultBlockState(), 3);
    level.setBlock(wall, net.minecraft.world.level.material.Fluids.FLOWING_WATER.getFlowing(7, false).createLegacyBlock(), 3);
    q.plugs.add(cut.asLong());
    site.mine = MinePlan.load(site.mine.save());
    var w = QuarryLiningGameTests.worker(h, r, cut);
    w.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 8));
    long[] firstClear = {-1};
    h.onEachTick(() -> {
      if (firstClear[0] < 0 && site.mine.quarry.done.get(index) && level.isEmptyBlock(cut)) {
        firstClear[0] = h.getTick();
        w.setNoAi(true);
      }
      if (firstClear[0] >= 0 && h.getTick() - firstClear[0] >= 40) {
        h.assertTrue(level.isEmptyBlock(cut) && level.getBlockState(wall).is(Blocks.COBBLESTONE)
            && level.getFluidState(spring).isSource(), "Saved corner plug reflooded");
        h.succeed();
      }
    });
  }

  private static void sealWall(GameTestHelper h, Block fluid) {
    var r = QuarryLiningGameTests.rig(h, Direction.SOUTH, 224);
    var s = r.site();
    var p = s.mine.quarry.cell(s.mine, 224);
    var wall = s.mine.quarry.walls(p).get(0);
    var outside = wall.offset(wall.subtract(p));
    var floor = p.below();
    h.getLevel().setBlock(p, Blocks.STONE.defaultBlockState(), 18);
    var farther = outside.offset(wall.subtract(p));
    for (var pos : List.of(wall, outside, farther, floor))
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
          && h.getLevel().getBlockState(outside).is(fluid == Blocks.WATER ? Blocks.COBBLESTONE : fluid)
          && h.getLevel().getBlockState(farther).is(fluid)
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
