package dev.automatons;

import java.util.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.items.IItemHandler;

/** Divide payable placements between the active crew. The inventories remain the only stock. */
final class ConstructionLoad {
  private final Map<Item, Integer> held = new HashMap<>();
  private final Map<Item, Integer> target = new LinkedHashMap<>();
  private int placements;
  private final int capacity;
  private int slotsUsed;

  private ConstructionLoad(Lumberton worker) {
    capacity = worker.cargo.getSlots();
    BuildingProject.count(worker.cargo, held);
  }

  private record Cost(Item item, int count, Item extra) {}

  static Map<Item, Integer> forWorker(BuildingProject project, Lumberton worker,
      IItemHandler stock, boolean redistribute, Item priority) {
    var level = (ServerLevel) worker.level();
    var crew = project.loadedBuilders(level);
    if (!crew.contains(worker)) crew = List.of(worker);
    var loads = crew.stream().map(ConstructionLoad::new).toList();
    Map<Item, Integer> stockAndCargo = new HashMap<>();
    BuildingProject.count(stock, stockAndCargo);
    for (var load : loads)
      load.held.forEach((item, amount) -> stockAndCargo.merge(item, amount, Integer::sum));
    Map<Cost, Integer> jobs = new LinkedHashMap<>();
    int fill = project.foundation.remaining(level);
    if (fill > 0) jobs.put(new Cost(Items.DIRT, 1, null), fill);
    project.remainingPlacements(level, (cost, extra) ->
        jobs.merge(new Cost(cost.getItem(), cost.getCount(), extra), 1, Integer::sum));
    var order = new ArrayList<>(jobs.keySet());
    if (priority != null) order.sort(Comparator.comparing(job -> job.item != priority && job.extra != priority));
    boolean overflow = divide(loads, jobs, order, new HashMap<>(stockAndCargo), redistribute, false);
    if (overflow && crew.size() > 1) {
      // Splitting every small stack can exhaust both bags when the mixed kit would fit together.
      var compact = crew.stream().map(ConstructionLoad::new).toList();
      divide(compact, jobs, order, stockAndCargo, redistribute, true);
      if (compact.stream().mapToInt(l -> l.placements).sum() > loads.stream().mapToInt(l -> l.placements).sum())
        loads = compact;
    }
    return loads.get(crew.indexOf(worker)).target;
  }

  private static boolean divide(List<ConstructionLoad> loads, Map<Cost, Integer> jobs, List<Cost> order,
      Map<Item, Integer> available, boolean redistribute, boolean compact) {
    boolean overflow = false;
    for (Cost job : order) {
      Item item = job.item, extra = job.extra;
      int count = job.count;
      for (int i = 0; i < jobs.get(job); i++) {
        if (available.getOrDefault(item, 0) < count
            || extra != null && available.getOrDefault(extra, 0) < 1) break;
        ConstructionLoad chosen = null;
        int bestHeld = -1;
        int bestSlots = Integer.MAX_VALUE;
        for (var load : loads) {
          int slots = load.slotsFor(item, count) + (extra == null ? 0 : load.slotsFor(extra, 1));
          if (load.slotsUsed + slots > load.capacity) continue;
          int packingCost = compact ? slots : 0;
          int covered = redistribute ? 0 : Math.min(count, load.spare(item))
              + (extra == null ? 0 : Math.min(1, load.spare(extra)));
          if (chosen == null || covered > bestHeld || covered == bestHeld && (packingCost < bestSlots
              || packingCost == bestSlots && load.placements < chosen.placements)) {
            chosen = load;
            bestHeld = covered;
            bestSlots = packingCost;
          }
        }
        if (chosen == null) {
          overflow = true;
          break;
        }
        chosen.placements++;
        chosen.add(available, item, count);
        if (extra != null) chosen.add(available, extra, 1);
      }
    }
    return overflow;
  }

  private int slotsFor(Item item, int add) {
    int limit = item.getMaxStackSize();
    int held = target.getOrDefault(item, 0);
    return (held + add + limit - 1) / limit - (held + limit - 1) / limit;
  }

  private void add(Map<Item, Integer> available, Item item, int count) {
    slotsUsed += slotsFor(item, count);
    target.merge(item, count, Integer::sum);
    available.merge(item, -count, Integer::sum);
  }

  private int spare(Item item) {
    return Math.max(0, held.getOrDefault(item, 0) - target.getOrDefault(item, 0));
  }

  static int collect(Lumberton worker, IItemHandler source, Map<Item, Integer> load, Item first) {
    int moved = 0;
    Set<Item> order = new LinkedHashSet<>();
    if (first != null) order.add(first);
    order.addAll(load.keySet());
    for (Item material : order) {
      int needed = load.getOrDefault(material, 0) - worker.mining.carried(material);
      for (int slot = 0; needed > 0 && slot < source.getSlots(); slot++) {
        if (!source.getStackInSlot(slot).is(material)) continue;
        int taken = BuildingProject.move(source, slot, worker.cargo, needed);
        needed -= taken;
        moved += taken;
      }
    }
    return moved;
  }
}
