package dev.automatons;

import java.util.HashSet;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.util.FakePlayer;

/** A passing greeting uses only the head and one arm. It never owns movement or a work task. */
public final class WorkerWave {
  public static final int DURATION = 26;
  static final int REPLY_DELAY = 8;
  private static final int RANGE = 6;
  private static final int MIN_COOLDOWN = 45 * 20;
  private static final int MAX_COOLDOWN = 90 * 20;
  private static final int SCAN_INTERVAL = 12;
  private static final WeakHashMap<Player, Long> playerCooldowns = new WeakHashMap<>();

  private final Lumberton worker;
  private final Set<Integer> encounters = new HashSet<>();
  private LivingEntity target;
  private long nextGreeting;

  WorkerWave(Lumberton worker) {
    this.worker = worker;
  }

  private boolean available() {
    return worker.isAlive() && !worker.isNoAi() && !worker.packing && !worker.deploying
        && !worker.isPassenger() && !worker.isSleeping() && !worker.patientBed.active()
        && !worker.isInvisible() && worker.onGround() && !worker.isInWater() && !worker.isOnFire() && worker.hurtTime == 0
        && worker.operating() > WorkerEnergy.LOW && !worker.combat.busy() && !worker.threats.attackedRecently()
        && worker.getTarget() == null && !worker.isUsingItem() && !worker.swinging
        && worker.chopTarget() == null && worker.fishingPose() == 0
        && !worker.building.controlsLook() && !worker.landscaping.controlsLook();
  }

  private static boolean moving(LivingEntity entity) {
    double dx = entity.getX() - entity.xo, dz = entity.getZ() - entity.zo;
    return dx * dx + dz * dz > .0004 || entity.getDeltaMovement().horizontalDistanceSqr() > .0004;
  }

  void tick() {
    long now = worker.level().getGameTime();
    if (target != null) {
      if (now >= worker.waveStart() + DURATION || !available() || !target.isAlive()
          || target.isRemoved() || target.level() != worker.level() || target.isInvisible()
          || target.isSpectator() || worker.distanceToSqr(target) > 100 || !worker.hasLineOfSight(target)) {
        target = null;
        worker.waveStart(-1);
      }
      return;
    }
    if (now < nextGreeting || (worker.tickCount + worker.getId()) % SCAN_INTERVAL != 0 || !available()) return;

    var neighbors = worker.level().getEntitiesOfClass(LivingEntity.class, worker.getBoundingBox().inflate(RANGE),
        entity -> entity != worker && (entity instanceof Lumberton || entity instanceof Player));
    encounter(neighbors, now);
  }

  void encounter(Iterable<? extends LivingEntity> neighbors, long now) {
    Set<Integer> nearby = new HashSet<>();
    for (var person : neighbors) {
      if (worker.distanceToSqr(person) > RANGE * RANGE || !person.isAlive() || person.isSpectator()
          || person.isInvisible() || !worker.hasLineOfSight(person)) continue;
      nearby.add(person.getId());
      if (encounters.contains(person.getId()) || target != null || now < nextGreeting) continue;
      if (person instanceof Lumberton peer) {
        // One roll per pair even when both walkers scan on the same tick.
        if (worker.getId() > peer.getId() || !moving(worker) && !moving(peer)
            || peer.wave.target != null || now < peer.wave.nextGreeting || !peer.wave.available()
            || !peer.hasLineOfSight(worker)) continue;
      } else if (!(person instanceof Player player) || person instanceof FakePlayer
          || now < playerCooldowns.getOrDefault(player,0L)) continue;
      encounters.add(person.getId());
      int waveOdds = person instanceof Player ? 2 : 4;
      if (worker.getRandom().nextInt(waveOdds) != 0) continue;
      begin(person,now);
      if (person instanceof Lumberton peer) peer.wave.begin(worker,now + REPLY_DELAY);
      else playerCooldowns.put((Player)person,nextGreeting);
    }
    encounters.retainAll(nearby);
  }

  private void begin(LivingEntity recipient, long start) {
    target = recipient;
    worker.waveStart(start);
    nextGreeting = start + MIN_COOLDOWN + worker.getRandom().nextInt(MAX_COOLDOWN - MIN_COOLDOWN + 1);
  }

  boolean looking() {
    return target != null && worker.level().getGameTime() >= worker.waveStart();
  }

  void look() {
    worker.getLookControl().setLookAt(target,30,25);
  }
}
