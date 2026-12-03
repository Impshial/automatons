package dev.automatons.client;

import java.util.*;
import net.minecraft.client.gui.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;

/** Scrollable live town overview, with collapsible buildings and complete error remedies. */
public final class TownDialog {
  public int tab;
  private int scroll, maximum;
  private final Set<String> collapsed = new HashSet<>();
  private final List<Hit> headers = new ArrayList<>();

  private record Hit(String key, int top, int bottom) {}

  private record Line(String text, int color, String key) {}

  private static final int TEXT = 0xff303030, MUTED = 0xff555555;

  private List<Line> lines(CompoundTag town) {
    List<Line> lines = new ArrayList<>();
    if (tab == 0) {
      ListTag buildings = town.getList("Buildings", 10);
      for (Tag value : buildings) {
        CompoundTag building = (CompoundTag) value;
        String key = building.getString("Key");
        ListTag workers = building.getList("Workers", 10);
        lines.add(
            new Line(
                (collapsed.contains(key) ? "+ " : "- ")
                    + building.getString("Name")
                    + "  ("
                    + workers.size()
                    + " workers)",
                TEXT,
                key));
        if (collapsed.contains(key)) continue;
        lines.add(
            new Line(
                building.getString("Status") + " | " + building.getString("Location"), MUTED, ""));
        if (workers.isEmpty()) lines.add(new Line("No workers assigned", MUTED, ""));
        for (Tag worker : workers) worker(lines, (CompoundTag) worker);
        lines.add(new Line("", TEXT, ""));
      }
      ListTag unassigned = town.getList("Unassigned", 10);
      if (!unassigned.isEmpty()) {
        lines.add(
            new Line(
                "Workers without a listed building (" + unassigned.size() + ")",
                TEXT,
                "unassigned"));
        if (!collapsed.contains("unassigned"))
          for (Tag w : unassigned) worker(lines, (CompoundTag) w);
      }
      if (buildings.isEmpty() && unassigned.isEmpty())
        lines.add(new Line("No buildings or workers in this town yet.", MUTED, ""));
    } else if (tab == 1) {
      ListTag guards = town.getList("Guards", 10);
      if (guards.isEmpty()) lines.add(new Line("No guards assigned to this Pedestal.", MUTED, ""));
      for (Tag g : guards) {
        CompoundTag guard = (CompoundTag) g;
        worker(lines, guard);
        lines.add(new Line("Protecting: " + guard.getString("Assignment"), MUTED, ""));
        lines.add(new Line("", TEXT, ""));
      }
    } else {
      ListTag errors = town.getList("Errors", 10);
      if (errors.isEmpty())
        lines.add(
            new Line(
                "No reported blockers. Unloaded workers cannot report live errors.", MUTED, ""));
      for (Tag e : errors) {
        CompoundTag error = (CompoundTag) e;
        lines.add(
            new Line(
                error.getString("Source") + (error.getBoolean("Live") ? "" : " [last known]"),
                0xff9d281c,
                ""));
        lines.add(new Line(error.getString("Reason"), TEXT, ""));
        lines.add(
            new Line(
                error.getString("Block")
                    + " | "
                    + error.getString("Coordinates")
                    + " | "
                    + error.getString("Dimension"),
                MUTED,
                ""));
        lines.add(new Line("Action: " + error.getString("Action"), TEXT, ""));
        lines.add(new Line("", TEXT, ""));
      }
    }
    return lines;
  }

  private static void worker(List<Line> lines, CompoundTag worker) {
    boolean live = worker.getBoolean("Live");
    lines.add(
        new Line(
            "  "
                + worker.getString("Name")
                + " - "
                + worker.getString("Job")
                + (live ? "" : " [" + worker.getString("State") + "]"),
            TEXT,
            ""));
    String health =
        worker.getBoolean("VitalsKnown")
            ? number(worker.getFloat("Health"))
                + (worker.getFloat("MaxHealth") > 0
                    ? " / " + number(worker.getFloat("MaxHealth"))
                    : "")
            : "unknown";
    lines.add(
        new Line(
            "  "
                + (live ? "" : "Last known ")
                + "Health: "
                + health
                + "   Charge: "
                + number(worker.getInt("Operating") / 1000f)
                + " / 400",
            MUTED,
            ""));
    lines.add(new Line("  Status: " + worker.getString("Status"), TEXT, ""));
    lines.add(
        new Line(
            "  "
                + (live ? "Live location: " : "Last known location: ")
                + worker.getString("Location")
                + " | "
                + worker.getString("Dimension"),
            MUTED,
            ""));
    lines.add(new Line("", TEXT, ""));
  }

  private static String number(float value) {
    return String.format(Locale.ROOT, "%.1f", value);
  }

  private static int width(int screen) {
    return Math.min(550, screen - 18);
  }

  private static int height(int screen) {
    return Math.min(360, screen - 18);
  }

  public void render(
      GuiGraphics g,
      Font font,
      int screenWidth,
      int screenHeight,
      CompoundTag town,
      int mouseX,
      int mouseY) {
    int w = width(screenWidth),
        h = height(screenHeight),
        x = (screenWidth - w) / 2,
        y = (screenHeight - h) / 2;
    g.pose().pushPose();
    g.pose().translate(0, 0, 500);
    g.fill(0, 0, screenWidth, screenHeight, 0xa0000000);
    VanillaGui.panel(g, x, y, w, h);
    g.drawString(font, "Automaton Town", x + 10, y + 10, TEXT, false);
    VanillaGui.button(g, x + w - 26, y + 5, 20, 20, "X", true, false, mouseX, mouseY);
    String[] tabs = {"Buildings", "Guards", "Errors"};
    int bw = (w - 24) / 3;
    for (int i = 0; i < 3; i++)
      VanillaGui.button(
          g,
          x + 8 + i * bw,
          y + 29,
          bw - 2,
          20,
          tabs[i] + " (" + town.getList(tabs[i], 10).size() + ")",
          tab != i,
          tab == i,
          mouseX,
          mouseY);
    List<Line> lines = lines(town);
    int total = 0;
    for (Line line : lines)
      total +=
          Math.max(1, font.split(Component.literal(GuiWords.readable(line.text)), w - 35).size())
                  * 11
              + (line.key.isEmpty() ? 0 : 5);
    int top = y + 57, bottom = y + h - 28;
    maximum = Math.max(0, total - (bottom - top));
    scroll = Math.min(maximum, Math.max(0, scroll));
    int cy = top - scroll;
    headers.clear();
    for (Line line : lines) {
      var parts = font.split(Component.literal(GuiWords.readable(line.text)), w - 35);
      int rowHeight = Math.max(1, parts.size()) * 11 + (line.key.isEmpty() ? 0 : 5);
      if (!line.key.isEmpty() && cy + rowHeight > top && cy < bottom) {
        g.fill(
            x + 6,
            Math.max(top, cy - 2),
            x + w - 15,
            Math.min(bottom, cy + rowHeight - 2),
            0xffa5a5a5);
        headers.add(new Hit(line.key, Math.max(top, cy - 2), Math.min(bottom, cy + rowHeight - 2)));
      }
      for (var part : parts) {
        if (cy >= top && cy + 9 <= bottom) g.drawString(font, part, x + 12, cy, line.color, false);
        cy += 11;
      }
      if (parts.isEmpty()) cy += 11;
      if (!line.key.isEmpty()) cy += 5;
    }
    if (maximum > 0) {
      g.fill(x + w - 10, top, x + w - 6, bottom, 0xff777777);
      int thumb = top + (bottom - top - 18) * scroll / maximum;
      g.fill(x + w - 10, thumb, x + w - 6, thumb + 18, 0xffeeeeee);
    }
    g.drawString(
        font,
        "Live updates | Scroll | Click buildings to fold | ESC closes",
        x + 9,
        y + h - 17,
        MUTED,
        false);
    g.pose().popPose();
  }

  /** Returns true only for the close button. */
  public boolean click(double mx, double my, int screenWidth, int screenHeight) {
    int w = width(screenWidth),
        h = height(screenHeight),
        x = (screenWidth - w) / 2,
        y = (screenHeight - h) / 2;
    if (mx >= x + w - 26 && mx < x + w - 6 && my >= y + 5 && my < y + 25) return true;
    int bw = (w - 24) / 3;
    if (my >= y + 29 && my < y + 49 && mx >= x + 8 && mx < x + 8 + bw * 3) {
      tab = Math.min(2, (int) (mx - x - 8) / bw);
      scroll = 0;
    } else if (mx >= x + 6 && mx < x + w - 15)
      for (Hit hit : headers)
        if (my >= hit.top && my < hit.bottom) {
          if (!collapsed.add(hit.key)) collapsed.remove(hit.key);
          break;
        }
    return false;
  }

  public void scroll(double delta) {
    scroll = Math.max(0, Math.min(maximum, scroll - (int) Math.signum(delta) * 22));
  }

  public void key(int key) {
    if (key == 263 || key == 262 || key == 258) {
      tab = Math.floorMod(tab + (key == 263 ? -1 : 1), 3);
      scroll = 0;
    }
    if (key == 264 || key == 267) scroll(-1);
    if (key == 265 || key == 266) scroll(1);
    if (key == 268) scroll = 0;
    if (key == 269) scroll = maximum;
  }
}
