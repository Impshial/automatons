package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Physical builder executor. The accepted project and generation belong to its destination Totem.
 */
public final class Building {
  private final Lumberton w;
  private int lookUntil = -1;
  private AABB perimeterRoute;
  private BlockPos idleSpot;
  private UUID idleShed;
  private long nextIdlePath;
  private long nextAssignmentCheck;
  UUID preferredProject;
  private boolean handingOff;
  public final BuilderAccess access;

  public Building(Lumberton worker) {
    w = worker;
    access = new BuilderAccess(worker);
  }

  public void lookAt(BlockPos target) {
    lookUntil = w.tickCount + 2;
    w.getLookControl().setLookAt(target.getX() + .5, target.getY() + .5, target.getZ() + .5);
  }

  public boolean controlsLook() {
    return w.authorized && w.job() == WorkerJob.BUILDINGTON && w.tickCount <= lookUntil;
  }

  public void perimeterRoute(AABB footprint) {
    perimeterRoute = footprint;
  }

  public boolean blocksRoute(AABB box) {
    return w.authorized
        && w.job() == WorkerJob.BUILDINGTON
        && perimeterRoute != null
        && box.maxX > perimeterRoute.minX
        && box.minX < perimeterRoute.maxX
        && box.maxZ > perimeterRoute.minZ
        && box.minZ < perimeterRoute.maxZ;
  }

  public BuildingProject active() {
    if (!(w.level() instanceof ServerLevel l)) return null;
    return WorldData.get(l).buildings.values().stream()
        .filter(p -> p.assigned(w.getUUID()))
        .findFirst()
        .orElse(null);
  }

  public void release() {
    access.reset();
    perimeterRoute = null;
    idleSpot = null;
    idleShed = null;
    lookUntil = -1;
    if (!(w.level() instanceof ServerLevel l)) return;
    for (BuildingProject p : WorldData.get(l).buildings.values()) p.release(w.getUUID());
    WorldData.get(l).setDirty();
  }

  public void tick(Station supply) {
    // Supply trips and escape from an initial indoor position use ordinary navigation.
    perimeterRoute = null;
    ServerLevel l = (ServerLevel) w.level();
    if (supply.purpose != WorksitePurpose.BUILDER) {
      w.state("Assign to a Builder Totem");
      return;
    }
    if (preferredProject == null && RepairRequests.get(l).tick(w,supply)) return;
    BuildingProject p = assignment(supply);
    if (handingOff) return;
    if (p == null) {
      if (WorkSupplies.deposit(w, supply, Map.of())) return;
      waitInShed(supply);
      return;
    }
    idleSpot = null;
    idleShed = null;
    if (!l.hasChunkAt(p.anchor)) {
      w.state("Construction site unloaded");
      return;
    }
    Station destination = p.constructionStation(l);
    if (destination == null
        || !destination.identity.equals(p.totem)
        || !Objects.equals(destination.owner, w.owner)) {
      p.paused = true;
      p.reason = "Worksite Totem missing";
      release();
      return;
    }
    if (p.home == null) p.home = destination.logisticsHome;
    if (!Objects.equals(p.home, w.homeId)) {
      release();
      w.state("Worksite belongs to another Network");
      return;
    }
    if (p.paused) {
      w.getNavigation().stop();
      w.state("Construction suspended: " + p.reason);
      return;
    }
    if (p.elevatorUpgrade) {
      QuarryUpgrade.tick(w, supply, destination, p);
      return;
    }
    if (p.ready) {
      p.supplies.cleanup(w);
      return;
    }
    if (!Inventories.tool(WorkerJob.BUILDINGTON, w.activeTool())) {
      if (!WorkSupplies.tool(w, supply)) w.state("Needs Hammer in tool slots or worksite chest");
      return;
    }
    w.alerts = 0;
    if (!p.supplies.packDeparture(w, destination)) {
      p.reason = w.status();
      return;
    }
    // Stage the arriving kit outside the footprint first, leaving cargo room for clearing drops.
    if (!p.supplies.stageDeparture(w, destination)) {
      p.reason = w.status();
      return;
    }
    if (!p.clearSite(w, destination)) {
      p.reason = w.status();
      return;
    }
    if (!p.supplies.prepare(w, destination)) {
      p.reason = w.status();
      return;
    }
    p.tick(w, destination);
    if (!p.ready
        && p.supplies.chest == null
        && WorkSupplies.full(w)
        && (w.status().equals("Unload construction cargo")
            || w.status().startsWith("Waiting for materials:"))) {
      Map<Item, Integer> keep = new LinkedHashMap<>(p.remaining(l));
      // Unload only when cargo prevents progress, retaining all needed material types.
      keep.replaceAll((item, count) -> Math.min(item.getMaxStackSize(), count));
      WorkSupplies.deposit(w, supply, keep);
    }
    if (!p.ready && !p.paused) p.reason = w.status();
    if (p.ready) p.supplies.cleanup(w);
  }

  private boolean available(ServerLevel level, Station supply, BuildingProject project) {
    if (project.paused || !Objects.equals(project.home, w.homeId)
        || !Objects.equals(project.owner, w.owner) || !level.hasChunkAt(project.anchor)
        || project.purpose == WorksitePurpose.PEDESTAL_HALL && !supply.worksiteReady()) return false;
    Station site = project.constructionStation(level);
    return site != null && !site.recalled && Objects.equals(site.owner, w.owner);
  }

  List<BuildingProject> selectableProjects() {
    Station supply = w.station();
    if (w.job() != WorkerJob.BUILDINGTON || w.homeId == null || supply == null || supply.purpose != WorksitePurpose.BUILDER
        || !(w.level() instanceof ServerLevel level)) return List.of();
    return WorldData.get(level).buildings.values().stream()
        .filter(p -> (!p.ready || p.elevatorUpgrade) && available(level, supply, p))
        .sorted(Comparator.comparing(BuildingProject::displayName, String.CASE_INSENSITIVE_ORDER)
            .thenComparing(p -> p.anchor).thenComparing(p -> p.id))
        .toList();
  }

  boolean selectProject(UUID id) {
    var projects = selectableProjects();
    if (projects.size() < 2 || projects.stream().noneMatch(p -> p.id.equals(id))) return false;
    preferredProject = id;
    nextAssignmentCheck = 0;
    return true;
  }

  /** Keep existing teams stable unless the player selects a specific build. */
  BuildingProject assignment(Station supply) {
    ServerLevel level = (ServerLevel) w.level();
    handingOff = false;
    BuildingProject current = active();
    if (level.getGameTime() < nextAssignmentCheck) return current;
    nextAssignmentCheck = level.getGameTime() + 40;
    var projects = WorldData.get(level).buildings.values();
    BuildingProject candidate = preferredProject == null ? null : projects.stream()
        .filter(p -> p.id.equals(preferredProject)).findFirst().orElse(null);
    // Keep a selection across chunk unloads and finish the handoff when the site returns.
    if (candidate != null && !level.hasChunkAt(candidate.anchor) && !candidate.paused
        && (!candidate.ready || candidate.elevatorUpgrade) && Objects.equals(candidate.home, w.homeId)
        && Objects.equals(candidate.owner, w.owner)) return current;
    boolean preferred = candidate != null && (!candidate.ready || candidate.elevatorUpgrade)
        && available(level, supply, candidate);
    if (!preferred) preferredProject = null;
    BuildingProject shed = supply.project();
    if (!preferred && !supply.worksiteReady()
        && shed != null
        && (shed.loadedBuilders(level).isEmpty()
            || current == shed && shed.loadedBuilders(level).get(0) == w)) candidate = shed;
    else if (!preferred)
      candidate =
          projects.stream()
              .filter(
                  q ->
                      (!q.ready
                              || q.elevatorUpgrade
                              || q.supplies.chest != null && q.loadedBuilders(level).isEmpty())
                          && available(level, supply, q))
              .min(
                  Comparator.comparingInt((BuildingProject q) -> q.loadedBuilders(level).size())
                      .thenComparingLong(q -> q.created)
                      .thenComparing(q -> q.id))
              .orElse(null);
    if (candidate == null || candidate == current) return current;
    if (current != null) {
      int crew = current.loadedBuilders(level).size();
      boolean split = crew > candidate.loadedBuilders(level).size() + 1;
      boolean finished =
          current.ready
              && !current.elevatorUpgrade
              && (current.supplies.chest == null
                  || !current.loadedBuilders(level).isEmpty()
                      && current.loadedBuilders(level).get(0) != w);
      // Only a surplus worker leaves an unfinished site. Keep its first active Builder there.
      if (!preferred && !finished && (!split || current.loadedBuilders(level).get(0) == w)) return current;
      if (!current.supplies.handoff(w)) {
        handingOff = true;
        nextAssignmentCheck = 0;
        return current;
      }
      release();
      w.resetWorkPath();
    }
    return candidate.claim(w) ? candidate : null;
  }

  private boolean freeIdleSpot(ServerLevel level, BlockPos pos) {
    return level.hasChunkAt(pos)
        && level.hasChunkAt(pos.above())
        && MiningRules.supported(level, pos)
        && level.getFluidState(pos).isEmpty()
        && !(level.getBlockState(pos).getBlock() instanceof DoorBlock)
        && level.noCollision(
            w, w.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(pos)));
  }

  private void waitInShed(Station supply) {
    if (w.patientBed.idle()) return;
    ServerLevel level = (ServerLevel) w.level();
    BuildingProject shed = supply.project();
    if (shed == null || !shed.ready) {
      w.running.idle("Waiting for construction requests");
      return;
    }
    // Already standing safely inside is success; reaching an arbitrary preferred center is not
    // a prerequisite for being home. The schematic floor may be above the Totem's anchor height.
    AABB interior = shed.bounds(level).deflate(1, 0, 1);
    if (interior.contains(w.position()) && freeIdleSpot(level, w.blockPosition())) {
      w.resetWorkPath();
      ((WorkerMoveControl) w.getMoveControl()).stop();
      idleSpot = w.blockPosition();
      idleShed = shed.id;
      w.state("Waiting for construction requests");
      return;
    }
    if (!shed.id.equals(idleShed)) {
      idleShed = shed.id;
      idleSpot = null;
      nextIdlePath = 0;
    }
    if (idleSpot != null && freeIdleSpot(level, idleSpot)) {
      // Navigation may finish a little over half a block from the node center.
      if (w.position().distanceToSqr(Vec3.atBottomCenterOf(idleSpot)) < .36) {
        w.getNavigation().stop();
        ((WorkerMoveControl) w.getMoveControl()).stop();
        w.state("Waiting for construction requests");
        return;
      }
      if (w.getNavigation().isInProgress() && level.getGameTime() < nextIdlePath) {
        w.state("Returning to Builder's Workshop");
        return;
      }
    } else idleSpot = null;
    if (level.getGameTime() < nextIdlePath) {
      if (w.workIssue.isEmpty()) w.state("Planning return to Builder's Workshop");
      return;
    }
    nextIdlePath = level.getGameTime() + 20;
    var template = shed.template(level);
    List<BlockPos> candidates = new ArrayList<>();
    for (int x = 2; x < template.size.getX() - 2; x++)
      for (int z = 2; z < template.size.getZ() - 2; z++) {
        for (int dy = 0; dy <= 2; dy++) {
          BlockPos pos = shed.at(level, x, template.anchor.getY() + dy, z);
          if (freeIdleSpot(level, pos)) candidates.add(pos);
        }
      }
    Vec3 center = shed.bounds(level).getCenter();
    candidates.sort(
        Comparator.comparingDouble(
                (BlockPos p) ->
                    p.equals(idleSpot) ? -1 : p.distToCenterSqr(center.x, p.getY() + .5, center.z))
            .thenComparingLong(BlockPos::asLong));
    if (!candidates.isEmpty()) {
      if (!WorldEvents.pathBudget()) {
        w.state("Planning return to Builder's Workshop");
        return;
      }
      // Search all free interior positions together. A distant shed can require several
      // bounded path segments; rejecting every partial route strands workers at home.
      var path = w.getNavigation().createPath(new LinkedHashSet<>(candidates), 0);
      boolean progress = false;
      if (path != null && path.getNodeCount() > 1 && path.getEndNode() != null) {
        Vec3 end = Vec3.atBottomCenterOf(path.getEndNode().asBlockPos());
        double before =
            candidates.stream().mapToDouble(p -> p.distToCenterSqr(w.position())).min().orElse(0);
        double after =
            candidates.stream().mapToDouble(p -> p.distToCenterSqr(end)).min().orElse(before);
        progress = after + 4 < before && w.position().distanceToSqr(end) > 1;
      }
      if (path != null && (path.canReach() || progress)) {
        idleSpot = path.getTarget();
        w.getNavigation().moveTo(path, 1);
        w.state("Returning to Builder's Workshop");
        return;
      }
    }
    w.getNavigation().stop();
    ((WorkerMoveControl) w.getMoveControl()).stop();
    BlockPos destination = candidates.isEmpty() ? shed.entrance(level) : candidates.get(0);
    w.blocked(
        destination,
        candidates.isEmpty()
            ? "No usable floor space inside Builder's Workshop"
            : "Cannot reach Builder's Workshop",
        "No construction is assigned. Worker is at "
            + w.blockPosition().toShortString()
            + ". Shed entrance: "
            + shed.entrance(level).toShortString()
            + (candidates.isEmpty()
                ? ". Provide an interior floor space with two blocks of headroom."
                : ". The shed has free floor space, but no route from the worker to it was found."
                    + " Check the route and doorway, including the exit from the worker's current"
                    + " building.")
            + " The location shown is the attempted destination; no specific obstructing block was"
            + " identified.");
  }
}
