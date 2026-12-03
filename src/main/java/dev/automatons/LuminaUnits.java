package dev.automatons;

import net.minecraft.nbt.CompoundTag;

/** Versioned point-unit migration. Fluid volumes, health and tick counters are never scaled. */
public final class LuminaUnits {
  public static final String KEY = "LuminaUnits";
  public static final int VERSION = 2;

  public static void stamp(CompoundTag n) {
    n.putInt(KEY, VERSION);
  }

  public static int twice(int old) {
    return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, old * 2L));
  }

  public static void migrate(CompoundTag n, String... fields) {
    if (n.getInt(KEY) >= VERSION) return;
    for (String field : fields) if (n.contains(field)) n.putInt(field, twice(n.getInt(field)));
    stamp(n);
  }

  public static void fraction(CompoundTag n, String whole, String fraction) {
    if (n.getInt(KEY) >= VERSION) return;
    double part = n.getDouble(fraction);
    part = Double.isFinite(part) ? Math.max(0, Math.min(1, part)) : 0;
    double total = Math.min(Integer.MAX_VALUE, 2d * (Math.max(0, n.getInt(whole)) + part));
    n.putInt(whole, (int) total);
    n.putDouble(fraction, total - (int) total);
    stamp(n);
  }

  private LuminaUnits() {}
}
