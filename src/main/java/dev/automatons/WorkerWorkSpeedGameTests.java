package dev.automatons;

import dev.luminancy.Infuser;
import dev.luminancy.LuminaConfig;
import dev.luminancy.Luminancy;
import dev.luminancy.LumiteShardItem;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_quarry_revision")
@PrefixGameTestTemplate(false)
public final class WorkerWorkSpeedGameTests {
  @GameTest(template = "empty", timeoutTicks = 150)
  public static void fastest_fisher_gets_real_vanilla_bite_and_loot(GameTestHelper h) {
    for (int x = 3; x <= 13; x++)
      for (int z = 3; z <= 13; z++) {
        h.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
        for (int y = 1; y <= 3; y++) h.setBlock(new BlockPos(x, y, z), Blocks.WATER);
        for (int y = 4; y <= 6; y++) h.setBlock(new BlockPos(x, y, z), Blocks.AIR);
      }
    var worker = QuarrySpeedGameTests.worker(h, WorkerJob.FISHERTON, "FastFisher");
    var perch = h.absolutePos(new BlockPos(4, 4, 8));
    h.getLevel().setBlock(perch.below(), Blocks.STONE.defaultBlockState(), 3);
    worker.setPos(Vec3.atBottomCenterOf(perch));
    worker.tools.setStackInSlot(0, new ItemStack(Items.FISHING_ROD));
    worker.fishingPose(1);
    worker.speed.set(5);
    var water = Vec3.atCenterOf(h.absolutePos(new BlockPos(8, 3, 8))).add(0, .2, 0);
    var hook = WorkerFishingHook.cast(worker, water);
    hook.setPos(water);
    hook.setDeltaMovement(Vec3.ZERO);
    h.getLevel().addFreshEntity(hook);
    h.onEachTick(
        () -> {
          h.assertTrue(hook.isAlive(), "Fishing stopped before bite");
          if (!hook.bitingNow()) return;
          h.assertTrue(
              hook.reel() && worker.activeTool().getDamageValue() == 1,
              "Catch or real rod wear missing");
          h.assertTrue(
              !h.getLevel()
                  .getEntitiesOfClass(
                      net.minecraft.world.entity.item.ItemEntity.class,
                      new net.minecraft.world.phys.AABB(water, water).inflate(1))
                  .isEmpty(),
              "No fishing loot");
          worker.discard();
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void operator_speed_accelerates_cut_without_skipping_settle(GameTestHelper h) {
    var machine = MachineGameTests.machine(h, 2);
    var operator = QuarrySpeedGameTests.worker(h, WorkerJob.OPERATORTON, "FastOperator");
    operator.speed.set(5);
    machine.operator = operator.getUUID();
    h.assertTrue(operator.startRiding(machine, true) && machine.hasPilot(), "Pilot missing");
    machine.engine = Machine.Engine.RUNNING;
    var block = machine.grid.south(3);
    h.getLevel().setBlock(block, Blocks.STONE.defaultBlockState(), 3);
    int ticks = operator.speed.duration(MachineRules.BREAK_TICKS);
    for (int i = 0; i < ticks - 1; i++) machine.advance(Direction.SOUTH);
    h.assertTrue(h.getLevel().getBlockState(block).is(Blocks.STONE), "Cut delay skipped");
    machine.advance(Direction.SOUTH);
    h.assertTrue(h.getLevel().isEmptyBlock(block), "Operator cut not accelerated");
    var start = machine.grid;
    machine.advance(Direction.SOUTH);
    h.assertTrue(
        machine.grid.equals(start) && machine.status.equals("Waiting for falling blocks"),
        "Settle wait bypassed");
    h.assertTrue(
        machine.cargo.getStackInSlot(0).is(Items.COBBLESTONE)
            && machine.cargo.getStackInSlot(0).getCount() == 1,
        "Cut drops wrong");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void wizard_speed_pays_full_infusion_cost_and_resets_to_normal(GameTestHelper h) {
    h.setBlock(new BlockPos(1, 1, 1), Automatons.PEDESTAL.get());
    h.setBlock(new BlockPos(6, 1, 6), Automatons.TOTEM.get());
    var home = (Station) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(1, 1, 1)));
    var site = (Station) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(6, 1, 6)));
    home.owner = UUID.randomUUID();
    home.registerHome();
    site.owner = home.owner;
    site.logisticsHome = home.identity;
    WorksiteGameTests.readyFixture(site, WorksitePurpose.LUMINA);
    var wizard = QuarrySpeedGameTests.worker(h, WorkerJob.LUMINARITON, "FastWizard");
    wizard.owner = home.owner;
    wizard.homeId = home.identity;
    wizard.home = home.getBlockPos();
    wizard.homeDimension = h.getLevel().dimension().location().toString();
    wizard.assign(site);
    wizard.authorized = true;
    wizard.operating(150000);
    wizard.serviceReserve(200000);
    BlockPos p = h.absolutePos(new BlockPos(10, 1, 10));
    h.getLevel().setBlock(p, Luminancy.INFUSER.get().defaultBlockState(), 3);
    var infuser = (Infuser) h.getLevel().getBlockEntity(p);
    wizard.setPos(Vec3.atCenterOf(p).add(1, 0, 0));
    h.assertTrue(
        infuser.place(0, new ItemStack(Luminancy.LUMITE_SHARD.get()), wizard.getUUID())
            && infuser.infuseFrom(wizard, 0),
        "Wizard infusion fixture unavailable");
    wizard.speed.set(5);
    for (int i = 0; i < LuminaConfig.INFUSE_INTERVAL.get(); i++) infuser.advance(id -> null);
    h.assertTrue(
        LumiteShardItem.paid(infuser.shards[0]) == 96
            && wizard.serviceReserve() == 168000
            && wizard.operating() == 150000,
        "Fast infusion lost rate or charge accounting");
    wizard.speed.set(1);
    for (int i = 0; i < LuminaConfig.INFUSE_INTERVAL.get(); i++) infuser.advance(id -> null);
    h.assertTrue(
        LumiteShardItem.paid(infuser.shards[0]) == 102 && wizard.serviceReserve() == 166000,
        "Normal infusion rate not restored");
    h.succeed();
  }
}
