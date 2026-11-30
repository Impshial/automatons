package dev.automatons;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.phys.shapes.*;
public final class LuminaLampBlock extends Block {
  private static final VoxelShape SHAPE=Shapes.or(box(1,0,1,15,3,15),box(2,3,2,14,16,14));
  public LuminaLampBlock(){super(BlockBehaviour.Properties.copy(Blocks.STONE).lightLevel(s->TownBalance.LIGHT_LEVEL).noOcclusion());}
  @Override public VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){return SHAPE;}
}
