package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.common.world.ForgeChunkManager;

/** Independent UUID ticket owners preserve shared edge chunks when one Loader is removed. */
public final class LoaderTickets {
  private static final Map<ServerLevel, Set<UUID>> reconciled = new WeakHashMap<>();

  public static Set<Long> coverage(BlockPos center) {
    Set<Long> result = new LinkedHashSet<>();
    for (int x = (center.getX() - 128) >> 4; x <= (center.getX() + 128) >> 4; x++)
      for (int z = (center.getZ() - 128) >> 4; z <= (center.getZ() + 128) >> 4; z++) {
        int px = Math.max(x * 16, Math.min(x * 16 + 15, center.getX()));
        int pz = Math.max(z * 16, Math.min(z * 16 + 15, center.getZ()));
        if (PedestalNetworks.contains(center, new BlockPos(px, center.getY(), pz)))
          result.add(ChunkPos.asLong(x, z));
      }
    return result;
  }

  public static void setup() {
    ForgeChunkManager.setForcedChunkLoadingCallback(
        Automatons.ID,
        (level, helper) -> {
          var data = WorldData.get(level);
          for (UUID id : new ArrayList<>(helper.getEntityTickets().keySet())) {
            var h = data.homes.get(id);
            var center = data.loaderCenters.get(id);
            if (h == null || !h.exists() || center == null || !h.pos().equals(center))
              helper.removeAllTickets(id);
          }
        });
  }

  public static void reconcile(Station s) {
    if (!(s.getLevel() instanceof ServerLevel level)
        || s.isTotem()
        || s.owner == null
        || s.relocating) return;
    var data = WorldData.get(level);
    var home = data.homes.get(s.identity);
    if (home == null
        || !home.exists()
        || !home.pos().equals(s.getBlockPos())
        || !s.owner.equals(home.owner())) return;
    boolean installed = s.loader.getStackInSlot(0).is(Automatons.LOADER.get());
    BlockPos old = data.loaderCenters.get(s.identity);
    if (installed
        && s.getBlockPos().equals(old)
        && reconciled.computeIfAbsent(level, k -> new HashSet<>()).contains(s.identity)) return;
    if (old != null) remove(level, s.identity);
    if (!installed) return;
    data.loaderCenters.put(s.identity, s.getBlockPos());
    data.setDirty();
    reconciled.computeIfAbsent(level, k -> new HashSet<>()).add(s.identity);
    for (long cell : coverage(s.getBlockPos())) {
      ChunkPos c = new ChunkPos(cell);
      ForgeChunkManager.forceChunk(level, Automatons.ID, s.identity, c.x, c.z, true, true);
    }
  }

  public static void remove(ServerLevel level, UUID id) {
    reconciled.computeIfAbsent(level, k -> new HashSet<>()).remove(id);
    var data = WorldData.get(level);
    BlockPos center = data.loaderCenters.remove(id);
    if (center == null) return;
    data.setDirty();
    for (long cell : coverage(center)) {
      ChunkPos c = new ChunkPos(cell);
      ForgeChunkManager.forceChunk(level, Automatons.ID, id, c.x, c.z, false, true);
    }
  }
}
