package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_infusion")
@PrefixGameTestTemplate(false)
public final class FarmPlantingGameTests {
  private record Field(ServerLevel level, Station site, Lumberton worker, BlockPos soil) {
    void close() {
      worker.farming.release();
      WorldData.get(level).farms.remove(site.identity);
      level.removeBlock(site.getBlockPos(), false);
      level.setChunkForced(soil.getX() >> 4, soil.getZ() >> 4, false);
    }
  }

  private static Field field(GameTestHelper h, int index, int selection) {
    var level = h.getLevel();
    BlockPos anchor = new BlockPos(23000 + index * 32, 120, 23000);
    level.setChunkForced(anchor.getX() >> 4, anchor.getZ() >> 4, true);
    for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) {
      level.setBlock(anchor.offset(x, -1, z), Blocks.STONE.defaultBlockState(), 3);
      for (int y = 0; y < 4; y++) level.setBlock(anchor.offset(x, y, z), Blocks.AIR.defaultBlockState(), 3);
    }
    level.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    var site = (Station)level.getBlockEntity(anchor);
    site.owner = UUID.randomUUID(); site.purpose = WorksitePurpose.FARM;
    var farm = new FarmPlan(); farm.discovered = true; farm.boneMeal = false;
    Arrays.fill(farm.crops, selection);
    BlockPos soil = anchor.east(2).below();
    farm.cells.add(soil.asLong()); farm.strips.put(soil.asLong(), 1);
    site.farm = FarmPlan.load(farm.save());
    WorldData.get(level).farms.put(site.identity, site.farm);
    level.setBlock(soil, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7), 3);
    level.setBlock(soil.above(3), Blocks.GLOWSTONE.defaultBlockState(), 3);
    var worker = Automatons.LUMBERTON.get().create(level);
    worker.owner = site.owner; worker.setJob(WorkerJob.FARMINGTON); worker.setNoAi(true);
    worker.assign(site); worker.tools.setStackInSlot(0, new ItemStack(Items.IRON_HOE)); worker.activateTool(0);
    worker.moveTo(Vec3.atBottomCenterOf(soil.above().south())); worker.setOnGround(true);
    return new Field(level, site, worker, soil);
  }

  @GameTest(template = "empty", timeoutTicks = 180)
  public static void plants_all_four_selected_crops_in_empty_farmland(GameTestHelper h) {
    List<Field> fields = new ArrayList<>();
    for (int i = 0; i < 4; i++) {
      Field f = field(h, i, i + 1); fields.add(f);
      f.worker.cargo.setStackInSlot(0, new ItemStack(FarmPlan.PLANTS.get(i), 1));
    }
    h.onEachTick(() -> {
      boolean done = true;
      for (int i = 0; i < fields.size(); i++) {
        Field f = fields.get(i); Item seed = FarmPlan.PLANTS.get(i);
        f.worker.farming.tick(f.site);
        if (FarmPlan.planting(f.level.getBlockState(f.soil.above())) != seed) { done = false; continue; }
        h.assertTrue(f.worker.mining.carried(seed) == 0, "Planting must consume exactly one " + seed);
      }
      if (done) { fields.forEach(Field::close); h.succeed(); }
    });
  }

  @GameTest(template = "empty", timeoutTicks = 200)
  public static void harvests_and_replants_all_four_crops_after_reload(GameTestHelper h) {
    List<Field> fields = new ArrayList<>();
    int[] seedsAfterHarvest = new int[4]; Arrays.fill(seedsAfterHarvest, -1);
    for (int i = 0; i < 4; i++) {
      Field f = field(h, 4 + i, i + 1); fields.add(f);
      Item seed = FarmPlan.PLANTS.get(i);
      CropBlock crop = (CropBlock)FarmPlan.crop(seed).getBlock();
      f.level.setBlock(f.soil.above(), crop.getStateForAge(crop.getMaxAge()), 3);
      f.worker.cargo.setStackInSlot(0, new ItemStack(seed, 1));
    }
    h.onEachTick(() -> {
      boolean done = true;
      for (int i = 0; i < fields.size(); i++) {
        Field f = fields.get(i); Item seed = FarmPlan.PLANTS.get(i);
        f.worker.farming.tick(f.site);
        if (seedsAfterHarvest[i] < 0 && f.site.farm.replant.containsKey(f.soil.asLong())) {
          seedsAfterHarvest[i] = f.worker.mining.carried(seed);
          f.worker.farming.release();
          f.site.farm = FarmPlan.load(f.site.farm.save());
          WorldData.get(f.level).farms.put(f.site.identity, f.site.farm);
        }
        var state = f.level.getBlockState(f.soil.above());
        if (seedsAfterHarvest[i] < 0 || FarmPlan.planting(state) != seed
            || ((CropBlock)state.getBlock()).isMaxAge(state)) { done = false; continue; }
        h.assertTrue(f.site.farm.replant.isEmpty(), "Pending replant not cleared for " + seed);
        h.assertTrue(f.worker.mining.carried(seed) == seedsAfterHarvest[i] - 1, "Replant lost/duplicated seeds");
      }
      if (done) { fields.forEach(Field::close); h.succeed(); }
    });
  }

  @GameTest(template = "empty", timeoutTicks = 250)
  public static void plants_partial_chest_stock_and_resumes_when_more_arrives(GameTestHelper h) {
    Field f = field(h, 8, 1);
    BlockPos second = f.soil.north(), chest = f.soil.above().south(2);
    f.level.setBlock(second, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7), 3);
    f.site.farm.cells.add(second.asLong()); f.site.farm.strips.put(second.asLong(), 1);
    f.level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3); f.site.chests.add(chest);
    var stock = Storage.handler(f.level, chest, f.site);
    stock.insertItem(0, new ItemStack(Items.WHEAT_SEEDS), false);
    boolean[] supplied = {false};
    h.onEachTick(() -> {
      f.worker.farming.tick(f.site);
      long planted = List.of(f.soil, second).stream().filter(p -> f.level.getBlockState(p.above()).is(Blocks.WHEAT)).count();
      if (!supplied[0] && planted == 1 && h.getTick() >= 50) {
        h.assertTrue(f.worker.mining.carried(Items.WHEAT_SEEDS) == 0, "First seed was not consumed");
        stock.insertItem(0, new ItemStack(Items.WHEAT_SEEDS), false); supplied[0] = true;
      }
      if (planted == 2) {
        h.assertTrue(supplied[0] && stock.getStackInSlot(0).isEmpty()
            && f.worker.mining.carried(Items.WHEAT_SEEDS) == 0, "Seed accounting failed");
        f.close(); h.succeed();
      }
    });
  }
}
