package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_recovery")
@PrefixGameTestTemplate(false)
public final class QuarryRecoveryGameTests {
  @GameTest(template = "empty", timeoutTicks = 40)
  public static void idle_destination_uses_totem_after_reload_but_recall_uses_pedestal(GameTestHelper h) {
    var w = Automatons.LUMBERTON.get().create(h.getLevel()); w.setJob(WorkerJob.RUNNERTON);
    w.owner = UUID.randomUUID(); w.homeId = UUID.randomUUID(); w.totemId = UUID.randomUUID();
    w.home = new BlockPos(1, 100, 1); w.totem = new BlockPos(40, 100, 40);
    var n = new net.minecraft.nbt.CompoundTag(); w.addAdditionalSaveData(n);
    var loaded = Automatons.LUMBERTON.get().create(h.getLevel()); loaded.readAdditionalSaveData(n);
    h.assertTrue(w.totem.equals(loaded.running.idleDestination("Waiting for deliveries")), "Reload sent idle worker to Pedestal");
    h.assertTrue(w.home.equals(loaded.running.idleDestination("Recalled")), "Explicit recall no longer reaches Pedestal");
    loaded.totem = null;
    h.assertTrue(w.home.equals(loaded.running.idleDestination("Unassigned")), "Unassigned fallback lost");
    h.succeed();
  }
}
