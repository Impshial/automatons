package dev.automatons;

import dev.luminancy.Luminall;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_rescue")
@PrefixGameTestTemplate(false)
public final class WorkerRescueGameTests {
  @GameTest(template="empty", timeoutTicks=100)
  public static void worker_bottle_requires_runner_contact_and_one_claim(GameTestHelper h) {
    var r = RunnerSupplyGameTests.rig(h, WorksitePurpose.LUMINA);
    r.recipient().operating(0);
    for (int i = 1; i < r.recipient().cargo.getSlots(); i++)
      r.recipient().cargo.setStackInSlot(i, new ItemStack(Items.DIRT, 64));
    r.refresh();
    var second = RunnerSupplyGameTests.worker(r.level(), r.home(), r.warehouse());
    var claim = r.network().claimRescue(r.runner());
    h.assertTrue(claim != null && claim.source.worker().equals(r.recipient().getUUID()),
        "Rescue did not prefer recipient bottle");
    h.assertTrue(r.network().claimRescue(second) == null, "Two Runners claimed one rescue");
    r.runner().running.tick(r.warehouse());
    h.assertTrue(r.recipient().operating() == 0, "Remote recharge occurred");
    RunnerSupplyGameTests.standAt(r, r.recipient().blockPosition());
    r.runner().running.tick(r.warehouse());
    h.assertTrue(r.recipient().operating() == 250_000
        && r.recipient().cargo.getStackInSlot(0).is(Items.GLASS_BOTTLE)
        && r.runner().mining.carried(Luminall.BOTTLE.get()) == 1
        && !r.network().parcels.containsKey(r.runner().getUUID()),
        "Wrong recharge amount, bottle accounting or reservation cleanup");
    second.discard(); r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=100)
  public static void wizard_rescue_survives_queue_reload_with_full_recipient(GameTestHelper h) {
    var r = RunnerSupplyGameTests.rig(h, WorksitePurpose.LUMINA);
    r.recipient().operating(0);
    for (int i = 0; i < r.recipient().cargo.getSlots(); i++)
      r.recipient().cargo.setStackInSlot(i, new ItemStack(Items.DIRT, 64));
    r.stock().insertItem(0, new ItemStack(Luminall.BOTTLE.get()), false);
    r.refresh();
    var claim = r.network().claimRescue(r.runner());
    h.assertTrue(claim != null, "Full recipient inventory blocked rescue");
    RunnerSupplyGameTests.standAt(r, r.chest());
    r.runner().running.tick(r.warehouse());
    h.assertTrue(claim.outstanding() == 1 && claim.rescueReserve == 1,
        "Wizard pickup missing or Runner spare not reserved: " + r.runner().status());
    var restored = LogisticsNetwork.load(r.network().save());
    WorldData.get(r.level()).logistics.put(r.home().identity, restored);
    RunnerSupplyGameTests.standAt(r, r.recipient().blockPosition());
    r.runner().running.tick(r.warehouse());
    h.assertTrue(r.recipient().operating() == 250_000
        && r.runner().mining.carried(Luminall.BOTTLE.get()) == 1
        && r.runner().mining.carried(Items.GLASS_BOTTLE) == 1
        && r.recipient().mining.carried(Items.DIRT) == r.recipient().cargo.getSlots() * 64,
        "Reloaded rescue lost cargo or consumed personal spare: " + r.runner().status());
    r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=100)
  public static void cancelled_rescue_returns_fetched_bottle_without_second_recharge(GameTestHelper h) {
    var r = RunnerSupplyGameTests.rig(h, WorksitePurpose.LUMINA);
    r.recipient().operating(0);
    r.recipient().cargo.setStackInSlot(0, ItemStack.EMPTY);
    r.stock().insertItem(0, new ItemStack(Luminall.BOTTLE.get()), false);
    r.refresh();
    var claim = r.network().claimRescue(r.runner());
    h.assertTrue(claim != null, "Rescue not claimed");
    RunnerSupplyGameTests.standAt(r, r.chest());
    r.runner().running.tick(r.warehouse());
    RunnerSupplyGameTests.standAt(r, r.recipient().blockPosition());
    r.recipient().operating(250_000); // Player has already applied their own bottle.
    r.runner().running.tick(r.warehouse());
    h.assertTrue(claim.returning && claim.outstanding() == 1, "Fetched bottle was abandoned");
    r.runner().running.tick(r.warehouse()); // Resolve an eligible Wizard return chest.
    RunnerSupplyGameTests.standAt(r, claim.destination.pos());
    r.runner().running.tick(r.warehouse());
    h.assertTrue(r.recipient().operating() == 250_000
        && r.runner().mining.carried(Luminall.BOTTLE.get()) == 1
        && !r.network().parcels.containsKey(r.runner().getUUID()),
        "Cancelled rescue consumed a second bottle or failed to return it: " + r.runner().status());
    r.finish(h);
  }

  @GameTest(template="empty", timeoutTicks=120)
  public static void shutdown_freezes_pose_motion_and_survives_reload_then_wakes(GameTestHelper h) {
    var r = RunnerSupplyGameTests.rig(h, WorksitePurpose.LUMINA);
    var original = r.recipient();
    original.setNoAi(false);
    original.setYRot(47); original.setXRot(13); original.yHeadRot=61; original.yBodyRot=42;
    original.operating(0);
    original.shutdown.begin();
    CompoundTag saved = new CompoundTag(); original.save(saved); original.discard();
    var copy = (Lumberton) EntityType.loadEntityRecursive(saved, r.level(), e -> e);
    r.level().setChunkForced(copy.chunkPosition().x,copy.chunkPosition().z,true);
    r.level().addFreshEntity(copy);
    Vec3 fixed = copy.position();
    h.onEachTick(() -> {
      if (h.getTick() < 60) {
        copy.push(1, .5, 1);
        copy.getLookControl().setLookAt(copy.getX()+5,copy.getY()+3,copy.getZ()+5);
        copy.getMoveControl().setWantedPosition(copy.getX()+5,copy.getY(),copy.getZ(),1);
        if (copy.tickCount > 0) h.assertTrue(copy.position().distanceToSqr(fixed) < .0001
            && copy.getYRot() == 47 && copy.getXRot() == 13
            && copy.yHeadRot == 61 && copy.yBodyRot == 42,
            "Shutdown moved or turned after reload: " + copy.position() + " rot="
                + copy.getYRot() + "," + copy.getXRot() + "," + copy.yHeadRot + "," + copy.yBodyRot);
      } else if (h.getTick() == 60) {
        h.assertTrue(copy.tickCount > 0, "Shutdown fixture never ticked");
        h.assertTrue(copy.hurt(copy.damageSources().generic(),1), "Shutdown made worker invulnerable");
        h.assertTrue(WorkerEnergy.rescue(copy,copy,0), "Stored bottle could not recharge worker");
      } else {
        h.assertTrue(!copy.isNoAi() && copy.isPushable() && copy.operating()>0,
            "Worker did not leave shutdown automatically");
        copy.discard(); r.runner().discard(); h.succeed();
      }
    });
  }
}
