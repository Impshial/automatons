package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_recovery")
@PrefixGameTestTemplate(false)
public final class QuarryRecoveryGameTests {
  private static int serial;

  static MinePlan pit(GameTestHelper h, Direction direction, int clearedLayers) {
    ServerLevel level = h.getLevel();
    BuildingProject project = new BuildingProject();
    project.purpose = WorksitePurpose.QUARRY;
    project.anchor = new BlockPos(10000 + ++serial * 96, 120, 10000);
    project.front = direction;
    MinePlan m = new MinePlan();
    m.entrance = new SiteLayout(project, level).shaft(); m.forward = direction;
    m.quarry = QuarryPlan.create(level, project); m.shaftDepth = 1;
    m.stage = MinePlan.Stage.READY; m.depotRequired = false;
    for (int x = (project.anchor.getX() - 40) >> 4; x <= (project.anchor.getX() + 40) >> 4; x++)
      for (int z = (project.anchor.getZ() - 40) >> 4; z <= (project.anchor.getZ() + 40) >> 4; z++)
        level.setChunkForced(x, z, true);
    // Intact walls, several already excavated layers and a real floor. No player save is used.
    for (BlockPos p : BlockPos.betweenClosed(
        new BlockPos(m.quarry.minimum.getX() - 2, m.quarry.topY - clearedLayers - 2, m.quarry.minimum.getZ() - 2),
        new BlockPos(m.quarry.maximum.getX() + 2, m.entrance.getY() + 2, m.quarry.maximum.getZ() + 2))) {
      boolean air = p.getY() >= m.entrance.getY()
          || m.quarry.contains(p) && p.getY() > m.quarry.topY - clearedLayers;
      level.setBlock(p, air ? Blocks.AIR.defaultBlockState() : Blocks.STONE.defaultBlockState(), 18);
    }
    for (int d = 1; d <= clearedLayers + 1; d++) {
      level.setBlock(m.ladder(d).relative(direction.getOpposite()), Blocks.STONE.defaultBlockState(), 18);
      level.setBlock(m.ladder(d), m.ladderState(), 18);
    }
    return m;
  }

  @GameTest(template = "empty", timeoutTicks = 100)
  public static void existing_pit_recovers_all_rotations_and_partial_floor(GameTestHelper h) {
    List<MinePlan> mines = new ArrayList<>();
    for (Direction direction : Direction.Plane.HORIZONTAL) {
      MinePlan m = pit(h, direction, 4); mines.add(m);
      for (int i = 0; i < 35; i++)
        h.getLevel().setBlock(m.quarry.cell(m, i).below(4), Blocks.AIR.defaultBlockState(), 18);
      h.getLevel().setBlock(m.quarry.cell(m, 70).below(3), Blocks.TORCH.defaultBlockState(), 18);
    }
    h.onEachTick(() -> {
      boolean complete = true;
      for (MinePlan m : mines) complete &= m.quarry.recover(h.getLevel(), m);
      if (!complete) return;
      for (MinePlan m : mines) {
        h.assertTrue(m.quarry.layer == 4 && m.quarry.done.cardinality() == 35, "Partial layer lost at " + m.forward);
        h.assertTrue(m.shaftDepth == 4 && m.stage == MinePlan.Stage.READY, "Old depth retained");
        h.assertTrue(!m.quarry.excavatedAny && !m.quarry.excavatedLayer, "Recovery awarded excavation credit");
        h.assertTrue(h.getLevel().getBlockState(m.quarry.cell(m, 36)).is(Blocks.STONE), "Recovery changed terrain");
        h.assertTrue(!m.torches.isEmpty(), "Old floor torch was not registered for cleanup");
        var restored = MinePlan.load(m.save());
        h.assertTrue(restored.quarry.recovered && restored.shaftDepth == 4
            && restored.quarry.done.equals(m.quarry.done), "Reload lost recovery");
        h.assertTrue(m.quarry.cave(h.getLevel(), m, m.quarry.cell(m, 34)).isEmpty(), "Recovered air retriggered a cave warning");
        BlockPos unexplored = m.quarry.cell(m, 100).below();
        for (int depth = 0; depth < 3; depth++)
          h.getLevel().setBlock(unexplored.below(depth), Blocks.AIR.defaultBlockState(), 18);
        h.assertTrue(!m.quarry.cave(h.getLevel(), m, unexplored.above()).isEmpty(), "Recovery approved an unexplored three-block void");
      }
      h.succeed();
    });
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void broken_ladder_recovers_first_missing_rung_without_skipping_rock(GameTestHelper h) {
    var m = pit(h, Direction.NORTH, 3); m.paused = true;
    h.getLevel().setBlock(m.ladder(2), Blocks.AIR.defaultBlockState(), 18);
    h.onEachTick(() -> {
      if (!m.quarry.recover(h.getLevel(), m)) return;
      h.assertTrue(m.quarry.layer == 3 && m.shaftDepth == 2 && m.stage == MinePlan.Stage.SHAFT
          && m.construction == 0, "Missing ladder section was skipped");
      h.assertTrue(m.paused && m.quarry.done.isEmpty(), "Recovery overrode pause or credited solid rock");
      h.assertTrue(h.getLevel().getBlockState(m.ladder(2)).isAir(), "Recovery conjured a ladder");
      h.succeed();
    });
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void fresh_quarry_preserves_fluids_solids_and_wrong_facing_ladders(GameTestHelper h) {
    var m = pit(h, Direction.WEST, 0);
    h.getLevel().setBlock(m.ladder(1), m.ladderState().setValue(LadderBlock.FACING, Direction.EAST), 18);
    h.getLevel().setBlock(m.quarry.cell(m, 12), Blocks.WATER.defaultBlockState(), 18);
    h.onEachTick(() -> {
      if (!m.quarry.recover(h.getLevel(), m)) return;
      h.assertTrue(m.quarry.layer == 0 && m.quarry.done.isEmpty()
          && m.shaftDepth == 0 && m.stage == MinePlan.Stage.READY, "Fresh terrain or invalid ladder credited");
      h.succeed();
    });
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void recovery_is_bounded_shared_and_waits_for_loaded_chunks(GameTestHelper h) {
    var m = pit(h, Direction.SOUTH, 8);
    for (int i = 0; i < 100; i++) h.assertTrue(!m.quarry.recover(h.getLevel(), m), "Survey ran more than one layer per tick");
    MinePlan unknown = new MinePlan(); unknown.entrance = new BlockPos(2000000, 120, 2000000);
    unknown.quarry = new QuarryPlan(); unknown.quarry.minimum = unknown.entrance;
    unknown.quarry.maximum = unknown.entrance.offset(14, 0, 14); unknown.quarry.topY = 119;
    unknown.quarry.bottomY = -64;
    h.assertTrue(!unknown.quarry.recover(h.getLevel(), unknown)
        && h.getLevel().getChunkSource().getChunkNow(2000000 >> 4, 2000000 >> 4) == null,
        "Recovery loaded or credited an unloaded chunk");
    h.onEachTick(() -> {
      if (!m.quarry.recover(h.getLevel(), m)) return;
      h.assertTrue(m.quarry.layer == 8 && m.shaftDepth == 8, "Deep survey did not finish");
      h.succeed();
    });
  }

  @GameTest(template = "empty", timeoutTicks = 160)
  public static void worker_in_recovered_pit_can_walk_to_ladder_and_exit(GameTestHelper h) {
    var m = pit(h, Direction.SOUTH, 4);
    var level = h.getLevel();
    // Leave the next rung unbuilt: the recovered working floor is the last cleared layer.
    level.setBlock(m.ladder(5), Blocks.STONE.defaultBlockState(), 18);
    var w = Automatons.LUMBERTON.get().create(level);
    w.owner = UUID.randomUUID(); w.setJob(WorkerJob.QUARRYTON); w.setNoAi(false); w.operating(WorkerEnergy.CAPACITY);
    w.setPos(m.chamber().getX() + .5, m.entrance.getY() - 4, m.chamber().getZ() + 3.5);
    w.setOnGround(true);
    boolean[] started = {false};
    h.onEachTick(() -> {
      if (!m.quarry.recover(level, m)) return;
      if (!started[0]) {
        // Reconcile the new layer's shaft construction before resuming work.
        var tag = new net.minecraft.nbt.CompoundTag(); tag.put("Access", m.save()); w.mining.load(tag);
        WorldData.get(level).mines.put(m.id, m); started[0] = true;
      }
      w.tickCount++;
      w.mining.returnToSurface();
      w.getNavigation().tick(); w.getMoveControl().tick();
      w.mining.motionTick(); w.travel(new Vec3(w.xxa, w.yya, w.zza));
      if (w.getY() >= m.entrance.getY() - .2 && !m.quarry.contains(w.blockPosition())) h.succeed();
      if (h.getTick() > 145) h.fail(w.mining.diagnostic());
    });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void idle_destination_uses_totem_after_reload_but_recall_uses_pedestal(GameTestHelper h) {
    var w = Automatons.LUMBERTON.get().create(h.getLevel()); w.setJob(WorkerJob.RUNNERTON);
    w.owner = UUID.randomUUID(); w.homeId = UUID.randomUUID(); w.totemId = UUID.randomUUID();
    w.home = new BlockPos(1, 100, 1); w.totem = new BlockPos(40, 100, 40);
    var n = new net.minecraft.nbt.CompoundTag(); w.addAdditionalSaveData(n);
    var loaded = Automatons.LUMBERTON.get().create(h.getLevel()); loaded.readAdditionalSaveData(n);
    h.assertTrue(w.totem.equals(loaded.running.idleDestination("Waiting for deliveries")), "Reload sent idle worker to Pedestal");
    h.assertTrue(w.home.equals(loaded.running.idleDestination("Recalled")), "Explicit recall no longer reaches Pedestal");
    loaded.totem = null;
    h.assertTrue(w.home.equals(loaded.running.idleDestination("Unassigned")), "Unassigned fallback lost");
    h.succeed();
  }
}
