package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_coordination")
@PrefixGameTestTemplate(false)
public final class FoundationGameTests {
  private static void set(ServerLevel level, BlockPos pos, net.minecraft.world.level.block.Block block) {
    level.setBlock(pos, block.defaultBlockState(), 18);
  }

  private static void ground(ServerLevel level, BuildingProject project) {
    var box = project.bounds(level);
    int grade = project.anchor.getY() - 1;
    for (int x = (int) box.minX - 4; x <= box.maxX + 4; x++)
      for (int z = (int) box.minZ - 4; z <= box.maxZ + 4; z++)
        for (int y = grade - 4; y <= grade; y++) set(level, new BlockPos(x, y, z), Blocks.STONE);
  }

  private static BuildingProject project(GameTestHelper h, WorksitePurpose purpose) {
    var p = new BuildingProject();
    p.owner = UUID.randomUUID();
    p.totem = UUID.randomUUID();
    p.home = UUID.randomUUID();
    p.anchor = h.absolutePos(new BlockPos(16, 8, 18));
    p.purpose = purpose;
    p.front = Direction.EAST;
    p.approved = true;
    ground(h.getLevel(), p);
    return p;
  }

  @GameTest(template = "empty", batch = "foundation_quarry", timeoutTicks = 160)
  public static void saved_unfinished_quarry_fills_slope_from_shared_stock(GameTestHelper h) {
    var level = h.getLevel();
    var rig = TownExpansionGameTests.rig(h, WorksitePurpose.BUILDER, WorkerJob.BUILDINGTON);
    var worker = rig.worker();
    var p = project(h, WorksitePurpose.QUARRY);
    p.home = worker.homeId;
    p.owner = worker.owner;
    set(level, p.anchor, Automatons.TOTEM.get());
    var site = (Station) level.getBlockEntity(p.anchor);
    site.owner = worker.owner;
    site.logisticsHome = worker.homeId;
    site.purpose = p.purpose;
    p.totem = site.identity;
    var layout = new SiteLayout(p, level);
    var inside = layout.logical(new BlockPos(7, -1, 17));
    var rim = layout.logical(new BlockPos(-1, -1, 17));
    var elevator = new QuarryElevatorLayout(p, level).floor.get(0);
    var outside = layout.logical(new BlockPos(-2, -1, 17));
    var flooded = inside.east(2);
    var cave = inside.west(2).below();
    for (var hole : List.of(inside, inside.below(), inside.below(2), rim.below(), rim.below(2),
        elevator.below(), outside, cave, flooded)) set(level, hole, Blocks.AIR);
    set(level, flooded.below(), Blocks.WATER);
    set(level, rim, Blocks.COBBLESTONE);
    var chestPos = new BlockPos((int) p.bounds(level).maxX + 2, p.anchor.getY(), p.anchor.getZ());
    var chest = WorksiteGameTests.materialsChest(h, p, chestPos);
    chest.setItem(0, new ItemStack(Items.DIRT, 5));
    p.claim(worker);

    var legacy = p.save();
    legacy.remove("Foundation");
    var plan = BuildingProject.load(legacy);
    var data = WorldData.get(level);
    data.buildings.put(site.identity, plan);
    h.assertTrue(plan.remaining(level).getOrDefault(Items.DIRT, 0) == 5, "Wrong hillside dirt bill");
    var rows = BuildMaterials.describe(site, worker, true);
    h.assertTrue(rows.stream().map(t -> (net.minecraft.nbt.CompoundTag) t)
        .anyMatch(t -> ItemStack.of(t.getCompound("Item")).is(Items.DIRT)
            && t.getInt("Left") == 5 && t.getInt("Have") == 5), "Build List omitted foundation dirt or stock");
    var stock = plan.supplies.handler(level);
    var load = ConstructionLoad.forWorker(plan, worker, stock, false, Items.DIRT);
    h.assertTrue(ConstructionLoad.collect(worker, stock, load, Items.DIRT) == 5, "Builder failed to collect dirt");
    var feet = chestPos.south();
    worker.moveTo(Vec3.atBottomCenterOf(feet));
    worker.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get()));
    worker.activateTool(0);
    boolean[] resumed = {false};
    h.onEachTick(() -> {
      var current = site.project();
      worker.setOnGround(true);
      current.tick(worker, site);
      if (!resumed[0] && worker.mining.carried(Items.DIRT) == 4) {
        h.assertTrue(current.foundation.remaining(level) == 4, "First placement did not reduce the bill");
        data.buildings.put(site.identity, BuildingProject.load(current.save()));
        resumed[0] = true;
      }
      if (worker.mining.carried(Items.DIRT) > 0) return;
      h.assertTrue(resumed[0] && current.foundation.complete(level), "Reload lost foundation progress");
      for (var pos : List.of(inside, inside.below(), inside.below(2), rim.below(), rim.below(2)))
        h.assertTrue(level.getBlockState(pos).is(Blocks.DIRT), "Missing paid dirt at " + pos);
      for (var pos : List.of(elevator.below(), outside, cave, flooded))
        h.assertTrue(level.isEmptyBlock(pos), "Filled excluded column at " + pos);
      h.assertTrue(level.getBlockState(rim).is(Blocks.COBBLESTONE), "Replaced authored rim");
      h.assertTrue(current.foundation.total(level) == 5 && level.getBlockState(flooded.below()).is(Blocks.WATER),
          "Wrong final bill or disturbed water");
      h.succeed();
    });
  }

  @GameTest(template = "empty", batch = "foundation_completed")
  public static void completed_quarry_never_acquires_foundation_work(GameTestHelper h) {
    var p = project(h, WorksitePurpose.QUARRY);
    var level = h.getLevel();
    var floor = new SiteLayout(p, level).logical(new BlockPos(7, -1, 17));
    set(level, floor, Blocks.AIR);
    p.ready = true;
    var saved = p.save();
    saved.remove("Foundation");
    p = BuildingProject.load(saved);
    p.foundation.ensureSurvey(level);
    h.assertTrue(p.ready && p.remaining(level).isEmpty() && !p.save().contains("Foundation")
        && level.isEmptyBlock(floor), "Completed Quarry was backfilled");
    h.succeed();
  }

  @GameTest(template = "empty", batch = "foundation_ordinary")
  public static void new_house_saves_its_foundation_bill_once(GameTestHelper h) {
    var p = project(h, WorksitePurpose.HOUSE);
    var level = h.getLevel();
    var t = p.template(level);
    var floor = t.cells.stream().filter(c -> c.local().getY() == 0 && !c.state().isAir())
        .map(c -> t.world(p.anchor, p.front, c.local()).below()).distinct().limit(2).toList();
    set(level, floor.get(0), Blocks.AIR);
    p.reuseExisting(level);
    h.assertTrue(p.foundation.remaining(level) == 1, "New house missed gap below floor");
    set(level, floor.get(1), Blocks.AIR);
    var saved = BuildingProject.load(p.save());
    h.assertTrue(saved.foundation.remaining(level) == 1, "Reload repeated initial terrain survey");
    set(level, floor.get(0), Blocks.DIRT);
    h.runAfterDelay(21, () -> {
      h.assertTrue(saved.foundation.complete(level), "Player-supplied dirt still requested");
      h.assertTrue(level.isEmptyBlock(floor.get(1)), "Repeated survey added a later player excavation");
      h.succeed();
    });
  }
}
