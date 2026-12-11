package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Remove abandoned reservation records, never the blocks or contents left at a worksite. */
@Mod.EventBusSubscriber(modid = Automatons.ID)
public final class WorksiteCleanup {
  @SubscribeEvent
  public static void tick(TickEvent.LevelTickEvent event) {
    if (event.phase == TickEvent.Phase.END
        && event.level instanceof ServerLevel level
        && level.getGameTime() % 100 == 0) scan(level);
  }

  /** False means unknown/unloaded as well as present: neither is permission to erase a site. */
  static boolean missing(ServerLevel level, BlockPos anchor, UUID identity) {
    if (anchor == null
        || level.getChunkSource().getChunkNow(anchor.getX() >> 4, anchor.getZ() >> 4) == null)
      return false;
    if (!level.getBlockState(anchor).is(Automatons.TOTEM.get())) return true;
    // A block entity may still be initializing. Wait for a later pass in that case.
    return level.getBlockEntity(anchor) instanceof Station station
        && identity != null
        && !identity.equals(station.identity);
  }

  public static void scan(ServerLevel level) {
    WorldData data = WorldData.get(level);
    for (BuildingProject project : new ArrayList<>(data.buildings.values())) {
      if (project.purpose == WorksitePurpose.PEDESTAL_HALL) continue;
      if (missing(level, project.anchor, project.totem)) removeSite(level, project.totem, null);
      else finishBridge(level, project);
    }
    for (MinePlan mine : new ArrayList<>(data.mines.values())) {
      if (mine.sourceAnchor == null) migrateQuarry(level, mine);
      if (missing(level, mine.sourceAnchor, mine.sourceTotem)) {
        data.mines.remove(mine.id);
        if (mine.sourceTotem != null) removeSite(level, mine.sourceTotem, null);
        data.setDirty();
      }
    }
  }

  /** Old quarry journals stored the shaft and rotation, but omitted their owning Totem. */
  private static void migrateQuarry(ServerLevel level, MinePlan mine) {
    if (mine.quarry == null || mine.entrance == null) return;
    // Both shipped quarry layouts share the shaft/anchor transform. Verify the whole excavation
    // rectangle before inferring an anchor so legacy/custom shapes cannot be misidentified.
    BuildingProject shape = new BuildingProject();
    shape.anchor = BlockPos.ZERO;
    shape.front = mine.forward;
    shape.purpose = WorksitePurpose.QUARRY;
    shape.anchor = mine.entrance.subtract(new SiteLayout(shape, level).shaft());
    QuarryPlan expected = QuarryPlan.create(level, shape);
    if (!expected.minimum.equals(mine.quarry.minimum)
        || !expected.maximum.equals(mine.quarry.maximum)) return;
    mine.sourceAnchor = shape.anchor;
    if (level.getChunkSource().getChunkNow(shape.anchor.getX() >> 4, shape.anchor.getZ() >> 4)
            != null
        && level.getBlockEntity(shape.anchor) instanceof Station station
        && station.mine != null
        && station.mine.id.equals(mine.id)) mine.sourceTotem = station.identity;
    WorldData.get(level).setDirty();
  }

  static void bindMine(Station station) {
    if (station.mine == null) return;
    station.mine.sourceTotem = station.identity;
    station.mine.sourceAnchor = station.getBlockPos();
  }

  /** Construction supplies are recovered first; the finished bridge is ordinary terrain. */
  static void finishBridge(ServerLevel level, BuildingProject project) {
    if (project.purpose != WorksitePurpose.BRIDGE || !project.ready
        || project.supplies.chest != null || !level.hasChunkAt(project.anchor)) return;
    if (level.getBlockEntity(project.anchor) instanceof Station station
        && station.identity.equals(project.totem)) level.removeBlock(project.anchor, false);
    else removeSite(level, project.totem, null);
  }

  public static void removeSite(ServerLevel level, UUID identity, MinePlan knownMine) {
    WorldData data = WorldData.get(level);
    data.siteLinks.remove(identity);
    BuildingProject project = data.buildings.remove(identity);
    if (project != null) {
      PatientBed.housing(level,project,false);
      if (project.purpose == WorksitePurpose.BRIDGE) {
        var paths = TownPaths.get(level);
        paths.corridors.remove(project.id);
        paths.routes.values().removeIf(route -> project.id.equals(route.building));
        paths.index();
        paths.setDirty();
        RepairRequests.get(level).forget(project.id);
      }
      // Releasing a cleanup journal does not fell its remaining tree or consume its cargo.
      data.release(project.id);
      project.supplies.abandon(level);
      for (Lumberton builder : project.loadedBuilders(level)) {
        builder.building.release();
        builder.getNavigation().stop();
        ((WorkerMoveControl) builder.getMoveControl()).stop();
      }
    }
    if (knownMine != null) data.mines.remove(knownMine.id);
    data.mines.values().removeIf(mine -> identity.equals(mine.sourceTotem));
    data.farms.remove(identity);
    data.logistics.values().forEach(network -> network.removeSite(identity));
    var ledger = Ledger.get(level.getServer());
    for (var entry : new ArrayList<>(ledger.workers.entrySet()))
      if (entry.getValue().hasUUID("TotemId")
          && identity.equals(entry.getValue().getUUID("TotemId")))
        WorkerIdentity.unbind(level, entry.getKey(), identity);
    data.setDirty();
  }
}
