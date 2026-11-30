package dev.automatons;

import java.util.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;

/** Read-only, owner/network-scoped live town snapshot. Unloaded data is explicitly historical. */
public final class TownOverview {
  public static CompoundTag describe(Station home) {
    CompoundTag result = new CompoundTag();
    ListTag buildings = new ListTag(), guards = new ListTag(), unassigned = new ListTag(), errors = new ListTag();
    result.put("Buildings", buildings); result.put("Guards", guards);
    result.put("Unassigned", unassigned); result.put("Errors", errors);
    if (home == null || home.isTotem() || home.owner == null || !(home.getLevel() instanceof ServerLevel level)) return result;
    Map<UUID, CompoundTag> groups = new LinkedHashMap<>();
    WorldData.get(level).buildings.values().stream()
        .filter(p -> home.identity.equals(p.home) && home.owner.equals(p.owner))
        .sorted(Comparator.comparing((BuildingProject p) -> p.purpose.label).thenComparing(p -> p.id))
        .forEach(p -> {
          Station site = level.hasChunkAt(p.anchor) && level.getBlockEntity(p.anchor) instanceof Station s
              && s.identity.equals(p.totem) ? s : null;
          CompoundTag group = new CompoundTag();
          group.putString("Key", p.totem.toString());
          String name = site != null && !site.customName.isBlank() ? site.customName : p.purpose.label;
          group.putString("Name", name);
          group.putString("Location", p.anchor.toShortString());
          group.putString("Status", (site == null ? "Unloaded - last known: " : "")
              + (p.paused ? "Paused" : p.ready ? "Complete" : p.approved ? "Under construction" : "Awaiting approval"));
          group.put("Workers", new ListTag());
          groups.put(p.totem, group); buildings.add(group);
          if (!p.issue.isEmpty()) issue(errors, name, p.issue, site != null);
          if (site != null && !site.setupIssue.isBlank())
            issue(errors, name, WorkIssue.at(level, p.anchor, site.setupIssue, "Review this Totem's building setup."), true);
        });
    Ledger.get(level.getServer()).workers.entrySet().stream()
        .filter(e -> e.getValue().hasUUID("HomeId") && home.identity.equals(e.getValue().getUUID("HomeId"))
            && e.getValue().hasUUID("Owner") && home.owner.equals(e.getValue().getUUID("Owner"))
            && !e.getValue().getString("State").equals("Destroyed"))
        .sorted(Comparator.comparing(e -> WorkerNames.recordName(e.getValue())))
        .forEach(e -> {
          CompoundTag record = e.getValue();
          Lumberton live = null;
          for (ServerLevel dimension : level.getServer().getAllLevels())
            if (dimension.getEntity(e.getKey()) instanceof Lumberton found && found.isAlive()
                && home.owner.equals(found.owner) && home.identity.equals(found.homeId)) { live = found; break; }
          CompoundTag row = new CompoundTag();
          row.putString("Key", e.getKey().toString());
          row.putString("Name", live == null ? WorkerNames.recordName(record) : live.getDisplayName().getString());
          int job = live == null ? record.getInt("Job") : live.job();
          row.putString("Job", WorkerJob.name(job));
          row.putBoolean("Live", live != null);
          row.putBoolean("VitalsKnown", live != null || record.contains("Health"));
          row.putFloat("Health", live == null ? record.getFloat("Health") : live.getHealth());
          row.putFloat("MaxHealth", live == null ? record.getFloat("MaxHealth") : live.getMaxHealth());
          row.putInt("Operating", live == null ? record.getCompound("Energy").getInt("Operating") : live.operating());
          row.putString("State", live == null ? record.getString("State").equals("Deployed") ? "Unloaded" : record.getString("State") : "Live");
          row.putString("Status", live == null ? record.getString("Status") : live.status());
          row.putString("Dimension", live == null ? record.getString("Dimension") : live.level().dimension().location().toString());
          row.putString("Location", live != null ? live.blockPosition().toShortString()
              : record.contains("Position") ? net.minecraft.core.BlockPos.of(record.getLong("Position")).toShortString() : "Unknown");
          if (live != null && !live.workIssue.isEmpty()) issue(errors, row.getString("Name"), live.workIssue, true);
          if (job == WorkerJob.GUARDINGTON) {
            CompoundTag assignment = live == null ? record.getCompound("Guarding") : live.guarding.save();
            row.putString("Assignment", assignment.hasUUID("Site") && groups.containsKey(assignment.getUUID("Site"))
                ? groups.get(assignment.getUUID("Site")).getString("Name") : "Town patrol");
            guards.add(row);
          } else {
            UUID site = live != null ? live.totemId : record.hasUUID("TotemId") ? record.getUUID("TotemId") : null;
            CompoundTag group = groups.get(site);
            if (group == null) unassigned.add(row); else group.getList("Workers", 10).add(row);
          }
        });
    result.putLong("Updated", level.getGameTime());
    result.putBoolean("Night", Threats.afterDusk(level));
    return result;
  }

  private static void issue(ListTag errors, String source, CompoundTag details, boolean live) {
    CompoundTag copy = details.copy();
    copy.putString("Source", source); copy.putBoolean("Live", live);
    errors.add(copy);
  }
}
