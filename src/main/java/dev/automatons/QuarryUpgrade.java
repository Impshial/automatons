package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 0.17.0-only discovery; saved unfinished work may resume without rediscovery or another recall.
 */
@Mod.EventBusSubscriber(modid = Automatons.ID)
public final class QuarryUpgrade {
  @SubscribeEvent
  public static void start(ServerStartedEvent event) {
    String version =
        net.minecraftforge.fml.ModList.get()
            .getModContainerById(Automatons.ID)
            .orElseThrow()
            .getModInfo()
            .getVersion()
            .toString();
    if (!version.equals("0.17.0")) return;
    schedule(event.getServer());
  }

  static void schedule(net.minecraft.server.MinecraftServer server) {
    Ledger ledger = Ledger.get(server);
    if (ledger.quarryUpgrade0170) return;
    ledger.quarryUpgrade0170 = true;
    Set<UUID> sites = new HashSet<>();
    for (ServerLevel level : server.getAllLevels()) {
      WorldData data = WorldData.get(level);
      for (BuildingProject p : data.buildings.values()) {
        if (p.purpose != WorksitePurpose.QUARRY || !p.ready || p.elevatorId == null) continue;
        p.elevatorUpgrade = true;
        p.reason = "Waiting for Builder elevator upgrade";
        sites.add(p.totem);
        if (level.hasChunkAt(p.anchor) && level.getBlockEntity(p.anchor) instanceof Station s)
          ledger.quarryRecall0170.addAll(s.workers);
      }
      data.setDirty();
    }
    ledger.workers.forEach(
        (id, n) -> {
          if (n.hasUUID("TotemId") && sites.contains(n.getUUID("TotemId")))
            ledger.quarryRecall0170.add(id);
        });
    ledger.setDirty();
  }

  /** Called before ordinary quarry movement. No items, assignments or energy are changed. */
  public static boolean recall(Lumberton worker) {
    if (!(worker.level() instanceof ServerLevel level) || worker.job() != WorkerJob.QUARRYTON)
      return false;
    Ledger ledger = Ledger.get(level.getServer());
    if (!ledger.quarryRecall0170.contains(worker.getUUID())) return false;
    WorldData.Home home = WorldData.get(level).homes.get(worker.homeId);
    if (home == null || !home.exists() || !level.hasChunkAt(home.pos())) {
      worker.getNavigation().stop();
      worker.state("Elevator upgrade: waiting for home Pedestal");
      return true;
    }
    for (BlockPos p :
        BlockPos.betweenClosed(home.pos().offset(-3, -1, -3), home.pos().offset(3, 2, 3))) {
      if (!MiningRules.supported(level, p)
          || !level.noCollision(
              worker,
              worker.getDimensions(worker.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(p))))
        continue;
      worker.stopRiding();
      worker.mining.cancelTravel();
      worker.elevatorExit = null;
      worker.resetWorkPath();
      worker.getNavigation().stop();
      worker.teleportTo(p.getX() + .5, p.getY(), p.getZ() + .5);
      worker.setDeltaMovement(Vec3.ZERO);
      worker.fallDistance = 0;
      ledger.quarryRecall0170.remove(worker.getUUID());
      ledger.setDirty();
      worker.state("Returned home for elevator upgrade");
      return true;
    }
    worker.state("Elevator upgrade: clear space beside home Pedestal");
    return true;
  }

  public static int gatesNeeded(ServerLevel level, BuildingProject p) {
    if (!p.elevatorUpgrade) return 0;
    if (level.getEntity(p.elevatorId) instanceof QuarryElevator lift && lift.gatesInstalled())
      return 0;
    return (int)
        new QuarryElevatorLayout(p, level)
            .gates.stream()
                .filter(
                    at ->
                        !level.hasChunkAt(at) || !level.getBlockState(at).is(Blocks.OAK_FENCE_GATE))
                .count();
  }

  static void tick(Lumberton worker, Station supply, Station destination, BuildingProject p) {
    ServerLevel level = (ServerLevel) worker.level();
    QuarryElevator lift = QuarryElevator.get(destination);
    if (lift == null) {
      worker.state("Elevator upgrade: platform unloaded");
      return;
    }
    if (!WorkSupplies.tool(worker, supply)) {
      worker.state("Elevator upgrade: needs Hammer");
      return;
    }
    int needed = gatesNeeded(level, p);
    if (worker.mining.carried(Items.OAK_FENCE_GATE) < needed) {
      if (!WorkSupplies.take(worker, supply, Items.OAK_FENCE_GATE, needed))
        worker.state("Elevator upgrade: needs " + needed + " Oak Fence Gates in Builder storage");
      return;
    }
    // Ordinary building access stays outside the fenced pit. Work is performed from storage.
    BlockPos access = p.chests(level).stream().filter(worker::canReach).findFirst().orElse(null);
    if (access == null) {
      worker.state("Elevator upgrade: building storage inaccessible");
      return;
    }
    if (!worker.travelTo(access, "Travelling to elevator upgrade", "Upgrading quarry elevator"))
      return;
    if (!lift.parkForUpgrade()) {
      worker.state("Elevator upgrade: clear platform and shaft");
      return;
    }
    if (!p.actionReady(worker)) return;
    QuarryElevatorLayout layout = new QuarryElevatorLayout(p, level);
    if (!lift.gatesInstalled()) {
      for (BlockPos gate : layout.gates) {
        if (level.getBlockState(gate).is(Blocks.OAK_FENCE_GATE)) continue;
        if (!level.getBlockState(gate).isAir() || !p.workAllowed(level, gate)) {
          worker.state("Elevator upgrade: gate placement blocked");
          return;
        }
        var state =
            Blocks.OAK_FENCE_GATE
                .defaultBlockState()
                .setValue(FenceGateBlock.FACING, layout.facing);
        if (!MiningRules.place(worker, gate, state)) {
          worker.state("Elevator upgrade: gate placement denied");
          return;
        }
        BuildingProject.consume(worker, Items.OAK_FENCE_GATE, 1);
        worker.wear(1);
        p.worked(worker);
        destination.changed();
        return;
      }
      if (!lift.installGates()) {
        worker.state("Elevator upgrade: waiting for gate handoff");
        return;
      }
    }
    if (destination.mine != null && destination.mine.quarry != null) {
      QuarryPlan quarry = destination.mine.quarry;
      int floor = layout.lowerFloor(level, quarry);
      if (floor == Integer.MIN_VALUE) {
        worker.state("Elevator upgrade: clear both lower approaches to one floor level");
        return;
      }
      for (int y = layout.top - 1; y >= floor; y--)
        for (BlockPos column : layout.floor) {
          BlockPos cell = column.atY(y);
          if (!level.hasChunkAt(cell)) {
            worker.state("Elevator upgrade: excavation unloaded");
            return;
          }
          if (!level.getFluidState(cell).isEmpty()) {
            worker.state("Elevator upgrade: remove fluid from shaft");
            return;
          }
          var state = level.getBlockState(cell);
          if (state.isAir()) continue;
          // Same Builder permission, loot, durability and cargo handling as ordinary terrain
          // clearing.
          p.clearObstacle(worker, cell, state);
          destination.changed();
          return;
        }
      quarry.elevatorDepth = layout.top - floor;
    }
    p.elevatorUpgrade = false;
    p.blueprintVersion = 11;
    p.reason = p.purpose.label + " ready";
    p.release(worker.getUUID());
    destination.changed();
    WorldData.get(level).setDirty();
  }
}
