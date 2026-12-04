package dev.automatons;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.ItemStackHandler;

/** Exactly two distinct modules. Capacity reductions are transactional and never discard cargo. */
public final class WorkerModules extends ItemStackHandler {
  public static final int CARGO_BONUS = 9, HEALTH_BONUS = 20, CHARGE_BONUS = 400_000;
  private static final UUID HEALTH_ID = UUID.fromString("a0c96c4e-7026-493d-b79b-13eb049639bd");
  private final Lumberton w;
  private boolean loading;

  WorkerModules(Lumberton worker) { super(2); w = worker; }

  public boolean has(WorkerModuleItem.Kind kind) {
    return (w.moduleMask() & (1 << kind.ordinal())) != 0;
  }

  public int cargoSlots(int job) {
    return Inventories.cargoSlots(job) + (has(WorkerModuleItem.Kind.INVENTORY) ? CARGO_BONUS : 0);
  }

  public int chargeCapacity() {
    return WorkerEnergy.CAPACITY + (has(WorkerModuleItem.Kind.CHARGE) ? CHARGE_BONUS : 0);
  }

  @Override public int getSlotLimit(int slot) { return 1; }

  @Override public boolean isItemValid(int slot, ItemStack stack) {
    if (!(stack.getItem() instanceof WorkerModuleItem module)) return false;
    return !(getStackInSlot(1-slot).getItem() instanceof WorkerModuleItem other)
        || other.kind != module.kind;
  }

  public boolean canRemove(int slot) {
    if (!(getStackInSlot(slot).getItem() instanceof WorkerModuleItem module)
        || module.kind != WorkerModuleItem.Kind.INVENTORY) return true;
    return Inventories.canResize(w.cargo, Inventories.cargoSlots(w.job()));
  }

  @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
    if (!canRemove(slot)) return ItemStack.EMPTY;
    return super.extractItem(slot, amount, simulate);
  }

  @Override public void setStackInSlot(int slot, ItemStack stack) {
    if (!loading && !w.level().isClientSide
        && ((!stack.isEmpty() && !isItemValid(slot,stack)) || !canRemove(slot))) return;
    super.setStackInSlot(slot,stack);
  }

  @Override protected void onContentsChanged(int slot) {
    if (!loading && !w.level().isClientSide) apply();
  }

  void apply() {
    int mask = 0;
    for (int i=0; i<2; i++)
      if (getStackInSlot(i).getItem() instanceof WorkerModuleItem module)
        mask |= 1 << module.kind.ordinal();
    w.moduleMask(mask);
    Inventories.resize(w.cargo, cargoSlots(w.job()));
    var health = w.getAttribute(Attributes.MAX_HEALTH);
    health.removeModifier(HEALTH_ID);
    if (has(WorkerModuleItem.Kind.HEALTH))
      health.addTransientModifier(new AttributeModifier(HEALTH_ID,"Worker health module",
          HEALTH_BONUS,AttributeModifier.Operation.ADDITION));
    w.setHealth(Math.min(w.getHealth(),w.getMaxHealth()));
    w.operating(w.operating());
    w.speed.updateMovement();
  }

  void load(CompoundTag saved) {
    loading = true;
    CompoundTag data = saved.copy(); data.putInt("Size",2);
    super.deserializeNBT(data);
    loading = false;
    int mask = 0;
    for (int i=0; i<2; i++)
      if (getStackInSlot(i).getItem() instanceof WorkerModuleItem module)
        mask |= 1 << module.kind.ordinal();
    w.moduleMask(mask);
  }
}
