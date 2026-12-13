package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.*;

/** Temporary work interruption. Assignments, inventories and delivery parcels remain owned. */
public final class Mourning {
  private final Lumberton w;
  private Graves.Visit active;
  private Vec3 progress;
  private long movedAt, nextPlan;

  public Mourning(Lumberton worker) { w = worker; }
  public boolean active() { return active != null; }

  void interruptForDanger() {
    var journal = Graves.get((ServerLevel) w.level());
    var visit = journal.next(w);
    if (visit != null && visit.arrived) {
      visit.arrived = false;
      journal.setDirty();
    }
    if (active != null) cancel(active.grave);
    w.mourningPose(false);
  }

  public void cancel(BlockPos grave) {
    if (active == null || !active.grave.equals(grave)) return;
    active = null;
    progress = null;
    w.mourningPose(false);
    w.setXRot(0);
    stop();
    w.state("Resuming work");
  }

  private void stop() {
    w.getNavigation().stop();
    ((WorkerMoveControl) w.getMoveControl()).stop();
    w.setDeltaMovement(0, w.getDeltaMovement().y, 0);
    w.setJumping(false);
  }

  private void begin(Graves.Visit visit) {
    active = visit;
    stop();
    w.clearChop();
    w.setTarget(null);
    w.stopUsingItem();
    w.fishing.release();
    w.hunting.release();
    w.ranching.release();
    w.farming.release();
    w.building.release();
    w.mining.releaseWork();
    if (w.machineId != null) MachineOperator.leave(w);
    w.showActionItem(net.minecraft.world.item.Items.AIR);
    w.fishingPose(0);
    w.combatEyes(false);
    progress = w.position();
    movedAt = w.level().getGameTime();
    nextPlan = 0;
  }

  public boolean tick() {
    if (!(w.level() instanceof ServerLevel level)) return w.mourningPose();
    Graves journal = Graves.get(level);
    Graves.Visit visit = journal.next(w);
    if (active != null && active != visit) cancel(active.grave);
    if (visit == null) return false;
    // Chunk unloading is not grave removal. Keep the visit queued without forcing terrain loads.
    if (!level.hasChunkAt(visit.grave)) return false;
    if (!level.getBlockState(visit.grave).is(Graves.STONE.get())) {
      journal.cancel(level, visit.grave);
      return false;
    }
    if (active == null) begin(visit);
    if (w.getVehicle() instanceof Scooter scooter) {
      scooter.tripComplete = true; scooter.stop(); return false;
    }
    if (w.isPassenger() || w.elevatorExit != null) return false;
    if (visit.arrived) {
      if (!w.onGround()) { stop(); return true; }
      pose();
      if (--visit.remaining == 0) { journal.finish(w.getUUID(), visit); cancel(visit.grave); }
      journal.setDirty();
      return true;
    }
    // Mining access retains its existing safe ascent state while ordinary job work is paused.
    if (w.excavator() && visit.grave.getY() > w.getY() + 3 && w.mining.returnToSurface()) return true;
    if (w.worksiteAccess.travel(visit.grave.below())) return true;
    long now = level.getGameTime();
    if (progress == null || progress.distanceToSqr(w.position()) > .09) {
      progress = w.position(); movedAt = now;
    }
    if (visit.spot != null) {
      Vec3 point = standingPoint(visit.spot);
      if (point != null && Math.abs(w.getY() - point.y) < .6
          && Math.abs(w.getX() - point.x) <= Math.max(.6, w.getBbWidth() / 2)
          && Math.abs(w.getZ() - point.z) <= Math.max(.6, w.getBbWidth() / 2)) {
        arrive(journal); return true;
      }
      if (!w.getNavigation().isDone() && now - movedAt < 40) {
        w.state("Visiting grave"); return true;
      }
    }
    if (now < nextPlan || !WorldEvents.pathBudget()) { w.state("Visiting grave"); return true; }
    nextPlan = now + 40;
    Path path = route(level, journal, visit);
    if (path != null && w.position().distanceToSqr(path.getEntityPosAtNode(w, path.getNodeCount() - 1)) > .36
        && now - movedAt < 100) {
      visit.spot = path.getEndNode().asBlockPos();
      w.getNavigation().moveTo(path, 1);
      w.state("Visiting grave");
    } else if (w.onGround()) arrive(journal);
    return true;
  }

  private Vec3 standingPoint(BlockPos feet) {
    Vec3 point = WorkerMovement.standingPoint(w, feet);
    if (point == null) return null;
    // Path.getEntityPosAtNode centers wide entities across more than one block.
    double offset = (int) (w.getBbWidth() + 1) * .5 - .5;
    point = point.add(offset, 0, offset);
    return w.level().noCollision(w, w.getDimensions(Pose.STANDING).makeBoundingBox(point)) ? point : null;
  }

  private boolean free(ServerLevel level, Graves journal, BlockPos feet) {
    Vec3 point = standingPoint(feet);
    if (point == null || QuarryElevatorAccess.unsafeShaft(w, feet)) return false;
    AABB space = w.getDimensions(Pose.STANDING).makeBoundingBox(point).inflate(.25, 0, .25);
    if (!level.getEntitiesOfClass(LivingEntity.class, space, e -> e != w && e.isAlive()).isEmpty()) return false;
    for (var entry : journal.visits.entrySet()) {
      if (entry.getKey().equals(w.getUUID())) continue;
      for (Graves.Visit other : entry.getValue())
        if (other.spot != null && other.spot.distSqr(feet) < 2.25) return false;
    }
    return true;
  }

  private Path route(ServerLevel level, Graves journal, Graves.Visit visit) {
    Path best = null;
    double bestDistance = w.position().distanceToSqr(Vec3.atCenterOf(visit.grave));
    // Near rings first. One multi-target search per ring, instead of one search per worker spot.
    for (int radius = 2; radius <= 6; radius++) {
      Set<BlockPos> ring = new HashSet<>();
      for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
        if (Math.max(Math.abs(x), Math.abs(z)) != radius) continue;
        for (int dy = -3; dy <= 2; dy++) {
          BlockPos p = visit.grave.offset(x, dy, z);
          if (free(level, journal, p)) ring.add(p);
        }
      }
      if (ring.isEmpty()) continue;
      Path path = w.getNavigation().createPath(ring, 0);
      if (path == null || path.getEndNode() == null) continue;
      BlockPos end = path.getEndNode().asBlockPos();
      if (!free(level, journal, end)) continue;
      if (path.canReach()) return path;
      double distance = end.distSqr(visit.grave);
      if (distance < bestDistance) { bestDistance = distance; best = path; }
    }
    return best;
  }

  private void arrive(Graves journal) {
    active.arrived = true;
    active.spot = w.blockPosition();
    stop();
    pose();
    journal.firstBow((ServerLevel) w.level(), active.grave);
    journal.setDirty();
  }

  private void pose() {
    stop();
    w.mourningPose(true);
    Vec3 direction = Vec3.atCenterOf(active.grave).subtract(w.position());
    float yaw = (float) Math.toDegrees(Math.atan2(-direction.x, direction.z));
    w.setYRot(yaw); w.yBodyRot = yaw; w.yHeadRot = yaw;
    w.setXRot(30);
    w.swinging = false;
    w.walkAnimation.setSpeed(0);
    w.state("Moment of silence");
  }

  /** Ordinary mob separation must not turn a crowded approach into a pushing contest. */
  public Vec3 clip(Vec3 motion) {
    if (!active() || w.isPassenger() || motion.horizontalDistanceSqr() == 0) return motion;
    if (w.mourningPose()) return new Vec3(0, motion.y, 0);
    AABB next = w.getBoundingBox().expandTowards(motion.x, 0, motion.z).inflate(.05, 0, .05);
    if (!w.level().getEntitiesOfClass(LivingEntity.class, next, e -> e != w && e.isAlive()).isEmpty())
      return new Vec3(0, motion.y, 0);
    return motion;
  }
}
