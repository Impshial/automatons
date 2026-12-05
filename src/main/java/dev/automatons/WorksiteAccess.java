package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.phys.Vec3;

/** Physical, exclusive ladder passage between the mage courtyard and its raised workshop. */
public final class WorksiteAccess {
  private record Route(
      BuildingProject project,
      BlockPos bottom,
      BlockPos ground,
      BlockPos entrance,
      BlockPos exit,
      Direction face) {}

  private record Lease(UUID worker, long until) {}

  private static final Map<ServerLevel, Map<UUID, Lease>> leases = new WeakHashMap<>();
  private final Lumberton worker;
  private Route active;
  private Route approaching;
  private BlockPos courtyardEntry;
  private UUID courtyardProject;
  private long nextCourtyardPlan;
  private Vec3 lastProgress;
  private long progressAt, retryAfter;
  private boolean ascending, dismount;

  public WorksiteAccess(Lumberton worker) {
    this.worker = worker;
  }

  private Route route(BlockPos destination) {
    if (!(worker.level() instanceof ServerLevel level) || worker.isGuard()) return null;
    for (BuildingProject project : WorldData.get(level).buildings.values()) {
      if (!project.ready
          || project.purpose != WorksitePurpose.LUMINA
          || !Objects.equals(project.owner, worker.owner)
          || worker.homeId == null
          || !worker.homeId.equals(project.home)) continue;
      SiteLayout layout = new SiteLayout(project, level);
      BlockPos exit = layout.feature("upper_dismount");
      BlockPos bottom = layout.feature("upper_hatch").atY(project.anchor.getY());
      boolean targetUp = project.contains(level, destination) && destination.getY() >= exit.getY();
      boolean inside = project.bounds(level).inflate(1).contains(worker.position());
      if (targetUp
          ? worker.getY() >= exit.getY() - .2
          : worker.getY() <= bottom.getY() + .2 || !inside) continue;
      if (!level.hasChunkAt(bottom)) continue;
      var state = level.getBlockState(bottom);
      if (!state.is(Blocks.LADDER)) continue;
      BlockPos ground = null;
      for (Direction side : Direction.Plane.HORIZONTAL) {
        BlockPos p = bottom.relative(side);
        if (level.hasChunkAt(p)
            && MiningRules.supported(level, p)
            && !level
                .getBlockCollisions(
                    worker,
                    worker.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(p)))
                .iterator()
                .hasNext()) {
          ground = p;
          break;
        }
      }
      if (ground == null) continue;
      Route route =
          new Route(
              project,
              bottom,
              ground,
              layout.feature("ground_entrance"),
              exit,
              state.getValue(LadderBlock.FACING));
      if (valid(route)) return route;
    }
    return null;
  }

  private boolean valid(Route route) {
    ServerLevel level = (ServerLevel) worker.level();
    if (!route.project.ready
        || !Objects.equals(route.project.owner, worker.owner)
        || !Objects.equals(route.project.home, worker.homeId)
        || worker.isGuard()) return false;
    for (int y = route.bottom.getY(); y <= route.exit.getY(); y++) {
      BlockPos p = route.bottom.atY(y);
      if (!level.hasChunkAt(p)) return false;
      var state = level.getBlockState(p);
      if (!state.is(Blocks.LADDER) || state.getValue(LadderBlock.FACING) != route.face)
        return false;
    }
    return level.hasChunkAt(route.exit) && level.hasChunkAt(route.ground);
  }

  public boolean canRoute(BlockPos destination) {
    return active != null || route(destination) != null;
  }

  /** True consumes this travel request while approaching or traversing the ladder. */
  public boolean travel(BlockPos destination) {
    if (active != null) return true;
    Route route = route(destination);
    if (route == null) { courtyardEntry = null; return false; }
    if (!route.project.id.equals(courtyardProject)) {
      courtyardProject = route.project.id;
      courtyardEntry = null;
    }
    boolean up =
        destination.getY() >= route.exit.getY()
            && route.project.contains((ServerLevel) worker.level(), destination);
    BlockPos approach = up ? route.ground : route.exit;
    if (up && courtyardEntry != null) {
      if (!WorkerMovement.walkGround(worker, courtyardEntry, "Entering workshop courtyard"))
        return true;
      courtyardEntry = null;
    }
    // The ladder is inside a concave stone wall. Route to the open ground entrance first
    // when the direct approach crosses that wall, rather than exhausting a bounded search
    // against its nearest exterior face on every retry.
    if (up
        && WorkerMovement.standingPoint(worker, route.entrance) != null
        && worker
            .level()
            .getBlockCollisions(
                worker,
                worker
                    .getBoundingBox()
                    // A dirt path is 1/16 lower than ordinary ground; its floor step is not a wall.
                    .deflate(0, .1, 0)
                    .expandTowards(Vec3.atBottomCenterOf(route.ground).subtract(worker.position())))
            .iterator()
            .hasNext()) {
      if (!WorkerMovement.walkGround(worker, route.entrance, "Approaching workshop entrance")) {
        if (worker.travelStalled(destination) && worker.level().getGameTime() >= nextCourtyardPlan) {
          nextCourtyardPlan = worker.level().getGameTime() + 40;
          courtyardEntry = findCourtyardEntry(route);
        }
        return true;
      }
    }
    if (worker.level().getGameTime() < retryAfter || !claim(route)) {
      waitClear(approach);
      return true;
    }
    approaching = route;
    Vec3 shaft = Vec3.atBottomCenterOf(route.bottom);
    boolean onLadder =
        worker.position().subtract(shaft).horizontalDistanceSqr() < .7
            && worker.getY() >= route.bottom.getY()
            && worker.getY() <= route.exit.getY();
    if (!onLadder && !WorkerMovement.walkGround(worker, approach, "Approaching workshop ladder")) {
      if (lastProgress == null || lastProgress.distanceToSqr(worker.position()) > .0625) {
        lastProgress = worker.position();
        progressAt = worker.level().getGameTime();
      } else if (worker.level().getGameTime() - progressAt > 100) {
        release();
        retryAfter = worker.level().getGameTime() + 40;
        worker.blocked(
            approach,
            "Workshop ladder approach blocked",
            "Clear the ladder landing and the path to it. The worker will retry after yielding to"
                + " other traffic.");
      }
      return true;
    }
    active = route;
    approaching = null;
    lastProgress = worker.position();
    progressAt = worker.level().getGameTime();
    ascending = up;
    dismount = false;
    worker.getNavigation().stop();
    ((WorkerMoveControl) worker.getMoveControl()).stop();
    return true;
  }

  private BlockPos findCourtyardEntry(Route route) {
    var template = route.project.template((ServerLevel) worker.level());
    // The authored paths crossing the courtyard boundary are its real entrances.
    // Choose the middle of a three-wide opening, then use ordinary bounded navigation.
    var entries = template.terrain.keySet().stream().filter(p -> {
      Direction along = p.getX() == 0 || p.getX() == template.size.getX() - 1
          ? Direction.SOUTH : p.getZ() == 0 || p.getZ() == template.size.getZ() - 1
              ? Direction.EAST : null;
      return along != null && template.terrain.get(p) == BuildingTemplate.Terrain.PATH
          && template.terrain.get(p.relative(along)) == BuildingTemplate.Terrain.PATH
          && template.terrain.get(p.relative(along.getOpposite())) == BuildingTemplate.Terrain.PATH;
    }).map(p -> template.world(route.project.anchor, route.project.front, p).above())
        .sorted(Comparator.comparingDouble(p -> worker.distanceToSqr(Vec3.atBottomCenterOf(p))))
        .toList();
    for (var entry : entries) {
      if (WorkerMovement.standingPoint(worker, entry) == null) continue;
      if (!WorldEvents.pathBudget()) return null;
      var path = worker.getNavigation().createPath(entry, 0);
      if (path != null && path.canReach()) return entry;
    }
    return null;
  }

  private void waitClear(BlockPos landing) {
    if (worker.position().distanceToSqr(Vec3.atBottomCenterOf(landing)) < 4) {
      for (Direction direction : Direction.Plane.HORIZONTAL) {
        BlockPos waiting = landing.relative(direction, 2);
        if (WorkerMovement.standingPoint(worker, waiting) != null) {
          WorkerMovement.walkGround(worker, waiting, "Waiting clear of workshop ladder");
          return;
        }
      }
    }
    worker.getNavigation().stop();
    ((WorkerMoveControl) worker.getMoveControl()).stop();
    worker.state("Waiting for workshop ladder");
  }

  private boolean claim(Route route) {
    ServerLevel level = (ServerLevel) worker.level();
    Map<UUID, Lease> map = leases.computeIfAbsent(level, l -> new HashMap<>());
    Lease prior = map.get(route.project.id);
    if (prior != null
        && !prior.worker.equals(worker.getUUID())
        && prior.until > level.getGameTime()
        && level.getEntity(prior.worker) instanceof Lumberton other
        && other.isAlive()
        && other.operating() > 0
        && (other.worksiteAccess.active != null || other.worksiteAccess.approaching != null))
      return false;
    map.put(route.project.id, new Lease(worker.getUUID(), level.getGameTime() + 100));
    return true;
  }

  public void release() {
    Route held = active != null ? active : approaching;
    if (held == null) return;
    if (worker.level() instanceof ServerLevel level) {
      Map<UUID, Lease> map = leases.get(level);
      if (map != null)
        map.computeIfPresent(
            held.project.id, (id, lease) -> lease.worker.equals(worker.getUUID()) ? null : lease);
    }
    active = null;
    approaching = null;
    lastProgress = null;
    worker.setDeltaMovement(Vec3.ZERO);
    worker.setNoGravity(false);
  }

  public void motionTick() {
    if (approaching != null && (!worker.isAlive() || worker.packing || worker.operating() == 0))
      release();
    if (active == null) return;
    if (!worker.isAlive() || worker.packing || worker.operating() == 0 || !valid(active)) {
      release();
      worker.state("Workshop ladder unavailable");
      return;
    }
    worker.getNavigation().stop();
    ((WorkerMoveControl) worker.getMoveControl()).stop();
    if (lastProgress == null || lastProgress.distanceToSqr(worker.position()) > .01) {
      lastProgress = worker.position();
      progressAt = worker.level().getGameTime();
    } else if (worker.level().getGameTime() - progressAt > 100) {
      BlockPos blocked = ascending ? active.exit : active.ground;
      release();
      retryAfter = worker.level().getGameTime() + 40;
      worker.blocked(
          blocked,
          "Workshop ladder passage blocked",
          "Clear the ladder and its landings. Traffic will retry automatically.");
      return;
    }
    if (!claim(active)) {
      worker.setDeltaMovement(Vec3.ZERO);
      return;
    }
    BlockPos exit = ascending ? active.exit : active.ground;
    Vec3 target =
        dismount
            ? Vec3.atBottomCenterOf(exit)
            : Vec3.atBottomCenterOf(active.bottom.atY(exit.getY()))
                .add(active.face.getStepX() * .12, 0, active.face.getStepZ() * .12);
    Vec3 delta = target.subtract(worker.position());
    if (delta.lengthSqr() < .0016) {
      if (dismount) release();
      else dismount = true;
      return;
    }
    ServerLevel level = (ServerLevel) worker.level();
    if (dismount
        && (!level.noCollision(worker, worker.getDimensions(Pose.STANDING).makeBoundingBox(target))
            || level
                .getBlockState(exit.below())
                .getCollisionShape(level, exit.below())
                .isEmpty())) {
      worker.setDeltaMovement(Vec3.ZERO);
      worker.state("Workshop ladder exit blocked");
      return;
    }
    worker.setNoGravity(true);
    worker.fallDistance = 0;
    double dy =
        dismount || delta.horizontalDistanceSqr() < .01
            ? Math.max(-.14, Math.min(.14, delta.y))
            : 0;
    worker.setDeltaMovement(delta.x * .25, dy, delta.z * .25);
    worker.state(ascending ? "Climbing to workshop" : "Climbing to courtyard");
  }

  public boolean travelControlled() {
    if (active == null || worker.level().isClientSide) return false;
    worker.move(MoverType.SELF, worker.getDeltaMovement());
    worker.setDeltaMovement(Vec3.ZERO);
    worker.fallDistance = 0;
    return true;
  }
}
