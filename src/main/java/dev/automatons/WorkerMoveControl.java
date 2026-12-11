package dev.automatons;

import net.minecraft.core.Direction;
import net.minecraft.world.entity.ai.control.MoveControl;
import net.minecraft.world.level.block.DoorBlock;

/** Center each worker's body in the usable gap beside an open door panel. */
public final class WorkerMoveControl extends MoveControl {
  private final Lumberton worker;
  private net.minecraft.world.phys.Vec3 approach;
  private int approachUntil;

  public void approach(net.minecraft.world.phys.Vec3 point) {
    approach = point;
    approachUntil = worker.tickCount + 20;
    setWantedPosition(point.x, point.y, point.z, 1);
  }

  public WorkerMoveControl(Lumberton worker) {
    super(worker);
    this.worker = worker;
  }

  /** Navigation.stop() leaves a pending final step in MoveControl. */
  public void stop() {
    approach = null;
    operation = Operation.WAIT;
    worker.setSpeed(0);
    worker.setXxa(0);
    worker.setZza(0);
  }

  @Override
  public void tick() {
    var path = worker.getNavigation().getPath();
    if (approach != null) {
      if (worker.tickCount > approachUntil
          || !worker.getNavigation().isDone()
          || worker.position().distanceToSqr(approach) < .04) approach = null;
      else setWantedPosition(approach.x, approach.y, approach.z, 1);
    }
    if (operation == Operation.MOVE_TO && path != null && !path.isDone()) {
      for (int i = Math.max(0, path.getNextNodeIndex() - 1);
          i < Math.min(path.getNodeCount(), path.getNextNodeIndex() + 2);
          i++) {
        var pos = path.getNode(i).asBlockPos();
        var state = worker.level().getBlockState(pos);
        if (state.getBlock() instanceof GuardDoor && state.getValue(GuardDoor.OPEN)) {
          var root = GuardDoor.root(pos, state);
          var seam = GuardDoor.seam(root, state);
          // Keep ordinary workers inside either doorway lane until the whole body clears
          // the open leaves. Remain close enough to the original node for navigation to advance.
          if (state.getValue(GuardDoor.FACING).getAxis() == Direction.Axis.Z) {
            if (Math.abs(worker.getZ() - seam.z) > 1.4) continue;
            wantedX = Math.max(seam.x - .25, Math.min(seam.x + .25, wantedX));
            if (Math.abs(worker.getX() - wantedX) > .2) wantedZ = worker.getZ();
          } else {
            if (Math.abs(worker.getX() - seam.x) > 1.4) continue;
            wantedZ = Math.max(seam.z - .25, Math.min(seam.z + .25, wantedZ));
            if (Math.abs(worker.getZ() - wantedZ) > .2) wantedX = worker.getX();
          }
          break;
        }
        if (!(state.getBlock() instanceof DoorBlock) || !state.getValue(DoorBlock.OPEN)) continue;
        // Release lateral steering once the body clears the jamb, even when the next
        // path node turns along the wall.
        double offset = state.getValue(DoorBlock.FACING).getAxis() == Direction.Axis.Z
            ? worker.getZ() - pos.getZ() - .5 : worker.getX() - pos.getX() - .5;
        if (i < path.getNextNodeIndex() && Math.abs(offset) > .5 + worker.getBbWidth() / 2) continue;
        var shape = state.getCollisionShape(worker.level(), pos);
        if (shape.isEmpty()) continue;
        var box = shape.bounds();
        if (state.getValue(DoorBlock.FACING).getAxis() == Direction.Axis.Z) {
          if (Math.abs(worker.getZ() - (pos.getZ() + .5)) > 1.3) continue;
          double center = pos.getX() + (box.maxX < .5 ? (box.maxX + 1) / 2 : box.minX / 2);
          wantedX = center;
          double clearance = (1 - box.getXsize() - worker.getBbWidth()) / 2 - .01;
          if (Math.abs(worker.getX() - center) > Math.max(.005, clearance)) wantedZ = worker.getZ();
        } else {
          if (Math.abs(worker.getX() - (pos.getX() + .5)) > 1.3) continue;
          double center = pos.getZ() + (box.maxZ < .5 ? (box.maxZ + 1) / 2 : box.minZ / 2);
          wantedZ = center;
          double clearance = (1 - box.getZsize() - worker.getBbWidth()) / 2 - .01;
          if (Math.abs(worker.getZ() - center) > Math.max(.005, clearance)) wantedX = worker.getX();
        }
        break;
      }
    }
    super.tick();
  }
}
