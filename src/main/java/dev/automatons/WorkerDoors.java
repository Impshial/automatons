package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.*;

/** Tracks passages independently of a job, home assignment or current navigation goal. */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = Automatons.ID)
public final class WorkerDoors {
  private final Lumberton worker;
  private final Map<BlockPos, Long> used = new HashMap<>();
  static final int CLOSE_DELAY = 40;
  private static final Map<net.minecraft.world.level.Level, Map<BlockPos, Long>> leases =
      new WeakHashMap<>();

  private Map<BlockPos, Long> leases() {
    return leases.computeIfAbsent(worker.level(), level -> new HashMap<>());
  }

  private void hold(BlockPos door) {
    long now = worker.level().getGameTime();
    used.put(door, now);
    var shared = leases();
    if (shared.size() > 256) shared.values().removeIf(until -> until < now);
    shared.put(door, now + CLOSE_DELAY);
  }

  public WorkerDoors(Lumberton worker) {
    this.worker = worker;
  }

  private BlockPos lower(BlockPos pos) {
    return lower(worker.level(), pos);
  }

  private static BlockPos lower(Level level, BlockPos pos) {
    var state = level.getBlockState(pos);
    if (state.getBlock() instanceof GuardDoor) return GuardDoor.root(pos, state);
    return state.getBlock() instanceof DoorBlock
            && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER
        ? pos.below()
        : pos.immutable();
  }

  public void open(BlockPos pos) {
    if (!DoorSafety.safeToOpen(worker, pos)) return;
    pos = lower(pos);
    var level = worker.level();
    var state = level.getBlockState(pos);
    if (state.getBlock() instanceof GuardDoor) {
      hold(pos);
      GuardDoor.setOpen(level, pos, true, worker);
      return;
    }
    if (!DoorBlock.isWoodenDoor(level, pos)) return;
    var mate = pairedLeaf(level, pos);
    if (mate != null && !DoorSafety.safeToOpen(worker, mate)) return;
    hold(pos);
    if (mate != null) hold(mate);
    setDoorsOpen(level, worker, pos, mate, true);
  }

  private static void setDoorsOpen(Level level, LivingEntity actor, BlockPos pos, BlockPos mate, boolean open) {
    var state = level.getBlockState(pos);
    var door = (DoorBlock) state.getBlock();
    if (mate == null) {
      door.setOpen(actor, level, state, pos, open);
      return;
    }
    var second = level.getBlockState(mate);
    boolean changeFirst = state.getValue(DoorBlock.OPEN) != open;
    boolean changeSecond = second.getValue(DoorBlock.OPEN) != open;
    if (!changeFirst && !changeSecond) return;
    if (changeFirst) level.setBlock(pos, state.setValue(DoorBlock.OPEN, open), 10);
    if (changeSecond) level.setBlock(mate, second.setValue(DoorBlock.OPEN, open), 3);

    // The paired click is handled entirely on the server. Include the opener in the broadcast.
    BlockPos soundPos = changeFirst ? pos : mate;
    level.playSound(null, soundPos, open ? door.type().doorOpen() : door.type().doorClose(),
        SoundSource.BLOCKS, 1.0F, 0.9F + level.getRandom().nextFloat() * 0.1F);
    var event = open ? GameEvent.BLOCK_OPEN : GameEvent.BLOCK_CLOSE;
    level.gameEvent(actor, event, soundPos);
    if (actor instanceof Lumberton && changeFirst && changeSecond) level.gameEvent(actor, event, mate);
  }

  private static BlockPos pairedLeaf(Level level, BlockPos pos) {
    var state = level.getBlockState(pos);
    var facing = state.getValue(DoorBlock.FACING);
    var hinge = state.getValue(DoorBlock.HINGE);
    var other = pos.relative(hinge == DoorHingeSide.LEFT ? facing.getClockWise() : facing.getCounterClockWise());
    if (!level.hasChunkAt(other)) return null;
    var mate = level.getBlockState(other);
    return mate.is(state.getBlock()) && mate.getValue(DoorBlock.FACING) == facing
        && mate.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER && mate.getValue(DoorBlock.HINGE) != hinge ? other : null;
  }

  @net.minecraftforge.eventbus.api.SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
  public static void playerDoor(net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
    var level = event.getLevel();
    var player = event.getEntity();
    if (player.isSpectator() || event.getUseBlock() == net.minecraftforge.eventbus.api.Event.Result.DENY
        || player.isSecondaryUseActive() && (!player.getMainHandItem().isEmpty() || !player.getOffhandItem().isEmpty())) return;
    BlockPos clicked = lower(level, event.getPos());
    if (!DoorBlock.isWoodenDoor(level, clicked)) return;
    var mate = pairedLeaf(level, clicked);
    if (mate == null) return;
    var first = level.getBlockState(clicked);
    var second = level.getBlockState(mate);
    if (first.getValue(DoorBlock.POWERED) || second.getValue(DoorBlock.POWERED)
        || !level.mayInteract(player, clicked) || !level.mayInteract(player, mate)) return;
    if (!level.isClientSide) setDoorsOpen(level, player, clicked, mate, !first.getValue(DoorBlock.OPEN));
    event.setCancellationResult(net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide));
    event.setCanceled(true);
  }

  boolean inPassage() {
    var feet = worker.blockPosition();
    for (var pos : BlockPos.betweenClosed(feet.offset(-1, 0, -1), feet.offset(1, 0, 1))) {
      var state = worker.level().getBlockState(pos);
      if (state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.OPEN)
          && worker.getBoundingBox().intersects(new AABB(pos).inflate(.1, 0, .1))) return true;
    }
    return false;
  }

  private static boolean approaching(Lumberton other, BlockPos door) {
    if (other.level().getBlockState(door).getBlock() instanceof GuardDoor && other.isGuard())
      return other.towerVisit.crossingDoor(door) && other.distanceToSqr(Vec3.atCenterOf(door)) < 25;
    if (other.isGuard() || other.distanceToSqr(Vec3.atCenterOf(door)) > 9) return false;
    if (other.level().getBlockState(door).getBlock() instanceof GuardDoor) {
      var state = other.level().getBlockState(door);
      var destination = other.getNavigation().getTargetPos();
      if (destination != null) {
        Vec3 center = GuardDoor.seam(door, state),
            normal = Vec3.atLowerCornerOf(state.getValue(GuardDoor.FACING).getNormal());
        // Vanilla may advance past the thin doorway node before the body clears its closed leaf.
        if (other.position().subtract(center).dot(normal)
                * Vec3.atBottomCenterOf(destination).subtract(center).dot(normal)
            < 0) return true;
      }
    }
    var path = other.getNavigation().getPath();
    if (path == null || path.isDone()) return false;
    for (int i = path.getNextNodeIndex();
        i < Math.min(path.getNodeCount(), path.getNextNodeIndex() + 3);
        i++) {
      BlockPos node = path.getNode(i).asBlockPos();
      if (node.getX() == door.getX()
          && node.getZ() == door.getZ()
          && Math.abs(node.getY() - door.getY()) <= 1) return true;
    }
    return false;
  }

  public boolean closeWhenClear(BlockPos pos) {
    var level = worker.level();
    pos = lower(pos);
    var state = level.getBlockState(pos);
    if (state.getBlock() instanceof GuardDoor) {
      if (!state.getValue(GuardDoor.OPEN)) return true;
      if (leases().getOrDefault(pos, 0L) > level.getGameTime()) return false;
      final BlockPos master = pos;
      if (!level
          .getEntitiesOfClass(
              Lumberton.class,
              GuardDoor.passage(pos, state).inflate(3),
              other -> other.isAlive() && approaching(other, master))
          .isEmpty()) return false;
      if (!GuardDoor.setOpen(level, pos, false, worker)) return false;
      leases().remove(pos);
      return true;
    }
    if (!DoorBlock.isWoodenDoor(level, pos)) return true;
    var mate = pairedLeaf(level, pos);
    if (!clearLeaf(pos) || mate != null && !clearLeaf(mate)) return false;
    setDoorsOpen(level, worker, pos, mate, false);
    leases().remove(pos);
    if (mate != null) leases().remove(mate);
    return true;
  }

  private boolean clearLeaf(BlockPos pos) {
    var level = worker.level();
    if (level.getBlockState(pos).getValue(DoorBlock.POWERED) || leases().getOrDefault(pos, 0L) > level.getGameTime()) return false;
    // Test both halves and the swinging doorway, not a broad radius that includes idle occupants.
    AABB passage = new AABB(pos).expandTowards(0, 1, 0).inflate(.35, 0, .35);
    if (!level.getEntitiesOfClass(LivingEntity.class, passage, LivingEntity::isAlive).isEmpty())
      return false;
    final BlockPos door = pos;
    if (!level
        .getEntitiesOfClass(
            Lumberton.class,
            new AABB(pos).inflate(3),
            other -> other.isAlive() && approaching(other, door))
        .isEmpty()) return false;
    return true;
  }

  public void tick() {
    var level = worker.level();
    if (level.isClientSide || worker.tickCount % 5 != 0) return;
    long now = level.getGameTime();
    // Remember already-open doors too, and open approaching doors without requiring a collision.
    for (BlockPos at :
        BlockPos.betweenClosed(
            worker.blockPosition().offset(-2, -1, -2), worker.blockPosition().offset(2, 1, 2))) {
      if (!level.hasChunkAt(at)) continue;
      boolean wide = level.getBlockState(at).getBlock() instanceof GuardDoor;
      if (!wide && (worker.isGuard() || !DoorBlock.isWoodenDoor(level, at))) continue;
      BlockPos door = lower(at);
      var state = level.getBlockState(door);
      if (approaching(worker, door)) open(door);
      if ((wide ? state.getValue(GuardDoor.OPEN) : state.getValue(DoorBlock.OPEN))
          && worker
              .getBoundingBox()
              .intersects(
                  wide
                      ? GuardDoor.passage(door, state)
                      : new AABB(door).expandTowards(0, 1, 0).inflate(.4, 0, .4))) hold(door);
    }
    used.entrySet()
        .removeIf(
            entry ->
                level.hasChunkAt(entry.getKey())
                    && now - entry.getValue() >= CLOSE_DELAY
                    && closeWhenClear(entry.getKey()));
  }
}
