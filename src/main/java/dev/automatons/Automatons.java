package dev.automatons;

import java.util.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.*;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.config.ModConfig;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.*;

@Mod(Automatons.ID)
public final class Automatons {
  public static final String ID = "automatons";

  public static ResourceLocation id(String name) {
    return new ResourceLocation(ID, name);
  }

  public static final DeferredRegister<net.minecraft.world.level.levelgen.feature.Feature<?>>
      FEATURES = DeferredRegister.create(ForgeRegistries.FEATURES, ID);
  public static final RegistryObject<LumiteFeature> LUMITE_FEATURE =
      FEATURES.register("lumite", LumiteFeature::new);
  public static final DeferredRegister<Block> BLOCKS =
      DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
  public static final DeferredRegister<Item> ITEMS =
      DeferredRegister.create(ForgeRegistries.ITEMS, ID);
  public static final DeferredRegister<SoundEvent> SOUNDS =
      DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, ID);
  public static final RegistryObject<SoundEvent> BURST_SOUND =
      SOUNDS.register("guard_burst", () -> SoundEvent.createVariableRangeEvent(id("guard_burst")));
  public static final RegistryObject<SoundEvent> MOURNING_SOUND =
      SOUNDS.register("mourning_bagpipes", () -> SoundEvent.createVariableRangeEvent(id("mourning_bagpipes")));
  public static final DeferredRegister<EntityType<?>> ENTITIES =
      DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
  public static final RegistryObject<EntityType<WorkerFishingHook>> FISHING_HOOK =
      ENTITIES.register(
          "worker_fishing_hook",
          () ->
              EntityType.Builder.<WorkerFishingHook>of(WorkerFishingHook::new, MobCategory.MISC)
                  .noSave()
                  .noSummon()
                  .sized(.25f, .25f)
                  .clientTrackingRange(8)
                  .updateInterval(5)
                  .build("worker_fishing_hook"));
  public static final DeferredRegister<BlockEntityType<?>> BES =
      DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, ID);
  public static final DeferredRegister<MenuType<?>> MENUS =
      DeferredRegister.create(ForgeRegistries.MENU_TYPES, ID);
  public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
      DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, ID);
  public static final DeferredRegister<RecipeType<?>> RECIPES =
      DeferredRegister.create(ForgeRegistries.RECIPE_TYPES, ID);
  public static final DeferredRegister<CreativeModeTab> TABS =
      DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);
  public static final RegistryObject<Block> PEDESTAL =
      BLOCKS.register("pedestal", () -> new StationBlock(false));
  public static final RegistryObject<Block> GUARD_DOOR =
      BLOCKS.register("guard_door", GuardDoor::new);
  public static final RegistryObject<Block> TOTEM =
      BLOCKS.register("totem", () -> new StationBlock(true));
  public static final RegistryObject<Block> INFUSER =
      BLOCKS.register("infusing_pedestal", InfuserBlock::new);
  public static final RegistryObject<BlockEntityType<Infuser>> INFUSER_BE =
      BES.register(
          "infuser", () -> BlockEntityType.Builder.of(Infuser::new, INFUSER.get()).build(null));
  public static final RegistryObject<Item> AUTOMATON_ITEM =
      ITEMS.register("automaton", AutomatonItem::new);
  public static final RegistryObject<Item> EMPTY_CORE =
      ITEMS.register(LegacyMagic.EMPTY_CORE_ID, CoreItem::new);
  public static final RegistryObject<Item> LUMINA_CORE =
      ITEMS.register(LegacyMagic.CORE_ID, () -> new Item(new Item.Properties()));
  public static final RegistryObject<Block> LUMITE_ORE =
      BLOCKS.register(
          "lumite_ore",
          () ->
              new net.minecraft.world.level.block.DropExperienceBlock(
                  net.minecraft.world.level.block.state.BlockBehaviour.Properties.copy(
                          net.minecraft.world.level.block.Blocks.IRON_ORE)
                      .lightLevel(s -> 0)));
  public static final RegistryObject<Block> DEEPSLATE_LUMITE_ORE =
      BLOCKS.register(
          "deepslate_lumite_ore",
          () ->
              new net.minecraft.world.level.block.DropExperienceBlock(
                  net.minecraft.world.level.block.state.BlockBehaviour.Properties.copy(
                          net.minecraft.world.level.block.Blocks.DEEPSLATE_IRON_ORE)
                      .lightLevel(s -> 0)));
  public static final RegistryObject<Item> LUMITE_SHARD =
      ITEMS.register("lumite_shard", LumiteShardItem::new);
  public static final RegistryObject<Item> INFUSED_LUMITE =
      ITEMS.register("infused_lumite_shard", () -> new Item(new Item.Properties()));
  public static final RegistryObject<Item> HEAD =
      ITEMS.register("automaton_head", () -> new Item(new Item.Properties()));
  public static final RegistryObject<Item> BODY =
      ITEMS.register("automaton_core", () -> new Item(new Item.Properties()));
  public static final RegistryObject<Item> ARM =
      ITEMS.register("automaton_arm", () -> new Item(new Item.Properties()));
  public static final RegistryObject<Item> LEG =
      ITEMS.register("automaton_leg", () -> new Item(new Item.Properties()));
  public static final RegistryObject<Item> PLATE =
      ITEMS.register("upgrade_plate", () -> new Item(new Item.Properties()));
  public static final RegistryObject<Item> RUBBER =
      ITEMS.register("rubber", () -> new Item(new Item.Properties()));
  public static final RegistryObject<Item> WHEEL =
      ITEMS.register("wheel", () -> new Item(new Item.Properties()));
  public static final RegistryObject<EntityType<LuminaOrb>> LUMINA_ORB =
      ENTITIES.register(
          LegacyMagic.ORB_ID,
          () ->
              EntityType.Builder.<LuminaOrb>of(LuminaOrb::new, MobCategory.MISC)
                  .sized(.5f, .5f)
                  .clientTrackingRange(6)
                  .updateInterval(20)
                  .build(LegacyMagic.ORB_ID));
  public static final RegistryObject<Item> WAND = ITEMS.register("wand", WandItem::new);
  public static final RegistryObject<Item> LOADER =
      ITEMS.register("loader", () -> new Item(new Item.Properties()));
  public static final RegistryObject<Item> HAMMER = ITEMS.register("hammer", HammerItem::new);
  public static final RegistryObject<Item> WRENCH =
      ITEMS.register("wrench", () -> new Item(new Item.Properties().durability(512)));
  public static final RegistryObject<Item> HANDBOOK =
      ITEMS.register("automaton_handbook", HandbookItem::new);
  public static final RegistryObject<Item> COAL_PIECE =
      ITEMS.register("coal_piece", () -> new FuelPieceItem(Items.COAL));
  public static final RegistryObject<Item> CHARCOAL_PIECE =
      ITEMS.register("charcoal_piece", () -> new FuelPieceItem(Items.CHARCOAL));
  public static final Map<String, RegistryObject<Item>> UPGRADES = new LinkedHashMap<>();
  public static final RegistryObject<Item> SPEED_MODULE = ITEMS.register("speed_module",
      () -> new WorkerModuleItem(WorkerModuleItem.Kind.SPEED));
  public static final RegistryObject<Item> INVENTORY_MODULE = ITEMS.register("inventory_module",
      () -> new WorkerModuleItem(WorkerModuleItem.Kind.INVENTORY));
  public static final RegistryObject<Item> HEALTH_MODULE = ITEMS.register("health_module",
      () -> new WorkerModuleItem(WorkerModuleItem.Kind.HEALTH));
  public static final RegistryObject<Item> CHARGE_MODULE = ITEMS.register("charge_module",
      () -> new WorkerModuleItem(WorkerModuleItem.Kind.CHARGE));
  public static final RegistryObject<EntityType<Lumberton>> LUMBERTON =
      ENTITIES.register(
          "lumberton",
          () ->
              EntityType.Builder.of(Lumberton::new, MobCategory.CREATURE)
                  .sized(.7f, 1.625f)
                  .clientTrackingRange(10)
                  .updateInterval(2)
                  .build("lumberton"));
  public static final RegistryObject<EntityType<QuarryElevator>> QUARRY_ELEVATOR =
      ENTITIES.register(
          "quarry_elevator",
          () ->
              EntityType.Builder.<QuarryElevator>of(QuarryElevator::new, MobCategory.MISC)
                  .sized(2, 1)
                  .clientTrackingRange(12)
                  .updateInterval(1)
                  .build("quarry_elevator"));
  public static final RegistryObject<EntityType<Timber>> TIMBER =
      ENTITIES.register(
          "fallen_timber",
          () ->
              EntityType.Builder.<Timber>of(Timber::new, MobCategory.MISC)
                  .sized(1f, 1f)
                  .clientTrackingRange(12)
                  .updateInterval(5)
                  .build("fallen_timber"));
  public static final RegistryObject<EntityType<Lumberton>> GUARDINGTON =
      ENTITIES.register(
          "guardington",
          () ->
              EntityType.Builder.of(Lumberton::new, MobCategory.CREATURE)
                  .sized(1.4f, 2.5f)
                  .clientTrackingRange(10)
                  .updateInterval(2)
                  .build("guardington"));
  public static final RegistryObject<Item> ARMORED_HEAD =
      ITEMS.register("armored_head", () -> new Item(new Item.Properties()));
  public static final RegistryObject<Item> ARMORED_BODY =
      ITEMS.register("armored_torso", () -> new Item(new Item.Properties()));
  public static final RegistryObject<Item> ARMORED_ARM =
      ITEMS.register("armored_arm", () -> new Item(new Item.Properties()));
  public static final RegistryObject<Item> ARMORED_LEG =
      ITEMS.register("armored_leg", () -> new Item(new Item.Properties()));
  public static final RegistryObject<BlockEntityType<Station>> STATION =
      BES.register(
          "station",
          () -> BlockEntityType.Builder.of(Station::new, PEDESTAL.get(), TOTEM.get()).build(null));
  public static final RegistryObject<MenuType<WorkMenu>> MENU =
      MENUS.register("work", () -> IForgeMenuType.create(WorkMenu::new));
  public static final RegistryObject<RecipeType<CreationRecipe>> CREATION =
      RECIPES.register(
          "creation",
          () ->
              new RecipeType<>() {
                public String toString() {
                  return "automatons:creation";
                }
              });
  public static final RegistryObject<RecipeSerializer<CreationRecipe>> CREATION_SERIALIZER =
      SERIALIZERS.register("creation", CreationRecipe.Serializer::new);

  public static boolean retired(Item item) {
    return item instanceof UpgradeItem || item == PLATE.get();
  }

  static {
    ITEMS.register("lumite_ore", () -> new BlockItem(LUMITE_ORE.get(), new Item.Properties()));
    ITEMS.register(
        "deepslate_lumite_ore",
        () -> new BlockItem(DEEPSLATE_LUMITE_ORE.get(), new Item.Properties()));
    ITEMS.register("infusing_pedestal", () -> new BlockItem(INFUSER.get(), new Item.Properties()));
    ITEMS.register("pedestal", () -> new PedestalItem(PEDESTAL.get()));
    ITEMS.register("guard_door", () -> new BlockItem(GUARD_DOOR.get(), new Item.Properties()));
    ITEMS.register("totem", () -> new TotemPlacementItem(TOTEM.get(), new Item.Properties()));
    for (String family : List.of("storage", "lumber", "speed", "efficiency", "mining"))
      for (int level = 1; level <= 2; level++) {
        int tier = level;
        UPGRADES.put(
            family + "_" + tier,
            ITEMS.register(family + "_" + tier, () -> new UpgradeItem(family, tier)));
      }
    ITEMS.register(
        "lumberton_test_egg",
        () ->
            new net.minecraftforge.common.ForgeSpawnEggItem(
                LUMBERTON, 0x886137, 0xe8aa26, new Item.Properties()));
    TABS.register(
        "automatons",
        () ->
            CreativeModeTab.builder()
                .title(Component.literal("Automatons"))
                .icon(() -> new ItemStack(WAND.get()))
                .displayItems(
                    (p, o) ->
                        ITEMS.getEntries().stream()
                            .filter(i -> !retired(i.get()))
                            .forEach(i -> o.accept(i.get())))
                .build());
  }

  public Automatons() {
    net.minecraftforge.common.ForgeMod.enableMilkFluid();
    IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
    if (Boolean.getBoolean("automatons.plantingTests")) PlantingTestFixtures.register();
    Luminall.register(bus);
    // Paused Lumina lights, campfire and Ashwisp. Their resources are in reference/disabled-town-content.
    // TownContent.register(bus);
    SOUNDS.register(bus);
    Graves.register();
    VillageEquipment.register();
    MachineParts.register();
    ScooterContent.register(bus);
    FEATURES.register(bus);
    BLOCKS.register(bus);
    ITEMS.register(bus);
    ENTITIES.register(bus);
    BES.register(bus);
    MENUS.register(bus);
    SERIALIZERS.register("crafting_center_column", CenterColumnRecipeSerializer::new);
    SERIALIZERS.register(bus);
    RECIPES.register(bus);
    TABS.register(bus);
    bus.addListener(this::attributes);
    ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, Balance.SPEC);
    MinecraftForge.EVENT_BUS.register(WorldEvents.class);
    MinecraftForge.EVENT_BUS.register(TestingCommands.class);
    MinecraftForge.EVENT_BUS.register(Threats.class);
    MinecraftForge.EVENT_BUS.register(WorkerNames.class);
    MinecraftForge.EVENT_BUS.register(LuminaHarvest.class);
    MinecraftForge.EVENT_BUS.register(PlayerFelling.class);
    bus.addListener(
        (net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent event) ->
            event.enqueueWork(
                () -> {
                  TownAdvancements.register();
                  net.minecraftforge.common.crafting.CraftingHelper.register(id("empty_tank"),EmptyTankIngredient.SERIALIZER);
                  LoaderTickets.setup();
                }));
    MinecraftForge.EVENT_BUS.register(TownAdvancements.class);
    MinecraftForge.EVENT_BUS.register(TownCombatMilestones.class);
    Network.init();
  }

  private void attributes(EntityAttributeCreationEvent e) {
    e.put(ScooterContent.ENTITY.get(),Scooter.attributes().build());
    e.put(LUMBERTON.get(), Lumberton.attributes().build());
    e.put(
        GUARDINGTON.get(),
        Lumberton.attributes()
            .add(
                net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH,
                GuardTowerVisit.MAX_HEALTH)
            .add(net.minecraft.world.entity.ai.attributes.Attributes.ARMOR, 12)
            .build());
  }
}
