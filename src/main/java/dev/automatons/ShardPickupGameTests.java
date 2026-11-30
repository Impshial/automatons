package dev.automatons;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.util.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_infusion")
@PrefixGameTestTemplate(false)
public final class ShardPickupGameTests {
  private static Infuser pedestal(GameTestHelper h) {
    BlockPos local = new BlockPos(2, 1, 2);
    h.setBlock(local, Automatons.INFUSER.get());
    return (Infuser) h.getLevel().getBlockEntity(h.absolutePos(local));
  }

  private static FakePlayer player(GameTestHelper h, Infuser inf) {
    var p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "ShardPickup"));
    p.moveTo(Vec3.atBottomCenterOf(inf.getBlockPos().south()));
    p.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
    return p;
  }

  private static InteractionResult use(GameTestHelper h, Infuser inf, FakePlayer p,
      InteractionHand hand, int corner) {
    return inf.getBlockState().use(h.getLevel(), p, hand,
        new BlockHitResult(inf.shardPosition(corner), Direction.UP, inf.getBlockPos(), false));
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void collect_all_corners_into_one_stack_without_reinserting(GameTestHelper h) {
    var inf = pedestal(h);
    var p = player(h, inf);
    p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    for (int i = 0; i < 4; i++) {
      inf.shards[i] = new ItemStack(Automatons.INFUSED_LUMITE.get());
      inf.donors[i] = p.getUUID();
      inf.transferring[i] = true;
    }
    for (int i = 0; i < 4; i++) {
      h.assertTrue(use(h, inf, p, InteractionHand.MAIN_HAND, i) == InteractionResult.CONSUME,
          "Pickup fell through to offhand");
      h.assertTrue(p.getMainHandItem().getCount() == i + 1, "Incorrect collected count");
      h.assertTrue(inf.shards[i].isEmpty() && inf.donors[i] == null && !inf.transferring[i],
          "Source corner still active");
      use(h, inf, p, InteractionHand.MAIN_HAND, i);
      h.assertTrue(inf.shards[i].isEmpty() && p.getMainHandItem().getCount() == i + 1,
          "Completed shard reinserted or duplicated");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void full_stack_and_offhand_fallback_preserve_source(GameTestHelper h) {
    var inf = pedestal(h);
    var p = player(h, inf);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Automatons.INFUSED_LUMITE.get(), 63));
    p.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
    inf.shards[0] = new ItemStack(Automatons.INFUSED_LUMITE.get());
    inf.donors[0] = p.getUUID();
    use(h, inf, p, InteractionHand.MAIN_HAND, 0);
    h.assertTrue(p.getMainHandItem().getCount() == 64 && inf.shards[0].isEmpty(), "Stack did not reach capacity");
    inf.shards[0] = new ItemStack(Automatons.INFUSED_LUMITE.get());
    inf.donors[0] = p.getUUID();
    h.assertTrue(use(h, inf, p, InteractionHand.MAIN_HAND, 0) == InteractionResult.CONSUME,
        "Full stack passed interaction onward");
    use(h, inf, p, InteractionHand.OFF_HAND, 0);
    h.assertTrue(p.getMainHandItem().getCount() == 64 && p.getOffhandItem().isEmpty()
        && inf.shards[0].getCount() == 1 && p.getUUID().equals(inf.donors[0]),
        "Full stack lost a shard or silently filled offhand");
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.STICK));
    p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Automatons.INFUSED_LUMITE.get(), 3));
    use(h, inf, p, InteractionHand.OFF_HAND, 0);
    h.assertTrue(p.getOffhandItem().getCount() == 4 && inf.shards[0].isEmpty(), "Matching offhand stack rejected");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void ownership_metadata_and_partial_shards_are_preserved(GameTestHelper h) {
    var inf = pedestal(h);
    var p = player(h, inf);
    var held = new ItemStack(Automatons.INFUSED_LUMITE.get(), 3);
    held.getOrCreateTag().putString("PickupTest", "same");
    p.setItemInHand(InteractionHand.MAIN_HAND, held);
    inf.shards[0] = held.copyWithCount(1);
    UUID stranger = UUID.randomUUID();
    inf.donors[0] = stranger;
    use(h, inf, p, InteractionHand.MAIN_HAND, 0);
    h.assertTrue(held.getCount() == 3 && inf.shards[0].getCount() == 1
        && stranger.equals(inf.donors[0]), "Another donor's shard was taken");
    inf.donors[0] = p.getUUID();
    inf.shards[0].getOrCreateTag().putString("PickupTest", "different");
    use(h, inf, p, InteractionHand.MAIN_HAND, 0);
    h.assertTrue(held.getCount() == 3 && inf.shards[0].getCount() == 1
        && inf.shards[0].getTag().getString("PickupTest").equals("different"), "Different metadata was merged");
    inf.shards[0].getOrCreateTag().putString("PickupTest", "same");
    use(h, inf, p, InteractionHand.MAIN_HAND, 0);
    h.assertTrue(held.getCount() == 4 && held.getTag().getString("PickupTest").equals("same")
        && inf.shards[0].isEmpty(), "Matching tagged shard did not merge");
    inf.shards[0] = new ItemStack(Automatons.LUMITE_SHARD.get());
    inf.shards[0].getOrCreateTag().putInt("LuminaPaidThirds", 30);
    inf.donors[0] = p.getUUID();
    use(h, inf, p, InteractionHand.MAIN_HAND, 0);
    h.assertTrue(held.getCount() == 4 && inf.shards[0].getTag().getInt("LuminaPaidThirds") == 30,
        "Partial shard merged into completed shards");
    p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    use(h, inf, p, InteractionHand.MAIN_HAND, 0);
    h.assertTrue(p.getMainHandItem().is(Automatons.LUMITE_SHARD.get())
        && p.getMainHandItem().getTag().getInt("LuminaPaidThirds") == 30 && inf.shards[0].isEmpty(),
        "Partial retrieval lost charge");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void recovery_shards_merge_only_when_owned_and_with_room(GameTestHelper h) {
    var inf = pedestal(h);
    var p = player(h, inf);
    p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Automatons.INFUSED_LUMITE.get(), 63));
    inf.recovery = new ItemStack(Automatons.INFUSED_LUMITE.get());
    inf.recoveryDonor = UUID.randomUUID();
    use(h, inf, p, InteractionHand.MAIN_HAND, 0);
    h.assertTrue(p.getMainHandItem().getCount() == 63 && !inf.recovery.isEmpty(), "Recovery ownership bypassed");
    inf.recoveryDonor = p.getUUID();
    use(h, inf, p, InteractionHand.MAIN_HAND, 0);
    h.assertTrue(p.getMainHandItem().getCount() == 64 && inf.recovery.isEmpty()
        && inf.recoveryDonor == null, "Owned recovery did not merge");
    inf.recovery = new ItemStack(Automatons.INFUSED_LUMITE.get());
    inf.recoveryDonor = p.getUUID();
    use(h, inf, p, InteractionHand.MAIN_HAND, 0);
    h.assertTrue(p.getMainHandItem().getCount() == 64 && inf.recovery.getCount() == 1
        && p.getUUID().equals(inf.recoveryDonor), "Full recovery lost or duplicated shard");
    p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
    use(h, inf, p, InteractionHand.MAIN_HAND, 0);
    h.assertTrue(p.getMainHandItem().getCount() == 1 && inf.recovery.isEmpty(), "Empty hand recovery broke");
    h.succeed();
  }
}
