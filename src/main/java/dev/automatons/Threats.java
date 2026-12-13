package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Shared monster classification and profession danger detection. */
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
    if (ignoresPhantom(guard, mob)) return false;
    return supported(mob)
        || guard.guarding != null && guard.guarding.calledToDefend(mob)
        || mob.getTarget() instanceof net.minecraft.world.entity.player.Player
        || mob.getTarget() instanceof Lumberton
        || playerAttackers.getOrDefault(mob, 0L) > mob.level().getGameTime()
        || guard.getLastHurtByMob() == mob
            && guard.tickCount - guard.getLastHurtByMobTimestamp() < 1200;
  }
  static boolean ignoresPhantom(Lumberton guard, Mob mob) {
    return guard.isGuard() && mob instanceof net.minecraft.world.entity.monster.Phantom
        && mob.getTarget() != guard
        && !(guard.getLastHurtByMob() == mob
            && guard.tickCount - guard.getLastHurtByMobTimestamp() < 1200);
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
    return !(entity instanceof Lumberton) && (entity instanceof net.minecraft.world.entity.monster.Enemy
        || entity.getType().getCategory() == MobCategory.MONSTER);
  }

  public static boolean aggressive(Mob mob) {
    return supported(mob) && HostileWorkerAI.aggressive(mob, null);
  }

  @SubscribeEvent
  public static void join(EntityJoinLevelEvent event) {
    if (!(event.getLevel() instanceof ServerLevel)
        || !(event.getEntity() instanceof Mob mob)
        || !supported(mob)) return;
    HostileWorkerAI.install(mob);
  }

  @SubscribeEvent
  public static void nativeAttackTick(net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent event) {
    if (event.getEntity() instanceof Mob mob && mob.level() instanceof ServerLevel
        && supported(mob) && !mob.isNoAi() && mob.isAlive()) HostileWorkerAI.tick(mob);
  }

  private final Lumberton worker;
  private Mob danger;
  private Mob shelterIntruder;
  private long clearAt, nextScan;
  private long attackUntil;
  private Creeper creeper;
  private long seenUntil;
  private BuildingProject nightHouse;

  boolean restingAtHome() { return nightHouse != null && stayingInside; }

  void seenBy(Creeper observer) {
    if (worker.operating() == 0 || worker.packing) return;
    boolean alreadySpotted = hidingFromCreeper();
    if (!alreadySpotted) {
      worker.mourning.interruptForDanger();
      if (worker.patientBed.active()) worker.patientBed.release();
      if (!escaping) attacked();
      worker.guarding.attacked(observer);
    }
    if (!alreadySpotted || !creeper.isAlive() || worker.distanceToSqr(observer) <= worker.distanceToSqr(creeper)
        || !creeper.getSensing().hasLineOfSight(worker)) creeper = observer;
    seenUntil = worker.level().getGameTime() + 100;
    attackUntil = clearAt = seenUntil;
  }

  boolean hidingFromCreeper() {
    if (creeper == null) return false;
    long now = worker.level().getGameTime();
    // Finish the trip when a corner or the doorway itself breaks line of sight.
    return now < seenUntil || now < seenUntil + 800
        && (worker.isGuard() ? worker.towerVisit.approachingShelter() : shelter != null && !stayingInside);
  }

  void attacked() {
    attackUntil = worker.level().getGameTime() + 100;
    clearAt = attackUntil;
    nextScan = 0;
    nightHouse = null;
    shelter = null;
    stayingInside = false;
    shelters.restart();
  }

  boolean attackedRecently() { return worker.level().getGameTime() < attackUntil || hidingFromCreeper(); }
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

  public static boolean nightOrStorm(ServerLevel level) {
    return afterDusk(level) || level.isThundering();
  }

  public boolean stayingInside() { return stayingInside; }

  boolean blocksEscape(BlockPos feet) {
    if (!escaping || shelterIntruder == null || !shelterIntruder.isAlive()) return false;
    Vec3 point = Vec3.atBottomCenterOf(feet);
    // A worker already next to the intruder must still be able to move away.
    return point.distanceToSqr(shelterIntruder.position()) < worker.distanceToSqr(shelterIntruder)
        && worker.getDimensions(worker.getPose()).makeBoundingBox(point)
            .intersects(shelterIntruder.getBoundingBox().inflate(.3));
  }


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
                        : m.getTarget() == worker || supported(m)
                            && HostileWorkerAI.aggressive(m, worker) && worker.hasLineOfSight(m)))
        .stream()
        .sorted(Comparator.comparingDouble(worker::distanceToSqr))
        .filter(m -> !worker.isGuard() || worker.combat.canEngage(m))
        .findFirst()
        .orElse(null);
  }

  public boolean tick() {
    boolean spotted = hidingFromCreeper();
    if (!spotted) creeper = null;
    if (worker.isGuard() || worker.owner == null && !spotted) {
      if (spotted) {
        if (worker.towerVisit.tick()) return true;
        worker.emergency.retreatFromThreat(creeper);
        return true;
      }
      if (escaping) worker.resetWorkPath();
      escaping = stayingInside = false;
      shelter = null;
      shelterIntruder = null;
      shelters.release();
      return false;
    }
    if (worker.operating() == 0) return false;
    var level = (ServerLevel) worker.level();
    boolean night = afterDusk(level);
    boolean storm = level.isThundering();
    if (level.getGameTime() >= nextScan) {
      nextScan = level.getGameTime() + 10;
      danger = spotted ? creeper : nearest(16);
      if (worker.getLastHurtByMob() instanceof Mob attacker
          && attacker.isAlive()
          && worker.tickCount - worker.getLastHurtByMobTimestamp() < 100) danger = attacker;
      if (danger != null) clearAt = level.getGameTime() + 80;
      if (shelter != null && shelters.valid(shelter)) {
        Mob intruder = shelters.intruder(shelter);
        if (intruder != null) {
          shelterIntruder = danger = intruder;
          clearAt = level.getGameTime() + 80;
          shelters.reject(shelter);
          shelter = null;
          stayingInside = false;
          worker.resetWorkPath();
        }
      }
    }
    if (nightHouse == null && shelter != null && !DoorSafety.safeToOpen(worker, shelter.door(), false))
      clearAt = level.getGameTime() + 80;
    boolean emergency = danger != null || level.getGameTime() < clearAt;
    var residence = Housing.residence(worker);
    var home = night && !storm && !emergency ? residence : null;
    if (residence != null && (worker.job() == WorkerJob.RUNNERTON || worker.job() == WorkerJob.CRAFTERTON)
        && (night || storm || emergency)) {
      var network = WorldData.get(level).logistics.get(worker.homeId);
      var parcel = network == null ? null : network.parcels.get(worker.getUUID());
      if (parcel != null) {
        // Keep the physical cargo and its pickup reservation together until work resumes.
        parcel.touched = level.getGameTime();
        if (home != null && !parcel.returning && parcel.request.contains(":rescue:")) return false;
      }
    }
    if (home != null && (worker.healing.responding() || worker.patientBed.active())) {
      nightHouse = null;
      stayingInside = false;
      return false;
    }
    if (nightHouse != home) {
      nightHouse = home;
      shelter = null;
      stayingInside = false;
      shelters.restart();
      worker.resetWorkPath();
    }
    if (!night && !storm && danger == null && level.getGameTime() >= clearAt
        && (shelterIntruder == null || !shelterIntruder.isAlive() || stayingInside)) {
      if (escaping) worker.resetWorkPath();
      escaping = false;
      stayingInside = false;
      shelter = null;
      shelterIntruder = null;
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
      if (residence == null) worker.running.release();
      worker.getNavigation().stop();
      escaping = true;
      if (worker.getVehicle() instanceof Machine machine) {
        machine.halt(storm ? "Operator sheltering from storm"
            : night ? "Operator sheltering for the night" : "Operator escaping danger");
        Vec3 exit = machine.getDismountLocationForPassenger(worker);
        worker.stopRiding();
        worker.setPos(exit);
      }
    }
    if (worker.mining.returnToSurface()) return true;
    if (home != null) {
      if (!level.hasChunkAt(home.anchor)) {
        WorkerMovement.walk(worker, home.anchor, "Going home");
        return true;
      }
      var target = new ShelterFinder.Place(home.entrance(level), Housing.restPosition(worker, home));
      if (!shelters.valid(target)) {
        stayingInside = false;
        worker.state("Home resting space blocked");
        return true;
      }
      shelter = target;
    }
    if (shelter != null && !shelters.valid(shelter)) {
      shelters.release(); shelter = null; stayingInside = false;
    }
    if (shelter == null) {
      shelter = shelters.find(emergency);
      shelterProgress = worker.position();
      shelterMovedAt = level.getGameTime();
    }
    if (home == null && shelter != null && !stayingInside) {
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
      if (WorkerMovement.walk(worker, shelter.inside(), home != null ? "Going home" : storm ? "Going indoors for storm"
          : night ? "Going indoors for the night" : "Taking shelter in nearby building")) {
        stayingInside = true;
        ((WorkerMoveControl) worker.getMoveControl()).stop();
        worker.state(home != null ? "Resting at home" : storm ? "Sheltering from storm"
            : night ? "Sheltering for the night - resumes at dawn" : "Sheltering from danger");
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
