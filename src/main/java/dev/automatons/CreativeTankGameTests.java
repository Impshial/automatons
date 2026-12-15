package dev.automatons;

import dev.luminancy.LuminaConfig;
import dev.luminancy.Luminall;
import dev.luminancy.LuminallBottle;
import dev.luminancy.LuminallTankBlockEntity;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fluids.*;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_bottles")
@PrefixGameTestTemplate(false)
public final class CreativeTankGameTests {
  private static LuminallTankBlockEntity tank(GameTestHelper h) {
    BlockPos p = h.absolutePos(new BlockPos(8, 2, 8));
    h.getLevel().setBlock(p.below(), Blocks.STONE.defaultBlockState(), 3);
    h.getLevel().setBlock(p, Luminall.CREATIVE_TANK.get().defaultBlockState(), 3);
    return (LuminallTankBlockEntity) h.getLevel().getBlockEntity(p);
  }

  private static net.minecraft.server.level.ServerPlayer player(GameTestHelper h, BlockPos pos) {
    var p =
        FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "CreativeTankTest"));
    p.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
    p.setPos(Vec3.atBottomCenterOf(pos.south(2)));
    return p;
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void creative_tank_is_an_infinite_extract_only_source_on_every_face(
      GameTestHelper h) {
    LuminallTankBlockEntity r = tank(h);
    h.assertTrue(r.creative && r.getType().isValid(r.getBlockState()), "Incorrect registered type");
    for (Direction side : Direction.values()) {
      var fluid =
          r.getCapability(ForgeCapabilities.FLUID_HANDLER, side)
              .orElseThrow(IllegalStateException::new);
      for (int i = 0; i < 20; i++) {
        h.assertTrue(
            fluid.drain(1000, FluidAction.SIMULATE).getAmount() == 1000
                && fluid.drain(1000, FluidAction.EXECUTE).getAmount() == 1000
                && fluid.getFluidInTank(0).getAmount() == r.capacity(),
            "Depleted source on " + side);
      }
      h.assertTrue(
          fluid.fill(new FluidStack(Luminall.SOURCE.get(), 250), FluidAction.EXECUTE) == 0
              && fluid.fill(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE) == 0
              && fluid.drain(new FluidStack(Fluids.WATER, 1000), FluidAction.EXECUTE).isEmpty()
              && fluid.drain(0, FluidAction.EXECUTE).isEmpty(),
          "Accepted/mixed incoming fluid");
    }
    r.tank.getFluid().shrink(r.capacity());
    r.tank.setFluid(FluidStack.EMPTY);
    h.assertTrue(
        !r.tank.isEmpty() && r.tank.getFluidAmount() == r.capacity(),
        "Mutable fluid copy depleted tank");
    var loaded = new LuminallTankBlockEntity(r.getBlockPos(), r.getBlockState());
    loaded.load(new CompoundTag());
    h.assertTrue(
        loaded.creative && loaded.tank.getFluidAmount() == loaded.capacity(), "Reload lost source");
    var ordinary = new LuminallTankBlockEntity(r.getBlockPos(), Luminall.TANK.get().defaultBlockState());
    ordinary.load(r.saveWithoutMetadata());
    ordinary.tank.drain(Integer.MAX_VALUE, FluidAction.EXECUTE);
    h.assertTrue(
        !ordinary.creative && ordinary.tank.isEmpty(), "Fluid NBT made an ordinary tank infinite");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void creative_tank_fills_whole_bottles_and_buckets_repeatedly(GameTestHelper h) {
    LuminallTankBlockEntity r = tank(h);
    var p = player(h, r.getBlockPos());
    var hit =
        new BlockHitResult(Vec3.atCenterOf(r.getBlockPos()), Direction.UP, r.getBlockPos(), false);
    for (int i = 0; i < 40; i++) {
      p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GLASS_BOTTLE));
      r.getBlockState().use(h.getLevel(), p, InteractionHand.MAIN_HAND, hit);
      h.assertTrue(
          LuminallBottle.amount(p.getMainHandItem()) == LuminaConfig.BOTTLE_VOLUME.get(),
          "Bottle not full");
      p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
      r.getBlockState().use(h.getLevel(), p, InteractionHand.MAIN_HAND, hit);
      h.assertTrue(p.getMainHandItem().is(Luminall.BUCKET.get()), "Bucket not filled");
    }
    p.setItemInHand(InteractionHand.MAIN_HAND, LuminallBottle.create(LuminaConfig.BOTTLE_VOLUME.get()));
    r.getBlockState().use(h.getLevel(), p, InteractionHand.MAIN_HAND, hit);
    h.assertTrue(
        p.getMainHandItem().is(Luminall.BOTTLE.get()) && r.tank.getFluidAmount() == r.capacity(),
        "Consumed incoming bottle or depleted tank");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void creative_tank_wand_pickup_and_replacement_preserve_block_type(
      GameTestHelper h) {
    LuminallTankBlockEntity r = tank(h);
    BlockPos at = r.getBlockPos();
    var p = player(h, at);
    var wand = new ItemStack(Automatons.WAND.get());
    wand.getOrCreateTag().putInt("Mode", 3);
    p.setItemInHand(InteractionHand.MAIN_HAND, wand);
    p.setShiftKeyDown(true);
    var hit = new BlockHitResult(Vec3.atCenterOf(at), Direction.SOUTH, at, false);
    p.gameMode.useItemOn(p, h.getLevel(), wand, InteractionHand.MAIN_HAND, hit);
    h.assertTrue(h.getLevel().getBlockEntity(at) == r, "Survival packed a creative tank");
    p.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
    p.gameMode.useItemOn(p, h.getLevel(), wand, InteractionHand.MAIN_HAND, hit);
    h.assertTrue(h.getLevel().isEmptyBlock(at)
        && p.getInventory().countItem(Luminall.CREATIVE_TANK_ITEM.get()) == 1, "Did not pack one creative tank");
    ItemStack packed = p.getInventory().items.stream()
        .filter(stack -> stack.is(Luminall.CREATIVE_TANK_ITEM.get())).findFirst().orElseThrow();
    p.getInventory().removeItem(packed);
    var fluid = FluidUtil.getFluidHandler(packed).orElseThrow(IllegalStateException::new);
    for (int i = 0; i < 20; i++)
      h.assertTrue(
          fluid.drain(1000, FluidAction.EXECUTE).getAmount() == 1000, "Packed source depleted");
    p.setShiftKeyDown(false);
    p.setItemInHand(InteractionHand.MAIN_HAND, packed);
    var support = new BlockHitResult(Vec3.atBottomCenterOf(at), Direction.UP, at.below(), false);
    p.gameMode.useItemOn(p, h.getLevel(), packed, InteractionHand.MAIN_HAND, support);
    h.assertTrue(
        p.getMainHandItem().is(Luminall.CREATIVE_TANK_ITEM.get())
            && h.getLevel().getBlockEntity(at) instanceof LuminallTankBlockEntity placed
            && placed.creative
            && placed.tank.getFluidAmount() == placed.capacity(),
        "Replacement lost creative source");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void creative_tank_break_drops_the_creative_item_without_spilling(
      GameTestHelper h) {
    LuminallTankBlockEntity r = tank(h);
    BlockPos at = r.getBlockPos();
    h.getLevel().destroyBlock(at, true);
    h.runAfterDelay(
        3,
        () -> {
          var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(2));
          h.assertTrue(
              h.getLevel().isEmptyBlock(at)
                  && drops.size() == 1
                  && drops.get(0).getItem().is(Luminall.CREATIVE_TANK_ITEM.get()),
              "Break spilled or changed item type");
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void creative_tank_does_not_drain_collectors_and_refuels_machine(GameTestHelper h) {
    LuminallTankBlockEntity r = tank(h);
    BlockPos below = r.getBlockPos().below();
    h.getLevel().setBlock(below, Luminall.COLLECTOR.get().defaultBlockState(), 3);
    var collector = (LuminallTankBlockEntity) h.getLevel().getBlockEntity(below);
    collector.tank.setFluid(new FluidStack(Luminall.SOURCE.get(), 1000));
    collector.fillTankAbove();
    h.assertTrue(collector.tank.getFluidAmount() == 1000, "Creative tank consumed collector fluid");
    Machine m = MachineParts.ENTITY.get().create(h.getLevel());
    ItemStack source = new ItemStack(Luminall.CREATIVE_TANK_ITEM.get());
    for (int i = 0; i < 4; i++) source = m.refuelContainer(source);
    h.assertTrue(
        m.fuel == MachineRules.FUEL_THIRDS
            && source.is(Luminall.CREATIVE_TANK_ITEM.get())
            && FluidUtil.getFluidHandler(source)
                    .orElseThrow(IllegalStateException::new)
                    .getFluidInTank(0)
                    .getAmount()
                == r.capacity(),
        "Creative refueling depleted source or overfilled engine");
    h.succeed();
  }
}
