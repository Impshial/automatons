package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = Automatons.ID)
public final class Wildlife {
  static final int INTERVAL = 1200, LIMIT = 24, ATTEMPTS = 16;
  private final Map<UUID, Long> deadlines = new HashMap<>();
  private final Map<UUID, List<Lumberton>> hunters = new HashMap<>();
  private long processed = Long.MIN_VALUE;
  private final Map<UUID, Long> suspended = new HashMap<>();
  private long restoredAt = Long.MIN_VALUE;

  void active(Lumberton hunter) {
    hunters.computeIfAbsent(hunter.homeId, id -> new ArrayList<>()).add(hunter);
  }

  // Called once per level tick. Inactive networks start a fresh interval on reactivation.
  List<UUID> advance(Set<UUID> active, long now, Runnable dirty) {
    var due = new ArrayList<UUID>();
    if (processed == now) return due;
    processed = now;
    if (deadlines.keySet().retainAll(active)) dirty.run();
    for (UUID id : active) {
      Long remaining = suspended.remove(id);
      if (remaining != null) {
        // Keep the saved deadline if hunting resumes on the next world tick. If the
        // chunk is loaded later, resume the remaining interval without an instant roll.
        deadlines.put(id, (now <= restoredAt + 1 ? restoredAt : now) + remaining);
      }
      Long next = deadlines.get(id);
      if (next == null || now >= next) {
        if (next != null) due.add(id);
        deadlines.put(id, now + INTERVAL);
        dirty.run();
      }
    }
    return due;
  }

  ListTag save() {
    var list = new ListTag();
    var remaining = new HashMap<>(suspended);
    deadlines.forEach((id, time) -> remaining.put(id, Math.max(1, time - processed)));
    remaining.forEach(
        (id, ticks) -> {
          var tag = new CompoundTag();
          tag.putUUID("Home", id);
          tag.putLong("Due", processed + ticks);
          tag.putLong("SavedAt", processed);
          list.add(tag);
        });
    return list;
  }

  void load(ListTag list) {
    for (var t : list) {
      var entry = (CompoundTag) t;
      restoredAt = entry.getLong("SavedAt");
      suspended.put(
          entry.getUUID("Home"),
          Math.max(1, Math.min(INTERVAL, entry.getLong("Due") - entry.getLong("SavedAt"))));
    }
  }

  @SubscribeEvent
  public static void end(TickEvent.LevelTickEvent event) {
    if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
    var data = WorldData.get(level);
    var schedule = data.wildlife;
    if (schedule.hunters.isEmpty() && schedule.deadlines.isEmpty()) return;
    var due = schedule.advance(schedule.hunters.keySet(), level.getGameTime(), data::setDirty);
    for (var id : due) {
      var home = data.homes.get(id);
      if (home == null
          || !home.exists()
          || home.recalled()
          || !opportunity(level, level.random::nextBoolean)) continue;
      replenish(level, data, home.pos(), schedule.hunters.get(id));
    }
    schedule.hunters.clear();
  }

  static boolean opportunity(ServerLevel level, java.util.function.BooleanSupplier chance) {
    return level.getServer().isSpawningAnimals()
        && level.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING)
        && chance.getAsBoolean();
  }

  static int allowance(int population, int group) {
    return Math.max(0, Math.min(group, LIMIT - population));
  }

  private static boolean inside(BlockPos p, BlockPos center) {
    double x = p.getX() - center.getX(), z = p.getZ() - center.getZ();
    return x * x + z * z <= Hunting.RANGE * Hunting.RANGE;
  }

  static int population(ServerLevel level, BlockPos center) {
    int r = Hunting.RANGE;
    var area =
        new AABB(
            center.getX() - r,
            level.getMinBuildHeight(),
            center.getZ() - r,
            center.getX() + r + 1,
            level.getMaxBuildHeight(),
            center.getZ() + r + 1);
    var matches = new ArrayList<Mob>();
    level.getEntities(
        EntityTypeTest.forClass(Mob.class),
        area,
        mob -> Hunting.eligible(mob, center),
        matches,
        LIMIT);
    return matches.size();
  }

  // An unloaded chunk can contain existing wildlife. Defer admission if its population is unknown.
  static int populationForAdmission(ServerLevel level, BlockPos center) {
    int r = Hunting.RANGE;
    for (int x = (center.getX() - r) >> 4; x <= (center.getX() + r) >> 4; x++) {
      for (int z = (center.getZ() - r) >> 4; z <= (center.getZ() + r) >> 4; z++) {
        double cx = center.getX() + .5, cz = center.getZ() + .5;
        double dx = Math.max(0, Math.max(16 * x - cx, cx - (16 * x + 16)));
        double dz = Math.max(0, Math.max(16 * z - cz, cz - (16 * z + 16)));
        if (dx * dx + dz * dz <= r * r && !level.areEntitiesLoaded(ChunkPos.asLong(x, z)))
          return LIMIT;
      }
    }
    return population(level, center);
  }

  private static void replenish(
      ServerLevel level, WorldData data, BlockPos center, List<Lumberton> team) {
    int remaining = allowance(populationForAdmission(level, center), 2 + level.random.nextInt(4));
    if (remaining == 0) return;
    var nearby =
        data.homes.values().stream()
            .filter(WorldData.Home::exists)
            .map(WorldData.Home::pos)
            .filter(
                p ->
                    !p.equals(center)
                        && Math.abs(p.getX() - center.getX()) <= Hunting.RANGE * 2
                        && Math.abs(p.getZ() - center.getZ()) <= Hunting.RANGE * 2)
            .distinct()
            .toList();
    var counts = new HashMap<BlockPos, Integer>();
    for (int i = 0; i < ATTEMPTS && remaining > 0; i++) {
      var worker = team.get(level.random.nextInt(team.size()));
      double angle = level.random.nextDouble() * Math.PI * 2,
          radius = 24 + level.random.nextDouble() * 24;
      var sample =
          BlockPos.containing(
              worker.getX() + radius * Math.cos(angle),
              worker.getY(),
              worker.getZ() + radius * Math.sin(angle));
      double dx = sample.getX() + 0.5 - worker.getX(), dz = sample.getZ() + 0.5 - worker.getZ();
      if (dx * dx + dz * dz < 24 * 24
          || dx * dx + dz * dz > 48 * 48
          || !inside(sample, center)
          || !level.hasChunkAt(sample)
          || !level.getWorldBorder().isWithinBounds(sample)) continue;
      var pos = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, sample);
      if (!safeSite(level, data, pos)) continue;
      var shared = nearby.stream().filter(p -> inside(pos, p)).toList();
      if (shared.stream()
          .anyMatch(p -> counts.computeIfAbsent(p, c -> populationForAdmission(level, c)) >= LIMIT))
        continue;
      if (admit(level, center, pos)) {
        remaining--;
        shared.forEach(p -> counts.merge(p, 1, Integer::sum));
      }
    }
  }

  static boolean safeSite(ServerLevel level, WorldData data, BlockPos pos) {
    if (!level.getFluidState(pos).isEmpty()
        || data.protectedAt(pos)
        || data.farmProtected(pos)
        || data.mineProtected(pos, null)
        || data.buildings.values().stream().anyMatch(p -> p.approved && p.contains(level, pos)))
      return false;
    var point = Vec3.atCenterOf(pos);
    for (var player : level.players()) {
      var line = point.subtract(player.getEyePosition());
      if (!player.isSpectator()
          && line.lengthSqr() < 64 * 64
          && player.getLookAngle().dot(line.normalize()) > .5
          && level
                  .clip(
                      new ClipContext(
                          player.getEyePosition(),
                          point,
                          ClipContext.Block.COLLIDER,
                          ClipContext.Fluid.NONE,
                          player))
                  .getType()
              == HitResult.Type.MISS) return false;
    }
    // A natural surface with a clear exit is preferred over spawning in a fenced enclosure.
    for (var dir : Direction.Plane.HORIZONTAL) {
      for (int step = 1; step <= Hunting.RANGE; step++) {
        var p = pos.relative(dir, step);
        if (!level.hasChunkAt(p)) break;
        var floor = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p).below();
        var state = level.getBlockState(floor);
        if (state.is(BlockTags.FENCES)
            || state.is(BlockTags.FENCE_GATES)
            || state.is(BlockTags.WALLS)) break;
        if (step == Hunting.RANGE) return true;
      }
    }
    return false;
  }

  private static boolean admit(ServerLevel level, BlockPos center, BlockPos pos) {
    var entries =
        level
            .getChunkSource()
            .getGenerator()
            .getMobsAt(level.getBiome(pos), level.structureManager(), MobCategory.CREATURE, pos);
    var pick =
        ForgeEventFactory.getPotentialSpawns(level, MobCategory.CREATURE, pos, entries)
            .getRandom(level.random);
    if (pick.isEmpty()) return false;
    return admit(level, center, pos, pick.get().type);
  }

  static boolean admit(ServerLevel level, BlockPos center, BlockPos pos, EntityType<?> type) {
    if (!NaturalSpawner.isSpawnPositionOk(SpawnPlacements.getPlacementType(type), level, pos, type)
        || !SpawnPlacements.checkSpawnRules(type, level, MobSpawnType.NATURAL, pos, level.random)
        || !(type.create(level) instanceof Mob mob)) return false;
    mob.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() + .5, level.random.nextFloat() * 360, 0);
    if (!Hunting.eligible(mob, center)
        || !ForgeEventFactory.checkSpawnPosition(mob, level, MobSpawnType.NATURAL)) return false;
    ForgeEventFactory.onFinalizeSpawn(
        mob, level, level.getCurrentDifficultyAt(pos), MobSpawnType.NATURAL, null, null);
    return !mob.isSpawnCancelled()
        && mob.blockPosition().equals(pos)
        && Hunting.eligible(mob, center)
        && level.noCollision(mob)
        && level.addFreshEntity(mob);
  }
}
