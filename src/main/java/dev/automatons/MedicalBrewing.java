package dev.automatons;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraftforge.items.wrapper.InvWrapper;

/** Workers load vanilla slots. The block entity owns its timers, recipe, fuel and result. */
final class MedicalBrewing {
  private final Lumberton w;
  private final MedicalClaim claim;
  private BlockPos stand, upgradingAt;
  private final Map<BlockPos, Long> avoid = new HashMap<>();
  private long next, moved;
  private net.minecraft.world.phys.Vec3 progress;

  MedicalBrewing(Lumberton w) {
    this.w = w;
    claim = new MedicalClaim(w);
  }

  boolean assigned() {
    return stand != null;
  }

  void release() {
    claim.release();
    stand = null;
    upgradingAt = null;
    progress = null;
    next = 0;
  }

  static int time(BrewingStandBlockEntity be) {
    return be.saveWithoutMetadata().getShort("BrewTime");
  }

  private boolean have(Station site, Predicate<ItemStack> p) {
    return Infirmary.slot(w.cargo, p) >= 0 || Infirmary.count(site, p) > 0;
  }

  private BlockPos water(Station site) {
    var level = w.level();
    for (BlockPos p : Infirmary.fixtures(site, "water"))
      if (level.hasChunkAt(p) && level.getBlockState(p).is(Blocks.WATER_CAULDRON)) return p;
    // Only draw from a nearby source at this worksite. A dry cauldron needs water bottles or
    // refilling.
    for (BlockPos p :
        BlockPos.betweenClosed(
            site.getBlockPos().offset(-4, -1, -4), site.getBlockPos().offset(4, 1, 4)))
      if (level.hasChunkAt(p)
          && level.getBlockState(p).is(Blocks.WATER)
          && level.getFluidState(p).is(FluidTags.WATER)
          && level.getFluidState(p).isSource()) return p.immutable();
    return null;
  }

  private boolean fill(Station site) {
    var source = water(site);
    if (source == null) return false;
    int slot = Infirmary.slot(w.cargo, s -> s.is(Items.GLASS_BOTTLE));
    if (slot < 0) return Infirmary.fetch(w, site, s -> s.is(Items.GLASS_BOTTLE), 3);
    var filled = LuminaService.exchanged(w.cargo, slot, Infirmary.bottle(Potions.WATER));
    if (filled == null) return false;
    if (w.travelTo(source, "Preparing water bottles", "Filling water bottle")) {
      var state = w.level().getBlockState(source);
      if (state.is(Blocks.WATER_CAULDRON))
        LayeredCauldronBlock.lowerFillLevel(state, w.level(), source);
      else if (!state.is(Blocks.WATER) || !state.getFluidState().isSource()) return false;
      w.cargo.deserializeNBT(filled.serializeNBT());
      w.level().gameEvent(w, GameEvent.FLUID_PICKUP, source);
      w.swing(InteractionHand.MAIN_HAND);
    }
    return true;
  }

  private boolean load(
      Station site, BrewingStandBlockEntity be, int slot, Predicate<ItemStack> test) {
    int from = Infirmary.slot(w.cargo, test);
    if (from < 0) return Infirmary.fetch(w, site, test, 1);
    if (!w.travelTo(stand, "Traveling to brewing stand", "Loading brewing stand")) return true;
    if (!be.getItem(slot).isEmpty() || !be.canPlaceItem(slot, w.cargo.getStackInSlot(from)))
      return false;
    be.setItem(slot, w.cargo.extractItem(from, 1, false));
    be.setChanged();
    w.swing(InteractionHand.MAIN_HAND);
    return true;
  }

  private boolean service(Station site, BrewingStandBlockEntity be) {
    var tag = be.saveWithoutMetadata();
    if (tag.getShort("BrewTime") > 0) return false;
    boolean fuel = tag.getByte("Fuel") > 0 || be.getItem(4).is(Items.BLAZE_POWDER);
    boolean canFuel = fuel || have(site, s -> s.is(Items.BLAZE_POWDER));
    Predicate<ItemStack> regular = s -> Infirmary.potion(s, Potions.HEALING);
    Predicate<ItemStack> strong = s -> Infirmary.potion(s, Potions.STRONG_HEALING);
    int regularStock = Infirmary.count(site, regular), strongStock = Infirmary.count(site, strong);
    boolean upgrade =
        strongStock < regularStock && canFuel && have(site, s -> s.is(Items.GLOWSTONE_DUST));
    int empty = -1, water = -1, awkward = -1, healing = -1, collect = -1;
    for (int i = 0; i < 3; i++) {
      var s = be.getItem(i);
      if (s.isEmpty()) empty = i;
      else if (Infirmary.potion(s, Potions.WATER)) water = i;
      else if (Infirmary.potion(s, Potions.AWKWARD)) awkward = i;
      else if (regular.test(s)) healing = i;
      else if (strong.test(s)) collect = i;
      else return false;
    }
    if (!be.getItem(3).isEmpty()) {
      // A preloaded or interrupted vanilla batch can resume when fuel arrives.
      if (!fuel && canFuel) return load(site, be, 4, s -> s.is(Items.BLAZE_POWDER));
      return false;
    }
    if (healing >= 0 && (!upgrade || awkward >= 0 || water >= 0)) collect = healing;
    if (collect >= 0) {
      var item = be.getItem(collect);
      if (!Storage.accepts(w.cargo, item)
          || Infirmary.storage(site).values().stream().noneMatch(h -> Storage.accepts(h, item)))
        return false;
      if (w.travelTo(stand, "Traveling to brewing stand", "Collecting healing potions")) {
        BuildingProject.move(new InvWrapper(be), collect, w.cargo, 1);
        w.swing(InteractionHand.MAIN_HAND);
      }
      return true;
    }
    // A stored regular surplus can be strengthened even when no fresh wart or melon remains.
    boolean carryingInput = stand.equals(upgradingAt) && Infirmary.slot(w.cargo, regular) >= 0;
    if (empty >= 0
        && awkward < 0
        && water < 0
        && strongStock < Infirmary.RESERVE
        && upgrade
        && (regularStock > Infirmary.RESERVE || carryingInput)) {
      if (!fuel) return load(site, be, 4, s -> s.is(Items.BLAZE_POWDER));
      upgradingAt = stand;
      if (load(site, be, empty, regular)) return true;
    }
    upgradingAt = null;
    if (healing < 0
        && awkward < 0
        && water < 0
        && (!have(site, s -> s.is(Items.NETHER_WART))
            || !have(site, s -> s.is(Items.GLISTERING_MELON_SLICE))
            || !have(site, s -> Infirmary.potion(s, Potions.WATER))
                && (water(site) == null || !have(site, s -> s.is(Items.GLASS_BOTTLE)))))
      return false;
    if (!canFuel) return false;
    if (!fuel) return load(site, be, 4, s -> s.is(Items.BLAZE_POWDER));
    if (healing >= 0) return load(site, be, 3, s -> s.is(Items.GLOWSTONE_DUST));
    if (awkward >= 0) return load(site, be, 3, s -> s.is(Items.GLISTERING_MELON_SLICE));
    if (empty >= 0
        && have(site, s -> s.is(Items.NETHER_WART))
        && have(site, s -> s.is(Items.GLISTERING_MELON_SLICE))) {
      if (have(site, s -> Infirmary.potion(s, Potions.WATER))) {
        if (load(site, be, empty, s -> Infirmary.potion(s, Potions.WATER))) return true;
      } else if (fill(site)) return true;
    }
    return water >= 0 && load(site, be, 3, s -> s.is(Items.NETHER_WART));
  }

  void tick(Station site) {
    var l = (ServerLevel) w.level();
    long now = l.getGameTime();
    if (now < next) {
      if (w.patientBed.active()) w.patientBed.idle();
      return;
    }
    next = now + 5;
    // Field empties and finished doses go back through live chest handlers.
    for (int i = 0; i < w.cargo.getSlots(); i++) {
      var stack = w.cargo.getStackInSlot(i);
      if (upgradingAt != null
          && upgradingAt.equals(stand)
          && Infirmary.potion(stack, Potions.HEALING)) continue;
      if ((GuardTowerVisit.healingPotion(stack)
              || stack.is(Items.BUCKET)
              || stack.is(Items.MILK_BUCKET)
              || stack.is(Items.GLASS_BOTTLE) && (water(site) == null || stand == null))
          && Infirmary.store(w, site, i)) {
        claim.release();
        stand = null;
        return;
      }
    }
    List<BlockPos> stands = new ArrayList<>(Infirmary.fixtures(site, "brewing_stands"));
    // Finish existing batches before spending a fuel item to open another stand.
    stands.sort(
        Comparator.comparingInt(
                (BlockPos p) -> {
                  if (p.equals(stand)) return 0;
                  if (l.hasChunkAt(p) && l.getBlockEntity(p) instanceof BrewingStandBlockEntity be)
                    for (int i = 0; i < 3; i++) if (!be.getItem(i).isEmpty()) return 1;
                  return 2;
                })
            .thenComparingDouble(p -> p.distToCenterSqr(w.position())));
    boolean active = false;
    for (var pos : stands) {
      if (!l.hasChunkAt(pos) || !(l.getBlockEntity(pos) instanceof BrewingStandBlockEntity be))
        continue;
      if (time(be) > 0) {
        active = true;
        continue;
      }
      if (now < avoid.getOrDefault(pos, 0L) || !claim.take(pos)) continue;
      if (!pos.equals(stand) || progress == null || progress.distanceToSqr(w.position()) > .25) {
        progress = w.position();
        moved = now;
      } else if (now - moved > 140) {
        avoid.put(pos, now + 200);
        continue;
      }
      stand = pos;
      if (service(site, be)) return;
    }
    claim.release();
    stand = null;
    upgradingAt = null;
    if (!active && w.patientBed.idle()) return;
    var waiting =
        site.project()
            .template(l)
            .feature(site.getBlockPos(), site.project().front, "waiting", site.getBlockPos());
    if (WorkerMovement.walk(w, waiting, "Returning to Infirmary"))
      w.state(active ? "Brewing healing potions" : "Waiting for patients or brewing supplies");
  }
}
