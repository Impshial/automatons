package dev.automatons;

import dev.luminancy.Luminall;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;

public final class Crafting {
  private final Lumberton worker;
  public final Map<Item, Integer> requested = new LinkedHashMap<>();
  public final Map<Item, Integer> held = new LinkedHashMap<>();
  final WorkshopOutputs output = new WorkshopOutputs();
  private Item activeGoal = Items.AIR;

  public String goalLabel() {
    return activeGoal == Items.AIR
        ? "No active order"
        : new ItemStack(activeGoal).getHoverName().getString();
  }

  public ListTag ingredientRows() {
    ListTag rows = new ListTag();
    requested.forEach(
        (item, count) -> {
          CompoundTag row = new CompoundTag();
          row.put("Item", new ItemStack(item).save(new CompoundTag()));
          row.putInt("Total", count);
          row.putInt("Left", count);
          int have = worker.mining.carried(item);
          row.putInt("Have", have);
          row.putInt("Missing", Math.max(0, count - have));
          row.putString(
              "Note",
              "Ingredients for " + goalLabel() + ". Carried means this Crafter's cargo.");
          rows.add(row);
        });
    return rows;
  }

  private long nextTick;

  public Crafting(Lumberton worker) {
    this.worker = worker;
  }

  public CompoundTag save() {
    var n = new CompoundTag();
    ListTag needs = new ListTag();
    requested.forEach(
        (item, count) -> needs.add(new ItemStack(item, count).save(new CompoundTag())));
    n.put("Needs", needs);
    ListTag reserves = new ListTag();
    held.forEach((item, count) -> reserves.add(new ItemStack(item, count).save(new CompoundTag())));
    n.put("Held", reserves);
    n.put("Made", output.save(worker.cargo));
    n.put("Goal", new ItemStack(activeGoal).save(new CompoundTag()));
    return n;
  }

  public void load(CompoundTag n) {
    output.load(n.getList("Made", 10));
    requested.clear();
    for (Tag value : n.getList("Needs", 10)) {
      ItemStack stack = ItemStack.of((CompoundTag) value);
      if (!stack.isEmpty()) requested.put(stack.getItem(), Math.min(64, stack.getCount()));
    }
    held.clear();
    for (Tag value : n.getList("Held", 10)) {
      ItemStack stack = ItemStack.of((CompoundTag) value);
      if (!stack.isEmpty()) held.put(stack.getItem(), Math.min(64, stack.getCount()));
    }
    activeGoal = ItemStack.of(n.getCompound("Goal")).getItem();
  }

  boolean craft(net.minecraft.server.level.ServerLevel level, CraftingPlan.Step step) {
    int[] before = output.beforeInsert(worker.cargo, step.output());
    if (!CraftingPlan.craft(level, worker.cargo, step)) return false;
    output.inserted(worker.cargo, step.output(), step.output().getCount(), before);
    return true;
  }

  public boolean courierExists() {
    return Ledger.get(worker.getServer()).workers.values().stream()
        .anyMatch(
            n ->
                n.getInt("Job") == WorkerJob.RUNNERTON
                    && n.hasUUID("Owner")
                    && n.getUUID("Owner").equals(worker.owner)
                    && n.hasUUID("HomeId")
                    && n.getUUID("HomeId").equals(worker.homeId)
                    && n.getString("State").equals("Deployed"));
  }

  public void tick(Station site) {
    if (worker.level().getGameTime() < nextTick) {
      if (worker.patientBed.active()) worker.patientBed.idle();
      return;
    }
    nextTick = worker.level().getGameTime() + worker.speed.duration(10);
    CraftProduction.tick(worker, site);
  }

  void goal(Item item) {
    activeGoal = item;
  }

  public Map<Item, Integer> keep() {
    Map<Item, Integer> keep = new HashMap<>(held);
    requested.forEach((item, count) -> keep.merge(item, count, Math::max));
    keep.put(Luminall.BOTTLE.get(), 1);
    return keep;
  }
}
