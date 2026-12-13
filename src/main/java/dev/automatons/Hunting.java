package dev.automatons;

import dev.luminancy.Luminall;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.*;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public final class Hunting {
  public static final int RANGE = 96;
  public static final TagKey<EntityType<?>> PREY =
      TagKey.create(Registries.ENTITY_TYPE, Automatons.id("hunting_prey"));
  public static final TagKey<EntityType<?>> EXCLUDED =
      TagKey.create(Registries.ENTITY_TYPE, Automatons.id("hunting_excluded"));
  private final Lumberton worker;
  private UUID target;
  private BlockPos drops;
  private long nextSearch, collectUntil;
  private BlockPos roam;
  private long roamUntil;
  private boolean returningCargo;

  public Hunting(Lumberton worker) {
    this.worker = worker;
  }

  public CompoundTag save() {
    var n = new CompoundTag();
    if (target != null) n.putUUID("Target", target);
    if (drops != null) {
      n.putLong("Drops", drops.asLong());
      n.putLong("CollectUntil", collectUntil);
    }
    n.putBoolean("ReturningCargo", returningCargo);
    return n;
  }

  public void load(CompoundTag n) {
    target = n.hasUUID("Target") ? n.getUUID("Target") : null;
    drops = n.contains("Drops") ? BlockPos.of(n.getLong("Drops")) : null;
    collectUntil = n.getLong("CollectUntil");
    returningCargo = n.getBoolean("ReturningCargo");
  }

  public void release() {
    if (worker.level() instanceof ServerLevel level
        && target != null
        && level.getEntity(target) instanceof Mob animal)
      AnimalTasks.release(animal, worker.getUUID());
    target = null;
    roam = null;
    worker.stopUsingItem();
  }

  public static boolean eligible(Mob animal, Station station) {
    BlockPos center = station.getBlockPos();
    if (station.getLevel() instanceof ServerLevel level && station.logisticsHome != null) {
      var home = WorldData.get(level).homes.get(station.logisticsHome);
      if (home != null && home.exists()) center = home.pos();
    }
    return eligible(animal, center);
  }

  public static boolean eligible(Mob animal, BlockPos center) {
    if (!(animal instanceof Animal)
        || animal instanceof Bee
        || !animal.isAlive()
        || animal.isBaby()
        || animal instanceof AbstractHorse
        || animal instanceof Cat
        || animal instanceof Wolf
        || animal instanceof TamableAnimal
        || animal.getType().is(EXCLUDED)
        || animal instanceof OwnableEntity owned && owned.getOwnerUUID() != null
        || AnimalTasks.managed(animal)) return false;
    if (animal.getType().getCategory() != MobCategory.CREATURE
        && !animal.getType().is(PREY))
      return false;
    double dx = animal.getX() - (center.getX() + .5), dz = animal.getZ() - (center.getZ() + .5);
    return dx * dx + dz * dz <= RANGE * RANGE;
  }

  private boolean has(Class<?> kind) {
    for (int i = 0; i < worker.tools.getSlots(); i++) {
      ItemStack s = worker.tools.getStackInSlot(i);
      if (kind.isInstance(s.getItem()) && Inventories.tool(worker.job(), s)) return true;
    }
    return false;
  }

  public void tick(Station station) {
    ServerLevel level = (ServerLevel) worker.level();
    BlockPos center = worker.home;
    if (center == null) {
      worker.state("Needs home pedestal for hunting range");
      return;
    }
    if (worker.homeId != null) WorldData.get(level).wildlife.active(worker);
    Mob animal = target != null && level.getEntity(target) instanceof Mob a ? a : null;
    if (animal != null && !animal.isAlive()) {
      drops = animal.blockPosition();
      collectUntil = level.getGameTime() + 100;
      release();
      animal = null;
    }
    if (animal != null
        && (!eligible(animal, center) || !AnimalTasks.claim(animal, worker, "Hunt"))) {
      release();
      animal = null;
    }
    if (drops != null) {
      var items =
          level.getEntitiesOfClass(
              ItemEntity.class, new AABB(drops).inflate(5), worker::canCollectDrop);
      for (ItemEntity item :
          items.stream().sorted(Comparator.comparingDouble(worker::distanceToSqr)).toList()) {
        if (!Storage.accepts(worker.cargo, item.getItem())) break;
        if (worker.distanceToSqr(item) < 4) worker.pickupDrop(item);
        else WorkerMovement.walk(worker, item.blockPosition(), "Collecting hunt drops");
        return;
      }
      if (level.getGameTime() < collectUntil && !WorkSupplies.full(worker)) {
        WorkerMovement.walk(worker, drops, "Collecting hunt drops");
        return;
      }
      drops = null;
    }
    if (WorkSupplies.full(worker)) returningCargo = true;
    if (returningCargo) {
      release();
      if (WorkSupplies.deposit(worker, station, Map.of(Items.ARROW, 32, Luminall.BOTTLE.get(), 1))) return;
      if (WorkSupplies.full(worker)) { worker.state("Hunting storage full"); return; }
      returningCargo = false;
    }
    boolean sword = has(SwordItem.class), bow = has(BowItem.class);
    if (!sword && (!bow || worker.combat.arrowSlot() < 0)) {
      release();
      if (WorkSupplies.equipment(worker, station, s -> s.getItem() instanceof SwordItem)) return;
      if (!bow && WorkSupplies.equipment(worker, station, s -> s.getItem() instanceof BowItem))
        return;
      if (bow && WorkSupplies.take(worker, station, Items.ARROW, 32)) return;
      worker.travelTo(
          station.getBlockPos(),
          "Returning for hunting equipment",
          "Needs sword or bow and arrows");
      return;
    }
    if (animal != null) {
      // Recheck every tick, including the tick on which a shot or melee action is committed.
      if (eligible(animal, center))
        worker.combat.fight(animal, "Hunting " + animal.getName().getString());
      return;
    }
    if (target != null) release();
    if (level.getGameTime() < nextSearch) {
      roam(station);
      return;
    }
    nextSearch = level.getGameTime() + 40;
    if (nearBuilding(station)
        && WorkSupplies.deposit(worker, station, Map.of(Items.ARROW, 32, Luminall.BOTTLE.get(), 1))) {
      nextSearch = 0;
      return;
    }
    if (bow
        && worker.combat.arrowSlot() < 0
        && WorkSupplies.take(worker, station, Items.ARROW, 32)) {
      nextSearch = 0;
      return;
    }
    AABB area = new AABB(center).inflate(RANGE, 64, RANGE);
    for (Animal candidate :
        level
            .getEntitiesOfClass(
                Animal.class, area, a -> eligible(a, center) && AnimalTasks.available(a, worker))
            .stream()
            .sorted(Comparator.comparingDouble(worker::distanceToSqr))
            .limit(12)
            .toList()) {
      if (!(worker.combat.canAttackFromHere(candidate) || worker.canReach(candidate.blockPosition()))
          || !AnimalTasks.claim(candidate, worker, "Hunt")) continue;
      target = candidate.getUUID();
      roam = null;
      return;
    }
    roam(station);
  }

  public boolean nearBuilding(Station station) {
    var project = station.project();
    AABB bounds = project == null ? new AABB(station.getBlockPos()) : project.bounds((ServerLevel) worker.level());
    double x = Math.max(bounds.minX, Math.min(bounds.maxX, worker.getX()));
    double y = Math.max(bounds.minY, Math.min(bounds.maxY, worker.getY()));
    double z = Math.max(bounds.minZ, Math.min(bounds.maxZ, worker.getZ()));
    return worker.distanceToSqr(x, y, z) <= 20 * 20;
  }

  /**
   * Visit supported wilderness positions without force-loading chunks or leaving the hunt radius.
   */
  private void roam(Station station) {
    ServerLevel level = (ServerLevel) worker.level();
    if (roam != null && level.getGameTime() < roamUntil) {
      if (WorkerMovement.walk(worker, roam, "Roaming wilderness — looking for prey")) roam = null;
      return;
    }
    roam = null;
    for (int attempt = 0; attempt < 12; attempt++) {
      int dx = worker.getRandom().nextInt(RANGE * 2 + 1) - RANGE;
      int dz = worker.getRandom().nextInt(RANGE * 2 + 1) - RANGE;
      if (dx * dx + dz * dz > RANGE * RANGE) continue;
      BlockPos column = worker.home.offset(dx, 0, dz);
      if (!level.hasChunkAt(column)) continue;
      int top =
          level.getHeight(
              net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
              column.getX(),
              column.getZ());
      BlockPos feet = new BlockPos(column.getX(), top, column.getZ());
      if (Math.abs(feet.getY() - worker.getY()) > 32
          || WorkerMovement.standingPoint(worker, feet) == null
          || worker.position().distanceToSqr(Vec3.atBottomCenterOf(feet)) < 16) continue;
      if (!WorldEvents.pathBudget()) break;
      var path = worker.getNavigation().createPath(feet, 0);
      if (!WorkerMovement.advances(worker, path, feet)) continue;
      roam = feet;
      roamUntil = level.getGameTime() + 240;
      WorkerMovement.walk(worker, roam, "Roaming wilderness — looking for prey");
      return;
    }
    worker.state("Looking for a reachable hunting route within 96 blocks");
  }
}
