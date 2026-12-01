package dev.automatons;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;

/** Vanilla dye choices; additive keys preserve all pre-designer palette selections. */
public final class WorkerDyes {
  public static final List<String> IDS =
      List.of(
          "dye_white",
          "dye_orange",
          "dye_magenta",
          "dye_light_blue",
          "dye_yellow",
          "dye_lime",
          "dye_pink",
          "dye_gray",
          "dye_light_gray",
          "dye_cyan",
          "dye_purple",
          "dye_blue",
          "dye_brown",
          "dye_green",
          "dye_red",
          "dye_black");

  private WorkerDyes() {}

  public static String random(RandomSource r) {
    // Mix the cosmetic stream so adjacent seeds also cover all sixteen dye choices.
    long value = r.nextLong();
    value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
    value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
    value ^= value >>> 31;
    return IDS.get((int) (value & 15L));
  }

  public static void validate(CompoundTag n, String key) {
    if (n.contains(key) && (!n.contains(key, 8) || !IDS.contains(n.getString(key))))
      throw new IllegalArgumentException("Invalid dye color");
  }

  public static int color(CompoundTag n, String key, int fallback) {
    return IDS.contains(n.getString(key)) ? WorkerOutfits.color(n.getString(key)) : fallback;
  }

  public static int eyes(CompoundTag n) {
    return color(n, "EyeDye", WorkerAppearance.RGB[WorkerAppearance.value(n, "EyeColor")]);
  }
}
