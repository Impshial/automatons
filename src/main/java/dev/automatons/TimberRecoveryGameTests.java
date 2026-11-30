package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_timber_recovery")
@PrefixGameTestTemplate(false)
public final class TimberRecoveryGameTests {
  @GameTest(template = "empty", timeoutTicks = 40)
  public static void paired_arm_and_leg_recipes(GameTestHelper h) {
    RedesignGameTests.translated_arm_and_leg_recipes(h);
  }

  private static Timber falling(GameTestHelper h, boolean supported) {
    Timber t = Automatons.TIMBER.get().create(h.getLevel());
    t.owner = UUID.randomUUID(); t.rigidFall = true; t.placeOnLanding = true;
    t.direction = Direction.NORTH;
    BlockPos root = h.absolutePos(new BlockPos(10, 5, 10));
    for (int i : new int[] {0, 2}) {
      BlockPos target = root.north(i);
      t.sources.add(root.above(i)); t.targets.add(target);
      t.wood.add(Blocks.OAK_LOG.defaultBlockState());
      t.sweep.add(root.above(i)); t.sweep.add(target);
      h.getLevel().setBlock(target.below(), (supported ? Blocks.DIRT : Blocks.AIR).defaultBlockState(), 3);
    }
    t.setPos(Vec3.atBottomCenterOf(root));
    CompoundTag saved = t.saveWithoutId(new CompoundTag()); saved.putInt("Progress", 24);
    t.load(saved); h.getLevel().addFreshEntity(t);
    return t;
  }

  private static int items(GameTestHelper h, Timber t, Item item) {
    return h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(t.blockPosition()).inflate(12))
        .stream().filter(e -> e.getItem().is(item)).mapToInt(e -> e.getItem().getCount()).sum();
  }

  @GameTest(template = "empty", timeoutTicks = 160)
  public static void lost_support_recovers_saved_tree_exactly_once(GameTestHelper h) {
    Timber t = falling(h, false);
    t.crownLoot.add(new ItemStack(Items.OAK_SAPLING, 2));
    h.runAfterDelay(50, () -> {
      h.assertTrue(t.paused && t.progress() == 24, "Did not reproduce the saved stalled fall");
      CompoundTag saved = t.saveWithoutId(new CompoundTag()); t.discard();
      Timber loaded = Automatons.TIMBER.get().create(h.getLevel()); loaded.load(saved);
      h.getLevel().addFreshEntity(loaded);
      h.runAfterDelay(65, () -> {
        h.assertTrue(loaded.isRemoved(), "Stalled animation did not recover across reload");
        h.assertTrue(items(h, loaded, Items.OAK_LOG) == 2 && items(h, loaded, Items.OAK_SAPLING) == 2,
            "Recovery duplicated or lost tree contents");
        h.assertTrue(loaded.targets.stream().noneMatch(p -> Timber.reserves(h.getLevel(), p, null)),
            "Recovered tree retained reservations");
        h.succeed();
      });
    });
  }

  @GameTest(template = "empty", timeoutTicks = 160)
  public static void blocked_landing_preserves_replacement_and_returns_wood(GameTestHelper h) {
    Timber t = falling(h, true);
    BlockPos replacement = t.targets.get(1);
    h.getLevel().setBlock(replacement, Blocks.CHEST.defaultBlockState(), 3);
    var chest = (net.minecraft.world.level.block.entity.ChestBlockEntity)h.getLevel().getBlockEntity(replacement);
    chest.setItem(0, new ItemStack(Items.DIAMOND, 7));
    h.runAfterDelay(115, () -> {
      h.assertTrue(t.isRemoved() && items(h, t, Items.OAK_LOG) == 2, "Blocked landing retained or lost timber");
      h.assertTrue(h.getLevel().getBlockEntity(replacement) == chest && chest.getItem(0).getCount() == 7,
          "Recovery changed the replacement chest");
      h.succeed();
    });
  }

  @GameTest(template = "empty", timeoutTicks = 90)
  public static void temporary_obstruction_resumes_without_replaying_fall(GameTestHelper h) {
    Timber t = falling(h, true); BlockPos obstacle = t.targets.get(1);
    h.getLevel().setBlock(obstacle, Blocks.STONE.defaultBlockState(), 3);
    h.runAfterDelay(25, () -> {
      h.assertTrue(t.progress() == 24, "Paused fall restarted");
      h.getLevel().setBlock(obstacle, Blocks.AIR.defaultBlockState(), 3);
    });
    h.runAfterDelay(45, () -> {
      h.assertTrue(t.isRemoved() && t.hasPlacedBlocks(), "Transient obstruction prevented normal landing: "
          + t.progress() + "/" + t.duration + " paused=" + t.paused + " placed=" + t.hasPlacedBlocks()
          + " root=" + t.blockPosition() + " targets=" + t.targets.stream().map(p -> p + "="
          + h.getLevel().getBlockState(p) + " support=" + h.getLevel().getBlockState(p.below())
          + " allowed=" + Permissions.allowed(h.getLevel(), p, t.owner, Permissions.Action.FALL)).toList());
      for (BlockPos p : t.targets) {
        h.assertTrue(h.getLevel().getBlockState(p).is(Blocks.OAK_LOG), "Landed log missing");
        h.assertTrue(!TreeFinder.isRoot(h.getLevel(), p), "Fallen log can start another fall");
        h.assertTrue(h.getLevel().destroyBlock(p, true), "Landed log cannot be mined");
      }
      h.assertTrue(items(h, t, Items.OAK_LOG) == 2, "Normal mining payout incorrect");
      h.succeed();
    });
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void saved_recovery_pays_only_remaining_loot(GameTestHelper h) {
    Timber t = falling(h, false);
    CompoundTag saved = t.saveWithoutId(new CompoundTag()); t.discard();
    saved.putBoolean("Recovering", true);
    CompoundTag consumed = new CompoundTag(); consumed.putBoolean("s0", true); consumed.putBoolean("s1", true);
    saved.put("Consumed", consumed); saved.putInt("PendingIndex", -1);
    ListTag pending = new ListTag(); pending.add(new ItemStack(Items.OAK_LOG).save(new CompoundTag()));
    saved.put("PendingLoot", pending);
    Timber loaded = Automatons.TIMBER.get().create(h.getLevel()); loaded.load(saved);
    h.getLevel().addFreshEntity(loaded);
    h.runAfterDelay(5, () -> {
      h.assertTrue(loaded.isRemoved() && items(h, loaded, Items.OAK_LOG) == 1, "Recovery replayed paid loot");
      h.succeed();
    });
  }

  @GameTest(template = "empty", timeoutTicks = 100)
  public static void normal_worker_landing_and_harvest(GameTestHelper h) {
    TimberGameTests.landed_logs_are_real_blocks_and_chopped_exactly_once(h);
  }

  @GameTest(template = "empty", timeoutTicks = 120)
  public static void worker_pending_cargo_survives_reload(GameTestHelper h) {
    TimberGameTests.real_log_pending_loot_survives_reload_and_sweeps(h);
  }
}
