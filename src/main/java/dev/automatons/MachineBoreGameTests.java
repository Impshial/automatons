package dev.automatons;

import java.util.List;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_machine")
@PrefixGameTestTemplate(false)
public final class MachineBoreGameTests {
  private static void start(Machine m) {
    ItemStack card = new ItemStack(MachineParts.item("program"));
    card.getOrCreateTag().putString("Text", "S1");
    m.equipment.setStackInSlot(1, card);
    m.mode = Machine.Mode.PROGRAM;
    m.job.start();
  }

  private static int cargo(Machine m, Item item) {
    int count = 0;
    for (int i = 0; i < m.cargo.getSlots(); i++)
      if (m.cargo.getStackInSlot(i).is(item)) count += m.cargo.getStackInSlot(i).getCount();
    return count;
  }

  private static void cutFace(Machine m) {
    m.engine = Machine.Engine.RUNNING;
    for (int i = 0; i < MachineRules.BREAK_TICKS; i++) m.advance(Direction.SOUTH);
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void blade_retains_its_existing_shovel_material_drops(GameTestHelper h) {
    Machine m = MachineGameTests.machine(h, 1);
    BlockPos p = m.grid.south(3);
    h.getLevel().setBlock(p, Blocks.SNOW_BLOCK.defaultBlockState(), 3);
    var plan = MachineTerrain.plan(m, Direction.SOUTH);
    h.assertTrue(plan.error().isEmpty() && MachineTerrain.cut(m, plan.cuts()),
        "Blade rejected its existing shovel materials");
    h.assertTrue(cargo(m, Items.SNOWBALL) == 4, "Bore change altered Blade drops");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void bore_material_and_falling_checks_follow_all_four_headings(GameTestHelper h) {
    Machine m = MachineGameTests.machine(h, 2);
    for (Direction facing : Direction.Plane.HORIZONTAL) {
      m.heading = facing;
      m.snap();
      BlockPos face = m.grid.relative(facing, 3);
      h.getLevel().setBlock(face, Blocks.OAK_LOG.defaultBlockState(), 3);
      var plan = MachineTerrain.plan(m, facing);
      h.assertTrue(
          plan.error().isEmpty() && plan.cuts().contains(face), "Wrong cutting face: " + facing);
      h.assertTrue(MachineTerrain.cut(m, plan.cuts()), "Failed cut: " + facing);
      var falling =
          FallingBlockEntity.fall(h.getLevel(), face.above(20), Blocks.SAND.defaultBlockState());
      h.assertTrue(
          MachineTerrain.fallingInPath(m, plan.destination()), "Missed falling block: " + facing);
      falling.discard();
      h.assertTrue(
          !MachineTerrain.fallingInPath(m, plan.destination()), "Retained removed falling block");
    }
    h.assertTrue(cargo(m, Items.OAK_LOG) == 4, "Rotation lost harvested logs");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void bore_accepts_breakable_materials_and_preserves_normal_drops(GameTestHelper h) {
    Machine m = MachineGameTests.machine(h, 2);
    BlockPos p = m.grid.south(3);
    List<Block> materials =
        List.of(
            Blocks.OAK_LOG,
            Blocks.OAK_PLANKS,
            Blocks.DIRT,
            Blocks.GRASS_BLOCK,
            Blocks.SAND,
            Blocks.RED_SAND,
            Blocks.GRAVEL,
            Blocks.CLAY,
            Blocks.MOSS_BLOCK,
            Blocks.STONE,
            Blocks.OBSIDIAN,
            Blocks.DIAMOND_ORE,
            Blocks.DANDELION,
            Blocks.GRASS,
            Blocks.DEAD_BUSH,
            Blocks.OAK_SAPLING,
            Blocks.OAK_LEAVES,
            Blocks.COBWEB,
            Blocks.SNOW_BLOCK,
            Blocks.GLASS);
    int initialFuel = m.fuel;
    for (Block block : materials) {
      h.getLevel().setBlock(p.below(), Blocks.GRASS_BLOCK.defaultBlockState(), 3);
      h.getLevel().setBlock(p, block.defaultBlockState(), 3);
      var plan = MachineTerrain.plan(m, Direction.SOUTH);
      h.assertTrue(
          plan.error().isEmpty() && plan.cuts().contains(p),
          "Rejected " + block + ": " + plan.error());
      h.assertTrue(MachineTerrain.cut(m, plan.cuts()), "Cut failed: " + m.status);
      h.assertTrue(h.getLevel().getBlockState(p).isAir(), "Left " + block);
      h.assertTrue(h.getLevel().getBlockState(p.below()).is(Blocks.GRASS_BLOCK), "Cut floor");
    }
    h.assertTrue(
        cargo(m, Items.OAK_LOG) == 1
            && cargo(m, Items.OAK_PLANKS) == 1
            && cargo(m, Items.DIRT) == 2
            && cargo(m, Items.SAND) == 1
            && cargo(m, Items.OBSIDIAN) == 1
            && cargo(m, Items.DIAMOND) == 1
            && cargo(m, Items.DANDELION) == 1
            && cargo(m, Items.CLAY_BALL) == 4,
        "Incorrect harvested drops");
    h.assertTrue(
        m.fuel == initialFuel - materials.size() * MachineRules.BREAK_COST,
        "Bore lost fuel or earned harvest Lumina");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void bore_keeps_unbreakables_and_protected_blocks_intact(GameTestHelper h) {
    Machine m = MachineGameTests.machine(h, 2);
    BlockPos p = m.grid.south(3);
    int fuel = m.fuel;
    for (Block block :
        List.of(Blocks.BEDROCK, Blocks.BARRIER, Blocks.END_PORTAL_FRAME, Blocks.COMMAND_BLOCK)) {
      h.getLevel().setBlock(p, block.defaultBlockState(), 3);
      h.assertTrue(!MachineTerrain.plan(m, Direction.SOUTH).error().isEmpty(), "Planned " + block);
      h.assertTrue(!MachineTerrain.cut(m, List.of(p)), "Cut " + block);
      h.assertTrue(h.getLevel().getBlockState(p).is(block), "Changed " + block);
    }
    h.getLevel().setBlock(p, Blocks.OAK_LOG.defaultBlockState(), 3);
    var data = WorldData.get(h.getLevel());
    long chunk = new ChunkPos(p).toLong();
    data.protection.put(chunk, m.owner);
    try {
      h.assertTrue(
          MachineTerrain.plan(m, Direction.SOUTH).error().contains("Protected"),
          "Protection missing from planning");
      h.assertTrue(!MachineTerrain.cut(m, List.of(p)), "Bypassed final protection check");
      h.assertTrue(h.getLevel().getBlockState(p).is(Blocks.OAK_LOG), "Protected log removed");
      h.assertTrue(m.fuel == fuel && m.usedSlots() == 0, "Blocked cut charged fuel or added loot");
    } finally {
      data.protection.remove(chunk);
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void bore_breaks_containers_without_losing_or_duplicating_contents(
      GameTestHelper h) {
    Machine m = MachineGameTests.machine(h, 2);
    BlockPos p = m.grid.south(3);
    h.getLevel().setBlock(p, Blocks.CHEST.defaultBlockState(), 3);
    var chest = (ChestBlockEntity) h.getLevel().getBlockEntity(p);
    chest.setItem(0, new ItemStack(Items.DIAMOND, 17));
    cutFace(m);
    h.assertTrue(
        h.getLevel().getBlockState(p).isAir() && cargo(m, Items.CHEST) == 1, "Chest was not mined");
    int loose =
        h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(p).inflate(2)).stream()
            .filter(e -> e.getItem().is(Items.DIAMOND))
            .mapToInt(e -> e.getItem().getCount())
            .sum();
    h.assertTrue(loose + cargo(m, Items.DIAMOND) == 17, "Chest contents lost/duplicated");
    h.getLevel().setBlock(p, Blocks.SHULKER_BOX.defaultBlockState(), 3);
    ((ShulkerBoxBlockEntity) h.getLevel().getBlockEntity(p))
        .setItem(0, new ItemStack(Items.EMERALD, 23));
    h.assertTrue(MachineTerrain.cut(m, List.of(p)), "Shulker box rejected");
    ItemStack box = ItemStack.EMPTY;
    for (int i = 0; i < m.cargo.getSlots(); i++)
      if (m.cargo.getStackInSlot(i).is(Items.SHULKER_BOX)) box = m.cargo.getStackInSlot(i);
    var tag = BlockItem.getBlockEntityData(box);
    h.assertTrue(
        tag != null
            && tag.getList("Items", 10).size() == 1
            && ItemStack.of(tag.getList("Items", 10).getCompound(0)).getCount() == 23,
        "Packed shulker inventory lost");
    h.assertTrue(
        h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(p).inflate(2)).stream()
            .noneMatch(e -> e.getItem().is(Items.EMERALD)),
        "Shulker contents also spilled");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void bore_checks_cargo_and_fuel_before_breaking_soft_materials(GameTestHelper h) {
    Machine m = MachineGameTests.machine(h, 2);
    BlockPos p = m.grid.south(3);
    h.getLevel().setBlock(p, Blocks.OAK_LOG.defaultBlockState(), 3);
    for (int i = 0; i < m.cargo.getSlots(); i++)
      m.cargo.setStackInSlot(i, new ItemStack(Items.DIRT, 64));
    int fuel = m.fuel;
    cutFace(m);
    h.assertTrue(
        h.getLevel().getBlockState(p).is(Blocks.OAK_LOG) && m.fuel == fuel,
        "Full cargo removed wood or spent fuel");
    m.cargo.setStackInSlot(0, ItemStack.EMPTY);
    m.fuel = 0;
    h.assertTrue(
        !MachineTerrain.cut(m, List.of(p)) && h.getLevel().getBlockState(p).is(Blocks.OAK_LOG),
        "Unfuelled bore broke wood");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 240)
  public static void bore_waits_for_sand_and_gravel_then_cuts_the_same_face(GameTestHelper h) {
    Machine m = MachineGameTests.machine(h, 2);
    BlockPos origin = m.grid;
    for (int x : new int[] {-1, 1}) {
      for (int y = 0; y < 3; y++)
        h.getLevel().setBlock(origin.offset(x, y, 3), Blocks.STONE.defaultBlockState(), 3);
      for (int y = 3; y < 10; y++)
        h.getLevel()
            .setBlock(
                origin.offset(x, y, 3),
                (x < 0 ? Blocks.SAND : Blocks.GRAVEL).defaultBlockState(),
                3);
    }
    int fuel = m.fuel;
    long[] lastCut = {-1};
    int[] lastMined = {0};
    h.onEachTick(
        () -> {
          int mined =
              cargo(m, Items.COBBLESTONE)
                  + cargo(m, Items.SAND)
                  + cargo(m, Items.GRAVEL)
                  + cargo(m, Items.FLINT);
          if (mined > lastMined[0]) {
            lastMined[0] = mined;
            lastCut[0] = h.getLevel().getGameTime();
          }
          if (m.motionTicks > 0 || !m.grid.equals(origin)) {
            h.assertTrue(mined == 20, "Advanced before the falling columns were mined: " + mined);
            h.assertTrue(
                h.getLevel().getGameTime() - lastCut[0] >= MachineRules.BORE_SETTLE_TICKS,
                "Skipped settling delay after final batch");
            h.assertTrue(
                !MachineTerrain.fallingInPath(m, origin.south()), "Drove under falling blocks");
          }
        });
    start(m);
    h.runAfterDelay(
        210,
        () -> {
          h.assertTrue(
              m.grid.equals(origin.south()) && m.job.start == null,
              "Did not finish at the original floor height: " + m.status);
          h.assertTrue(
              cargo(m, Items.SAND) == 7 && cargo(m, Items.GRAVEL) + cargo(m, Items.FLINT) == 7,
              "Falling block drops missing");
          h.assertTrue(
              m.fuel == fuel - 20 * MachineRules.BREAK_COST - MachineRules.MOVE_COST,
              "Repeated cuts charged incorrect fuel");
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 160)
  public static void bore_waits_for_high_falling_blocks_beyond_the_initial_pause(GameTestHelper h) {
    Machine m = MachineGameTests.machine(h, 2);
    BlockPos origin = m.grid;
    FallingBlockEntity.fall(
        h.getLevel(), origin.south(3).above(60), Blocks.SAND.defaultBlockState());
    start(m);
    m.engine = Machine.Engine.RUNNING;
    h.runAfterDelay(
        25,
        () ->
            h.assertTrue(
                m.grid.equals(origin) && m.motionTicks == 0,
                "Advanced while sand was still high above the cutting area"));
    h.runAfterDelay(
        130,
        () -> {
          h.assertTrue(
              m.grid.equals(origin.south()) && cargo(m, Items.SAND) == 1,
              "Did not resume after high sand settled: " + m.status);
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 130)
  public static void bore_pause_reload_retains_settling_and_does_not_repeat_paid_cuts(
      GameTestHelper h) {
    Machine m = MachineGameTests.machine(h, 2);
    BlockPos origin = m.grid;
    h.getLevel().setBlock(origin.south(3), Blocks.DIRT.defaultBlockState(), 3);
    start(m);
    m.engine = Machine.Engine.RUNNING;
    for (int i = 0; i < MachineRules.BREAK_TICKS; i++) m.job.tick();
    int fuel = m.fuel;
    m.halt("Paused");
    CompoundTag saved = new CompoundTag();
    m.addAdditionalSaveData(saved);
    h.assertTrue(
        saved.getInt("BoreSettleTicks") == MachineRules.BORE_SETTLE_TICKS,
        "Did not persist settling delay");
    m.readAdditionalSaveData(saved);
    h.assertTrue(!m.job.active && m.engine == Machine.Engine.OFF, "Reload restarted the job");
    m.engine = Machine.Engine.RUNNING;
    for (int i = 0; i < 100; i++) m.advance(Direction.SOUTH);
    h.assertTrue(
        m.motionTicks == 0 && m.fuel == fuel && cargo(m, Items.DIRT) == 1,
        "Repeated input bypassed delay or repeated a paid cut");
    m.job.resume();
    h.runAfterDelay(
        80,
        () -> {
          h.assertTrue(
              m.grid.equals(origin.south())
                  && cargo(m, Items.DIRT) == 1
                  && m.fuel == fuel - MachineRules.MOVE_COST,
              "Resume lost progress or duplicated drops");
          h.succeed();
        });
  }
}
