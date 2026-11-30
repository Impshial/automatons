package dev.automatons;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Once-only base migration, retaining modifiers and the saved health fraction. */
public final class GuardHealth {
  public static void migrate(Lumberton worker, CompoundTag saved) {
    if (!worker.isGuard() || saved.getInt("GuardHealthVersion") >= 1) return;
    var attribute = worker.getAttribute(Attributes.MAX_HEALTH);
    if (attribute == null) return;
    double oldMaximum =
        saved.contains("MaxHealth") ? saved.getFloat("MaxHealth") : worker.getMaxHealth();
    // Packed legacy records did not retain attributes. Their old base was sixty.
    if (!saved.contains("Attributes") && !saved.contains("MaxHealth")) oldMaximum = 60;
    float fraction =
        (float) Math.max(0, Math.min(1, saved.getFloat("Health") / Math.max(1, oldMaximum)));
    attribute.setBaseValue(GuardTowerVisit.MAX_HEALTH);
    worker.setHealth(worker.getMaxHealth() * fraction);
    saved.putInt("GuardHealthVersion", 1);
  }
}
