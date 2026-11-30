package dev.automatons.client;

import java.util.*;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** One material table for pedestal, worksite and assigned builder; counts remain server-owned. */
public final class BuildListDialog {
  public static ListTag visible(ListTag source, boolean missingOnly) {
    List<CompoundTag> sorted = new ArrayList<>();
    for (Tag tag : source) {
      CompoundTag row = (CompoundTag) tag;
      if (!missingOnly || row.getInt("Missing") > 0) sorted.add(row);
    }
    sorted.sort(Comparator.<CompoundTag>comparingInt(n -> n.getInt("Missing") > 0 ? 0 : 1)
        .thenComparing(n -> n.contains("Label") ? n.getString("Label")
            : ItemStack.of(n.getCompound("Item")).getHoverName().getString(), String.CASE_INSENSITIVE_ORDER));
    ListTag result = new ListTag(); sorted.forEach(result::add); return result;
  }

  public static boolean filterHit(double mx, double my, int x, int y) {
    return mx >= x + 208 && mx < x + 309 && my >= y + 27 && my < y + 45;
  }

  public static int render(GuiGraphics g, Font font, int width, int height, String title,
      ListTag source, int scroll, boolean missingOnly, int mouseX, int mouseY) {
    int x = (width - 320) / 2, y = (height - 216) / 2;
    g.pose().pushPose(); g.pose().translate(0, 0, 400);
    g.fill(0, 0, width, height, 0xa0000000);
    VanillaGui.panel(g, x, y, 320, 216);
    g.drawString(font, font.plainSubstrByWidth(title, 279), x + 9, y + 9, 0xff404040, false);
    VanillaGui.button(g, x + 294, y + 4, 20, 20, "X", true, true, mouseX, mouseY);
    scroll = rows(g, font, x, y, source, scroll, missingOnly, mouseX, mouseY, title.startsWith("Ingredients"));
    g.drawString(font, visible(source, missingOnly).size() > 6 ? "Scroll for more  |  ESC to close" : "ESC to close",
        x + 9, y + 202, 0xff404040, false);
    g.pose().popPose(); return scroll;
  }

  public static int rows(GuiGraphics g, Font font, int x, int y, ListTag source, int scroll,
      boolean missingOnly, int mouseX, int mouseY) {
    return rows(g, font, x, y, source, scroll, missingOnly, mouseX, mouseY, false);
  }

  private static int rows(GuiGraphics g, Font font, int x, int y, ListTag source, int scroll,
      boolean missingOnly, int mouseX, int mouseY, boolean ingredients) {
    ListTag rows = visible(source, missingOnly);
    VanillaGui.button(g, x + 208, y + 27, 101, 18,
        "Missing Only: " + (missingOnly ? "ON" : "OFF"), true, false, mouseX, mouseY);
    g.drawString(font, ingredients ? "Ingredient" : "Material", x + 9, y + 49, 0xff404040, false);
    String[] labels = ingredients ? new String[] {"Required", "Carried", "Missing"} : new String[] {"Remaining", "Available", "Missing"};
    int[] ends = {202, 258, 307};
    for (int col = 0; col < 3; col++)
      g.drawString(font, labels[col], x + ends[col] - font.width(labels[col]), y + 49, 0xff404040, false);
    if (mouseX >= x + 205 && mouseX < x + 260 && mouseY >= y + 46 && mouseY < y + 60)
      tooltip(font, ingredients ? "Carried: ingredients currently in this Crafterton's cargo. Missing ingredients are requested from couriers." : "Available: counted worker cargo and loaded, accessible supply chests, including the construction chest and Builder's Workshop. Uses the existing supply rules; transit reservations are not added.");
    if (rows.isEmpty()) g.drawString(font, missingOnly ? "No missing materials" : ingredients ? "No active ingredient request" : "No active construction assignment", x + 12, y + 83, 0xff404040, false);
    scroll = Math.max(0, Math.min(scroll, Math.max(0, rows.size() - 6)));
    for (int i = 0; i < 6 && i + scroll < rows.size(); i++) {
      CompoundTag data = rows.getCompound(i + scroll);
      ItemStack item = ItemStack.of(data.getCompound("Item"));
      int ry = y + 64 + i * 22;
      g.fill(x + 5, ry - 2, x + 309, ry + 19, i % 2 == 0 ? 0xffaaaaaa : 0xffb6b6b6);
      g.renderItem(item, x + 9, ry);
      String label = data.contains("Label") ? data.getString("Label") : item.getHoverName().getString();
      String shown = font.width(label) > 112 ? font.plainSubstrByWidth(label, 105) + "…" : label;
      g.drawString(font, shown, x + 30, ry + 4, 0xff404040, false);
      String[] keys = {"Left", "Have", "Missing"};
      for (int col = 0; col < 3; col++) {
        int count = Math.max(0, data.getInt(keys[col]));
        String value = data.getBoolean("Work") && col > 0 ? "—" : Integer.toString(count);
        if (font.width(value) > 45) value = String.format(Locale.ROOT, "%.1fk", count / 1000.0);
        g.drawString(font, value, x + ends[col] - font.width(value), ry + 4,
            col == 2 ? count > 0 ? 0xff9d281c : 0xff286234 : 0xff404040, false);
      }
      if (mouseX >= x + 9 && mouseX < x + 309 && mouseY >= ry - 2 && mouseY < ry + 19) {
        String details = label + "\nTotal required: " + data.getInt("Total");
        if (!ingredients) details += "\nRemaining: " + data.getInt("Left");
        if (!data.getBoolean("Work")) details += (ingredients ? "\nCarried: " : "\nAvailable: ") + data.getInt("Have") + "\nMissing: " + Math.max(0, data.getInt("Missing"));
        if (data.contains("Note")) details += "\n" + data.getString("Note");
        tooltip(font, details);
      }
    }
    if (rows.size() > 6) {
      g.fill(x + 312, y + 62, x + 316, y + 196, 0xff8b8b8b);
      int thumb = y + 62 + 110 * scroll / Math.max(1, rows.size() - 6);
      g.fill(x + 312, thumb, x + 316, thumb + 24, 0xffeeeeee);
    }
    return scroll;
  }

  private static void tooltip(Font font, String text) {
    var screen = net.minecraft.client.Minecraft.getInstance().screen;
    if (screen != null) screen.setTooltipForNextRenderPass(font.split(Component.literal(text), 270));
  }
}
