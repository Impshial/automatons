package dev.automatons;

import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_quarry_revision")
@PrefixGameTestTemplate(false)
public final class WorkerCommandGameTests {
  @GameTest(template = "empty", timeoutTicks = 60)
  public static void teleport_all_professions_to_indoor_totem_and_reject_invalid_destinations(
      GameTestHelper h) throws Exception {
    var r = QuarryElevatorGameTests.rig(h, Direction.WEST, 3);
    var d = h.getLevel().getServer().getCommands().getDispatcher();
    var source = h.getLevel().getServer().createCommandSourceStack().withPermission(2);
    for (int job = 0; job <= 14; job++) {
      var w = QuarrySpeedGameTests.worker(h, job, "TeleportWorker" + job);
      w.owner = r.site().owner;
      w.totem = r.site().getBlockPos();
      w.totemId = r.site().identity;
      w.totemDimension = h.getLevel().dimension().location().toString();
      if (w.isGuard()) {
        w.guarding.site = r.site().identity;
        w.guarding.sitePos = r.site().getBlockPos();
      }
      r.site().workers.add(w.getUUID());
      w.cargo.setStackInSlot(0, new ItemStack(Items.DIAMOND, 7));
      w.speed.set(3);
      w.setHealth(10);
      var energy = w.operating();
      var id = w.getUUID();
      String command =
          "automatons tp " + StringArgumentType.escapeIfRequired(w.getName().getString());
      h.assertTrue(d.execute(command, source) == 1, "Teleport failed profession " + job);
      h.assertTrue(
          w.distanceToSqr(Vec3.atCenterOf(r.site().getBlockPos())) < 33
              && r.site().project().bounds(h.getLevel()).contains(w.position()),
          "Worker not inside assigned building");
      h.assertTrue(
          h.getLevel().noCollision(w) && MiningRules.supported(h.getLevel(), w.blockPosition()),
          "Unsafe landing");
      h.assertTrue(
          w.getUUID().equals(id)
              && w.job() == job
              && w.getHealth() == 10
              && w.operating() == energy
              && w.speed.setting() == 3
              && w.cargo.getStackInSlot(0).getCount() == 7
              && w.totemId.equals(r.site().identity),
          "Teleport altered worker data for profession " + job);
      w.discard();
    }
    var missing = QuarrySpeedGameTests.worker(h, WorkerJob.FARMINGTON, "NoTotem");
    QuarrySpeedGameTests.rejects(h, () -> d.execute("automatons tp NoTotem", source));
    QuarrySpeedGameTests.rejects(
        h, () -> d.execute("automatons tp NoTotem", source.withPermission(0)));
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    w.setCustomName(Component.literal("BlockedTotem"));
    Vec3 before = w.position();
    BlockPos center = r.site().getBlockPos();
    for (BlockPos p : BlockPos.betweenClosed(center.offset(-4, 0, -4), center.offset(4, 1, 4)))
      if (!p.equals(center)) h.getLevel().setBlock(p, Blocks.STONE.defaultBlockState(), 3);
    QuarrySpeedGameTests.rejects(h, () -> d.execute("automatons tp BlockedTotem", source));
    h.assertTrue(w.position().equals(before), "Blocked teleport moved worker");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void quarry_climbs_with_cobble_mines_high_refill_and_recovers_supports(
      GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 10);
    var q = r.site().mine.quarry;
    q.complete = true;
    for (int i = 0; i < 225; i++)
      for (int y = q.y() + 1; y <= q.topY; y++)
        r.site().mine.passage.add(q.cell(r.site().mine, i).atY(y).asLong());
    BlockPos base = q.cell(r.site().mine, 105), target = base.above(8);
    h.getLevel().setBlock(target, Blocks.DEEPSLATE.defaultBlockState(), 3);
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    w.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 32));
    w.setPos(Vec3.atBottomCenterOf(base.south().above()));
    w.speed.set(1);
    w.setNoAi(false);
    boolean[] climbed = {false}, saved = {false};
    h.onEachTick(
        () -> {
          climbed[0] |= w.getY() > base.getY() + 3;
          if (!saved[0] && w.forestryAccess.active()) {
            var n = w.forestryAccess.save();
            w.forestryAccess.load(n);
            saved[0] = true;
          }
          if (h.getLevel().isEmptyBlock(target) && !w.forestryAccess.active()) {
            h.assertTrue(climbed[0] && saved[0], "Worker did not use saved climbing supports");
            h.assertTrue(
                w.mining.carried(Items.COBBLESTONE) == 32
                    && w.mining.carried(Items.COBBLED_DEEPSLATE) == 1,
                "Support refund or mining drops wrong");
            h.assertTrue(
                r.site().mine.supports.isEmpty() && w.getHealth() == w.getMaxHealth(),
                "Supports leaked or worker fell");
            w.setNoAi(true);
            h.succeed();
          }
          if (h.getTick() % 100 == 0)
            System.out.println(
                "PILLAR " + w.getY() + " " + w.status() + " " + w.forestryAccess.save());
        });
  }

  @GameTest(template = "empty", timeoutTicks = 200)
  public static void quarry_ignores_torches_in_refills_and_current_layer(GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.EAST, 3);
    var q = r.site().mine.quarry;
    var normal = q.cell(r.site().mine, 105).above();
    var soul = q.cell(r.site().mine, 108).above();
    var redstone = q.cell(r.site().mine, 111).above();
    var current = q.cell(r.site().mine, 120);
    h.getLevel().setBlock(normal, Blocks.TORCH.defaultBlockState(), 3);
    h.getLevel().setBlock(soul, Blocks.SOUL_TORCH.defaultBlockState(), 3);
    h.getLevel().setBlock(redstone, Blocks.REDSTONE_TORCH.defaultBlockState(), 3);
    h.getLevel().setBlock(current, Blocks.TORCH.defaultBlockState(), 3);
    q.refreshRefills(h.getLevel(), r.site().mine, true);
    h.assertTrue(!q.hasRefills(), "Torches became refill jobs");
    q.done.set(0, 225);
    q.done.clear(120);
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    w.cargo.setStackInSlot(1, new ItemStack(Items.COBBLESTONE, 32));
    w.setPos(Vec3.atBottomCenterOf(q.cell(r.site().mine, 100).above()));
    w.setNoAi(false);
    h.succeedWhen(
        () -> {
          h.assertTrue(q.done.get(120), "Torch stopped layer completion");
          for (BlockPos p : List.of(normal, soul, redstone, current))
            h.assertTrue(QuarryPlan.ignored(h.getLevel().getBlockState(p)), "Torch was broken");
          w.setNoAi(true);
        });
  }
}
