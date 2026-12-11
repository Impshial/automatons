package dev.automatons.client;

import dev.automatons.Automatons;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Automatons.ID, value = Dist.CLIENT)
public final class PedestalNotice {
  private static final Component TITLE = Component.translatable("automatons.pedestal.placed");
  private static final Component GUIDE = Component.translatable("automatons.pedestal.guide");
  private static final Component WORKSHOP = Component.translatable("automatons.pedestal.workshop");
  private static final int HOLD_MS = 5000, FADE_MS = 500;
  private static long expiresAt;

  static void show() {
    expiresAt = Util.getMillis() + HOLD_MS + FADE_MS;
  }

  static float opacity() {
    return Mth.clamp((expiresAt - Util.getMillis()) / (float) FADE_MS, 0f, 1f);
  }

  @SubscribeEvent
  public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
    expiresAt = 0;
  }

  @SubscribeEvent
  public static void render(RenderGuiEvent.Post event) {
    var mc = Minecraft.getInstance();
    int alpha = Math.round(opacity() * 255);
    if (alpha < 4 || mc.options.hideGui || mc.player == null) return;
    var gui = event.getGuiGraphics();
    var font = mc.font;
    float width = Math.max(font.width(TITLE) * 2, Math.max(font.width(GUIDE),font.width(WORKSHOP)));
    float scale = Math.min(2f, (gui.guiWidth() - 20) / width);
    int color = alpha << 24 | 0xFFFFFF;
    var pose = gui.pose();
    pose.pushPose();
    pose.translate(gui.guiWidth() / 2f, gui.guiHeight() / 2f, 0);
    pose.scale(scale, scale, 1);
    gui.drawCenteredString(font, GUIDE, 0, 5, color);
    gui.drawCenteredString(font, WORKSHOP, 0, 6 + font.lineHeight, color);
    pose.scale(2, 2, 1);
    gui.drawCenteredString(font, TITLE, 0, -font.lineHeight, color);
    pose.popPose();
  }
}
