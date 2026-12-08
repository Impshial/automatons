package dev.automatons;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_hunting")
@PrefixGameTestTemplate(false)
public final class HuntingGameTests {
  @GameTest(template = "empty")
  public static void bees_and_fish_are_excluded_inside_hunting_range(GameTestHelper h) {
    var center = h.absolutePos(new BlockPos(4, 3, 4));
    for (var type : List.of(EntityType.BEE, EntityType.COD, EntityType.SALMON,
        EntityType.TROPICAL_FISH, EntityType.PUFFERFISH)) {
      var prey = type.create(h.getLevel());
      prey.moveTo(Vec3.atCenterOf(center.east(1)));
      h.assertTrue(!Hunting.eligible(prey, center), "Accepted protected prey " + type);
    }
    var cow = EntityType.COW.create(h.getLevel());
    cow.moveTo(Vec3.atCenterOf(center.east(96)));
    h.assertTrue(Hunting.eligible(cow, center), "Rejected adult cow at range limit");
    cow.moveTo(Vec3.atCenterOf(center.east(97)));
    h.assertTrue(!Hunting.eligible(cow, center), "Accepted cow outside range");
    h.succeed();
  }

  @GameTest(template = "empty", batch = "shore_hunt", timeoutTicks = 80)
  public static void hunter_releases_saved_bee_and_fish_targets_and_hunts_cows(GameTestHelper h) {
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
    var pond = shore.east(4);
    level.setBlock(pond.below(), Blocks.STONE.defaultBlockState(), 3);
    level.setBlock(pond, Blocks.WATER.defaultBlockState(), 3);
    var fish = EntityType.COD.create(level);
    fish.moveTo(Vec3.atCenterOf(pond));
    var bee = EntityType.BEE.create(level);
    bee.moveTo(Vec3.atCenterOf(shore.north(3)));
    var otherHunter = Automatons.LUMBERTON.get().create(level);
    for (var protectedMob : List.of(bee, fish)) {
      protectedMob.setNoAi(true);
      level.addFreshEntity(protectedMob);
      h.assertTrue(AnimalTasks.claim(protectedMob, hunter, "Hunt"), "Could not set up saved claim");
      var oldHunt = new CompoundTag();
      oldHunt.putUUID("Target", protectedMob.getUUID());
      hunter.hunting.load(oldHunt);
      hunter.activateTool(0);
      hunter.startUsingItem(net.minecraft.world.InteractionHand.MAIN_HAND);
      hunter.hunting.tick(site);
      h.assertTrue(!hunter.hunting.save().hasUUID("Target") && !hunter.isUsingItem()
          && AnimalTasks.available(protectedMob, otherHunter), "Retained a protected hunt or its claim");
    }

    var cow = EntityType.COW.create(level);
    var pasture = shore.south(8);
    level.setBlock(pasture.below(), Blocks.STONE.defaultBlockState(), 3);
    cow.moveTo(Vec3.atBottomCenterOf(pasture));
    cow.setNoAi(true);
    level.addFreshEntity(cow);
    // Wait for the normal hunting search interval, with both protected mobs closer than the cow.
    h.runAfterDelay(41, () -> {
      hunter.hunting.tick(site);
      var hunt = hunter.hunting.save();
      h.assertTrue(hunt.hasUUID("Target") && hunt.getUUID("Target").equals(cow.getUUID()),
          "Hunter failed to choose the eligible cow");
      hunter.hunting.tick(site);
      h.assertTrue(hunter.isUsingItem() && hunter.status().contains("aiming bow"),
          "Hunter did not engage the eligible cow");
      for (var mob : List.of(hunter, bee, fish, cow)) mob.discard();
      h.succeed();
    });
  }

}
