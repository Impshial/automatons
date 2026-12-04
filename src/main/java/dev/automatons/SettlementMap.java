package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.network.*;

/** Read-only owner-scoped map projection. Never loads chunks, inventories or worker AI. */
public final class SettlementMap {
  public static final int UPDATE_TICKS = 100, LIMIT = 512;
  public record Query() {}
  private static final Map<ServerPlayer, Long> nextQuery = new WeakHashMap<>();

  public static void register() {
    Network.CHANNEL.registerMessage(7, Query.class, (q, b) -> {}, b -> new Query(), (q, context) -> {
      var c = context.get();
      c.enqueueWork(() -> {
        ServerPlayer player = c.getSender();
        if (player == null) return;
        long now = player.server.overworld().getGameTime();
        if (now < nextQuery.getOrDefault(player, Long.MIN_VALUE)) return;
        nextQuery.put(player, now + UPDATE_TICKS);
        send(player, snapshot(player.serverLevel(), player.getUUID()), 10);
      });
      c.setPacketHandled(true);
    }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
  }

  private static void send(ServerPlayer player, CompoundTag data, int kind) {
    Network.CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new Network.ClientData(kind, 0, data));
  }

  public static boolean visibleWorker(CompoundTag record, UUID owner, String dimension) {
    return record.hasUUID("Owner") && owner.equals(record.getUUID("Owner"))
        && record.hasUUID("Id") && "Deployed".equals(record.getString("State"))
        && record.contains("Position") && dimension.equals(record.getString("Dimension"));
  }

  public static CompoundTag worker(CompoundTag record, Lumberton live) {
    var row = marker("worker:" + record.getUUID("Id"), "worker",
        live == null ? BlockPos.of(record.getLong("Position")) : live.blockPosition(),
        live == null ? WorkerNames.recordName(record) : live.getDisplayName().getString());
    row.putUUID("Worker", record.getUUID("Id"));
    int job = live == null ? record.getInt("Job") : live.job();
    row.putString("Profession", WorkerJob.name(job));
    row.putBoolean("Live", live != null);
    if (live != null) row.putInt("EntityId", live.getId());
    row.putFloat("Health", live == null ? record.getFloat("Health") : live.getHealth());
    row.putFloat("MaxHealth", live == null ? record.getFloat("MaxHealth") : live.getMaxHealth());
    row.putFloat("Charge", (live == null ? record.getCompound("Energy").getInt("Operating") : live.operating()) / 1000f);
    row.putFloat("MaxCharge", (live != null ? live.chargeCapacity()
        : record.contains("ChargeCapacity") ? record.getInt("ChargeCapacity") : WorkerEnergy.CAPACITY) / 1000f);
    row.putString("Status", live == null ? record.getString("Status") : live.status());
    int alerts = live == null ? record.getInt("Alerts") : live.alerts;
    String issue = live == null ? "" : live.workIssue.getString("Reason");
    row.putString("Issue", issue);
    // WOOD and COMPLETE are ordinary idle states, not intervention warnings.
    row.putBoolean("Problem", !issue.isBlank() || (alerts & (1 | 4 | 16 | 64)) != 0
        || row.getFloat("Health") < row.getFloat("MaxHealth") * .5f
        || row.getFloat("Charge") <= WorkerEnergy.LOW / 1000f);
    return row;
  }

  public static CompoundTag snapshot(ServerLevel level, UUID owner) {
    var result = new CompoundTag();
    String dimension = level.dimension().location().toString();
    result.putString("Dimension", dimension);
    var markers = new ListTag(); var areas = new ListTag();
    result.put("Markers", markers); result.put("Areas", areas);
    var world = WorldData.get(level);
    for (var entry : world.homes.entrySet()) {
      var home = entry.getValue();
      if (!home.exists() || !owner.equals(home.owner())) continue;
      Station station = station(level, home.pos(), entry.getKey(), owner);
      var row = marker("home:" + entry.getKey(), "home", home.pos(),
          station != null && !station.customName.isBlank() ? station.customName : "Automaton Pedestal");
      row.putBoolean("Live", station != null);
      row.putString("Status", home.recalled() ? "Network recalled" : "Network home");
      add(markers, row, result);
    }
    for (BuildingProject project : world.buildings.values()) {
      if (!owner.equals(project.owner) || project.anchor == null) continue;
      Station site = station(level, project.anchor, project.totem, owner);
      String name = site != null && !site.customName.isBlank() ? site.customName : project.purpose.label;
      var row = marker("site:" + project.id, "building", project.anchor, name);
      row.putString("Profession", project.purpose.label);
      row.putBoolean("Live", site != null);
      row.putBoolean("Construction", !project.ready);
      String status = project.ready ? site != null && site.recalled ? "Work paused" : "Ready"
          : project.paused ? "Construction paused" : !project.approved ? "Awaiting approval" : "Under construction";
      String issue = project.issue.getString("Reason");
      if (issue.isBlank() && site != null) issue = site.setupIssue;
      row.putString("Status", status);
      row.putString("Issue", issue);
      row.putBoolean("Problem", !issue.isBlank());
      add(markers, row, result);
      area(areas, result, "plot:" + project.id, name + " — reserved building plot", project.bounds(level), "plot");
      if (WorkerJob.hasWorkRange(project.purpose.job())) {
        int r = project.purpose.radius(site);
        area(areas, result, "range:" + project.id, name + " — work / scan range",
            new AABB(project.anchor).inflate(r, 0, r), "range");
      }
      if (project.purpose == WorksitePurpose.QUARRY)
        area(areas, result, "quarry:" + project.id, name + " — excavation footprint",
            new SiteLayout(project, level).quarry(), "quarry");
    }
    for (CompoundTag record : Ledger.get(level.getServer()).workers.values()) {
      if (!visibleWorker(record, owner, dimension)) continue;
      var entity = level.getEntity(record.getUUID("Id"));
      Lumberton live = entity instanceof Lumberton w && w.isAlive() && !w.packing && owner.equals(w.owner) ? w : null;
      if (entity != null && live == null) continue;
      add(markers, worker(record, live), result);
    }
    // This is the same publicly visible construction protection as the Wand overlay.
    // Do not disclose another player's identity or their buildings/workers.
    for (long packed : world.protection.keySet()) {
      var chunk = new ChunkPos(packed);
      area(areas, result, "protected:" + packed, "Protected chunk — construction prohibited",
          new AABB(chunk.getMinBlockX(), 64, chunk.getMinBlockZ(), chunk.getMaxBlockX()+1, 65, chunk.getMaxBlockZ()+1), "protected");
    }
    return result;
  }

  private static Station station(ServerLevel level, BlockPos pos, UUID id, UUID owner) {
    return level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof Station s
        && id.equals(s.identity) && owner.equals(s.owner) ? s : null;
  }

  private static CompoundTag marker(String id, String kind, BlockPos pos, String name) {
    var n = new CompoundTag(); n.putString("Id", id); n.putString("Kind", kind);
    n.putLong("Position", pos.asLong()); n.putString("Name", name); return n;
  }

  private static void add(ListTag list, CompoundTag row, CompoundTag result) {
    if (list.size() < LIMIT) list.add(row); else result.putBoolean("Limited", true);
  }

  private static void area(ListTag areas, CompoundTag result, String id, String name, AABB bounds, String kind) {
    var n = marker(id, kind, BlockPos.containing(bounds.minX, bounds.minY, bounds.minZ), name);
    n.putLong("Max", BlockPos.containing(bounds.maxX, bounds.maxY, bounds.maxZ).asLong());
    add(areas, n, result);
  }

  /** Called only after the existing menu/roster/ownership checks succeeded. */
  public static void find(ServerPlayer player, Lumberton worker) {
    if (!worker.owns(player) || !worker.isAlive() || worker.packing) return;
    var n = new CompoundTag(); n.putUUID("Worker", worker.getUUID());
    n.putString("Name", worker.getDisplayName().getString());
    n.putString("Dimension", worker.level().dimension().location().toString());
    n.putLong("Position", worker.blockPosition().asLong()); send(player, n, 11);
  }
}
