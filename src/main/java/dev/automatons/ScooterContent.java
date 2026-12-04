package dev.automatons;

import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.*;

public final class ScooterContent {
  public static final RegistryObject<EntityType<Scooter>> ENTITY=Automatons.ENTITIES.register("utility_scooter",()->
      EntityType.Builder.<Scooter>of(Scooter::new,MobCategory.MISC).sized(1.2f,2.65f).clientTrackingRange(10).updateInterval(1).build("utility_scooter"));
  public static final RegistryObject<Item> ITEM=Automatons.ITEMS.register("utility_scooter",ScooterItem::new);
  public static final DeferredRegister<SoundEvent> SOUNDS=DeferredRegister.create(ForgeRegistries.SOUND_EVENTS,Automatons.ID);
  public static final RegistryObject<SoundEvent> START=sound("scooter_start"),RUN=sound("scooter_run"),COAST=sound("scooter_coast");
  private static RegistryObject<SoundEvent> sound(String name){return SOUNDS.register(name,()->SoundEvent.createVariableRangeEvent(Automatons.id(name)));}
  public static void register(IEventBus bus){SOUNDS.register(bus);}
}
