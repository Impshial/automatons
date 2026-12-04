package dev.automatons;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** Zero-charge immobility without disabling damage, interaction or loaded-entity telemetry. */
public final class WorkerShutdown {
  private final Lumberton w;
  private Vec3 position;
  private float yaw, pitch, head, body;
  private boolean released;

  WorkerShutdown(Lumberton worker) { w = worker; }

  void begin() {
    if (position == null) {
      position = w.position();
      yaw = w.getYRot();
      pitch = w.getXRot();
      head = w.yHeadRot;
      body = w.yBodyRot;
    }
    if (!w.level().isClientSide && !released) {
      w.goalSelector.getRunningGoals().forEach(g -> g.stop());
      w.targetSelector.getRunningGoals().forEach(g -> g.stop());
      w.getNavigation().stop();
      ((WorkerMoveControl) w.getMoveControl()).stop();
      w.setTarget(null);
      w.clearChop();
      w.hunting.release();
      w.ranching.release();
      w.fishing.release();
      w.building.release();
      w.farming.release();
      w.mining.releaseWork();
      w.running.release();
      w.stopUsingItem();
      w.showActionItem(Items.AIR);
      w.fishingPose(0);
      w.combatEyes(false);
      released = true;
    }
    hold();
  }

  void hold() {
    // A vehicle may carry a stationary rider; the rider never supplies movement input.
    if (!w.level().isClientSide && !w.isPassenger()) w.setPos(position);
    w.setDeltaMovement(Vec3.ZERO);
    w.setSpeed(0);
    w.setXxa(0);
    w.setYya(0);
    w.setZza(0);
    w.setJumping(false);
    w.setSprinting(false);
    w.swinging = false;
    w.attackAnim = w.oAttackAnim = 0;
    w.walkAnimation.setSpeed(0);
    w.setYRot(yaw);
    w.yRotO = yaw;
    w.setXRot(pitch);
    w.xRotO = pitch;
    w.yHeadRot = w.yHeadRotO = head;
    w.yBodyRot = w.yBodyRotO = body;
    if (!w.level().isClientSide) w.state("Waiting for a Runnerton");
  }

  void wake() {
    position = null;
    released = false;
  }

  CompoundTag save() {
    CompoundTag n = new CompoundTag();
    if (position != null) {
      n.putFloat("Yaw", yaw);
      n.putFloat("Pitch", pitch);
      n.putFloat("Head", head);
      n.putFloat("Body", body);
    }
    return n;
  }

  void load(CompoundTag n) {
    wake();
    if (w.operating() == 0 && n.contains("Yaw")) {
      position = w.position();
      yaw = n.getFloat("Yaw");
      pitch = n.getFloat("Pitch");
      head = n.getFloat("Head");
      body = n.getFloat("Body");
    }
  }
}
