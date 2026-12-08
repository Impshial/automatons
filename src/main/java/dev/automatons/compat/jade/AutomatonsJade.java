package dev.automatons.compat.jade;

import dev.automatons.Automatons;
import dev.automatons.Lumberton;
import java.util.Locale;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.*;
import snownee.jade.api.config.IPluginConfig;

@WailaPlugin
public final class AutomatonsJade implements IWailaPlugin {
  @Override public void register(IWailaCommonRegistration registration) {
    registration.registerEntityDataProvider(Charge.INSTANCE, Lumberton.class);
  }

  @Override public void registerClient(IWailaClientRegistration registration) {
    registration.registerEntityComponent(Charge.INSTANCE, Lumberton.class);
  }

  enum Charge implements IEntityComponentProvider, IServerDataProvider<EntityAccessor> {
    INSTANCE;
    private static final ResourceLocation ID = Automatons.id("charge");
    @Override public ResourceLocation getUid() { return ID; }

    @Override public void appendServerData(CompoundTag tag, EntityAccessor accessor) {
      var worker = (Lumberton) accessor.getEntity();
      tag.putInt("AutomatonsCharge", worker.operating());
      tag.putInt("AutomatonsCapacity", worker.chargeCapacity());
    }

    @Override public void appendTooltip(ITooltip tooltip, EntityAccessor accessor, IPluginConfig config) {
      var data = accessor.getServerData();
      if (data.contains("AutomatonsCapacity"))
        tooltip.add(Component.translatable("automatons.jade.charge",
            String.format(Locale.ROOT, "%.1f", data.getInt("AutomatonsCharge") / 1000.0),
            String.format(Locale.ROOT, "%.1f", data.getInt("AutomatonsCapacity") / 1000.0)));
    }
  }
}
