package dev.automatons;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.navigation.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_movement")
@PrefixGameTestTemplate(false)
public final class MovementRetryGameTests {
  private static final class Walker extends Lumberton {
    int searches;
    boolean unreachable;
    Walker(ServerLevel level) { super(Automatons.LUMBERTON.get(), level); }
    @Override protected PathNavigation createNavigation(Level level) {
      return new GroundPathNavigation(this, level) {
        @Override public Path createPath(BlockPos target, int accuracy) {
          searches++;
          return unreachable ? null : super.createPath(target, accuracy);
        }
      };
    }
  }

  private static Walker worker(GameTestHelper h, int x) {
    var level = h.getLevel(); var w = new Walker(level);
    w.owner = UUID.randomUUID(); w.home = new BlockPos(x, 120, 8000);
    w.setJob(WorkerJob.RUNNERTON); w.operating(WorkerEnergy.CAPACITY); w.setNoAi(false);
    for (int cx = (x - 8) >> 4; cx <= (x + 30) >> 4; cx++)
      for (int cz = (8000 - 8) >> 4; cz <= (8000 + 8) >> 4; cz++) level.setChunkForced(cx, cz, true);
    for (BlockPos pos : BlockPos.betweenClosed(w.home.offset(-8, -1, -8), w.home.offset(30, -1, 8)))
      level.setBlock(pos, Blocks.STONE.defaultBlockState(), 18);
    w.setPos(x + 20.5, 120, 8000.5); w.setOnGround(true);
    return w;
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void unreachable_idle_destination_does_not_flood_pathfinder(GameTestHelper h) {
    var w = worker(h, 8000); w.unreachable = true;
    for (int i = 0; i < 100; i++) w.running.idle("Waiting for deliveries");
    h.assertTrue(w.searches == 1, "Idle worker repeated expensive search: " + w.searches);
    h.runAfterDelay(25, () -> {
      w.running.idle("Waiting for deliveries");
      h.assertTrue(w.searches == 2, "Unreachable destination never retried: " + w.searches + " " + w.status());
      h.succeed();
    });
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void progressing_home_route_keeps_moving_without_path_restarts(GameTestHelper h) {
    var w = worker(h, 8200); Vec3 start = w.position(); int[] ticks = {0}, movingTicks = {0};
    h.onEachTick(() -> {
      w.tickCount++;
      w.running.idle("Waiting for deliveries");
      w.getNavigation().tick(); w.getMoveControl().tick();
      Vec3 before = w.position();
      w.travel(new Vec3(w.xxa, w.yya, w.zza));
      if (w.position().distanceToSqr(before) > .0001) movingTicks[0]++;
      if (++ticks[0] == 45) {
        h.assertTrue(w.position().distanceTo(start) > 2 && movingTicks[0] >= 40,
            "Worker has gaps in movement: " + movingTicks[0] + "/45 ticks, distance=" + w.position().distanceTo(start));
        h.assertTrue(w.searches == 1, "Progressing route repeatedly recalculated: " + w.searches);
        h.succeed();
      }
    });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void runners_sprint_without_stacking_or_leaking_speed_to_other_jobs(GameTestHelper h) {
    var w = new Walker(h.getLevel()); w.owner = UUID.randomUUID(); w.authorized = true;
    w.setJob(WorkerJob.RUNNERTON); w.operating(WorkerEnergy.CAPACITY);
    var speed = w.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
    speed.setBaseValue(Balance.RUNNER_WALK.get()); double normal = speed.getValue();
    for (int i = 0; i < 100; i++) w.running.updatePace();
    h.assertTrue(w.isSprinting() && Math.abs(speed.getValue() - normal * 1.3) < .00001, "Runner sprint missing or stacked");
    w.operating(0); w.running.updatePace();
    h.assertTrue(!w.isSprinting() && Math.abs(speed.getValue() - normal) < .00001, "Unpowered sprint retained");
    w.operating(WorkerEnergy.CAPACITY); w.running.updatePace();
    w.setJob(WorkerJob.LUMBERTON); w.running.updatePace();
    h.assertTrue(!w.isSprinting(), "Runner sprint leaked into another profession");
    h.succeed();
  }
}
