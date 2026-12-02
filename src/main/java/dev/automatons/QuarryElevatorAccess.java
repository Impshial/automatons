package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

/**
 * Mining requests a physical ride; ordinary navigation never treats an empty lift well as floor.
 */
public final class QuarryElevatorAccess {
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
    worker.move(MoverType.SELF, delta.normalize().scale(Math.min(.12, delta.length())));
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
    if (quarry.extensionWorker != null
        && !quarry.extensionWorker.equals(worker.getUUID())
        && level.getGameTime() < quarry.extensionUntil
        && level.getEntity(quarry.extensionWorker) instanceof Lumberton other
        && other.isAlive()
        && Objects.equals(other.totemId, station.identity)) {
      worker.state("Waiting for elevator excavation");
      return false;
    }
    quarry.extensionWorker = worker.getUUID();
    quarry.extensionUntil = level.getGameTime() + 80;
    int next = layout.top - quarry.elevatorDepth - 1;
    if (next < level.getMinBuildHeight()) {
      worker.state("Elevator reached minimum depth");
      return false;
    }
    // A partially completed layer may leave either the old or new ground height at the approach.
    BlockPos work = layout.lower.get(0).atY(next + 1);
    if (!MiningRules.supported(level, work)
        || !level.getBlockState(work).getCollisionShape(level, work).isEmpty()) {
      worker.state("Elevator lower landing blocked");
      return false;
    }
    if (worker.getY() > work.getY() + 1.2) {
      if (travel(worker, false)) return false;
    }
    if (worker.position().distanceToSqr(Vec3.atBottomCenterOf(work)) > 1.2) {
      WorkerMovement.walk(worker, work, "Walking to elevator excavation");
      return false;
    }
    for (BlockPos column :
        layout.floor.stream().sorted(Comparator.comparingDouble(p -> p.distSqr(work))).toList()) {
      BlockPos cell = column.atY(next);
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
    quarry.elevatorDepth++;
    quarry.extensionWorker = null;
    quarry.extensionUntil = 0;
    station.changed();
    WorldData.get(level).setDirty();
    return true;
  }
}
