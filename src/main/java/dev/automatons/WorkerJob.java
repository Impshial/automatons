package dev.automatons;

/** Save IDs are explicit: never renumber existing portable workers. */
public final class WorkerJob {
  public static final int UNASSIGNED = 0,
      LUMBERTON = 1,
      MININGTON = 2,
      RUNNERTON = 3,
      BUILDINGTON = 4,
      FARMINGTON = 5,
      OPERATORTON = 6,
      HUNTERTON = 7, CRAFTERTON = 8, FISHERTON = 9, RANCHERTON = 10,
      QUARRYTON = 11, LUMINARITON = 12, GUARDINGTON = 13, LANDSCAPER = 14, HEALERTON = 15;

  public static int valid(int id) {
    return id >= 0 && id <= HEALERTON ? id : 0;
  }

  public static boolean hasWorkRange(int id) {
    return valid(id) != UNASSIGNED && id != HEALERTON && id != HUNTERTON && id != OPERATORTON && id != GUARDINGTON;
  }

  public static String name(int id) {
    return switch (id) {
      case 1 -> "Lumberjack";
      case 2 -> "Tunnel Miner";
      case 3 -> "Runner";
      case 4 -> "Builder";
      case 5 -> "Farmer";
      case 6 -> "Operator";
      case 7 -> "Hunter";
      case 8 -> "Crafter";
      case 9 -> "Fisher";
      case 10 -> "Rancher";
      case 11 -> "Quarry Miner";
      case 12 -> "Wizard";
      case HEALERTON -> "Healer";
      case 14 -> "Landscaper";
      case 13 -> "Guardian";
      default -> "Unassigned";
    };
  }
}
