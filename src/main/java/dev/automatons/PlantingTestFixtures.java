package dev.automatons;

import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.*;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.registries.RegistryObject;

/** Registered only by the disposable GameTest launch, never in a player's game. */
public final class PlantingTestFixtures {
  public static final RegistryObject<Block> SOURCE =
      Automatons.BLOCKS.register(
          "test_source_flower",
          () ->
              new FlowerBlock(
                  MobEffects.LUCK, 1, BlockBehaviour.Properties.copy(Blocks.DANDELION)));
  public static final RegistryObject<Block> NON_SOURCE =
      Automatons.BLOCKS.register(
          "test_non_source_flower",
          () ->
              new FlowerBlock(
                  MobEffects.LUCK, 1, BlockBehaviour.Properties.copy(Blocks.DANDELION)));
  public static final RegistryObject<Item> FLOWER =
      Automatons.ITEMS.register(
          "test_source_flower", () -> new BlockItem(SOURCE.get(), new Item.Properties()));
  public static final RegistryObject<Item> OTHER =
      Automatons.ITEMS.register(
          "test_non_source_flower", () -> new BlockItem(NON_SOURCE.get(), new Item.Properties()));
  public static final RegistryObject<Item> SEEDS =
      Automatons.ITEMS.register("test_flower_seeds", Seeds::new);

  private static final class Seeds extends Item implements IPlantable {
    Seeds() {
      super(new Item.Properties());
    }

    public BlockState getPlant(BlockGetter level, BlockPos pos) {
      return SOURCE.get().defaultBlockState();
    }
  }

  public static void register() {}
}
