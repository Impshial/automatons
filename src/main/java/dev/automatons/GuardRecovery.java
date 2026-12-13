package dev.automatons;

import dev.luminancy.SourceReserves;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;

/** Local recovery for a guard's full body, without teleporting or destroying structures. */
public final class GuardRecovery {
  private final Lumberton worker;
  private Vec3 progress;
  private long movedAt, nextAttempt, detourUntil;

  public GuardRecovery(Lumberton worker) { this.worker = worker; }

  public boolean tick(BlockPos destination) {
    if (!(worker.level() instanceof ServerLevel level) || worker.owner == null) return false;
    long now = level.getGameTime();
    if (progress == null || worker.position().distanceToSqr(progress) > .25) {
      progress = worker.position();
      movedAt = now;
    }
    if (now < detourUntil && !worker.getNavigation().isDone()) return true;
    if (now - movedAt < 40 || now < nextAttempt) return false;
    nextAttempt = now + 20;
    Vec3 toward = Vec3.atBottomCenterOf(destination).subtract(worker.position()).multiply(1, 0, 1);
    var path = worker.getNavigation().getPath();
    if (path != null && !path.isDone()) {
      Vec3 step = path.getNextEntityPos(worker).subtract(worker.position()).multiply(1, 0, 1);
      if (step.lengthSqr() > .04) toward = step;
    }
    if (toward.lengthSqr() < .01) toward = new Vec3(1, 0, 0);
    toward = toward.normalize();
    // Clear only a body-width corridor, one nearby block per attempt. Never dig out the floor.
    AABB corridor = worker.getBoundingBox().deflate(.02)
        .expandTowards(toward.x * 1.25, 0, toward.z * 1.25);
    List<BlockPos> blockers = BlockPos.betweenClosedStream(corridor)
        .map(BlockPos::immutable)
        .filter(p -> level.hasChunkAt(p) && p.getY() + .001 >= worker.getY()
            && level.getBlockState(p).getCollisionShape(level, p).toAabbs().stream()
                .anyMatch(box -> box.move(p).intersects(corridor)))
        .sorted(Comparator.comparingDouble(p -> worker.distanceToSqr(Vec3.atCenterOf(p))))
        .toList();
    if (!blockers.isEmpty() && blockers.stream().allMatch(this::removable)) {
      BlockPos block = blockers.get(0);
      if (Permissions.allowed(level, block, worker.owner, Permissions.Action.CUT)
          && MiningRules.breakPermission(worker, block, level.getBlockState(block)) >= 0) {
        String name = level.getBlockState(block).getBlock().getName().getString();
        worker.resetWorkPath();
        worker.swing(InteractionHand.MAIN_HAND);
        if (level.destroyBlock(block, true, worker)) {
          WorldEvents.changedNear(level, block);
          worker.state("Clearing " + name + " at " + block.toShortString() + " to reach destination");
          movedAt = now - 40;
          return true;
        }
      }
    }
    // Protected obstacles and crowds get an alternate physical approach, including backing out.
    List<BlockPos> alternatives = new ArrayList<>();
    for (int radius : new int[] {2, 4})
      for (Direction side : Direction.Plane.HORIZONTAL)
        for (int y : new int[] {0, 1, -1}) {
          BlockPos p = worker.blockPosition().relative(side, radius).above(y);
          if (!worker.guarding.forbidden(p) && WorkerMovement.standingPoint(worker, p) != null)
            alternatives.add(p);
        }
    alternatives.sort(Comparator.comparingDouble(p -> p.distSqr(destination)));
    for (BlockPos p : alternatives) {
      if (!WorldEvents.pathBudget()) break;
      var alternate = worker.getNavigation().createPath(p, 0);
      if (alternate == null || !alternate.canReach()) continue;
      worker.resetWorkPath();
      worker.getNavigation().moveTo(alternate, 1);
      detourUntil = now + 60;
      worker.state("Taking another route around obstacle");
      return true;
    }
    if (!blockers.isEmpty()) {
      BlockPos block = blockers.get(0);
      worker.blocked(block, "Guard route obstructed",
          level.getBlockState(block).getBlock().getName().getString() + " at "
              + block.toShortString()
              + " cannot safely be removed. Buildings, protected land and unsafe terrain are preserved; retrying another route.");
    }
    return false;
  }

  private boolean removable(BlockPos p) {
    ServerLevel level = (ServerLevel) worker.level();
    WorldData data = WorldData.get(level);
    var state = level.getBlockState(p);
    if (level.isOutsideBuildHeight(p) || worker.distanceToSqr(Vec3.atCenterOf(p)) > 16
        || state.hasBlockEntity() || state.getDestroySpeed(level, p) < 0
        || data.protectedAt(p) || data.mineProtected(p, null) || data.farmProtected(p)
        || data.reservations.containsKey(p.asLong()) || data.placedBlocks.contains(p.asLong())
        || SourceReserves.get(level).isPlacedLog(p.asLong()) || SourceReserves.get(level).isPlacedPlant(p.asLong())
        || SiteLayout.protectedBed(level, p) || worker.guarding.forbidden(p)
        || MiningRules.fluidAhead(level, p) || MiningRules.fallingRisk(level, p)
        || data.buildings.values().stream()
            .anyMatch(b -> b.bounds(level).inflate(1).contains(Vec3.atCenterOf(p)))) return false;
    if (state.is(BlockTags.LEAVES)) return TreeFinder.cuttableFallFoliage(level, p);
    if (state.is(BlockTags.LOGS)) {
      for (int down = 0; down <= 4; down++) {
        var tree = TreeFinder.inspect(level, p.below(down), null).tree();
        if (tree != null && tree.logs().contains(p)) return true;
      }
      return false;
    }
    if (!state.is(MiningRules.TERRAIN)) return false;
    // Existing unregistered houses may use raw stone/dirt. Preserve enclosed rooms and terrain
    // adjoining crafted building parts; newly placed blocks are also recorded persistently.
    if (ShelterFinder.enclosed(worker, worker.blockPosition())) return false;
    for (BlockPos q : BlockPos.betweenClosed(p.offset(-2, -1, -2), p.offset(2, 2, 2))) {
      if (!level.hasChunkAt(q)) return false;
      var adjacent = level.getBlockState(q);
      if (data.placedBlocks.contains(q.asLong()) || SourceReserves.get(level).isPlacedLog(q.asLong())
          || adjacent.hasBlockEntity() || adjacent.is(BlockTags.PLANKS)
          || adjacent.getBlock() instanceof DoorBlock || adjacent.getBlock() instanceof StairBlock
          || adjacent.getBlock() instanceof SlabBlock || adjacent.getBlock() instanceof FenceBlock
          || adjacent.getBlock() instanceof WallBlock || adjacent.getBlock() instanceof BedBlock
          || adjacent.getBlock() instanceof AbstractGlassBlock) return false;
    }
    return true;
  }
}
