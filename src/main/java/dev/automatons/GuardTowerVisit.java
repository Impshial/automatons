package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.phys.*;

/** A shared service visit; never changes guard assignment, patrol progress or recall. */
public final class GuardTowerVisit {
  public static final float MAX_HEALTH = 80, RETREAT_HEALTH = 20, RETURN_HEALTH = 60;
  public static final int RETURN_ENERGY = 200_000, POTION_STOCK_PER_GUARD = 10;

  private record Passage(UUID guard, long until) {}

  private static final Map<net.minecraft.world.level.Level, Map<BlockPos, Passage>> passages =
      new WeakHashMap<>();
  private final Lumberton worker;
  public boolean active;
  private UUID tower;
  private BlockPos exitDoor, exitMin, exitMax;
  private Direction exitFacing = Direction.NORTH;
  private boolean exitingUnavailable;
  private int stage, potionTicks;
  private long nextSearch, stalledSince;
  private Vec3 progress;
  private final Map<UUID, Long> rejected = new HashMap<>();
  private boolean weaponsOnly;
  private long nextWeaponSearch, nextInteriorCheck;
  private long nextChargeHeal;

  public GuardTowerVisit(Lumberton worker) {
    this.worker = worker;
  }

  public CompoundTag save() {
    CompoundTag n = new CompoundTag();
    n.putBoolean("Active", active);
    n.putInt("Stage", stage);
    n.putInt("PotionTicks", potionTicks);
    n.putBoolean("WeaponsOnly", weaponsOnly);
    n.putLong("NextChargeHeal", nextChargeHeal);
    if (tower != null) n.putUUID("Tower", tower);
    if (exitDoor != null) {
      n.putLong("ExitDoor", exitDoor.asLong());
      n.putLong("ExitMin", exitMin.asLong());
      n.putLong("ExitMax", exitMax.asLong());
      n.putInt("ExitFacing", exitFacing.get3DDataValue());
    }
    n.putBoolean("ExitingUnavailable", exitingUnavailable);
    return n;
  }

  public void load(CompoundTag n) {
    active = n.getBoolean("Active");
    stage = n.getInt("Stage");
    potionTicks = n.getInt("PotionTicks");
    weaponsOnly = n.getBoolean("WeaponsOnly");
    nextChargeHeal = n.getLong("NextChargeHeal");
    tower = n.hasUUID("Tower") ? n.getUUID("Tower") : null;
    exitingUnavailable = n.getBoolean("ExitingUnavailable");
    if (n.contains("ExitDoor")) {
      exitDoor = BlockPos.of(n.getLong("ExitDoor"));
      exitMin = BlockPos.of(n.getLong("ExitMin"));
      exitMax = BlockPos.of(n.getLong("ExitMax"));
      exitFacing = Direction.from3DDataValue(n.getInt("ExitFacing"));
    }
  }

  private ServerLevel level() {
    return (ServerLevel) worker.level();
  }

  boolean approachingShelter() { return active && tower != null && stage < 2; }

  boolean insideShelter() { return active && stage == 2; }

  public static boolean eligible(Lumberton w, BuildingProject p) {
    if (p == null
        || p.purpose != WorksitePurpose.GUARD_TOWER
        || !p.approved
        || !p.ready
        || p.paused
        || w.homeId == null
        || !w.homeId.equals(p.home)
        || !Objects.equals(w.owner, p.owner)) return false;
    if (!w.level().hasChunkAt(p.anchor)
        || !(w.level().getBlockEntity(p.anchor) instanceof Station s)) return false;
    return s.identity.equals(p.totem)
        && s.purpose == WorksitePurpose.GUARD_TOWER
        && Objects.equals(s.owner, w.owner)
        && Objects.equals(s.logisticsHome, w.homeId)
        && !s.recalled;
  }

  private BuildingProject project() {
    return tower == null ? null : WorldData.get(level()).buildings.get(tower);
  }

  /** Only the active, eligible recovery building is an exception to outdoor guard routing. */
  public boolean permits(BlockPos pos) {
    if (!active || !(worker.level() instanceof ServerLevel)) return false;
    if (exitingUnavailable && exitMin != null)
      return new AABB(exitMin, exitMax).inflate(1, 0, 1).contains(Vec3.atCenterOf(pos));
    BuildingProject p = project();
    return eligible(worker, p) && p.bounds(level()).inflate(1, 0, 1).contains(Vec3.atCenterOf(pos));
  }

  public boolean permitsDoor(BlockPos pos) {
    BuildingProject p = project();
    return exitingUnavailable && pos.equals(exitDoor)
        || permits(pos) && p != null && pos.equals(door(p));
  }

  public boolean crossingDoor(BlockPos pos) {
    return (stage == 1 || stage == 4 || exitingUnavailable) && permitsDoor(pos);
  }

  private BlockPos door(BuildingProject p) {
    return BuildingEntrances.settlement(p, level()).door();
  }

  private net.minecraft.world.level.block.state.BlockState doorState(BuildingProject p) {
    return p.template(level()).cells.stream()
        .filter(
            c ->
                c.state().getBlock() instanceof GuardDoor
                    && c.state().getValue(GuardDoor.PART) == 0)
        .findFirst()
        .orElseThrow()
        .state()
        .rotate(p.template(level()).rotationFor(p.front));
  }

  private Vec3 seam(BuildingProject p) {
    return GuardDoor.seam(door(p), doorState(p));
  }

  private Vec3 approach(BuildingProject p, double distance) {
    Vec3 middle = seam(p);
    Vec3 normal = Vec3.atLowerCornerOf(doorState(p).getValue(GuardDoor.FACING).getNormal());
    return distance == 2.5 ? outsideLanding(middle, normal) : middle.add(normal.scale(distance));
  }

  private Vec3 outsideLanding(Vec3 middle, Vec3 normal) {
    for (double distance = 2.5; distance >= 1.5; distance -= .25) {
      Vec3 point = middle.add(normal.scale(distance));
      var body=worker.getDimensions(Pose.STANDING).makeBoundingBox(point);
      if (!level().getBlockCollisions(worker, body).iterator().hasNext()
          && level().getBlockCollisions(worker, body.move(0,-.05,0)).iterator().hasNext()
          && level().getFluidState(BlockPos.containing(point)).isEmpty())
        return point;
    }
    return middle.add(normal.scale(2.5));
  }

  private boolean valid(BuildingProject p) {
    if (!eligible(worker, p)) return false;
    var state = level().getBlockState(door(p));
    if (!(state.getBlock() instanceof GuardDoor) || !GuardDoor.complete(level(), door(p), state))
      return false;
    // Losing either chest half invalidates the service point instead of silently using a partial
    // tower.
    return p.chests(level()).size() == 2
        && p.chests(level()).stream()
            .allMatch(
                pos ->
                    level().hasChunkAt(pos)
                        && level()
                            .getBlockState(pos)
                            .is(net.minecraft.world.level.block.Blocks.CHEST)
                        && Storage.logisticsChest(level(), (Station) level().getBlockEntity(p.anchor), pos)
                        && Storage.handler(level(), pos, (Station) level().getBlockEntity(p.anchor))
                            != null);
  }

  public static boolean healingPotion(ItemStack stack) {
    if (!stack.is(Items.POTION)) return false;
    Potion potion = PotionUtils.getPotion(stack);
    return potion == Potions.HEALING || potion == Potions.STRONG_HEALING;
  }

  private boolean useful(BuildingProject p) {
    Station site = (Station) level().getBlockEntity(p.anchor);
    for (BlockPos pos : p.chests(level())) {
      var stock = Storage.handler(level(), pos, site);
      if (stock == null) continue;
      for (int i = 0; i < stock.getSlots(); i++)
        if (wantsEquipment(stock.getStackInSlot(i))
            || worker.getHealth() < RETURN_HEALTH && healingPotion(stock.getStackInSlot(i))
            || worker.operating() < RETURN_ENERGY
                && WorkerEnergy.fullBottle(stock.getStackInSlot(i))) return true;
    }
    return false;
  }

  public void weaponBroke(Item item) {
    nextWeaponSearch = 0;
  }

  private boolean hasWeapon(boolean bow) {
    for (int i = 0; i < worker.tools.getSlots(); i++) {
      ItemStack stack = worker.tools.getStackInSlot(i);
      if (Inventories.tool(WorkerJob.GUARDINGTON, stack)
          && (bow ? stack.getItem() instanceof BowItem : stack.getItem() instanceof SwordItem))
        return true;
    }
    return false;
  }

  private boolean wantsWeapon(ItemStack stack) {
    return Inventories.tool(WorkerJob.GUARDINGTON, stack)
        && Storage.accepts(worker.tools, stack.copyWithCount(1))
        && (!hasWeapon(false) && stack.getItem() instanceof SwordItem
            || !hasWeapon(true) && stack.getItem() instanceof BowItem);
  }

  private int arrows() {
    int count = 0;
    for (int i=0; i<worker.cargo.getSlots(); i++) {
      ItemStack stack = worker.cargo.getStackInSlot(i);
      if (stack.getItem() instanceof ArrowItem) count += stack.getCount();
    }
    return count;
  }

  private boolean wantsEquipment(ItemStack stack) {
    return wantsWeapon(stack) || stack.getItem() instanceof ArrowItem && arrows()<32
        && Storage.accepts(worker.cargo, stack.copyWithCount(1));
  }

  private boolean hasEquipmentStock(BuildingProject project) {
    Station site = (Station) level().getBlockEntity(project.anchor);
    for (BlockPos chest : project.chests(level())) {
      var stock = Storage.handler(level(), chest, site);
      if (stock != null)
        for (int i = 0; i < stock.getSlots(); i++)
          if (wantsEquipment(stock.getStackInSlot(i))) return true;
    }
    return false;
  }

  private boolean weaponTripAvailable() {
    if ((hasWeapon(false) && hasWeapon(true) && arrows() >= 32)
        || level().getGameTime() < nextWeaponSearch) return false;
    nextWeaponSearch = level().getGameTime() + 40;
    return WorldData.get(level()).buildings.values().stream()
        .filter(p -> eligible(worker, p))
        .sorted(Comparator.comparingDouble(p -> worker.distanceToSqr(Vec3.atCenterOf(p.anchor))))
        .anyMatch(p -> valid(p) && hasEquipmentStock(p));
  }

  private void find() {
    long now = level().getGameTime();
    if (now < nextSearch) return;
    nextSearch = now + 40;
    List<BuildingProject> sites =
        WorldData.get(level()).buildings.values().stream()
            .filter(p -> eligible(worker, p) && rejected.getOrDefault(p.totem, 0L) <= now)
            .sorted(
                Comparator.comparingDouble(p -> worker.distanceToSqr(Vec3.atCenterOf(p.anchor))))
                .filter(this::valid)
            .filter(p -> !weaponsOnly || hasEquipmentStock(p))
            .sorted(Comparator.comparingInt(p -> useful(p) ? 0 : 1))
            .toList();
    BuildingProject fallback = null;
    for (BuildingProject p : sites) {
      if (fallback == null) fallback = p;
      Vec3 outside = approach(p, 2.5);
      var enemy = worker.threats.nearest(16);
      if (enemy != null
          && worker.position().subtract(enemy.position()).dot(outside.subtract(worker.position()))
              < 0
          && worker.distanceToSqr(enemy) < 64) continue;
      tower =
          p.totem; // Permission is scoped while probing this candidate, never changes a committed
      // destination.
      if (!WorldEvents.pathBudget()) {
        tower = null;
        nextSearch = now + 5;
        return;
      }
      var path = worker.getNavigation().createPath(BlockPos.containing(outside), 0);
      if (p.bounds(level()).contains(worker.position())
          || path != null && WorkerMovement.advances(worker, path, BlockPos.containing(outside))) {
        startVisit(p);
        return;
      }
      tower = null;
      rejected.put(p.totem, now + 100);
    }
    // A failed initial path probe must not suppress a physical recovery attempt.
    // Ground navigation can step out of holes and use the normal bounded guard detours.
    if (fallback != null) startVisit(fallback);
  }

  private void startVisit(BuildingProject p) {
    tower = p.totem;
    stage = p.bounds(level()).contains(worker.position()) ? 2 : 0;
    progress = worker.position();
    stalledSince = level().getGameTime();
    exitDoor = door(p);
    exitFacing = doorState(p).getValue(GuardDoor.FACING);
    AABB bounds = p.bounds(level());
    exitMin = BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ);
    exitMax = BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ);
    worker.resetWorkPath();
  }

  private boolean insideDoor(BlockPos doorway, Direction facing) {
    Vec3 normal = Vec3.atLowerCornerOf(facing.getNormal());
    return worker.position().subtract(Vec3.atCenterOf(doorway)).dot(normal) < worker.getBbWidth() / 2;
  }

  private void resumeVisitFromInside() {
    if (level().getGameTime() < nextInteriorCheck) return;
    nextInteriorCheck = level().getGameTime() + 20;
    for (var p : WorldData.get(level()).buildings.values()) {
      if (p.purpose != WorksitePurpose.GUARD_TOWER || !p.ready || !Objects.equals(worker.homeId, p.home)
          || !Objects.equals(worker.owner, p.owner) || !level().hasChunkAt(p.anchor)
          || !p.bounds(level()).contains(worker.position())) continue;
      var doorway = door(p);
      var facing = doorState(p).getValue(GuardDoor.FACING);
      if (worker.getY() < doorway.getY() - .5 || worker.getY() >= doorway.getY() + 3
          || !insideDoor(doorway, facing)) continue;
      active = true;
      startVisit(p);
      // Preserve the exit even if this tower stopped offering service while the guard was inside.
      if (!valid(p)) {
        exitingUnavailable = true;
        tower = null;
        stage = 0;
      } else if (worker.getHealth() >= RETURN_HEALTH && worker.operating() >= RETURN_ENERGY) {
        stage = 3;
      }
      return;
    }
    if (exitDoor != null && new AABB(exitMin, exitMax).contains(worker.position())
        && insideDoor(exitDoor, exitFacing) && level().getBlockState(exitDoor).getBlock() instanceof GuardDoor) {
      active = exitingUnavailable = true;
      tower = null;
      stage = 0;
    }
  }

  boolean availableTower() {
    long now = level().getGameTime();
    return WorldData.get(level()).buildings.values().stream()
        .anyMatch(p -> rejected.getOrDefault(p.totem, 0L) <= now && valid(p)
            && (!weaponsOnly || hasEquipmentStock(p)));
  }

  boolean canHealWithCharge() {
    return worker.getHealth() < RETURN_HEALTH
        && worker.operating() > TownBalance.GUARD_HEAL_RESERVE;
  }

  float healWithCharge() {
    long now = level().getGameTime();
    if (!worker.isAlive() || !canHealWithCharge() || now < nextChargeHeal) return 0;
    nextChargeHeal = now + TownBalance.GUARD_HEAL_TICKS;
    float amount =
        Math.min(
            1,
            Math.min(
                RETURN_HEALTH - worker.getHealth(),
                (worker.operating() - TownBalance.GUARD_HEAL_RESERVE)
                    / (float) TownBalance.GUARD_HEAL_COST));
    float before = worker.getHealth();
    worker.heal(amount);
    if (worker.getHealth() > before + amount) worker.setHealth(before + amount);
    float accepted = Math.max(0, worker.getHealth() - before);
    if (accepted > 0)
      worker.operating(
          worker.operating()
              - Math.min(
                  worker.operating() - TownBalance.GUARD_HEAL_RESERVE,
                  (int) Math.ceil(accepted * TownBalance.GUARD_HEAL_COST)));
    return accepted;
  }

  private boolean passage(BuildingProject p, boolean outside) {
    var claims = passages.computeIfAbsent(level(), ignored -> new HashMap<>());
    long now = level().getGameTime();
    claims
        .entrySet()
        .removeIf(
            e ->
                e.getValue().until < now
                    || !(level().getEntity(e.getValue().guard) instanceof Lumberton live)
                    || !live.isAlive());
    var claim = claims.get(door(p));
    if (claim != null && !claim.guard.equals(worker.getUUID())) {
      Vec3 side =
          Vec3.atLowerCornerOf(doorState(p).getValue(GuardDoor.FACING).getClockWise().getNormal())
              .scale(1.9);
      walk(approach(p, outside ? 2.5 : -2).add(side), "Waiting beside Guard Tower doorway");
      stalledSince = now;
      return false;
    }
    claims.put(door(p), new Passage(worker.getUUID(), now + 40));
    return true;
  }

  private void releasePassage(BuildingProject p) {
    var claims = passages.get(level());
    if (claims != null)
      claims.entrySet().removeIf(e -> e.getValue().guard.equals(worker.getUUID()));
  }

  private void stop() {
    worker.getNavigation().stop();
    ((WorkerMoveControl) worker.getMoveControl()).stop();
  }

  /** Exact center-seam travel near the door avoids one-block path node centering. */
  private boolean walk(Vec3 target, String status) {
    worker.state(status);
    if (worker.position().distanceToSqr(target) < .09) {
      stop();
      return true;
    }
    Vec3 delta = target.subtract(worker.position());
    if (delta.lengthSqr() < 16
        && Math.abs(delta.y) < .25
        && !level()
            .getBlockCollisions(worker, worker.getBoundingBox().expandTowards(delta))
            .iterator()
            .hasNext()) {
      worker.getNavigation().stop();
      ((WorkerMoveControl) worker.getMoveControl()).approach(target);
    } else WorkerMovement.walkGround(worker, BlockPos.containing(target), status);
    return false;
  }

  private Vec3 resting(BuildingProject p) {
    List<UUID> peers =
        level()
            .getEntitiesOfClass(
                Lumberton.class,
                p.bounds(level()).inflate(8),
                w ->
                    w.isGuard() && w.towerVisit.active && Objects.equals(w.towerVisit.tower, tower))
            .stream()
            .map(Lumberton::getUUID)
            .sorted()
            .toList();
    int index = Math.max(0, peers.indexOf(worker.getUUID()));
    int[][] spaces = {{3, 4}, {5, 4}, {1, 3}, {3, 2}, {5, 2}, {1, 1}};
    for (int i = 0; i < spaces.length; i++) {
      int[] at = spaces[(i + index) % spaces.length];
      BlockPos pos =
          p.template(level()).logicalWorld(p.anchor, p.front, new BlockPos(at[0], 0, at[1]));
      Vec3 point = Vec3.atBottomCenterOf(pos);
      AABB box = worker.getDimensions(Pose.STANDING).makeBoundingBox(point);
      if (level().noCollision(worker, box) && level().getEntities(worker, box).isEmpty())
        return point;
    }
    return null;
  }

  private boolean heal() {
    for (int i = 0; i < worker.cargo.getSlots(); i++) {
      ItemStack stack = worker.cargo.getStackInSlot(i);
      if (!healingPotion(stack)) continue;
      if (++potionTicks < 32) {
        worker.showActionItem(Items.POTION);
        worker.state("Drinking healing potion");
        return true;
      }
      var after = LuminaService.exchanged(worker.cargo, i, new ItemStack(Items.GLASS_BOTTLE));
      if (after == null) {
        worker.state("Needs room for empty bottle");
        return true;
      }
      float before = worker.getHealth();
      worker.heal(PotionUtils.getPotion(stack) == Potions.STRONG_HEALING ? 8 : 4);
      if (worker.getHealth() > before) worker.cargo.deserializeNBT(after.serializeNBT());
      potionTicks = 0;
      worker.showActionItem(Items.AIR);
      return true;
    }
    potionTicks = 0;
    return false;
  }

  private static final Map<ServerLevel, Map<UUID, Passage>> chestClaims = new WeakHashMap<>();

  private boolean take(BuildingProject p, int kind) {
    Station site = (Station) level().getBlockEntity(p.anchor);
    for (BlockPos pos : p.chests(level())) {
      var stock = Storage.handler(level(), pos, site);
      if (stock == null) continue;
      for (int slot = 0; slot < stock.getSlots(); slot++) {
        ItemStack item = stock.getStackInSlot(slot);
        var destination = kind == 2 ? worker.tools : worker.cargo;
        if (!(kind == 2
                ? wantsWeapon(item)
                : kind == 3 ? item.getItem() instanceof ArrowItem && arrows()<32
                : kind == 1 ? healingPotion(item) : WorkerEnergy.fullBottle(item))
            || !Storage.accepts(destination, item.copyWithCount(1))) continue;
        var claims = chestClaims.computeIfAbsent(level(), k -> new HashMap<>());
        var other = claims.get(p.totem);
        long now = level().getGameTime();
        if (other != null
            && other.until >= now
            && !other.guard.equals(worker.getUUID())
            && level().getEntity(other.guard) instanceof Lumberton peer
            && peer.isAlive()) {
          Vec3 waiting = resting(p);
          if (waiting != null) walk(waiting, "Waiting for Guard Tower chest");
          return true;
        }
        claims.put(p.totem, new Passage(worker.getUUID(), now + 40));
        // Stand in front of the chest; do not withdraw from the doorway or across a wall.
        Vec3 target =
            Vec3.atBottomCenterOf(
                p.template(level()).logicalWorld(p.anchor, p.front, new BlockPos(2, 0, 4)));
        if (!walk(target, "Collecting Guard Tower supplies")) return true;
        if (worker.distanceToSqr(Vec3.atCenterOf(pos)) > 12.25) return true;
        BuildingProject.move(stock, slot, destination, kind == 3 ? 32-arrows() : 1);
        worker.selectTool();
        LogisticsNetwork.get(worker).changed(level());
        return true;
      }
    }
    return false;
  }

  public boolean tick() {
    boolean spotted = worker.threats.hidingFromCreeper();
    if (!worker.isGuard()
        || !worker.authorized && !spotted
        || worker.isNoAi()
        || worker.packing
        || worker.owner == null
        || worker.homeId == null) return false;
    if (worker.operating() == 0) return false; // Standard shutdown retains the visit and inventory.
    if (spotted) weaponsOnly = false;
    if (!active) resumeVisitFromInside();
    if (!active) {
      boolean urgent = spotted || worker.getHealth() <= RETREAT_HEALTH || worker.emergency.recovering;
      boolean routine =
          worker.operating() <= WorkerEnergy.LOW
              || worker.getHealth() <= worker.getMaxHealth() / 2
                  && worker.threats.nearest(24) == null;
      weaponsOnly = !urgent && !routine;
      if (weaponsOnly && !weaponTripAvailable()) return false;
      active = true;
    }
    BuildingProject p = project();
    if (tower != null && (p == null || !valid(p))) {
      if (exitDoor != null
          && (stage == 2 || stage == 3 || stage == 4)
          && new AABB(exitMin, exitMax).contains(worker.position())) exitingUnavailable = true;
      tower = null;
      stage = 0;
      nextSearch = 0;
    }
    if (exitingUnavailable && exitDoor != null) {
      var state =
          Automatons.GUARD_DOOR.get().defaultBlockState().setValue(GuardDoor.FACING, exitFacing);
      Vec3 outward = Vec3.atLowerCornerOf(exitFacing.getNormal());
      Vec3 middle = GuardDoor.seam(exitDoor, state);
      if (stage == 0) {
        if (walk(middle.add(outward.scale(-2)), "Leaving unavailable Guard Tower")) stage = 1;
        return true;
      }
      if (level().getBlockState(exitDoor).getBlock() instanceof GuardDoor)
        worker.doors.open(exitDoor);
      if (walk(outsideLanding(middle, outward), "Leaving unavailable Guard Tower")) {
        exitingUnavailable = false;
        stage = 0;
        nextSearch = 0;
      }
      return true;
    }
    if (tower == null) find();
    p = project();
    if (p == null) {
      // A failed tower route must not hold patrol during its retry cooldown.
      if (availableTower()) {
        worker.state("Planning route to Guard Tower");
        return true;
      }
      if (spotted) {
        active = false;
        return false;
      }
      if (worker.emergency.recovering) {
        active = false;
        return false;
      }
      if (worker.emergency.retreatFromThreat()) return true;
      if (worker.getHealth() < RETURN_HEALTH && heal()) return true;
      if (worker.operating() < RETURN_ENERGY && worker.energy.drink(false)) return true;
      if (canHealWithCharge()) {
        healWithCharge();
        stop();
        worker.state("Healing with charge - no available Guard Tower");
        return true;
      }
      if (worker.getHealth() < RETURN_HEALTH && worker.healingVisit.tick()) return true;
      active = false;
      return false;
    }
    worker.setTarget(null);
    worker.stopUsingItem();
    long now = level().getGameTime();
    if (spotted && stage >= 3) {
      stage = insideDoor(door(p), doorState(p).getValue(GuardDoor.FACING)) ? 2 : 0;
      releasePassage(p);
    }
    Vec3 destination = approach(p, stage == 1 || stage == 3 ? -2 : 2.5);
    if (progress == null
        || worker.position().distanceToSqr(destination) + .25 < progress.distanceToSqr(destination)) {
      progress = worker.position();
      stalledSince = now;
    }
    if (stage != 2 && now - stalledSince > 200) {
      if (stage >= 3) {
        // A blocked departure must keep permission to use the room and door.
        releasePassage(p);
        stage = insideDoor(door(p), doorState(p).getValue(GuardDoor.FACING)) ? 3 : 4;
        progress = worker.position();
        stalledSince = now;
        worker.resetWorkPath();
        return true;
      }
      rejected.put(tower, now + 200);
      tower = null;
      nextSearch = 0;
      stop();
      return true;
    }
    if (stage == 0) {
      if (walk(approach(p, 2.5), weaponsOnly ? "Collecting weapons and arrows at Guard Tower" : "Retreating to Guard Tower")) {
        stage = 1;
        progress = worker.position();
        stalledSince = now;
      }
      return true;
    }
    if (stage == 1) {
      if (!passage(p, true)) return true;
      worker.doors.open(door(p));
      if (!level().getBlockState(door(p)).getValue(GuardDoor.OPEN)) {
        worker.state("Guard Tower door blocked by danger");
        return true;
      }
      if (walk(approach(p, -2), "Entering Guard Tower")) {
        stage = 2;
        stalledSince = now;
        releasePassage(p);
      }
      return true;
    }
    if (stage == 2) {
      if (spotted) {
        Vec3 rest = resting(p);
        if (rest != null) walk(rest, "Sheltering from Creeper");
        else { stop(); worker.state("Sheltering from Creeper"); }
        worker.doors.closeWhenClear(door(p));
        return true;
      }
      if (take(p, 2) || take(p, 3)) return true;
      if (now >= nextSearch && !useful(p)) {
        nextSearch = now + 100;
        BuildingProject current = p;
        if (WorldData.get(level()).buildings.values().stream()
            .anyMatch(other -> other != current && valid(other) && useful(other))) {
          rejected.put(tower, now + 400);
          tower = null;
          exitingUnavailable = true;
          stage = 0;
          return true;
        }
      }
      if (worker.getHealth() >= RETURN_HEALTH && worker.operating() >= RETURN_ENERGY) {
        stage = 3;
        progress = worker.position();
        stalledSince = now;
        return true;
      }
      Vec3 rest = resting(p);
      if (rest == null) {
        worker.state("Waiting for room in Guard Tower");
        return true;
      }
      if (worker.getHealth() < RETURN_HEALTH && heal()) {
        stop();
        return true;
      }
      if (worker.operating() < RETURN_ENERGY && worker.energy.drink(false)) {
        stop();
        return true;
      }
      if (worker.getHealth() < RETURN_HEALTH && take(p, 1)
          || worker.operating() < RETURN_ENERGY && take(p, 0)) return true;
      if (canHealWithCharge()) {
        healWithCharge();
        stop();
        worker.state("Healing with charge at Guard Tower");
        return true;
      }
      if (walk(rest, "Recovering at Guard Tower"))
        worker.state(
            worker.getHealth() < RETURN_HEALTH
                ? "Guard Tower needs healing potions or Luminall"
                : "Guard Tower needs Luminall bottles");
      return true;
    }
    if (stage >= 3 && (worker.getHealth() < RETURN_HEALTH || worker.operating() < RETURN_ENERGY)) {
      stage = 2;
      releasePassage(p);
      return true;
    }
    if (stage == 3) {
      if (!passage(p, false)) return true;
      if (walk(approach(p, -2), "Leaving Guard Tower")) {
        stage = 4;
        progress = worker.position();
        stalledSince = now;
      }
      return true;
    }
    if (!passage(p, false)) return true;
    worker.doors.open(door(p));
    if (!level().getBlockState(door(p)).getValue(GuardDoor.OPEN)) {
      worker.state("Waiting for safe Guard Tower exit");
      return true;
    }
    if (walk(approach(p, 2.5), "Returning to guard duty")) {
      releasePassage(p);
      active = false;
      tower = null;
      stage = 0;
      worker.resetWorkPath();
    }
    return true;
  }
}
