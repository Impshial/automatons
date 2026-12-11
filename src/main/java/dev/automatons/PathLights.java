package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** A fixture belongs to a saved road. Workers and material orders share its world positions. */
final class PathLights {
  static final int SPACING = 10;
  record Part(BlockPos base, BlockPos pos, Block block) {
    Item item() { return block.asItem(); }
  }
  record Work(List<Part> posts, int fences, int torches) {}

  static boolean valid(ServerLevel level, TownPaths paths, BlockPos base) {
    if (!level.hasChunkAt(base) || paths.reserved(base)
        || !level.getBlockState(base.below()).isFaceSturdy(level, base.below(), Direction.UP)) return false;
    var data = WorldData.get(level);
    for (var site : data.buildings.values()) {
      if (!site.approved || site.anchor == null) continue;
      var bounds = site.bounds(level);
      if (!bounds.inflate(3).contains(net.minecraft.world.phys.Vec3.atCenterOf(base))) continue;
      if (bounds.contains(net.minecraft.world.phys.Vec3.atCenterOf(base))
          || BuildingEntrances.of(site,level).stream().anyMatch(e -> e.door().closerThan(base,3))) return false;
    }
    for (int i=0; i<3; i++) {
      var p = base.above(i);
      var state = level.getBlockState(p);
      if (level.isOutsideBuildHeight(p) || data.protectedAt(p) || data.mineProtected(p,null)
          || data.farmProtected(p) || data.placedBlocks.contains(p.asLong()) || SiteLayout.protectedBed(level,p)
          || !(state.isAir() || state.is(i == 2 ? Blocks.TORCH : Blocks.OAK_FENCE))) return false;
    }
    return true;
  }

  static void plan(ServerLevel level, TownPaths paths, TownPaths.Route route) {
    int distance = 0;
    for (int i=1; i<route.steps.size(); i++) {
      var step = route.steps.get(i);
      var from = route.steps.get(i-1).feet;
      int dx = step.feet.getX() - from.getX(), dz = step.feet.getZ() - from.getZ();
      int before = distance;
      distance += Math.abs(dx) + Math.abs(dz);
      if (distance / SPACING == before / SPACING || step.bridge || step.width != 2) continue;
      var saved = route.posts.get(i);
      if (saved != null && (!level.hasChunkAt(saved) || valid(level,paths,saved)
          || level.getBlockState(saved).is(Blocks.OAK_FENCE) || level.getBlockState(saved.above()).is(Blocks.OAK_FENCE))) continue;
      if (saved != null && route.posts.remove(i) != null) paths.setDirty();
      Direction forward = Math.abs(dx)>Math.abs(dz) ? (dx>0 ? Direction.EAST : Direction.WEST)
          : (dz>0 ? Direction.SOUTH : Direction.NORTH);
      boolean positive = (forward.getClockWise() == step.side) == (distance / SPACING % 2 == 1);
      var first = step.feet.relative(step.side,positive ? step.width : -1);
      var second = step.feet.relative(step.side,positive ? -1 : step.width);
      if (!level.hasChunkAt(first) || !level.hasChunkAt(second)) continue;
      // Reuse the fixture of an intersecting road before choosing a fresh side.
      BlockPos shared = null;
      for (var other : paths.routes.values()) {
        if (other == route || !route.home.equals(other.home)) continue;
        for (var entry : other.posts.entrySet()) {
          int row = entry.getKey();
          if (row >= other.steps.size() || Collections.disjoint(step.walking(),other.steps.get(row).walking())) continue;
          var pos = entry.getValue();
          if (valid(level,paths,pos) && (shared == null || pos.compareTo(shared)<0)) shared = pos;
        }
      }
      BlockPos selected = shared != null ? shared : valid(level,paths,first) ? first : valid(level,paths,second) ? second : null;
      if (selected != null) {
        route.posts.put(i,selected);
        paths.setDirty();
      }
    }
  }

  // One shack supplies each road even when several Landscapers participate.
  static Work inspect(ServerLevel level, Station site) {
    var paths = TownPaths.get(level);
    var network = site.project()!=null ? site.project().home : site.logisticsHome;
    var shacks = WorldData.get(level).buildings.values().stream()
        .filter(b -> b.ready && b.purpose == WorksitePurpose.LANDSCAPE && Objects.equals(b.home,network)
            && Objects.equals(b.owner,site.owner)).toList();
    Set<BlockPos> rails = new HashSet<>(), bases = new LinkedHashSet<>();
    var ordered = paths.routes.values().stream().filter(r -> !r.draft && !r.designated && !r.steps.isEmpty()
        && Objects.equals(r.home,network) && Objects.equals(r.owner,site.owner))
        .sorted(Comparator.comparing(r -> r.id)).toList();
    Set<BlockPos> assigned = new HashSet<>();
    for (var route : ordered) {
      plan(level,paths,route);
      var start = route.steps.get(0).feet;
      var shack = shacks.stream().min(Comparator.comparingDouble((BuildingProject b) -> b.anchor.distSqr(start))
          .thenComparing(b -> b.totem)).orElse(null);
      boolean local = shack != null && site.identity.equals(shack.totem);
      for (var base : route.posts.values())
        if (assigned.add(base) && local && level.hasChunkAt(base) && valid(level,paths,base)) bases.add(base);
      if (local) for (var row : route.steps) if (row.bridge && !route.complete) {
        for (int lane : new int[]{-1,row.width}) {
          var rail = row.feet.relative(row.side,lane);
          if (level.hasChunkAt(rail) && !level.getBlockState(rail).is(Blocks.OAK_FENCE)) rails.add(rail);
        }
      }
    }
    List<Part> missing = new ArrayList<>();
    int fences = rails.size(), torches = 0;
    for (var base : bases) for (int i=0; i<3; i++) {
      var part = new Part(base,base.above(i), i==2 ? Blocks.TORCH : Blocks.OAK_FENCE);
      if (level.getBlockState(part.pos).is(part.block)) continue;
      missing.add(part);
      if (i==2) torches++; else fences++;
    }
    return new Work(List.copyOf(missing), fences, torches);
  }

  static Work current(ServerLevel level, Station site) {
    if (site.pathLights == null || level.getGameTime() >= site.lightsReview) {
      site.pathLights = inspect(level,site);
      site.lightsReview = level.getGameTime() + 40;
    }
    return site.pathLights;
  }

  static int needed(Station site, Work work, Item item) {
    int remaining = item == Items.OAK_FENCE ? work.fences : work.torches;
    for (var worker : site.loadedWorkers()) if (worker.job() == WorkerJob.LANDSCAPER)
      remaining -= worker.mining.carried(item);
    return Math.max(0,remaining);
  }
}
