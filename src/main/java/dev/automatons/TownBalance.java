package dev.automatons;

/** Starting defaults for 0.14.0; units are blocks, health points and loaded server ticks. */
public final class TownBalance {
  private TownBalance() {}

  public static final int PATH_WIDTH = 2, BRIDGE_WIDTH = 4, MAX_BRIDGE_LENGTH = 16;
  public static final int PLAN_NODES_PER_TICK = 64, PLAN_NODE_LIMIT = 8192, PLAN_RANGE = 128;
  public static final int NETWORK_RECHECK_TICKS = 100, LANDSCAPE_WORK_TICKS = 12;
  public static final int WIZARD_TASK_TICKS = 200;
  public static final float INFUSION_VOLUME = .60f;
  public static final int RUNE_LIFETIME = 10, RUNE_LIMIT = 2, LIGHT_LEVEL = 15;
  public static final int CAMP_RANGE = 5, CAMP_SAFE_TICKS = 200, CAMP_HEAL_TICKS = 100;
  public static final int CAMP_CAPACITY = 200_000, CAMP_FUEL = 50_000, CAMP_HEAL_COST = 4_000;
  public static final float CAMP_HEAL = 1;
  public static final int ASHWISP_HEALTH = 16, ASHWISP_DAMAGE = 3, ASHWISP_WEIGHT = 3;
  public static final int ASHWISP_COOLDOWN = 80, ASHWISP_TELEGRAPH = 20, ASHWISP_RANGE = 10;
  public static final float BURST_THRESHOLD = 6, BURST_DAMAGE_PER_LUMINA = .15f;
  public static final double BURST_RESERVE = .05, BURST_REARM = .5;
  public static final int BURST_RADIUS = 16, BURST_EXPAND_TICKS = 6;
  public static final int BURST_FLASH_TICKS = 40, BURST_VISUAL_TICKS = 48, BURST_FLASH_RANGE = 64;
  public static final int BURST_SPHERE_FADE_START = 8, BURST_SPHERE_TICKS = 24;
  public static final int BURST_RUNES = 12, BURST_RUNE_TICKS = 36, BURST_PARTICLES_PER_TICK = 24;
  public static final int BURST_RING_RADIUS = 48,
      BURST_RING_EXPAND_TICKS = 18,
      BURST_RING_TICKS = 26;
  public static final float BURST_VOLUME = 4;
  public static final int GUARD_HEAL_COST = 5_000, GUARD_HEAL_RESERVE = 20_000, GUARD_HEAL_TICKS = 20;
  public static final int GUARD_BOW_RANGE = 16;
}
