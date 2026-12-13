package dev.automatons.client;

import dev.luminancy.Luminancy;
import dev.automatons.*;
import guideme.*;
import guideme.ui.GuideUiHost;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;

/** Opt-in screenshots and resource checks in the disposable packaged client. */
final class VillageReview {
  private static final BlockPos SITE = new BlockPos(256, 176, 256);
  private static final List<String> TOOLS = List.of("pickaxe", "axe", "shovel", "hoe", "sword");
  private static int age, waitTicks;
  private static volatile boolean reloaded;

  private static Minecraft mc() {
    return Minecraft.getInstance();
  }

  private static void server(java.util.function.Consumer<ServerPlayer> action) {
    var server = mc().getSingleplayerServer();
    var id = mc().player.getUUID();
    server.execute(
        () -> {
          var p = server.getPlayerList().getPlayer(id);
          if (p != null) action.accept(p);
        });
  }

  private static void check(boolean value, String message) {
    if (!value) throw new IllegalStateException(message);
  }

  private static void shot(String id) {
    Screenshot.grab(
        mc().gameDirectory, "village-" + id + ".png", mc().getMainRenderTarget(), message -> {});
  }

  private static void guide() {
    mc().gameMode.useItem(mc().player, InteractionHand.MAIN_HAND);
  }

  private static void sprites() {
    var atlas = mc().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
    for (String name :
        List.of("pickaxe", "axe", "shovel", "hoe", "sword", "item/lantern", "block/lantern")) {
      boolean lantern = name.endsWith("/lantern");
      String base = lantern ? name : "item/stone_" + name;
      String replacement =
          lantern ? name.replace("/lantern", "/lumina_lantern") : "item/polished_deepslate_" + name;
      var before = atlas.apply(new ResourceLocation("minecraft", base));
      var spriteId = lantern ? Luminancy.id(replacement) : Automatons.id(replacement);
      var after = atlas.apply(spriteId);
      check(
          after.contents().name().equals(spriteId),
          "Missing sprite " + replacement);
      var source = before.contents().getOriginalImage();
      var target = after.contents().getOriginalImage();
      check(
          source.getWidth() == target.getWidth() && source.getHeight() == target.getHeight(),
          "Changed canvas " + name);
      int changed = 0;
      for (int y = 0; y < source.getHeight(); y++)
        for (int x = 0; x < source.getWidth(); x++) {
          int a = source.getPixelRGBA(x, y), b = target.getPixelRGBA(x, y);
          check((a >>> 24) == (b >>> 24), "Changed alpha " + name);
          int red = a & 255, green = (a >>> 8) & 255, blue = (a >>> 16) & 255;
          boolean protectedPixel =
              (a >>> 24) == 0
                  || (lantern
                      ? blue >= green || red < green || red - blue < 32
                      : red - blue > 12 || blue - red > 12);
          if (protectedPixel) check(a == b, "Changed handle or frame " + name);
          if (a != b) changed++;
        }
      check(changed > 0, "No recolor " + name);
      System.out.println("VILLAGE_SPRITE " + name + " changed=" + changed);
    }
  }

  private static void stage(ServerPlayer p) {
    var level = p.serverLevel();
    p.setGameMode(GameType.CREATIVE);
    level.setDayTime(18000);
    level.setWeatherParameters(6000, 0, false, false);
    for (int x = -8; x <= 8; x++)
      for (int z = -4; z <= 6; z++) {
        level.setBlock(SITE.offset(x, -1, z), Blocks.SMOOTH_STONE.defaultBlockState(), 2);
        if (z == -3)
          for (int y = 0; y < 5; y++)
            level.setBlock(SITE.offset(x, y, z), Blocks.SMOOTH_STONE.defaultBlockState(), 2);
      }
    for (int x : List.of(-3, 3)) {
      Block lamp = x < 0 ? Blocks.LANTERN : Luminancy.LANTERN.get();
      level.setBlock(SITE.offset(x, 0, 1), lamp.defaultBlockState(), 3);
      level.setBlock(SITE.offset(x, 4, -1), Blocks.SMOOTH_STONE.defaultBlockState(), 3);
      level.setBlock(SITE.offset(x, 3, -1), Blocks.CHAIN.defaultBlockState(), 3);
      level.setBlock(
          SITE.offset(x, 2, -1), lamp.defaultBlockState().setValue(LanternBlock.HANGING, true), 3);
    }
    p.teleportTo(level, SITE.getX() + .5, SITE.getY(), SITE.getZ() + 6, 180, 6);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Luminancy.LANTERN.get()));
    p.drop(
        new ItemStack(BuiltInRegistries.ITEM.get(Automatons.id("polished_deepslate_pickaxe"))),
        false);
  }

  private static final class Swatches extends Screen {
    Swatches() {
      super(Component.literal("Tool comparison"));
    }

    @Override
    public boolean isPauseScreen() {
      return false;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
      g.fill(0, 0, width, height, 0xff37383e);
      int start = width / 2 - 142, top = height / 2 - 53;
      for (int i = 0; i < TOOLS.size(); i++) {
        var kind = TOOLS.get(i);
        int x = start + i * 58;
        for (int row = 0; row < 2; row++) {
          var item =
              BuiltInRegistries.ITEM.get(
                  row == 0
                      ? new ResourceLocation("stone_" + kind)
                      : Automatons.id("polished_deepslate_" + kind));
          int y = top + row * 65;
          g.renderItem(new ItemStack(item), x, y);
          g.pose().pushPose();
          g.pose().translate(x + 14, y + 12, 0);
          g.pose().scale(2.5f, 2.5f, 1);
          g.renderItem(new ItemStack(item), 0, 0);
          g.pose().popPose();
        }
      }
      g.drawString(font, "Stone", start, top - 13, 0xffffffff, false);
      g.drawString(font, "Polished Deepslate", start, top + 53, 0xffffffff, false);
    }
  }

  static void tick() {
    try {
      var mc = mc();
      if (mc.getOverlay() != null
          || mc.screen instanceof net.minecraft.client.gui.screens.ReceivingLevelScreen) return;
      if (age == 1
          && (!mc.level.getBlockState(SITE.offset(3, 0, 1)).is(Luminancy.LANTERN.get())
              || mc.player.position().distanceTo(Vec3.atCenterOf(SITE)) > 10)) return;
      if (age == 48
          && mc.level.getBlockState(SITE.offset(3, 0, 1)).is(Luminancy.LANTERN.get()))
        return;
      if (age == 83 && !(mc.level.getBlockEntity(SITE.south(4)) instanceof Station)) return;
      if (age == 85 && !(mc.screen instanceof ProfessionScreen)) {
        if (++waitTicks > 160)
          throw new IllegalStateException(
              "Expected Totem menu; screen="
                  + mc.screen
                  + ", target="
                  + mc.level.getBlockEntity(SITE.south(4)));
        return;
      }
      if (age == 118 && !mc.player.getMainHandItem().is(Automatons.HANDBOOK.get())) return;
      if ((age == 130 || age == 215) && !(mc.screen instanceof GuideUiHost)) return;
      if (age == 192) {
        // GuideME builds its index asynchronously. Validate the actual search screen's results.
        var field = mc.screen.getClass().getDeclaredField("searchResults");
        field.setAccessible(true);
        var hits = (List<?>) field.get(mc.screen);
        boolean found = false;
        for (var hit : hits) {
          Object page = hit.getClass().getMethod("pageId").invoke(hit);
          if (Automatons.id("items/recharger.md").equals(page)) found = true;
        }
        if (!found) {
          if (++waitTicks > 600)
            throw new IllegalStateException("Recharger missing from handbook search: " + hits);
          if (waitTicks % 20 == 0) {
            var box =
                mc.screen.children().stream()
                    .filter(EditBox.class::isInstance)
                    .map(EditBox.class::cast)
                    .findFirst()
                    .orElseThrow();
            box.setValue("");
            box.setValue("Recharger");
          }
          return;
        }
      }
      if (age == 205 && !reloaded) return;
      switch (++age) {
        case 1 -> {
          mc.options.guiScale().set(2);
          mc.resizeDisplay();
          server(VillageReview::stage);
        }
        case 45 -> {
          sprites();
          shot("lanterns");
        }
        case 48 -> server(
            p -> {
              for (int[] offset : new int[][] {{3, 0, 1}, {3, 2, -1}})
                p.serverLevel().removeBlock(SITE.offset(offset[0], offset[1], offset[2]), false);
            });
        case 67 -> shot("lanterns-removed");
        case 70 -> mc.setScreen(new Swatches());
        case 80 -> shot("tool-sprites");
        case 83 -> {
          mc.setScreen(null);
          server(
              p -> {
                var at = SITE.south(4);
                var l = p.serverLevel();
                l.setBlock(at, Automatons.TOTEM.get().defaultBlockState(), 3);
                var station = (Station) l.getBlockEntity(at);
                station.owner = p.getUUID();
                station.changed();
                p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
              });
        }
        case 85 -> {
          var at = SITE.south(4);
          mc.gameMode.useItemOn(
              mc.player,
              InteractionHand.MAIN_HAND,
              new BlockHitResult(Vec3.atCenterOf(at), Direction.SOUTH, at, false));
        }
        case 102 -> {
          check(mc.screen instanceof ProfessionScreen, "Totem chooser missing");
          shot("chooser-scale2");
        }
        case 104 -> {
          mc.options.guiScale().set(3);
          mc.resizeDisplay();
        }
        case 115 -> shot("chooser-scale3");
        case 118 -> {
          mc.player.closeContainer();
          server(
              p ->
                  p.setItemInHand(
                      InteractionHand.MAIN_HAND, new ItemStack(Automatons.HANDBOOK.get())));
        }
        case 130 -> guide();
        case 146 -> {
          check(mc.screen instanceof GuideUiHost, "Handbook did not open from item");
          check(
              Guides.getById(HandbookItem.GUIDE_ID).getPages().size() >= 59,
              "Missing handbook pages");
          ((GuideUiHost) mc.screen).navigateTo(Automatons.id("index.md"));
          shot("handbook");
        }
        case 150 -> ((GuideUiHost) mc.screen).navigateTo(Automatons.id("items/tools.md"));
        case 160 -> {
          shot("tools-page");
          ((GuideUiHost) mc.screen).navigateTo(Automatons.id("index.md"));
        }
        case 166 -> mc.screen.children().stream()
            .filter(Button.class::isInstance)
            .map(Button.class::cast)
            .filter(b -> b.getMessage().getString().equals("Search"))
            .findFirst()
            .orElseThrow()
            .onPress();
        case 174 -> mc.screen.children().stream()
            .filter(EditBox.class::isInstance)
            .map(EditBox.class::cast)
            .findFirst()
            .orElseThrow()
            .setValue("Recharger");
        case 194 -> shot("guide-search");
        case 205 -> {
          mc.setScreen(null);
          mc.reloadResourcePacks().thenRun(() -> reloaded = true);
        }
        case 215 -> {
          sprites();
          guide();
        }
        case 240 -> {
          check(mc.screen instanceof GuideUiHost, "Handbook unavailable after reload");
          System.out.println("VILLAGE_REVIEW_COMPLETE");
          mc.stop();
        }
      }
    } catch (Throwable ex) {
      ex.printStackTrace();
      System.out.println("VILLAGE_REVIEW_FAILED " + ex);
      mc().stop();
    }
  }
}
