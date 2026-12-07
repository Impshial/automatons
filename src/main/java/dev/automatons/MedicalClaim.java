package dev.automatons;

import java.util.*;
import net.minecraft.server.level.ServerLevel;

/**
 * A loaded worker holds at most one claim per activity. World saves contain only physical stock.
 */
final class MedicalClaim {
  private record Lease(UUID worker, long until) {}

  private static final Map<ServerLevel, Map<Object, Lease>> claims = new WeakHashMap<>();
  private final Lumberton worker;
  private Object key;

  MedicalClaim(Lumberton worker) {
    this.worker = worker;
  }

  boolean available(Object target) {
    ServerLevel l = (ServerLevel) worker.level();
    var lease = claims.getOrDefault(l, Map.of()).get(target);
    return lease == null
        || lease.worker.equals(worker.getUUID())
        || lease.until < l.getGameTime()
        || !(l.getEntity(lease.worker) instanceof Lumberton other)
        || !other.isAlive()
        || other.operating() == 0;
  }

  boolean take(Object target) {
    if (!available(target)) return false;
    if (!target.equals(key)) release();
    ServerLevel l = (ServerLevel) worker.level();
    var map = claims.computeIfAbsent(l, unused -> new HashMap<>());
    map.put(target, new Lease(worker.getUUID(), l.getGameTime() + 30));
    key = target;
    return true;
  }

  void release() {
    if (key == null) return;
    var map = claims.get(worker.level());
    if (map != null)
      map.computeIfPresent(key, (k, v) -> v.worker.equals(worker.getUUID()) ? null : v);
    key = null;
  }
}
