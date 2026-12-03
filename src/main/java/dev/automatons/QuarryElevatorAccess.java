package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Mining requests a physical ride; ordinary navigation never treats an empty lift well as floor.
 */
public final class QuarryElevatorAccess {
  static void stopMotion(Lumberton worker) {
    worker.getNavigation().stop();
    ((WorkerMoveControl) worker.getMoveControl()).stop();
    worker.setDeltaMovement(Vec3.ZERO);
  }

  private static Station quarry(Lumberton worker) {
    if (!(worker.level() instanceof ServerLevel) || worker.job() != WorkerJob.QUARRYTON)
      return null;
    Station site = worker.station();
    return site != null && site.mine != null && site.mine.quarry != null && site.project() != null
        ? site
        : null;
  }

  public static boolean boarding(Lumberton worker) {
    Station site = quarry(worker);
    QuarryElevator lift = site == null ? null : QuarryElevator.get(site);
    return lift != null && lift.boarding(worker);
  }

  /** Enforce the shaft boundary on actual movement, including pushes and stale final steps. */
  static Vec3 clip(Lumberton worker, Vec3 movement) {
    if (worker.elevatorStep
        || worker.getVehicle() instanceof QuarryElevator
        || movement.horizontalDistanceSqr() == 0) return movement;
    Station site = quarry(worker);
    if (site == null || site.mine.quarry.elevatorFootprint.isEmpty()) return movement;
    var cells = site.mine.quarry.elevatorFootprint;
    AABB zone = new AABB(cells.get(0));
    for (BlockPos p : cells) zone = zone.minmax(new AABB(p));
    double fraction = QuarryAccess.entry(worker.getBoundingBox(), movement, zone);
    return fraction == 1
        ? movement
        : new Vec3(movement.x * fraction, movement.y, movement.z * fraction);
  }

  /** Only the docked elevator controller may walk a miner onto or off its supported deck. */
  static void step(Lumberton worker, QuarryElevator lift, Vec3 movement) {
    if (lift == null || lift.moving() || Math.abs(worker.getY() - lift.getY() - 1) > .2) return;
    stopMotion(worker);
    worker.elevatorStep = true;
    try {
      worker.move(MoverType.SELF, movement);
    } finally {
      worker.elevatorStep = false;
    }
  }

  /**
   * Recover already trapped occupants locally, without a new world-wide recall or terrain edits.
   */
  static boolean recover(Lumberton worker) {
    if (!worker.isAlive() || worker.packing || worker.isPassenger() || worker.elevatorStep)
      return false;
    Station site = quarry(worker);
    QuarryElevator lift = site == null ? null : QuarryElevator.get(site);
    if (lift == null || lift.controlled(worker)) return false;
    return lift.recoverStranded(worker);
  }

  public static boolean travel(Lumberton worker, boolean up) {
    Station station = worker.station();
    if (station == null || station.mine == null || station.mine.quarry == null) return false;
    QuarryElevator lift = QuarryElevator.get(station);
    if (lift == null) {
      worker.getNavigation().stop();
      worker.state("Quarry elevator unavailable");
      return true;
    }
    return lift.travel(worker, up);
  }

  public static boolean tickRide(Lumberton worker) {
    if (worker.getVehicle() instanceof QuarryElevator lift) {
      worker.getNavigation().stop();
      ((WorkerMoveControl) worker.getMoveControl()).stop();
      worker.setDeltaMovement(Vec3.ZERO);
      worker.fallDistance = 0;
      if (!worker.level().isClientSide) {
        worker.energy.passiveTick();
        worker.state(lift.riderStatus());
      }
      return true;
    }
    if (worker.elevatorExit == null || worker.level().isClientSide) return false;
    Vec3 destination = Vec3.atBottomCenterOf(worker.elevatorExit),
        delta = destination.subtract(worker.position());
    worker.getNavigation().stop();
    ((WorkerMoveControl) worker.getMoveControl()).stop();
    worker.setNoGravity(false);
    worker.fallDistance = 0;
    // The whole body must clear the deck, not just reach vanilla's broad arrival radius.
    if (delta.lengthSqr() < .004) {
      worker.elevatorExit = null;
      return false;
    }
    if (Math.abs(delta.y) > 1.1) {
      worker.elevatorExit = null;
      return false;
    }
    Station site = quarry(worker);
    step(
        worker,
        site == null ? null : QuarryElevator.get(site),
        delta.normalize().scale(Math.min(.12, delta.length())));
    worker.state("Leaving quarry elevator");
    return true;
  }

  public static boolean unsafeShaft(Lumberton worker, BlockPos node) {
    if (!(worker.level() instanceof ServerLevel level) || worker.job() != WorkerJob.QUARRYTON)
      return false;
    Station station = worker.station();
    if (station == null
        || station.project() == null
        || station.project().purpose != WorksitePurpose.QUARRY) return false;
    // Boarding is controlled explicitly. A walking route must never cross an open well,
    // even when a cached path was planned before the platform left.
    if (station.mine != null && station.mine.quarry != null)
      return station.mine.quarry.accessCell(station.mine, node);
    return new QuarryElevatorLayout(station.project(), level).column(node);
  }

  /** At most six real mining actions per layer; the old stop remains valid until all are ready. */
  static boolean extend(Lumberton worker, Station station) {
    return extend(worker, station, false);
  }

  static boolean extend(Lumberton worker, Station station, boolean returning) {
    var level = (ServerLevel) worker.level();
    var mine = station.mine;
    var quarry = mine.quarry;
    var lift = QuarryElevator.get(station);
    var layout = new QuarryElevatorLayout(station.project(), level);
    if (lift == null) {
      worker.state("Quarry elevator unavailable");
      return false;
    }
    if (!lift.atUpper() || !lift.getPassengers().isEmpty()) {
      worker.state("Waiting for elevator to clear excavation");
      return false;
    }
    int desired = layout.lowerFloor(level, quarry);
    int current = layout.top - quarry.elevatorDepth;
    if (desired == Integer.MIN_VALUE) {
      worker.state("Elevator approaches must share a clear floor level");
      return false;
    }
    if (desired >= current) return true;
    // Election is independent of entity tick order; retain a progressing worker's lease.
    Lumberton selected =
        quarry.extensionWorker == null
            ? null
            : level.getEntity(quarry.extensionWorker) instanceof Lumberton live ? live : null;
    if (selected == null
        || level.getGameTime() >= quarry.extensionUntil
        || !canExtend(selected, station, layout, current - 1, returning)) {
      Vec3 destination = layout.center(desired + 1);
      selected =
          station.workers.stream()
              .map(level::getEntity)
              .filter(e -> e instanceof Lumberton)
              .map(e -> (Lumberton) e)
              .filter(w -> canExtend(w, station, layout, current - 1, returning))
              .min(
                  Comparator.<Lumberton>comparingDouble(w -> w.distanceToSqr(destination))
                      .thenComparing(Lumberton::getUUID))
              .orElse(null);
      quarry.extensionWorker = selected == null ? null : selected.getUUID();
      quarry.extensionUntil = level.getGameTime() + 80;
      station.setChanged();
    }
    if (selected != worker) {
      worker.state(
          selected == null
              ? "No available miner for elevator excavation"
              : "Another miner is extending elevator");
      return false;
    }
    quarry.extensionUntil = level.getGameTime() + 80;
    int next = current - 1;
    if (next < level.getMinBuildHeight()) {
      worker.state("Elevator reached minimum depth");
      return false;
    }
    BlockPos work = layout.lower.get(0).atY(desired + 1);
    // The first layer can be mined safely from the upper side landing. Deeper extensions
    // are serviced by a Quarryton already on the pit floor, never by stepping into the well.
    if (next >= layout.top - 2
        && worker.getY() >= layout.top + .8
        && !quarry.contains(worker.blockPosition())) work = layout.upper.get(0);
    if (!MiningRules.supported(level, work)
        || !level.getBlockState(work).getCollisionShape(level, work).isEmpty()) {
      worker.state("Elevator lower landing blocked");
      return false;
    }
    Vec3 approach = Vec3.atBottomCenterOf(work).subtract(worker.position());
    if (Math.abs(approach.y) > .2 || approach.horizontalDistanceSqr() > .49) {
      // Vanilla's endpoint tolerance can stop a worker straddling the old and newly
      // mined floor. Finish the short supported step before reaching into the well.
      if (approach.y >= -1.05 && approach.y < -.2 && approach.horizontalDistanceSqr() < 2.25) {
        worker.getNavigation().stop();
        ((WorkerMoveControl) worker.getMoveControl()).stop();
        Vec3 horizontal = new Vec3(approach.x, 0, approach.z);
        if (horizontal.lengthSqr() > .0001)
          worker.move(
              MoverType.SELF, horizontal.normalize().scale(Math.min(.1, horizontal.length())));
        worker.state("Stepping onto elevator excavation landing");
      } else WorkerMovement.walk(worker, work, "Walking to elevator excavation");
      return false;
    }
    final BlockPos stance = work;
    for (int digY = current - 1; digY >= desired; digY--)
      for (BlockPos column :
          layout.floor.stream()
              .sorted(Comparator.comparingDouble(p -> p.distSqr(stance)))
              .toList()) {
        BlockPos cell = column.atY(digY);
        if (!level.hasChunkAt(cell)) {
          worker.state("Elevator excavation unloaded");
          return false;
        }
        if (!level.getFluidState(cell).isEmpty()) {
          worker.state("Fluid blocks elevator extension");
          return false;
        }
        if (level.getBlockState(cell).isAir()) continue;
        worker.mining.elevatorCut(station, cell);
        station.changed();
        return false;
      }
    // All six cells and a supported, clear walk-on landing must be ready together.
    if (!level.noCollision(
        worker,
        worker.getDimensions(worker.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(work)))) {
      worker.state("Elevator lower landing blocked");
      return false;
    }
    // Publish only the fully excavated, flush stop, even if a legacy well needs several layers.
    quarry.elevatorDepth = layout.top - desired;
    quarry.extensionWorker = null;
    quarry.extensionUntil = 0;
    station.changed();
    WorldData.get(level).setDirty();
    return true;
  }

  private static boolean canExtend(
      Lumberton worker, Station site, QuarryElevatorLayout layout, int next, boolean returning) {
    return worker.isAlive()
        && worker.authorized
        && !worker.packing
        && !worker.isPassenger()
        && worker.elevatorExit == null
        && worker.operating() > 0
        && worker.getTarget() == null
        && worker.job() == WorkerJob.QUARRYTON
        && Objects.equals(worker.owner, site.owner)
        && Objects.equals(worker.totemId, site.identity)
        && (returning || !site.recalled)
        && !site.mine.paused
        && worker.mining.availableForElevator(returning)
        && worker.mining.carried(net.minecraft.world.item.Items.TORCH) > 0
        && (site.mine.quarry.contains(worker.blockPosition())
                && !layout.column(worker.blockPosition())
            || next >= layout.top - 2 && worker.getY() >= layout.top + .8);
  }
}
