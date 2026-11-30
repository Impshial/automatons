package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_infusion")
@PrefixGameTestTemplate(false)
public final class FarmDiscoveryGameTests {
  @GameTest(template = "empty", timeoutTicks = 600)
  public static void established_farm_discovers_and_harvests_new_mature_crops(GameTestHelper h) {
    var level = h.getLevel();
    BlockPos anchor = new BlockPos(20008, 120, 20008);
    for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
      level.setChunkForced((anchor.getX() >> 4) + x, (anchor.getZ() >> 4) + z, true);
    level.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    var site = (Station)level.getBlockEntity(anchor);
    site.owner = UUID.randomUUID(); site.purpose = WorksitePurpose.FARM;
    var original = new FarmPlan(); original.discovered = true; original.boneMeal = false;
    original.crops[0] = 1; original.crops[1] = 2; original.crops[2] = 3;
    BlockPos oldSoil = anchor.west(2).below(), addedSoil = anchor.east(2).below();
    original.cells.add(oldSoil.asLong()); original.strips.put(oldSoil.asLong(), 1);
    var farm = FarmPlan.load(original.save()); site.farm = farm;
    WorldData.get(level).farms.put(site.identity, farm);
    level.setBlock(oldSoil, Blocks.FARMLAND.defaultBlockState(), 3);
    level.setBlock(oldSoil.above(), Blocks.AIR.defaultBlockState(), 3);
    level.setBlock(addedSoil, Blocks.FARMLAND.defaultBlockState(), 3);
    level.setBlock(addedSoil.above(), Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE, 7), 3);
    var worker = Automatons.LUMBERTON.get().create(level);
    worker.owner = site.owner; worker.setJob(WorkerJob.FARMINGTON); worker.setNoAi(true);
    worker.assign(site); worker.tools.setStackInSlot(0, new ItemStack(Items.IRON_HOE)); worker.activateTool(0);
    worker.moveTo(Vec3.atBottomCenterOf(addedSoil.above().south())); worker.setOnGround(true);
    level.setBlock(addedSoil.south(), Blocks.STONE.defaultBlockState(), 3);
    h.onEachTick(() -> {
      worker.farming.tick(site);
      if (worker.mining.carried(Items.WHEAT) == 0) return;
      h.assertTrue(farm.cells.contains(addedSoil.asLong()), "New farmland not adopted");
      h.assertTrue(farm.strips.get(oldSoil.asLong()) == 1 && Arrays.equals(farm.crops, new int[]{1, 2, 3}), "Existing selectors changed");
      h.assertTrue(!level.getBlockState(addedSoil.above()).is(Blocks.WHEAT), "Mature crop ignored");
      WorldData.get(level).farms.remove(site.identity);
      for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
        level.setChunkForced((anchor.getX() >> 4) + x, (anchor.getZ() >> 4) + z, false);
      h.succeed();
    });
  }

  @GameTest(template = "empty", timeoutTicks = 650)
  public static void later_surveys_keep_protection_and_other_farm_claims(GameTestHelper h) {
    var level = h.getLevel(); var data = WorldData.get(level);
    BlockPos anchor = new BlockPos(21000, 120, 21000);
    for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
      level.setChunkForced((anchor.getX() >> 4) + x, (anchor.getZ() >> 4) + z, true);
    level.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    var site = (Station)level.getBlockEntity(anchor); site.owner = UUID.randomUUID(); site.purpose = WorksitePurpose.FARM;
    var farm = new FarmPlan(); farm.discovered = true; site.farm = farm; data.farms.put(site.identity, farm);
    BlockPos claimed = anchor.east(3).below(), blocked = anchor.west(20).below(), later = anchor.south(3).below();
    UUID otherId = UUID.randomUUID(); var other = new FarmPlan(); other.cells.add(claimed.asLong()); data.farms.put(otherId, other);
    long protectedChunk = new ChunkPos(blocked).toLong(); data.protection.put(protectedChunk, site.owner);
    level.setBlock(claimed, Blocks.FARMLAND.defaultBlockState(), 3);
    level.setBlock(blocked, Blocks.FARMLAND.defaultBlockState(), 3);
    level.setBlock(later, Blocks.STONE.defaultBlockState(), 3);
    h.onEachTick(() -> {
      if (h.getTick() == 240) level.setBlock(later, Blocks.FARMLAND.defaultBlockState(), 3);
      farm.discover(level, site, null);
      int count = farm.cells.size(); farm.discover(level, site, null);
      h.assertTrue(farm.cells.size() == count, "Multiple workers advanced survey in the same tick");
      h.assertTrue(!farm.cells.contains(claimed.asLong()) && !farm.cells.contains(blocked.asLong()), "Reserved/protected farmland adopted");
      if (h.getTick() < 240 || !farm.cells.contains(later.asLong())) return;
      data.farms.remove(site.identity); data.farms.remove(otherId); data.protection.remove(protectedChunk);
      for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++)
        level.setChunkForced((anchor.getX() >> 4) + x, (anchor.getZ() >> 4) + z, false);
      h.succeed();
    });
  }
}
