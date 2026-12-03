package dev.automatons;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

/** Bounded prediction using the same launch speed, drag and gravity as the fired vanilla arrow. */
final class GuardBow {
  static Vec3 aim(Lumberton worker, LivingEntity target, Vec3 from) {
    double dx = target.getX() - from.x, dz = target.getZ() - from.z;
    double dy = target.getY(.333) - from.y + Math.sqrt(dx * dx + dz * dz) * .2;
    return new Vec3(dx, dy, dz);
  }

  static boolean canHit(Lumberton worker, LivingEntity target, Vec3 from) {
    if (worker.distanceToSqr(target) > TownBalance.GUARD_BOW_RANGE * TownBalance.GUARD_BOW_RANGE)
      return false;
    Vec3 velocity = aim(worker, target, from).normalize().scale(1.6);
    Vec3 point = from;
    AABB hitbox = target.getBoundingBox().inflate(.1);
    for (int tick = 0; tick < 32; tick++) {
      Vec3 next = point.add(velocity);
      if (!worker.level().hasChunkAt(BlockPos.containing(next))
          || !worker.level().getFluidState(BlockPos.containing(next)).isEmpty()) return false;
      var block =
          worker
              .level()
              .clip(
                  new ClipContext(
                      point, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, worker));
      var hit = hitbox.clip(point, next);
      if (hit.isPresent()
          && (block.getType() == HitResult.Type.MISS
              || point.distanceToSqr(hit.get()) < point.distanceToSqr(block.getLocation())))
        return true;
      if (block.getType() != HitResult.Type.MISS) return false;
      point = next;
      velocity = velocity.scale(.99f).add(0, -(double) .05f, 0);
    }
    return false;
  }
}
