package dev.automatons.client;

import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.util.Mth;

/** Read-only view of the current network snapshot. Selection survives updates by project key. */
final class NetworkBuildListsDialog {
  private final Supplier<ListTag> source;
  private String selectedBuild = "";
  private int projectScroll, projectFocus, buildScroll;
  private boolean missingOnly;

  NetworkBuildListsDialog(Supplier<ListTag> source) {
    this.source = source;
  }

  void open() {
    selectedBuild = "";
    projectScroll = buildScroll = 0;
    projectFocus = -1;
    missingOnly = false;
  }

  private ListTag projects() {
    return source.get();
  }

  private CompoundTag selected() {
    if (!selectedBuild.isEmpty()) {
      for (var value : projects()) {
        var row = (CompoundTag) value;
        if (selectedBuild.equals(row.getString("Key"))) return row;
      }
      selectedBuild = "";
    }
    return null;
  }

  void scroll(double delta) {
    var row = selected();
    int step = (int) Math.signum(delta);
    if (row == null) projectScroll = Mth.clamp(projectScroll - step, 0, Math.max(0, projects().size() - 5));
    else buildScroll = Mth.clamp(buildScroll - step, 0,
        Math.max(0, BuildListDialog.visible(row.getList("Rows", 10), missingOnly).size() - 6));
  }

  void render(GuiGraphics g, Font font, int width, int height, int mouseX, int mouseY) {
    int x = (width - 320) / 2, y = (height - 216) / 2;
    g.pose().pushPose();
    g.pose().translate(0, 0, 400);
    g.fill(0, 0, width, height, 0xa0000000);
    VanillaGui.panel(g, x, y, 320, 216);
    VanillaGui.button(g, x + 294, y + 4, 20, 20, "X", true, projectFocus == -1, mouseX, mouseY);
    var row = selected();
    if (row == null) {
      renderActiveBuilds(g, font, x, y);
    } else {
      g.drawString(font, font.plainSubstrByWidth(row.getString("Title") + " — Build List", 278),
          x + 9, y + 9, 0xff404040, false);
      if (row.getBoolean("Loaded")) {
        buildScroll = BuildListDialog.rows(g, font, x, y, row.getList("Rows", 10), buildScroll, missingOnly, mouseX, mouseY);
      } else {
        g.drawString(font, "Worksite unloaded", x + 12, y + 52, 0xff404040, false);
        g.drawString(font, "Material counts update when its chunks load.", x + 12, y + 69, 0xff404040, false);
      }
      g.drawString(font, "< Back", x + 9, y + 202, 0xff404040, false);
    }
    g.pose().popPose();
  }

  private void renderActiveBuilds(GuiGraphics g, Font font, int x, int y) {
    g.drawString(font, "Active Build Lists", x + 9, y + 9, 0xff404040, false);
    g.drawString(
        font, "Choose a project", x + 9, y + 31, 0xff404040, false);
    ListTag projects = projects();
    projectScroll = Math.min(projectScroll, Math.max(0, projects.size() - 5));
    if (projects.isEmpty())
      g.drawString(font, "No active construction projects", x + 12, y + 66, 0xff404040, false);
    for (int row = 0; row < 5 && row + projectScroll < projects.size(); row++) {
      var project = projects.getCompound(row + projectScroll);
      int ry = y + 49 + row * 29;
      VanillaGui.button(
          g, x + 7, ry, 302, 27, "", true, projectFocus == row + projectScroll, -1, -1);
      g.drawString(
          font,
          font.plainSubstrByWidth(
              project.getString("Title") + "  (" + project.getString("Location") + ")", 287),
          x + 12,
          ry + 3,
          0xffffffff,
          false);
      g.drawString(
          font,
          font.plainSubstrByWidth(project.getString("Status"), 287),
          x + 12,
          ry + 15,
          0xffffffff,
          false);
    }
    g.drawString(font, projects.size() > 5 ? "Scroll for more  |  ESC to close" : "ESC to close", x + 9, y + 202, 0xff404040, false);
  }

  boolean click(double mx, double my, int width, int height) {
    int x = (width - 320) / 2, y = (height - 216) / 2;
    if (mx >= x + 294 && mx < x + 320 && my >= y && my < y + 25) return true;
    var row = selected();
    if (row == null) {
      if (mx >= x + 7 && mx < x + 309 && my >= y + 49 && my < y + 194) {
        int index = (int) (my - y - 49) / 29 + projectScroll;
        if (index < projects().size()) {
          selectedBuild = projects().getCompound(index).getString("Key");
          buildScroll = 0;
        }
      }
    } else if (mx >= x + 9 && mx < x + 54 && my >= y + 198 && my < y + 216) {
      selectedBuild = "";
    } else if (row.getBoolean("Loaded") && BuildListDialog.filterHit(mx, my, x, y)) {
      missingOnly = !missingOnly;
      buildScroll = 0;
    }
    return false;
  }

  boolean key(int key, boolean close) {
    var row = selected();
    if (close) {
      if (row == null) return true;
      selectedBuild = "";
    } else if (row == null) {
      int count = projects().size();
      if (key == 258 || key == 264 || key == 265) {
        int step = key == 265 || key == 258 && Screen.hasShiftDown() ? -1 : 1;
        projectFocus = Math.floorMod(projectFocus + 1 + step, count + 1) - 1;
        if (projectFocus >= 0)
          projectScroll =
              Math.max(0, Math.min(Math.max(projectScroll, projectFocus - 4), projectFocus));
      }
      if (key == 257 || key == 335 || key == 32) {
        if (projectFocus < 0) return true;
        else if (projectFocus < count) {
          selectedBuild = projects().getCompound(projectFocus).getString("Key");
          buildScroll = 0;
        }
      }
      return false;
    }
    if (key == 264 || key == 267) scroll(-1);
    if (key == 265 || key == 266) scroll(1);
    return false;
  }
}
