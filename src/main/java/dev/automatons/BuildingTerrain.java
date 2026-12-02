package dev.automatons;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** Terrain is paid soil placement followed by physical, idempotent Hammer work. */
public final class BuildingTerrain {
  private BuildingTerrain() {}

  public static boolean soil(BlockState state) {
    return state.is(Blocks.DIRT) || state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.DIRT_PATH);
  }

  public static boolean finished(BlockState state, BuildingTemplate.Terrain role) {
    return switch (role) {
      case GRASS -> state.is(Blocks.GRASS_BLOCK);
      case PATH -> state.is(Blocks.DIRT_PATH);
      case SUPPORT -> soil(state);
    };
  }

  public static int remaining(
      BuildingProject project, ServerLevel level, BuildingTemplate.Terrain role) {
    if (project.ready) return 0;
    int count = 0;
    var template = project.template(level);
    for (var entry : template.terrain.entrySet()) {
      BlockPos pos = template.world(project.anchor, project.front, entry.getKey());
      if (entry.getValue() == role
          && (!level.hasChunkAt(pos) || !finished(level.getBlockState(pos), role))) count++;
    }
    return count;
  }

  public static boolean prepare(BuildingProject project, Lumberton worker, Station station) {
    ServerLevel level = (ServerLevel) worker.level();
    var template = project.template(level);
    for (var entry : template.terrain.entrySet()) {
      BlockPos pos = template.world(project.anchor, project.front, entry.getKey());
      if (!level.hasChunkAt(pos) || !level.hasChunkAt(pos.above())) {
        worker.state("Waiting for terrain chunks");
        return false;
      }
      BlockState before = level.getBlockState(pos);
      if (finished(before, entry.getValue())) continue;
      if (!project.workAllowed(level, pos)
          || before.hasBlockEntity()
          || !before.getFluidState().isEmpty()
          || !soil(before) && !before.isAir() && !Construction.naturalObstacle(before)) {
        project.blocked(
            worker,
            pos,
            "Terrain preparation blocked",
            "Move this obstruction or allow construction here. Only reusable soil can become grass"
                + " or a path; containers, structures and fluids are preserved.");
        return false;
      }
      if (!project.approachWork(worker, pos, "Preparing construction ground")
          || !project.actionReady(worker)) return false;
      if (!project.claim(worker)
          || !project.validate(worker, station)
          || !Inventories.tool(WorkerJob.BUILDINGTON, worker.activeTool())) return false;
      // Recheck at commit time; ground can change while they walk to the cell.
      if (level.getBlockState(pos) != before || !project.workAllowed(level, pos)) return false;
      if (!soil(before) && !before.isAir()) {
        project.clearObstacle(worker, pos, before);
        return false;
      }
      if (before.isAir() && worker.mining.carried(Items.DIRT) == 0) {
        if (!project.restock(
            worker,
            station,
            Items.DIRT,
            Math.min(64, project.remaining(level).getOrDefault(Items.DIRT, 1))))
          worker.state("Waiting for materials: Dirt (terrain fill)");
        return false;
      }
      BlockState target =
          before.isAir()
              ? Blocks.DIRT.defaultBlockState()
              : entry.getValue() == BuildingTemplate.Terrain.PATH
                  ? Blocks.DIRT_PATH.defaultBlockState()
                  : Blocks.GRASS_BLOCK.defaultBlockState();
      if (MiningRules.breakPermission(worker, pos, before) < 0
          || !MiningRules.place(worker, pos, target)) {
        project.blocked(
            worker,
            pos,
            "Terrain work cannot proceed",
            "Clear occupied headroom and check building permissions. The Hammer will retry this"
                + " ground cell without consuming dirt or durability until the action succeeds.");
        return false;
      }
      if (before.isAir()) BuildingProject.consume(worker, Items.DIRT, 1);
      worker.wear(1);
      worker.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
      project.worked(worker);
      if (finished(target, entry.getValue())) project.completed.add(pos.asLong());
      WorldData.get(level).setDirty();
      worker.state(
          before.isAir()
              ? "Filling missing ground with dirt"
              : entry.getValue() == BuildingTemplate.Terrain.PATH
                  ? "Shaping dirt path with Hammer"
                  : "Growing garden grass with Hammer");
      return false;
    }
    return true;
  }
}
