package dev.automatons;

import dev.luminancy.LuminaCollection;
import dev.luminancy.LuminaConfig;
import com.google.gson.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.phys.AABB;

/** Semantic geometry always comes from the supplied manifest, transformed with its blueprint. */
public final class SiteLayout {
  private record FountainRegion(AABB bounds, List<AABB> cells) {}

  private record Fountains(long tick, int projects, List<FountainRegion> regions) {}

  private static final Map<ServerLevel, Fountains> fountains = new WeakHashMap<>();
  private final BuildingProject project;
  private final ServerLevel level;
  private final BuildingTemplate template;

  public SiteLayout(BuildingProject project, ServerLevel level) {
    this.project = project;
    this.level = level;
    this.template = project.template(level);
  }

  public BlockPos logical(BlockPos p) {
    return template.logicalWorld(project.anchor, project.front, p);
  }

  public BlockPos feature(String name) {
    return template.feature(project.anchor, project.front, name, project.anchor);
  }

  public AABB rectangle(JsonArray pair, int y, int height) {
    var first = pair.get(0).getAsJsonArray();
    var second = pair.get(1).getAsJsonArray();
    BlockPos a = logical(new BlockPos(first.get(0).getAsInt(), y, first.get(1).getAsInt()));
    BlockPos b = logical(new BlockPos(second.get(0).getAsInt(), y, second.get(1).getAsInt()));
    return new AABB(
        Math.min(a.getX(), b.getX()),
        a.getY(),
        Math.min(a.getZ(), b.getZ()),
        Math.max(a.getX(), b.getX()) + 1,
        a.getY() + height,
        Math.max(a.getZ(), b.getZ()) + 1);
  }

  public List<AABB> beds() {
    List<AABB> result = new ArrayList<>();
    if (template.worksite().has("garden_cells")) {
      for (int quadrant = 0; quadrant < 4; quadrant++) {
        final int q = quadrant;
        List<BlockPos> section = new ArrayList<>();
        for (JsonElement value : template.worksite().getAsJsonArray("garden_cells")) {
          BlockPos p = BuildingTemplate.point(value);
          if ((p.getX() > 12 ? 1 : 0) + (p.getZ() > 19 ? 2 : 0) == q) section.add(logical(p));
        }
        if (!section.isEmpty())
          result.add(
              new AABB(
                  section.stream().mapToInt(BlockPos::getX).min().orElseThrow(),
                  section.get(0).getY(),
                  section.stream().mapToInt(BlockPos::getZ).min().orElseThrow(),
                  section.stream().mapToInt(BlockPos::getX).max().orElseThrow() + 1,
                  section.get(0).getY() + 3,
                  section.stream().mapToInt(BlockPos::getZ).max().orElseThrow() + 1));
      }
      return result;
    }
    if (template.worksite().has("collector_beds"))
      for (JsonElement value : template.worksite().getAsJsonArray("collector_beds"))
        result.add(rectangle(value.getAsJsonObject().getAsJsonArray("bounds_xz"), 0, 3));
    return result;
  }

  public List<BlockPos> collectors() {
    if (template.worksite().has("collectors")) {
      List<BlockPos> result = new ArrayList<>();
      for (JsonElement value : template.worksite().getAsJsonArray("collectors"))
        result.add(logical(BuildingTemplate.point(value)));
      return result;
    }
    return beds().stream()
        .map(b -> new BlockPos((int) b.minX + 1, (int) b.minY, (int) b.minZ + 1))
        .toList();
  }

  public List<BlockPos> plantingCells() {
    if (template.worksite().has("garden_cells")) {
      List<BlockPos> collectors = collectors();
      return gardenCells().stream()
          .filter(
              p ->
                  collectors.stream()
                      .anyMatch(
                          c -> LuminaCollection.includes(c, p, LuminaConfig.COLLECTOR_HEIGHT.get())))
          .toList();
    }
    List<BlockPos> result = new ArrayList<>();
    for (AABB bed : beds()) {
      BlockPos collector = new BlockPos((int) bed.minX + 1, (int) bed.minY, (int) bed.minZ + 1);
      for (BlockPos p :
          BlockPos.betweenClosed(
              new BlockPos((int) bed.minX, (int) bed.minY, (int) bed.minZ),
              new BlockPos((int) bed.maxX - 1, (int) bed.minY, (int) bed.maxZ - 1)))
        if (!p.equals(collector)) result.add(p.immutable());
    }
    return result;
  }

  public List<BlockPos> gardenCells() {
    if (!template.worksite().has("garden_cells")) return plantingCells();
    List<BlockPos> result = new ArrayList<>();
    for (JsonElement value : template.worksite().getAsJsonArray("garden_cells"))
      result.add(logical(BuildingTemplate.point(value)));
    return result;
  }

  String quarryPlacementIssue() {
    // quarry() is the pit interior at walking height. The fence occupies the next ring.
    AABB area = quarry().inflate(1);
    BlockPos min = BlockPos.containing(area.minX, area.minY, area.minZ);
    BlockPos max = BlockPos.containing(area.maxX - 1, area.maxY - 1, area.maxZ - 1);
    if (!level.hasChunksAt(min, max)) return "Worksite area unloaded";
    for (BlockPos pos : BlockPos.betweenClosed(min, max)) {
      if (!level.getFluidState(pos).isEmpty()) return "Quarry cannot be placed over fluids.";
    }
    return "";
  }

  public boolean waterValid() { return waterIssue().isEmpty(); }

  public String waterIssue() {
    if (!template.worksite().has("source_water_required")) return "";
    JsonArray pair =
        template
            .worksite()
            .getAsJsonObject("source_water_required")
            .getAsJsonArray("bounds_inclusive");
    BlockPos a = logical(BuildingTemplate.point(pair.get(0))),
        b = logical(BuildingTemplate.point(pair.get(1)));
    for (BlockPos p : BlockPos.betweenClosed(a, b))
      if (!level.hasChunkAt(p)
          || !level.getFluidState(p).is(FluidTags.WATER)
          || !level.getFluidState(p).isSource()) return "Fishing dock needs a 7 by 10 area of source water";
    if (template.worksite().has("dock")) {
      JsonObject dock = template.worksite().getAsJsonObject("dock");
      AABB deck = rectangle(dock.getAsJsonArray("bounds_xz"), -1, 1);
      for (BlockPos cell : BlockPos.betweenClosed(BlockPos.containing(deck.minX, deck.minY, deck.minZ),
          BlockPos.containing(deck.maxX - 1, deck.maxY - 1, deck.maxZ - 1))) {
        if (!level.hasChunkAt(cell) || !level.hasChunkAt(cell.above())) return "Dock area unloaded";
        if (!level.getFluidState(cell).isEmpty() || !level.getFluidState(cell.above()).isEmpty()
            || !level.getFluidState(cell.below()).is(FluidTags.WATER)
            || !level.getFluidState(cell.below()).isSource())
          return "Dock floor must be above the water surface";
      }
    }
    return "";
  }

  public List<BlockPos> dockSlots() {
    List<BlockPos> result = new ArrayList<>();
    if (template.worksite().has("dock"))
      for (JsonElement slot : template.worksite().getAsJsonObject("dock").getAsJsonArray("slots"))
        result.add(logical(BuildingTemplate.point(slot.getAsJsonObject().get("pos"))));
    return result;
  }

  public AABB pen() {
    return template.worksite().has("pen")
        ? rectangle(template.worksite().getAsJsonObject("pen").getAsJsonArray("interior_xz"), 0, 4)
        : new AABB(project.anchor);
  }

  public AABB quarry() {
    return template.worksite().has("quarry")
        ? rectangle(
            template.worksite().getAsJsonObject("quarry").getAsJsonArray("footprint_xz"), 0, 1)
        : new AABB(project.anchor);
  }

  public AABB quarryApproach() {
    var quarry = template.worksite().getAsJsonObject("quarry");
    return quarry != null && quarry.has("restricted_approach_xz")
        ? rectangle(quarry.getAsJsonArray("restricted_approach_xz"), 0, 1) : new AABB(shaft());
  }

  public BlockPos shaft() {
    if (template.worksite().has("elevator")) return feature("quarry_origin");
    if (!template.worksite().has("shaft")) return project.anchor;
    JsonArray p = template.worksite().getAsJsonObject("shaft").getAsJsonArray("xz");
    return logical(new BlockPos(p.get(0).getAsInt(), 0, p.get(1).getAsInt()));
  }

  public static boolean protectedBed(ServerLevel level, BlockPos pos) {
    for (BuildingProject p : WorldData.get(level).buildings.values())
      if (p.approved && p.purpose == WorksitePurpose.LUMINA) {
        SiteLayout layout = new SiteLayout(p, level);
        if (layout.template.worksite().has("garden_cells")) {
          if (layout.gardenCells().stream()
              .anyMatch(
                  cell ->
                      cell.getX() == pos.getX()
                          && cell.getZ() == pos.getZ()
                          && pos.getY() >= cell.getY()
                          && pos.getY() < cell.getY() + 3)) return true;
        } else if (layout.beds().stream().anyMatch(b -> b.intersects(new AABB(pos)))) return true;
      }
    return false;
  }

  public static boolean blocksFountain(ServerLevel level, AABB box) {
    var projects = WorldData.get(level).buildings;
    Fountains cached = fountains.get(level);
    if (cached == null
        || cached.tick != level.getGameTime()
        || cached.projects != projects.size()) {
      List<FountainRegion> regions = new ArrayList<>();
      for (var project : projects.values()) {
        if (!project.ready || project.purpose != WorksitePurpose.LUMINA) continue;
        SiteLayout layout = new SiteLayout(project, level);
        if (!layout.template.worksite().has("fountain")) continue;
        List<AABB> cells = new ArrayList<>();
        for (var value :
            layout.template.worksite().getAsJsonObject("fountain").getAsJsonArray("floor")) {
          BlockPos floor = layout.logical(BuildingTemplate.point(value));
          cells.add(new AABB(floor.above()).expandTowards(0, 4, 0));
        }
        regions.add(new FountainRegion(project.bounds(level), cells));
      }
      cached = new Fountains(level.getGameTime(), projects.size(), regions);
      fountains.put(level, cached);
    }
    for (var region : cached.regions)
      if (region.bounds.intersects(box)
          && region.cells.stream().anyMatch(cell -> cell.intersects(box))) return true;
    return false;
  }
}
