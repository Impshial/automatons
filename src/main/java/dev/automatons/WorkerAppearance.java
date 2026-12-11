package dev.automatons;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;

/** Cosmetic identity. Missing fields retain the authored legacy worker, without migration rolls. */
public final class WorkerAppearance {
  public static final List<String> WOODS =
      List.of(
          "oak",
          "spruce",
          "birch",
          "jungle",
          "acacia",
          "dark_oak",
          "mangrove",
          "cherry",
          "bamboo",
          "crimson",
          "warped");
  public static final List<String> SILHOUETTES = List.of("Neutral", "Masculine", "Feminine");
  public static final List<String> BUILDS = List.of("Slim", "Standard", "Stocky");
  public static final List<String> HEIGHTS =
      List.of("Short", "Slightly short", "Normal", "Slightly tall", "Tall");
  public static final List<String> EYES =
      List.of(
          "Square",
          "Round",
          "Slit",
          "Keyhole",
          "Twin Pane");
  public static final List<String> COLORS =
      List.of("Purple", "Green", "Blue", "Amber", "Rose", "White");
  public static final int[] RGB = {0xa86dde, 0x65ca82, 0x64b9f2, 0xf5bf55, 0xeb8eaf, 0xe1e7ee};
  public static final List<String> GLASSES = List.of("None", "Sunglasses");
  public static final List<String> FLOWERS = List.of("None", "Daisy", "Poppy");
  public static final String[] BODY = {
    "Wood",
    "Silhouette",
    "Build",
    "Height",
    "EyeShape",
    "EyeColor",
    "EyeDye",
    "EyeHeight",
    "EyeY",
    "EyeSpacing"
  };

  private WorkerAppearance() {}

  public static CompoundTag initial(long seed) {
    var n = new CompoundTag();
    n.putInt("Version", 1);
    n.putLong("Seed", seed);
    randomBody(n, RandomSource.create(seed));
    n.putInt("Silhouette", 0);
    randomAccessories(n, RandomSource.create(seed ^ 0x56e4274bL));
    return n;
  }

  public static void randomBody(CompoundTag n, RandomSource r) {
    n.putString("Wood", WOODS.get(r.nextInt(WOODS.size())));
    n.putInt("Silhouette", r.nextInt(3));
    n.putInt("Build", r.nextInt(3));
    n.putInt("Height", r.nextInt(5));
    n.putInt("EyeShape", r.nextInt(EYES.size()));
    n.putString("EyeDye", WorkerDyes.random(r));
    n.putInt("EyeColor", r.nextInt(COLORS.size()));
    n.putInt("EyeHeight", 1 + r.nextInt(3));
    n.putInt("EyeY", 2 + r.nextInt(2));
    n.putInt("EyeSpacing", 1 + r.nextInt(3));
  }

  public static void randomAccessories(CompoundTag n, RandomSource r) {
    n.putInt("Glasses", r.nextInt(GLASSES.size()));
    n.putInt("Flower", r.nextInt(FLOWERS.size()));
    n.putString("GlassesDye", WorkerDyes.random(r));
    n.putString("FlowerDye", WorkerDyes.random(r));
  }

  public static void defaultProportions(CompoundTag n) {
    n.putInt("Silhouette", 0);
    n.putInt("Build", 1);
    n.putInt("Height", 2);
  }

  public static boolean modern(CompoundTag n) {
    return WOODS.contains(n.getString("Wood"));
  }

  static CompoundTag migrated(CompoundTag original) {
    CompoundTag copy = original.copy();
    int id = copy.getInt("EyeShape");
    if (id >= 5 && id <= 7) copy.putInt("EyeShape", 0);
    return copy;
  }

  public static int value(CompoundTag n, String key) {
    int value =
        n.contains(key)
            ? n.getInt(key)
            : switch (key) {
              case "Build" -> 1;
              case "Height", "EyeY", "EyeHeight", "EyeSpacing" -> 2;
              default -> 0;
            };
    int min =
        switch (key) {
          case "EyeHeight", "EyeSpacing" -> 1;
          case "EyeY" -> 2;
          default -> 0;
        };
    int max =
        switch (key) {
          case "Height" -> 4;
          case "EyeShape" -> EYES.size() - 1;
          case "EyeColor" -> RGB.length - 1;
          case "EyeHeight", "EyeY", "EyeSpacing" -> 3;
          case "Glasses" -> 1;
          default -> 2;
        };
    if (key.equals("EyeShape") && value >= 5 && value <= 7) return 0;
    return Math.max(min, Math.min(max, value));
  }

  public static float height(CompoundTag n) {
    return 1 + (value(n, "Height") - 2) * .025f;
  }

  public static CompoundTag editBody(CompoundTag original, CompoundTag draft) {
    if (!WOODS.contains(draft.getString("Wood")))
      throw new IllegalArgumentException("Invalid wood");
    check(draft, "Silhouette", 0, 2);
    check(draft, "Build", 0, 2);
    check(draft, "Height", 0, 4);
    check(draft, "EyeShape", 0, EYES.size() - 1);
    WorkerDyes.validate(draft, "EyeDye");
    check(draft, "EyeColor", 0, RGB.length - 1);
    check(draft, "EyeHeight", 1, 3);
    check(draft, "EyeY", 2, 3);
    check(draft, "EyeSpacing", 1, 3);
    var result = original.copy();
    for (String key : BODY) {
      if (draft.contains(key)) result.put(key, draft.get(key).copy());
      else result.remove(key);
    }
    return result;
  }

  public static CompoundTag editAccessories(CompoundTag original, CompoundTag draft) {
    for (String key : BODY)
      if (!Objects.equals(original.get(key), draft.get(key)))
        throw new IllegalArgumentException("Body appearance is fixed after assembly");
    if (!Objects.equals(original.get("Seed"), draft.get("Seed")))
      throw new IllegalArgumentException("Cosmetic seed is fixed");
    check(draft, "Glasses", 0, GLASSES.size() - 1);
    check(draft, "Flower", 0, FLOWERS.size() - 1);
    var n = original.copy();
    n.putInt("Glasses", draft.getInt("Glasses"));
    n.putInt("Flower", draft.getInt("Flower"));
    for (String key : List.of("GlassesDye", "FlowerDye")) {
      WorkerDyes.validate(draft, key);
      if (draft.contains(key)) n.putString(key, draft.getString(key));
      else n.remove(key);
    }
    return n;
  }

  private static void check(CompoundTag n, String key, int min, int max) {
    if (!n.contains(key, 3) || n.getInt(key) < min || n.getInt(key) > max)
      throw new IllegalArgumentException("Invalid " + key);
  }

  public static CompoundTag editWardrobe(CompoundTag original, CompoundTag draft, int job) {
    var p = WorkerOutfits.profession(job);
    if (p == null || job == WorkerJob.GUARDINGTON)
      throw new IllegalArgumentException("No editable uniform");
    var colors = draft.getCompound(p.id());
    var chosen = new CompoundTag();
    for (var g : p.garments()) {
      String c = colors.getString(g.id());
      if (!g.colors().contains(c)) throw new IllegalArgumentException("Invalid garment color");
      chosen.putString(g.id(), c);
    }
    var result = original.copy();
    result.put(p.id(), chosen);
    return result;
  }

  public static void randomWardrobe(CompoundTag n, int job, RandomSource r) {
    var p = WorkerOutfits.profession(job);
    if (p == null) return;
    var colors = n.getCompound(p.id()).copy();
    for (var g : p.garments()) colors.putString(g.id(), WorkerDyes.random(r));
    n.put(p.id(), colors);
  }
}
