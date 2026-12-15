package dev.automatons;

import dev.luminancy.Luminall;
import dev.luminancy.LuminallBottle;
import dev.luminancy.LuminallTankBlockEntity;
import dev.luminancy.LuminallTankBlock;
import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fluids.*;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_bottles")
@PrefixGameTestTemplate(false)
public final class BottleTankGameTests {
  private record Rig(LuminallTankBlockEntity r, net.minecraft.server.level.ServerPlayer p, BlockHitResult hit) {
    void click() { r.getBlockState().use(r.getLevel(),p,InteractionHand.MAIN_HAND,hit); }
    void fluid(int amount) { r.tank.setFluid(new FluidStack(Luminall.SOURCE.get(),amount)); }
  }
  private static Rig rig(GameTestHelper h, boolean collector) {
    BlockPos pos=h.absolutePos(new BlockPos(8,2,8));
    h.getLevel().setBlock(pos,(collector?Luminall.COLLECTOR.get():Luminall.TANK.get()).defaultBlockState(),3);
    var r=(LuminallTankBlockEntity)h.getLevel().getBlockEntity(pos);
    var p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"BottleTankTest"));
    p.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
    p.setPos(Vec3.atBottomCenterOf(pos.south(2)));
    return new Rig(r,p,new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false));
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void tank_bottles_require_full_serving_and_preserve_stack(GameTestHelper h) {
    var t=rig(h,false); t.fluid(249);
    t.p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.GLASS_BOTTLE,2)); t.click();
    h.assertTrue(t.p.getMainHandItem().getCount()==2 && t.r.tank.getFluidAmount()==249,
        "Insufficient fluid changed bottle or tank");
    t.fluid(500); t.click();
    h.assertTrue(t.p.getMainHandItem().is(Items.GLASS_BOTTLE) && t.p.getMainHandItem().getCount()==1
        && t.r.tank.getFluidAmount()==250
        && t.p.getInventory().items.stream().filter(s->s.is(Luminall.BOTTLE.get())).count()==1,
        "Stacked glass filling lost an item or fluid");
    t.click(); h.assertTrue(LuminallBottle.amount(t.p.getMainHandItem())==250 && t.r.tank.isEmpty(),
        "Last bottle did not replace held glass");
    t.click(); h.assertTrue(t.p.getMainHandItem().is(Items.GLASS_BOTTLE)
        && t.r.tank.getFluidAmount()==250,"Full bottle did not pour completely");
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void tank_full_inventory_drops_filled_bottle_without_loss(GameTestHelper h) {
    var t=rig(h,false); t.fluid(250);
    for(int i=0;i<36;i++) t.p.getInventory().setItem(i,new ItemStack(Items.STONE,64));
    t.p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.GLASS_BOTTLE,2)); t.click();
    var items=h.getLevel().getEntitiesOfClass(ItemEntity.class,t.p.getBoundingBox().inflate(3),
        e->e.getItem().is(Luminall.BOTTLE.get()));
    h.assertTrue(items.size()==1 && LuminallBottle.amount(items.get(0).getItem())==250
        && t.p.getMainHandItem().getCount()==1 && t.r.tank.isEmpty(),"Overflow bottle lost or duplicated");
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void tank_bucket_requires_thousand_and_water_bottle_is_supported(GameTestHelper h) {
    var t=rig(h,false); t.fluid(999); t.p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.BUCKET));
    t.click(); h.assertTrue(t.p.getMainHandItem().is(Items.BUCKET) && t.r.tank.getFluidAmount()==999,
        "Partly filled a bucket");
    t.fluid(1000); t.click(); h.assertTrue(t.p.getMainHandItem().is(Luminall.BUCKET.get()) && t.r.tank.isEmpty(),
        "Bucket did not take exactly 1000");
    t.r.tank.setFluid(new FluidStack(net.minecraft.world.level.material.Fluids.WATER,250));
    t.p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.GLASS_BOTTLE)); t.click();
    h.assertTrue(t.p.getMainHandItem().is(Items.POTION)
        && net.minecraft.world.item.alchemy.PotionUtils.getPotion(t.p.getMainHandItem())
            ==net.minecraft.world.item.alchemy.Potions.WATER && t.r.tank.isEmpty(),"Water bottle filling failed");
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void bottle_capability_cannot_split_or_partly_fill(GameTestHelper h) {
    var bottle=LuminallBottle.create(250);
    var cap=FluidUtil.getFluidHandler(bottle).orElseThrow(IllegalStateException::new);
    h.assertTrue(cap.drain(249,FluidAction.EXECUTE).isEmpty() && LuminallBottle.amount(bottle)==250,
        "A pipe split a bottle");
    h.assertTrue(cap.drain(250,FluidAction.SIMULATE).getAmount()==250 && LuminallBottle.amount(bottle)==250,
        "Simulation changed bottle");
    h.assertTrue(cap.drain(250,FluidAction.EXECUTE).getAmount()==250 && cap.getContainer().is(Items.GLASS_BOTTLE),
        "Whole drain did not return glass");
    h.assertTrue(cap.fill(new FluidStack(Luminall.SOURCE.get(),249),FluidAction.EXECUTE)==0,
        "Capability created a partly filled bottle");
    h.assertTrue(cap.fill(new FluidStack(Luminall.SOURCE.get(),250),FluidAction.EXECUTE)==250,
        "Capability refused full serving");
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void collector_waits_then_fills_and_right_click_picks_up_bottle(GameTestHelper h) {
    var t=rig(h,true); t.fluid(249); t.r.bottle=new ItemStack(Items.GLASS_BOTTLE); t.r.fillBottle();
    h.assertTrue(t.r.bottle.is(Items.GLASS_BOTTLE) && t.r.tank.getFluidAmount()==249,
        "Collector created a partial bottle");
    t.fluid(300); t.r.fillBottle();
    h.assertTrue(LuminallBottle.amount(t.r.bottle)==250 && t.r.tank.getFluidAmount()==50,"Whole fill failed");
    var wand=new ItemStack(Automatons.WAND.get()); wand.getOrCreateTag().putInt("Mode",3);
    t.p.setItemInHand(InteractionHand.MAIN_HAND,wand); t.p.setShiftKeyDown(true);
    // Aim horizontally through the floating bottle, above the collector's block.
    var pos=t.r.getBlockPos(); t.p.setPos(pos.getX()+.5,pos.getY()+1.35-t.p.getEyeHeight(),pos.getZ()+2.5);
    t.p.setYRot(180); t.p.setXRot(0);
    h.assertTrue(pos.equals(LuminallTankBlock.bottleTarget(t.p)),"Floating bottle cannot be targeted");
    t.p.setShiftKeyDown(false); t.click();
    h.assertTrue(t.r.bottle.isEmpty() && h.getLevel().getBlockEntity(pos)==t.r && t.r.tank.getFluidAmount()==50,
        "Right-click broke collector or lost basin fluid");
    h.assertTrue(t.p.getMainHandItem().is(Automatons.WAND.get())
        && t.p.getInventory().items.stream().filter(item->item.is(Luminall.BOTTLE.get())
            && LuminallBottle.amount(item)==250).count()==1,"Pickup lost bottle or replaced held item");
    h.assertTrue(!LuminallTankBlock.pickupBottle(t.p,pos,InteractionHand.MAIN_HAND),"Repeated pickup duplicated bottle");
    t.r.bottle=new ItemStack(Items.GLASS_BOTTLE); t.p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
    t.click(); h.assertTrue(t.r.bottle.isEmpty() && t.p.getMainHandItem().is(Items.GLASS_BOTTLE),
        "Empty-hand pickup of empty bottle failed"); h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void collector_pickup_full_inventory_drops_exactly_one_bottle(GameTestHelper h) {
    var t=rig(h,true); t.r.bottle=LuminallBottle.create(250);
    for(int i=0;i<36;i++) t.p.getInventory().setItem(i,new ItemStack(Items.STONE,64));
    t.click();
    var drops=h.getLevel().getEntitiesOfClass(ItemEntity.class,t.p.getBoundingBox().inflate(3),
        e->e.getItem().is(Luminall.BOTTLE.get()));
    h.assertTrue(t.r.bottle.isEmpty() && drops.size()==1 && LuminallBottle.amount(drops.get(0).getItem())==250
        && t.p.getMainHandItem().is(Items.STONE) && t.p.getMainHandItem().getCount()==64,
        "Full inventory pickup lost or duplicated bottle/held item"); h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void shift_wand_still_packs_tank_above_collector(GameTestHelper h) {
    var t=rig(h,true); var pos=t.r.getBlockPos().above();
    h.getLevel().setBlock(pos,Luminall.TANK.get().defaultBlockState(),3);
    var tank=(LuminallTankBlockEntity)h.getLevel().getBlockEntity(pos); tank.tank.setFluid(new FluidStack(Luminall.SOURCE.get(),500));
    var wand=new ItemStack(Automatons.WAND.get()); wand.getOrCreateTag().putInt("Mode",3);
    t.p.setItemInHand(InteractionHand.MAIN_HAND,wand); t.p.setShiftKeyDown(true);
    var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.SOUTH,pos,false);
    t.p.gameMode.useItemOn(t.p,h.getLevel(),wand,InteractionHand.MAIN_HAND,hit);
    var drops=h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(2),
        e->e.getItem().is(Luminall.TANK_ITEM.get()));
    h.assertTrue(h.getLevel().getBlockEntity(t.r.getBlockPos())==t.r && h.getLevel().isEmptyBlock(pos)
        && drops.isEmpty() && t.p.getInventory().countItem(Luminall.TANK_ITEM.get())==1,"Tank pickup removed collector or duplicated tank");
    var fluid=FluidStack.loadFluidStackFromNBT(BlockItem.getBlockEntityData(t.p.getInventory().items.stream().filter(s -> s.is(Luminall.TANK_ITEM.get())).findFirst().orElseThrow()).getCompound("Tank"));
    h.assertTrue(fluid.getAmount()==500,"Tank pickup lost contents"); h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void old_partial_collector_bottles_preserve_both_saved_amounts(GameTestHelper h) {
    var t=rig(h,true); t.fluid(100); t.r.bottle=LuminallBottle.create(250);
    t.r.bottle.getOrCreateTag().putInt("Amount",125);
    var loaded=new LuminallTankBlockEntity(t.r.getBlockPos(),t.r.getBlockState()); loaded.load(t.r.saveWithoutMetadata());
    h.assertTrue(LuminallBottle.amount(loaded.bottle)==125 && loaded.tank.getFluidAmount()==100,
        "Saved bottle and tank did not retain their own contents");
    loaded.fillBottle();
    h.assertTrue(LuminallBottle.amount(loaded.bottle)==125 && loaded.tank.getFluidAmount()==100,
        "An occupied bottle slot changed the saved amounts");
    loaded.bottle=new ItemStack(Items.GLASS_BOTTLE);
    loaded.tank.fill(new FluidStack(Luminall.SOURCE.get(),150),FluidAction.EXECUTE);
    loaded.fillBottle();
    h.assertTrue(LuminallBottle.amount(loaded.bottle)==250 && loaded.tank.isEmpty(),"Empty bottle did not fill after retrieval");
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void whole_bottle_drinks_and_respects_full_player_bank(GameTestHelper h) {
    LuminallGameTests.full_bottle_drinking_ignores_hunger_and_obeys_bank_capacity(h);
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void machine_cannot_split_bottle_to_fit_fuel_capacity(GameTestHelper h) {
    MachineGameTests.partial_refueling_preserves_overflow_and_fraction_on_reload(h);
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void collector_bottle_survives_pickup_reload_and_break(GameTestHelper h) {
    LuminallGameTests.bottles_whole_filling_retrieval_persistence_and_break(h);
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void bucket_and_pipe_compete_without_partial_bottle(GameTestHelper h) {
    LuminallGameTests.bucket_pipe_bottle_accounting_and_capability_sides(h);
  }
}
