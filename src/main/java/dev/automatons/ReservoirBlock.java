package dev.automatons;

import net.minecraft.core.BlockPos;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.material.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import net.minecraftforge.fluids.FluidUtil;

public final class ReservoirBlock extends BaseEntityBlock {
  private final boolean collector;

  public ReservoirBlock(boolean collector) {
    super(
        BlockBehaviour.Properties.of()
            .mapColor(MapColor.STONE)
            .strength(2.5f)
            .sound(SoundType.STONE)
            .noOcclusion()
            .pushReaction(PushReaction.BLOCK));
    this.collector = collector;
  }

  @Override
  public RenderShape getRenderShape(BlockState state) {
    return RenderShape.MODEL;
  }

  @Override
  public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
    VoxelShape body = bodyShape();
    if (collector && l.getBlockEntity(p) instanceof Reservoir r && !r.bottle.isEmpty())
      return Shapes.or(body, box(4, 17, 4, 12, 26, 12));
    return body;
  }

  @Override
  public VoxelShape getCollisionShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
    return bodyShape();
  }

  private VoxelShape bodyShape() {
    if (collector) return Shapes.or(
          box(4, 0, 4, 12, 2, 12), box(5, 2, 5, 11, 10, 11),
          box(0, 10, 0, 16, 12, 16), box(0, 12, 0, 16, 16, 2),
          box(0, 12, 14, 16, 16, 16), box(0, 12, 2, 2, 16, 14),
          box(14, 12, 2, 16, 16, 14), box(6, 12, 6, 10, 16, 10));
    return Shapes.block();
  }

  @Override
  public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
    return new Reservoir(pos, state);
  }

  @Override
  public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
      Level level, BlockState state, BlockEntityType<T> type) {
    return level.isClientSide
        ? null
        : createTickerHelper(
            type,
            collector ? Luminall.COLLECTOR_BE.get() : Luminall.TANK_BE.get(),
            Reservoir::tick);
  }

  @Override
  public InteractionResult use(
      BlockState state,
      Level level,
      BlockPos pos,
      Player player,
      InteractionHand hand,
      BlockHitResult hit) {
    if (!(level.getBlockEntity(pos) instanceof Reservoir machine)) return InteractionResult.PASS;
    ItemStack held = player.getItemInHand(hand);
    // Picking up an existing bottle takes priority over placing or using the held item.
    if (collector && !machine.bottle.isEmpty() && !player.isShiftKeyDown()) {
      if (level.isClientSide) return InteractionResult.SUCCESS;
      return player instanceof net.minecraft.server.level.ServerPlayer server
          && pickupBottle(server, pos, hand) ? InteractionResult.CONSUME : InteractionResult.FAIL;
    }
    if (held.is(Automatons.WAND.get()) || collector && player.isShiftKeyDown())
      return InteractionResult.PASS;
    if (player.isSpectator() || !player.mayBuild() || !level.mayInteract(player, pos))
      return InteractionResult.FAIL;
    if (level instanceof net.minecraft.server.level.ServerLevel server
        && !Permissions.allowed(server, pos, player.getUUID(), Permissions.Action.PROCESS))
      return InteractionResult.FAIL;
    if (!collector && held.is(Items.GLASS_BOTTLE)) {
      if (level.isClientSide) return InteractionResult.SUCCESS;
      int volume = Balance.BOTTLE_VOLUME.get();
      var fluid = machine.tank.getFluid();
      boolean luminall = fluid.getFluid().isSame(Luminall.SOURCE.get());
      boolean water = fluid.getFluid().isSame(Fluids.WATER);
      if (fluid.getAmount() < volume || (!luminall && !water)) return InteractionResult.CONSUME;
      ItemStack filled = luminall ? LuminallBottle.create(volume)
          : net.minecraft.world.item.alchemy.PotionUtils.setPotion(
              new ItemStack(Items.POTION), net.minecraft.world.item.alchemy.Potions.WATER);
      machine.tank.drain(volume, net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
      held.shrink(1);
      if (held.isEmpty()) player.setItemInHand(hand, filled);
      else {
        var rest = net.minecraftforge.items.ItemHandlerHelper.insertItemStacked(
            new net.minecraftforge.items.wrapper.PlayerMainInvWrapper(player.getInventory()), filled, false);
        if (!rest.isEmpty()) player.drop(rest, false);
      }
      level.playSound(null, pos, net.minecraft.sounds.SoundEvents.BOTTLE_FILL,
          net.minecraft.sounds.SoundSource.BLOCKS, .8f, 1);
      machine.synchronize();
      return InteractionResult.CONSUME;
    }
    // Let BlockItem place the tank on the stand instead of filling the held item via FluidUtil.
    if (collector
        && (held.is(Luminall.TANK_ITEM.get()) || held.is(Luminall.CREATIVE_TANK_ITEM.get()))
        && hit.getDirection() == net.minecraft.core.Direction.UP) {
      if (!machine.bottle.isEmpty()) {
        if (!level.isClientSide)
          player.displayClientMessage(
              net.minecraft.network.chat.Component.literal(
                  "Retrieve the bottle before placing a Tank here"),
              true);
        return InteractionResult.FAIL;
      }
      return InteractionResult.PASS;
    }
    if (collector
        && (held.isEmpty() || held.is(Items.GLASS_BOTTLE) || held.is(Luminall.BOTTLE.get()))) {
      // Do not repeat empty-hand retrieval through vanilla's automatic offhand retry.
      if (hand == InteractionHand.OFF_HAND && held.isEmpty()) return InteractionResult.CONSUME;
      if (level.isClientSide) return InteractionResult.SUCCESS;
      if (held.isEmpty() && !machine.bottle.isEmpty()) {
        player.setItemInHand(hand, machine.bottle);
        machine.bottle = ItemStack.EMPTY;
      } else if (!held.isEmpty() && machine.bottle.isEmpty()) {
        machine.bottle = held.copyWithCount(1);
        held.shrink(1);
      }
      machine.changed();
      machine.synchronize();
      return InteractionResult.CONSUME;
    }
    if (level.isClientSide)
      return FluidUtil.getFluidHandler(held).isPresent()
          ? InteractionResult.SUCCESS
          : InteractionResult.PASS;
    if (FluidUtil.interactWithFluidHandler(player, hand, level, pos, null)) {
      machine.synchronize();
      return InteractionResult.CONSUME;
    }
    return InteractionResult.PASS;
  }

  @Override
  public void playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
    // Creative removal normally omits loot; still recover stored fluid/bottle exactly once.
    if (collector
        && !level.isClientSide
        && player.isCreative()
        && level.getBlockEntity(pos) instanceof Reservoir machine
        && (machine.tank.getFluidAmount() > 0
            || machine.halfCollectedMb
            || !machine.bottle.isEmpty()
            || machine.machineFuelThirds > 0
            || machine.machineFuelFraction > 0)) {
      ItemStack packed = new ItemStack(asItem());
      BlockItem.setBlockEntityData(packed, machine.getType(), machine.saveWithoutMetadata());
      popResource(level, pos, packed);
    }
    super.playerWillDestroy(level, pos, state, player);
  }

  public static boolean pack(net.minecraft.server.level.ServerPlayer player, BlockPos pos) {
    var level = player.serverLevel();
    if (!player.mayBuild()
        || player.isSpectator()
        || !level.mayInteract(player, pos)
        || !(level.getBlockEntity(pos) instanceof Reservoir tank)
        || tank.collector
        || !Permissions.allowed(level, pos, player.getUUID(), Permissions.Action.PROCESS))
      return false;
    ItemStack packed = new ItemStack(tank.getBlockState().getBlock());
    BlockItem.setBlockEntityData(packed, tank.getType(), tank.saveWithoutMetadata());
    // Remove the BE first: this authorized move must bypass the normal spill path.
    level.removeBlockEntity(pos);
    level.removeBlock(pos, false);
    popResource(level, pos, packed);
    return true;
  }

  public static boolean pickupBottle(net.minecraft.server.level.ServerPlayer player, BlockPos pos, InteractionHand hand) {
    var level = player.serverLevel();
    if (player.isShiftKeyDown() || !player.mayBuild() || player.isSpectator() || !level.mayInteract(player, pos)
        || !(level.getBlockEntity(pos) instanceof Reservoir collector) || !collector.collector
        || collector.bottle.isEmpty()
        || !Permissions.allowed(level, pos, player.getUUID(), Permissions.Action.PROCESS)) return false;
    ItemStack dropped = collector.bottle;
    collector.bottle = ItemStack.EMPTY;
    collector.changed(); collector.synchronize();
    if (player.getItemInHand(hand).isEmpty()) player.setItemInHand(hand, dropped);
    else {
      ItemStack rest = net.minecraftforge.items.ItemHandlerHelper.insertItemStacked(
          new net.minecraftforge.items.wrapper.PlayerMainInvWrapper(player.getInventory()), dropped, false);
      if (!rest.isEmpty()) player.drop(rest, false);
    }
    level.playSound(null, pos, net.minecraft.sounds.SoundEvents.ITEM_FRAME_REMOVE_ITEM,
        net.minecraft.sounds.SoundSource.BLOCKS, .7f, 1);
    return true;
  }

  /** The floating item extends above its block, so also pick it when the ray traverses air. */
  public static BlockPos bottleTarget(Player player) {
    var from = player.getEyePosition();
    double reach = player.getAttributeValue(net.minecraftforge.common.ForgeMod.BLOCK_REACH.get());
    var to = from.add(player.getLookAngle().scale(reach));
    var obstruction = player.level().clip(new net.minecraft.world.level.ClipContext(from, to,
        net.minecraft.world.level.ClipContext.Block.OUTLINE,
        net.minecraft.world.level.ClipContext.Fluid.NONE, player));
    double nearest = from.distanceToSqr(obstruction.getLocation()) + .001;
    BlockPos found = null;
    var search = new net.minecraft.world.phys.AABB(from, to).inflate(1);
    for (BlockPos pos : BlockPos.betweenClosed(
        BlockPos.containing(search.minX, search.minY-1, search.minZ),
        BlockPos.containing(search.maxX, search.maxY, search.maxZ))) {
      if (!player.level().hasChunkAt(pos)
          || !(player.level().getBlockEntity(pos) instanceof Reservoir r)
          || !r.collector || r.bottle.isEmpty()) continue;
      var hit = new net.minecraft.world.phys.AABB(pos.getX()+.25,pos.getY()+1.0625,pos.getZ()+.25,
          pos.getX()+.75,pos.getY()+1.625,pos.getZ()+.75).clip(from,to);
      if (hit.isPresent() && from.distanceToSqr(hit.get()) <= nearest) {
        found = pos.immutable(); nearest = from.distanceToSqr(hit.get());
      }
    }
    return found;
  }

  @Override
  public void onRemove(
      BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
    if (!collector
        && !state.is(next.getBlock())
        && level instanceof net.minecraft.server.level.ServerLevel server
        && level.getBlockEntity(pos) instanceof Reservoir tank
        && !tank.creative) {
      FluidSpill.queue(server, pos, tank.tank.getFluid().copy());
    }
    super.onRemove(state, level, pos, next, moving);
  }
}
