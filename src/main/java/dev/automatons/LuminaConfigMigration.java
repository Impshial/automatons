package dev.automatons;

import com.electronwill.nightconfig.core.CommentedConfig;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.config.ModConfigEvent;

@Mod.EventBusSubscriber(modid = Automatons.ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class LuminaConfigMigration {
  @SubscribeEvent
  public static void loaded(ModConfigEvent.Loading e) {
    convert(e);
  }

  @SubscribeEvent
  public static void reloaded(ModConfigEvent.Reloading e) {
    convert(e);
  }

  private static synchronized void convert(ModConfigEvent e) {
    if (e.getConfig().getSpec() != Balance.SPEC) return;
    var data = e.getConfig().getConfigData();
    if (data.getIntOrElse(Balance.UNIT_VERSION.getPath(), 1) >= 2) return;
    var converted = copy(data);
    convertSnapshot(converted);
    // Forge wraps this map in NightConfig's autosave map. putAll writes once;
    // ConfigValue.set would save each field and let the watcher reload a partial migration.
    data.valueMap().putAll(converted.valueMap());
    Balance.SPEC.afterReload();
  }

  static boolean convertSnapshot(CommentedConfig data) {
    if (data.getIntOrElse(Balance.UNIT_VERSION.getPath(), 1) >= 2) return false;
    var values = new java.util.ArrayList<net.minecraftforge.common.ForgeConfigSpec.IntValue>();
    values.add(Balance.PLANT_RESERVE);
    values.add(Balance.CROP_RESERVE);
    Balance.YIELDS.values().forEach(range -> java.util.Collections.addAll(values, range));
    for (var value : values)
      data.set(value.getPath(), LuminaUnits.twice(data.getIntOrElse(value.getPath(), value.get())));
    data.set(Balance.BOTTLE_LUMINA.getPath(), 250);
    data.set(Balance.UNIT_VERSION.getPath(), 2);
    return true;
  }

  private static CommentedConfig copy(CommentedConfig source) {
    return copy(source, Balance.SPEC.getValues());
  }

  private static CommentedConfig copy(
      CommentedConfig source, com.electronwill.nightconfig.core.UnmodifiableConfig schema) {
    var result = CommentedConfig.inMemory();
    // Forge's first correction/save can trigger the file watcher while this event runs.
    // Enumerate the immutable schema instead of iterating the mutable file-backed map.
    schema
        .valueMap()
        .forEach(
            (key, definition) -> {
              Object value = source.get(java.util.List.of(key));
              if (definition instanceof com.electronwill.nightconfig.core.UnmodifiableConfig nested
                  && value instanceof CommentedConfig section) value = copy(section, nested);
              if (value != null) result.valueMap().put(key, value);
              String comment = source.getComment(java.util.List.of(key));
              if (comment != null) result.setComment(java.util.List.of(key), comment);
            });
    return result;
  }
}
