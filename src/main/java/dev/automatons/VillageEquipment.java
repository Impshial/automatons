package dev.automatons;

import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.common.ForgeTier;
import net.minecraftforge.common.TierSortingRegistry;
import net.minecraftforge.registries.RegistryObject;

public final class VillageEquipment {
  public static final RegistryObject<Item> RECHARGER =
      Automatons.ITEMS.register("recharger", () -> new Item(new Item.Properties().stacksTo(1)));
  public static final RegistryObject<Block> LANTERN =
      Automatons.BLOCKS.register(
          "lumina_lantern", () -> new LanternBlock(BlockBehaviour.Properties.copy(Blocks.LANTERN)));
  public static final Tier SLATE =
      TierSortingRegistry.registerTier(
          new ForgeTier(
              1,
              190,
              5F,
              1.5F,
              9,
              TagKey.create(Registries.BLOCK, Automatons.id("needs_polished_deepslate_tool")),
              () -> Ingredient.of(Blocks.POLISHED_DEEPSLATE)),
          Automatons.id("polished_deepslate"),
          List.of(Tiers.STONE),
          List.of(Tiers.IRON));

  static void register() {
    Automatons.ITEMS.register(
        "lumina_lantern", () -> new BlockItem(LANTERN.get(), new Item.Properties()));
    Automatons.ITEMS.register(
        "polished_deepslate_pickaxe",
        () -> new PickaxeItem(SLATE, 1, -2.8F, new Item.Properties()));
    Automatons.ITEMS.register(
        "polished_deepslate_axe", () -> new AxeItem(SLATE, 7, -3.2F, new Item.Properties()));
    Automatons.ITEMS.register(
        "polished_deepslate_shovel", () -> new ShovelItem(SLATE, 1.5F, -3F, new Item.Properties()));
    Automatons.ITEMS.register(
        "polished_deepslate_hoe", () -> new HoeItem(SLATE, -1, -2F, new Item.Properties()));
    Automatons.ITEMS.register(
        "polished_deepslate_sword", () -> new SwordItem(SLATE, 3, -2.4F, new Item.Properties()));
  }
}
