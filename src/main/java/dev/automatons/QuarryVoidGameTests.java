package dev.automatons;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_recovery")
@PrefixGameTestTemplate(false)
public final class QuarryVoidGameTests {
  @GameTest(template = "empty", timeoutTicks = 60)
  public static void legacy_air_pause_resumes_open_cave_without_skipping_progress(
      GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 2);
    var m = r.site().mine;
    BlockPos p = m.quarry.cell(m, 100);
    for (int d = 1; d <= 3; d++)
      h.getLevel().setBlock(p.below(d), Blocks.AIR.defaultBlockState(), 18);
    m.quarry.finish(1, false);
    m.quarry.finish(2, true);
    m.paused = true;
    m.reason = "Void detected at " + p.toShortString() + " â€” inspect and resume";
    var saved = m.save();
    var loaded = MinePlan.load(saved);
    h.assertTrue(
        !loaded.paused && loaded.reason.equals("Quarry ready"), "Old warning survived reload");
    h.assertTrue(
        loaded.quarry.layer == 2
            && loaded.quarry.done.equals(m.quarry.done)
            && loaded.quarry.unbreakable.equals(m.quarry.unbreakable),
        "Migration altered excavation");
    for (String reason : List.of("Quarry paused", "Fluid outside the quarry boundary")) {
      saved.putString("Reason", reason);
      var paused = MinePlan.load(saved);
      h.assertTrue(paused.paused && paused.reason.equals(reason), "Unrelated pause was cleared");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void settings_action_and_overview_refresh_after_resume_and_reopen(
      GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 0);
    var s = r.site();
    var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(s.owner, "QuarryPauseTest"));
    player.setPos(Vec3.atCenterOf(s.getBlockPos()));
    var menu = new WorkMenu(1, player.getInventory(), s, null);
    h.assertTrue(
        menu.describe().getString("QuarryPauseAction").equals("Pause Excavation"), "Active label");
    h.assertTrue(menu.clickMenuButton(player, 33), "Owner pause rejected");
    h.assertTrue(
        menu.describe().getString("QuarryPauseAction").equals("Resume Excavation"),
        "Player pause label");
    s.mine.reason = "Fluid outside the quarry boundary";
    h.assertTrue(
        menu.describe().getString("QuarryPauseAction").equals("Clear Warning & Resume"),
        "Warning label");
    h.assertTrue(menu.clickMenuButton(player, 32), "Owner resume rejected");
    var reopened = new WorkMenu(2, player.getInventory(), s, null).describe();
    h.assertTrue(
        !reopened.getBoolean("MinePaused")
            && s.mine.reason.equals("Quarry ready")
            && !reopened.toString().contains("Fluid outside"),
        "Reopened Overview retained stale warning");
    h.assertTrue(!s.recalled, "Excavation control changed Overview work toggle");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void claims_remain_independent_of_legacy_pause_migration(GameTestHelper h) {
    ExpansionGameTests.quarry_claims_recover_and_legacy_void_pauses_resume(h);
  }
}
