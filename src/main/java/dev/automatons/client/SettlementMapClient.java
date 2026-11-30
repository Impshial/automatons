package dev.automatons.client;

import java.util.function.Consumer;
import net.minecraft.nbt.CompoundTag;

/** Optional API bridge: this class never refers to JourneyMap types. */
public final class SettlementMapClient {
  public static Consumer<CompoundTag> snapshot = n -> {};
  public static Consumer<CompoundTag> find = n -> {};
  public static Consumer<CompoundTag> ores = n -> {};
}
