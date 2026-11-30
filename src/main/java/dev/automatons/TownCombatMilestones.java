package dev.automatons;

import java.util.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraftforge.event.entity.living.*;
import net.minecraftforge.eventbus.api.*;

/** Validate the actual damaging actor before health reaches zero; arrows retain their shooter. */
public final class TownCombatMilestones {
  private record Hit(UUID worker, UUID owner, String milestone, long tick) {}
  private static final Map<LivingEntity, Hit> hits = new WeakHashMap<>();

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public static void damage(LivingDamageEvent event) {
    LivingEntity target = event.getEntity();
    hits.remove(target);
    if (event.getAmount() <= 0 || target.level().isClientSide
        || !(event.getSource().getEntity() instanceof Lumberton worker)) return;
    String milestone = null;
    if (worker.isGuard() && (Threats.guardTarget(worker, target)
        || worker.getLastHurtByMob() == target && worker.tickCount - worker.getLastHurtByMobTimestamp() <= 200))
      milestone = "guard";
    if (worker.job() == WorkerJob.HUNTERTON && target instanceof Animal animal
        && worker.station() != null && Hunting.eligible(animal, worker.station())) milestone = "hunter";
    if (milestone != null && worker.owner != null)
      hits.put(target, new Hit(worker.getUUID(), worker.owner, milestone, target.level().getGameTime()));
  }

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public static void death(LivingDeathEvent event) {
    Hit hit = hits.remove(event.getEntity());
    if (hit != null && event.getSource().getEntity() != null
        && hit.worker.equals(event.getSource().getEntity().getUUID())
        && hit.tick == event.getEntity().level().getGameTime())
      TownAdvancements.award(event.getEntity().getServer(), hit.owner, hit.milestone);
  }
}
