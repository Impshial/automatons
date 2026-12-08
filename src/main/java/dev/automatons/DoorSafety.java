package dev.automatons;

import net.minecraft.core.*;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.phys.*;

/** A closed door remains a barrier while a hostile mob is waiting on its outdoor side. */
public final class DoorSafety {
  public static boolean safeToOpen(Lumberton worker, BlockPos door) {
    return safeToOpen(worker, door, true);
  }

  static boolean safeToOpen(Lumberton worker, BlockPos door, boolean observeNightLock) {
    boolean wide = worker.level().getBlockState(door).getBlock() instanceof GuardDoor;
    if (wide) door = GuardDoor.root(door, worker.level().getBlockState(door));
    if (worker.isGuard() && (!wide || !worker.towerVisit.permitsDoor(door))) return false;
    if (observeNightLock && worker.threats.stayingInside()
        && Threats.nightOrStorm((net.minecraft.server.level.ServerLevel) worker.level())) return false;
    var level = worker.level();
    if (!level.hasChunkAt(door)
        || !wide && !(level.getBlockState(door).getBlock() instanceof DoorBlock)) return false;
    var state = level.getBlockState(door);
    if (!wide
        && state.getValue(DoorBlock.HALF)
            == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER)
      door = door.below();
    Direction facing = state.getValue(wide ? GuardDoor.FACING : DoorBlock.FACING);
    Vec3 middle = Vec3.atCenterOf(door);
    double side =
        facing.getAxis() == Direction.Axis.X ? worker.getX() - middle.x : worker.getZ() - middle.z;
    if (Math.abs(side) < .1) return true;
    Direction inward =
        facing.getAxis() == Direction.Axis.X
            ? (side > 0 ? Direction.EAST : Direction.WEST)
            : (side > 0 ? Direction.SOUTH : Direction.NORTH);
    if (!ShelterFinder.enclosed(worker, door.relative(inward, 2))) return true;
    final BlockPos entrance = door;
    return level
        .getEntitiesOfClass(
            Mob.class,
            new AABB(door).inflate(16),
            mob -> {
              if (!mob.isAlive() || mob instanceof Lumberton) return false;
              if (mob.getTarget() != worker
                  && !(Threats.supported(mob) ? Threats.aggressive(mob) : mob instanceof Enemy))
                return false;
              double other =
                  facing.getAxis() == Direction.Axis.X
                      ? mob.getX() - middle.x
                      : mob.getZ() - middle.z;
              return side * other < 0 && mob.distanceToSqr(Vec3.atCenterOf(entrance)) <= 256;
            })
        .isEmpty();
  }
}
