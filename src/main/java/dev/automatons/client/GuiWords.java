package dev.automatons.client;

import java.util.regex.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/** Display names are translated; diagnostic registry IDs remain in the server snapshot. */
public final class GuiWords {
  public static String dimension(String id) {
    return switch (id) {
      case "minecraft:overworld" -> "Overworld";
      case "minecraft:the_nether" -> "The Nether";
      case "minecraft:the_end" -> "The End";
      default -> title(id.contains(":") ? id.substring(id.indexOf(':') + 1) : id);
    };
  }
  private static String title(String value) {
    StringBuilder result = new StringBuilder();
    for (String word : value.replace('_', ' ').replace('/', ' ').split(" "))
      if (!word.isBlank()) result.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1)).append(' ');
    return result.toString().strip();
  }
  public static String readable(String text) {
    Matcher matcher = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+").matcher(text);
    StringBuffer result = new StringBuffer();
    while (matcher.find()) {
      ResourceLocation id = ResourceLocation.tryParse(matcher.group());
      String value = id != null && BuiltInRegistries.ITEM.containsKey(id)
          ? BuiltInRegistries.ITEM.get(id).getDescription().getString()
          : id != null && BuiltInRegistries.BLOCK.containsKey(id)
              ? BuiltInRegistries.BLOCK.get(id).getName().getString() : dimension(matcher.group());
      matcher.appendReplacement(result, Matcher.quoteReplacement(value));
    }
    matcher.appendTail(result); return result.toString();
  }
}
