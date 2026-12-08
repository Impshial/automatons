package dev.automatons;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Field visits change only the patient's health or curable effects. */
final class Healing {
  private final Lumberton w;
  private final MedicalClaim claim;
  final MedicalBrewing brewing;
  private final Map<UUID, Long> rejected = new HashMap<>();
  private final Map<BlockPos, Long> blockedChests = new HashMap<>();
  private BlockPos chestGoal;
  private Vec3 chestProgress;
  private long chestMovedAt;
  private UUID patient;
  boolean responding() { return patient != null; }
  private long searchAt, movedAt, started = -1;
  private Vec3 progress;
  private int lastTick = -1;
  private ItemStack administering = ItemStack.EMPTY;

  Healing(Lumberton w) {
    this.w = w;
    claim = new MedicalClaim(w);
    brewing = new MedicalBrewing(w);
  }

  static boolean harmful(Lumberton p) {
    ItemStack milk = new ItemStack(Items.MILK_BUCKET);
    return p.getActiveEffects().stream()
        .anyMatch(
            e ->
                e.getEffect().getCategory() == MobEffectCategory.HARMFUL && e.isCurativeItem(milk));
  }

  static boolean injured(Lumberton p) {
    return p.getHealth() < p.getMaxHealth() && p.getHealth() <= p.getMaxHealth() * .8f;
  }

  static boolean eligible(Lumberton p, Station site) {
    return p.isAlive()
        && !p.packing
        && !p.patientBed.lying()
        && Infirmary.member(p, site)
        && (injured(p) || harmful(p));
  }

  private void forget() {
    claim.release();
    patient = null;
    started = -1;
    administering = ItemStack.EMPTY;
    progress = null;
  }

  void interrupt() {
    forget();
    brewing.release();
    searchAt = 0;
    chestGoal = null;
    blockedChests.clear();
  }

  void endTick() {
    if (w.tickCount != lastTick && (patient != null || brewing.assigned())) interrupt();
  }

  boolean chestAvailable(BlockPos pos) {
    return w.level().getGameTime() >= blockedChests.getOrDefault(pos, 0L);
  }

  boolean reachChest(BlockPos pos, String action) {
    if (w.travelTo(pos, "Returning to Infirmary", action)) {
      chestGoal = null;
      return true;
    }
    long now = w.level().getGameTime();
    if (!pos.equals(chestGoal) || w.position().distanceToSqr(chestProgress) > .25) {
      chestGoal = pos;
      chestProgress = w.position();
      chestMovedAt = now;
    } else if (now - chestMovedAt >= 120) {
      blockedChests.put(pos, now + 200);
      chestGoal = null;
    }
    return false;
  }

  private List<Predicate<ItemStack>> options(Lumberton p) {
    List<Predicate<ItemStack>> choices = new ArrayList<>(3);
    if (injured(p)) {
      boolean strong = p.getMaxHealth() - p.getHealth() >= 8;
      choices.add(s -> Infirmary.potion(s, strong ? Potions.STRONG_HEALING : Potions.HEALING));
      choices.add(s -> Infirmary.potion(s, strong ? Potions.HEALING : Potions.STRONG_HEALING));
    }
    if (harmful(p)) choices.add(s -> s.is(Items.MILK_BUCKET));
    return choices;
  }

  private int carried(Lumberton p) {
    for (var choice : options(p)) {
      int slot = Infirmary.slot(w.cargo, choice);
      if (slot >= 0) return slot;
    }
    return -1;
  }

  private void choose(Station site, long now) {
    ServerLevel l = (ServerLevel) w.level();
    var home = WorldData.get(l).homes.get(w.homeId).pos();
    AABB region =
        new AABB(
            home.getX() - 128,
            l.getMinBuildHeight(),
            home.getZ() - 128,
            home.getX() + 129,
            l.getMaxBuildHeight(),
            home.getZ() + 129);
    rejected.values().removeIf(t -> t <= now);
    var patients =
        l.getEntitiesOfClass(
            Lumberton.class,
            region,
            p ->
                eligible(p, site)
                    && !rejected.containsKey(p.getUUID())
                    && claim.available(p.getUUID()));
    patients.sort(
        Comparator.comparingInt((Lumberton p) -> p.getHealth() <= p.getMaxHealth() * .25f ? 0 : 1)
            .thenComparingDouble(p -> p.getHealth() / p.getMaxHealth())
            .thenComparingDouble(w::distanceToSqr));
    for (var p : patients) {
      if (carried(p) < 0 && options(p).stream().noneMatch(test -> Infirmary.count(site, test) > 0))
        continue;
      if (!p.getUUID().equals(patient)) {
        forget();
        patient = p.getUUID();
      }
      claim.take(patient);
      return;
    }
    forget();
  }

  void tick(Station site) {
    lastTick = w.tickCount;
    ServerLevel l = (ServerLevel) w.level();
    if (!Infirmary.member(w, site) || l.isThundering()
        || Threats.afterDusk(l) && !(responding() && Housing.residence(w) != null)) {
      interrupt();
      w.state("Waiting at Infirmary");
      return;
    }
    long now = l.getGameTime();
    if (now >= searchAt) {
      w.state("Checking patients");
      choose(site, now);
      searchAt = now + 20;
    }
    if (patient != null) {
      var target = l.getEntity(patient);
      if (target instanceof Lumberton p && eligible(p, site) && claim.take(patient)) {
        brewing.release();
        if (progress == null || progress.distanceToSqr(w.position()) > .25) {
          progress = w.position();
          movedAt = now;
        }
        if (now - movedAt < 140 && treat(site, p, now)) return;
        rejected.put(patient, now + 160);
      }
      forget();
      searchAt = 0;
    }
    brewing.tick(site);
  }

  private boolean treat(Station site, Lumberton p, long now) {
    int slot = carried(p);
    if (slot < 0) {
      started = -1;
      for (var choice : options(p)) if (Infirmary.fetch(w, site, choice, 1)) return true;
      int empty = Infirmary.slot(w.cargo, s -> s.is(Items.GLASS_BOTTLE) || s.is(Items.BUCKET));
      return empty >= 0 && Infirmary.store(w, site, empty);
    }
    if (w.distanceToSqr(p) > 6.25 || !w.hasLineOfSight(p)) {
      started = -1;
      // The block-work reach can extend past arm's length. Walk to a neighboring floor.
      var feet = p.blockPosition();
      var near =
          net.minecraft.core.Direction.Plane.HORIZONTAL.stream()
              .map(feet::relative)
              .filter(q -> WorkerMovement.standingPoint(w, q) != null)
              .min(Comparator.comparingDouble(q -> q.distToCenterSqr(w.position())))
              .orElse(feet);
      WorkerMovement.walk(w, near, "Traveling to " + p.getDisplayName().getString());
      return true;
    }
    var item = w.cargo.getStackInSlot(slot);
    boolean milk = item.is(Items.MILK_BUCKET);
    w.getNavigation().stop();
    w.getLookControl().setLookAt(p);
    w.showActionItem(item);
    w.state(milk ? "Administering milk" : "Administering healing potion");
    if (started < 0 || !ItemStack.isSameItemSameTags(item, administering)) {
      started = now;
      administering = item.copy();
      w.swing(InteractionHand.MAIN_HAND);
    }
    if (now - started < w.speed.duration(16)) return true;
    var after =
        LuminaService.exchanged(
            w.cargo, slot, new ItemStack(milk ? Items.BUCKET : Items.GLASS_BOTTLE));
    if (after == null || !eligible(p, site)) return false;
    if (milk) {
      if (!harmful(p) || !p.curePotionEffects(item)) return false;
    } else {
      if (!injured(p)) return false;
      p.heal(Infirmary.potion(item, Potions.STRONG_HEALING) ? 8 : 4);
    }
    w.cargo.deserializeNBT(after.serializeNBT());
    forget();
    searchAt = 0;
    return true;
  }
}
