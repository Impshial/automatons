package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The two saved UUID slots on the building are the authoritative residence records. */
@Mod.EventBusSubscriber(modid = Automatons.ID)
public final class Housing {
  static final int REST_MILLI_LUMINA_PER_TICK = 5;

  @SubscribeEvent
  public static void tick(TickEvent.LevelTickEvent event) {
    if (event.phase == TickEvent.Phase.END && event.level instanceof ServerLevel level
        && level.getGameTime() % 100 == 0) reconcile(level);
  }

  private static boolean belongs(CompoundTag record, BuildingProject house) {
    return record != null && !record.getBoolean("Armored") && !record.getString("State").equals("Destroyed")
        && record.hasUUID("HomeId") && record.getUUID("HomeId").equals(house.home)
        && record.hasUUID("Owner") && record.getUUID("Owner").equals(house.owner);
  }

  static void reconcile(ServerLevel level) {
    var data = WorldData.get(level);
    var homes = data.residences;
    homes.clear();
    var houses = data.buildings.values().stream().filter(p -> p.purpose == WorksitePurpose.HOUSE).toList();
    if (houses.isEmpty()) return;
    var records = Ledger.get(level.getServer()).workers;
    // Keep existing slots (including during repair, packing or chunk unload) before filling vacancies.
    for (var house : houses) {
      for (int i = 0; i < house.residents.length; i++) {
        UUID id = house.residents[i];
        if (id == null) continue;
        if (belongs(records.get(id), house) && homes.putIfAbsent(id, house) == null) continue;
        house.residents[i] = null;
        data.setDirty();
      }
    }
    for (var house : houses) {
      if (!house.ready || house.home == null || house.residents[0] != null && house.residents[1] != null) continue;
      var candidates = new ArrayList<UUID>();
      records.forEach((id, record) -> {
        if (!homes.containsKey(id) && belongs(record, house) && record.getString("State").equals("Deployed"))
          candidates.add(id);
      });
      for (int slot = 0; slot < house.residents.length && !candidates.isEmpty(); slot++) {
        if (house.residents[slot] != null) continue;
        UUID id = candidates.remove(level.random.nextInt(candidates.size()));
        house.residents[slot] = id;
        homes.put(id, house);
        data.setDirty();
      }
    }
  }

  static BuildingProject residence(Lumberton worker) {
    if (!(worker.level() instanceof ServerLevel level)) return null;
    var data = WorldData.get(level);
    var house = data.residences.get(worker.getUUID());
    return house != null && house.ready && house.home != null && house.home.equals(worker.homeId)
        && Objects.equals(house.owner, worker.owner) && data.buildings.get(house.totem) == house ? house : null;
  }

  static BlockPos restPosition(ServerLevel level, BuildingProject house, int slot) {
    return house.template(level).feature(house.anchor, house.front, slot == 0 ? "rest1" : "rest2", house.anchor);
  }

  static BlockPos restPosition(Lumberton w, BuildingProject house) {
    return restPosition((ServerLevel) w.level(), house, w.getUUID().equals(house.residents[0]) ? 0 : 1);
  }

  static boolean recharge(Lumberton w) {
    if (!(w.level() instanceof ServerLevel level) || !Threats.afterDusk(level) || level.isThundering()
        || !(w.threats.restingAtHome() || w.operating() == 0)) return false;
    var house = residence(w);
    if (house == null) return false;
    BlockPos feet = restPosition(w, house);
    if (w.position().distanceToSqr(Vec3.atBottomCenterOf(feet)) >= .49
        || !level.hasChunkAt(house.anchor) || !ShelterFinder.enclosed(w, feet)) return false;
    passiveCharge(w, level.getGameTime());
    return true;
  }

  static void passiveCharge(Lumberton w, long gameTime) {
    if (w.lastHouseChargeTick == gameTime) return;
    w.lastHouseChargeTick = gameTime;
    w.operating(w.operating() + REST_MILLI_LUMINA_PER_TICK);
  }
}
