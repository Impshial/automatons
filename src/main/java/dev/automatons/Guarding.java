package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;

/** Protection is independent of the production assignment and its six-place roster. */
public final class Guarding {
  private final Lumberton worker;
  public final GuardRecovery recovery;
  private long serviceUntil, nextService, nextThreatScan;
  private BlockPos patrolProgress;
  private long patrolMovedAt;
  public UUID site;
  public BlockPos sitePos;
  public boolean circuit = true;
  public int progress;
  private boolean initialized;
  private UUID helpTarget, helpCaller, helpOwner, helpHome;
  private long helpUntil;

  private boolean availableForHelp() {
    return worker.isGuard()
        && worker.isAlive()
        && worker.authorized
        && !worker.packing
        && !worker.isNoAi()
        && !worker.towerVisit.active
        && !worker.emergency.recovering
        && worker.operating() > WorkerEnergy.LOW;
  }

  private static boolean safeHelpTarget(Lumberton guard, Mob attacker) {
    return attacker.isAlive()
        && !attacker.isRemoved()
        && !(attacker instanceof Lumberton)
        && !guard.isAlliedTo(attacker)
        && !Threats.ignoresPhantom(guard, attacker)
        && !(attacker instanceof net.minecraft.world.entity.animal.Animal animal
            && AnimalTasks.managed(animal))
        && !(attacker instanceof TamableAnimal tame && tame.isTame());
  }

  /** Damage-driven Network call: loaded guards only, no chunk loading or settlement scans. */
  public void attacked(Mob attacker) {
    if (worker.isGuard() && worker.isAlive() && attacker.isAlive()
        && !(attacker instanceof Lumberton) && !worker.isAlliedTo(attacker))
      worker.combat.retarget(attacker);
    if (worker.owner == null
        || worker.homeId == null
        || !(worker.level() instanceof ServerLevel level)
        || !safeHelpTarget(worker, attacker)) return;
    for (UUID id : Ledger.get(level.getServer()).workers.keySet()) {
      if (!(level.getEntity(id) instanceof Lumberton guard)
          || guard == worker
          || !Objects.equals(guard.owner, worker.owner)
          || !Objects.equals(guard.homeId, worker.homeId)
          || !guard.guarding.availableForHelp()
          || !safeHelpTarget(guard, attacker)) continue;
      Guarding help = guard.guarding;
      if (Objects.equals(help.helpTarget, attacker.getUUID())) {
        help.helpUntil = level.getGameTime() + 1200;
        continue;
      }
      if (guard.combat.busy()
          || guard.getTarget() != null && guard.getTarget().isAlive()
          || help.helpTarget != null && help.helpUntil > level.getGameTime()) continue;
      help.helpTarget = attacker.getUUID();
      help.helpCaller = worker.getUUID();
      help.helpOwner = worker.owner;
      help.helpHome = worker.homeId;
      help.helpUntil = level.getGameTime() + 1200;
      guard.resetWorkPath();
      guard.state("Responding to help request from " + worker.getName().getString());
    }
  }

  boolean calledToDefend(Mob target) {
    return Objects.equals(helpTarget, target.getUUID())
        && worker.level().getGameTime() < helpUntil
        && Objects.equals(helpOwner, worker.owner) && Objects.equals(helpHome, worker.homeId)
        && safeHelpTarget(worker, target);
  }

  public boolean responding() {
    return helpTarget != null;
  }

  private void clearHelp() {
    helpTarget = helpCaller = helpOwner = helpHome = null;
    helpUntil = 0;
  }

  public boolean respond() {
    if (helpTarget == null) return false;
    ServerLevel level = (ServerLevel) worker.level();
    var target = level.getEntity(helpTarget);
    var caller = level.getEntity(helpCaller);
    if (!availableForHelp()
        || level.getGameTime() >= helpUntil
        || !Objects.equals(helpOwner, worker.owner)
        || !Objects.equals(helpHome, worker.homeId)
        || !(target instanceof Mob attacker)
        || !safeHelpTarget(worker, attacker)
        || !worker.combat.canEngage(attacker)
        || !(Threats.guardTarget(worker, attacker)
            || caller instanceof Lumberton automaton && Threats.guardTarget(automaton, attacker))) {
      clearHelp();
      return false;
    }
    worker.mourningPose(false);
    worker.combat.fight(
        (Mob) target, "Responding to help request - defending against " + target.getName().getString());
    return true;
  }

  private long nextRoute;
  private List<BlockPos> route = List.of();
  private List<UUID> peers = List.of();
  private boolean recalledRoute;
  private long restrictionsAt = -1;
  private final Map<BlockPos, Boolean> indoors = new HashMap<>();
  private final List<AABB> exclusions = new ArrayList<>();

  public Guarding(Lumberton worker) {
    this.worker = worker;
    recovery = new GuardRecovery(worker);
  }

  public Station assigned() {
    if (site == null || sitePos == null || !worker.level().hasChunkAt(sitePos)) return null;
    return worker.level().getBlockEntity(sitePos) instanceof Station station
            && station.identity.equals(site)
            && Objects.equals(worker.owner, station.owner)
            && Objects.equals(worker.homeId, station.logisticsHome)
        ? station
        : null;
  }

  public String protect(Station station) {
    if (!worker.isGuard()) return "Only a Guardington can take a protection assignment";
    if (!station.isTotem()
        || worker.owner == null
        || !worker.owner.equals(station.owner)
        || station.logisticsHome != null && !station.logisticsHome.equals(worker.homeId))
      return "Choose a totem in your own network";
    if (station.purpose == WorksitePurpose.BRIDGE) return "Bridges do not accept guard assignments";
    clear();
    site = station.identity;
    sitePos = station.getBlockPos();
    circuit = false;
    station.guards.add(worker.getUUID());
    station.logisticsHome = worker.homeId;
    station.changed();
    worker.authorized = true;
    WorkerIdentity.update(worker, "Deployed");
    return "Protection assigned";
  }

  public void clear() {
    Station previous = assigned();
    if (previous != null) {
      previous.guards.remove(worker.getUUID());
      previous.changed();
    }
    clearHelp();
    site = null;
    sitePos = null;
    circuit = true;
    nextRoute = 0;
    initialized = false;
    route = List.of();
  }

  public void mode(boolean circuit) {
    this.circuit = circuit;
    nextRoute = 0;
    initialized = false;
    WorkerIdentity.update(worker, "Deployed");
  }

  public CompoundTag save() {
    CompoundTag n = new CompoundTag();
    if (site != null) n.putUUID("Site", site);
    if (sitePos != null) n.putLong("Position", sitePos.asLong());
    if (helpTarget != null) {
      n.putUUID("HelpTarget", helpTarget);
      n.putUUID("HelpCaller", helpCaller);
      n.putUUID("HelpOwner", helpOwner);
      n.putUUID("HelpHome", helpHome);
      n.putLong("HelpUntil", helpUntil);
    }
    n.putBoolean("Circuit", circuit);
    n.putInt("Progress", progress);
    n.putBoolean("Initialized", initialized);
    return n;
  }

  public void load(CompoundTag n) {
    clearHelp();
    if (n.hasUUID("HelpTarget")
        && n.hasUUID("HelpCaller")
        && n.hasUUID("HelpOwner")
        && n.hasUUID("HelpHome")) {
      helpTarget = n.getUUID("HelpTarget");
      helpCaller = n.getUUID("HelpCaller");
      helpOwner = n.getUUID("HelpOwner");
      helpHome = n.getUUID("HelpHome");
      helpUntil = n.getLong("HelpUntil");
    }
    site = n.hasUUID("Site") ? n.getUUID("Site") : null;
    sitePos = n.contains("Position") ? BlockPos.of(n.getLong("Position")) : null;
    circuit = !n.contains("Circuit") || n.getBoolean("Circuit");
    progress = Math.max(0, n.getInt("Progress"));
    initialized = n.getBoolean("Initialized");
    nextRoute = 0;
    route = List.of();
    peers = List.of();
  }

  private List<BuildingProject> sites() {
    return WorldData.get((ServerLevel) worker.level()).buildings.values().stream()
        .filter(p -> Objects.equals(p.owner, worker.owner) && Objects.equals(p.home, worker.homeId))
        .sorted(Comparator.comparing(p -> p.totem))
        .toList();
  }

  public Station rechargePoint() {
    Station assigned = assigned();
    if (!circuit && assigned != null) return assigned;
    for (BuildingProject project :
        sites().stream()
            .sorted(
                Comparator.comparingDouble(p -> worker.distanceToSqr(Vec3.atCenterOf(p.anchor))))
            .toList())
      if (worker.level().hasChunkAt(project.anchor)
          && worker.level().getBlockEntity(project.anchor) instanceof Station station
          && worker.canReach(project.entrance((ServerLevel) worker.level()))) return station;
    return null;
  }

  public boolean surfaceSafe(BlockPos pos) {
    ServerLevel level = (ServerLevel) worker.level();
    if (!level.hasChunkAt(pos)
        || !MiningRules.supported(level, pos)
        || forbidden(pos)
        || level
            .getBlockCollisions(
                worker,
                worker.getDimensions(Pose.STANDING).makeBoundingBox(Vec3.atBottomCenterOf(pos)))
            .iterator()
            .hasNext()) return false;
    return true;
  }

  public boolean forbidden(BlockPos pos) {
    if (QuarryAccess.forbiddenFeet(worker, pos)) return true;
    if (!(worker.level() instanceof ServerLevel level) || !level.hasChunkAt(pos)) return true;
    if (level.getBlockState(pos).getBlock() instanceof net.minecraft.world.level.block.DoorBlock
        || level.getBlockState(pos.above()).getBlock()
            instanceof net.minecraft.world.level.block.DoorBlock) return true;
    if (WorldData.get(level).farmProtected(pos)) return true;
    if (level.getGameTime() >= restrictionsAt) {
      restrictionsAt = level.getGameTime() + 100;
      exclusions.clear();
      indoors.clear();
      for (BuildingProject project : WorldData.get(level).buildings.values()) {
        SiteLayout layout = new SiteLayout(project, level);
        if (project.purpose == WorksitePurpose.RANCH) exclusions.add(layout.pen());
      }
    }
    return exclusions.stream().anyMatch(b -> b.contains(Vec3.atCenterOf(pos)))
        || !worker.towerVisit.permits(pos)
            && indoors.computeIfAbsent(pos.immutable(), p -> ShelterFinder.enclosed(worker, p));
  }

  private void addSurface(List<BlockPos> points, int x, int z, int baseline) {
    ServerLevel level = (ServerLevel) worker.level();
    if (!level.hasChunkAt(new BlockPos(x, baseline, z))) return;
    int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
    BlockPos feet = new BlockPos(x, y, z);
    if (Math.abs(y - baseline) <= 4 && surfaceSafe(feet) && !points.contains(feet))
      points.add(feet);
  }

  private void ring(List<BlockPos> points, BlockPos center, int radius) {
    for (int i = 0; i < 8; i++) {
      double a = i * Math.PI / 4;
      addSurface(
          points,
          center.getX() + (int) Math.round(Math.cos(a) * radius),
          center.getZ() + (int) Math.round(Math.sin(a) * radius),
          center.getY());
    }
  }

  /** Self-defense precedes shelter, healing, equipment collection, recall and work assignment. */
  public boolean retaliate() {
    if (worker.owner == null
        || worker.operating() <= WorkerEnergy.LOW
        || !(worker.getLastHurtByMob() instanceof Mob attacker)
        || attacker instanceof Lumberton
        || worker.isAlliedTo(attacker)
        || !attacker.isAlive()
        || worker.tickCount - worker.getLastHurtByMobTimestamp() > 200
        || worker.distanceToSqr(attacker) > 24 * 24
        || !worker.combat.canEngage(attacker)) return false;
    worker.mourningPose(false);
    worker.combat.fight(attacker, "Fighting back against " + attacker.getName().getString());
    return true;
  }

  public boolean engage(boolean recalled) {
    if (!availableForHelp()) return false;
    Station assigned = assigned();
    Mob threat = worker.combat.guardTarget();
    if (threat == null) {
      long now = worker.level().getGameTime();
      if (now < nextThreatScan) return false;
      // Spread routine acquisition across ticks; damage and Help bypass this scan.
      nextThreatScan = now + 10 - Math.floorMod(now - worker.getId(), 10);
      threat = worker.threats.nearest(24);
    }
    if (threat == null
        || recalled && (worker.home == null || threat.blockPosition().distSqr(worker.home) > 100)
        || !recalled
            && !circuit
            && assigned != null
            && threat.blockPosition().distSqr(assigned.getBlockPos())
                > Math.pow(assigned.workRange() + 4, 2)) return false;
    worker.combat.fight(threat, "Defending against " + threat.getName().getString());
    return true;
  }

  public void tick(boolean recalled) {
    ServerLevel level = (ServerLevel) worker.level();
    Station assigned = assigned();
    if (site != null && sitePos != null && level.hasChunkAt(sitePos) && assigned == null) clear();
    if (recalled && worker.home == null) {
      worker.state("Home missing");
      return;
    }
    if (engage(recalled)) return;
    // Optional equipment never monopolizes a patrol indefinitely.
    if (!recalled && level.getGameTime() >= nextService) {
      if (serviceUntil == 0) serviceUntil = level.getGameTime() + 160;
      if (level.getGameTime() >= serviceUntil) {
        nextService = level.getGameTime() + 600;
        serviceUntil = 0;
        worker.resetWorkPath();
      } else {
        Station supplies = rechargePoint();
        if (supplies != null) {
          if (!has(SwordItem.class)
              && WorkSupplies.equipment(worker, supplies, s -> s.getItem() instanceof SwordItem))
            return;
          if (!has(BowItem.class)
              && WorkSupplies.equipment(worker, supplies, s -> s.getItem() instanceof BowItem))
            return;
          if (has(BowItem.class)
              && worker.combat.arrowSlot() < 0
              && WorkSupplies.take(worker, supplies, Items.ARROW, 32)) return;
          if (WorkSupplies.deposit(
              worker, supplies, Map.of(Items.ARROW, 32, Luminall.BOTTLE.get(), 1))) return;
        }
        serviceUntil = 0;
        nextService = level.getGameTime() + 200;
      }
    }
    if (level.getGameTime() >= nextRoute || recalledRoute != recalled) {
      nextRoute = level.getGameTime() + 200;
      recalledRoute = recalled;
      List<BlockPos> updated = new ArrayList<>();
      if (recalled) ring(updated, worker.home, 8);
      else if (!circuit && assigned != null)
        ring(updated, assigned.getBlockPos(), assigned.workRange());
      else
        for (BuildingProject project : sites()) {
          AABB bounds = project.bounds(level);
          for (int[] corner :
              new int[][] {
                {(int) bounds.minX - 2, (int) bounds.minZ - 2},
                {(int) bounds.maxX + 1, (int) bounds.minZ - 2},
                {(int) bounds.maxX + 1, (int) bounds.maxZ + 1},
                {(int) bounds.minX - 2, (int) bounds.maxZ + 1}
              }) addSurface(updated, corner[0], corner[1], project.anchor.getY());
        }
      if (updated.isEmpty() && worker.home != null)
        for (int radius : new int[] {8, 14, 20, 28}) {
          ring(updated, worker.home, radius);
          if (!updated.isEmpty()) break;
        }
      List<UUID> roster =
          Ledger.get(level.getServer()).workers.keySet().stream()
              .filter(
                  id ->
                      level.getEntity(id) instanceof Lumberton guard
                          && guard.isAlive()
                          && guard.isGuard()
                          && Objects.equals(guard.owner, worker.owner)
                          && Objects.equals(guard.homeId, worker.homeId)
                          && (recalled
                              || guard.guarding.circuit == circuit
                                  && (circuit || Objects.equals(guard.guarding.site, site))))
              .sorted()
              .toList();
      if (!initialized || !peers.isEmpty() && !roster.equals(peers)) {
        int index = Math.max(0, roster.indexOf(worker.getUUID()));
        progress = updated.isEmpty() ? 0 : index * updated.size() / Math.max(1, roster.size());
        initialized = true;
      }
      peers = roster;
      route = List.copyOf(updated);
    }
    if (route.isEmpty()) {
      BlockPos fallback = assigned != null ? assigned.getBlockPos() : worker.home;
      if (fallback != null) {
        worker.getNavigation().stop();
        worker.state("Standing guard outside - no clear patrol route");
      } else worker.state("No patrol destination â€” bind a home pedestal");
      return;
    }
    progress = Math.floorMod(progress, route.size());
    if (patrolProgress == null || patrolProgress.distSqr(worker.blockPosition()) > 1) {
      patrolProgress = worker.blockPosition();
      patrolMovedAt = level.getGameTime();
    } else if (level.getGameTime() - patrolMovedAt >= 200) {
      // A protected wall or unreachable waypoint must not freeze the entire circuit.
      progress = (progress + 1) % route.size();
      patrolMovedAt = level.getGameTime();
      worker.resetWorkPath();
    }
    if (WorkerMovement.walk(
        worker,
        route.get(progress),
        recalled
            ? "Guarding recalled workers"
            : circuit ? "Patrolling network" : "Patrolling assigned totem"))
      progress = (progress + 1) % route.size();
  }

  private boolean has(Class<?> type) {
    for (int i = 0; i < worker.tools.getSlots(); i++)
      if (type.isInstance(worker.tools.getStackInSlot(i).getItem())) return true;
    return false;
  }
}
