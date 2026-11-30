package dev.automatons;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * One roll per valid six-part assembly. No entity, worker identity or ledger entry is allocated.
 */
public final class PendingAppearance {
  private CompoundTag state = new CompoundTag();

  public void load(CompoundTag n) {
    state = n.copy();
  }

  public CompoundTag save() {
    return state.copy();
  }

  public void clear() {
    state = new CompoundTag();
  }

  public static int kind(Station s) {
    if (!s.ready()) return 0;
    return s.components().getItem(2).is(Automatons.ARMORED_BODY.get()) ? 2 : 1;
  }

  public void refresh(Station s) {
    if (s.getLevel() == null || s.getLevel().isClientSide) return;
    int kind = kind(s);
    String signature = "";
    if (kind != 0)
      for (int i = 0; i < 6; i++)
        signature +=
            s.inventory.getStackInSlot(i).copyWithCount(1).save(new CompoundTag()).toString();
    if (kind == 0) {
      if (!state.isEmpty()) {
        clear();
        s.setChanged();
      }
      return;
    }
    if (state.getInt("Kind") == kind && signature.equals(state.getString("Recipe"))) return;
    state = new CompoundTag();
    state.putInt("Kind", kind);
    state.putString("Recipe", signature);
    state.putUUID("Token", UUID.randomUUID());
    if (kind == 1)
      state.put(
          "Appearance", WorkerAppearance.initial(UUID.randomUUID().getLeastSignificantBits()));
    s.setChanged();
  }

  public CompoundTag appearance() {
    return state.getCompound("Appearance").copy();
  }

  public UUID token() {
    return state.hasUUID("Token") ? state.getUUID("Token") : null;
  }

  public boolean ordinary() {
    return state.getInt("Kind") == 1;
  }

  public void commit(CompoundTag n) {
    state.put("Appearance", n.copy());
  }

  public ItemStack preview(Station s) {
    refresh(s);
    if (state.isEmpty()) return ItemStack.EMPTY;
    var n = new CompoundTag();
    boolean guard = state.getInt("Kind") == 2;
    n.putBoolean("Armored", guard);
    n.putInt("Job", guard ? WorkerJob.GUARDINGTON : 0);
    if (!guard) n.put("Appearance", appearance());
    return WorkerIdentity.item(n);
  }
}
