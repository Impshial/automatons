package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_quarry_lining")
@PrefixGameTestTemplate(false)
public final class QuarryLiningGameTests {
  static QuarryElevatorGameTests.Rig rig(GameTestHelper h, Direction front, int index) {
    var r = QuarryElevatorGameTests.rig(h, front, 3);
    select(h, r.site(), index);
    return r;
  }

  static void select(GameTestHelper h, Station s, int index) {
    var q = s.mine.quarry;
    for (int i = 0; i < 225; i++)
      h.getLevel().setBlock(q.cell(s.mine, i), Blocks.AIR.defaultBlockState(), 18);
    q.done.set(0, 225);
    q.done.clear(index);
    q.elevatorDepth = q.layer + 1;
    var layout = new QuarryElevatorLayout(s.project(), h.getLevel());
    for (var column : layout.floor)
      for (int y = layout.top; y >= q.y() - 1; y--)
        h.getLevel().setBlock(column.atY(y), Blocks.AIR.defaultBlockState(), 18);
  }

  static Lumberton worker(GameTestHelper h, QuarryElevatorGameTests.Rig r, BlockPos target) {
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    var q = r.site().mine.quarry;
    BlockPos beside = target.relative(r.site().mine.forward.getClockWise());
    if (!q.contains(beside)) beside = target.relative(r.site().mine.forward.getCounterClockWise());
    w.setPos(Vec3.atBottomCenterOf(beside));
    w.cargo.setStackInSlot(0, new ItemStack(Items.TORCH, 16));
    w.setNoAi(false);
    return w;
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void worker_seals_water_through_intact_wall_at_four_blocks(GameTestHelper h) {
    int index = QuarryPlan.rowCell(14, 7);
    var r = rig(h, Direction.SOUTH, index);
    var level = h.getLevel();
    var site = r.site();
    var q = site.mine.quarry;
    var cell = q.cell(site.mine, index);
    var outward = site.mine.forward;
    var wall = cell.relative(outward);
    var water = wall.relative(outward);
    level.setBlock(wall, Blocks.STONE.defaultBlockState(), 18);
    level.setBlock(wall.above(), Blocks.STONE.defaultBlockState(), 18);
    level.setBlock(water, Blocks.WATER.defaultBlockState(), 18);
    level.setBlock(water.relative(outward), Blocks.WATER.defaultBlockState(), 18);
    var w = worker(h, r, cell);
    w.setNoAi(true);
    w.setPos(Vec3.atBottomCenterOf(water.relative(outward.getOpposite(), 4)));
    w.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 2));
    h.assertTrue(!w.inReach(water) && Lumberton.withinWaterFillReach(w.position(), water)
        && !Lumberton.withinWaterFillReach(w.position().add(Vec3.atLowerCornerOf(outward.getOpposite().getNormal()).scale(.1)), water),
        "Hidden target must be exactly at the four-block limit");
    w.mining.tick(site);
    h.assertTrue(q.done.get(index) && level.getBlockState(wall).is(Blocks.STONE)
        && level.getBlockState(water).is(Blocks.COBBLESTONE) && w.mining.carried(Items.COBBLESTONE) == 1
        && level.getFluidState(water.relative(outward)).isSource(), "Failed to seal just the hidden water");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 600)
  public static void wall_ore_is_mined_and_replaced_without_opening_a_leak(GameTestHelper h) {
    int index = QuarryPlan.rowCell(14, 7);
    var r = rig(h, Direction.WEST, index);
    var site = r.site();
    var q = site.mine.quarry;
    var cell = q.cell(site.mine, index);
    var wall = cell.relative(site.mine.forward);
    var behind = wall.relative(site.mine.forward);
    var level = h.getLevel();
    level.setBlock(wall, Blocks.IRON_ORE.defaultBlockState(), 18);
    level.setBlock(behind, Blocks.WATER.defaultBlockState(), 18);
    level.setBlock(behind.relative(site.mine.forward), Blocks.DIAMOND_ORE.defaultBlockState(), 18);
    var w = worker(h, r, cell);
    w.cargo.setStackInSlot(1, new ItemStack(Items.DIRT, 2));
    h.onEachTick(() -> {
      h.assertTrue(level.getBlockState(wall).is(Blocks.IRON_ORE) || level.getBlockState(wall).is(Blocks.DIRT),
          "Wall was left open");
      if (!q.done.get(index)) return;
      h.assertTrue(level.getBlockState(wall).is(Blocks.DIRT) && w.mining.carried(Items.RAW_IRON) == 1
          && w.tools.getStackInSlot(0).getDamageValue() == 1 && w.mining.carried(Items.DIRT) == 0
          && level.getBlockState(behind).is(Blocks.DIRT)
          && level.getBlockState(behind.relative(site.mine.forward)).is(Blocks.DIAMOND_ORE),
          "Incorrect wall drops, filler cost or mining depth");
      w.setNoAi(true);
      h.succeed();
    });
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void quarry_kit_has_one_pickaxe_display_over_the_pit_door(GameTestHelper h) {
    var t = BuildingTemplate.load(h.getLevel(), "quarryton_surface");
    h.assertTrue(t.frames.size() == 1 && t.materials.get(Items.ITEM_FRAME) == 1
        && t.materials.get(Items.STONE_PICKAXE) == 1, "Quarry kit display cost mismatch");
    var frame = t.frames.get(0);
    for (var front : Direction.Plane.HORIZONTAL) {
      var anchor = h.absolutePos(new BlockPos(8, 4, 8));
      var outward = t.rotationFor(front).rotate(frame.facing());
      var position = t.world(anchor, front, frame.local());
      var door = t.world(anchor, front, new BlockPos(8, 1, 6));
      h.assertTrue(frame.item() == Items.STONE_PICKAXE && position.relative(outward.getOpposite()).equals(door.above(2)),
          "Misaligned display at " + front);
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 500)
  public static void worker_lines_a_cave_from_the_uncut_ledge(GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 4);
    var site = r.site();
    var q = site.mine.quarry;
    int index = QuarryPlan.rowCell(14, 0);
    var cut = q.cell(site.mine, index);
    var next = q.cell(site.mine, QuarryPlan.rowCell(14, 1));
    var floor = cut.below();
    var level = h.getLevel();
    for (BlockPos p : BlockPos.betweenClosed(cut.offset(-5, -4, -5), floor)) {
      level.setBlock(p, (p.getY() == cut.getY() - 4 ? Blocks.WATER : Blocks.CAVE_AIR)
          .defaultBlockState(), 18);
    }
    level.setBlock(cut, Blocks.AIR.defaultBlockState(), 18);
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    w.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 4));
    w.setPos(Vec3.atBottomCenterOf(cut.offset(-4, 1, 0)));
    w.mining.tick(site);
    h.assertTrue(q.claim(w, site) == index, "Worker must own the open corner cell");
    w.setPos(Vec3.atBottomCenterOf(cut.offset(-1, 1, -3)));
    w.setNoAi(false);
    boolean[] lined = {false};
    h.onEachTick(() -> {
      h.assertTrue(w.getY() >= cut.getY(), "Worker descended into the cave");
      if (!q.done.get(index)) return;
      if (!lined[0]) {
        h.assertTrue(level.getBlockState(floor).is(Blocks.COBBLESTONE)
            && w.mining.carried(Items.COBBLESTONE) == 3, "Expected one paid floor block");
        h.assertTrue(level.isEmptyBlock(floor.below())
            && level.getFluidState(cut.below(4)).isSource(), "Cave below the floor was changed");
        lined[0] = true;
      }
      if (q.done.get(QuarryPlan.rowCell(14, 1))) {
        h.assertTrue(level.isEmptyBlock(next) && level.getBlockState(next.below()).is(Blocks.COBBLESTONE),
            "Worker did not excavate and line the next cell");
        w.setNoAi(true);
        h.succeed();
      }
    });
  }

  @GameTest(template = "empty", timeoutTicks = 500)
  public static void waterlogged_quarry_floor_keeps_its_solid_block(GameTestHelper h) {
    var r = rig(h, Direction.SOUTH, 112);
    var site = r.site();
    var cut = site.mine.quarry.cell(site.mine, 112);
    var property = net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED;
    h.getLevel().setBlock(cut.below(), Blocks.STONE_SLAB.defaultBlockState().setValue(property, true), 18);
    var w = worker(h, r, cut);
    w.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 4));
    h.onEachTick(() -> {
      if (!site.mine.quarry.done.get(112)) return;
      var floor = h.getLevel().getBlockState(cut.below());
      h.assertTrue(floor.is(Blocks.STONE_SLAB) && floor.getFluidState().isEmpty()
          && w.mining.carried(Items.COBBLESTONE) == 4, "Lost waterlogged host or charged for an existing floor");
      w.setNoAi(true); h.succeed();
    });
  }

  @GameTest(template = "empty", timeoutTicks = 800)
  public static void mineshaft_ceiling_is_mined_then_floored_only_when_exposed(GameTestHelper h) {
    var r = rig(h, Direction.SOUTH, 112);
    var s = r.site();
    var q = s.mine.quarry;
    BlockPos p = q.cell(s.mine, 112);
    h.getLevel().setBlock(p, Blocks.STONE.defaultBlockState(), 18);
    h.getLevel().setBlock(p.below(), Blocks.STONE.defaultBlockState(), 18);
    h.getLevel().setBlock(p.below(2), Blocks.CAVE_AIR.defaultBlockState(), 18);
    var w = worker(h, r, p);
    int[] stage = {0};
    h.onEachTick(
        () -> {
          h.assertTrue(!s.mine.paused && w.getHealth() == 30, "Cave paused or injured worker");
          if (!s.mine.quarry.done.get(112)) return;
          if (stage[0]++ == 0) {
            h.assertTrue(
                h.getLevel().getBlockState(p.below(2)).isAir(),
                "Probed or filled below solid ceiling");
            h.assertTrue(w.mining.carried(Items.COBBLESTONE) == 1, "First cut drop lost");
            q.next();
            select(h, s, 112);
            h.getLevel().setBlock(p.below(), Blocks.STONE.defaultBlockState(), 18);
            w.setPos(Vec3.atBottomCenterOf(p.east().below()));
          } else {
            h.assertTrue(
                h.getLevel().getBlockState(p.below()).isAir(), "Finished interior was filled");
            h.assertTrue(
                h.getLevel().getBlockState(p.below(2)).is(Blocks.COBBLESTONE),
                "Missing immediate floor");
            h.assertTrue(
                w.mining.carried(Items.COBBLESTONE) == 1
                    && w.tools.getStackInSlot(0).getDamageValue() == 2,
                "Cut/fill cost or tool wear duplicated");
            w.setNoAi(true);
            h.succeed();
          }
        });
  }

  @GameTest(template = "empty", timeoutTicks = 500)
  public static void buried_water_waits_until_its_stone_cover_is_mined(GameTestHelper h) {
    var r = rig(h, Direction.SOUTH, 112);
    var s = r.site();
    var q = s.mine.quarry;
    BlockPos cut = q.cell(s.mine, 112), cover = cut.below(), water = cover.below();
    for (BlockPos p : List.of(cut, cover)) h.getLevel().setBlock(p, Blocks.STONE.defaultBlockState(), 18);
    for (Direction d : Direction.values())
      h.getLevel().setBlock(water.relative(d), Blocks.STONE.defaultBlockState(), 18);
    h.getLevel().setBlock(water, Blocks.WATER.defaultBlockState(), 18);
    var w = worker(h, r, cut);
    boolean[] first = {true};
    h.onEachTick(() -> {
      h.assertTrue(!s.mine.paused && w.getHealth() == 30, "Buried water interrupted safe work");
      if (!q.done.get(112)) return;
      if (first[0]) {
        h.assertTrue(h.getLevel().getBlockState(cover).is(Blocks.STONE)
            && h.getLevel().getBlockState(water).is(Blocks.WATER)
            && q.plugs.isEmpty(), "Water behind the solid floor was disturbed");
        first[0] = false;
        q.next();
        select(h, s, 112);
        h.getLevel().setBlock(cover, Blocks.STONE.defaultBlockState(), 18);
        w.setPos(Vec3.atBottomCenterOf(cover.east()));
      } else {
        h.assertTrue(h.getLevel().isEmptyBlock(cover) && h.getLevel().getBlockState(water).is(Blocks.COBBLESTONE)
            && q.plugs.contains(water.asLong()), "Newly exposed water was left unsealed");
        h.assertTrue(w.mining.carried(Items.COBBLESTONE) == 1, "Wrong cost for two cuts and one plug");
        w.setNoAi(true);
        h.succeed();
      }
    });
  }

  @GameTest(template = "empty", timeoutTicks = 500)
  public static void already_air_cell_uses_dirt_and_survives_reload(GameTestHelper h) {
    var r = rig(h, Direction.SOUTH, 112);
    var s = r.site();
    var p = s.mine.quarry.cell(s.mine, 112);
    h.getLevel().setBlock(p.below(), Blocks.AIR.defaultBlockState(), 18);
    var w = worker(h, r, p);
    boolean[] reloaded = {false};
    h.onEachTick(
        () -> {
          if (!reloaded[0] && w.status().contains("cobblestone or dirt")) {
            h.assertTrue(!s.mine.quarry.done.get(112), "Shortage completed cell");
            s.mine = MinePlan.load(s.mine.save());
            w.mining.release();
            w.cargo.setStackInSlot(1, new ItemStack(Items.DIRT, 2));
            reloaded[0] = true;
          }
          if (s.mine.quarry.done.get(112)) {
            h.assertTrue(
                reloaded[0] && h.getLevel().getBlockState(p.below()).is(Blocks.DIRT),
                "Reload/fallback failed reloaded="
                    + reloaded[0]
                    + " floor="
                    + h.getLevel().getBlockState(p.below())
                    + " "
                    + w.mining.diagnostic());
            h.assertTrue(
                w.mining.carried(Items.DIRT) == 1
                    && w.tools.getStackInSlot(0).getDamageValue() == 0,
                "Air work charged twice");
            w.setNoAi(true);
            h.succeed();
          }
        });
  }

  @GameTest(template = "empty", timeoutTicks = 800)
  public static void corner_north_two_layers(GameTestHelper h) {
    corner(h, Direction.NORTH);
  }

  @GameTest(template = "empty", timeoutTicks = 800)
  public static void corner_east_two_layers(GameTestHelper h) {
    corner(h, Direction.EAST);
  }

  @GameTest(template = "empty", timeoutTicks = 800)
  public static void corner_south_two_layers(GameTestHelper h) {
    corner(h, Direction.SOUTH);
  }

  @GameTest(template = "empty", timeoutTicks = 800)
  public static void corner_west_two_layers(GameTestHelper h) {
    corner(h, Direction.WEST);
  }

  private static void corner(GameTestHelper h, Direction front) {
    var r = rig(h, front, 224);
    var s = r.site();
    var q = s.mine.quarry;
    var p = q.cell(s.mine, 224);
    var walls = q.walls(p);
    h.assertTrue(walls.size() == 2, "Corner must own only its two sides");
    Set<BlockPos> ring = new HashSet<>();
    for (int i = 0; i < 225; i++) ring.addAll(q.walls(q.cell(s.mine, i)));
    h.assertTrue(ring.size() == 60, "Outside walls must omit the four diagonal corners");
    // This fixture measures only pit work. An opening beside the elevator is a separate
    // repair, and a hole under the deck is now a separately paid shaft floor.
    ring.removeIf(cell -> q.casingColumn(cell) || q.accessCell(s.mine, cell));
    for (var wall : ring)
      for (int d = 0; d < 2; d++)
        h.getLevel().setBlock(wall.below(d), Blocks.CAVE_AIR.defaultBlockState(), 18);
    h.getLevel().setBlock(p.below(), Blocks.CAVE_AIR.defaultBlockState(), 18);
    h.getLevel().setBlock(p.below(2), Blocks.CAVE_AIR.defaultBlockState(), 18);
    var natural = walls.get(0);
    h.getLevel().setBlock(natural, Blocks.STONE.defaultBlockState(), 18);
    var w = worker(h, r, p);
    w.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 12));
    w.cargo.setStackInSlot(2, new ItemStack(Items.DIRT, 4));
    int[] stage = {0};
    h.onEachTick(
        () -> {
          if (h.getTick() % 100 == 0)
            System.out.println(
                "CORNER "
                    + front
                    + " stage="
                    + stage[0]
                    + " walls="
                    + walls.stream().map(x -> h.getLevel().getBlockState(x).toString()).toList()
                    + " "
                    + w.mining.diagnostic());
          if (!q.done.get(224)) return;
          if (stage[0]++ == 0) {
            h.assertTrue(
                h.getLevel().getBlockState(natural).is(Blocks.STONE), "Natural wall replaced");
            for (var wall : walls)
              h.assertTrue(!h.getLevel().getBlockState(wall).isAir(), "Incomplete corner");
            h.assertTrue(
                w.mining.carried(Items.COBBLESTONE) == 10 && w.mining.carried(Items.DIRT) == 4,
                "Priority/cost wrong");
            for (var wall : ring)
              if (!walls.contains(wall))
                h.assertTrue(h.getLevel().getBlockState(wall).isAir(), "Unworked edge prebuilt");
            q.next();
            select(h, s, 224);
            // Restore the previously paid footing as the next mining target.
            h.getLevel().setBlock(p.below(), Blocks.COBBLESTONE.defaultBlockState(), 18);
            w.setPos(Vec3.atBottomCenterOf(p.relative(front.getCounterClockWise()).below()));
          } else {
            for (var wall : walls)
              h.assertTrue(!h.getLevel().getBlockState(wall).isAir(), "Upper wall was mined");
            h.assertTrue(
                h.getLevel().getBlockState(p.below()).isAir()
                    && h.getLevel().getBlockState(p.below(2)).is(Blocks.COBBLESTONE),
                "Old floor did not become next cut");
            h.assertTrue(
                w.mining.carried(Items.COBBLESTONE) == 8,
                "Second layer duplicated or lost material");
            w.setNoAi(true);
            h.succeed();
          }
        });
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void wall_permission_excludes_excavation_and_elevator_routes(GameTestHelper h) {
    var r = rig(h, Direction.SOUTH, 224);
    var s = r.site();
    var q = s.mine.quarry;
    var p = q.cell(s.mine, 224);
    var w = worker(h, r, p);
    w.setNoAi(true);
    var wall = q.walls(p).get(0);
    h.getLevel().setBlock(wall, Blocks.AIR.defaultBlockState(), 18);
    var task =
        new MinePlan.Task(wall, Blocks.COBBLESTONE.defaultBlockState(), "Lining quarry wall");
    h.assertTrue(MiningRules.hazard(w, s, task) == null, "Authorized ring placement blocked");
    h.assertTrue(
        "Outside mining range"
            .equals(MiningRules.hazard(w, s, new MinePlan.Task(wall, null, "Quarrying"))),
        "Ring excavatable");
    h.assertTrue(
        !q.wallPlacement(s, new MinePlan.Task(wall.above(), task.place(), task.activity())),
        "Wrong layer allowed");
    var ring = new HashSet<BlockPos>();
    for (int i = 0; i < 225; i++) ring.addAll(q.walls(q.cell(s.mine, i)));
    boolean intersection = false;
    for (var cell : ring)
      if (q.liningAccess(s, cell)) {
        intersection = true;
        h.assertTrue(
            !q.wallPlacement(s, new MinePlan.Task(cell, task.place(), task.activity())),
            "Elevator route walled off");
      }
    h.assertTrue(intersection, "Fixture did not exercise actual elevator intersection");
    var data = WorldData.get(h.getLevel());
    long chunk = new net.minecraft.world.level.ChunkPos(wall).toLong();
    data.protection.put(chunk, s.owner);
    try {
      h.assertTrue(
          "Protected area".equals(MiningRules.hazard(w, s, task)), "Protected wall filled");
    } finally {
      data.protection.remove(chunk);
    }
    h.succeed();
  }
}
