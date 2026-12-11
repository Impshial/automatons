package dev.automatons;

import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

/**
 * One roll per valid six-part assembly. Only a name reservation is allocated; no entity or worker
 * ledger record exists.
 */
public final class PendingAppearance {
  private CompoundTag state = new CompoundTag();

  public void load(CompoundTag n) {
    state = n.copy();
    if (ordinary()) for (String key : java.util.List.of("Appearance", "OriginalAppearance"))
      if (state.contains(key, 10)) state.put(key, WorkerAppearance.migrated(state.getCompound(key)));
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
    if (state.getInt("Kind") == kind && signature.equals(state.getString("Recipe"))) {
      migrate(s);
      return;
    }
    state = new CompoundTag();
    state.putInt("Kind", kind);
    state.putString("Recipe", signature);
    state.putUUID("Token", UUID.randomUUID());
    if (kind == 1)
      state.put(
          "Appearance", WorkerAppearance.initial(UUID.randomUUID().getLeastSignificantBits()));
    migrate(s);
    s.setChanged();
  }

  public CompoundTag appearance() {
    return state.getCompound("Appearance").copy();
  }

  private void migrate(Station s) {
    if (!ordinary()) return;
    boolean changed = false;
    if (!state.contains("OriginalAppearance", 10)) {
      state.put("OriginalAppearance", appearance());
      changed = true;
    }
    if (!state.contains("PersonalName")) {
      var ledger = Ledger.get(s.getLevel().getServer());
      state.putString("PersonalName", ledger.names.resolve(token(), "", s.getLevel().random));
      ledger.setDirty();
      changed = true;
    }
    if (changed) s.setChanged();
  }

  public CompoundTag original() {
    return state.getCompound("OriginalAppearance").copy();
  }

  public String name() {
    return state.getString("PersonalName");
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
    if (!guard) {
      n.put("Appearance", appearance());
      n.put("OriginalAppearance", original());
      WorkerNames.writeName(n, name());
    }
    return WorkerIdentity.item(n);
  }
}
