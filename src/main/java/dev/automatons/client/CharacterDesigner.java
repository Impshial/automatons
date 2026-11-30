package dev.automatons.client;

import com.mojang.math.Axis;
import dev.automatons.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;

/** Shared modal draft editor; the containing server menu remains open and owns its lease. */
public final class CharacterDesigner {
  private final WorkMenu menu;
  private final RandomSource random =
      RandomSource.create(java.util.UUID.randomUUID().getLeastSignificantBits());
  private UUID token;
  private CompoundTag draft, wardrobe;
  private Lumberton preview;
  private int tab, age, job, left, top;
  private float rotation = 25;
  private boolean closed, saving, dragging;
  private final List<Control> controls = new ArrayList<>();

  private record Control(int x, int y, int width, String text, Runnable click) {}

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

  private void control(int x, int y, int w, String label, Runnable action) {
    controls.add(new Control(left + x, top + y, w, label, action));
  }

  private static String label(String id) {
    StringBuilder b = new StringBuilder();
    for (String word : id.split("_")) {
      if (!b.isEmpty()) b.append(' ');
      b.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
    }
    return b.toString();
  }

  private void number(int row, String title, String key, List<String> choices, int start) {
    int current = WorkerAppearance.value(draft, key);
    control(
        170,
        52 + row * 23,
        178,
        title + ": " + choices.get(Math.max(0, Math.min(choices.size() - 1, current - start))),
        () -> draft.putInt(key, start + Math.floorMod(current - start + 1, choices.size())));
  }

  private void fields() {
    if (job == 0) {
      if (tab == 0) {
        control(
            170,
            52,
            178,
            "Wood: " + label(draft.getString("Wood")),
            () ->
                draft.putString(
                    "Wood",
                    WorkerAppearance.WOODS.get(
                        (WorkerAppearance.WOODS.indexOf(draft.getString("Wood")) + 1)
                            % WorkerAppearance.WOODS.size())));
        number(1, "Silhouette", "Silhouette", WorkerAppearance.SILHOUETTES, 0);
        number(2, "Build", "Build", WorkerAppearance.BUILDS, 0);
        number(3, "Height", "Height", WorkerAppearance.HEIGHTS, 0);
      } else {
        number(0, "Shape", "EyeShape", WorkerAppearance.EYES, 0);
        number(1, "Color", "EyeColor", WorkerAppearance.COLORS, 0);
        number(2, "Opening", "EyeHeight", List.of("1 pixel", "2 pixels", "3 pixels"), 1);
        number(3, "Vertical position", "EyeY", List.of("High", "Low"), 2);
        number(4, "Spacing", "EyeSpacing", List.of("1 pixel", "2 pixels", "3 pixels"), 1);
      }
    } else if (tab == 0) {
      var p = WorkerOutfits.profession(job);
      int row = 0;
      for (var g : p.garments()) {
        String value = wardrobe.getCompound(p.id()).getString(g.id());
        control(
            170,
            52 + row++ * 23,
            178,
            label(g.id()) + ": " + label(value),
            () -> {
              var c = wardrobe.getCompound(p.id());
              c.putString(
                  g.id(), g.colors().get((g.colors().indexOf(value) + 1) % g.colors().size()));
              wardrobe.put(p.id(), c);
            });
      }
    } else {
      number(0, "Eyewear", "Glasses", WorkerAppearance.GLASSES, 0);
      number(1, "Flower", "Flower", WorkerAppearance.FLOWERS, 0);
    }
  }

  public boolean render(
      GuiGraphics g, int width, int height, int mouseX, int mouseY, float partial) {
    if (closed) return false;
    var mc = Minecraft.getInstance();
    left = (width - 360) / 2;
    top = (height - 250) / 2;
    g.fill(0, 0, width, height, 0xc0101018);
    g.fill(left - 2, top - 2, left + 362, top + 252, 0xffeeeeee);
    g.fill(left, top, left + 360, top + 250, 0xffc6c6c6);
    g.drawString(mc.font, "Design Appearance", left + 10, top + 10, 0x292929, false);
    if (token == null) {
      if (!menu.snapshot.hasUUID("DesignSession")) {
        g.drawString(mc.font, "Opening designer…", left + 12, top + 40, 0x292929, false);
        if (++age > 240) cancel();
        return true;
      }
      token = menu.snapshot.getUUID("DesignSession");
      draft = menu.snapshot.getCompound("DesignAppearance").copy();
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
    controls.clear();
    control(170, 28, 86, job == 0 ? "Body" : "Uniform", () -> tab = 0);
    control(262, 28, 86, job == 0 ? "Eyes" : "Accessories", () -> tab = 1);
    control(
        12,
        190,
        78,
        "Randomize",
        () -> {
          if (job == 0) WorkerAppearance.randomBody(draft, random);
          else {
            WorkerAppearance.randomAccessories(draft, random);
            WorkerAppearance.randomWardrobe(wardrobe, job, random);
          }
        });
    if (job == 0) control(94, 190, 62, "Reset", () -> WorkerAppearance.reset(draft));
    control(12, 166, 68, "Blink", () -> preview.tickCount = -preview.getId() * 17);
    control(84, 166, 72, "Turn", () -> rotation += 45);
    control(170, 220, 86, "Cancel", this::cancel);
    control(
        262,
        220,
        86,
        saving ? "Saving…" : "Save",
        () -> {
          if (!saving) {
            saving = true;
            Network.CHANNEL.sendToServer(
                new AppearanceActions.Save(menu.containerId, token, draft.copy(), wardrobe.copy()));
          }
        });
    fields();
    var visual=draft.copy();
    if(job==0 && tab==1)visual.putInt("Glasses",0);
    preview.appearance(visual);
    preview.previewOutfits(wardrobe);
    if (++age % 3 == 0) preview.tickCount++;
    g.fill(left + 12, top + 28, left + 156, top + 160, 0xff92999b);
    var q = Axis.ZP.rotationDegrees(180).mul(Axis.YP.rotationDegrees(rotation));
    InventoryScreen.renderEntityInInventory(g, left + 84, top + 150, 64, q, null, preview);
    g.drawString(
        mc.font,
        job == 0 ? "Pending assembly" : WorkerJob.name(job),
        left + 12,
        top + 211,
        0x292929,
        false);
    for (var c : controls) {
      boolean hover = mouseX >= c.x && mouseX < c.x + c.width && mouseY >= c.y && mouseY < c.y + 19;
      g.fill(c.x, c.y, c.x + c.width, c.y + 19, 0xff363636);
      g.fill(c.x + 1, c.y + 1, c.x + c.width - 1, c.y + 18, hover ? 0xff9094a1 : 0xff777777);
      g.fill(c.x + 1, c.y + 1, c.x + c.width - 1, c.y + 2, 0xffbcbcbc);
      g.drawCenteredString(
          mc.font,
          mc.font.plainSubstrByWidth(c.text, c.width - 6),
          c.x + c.width / 2,
          c.y + 5,
          0xffffff);
    }
    if(job==0 && tab==0) {
      var texture=new net.minecraft.resources.ResourceLocation("minecraft","textures/block/"+draft.getString("Wood")+"_planks.png");
      g.blit(texture,left+173,top+55,0,0,12,12,12,12);
    } else if(job==0 && tab==1) {
      int color=WorkerAppearance.RGB[WorkerAppearance.value(draft,"EyeColor")];
      g.fill(left+173,top+79,left+181,top+89,0xff000000|color);
    }
    if (job > 0 && tab == 0) {
      var p = WorkerOutfits.profession(job);
      int row = 0;
      for (var garment : p.garments()) {
        int color = WorkerOutfits.color(wardrobe.getCompound(p.id()).getString(garment.id()));
        g.fill(
            left + 172, top + 56 + row * 23, left + 178, top + 66 + row * 23, 0xff000000 | color);
        row++;
      }
    }
    if(job==0 && tab==1 && draft.getInt("Glasses")==1)
      g.drawString(mc.font,"Eyewear hidden in preview",left+170,top+177,0x292929,false);
    String feedback = menu.snapshot.getString("Feedback");
    if (!feedback.isEmpty()) {
      saving = false;
      g.drawString(
          mc.font,
          mc.font.plainSubstrByWidth(feedback, 178),
          left + 170,
          top + 198,
          0x8c2626,
          false);
    }
    return true;
  }

  CompoundTag reviewDraft() {
    return draft.copy();
  }

  void reviewClick(String text) {
    var c =
        controls.stream()
            .filter(v -> v.text.equals(text) || v.text.startsWith(text + ":"))
            .findFirst()
            .orElseThrow();
    click(c.x + 3, c.y + 3, 0);
  }

  public boolean click(double x, double y, int button) {
    if (button != 0) return true;
    for (var c : controls)
      if (x >= c.x && x < c.x + c.width && y >= c.y && y < c.y + 19) {
        c.click.run();
        return true;
      }
    dragging = x >= left + 12 && x < left + 156 && y >= top + 28 && y < top + 160;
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
