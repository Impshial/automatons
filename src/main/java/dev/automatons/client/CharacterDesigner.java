package dev.automatons.client;

import com.mojang.math.Axis;
import dev.automatons.*;
import java.util.*;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;

/** Modal drafts share the actual worker renderer and the containing server menu's edit lease. */
public final class CharacterDesigner {
  private final WorkMenu menu;
  private final RandomSource random =
      RandomSource.create(UUID.randomUUID().getLeastSignificantBits());
  private UUID token;
  private CompoundTag draft, original, wardrobe;
  private Lumberton preview;
  private int tab, age, job, left, top, renderedFrames;
  private float rotation = 25;
  private boolean closed, saving, dragging;
  private final List<Control> controls = new ArrayList<>();

  private record Control(
      int x, int y, int width, String text, boolean enabled, boolean cycle, IntConsumer action) {}

  public CharacterDesigner(WorkMenu m) {
    menu = m;
    action("design_begin");
  }

  private void action(String kind) {
    Network.CHANNEL.sendToServer(new WorkActions.Action(menu.containerId, kind, ""));
  }

  public void cancel() {
    if (!closed) action("design_cancel");
    closed = true;
  }

  private void control(int x, int y, int w, String text, Runnable action) {
    controls.add(new Control(left + x, top + y, w, text, true, false, d -> action.run()));
  }

  private void list(int row, String text, boolean enabled, IntConsumer action) {
    controls.add(new Control(left + 170, top + 74 + row * 23, 178, text, enabled, true, action));
  }

  private static String label(String id) {
    StringBuilder b = new StringBuilder();
    for (String word : id.replace("dye_", "").split("_")) {
      if (word.isEmpty()) continue;
      if (!b.isEmpty()) b.append(' ');
      b.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
    }
    return b.toString();
  }

  private void number(int row, String title, String key, List<String> choices, int start) {
    int value = WorkerAppearance.value(draft, key);
    list(
        row,
        title + ": " + choices.get(Math.max(0, Math.min(choices.size() - 1, value - start))),
        true,
        d ->
            draft.putInt(
                key,
                start
                    + Math.floorMod(
                        WorkerAppearance.value(draft, key) - start + d, choices.size())));
  }

  private void dye(int row, String title, String key, String fallback) {
    String value = draft.contains(key) ? draft.getString(key) : fallback;
    list(
        row,
        title + ": " + label(value),
        true,
        d ->
            draft.putString(
                key,
                cycle(WorkerDyes.IDS, draft.contains(key) ? draft.getString(key) : fallback, d)));
  }

  private static String cycle(List<String> choices, String value, int direction) {
    int index = choices.indexOf(value);
    if (index < 0) return choices.get(direction > 0 ? 0 : choices.size() - 1);
    return choices.get(Math.floorMod(index + direction, choices.size()));
  }

  private void fields() {
    if (job == 0 && tab == 0) {
      list(
          0,
          "Wood: " + label(draft.getString("Wood")),
          true,
          d -> draft.putString("Wood", cycle(WorkerAppearance.WOODS, draft.getString("Wood"), d)));
      number(1, "Silhouette", "Silhouette", WorkerAppearance.SILHOUETTES, 0);
      number(2, "Build", "Build", WorkerAppearance.BUILDS, 0);
      number(3, "Height", "Height", WorkerAppearance.HEIGHTS, 0);
    } else if (job == 0) {
      number(0, "Shape", "EyeShape", WorkerAppearance.EYES, 0);
      dye(
          1,
          "Color",
          "EyeDye",
          WorkerAppearance.COLORS.get(WorkerAppearance.value(draft, "EyeColor")));
      if (EyeArtwork.fixed(WorkerAppearance.value(draft, "EyeShape")))
        list(2, "Opening: Fixed", false, d -> {});
      else number(2, "Opening", "EyeHeight", List.of("1 pixel", "2 pixels", "3 pixels"), 1);
      number(3, "Vertical position", "EyeY", List.of("High", "Low"), 2);
      number(4, "Spacing", "EyeSpacing", List.of("1 pixel", "2 pixels", "3 pixels"), 1);
    } else if (tab == 0) {
      var p = WorkerOutfits.profession(job);
      int row = 0;
      for (var garment : p.garments()) {
        String value = wardrobe.getCompound(p.id()).getString(garment.id());
        list(
            row++,
            label(garment.id()) + ": " + label(value),
            true,
            d -> {
              var colors = wardrobe.getCompound(p.id());
              colors.putString(
                  garment.id(), cycle(WorkerDyes.IDS, colors.getString(garment.id()), d));
              wardrobe.put(p.id(), colors);
            });
      }
    } else {
      number(0, "Eyewear", "Glasses", WorkerAppearance.GLASSES, 0);
      dye(1, "Eyewear color", "GlassesDye", "Black");
      number(2, "Flower", "Flower", WorkerAppearance.FLOWERS, 0);
      dye(3, "Flower color", "FlowerDye", draft.getInt("Flower") == 2 ? "Red" : "White");
    }
  }

  private static void panel(GuiGraphics g, int x, int y, int w, int h) {
    g.fill(x + 2, y, x + w - 2, y + h, 0xff161616);
    g.fill(x, y + 2, x + w, y + h - 2, 0xff161616);
    g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0xff555555);
    g.fill(x + 2, y + 2, x + w - 3, y + 4, 0xffffffff);
    g.fill(x + 2, y + 4, x + 4, y + h - 3, 0xffffffff);
    g.fill(x + 4, y + 4, x + w - 4, y + h - 4, 0xffc6c6c6);
  }

  public boolean render(
      GuiGraphics g, int width, int height, int mouseX, int mouseY, float partial) {
    renderedFrames++;
    if (closed) return false;
    var mc = Minecraft.getInstance();
    left = (width - 360) / 2;
    top = (height - 280) / 2;
    g.fill(0, 0, width, height, 0xc0101018);
    panel(g, left - 2, top - 2, 364, 284);
    if (token == null) {
      if (!menu.snapshot.hasUUID("DesignSession")) {
        g.drawString(mc.font, "Opening designer…", left + 12, top + 40, 0x292929, false);
        if (++age > 240) cancel();
        return true;
      }
      token = menu.snapshot.getUUID("DesignSession");
      draft = menu.snapshot.getCompound("DesignAppearance").copy();
      original = menu.snapshot.getCompound("DesignOriginal").copy();
      wardrobe = menu.snapshot.getCompound("DesignOutfits").copy();
      job = menu.snapshot.getInt("DesignJob");
      if (!draft.contains("Glasses")) draft.putInt("Glasses", 0);
      if (!draft.contains("Flower")) draft.putInt("Flower", 0);
      preview = Automatons.LUMBERTON.get().create(mc.level);
      preview.setNoAi(true);
      preview.setJob(job);
      preview.showNames(false);
      preview.operating(WorkerEnergy.CAPACITY);
      preview.yBodyRot = 180;
      preview.yHeadRot = 180;
    } else if (!menu.snapshot.hasUUID("DesignSession")
        || !token.equals(menu.snapshot.getUUID("DesignSession"))) {
      closed = true;
      return false;
    }
    g.drawString(
        mc.font,
        mc.font.plainSubstrByWidth(menu.snapshot.getString("DesignName"), 336),
        left + 12,
        top + 9,
        0x292929,
        false);
    g.drawString(
        mc.font,
        job == 0 ? "Physical Appearance" : "Clothing and Accessories",
        left + 12,
        top + 22,
        0x292929,
        false);
    if (job > 0) g.drawString(mc.font, WorkerJob.name(job), left + 12, top + 35, 0x444444, false);
    controls.clear();
    control(170, 50, 86, job == 0 ? "Body" : "Uniform", () -> tab = 0);
    control(262, 50, 86, job == 0 ? "Eyes" : "Accessories", () -> tab = 1);
    control(
        12,
        214,
        78,
        "Randomize",
        () -> {
          if (job == 0) WorkerAppearance.randomBody(draft, random);
          else {
            WorkerAppearance.randomAccessories(draft, random);
            WorkerAppearance.randomWardrobe(wardrobe, job, random);
          }
        });
    if (job == 0) control(94, 214, 62, "Reset", () -> draft = original.copy());
    control(12, 190, 144, "Blink", () -> preview.tickCount = -preview.getId() * 17);
    control(170, 248, 86, "Cancel", this::cancel);
    controls.add(
        new Control(
            left + 262,
            top + 248,
            86,
            saving ? "Saving…" : "Save",
            !saving,
            false,
            d -> {
              saving = true;
              Network.CHANNEL.sendToServer(
                  new AppearanceActions.Save(
                      menu.containerId, token, draft.copy(), wardrobe.copy()));
            }));
    fields();
    var visual = draft.copy();
    if (job == 0) {
      visual.putInt("Glasses", 0);
      visual.putInt("Flower", 0);
    }
    preview.appearance(visual);
    preview.previewOutfits(wardrobe);
    if (++age % 3 == 0) preview.tickCount++;
    g.fill(left + 12, top + 50, left + 156, top + 184, 0xff92999b);
    var q = Axis.ZP.rotationDegrees(180).mul(Axis.YP.rotationDegrees(rotation));
    InventoryScreen.renderEntityInInventory(g, left + 84, top + 174, 64, q, null, preview);
    for (var c : controls) {
      boolean hover =
          c.enabled
              && mouseX >= c.x
              && mouseX < c.x + c.width
              && mouseY >= c.y
              && mouseY < c.y + 19;
      g.fill(c.x + 1, c.y, c.x + c.width - 1, c.y + 19, 0xff242424);
      g.fill(c.x, c.y + 1, c.x + c.width, c.y + 18, 0xff242424);
      g.fill(
          c.x + 1,
          c.y + 1,
          c.x + c.width - 1,
          c.y + 18,
          !c.enabled ? 0xff505050 : hover ? 0xff9094a1 : 0xff777777);
      if (c.enabled) {
        g.fill(c.x + 2, c.y + 1, c.x + c.width - 2, c.y + 2, 0xffbcbcbc);
        g.fill(c.x + 1, c.y + 2, c.x + 2, c.y + 17, 0xffbcbcbc);
        g.fill(c.x + 2, c.y + 17, c.x + c.width - 1, c.y + 18, 0xff484848);
      }
      g.drawCenteredString(
          mc.font,
          mc.font.plainSubstrByWidth(c.text, c.width - 6),
          c.x + c.width / 2,
          c.y + 5,
          c.enabled ? 0xffffff : 0xa0a0a0);
    }
    if (job == 0 && tab == 0) {
      var texture =
          new net.minecraft.resources.ResourceLocation(
              "minecraft", "textures/block/" + draft.getString("Wood") + "_planks.png");
      g.blit(texture, left + 173, top + 77, 0, 0, 12, 12, 12, 12);
    } else if (job == 0)
      g.fill(left + 173, top + 101, left + 181, top + 111, 0xff000000 | WorkerDyes.eyes(draft));
    if (job > 0 && tab == 0) {
      var p = WorkerOutfits.profession(job);
      int row = 0;
      for (var garment : p.garments()) {
        int color = WorkerOutfits.color(wardrobe.getCompound(p.id()).getString(garment.id()));
        g.fill(
            left + 172, top + 78 + row * 23, left + 178, top + 88 + row * 23, 0xff000000 | color);
        row++;
      }
    }
    String feedback = menu.snapshot.getString("Feedback");
    if (!feedback.isEmpty()) {
      saving = false;
      g.drawString(
          mc.font,
          mc.font.plainSubstrByWidth(feedback, 178),
          left + 170,
          top + 231,
          0x8c2626,
          false);
    }
    return true;
  }

  int reviewFrames() {
    return renderedFrames;
  }

  CompoundTag reviewDraft() {
    return draft.copy();
  }

  void reviewClick(String text) {
    reviewClick(text, 0);
  }

  void reviewClick(String text, int button) {
    var c =
        controls.stream()
            .filter(v -> v.text.equals(text) || v.text.startsWith(text + ":"))
            .findFirst()
            .orElseThrow();
    click(c.x + 3, c.y + 3, button);
  }

  public boolean click(double x, double y, int button) {
    if (button != 0 && button != 1) return true;
    for (var c : controls)
      if (x >= c.x && x < c.x + c.width && y >= c.y && y < c.y + 19) {
        if (c.enabled && (button == 0 || c.cycle)) {
          c.action.accept(button == 0 ? 1 : -1);
          Minecraft.getInstance()
              .getSoundManager()
              .play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1));
        }
        return true;
      }
    dragging = button == 0 && x >= left + 12 && x < left + 156 && y >= top + 50 && y < top + 184;
    return true;
  }

  public boolean drag(double dx) {
    if (dragging) rotation += (float) dx * 1.5f;
    return true;
  }

  public boolean release() {
    dragging = false;
    return true;
  }

  public boolean key(int key) {
    if (key == 256) cancel();
    if (key == 263) rotation -= 10;
    if (key == 262) rotation += 10;
    return true;
  }
}
