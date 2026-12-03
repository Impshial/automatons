package dev.automatons;

import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_recovery")
@PrefixGameTestTemplate(false)
public final class QuarryVoidGameTests {
  private record Pit(ServerLevel level, MinePlan mine, BlockPos target) {
    QuarryPlan plan() {
      return mine.quarry;
    }

    void air(BlockPos pos) {
      level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18);
    }

    void stone(BlockPos pos) {
      level.setBlock(pos, Blocks.STONE.defaultBlockState(), 18);
    }

    String warning() {
      return plan().cave(level, mine, target);
    }
  }

  private static Pit pit(GameTestHelper h) {
    BlockPos target = h.absolutePos(new BlockPos(4, 6, 4));
    var level = h.getLevel();
    for (BlockPos pos : BlockPos.betweenClosed(target.offset(-3, -4, -3), target.offset(3, 4, 3)))
      level.setBlock(pos, Blocks.STONE.defaultBlockState(), 18);
    MinePlan mine = new MinePlan();
    mine.entrance = target.above(4);
    mine.forward = Direction.SOUTH;
    mine.quarry = new QuarryPlan();
    mine.quarry.minimum = target.offset(-3, 0, -3);
    mine.quarry.maximum = target.offset(3, 0, 3);
    mine.quarry.topY = target.getY() + 3;
    mine.quarry.bottomY = level.getMinBuildHeight();
    return new Pit(level, mine, target);
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void one_and_two_block_pockets_do_not_pause_but_three_blocks_do(GameTestHelper h) {
    Pit p = pit(h);
    p.air(p.target.below());
    h.assertTrue(p.warning().isEmpty(), "One missing block caused a void warning");
    p.air(p.target.below(2));
    h.assertTrue(
        p.warning().isEmpty() && p.plan().discoveries.isEmpty(),
        "Two missing blocks caused a void warning");
    p.air(p.target.below(3));
    String warning = p.warning();
    h.assertTrue(
        warning.equals(
            "Void detected at " + p.target.below().toShortString() + " — inspect and resume"),
        "Three-block void did not report its position: " + warning);
    h.assertTrue(
        p.plan().discoveries.size() == 3 && p.plan().done.isEmpty(),
        "Inspection changed mining progress");
    QuarryPlan restored = QuarryPlan.load(p.plan().save());
    h.assertTrue(
        restored.discoveries.equals(p.plan().discoveries), "Reload lost the void positions");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void vertical_column_is_detected_from_foot_middle_or_ceiling(GameTestHelper h) {
    Pit p = pit(h);
    BlockPos beside = p.target.east();
    for (int first = -2; first <= 0; first++) {
      for (int y = -3; y <= 3; y++) p.stone(beside.above(y));
      p.plan().discoveries.clear();
      for (int y = first; y < first + 3; y++) p.air(beside.above(y));
      h.assertTrue(
          p.warning().startsWith("Void detected"), "Missed column with seed offset " + first);
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void horizontal_gaps_and_separated_air_are_not_vertical_voids(GameTestHelper h) {
    Pit p = pit(h);
    for (int x = 1; x <= 3; x++) p.air(p.target.east(x));
    h.assertTrue(p.warning().isEmpty(), "Horizontal gap counted as a vertical void");
    p.air(p.target.east().above(2));
    p.air(p.target.east().below(2));
    h.assertTrue(p.warning().isEmpty(), "Solid separators were skipped when counting air");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void sky_and_recorded_excavation_do_not_enlarge_small_pockets(GameTestHelper h) {
    Pit p = pit(h);
    p.plan().topY = p.target.getY();
    BlockPos beside = p.target.north();
    for (int y = 0; y <= 3; y++) p.air(beside.above(y));
    p.air(beside.below());
    h.assertTrue(p.warning().isEmpty(), "Surface sky enlarged a two-block pocket");
    p.plan().topY += 3;
    for (int y = 0; y <= 3; y++) p.mine.passage.add(beside.above(y).asLong());
    h.assertTrue(p.warning().isEmpty(), "Already excavated blocks enlarged a one-block pocket");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void unknown_chunks_wait_without_loading_or_recording_a_void(GameTestHelper h) {
    Pit p = pit(h);
    BlockPos unknown = new BlockPos(2_000_000, p.target.getY(), 2_000_000);
    h.assertTrue(
        p.plan().cave(p.level, p.mine, unknown).equals("Area unloaded")
            && p.level.getChunkSource().getChunkNow(unknown.getX() >> 4, unknown.getZ() >> 4)
                == null
            && p.plan().discoveries.isEmpty(),
        "Void check loaded or interpreted an unknown chunk");
    h.succeed();
  }

  private static void pauseForVoid(Pit p) {
    for (int depth = 1; depth <= 3; depth++) p.air(p.target.below(depth));
    p.mine.reason = p.warning();
    p.mine.paused = true;
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void repaired_saved_void_clears_without_resetting_progress_or_acknowledging_air(
      GameTestHelper h) {
    Pit p = pit(h);
    pauseForVoid(p);
    p.plan().layer = 6;
    p.plan().done.set(12);
    p.plan().plugs.add(p.target.east().asLong());
    p.mine.passage.add(p.target.above().asLong());
    MinePlan restored = MinePlan.load(p.mine.save());
    for (int depth = 1; depth <= 3; depth++) p.stone(p.target.below(depth));
    h.assertTrue(
        restored.quarry.refreshVoidPause(p.level, restored) && !restored.paused,
        "Repaired saved void kept its inherited pause");
    h.assertTrue(
        restored.reason.equals("Quarry ready") && restored.quarry.discoveries.isEmpty(),
        "Stale warning coordinates remained after repair");
    h.assertTrue(
        restored.quarry.layer == 6
            && restored.quarry.done.cardinality() == 1
            && restored.quarry.done.get(12)
            && restored.quarry.plugs.equals(p.plan().plugs)
            && restored.passage.equals(p.mine.passage)
            && restored.quarry.acknowledged.isEmpty(),
        "Rechecking changed excavation, filler or acknowledgement records");
    h.assertTrue(!MinePlan.load(restored.save()).paused, "Cleared pause returned after reload");
    // A different genuine void still requires inspection.
    for (int depth = 0; depth < 3; depth++) p.air(p.target.east().below(depth));
    h.assertTrue(
        restored.quarry.cave(p.level, restored, p.target).startsWith("Void detected"),
        "Repair silently approved a different void");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void shared_pause_rechecks_once_per_second_and_accepts_a_two_block_remainder(
      GameTestHelper h) {
    Pit p = pit(h);
    pauseForVoid(p);
    p.plan().refreshVoidPause(p.level, p.mine);
    h.assertTrue(p.mine.paused, "Existing three-block void was ignored");
    p.stone(p.target.below(3));
    h.assertTrue(
        !p.plan().refreshVoidPause(p.level, p.mine) && p.mine.paused,
        "Second worker performed another check in the same tick");
    h.runAfterDelay(
        QuarryPlan.VOID_RECHECK_TICKS + 1,
        () -> {
          h.assertTrue(
              p.plan().refreshVoidPause(p.level, p.mine) && !p.mine.paused,
              "Two-block remainder kept the stale three-block warning");
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void repaired_reported_column_updates_to_another_remaining_void(GameTestHelper h) {
    Pit p = pit(h);
    for (int depth = 0; depth < 3; depth++) {
      p.air(p.target.east().below(depth));
      p.air(p.target.west().below(depth));
    }
    p.mine.reason = p.warning();
    p.mine.paused = true;
    for (int depth = 0; depth < 3; depth++) p.stone(p.target.west().below(depth));
    p.plan().refreshVoidPause(p.level, p.mine);
    h.assertTrue(
        p.mine.paused && p.mine.reason.startsWith("Void detected"),
        "Repairing one column approved another remaining void");
    h.assertTrue(
        p.plan().discoveries.size() == 3
            && p.plan().discoveries.stream()
                .map(BlockPos::of)
                .allMatch(at -> at.getX() == p.target.getX() + 1),
        "Warning retained filled column coordinates");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 160)
  public static void repeated_checks_keep_a_small_stable_witness_for_a_deep_void(GameTestHelper h) {
    Pit p = pit(h);
    for (int depth = 1; depth <= 12; depth++) p.air(p.target.below(depth));
    p.mine.reason = p.warning();
    p.mine.paused = true;
    String reason = p.mine.reason;
    h.onEachTick(
        () -> {
          p.plan().refreshVoidPause(p.level, p.mine);
          h.assertTrue(
              p.mine.paused && p.mine.reason.equals(reason) && p.plan().discoveries.size() == 3,
              "Repeated checks expanded into the void or moved the warning away from the work"
                  + " face");
          if (h.getTick() >= 120) h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void unloaded_recorded_void_preserves_pause_and_discoveries(GameTestHelper h) {
    Pit p = pit(h);
    pauseForVoid(p);
    BlockPos unknown = new BlockPos(2_000_000, p.target.getY(), 2_000_000);
    p.plan().discoveries.add(unknown.asLong());
    var previous = java.util.Set.copyOf(p.plan().discoveries);
    String reason = p.mine.reason;
    for (int depth = 1; depth <= 3; depth++) p.stone(p.target.below(depth));
    h.assertTrue(
        !p.plan().refreshVoidPause(p.level, p.mine)
            && p.mine.paused
            && p.mine.reason.equals(reason)
            && p.plan().discoveries.equals(previous)
            && p.level.getChunkSource().getChunkNow(unknown.getX() >> 4, unknown.getZ() >> 4)
                == null,
        "Unloaded information cleared or changed a saved void pause");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void player_pause_overrides_void_recheck_and_resume_still_acknowledges(
      GameTestHelper h) {
    Pit p = pit(h);
    pauseForVoid(p);
    BlockPos at = p.target.offset(0, 4, 0);
    p.level.setBlock(at, Automatons.TOTEM.get().defaultBlockState(), 18);
    Station site = (Station) p.level.getBlockEntity(at);
    site.owner = java.util.UUID.randomUUID();
    site.purpose = WorksitePurpose.QUARRY;
    site.mine = p.mine;
    var player =
        net.minecraftforge.common.util.FakePlayerFactory.get(
            p.level, new com.mojang.authlib.GameProfile(site.owner, "VoidPauseTest"));
    player.setPos(net.minecraft.world.phys.Vec3.atCenterOf(at));
    WorkMenu menu = new WorkMenu(1, player.getInventory(), site, null);
    h.assertTrue(menu.clickMenuButton(player, 33), "Pause control rejected owner");
    h.assertTrue(
        p.mine.paused && p.mine.reason.equals("Quarry paused"),
        "Manual pause kept auto-resume reason");
    for (int depth = 1; depth <= 3; depth++) p.stone(p.target.below(depth));
    MinePlan loaded = MinePlan.load(p.mine.save());
    h.assertTrue(
        !loaded.quarry.refreshVoidPause(p.level, loaded) && loaded.paused,
        "Repair or reload overrode a deliberate player pause");
    for (int depth = 1; depth <= 3; depth++) p.air(p.target.below(depth));
    h.assertTrue(
        menu.clickMenuButton(player, 32) && !p.mine.paused && p.warning().isEmpty(),
        "Explicit resume stopped acknowledging an inspected void");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void newly_assigned_worker_revalidates_shared_void_through_normal_mining_tick(
      GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 0);
    var site = r.site();
    BlockPos cell = site.mine.quarry.cell(site.mine, 0);
    for (int depth = 1; depth <= 3; depth++)
      h.getLevel().setBlock(cell.below(depth), Blocks.AIR.defaultBlockState(), 18);
    site.mine.reason = site.mine.quarry.cave(h.getLevel(), site.mine, cell);
    site.mine.paused = true;
    h.assertTrue(
        site.mine.reason.startsWith("Void detected"), "Fixture did not detect initial void");
    site.mine = MinePlan.load(site.mine.save());
    for (int depth = 1; depth <= 3; depth++)
      h.getLevel().setBlock(cell.below(depth), Blocks.COBBLESTONE.defaultBlockState(), 18);
    var worker = QuarryElevatorGameTests.worker(h, r, 0);
    var cargo = worker.cargo.serializeNBT();
    var tools = worker.tools.serializeNBT();
    worker.mining.tick(site);
    h.assertTrue(
        !site.mine.paused
            && !site.mine.reason.startsWith("Void detected")
            && site.mine.quarry.discoveries.isEmpty(),
        "New worker inherited the repaired void warning");
    h.assertTrue(
        worker.cargo.serializeNBT().equals(cargo)
            && worker.tools.serializeNBT().equals(tools)
            && site.mine.quarry.layer == 0
            && site.mine.quarry.done.isEmpty(),
        "Clearing the warning consumed supplies or skipped quarry work");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void claims_and_new_void_acknowledgements_remain_independent(GameTestHelper h) {
    ExpansionGameTests.quarry_claims_recover_and_new_caves_require_a_fresh_acknowledgement(h);
  }
}
