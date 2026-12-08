package dev.automatons;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.items.wrapper.InvWrapper;

/** Tracks the crafted portion of real inventory slots without changing the items or their recipes. */
@Mod.EventBusSubscriber(modid = Automatons.ID)
@AutoRegisterCapability
public final class WorkshopOutputs {
  private static final Capability<WorkshopOutputs> CAP = CapabilityManager.get(new CapabilityToken<>() {});
  private final Map<Integer, Entry> slots = new HashMap<>();
  private final WorkshopOutputs[] halves;

  WorkshopOutputs(WorkshopOutputs... halves) {
    this.halves = halves;
  }

  // Keep provenance with each physical chest half, even if a double chest is split or rotated.
  // Verify live slots when Minecraft saves, including player and hopper changes between reports.
  @SubscribeEvent
  public static void attach(AttachCapabilitiesEvent<BlockEntity> event) {
    var be = event.getObject();
    if (!(be instanceof ChestBlockEntity) && !(be instanceof BarrelBlockEntity)) return;
    var output = new WorkshopOutputs();
    var optional = LazyOptional.of(() -> output);
    event.addCapability(Automatons.id("workshop_outputs"), new ICapabilitySerializable<ListTag>() {
      public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
        return cap == CAP ? optional.cast() : LazyOptional.empty();
      }
      public ListTag serializeNBT() {
        return output.slots.isEmpty() ? new ListTag() : output.save(new InvWrapper((Container) be));
      }
      public void deserializeNBT(ListTag list) { output.load(list); }
    });
    event.addListener(optional::invalidate);
  }

  private static WorkshopOutputs half(ServerLevel level, BlockPos pos) {
    var block = level.getBlockEntity(pos);
    return block == null ? new WorkshopOutputs() : block.getCapability(CAP).orElseGet(WorkshopOutputs::new);
  }

  private static final class Entry {
    ItemStack identity;
    ItemStack live;
    int count, stock;
  }

  static WorkshopOutputs chest(ServerLevel level, BlockPos pos) {
    var state = level.getBlockState(pos);
    var here = half(level, pos);
    if (!(state.getBlock() instanceof ChestBlock) || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE)
      return here;
    var other = half(level, pos.relative(ChestBlock.getConnectedDirection(state)));
    return state.getValue(ChestBlock.TYPE) == ChestType.RIGHT
        ? new WorkshopOutputs(here, other) : new WorkshopOutputs(other, here);
  }

  private Map<Integer, Entry> entries(int slot) {
    return halves.length == 0 ? slots : halves[slot / 27].slots;
  }

  private int index(int slot) { return halves.length == 0 ? slot : slot % 27; }

  int count(IItemHandler inventory, int slot) {
    Entry e = entries(slot).get(index(slot));
    if (e == null) return 0;
    var stack = inventory.getStackInSlot(slot);
    if (!ItemStack.isSameItemSameTags(stack, e.identity) || e.live != null && e.live != stack) {
      entries(slot).remove(index(slot));
      return 0;
    }
    e.live = stack;
    e.count = Math.max(0, e.count - Math.max(0, e.stock - stack.getCount()));
    e.stock = stack.getCount();
    if (e.count == 0) entries(slot).remove(index(slot));
    return e.count;
  }

  int[] beforeInsert(IItemHandler inventory, ItemStack product) {
    int[] before = new int[inventory.getSlots()];
    for (int i = 0; i < before.length; i++) {
      count(inventory, i);
      var stack = inventory.getStackInSlot(i);
      if (ItemStack.isSameItemSameTags(stack, product)) before[i] = stack.getCount();
    }
    return before;
  }

  // Crafting replaces inventory stacks with copies. Rebind only across this known transaction.
  void inserted(IItemHandler inventory, ItemStack product, int quantity, int[] before) {
    for (int i = 0; i < before.length; i++) {
      Entry e = entries(i).get(index(i));
      if (e != null) e.live = null;
      int prior = count(inventory, i);
      var stack = inventory.getStackInSlot(i);
      if (quantity <= 0 || !ItemStack.isSameItemSameTags(stack, product)) continue;
      int added = Math.min(quantity, stack.getCount() - before[i]);
      if (added <= 0) continue;
      e = entries(i).computeIfAbsent(index(i), key -> new Entry());
      e.identity = stack.copyWithCount(1);
      e.live = stack;
      e.stock = stack.getCount();
      e.count = prior + added;
      quantity -= added;
    }
  }

  // InvWrapper can replace the slot with a smaller copy during extraction.
  void extracted(IItemHandler inventory, int slot) {
    Entry e = entries(slot).get(index(slot));
    if (e != null) e.live = null;
    count(inventory, slot);
  }

  ListTag save(IItemHandler inventory) {
    ListTag list = new ListTag();
    for (int i = 0; i < inventory.getSlots(); i++) {
      if (count(inventory, i) == 0) continue;
      Entry e = entries(i).get(index(i));
      var row = e.identity.save(new CompoundTag());
      row.putInt("Slot", i);
      row.putInt("Made", e.count);
      row.putInt("Stock", e.stock);
      list.add(row);
    }
    return list;
  }

  void load(ListTag list) {
    slots.clear();
    for (var tag : list) {
      var row = (CompoundTag) tag;
      var e = new Entry();
      e.identity = ItemStack.of(row);
      e.stock = row.getInt("Stock");
      e.count = Math.min(row.getInt("Made"), e.stock);
      if (e.count > 0 && !e.identity.isEmpty()) slots.put(row.getInt("Slot"), e);
    }
  }
}
