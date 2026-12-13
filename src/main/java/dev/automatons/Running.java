package dev.automatons;

import dev.luminancy.Luminall;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;

/** Physical courier: each commit is made at a loaded, reachable real inventory. */
public final class Running {
  private final Lumberton w;
  private long blockedSince;
  private Vec3 progressPosition;
  private long nextDoorPath;
  private long nextClaim, nextIdlePath, idleProgressAt;
  private BlockPos idleHome, idleTarget;
  private Vec3 idleProgress;
  private Vec3 footPosition;
  private boolean footMoving;
  private int idleCandidate;

  public Running(Lumberton w) {
    this.w = w;
  }

  /** Use vanilla's non-stacking 30% sprint modifier; keep the configured walking base. */
  public void updatePace() {
    boolean sprint =
        (w.job() == WorkerJob.RUNNERTON && w.authorized
            || w.threats.hidingFromCreeper() && !w.threats.stayingInside() && !w.towerVisit.insideShelter())
            && !w.packing
            && !w.isNoAi()
            && w.operating() > 0;
    if (w.isSprinting() != sprint) w.setSprinting(sprint);
  }

  public void updateFootMotion() {
    Vec3 now = w.position();
    double distance = footPosition == null ? 0 : now.subtract(footPosition).horizontalDistanceSqr();
    footMoving = distance > .0001 && distance < 4; // Ignore idle jitter and teleports.
    footPosition = now;
  }

  public boolean footMoving() {
    return footMoving;
  }

  public BuildingProject warehouse() {
    if (!(w.level() instanceof ServerLevel l) || w.totemId == null) return null;
    return WorldData.get(l).buildings.get(w.totemId);
  }

  public void release() {
    idleTarget = null;
    if (!(w.level() instanceof ServerLevel l)) return;
    WorldData data = WorldData.get(l);
    data.buildings.values().forEach(p -> p.release(w.getUUID()));
    data.logistics.values().forEach(n -> n.release(w));
  }

  public void tick(Station s) {
    ServerLevel l = (ServerLevel) w.level();
    WorldData data = WorldData.get(l);
    LogisticsNetwork network = LogisticsNetwork.get(w);
    network.refresh(l);
    LogisticsNetwork.Parcel parcel = network.parcels.get(w.getUUID());
    if (parcel == null && l.getGameTime() >= nextClaim) parcel = network.claimRescue(w);
    if (parcel == null && looseCargo()) {
      depositUnreserved(network);
      return;
    }
    if (parcel == null && l.getGameTime() >= nextClaim) {
      // An empty queue does not warrant rescanning every source/recipe on every movement tick.
      nextClaim = l.getGameTime() + w.speed.duration(40 + Math.floorMod(w.getUUID().hashCode(), 10));
      parcel = network.claim(w);
    }
    if (parcel == null) {
      if (s.worksiteReady() && w.patientBed.idle()) return;
      idle(s.worksiteReady() ? "Waiting for deliveries" : "Waiting for worksite construction");
      return;
    }
    idleTarget = null;
    parcel.touched = l.getGameTime();
    if (parcel.request.contains(":rescue:") && !parcel.returning) {
      rescue(network, parcel);
      return;
    }
    if (parcel.outstanding() == 0 && parcel.picked > 0) {
      network.complete(w);
      return;
    }
    LogisticsNetwork.Demand demand = network.demands.get(parcel.request);
    if (LogisticsNetwork.siteEnergy(demand)
        && !parcel.returning
        && network.requestedStock(l,demand,false) < 0) {
      w.state("Waiting for delivery storage");
      return;
    }
    if (!parcel.request.startsWith("collect:")
        && (demand == null || !network.matches(l, demand, parcel.item))) {
      if (parcel.outstanding() == 0) {
        network.release(w);
        return;
      }
      parcel.returning = true;
    }
    if (parcel.outstanding() == 0) pickup(network, parcel, demand);
    else if (parcel.nextPickup != null) {
      if (travel(network, parcel.nextPickup, ItemStack.EMPTY, "Collecting remaining output")) {
        network.collectMore(w, parcel);
        blockedSince = 0;
        progressPosition = null;
      } else if (stalledFor() > 100) {
        parcel.nextPickup = null;
        w.resetWorkPath();
        network.changed(l);
      }
    } else deliver(network, parcel, demand);
    data.setDirty();
  }

  private void rescue(LogisticsNetwork network, LogisticsNetwork.Parcel parcel) {
    ServerLevel level = (ServerLevel) w.level();
    var entity = level.getEntity(parcel.destination.worker());
    if (!(entity instanceof Lumberton target) || !target.isAlive() || !network.member(target)
        || target.packing || target.operating() != 0) {
      if (parcel.outstanding() > 0) parcel.returning = true;
      else network.release(w);
      network.changed(level);
      return;
    }
    String status = "Recharging " + target.getName().getString();
    int own = WorkerEnergy.bottleSlot(target);
    if (own < 0 && parcel.outstanding() == 0) {
      if (parcel.source.worker() != null) { network.release(w); return; }
      // Direct application does not require free space in the recipient's inventory.
      if (!network.pickupSourceAllowed(level, parcel.source, parcel.item)
          || network.pickupAllowance(level, parcel) == 0) { network.release(w); return; }
      if (!travel(network, parcel.source, parcel.item, status)) return;
      var stock = network.handler(level, parcel.source, parcel.item);
      if (stock == null) return;
      parcel.rescueReserve = WorkerEnergy.bottleSlot(w) >= 0 ? 1 : 0;
      for (int slot = 0; slot < stock.getSlots(); slot++)
        if (WorkerEnergy.fullBottle(stock.getStackInSlot(slot))) {
          parcel.picked = BuildingProject.move(stock, slot, w.cargo, 1);
          break;
        }
      network.changed(level);
      return;
    }
    if (!travel(network, parcel.destination, parcel.item, status)) return;
    // Recheck at handoff. A personal Runner spare is never the source of a rescue.
    own = WorkerEnergy.bottleSlot(target);
    if (own >= 0) {
      if (WorkerEnergy.rescue(target, target, own)) {
        if (parcel.outstanding() > 0) parcel.returning = true;
        else network.complete(w);
      }
    } else if (parcel.outstanding() > 0) {
      int bottles = 0;
      for (int slot = 0; slot < w.cargo.getSlots(); slot++)
        if (WorkerEnergy.fullBottle(w.cargo.getStackInSlot(slot))) bottles++;
      if (bottles <= parcel.rescueReserve) { network.release(w); return; }
      int fetched = WorkerEnergy.bottleSlot(w);
      if (WorkerEnergy.rescue(target, w, fetched)) {
        parcel.delivered++;
        network.complete(w);
      }
    }
    network.changed(level);
  }

  private void pickup(
      LogisticsNetwork network, LogisticsNetwork.Parcel p, LogisticsNetwork.Demand demand) {
    if (!network.pickupSourceAllowed((ServerLevel) w.level(), p.source, p.item)) {
      network.release(w);
      w.resetWorkPath();
      w.state(
          p.item.is(Luminall.BOTTLE.get())
              ? "Luminall supplies come from the Wizard"
              : "Source is not worksite storage");
      return;
    }
    if (network.builderStorage((ServerLevel) w.level(), p.source)
        && (p.request.startsWith("collect:")
            || demand == null
            || ConstructionMaterials.contains(p.item))) {
      network.release(w);
      w.resetWorkPath();
      w.state("Construction materials stay in Builder's Workshop");
      return;
    }
    var report = network.sourceReport(p);
    boolean workshop = report != null && report.workshop;
    if (workshop && report.loaded && network.pickupAllowance((ServerLevel) w.level(), p) == 0) {
      network.release(w);
      return;
    }
    // Recheck persisted reservations too, so updating the mod cannot revive an old tool pickup.
    if (p.request.startsWith("collect:")
        && (p.source.worker() == null || p.item.is(Luminall.BOTTLE.get()))
        && !workshop && LogisticsNetwork.leaveInChest(p.item)) {
      network.release(w);
      return;
    }
    ServerLevel l = (ServerLevel) w.level();
    p.phase = LogisticsNetwork.Phase.TO_SOURCE;
    if (!travel(network, p.source, p.item, "Collecting " + p.item.getHoverName().getString())) {
      blocked(network, p);
      return;
    }
    var handler = network.handler(l, p.source, p.item);
    if (handler == null) {
      w.state("Waiting for source storage");
      blocked(network, p);
      return;
    }
    if (report != null && p.source.worker() == null && (p.request.startsWith("collect:") && report.output
        || demand != null && "site_flowers".equals(demand.kind))) {
      // Recheck the local queue on arrival, including Wizard needs published during the trip.
      p.request = "collect:visit";
      p.quantity = 0;
      network.collectMore(w, p);
      network.complete(w);
      blockedSince = 0;
      progressPosition = null;
      w.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
      return;
    }
    int limit =
        p.request.startsWith("collect:") || demand == null
            ? p.quantity
            : p.request.startsWith("input:workshop:") ? network.neededForParcel(l, p, demand, false)
                : Math.min(p.quantity, network.neededForParcel(l, p, demand, false));
    if (LogisticsNetwork.siteEnergy(demand))
      limit = Math.min(limit, network.rechargeAllowance(l, demand));
    if (limit <= 0) {
      network.release(w);
      return;
    }
    limit = Math.min(limit, network.capacity(l, p.destination, p.item, w.getUUID()));
    int allowance = network.pickupAllowance(l,p);
    if (allowance == 0 && GuardTowerVisit.healingPotion(p.item)) { network.release(w); return; }
    limit = Math.min(limit, allowance);
    if (limit == 0) {
      p.phase = LogisticsNetwork.Phase.BLOCKED;
      w.state("Waiting for destination space");
      blocked(network, p);
      return;
    }
    for (int slot = 0; slot < handler.getSlots() && p.picked < limit; slot++)
      if (ItemStack.isSameItemSameTags(handler.getStackInSlot(slot), p.item))
        p.picked += network.withdraw(l, report, handler, slot, w, limit - p.picked, p.request.startsWith("collect:"));
    p.quantity = p.picked;
    if (p.picked == 0) network.release(w);
    else {
      p.phase = LogisticsNetwork.Phase.CARRYING;
      network.collectMore(w, p);
      blockedSince = 0;
      progressPosition = null;
      w.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
    }
    network.changed(l);
  }

  private void deliver(
      LogisticsNetwork network, LogisticsNetwork.Parcel p, LogisticsNetwork.Demand demand) {
    ServerLevel l = (ServerLevel) w.level();
    // Older versions collected these as warehouse output. Keep real cargo, but return it
    // to the Wizard so it can supply workers instead of becoming stranded in a warehouse.
    if (p.item.is(Luminall.BOTTLE.get()) && p.request.startsWith("collect:")) p.returning = true;
    int actual = 0;
    for (int i = 0; i < w.cargo.getSlots(); i++)
      if (ItemStack.isSameItemSameTags(w.cargo.getStackInSlot(i), p.item))
        actual += w.cargo.getStackInSlot(i).getCount();
    p.picked = Math.min(p.picked, p.delivered + actual);
    if (p.outstanding() == 0) {
      network.complete(w);
      return;
    }
    if (!p.returning
        && !p.request.startsWith("collect:")
        && network.neededForParcel(l, p, demand, true) == 0) p.returning = true;
    if (p.returning) {
      var to = network.warehouseDestination(l, p.item, w.getUUID());
      if (to == null) {
        p.phase = LogisticsNetwork.Phase.BLOCKED;
        w.state(p.item.is(Luminall.BOTTLE.get()) ? "Waiting for Wizard storage" : "Warehouse full");
        return;
      }
      p.destination = to;
    }
    var handler = network.handler(l, p.destination, p.item);
    if (handler == null || network.capacity(l, p.destination, p.item, w.getUUID()) == 0) {
      if (LogisticsNetwork.siteEnergy(demand) && !p.returning) {
        var alternate = network.rechargeDestination(l, demand.totem, p.item, w.getUUID());
        if (alternate != null) p.destination = alternate;
        else {
          p.phase = LogisticsNetwork.Phase.BLOCKED;
          w.state("Waiting for delivery storage space");
        }
        return;
      }
      var construction = WorldData.get(l).buildings.get(p.destination.totem());
      if (!p.returning
          && construction != null
          && !construction.ready
          && Objects.equals(p.destination.pos(), construction.supplies.chest)
          && l.hasChunkAt(p.destination.pos())
          && l.getBlockEntity(p.destination.pos())
              instanceof net.minecraft.world.level.block.entity.ChestBlockEntity) {
        p.phase = LogisticsNetwork.Phase.BLOCKED;
        w.blocked(
            p.destination.pos(),
            handler == null
                ? "Construction materials chest cannot open"
                : "Construction materials chest full",
            "The Runner is keeping "
                + p.outstanding()
                + " × "
                + p.item.getHoverName().getString()
                + ". Clear the lid or free storage space; delivery will retry automatically.");
        return;
      }
      if (p.destination.worker() != null) {
        var fallback = fallback(network, p);
        if (fallback != null) p.destination = fallback;
        else p.returning = true;
      } else {
        var alternate = network.warehouseDestination(l, p.item, w.getUUID());
        if (alternate != null) {
          p.destination = alternate;
          p.returning = true;
        } else {
          p.phase = LogisticsNetwork.Phase.BLOCKED;
          w.state("Warehouse full");
        }
      }
      return;
    }
    p.phase = LogisticsNetwork.Phase.TO_DESTINATION;
    if (!travel(
        network, p.destination, p.item, "Delivering " + p.item.getHoverName().getString())) {
      if (stalledFor() > 200 && p.destination.worker() != null) {
        var fallback = fallback(network, p);
        if (fallback != null) {
          p.destination = fallback;
          blockedSince = 0;
        }
      }
      return;
    }
    blockedSince = 0;
    p.phase = LogisticsNetwork.Phase.DELIVERING;
    int limit = p.outstanding();
    if (!p.returning
        && demand != null
        && (p.destination.worker() != null
            || "material".equals(demand.kind)
            || "craft_input".equals(demand.kind)
            || LogisticsNetwork.siteEnergy(demand)))
      limit = Math.min(limit, network.neededForParcel(l, p, demand, true));
    if (!p.returning && LogisticsNetwork.siteEnergy(demand)) {
      limit = Math.min(limit, network.rechargeAllowance(l, demand));
      if (limit == 0) {
        if (network.requestedStock(l,demand,true) >= 0) p.returning = true;
        w.state("Recharge storage changed — keeping delivery");
        return;
      }
    }
    int delivered = 0;
    for (int slot = 0; slot < w.cargo.getSlots() && delivered < limit; slot++)
      if (ItemStack.isSameItemSameTags(w.cargo.getStackInSlot(slot), p.item))
        delivered += BuildingProject.move(w.cargo, slot, handler, limit - delivered);
    p.delivered += delivered;
    if (delivered > 0 && !p.returning) network.orders.received(p, delivered);
    if (delivered > 0
        && w.job() == WorkerJob.RUNNERTON
        && !java.util.Objects.equals(p.source.totem(), p.destination.totem())
        && (!p.returning || p.request.startsWith("collect:"))) TownAdvancements.award(w, "runner");
    if (p.destination.worker() != null
        && l.getEntity(p.destination.worker()) instanceof Lumberton recipient) {
      recipient.selectTool();
      recipient.smile();
    }
    w.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
    if (p.outstanding() == 0) {
      p.phase = LogisticsNetwork.Phase.COMPLETED;
      network.complete(w);
    } else if (delivered == 0) {
      p.phase = LogisticsNetwork.Phase.BLOCKED;
      p.returning = true;
      w.state("Destination full");
    }
    network.changed(l);
  }

  private LogisticsNetwork.Endpoint fallback(LogisticsNetwork network, LogisticsNetwork.Parcel p) {
    ServerLevel l = (ServerLevel) w.level();
    Station s = network.station(p.destination.totem());
    if (s == null) return null;
    for (BlockPos chest : s.chests)
      if ((s.flags(chest) & 2) != 0) {
        var e = new LogisticsNetwork.Endpoint(s.identity, chest, null);
        if (network.capacity(l, e, p.item, w.getUUID()) > 0) return e;
      }
    return null;
  }

  private void blocked(LogisticsNetwork network, LogisticsNetwork.Parcel p) {
    if (stalledFor() > 200 && p.outstanding() == 0) {
      network.release(w);
      blockedSince = 0;
      progressPosition = null;
    }
  }

  private long stalledFor() {
    if (progressPosition == null
        || progressPosition.distanceToSqr(w.position()) > .0625
        || blockedSince == 0) {
      progressPosition = w.position();
      blockedSince = w.level().getGameTime();
      return 0;
    }
    return w.level().getGameTime() - blockedSince;
  }

  private boolean travel(
      LogisticsNetwork network, LogisticsNetwork.Endpoint endpoint, ItemStack item, String moving) {
    ServerLevel l = (ServerLevel) w.level();
    BlockPos target = network.position(l, endpoint);
    if (target == null || !l.hasChunkAt(target)) {
      w.state("Waiting for route");
      return false;
    }
    // A visible worker within normal interaction reach needs a handoff, not another building-exit
    // lap.
    if (endpoint.worker() != null && !QuarryAccess.forbiddenFeet(w, target) && w.inReach(target)) {
      w.resetWorkPath();
      w.state(moving);
      return true;
    }
    Station s = network.station(endpoint.totem());
    if (s != null
        && s.mine != null
        && s.mine.entrance != null
        && target.getY() < s.mine.entrance.getY() - 2)
      return w.mining.courierTravel(s.mine, target, moving);
    if (w.mining.returnToSurface()) return false;
    // A raised workshop must be exited by its ladder before planning the ground-level door.
    if (w.worksiteAccess.travel(target)) return false;
    // Plan the known warehouse exit first. A distant destination behind a long
    // detour can exhaust the bounded path search while the runner is indoors.
    for (BuildingProject building : WorldData.get(l).buildings.values()) {
      if (!building.ready
          || !Objects.equals(building.home, w.homeId)
          || !Objects.equals(building.owner, w.owner)
          // The outer template row is the eave/porch, not the indoor walking area.
          || !w.getBoundingBox().intersects(building.bounds(l).deflate(1, 0, 1))
          || building.contains(l, target)) continue;
      // Navigation may finish before its final node. Leave the whole body outside
      // the building, then allow ordinary paths across the reserved approach.
      BlockPos outside = BuildingEntrances.exitWaypoint(building, l);
      if (!l.hasChunkAt(outside)) {
        w.state("Waiting for route");
        return false;
      }
      WorkerMovement.walkGround(w, outside, moving);
      return false;
    }
    return w.travelTo(target, moving, moving);
  }

  public void depositUnreserved(LogisticsNetwork network) {
    ServerLevel l = (ServerLevel) w.level();
    for (int slot = 0; slot < w.cargo.getSlots(); slot++) {
      ItemStack stack = w.cargo.getStackInSlot(slot);
      int excess = w.mining.carried(stack.getItem()) - w.cargoKeep(stack);
      if (stack.isEmpty() || excess <= 0) continue;
      var target = network.warehouseDestination(l, stack, w.getUUID());
      if (target == null) {
        w.state(stack.is(Luminall.BOTTLE.get()) ? "Waiting for Wizard storage" : "Warehouse full");
        return;
      }
      if (travel(network, target, stack, "Unloading backpack")) {
        var h = network.handler(l, target, stack);
        if (h != null) BuildingProject.move(w.cargo, slot, h, Math.min(stack.getCount(), excess));
        network.changed(l);
      }
      return;
    }
  }

  private boolean looseCargo() {
    for (int slot = 0; slot < w.cargo.getSlots(); slot++) {
      ItemStack stack = w.cargo.getStackInSlot(slot);
      if (!stack.isEmpty() && w.mining.carried(stack.getItem()) > w.cargoKeep(stack)) return true;
    }
    return false;
  }

  BlockPos idleDestination(String message) {
    return !message.equals("Recalled") && w.totem != null ? w.totem : w.home;
  }

  private List<BlockPos> idlePositions(BlockPos destination, BuildingProject indoorSite) {
    List<BlockPos> positions = new ArrayList<>();
    if (indoorSite != null) {
      var level = (ServerLevel) w.level();
      var template = indoorSite.template(level);
      var entrance = BuildingEntrances.settlement(indoorSite, level);
      if (indoorSite.purpose != WorksitePurpose.WAREHOUSE) {
        // The two workshops explicitly mark their interior standing cells as air.
        for (var cell : template.cells) {
          var p = cell.local();
          if (p.getY() != template.anchor.getY() || !cell.state().isAir() || p.getX() <= 0
              || p.getZ() <= 0 || p.getX() >= template.size.getX()-1 || p.getZ() >= template.size.getZ()-1) continue;
          var feet = template.world(indoorSite.anchor, indoorSite.front, p);
          if (!feet.equals(entrance.door().relative(entrance.outward().getOpposite()))) positions.add(feet);
        }
        return positions;
      }
      for (int x = 1; x < template.size.getX() - 1; x++)
        for (int z = 2; z < template.size.getZ() - 1; z++) {
          BlockPos feet = indoorSite.at(level, x, template.anchor.getY(), z);
          // Keep the entrance aisle clear; the side spaces are still checked for real floors.
          if (entrance.outward().getAxis() == Direction.Axis.X
              ? feet.getZ() == entrance.door().getZ()
              : feet.getX() == entrance.door().getX()) continue;
          positions.add(feet);
        }
    } else {
      int[][] ring = {{3, 0}, {3, 3}, {0, 3}, {-3, 3}, {-3, 0}, {-3, -3}, {0, -3}, {3, -3}};
      for (int[] d : ring) positions.add(destination.offset(d[0], 0, d[1]));
    }
    return positions;
  }

  private boolean occupiedIdlePosition(BlockPos feet, List<Lumberton> peers) {
    return peers.stream().anyMatch(other -> other != w && other.isAlive()
        && (feet.equals(other.running.idleTarget)
            || other.getBoundingBox().intersects(new AABB(feet))));
  }

  public void idle(String message) {
    if (w.mining.returnToSurface()) return;
    if (message.equals("Waiting for worksite construction") && w.station() != null) {
      WorkerMovement.waitOutside(w, w.station(), message);
      return;
    }
    if (message.equals("Recalled") && looseCargo() && w.homeId != null) {
      var network = LogisticsNetwork.get(w);
      network.refresh((ServerLevel) w.level());
      // Only loose cargo may be deposited during recall; suspended parcels keep ownership.
      if (!network.parcels.containsKey(w.getUUID())) {
        for (int i = 0; i < w.cargo.getSlots(); i++)
          if (!w.cargo.getStackInSlot(i).isEmpty()
              && network.warehouseDestination(
                      (ServerLevel) w.level(), w.cargo.getStackInSlot(i), w.getUUID())
                  != null) {
            depositUnreserved(network);
            return;
          }
      }
    }
    BlockPos destination = idleDestination(message);
    boolean atWorksite =
        destination != null && destination.equals(w.totem) && !message.equals("Recalled");
    String returning = atWorksite ? "Returning to worksite" : "Returning to Pedestal";
    var station = atWorksite ? w.station() : null;
    BuildingProject indoorSite = station != null ? station.project() : null;
    if (indoorSite != null && (!indoorSite.ready
        || !(w.job() == WorkerJob.RUNNERTON && indoorSite.purpose == WorksitePurpose.WAREHOUSE
            || w.job() == WorkerJob.LANDSCAPER && indoorSite.purpose == WorksitePurpose.LANDSCAPE
            || w.job() == WorkerJob.CRAFTERTON && indoorSite.purpose == WorksitePurpose.CRAFT)))
      indoorSite = null;
    List<Lumberton> peers = indoorSite != null ? station.loadedWorkers() : List.of();
    if (destination == null || !w.level().hasChunkAt(destination)) {
      w.state(atWorksite ? "Worksite unverified — chunk unloaded" : "Home unavailable");
      return;
    }
    long now = w.level().getGameTime();
    if (!destination.equals(idleHome)) {
      idleHome = destination;
      idleTarget = null;
      nextIdlePath = 0;
      idleCandidate = 0;
    }
    // A courier upstairs must use the workshop ladder before searching ground routes home.
    if (!w.isGuard() && w.worksiteAccess.travel(destination)) return;
    if (idleTarget != null && indoorSite != null && occupiedIdlePosition(idleTarget, peers)) {
      idleTarget = null;
      w.getNavigation().stop();
      ((WorkerMoveControl) w.getMoveControl()).stop();
    }
    if (idleTarget != null) {
      Vec3 point = WorkerMovement.standingPoint(w, idleTarget);
      if (point != null && w.position().distanceToSqr(point) < .09) {
        w.getNavigation().stop();
        ((WorkerMoveControl) w.getMoveControl()).stop();
        w.state(message);
        return;
      }
      if (idleProgress == null || idleProgress.distanceToSqr(w.position()) > .25) {
        idleProgress = w.position();
        idleProgressAt = now;
      }
      if (point != null && !w.getNavigation().isDone() && now - idleProgressAt < 40) {
        w.state(returning);
        return;
      }
      if (point != null && point.distanceToSqr(w.position()) < 2.25) {
        if (WorkerMovement.walk(w, idleTarget, returning))
          w.getMoveControl().setWantedPosition(point.x, point.y, point.z, 1);
        return;
      }
    }
    if (now < nextIdlePath) {
      w.state("Waiting for safe home position");
      return;
    }
    List<BlockPos> positions = idlePositions(destination, indoorSite);
    int offset = Math.floorMod(w.getUUID().hashCode(), Math.max(1, positions.size()));
    for (int i = 0; i < positions.size(); i++) {
      int candidate = (idleCandidate + i) % positions.size();
      BlockPos feet = positions.get((offset + candidate) % positions.size());
      if (indoorSite != null && occupiedIdlePosition(feet, peers)) continue;
      Vec3 center = WorkerMovement.standingPoint(w, feet);
      if (center == null) continue;
      if (w.position().distanceToSqr(center) < .09) {
        idleTarget = feet;
        w.getNavigation().stop();
        ((WorkerMoveControl) w.getMoveControl()).stop();
        w.state(message);
        return;
      }
      if (WorldEvents.pathBudget()) {
        // At most one expensive search per second; rotate failed candidates on the next retry.
        nextIdlePath = now + 20;
        idleCandidate = (candidate + 1) % positions.size();
        var path = w.getNavigation().createPath(feet, 0);
        if (WorkerMovement.advances(w, path, feet)) {
          idleTarget = feet;
          idleProgress = w.position();
          idleProgressAt = now;
          w.getNavigation().moveTo(path, 1);
          w.state(returning);
          return;
        }
      }
      w.state("Waiting for safe home position");
      return;
    }
    nextIdlePath = now + 20;
    w.state("Waiting for safe home position");
  }
}
