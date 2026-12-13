package dev.automatons;

import dev.luminancy.Luminall;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;

/** Damage crossing and recovery are saved independently of patrol/assignment/recall state. */
public final class GuardEmergency {
  private final Lumberton worker;
  public boolean recovering;
  private BlockPos refuge;
  private long nextSearch;

  public GuardEmergency(Lumberton worker) {
    this.worker = worker;
  }

  public CompoundTag save() {
    var n = new CompoundTag();
    n.putBoolean("Recovering", recovering);
    if (refuge != null) n.putLong("Refuge", refuge.asLong());
    return n;
  }

  public void load(CompoundTag n) {
    recovering = n.getBoolean("Recovering");
    refuge = n.contains("Refuge") ? BlockPos.of(n.getLong("Refuge")) : null;
  }

  public void damaged(float before) {
    if (!worker.isGuard()
        || !worker.isAlive()
        || recovering
        || before <= TownBalance.BURST_THRESHOLD
        || worker.getHealth() > TownBalance.BURST_THRESHOLD) return;
    recovering = true;
    refuge = null;
    worker.setTarget(null);
    worker.stopUsingItem();
    worker.resetWorkPath();
    int reserve = (int) Math.ceil(WorkerEnergy.CAPACITY * TownBalance.BURST_RESERVE);
    int old = worker.operating();
    worker.operating(Math.min(old, reserve));
    int spent = old - worker.operating();
    if (spent <= 0) return;
    ServerLevel level = (ServerLevel) worker.level();
    float damage = spent / 1000f * TownBalance.BURST_DAMAGE_PER_LUMINA;
    for (Mob enemy :
        level.getEntitiesOfClass(
            Mob.class, worker.getBoundingBox().inflate(TownBalance.BURST_RADIUS))) {
      if (!Threats.guardTarget(worker, enemy)
          || enemy instanceof Animal animal
              && (AnimalTasks.managed(animal)
                  || animal instanceof OwnableEntity owned && owned.getOwnerUUID() != null)
          || enemy instanceof TamableAnimal tame && tame.isTame()
          || worker.isAlliedTo(enemy)
          || worker.distanceToSqr(enemy) > TownBalance.BURST_RADIUS * TownBalance.BURST_RADIUS)
        continue;
      if (enemy.hurt(worker.damageSources().mobAttack(worker), damage)) {
        Vec3 out = enemy.position().subtract(worker.position());
        enemy.knockback(1.6, -out.x, -out.z);
        enemy.hurtMarked = true;
      }
    }
    var effect = new CompoundTag();
    effect.putDouble("X", worker.getX());
    effect.putDouble("Y", worker.getY() + worker.getBbHeight() * .5);
    effect.putDouble("Z", worker.getZ());
    Network.CHANNEL.send(
        PacketDistributor.TRACKING_ENTITY.with(() -> worker), new Network.ClientData(9, 0, effect));
    // One authored impact/ring/tail mix: loud without stacking three overlapping sound events.
    level.playSound(
        null,
        worker.blockPosition(),
        Automatons.BURST_SOUND.get(),
        SoundSource.HOSTILE,
        TownBalance.BURST_VOLUME,
        1);
    level.sendParticles(
        new net.minecraft.core.particles.DustParticleOptions(
            new org.joml.Vector3f(.7f, .25f, 1), 1.2f),
        worker.getX(),
        worker.getY() + 1,
        worker.getZ(),
        20,
        .8,
        .8,
        .8,
        .05);
  }

  public void rearm() {
    if (recovering
        && worker.getHealth() >= worker.getMaxHealth() * TownBalance.BURST_REARM
        && worker.operating() >= WorkerEnergy.CAPACITY * TownBalance.BURST_REARM) {
      recovering = false;
      refuge = null;
    }
  }

  /** Also used by the 20-HP tower retreat when no tower is currently reachable. */
  public boolean retreatFromThreat() {
    return retreatFromThreat(worker.threats.nearest(24));
  }

  boolean retreatFromThreat(Mob threat) {
    worker.setTarget(null);
    worker.stopUsingItem();
    ServerLevel level = (ServerLevel) worker.level();
    if (threat != null && (worker.threats.hidingFromCreeper() || worker.distanceToSqr(threat) < 16 * 16)) {
      if (level.getGameTime() >= nextSearch || refuge == null) {
        nextSearch = level.getGameTime() + 40;
        Vec3 away = worker.position().subtract(threat.position()).multiply(1, 0, 1).normalize();
        List<BlockPos> candidates = new ArrayList<>();
        for (int radius : new int[] {8, 14, 20})
          for (int turn = -2; turn <= 2; turn++) {
            Vec3 offset = away.yRot(turn * .4f).scale(radius);
            BlockPos at = worker.blockPosition().offset((int) offset.x, 0, (int) offset.z);
            if (!level.hasChunkAt(at)) continue;
            at =
                level.getHeightmapPos(
                    net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                    at);
            if (worker.guarding.surfaceSafe(at)) candidates.add(at);
          }
        candidates.sort(Comparator.comparingDouble(p -> -threat.distanceToSqr(Vec3.atCenterOf(p))));
        refuge = candidates.stream().filter(p -> worker.canReach(p)).findFirst().orElse(null);
      }
      if (refuge != null)
        WorkerMovement.walkGround(worker, refuge, "Emergency retreat — seeking outdoor safety");
      else worker.state("Emergency retreat — outdoor route blocked");
      // A carried bottle may be drunk while moving; no trip back toward the attacker.
      if (worker.operating() < WorkerEnergy.CAPACITY * TownBalance.BURST_REARM)
        worker.energy.drink(false);
      return true;
    }
    return false;
  }

  public boolean tick() {
    rearm();
    if (!worker.isGuard() || !recovering) return false;
    worker.setTarget(null);
    worker.stopUsingItem();
    if (retreatFromThreat()) return true;
    if (worker.operating() < WorkerEnergy.CAPACITY * TownBalance.BURST_REARM) {
      if (worker.energy.drink(false)) return true;
      Station supply = worker.guarding.rechargePoint();
      if (supply != null && WorkSupplies.take(worker, supply, Luminall.BOTTLE.get(), 1))
        return true;
    }
    if (worker.towerVisit.canHealWithCharge()) {
      worker.towerVisit.healWithCharge();
      worker.getNavigation().stop();
      worker.state("Healing with charge - no available Guard Tower");
      return true;
    }
    if (worker.getHealth() < worker.getMaxHealth() * TownBalance.BURST_REARM
        && worker.healingVisit.tick()) return true;
    if (worker.operating() <= WorkerEnergy.LOW) return false;
    var home = WorldData.get((ServerLevel) worker.level()).homes.get(worker.homeId);
    worker.guarding.tick(home != null && home.recalled());
    return true;
  }
}
