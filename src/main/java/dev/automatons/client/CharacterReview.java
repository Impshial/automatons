package dev.automatons.client;

import com.mojang.math.Axis;
import dev.automatons.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.network.NetworkHooks;

/**
 * Opt-in disposable-world review of actual server menus, drafts, pickup and the common renderer.
 */
public final class CharacterReview {
  private static int ticks, lastFrame;
  private static CharacterDesigner lastDesigner;
  private static final BlockPos AT = new BlockPos(100, 64, 100);
  private static UUID worker;
  private static CompoundTag savedDraft, initial;
  private static String originalName;
  private static final boolean RELOAD = Boolean.getBoolean("automatons.characterReload");

  private static java.io.File recordFile() {
    return new java.io.File(Minecraft.getInstance().gameDirectory, "character-original.dat");
  }

  private static void writeRecord() throws Exception {
    var n = new CompoundTag();
    n.put("Initial", initial);
    n.put("Edited", savedDraft);
    n.putString("Name", originalName);
    net.minecraft.nbt.NbtIo.writeCompressed(n, recordFile());
  }

  private static void openPedestal(ServerPlayer p) {
    var site = (Station) p.serverLevel().getBlockEntity(AT);
    NetworkHooks.openScreen(
        p,
        site,
        b -> {
          b.writeBoolean(false);
          b.writeBlockPos(AT);
        });
  }

  private static volatile String failure;

  private static void server(java.util.function.Consumer<ServerPlayer> action) {
    var mc = Minecraft.getInstance();
    mc.getSingleplayerServer()
        .execute(
            () -> {
              try {
                action.accept(
                    mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()));
              } catch (Throwable e) {
                failure = e.toString();
                e.printStackTrace();
              }
            });
  }

  private static void check(boolean b, String text) {
    if (!b) throw new IllegalStateException(text);
  }

  private static void shot(String label) {
    var mc = Minecraft.getInstance();
    Screenshot.grab(
        mc.gameDirectory, "automatons-0161-" + label + ".png", mc.getMainRenderTarget(), c -> {});
    System.out.println("DESIGNER_IMAGE " + label);
  }

  private static FittedContainerScreen<?> screen() {
    return (FittedContainerScreen<?>) Minecraft.getInstance().screen;
  }

  private static CharacterDesigner designer() {
    return screen().characterDesigner;
  }

  public static void tick() {
    var mc = Minecraft.getInstance();
    // Client catch-up ticks may arrive together without a draw between them.
    // Do not drive a new control until the previously selected tab was rendered.
    if (mc.screen instanceof FittedContainerScreen<?> screen && screen.characterDesigner != null) {
      var editor = screen.characterDesigner;
      if (editor == lastDesigner && editor.reviewFrames() == lastFrame) return;
      lastDesigner = editor;
      lastFrame = editor.reviewFrames();
    }
    int t = ++ticks;
    try {
      if (failure != null) throw new IllegalStateException(failure);
      if (t == 1) {
        mc.options.guiScale().set(2);
        mc.resizeDisplay();
        if (RELOAD) {
          var n = net.minecraft.nbt.NbtIo.readCompressed(recordFile());
          initial = n.getCompound("Initial");
          savedDraft = n.getCompound("Edited");
          originalName = n.getString("Name");
          server(
              p -> {
                p.closeContainer();
                p.teleportTo(p.serverLevel(), 101.5, 64, 102.5, 180, 0);
                var site = (Station) p.serverLevel().getBlockEntity(AT);
                site.pendingAppearance.refresh(site);
                check(
                    site.pendingAppearance.appearance().equals(savedDraft),
                    "World reload changed saved draft");
                check(
                    site.pendingAppearance.original().equals(initial),
                    "World reload changed crafted original");
                check(
                    site.pendingAppearance.name().equals(originalName),
                    "World reload changed pending name");
                openPedestal(p);
              });
        } else
          server(
              p -> {
                p.closeContainer();
                p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                p.serverLevel().setDayTime(6000);
                p.serverLevel().setWeatherParameters(6000, 0, false, false);
                for (var pos : BlockPos.betweenClosed(AT.offset(-4, -1, -4), AT.offset(6, 4, 6)))
                  p.serverLevel()
                      .setBlock(
                          pos,
                          pos.getY() == 63
                              ? Blocks.STONE.defaultBlockState()
                              : Blocks.AIR.defaultBlockState(),
                          2);
                p.serverLevel().setBlock(AT, Automatons.PEDESTAL.get().defaultBlockState(), 3);
                var site = (Station) p.serverLevel().getBlockEntity(AT);
                site.owner = p.getUUID();
                Item[] parts = {
                  Automatons.HEAD.get(),
                  Automatons.ARM.get(),
                  Automatons.BODY.get(),
                  Automatons.ARM.get(),
                  Automatons.LEG.get(),
                  Automatons.LEG.get()
                };
                for (int i = 0; i < 6; i++)
                  site.inventory.setStackInSlot(i, new ItemStack(parts[i]));
                p.teleportTo(p.serverLevel(), 101.5, 64, 102.5, 180, 0);
                openPedestal(p);
              });
      }
      if (t == 45) {
        var m = (WorkMenu) mc.player.containerMenu;
        var pending = m.getSlot(6).getItem().getOrCreateTag().getCompound("Automaton");
        if (!RELOAD) {
          initial = pending.getCompound("Appearance").copy();
          originalName = WorkerNames.recordName(pending);
          check(
              initial.getInt("Silhouette") == 0 && !originalName.isBlank(),
              "Crafted name/Neutral missing");
          System.out.println("DESIGNER_ORIGINAL " + originalName + " " + initial);
        }
        check(WorkerNames.recordName(pending).equals(originalName), "Result name differs");
        shot(RELOAD ? "reloaded-result" : "crafted-result");
        screen().openDesigner(m);
      }
      if (!RELOAD) {
        if (t == 70) {
          check(designer().reviewDraft().equals(initial), "Original preview differs");
          shot("physical-original");
          designer().reviewClick("Randomize");
        }
        if (t == 85) {
          savedDraft = designer().reviewDraft();
          check(!savedDraft.equals(initial), "Randomize unchanged");
          designer().reviewClick("Save");
        }
        if (t == 110) screen().openDesigner((WorkMenu) mc.player.containerMenu);
        if (t == 135) {
          check(designer().reviewDraft().equals(savedDraft), "Reopen changed saved appearance");
          designer().reviewClick("Reset");
        }
        if (t == 150) {
          check(designer().reviewDraft().equals(initial), "Reset failed full comparison");
          shot("reset-all-fields");
          designer().reviewClick("Cancel");
        }
        if (t == 175) screen().openDesigner((WorkMenu) mc.player.containerMenu);
        if (t == 200) {
          check(designer().reviewDraft().equals(savedDraft), "Cancel committed Reset");
          designer().reviewClick("Cancel");
          writeRecord();
        }
        if (t == 220) server(p -> p.closeContainer());
        if (t == 240) {
          System.out.println("CHARACTER_DESIGNER_REVIEW_COMPLETE initial-save-reset-cancel");
          mc.stop();
        }
        return;
      }
      if (t == 70) {
        check(designer().reviewDraft().equals(savedDraft), "Reloaded dialog differs");
        designer().reviewClick("Reset");
      }
      if (t == 85) {
        check(designer().reviewDraft().equals(initial), "Reloaded Reset differs");
        designer().reviewClick("Save");
      }
      if (t == 110) screen().openDesigner((WorkMenu) mc.player.containerMenu);
      if (t == 135) {
        check(designer().reviewDraft().equals(initial), "Reset Save differs");
        designer().reviewClick("Eyes");
      }
      // Drive the actual list controls in both directions; each click gets its next render.
      if (t >= 145 && t < 165 && t % 2 == 1 && designer().reviewDraft().getInt("EyeShape") != 1)
        designer().reviewClick("Shape");
      if (t >= 136 && t < 170 && !designer().reviewDraft().getString("EyeDye").equals("dye_purple"))
        designer().reviewClick("Color");
      if (t == 170) check(designer().reviewDraft().getInt("EyeShape") == 1, "Round missing");
      if (t == 175) designer().reviewClick("Opening");
      if (t == 180) shot("round-opening-" + designer().reviewDraft().getInt("EyeHeight"));
      if (t == 185) designer().reviewClick("Opening");
      if (t == 190) shot("round-opening-" + designer().reviewDraft().getInt("EyeHeight"));
      if (t == 195) designer().reviewClick("Opening");
      if (t == 200) {
        shot("round-opening-" + designer().reviewDraft().getInt("EyeHeight"));
        savedDraft = designer().reviewDraft();
      }
      if (t == 205) designer().reviewClick("Shape"); // Slit
      if (t >= 215 && t <= 295 && (t - 215) % 20 == 0) designer().reviewClick("Shape");
      if (t >= 220 && t <= 300 && (t - 220) % 20 == 0) {
        var before = designer().reviewDraft();
        check(EyeArtwork.fixed(before.getInt("EyeShape")), "Fixed style missing");
        designer().reviewClick("Opening", 0);
        designer().reviewClick("Opening", 1);
        check(before.equals(designer().reviewDraft()), "Disabled opening changed draft");
        shot("fixed-" + WorkerAppearance.EYES.get(before.getInt("EyeShape")).replace(' ', '-'));
      }
      if (t >= 310 && t <= 360 && (t - 310) % 10 == 0) designer().reviewClick("Shape", 1);
      if (t == 380) {
        check(designer().reviewDraft().getInt("EyeShape") == 1, "Reverse cycle failed");
        check(
            designer().reviewDraft().getInt("EyeHeight") == savedDraft.getInt("EyeHeight"),
            "Fixed styles lost adjustable opening");
        savedDraft = designer().reviewDraft();
        designer().reviewClick("Blink");
      }
      if (t == 385) shot("blink");
      if (t == 390) designer().reviewClick("Save");
      if (t == 415)
        server(
            p -> {
              var m = (WorkMenu) p.containerMenu;
              m.clicked(6, 0, ClickType.PICKUP, p);
              var n = m.getCarried().getOrCreateTag().getCompound("Automaton");
              check(
                  n.getCompound("Appearance").equals(savedDraft),
                  "Collected appearance differs from preview");
              check(n.getCompound("OriginalAppearance").equals(initial), "Collected original lost");
              check(WorkerNames.recordName(n).equals(originalName), "Collected name changed");
              var w = Automatons.LUMBERTON.get().create(p.level());
              WorkerIdentity.apply(w, n);
              w.moveTo(103.5, 64, 101.5);
              w.deploying = true;
              p.serverLevel().addFreshEntity(w);
              w.deploying = false;
              WorkerIdentity.update(w, "Deployed");
              worker = w.getUUID();
              m.setCarried(ItemStack.EMPTY);
              p.closeContainer();
              w.setJob(4);
              w.authorized = false;
              w.mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
            });
      if (t == 445) screen().openDesigner((WorkMenu) mc.player.containerMenu);
      if (t == 470) {
        shot("clothing");
        designer().reviewClick("Randomize");
        designer().reviewClick("Accessories");
      }
      if (t == 480) {
        designer().reviewClick("Eyewear color", 1);
        designer().reviewClick("Flower color", 1);
      }
      if (t == 490) {
        shot("accessories");
        designer().reviewClick("Save");
      }
      if (t == 510)
        server(
            p -> {
              var w = (Lumberton) p.serverLevel().getEntity(worker);
              check(
                  w.designerMenu == null && !w.isNoAi() && !w.authorized,
                  "Dialog did not restore independent pause");
              check(w.originalAppearance().equals(initial), "Wardrobe changed crafted original");
              for (String key : WorkerAppearance.BODY)
                check(
                    Objects.equals(savedDraft.get(key), w.appearance().get(key)),
                    "Clothes changed body");
              p.closeContainer();
            });
      if (t == 535) mc.setScreen(new Sheet(0, 0));
      if (t == 550) shot("bare-frame-bands");
      if (t == 560) mc.setScreen(new Sheet(4, 25));
      if (t == 575) shot("buildington-bands");
      if (t == 590) {
        System.out.println("CHARACTER_DESIGNER_REVIEW_COMPLETE world-reload-eyes-pickup-clothing");
        mc.stop();
      }
    } catch (Throwable e) {
      e.printStackTrace();
      System.out.println("CHARACTER_DESIGNER_REVIEW_FAILED " + e);
      mc.stop();
    }
  }

  static final class Sheet extends Screen {
    final List<Lumberton> workers = new ArrayList<>();
    final List<String> labels = new ArrayList<>();
    final float yaw;
    final int mode;

    Sheet(int mode, float yaw) {
      super(Component.literal("Character shapes"));
      this.yaw = yaw;
      this.mode = mode;
      var mc = Minecraft.getInstance();
      int count = mode < 0 ? 13 : mode == 4 || mode >= 40 ? 2 : 5;
      for (int i = 0; i < count; i++) {
        int job = mode < 0 ? i == 12 ? 14 : i + 1 : mode >= 40 ? 4 : mode;
        var w =
            new Lumberton(Automatons.LUMBERTON.get(), mc.level) {
              @Override
              public BlockPos chopTarget() {
                return mode == 40 ? BlockPos.ZERO : null;
              }
            };
        w.setJob(job);
        w.showNames(false);
        w.setNoAi(true);
        w.operating(200000);
        var n = WorkerAppearance.initial(10);
        WorkerAppearance.defaultProportions(n);
        n.putString(
            "Wood",
            mode < 0 ? WorkerAppearance.WOODS.get(i % 11) : i % 2 == 0 ? "birch" : "dark_oak");
        n.putInt("Glasses", 0);
        n.putInt("Flower", mode < 0 ? 1 : 0);
        n.putInt("EyeColor", 0);
        n.putInt("EyeShape", 0);
        n.putInt("EyeHeight", 3);
        n.putInt("EyeY", 2);
        n.putInt("EyeSpacing", 1);
        n.putInt("Silhouette", mode == 4 || mode >= 40 ? 0 : mode < 0 ? i % 3 : Math.min(i, 2));
        n.putInt(
            "Build",
            mode == 4 || mode >= 40 ? i + 1 : mode < 0 ? i % 3 : i == 3 ? 0 : i == 4 ? 2 : 1);
        if (i == 3) n.putInt("Silhouette", 1);
        if (i == 4) n.putInt("Silhouette", 2);
        w.appearance(mode == 4 && i == 0 ? new CompoundTag() : n);
        var outfits = new WorkerOutfits();
        outfits.activate(job, net.minecraft.util.RandomSource.create(42));
        w.previewOutfits(outfits.save());
        if (job == 4)
          w.setItemSlot(
              net.minecraft.world.entity.EquipmentSlot.MAINHAND,
              new ItemStack(Automatons.HAMMER.get()));
        w.yBodyRot = 180;
        w.yHeadRot = 180;
        workers.add(w);
        labels.add(
            mode < 0
                ? WorkerJob.name(job)
                : WorkerAppearance.SILHOUETTES.get(n.getInt("Silhouette"))
                    + " / "
                    + WorkerAppearance.BUILDS.get(n.getInt("Build")));
      }
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
      g.fill(0, 0, width, height, 0xff262b33);
      g.drawCenteredString(font, title, width / 2, 8, 0xffffff);
      int columns = mode < 0 ? 7 : workers.size(),
          rows = mode < 0 ? 2 : 1,
          cw = width / columns,
          rh = (height - 35) / rows;
      for (int i = 0; i < workers.size(); i++) {
        int x = i % columns * cw, y = 30 + i / columns * rh;
        g.fill(x + 3, y, x + cw - 3, y + rh - 4, 0xffb9bdbf);
        var w = workers.get(i);
        w.tickCount = mode >= 40 ? ticks : 40 - w.getId() * 17;
        if (mode == 41) w.walkAnimation.update(.65f, 1);
        InventoryScreen.renderEntityInInventory(
            g,
            x + cw / 2,
            y + rh - 30,
            Math.min((rh - 50) / 2, cw / 2),
            Axis.ZP.rotationDegrees(180).mul(Axis.YP.rotationDegrees(yaw)),
            null,
            w);
        g.drawCenteredString(font, labels.get(i), x + cw / 2, y + rh - 18, 0x25252a);
      }
    }

    @Override
    public boolean isPauseScreen() {
      return false;
    }
  }
}
