package dev.automatons;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraftforge.items.IItemHandler;

/** Authored service points and the contents of the two physical double chests. */
final class Infirmary {
  static final int RESERVE = 9;

  enum Supply {
    BOTTLES(Items.GLASS_BOTTLE, 9),
    WATER(Items.POTION, 6),
    WART(Items.NETHER_WART, 6),
    MELON(Items.GLISTERING_MELON_SLICE, 6),
    GLOWSTONE(Items.GLOWSTONE_DUST, 3),
    FUEL(Items.BLAZE_POWDER, 2),
    MILK(Items.MILK_BUCKET, 3);
    final Item item;
    final int target;

    Supply(Item item, int target) {
      this.item = item;
      this.target = target;
    }

    boolean matches(ItemStack stack) {
      return this == WATER ? potion(stack, Potions.WATER) : stack.is(item);
    }
  }

  static boolean potion(ItemStack s, Potion type) {
    return s.is(Items.POTION)
        && PotionUtils.getPotion(s) == type
        && PotionUtils.getCustomEffects(s).isEmpty();
  }

  static ItemStack bottle(Potion type) {
    return PotionUtils.setPotion(new ItemStack(Items.POTION), type);
  }

  static boolean medicine(ItemStack s) {
    return potion(s, Potions.HEALING)
        || potion(s, Potions.STRONG_HEALING)
        || s.is(Items.MILK_BUCKET);
  }

  static boolean member(Lumberton w, Station s) {
    if (!(w.level() instanceof ServerLevel l)
        || s == null
        || s.getLevel() != l
        || s.purpose != WorksitePurpose.INFIRMARY
        || s.isRemoved()
        || !s.worksiteReady()
        || s.recalled
        || s.project().paused
        || !s.project().approved
        || w.homeId == null
        || !w.homeId.equals(s.logisticsHome)
        || !w.homeId.equals(s.project().home)
        || !Objects.equals(w.owner, s.owner)
        || !Objects.equals(w.owner, s.project().owner)
        || !w.homeDimension.isEmpty()
            && !w.homeDimension.equals(l.dimension().location().toString())) return false;
    var home = WorldData.get(l).homes.get(w.homeId);
    return home != null
        && home.exists()
        && !home.recalled()
        && Objects.equals(home.owner(), w.owner)
        && PedestalNetworks.contains(home.pos(), s.getBlockPos())
        && PedestalNetworks.contains(home.pos(), w.blockPosition());
  }

  static List<BlockPos> fixtures(Station site, String key) {
    var project = site.project();
    var template = project.template((ServerLevel) site.getLevel());
    List<BlockPos> positions = new ArrayList<>();
    for (var p : template.worksite().getAsJsonArray(key))
      positions.add(
          template.logicalWorld(project.anchor, project.front, BuildingTemplate.point(p)));
    return positions;
  }

  static Map<BlockPos, IItemHandler> storage(Station site) {
    ServerLevel level = (ServerLevel) site.getLevel();
    Map<BlockPos, IItemHandler> result = new LinkedHashMap<>();
    if (!site.worksiteReady() || site.purpose != WorksitePurpose.INFIRMARY) return result;
    for (var pos : site.project().chests(level)) {
      if (!level.hasChunkAt(pos) || !Storage.canonical(level, pos).equals(pos)) continue;
      var h = site.project().handler(level, pos);
      if (h != null) result.put(pos, h);
    }
    return result;
  }

  static int count(IItemHandler stock, Predicate<ItemStack> match) {
    int n = 0;
    for (int i = 0; i < stock.getSlots(); i++) {
      var s = stock.getStackInSlot(i);
      if (match.test(s)) n += s.getCount();
    }
    return n;
  }

  static int count(Station site, Predicate<ItemStack> match) {
    return storage(site).values().stream().mapToInt(h -> count(h, match)).sum();
  }

  static int slot(IItemHandler h, Predicate<ItemStack> match) {
    for (int i = 0; i < h.getSlots(); i++) if (match.test(h.getStackInSlot(i))) return i;
    return -1;
  }

  /** True while travelling or after a transfer. All calls run on the logical server. */
  static boolean fetch(Lumberton w, Station site, Predicate<ItemStack> match, int limit) {
    for (var chest : storage(site).entrySet()) {
      if (!w.healing.chestAvailable(chest.getKey())) continue;
      var stock = chest.getValue();
      int slot = slot(stock, s -> match.test(s) && Storage.accepts(w.cargo, s.copyWithCount(1)));
      if (slot < 0) continue;
      if (w.healing.reachChest(chest.getKey(), "Restocking medical supplies")) {
        BuildingProject.move(stock, slot, w.cargo, limit);
        w.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
      }
      return true;
    }
    return false;
  }

  static boolean store(Lumberton w, Station site, int slot) {
    ItemStack item = w.cargo.getStackInSlot(slot);
    for (var chest : storage(site).entrySet()) {
      if (!w.healing.chestAvailable(chest.getKey()) || !Storage.accepts(chest.getValue(), item))
        continue;
      if (w.healing.reachChest(chest.getKey(), "Storing " + item.getHoverName().getString())) {
        BuildingProject.move(w.cargo, slot, chest.getValue(), item.getCount());
        w.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
      }
      return true;
    }
    return false;
  }
}
