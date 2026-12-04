package dev.automatons;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** Per-worker testing rate. Timers change; world physics and safety checks do not. */
public final class WorkerSpeed {
  private final Lumberton worker;
  private int setting = 1;
  private long revision;
  private double paidWorkFraction;

  public WorkerSpeed(Lumberton worker) {
    this.worker = worker;
  }

  public int setting() {
    if (worker.getServer() != null) {
      Ledger ledger = Ledger.get(worker.getServer());
      var rate = ledger.testSpeeds.get(worker.job());
      if (rate != null && rate.revision() > revision) return rate.setting();
    }
    return setting;
  }

  public double multiplier() {
    int value = setting();
    return value > 1 ? 1 << (value - 1)
        : worker.modules.has(WorkerModuleItem.Kind.SPEED) ? 1.5 : 1;
  }

  public void set(int value) {
    if (value < 1 || value > 5) throw new IllegalArgumentException("Speed must be 1 through 5");
    setting = value;
    revision = worker.getServer() == null ? 0 : Ledger.get(worker.getServer()).speedRevision;
    updateMovement();
  }

  public void updateMovement() {
    worker
        .getAttribute(Attributes.MOVEMENT_SPEED)
        .setBaseValue(
            (worker.job() == WorkerJob.RUNNERTON ? Balance.RUNNER_WALK.get() : Balance.WALK.get())
                * multiplier());
  }

  public int duration(int ticks) {
    return Math.max(1, (int)Math.ceil(ticks / multiplier()));
  }

  public int paidWorkUnits() {
    paidWorkFraction += multiplier();
    int whole = (int)paidWorkFraction;
    paidWorkFraction -= whole;
    return whole;
  }

  public void save(CompoundTag n) {
    n.putInt("TestSpeed", setting);
    n.putLong("TestSpeedRevision", revision);
    n.putDouble("PaidWorkFraction",paidWorkFraction);
  }

  public void load(CompoundTag n) {
    int value =
        n.contains("TestSpeed")
            ? n.getInt("TestSpeed")
            : n.contains("QuarryTestSpeed")
                ? n.getInt("QuarryTestSpeed")
                : n.getCompound("Mining").getInt("QuarryTestSpeed");
    setting = Math.max(1, Math.min(5, value));
    revision = n.getLong("TestSpeedRevision");
    paidWorkFraction = Math.max(0,Math.min(.999,n.getDouble("PaidWorkFraction")));
    updateMovement();
  }
}
