package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;

/** One paid, six-cell door. Part zero owns the item and every transition. */
public final class GuardDoor extends Block {
  public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
  public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
  public static final IntegerProperty PART = IntegerProperty.create("part", 0, 5);
  private static final Map<Level, Set<BlockPos>> changing = new WeakHashMap<>();

  public GuardDoor() {
    super(Properties.copy(Blocks.SPRUCE_DOOR).noOcclusion());
    registerDefaultState(
        stateDefinition
            .any()
            .setValue(FACING, Direction.NORTH)
            .setValue(OPEN, false)
            .setValue(PART, 0));
  }

  @Override
  protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
    b.add(FACING, OPEN, PART);
  }

  public static BlockPos root(BlockPos pos, BlockState state) {
    int part = state.getValue(PART);
    return pos.relative(state.getValue(FACING).getClockWise(), -(part % 2)).below(part / 2);
  }

  public static BlockPos cell(BlockPos root, BlockState state, int part) {
    return root.relative(state.getValue(FACING).getClockWise(), part % 2).above(part / 2);
  }

  public static Vec3 seam(BlockPos root, BlockState state) {
    return Vec3.atBottomCenterOf(root)
        .add(Vec3.atLowerCornerOf(state.getValue(FACING).getClockWise().getNormal()).scale(.5));
  }

  public static AABB passage(BlockPos root, BlockState state) {
    return new AABB(root).minmax(new AABB(cell(root, state, 5))).inflate(.35, 0, .35);
  }

  private static boolean same(BlockState actual, BlockState master, int part) {
    return actual.getBlock() == master.getBlock()
        && actual.getValue(FACING) == master.getValue(FACING)
        && actual.getValue(PART) == part;
  }

  public static boolean complete(Level level, BlockPos root, BlockState state) {
    for (int i = 0; i < 6; i++)
      if (!level.hasChunkAt(cell(root, state, i))
          || !same(level.getBlockState(cell(root, state, i)), state, i)) return false;
    return true;
  }

  @Override
  public BlockState getStateForPlacement(BlockPlaceContext context) {
    BlockState state =
        defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    BlockPos root = context.getClickedPos();
    if (!canAssemble(context.getLevel(), root, state)) return null;
    for (int i = 0; i < 6; i++)
      if (!context.getLevel().getBlockState(cell(root, state, i)).canBeReplaced(context))
        return null;
    return state;
  }

  public static boolean canAssemble(Level level, BlockPos root, BlockState state) {
    for (int i = 0; i < 6; i++) {
      BlockPos at = cell(root, state, i);
      if (!level.hasChunkAt(at) || level.isOutsideBuildHeight(at)) return false;
      BlockState old = level.getBlockState(at);
      if (!same(old, state, i) && (!old.canBeReplaced() || !old.getFluidState().isEmpty()))
        return false;
      if (i < 2 && !level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP))
        return false;
    }
    return true;
  }

  @Override
  public void setPlacedBy(
      Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
    if (level.isClientSide) return;
    for (int i = 1; i < 6; i++) level.setBlock(cell(pos, state, i), state.setValue(PART, i), 3);
  }

  /** Building commits pay only after all cells pass the usual Forge placement/protection events. */
  public static boolean build(Lumberton worker, BlockPos root, BlockState state) {
    ServerLevel level = (ServerLevel) worker.level();
    if (!canAssemble(level, root, state)) return false;
    for (int i = 0; i < 6; i++)
      if (WorldData.get(level).protectedAt(cell(root, state, i))) return false;
    List<BlockPos> placed = new ArrayList<>();
    var busy = changing.computeIfAbsent(level, k -> new HashSet<>());
    busy.add(root);
    try {
      for (int i = 0; i < 6; i++) {
        BlockPos at = cell(root, state, i);
        if (same(level.getBlockState(at), state, i)) continue;
        if (!MiningRules.place(worker, at, state.setValue(PART, i))) {
          for (BlockPos rollback : placed)
            level.setBlock(rollback, Blocks.AIR.defaultBlockState(), 3);
          return false;
        }
        placed.add(at);
      }
      return true;
    } finally {
      busy.remove(root);
    }
  }

  public static boolean setOpen(Level level, BlockPos pos, boolean open, LivingEntity actor) {
    BlockState state = level.getBlockState(pos);
    if (!(state.getBlock() instanceof GuardDoor)) return false;
    BlockPos root = root(pos, state);
    state = level.getBlockState(root);
    if (!(state.getBlock() instanceof GuardDoor) || !complete(level, root, state)) return false;
    if (state.getValue(OPEN) == open) return true;
    if (!open
        && !level
            .getEntitiesOfClass(LivingEntity.class, passage(root, state), LivingEntity::isAlive)
            .isEmpty()) return false;
    for (int i = 0; i < 6; i++)
      level.setBlock(cell(root, state, i), state.setValue(PART, i).setValue(OPEN, open), 3);
    level.playSound(
        null,
        root,
        open ? SoundEvents.WOODEN_DOOR_OPEN : SoundEvents.WOODEN_DOOR_CLOSE,
        SoundSource.BLOCKS,
        1,
        .8f);
    level.gameEvent(
        actor,
        open
            ? net.minecraft.world.level.gameevent.GameEvent.BLOCK_OPEN
            : net.minecraft.world.level.gameevent.GameEvent.BLOCK_CLOSE,
        root);
    return true;
  }

  @Override
  public InteractionResult use(
      BlockState state,
      Level level,
      BlockPos pos,
      Player player,
      InteractionHand hand,
      BlockHitResult hit) {
    if (!level.isClientSide) setOpen(level, pos, !state.getValue(OPEN), player);
    return InteractionResult.sidedSuccess(level.isClientSide);
  }

  private static void teardown(Level level, BlockPos root, BlockState state, boolean drop) {
    Set<BlockPos> busy = changing.computeIfAbsent(level, k -> new HashSet<>());
    if (!busy.add(root)) return;
    try {
      for (int i = 0; i < 6; i++) {
        BlockPos at = cell(root, state, i);
        if (level.hasChunkAt(at) && same(level.getBlockState(at), state, i))
          level.destroyBlock(at, drop && i == 0);
      }
    } finally {
      busy.remove(root);
    }
  }

  @Override
  public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
    if (!level.isClientSide && player.isCreative()) teardown(level, root(pos, state), state, false);
    super.playerWillDestroy(level, pos, state, player);
  }

  @Override
  public void onRemove(
      BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
    if (!level.isClientSide && next.getBlock() != this)
      teardown(level, root(pos, state), state, true);
    super.onRemove(state, level, pos, next, moving);
  }

  @Override
  public void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
    super.onPlace(state, level, pos, old, moving);
    if (!level.isClientSide && old.getBlock() != this) level.scheduleTick(pos, this, 20);
  }

  @Override
  public void neighborChanged(
      BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
    if (!level.isClientSide) level.scheduleTick(pos, this, 20);
  }

  @Override
  public void tick(
      BlockState state, ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
    BlockPos anchor = root(pos, state);
    for (int i = 0; i < 6; i++) if (!level.hasChunkAt(cell(anchor, state, i))) return;
    boolean supported = true;
    for (int i = 0; i < 2; i++) {
      BlockPos below = cell(anchor, state, i).below();
      supported &= level.getBlockState(below).isFaceSturdy(level, below, Direction.UP);
    }
    if (!complete(level, anchor, state) || !supported) teardown(level, anchor, state, true);
  }

  @Override
  public BlockState rotate(BlockState state, Rotation rotation) {
    return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
  }

  @Override
  public BlockState mirror(BlockState state, Mirror mirror) {
    return mirror == Mirror.NONE
        ? state
        : rotate(state, mirror.getRotation(state.getValue(FACING)))
            .setValue(PART, state.getValue(PART) ^ 1);
  }

  @Override
  public boolean isPathfindable(
      BlockState state, BlockGetter world, BlockPos pos, PathComputationType type) {
    return type != PathComputationType.WATER && state.getValue(OPEN);
  }

  @Override
  public VoxelShape getShape(
      BlockState s, BlockGetter world, BlockPos pos, CollisionContext context) {
    boolean left = s.getValue(PART) % 2 == 0;
    double x0 = s.getValue(OPEN) ? (left ? 0 : 14) : 0,
        x1 = s.getValue(OPEN) ? (left ? 2 : 16) : 16;
    double z1 = s.getValue(OPEN) ? 16 : 2;
    return switch (s.getValue(FACING)) {
      case EAST -> box(16 - z1, 0, x0, 16, 16, x1);
      case SOUTH -> box(16 - x1, 0, 16 - z1, 16 - x0, 16, 16);
      case WEST -> box(0, 0, 16 - x1, z1, 16, 16 - x0);
      default -> box(x0, 0, 0, x1, 16, z1);
    };
  }
}
