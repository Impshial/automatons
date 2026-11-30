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
    QuarryPlan plan() { return mine.quarry; }
    void air(BlockPos pos) { level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18); }
    void stone(BlockPos pos) { level.setBlock(pos, Blocks.STONE.defaultBlockState(), 18); }
    String warning() { return plan().cave(level, mine, target); }
  }

  private static Pit pit(GameTestHelper h) {
    BlockPos target = h.absolutePos(new BlockPos(4, 6, 4));
    var level = h.getLevel();
    for (BlockPos pos : BlockPos.betweenClosed(target.offset(-3, -4, -3), target.offset(3, 4, 3)))
      level.setBlock(pos, Blocks.STONE.defaultBlockState(), 18);
    MinePlan mine = new MinePlan();
    mine.entrance = target.above(4); mine.forward = Direction.SOUTH;
    mine.quarry = new QuarryPlan();
    mine.quarry.minimum = target.offset(-3, 0, -3);
    mine.quarry.maximum = target.offset(3, 0, 3);
    mine.quarry.topY = target.getY() + 3;
    mine.quarry.bottomY = level.getMinBuildHeight();
    return new Pit(level, mine, target);
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void one_and_two_block_pockets_do_not_pause_but_three_blocks_do(GameTestHelper h) {
    Pit p = pit(h);
    p.air(p.target.below());
    h.assertTrue(p.warning().isEmpty(), "One missing block caused a void warning");
    p.air(p.target.below(2));
    h.assertTrue(p.warning().isEmpty() && p.plan().discoveries.isEmpty(), "Two missing blocks caused a void warning");
    p.air(p.target.below(3));
    String warning = p.warning();
    h.assertTrue(warning.equals("Void detected at " + p.target.below().toShortString() + " — inspect and resume"),
        "Three-block void did not report its position: " + warning);
    h.assertTrue(p.plan().discoveries.size() == 3 && p.plan().done.isEmpty(), "Inspection changed mining progress");
    QuarryPlan restored = QuarryPlan.load(p.plan().save());
    h.assertTrue(restored.discoveries.equals(p.plan().discoveries), "Reload lost the void positions");
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void vertical_column_is_detected_from_foot_middle_or_ceiling(GameTestHelper h) {
    Pit p = pit(h);
    BlockPos beside = p.target.east();
    for (int first = -2; first <= 0; first++) {
      for (int y = -3; y <= 3; y++) p.stone(beside.above(y));
      p.plan().discoveries.clear();
      for (int y = first; y < first + 3; y++) p.air(beside.above(y));
      h.assertTrue(p.warning().startsWith("Void detected"), "Missed column with seed offset " + first);
    }
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void horizontal_gaps_and_separated_air_are_not_vertical_voids(GameTestHelper h) {
    Pit p = pit(h);
    for (int x = 1; x <= 3; x++) p.air(p.target.east(x));
    h.assertTrue(p.warning().isEmpty(), "Horizontal gap counted as a vertical void");
    p.air(p.target.east().above(2)); p.air(p.target.east().below(2));
    h.assertTrue(p.warning().isEmpty(), "Solid separators were skipped when counting air");
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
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

  @GameTest(template="empty", timeoutTicks=40)
  public static void unknown_chunks_wait_without_loading_or_recording_a_void(GameTestHelper h) {
    Pit p = pit(h);
    BlockPos unknown = new BlockPos(2_000_000, p.target.getY(), 2_000_000);
    h.assertTrue(p.plan().cave(p.level, p.mine, unknown).equals("Area unloaded")
        && p.level.getChunkSource().getChunkNow(unknown.getX() >> 4, unknown.getZ() >> 4) == null
        && p.plan().discoveries.isEmpty(), "Void check loaded or interpreted an unknown chunk");
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void claims_and_new_void_acknowledgements_remain_independent(GameTestHelper h) {
    ExpansionGameTests.quarry_claims_recover_and_new_caves_require_a_fresh_acknowledgement(h);
  }
}
