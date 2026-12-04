package dev.automatons;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.shapes.*;

/** A chest-width headstone. The two-pixel inset reaches down to the chest lid. */
public final class GravestoneBlock extends HorizontalDirectionalBlock {
  private static final VoxelShape NORTH_SOUTH = Shapes.or(
      Block.box(1, -2, 4.5, 15, 11, 11.5),
      Block.box(2, 11, 4.5, 14, 13, 11.5),
      Block.box(4, 13, 4.5, 12, 14, 11.5));
  private static final VoxelShape EAST_WEST = Shapes.or(
      Block.box(4.5, -2, 1, 11.5, 11, 15),
      Block.box(4.5, 11, 2, 11.5, 13, 14),
      Block.box(4.5, 13, 4, 11.5, 14, 12));

  public GravestoneBlock() {
    super(Properties.copy(Blocks.STONE).noOcclusion().noLootTable());
    registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
  }

  @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
    builder.add(FACING);
  }
  @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
    return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
  }
  @Override public BlockState rotate(BlockState state, Rotation rotation) {
    return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
  }
  @Override public BlockState mirror(BlockState state, Mirror mirror) {
    return state.rotate(mirror.getRotation(state.getValue(FACING)));
  }
  @Override public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
    return state.getValue(FACING).getAxis() == Direction.Axis.Z ? NORTH_SOUTH : EAST_WEST;
  }
  @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState replacement, boolean moving) {
    if (!state.is(replacement.getBlock()) && level instanceof ServerLevel server)
      Graves.get(server).cancel(server, pos);
    super.onRemove(state, level, pos, replacement, moving);
  }
}
