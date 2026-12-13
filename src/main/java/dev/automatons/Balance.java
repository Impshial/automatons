package dev.automatons;

import dev.luminancy.LuminaConfig;
import net.minecraftforge.common.ForgeConfigSpec;

public final class Balance {
  public static final int LUMBER_SCAN_HEIGHT = LuminaConfig.SCAN_HEIGHT;
  public static final ForgeConfigSpec SPEC;
  public static final ForgeConfigSpec.IntValue LUMBER,
      HEIGHT,
      CARGO,
      PREP,
      PROCESS,
      FALL,
      SCAN_BUDGET,
      TOTEM_BUDGET,
      ROOT_HEIGHT,
      MINING_RANGE,
      FARM_RANGE,
      MINE_SITE_RANGE,
      BUILDER_RANGE,
      WAREHOUSE_RANGE,
      MINING_HEIGHT,
      TORCH_STOCK,
      MINE_LIGHT,
      LOGISTICS_INTERVAL,
      LOGISTICS_SLOTS,
      RUNNER_BATCH;
  public static final ForgeConfigSpec.DoubleValue WALK,
      RUNNER_WALK,
      MINING_REACH,
      DISPLAY_TILT,
      DISPLAY_PERIOD,
      DISPLAY_SCALE,
      DISPLAY_BOB,
      DISPLAY_HEIGHT;
  public static final ForgeConfigSpec.BooleanValue DEBUG_WORK;
  static {
    var b = new ForgeConfigSpec.Builder();
    b.comment("Provisional first-playable defaults. Speed is subject to in-game calibration.")
        .push("provisional");
    LUMBER = b.defineInRange("lumberRadius", 32, 4, 64);
    FARM_RANGE = b.defineInRange("farmRadius", 32, 9, 64);
    MINE_SITE_RANGE = b.defineInRange("mineSurfaceRadius", 6, 4, 16);
    BUILDER_RANGE = b.defineInRange("builderRadius", 8, 4, 32);
    WAREHOUSE_RANGE = b.defineInRange("warehouseRadius", 8, 8, 32);
    HEIGHT = b.defineInRange("storageHeight", 4, 1, 16);
    CARGO = b.defineInRange("cargoSlots", 9, 1, 9);
    WALK =
        b.comment(
                "Navigation attribute; provisional target is about 2 blocks/second, not a measured"
                    + " conversion.")
            .defineInRange("walkingAttribute", .215, .05, .5);
    PREP = b.defineInRange("ironAxePreparationTicksPerBaseLog", 80, 20, 1200);
    PROCESS = b.defineInRange("ironAxeProcessingTicks", 40, 10, 600);
    FALL = b.defineInRange("fallAnimationTicks", 30, 20, 100);
    SCAN_BUDGET = b.defineInRange("serverScanBudgetPerTick", 4096, 256, 16384);
    TOTEM_BUDGET = b.defineInRange("totemScanBudgetPerTick", 256, 4, 2048);
    ROOT_HEIGHT = b.defineInRange("rootHeight", 32, 1, 64);
    MINING_RANGE = b.defineInRange("miningRadius", 32, 32, 64);
    MINING_HEIGHT = b.defineInRange("mineEntranceHeight", 16, 1, 64);
    MINING_REACH = b.defineInRange("miningInteractionReach", 4.5, 2, 4.5);
    TORCH_STOCK = b.defineInRange("miningTorchStock", 16, 1, 64);
    MINE_LIGHT = b.defineInRange("miningBlockLightTarget", 8, 1, 14);
    LOGISTICS_INTERVAL = b.defineInRange("logisticsReconcileTicks", 40, 20, 200);
    LOGISTICS_SLOTS =
        b.comment(
                "Maximum inventory slots sampled per home network per reconciliation; independent"
                    + " of terrain scans.")
            .defineInRange("logisticsSlotsPerReconcile", 512, 54, 4096);
    RUNNER_BATCH = b.defineInRange("runnerCollectionBatch", 256, 1, 1152);
    RUNNER_WALK = b.defineInRange("runnerWalkingAttribute", .215, .05, .5);
    DEBUG_WORK = b.define("logWorkTransitions", false);
    DISPLAY_TILT = b.defineInRange("displayTiltDegrees", 30.0, 0, 60);
    DISPLAY_PERIOD = b.defineInRange("displayRotationSeconds", 8.0, 1, 60);
    DISPLAY_SCALE = b.defineInRange("displayScale", .7, .1, 1.5);
    DISPLAY_BOB = b.defineInRange("displayBobAmplitude", .04, 0, .2);
    DISPLAY_HEIGHT = b.defineInRange("displayHeight", 1.4, 1.0, 3);
    b.pop();
    SPEC = b.build();
  }
}
