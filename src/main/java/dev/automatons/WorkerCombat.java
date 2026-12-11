package dev.automatons;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.AbstractFish;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.phys.*;

/** Shared real equipment and conservative friendly-fire checks for hunters and guards. */
public final class WorkerCombat {
  private final Lumberton worker;
  private int cooldown, draw;
  private int lastFight = -100;
  private LivingEntity engaged;
  private Mob pursuit;
  private record Reachability(net.minecraft.core.BlockPos from, net.minecraft.core.BlockPos to,
      long until, boolean reachable) {}
  private final java.util.Map<java.util.UUID, Reachability> reachable = new java.util.HashMap<>();

  Mob guardTarget() {
    return pursuit != null
            && pursuit.isAlive()
            && !pursuit.isRemoved()
            && worker.distanceToSqr(pursuit) <= 32 * 32
            && Threats.guardTarget(worker, pursuit)
            && canEngage(pursuit)
        ? pursuit
        : null;
  }

  private void stopMoving() {
    worker.getNavigation().stop();
    ((WorkerMoveControl) worker.getMoveControl()).stop();
  }

  public boolean busy() {
    return worker.tickCount - lastFight < 40;
  }

  public WorkerCombat(Lumberton worker) {
    this.worker = worker;
  }

  /** The controller renews an engagement each brain tick, including pursuit and attack cooldown. */
  public void endTick() {
    boolean active =
        lastFight == worker.tickCount
            && engaged != null
            && engaged.isAlive()
            && !engaged.isRemoved()
            && worker.isAlive()
            && !worker.isNoAi()
            && worker.operating() > WorkerEnergy.LOW;
    worker.combatEyes(active);
    if (!active) {
      engaged = null;
      worker.setTarget(null);
      worker.stopUsingItem();
      draw = 0;
    }
  }

  private int equipment(Class<?> kind) {
    for (int i = 0; i < worker.tools.getSlots(); i++) {
      ItemStack stack = worker.tools.getStackInSlot(i);
      if (!stack.isEmpty()
          && kind.isInstance(stack.getItem())
          && (!stack.isDamageableItem() || stack.getDamageValue() < stack.getMaxDamage())) return i;
    }
    return -1;
  }

  public int arrowSlot() {
    for (int i = 0; i < worker.cargo.getSlots(); i++)
      if (worker.cargo.getStackInSlot(i).getItem() instanceof ArrowItem) return i;
    return -1;
  }

  public boolean shotClear(LivingEntity target) {
    if (!worker.hasLineOfSight(target)) return false;
    if (worker.isGuard()
        && !GuardBow.canHit(
            worker, target, new Vec3(worker.getX(), worker.getEyeY() - .1, worker.getZ())))
      return false;
    Vec3 from = worker.getEyePosition(), to = target.getEyePosition();
    // Include the rising arrow arc, not just a zero-width ray through the target.
    AABB corridor = new AABB(from, to).inflate(1.25, 3, 1.25);
    for (LivingEntity entity : worker.level().getEntitiesOfClass(LivingEntity.class, corridor)) {
      if (entity == worker || entity == target) continue;
      if (entity instanceof Player || entity instanceof Lumberton || entity instanceof Animal
          || entity instanceof AbstractFish)
        if (entity.getBoundingBox().inflate(1, 3, 1).clip(from, to).isPresent()) return false;
    }
    return true;
  }

  public boolean canAttackFromHere(LivingEntity target) {
    double distance = worker.distanceToSqr(target);
    return worker.hasLineOfSight(target)
        && (distance <= Math.pow(worker.getBbWidth() + target.getBbWidth() + .8, 2)
            || equipment(BowItem.class) >= 0
                && arrowSlot() >= 0
                && distance <= 24 * 24
                && shotClear(target));
  }

  /** Ignore inaccessible mobs; briefly cache path checks instead of searching every brain tick. */
  boolean canEngage(LivingEntity target) {
    if (canAttackFromHere(target)) return true;
    var pos = target.blockPosition();
    if (worker.guarding.forbidden(pos)) return false;
    long now = worker.level().getGameTime();
    var known = reachable.get(target.getUUID());
    if (known != null && now < known.until()
        && known.from().distSqr(worker.blockPosition()) <= 4 && known.to().distSqr(pos) <= 4)
      return known.reachable();
    if (!WorldEvents.pathBudget()) return false;
    var path = worker.getNavigation().createPath(target, 0);
    boolean result = path != null && path.canReach();
    reachable.values().removeIf(entry -> entry.until() <= now);
    reachable.put(target.getUUID(), new Reachability(worker.blockPosition().immutable(),
        pos.immutable(), now + 20, result));
    return result;
  }

  public void fight(LivingEntity target) {
    fight(target, "Defending network");
  }

  /** Damage can replace an existing pursuit without granting an extra attack or free arrow. */
  public void retarget(LivingEntity target) {
    if (pursuit != target) {
      worker.resetWorkPath();
      stopMoving();
      worker.stopUsingItem();
      draw = 0;
    }
    pursuit = target instanceof Mob mob ? mob : null;
    worker.setTarget(target);
  }

  public void fight(LivingEntity target, String activity) {
    lastFight = worker.tickCount;
    if (worker.operating() <= WorkerEnergy.LOW || !target.isAlive() || target.isRemoved()) {
      engaged = null;
      worker.combatEyes(false);
      worker.stopUsingItem();
      draw = 0;
      return;
    }
    if (worker.isGuard()) {
      retarget(target);
    }
    engaged = target;
    worker.combatEyes(true);
    worker.getLookControl().setLookAt(target, 30, 30);
    int bow = equipment(BowItem.class), sword = equipment(SwordItem.class), ammo = arrowSlot();
    double distance = worker.distanceToSqr(target);
    if (bow >= 0 && ammo >= 0 && distance > 9 && distance <= 24 * 24 && shotClear(target)) {
      worker.activateTool(bow);
      worker.state(activity + " — aiming bow");
      stopMoving();
      if (worker.tickCount < cooldown) return;
      if (!worker.isUsingItem()) {
        worker.startUsingItem(InteractionHand.MAIN_HAND);
        draw = worker.tickCount;
        return;
      }
      if (worker.tickCount - draw < worker.speed.duration(20)) return;
      ItemStack arrows = worker.cargo.getStackInSlot(ammo), weapon = worker.activeTool();
      AbstractArrow arrow = ProjectileUtil.getMobArrow(worker, arrows.copyWithCount(1), 1);
      arrow = ((BowItem) weapon.getItem()).customArrow(arrow);
      if (worker.isGuard() && !GuardBow.canHit(worker, target, arrow.position())) {
        worker.stopUsingItem();
        draw = 0;
        return;
      }
      double dx = target.getX() - worker.getX(), dz = target.getZ() - worker.getZ();
      double dy = target.getY(.333) - arrow.getY() + Math.sqrt(dx * dx + dz * dz) * .2;
      arrow.shoot(dx, dy, dz, 1.6f, 2);
      if (worker.level().addFreshEntity(arrow)) {
        boolean infinity =
            arrows.is(Items.ARROW)
                && EnchantmentHelper.getItemEnchantmentLevel(Enchantments.INFINITY_ARROWS, weapon)
                    > 0;
        if (infinity) arrow.pickup = AbstractArrow.Pickup.CREATIVE_ONLY;
        else {
          worker.cargo.extractItem(ammo, 1, false);
          if (worker.isGuard()) arrow.pickup = AbstractArrow.Pickup.ALLOWED;
        }
        worker.wear(1);
        cooldown = worker.tickCount + worker.speed.duration(20);
        worker.playSound(net.minecraft.sounds.SoundEvents.ARROW_SHOOT, 1, 1);
      }
      worker.stopUsingItem();
      draw = 0;
      return;
    }
    worker.stopUsingItem();
    draw = 0;
    if (sword >= 0) worker.activateTool(sword);
    else {
      // A real empty equipment slot is used for fists, retaining an unusable bow in cargo/tools.
      for (int i = 0; i < worker.tools.getSlots(); i++)
        if (worker.tools.getStackInSlot(i).isEmpty()) {
          worker.activateTool(i);
          break;
        }
    }
    if (distance > Math.pow(worker.getBbWidth() + target.getBbWidth() + .8, 2)
        || !worker.hasLineOfSight(target)) {
      if (worker.isGuard()) {
        // Combat takes the direct safe walking route, not settlement path/service detours.
        if (!worker.guarding.forbidden(target.blockPosition()))
          WorkerMovement.walkGround(worker, target.blockPosition(), activity);
        else {
          stopMoving();
          worker.state("Enemy beyond safe access");
        }
      } else WorkerMovement.walk(worker, target.blockPosition(), activity);
      return;
    }
    stopMoving();
    worker.state(activity);
    if (worker.tickCount < cooldown) return;
    cooldown = worker.tickCount + worker.speed.duration(20);
    worker.swing(InteractionHand.MAIN_HAND);
    if (sword >= 0) {
      if (worker.doHurtTarget(target)) worker.wear(1);
    } else target.hurt(worker.damageSources().mobAttack(worker), 2);
  }
}
