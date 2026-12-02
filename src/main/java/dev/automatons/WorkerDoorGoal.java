package dev.automatons;

import net.minecraft.world.entity.ai.goal.OpenDoorGoal;

/** Vanilla stop() closes even OpenDoorGoal(false). All writes must use our shared passage lease. */
public class WorkerDoorGoal extends OpenDoorGoal {
  private final Lumberton worker;

  public WorkerDoorGoal(Lumberton worker) {
    super(worker, false);
    this.worker = worker;
  }

  @Override
  public boolean canUse() {
    return super.canUse() && DoorSafety.safeToOpen(worker, doorPos);
  }

  @Override
  protected void setOpen(boolean open) {
    if (hasDoor && open) worker.doors.open(doorPos);
    // WorkerDoors closes only after all users have cleared the doorway and its lease expires.
  }
}
