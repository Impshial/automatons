package dev.automatons;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

/** Saved purpose is independent of every worker's profession. */
public enum WorksitePurpose {
  UNCONFIGURED("Unconfigured", ""),
  MINE("Mine", "minehead"),
  LUMBER("Lumber Yard", "lumber"),
  FARM("Farm", "farm"),
  WAREHOUSE("Warehouse", "warehouse"),
  BUILDER("Builder's Workshop", "builder"),
  HUNT("Hunting Shed", "hunterton_shed"),
  CRAFT("Crafting Workshop", "crafterton_workshop"),
  FISH("Fishing Dock", "fisherton_hut_dock"),
  RANCH("Ranch", "rancherton_ranch"),
  QUARRY("Quarry", "quarryton_surface"),
  LUMINA("Wizard's Tower", "luminariton_tower_courtyard"),
  LANDSCAPE("Landscaper's Shack", "landscaper_shack"),
  GUARD_TOWER("Guard Tower", "guard_tower"),
  BRIDGE("Bridge", "bridge"),
  INFIRMARY("Infirmary", "infirmary"),
  HOUSE("House", "house1"),
  PEDESTAL_HALL("Pedestal Hall", "pedestal_hall");
  public final String label, blueprint;

  // UI order is independent of the ordinals used by saved worlds and placement packets.
  public static final List<WorksitePurpose> BUILD_CHOICES = Arrays.stream(values())
      .filter(purpose -> purpose != UNCONFIGURED && purpose != PEDESTAL_HALL)
      .sorted(Comparator.comparingInt((WorksitePurpose p) -> p == BRIDGE ? 1 : p == HOUSE ? 2 : 0)
          .thenComparing(p -> p.label))
      .toList();

  WorksitePurpose(String label, String blueprint) {
    this.label = label;
    this.blueprint = blueprint;
  }

  public static WorksitePurpose of(int value) {
    return value >= 0 && value < values().length ? values()[value] : UNCONFIGURED;
  }

  public int radius(Station s) {
    int base =
        switch (this) {
          case MINE -> Balance.MINE_SITE_RANGE.get();
          case LUMBER -> Balance.LUMBER.get();
          case FARM -> Balance.FARM_RANGE.get();
          case BUILDER -> Balance.BUILDER_RANGE.get();
          case WAREHOUSE -> Balance.WAREHOUSE_RANGE.get();
          case HUNT -> 96;
          case LUMINA -> 40;
          case RANCH, QUARRY, FISH -> 32;
          default -> 8;
        };
    return base;
  }

  public int job() {
    return switch (this) {
      case MINE -> WorkerJob.MININGTON;
      case LUMBER -> WorkerJob.LUMBERTON;
      case FARM -> WorkerJob.FARMINGTON;
      case WAREHOUSE -> WorkerJob.RUNNERTON;
      case BUILDER -> WorkerJob.BUILDINGTON;
      case HUNT -> WorkerJob.HUNTERTON;
      case CRAFT -> WorkerJob.CRAFTERTON;
      case FISH -> WorkerJob.FISHERTON;
      case RANCH -> WorkerJob.RANCHERTON;
      case QUARRY -> WorkerJob.QUARRYTON;
      case LUMINA -> WorkerJob.LUMINARITON;
      case INFIRMARY -> WorkerJob.HEALERTON;
      case LANDSCAPE -> WorkerJob.LANDSCAPER;
      default -> WorkerJob.UNASSIGNED;
    };
  }
}
