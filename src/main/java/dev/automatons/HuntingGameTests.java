package dev.automatons;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_hunting")
@PrefixGameTestTemplate(false)
public final class HuntingGameTests {
  @GameTest(template = "empty")
  public static void bees_and_fish_use_the_pedestal_hunting_range(GameTestHelper h) {
    var center = h.absolutePos(new BlockPos(4, 3, 4));
    for (var type : List.of(EntityType.BEE, EntityType.COD, EntityType.SALMON,
        EntityType.TROPICAL_FISH, EntityType.PUFFERFISH)) {
      var prey = type.create(h.getLevel());
      prey.moveTo(Vec3.atCenterOf(center.east(96)));
      h.assertTrue(Hunting.eligible(prey, center), "Rejected " + type + " inside range");
      prey.moveTo(Vec3.atCenterOf(center.east(97)));
      h.assertTrue(!Hunting.eligible(prey, center), "Accepted " + type + " outside range");
    }
    h.succeed();
  }

  @GameTest(template = "empty", batch = "shore_hunt", timeoutTicks = 80)
  public static void hunter_claims_fish_and_aims_from_shore(GameTestHelper h) {
    var level = h.getLevel();
    var sitePos = h.absolutePos(new BlockPos(4, 3, 4));
    level.setBlock(sitePos, Automatons.TOTEM.get().defaultBlockState(), 3);
    var site = (Station) level.getBlockEntity(sitePos);
    var hunter = Automatons.LUMBERTON.get().create(level);
    hunter.home = sitePos;
    hunter.setJob(WorkerJob.HUNTERTON);
    hunter.tools.setStackInSlot(0, new ItemStack(Items.BOW));
    hunter.cargo.setStackInSlot(0, new ItemStack(Items.ARROW, 8));
    hunter.operating(200000);
    var shore = sitePos.east(3);
    level.setBlock(shore.below(), Blocks.STONE.defaultBlockState(), 3);
    hunter.moveTo(Vec3.atBottomCenterOf(shore));
    hunter.setNoAi(true);
    level.addFreshEntity(hunter);
    var pond = shore.east(7);
    level.setBlock(pond.below(), Blocks.STONE.defaultBlockState(), 3);
    level.setBlock(pond, Blocks.WATER.defaultBlockState(), 3);
    var fish = EntityType.COD.create(level);
    fish.moveTo(Vec3.atCenterOf(pond));
    fish.setNoAi(true);
    level.addFreshEntity(fish);
    hunter.hunting.tick(site);
    h.assertTrue(hunter.hunting.save().hasUUID("Target")
        && hunter.hunting.save().getUUID("Target").equals(fish.getUUID()), "Hunter did not claim visible cod");
    hunter.hunting.tick(site);
    h.assertTrue(hunter.isUsingItem() && hunter.status().contains("aiming bow")
        && hunter.blockPosition().equals(shore), "Hunter did not aim from the dry bank");
    hunter.discard();
    fish.discard();
    h.succeed();
  }

}
