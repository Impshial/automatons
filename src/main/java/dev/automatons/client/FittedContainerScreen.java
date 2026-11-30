package dev.automatons.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** Preserve menu/slot coordinates while fitting complete controls into small GUI viewports. */
public abstract class FittedContainerScreen<T extends AbstractContainerMenu>
    extends AbstractContainerScreen<T> {
  private float fit = 1;
  public CharacterDesigner characterDesigner;
  protected void openDesigner(dev.automatons.WorkMenu menu) { characterDesigner=new CharacterDesigner(menu); }
  protected boolean designKey(int key) { return characterDesigner!=null && characterDesigner.key(key); }

  protected FittedContainerScreen(T menu, Inventory inventory, Component title) {
    super(menu, inventory, title);
  }

  protected int minimumViewportHeight() {
    return 250;
  }

  @Override
  protected void init() {
    int physicalWidth = minecraft.getWindow().getGuiScaledWidth(),
        physicalHeight = minecraft.getWindow().getGuiScaledHeight();
    fit =
        Math.min(
            1,
            Math.min(
                physicalWidth / (float) (Math.max(imageWidth, 360) + 12),
                physicalHeight / (float) (Math.max(imageHeight, minimumViewportHeight()) + 12)));
    width = (int) Math.ceil(physicalWidth / fit);
    height = (int) Math.ceil(physicalHeight / fit);
    super.init();
  }

  @Override
  public final void render(GuiGraphics g, int x, int y, float partial) {
    g.pose().pushPose();
    g.pose().scale(fit, fit, 1);
    if (characterDesigner==null || !characterDesigner.render(g,width,height,(int)(x/fit),(int)(y/fit),partial)) {
      characterDesigner=null;
      renderFitted(g, (int) (x / fit), (int) (y / fit), partial);
    }
    g.pose().popPose();
  }

  protected void renderFitted(GuiGraphics g, int x, int y, float partial) {
    super.render(g, x, y, partial);
  }

  @Override
  protected void renderTooltip(GuiGraphics g, int x, int y) {
    g.pose().pushPose();
    g.pose().scale(1 / fit, 1 / fit, 1);
    super.renderTooltip(g, Math.round(x * fit), Math.round(y * fit));
    g.pose().popPose();
  }

  @Override
  public void setTooltipForNextRenderPass(
      java.util.List<net.minecraft.util.FormattedCharSequence> lines,
      net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipPositioner positioner,
      boolean force) {
    // Screen renders deferred tooltips after our fitted pose has been restored.
    super.setTooltipForNextRenderPass(
        lines,
        fit < 1
            ? net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner.INSTANCE
            : positioner,
        force);
  }

  @Override
  public final boolean mouseClicked(double x, double y, int button) {
    if(characterDesigner!=null) return characterDesigner.click(x/fit,y/fit,button);
    return clickFitted(x / fit, y / fit, button);
  }

  protected boolean clickFitted(double x, double y, int button) {
    return super.mouseClicked(x, y, button);
  }

  @Override
  public final boolean mouseReleased(double x, double y, int button) {
    if(characterDesigner!=null) return characterDesigner.release();
    return releaseFitted(x / fit, y / fit, button);
  }

  protected boolean releaseFitted(double x, double y, int button) {
    return super.mouseReleased(x, y, button);
  }

  @Override
  public final boolean mouseDragged(double x, double y, int button, double dx, double dy) {
    if(characterDesigner!=null) return characterDesigner.drag(dx/fit);
    return dragFitted(x / fit, y / fit, button, dx / fit, dy / fit);
  }

  protected boolean dragFitted(double x, double y, int button, double dx, double dy) {
    return super.mouseDragged(x, y, button, dx, dy);
  }

  @Override
  public final boolean mouseScrolled(double x, double y, double amount) {
    if(characterDesigner!=null) return true;
    return scrollFitted(x / fit, y / fit, amount);
  }

  protected boolean scrollFitted(double x, double y, double amount) {
    return super.mouseScrolled(x, y, amount);
  }

  @Override
  public void mouseMoved(double x, double y) {
    super.mouseMoved(x / fit, y / fit);
  }

  @Override
  public int getGuiLeft() {
    return Math.round(leftPos * fit);
  }

  @Override
  public int getGuiTop() {
    return Math.round(topPos * fit);
  }

  @Override
  public int getXSize() {
    return Math.round(imageWidth * fit);
  }

  @Override
  public int getYSize() {
    return Math.round(imageHeight * fit);
  }
}
