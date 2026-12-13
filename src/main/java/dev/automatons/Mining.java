package dev.automatons;

import dev.luminancy.Luminall;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.*;

/** Job-specific work; lifecycle, real inventory and surface navigation remain on the worker. */
public final class Mining {
  private final Lumberton w;

  int miningDuration(int normal) {
    return w.speed.duration(normal);
  }

  private MinePlan access;
  private BlockPos target;
  private Vec3 travelAnchor;
  private BlockState targetState;
  private List<ItemStack> staged;
  private int progress, revision = -1;
  private boolean servicing;
  private boolean serviceArrived;
  private long retry, blockedAt = -1, nextPath;
  private String serviceReason = "Waiting for task";
  private int climb; // -1 down, +1 up, 0 ground navigation
  private double climbY;
  private boolean exiting;
  private boolean holdingLadder;
  private BlockPos ladderExit;
  private int serviceFlags;
  private List<BlockPos> sites;
  private BlockPos fallingStance, fallingTarget;
  private Vec3 fallingProgress;
  private long fallingMovedAt;
  private long yieldUntil;
  private long shovelStockCheck;
  private boolean shovelInStorage;
  private BlockPos yieldBlock;
  private long yieldBlockUntil;
  private boolean shaftRepairTrip;

  public Mining(Lumberton worker) {
    w = worker;
  }

  private ServerLevel level() {
    return (ServerLevel) w.level();
  }

  public ItemStack expectedOutput() {
    return staged != null && !staged.isEmpty()
        ? staged.get(0).copyWithCount(1)
        : new ItemStack(Items.COBBLESTONE);
  }

  public void releaseWork() {
    shaftRepairTrip = false;
    if (access != null) {
      if (access.quarry != null) access.quarry.release(w.getUUID());
      if (w.getUUID().equals(access.builder)) access.builder = null;
      if (climb == 0 && !exiting && !holdingLadder && w.getUUID().equals(access.traveller))
        access.traveller = null;
    }
    if (w.level() instanceof ServerLevel l) WorldData.get(l).release(w.getUUID());
    w.clearChop();
    progress = 0;
  }

  public void release() {
    releaseWork();
    if (access != null && access.strip != null && (!w.isAlive() || w.packing || w.totemId == null))
      access.strip.release(w.getUUID());
    servicing = false;
  }

  /** A recovered worker must not resume an old controlled shaft descent. Keep its work journal. */
  public void cancelTravel() {
    climb = 0;
    exiting = false;
    holdingLadder = false;
    ladderExit = null;
    if (access != null && w.getUUID().equals(access.traveller)) access.traveller = null;
    w.setNoGravity(false);
  }

  public String diagnostic() {
    return w.status()
        + " mine="
        + (access == null ? "none" : access.id)
        + " target="
        + target
        + " progress="
        + progress
        + " path="
        + w.getNavigation().getPath()
        + " done="
        + w.getNavigation().isDone()
        + " exiting="
        + exiting
        + " reason="
        + serviceReason
        + " servicing="
        + servicing
        + " entrance="
        + (access == null ? null : access.entrance)
        + " climb="
        + climb
        + " climbY="
        + climbY
        + " feet="
        + w.position()
        + " ground="
        + w.onGround()
        + " gravity="
        + !w.isNoGravity()
        + " cargo="
        + w.cargo.serializeNBT();
  }

  private void changed(Station s) {
    s.setChanged();
    WorldData.get(level()).setDirty();
  }

  private void reason(Station s, String reason, int flags) {
    w.alerts = flags;
    w.state(reason);
    if (!reason.equals(s.mine.reason)) {
      s.mine.reason = reason;
      s.changed();
    }
  }

  private void service(Station s, String reason, int flags) {
    if (reason.equals("Needs capable tool")) reason = "Needs " + requiredTool();
    if (reason.startsWith("Needs") && (flags & 16) != 0) flags = 0;
    if (!reason.startsWith("Needs")
        && !reason.equals("Cargo full")
        && !reason.equals("Storage full")) {
      releaseWork();
      w.getNavigation().stop();
      reason(s, reason, flags);
      retry = level().getGameTime() + 20;
      serviceReason = reason;
      return;
    }
    boolean building =
        access != null
            && (access.stage != MinePlan.Stage.READY
                || access.entrance != null && w.getY() < access.chamber().getY() + .7)
            && w.getUUID().equals(access.builder)
            && flags != 1;
    releaseWork();
    if (building) {
      access.builder = w.getUUID();
      access.builderUntil = level().getGameTime() + 60;
    }
    if (!servicing) serviceArrived = false;
    servicing = true;
    serviceReason = reason;
    serviceFlags = flags;
    w.alerts = 0;
    // Transition only. Returning can require another access cut; running the service inline
    // re-entered this method until stack overflow when that cut also found full cargo.
    w.state(reason);
  }

  public Map<Item, Integer> reserve() {
    Map<Item, Integer> result = new LinkedHashMap<>();
    Station s = w.station();
    MinePlan mine = s == null ? null : s.mine;
    if (!w.excavator() || mine == null || mine.paused) return result;
    if (mine.quarry != null) {
      result.put(Luminall.BOTTLE.get(), 1);
      result.put(Items.TORCH, Math.max(16, Balance.TORCH_STOCK.get()));
      result.put(Items.COBBLESTONE, Math.max(0, 32 - carried(Items.DIRT)));
      result.put(Items.DIRT, Math.min(32, carried(Items.DIRT)));
      return result;
    }
    if (mine.strip != null) {
      result.put(Luminall.BOTTLE.get(), 1);
      result.put(Items.TORCH, Balance.TORCH_STOCK.get());
      if (mine.stage == MinePlan.Stage.READY) {
        int missing = 0, backing = 0;
        for (int d = 1; d <= mine.shaftDepth; d++) {
          BlockPos p = mine.ladder(d);
          if (!level().hasChunkAt(p)) continue;
          if (!level().getBlockState(p).equals(mine.ladderState())) missing++;
          BlockPos wall = p.relative(mine.forward.getOpposite());
          if (!level().getBlockState(wall).isFaceSturdy(level(), wall, mine.forward)) backing++;
        }
        if (missing > 0) result.put(Items.LADDER, Math.min(64, missing));
        if (backing > 0) result.put(Items.COBBLESTONE, Math.min(64, backing));
      }
      if (mine.stage != MinePlan.Stage.READY) {
        for (var task : mine.constructionTasks(level())) {
          if (!task.placement()) continue;
          if (level().hasChunkAt(task.pos())
              && (Construction.matches(level().getBlockState(task.pos()), task.place())
                  || task.place().is(Blocks.COBBLESTONE)
                      && level()
                          .getBlockState(task.pos())
                          .isFaceSturdy(level(), task.pos(), Direction.UP))) continue;
          result.merge(task.place().getBlock().asItem(), 1, Integer::sum);
        }
      }
      return result;
    }
    if (mine.stage == MinePlan.Stage.SITE) {
      // The complete kit is validated across real staging chests before site reservation.
      // Carry one material at a time so a nine-slot miner still has room for excavation loot.
      result.put(Items.COBBLESTONE, 59);
      return result;
    }
    if (mine.stage == MinePlan.Stage.ARCH && mine.rustic) {
      var tasks = mine.constructionTasks(level());
      for (int i = mine.construction; i < tasks.size(); i++)
        if (tasks.get(i).placement()) {
          ItemStack cost = BuildingTemplate.cost(tasks.get(i).place());
          int remaining = 0;
          for (int j = i; j < tasks.size(); j++)
            if (tasks.get(j).placement()
                && tasks.get(j).place().getBlock().asItem() == cost.getItem()) remaining++;
          result.put(cost.getItem(), Math.min(64, remaining));
          break;
        }
      return result;
    }
    if (mine.stage == MinePlan.Stage.SITE || mine.stage == MinePlan.Stage.ARCH) {
      result.put(Items.COBBLESTONE, 38);
      result.put(Items.OAK_PLANKS, 4);
      result.put(Items.LADDER, mine.shaftDepth);
      if (mine.stage == MinePlan.Stage.ARCH) {
        result.clear();
        var tasks = mine.constructionTasks(level());
        for (int i = mine.construction; i < tasks.size(); i++) {
          var t = tasks.get(i);
          if (t.placement()
              && (!level().hasChunkAt(t.pos())
                  || !level().getBlockState(t.pos()).equals(t.place())))
            result.merge(t.place().getBlock().asItem(), 1, Integer::sum);
        }
        result.put(Items.LADDER, mine.shaftDepth);
      }
    } else if (mine.stage == MinePlan.Stage.SHAFT) {
      result.put(Items.LADDER, Math.max(0, mine.ladderCount() - mine.construction / 3));
      int backing = 0;
      for (int d = mine.firstLadder(); d <= mine.shaftDepth; d++) {
        BlockPos p = mine.ladder(d).relative(mine.forward.getOpposite());
        if (!level().hasChunkAt(p)
            || !level().getBlockState(p).isFaceSturdy(level(), p, mine.forward)) backing++;
      }
      if (backing > 0) result.put(Items.COBBLESTONE, backing);
    } else {
      int ladders = 0;
      if (mine.entrance != null)
        for (int d = mine.firstLadder(); d <= mine.shaftDepth; d++)
          if (level().hasChunkAt(mine.ladder(d))
              && !level().getBlockState(mine.ladder(d)).is(Blocks.LADDER)) ladders++;
      if (ladders > 0) result.put(Items.LADDER, ladders);
      int backing = 0;
      if (mine.entrance != null)
        for (int d = mine.firstLadder(); d <= mine.shaftDepth; d++) {
          BlockPos p = mine.ladder(d).relative(mine.forward.getOpposite());
          if (level().hasChunkAt(p)
              && !level().getBlockState(p).isFaceSturdy(level(), p, mine.forward)) backing++;
        }
      if (backing > 0) result.put(Items.COBBLESTONE, backing);
      // Only the next staircase tread may need a support, never unlimited building stock.
      if (mine.mode == MinePlan.Mode.QUARRY
          && mine.quarrySide != 0
          && !MiningRules.supported(level(), mine.step(mine.quarryLayer)))
        result.merge(Items.COBBLESTONE, 1, Integer::sum);
    }
    if (mine.depotRequired && !mine.depotBuilt) {
      long remaining =
          mine.entrance == null
              ? 4
              : mine.depotPositions().stream()
                  .filter(
                      p ->
                          !mine.placedChests.contains(p.asLong())
                              || !level().getBlockState(p).is(Blocks.CHEST))
                  .count();
      result.put(Items.CHEST, (int) remaining);
      if (mine.stage == MinePlan.Stage.STORAGE)
        result.put(
            Items.COBBLESTONE,
            (int)
                mine.constructionTasks(level()).stream()
                    .filter(
                        t ->
                            t.activity().equals("Supporting storage")
                                && !level()
                                    .getBlockState(t.pos())
                                    .isFaceSturdy(level(), t.pos(), Direction.UP))
                    .count());
    }
    result.put(Items.TORCH, Balance.TORCH_STOCK.get());
    return result;
  }

  public int carried(Item item) {
    int count = 0;
    for (int i = 0; i < w.cargo.getSlots(); i++)
      if (w.cargo.getStackInSlot(i).is(item)) count += w.cargo.getStackInSlot(i).getCount();
    return count;
  }

  public Map<Item, Integer> requiredStock() {
    Station station = w.station();
    MinePlan m = station == null ? null : station.mine;
    if (m == null) return Map.of();
    if (m.stage == MinePlan.Stage.SITE) {
      Map<Item, Integer> kit = new LinkedHashMap<>(m.minehead(level()).materials);
      kit.put(Items.CHEST, 4);
      kit.put(Items.LADDER, m.ladderCount());
      kit.put(Items.TORCH, Balance.TORCH_STOCK.get());
      return kit;
    }
    if (m.stage == MinePlan.Stage.ARCH && m.rustic) {
      Map<Item, Integer> required = new LinkedHashMap<>();
      var tasks = m.constructionTasks(level());
      for (int i = m.construction; i < tasks.size(); i++)
        if (tasks.get(i).placement()
            && !level().getBlockState(tasks.get(i).pos()).equals(tasks.get(i).place())) {
          ItemStack cost = BuildingTemplate.cost(tasks.get(i).place());
          if (!cost.isEmpty()) required.merge(cost.getItem(), cost.getCount(), Integer::sum);
        }
      return required;
    }
    return reserve();
  }

  public boolean wants(ItemStack stack) {
    if (Inventories.tool(2, stack)) {
      if (needsTool() && !acceptsNeededTool(stack)) return false;
      if (replacementSlot(stack) >= 0) return true;
      // An empty equipment slot does not permit a second tool of an equipped kind.
      // Use the actual slot rules, or a nearer spare-tool chest can starve useful supplies.
      if (Storage.accepts(w.tools, stack.copyWithCount(1))) return true;
    }
    if (w.job() == WorkerJob.QUARRYTON
        && stack.is(Items.DIRT)
        && carried(Items.DIRT) + carried(Items.COBBLESTONE) < 32)
      return Inventories.insert(w.cargo, stack.copyWithCount(1), true).isEmpty();
    return reserve().getOrDefault(stack.getItem(), 0) > carried(stack.getItem())
        && Inventories.insert(w.cargo, stack.copyWithCount(1), true).isEmpty();
  }

  public int keep(ItemStack stack) {
    return reserve().getOrDefault(stack.getItem(), 0);
  }

  public int replacementSlot(ItemStack candidate) {
    if (missingQuarryPickaxe() && Inventories.pick(candidate)) {
      for (int i = 0; i < 3; i++) if (w.tools.getStackInSlot(i).isEmpty()) return i;
      return -1;
    }
    if (targetState == null
        || !MiningRules.capable(candidate, targetState)
        || MiningRules.select(w, targetState) >= 0) return -1;
    for (int i = 0; i < 3; i++) {
      ItemStack old = w.tools.getStackInSlot(i);
      if (old.isEmpty()
          || Inventories.pick(candidate) && Inventories.pick(old)
          || Inventories.shovel(candidate) && Inventories.shovel(old)) return i;
    }
    return -1;
  }

  /** A missing shovel is a real supply demand, but a pickaxe can keep soft-ground work going. */
  public boolean needsSupplyTool() {
    return needsTool() || missingQuarryShovel();
  }

  private boolean missingQuarryShovel() {
    if (w.job() != WorkerJob.QUARRYTON) return false;
    for (int i = 0; i < w.tools.getSlots(); i++)
      if (Inventories.shovel(w.tools.getStackInSlot(i))) return false;
    return true;
  }

  private boolean restockShovel() {
    if (!missingQuarryShovel()) return false;
    if (level().getGameTime() < shovelStockCheck) return shovelInStorage;
    shovelStockCheck = level().getGameTime() + 20;
    shovelInStorage = false;
    Station site = w.station();
    if (site == null) return false;
    for (BlockPos pos : site.chests) {
      if (!localQuarryStock(site, pos) || (site.flags(pos) & 2) == 0) continue;
      var inventory = Storage.handler(level(), pos, site);
      if (inventory == null) continue;
      for (int slot = 0; slot < inventory.getSlots(); slot++) {
        ItemStack stack = inventory.extractItem(slot, 1, true);
        if (Inventories.shovel(stack) && Storage.accepts(w.tools, stack))
          return shovelInStorage = true;
      }
    }
    return false;
  }

  boolean availableForElevator(boolean returning) {
    return (!servicing || returning && !(serviceReason.equals("Needs cobblestone or dirt")
        && carried(Items.COBBLESTONE) + carried(Items.DIRT) == 0)) && !needsTool();
  }

  void clearWorkPosition(BlockPos block) {
    if (w.isPassenger() || w.elevatorExit != null || w.packing || !w.authorized) return;
    Station site = w.station();
    if (site == null
        || site.mine == null
        || site.mine.quarry == null
        || w.getUUID().equals(site.mine.quarry.extensionWorker)) return;
    if (yieldBlock == null || level().getGameTime() >= yieldBlockUntil) {
      yieldBlock = block.immutable();
      yieldBlockUntil = level().getGameTime() + 80;
      releaseWork();
    }
  }

  public boolean needsTool() {
    if (missingQuarryPickaxe()) return true;
    if (targetState != null) return MiningRules.select(w, targetState) < 0;
    for (int i = 0; i < 3; i++) if (Inventories.pick(w.tools.getStackInSlot(i))) return false;
    return true;
  }

  public boolean acceptsNeededTool(ItemStack candidate) {
    if (missingQuarryPickaxe()) return Inventories.pick(candidate);
    if (!needsTool() && missingQuarryShovel()) return Inventories.shovel(candidate);
    return targetState == null
        ? Inventories.pick(candidate)
        : MiningRules.capable(candidate, targetState);
  }

  private boolean missingQuarryPickaxe() {
    if (w.job() != WorkerJob.QUARRYTON) return false;
    for (int i = 0; i < 3; i++) if (Inventories.pick(w.tools.getStackInSlot(i))) return false;
    return true;
  }

  private String requiredTool() {
    return missingQuarryPickaxe()
        ? "a usable Pickaxe"
        : !needsTool() && missingQuarryShovel()
            ? "a usable Shovel"
            : MiningRules.requiredTool(targetState);
  }

  public boolean courierTravel(MinePlan mine, BlockPos destination, String message) {
    if (access != null && !access.id.equals(mine.id) && returnToSurface()) return false;
    access = mine;
    BlockPos landing =
        mine.strip == null
            ? mine.chamber()
            : mine.chamber()
                .atY(
                    destination.getY()
                        - Math.floorMod(
                            destination.getY() - mine.chamber().getY(), StripMine.LEVEL_STEP));
    if (mine.strip != null && w.getY() < landing.getY() - .7 && returnToSurface()) return false;
    if (goUnderground(landing) || routeToWork(destination)) return false;
    return w.travelTo(destination, message, message);
  }

  public boolean hasOutput() {
    Map<Item, Integer> kept = new HashMap<>();
    for (int i = 0; i < w.cargo.getSlots(); i++) {
      ItemStack stack = w.cargo.getStackInSlot(i);
      int before = kept.getOrDefault(stack.getItem(), 0), limit = keep(stack);
      if (before + stack.getCount() > limit) return true;
      kept.merge(stack.getItem(), stack.getCount(), Integer::sum);
    }
    return false;
  }

  private boolean suppliesReady() {
    Station s = w.station();
    if (s != null && s.mine != null && s.mine.stage == MinePlan.Stage.SITE) {
      Map<Item, Integer> available = new HashMap<>();
      BuildingProject.count(w.cargo, available);
      for (BlockPos p : s.chests)
        if ((s.flags(p) & 2) != 0) {
          var h = Storage.handler(level(), p, s);
          if (h != null) BuildingProject.count(h, available);
        }
      Map<Item, Integer> kit = new HashMap<>(s.mine.minehead(level()).materials);
      kit.put(Items.LADDER, s.mine.ladderCount());
      kit.put(Items.CHEST, 4);
      return kit.entrySet().stream()
          .allMatch(e -> available.getOrDefault(e.getKey(), 0) >= e.getValue());
    }
    if (s != null && s.mine != null && s.mine.quarry != null)
      return carried(Items.TORCH) > 0
          && carried(Items.COBBLESTONE) + carried(Items.DIRT)
              >= (serviceReason.equals("Needs cobblestone or dirt") ? 1 : 32);
    for (var need : reserve().entrySet())
      if (need.getKey() != Items.TORCH
          && need.getKey() != Luminall.BOTTLE.get()
          && carried(need.getKey()) < need.getValue()) return false;
    return true;
  }

  private void serviceTick(Station s) {
    if (!needsTool()
        && serviceReason.startsWith("Needs")
        && !serviceReason.equals("Needs cobblestone or dirt")) {
      String missing = missingSupplies();
      if (!missing.isEmpty()) {
        serviceReason = "Needs " + missing;
        serviceFlags = 0;
      }
    }
    if (access != null && w.getUUID().equals(access.builder))
      access.builderUntil = level().getGameTime() + 60;
    // End a completed supply trip before selecting another chest or returning to the totem.
    if (!hasOutput()
        && (serviceReason.startsWith("Needs")
            || serviceReason.equals("Cargo full")
            || serviceReason.equals("Storage full"))
        && !needsTool()
        && !restockShovel()
        && suppliesReady()
        && (serviceFlags != 64 || carried(Items.TORCH) > 0)) {
      servicing = false;
      serviceArrived = false;
      retry = 0;
      blockedAt = -1;
      w.alerts = 0;
      return;
    }
    if (access != null && access.depotBuilt) {
      if (w.getY() < access.entrance.getY() - 2) {
        for (BlockPos chest : access.depotPositions()) {
          var handler = Storage.depotHandler(level(), chest, access);
          if (handler == null) continue;
          boolean useful = false;
          for (int i = 0; i < handler.getSlots(); i++)
            if (wants(handler.getStackInSlot(i))) {
              useful = true;
              break;
            }
          if (!useful) continue;
          if (returnToPlatform()) return;
          if (w.travelTo(chest, "Returning to mine storage", "Restocking underground"))
            Storage.transfer(w, s, chest, handler, false, true);
          return;
        }
      }
      if (hasOutput()) {
        if (returnToPlatform()) return;
        for (BlockPos chest : access.depotPositions()) {
          var handler = Storage.depotHandler(level(), chest, access);
          if (handler == null) continue;
          boolean accepts = false;
          for (int i = 0; i < w.cargo.getSlots(); i++) {
            ItemStack stack = w.cargo.getStackInSlot(i);
            if (!stack.isEmpty()
                && carried(stack.getItem()) > keep(stack)
                && Storage.accepts(handler, stack)) accepts = true;
          }
          if (!accepts) continue;
          if (w.travelTo(chest, "Returning to mine storage", "Unloading underground"))
            Storage.transfer(w, s, chest, handler, true, false);
          return;
        }
        reason(s, "Underground storage full or blocked", Lumberton.STORAGE);
        return;
      }
      if (serviceReason.equals("Cargo full") || serviceReason.equals("Storage full")) {
        servicing = false;
        retry = 0;
        w.alerts = 0;
        return;
      }
      if (serviceReason.startsWith("Needs")
          && !needsTool()
          && suppliesReady()
          && carried(Items.TORCH) > 0) {
        servicing = false;
        retry = 0;
        w.alerts = 0;
        return;
      }
    }
    // Do not climb out just to discover that there are no useful supplies.
    if (!hasOutput() && !suppliesReady()
        || !hasOutput() && needsTool()
        || serviceFlags == 64 && carried(Items.TORCH) == 0) {
      boolean available = false;
      for (BlockPos p : s.chests) {
        if (!localQuarryStock(s, p)) continue;
        if ((s.flags(p) & 2) == 0) continue;
        var handler = Storage.handler(level(), p, s);
        if (handler != null)
          for (int i = 0; i < handler.getSlots(); i++)
            if (wants(handler.extractItem(i, 64, true))) available = true;
      }
      if (!available) {
        w.getNavigation().stop();
        w.alerts = serviceFlags;
        serviceWait(" — waiting for supplies");
        return;
      }
    }
    if (returnToSurface()) return;
    if (level().getGameTime() < retry) {
      serviceWait("");
      return;
    }
    w.pathDeferred = false;
    BlockPos chest = hasOutput() ? Storage.choose(w, s, false) : null;
    if (chest == null && w.pathDeferred) {
      w.state("Planning storage route");
      return;
    }
    if (chest == null) chest = Storage.choose(w, s, true);
    if (chest == null && w.pathDeferred) {
      w.state("Planning storage route");
      return;
    }
    if (chest != null) {
      w.alerts = 0;
      if (w.travelTo(
          chest,
          hasOutput() ? "Unloading" : "Restocking " + missingSupplies(),
          hasOutput() ? "Unloading" : "Restocking " + missingSupplies()))
        Storage.transfer(w, s, chest);
      return;
    }
    // Storage and route shortages are waiting states. Keep the unload trip active
    // until cargo is actually deposited, instead of descending with the same full load.
    servicing = hasOutput();
    blockedAt = -1;
    retry = level().getGameTime() + 40;
    w.alerts = serviceFlags;
    serviceWait("");
  }

  private void serviceWait(String suffix) {
    if (serviceFlags != 1 || !needsTool()) {
      String missing = missingSupplies();
      if (serviceReason.equals("Needs cobblestone or dirt")) {
        w.state(serviceReason + suffix);
      } else if (serviceReason.startsWith("Needs") && !missing.isEmpty()) {
        boolean courier = w.crafting.courierExists();
        w.state((courier ? "Awaiting Runner: " : "Needs ") + missing);
        w.workIssue =
            WorkIssue.at(
                level(),
                w.blockPosition(),
                w.status(),
                "Missing excavation supplies: "
                    + missing
                    + ". "
                    + (courier
                        ? "A supply request is active. Runners can deliver to this worker or the"
                            + " quarry's own storage. "
                        : "Place these supplies in cargo or worksite storage. ")
                    + "Equipped pickaxes are checked separately from these materials.");
      } else w.state(serviceReason + suffix);
      return;
    }
    String reason = "Needs " + requiredTool();
    String equipped =
        java.util.stream.IntStream.range(0, w.tools.getSlots())
            .mapToObj(
                i -> {
                  ItemStack tool = w.tools.getStackInSlot(i);
                  return "Slot "
                      + (i + 1)
                      + ": "
                      + (tool.isEmpty()
                          ? "empty"
                          : tool.getHoverName().getString()
                              + (tool.isDamageableItem()
                                  ? " ("
                                      + (tool.getMaxDamage() - tool.getDamageValue())
                                      + " durability left)"
                                  : ""));
                })
            .collect(java.util.stream.Collectors.joining("; "));
    String action =
        "Put "
            + requiredTool()
            + " in an equipment slot or an accessible worksite supply chest. "
            + equipped
            + ". "
            + (missingQuarryPickaxe()
                ? "Quarry Miners require a usable pickaxe before excavation and a replacement when it"
                    + " breaks. A shovel is optional and cannot replace the required pickaxe."
                : targetState == null
                    ? "A pickaxe is required before selecting the next mining block."
                    : "None of the equipped tools can harvest this block. The tool must have"
                        + " durability remaining and meet the block's harvest requirement.");
    if (target != null && targetState != null) w.blocked(target, reason + suffix, action);
    else {
      w.state(reason + suffix);
      w.workIssue = new CompoundTag();
      w.workIssue.putString("Reason", reason + suffix);
      w.workIssue.putString("Block", "No mining block selected yet");
      w.workIssue.putString(
          "Coordinates", "Not selected; worker at " + w.blockPosition().toShortString());
      w.workIssue.putString("Dimension", level().dimension().location().toString());
      w.workIssue.putString("Action", action);
    }
  }

  String missingSupplies() {
    List<String> missing = new ArrayList<>();
    if (needsTool() || restockShovel()) missing.add(requiredTool());
    requiredStock()
        .forEach(
            (item, count) -> {
              int deficit = count - carried(item);
              if (deficit > 0 && item != Luminall.BOTTLE.get())
                missing.add(deficit + " × " + new ItemStack(item).getHoverName().getString());
            });
    return String.join(", ", missing);
  }

  /** Nearby Totem scan ranges can overlap. Couriers supply the quarry, not a remote shed trip. */
  boolean localQuarryStock(Station s, BlockPos pos) {
    if (w.job() != WorkerJob.QUARRYTON || !w.crafting.courierExists()) return true;
    return WorldData.get(level()).buildings.values().stream()
        .noneMatch(p -> !p.totem.equals(s.identity) && p.ready && p.contains(level(), pos));
  }

  public void tick(Station s) {
    if (s.purpose == WorksitePurpose.QUARRY
        && s.project() != null
        && s.project().ready
        && (s.mine == null || s.mine.entrance == null)) {
      if (s.mine == null) s.mine = new MinePlan();
      s.mine.quarry = QuarryPlan.create(level(), s.project());
      if (s.quarryBottom != null)
        s.mine.quarry.bottomY =
            Math.max(level().getMinBuildHeight(), Math.min(s.mine.quarry.topY, s.quarryBottom));
      s.mine.entrance = new SiteLayout(s.project(), level()).shaft();
      s.mine.forward = s.project().front;
      s.mine.shaftDepth = 0;
      s.mine.rustic = false;
      s.mine.depotRequired = false;
      s.mine.depotBuilt = false;
      s.mine.entranceComplete = true;
      s.mine.stage = MinePlan.Stage.READY;
      s.mine.edgeQuarry = false;
      s.changed();
    }
    if (s.mine != null && s.mine.entrance == null && s.project() != null && s.project().ready) {
      s.mine.entrance = s.project().at(level(), 3, 1, 3);
      s.mine.forward = s.project().front;
      s.mine.rustic = true;
      s.mine.entranceComplete = true;
      s.mine.strip = new StripMine();
      s.mine.shaftDepth = s.mine.strip.depth();
      s.mine.stage = MinePlan.Stage.SHAFT;
      s.mine.edgeQuarry = false;
      s.changed();
    }
    if (s.mine == null) {
      s.mine = new MinePlan();
      if (s.project() != null && s.project().ready) {
        s.mine.entrance = s.project().at(level(), 3, 1, 3);
        s.mine.forward = s.project().front;
        s.mine.rustic = true;
        s.mine.entranceComplete = true;
        s.mine.stage = MinePlan.Stage.SHAFT;
        s.mine.strip = new StripMine();
        s.mine.edgeQuarry = false;
      }
      s.changed();
    }
    MinePlan m = s.mine;
    if (m.quarry != null) m.quarry.restoreMissingFootprint(s);
    if (access != null && !access.id.equals(m.id) && returnToSurface()) return;
    WorksiteCleanup.bindMine(s);
    access = m;
    if (m.stage.ordinal() > MinePlan.Stage.ARCH.ordinal()) m.entranceComplete = true;
    if (m.entrance != null) WorldData.get(level()).mines.put(m.id, m);
    if (m.quarry != null && m.quarry.clearLegacyHazardPause(m)) changed(s);
    if (revision != m.revision) {
      releaseWork();
      revision = m.revision;
      target = null;
      staged = null;
    }
    if (m.quarry != null && s.project().elevatorId == null && !QuarryElevator.initialize(s)) {
      reason(s, "Elevator platform incomplete", 16);
      return;
    }
    if (m.quarry != null && m.quarry.bedrockComplete() && !m.paused) {
      if (servicing) { serviceTick(s); return; }
      if (repairShaftCasing(s)) return;
    }
    if (m.quarry != null && !m.quarry.canExcavate(s, m.quarry.y() - 1)) {
      releaseWork();
      if (m.quarry.bedrockComplete()) {
        // Completion recalls every assigned miner, before supplies or further work.
        servicing = false;
        if (!returnToSurface())
          w.travelTo(s.getBlockPos(), "Returning from completed quarry", m.quarry.completionReason);
      } else reason(s, "Quarry area unloaded", 0);
      return;
    }
    if (m.paused) {
      releaseWork();
      if ((m.strip != null || m.quarry != null) && returnToSurface()) return;
      w.getNavigation().stop();
      if (m.strip != null || m.quarry != null) {
        reason(s, m.reason, 16);
        return;
      }
      w.alerts = 0;
      w.state("Mine paused — holding position");
      return;
    }
    // Finish the physical dismount before any work or supply task can issue another path.
    // The working-layer height test becomes true before the worker is clear of the ladder.
    if (climb != 0 || exiting) {
      w.state(exiting ? "Leaving ladder" : climb > 0 ? "Climbing up" : "Climbing down");
      return;
    }
    if (m.quarry != null && w.getUUID().equals(m.quarry.extensionWorker)
        && level().getGameTime() < m.quarry.extensionUntil && availableForElevator(true)) {
      QuarryElevatorAccess.extend(w, s, true);
      return;
    }
    if (servicing) {
      serviceTick(s);
      return;
    }
    if (m.quarry != null && yieldWorkPosition(s)) return;
    if (missingQuarryPickaxe()) {
      service(s, "Needs capable tool", 1);
      return;
    }
    if (level().getGameTime() < retry) {
      w.state(serviceReason);
      return;
    }
    if (m.strip != null) {
      fixedStrip(s);
      return;
    }
    if (m.quarry != null) {
      fixedQuarry(s);
      return;
    }
    if (m.stage == MinePlan.Stage.READY
        && w.getY() >= m.entrance.getY() - .2
        && (needsTool() || carried(Items.TORCH) == 0)) {
      service(s, needsTool() ? "Needs capable tool" : "Needs torches", needsTool() ? 1 : 64);
      return;
    }
    if (m.stage.ordinal() > MinePlan.Stage.SHAFT.ordinal()
        && !level().getBlockState(m.ladder(1)).equals(m.ladderState())
        && !repairTopLadder(s)) return;
    if (m.stage == MinePlan.Stage.READY && goUnderground(m.chamber())) return;
    boolean independentTunnel = m.stage == MinePlan.Stage.READY && m.mode == MinePlan.Mode.TUNNEL;
    if (independentTunnel && m.claimTunnel(w, s) == null) {
      reason(s, "No unclaimed tunnel fits in mining range", 0);
      return;
    }
    if (level().getGameTime() < yieldUntil || !independentTunnel && !m.claim(w)) {
      reason(
          s,
          m.stage == MinePlan.Stage.READY
              ? "Sharing mine — waiting for work face"
              : "Waiting for builder",
          0);
      return;
    }
    if (m.redirecting) {
      redirect(s);
      return;
    }
    if (m.depotBuilt
        && m.depotPositions().stream()
            .anyMatch(p -> !level().hasChunkAt(p) || !level().getBlockState(p).is(Blocks.CHEST))) {
      m.depotBuilt = false;
      m.stage = MinePlan.Stage.STORAGE;
      m.construction = 0;
      changed(s);
    }
    if (m.stage == MinePlan.Stage.STORAGE) {
      buildDepot(s);
      return;
    }
    if (m.mode == MinePlan.Mode.QUARRY && m.quarrySide == 0) {
      m.quarrySide = m.lateral == 0 ? 1 : -m.lateral;
      changed(s);
    }
    MinePlan.Tunnel ownTunnel = independentTunnel ? m.tunnel(w.getUUID()) : null;
    if (ownTunnel != null && ownTunnel.wet) {
      tunnel(s);
      return;
    }
    if (m.stage != MinePlan.Stage.SITE && m.stage != MinePlan.Stage.ARCH && lighting(s)) return;
    if (m.stage == MinePlan.Stage.SITE) {
      if (!suppliesReady()) {
        service(s, "Needs entrance supplies", 16);
        return;
      }
      if (!Inventories.pick(w.activeTool())
          && w.tools.getStackInSlot(0).isEmpty()
          && w.tools.getStackInSlot(1).isEmpty()
          && w.tools.getStackInSlot(2).isEmpty()) {
        service(s, "Needs capable tool", 1);
        return;
      }
      findSite(s);
      return;
    }
    if (!suppliesReady() && m.stage != MinePlan.Stage.READY) {
      service(s, "Needs construction supplies", 16);
      return;
    }
    if (m.stage != MinePlan.Stage.READY) {
      var tasks = m.constructionTasks(level());
      // Skip already-correct cells in one bounded pass, including partial entrance reloads.
      for (int skipped = 0; skipped < 32 && m.construction < tasks.size(); skipped++) {
        var next = tasks.get(m.construction);
        var actual = level().getBlockState(next.pos());
        if (next.placement() && Construction.matches(actual, next.place())
            || !next.placement() && actual.isAir()) m.construction++;
        else if (!next.placement()
            && m.construction + 1 < tasks.size()
            && tasks.get(m.construction + 1).placement()
            && tasks.get(m.construction + 1).pos().equals(next.pos())
            && Construction.matches(actual, tasks.get(m.construction + 1).place()))
          m.construction += 2;
        else break;
      }
      if (m.construction >= tasks.size()) {
        if (m.stage == MinePlan.Stage.ARCH) {
          m.entranceComplete = true;
          m.stage = MinePlan.Stage.SHAFT;
          m.retain(m.entrance.relative(m.forward));
        } else if (m.stage == MinePlan.Stage.SHAFT) m.stage = MinePlan.Stage.CHAMBER;
        else {
          m.stage = m.depotRequired ? MinePlan.Stage.STORAGE : MinePlan.Stage.READY;
          for (int x = -1; x <= 1; x++)
            for (int z = 0; z <= 2; z++) m.retain(m.at(x, -m.shaftDepth, z));
        }
        m.construction = 0;
        changed(s);
        s.changed();
        return;
      }
      var task = tasks.get(m.construction);
      if (m.stage == MinePlan.Stage.SHAFT) {
        int depth = m.construction / 3 + m.firstLadder();
        if (depth > m.firstLadder() && goUnderground(m.entrance.below(depth - 1))) return;
      } else if (m.stage == MinePlan.Stage.CHAMBER && goUnderground(m.chamber())) return;
      // Existing full terrain is valid ladder backing; no free replacement is needed.
      if (task.activity().equals("Backing ladder")
          && level().getBlockState(task.pos()).isFaceSturdy(level(), task.pos(), m.forward)) {
        m.construction++;
        changed(s);
        return;
      }
      if (execute(s, task)) {
        m.construction++;
        changed(s);
      }
      return;
    }
    if (!accessValid(s)) return;
    if (m.mode == MinePlan.Mode.TUNNEL) tunnel(s);
    else quarry(s);
  }

  // Follow equal-strength streams as well as gradients. Falling columns and some modded
  // fluids can span several cells at the same level. Stop at the first wall thickness.
  private BlockPos quarryInlet(Station site, BlockPos start) {
    var q = site.mine.quarry;
    var pending = new ArrayDeque<BlockPos>();
    Set<BlockPos> seen = new HashSet<>();
    pending.add(start);
    seen.add(start);
    while (!pending.isEmpty()) {
      var cell = pending.removeFirst();
      var fluid = level().getFluidState(cell);
      if (q.fluidWall(site, cell) || fluid.isSource()) return cell;
      for (Direction side : Direction.values()) {
        if (side == Direction.DOWN) continue;
        var next = cell.relative(side);
        if (next.getY() > q.topY + 1 || !level().hasChunkAt(next) || seen.contains(next)) continue;
        var other = level().getFluidState(next);
        if (other.isEmpty() || !other.getType().isSame(fluid.getType())) continue;
        if (q.fluidWall(site, next)) return next;
        if ((side == Direction.UP || other.getAmount() >= fluid.getAmount())
            && (q.contains(next) || q.accessCell(site.mine, next))) {
          seen.add(next);
          pending.addLast(next);
        }
      }
    }
    return null;
  }

  private boolean canSealFromHere(BlockPos fluid) {
    return level().getFluidState(fluid).is(net.minecraft.tags.FluidTags.WATER)
        && Lumberton.withinWaterFillReach(w.position(), fluid) || w.inReach(fluid);
  }

  private boolean quarryFluid(Station s, BlockPos target, boolean excavating) {
    MinePlan mine = s.mine;
    QuarryPlan quarry = mine.quarry;
    List<BlockPos> cells = new ArrayList<>(List.of(target));
    if (excavating) {
      for (Direction direction : Direction.values()) {
        BlockPos neighbor = target.relative(direction);
        if (!level().hasChunkAt(neighbor)) {
          reason(s, "Area unloaded", 0);
          return true;
        }
        if (level().getFluidState(neighbor).isEmpty()) continue;
        // Fluid underneath cannot flow up into the cut. A recorded plug must keep
        // its horizontal seal until its feeder has been contained.
        if (direction == Direction.DOWN
            || !quarry.plugs.contains(target.asLong())
                && level().getBlockState(target).isFaceSturdy(level(), target, direction)
                && direction != Direction.UP && !canSealFromHere(neighbor)) continue;
        cells.add(neighbor);
      }
    }
    for (BlockPos cell : cells) {
      if (!level().hasChunkAt(cell)) {
        reason(s, "Area unloaded", 0);
        return true;
      }
      if (level().getFluidState(cell).isEmpty()) continue;
      if (excavating && quarry.plugs.contains(target.asLong()) && !cell.equals(target)
          && w.inReach(target) && !canSealFromHere(cell)) {
        // A pre-existing plug may conceal the only face of its feeder. Expose it once.
        // On the next pass, flowing fluid leads back to the inlet instead of being replugged.
        var hit = level().clip(new net.minecraft.world.level.ClipContext(w.getEyePosition(),
            Vec3.atCenterOf(cell), net.minecraft.world.level.ClipContext.Block.COLLIDER,
            net.minecraft.world.level.ClipContext.Fluid.NONE, w));
        if (hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && hit.getBlockPos().equals(target)) continue;
      }
      if (excavating && (quarry.contains(cell) || quarry.accessCell(mine, cell))) {
        BlockPos inlet = quarryInlet(s, cell);
        if (inlet == null) {
          var fluid = level().getFluidState(cell).getType();
          level().scheduleTick(cell, fluid, fluid.getTickDelay(level()));
          w.state("Waiting for quarry fluid to drain");
          return true;
        }
        cell = inlet;
      }
      if (!quarry.contains(cell) && !quarry.accessCell(mine, cell)) {
        if (!quarry.fluidWall(s, cell)) continue;
        // Open the cut to expose a buried wall face before attempting to line it.
        if (excavating && level().getFluidState(target).isEmpty()
            && !level().getBlockState(target).isAir() && !quarry.plugs.contains(target.asLong())
            && !canSealFromHere(cell)) continue;
        lineQuarryWall(s, cell);
        return true;
      }
      Item filler =
          QuarryPlan.FILLERS.stream().filter(item -> carried(item) > 0).findFirst().orElse(null);
      if (filler == null) {
        service(s, "Needs safe filler blocks", 16);
        returnToSurface();
        return true;
      }
      var state = ((BlockItem) filler).getBlock().defaultBlockState();
      if (execute(s, new MinePlan.Task(cell, state, "Plugging quarry fluid"))) {
        if (!level().getBlockState(cell).isAir()) quarry.plugs.add(cell.asLong());
        if (cell.getY() == quarry.y())
          for (int i = 0; i < 225; i++) if (quarry.cell(mine, i).equals(cell)) quarry.done.clear(i);
        changed(s);
      }
      return true;
    }
    return false;
  }

  private void fixedQuarry(Station s) {
    MinePlan mine = s.mine;
    QuarryPlan quarry = mine.quarry;
    quarry.refreshRefills(level(), mine, false);
    if (quarry.complete && !quarry.hasRefills()) {
      if (repairShaftCasing(s)) return;
      if (hasOutput()) {
        service(s, "Cargo full", Lumberton.CARGO);
        return;
      }
      if (!returnToSurface()) reason(s, quarry.completionReason, 0);
      return;
    }
    if (!quarry.hasRefills()
        && quarry.y() < Math.max(level().getMinBuildHeight(), quarry.bottomY)) {
      quarry.complete = true;
      quarry.completionReason = "Quarry stopped at bottom Y " + quarry.bottomY;
      if (quarry.excavatedAny && quarry.bottomY <= level().getMinBuildHeight())
        TownAdvancements.award(w, "rock_bottom");
      changed(s);
      return;
    }
    if (needsTool() || restockShovel()) {
      service(s, "Needs capable tool", 1);
      return;
    }
    if (carried(Items.TORCH) == 0) {
      service(s, "Needs torches", 64);
      return;
    }
    var shaftRepair = quarry.shaftRepair(level());
    if (shaftRepair != null && (quarry.contains(w.blockPosition()) || w.inReach(shaftRepair))) {
      elevatorCut(s, shaftRepair);
      return;
    }
    if (repairShaftCasing(s)) return;
    if (quarry.hasRefills()) {
      if (!w.forestryAccess.active() && QuarryElevatorAccess.travel(w, false)) return;
      BlockPos refill = quarry.claimRefill(w, s);
      if (refill == null) {
        QuarryElevatorAccess.stopMotion(w);
        reason(s, "Waiting for upper quarry blocks", 0);
      } else if (!quarryFluid(s, refill, true)
          && execute(s, new MinePlan.Task(refill, null, "Quarrying"))) {
        quarry.finishRefill(refill);
        w.forestryAccess.finish();
        mine.exposed(refill);
        changed(s);
      }
      return;
    }
    if (quarry.done.cardinality() == 225) {
      if (!QuarryElevatorAccess.extend(w, s)) return;
      quarry.refreshRefills(level(), mine, true);
      if (quarry.hasRefills()) return;
      if (quarry.excavatedLayer) TownAdvancements.award(w, "quarry");
      quarry.next();
      mine.release(w.getUUID());
      changed(s);
      return;
    }
    var elevatorLayout = new QuarryElevatorLayout(s.project(), level());
    int landing = elevatorLayout.lowerFloor(level(), quarry);
    if (landing == Integer.MIN_VALUE && QuarryElevatorAccess.repairFloodedApproach(w, s, elevatorLayout)) return;
    if (landing != Integer.MIN_VALUE && landing < elevatorLayout.top - quarry.elevatorDepth) {
      if (!QuarryElevatorAccess.extend(w, s) && w.getUUID().equals(quarry.extensionWorker)) return;
    }
    if (QuarryElevatorAccess.travel(w, false)) return;
    if (lighting(s)) return;
    int cell = quarry.claim(w, s);
    if (cell < 0) {
      reason(s, "Sharing quarry — waiting for a work cell", 0);
      return;
    }
    BlockPos target = quarry.cell(mine, cell);
    if (quarry.refilledAbove(level(), mine, cell)) return;
    if (quarryFluid(s, target, true)) return;
    var state = level().getBlockState(target);
    if (QuarryPlan.ignored(state)) {
      quarry.finish(cell, false);
      changed(s);
      return;
    }
    if (state.getDestroySpeed(level(), target) < 0) {
      if (state.is(Blocks.BEDROCK)) {
        quarry.finishAtBedrock(s, target.getY());
        releaseWork();
        return;
      }
      quarry.finish(cell, true);
      changed(s);
      return;
    }
    if (!state.isAir() && !MiningRules.supported(level(), w.blockPosition())) {
      retreat(s, target);
      return;
    }
    if (execute(s, new MinePlan.Task(target, null, "Quarrying"))) {
      if (state.isAir()) reason(s, "Checking cleared quarry layer", 0);
      quarry.excavatedLayer |= !state.isAir();
      quarry.excavatedAny |= !state.isAir();
      changed(s);
      if (!state.isAir() && quarryFluid(s, target, true)) return;
      if (!lineQuarryCell(s, target)) return;
      quarry.finish(cell, false);
      if (quarry.done.cardinality() == 225 && quarry.excavatedLayer)
        TownAdvancements.award(w, "quarry");
      mine.exposed(target);
      changed(s);
    }
  }

  private void lineQuarryWall(Station site, BlockPos pos) {
    if (carried(Items.COBBLESTONE) + carried(Items.DIRT) == 0) {
      service(site, "Needs cobblestone or dirt", 0);
      return;
    }
    execute(site, new MinePlan.Task(pos, Blocks.COBBLESTONE.defaultBlockState(), "Lining quarry wall"));
  }

  boolean lineShaft(Station site, BlockPos p) {
    if (carried(Items.COBBLESTONE) + carried(Items.DIRT) == 0) {
      service(site, "Needs cobblestone or dirt", 0);
      return false;
    }
    return execute(site, new MinePlan.Task(p, Blocks.COBBLESTONE.defaultBlockState(),
        "Lining quarry elevator shaft"));
  }

  private boolean repairShaftCasing(Station site) {
    var q = site.mine.quarry;
    shaftRepairTrip = false;
    if (q.extensionWorker != null && level().getGameTime() < q.extensionUntil) return false;
    BlockPos gap = null;
    double nearest = Double.MAX_VALUE;
    for (var p : q.casingGaps(level())) {
      if (!level().hasChunkAt(p) || !QuarryPlan.casingGap(level(), p)) continue;
      if (w.position().closerThan(Vec3.atCenterOf(p), 7) && w.inReach(p)) {
        lineShaft(site, p);
        return true;
      }
      double distance = w.distanceToSqr(Vec3.atCenterOf(p));
      if (distance < nearest) { gap = p; nearest = distance; }
    }
    if (gap == null) return false;
    if (carried(Items.COBBLESTONE) + carried(Items.DIRT) == 0) {
      service(site, "Needs cobblestone or dirt", 0);
      return true;
    }
    // Approach low breaches from the pit. Higher ones can be reached from the moving deck.
    final BlockPos breach = gap;
    var layout = new QuarryElevatorLayout(site.project(), level());
    boolean underground = w.getY() < layout.top + .8
        && (q.contains(w.blockPosition()) || layout.column(w.blockPosition()));
    if (underground && !layout.column(w.blockPosition())
        && gap.getY() <= layout.top - q.elevatorDepth + 2) {
      var landing = layout.lowerLandings(level(), q).stream()
          .min(Comparator.comparingDouble(p -> p.distSqr(breach))).orElse(null);
      var lift = QuarryElevator.get(site);
      if (lift != null && landing != null && !lift.approachLanding(w, landing, "Approaching shaft wall"))
        return true;
    }
    shaftRepairTrip = true;
    QuarryElevatorAccess.travel(w, underground);
    return true;
  }

  boolean repairRide(Station site) {
    return shaftRepairTrip && w.authorized && !w.packing && w.isAlive() && w.operating() > 0
        && site != null && !site.recalled && Objects.equals(w.totemId, site.identity)
        && site.mine == access && access != null && access.quarry != null
        && !access.paused && revision == access.revision && !servicing;
  }

  void repairFromDeck() {
    if (!shaftRepairTrip) return;
    Station site = w.station();
    if (!repairRide(site)) return;
    var q = access.quarry;
    boolean stocked = carried(Items.COBBLESTONE) + carried(Items.DIRT) > 0;
    for (var p : q.casingGaps(level())) {
      if (stocked && w.position().closerThan(Vec3.atCenterOf(p), 7)
          && level().hasChunkAt(p) && QuarryPlan.casingGap(level(), p) && w.inReach(p)) {
        lineShaft(site, p);
        return;
      }
    }
    var cut = q.shaftRepair(level());
    if (cut != null && w.inReach(cut)
        && (q.plugs.contains(cut.asLong()) || stocked && level().getFluidState(cut).isSource()))
      elevatorCut(site, cut);
  }

  private boolean lineQuarryCell(Station site, BlockPos cell) {
    QuarryPlan q = site.mine.quarry;
    List<BlockPos> positions = new ArrayList<>();
    if (cell.getY() > level().getMinBuildHeight()) positions.add(cell.below());
    positions.addAll(q.walls(cell));
    for (BlockPos pos : positions) {
      if (pos.getY() == cell.getY() && q.liningAccess(site, pos)) continue;
      if (!level().hasChunkAt(pos)) {
        reason(site, "Area unloaded", 0);
        return false;
      }
      if (pos.getY() == cell.getY() && q.wallOre(site, pos)) {
        if (carried(Items.COBBLESTONE) + carried(Items.DIRT) == 0)
          service(site, "Needs cobblestone or dirt", 0);
        else execute(site, new MinePlan.Task(pos, null, "Mining quarry wall ore"));
        return false;
      }
      if (!level().getBlockState(pos).isAir() && level().getFluidState(pos).isEmpty()) {
        if (pos.getY() == cell.getY()) {
          var backing = pos.offset(pos.subtract(cell));
          if (level().hasChunkAt(backing) && Lumberton.withinWaterFillReach(w.position(), backing)
              && q.backingWater(site, backing) && carried(Items.COBBLESTONE) + carried(Items.DIRT) > 0) {
            var seal = new MinePlan.Task(backing, Blocks.COBBLESTONE.defaultBlockState(), "Sealing water behind quarry wall");
            // The wall already contains the fluid. An optional repair must never hold up this row.
            if (MiningRules.hazard(w, site, seal) == null) execute(site, seal);
          }
        }
        continue;
      }
      if (quarryFluid(site, pos, false)) return false;
      if (!level().getBlockState(pos).isAir()) continue;
      if (!MiningRules.supported(level(), w.blockPosition())) {
        retreat(site, pos);
        return false;
      }
      if (pos.getY() == cell.getY() && !w.inReach(pos) && MiningRules.supported(level(), cell)) {
        walkTo(cell);
        w.state("Approaching quarry wall");
        return false;
      }
      if (carried(Items.COBBLESTONE) + carried(Items.DIRT) == 0) {
        service(site, "Needs cobblestone or dirt", 0);
        return false;
      }
      execute(
          site,
          new MinePlan.Task(
              pos,
              Blocks.COBBLESTONE.defaultBlockState(),
              pos.getY() == cell.getY() ? "Lining quarry wall" : "Laying quarry floor"));
      return false;
    }
    return true;
  }

  boolean elevatorCut(Station station, BlockPos cell) {
    return !quarryFluid(station, cell, true)
        && execute(station, new MinePlan.Task(cell, null, "Extending quarry elevator"), true);
  }

  boolean elevatorLanding(Station station, BlockPos cell) {
    return execute(station, new MinePlan.Task(cell, Blocks.COBBLESTONE.defaultBlockState(),
        "Restoring elevator return landing"));
  }

  private void pauseStrip(Station s, String message) {
    s.mine.paused = true;
    releaseWork();
    reason(s, message, 16);
    s.changed();
    returnToSurface();
  }

  /** The fixed plan supplies one bounded transaction; the existing executor owns all mutations. */
  private void fixedStrip(Station s) {
    MinePlan m = s.mine;
    StripMine plan = m.strip;
    if (plan.complete) {
      if (!returnToSurface()) reason(s, "Strip mine complete: lowest reachable level", 0);
      return;
    }
    if (m.chamber().getY() <= level().getMinBuildHeight()) {
      pauseStrip(s, "Lowest reachable level: no supported landing below the build limit");
      return;
    }
    if (needsTool()) {
      service(s, "Needs capable tool", 1);
      return;
    }
    if (carried(Items.TORCH) == 0) {
      service(s, "Needs torches", 64);
      return;
    }
    if (m.stage != MinePlan.Stage.READY) {
      if (!m.claim(w)) {
        reason(s, "Waiting for shared access construction", 0);
        return;
      }
      var tasks = m.constructionTasks(level());
      if (m.construction >= tasks.size()) {
        if (m.stage == MinePlan.Stage.SHAFT) m.stage = MinePlan.Stage.CHAMBER;
        else if (m.stage == MinePlan.Stage.CHAMBER) m.stage = MinePlan.Stage.STORAGE;
        else {
          m.depotBuilt = true;
          m.stage = MinePlan.Stage.READY;
          m.release(w.getUUID());
          s.refreshStorage();
        }
        m.construction = 0;
        changed(s);
        s.changed();
        return;
      }
      var task = tasks.get(m.construction);
      BlockPos pos = task.pos();
      if (!level().hasChunkAt(pos)) {
        reason(s, "Area unloaded", 0);
        return;
      }
      var actual = level().getBlockState(pos);
      // Adopt sound terrain as support; never replace ore with decorative cobblestone.
      boolean support =
          task.activity().equals("Backing ladder") || task.activity().equals("Supporting landing");
      if (support
              && actual.isFaceSturdy(
                  level(), pos, task.activity().equals("Backing ladder") ? m.forward : Direction.UP)
          || task.placement() && Construction.matches(actual, task.place())) {
        if (support) m.supports.add(pos.asLong());
        if (task.placement() && task.place().is(Blocks.CHEST)) m.placedChests.add(pos.asLong());
        m.construction++;
        changed(s);
        return;
      }
      // The installed ladder satisfies the matching excavation task after a reload.
      if (!task.placement() && actual.equals(m.ladderState())) {
        m.construction++;
        changed(s);
        return;
      }
      if (m.stage == MinePlan.Stage.SHAFT) {
        int depth = m.entrance.getY() - pos.getY();
        if (depth > 1 && goUnderground(m.ladder(depth - 1))) return;
        if (!task.placement() && depth > 2 && !m.passage.contains(pos.asLong())) {
          String opening = plan.opening(level(), m, pos, false);
          if (opening.equals("Area unloaded")) {
            reason(s, opening, 0);
            return;
          }
          if (!opening.isEmpty()) {
            pauseStrip(s, "Shaft blocked: " + opening + " — make safe and resume");
            return;
          }
        }
      } else {
        if (goUnderground(m.chamber())) return;
        if (lighting(s)) return;
        if (!task.placement() && !m.passage.contains(pos.asLong())) {
          String opening = plan.opening(level(), m, pos, false);
          if (opening.equals("Area unloaded")) {
            reason(s, opening, 0);
            return;
          }
          if (!opening.isEmpty()) {
            pauseStrip(s, "Landing blocked: " + opening + " — make safe and resume");
            return;
          }
        }
      }
      if (!task.placement() && actual.getDestroySpeed(level(), pos) < 0) {
        pauseStrip(s, "Access blocked by unbreakable terrain");
        return;
      }
      if (execute(s, task)) {
        if (!task.placement()) {
          m.passage.add(pos.asLong());
          if (task.activity().equals("Clearing landing") && pos.getY() == m.chamber().getY())
            m.retain(pos);
        } else if (support) m.supports.add(pos.asLong());
        m.construction++;
        changed(s);
      }
      return;
    }
    if (plan.floorDone(level())) {
      if (returnToSurface()) return;
      if (s.loadedWorkers().stream()
          .anyMatch(
              peer -> peer.job() == WorkerJob.MININGTON && peer.getY() < m.entrance.getY() - 1)) {
        reason(s, "Waiting for miners to clear this level", 0);
        return;
      }
      if (m.chamber().getY() - StripMine.LEVEL_STEP <= level().getMinBuildHeight()) {
        plan.complete = true;
        changed(s);
        return;
      }
      plan.floors.add(new StripMine.Floor());
      m.shaftDepth = plan.depth();
      m.stage = MinePlan.Stage.SHAFT;
      m.construction = 0;
      m.depotBuilt = false;
      m.revision++;
      changed(s);
      s.changed();
      return;
    }
    if (goUnderground(m.chamber())) return;
    if (!accessValid(s) || lighting(s)) return;
    int branch = -1;
    BlockPos pos;
    if (plan.current().corridor < 150) {
      if (!m.claim(w)) {
        reason(s, "Waiting for center corridor construction", 0);
        return;
      }
      pos = plan.corridorCell(m);
    } else {
      branch = plan.claim(w, s);
      if (branch < 0) {
        reason(s, "Waiting for an available passage", 0);
        return;
      }
      pos = plan.branchCell(m, level(), branch);
    }
    if (!level().hasChunkAt(pos)) {
      reason(s, "Area unloaded", 0);
      return;
    }
    String opening = plan.opening(level(), m, pos, branch >= 0);
    if (opening.equals("Area unloaded")) {
      reason(s, opening, 0);
      return;
    }
    if (!opening.isEmpty()) {
      if (branch >= 0) {
        var b = plan.current().branches.get(branch);
        b.stopped = opening + " at " + pos.toShortString();
        releaseWork();
        target = null;
        staged = null;
        reason(s, "Passage " + (branch + 1) + " stopped: " + opening, 0);
        changed(s);
        routeBack();
      } else pauseStrip(s, "Center corridor blocked: " + opening + " — make safe and resume");
      return;
    }
    BlockPos feet = pos.getY() == m.chamber().getY() ? pos : pos.below();
    if (!MiningRules.supported(level(), feet)) {
      reason(s, "Passage floor needs support", 16);
      return;
    }
    boolean hadBlock = !level().getBlockState(pos).isAir();
    if (execute(s, new MinePlan.Task(pos, null, "Mining fixed passage"))) {
      if (branch < 0) plan.current().corridor++;
      else {
        var passage = plan.current().branches.get(branch);
        passage.cell++;
        passage.excavated |= hadBlock;
        if (passage.excavated
            && passage.stopped.isEmpty()
            && passage.cell >= plan.shapes(level()).get(branch).length() * 2)
          TownAdvancements.award(w, "mine");
      }
      m.passage.add(pos.asLong());
      if (pos.equals(feet)) m.retain(feet);
      changed(s);
    }
  }

  private void findSite(Station s) {
    MinePlan m = s.mine;
    if (level().getGameTime() < m.nextSearch) {
      reason(s, "Finding mine site", 0);
      return;
    }
    if (sites == null) {
      sites = new ArrayList<>();
      int r = s.miningRange();
      for (int x = -r; x <= r; x++)
        for (int z = -r; z <= r; z++) sites.add(s.getBlockPos().offset(x, 0, z));
      sites.sort(
          Comparator.comparingDouble((BlockPos p) -> p.distSqr(s.getBlockPos()))
              .thenComparingLong(BlockPos::asLong));
    }
    if (!WorldEvents.budget(400)) {
      w.state("Finding mine site");
      return;
    }
    if (m.search >= sites.size() * 4) {
      m.search = 0;
      m.nextSearch = level().getGameTime() + 200;
      service(s, "No safe mine site in range", 16);
      return;
    }
    BlockPos column = sites.get(m.search / 4);
    Direction facing = Direction.from2DDataValue(m.search++ % 4);
    if (!level().hasChunkAt(column)) {
      reason(s, "Area unloaded", 0);
      return;
    }
    int y =
        level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column.getX(), column.getZ());
    BlockPos p = new BlockPos(column.getX(), y, column.getZ());
    if (Math.abs(y - s.getBlockPos().getY()) > Balance.MINING_HEIGHT.get()
        || !WorldData.get(level()).siteAvailable(p)) return;
    MinePlan proposed = new MinePlan();
    proposed.rustic = true;
    proposed.entrance = p;
    proposed.forward = facing;
    if (!proposed.laneFits(s, 0, 1)
        || (!proposed.laneFits(s, 1, 1) && !proposed.laneFits(s, 1, -1))) return;
    for (int x = -3; x <= 3; x++)
      for (int z = -3; z <= 3; z++) {
        BlockPos ground = proposed.at(x, 0, z);
        if (!siteCell(s, ground) || !MiningRules.supported(level(), ground)) return;
        for (int dy = -1; dy < 6; dy++) if (!siteCell(s, ground.above(dy))) return;
      }
    for (int d = 1; d <= m.shaftDepth; d++) if (!siteCell(s, p.below(d))) return;
    for (int x = -1; x <= 1; x++)
      for (int z = 0; z <= 2; z++)
        for (int dy = -m.shaftDepth; dy <= 2 - m.shaftDepth; dy++)
          if (!siteCell(s, proposed.at(x, dy, z))) return;
    for (int z = 3; z <= 34; z++)
      if (!siteCell(s, proposed.at(0, -m.shaftDepth, z))
          || !siteCell(s, proposed.at(0, 1 - m.shaftDepth, z))) return;
    if (!w.canReach(p)) {
      if (w.pathDeferred) m.search--;
      return;
    }
    m.entrance = p;
    m.rustic = true;
    m.forward = facing;
    m.stage = MinePlan.Stage.ARCH;
    m.construction = 0;
    WorldData.get(level()).mines.put(m.id, m);
    changed(s);
    s.changed();
  }

  private boolean siteCell(Station s, BlockPos p) {
    if (!level().hasChunkAt(p)
        || level().isOutsideBuildHeight(p)
        || !MinePlan.inBounds(s, p)
        || WorldData.get(level()).protectedAt(p)
        || WorldData.get(level()).buildings.values().stream()
            .anyMatch(b -> b.approved && b.contains(level(), p))) return false;
    BlockState b = level().getBlockState(p);
    return !b.hasBlockEntity()
        && level().getFluidState(p).isEmpty()
        && (Construction.soft(b) || b.is(MiningRules.TERRAIN));
  }

  private boolean accessValid(Station s) {
    MinePlan m = s.mine;
    for (int d = m.firstLadder(); d <= m.shaftDepth; d++) {
      BlockPos p = m.ladder(d);
      if (!level().hasChunkAt(p)) {
        reason(s, "Area unloaded", 0);
        return false;
      }
      if (!level().getBlockState(p).equals(m.ladderState())) {
        if (level().getBlockState(p).isAir()) {
          if (!suppliesReady()) {
            service(s, "Needs access supplies", 16);
            return false;
          }
          BlockPos backing = p.relative(m.forward.getOpposite());
          if (!level().hasChunkAt(backing)) {
            reason(s, "Area unloaded", 0);
            return false;
          }
          if (!level().getBlockState(backing).isFaceSturdy(level(), backing, m.forward)) {
            if (w.inReach(backing))
              execute(
                  s,
                  new MinePlan.Task(
                      backing, Blocks.COBBLESTONE.defaultBlockState(), "Repairing access"));
            else if (w.getY() >= m.entrance.getY() - .2)
              goUnderground(m.entrance.below(Math.max(1, d - 1)));
            return false;
          }
          if (w.inReach(p)) execute(s, new MinePlan.Task(p, m.ladderState(), "Repairing ladder"));
          else if (w.getY() >= m.entrance.getY() - .2)
            goUnderground(m.entrance.below(Math.max(1, d - 1)));
          else reason(s, "Access blocked: ladder out of reach", 16);
        } else {
          reason(s, "Access blocked: ladder segment " + d, 16);
          if (w.getY() >= m.entrance.getY() - .5 && !suppliesReady())
            service(s, "Needs ladders", 16);
        }
        return false;
      }
    }
    return true;
  }

  private boolean repairTopLadder(Station s) {
    MinePlan m = s.mine;
    BlockPos p = m.ladder(1);
    if (!level().hasChunkAt(p)) {
      reason(s, "Area unloaded", 0);
      return false;
    }
    // Approach from below when already in an older mine whose top rung was omitted.
    if (w.getY() < m.entrance.getY() - 3) {
      if (!atShaft()) {
        if (!routeBack()) walkTo(m.ladder(m.shaftDepth));
      } else if (climb == 0 && !exiting && passageClaim()) {
        climb = 1;
        holdingLadder = false;
        climbY = m.entrance.getY() - 2;
        w.setDeltaMovement(Vec3.ZERO);
      }
      w.state("Repairing top ladder");
      return false;
    }
    if (climb != 0 || exiting) return false;
    BlockPos backing = p.relative(m.forward.getOpposite());
    if (!level().getBlockState(backing).isFaceSturdy(level(), backing, m.forward)) {
      execute(
          s, new MinePlan.Task(backing, Blocks.COBBLESTONE.defaultBlockState(), "Backing ladder"));
      return false;
    }
    BlockState current = level().getBlockState(p);
    if (!current.isAir() && !current.is(Blocks.LADDER)) {
      execute(s, new MinePlan.Task(p, null, "Excavating shaft"));
      return false;
    }
    if (current.is(Blocks.LADDER)) {
      if (!w.inReach(p)) w.travelTo(p, "Repairing top ladder", "Repairing top ladder");
      else if (!WorldData.get(level()).protectedAt(p)) MiningRules.place(w, p, m.ladderState());
      return level().getBlockState(p).equals(m.ladderState());
    }
    return execute(s, new MinePlan.Task(p, m.ladderState(), "Installing top ladder"));
  }

  private void tunnel(Station s) {
    MinePlan m = s.mine;
    MinePlan.Tunnel t = m.claimTunnel(w, s);
    if (t == null) {
      reason(s, "No unclaimed tunnel fits in mining range", 0);
      return;
    }
    m.reportTunnel(w, t);
    if (t.wet) {
      if (returnToPlatform()) return;
      t.finished = true;
      m.claimTunnel(w, s);
      target = null;
      progress = 0;
      staged = null;
      changed(s);
      return;
    }
    // Empty cells and the shared crosscut do not add a pause between real block breaks.
    for (int skipped = 0; skipped < 16; skipped++) {
      BlockPos p = t.face(m);
      if (!MinePlan.inBounds(s, p) || !MinePlan.inBounds(s, t.at(m, t.lane * 3 * t.lateral, 34))) {
        t.finished = true;
        changed(s);
        return;
      }
      if (!MiningRules.supported(level(), p)) {
        service(s, "Tunnel floor missing", 16);
        return;
      }
      BlockPos cell = t.row == 0 ? p.above() : p;
      boolean alreadyAir = level().getBlockState(cell).isAir();
      if (!execute(s, new MinePlan.Task(cell, null, "Mining"))) return;
      if (++t.row >= 2) {
        t.row = 0;
        m.retain(p);
        if (t.connector < t.lane * 3) t.connector++;
        else if (++t.column >= 32) t.finished = true;
      }
      m.reportTunnel(w, t);
      changed(s);
      if (!alreadyAir || t.finished) return;
    }
  }

  private void quarry(Station s) {
    MinePlan m = s.mine;
    if (m.quarryRoute < 0) {
      m.quarryRoute = m.route;
      changed(s);
    }
    if (m.quarrySide == 0) {
      m.quarrySide = m.lateral == 0 ? 1 : -m.lateral;
      changed(s);
    }
    for (int x : new int[] {-2, 2})
      for (int z : new int[] {-2, 2})
        if (!MinePlan.inBounds(
            s,
            m.quarryOrigin()
                .relative(m.quarryFacing().getClockWise(), x)
                .relative(m.quarryFacing(), z))) {
          service(s, "Quarry conflicts with mining range", 16);
          return;
        }
    if (goUnderground(m.chamber())) return;
    // A level side connection keeps a quarry separate from the original tunnel floor.
    if (!m.edgeQuarry && m.quarryStep < 10) {
      int x = m.quarryStep / 2 + 1, up = m.quarryStep % 2 == 0 ? 1 : 0;
      BlockPos feet = m.quarryAt(x * m.quarrySide, -m.shaftDepth, 3);
      if (!MiningRules.supported(level(), feet)) {
        service(s, "Quarry connection needs support", 16);
        return;
      }
      if (execute(s, new MinePlan.Task(feet.above(up), null, "Mining"))) {
        m.quarryStep++;
        if (up == 0) m.retain(feet);
        changed(s);
      }
      return;
    }
    BlockPos tread = m.step(m.quarryLayer);
    if (tread.getY() <= level().getMinBuildHeight() + 1) {
      service(s, "Work complete: build limit", 32);
      return;
    }
    if (m.quarryCell < 4) {
      MinePlan.Task task =
          m.quarryCell < 3
              ? new MinePlan.Task(tread.above(2 - m.quarryCell), null, "Mining")
              : new MinePlan.Task(
                  tread.below(), Blocks.COBBLESTONE.defaultBlockState(), "Building quarry access");
      if (m.quarryCell == 3 && MiningRules.supported(level(), tread)) {
        m.retain(tread);
        m.quarryCell++;
        changed(s);
        return;
      }
      if (execute(s, task)) {
        m.quarryCell++;
        if (m.quarryCell == 4) m.retain(tread);
        changed(s);
      }
      return;
    }
    int index = m.quarryCell - 4;
    int height = m.quarryLayer == 0 ? 2 : 1;
    if (index >= 9 * height) {
      m.quarryLayer++;
      m.quarryCell = 0;
      changed(s);
      return;
    }
    int cell = index / height, x = new int[] {0, -1, 1}[cell % 3], z = cell / 3 - 1;
    BlockPos p =
        m.quarryOrigin()
            .relative(m.quarryFacing().getClockWise(), x)
            .relative(m.quarryFacing(), z)
            .below(m.quarryLayer)
            .above(height - 1 - index % height);
    if (execute(s, new MinePlan.Task(p, null, "Mining"))) {
      m.quarryCell++;
      // Light the permanent stairway. Lighting each temporary center floor causes
      // repeated torch relocation and trips back up levels that are about to be excavated.
      changed(s);
    }
  }

  private boolean execute(Station s, MinePlan.Task task) {
    return execute(s, task, false);
  }

  private boolean execute(Station s, MinePlan.Task task, boolean elevatorAccess) {
    BlockPos p = task.pos();
    if (!level().hasChunkAt(p)) {
      reason(s, "Area unloaded", 0);
      return false;
    }
    BlockState state = level().getBlockState(p);
    if (!task.placement() && s.mine.quarry != null && state.is(Blocks.BEDROCK)) {
      s.mine.quarry.finishAtBedrock(s, p.getY());
      releaseWork();
      return false;
    }
    if (!task.placement()
        && s.mine.stage == MinePlan.Stage.READY
        && s.mine.strip == null
        && s.mine.quarry == null
        && MiningRules.fluidAhead(level(), p)) {
      avoidFluid(s);
      return false;
    }
    if (MiningRules.fallingNow(level(), p)
        || !task.placement()
            && state.isAir()
            && level().getBlockState(p.above()).getBlock() instanceof FallingBlock) {
      w.getNavigation().stop();
      reason(s, "Waiting for falling material to settle", 0);
      return false;
    }
    if (!task.placement()
        && MiningRules.fallingRisk(level(), p)
        && !MiningRules.safeFallingStance(w, p, w.position())) {
      standBack(s, p);
      return false;
    }
    if (!task.placement() && relocateConflict(s, p)) return false;
    if (task.placement() ? Construction.matches(state, task.place()) : state.isAir()) {
      if (p.equals(target)) {
        progress = 0;
        staged = null;
        w.clearChop();
      }
      return true;
    }
    String hazard = MiningRules.hazard(w, s, task);
    if (hazard != null) {
      if (hazard.equals("Occupied work position")
          && (w.getBoundingBox().intersects(new AABB(p))
              || w.getBoundingBox().move(0, -.1, 0).intersects(new AABB(p)))
          && retreat(s, p)) return false;
      if (hazard.equals("Occupied work position")
          && s.mine.quarry != null
          && (task.activity().equals("Quarrying")
              || task.activity().equals("Extending quarry elevator"))) {
        s.mine.quarry.defer(w, p);
        progress = 0;
        staged = null;
        w.clearChop();
        w.state("Choosing another quarry block");
        return false;
      }
      if (hazard.equals("Fluid ahead")
          && s.mine.stage == MinePlan.Stage.READY
          && s.mine.strip == null
          && s.mine.quarry == null) {
        avoidFluid(s);
        return false;
      }
      if (hazard.equals("Unbreakable terrain")
          && s.mine.mode == MinePlan.Mode.QUARRY
          && s.mine.quarryCell >= 4) {
        s.mine.exclusions.add(p.asLong());
        return true;
      }
      if (blockedAt < 0) blockedAt = level().getGameTime();
      if (level().getGameTime() - blockedAt > 80)
        service(s, hazard, hazard.startsWith("Waiting") || hazard.equals("Area unloaded") ? 0 : 16);
      else reason(s, hazard, 0);
      return false;
    }
    if (!p.equals(target) || !state.equals(targetState)) {
      target = p;
      targetState = state;
      progress = 0;
      blockedAt = -1;
      travelAnchor = null;
      staged = null;
      w.clearChop();
    }
    if (!task.placement()
        && !(s.mine.stage == MinePlan.Stage.ARCH && Construction.soft(state))
        && MiningRules.select(w, state) < 0) {
      service(s, "Needs capable tool", 1);
      return false;
    }
    if (!task.placement()
        && s.mine.stage != MinePlan.Stage.ARCH
        && carried(Items.TORCH) == 0
        && Arrays.stream(Direction.values())
                    .mapToInt(
                        d ->
                            level()
                                .getBrightness(
                                    net.minecraft.world.level.LightLayer.BLOCK, p.relative(d)))
                    .max()
                    .orElse(0)
                - 1
            < Balance.MINE_LIGHT.get()) {
      service(s, "Needs torches", 64);
      return false;
    }
    boolean fillingWater = s.mine.quarry != null && task.placement()
        && state.getFluidState().is(net.minecraft.tags.FluidTags.WATER)
        && (task.activity().equals("Plugging quarry fluid") || s.mine.quarry.wallPlacement(s, task)
            || task.activity().equals("Laying quarry floor"));
    boolean withinFillReach = fillingWater && Lumberton.withinWaterFillReach(w.position(), p);
    if (!withinFillReach && !w.inReach(p)) {
      if (s.mine.quarry != null && p.getY() > w.getY() + 2 && w.forestryAccess.approach(p))
        return false;
      if (routeToWork(p)) return false;
      if (!w.travelTo(p, "Travelling", task.activity(), fillingWater)) {
        // Long, healthy return trips are not blocked paths. Time only a lack of movement;
        // otherwise a distant face can permanently stop a miner halfway back after unloading.
        if (travelAnchor == null || w.position().distanceToSqr(travelAnchor) > .25) {
          travelAnchor = w.position();
          blockedAt = level().getGameTime();
        }
        if (blockedAt < 0) blockedAt = level().getGameTime();
        if (level().getGameTime() - blockedAt > 160) {
          travelAnchor = null;
          blockedAt = -1;
          service(s, "Access blocked", 16);
        }
        return false;
      }
    }
    blockedAt = -1;
    travelAnchor = null;
    if (!WorldData.get(level()).reserve(List.of(p), w.getUUID())) {
      reason(s, "Waiting for colleague", 0);
      return false;
    }
    if (task.placement()) {
      Item material = task.place().getBlock().asItem();
      if (material == Items.COBBLESTONE
          && carried(material) == 0
          && carried(Items.DIRT) > 0
          && task.activity().contains("quarry")) material = Items.DIRT;
      if (carried(material) == 0) {
        service(s, material == Items.LADDER ? "Needs ladders" : "Needs building blocks", 16);
        return false;
      }
      BlockState placed = material == Items.DIRT ? Blocks.DIRT.defaultBlockState() : task.place();
      if (!w.authorized
          || !w.excavator()
          || s.mine.paused
          || revision != s.mine.revision
          || MiningRules.hazard(w, s, task) != null) return false;
      // Drain waterlogged solid blocks in place. The next pass mines the host normally
      // inside the excavation or keeps it as an existing floor/wall.
      if (MiningRules.wetSolid(state)
          && (task.activity().equals("Plugging quarry fluid") || s.mine.quarry != null && s.mine.quarry.wallPlacement(s, task))) {
        if (!withinFillReach && !w.inReach(p) || MiningRules.breakPermission(w, p, state) < 0) {
          reason(s, "Fluid removal denied", 16);
        } else if (MiningRules.place(w, p, state.setValue(
            net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, false))) {
          w.state("Draining waterlogged block");
          changed(s);
        }
        WorldData.get(level()).release(w.getUUID());
        return false;
      }
      if (task.activity().equals("Plugging quarry fluid") && s.mine.quarry.accessCell(s.mine, p)) {
        var lift = QuarryElevator.get(s);
        if (lift != null && lift.getBoundingBox().intersects(new AABB(p))) {
          if (MiningRules.breakPermission(w, p, state) < 0) {
            reason(s, "Fluid removal denied", 16);
            WorldData.get(level()).release(w.getUUID());
            return false;
          }
          // The deck already occupies this cell. Displace its fluid without embedding the lift.
          placed = Blocks.AIR.defaultBlockState();
        }
      }
      if (MiningRules.place(w, p, placed)) {
        if (placed.is(Blocks.CHEST)) {
          s.mine.placedChests.add(p.asLong());
          s.mine.supports.add(p.below().asLong());
          s.mine.supports.add(
              p.relative(placed.getValue(ChestBlock.FACING).getOpposite()).asLong());
          changed(s);
        }
        for (int i = 0; i < w.cargo.getSlots(); i++)
          if (w.cargo.getStackInSlot(i).is(material)) {
            w.cargo.extractItem(i, 1, false);
            break;
          }
        w.state(task.activity());
        w.clearChop();
        WorldData.get(level()).release(w.getUUID());
        return true;
      }
      reason(s, "Placement denied or unsupported", 16);
      return false;
    }
    int duration = miningDuration(MiningRules.duration(w.activeTool(), state, level(), p, s));
    if (s.mine.stage == MinePlan.Stage.ARCH && Construction.soft(state))
      duration = Math.min(4, duration);
    reason(s, "Mining", 0);
    w.getNavigation().stop();
    ((WorkerMoveControl) w.getMoveControl()).stop();
    progress++;
    w.workVisual(p, progress, duration);
    if (progress % 20 == 0 || progress == 1) {
      var sound = state.getSoundType(level(), p, w);
      level().playSound(null, p, sound.getHitSound(), SoundSource.NEUTRAL, .45f, sound.getPitch());
    }
    if (progress < duration) return false;
    if (!w.authorized
        || !w.excavator()
        || s.mine.paused
        || revision != s.mine.revision
        || !w.inReach(p)
        || MiningRules.hazard(w, s, task) != null
        || !level().getBlockState(p).equals(state)
        || !(s.mine.stage == MinePlan.Stage.ARCH && Construction.soft(state))
            && !MiningRules.capable(w.activeTool(), state)) return false;
    if (staged == null) staged = Block.getDrops(state, level(), p, null, w, w.activeTool());
    // Access must remain repairable on an unload trip. Its overflow uses the ordinary
    // owned ground drops below; normal quarry production still stops when cargo is full.
    if (!elevatorAccess && !Inventories.fits(w.cargo, staged)) {
      service(s, "Cargo full", Lumberton.CARGO);
      return false;
    }
    // Cargo capacity is the immediate limit. The miner creates its own depot below;
    // requiring an existing output chest here deadlocks the very first shaft block.
    int xp = MiningRules.breakPermission(w, p, state);
    if (xp < 0) {
      reason(s, "Mining denied", 16);
      progress = 0;
      staged = null;
      return false;
    }
    if (task.activity().equals("Excavating shaft") && w.onClimbable()) {
      holdingLadder = true;
      w.setNoGravity(true);
      w.setDeltaMovement(Vec3.ZERO);
    }
    boolean settling = MiningRules.fallingRisk(level(), p);
    if (!level().getBlockState(p).equals(state)) return false;
    if (task.activity().equals("Mining quarry wall ore")) {
      Item filler = carried(Items.COBBLESTONE) > 0 ? Items.COBBLESTONE : Items.DIRT;
      if (carried(filler) == 0 || !MiningRules.place(w, p, ((BlockItem) filler).getBlock().defaultBlockState())) {
        reason(s, "Cannot replace quarry wall ore", 16);
        return false;
      }
      BuildingProject.consume(w, filler, 1);
    } else {
      if (!level().setBlock(p, Blocks.AIR.defaultBlockState(), 3)) return false;
      if (s.mine.strip != null || s.mine.quarry != null) s.mine.passage.add(p.asLong());
    }
    if (s.mine.quarry != null) s.mine.quarry.plugs.remove(p.asLong());
    for (ItemStack drop : staged) {
      ItemStack rest = Inventories.insert(w.cargo, drop, false);
      if (!rest.isEmpty()) drop(rest, p);
    }
    if (xp > 0) net.minecraft.world.entity.ExperienceOrb.award(level(), Vec3.atCenterOf(p), xp);
    w.wear(1);
    level().levelEvent(2001, p, Block.getId(state));
    staged = null;
    progress = 0;
    w.clearChop();
    WorldData.get(level()).release(w.getUUID());
    if (s.mine.stage == MinePlan.Stage.READY) {
      s.mine.release(w.getUUID());
      if (s.mine.mode == MinePlan.Mode.QUARRY
          && s.loadedWorkers().stream()
              .filter(peer -> peer.job() == 2 && peer != w)
              .findAny()
              .isPresent()) yieldUntil = level().getGameTime() + 2;
    }
    return !settling;
  }

  private void buildDepot(Station s) {
    MinePlan m = s.mine;
    if (!suppliesReady()) {
      service(s, "Needs four mine chests and supports", 16);
      return;
    }
    if (goUnderground(m.chamber())) return;
    for (MinePlan.Task task : m.constructionTasks(level())) {
      BlockState existing = level().getBlockState(task.pos());
      if (!task.placement() && existing.isAir()) continue;
      if (task.activity().equals("Supporting storage")
          && existing.isFaceSturdy(level(), task.pos(), Direction.UP)) continue;
      execute(s, task);
      return;
    }
    var positions = m.depotPositions();
    for (int i = 0; i < 4; i += 2) {
      BlockPos first = positions.get(i), second = positions.get(i + 1);
      BlockState state = level().getBlockState(first);
      Direction connection =
          Direction.fromDelta(second.getX() - first.getX(), 0, second.getZ() - first.getZ());
      var type =
          connection == state.getValue(ChestBlock.FACING).getClockWise()
              ? net.minecraft.world.level.block.state.properties.ChestType.LEFT
              : net.minecraft.world.level.block.state.properties.ChestType.RIGHT;
      level().setBlock(first, state.setValue(ChestBlock.TYPE, type), 3);
      level()
          .setBlock(
              second,
              level().getBlockState(second).setValue(ChestBlock.TYPE, type.getOpposite()),
              3);
    }
    m.depotBuilt = true;
    m.stage = MinePlan.Stage.READY;
    m.entranceComplete = true;
    m.release(w.getUUID());
    changed(s);
    s.changed();
  }

  private boolean returnToPlatform() {
    if (access == null || access.entrance == null) return false;
    if (w.getY() > access.chamber().getY() + .7 && goUnderground(access.chamber())) return true;
    if (routeBack()) return true;
    BlockPos platform = access.strip == null ? access.chamber() : access.strip.at(access, 0, 0, 2);
    if (w.position().distanceToSqr(Vec3.atBottomCenterOf(platform)) > 1) {
      walkTo(platform);
      w.state("Returning to underground platform");
      return true;
    }
    return false;
  }

  private void redirect(Station s) {
    MinePlan m = s.mine;
    if (returnToPlatform()) return;
    for (int next = 0; next < 3; next++) {
      if (m.wetRoutes.contains(next)) continue;
      int previous = m.route;
      m.route = next;
      boolean fits = m.laneFits(s, 0, 1) && (m.laneFits(s, 1, 1) || m.laneFits(s, 1, -1));
      m.route = previous;
      if (!fits) continue;
      CompoundTag old = new CompoundTag();
      old.putInt("Route", m.route);
      old.putInt("Lane", m.lane);
      old.putInt("Column", m.column);
      old.putInt("QuarryLayer", m.quarryLayer);
      old.putInt("QuarrySide", m.quarrySide);
      m.abandonedRoutes.add(old);
      m.route = next;
      m.lane = m.column = m.turn = m.tunnelRow = m.lateral = 0;
      m.quarryLayer = m.quarryCell = m.quarryStep = m.quarrySide = 0;
      m.quarryRoute = -1;
      m.redirecting = false;
      m.revision++;
      target = null;
      staged = null;
      progress = 0;
      changed(s);
      reason(s, "Starting a dry direction", 0);
      return;
    }
    reason(s, "No dry direction remains", 16);
  }

  private void avoidFluid(Station s) {
    if (s.mine.mode == MinePlan.Mode.TUNNEL) {
      MinePlan.Tunnel t = s.mine.tunnel(w.getUUID());
      if (t != null) {
        if (!t.wet) s.mine.abandonedRoutes.add(t.save());
        t.wet = true;
        s.mine.wetRoutes.add(t.route);
        releaseWork();
        target = null;
        staged = null;
        progress = 0;
        changed(s);
        reason(s, "Fluid ahead: returning to platform", 0);
        return;
      }
    }
    releaseWork();
    target = null;
    staged = null;
    s.mine.wetRoutes.add(s.mine.route);
    s.mine.redirecting = true;
    changed(s);
    reason(s, "Fluid ahead: returning to platform", 0);
  }

  /** Prefer the neighboring row so walking does not occupy the next excavation cell. */
  boolean quarryOpening(BlockPos pos) {
    if (w.job() != WorkerJob.QUARRYTON) return false;
    var state = w.level().getBlockState(pos);
    if (!state.getFluidState().isEmpty()) return true;
    if (!state.isAir() || access == null || access.quarry == null) return false;
    var quarry = access.quarry;
    return pos.getY() == quarry.y() - 1 && quarry.contains(pos)
        || pos.getY() == quarry.y() && quarry.ring(pos)
        || quarry.casingColumn(pos) || quarry.accessCell(access, pos);
  }

  boolean besideQuarryRow(BlockPos block, BlockPos feet) {
    return access != null
        && access.quarry != null
        && access.quarry.contains(block)
        && block.getY() == access.quarry.y()
        && (feet.getX() - block.getX()) * access.forward.getStepX()
                + (feet.getZ() - block.getZ()) * access.forward.getStepZ()
            != 0;
  }

  private boolean retreat(Station s, BlockPos target) {
    MinePlan m = s.mine;
    List<BlockPos> candidates = new ArrayList<>();
    if (m.quarry != null) {
      int feetY = (int) Math.round(w.getY());
      for (int dx = -2; dx <= 2; dx++)
        for (int dz = -2; dz <= 2; dz++)
          for (int dy : new int[] {0, -1, 1}) {
            BlockPos feet = new BlockPos(target.getX() + dx, feetY + dy, target.getZ() + dz);
            if (m.quarry.contains(feet) && !m.quarry.accessCell(m, feet)) candidates.add(feet);
          }
      candidates.sort(
          Comparator.<BlockPos>comparingInt(p -> besideQuarryRow(target, p) ? 0 : 1)
              .thenComparingDouble(p -> w.distanceToSqr(Vec3.atBottomCenterOf(p))));
    }
    if (m.strip != null) {
      int feetY = (int) Math.round(w.getY());
      for (int front : new int[] {2, 1, 3})
        for (int side : new int[] {0, -1, 1})
          candidates.add(
              m.entrance
                  .atY(feetY)
                  .relative(m.forward, front)
                  .relative(m.forward.getClockWise(), side));
    }
    if (m.stage == MinePlan.Stage.ARCH) {
      for (int x = -3; x <= 3; x++)
        for (int z = -3; z <= 3; z++) for (int y = 0; y <= 1; y++) candidates.add(m.at(x, y, z));
      candidates.sort(Comparator.comparingDouble(p -> w.distanceToSqr(Vec3.atBottomCenterOf(p))));
    }
    if (m.mode == MinePlan.Mode.QUARRY && m.quarrySide != 0)
      for (int d = m.quarryLayer; d >= Math.max(0, m.quarryLayer - 3); d--)
        candidates.add(m.step(d));
    if (m.entrance != null) candidates.add(m.chamber());
    for (BlockPos feet : candidates) {
      AABB box = w.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(feet));
      if (feet.below().equals(target)
          || box.intersects(new AABB(target))
          || !MiningRules.supported(level(), feet)
          || !level().noCollision(w, box)) continue;
      walkTo(feet);
      w.state("Moving to safe footing");
      return true;
    }
    return false;
  }

  void standBack(Station s, BlockPos target) {
    w.clearChop();
    progress = 0;
    reason(s, "Moving away from falling material", 0);
    if (!target.equals(fallingTarget)) {
      fallingStance = null;
      fallingTarget = target;
      fallingProgress = null;
    }
    long now = level().getGameTime();
    if (fallingProgress == null || w.position().distanceToSqr(fallingProgress) > .0625) {
      fallingProgress = w.position();
      fallingMovedAt = now;
    }
    BlockPos stalled = null;
    if (fallingStance != null
        && MiningRules.safeFallingStance(w, target, Vec3.atBottomCenterOf(fallingStance))) {
      if (now - fallingMovedAt < 60) {
        approachFallingStance();
        return;
      }
      // Falling gravel or another worker can invalidate the route while its endpoint remains safe.
      stalled = fallingStance;
      fallingStance = null;
      w.getNavigation().stop();
    }
    if (level().getGameTime() < nextPath) return;
    if (!WorldEvents.pathBudget()) return;
    nextPath = level().getGameTime() + 20;
    List<BlockPos> candidates = new ArrayList<>();
    for (int x = -4; x <= 4; x++)
      for (int z = -4; z <= 4; z++)
        for (int y = -1; y <= 1; y++) {
          BlockPos feet =
              new BlockPos(target.getX() + x, w.blockPosition().getY() + y, target.getZ() + z);
          if (feet.equals(stalled)) continue;
          if (level().hasChunkAt(feet)
              && MiningRules.safeFallingStance(w, target, Vec3.atBottomCenterOf(feet)))
            candidates.add(feet);
        }
    candidates.sort(Comparator.comparingDouble(p -> w.distanceToSqr(Vec3.atBottomCenterOf(p))));
    for (BlockPos feet : candidates) {
      Path path = w.getNavigation().createPath(feet, 0);
      if (path != null && path.canReach()) {
        fallingStance = feet;
        fallingProgress = w.position();
        fallingMovedAt = now;
        nextPath = level().getGameTime() + 20;
        w.getNavigation().moveTo(path, 1);
        return;
      }
    }
    reason(s, "No safe footing for falling material", 16);
  }

  private void approachFallingStance() {
    if (WorkerMovement.walkGround(w, fallingStance, "Moving away from falling material")) {
      // Navigation's arrival tolerance is wider than the mining safety boundary.
      var point = Vec3.atBottomCenterOf(fallingStance);
      if (!level().getBlockCollisions(w, w.getBoundingBox().expandTowards(point.subtract(w.position())))
          .iterator().hasNext()) ((WorkerMoveControl) w.getMoveControl()).approach(point);
    }
  }

  private BlockPos torchSupport(BlockPos p, BlockState state) {
    return state.is(Blocks.WALL_TORCH)
        ? p.relative(state.getValue(WallTorchBlock.FACING).getOpposite())
        : p.below();
  }

  private boolean relocateConflict(Station s, BlockPos excavation) {
    MinePlan m = s.mine;
    if (m.relocatingTorch != null) {
      lighting(s);
      return true;
    }
    List<BlockPos> neighbors = new ArrayList<>();
    neighbors.add(excavation);
    for (Direction direction : Direction.values()) neighbors.add(excavation.relative(direction));
    for (BlockPos torch : neighbors) {
      if (!m.torches.contains(torch.asLong()) || !level().hasChunkAt(torch)) continue;
      BlockState state = level().getBlockState(torch);
      if (!state.is(Blocks.TORCH) && !state.is(Blocks.WALL_TORCH)) {
        m.torches.remove(torch.asLong());
        continue;
      }
      if (!torch.equals(excavation) && !torchSupport(torch, state).equals(excavation)) continue;
      if (m.quarry != null) {
        // Recover old floor lights without creating another light on tomorrow's excavation.
        m.relocatingTorch = torch;
        m.relocationFloor = null;
        m.excavationConflict = excavation;
        m.replacementPlaced = true;
        changed(s);
        recoverTorch(s);
        return true;
      }
      // Keep a replacement near the original light; never excavate a new cave to reach it.
      for (int d = 0; d <= 3; d++)
        for (int y = 0; y >= -2; y--)
          for (Direction direction : Direction.Plane.HORIZONTAL) {
            BlockPos floor = torch.relative(direction, d).above(y);
            if (m.passage.contains(floor.asLong())
                && !floor.equals(torch)
                && !floor.below().equals(excavation)
                && MiningRules.supported(level(), floor)
                && level().getBlockState(floor).getCollisionShape(level(), floor).isEmpty()) {
              m.relocatingTorch = torch;
              m.relocationFloor = floor;
              m.excavationConflict = excavation;
              m.replacementPlaced = false;
              m.pendingLight = floor;
              changed(s);
              lighting(s);
              return true;
            }
          }
      service(s, "Lighting blocked", 16);
      return true;
    }
    // Reconcile a support whose light was removed outside the mine controller.
    if (m.torchSupports.remove(excavation.asLong())) changed(s);
    return false;
  }

  private boolean recoverTorch(Station s) {
    MinePlan m = s.mine;
    BlockPos p = m.relocatingTorch;
    if (!level().hasChunkAt(p)) {
      reason(s, "Area unloaded", 0);
      return true;
    }
    if (p.getY() < m.entrance.getY() - 1 && goUnderground(m.chamber())) return true;
    BlockState state = level().getBlockState(p);
    if (state.is(Blocks.TORCH) || state.is(Blocks.WALL_TORCH)) {
      if (!w.inReach(p)) {
        if (!routeToWork(p)) w.travelTo(p, "Travelling to light", "Recovering torch");
        return true;
      }
      if (!w.authorized
          || !w.excavator()
          || m.paused
          || revision != m.revision
          || !MinePlan.inBounds(s, p)
          || WorldData.get(level()).protectedAt(p)
          || !WorldData.get(level()).reserve(List.of(p), w.getUUID())) {
        reason(s, "Lighting blocked", 16);
        return true;
      }
      List<ItemStack> drops = Block.getDrops(state, level(), p, null, w, w.activeTool());
      if (!Inventories.fits(w.cargo, drops)) {
        service(s, "Cargo full", Lumberton.CARGO);
        return true;
      }
      if (MiningRules.breakPermission(w, p, state) < 0) {
        reason(s, "Lighting blocked", 16);
        return true;
      }
      BlockPos support = torchSupport(p, state);
      if (!level().getBlockState(p).equals(state)
          || !level().setBlock(p, Blocks.AIR.defaultBlockState(), 3)) return true;
      for (ItemStack drop : drops) Inventories.insert(w.cargo, drop, false);
      boolean another = false;
      for (Direction direction : Direction.values()) {
        BlockPos q = support.relative(direction);
        if (!level().hasChunkAt(q) || !m.torches.contains(q.asLong())) continue;
        BlockState other = level().getBlockState(q);
        if ((other.is(Blocks.TORCH) || other.is(Blocks.WALL_TORCH))
            && torchSupport(q, other).equals(support)) another = true;
      }
      if (!another) m.torchSupports.remove(support.asLong());
    }
    m.torches.remove(p.asLong());
    m.pendingLight = m.relocationFloor;
    m.relocatingTorch = null;
    m.relocationFloor = null;
    m.excavationConflict = null;
    m.replacementPlaced = false;
    m.lightWait = level().getGameTime() + 10;
    changed(s);
    WorldData.get(level()).release(w.getUUID());
    reason(s, "Updating lighting", 0);
    return true;
  }

  /** Open quarries use spaced, permanent wall lights. Temporary floors are never light supports. */
  private boolean quarryLighting(Station s) {
    MinePlan m = s.mine;
    if (m.relocatingTorch != null) {
      m.replacementPlaced = true;
      m.relocationFloor = null;
      return recoverTorch(s);
    }
    m.pendingLight = null;
    if (level().getGameTime() < m.lightWait) return false;
    QuarryPlan q = m.quarry;
    List<MinePlan.Task> options = new ArrayList<>();
    // One ring per six layers, with three lights along each permanent outside wall.
    int y = q.topY - (q.layer / 6) * 6 + 1;
    for (int step : new int[] {1, 7, 13}) {
      BlockPos[] positions = {
        new BlockPos(q.minimum.getX(), y, q.minimum.getZ() + step),
        new BlockPos(q.maximum.getX(), y, q.minimum.getZ() + step),
        new BlockPos(q.minimum.getX() + step, y, q.minimum.getZ()),
        new BlockPos(q.minimum.getX() + step, y, q.maximum.getZ())
      };
      Direction[] facing = {Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH};
      for (int side = 0; side < positions.length; side++) {
        BlockPos p = positions[side];
        var state =
            Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, facing[side]);
        if (!level().hasChunkAt(p)
            || !level().getBlockState(p).isAir()
            || !state.canSurvive(level(), p)
            || !w.inReach(p)) continue;
        boolean near =
            m.torches.stream()
                .map(BlockPos::of)
                .anyMatch(
                    other ->
                        level().hasChunkAt(other)
                            && (level().getBlockState(other).is(Blocks.TORCH)
                                || level().getBlockState(other).is(Blocks.WALL_TORCH))
                            && other.distSqr(p) < 25);
        if (!near) options.add(new MinePlan.Task(p, state, "Lighting quarry wall"));
      }
    }
    options.sort(Comparator.comparingDouble(t -> w.distanceToSqr(Vec3.atCenterOf(t.pos()))));
    for (MinePlan.Task task : options) {
      if (MiningRules.hazard(w, s, task) != null) continue;
      if (carried(Items.TORCH) == 0) {
        service(s, "Needs torches", 64);
        return true;
      }
      if (!WorldData.get(level()).reserve(List.of(task.pos()), w.getUUID())) continue;
      try {
        if (!MiningRules.place(w, task.pos(), task.place())) continue;
        BuildingProject.consume(w, Items.TORCH, 1);
        m.torches.add(task.pos().asLong());
        m.torchSupports.add(torchSupport(task.pos(), task.place()).asLong());
        m.lightWait = level().getGameTime() + 10;
        changed(s);
        reason(s, "Lighting quarry wall", 0);
        return true;
      } finally {
        WorldData.get(level()).release(w.getUUID());
      }
    }
    // A distant or unavailable wall is not an excavation blocker.
    return false;
  }

  private boolean lighting(Station s) {
    MinePlan m = s.mine;
    if (m.quarry != null) return quarryLighting(s);
    if (level().getGameTime() < m.lightWait) {
      reason(s, "Updating lighting", 0);
      return true;
    }
    if (m.relocatingTorch != null && m.replacementPlaced) return recoverTorch(s);
    boolean relocating = m.relocatingTorch != null;
    if ((m.pendingLight == null || !relocating && !localLight(m.pendingLight))
        && !m.passage.isEmpty()) {
      var cells = m.lightCells;
      for (int i = 0; i < Math.min(8, cells.size()); i++) {
        BlockPos p = BlockPos.of(cells.get(Math.floorMod(m.lightCursor++, cells.size())));
        if (!level().hasChunkAt(p)) {
          reason(s, "Area unloaded", 0);
          return true;
        }
        if (w.distanceToSqr(Vec3.atCenterOf(p)) <= 64
            && localLight(p)
            && MiningRules.supported(level(), p)
            && level().getBlockState(p).getCollisionShape(level(), p).isEmpty()
            && level().getBrightness(net.minecraft.world.level.LightLayer.BLOCK, p)
                < Balance.MINE_LIGHT.get()) {
          m.pendingLight = p;
          break;
        }
      }
    }
    BlockPos floor = m.pendingLight;
    if (floor == null) return false;
    // Another miner can service a distant light. Do not abandon the active face for it.
    if (!relocating && !localLight(floor)) return false;
    if (!level().hasChunkAt(floor)) {
      reason(s, "Area unloaded", 0);
      return true;
    }
    if (!MiningRules.supported(level(), floor)
        || !level().getBlockState(floor).getCollisionShape(level(), floor).isEmpty()) {
      m.pendingLight = null;
      changed(s);
      return false;
    }
    if (!relocating
        && level().getBrightness(net.minecraft.world.level.LightLayer.BLOCK, floor)
            >= Balance.MINE_LIGHT.get()) {
      m.pendingLight = null;
      changed(s);
      return false;
    }
    if (carried(Items.TORCH) == 0) {
      service(s, "Needs torches", 64);
      return true;
    }
    if (floor.getY() < m.entrance.getY() - 1 && goUnderground(m.chamber())) return true;
    if (routeToWork(floor)) return true;
    List<MinePlan.Task> options = new ArrayList<>();
    // Side walls first, above foot height, so a light does not occupy the next front face.
    for (int y : new int[] {1, 0})
      for (int along : new int[] {0, -1, 1})
        for (int sideways : m.quarry == null ? new int[] {0} : new int[] {0, -1, 1}) {
          BlockPos pos =
              floor
                  .relative(m.forward, along)
                  .relative(m.forward.getClockWise(), sideways)
                  .above(y);
          if (!level().hasChunkAt(pos)
              || !level().getBlockState(pos).isAir()
              || pos.equals(m.excavationConflict)) continue;
          for (Direction d :
              new Direction[] {
                m.forward.getClockWise(),
                m.forward.getCounterClockWise(),
                m.forward,
                m.forward.getOpposite()
              }) {
            BlockState torch =
                Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, d);
            BlockPos support = pos.relative(d.getOpposite());
            if (level().hasChunkAt(support)
                && torch.canSurvive(level(), pos)
                && !m.passage.contains(support.asLong())
                && !support.equals(target)
                && !support.equals(m.excavationConflict)
                && (!m.plannedExcavation(support) || relocating && m.quarry != null))
              options.add(new MinePlan.Task(pos, torch, "Placing torch"));
          }
          if (y == 0
              && !pos.below().equals(m.excavationConflict)
              && (!m.plannedExcavation(pos.below()) || relocating && m.quarry != null)
              && Blocks.TORCH.defaultBlockState().canSurvive(level(), pos))
            options.add(new MinePlan.Task(pos, Blocks.TORCH.defaultBlockState(), "Placing torch"));
        }
    for (var task : options) {
      if (MiningRules.hazard(w, s, task) != null) continue;
      if (!w.inReach(task.pos())) {
        if (w.canReach(task.pos())) {
          w.travelTo(task.pos(), "Travelling to light", "Placing torch");
          return true;
        }
        continue;
      }
      if (!WorldData.get(level()).reserve(List.of(task.pos()), w.getUUID())) continue;
      if (!w.authorized
          || !w.excavator()
          || m.paused
          || revision != m.revision
          || carried(Items.TORCH) == 0) break;
      if (MiningRules.place(w, task.pos(), task.place())) {
        for (int i = 0; i < w.cargo.getSlots(); i++)
          if (w.cargo.getStackInSlot(i).is(Items.TORCH)) {
            w.cargo.extractItem(i, 1, false);
            break;
          }
        m.torches.add(task.pos().asLong());
        BlockPos support =
            task.place().is(Blocks.WALL_TORCH)
                ? task.pos().relative(task.place().getValue(WallTorchBlock.FACING).getOpposite())
                : task.pos().below();
        m.torchSupports.add(support.asLong());
        m.lightWait = level().getGameTime() + 10;
        if (relocating) m.replacementPlaced = true;
        changed(s);
        reason(s, relocating ? "Relocating torch" : "Placing torch", 0);
        WorldData.get(level()).release(w.getUUID());
        return true;
      }
    }
    if (w.pathDeferred) {
      reason(s, "Planning lighting access", 0);
      return true;
    }
    service(s, "Lighting blocked", 16);
    return true;
  }

  private void drop(ItemStack stack, BlockPos p) {
    ItemEntity e = new ItemEntity(level(), p.getX() + .5, p.getY() + .5, p.getZ() + .5, stack);
    e.getPersistentData().putUUID("AutomatonMine", access.id);
    level().addFreshEntity(e);
  }

  private boolean passageClaim() {
    if (access.traveller != null
        && !access.traveller.equals(w.getUUID())
        && access.travelUntil > level().getGameTime()) {
      if (climb != 0 || exiting) {
        w.getNavigation().stop();
        ((WorkerMoveControl) w.getMoveControl()).stop();
        w.setDeltaMovement(Vec3.ZERO);
      }
      w.state("Waiting for passage");
      return false;
    }
    access.traveller = w.getUUID();
    access.travelUntil = level().getGameTime() + 40;
    return true;
  }

  boolean goUnderground(BlockPos destination) {
    if (access == null || access.entrance == null) return false;
    if (access.quarry != null) return QuarryElevatorAccess.travel(w, false);
    if (climb != 0 || exiting) {
      w.state("Using ladder");
      return true;
    }
    if (w.getY() <= destination.getY() + .4) {
      BlockPos exit = access.ladder(access.shaftDepth).relative(access.forward);
      if (w.onClimbable()
          && Math.abs(w.getY() - exit.getY()) < .2
          && level()
              .noCollision(
                  w, w.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(exit)))) {
        ladderExit = exit;
        exiting = true;
        w.setNoGravity(true);
        w.getNavigation().stop();
        return true;
      }
      return false;
    }
    BlockPos top = access.entrance;
    if ((access.strip != null || access.quarry != null)
        && w.getY() < top.getY() - 2
        && !atShaft()) {
      if (routeBack()) return true;
      walkTo(new BlockPos(top.getX(), (int) Math.floor(w.getY()), top.getZ()));
      w.state("Returning to shared ladder");
      return true;
    }
    // Elevation is not proof of being in the shaft: hillside workers may be below
    // the entrance while still many blocks away. Walk to the mouth before claiming it.
    if (!atShaft()
        && (w.getY() < top.getY() - .2
            || w.position()
                    .subtract(Vec3.atBottomCenterOf(access.surfaceExit()))
                    .horizontalDistanceSqr()
                > .16)) {
      stopLadderHold();
      walkTo(access.surfaceExit());
      if (!w.getNavigation().isDone()) w.state("Approaching mine ladder");
      return true;
    }
    if (!openTrapdoor()) {
      w.state("Mine access obstructed");
      return true;
    }
    int available = 0;
    for (int d = access.firstLadder(); d <= access.shaftDepth; d++) {
      if (!level().hasChunkAt(access.ladder(d))
          || !level().getBlockState(access.ladder(d)).equals(access.ladderState())) break;
      available = d;
    }
    if (available == 0) {
      w.state("Installing ladder");
      return true;
    }
    if (!passageClaim()) return true;
    climbY = Math.max(destination.getY(), top.getY() - available);
    climb = -1;
    holdingLadder = false;
    w.setDeltaMovement(Vec3.ZERO);
    w.getNavigation().stop();
    w.state("Climbing down");
    return true;
  }

  private boolean yieldWorkPosition(Station site) {
    if (yieldBlock == null) return false;
    if (level().getGameTime() < yieldBlockUntil
        && w.getBoundingBox().move(0, -.1, 0).intersects(new AABB(yieldBlock))
        && retreat(site, yieldBlock)) return true;
    yieldBlock = null;
    return false;
  }

  public boolean returnToSurface() {
    if (w.job() == WorkerJob.QUARRYTON && w.forestryAccess.active()) {
      w.forestryAccess.finish();
      return w.forestryAccess.cleanup();
    }
    refreshAccess();
    if (access == null || access.entrance == null) return false;
    if (access.quarry != null) {
      Station site = w.station();
      if (site != null && yieldWorkPosition(site)) return true;
      return QuarryElevatorAccess.travel(w, true);
    }
    if (climb < 0) {
      climb = 0;
      exiting = false;
      w.setDeltaMovement(Vec3.ZERO);
    }
    if (climb > 0 || exiting) return true;
    if (w.getY() >= access.entrance.getY() - .2) {
      stopLadderHold();
      return false;
    }
    // A surface return on a slope must use ordinary walking, never remote climbing.
    if (!atShaft()
        && w.getY() > access.chamber().getY() + 3
        && (access.strip == null
            || w.getY() > access.entrance.getY() - StripMine.FIRST_DEPTH + 3)) {
      stopLadderHold();
      return false;
    }
    // An unfinished foundation is only a one-block step, not an installed mine shaft.
    if (access.stage == MinePlan.Stage.ARCH) return false;
    if (routeBack()) return true;
    int depth =
        Math.max(
            1, Math.min(access.shaftDepth, (int) Math.ceil(access.entrance.getY() - w.getY())));
    for (int d = access.firstLadder(); d <= depth; d++) {
      if (!level().hasChunkAt(access.ladder(d))) {
        w.state("Area unloaded");
        return true;
      }
      if (!level().getBlockState(access.ladder(d)).equals(access.ladderState())
          && !(d == 1 && openTopGap())) {
        w.state("Access blocked: ladder segment " + d);
        return true;
      }
    }
    BlockPos foot = access.ladder(depth);
    if (w.position().subtract(Vec3.atBottomCenterOf(foot)).horizontalDistanceSqr() > 1.05
        || Math.abs(w.getY() - foot.getY()) > .7) {
      stopLadderHold();
      // Ground navigation stops short of a ladder with open rungs underneath.
      // Approach on the excavated floor before making the final step onto it.
      BlockPos approach = foot.relative(access.forward);
      if (access.quarry != null && MiningRules.supported(level(), approach)) walkTo(approach);
      else walkTo(foot);
      return true;
    }
    if (!passageClaim()) return true;
    climb = 1;
    holdingLadder = false;
    climbY = access.entrance.getY();
    w.setDeltaMovement(Vec3.ZERO);
    w.getNavigation().stop();
    return true;
  }

  private MinePlan.Tunnel currentTunnel() {
    if (access == null
        || access.entrance == null
        || Math.abs(w.getY() - access.chamber().getY()) > .7) return null;
    return tunnelAt(w.position());
  }

  private MinePlan.Tunnel tunnelAt(Vec3 feet) {
    for (MinePlan.Tunnel t : access.tunnels) {
      BlockPos junction = t.at(access, t.lane * 3 * t.lateral, 3);
      Direction facing = access.facing(t.route), right = facing.getClockWise();
      double dx = feet.x - junction.getX() - .5, dz = feet.z - junction.getZ() - .5;
      double along = dx * facing.getStepX() + dz * facing.getStepZ();
      if (Math.abs(dx * right.getStepX() + dz * right.getStepZ()) < .8 && along > 1 && along <= 32)
        return t;
    }
    return null;
  }

  private boolean localLight(BlockPos floor) {
    if (w.distanceToSqr(Vec3.atCenterOf(floor)) > 100) return false;
    if (access != null && access.strip != null) {
      BlockPos here = access.strip.local(access, w.blockPosition()),
          there = access.strip.local(access, floor);
      if (Math.abs(here.getX()) > (here.getZ() <= 4 ? 2 : 1))
        return here.getZ() == there.getZ() && Math.abs(w.getY() - floor.getY()) < 1.1;
    }
    MinePlan.Tunnel current = currentTunnel();
    if (current == null) return true;
    // A light through the wall may be close in space but require a long crosscut detour.
    // Service it when walking its own corridor, without interrupting this branch's work.
    Direction right = access.facing(current.route).getClockWise();
    BlockPos junction = current.at(access, current.lane * 3 * current.lateral, 3);
    return (floor.getX() - junction.getX()) * right.getStepX()
            + (floor.getZ() - junction.getZ()) * right.getStepZ()
        == 0;
  }

  private boolean routeBack() {
    if (access.strip != null) {
      BlockPos local = access.strip.local(access, w.blockPosition());
      BlockPos junction =
          access.strip.at(access, 0, 0, local.getZ()).atY((int) Math.floor(w.getY()));
      Direction side = access.forward.getClockWise();
      double lateral =
          (w.getX() - access.entrance.getX() - .5) * side.getStepX()
              + (w.getZ() - access.entrance.getZ() - .5) * side.getStepZ();
      if (Math.abs(lateral) > .7 && local.getZ() >= 1) {
        walkTo(junction);
        w.state("Returning through fixed passage");
        return true;
      }
      return false;
    }
    if (w.getY() < access.chamber().getY() - .7 && access.quarrySide != 0) {
      int depth =
          Math.max(
              0,
              Math.min(access.quarryLayer, (int) Math.ceil(access.chamber().getY() - w.getY()))
                  - 8);
      walkTo(access.step(depth));
      w.state("Returning up quarry");
      return true;
    }
    MinePlan.Tunnel branch = currentTunnel();
    if (branch == null) branch = access.tunnel(w.getUUID());
    if (branch != null && Math.abs(w.getY() - access.chamber().getY()) < .7) {
      BlockPos junction = branch.at(access, branch.lane * 3 * branch.lateral, 3);
      Direction facing = access.facing(branch.route);
      double along =
          (w.getX() - junction.getX() - .5) * facing.getStepX()
              + (w.getZ() - junction.getZ() - .5) * facing.getStepZ();
      if (along > 1) {
        walkTo(junction);
        w.state("Returning through tunnel");
        return true;
      }
    }
    return false;
  }

  private boolean openTrapdoor() {
    BlockPos p = access.hatch();
    if (!level().hasChunkAt(p)) return false;
    BlockState state = level().getBlockState(p);
    if (state.isAir() || state.equals(access.ladderState())) return true;
    if (!(state.getBlock() instanceof TrapDoorBlock)) return false;
    {
      if (!w.inReach(p)
          || WorldData.get(level()).protectedAt(p)
          || WorldData.get(level()).buildings.values().stream()
              .anyMatch(b -> b.approved && b.contains(level(), p))) return false;
      if (MiningRules.breakPermission(w, p, state) < 0) return false;
      if (!level().setBlock(p, Blocks.AIR.defaultBlockState(), 3)) return false;
      // Recover the old hatch without turning a courier's empty pickup trip into an unload trip.
      Block.popResource(level(), p, new ItemStack(state.getBlock().asItem()));
      level().levelEvent(2001, p, Block.getId(state));
    }
    return true;
  }

  private void walkTo(BlockPos feet) {
    if (!level().hasChunkAt(feet)) {
      w.state("Area unloaded");
      return;
    }
    Vec3 center = Vec3.atBottomCenterOf(feet);
    if (w.getNavigation().isDone()
        && w.position().distanceToSqr(center) < 2.25
        && level().noCollision(w, w.getDimensions(Pose.STANDING).makeBoundingBox(center))) {
      w.getMoveControl().setWantedPosition(center.x, center.y, center.z, 1);
      return;
    }
    if (level().getGameTime() < nextPath) return;
    nextPath = level().getGameTime() + 20;
    if (!WorldEvents.pathBudget()) return;
    Path path = w.getNavigation().createPath(feet, 0);
    if (path != null
        && (path.canReach()
            || path.getEndNode() != null
                && path.getNodeCount() > 1
                && Vec3.atBottomCenterOf(path.getEndNode().asBlockPos()).distanceToSqr(center) + 4
                    < w.position().distanceToSqr(center))) w.getNavigation().moveTo(path, 1);
    else
      w.blocked(
          feet,
          "Cannot reach quarry/mine access at " + feet.toShortString(),
          "No walking route reaches this access point. Check the floor leading to the ladder, "
              + "its backing, and missing rungs. Worker position: "
              + w.blockPosition().toShortString()
              + ".");
  }

  private boolean atShaft() {
    return access != null
        && access.entrance != null
        && w.position().subtract(Vec3.atBottomCenterOf(access.entrance)).horizontalDistanceSqr()
            < 2.25;
  }

  private void refreshAccess() {
    if (access == null || !(w.level() instanceof ServerLevel l)) return;
    MinePlan shared = WorldData.get(l).mines.get(access.id);
    if (shared != null) access = shared;
  }

  private boolean openTopGap() {
    // The old minehead omitted precisely this rung. A worker's upper body is
    // still on the rung below while stepping out to fetch its replacement.
    return access.stage.ordinal() > MinePlan.Stage.SHAFT.ordinal()
        && level().hasChunkAt(access.ladder(1))
        && level().getBlockState(access.ladder(1)).isAir()
        && level().getBlockState(access.ladder(2)).equals(access.ladderState());
  }

  private void stopLadderHold() {
    if (holdingLadder) {
      holdingLadder = false;
      w.setDeltaMovement(Vec3.ZERO);
      if (access != null && w.getUUID().equals(access.traveller)) access.traveller = null;
    }
    if (climb == 0 && !exiting) w.setNoGravity(false);
  }

  /** Vanilla wall-contact ladder acceleration otherwise overrides the requested stop height. */
  public boolean travelControlled() {
    if (w.level().isClientSide || access == null || climb == 0 && !exiting && !holdingLadder)
      return false;
    w.move(MoverType.SELF, w.getDeltaMovement());
    w.setDeltaMovement(Vec3.ZERO);
    w.fallDistance = 0;
    return true;
  }

  private boolean routeToWork(BlockPos target) {
    if (access == null
        || access.entrance == null
        || access.quarry != null
        || w.getY() >= access.entrance.getY() - .2) return false;
    if (access.strip != null) {
      var at = access.strip.local(access, w.blockPosition());
      var destination = access.strip.local(access, target);
      if (Math.abs(at.getZ() - destination.getZ()) > 1 && routeBack()) return true;
      if (Math.abs(destination.getX()) > (destination.getZ() <= 4 ? 2 : 1)
          && Math.abs(at.getZ() - destination.getZ()) > 0) {
        walkTo(access.strip.at(access, 0, 0, destination.getZ()).atY((int) Math.floor(w.getY())));
        w.state("Travelling along center corridor");
        return true;
      }
      return false;
    }
    if (access.quarrySide != 0
        && w.getY() < access.chamber().getY() - 4
        && target.getY() > w.getY() + 4) {
      int depth = Math.max(0, (int) Math.ceil(access.chamber().getY() - w.getY()) - 8);
      walkTo(access.step(depth));
      w.state("Ascending quarry");
      return true;
    }
    if (access.quarrySide != 0
        && target.getY() < access.chamber().getY() - 4
        && w.getY() > target.getY() + 4) {
      int depth = Math.max(0, (int) Math.floor(access.chamber().getY() - w.getY()));
      int available = access.quarryCell >= 4 ? access.quarryLayer : access.quarryLayer - 1;
      walkTo(access.step(Math.max(0, Math.min(available, depth + 8))));
      w.state("Descending quarry");
      return true;
    }
    MinePlan.Tunnel branch = tunnelAt(Vec3.atBottomCenterOf(target));
    if (branch == null) branch = access.tunnel(w.getUUID());
    MinePlan.Tunnel current = currentTunnel();
    if (branch != null && current != null && branch != current && routeBack()) return true;
    if (branch != null
        && Math.abs(w.getY() - access.chamber().getY()) < .7
        && Math.abs(target.getY() - access.chamber().getY()) <= 1) {
      Direction right = access.facing(branch.route).getClockWise();
      double offset =
          (w.getX() - access.workOrigin().getX() - .5) * right.getStepX()
              + (w.getZ() - access.workOrigin().getZ() - .5) * right.getStepZ();
      int requested =
          (target.getX() - access.workOrigin().getX()) * right.getStepX()
              + (target.getZ() - access.workOrigin().getZ()) * right.getStepZ();
      if (Math.abs(requested - offset) > 1.4) {
        BlockPos junction = branch.at(access, requested, 3);
        // Only route through an already excavated junction, never past the current connector.
        if (level().getBlockState(junction).isAir() && !w.inReach(target)) {
          walkTo(junction);
          w.state("Travelling through tunnel");
          return true;
        }
      }
    }
    return false;
  }

  /** Minington ladder motion; quarry rides use their platform's shared timeline. */
  public void motionTick() {
    refreshAccess();
    if (access == null || access.entrance == null || w.packing || w.isRemoved()) return;
    if (access.quarry != null) return;

    if (climb == 0 && !exiting) {
      if (holdingLadder) {
        if (!atShaft() || !w.onClimbable()) stopLadderHold();
        else {
          passageClaim();
          w.setDeltaMovement(Vec3.ZERO);
        }
      }
      return;
    }
    if (!atShaft() && !exiting) {
      climb = 0;
      w.setNoGravity(false);
      w.setDeltaMovement(Vec3.ZERO);
      return;
    }
    if (!passageClaim()) {
      w.setDeltaMovement(Vec3.ZERO);
      return;
    }
    w.getNavigation().stop();
    ((WorkerMoveControl) w.getMoveControl()).stop();
    if (exiting) {
      BlockPos exit = ladderExit == null ? access.surfaceExit() : ladderExit;
      Vec3 delta = Vec3.atBottomCenterOf(exit).subtract(w.position());
      if (delta.horizontalDistanceSqr() < .04) {
        exiting = false;
        holdingLadder = false;
        ladderExit = null;
        access.traveller = null;
        w.setNoGravity(false);
        w.setDeltaMovement(0, -.08, 0);
        return;
      }
      if (!level()
          .noCollision(
              w, w.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(exit)))) {
        w.setDeltaMovement(Vec3.ZERO);
        w.state("Ladder exit blocked");
        return;
      }
      w.setDeltaMovement(delta.x * .2, Math.max(-.14, Math.min(.14, delta.y)), delta.z * .2);
      return;
    }

    BlockPos here =
        new BlockPos(
            access.entrance.getX(),
            (int) Math.floor(Math.min(w.getY(), access.entrance.getY() - access.firstLadder())),
            access.entrance.getZ());
    if (!level().hasChunkAt(here)
        || !level().getBlockState(here).equals(access.ladderState())
            && !(climb > 0 && here.equals(access.ladder(1)) && openTopGap())) {
      climb = 0;
      w.setNoGravity(false);
      w.state("Access blocked: ladder");
      return;
    }
    if (climb > 0 && w.getY() > access.entrance.getY() - 3 && !openTrapdoor()) {
      w.setNoGravity(true);
      w.setDeltaMovement(Vec3.ZERO);
      w.state("Mine access obstructed");
      return;
    }
    double dy = climbY - w.getY();
    w.setNoGravity(true);
    w.fallDistance = 0;
    if (Math.abs(dy) < .03) {
      boolean up = climb > 0;
      climb = 0;
      w.setDeltaMovement(Vec3.ZERO);
      ladderExit =
          up && climbY >= access.entrance.getY() - .1
              ? access.surfaceExit()
              : new BlockPos(
                      access.entrance.getX(), (int) Math.round(climbY), access.entrance.getZ())
                  .relative(access.forward);
      if (level()
          .noCollision(
              w, w.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(ladderExit))))
        exiting = true;
      else {
        holdingLadder = true;
        w.setNoGravity(true);
      }
      return;
    }
    double dx = access.entrance.getX() + .5 + access.forward.getStepX() * .12 - w.getX();
    double dz = access.entrance.getZ() + .5 + access.forward.getStepZ() * .12 - w.getZ();
    w.setDeltaMovement(
        dx * .3, dx * dx + dz * dz < .025 ? Math.max(-.14, Math.min(.14, dy)) : 0, dz * .3);
    w.state(climb > 0 ? "Climbing up" : "Climbing down");
  }

  public CompoundTag save() {
    CompoundTag n = new CompoundTag();
    if (access != null) n.put("Access", access.save());
    n.putBoolean("Servicing", servicing);
    n.putString("Reason", serviceReason);
    return n;
  }

  public void load(CompoundTag n) {
    if (n.contains("Access")) access = MinePlan.load(n.getCompound("Access"));
    servicing = n.getBoolean("Servicing");
    serviceReason = n.getString("Reason");
    climb = 0;
    exiting = false;
    w.setNoGravity(false);
  }
}
