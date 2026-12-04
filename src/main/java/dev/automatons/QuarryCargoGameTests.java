package dev.automatons;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_quarry_lining")
@PrefixGameTestTemplate(false)
public final class QuarryCargoGameTests {
  @GameTest(template = "empty", timeoutTicks = 60)
  public static void cargo_migration_menu_reopen_and_smaller_job_preserve_items(GameTestHelper h) {
    var w = Automatons.LUMBERTON.get().create(h.getLevel());
    w.setJob(WorkerJob.QUARRYTON);
    w.owner = UUID.randomUUID();
    h.assertTrue(w.cargo.getSlots() == 18, "Default quarry cargo must be 18");
    int base = Balance.CARGO.get();
    try {
      Balance.CARGO.set(6);
      h.assertTrue(
          Inventories.cargoSlots(WorkerJob.QUARRYTON) == 12
              && Inventories.cargoSlots(WorkerJob.RUNNERTON) == 12
              && Inventories.cargoSlots(WorkerJob.LUMBERTON) == 6,
          "Configured multipliers");
    } finally {
      Balance.CARGO.set(base);
    }
    w.cargo.setSize(9);
    for (int i = 0; i < 9; i++) w.cargo.setStackInSlot(i, new ItemStack(Items.COBBLESTONE, i + 1));
    CompoundTag saved = new CompoundTag();
    w.addAdditionalSaveData(saved);
    var loaded = Automatons.LUMBERTON.get().create(h.getLevel());
    loaded.readAdditionalSaveData(saved);
    h.assertTrue(loaded.cargo.getSlots() == 18, "Old nine-slot save was not expanded");
    for (int i = 0; i < 9; i++)
      h.assertTrue(loaded.cargo.getStackInSlot(i).getCount() == i + 1, "Original slot moved");
    loaded.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3, 2, 3))));
    h.getLevel().addFreshEntity(loaded);
    loaded.setNoAi(true);
    var player =
        FakePlayerFactory.get(h.getLevel(), new GameProfile(loaded.owner, "QuarryCargoTest"));
    player.setPos(loaded.position());
    loaded.cargo.setStackInSlot(17, new ItemStack(Items.DIAMOND, 7));
    for (int pass = 0; pass < 2; pass++) {
      var menu = new WorkMenu(pass + 1, player.getInventory(), null, loaded);
      menu.view = 1;
      h.assertTrue(
          menu.ownSlots == 32
              && menu.slots.get(22).y == 108
              && !menu.slots.get(23).isActive()
              && menu.slots.get(32).y > menu.slots.get(31).y + 18,
          "Second row/menu spacing");
      h.assertTrue(menu.quickMoveStack(player, 22).getCount() == 7, "Slot 18 shift click failed");
      h.assertTrue(loaded.cargo.getStackInSlot(17).isEmpty(), "Slot 18 transfer duplicated");
      player.getInventory().clearContent();
      loaded.cargo.setStackInSlot(17, new ItemStack(Items.DIAMOND, 7));
    }
    CompoundTag reload = new CompoundTag();
    loaded.addAdditionalSaveData(reload);
    var restored = Automatons.LUMBERTON.get().create(h.getLevel());
    restored.readAdditionalSaveData(reload);
    h.assertTrue(restored.cargo.getStackInSlot(17).getCount() == 7, "Reload lost second row");
    for (int i = 0; i < 18; i++) restored.cargo.setStackInSlot(i, new ItemStack(Items.DIAMOND, 64));
    var before = restored.cargo.serializeNBT();
    h.assertTrue(
        !restored.setJob(WorkerJob.LUMBERTON) && restored.cargo.serializeNBT().equals(before),
        "Overflow reassignment lost cargo");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void packing_and_deploying_preserve_both_rows_without_hidden_inventory(
      GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 0);
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    for (int i = 0; i < 18; i++) w.cargo.setStackInSlot(i, new ItemStack(Items.DIAMOND, i + 1));
    var id = w.getUUID();
    var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(w.owner, "QuarryPackingTest"));
    var existing =
        h
            .getLevel()
            .getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class, w.getBoundingBox().inflate(2))
            .stream()
            .map(net.minecraft.world.entity.Entity::getUUID)
            .collect(java.util.stream.Collectors.toSet());
    h.assertTrue(WorkerIdentity.pack(w, player), "Packing rejected");
    var drops =
        h
            .getLevel()
            .getEntitiesOfClass(
                net.minecraft.world.entity.item.ItemEntity.class, w.getBoundingBox().inflate(2))
            .stream()
            .filter(e -> !existing.contains(e.getUUID()))
            .toList();
    h.assertTrue(
        drops.stream()
                .filter(e -> e.getItem().is(Items.DIAMOND))
                .mapToInt(e -> e.getItem().getCount())
                .sum()
            == 171,
        "Packing lost or duplicated second-row cargo");
    var identity =
        drops.stream()
            .filter(e -> e.getItem().is(Automatons.AUTOMATON_ITEM.get()))
            .findFirst()
            .orElseThrow();
    var packed = identity.getItem().copy();
    identity.discard();
    h.assertTrue(
        !packed.getTag().getCompound("Automaton").contains("Cargo"), "Duplicated hidden cargo");
    h.runAfterDelay(
        2,
        () -> {
          var floor = r.site().getBlockPos().offset(-20, -1, 0);
          h.getLevel().setBlock(floor, Blocks.STONE.defaultBlockState(), 18);
          h.getLevel().setBlock(floor.above(), Blocks.AIR.defaultBlockState(), 18);
          h.getLevel().setBlock(floor.above(2), Blocks.AIR.defaultBlockState(), 18);
          player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, packed);
          var hit =
              new net.minecraft.world.phys.BlockHitResult(
                  Vec3.atCenterOf(floor), Direction.UP, floor, false);
          h.assertTrue(
              packed
                  .useOn(
                      new net.minecraft.world.item.context.UseOnContext(
                          player, net.minecraft.world.InteractionHand.MAIN_HAND, hit))
                  .consumesAction(),
              "Unpack failed");
          var deployed = (Lumberton) h.getLevel().getEntity(id);
          h.assertTrue(
              deployed != null && deployed.cargo.getSlots() == 18 && deployed.cargoEmpty(),
              "Unpacked cargo size disagrees");
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 400)
  public static void quarry_mines_into_slot_ten(GameTestHelper h) {
    capacity(h, 9, false);
  }

  @GameTest(template = "empty", timeoutTicks = 400)
  public static void quarry_mines_into_slot_eighteen(GameTestHelper h) {
    capacity(h, 17, false);
  }

  @GameTest(template = "empty", timeoutTicks = 400)
  public static void quarry_mines_with_all_slots_occupied_when_stack_has_room(GameTestHelper h) {
    capacity(h, 17, true);
  }

  private static void capacity(GameTestHelper h, int occupied, boolean partial) {
    var r = QuarryLiningGameTests.rig(h, Direction.SOUTH, 112);
    var s = r.site();
    var p = s.mine.quarry.cell(s.mine, 112);
    h.getLevel().setBlock(p, Blocks.STONE.defaultBlockState(), 18);
    var w = QuarryLiningGameTests.worker(h, r, p);
    for (int i = 1; i < occupied; i++) w.cargo.setStackInSlot(i, new ItemStack(Items.OAK_LOG, 64));
    if (partial) w.cargo.setStackInSlot(17, new ItemStack(Items.COBBLESTONE, 63));
    h.onEachTick(
        () -> {
          if (!s.mine.quarry.done.get(112)) return;
          h.assertTrue(
              w.cargo.getStackInSlot(occupied).is(Items.COBBLESTONE)
                  && w.cargo.getStackInSlot(occupied).getCount() == (partial ? 64 : 1),
              "Expanded slot not used");
          h.assertTrue(w.tools.getStackInSlot(0).getDamageValue() == 1, "Unexpected extra cuts");
          w.setNoAi(true);
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 2000)
  public static void multiple_drops_wait_for_actual_unload_of_both_rows_then_resume(
      GameTestHelper h) {
    var r = QuarryLiningGameTests.rig(h, Direction.SOUTH, 112);
    var s = r.site();
    var p = s.mine.quarry.cell(s.mine, 112);
    h.getLevel().setBlock(p, Blocks.REDSTONE_ORE.defaultBlockState(), 18);
    var w = QuarryLiningGameTests.worker(h, r, p);
    for (int i = 1; i < 17; i++) w.cargo.setStackInSlot(i, new ItemStack(Items.OAK_LOG, 64));
    w.cargo.setStackInSlot(17, new ItemStack(Items.REDSTONE, 63));
    var chest = s.project().chests(h.getLevel()).get(0);
    Storage.handler(h.getLevel(), chest, s)
        .insertItem(0, new ItemStack(Items.COBBLESTONE, 64), false);
    s.refreshStorage();
    boolean[] unloaded = {false};
    h.onEachTick(
        () -> {
          if (w.mining.carried(Items.OAK_LOG) < 1024 && !s.mine.quarry.done.get(112)) {
            h.assertTrue(
                h.getLevel().getBlockState(p).is(Blocks.REDSTONE_ORE),
                "Ore broken before all drops fit");
            unloaded[0] = true;
          }
          if (h.getTick() % 200 == 0)
            System.out.println(
                "CARGO_TRIP "
                    + w.mining.diagnostic()
                    + " lift="
                    + QuarryElevator.get(s).diagnostic());
          if (!s.mine.quarry.done.get(112)) return;
          int logs = 0, redstone = w.mining.carried(Items.REDSTONE);
          for (var pos : s.chests) {
            var inventory = Storage.handler(h.getLevel(), pos, s);
            if (inventory == null) continue;
            for (int i = 0; i < inventory.getSlots(); i++) {
              var stack = inventory.getStackInSlot(i);
              if (stack.is(Items.OAK_LOG)) logs += stack.getCount();
              if (stack.is(Items.REDSTONE)) redstone += stack.getCount();
            }
          }
          h.assertTrue(
              unloaded[0] && logs == 1024 && redstone >= 67 && redstone <= 68,
              "Unload/drop conservation failed");
          h.assertTrue(w.tools.getStackInSlot(0).getDamageValue() == 1, "Ore mined more than once");
          w.setNoAi(true);
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 1000)
  public static void torch_and_cobble_split_between_chests_complete_one_supply_trip(
      GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 0);
    var s = r.site();
    var w = QuarryElevatorGameTests.worker(h, r, 0);
    for (int i = 0; i < w.cargo.getSlots(); i++) w.cargo.setStackInSlot(i, ItemStack.EMPTY);
    var chests =
        s.project().chests(h.getLevel()).stream()
            .map(p -> Storage.canonical(h.getLevel(), p))
            .distinct()
            .sorted()
            .toList();
    Storage.handler(h.getLevel(), chests.get(0), s)
        .insertItem(40, new ItemStack(Items.COBBLESTONE, 64), false);
    Storage.handler(h.getLevel(), chests.get(chests.size() - 1), s)
        .insertItem(30, new ItemStack(Items.TORCH, 64), false);
    w.setPos(
        Vec3.atBottomCenterOf(
            new SiteLayout(s.project(), h.getLevel()).logical(new BlockPos(7, 0, 3))));
    s.refreshStorage();
    w.setNoAi(false);
    h.onEachTick(
        () -> {
          if (w.mining.carried(Items.TORCH) >= 16 && w.mining.carried(Items.COBBLESTONE) >= 32) {
            w.setNoAi(true);
            h.succeed();
          }
        });
  }
}
