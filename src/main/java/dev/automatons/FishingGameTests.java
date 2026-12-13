package dev.automatons;

import dev.luminancy.Luminall;
import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_fishing")
@PrefixGameTestTemplate(false)
public final class FishingGameTests {
  private record Rig(Lumberton worker, Station site, ChestBlockEntity chest) {}

  private static Rig rig(GameTestHelper h) {
    BlockPos anchor = h.absolutePos(new BlockPos(5, 4, 5));
    h.getLevel().setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) h.getLevel().getBlockEntity(anchor);
    site.owner = UUID.randomUUID(); site.purpose = WorksitePurpose.FISH;
    BlockPos chestPos = anchor.east(2);
    h.getLevel().setBlock(chestPos, Blocks.CHEST.defaultBlockState(), 3);
    site.chests.add(chestPos);
    Lumberton w = Automatons.LUMBERTON.get().create(h.getLevel());
    w.owner = site.owner; w.setJob(WorkerJob.FISHERTON); w.setNoAi(true);
    w.moveTo(Vec3.atBottomCenterOf(chestPos.south()));
    w.tools.setStackInSlot(0, new ItemStack(Items.FISHING_ROD));
    h.getLevel().addFreshEntity(w);
    return new Rig(w, site, (ChestBlockEntity)h.getLevel().getBlockEntity(chestPos));
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void six_occupied_slots_start_and_finish_unloading_across_reload(GameTestHelper h) {
    Rig r = rig(h); Lumberton w = r.worker;
    for (int i = 0; i < 5; i++) w.cargo.setStackInSlot(i, new ItemStack(Items.COD, 64));
    h.assertTrue(!w.fishing.unloadCatch(r.site) && r.chest.isEmpty(),
        "Five occupied slots caused an early deposit because stacks were full");
    for (int i = 0; i < 5; i++) w.cargo.setStackInSlot(i, new ItemStack(Items.COD));
    w.cargo.setStackInSlot(5, new ItemStack(Luminall.BOTTLE.get()));
    h.assertTrue(w.fishing.unloadCatch(r.site) && r.chest.getItem(0).getCount() == 1,
        "Six occupied slots did not begin unloading single-item stacks");
    w.fishing.load(w.fishing.save());
    for (int i = 0; i < 4; i++)
      h.assertTrue(w.fishing.unloadCatch(r.site), "Unloading stopped after falling below six slots");
    h.assertTrue(!w.fishing.unloadCatch(r.site) && r.chest.getItem(0).getCount() == 5
        && w.mining.carried(Luminall.BOTTLE.get()) == 1, "Catch lost, duplicated or reserved bottle deposited");
    w.cargo.setStackInSlot(0, new ItemStack(Items.SALMON));
    h.assertTrue(!w.fishing.unloadCatch(r.site), "Finished trip kept unloading subsequent small catches");
    w.discard(); h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void unavailable_storage_preserves_catch(GameTestHelper h) {
    Rig r = rig(h); Lumberton w = r.worker;
    for (int i = 0; i < r.chest.getContainerSize(); i++) r.chest.setItem(i, new ItemStack(Items.STONE, 64));
    for (int i = 0; i < 6; i++) w.cargo.setStackInSlot(i, new ItemStack(Items.COD));
    h.assertTrue(!w.fishing.unloadCatch(r.site) && w.mining.carried(Items.COD) == 6,
        "Full destination lost or discarded catch");
    r.chest.setItem(0, ItemStack.EMPTY);
    h.assertTrue(w.fishing.unloadCatch(r.site) && r.chest.getItem(0).is(Items.COD),
        "Available storage did not allow retry");
    w.discard(); h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void cast_tracks_moving_lure_and_releases_look(GameTestHelper h) {
    Rig r = rig(h); Lumberton w = r.worker;
    BuildingProject p = new BuildingProject();
    p.owner = r.site.owner; p.totem = r.site.identity; p.anchor = r.site.getBlockPos();
    p.purpose = WorksitePurpose.FISH; p.front = Direction.SOUTH;
    WorldData.get(h.getLevel()).buildings.put(p.totem, p);
    SiteLayout layout = new SiteLayout(p, h.getLevel());
    for (int x = 2; x <= 8; x++) for (int z = 7; z <= 16; z++)
      h.getLevel().setBlock(layout.logical(new BlockPos(x, -2, z)), Blocks.WATER.defaultBlockState(), 2);
    BlockPos feet = layout.dockSlots().get(0);
    h.getLevel().setBlock(feet.below(), Blocks.OAK_PLANKS.defaultBlockState(), 3);
    h.getLevel().setBlock(feet, Blocks.AIR.defaultBlockState(), 3);
    h.getLevel().setBlock(feet.above(), Blocks.AIR.defaultBlockState(), 3);
    w.moveTo(Vec3.atBottomCenterOf(feet)); w.totemId = r.site.identity;
    w.alerts = Lumberton.TOOLS; // A saved shortage, including rods delivered directly by a player/courier.
    w.fishing.tick(r.site);
    h.assertTrue(w.alerts == 0, "Successful fishing retained the old missing-rod beacon");
    h.assertTrue(w.fishing.controlsLook(), "Casting did not claim the look control");
    WorkerFishingHook hook = h.getLevel().getEntitiesOfClass(WorkerFishingHook.class,
        w.getBoundingBox().inflate(5), bobber -> bobber.worker() == w).get(0);
    for (Vec3 offset : new Vec3[] {new Vec3(-3, -.5, 2), new Vec3(3, -1, 1)}) {
      Vec3 target = w.position().add(offset); hook.setPos(target);
      // Mimic a competing look request before the fishing goal updates.
      w.getLookControl().setLookAt(w.getX(), w.getY() + 5, w.getZ() - 5);
      w.fishing.lookAtLure();
      h.assertTrue(Math.abs(w.getLookControl().getWantedX() - target.x) < .001
          && Math.abs(w.getLookControl().getWantedY() - target.y) < .001
          && Math.abs(w.getLookControl().getWantedZ() - target.z) < .001,
          "Fisher looked at the original cast point or competing target instead of its moving lure");
      float before = w.getYHeadRot(); w.getLookControl().tick();
      h.assertTrue(w.getYHeadRot() != before && w.getXRot() > 0, "Head did not turn down toward lure");
    }
    w.fishing.release();
    h.assertTrue(hook.isRemoved() && !w.fishing.controlsLook(), "Finished fishing retained look ownership");
    WorldData.get(h.getLevel()).buildings.remove(p.totem);
    w.discard(); h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void dock_reservations_and_water(GameTestHelper h) {
    ExpansionGameTests.fishing_requires_full_source_area_and_reserves_six_distinct_slots(h);
  }

  @GameTest(template = "empty", timeoutTicks = 1300)
  public static void vanilla_bite_loot_and_rod(GameTestHelper h) {
    ExpansionGameTests.worker_hook_uses_vanilla_bites_loot_and_actual_rod_durability(h);
  }
  @GameTest(template = "empty", timeoutTicks = 40)
  public static void tool_alert_recovers_without_erasing_other_alerts(GameTestHelper h) {
    Rig r = rig(h); var w = r.worker;
    w.tools.setStackInSlot(0, ItemStack.EMPTY); w.selectTool(); w.alerts = Lumberton.CARGO;
    h.assertTrue(!WorkSupplies.tool(w, r.site) && w.alerts == (Lumberton.CARGO | Lumberton.TOOLS),
        "Missing tool overwrote an unrelated cargo alert");
    w.tools.setStackInSlot(0, new ItemStack(Items.FISHING_ROD));
    h.assertTrue(WorkSupplies.tool(w, r.site) && w.alerts == Lumberton.CARGO,
        "Resolved tool shortage retained its beacon or erased another alert");
    w.discard(); h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void completed_renovated_building_has_no_new_construction_bill(GameTestHelper h) {
    Rig r = rig(h); WorksiteGameTests.readyFixture(r.site, WorksitePurpose.FISH);
    var p = r.site.project(); p.home = UUID.randomUUID(); var l = h.getLevel();
    // Completion is authoritative even if walls/windows are removed or the loaded blueprint changes.
    var cell = p.template(l).cells.stream().filter(c -> c.state().is(Blocks.GLASS)).findFirst().orElseThrow();
    BlockPos changed = p.template(l).world(p.anchor, p.front, cell.local());
    l.setBlock(changed, Blocks.AIR.defaultBlockState(), 2);
    h.assertTrue(p.remaining(l).isEmpty() && p.supplies.needed(l).isEmpty(), "Renovation generated construction demand");
    for(var entry : BuildMaterials.describe(r.site, null, true)) {
      var row = (net.minecraft.nbt.CompoundTag)entry;
      h.assertTrue(row.getInt("Left") == 0 && row.getInt("Missing") == 0,
          "Completed Build List shows an unfinished material");
    }
    var restored = BuildingProject.load(p.save());
    h.assertTrue(restored.ready && restored.remaining(l).isEmpty(), "Reload reopened completed construction");
    h.assertTrue(l.isEmptyBlock(changed), "Read-only material check undid renovation");
    // A new/unfinished project must still bill missing blocks and reuse matching blocks.
    restored.ready = false;
    int before = restored.remaining(l).getOrDefault(Items.GLASS, 0);
    l.setBlock(changed, cell.state().rotate(restored.template(l).rotationFor(restored.front)), 2);
    h.assertTrue(before > 0 && restored.remaining(l).getOrDefault(Items.GLASS, 0) == before - 1,
        "Unfinished project stopped counting missing or reused materials");
    wCleanup(r, l); h.succeed();
  }

  private static void wCleanup(Rig r, net.minecraft.server.level.ServerLevel l) {
    WorldData.get(l).buildings.remove(r.site.identity); r.worker.discard();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void completed_courtyard_does_not_rebill_changed_terrain(GameTestHelper h) {
    Rig r = rig(h); WorksiteGameTests.readyFixture(r.site, WorksitePurpose.LUMINA);
    var p = r.site.project(); var l = h.getLevel();
    h.assertTrue(!p.template(l).terrain.isEmpty(), "Courtyard terrain fixture missing");
    for(var role : BuildingTemplate.Terrain.values())
      h.assertTrue(BuildingTerrain.remaining(p, l, role) == 0, "Completed terrain reopened hammer work");
    p.ready = false;
    h.assertTrue(BuildingTerrain.remaining(p, l, BuildingTemplate.Terrain.PATH) > 0,
        "Unfinished courtyard lost its terrain work");
    wCleanup(r, l); h.succeed();
  }

}
