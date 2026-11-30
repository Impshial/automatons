package dev.automatons;

import com.google.gson.JsonObject;
import java.util.*;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.advancements.critereon.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;

/** Only successful actions enter this small, server-wide owner journal. No chunk loads or backfill. */
public final class TownAdvancements extends SavedData {
  public static final Set<String> PROFESSIONS = Set.of("builder", "lumber", "mine", "farm", "runner",
      "hunter", "crafter", "fisher", "rancher", "quarry", "healer", "guard");
  public static final ResourceLocation ID = new ResourceLocation("automatons", "town_milestone");
  public static final MilestoneTrigger TRIGGER = new MilestoneTrigger();
  final Map<UUID, Set<String>> earned = new HashMap<>(), workplaces = new HashMap<>();

  public static void register() { CriteriaTriggers.register(TRIGGER); }

  public static TownAdvancements get(MinecraftServer server) {
    return server.overworld().getDataStorage().computeIfAbsent(TownAdvancements::load,
        TownAdvancements::new, "automatons_town_milestones");
  }

  public static void award(Lumberton worker, String milestone) {
    if (!worker.level().isClientSide) award(worker.getServer(), worker.owner, milestone);
  }

  public static void award(ServerPlayer player, String milestone) {
    award(player.getServer(), player.getUUID(), milestone);
  }

  public static void award(MinecraftServer server, UUID owner, String milestone) {
    if (server == null || owner == null) return;
    TownAdvancements journal = get(server);
    if (journal.earned.computeIfAbsent(owner, id -> new HashSet<>()).add(milestone)) {
      journal.setDirty();
      ServerPlayer player = server.getPlayerList().getPlayer(owner);
      if (player != null) TRIGGER.fire(player, milestone);
    }
  }

  public static void construction(Lumberton worker, BuildingProject project) {
    if (worker.job() != WorkerJob.BUILDINGTON || project.owner == null || !project.ready
        || project.purpose == WorksitePurpose.UNCONFIGURED) return;
    MinecraftServer server = worker.getServer();
    TownAdvancements journal = get(server);
    if (journal.workplaces.computeIfAbsent(project.owner, id -> new HashSet<>())
        .add(project.purpose.name())) journal.setDirty();
    if (project.purpose == WorksitePurpose.BUILDER) award(server, project.owner, "builder");
    if (journal.workplaces.get(project.owner).size() >= 3) award(server, project.owner, "neighborhood");
  }

  @SubscribeEvent
  public static void login(PlayerEvent.PlayerLoggedInEvent event) {
    if (event.getEntity() instanceof ServerPlayer player)
      for (String milestone : get(player.getServer()).earned.getOrDefault(player.getUUID(), Set.of()))
        TRIGGER.fire(player, milestone);
  }

  @Override public CompoundTag save(CompoundTag tag) {
    ListTag players = new ListTag();
    Set<UUID> owners = new HashSet<>(earned.keySet()); owners.addAll(workplaces.keySet());
    for (UUID owner : owners) {
      CompoundTag player = new CompoundTag(); player.putUUID("Owner", owner);
      player.put("Earned", strings(earned.getOrDefault(owner, Set.of())));
      player.put("Workplaces", strings(workplaces.getOrDefault(owner, Set.of())));
      players.add(player);
    }
    tag.put("Players", players); return tag;
  }

  private static ListTag strings(Set<String> values) {
    ListTag list = new ListTag(); values.stream().sorted().forEach(s -> list.add(StringTag.valueOf(s)));
    return list;
  }

  public static TownAdvancements load(CompoundTag tag) {
    TownAdvancements journal = new TownAdvancements();
    for (Tag entry : tag.getList("Players", Tag.TAG_COMPOUND)) {
      CompoundTag player = (CompoundTag) entry;
      if (!player.hasUUID("Owner")) continue;
      UUID owner = player.getUUID("Owner");
      Set<String> milestones = new HashSet<>(), buildings = new HashSet<>();
      player.getList("Earned", Tag.TAG_STRING).forEach(t -> milestones.add(t.getAsString()));
      player.getList("Workplaces", Tag.TAG_STRING).forEach(t -> buildings.add(t.getAsString()));
      journal.earned.put(owner, milestones); journal.workplaces.put(owner, buildings);
    }
    return journal;
  }

  public static final class MilestoneTrigger extends SimpleCriterionTrigger<Milestone> {
    @Override public ResourceLocation getId() { return ID; }
    @Override protected Milestone createInstance(JsonObject json, ContextAwarePredicate player,
        DeserializationContext context) {
      return new Milestone(player, net.minecraft.util.GsonHelper.getAsString(json, "milestone"));
    }
    public void fire(ServerPlayer player, String milestone) {
      trigger(player, instance -> instance.milestone.equals(milestone));
    }
  }

  public static final class Milestone extends AbstractCriterionTriggerInstance {
    final String milestone;
    Milestone(ContextAwarePredicate player, String milestone) { super(ID, player); this.milestone = milestone; }
    @Override public JsonObject serializeToJson(SerializationContext context) {
      JsonObject json = super.serializeToJson(context); json.addProperty("milestone", milestone); return json;
    }
  }
}
