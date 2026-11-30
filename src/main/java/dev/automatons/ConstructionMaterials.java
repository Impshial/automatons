package dev.automatons;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** Unconditional Builder's Workshop reserve, generated from all packaged schematic costs. */
public final class ConstructionMaterials {
  private static final JsonObject TABLE = load();
  private static final Set<String> ITEMS = read("items");

  private static JsonObject load() {
    try (InputStream stream = ConstructionMaterials.class.getResourceAsStream(
        "/data/automatons/construction_materials.json")) {
      if (stream == null) throw new IOException("Missing construction material master list");
      return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
    } catch (IOException error) { throw new IllegalStateException(error); }
  }

  private static Set<String> read(String key) {
    Set<String> result = new LinkedHashSet<>();
    for (JsonElement entry : TABLE.getAsJsonArray(key)) result.add(entry.getAsString());
    return Collections.unmodifiableSet(result);
  }

  public static Set<String> blueprints() { return read("blueprints"); }
  public static Set<String> items() { return ITEMS; }
  public static boolean contains(ItemStack item) {
    return !item.isEmpty() && ITEMS.contains(BuiltInRegistries.ITEM.getKey(item.getItem()).toString());
  }
}
