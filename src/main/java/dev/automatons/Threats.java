package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Exact vanilla types; neutral daylight spiders and unrelated monsters keep their behavior. */
public final class Threats {
  private static final Map<Mob, Long> playerAttackers = new WeakHashMap<>();

  @SubscribeEvent
  public static void playerHurt(net.minecraftforge.event.entity.living.LivingDamageEvent event) {
    if (event.getEntity() instanceof net.minecraft.world.entity.player.Player
        && event.getSource().getEntity() instanceof Mob mob
        && !mob.level().isClientSide && event.getAmount() > 0)
      playerAttackers.put(mob, mob.level().getGameTime() + 1200);
  }

  /** Guards defend against all hostile types, including modded mobs and recent player attackers. */
  public static boolean guardTarget(Lumberton guard, Entity entity) {
    if (!(entity instanceof Mob mob) || mob instanceof Lumberton || !mob.isAlive()) return false;
    return mob instanceof net.minecraft.world.entity.monster.Enemy
        || mob.getType().getCategory() == MobCategory.MONSTER
        || mob.getTarget() instanceof net.minecraft.world.entity.player.Player
        || mob.getTarget() instanceof Lumberton
        || playerAttackers.getOrDefault(mob, 0L) > mob.level().getGameTime()
        || guard.getLastHurtByMob() == mob
            && guard.tickCount - guard.getLastHurtByMobTimestamp() < 1200;
  }
  @SubscribeEvent
  public static void visibility(
      net.minecraftforge.event.entity.living.LivingEvent.LivingVisibilityEvent event) {
    if (event.getEntity() instanceof Lumberton hunter
        && hunter.job() == WorkerJob.HUNTERTON
        && event.getLookingEntity() instanceof Mob hostile
        && (hostile instanceof net.minecraft.world.entity.monster.Enemy || supported(hostile))
        && hostile.getTarget() != hunter
        && hostile.getLastHurtByMob() != hunter) event.modifyVisibility(.75);
  }

  public static boolean supported(Entity entity) {
    EntityType<?> type = entity.getType();
    return type == EntityType.ZOMBIE
        || type == EntityType.SKELETON
        || type == EntityType.SPIDER
        || type == EntityType.CAVE_SPIDER;
  }

  public static boolean aggressive(Mob mob) {
    return supported(mob)
        && (mob.getType() != EntityType.SPIDER && mob.getType() != EntityType.CAVE_SPIDER
            || mob.getTarget() instanceof Lumberton
            || mob.getLightLevelDependentMagicValue() < .5f);
  }

  @SubscribeEvent
  public static void join(EntityJoinLevelEvent event) {
    if (!(event.getLevel() instanceof ServerLevel)
        || !(event.getEntity() instanceof Mob mob)
        || !supported(mob)) return;
    mob.targetSelector.addGoal(
        3,
        new NearestAttackableTargetGoal<Lumberton>(
            mob, Lumberton.class, 10, true, false, target -> target.isAlive() && aggressive(mob)) {
          @Override
          public boolean canContinueToUse() {
            if ((mob.getType() == EntityType.SPIDER || mob.getType() == EntityType.CAVE_SPIDER)
                && mob.getLightLevelDependentMagicValue() >= .5f
                && mob.getRandom().nextInt(100) == 0) {
              mob.setTarget(null);
              return false;
            }
            return super.canContinueToUse();
          }
        });
  }

  private final Lumberton worker;
  private Mob danger;
  private long clearAt, nextScan;
  private ShelterFinder.Place shelter;
  private final ShelterFinder shelters;
  public boolean escaping;
  private boolean stayingInside;
  private Vec3 shelterProgress;
  private long shelterMovedAt;

  public static boolean afterDusk(ServerLevel level) {
    return level.dimensionType().hasSkyLight() && !level.dimensionType().hasFixedTime()
        && Math.floorMod(level.getDayTime(), 24000L) >= 12000;
  }

  public boolean stayingInside() { return stayingInside; }


  public Threats(Lumberton worker) {
    this.worker = worker;
    shelters = new ShelterFinder(worker);
  }

  public Mob nearest(int range) {
    return worker
        .level()
        .getEntitiesOfClass(
            Mob.class,
            worker.getBoundingBox().inflate(range),
            m ->
                m.isAlive()
                    && (worker.isGuard() ? guardTarget(worker, m)
                        : m.getTarget() == worker || aggressive(m) && worker.hasLineOfSight(m)))
        .stream()
        .min(Comparator.comparingDouble(worker::distanceToSqr))
        .orElse(null);
  }

  public boolean tick() {
    if (worker.isGuard()) {
      if (escaping) worker.resetWorkPath();
      escaping = stayingInside = false;
      shelter = null;
      shelters.release();
      return false;
    }
    if (worker.owner == null || worker.operating() == 0) return false;
    var level = (ServerLevel) worker.level();
    boolean night = afterDusk(level);
    if (level.getGameTime() >= nextScan) {
      nextScan = level.getGameTime() + 10;
      danger = nearest(16);
      if (worker.getLastHurtByMob() instanceof Mob attacker
          && attacker.isAlive()
          && worker.tickCount - worker.getLastHurtByMobTimestamp() < 100) danger = attacker;
      if (danger != null) clearAt = level.getGameTime() + 80;
    }
    if (shelter != null && !DoorSafety.safeToOpen(worker, shelter.door()))
      clearAt = level.getGameTime() + 80;
    if (!night && danger == null && level.getGameTime() >= clearAt) {
      if (escaping) worker.resetWorkPath();
      escaping = false;
      stayingInside = false;
      shelter = null;
      shelters.release();
      return false;
    }
    if (!escaping) {
      worker.forestryHelp.release();
      worker.hunting.release();
      worker.ranching.release();
      worker.fishing.release();
      worker.clearChop();
      worker.farming.release();
      worker.building.release();
      worker.mining.releaseWork();
      worker.running.release();
      worker.getNavigation().stop();
      escaping = true;
      if (worker.getVehicle() instanceof Machine machine) {
        machine.halt(night ? "Operator sheltering for the night" : "Operator escaping danger");
        Vec3 exit = machine.getDismountLocationForPassenger(worker);
        worker.stopRiding();
        worker.setPos(exit);
      }
    }
    if (worker.mining.returnToSurface()) return true;
    if (shelter != null && !shelters.valid(shelter)) {
      shelters.release(); shelter = null; stayingInside = false;
    }
    if (shelter == null) {
      shelter = shelters.find();
      shelterProgress = worker.position();
      shelterMovedAt = level.getGameTime();
    }
    if (shelter != null && !stayingInside) {
      if (shelterProgress == null || worker.position().distanceToSqr(shelterProgress) > .25) {
        shelterProgress = worker.position(); shelterMovedAt = level.getGameTime();
      } else if (level.getGameTime() - shelterMovedAt >= 200) {
        shelters.reject(shelter);
        shelter = null;
        worker.resetWorkPath();
      }
    }
    if (shelter != null) {
      if (worker.distanceToSqr(Vec3.atCenterOf(shelter.door())) < 9
          && worker.position().distanceToSqr(Vec3.atBottomCenterOf(shelter.inside())) >= .49)
        for (BlockPos p :
            BlockPos.betweenClosed(
                shelter.door().offset(-1, 0, -1), shelter.door().offset(1, 0, 1))) {
          var state = level.getBlockState(p);
          if (DoorBlock.isWoodenDoor(level, p)
              && DoorSafety.safeToOpen(worker, p)
              && state.getValue(DoorBlock.HALF)
                  == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER)
            worker.doors.open(p);
        }
      if (WorkerMovement.walk(worker, shelter.inside(), night ? "Going indoors for the night" : "Taking shelter in nearby building")) {
        stayingInside = true;
        ((WorkerMoveControl) worker.getMoveControl()).stop();
        worker.state(night ? "Sheltering for the night - resumes at dawn" : "Sheltering from danger");
        for (BlockPos p :
            BlockPos.betweenClosed(
                shelter.inside().offset(-6, -1, -6), shelter.inside().offset(6, 1, 6))) {
          if (!level.hasChunkAt(p)) continue;
          var state = level.getBlockState(p);
          if (DoorBlock.isWoodenDoor(level, p) && state.getBlock() instanceof DoorBlock door
              && state.getValue(DoorBlock.OPEN)
              ) worker.doors.closeWhenClear(p);
        }
      }
      else stayingInside = false;
    } else if (danger != null && level.getGameTime() % 20 == 0) {
      Vec3 away = worker.position().subtract(danger.position()).normalize().scale(6);
      BlockPos escape = worker.blockPosition().offset((int) away.x, 0, (int) away.z);
      if (MiningRules.supported(level, escape))
        WorkerMovement.walk(worker, escape, "Escaping danger");
      else worker.state("Danger — no safe path");
    }
    return true;
  }
}
