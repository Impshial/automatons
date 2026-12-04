package dev.automatons;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.*;

public final class TownContent {
  public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, Automatons.ID);
  public static final RegistryObject<SoundEvent> BURST_SOUND = SOUNDS.register("guard_burst", () -> SoundEvent.createVariableRangeEvent(Automatons.id("guard_burst")));
  public static final RegistryObject<SoundEvent> WISP_SOUND = SOUNDS.register("ashwisp", () -> SoundEvent.createVariableRangeEvent(Automatons.id("ashwisp")));
  public static final RegistryObject<SoundEvent> MOURNING_SOUND = SOUNDS.register("mourning_bagpipes", () -> SoundEvent.createVariableRangeEvent(Automatons.id("mourning_bagpipes")));
  public static final RegistryObject<Block> LAMP = Automatons.BLOCKS.register("lumina_lamp", () -> new LuminaLampBlock());
  public static final RegistryObject<Block> LANTERN = Automatons.BLOCKS.register("lumina_lantern", () -> new LanternBlock(BlockBehaviour.Properties.copy(Blocks.LANTERN).lightLevel(s -> TownBalance.LIGHT_LEVEL)));
  public static final RegistryObject<Block> CAMPFIRE = Automatons.BLOCKS.register("lumina_campfire", LuminaCampfireBlock::new);
  public static final RegistryObject<BlockEntityType<LuminaCampfire>> CAMPFIRE_BE = Automatons.BES.register("lumina_campfire", () -> BlockEntityType.Builder.of(LuminaCampfire::new, CAMPFIRE.get()).build(null));
  public static final RegistryObject<Item> EMBER = Automatons.ITEMS.register("lumina_ember", () -> new Item(new Item.Properties().fireResistant()));
  public static final RegistryObject<EntityType<Ashwisp>> ASHWISP = Automatons.ENTITIES.register("ashwisp", () -> EntityType.Builder.<Ashwisp>of(Ashwisp::new, MobCategory.MONSTER).sized(.8f, 1.1f).fireImmune().clientTrackingRange(8).updateInterval(3).build("ashwisp"));
  public static void register(IEventBus bus) {
    SOUNDS.register(bus);
    Automatons.ITEMS.register("lumina_lamp", () -> new BlockItem(LAMP.get(), new Item.Properties()));
    Automatons.ITEMS.register("lumina_lantern", () -> new BlockItem(LANTERN.get(), new Item.Properties()));
    Automatons.ITEMS.register("lumina_campfire", () -> new BlockItem(CAMPFIRE.get(), new Item.Properties()));
    Automatons.ITEMS.register("ashwisp_spawn_egg", () -> new net.minecraftforge.common.ForgeSpawnEggItem(ASHWISP, 0x282135, 0xba6bfa, new Item.Properties()));
    bus.addListener((EntityAttributeCreationEvent e) -> e.put(ASHWISP.get(), Ashwisp.attributes().build()));
    bus.addListener((SpawnPlacementRegisterEvent e) -> e.register(ASHWISP.get(), SpawnPlacements.Type.NO_RESTRICTIONS,
        Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Ashwisp::canSpawn, SpawnPlacementRegisterEvent.Operation.REPLACE));
    net.minecraftforge.common.MinecraftForge.EVENT_BUS.register(LuminaCampfire.class);
  }
}
