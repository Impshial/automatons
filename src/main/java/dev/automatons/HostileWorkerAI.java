package dev.automatons;

import java.util.Comparator;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.sensing.Sensor;
import net.minecraft.world.entity.ai.targeting.TargetingConditions;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.piglin.*;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.enderdragon.phases.EnderDragonPhase;
import net.minecraft.world.item.Items;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

/** Extend target selection; retain each monster's own navigation, attacks and damage rules. */
final class HostileWorkerAI {
  private static final class SlimeAttack {
    static final java.lang.reflect.Method DAMAGES = ObfuscationReflectionHelper.findMethod(
        Slime.class, "m_7483_");
    static final java.lang.reflect.Method HIT = ObfuscationReflectionHelper.findMethod(
        Slime.class, "m_33637_", LivingEntity.class);
  }

  static boolean aggressive(Mob mob, LivingEntity target) {
    if (mob.level().getDifficulty() == Difficulty.PEACEFUL) return false;
    if (target != null && (mob.isAlliedTo(target) || !mob.canAttack(target))) return false;
    if (mob.getTarget() != null && (target == null || mob.getTarget() == target)) return true;
    if (mob instanceof Spider) return mob.getLightLevelDependentMagicValue() < .5f;
    if (mob instanceof EnderMan ender)
      return target != null && (ender.isAngryAt(target) || staring(target, ender));
    if (mob instanceof NeutralMob neutral) return target != null && neutral.isAngryAt(target);
    if (mob instanceof Drowned drowned) return target == null ? !mob.level().isDay() : drowned.okTarget(target);
    if (mob instanceof Warden warden) return target != null && warden.getEntityAngryAt().orElse(null) == target;
    if (mob instanceof Piglin piglin) {
      var brain = piglin.getBrain();
      return piglin.isAdult() && !brain.isActive(Activity.AVOID)
          && !brain.hasMemoryValue(MemoryModuleType.ADMIRING_ITEM)
          && brain.getMemory(MemoryModuleType.NEAREST_VISIBLE_ZOMBIFIED)
              .filter(z -> piglin.distanceToSqr(z) < 36).isEmpty()
          && (target == null || !PiglinAi.isWearingGold(target));
    }
    if (mob instanceof Hoglin hoglin) return !hoglin.getBrain().hasMemoryValue(MemoryModuleType.PACIFIED)
        && !hoglin.getBrain().hasMemoryValue(MemoryModuleType.BREED_TARGET)
        && !hoglin.getBrain().hasMemoryValue(MemoryModuleType.NEAREST_REPELLENT)
        && !hoglin.getBrain().isActive(Activity.AVOID);
    return true;
  }

  private static boolean staring(LivingEntity worker, EnderMan ender) {
    if (worker.getItemBySlot(EquipmentSlot.HEAD).is(Items.CARVED_PUMPKIN)) return false;
    var direction = ender.getEyePosition().subtract(worker.getEyePosition());
    double distance = direction.length();
    return distance > 0 && worker.getViewVector(1).normalize().dot(direction.normalize())
        > 1 - .025 / distance && worker.hasLineOfSight(ender);
  }

  static void install(Mob mob) {
    // These use Brain activities or Dragon phases, rather than targetSelector.
    if (mob instanceof AbstractPiglin || mob instanceof Hoglin || mob instanceof Zoglin
        || mob instanceof Warden || mob instanceof EnderDragon) return;
    mob.targetSelector.addGoal(5, new NearestAttackableTargetGoal<Lumberton>(
        mob, Lumberton.class, 10, true, false, target -> aggressive(mob,target)
            && (!(mob instanceof Guardian) || mob.distanceToSqr(target) > 9)) {
      @Override public boolean canUse() {
        // Do not steal a valid player, villager, golem or retaliation target.
        return mob.getTarget() == null && super.canUse();
      }
      @Override public boolean canContinueToUse() {
        if (mob instanceof Spider && mob.getLightLevelDependentMagicValue() >= .5f
            && mob.getRandom().nextInt(100) == 0) return false;
        return super.canContinueToUse();
      }
      @Override public void start() {
        if (mob instanceof EnderMan ender && target != null && staring(target,ender))
          ender.setBeingStaredAt();
        super.start();
      }
    });
  }

  static void tick(Mob mob) {
    if (mob.level().getDifficulty() == Difficulty.PEACEFUL) return;
    if (mob instanceof Creeper creeper && (mob.tickCount + mob.getId()) % 5 == 0) {
      double range = mob.getAttributeValue(Attributes.FOLLOW_RANGE);
      var sight = TargetingConditions.forCombat().range(range);
      for (var worker : mob.level().getNearbyEntities(Lumberton.class, sight, creeper,
          mob.getBoundingBox().inflate(range))) worker.threats.seenBy(creeper);
    }
    if (mob instanceof Slime slime) {
      // Slime.push only attacks IronGolems, while playerTouch only accepts Players.
      // Invoke the same native attack for overlapping workers, including MagmaCube overrides.
      var nearby = slime.level().getEntitiesOfClass(Lumberton.class,slime.getBoundingBox().inflate(.1),
          w -> w.isAlive() && slime.canAttack(w) && !slime.isAlliedTo(w));
      if (!nearby.isEmpty()) try {
        if ((boolean)SlimeAttack.DAMAGES.invoke(slime))
          for (var worker : nearby) SlimeAttack.HIT.invoke(slime,worker);
      } catch (ReflectiveOperationException error) {
        throw new IllegalStateException("Cannot invoke vanilla Slime contact attack",error);
      }
      return;
    }
    if (mob.tickCount % 10 != 0 || mob.getTarget() != null) return;
    if (mob instanceof AbstractPiglin || mob instanceof Hoglin) {
      var brain = mob.getBrain();
      if (brain.hasMemoryValue(MemoryModuleType.ATTACK_TARGET)
          || brain.hasMemoryValue(MemoryModuleType.ANGRY_AT)) return;
      if (mob instanceof Piglin && brain.hasMemoryValue(MemoryModuleType.NEAREST_TARGETABLE_PLAYER_NOT_WEARING_GOLD)
          || !(mob instanceof Piglin) && brain.hasMemoryValue(MemoryModuleType.NEAREST_VISIBLE_ATTACKABLE_PLAYER)) return;
      var target = nearest(mob,16);
      if (target == null || !Sensor.isEntityAttackable(mob,target)) return;
      if (mob instanceof AbstractPiglin)
        brain.setMemoryWithExpiry(MemoryModuleType.ANGRY_AT,target.getUUID(),600L);
      else brain.setMemoryWithExpiry(MemoryModuleType.ATTACK_TARGET,target,200L);
      brain.eraseMemory(MemoryModuleType.CANT_REACH_WALK_TARGET_SINCE);
    } else if (mob instanceof EnderDragon dragon && mob.tickCount % 80 == 0
        && dragon.getPhaseManager().getCurrentPhase().getPhase() == EnderDragonPhase.HOLDING_PATTERN
        && dragon.level().getNearestPlayer(dragon,64) == null) {
      var target = nearest(dragon,64);
      if (target != null) {
        dragon.getPhaseManager().setPhase(EnderDragonPhase.STRAFE_PLAYER);
        dragon.getPhaseManager().getPhase(EnderDragonPhase.STRAFE_PLAYER).setTarget(target);
      }
    }
    // Warden senses/anger and Zoglin's nearest-living-entity sensor already accept workers.
  }

  private static Lumberton nearest(Mob mob, double limit) {
    double range = mob.getAttribute(Attributes.FOLLOW_RANGE) == null ? limit
        : Math.min(limit,mob.getAttributeValue(Attributes.FOLLOW_RANGE));
    return mob.level().getEntitiesOfClass(Lumberton.class,mob.getBoundingBox().inflate(range),
        w -> w.isAlive() && mob.distanceToSqr(w) <= range*range && aggressive(mob,w)
            && mob.getSensing().hasLineOfSight(w)).stream()
        .min(Comparator.comparingDouble(mob::distanceToSqr)).orElse(null);
  }
}
