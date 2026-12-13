package dev.automatons.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import com.mojang.serialization.Codec;
import dev.automatons.Automatons;
import java.io.IOException;
import java.util.List;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.atlas.*;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(
    modid = Automatons.ID,
    bus = Mod.EventBusSubscriber.Bus.MOD,
    value = Dist.CLIENT)
public final class VillageSprites implements SpriteSource {
  private static SpriteSourceType type;

  @SubscribeEvent
  public static void register(RegisterClientReloadListenersEvent event) {
    type = SpriteSources.register("automatons:village_materials", Codec.unit(new VillageSprites()));
  }

  @Override
  public SpriteSourceType type() {
    return type;
  }

  @Override
  public void run(ResourceManager resources, Output output) {
    for (String tool : List.of("pickaxe", "axe", "shovel", "hoe", "sword"))
      add(resources, output, "item/stone_" + tool, "item/polished_deepslate_" + tool, false);
    add(resources, output, "item/lantern", "item/lumina_lantern", true);
    add(resources, output, "block/lantern", "block/lumina_lantern", true);
  }

  private static void add(
      ResourceManager resources, Output output, String source, String target, boolean lantern) {
    var file = TEXTURE_ID_CONVERTER.idToFile(new ResourceLocation("minecraft", source));
    resources
        .getResource(file)
        .ifPresent(
            resource ->
                output.add(
                    Automatons.id(target),
                    () -> {
                      try (var stream = resource.open()) {
                        var animation =
                            resource
                                .metadata()
                                .getSection(AnimationMetadataSection.SERIALIZER)
                                .orElse(AnimationMetadataSection.EMPTY);
                        var image = NativeImage.read(stream);
                        for (int y = 0; y < image.getHeight(); y++)
                          for (int x = 0; x < image.getWidth(); x++)
                            image.setPixelRGBA(x, y, recolor(image.getPixelRGBA(x, y), lantern));
                        return new SpriteContents(
                            Automatons.id(target),
                            animation.calculateFrameSize(image.getWidth(), image.getHeight()),
                            image,
                            animation);
                      } catch (IOException ex) {
                        LogUtils.getLogger().error("Could not load {}", file, ex);
                        return null;
                      }
                    }));
  }

  // NativeImage stores ABGR. Read a private copy of each frame; preserve the original alpha.
  static int recolor(int pixel, boolean lantern) {
    int r = pixel & 255, g = pixel >>> 8 & 255, b = pixel >>> 16 & 255;
    if ((pixel >>> 24) == 0) return pixel;
    if (lantern) {
      if (r < g || g <= b || r - b < 32) return pixel;
      int light = (r + 2 * g + b) / 4;
      r = Math.min(255, 36 + light);
      g = light * light / 260;
      b = Math.min(255, 68 + light);
    } else {
      if (Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b)) > 12) return pixel;
      int slate = (r + g + b) * 7 / 30;
      r = slate;
      g = slate + 1;
      b = slate + 7;
    }
    return pixel & 0xff000000 | b << 16 | g << 8 | r;
  }
}
