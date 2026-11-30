package dev.automatons.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Minecraft's own panel texture and widgets, shared by every owned menu and dialog. */
public final class VanillaGui {
  private static final ResourceLocation PANEL =
      new ResourceLocation("textures/gui/demo_background.png");

  private VanillaGui() {}

  public static void panel(GuiGraphics g, int x, int y, int width, int height) {
    g.blitNineSliced(PANEL, x, y, width, height, 4, 248, 166, 0, 0);
  }

  public static void slot(GuiGraphics g, int x, int y) {
    g.fill(x - 1, y - 1, x + 17, y + 17, 0xffffffff);
    g.fill(x - 1, y - 1, x + 16, y + 16, 0xff373737);
    g.fill(x, y, x + 16, y + 16, 0xff8b8b8b);
  }

  public static void button(
      GuiGraphics g,
      int x,
      int y,
      int width,
      int height,
      String label,
      boolean enabled,
      boolean focused,
      int mouseX,
      int mouseY) {
    Button button =
        Button.builder(Component.literal(label), ignored -> {}).bounds(x, y, width, height).build();
    button.active = enabled;
    button.setFocused(focused);
    button.render(g, mouseX, mouseY, 0);
  }
}
