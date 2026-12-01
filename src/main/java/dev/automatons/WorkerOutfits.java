package dev.automatons;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;

/** Server-owned personal clothing. Stable profession/garment/color IDs are the save format. */
public final class WorkerOutfits {
  public record Garment(String id, List<String> parts, List<String> colors, String fallback) {}
  public record Profession(int job, String id, List<Garment> garments) {}

  private static final Map<Integer, Profession> PROFESSIONS = new LinkedHashMap<>();
  private static final Map<String, Integer> COLORS = new LinkedHashMap<>();
  static {
    // A shared shipped catalog, not a client resource-pack choice or server-only datapack.
    try (var in = WorkerOutfits.class.getResourceAsStream("/data/automatons/worker_outfits.json")) {
      if (in == null) throw new IOException("Missing worker outfit catalog");
      var data = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
      data.getAsJsonObject("colors").entrySet().forEach(e -> COLORS.put(e.getKey(), Integer.parseInt(e.getValue().getAsString(), 16)));
      for (var element : data.getAsJsonArray("professions")) {
        var p = element.getAsJsonObject();
        List<Garment> garments = new ArrayList<>();
        Set<String> parts = new HashSet<>(), ids = new HashSet<>();
        for (var entry : p.getAsJsonArray("garments")) {
          var g = entry.getAsJsonObject();
          var garment = new Garment(g.get("id").getAsString(), strings(g.getAsJsonArray("parts")), strings(g.getAsJsonArray("colors")), g.get("default").getAsString());
          if (!ids.add(garment.id()) || !garment.colors().contains(garment.fallback()) || !COLORS.keySet().containsAll(garment.colors())) throw new IOException("Invalid garment palette");
          for (String part : garment.parts()) if (!parts.add(part)) throw new IOException("Two garments share " + part);
          garments.add(garment);
        }
        var profession = new Profession(p.get("job").getAsInt(), p.get("id").getAsString(), List.copyOf(garments));
        if (PROFESSIONS.put(profession.job(), profession) != null) throw new IOException("Duplicate profession");
      }
    } catch (IOException | RuntimeException e) {
      throw new ExceptionInInitializerError(e);
    }
  }

  private static List<String> strings(JsonArray a) {
    List<String> result = new ArrayList<>();
    a.forEach(e -> result.add(e.getAsString()));
    return List.copyOf(result);
  }

  public static Collection<Profession> professions() { return Collections.unmodifiableCollection(PROFESSIONS.values()); }
  public static Profession profession(int job) { return PROFESSIONS.get(job); }

  public static int color(String id) { return COLORS.getOrDefault(id,0xffffff); }

  private CompoundTag memory = new CompoundTag();
  public CompoundTag save() { return memory.copy(); }
  public void load(CompoundTag tag) { memory = tag.copy(); }

  /** Called only after an accepted assignment or when an old assigned save loads. */
  public CompoundTag activate(int job, RandomSource random) {
    Profession p = profession(job);
    if (p == null) return new CompoundTag();
    boolean first = !memory.contains(p.id(), net.minecraft.nbt.Tag.TAG_COMPOUND);
    CompoundTag outfit = memory.getCompound(p.id()).copy();
    for (Garment g : p.garments()) {
      String color = outfit.getString(g.id());
      if (!g.colors().contains(color))
        outfit.putString(g.id(), first ? (job == WorkerJob.GUARDINGTON ? g.colors().get(random.nextInt(g.colors().size())) : WorkerDyes.random(random)) : g.fallback());
    }
    memory.put(p.id(), outfit);
    return active(p, outfit);
  }

  private static CompoundTag active(Profession p, CompoundTag outfit) {
    CompoundTag active = new CompoundTag();
    active.putString("Profession", p.id());
    active.put("Garments", outfit.copy());
    return active;
  }

  /** Packed-item display: no random choices, mutation, or client-side assignment rolls. */
  public CompoundTag preview(int job) {
    Profession p = profession(job);
    return p == null || !memory.contains(p.id(), net.minecraft.nbt.Tag.TAG_COMPOUND)
        ? new CompoundTag() : active(p, memory.getCompound(p.id()));
  }

  public static Map<String, Integer> partColors(int job, CompoundTag active) {
    Profession p = profession(job);
    if (p == null || !p.id().equals(active.getString("Profession"))) return Map.of();
    Map<String, Integer> result = new HashMap<>();
    var outfit = active.getCompound("Garments");
    for (Garment g : p.garments()) {
      String choice = outfit.getString(g.id());
      int color = COLORS.get(g.colors().contains(choice) ? choice : g.fallback());
      for (String part : g.parts()) result.put(part, color);
    }
    return Map.copyOf(result);
  }
}
