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
  private static int ticks;
  private static final BlockPos AT = new BlockPos(100, 64, 100);
  private static UUID worker;
  private static CompoundTag savedDraft;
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
        mc.gameDirectory, "automatons-0160-" + label + ".png", mc.getMainRenderTarget(), c -> {});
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
    int t = ++ticks;
    try {
      if (failure != null) throw new IllegalStateException(failure);
      if (t == 1) {
        mc.options.guiScale().set(2);
        mc.resizeDisplay();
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
              var s = (Station) p.serverLevel().getBlockEntity(AT);
              s.owner = p.getUUID();
              Item[] parts = {
                Automatons.HEAD.get(),
                Automatons.ARM.get(),
                Automatons.BODY.get(),
                Automatons.ARM.get(),
                Automatons.LEG.get(),
                Automatons.LEG.get()
              };
              for (int i = 0; i < 6; i++) s.inventory.setStackInSlot(i, new ItemStack(parts[i]));
              p.teleportTo(p.serverLevel(), 101.5, 64, 102.5, 180, 0);
              NetworkHooks.openScreen(
                  p,
                  s,
                  b -> {
                    b.writeBoolean(false);
                    b.writeBlockPos(AT);
                  });
            });
      }
      if (t == 45) {
        var m = (WorkMenu) mc.player.containerMenu;
        check(
            m.getSlot(6)
                    .getItem()
                    .getOrCreateTag()
                    .getCompound("Automaton")
                    .getCompound("Appearance")
                    .getInt("Silhouette")
                == 0,
            "Initial preview not Neutral");
        shot("pedestal-neutral-result");
        screen().openDesigner(m);
      }
      if (t == 70) shot("pedestal-body");
      if (t == 80) {
        designer().reviewClick("Randomize");
      }
      if (t == 90) {
        designer().reviewClick("Reset");
      }
      if (t == 100) {
        savedDraft = designer().reviewDraft();
        check(
            savedDraft.getInt("Silhouette") == 0
                && savedDraft.getInt("Build") == 1
                && savedDraft.getInt("Height") == 2,
            "Reset controls differ");
        shot("reset-body");
        designer().reviewClick("Eyes");
      }
      if (t == 115) {
        shot("pedestal-eyes");
        designer().reviewClick("Blink");
      }
      if (t == 118) shot("eyes-blink");
      if (t == 130) designer().reviewClick("Save");
      if (t == 155) {
        check(screen().characterDesigner == null, "Save did not close draft");
        var m = (WorkMenu) mc.player.containerMenu;
        check(
            m.getSlot(6)
                .getItem()
                .getOrCreateTag()
                .getCompound("Automaton")
                .getCompound("Appearance")
                .equals(savedDraft),
            "Result differs from saved draft");
        mc.gameMode.handleInventoryMouseClick(m.containerId, 6, 0, ClickType.PICKUP, mc.player);
      }
      if (t == 175)
        server(
            p -> {
              var m = (WorkMenu) p.containerMenu;
              var packed = m.getCarried().getOrCreateTag().getCompound("Automaton");
              check(savedDraft.equals(packed.getCompound("Appearance")), "Pickup changed draft");
              var w = Automatons.LUMBERTON.get().create(p.serverLevel());
              WorkerIdentity.apply(w, packed);
              w.setJob(4);
              w.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get()));
              w.setNoAi(true);
              w.moveTo(102.5, 64, 102.5);
              w.deploying = true;
              check(p.serverLevel().addFreshEntity(w), "Deployment rejected");
              w.deploying = false;
              WorkerIdentity.update(w, "Deployed");
              worker = w.getUUID();
              m.setCarried(ItemStack.EMPTY);
              p.closeContainer();
              w.mobInteract(p, net.minecraft.world.InteractionHand.MAIN_HAND);
            });
      if (t == 205) {
        shot("worker-entry");
        screen().openDesigner((WorkMenu) mc.player.containerMenu);
      }
      if (t == 230) {
        designer().reviewClick("Randomize");
      }
      if (t == 245) {
        shot("worker-uniform");
        designer().reviewClick("Accessories");
      }
      if (t == 260) {
        shot("worker-accessories");
        designer().reviewClick("Save");
      }
      if (t == 280) {
        check(screen().characterDesigner == null, "Live save did not close");
        server(
            p -> {
              var w = (Lumberton) p.serverLevel().getEntity(worker);
              check(w.designerMenu == null && w.isNoAi(), "Manual pause changed");
              for (String key : WorkerAppearance.BODY)
                check(
                    Objects.equals(w.appearance().get(key), savedDraft.get(key)),
                    "Live save changed body");
            });
      }
      if (t == 300) {
        mc.player.closeContainer();
        mc.setScreen(new Sheet(4, 0));
      }
      if (t == 325) shot("builder-standard-stocky-front");
      if (t == 335) mc.setScreen(new Sheet(4, 35));
      if (t == 360) shot("builder-standard-stocky-three-quarter");
      if (t == 370) mc.setScreen(new Sheet(0, 0));
      if (t == 395) shot("silhouettes-front");
      if (t == 405) mc.setScreen(new Sheet(0, 35));
      if (t == 430) shot("silhouettes-three-quarter");
      if (t == 440) mc.setScreen(new Sheet(0, 90));
      if (t == 465) shot("silhouettes-side");
      if (t == 475) mc.setScreen(new Sheet(-1, 30));
      if (t == 500) shot("profession-fits");
      if (t == 510) mc.setScreen(new Sheet(40, 35));
      if (t >= 530 && t <= 550 && t % 5 == 0) shot("builder-hammer-" + t);
      if (t == 560) mc.setScreen(new Sheet(41, 35));
      if (t == 580) shot("builder-walk");
      if(t==590) {mc.setScreen(null);server(p->{
        p.closeContainer();var s=(Station)p.serverLevel().getBlockEntity(AT);
        Item[] parts={Automatons.ARMORED_HEAD.get(),Automatons.ARMORED_ARM.get(),Automatons.ARMORED_BODY.get(),Automatons.ARMORED_ARM.get(),Automatons.ARMORED_LEG.get(),Automatons.ARMORED_LEG.get()};
        for(int i=0;i<6;i++)s.inventory.setStackInSlot(i,new ItemStack(parts[i]));
        NetworkHooks.openScreen(p,s,b->{b.writeBoolean(false);b.writeBlockPos(AT);});
      });}
      if(t==620) {var m=(WorkMenu)mc.player.containerMenu;check(m.getSlot(6).getItem().getHoverName().getString().equals("Guardington"),"Wrong Guard tooltip");shot("guard-result");}
      if(t==630)server(p->{p.closeContainer();var w=(Lumberton)p.serverLevel().getEntity(worker);w.setJob(0);w.mobInteract(p,net.minecraft.world.InteractionHand.MAIN_HAND);});
      if(t==660) {check(screen().children().stream().anyMatch(b->b instanceof net.minecraft.client.gui.components.Button button && button.getMessage().getString().equals("Design Appearance") && !button.active),"Unassigned designer must be visible and disabled");shot("unassigned-entry-disabled");}
      if (t == 670) {
        System.out.println("CHARACTER_DESIGNER_REVIEW_COMPLETE");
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
        WorkerAppearance.reset(n);
        n.putString("Wood", mode < 0 ? WorkerAppearance.WOODS.get(i % 11) : "oak");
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
        w.appearance(n);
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
