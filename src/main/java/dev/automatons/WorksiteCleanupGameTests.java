package dev.automatons;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_cleanup")
@PrefixGameTestTemplate(false)
public final class WorksiteCleanupGameTests {
  private static BuildingProject project(GameTestHelper h) {
    BuildingProject p = new BuildingProject();
    p.anchor = h.absolutePos(new BlockPos(3, 2, 3));
    p.totem = UUID.randomUUID(); p.owner = UUID.randomUUID();
    p.purpose = WorksitePurpose.QUARRY; p.ready = true; p.approved = true;
    return p;
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void old_orphan_quarries_all_rotations_release_without_changing_blocks(GameTestHelper h) {
    var level = h.getLevel(); var data = WorldData.get(level);
    for (Direction front : Direction.Plane.HORIZONTAL) {
      BuildingProject p = project(h); p.front = front;
      level.setBlock(p.anchor, Blocks.AIR.defaultBlockState(), 3);
      MinePlan m = new MinePlan(); m.forward = front;
      m.entrance = new SiteLayout(p, level).shaft(); m.quarry = QuarryPlan.create(level, p);
      data.mines.put(m.id, m);
      BlockPos marker = p.anchor.below(); level.setBlock(marker, Blocks.COBBLESTONE.defaultBlockState(), 3);
      WorksiteCleanup.scan(level);
      h.assertTrue(!data.mines.containsKey(m.id), "Legacy orphan remains: " + front);
      h.assertTrue(level.getBlockState(marker).is(Blocks.COBBLESTONE), "Cleanup changed physical blocks");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void breaking_totem_clears_all_site_reservations_immediately(GameTestHelper h) {
    var level = h.getLevel(); var data = WorldData.get(level); var p = project(h);
    level.setBlock(p.anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station s = (Station) level.getBlockEntity(p.anchor); s.identity = p.totem; s.owner = p.owner;
    s.mine = new MinePlan(); s.mine.entrance = p.anchor; WorksiteCleanup.bindMine(s);
    data.mines.put(s.mine.id, s.mine); data.buildings.put(p.totem, p);
    FarmPlan farm = new FarmPlan(); farm.cells.add(p.anchor.below().asLong()); data.farms.put(p.totem, farm);
    data.reservations.put(p.anchor.asLong(), p.id);
    UUID mineId = s.mine.id;
    level.setBlock(p.anchor, Blocks.AIR.defaultBlockState(), 3);
    h.assertTrue(!data.buildings.containsKey(p.totem) && !data.mines.containsKey(mineId)
        && !data.farms.containsKey(p.totem) && !data.reservations.containsValue(p.id), "Destroyed site retains reservations");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void preserves_valid_paused_unloaded_sites_and_player_protection(GameTestHelper h) {
    var level = h.getLevel(); var data = WorldData.get(level); var p = project(h); p.paused = true;
    level.setBlock(p.anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station s = (Station) level.getBlockEntity(p.anchor); s.identity = p.totem;
    data.buildings.put(p.totem, p);
    var distant = project(h); distant.anchor = new BlockPos(20000000, 80, 20000000);
    data.buildings.put(distant.totem, distant);
    long chunk = new net.minecraft.world.level.ChunkPos(p.anchor).toLong(); data.protection.put(chunk, p.owner);
    try {
      WorksiteCleanup.scan(level);
      h.assertTrue(data.buildings.containsKey(p.totem), "Valid paused project erased");
      h.assertTrue(data.buildings.containsKey(distant.totem), "Unloaded project erased");
      h.assertTrue(data.protection.containsKey(chunk), "Player protection erased");
    } finally { data.buildings.remove(distant.totem); data.protection.remove(chunk); }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void periodic_scan_clears_missing_anchor_and_mine_owner_survives_save(GameTestHelper h) {
    var level = h.getLevel(); var data = WorldData.get(level); var p = project(h);
    level.setBlock(p.anchor, Blocks.AIR.defaultBlockState(), 3); data.buildings.put(p.totem, p);
    MinePlan m = new MinePlan(); m.sourceTotem = p.totem; m.sourceAnchor = p.anchor; m.entrance = p.anchor;
    MinePlan restored = MinePlan.load(m.save()); data.mines.put(restored.id, restored);
    h.assertTrue(p.totem.equals(restored.sourceTotem) && p.anchor.equals(restored.sourceAnchor), "Mine ownership not persisted");
    WorksiteCleanup.scan(level); WorksiteCleanup.scan(level);
    h.assertTrue(!data.buildings.containsKey(p.totem) && !data.mines.containsKey(restored.id), "Orphans not cleared idempotently");
    h.succeed();
  }
}
