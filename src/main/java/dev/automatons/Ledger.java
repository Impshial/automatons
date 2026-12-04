package dev.automatons;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/** Server-wide identities and balances, independent of player life and dimension. */
public final class Ledger extends SavedData {
  public final Map<UUID, Integer> lumina = new HashMap<>();
  public final Map<UUID, Integer> luminaThirds = new HashMap<>();
  public final Map<UUID, Double> bottleFractions = new HashMap<>();
  public final Map<UUID, CompoundTag> workers = new HashMap<>();
  public NameRegistry names = new NameRegistry();
  public final Map<UUID, Boolean> homeNames = new HashMap<>();
  public final Map<UUID, CompoundTag> pedestalMoves = new HashMap<>();
  public boolean quarryUpgrade0170;
  public final Set<UUID> quarryRecall0170 = new HashSet<>();
  private boolean namesReconciled;
  public record TestSpeed(int setting, long revision) {}
  public final Map<Integer, TestSpeed> testSpeeds = new HashMap<>();
  public long speedRevision;

  public static Ledger get(MinecraftServer server) {
    Ledger ledger =
        server
            .overworld()
            .getDataStorage()
            .computeIfAbsent(Ledger::load, Ledger::new, "automatons_ledger");
    if (!ledger.namesReconciled) {
      ledger.namesReconciled = true;
      int[] counts = ledger.names.migrate(ledger.workers, server.overworld().random);
      if (!ledger.workers.isEmpty()) ledger.setDirty();
      if (counts[0] > 0 || counts[1] > 0)
        org.slf4j.LoggerFactory.getLogger("automatons.names")
            .info("Name migration: {} assigned, {} legacy conflicts", counts[0], counts[1]);
    }
    return ledger;
  }

  public static Ledger load(CompoundTag n) {
    Ledger data = new Ledger();
    data.speedRevision = n.getLong("SpeedRevision");
    for (Tag value : n.getList("TestSpeeds", 10)) {
      CompoundTag speed = (CompoundTag) value;
      data.testSpeeds.put(speed.getInt("Job"), new TestSpeed(
          Math.max(1, Math.min(5, speed.getInt("Setting"))), speed.getLong("Revision")));
    }
    data.quarryUpgrade0170 = n.getBoolean("QuarryUpgrade0170");
    for (Tag v : n.getList("QuarryRecall0170", Tag.TAG_INT_ARRAY))
      data.quarryRecall0170.add(NbtUtils.loadUUID(v));
    if (n.getInt(LuminaUnits.KEY) < LuminaUnits.VERSION) {
      for (Tag t : n.getList("Balances", 10)) {
        CompoundTag c = (CompoundTag) t;
        double fraction = c.getDouble("BottleFraction");
        fraction = Double.isFinite(fraction) ? Math.max(0, Math.min(1, fraction)) : 0;
        long whole =
            2
                * (Math.max(0L, c.getInt("Points")) * 3
                    + Math.max(0, Math.min(2, c.getInt("Thirds"))));
        double doubled = fraction * 2;
        whole = Math.min(Integer.MAX_VALUE * 3L + 2, whole + (int) doubled);
        c.putInt("Points", (int) (whole / 3));
        c.putInt("Thirds", (int) (whole % 3));
        c.putDouble("BottleFraction", doubled - (int) doubled);
      }
      LuminaUnits.stamp(n);
      data.setDirty();
    }
    for (Tag t : n.getList("Balances", 10)) {
      CompoundTag c = (CompoundTag) t;
      if (c.hasUUID("Player")) {
        data.lumina.put(c.getUUID("Player"), Math.max(0, c.getInt("Points")));
        data.luminaThirds.put(c.getUUID("Player"), Math.max(0, Math.min(2, c.getInt("Thirds"))));
        double fraction = c.getDouble("BottleFraction");
        data.bottleFractions.put(
            c.getUUID("Player"),
            Double.isFinite(fraction) ? Math.max(0, Math.min(.999999999, fraction)) : 0);
      }
    }
    for (Tag t : n.getList("Workers", 10)) {
      CompoundTag c = (CompoundTag) t;
      if (c.hasUUID("Id")) {
        LuminaUnits.migrate(c.getCompound("Energy"), "Operating", "Service");
        data.workers.put(c.getUUID("Id"), c.copy());
      }
    }
    for (Tag t : n.getList("PedestalMoves", 10)) {
      CompoundTag c = (CompoundTag) t;
      if (c.hasUUID("Id")) data.pedestalMoves.put(c.getUUID("Id"), c.copy());
    }
    data.names = NameRegistry.load(n.getCompound("Names"));
    for (Tag t : n.getList("HomeNames", 10)) {
      CompoundTag c = (CompoundTag) t;
      if (c.hasUUID("Id")) data.homeNames.put(c.getUUID("Id"), c.getBoolean("Show"));
    }
    return data;
  }

  @Override
  public CompoundTag save(CompoundTag n) {
    n.putInt("Version", 4);
    n.putLong("SpeedRevision", speedRevision);
    ListTag speeds = new ListTag();
    testSpeeds.forEach((job, rate) -> {
      CompoundTag speed = new CompoundTag();
      speed.putInt("Job", job);
      speed.putInt("Setting", rate.setting());
      speed.putLong("Revision", rate.revision());
      speeds.add(speed);
    });
    n.put("TestSpeeds", speeds);
    n.putBoolean("QuarryUpgrade0170", quarryUpgrade0170);
    ListTag recalls = new ListTag();
    quarryRecall0170.forEach(id -> recalls.add(NbtUtils.createUUID(id)));
    n.put("QuarryRecall0170", recalls);
    LuminaUnits.stamp(n);
    n.put("Names", names.save());
    ListTag moves = new ListTag();
    pedestalMoves.forEach(
        (id, value) -> {
          CompoundTag c = value.copy();
          c.putUUID("Id", id);
          moves.add(c);
        });
    n.put("PedestalMoves", moves);
    ListTag homes = new ListTag();
    homeNames.forEach(
        (id, show) -> {
          CompoundTag c = new CompoundTag();
          c.putUUID("Id", id);
          c.putBoolean("Show", show);
          homes.add(c);
        });
    n.put("HomeNames", homes);
    ListTag balances = new ListTag();
    lumina.forEach(
        (id, points) -> {
          CompoundTag c = new CompoundTag();
          c.putUUID("Player", id);
          c.putInt("Points", points);
          c.putInt("Thirds", luminaThirds.getOrDefault(id, 0));
          c.putDouble("BottleFraction", bottleFractions.getOrDefault(id, 0d));
          balances.add(c);
        });
    n.put("Balances", balances);
    ListTag entries = new ListTag();
    workers.values().forEach(c -> entries.add(c.copy()));
    n.put("Workers", entries);
    return n;
  }
}
