package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_placement")
@PrefixGameTestTemplate(false)
public final class RebuildGameTests {
  private static int serial;

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void quarry_torch_recovery_saves_without_replacement_floor(GameTestHelper h) {
    var p = new MinePlan();
    p.relocatingTorch = new BlockPos(15, 90, -22);
    p.excavationConflict = p.relocatingTorch.below();
    p.replacementPlaced = true;
    var saved = p.save();
    h.assertTrue(!saved.contains("RelocationFloor"), "Cleanup invented a replacement position");
    var restored = MinePlan.load(saved);
    h.assertTrue(restored.relocationFloor == null && restored.pendingLight == null,
        "Missing replacement became a torch at world origin");
    h.assertTrue(restored.relocatingTorch.equals(p.relocatingTorch)
        && restored.excavationConflict.equals(p.excavationConflict) && restored.replacementPlaced,
        "Torch recovery lost its progress");
    restored.save();
    p.relocationFloor = new BlockPos(18, 90, -22);
    p.replacementPlaced = false;
    restored = MinePlan.load(p.save());
    h.assertTrue(p.relocationFloor.equals(restored.relocationFloor) && !restored.replacementPlaced,
        "Normal mine torch relocation changed");
    p.excavationConflict = null;
    h.assertTrue(MinePlan.load(p.save()).excavationConflict == null, "Optional conflict was not preserved");
    h.succeed();
  }

  private static BuildingProject plan(GameTestHelper h, Direction front) {
    var p = new BuildingProject();
    p.anchor = new BlockPos(4000 + ++serial * 96, 120, 4000);
    p.front = front; p.owner = UUID.randomUUID(); p.totem = UUID.randomUUID();
    p.purpose = WorksitePurpose.BUILDER;
    for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++)
      h.getLevel().getChunk((p.anchor.getX() >> 4) + x, (p.anchor.getZ() >> 4) + z);
    return p;
  }

  private static Lumberton worker(ServerLevel level, BuildingProject p) {
    var w = Automatons.LUMBERTON.get().create(level);
    w.owner = p.owner; w.setJob(WorkerJob.BUILDINGTON); w.setNoAi(true);
    w.setPos(p.anchor.getX() + .5, p.anchor.getY(), p.anchor.getZ() + .5);
    w.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get())); w.activateTool(0);
    return w;
  }

  private static void blueprint(ServerLevel level, BuildingProject p) {
    var t = p.template(level);
    for (var c : t.cells) {
      BlockPos pos = t.world(p.anchor, p.front, c.local());
      if (!pos.equals(p.anchor)) level.setBlock(pos, c.state().rotate(t.rotationFor(p.front)), 18);
    }
    for (var f : t.frames) {
      var frame = new ItemFrame(level, t.world(p.anchor, p.front, f.local()), t.rotationFor(p.front).rotate(f.facing()));
      frame.setItem(new ItemStack(f.item()), false);
      frame.getPersistentData().putUUID("AutomatonsProject", UUID.randomUUID());
      level.addFreshEntity(frame);
    }
  }

  private static Station configure(ServerLevel level, BuildingProject p) {
    level.setBlock(p.anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    var s = (Station) level.getBlockEntity(p.anchor);
    s.owner = p.owner; s.orientation = p.front;
    if (!s.configure(p.purpose)) throw new IllegalStateException(s.setupIssue);
    return s;
  }

  @GameTest(template = "empty", timeoutTicks = 100)
  public static void recovered_building_all_rotations_keeps_stock_and_finishes_without_supplies(GameTestHelper h) {
    var level = h.getLevel();
    for (Direction front : Direction.Plane.HORIZONTAL) {
      var old = plan(h, front); blueprint(level, old);
      BlockPos chestPos = old.chests(level).get(0);
      var chest = (ChestBlockEntity) level.getBlockEntity(chestPos);
      chest.setItem(0, new ItemStack(Items.DIAMOND, 23));
      var site = configure(level, old); var p = site.project(); var w = worker(level, p);
      h.assertTrue(p.remaining(level).isEmpty(), "Recovered material bill is nonempty: " + front + " " + p.remaining(level));
      h.assertTrue(p.supplies.needed(level).isEmpty(), "Demands a spare construction chest");
      h.assertTrue(p.completed.contains(chestPos.asLong()), "Existing chest not credited immediately");
      h.assertTrue(p.supplies.packDeparture(w, site) && p.supplies.stageDeparture(w, site)
          && p.supplies.prepare(w, site), "Full building waits on supplies");
      h.assertTrue(p.clearSite(w, site), "Cleanup tried to remove matching structure");
      p.tick(w, site);
      h.assertTrue(p.ready && p.supplies.chest == null, "Recovered building did not finish normal handoff: " + w.status());
      h.assertTrue(level.getBlockEntity(chestPos) == chest && chest.getItem(0).getCount() == 23, "Chest contents or entity replaced");
      h.assertTrue(w.cargoEmpty() && w.activeTool().getDamageValue() == 0, "Reused blocks cost materials or tool wear");
      h.assertTrue(level.getEntitiesOfClass(ItemFrame.class, p.bounds(level).inflate(1)).size() == p.template(level).frames.size(), "Duplicated old-project displays");
      WorksiteCleanup.removeSite(level, p.totem, null);
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void partial_rebuild_bills_only_missing_or_misoriented_blocks(GameTestHelper h) {
    var level = h.getLevel(); var old = plan(h, Direction.WEST); blueprint(level, old);
    var t = old.template(level);
    var plank = t.cells.stream().filter(c -> c.state().is(Blocks.OAK_PLANKS)).findFirst().orElseThrow();
    var log = t.cells.stream().filter(c -> c.state().is(Blocks.OAK_LOG)).findFirst().orElseThrow();
    BlockPos missing = t.world(old.anchor, old.front, plank.local());
    BlockPos wrong = t.world(old.anchor, old.front, log.local());
    level.setBlock(missing, Blocks.AIR.defaultBlockState(), 18);
    var target = log.state().rotate(t.rotationFor(old.front));
    level.setBlock(wrong, target.setValue(RotatedPillarBlock.AXIS,
        target.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Y ? Direction.Axis.X : Direction.Axis.Y), 18);
    var site = configure(level, old); var p = site.project();
    h.assertTrue(p.remaining(level).equals(Map.of(Items.OAK_PLANKS, 1, Items.OAK_LOG, 1)), "Wrong remaining bill: " + p.remaining(level));
    h.assertTrue(!p.completed.contains(missing.asLong()) && !p.completed.contains(wrong.asLong()), "Incorrect cells credited");
    var restored = BuildingProject.load(p.save());
    h.assertTrue(restored.completed.equals(p.completed), "Reuse progress lost on reload");
    WorksiteCleanup.removeSite(level, p.totem, null); h.succeed();
  }

  private static int dropped(ServerLevel level, BlockPos pos, Item item) {
    return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).stream()
        .filter(e -> e.getItem().is(item)).mapToInt(e -> e.getItem().getCount()).sum();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void cached_chest_coordinates_follow_anchor_and_rotation(GameTestHelper h) {
    var p = plan(h, Direction.NORTH); var level = h.getLevel();
    for (Direction direction : Direction.Plane.HORIZONTAL) {
      p.front = direction; p.anchor = p.anchor.east();
      var t = p.template(level);
      var expected = t.cells.stream().filter(c -> c.state().is(Blocks.CHEST))
          .map(c -> t.world(p.anchor, p.front, c.local())).toList();
      h.assertTrue(p.chests(level).equals(expected), "Cached chest coordinates are stale: " + direction);
      var coordinates = p.chests(level);
      for (int i = 0; i < 1000; i++)
        h.assertTrue(p.chests(level) == coordinates, "Logistics rebuilt immutable schematic coordinates");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void misplaced_double_chest_drops_only_broken_half_even_with_full_cargo(GameTestHelper h) {
    var level = h.getLevel(); var p = plan(h, Direction.NORTH); var w = worker(level, p);
    var box = p.bounds(level); var pos = new BlockPos((int)box.minX + 2, p.anchor.getY() + 12, (int)box.minZ + 2);
    var left = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH).setValue(ChestBlock.TYPE, ChestType.LEFT);
    BlockPos other = pos.relative(ChestBlock.getConnectedDirection(left));
    level.setBlock(pos, left, 18);
    level.setBlock(other, left.setValue(ChestBlock.TYPE, ChestType.RIGHT), 18);
    var first = (ChestBlockEntity) level.getBlockEntity(pos);
    var second = (ChestBlockEntity) level.getBlockEntity(other);
    first.setItem(0, new ItemStack(Items.DIAMOND, 37)); second.setItem(0, new ItemStack(Items.EMERALD, 19));
    for (int slot = 0; slot < w.cargo.getSlots(); slot++) w.cargo.setStackInSlot(slot, new ItemStack(Items.COBBLESTONE, 64));
    h.assertTrue(p.removableChest(level, pos), "Misplaced chest not eligible for cleanup");
    p.clearObstacle(w, pos, level.getBlockState(pos));
    h.assertTrue(level.getBlockState(pos).isAir(), "Cleanup left chest in place: " + w.status());
    h.assertTrue(dropped(level, pos, Items.CHEST) == 1 && dropped(level, pos, Items.DIAMOND) == 37, "Lost/duplicated broken chest or contents");
    h.assertTrue(level.getBlockEntity(other) == second && second.getItem(0).getCount() == 19
        && dropped(level, pos, Items.EMERALD) == 0, "Unbroken half contents changed");
    p.clearObstacle(w, other, level.getBlockState(other));
    h.assertTrue(dropped(level, pos, Items.CHEST) == 2 && dropped(level, pos, Items.EMERALD) == 19
        && dropped(level, pos, Items.DIAMOND) == 37, "Second half duplicated/destroyed contents");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void matching_and_protected_chests_are_preserved(GameTestHelper h) {
    var level = h.getLevel(); var p = plan(h, Direction.EAST); blueprint(level, p); var w = worker(level, p);
    BlockPos correct = p.chests(level).get(0); var entity = (ChestBlockEntity) level.getBlockEntity(correct);
    entity.setItem(0, new ItemStack(Items.DIAMOND, 7));
    p.clearObstacle(w, correct, level.getBlockState(correct));
    h.assertTrue(level.getBlockEntity(correct) == entity && entity.getItem(0).getCount() == 7, "Broke correct schematic chest");
    BlockPos misplaced = correct.above(12); level.setBlock(misplaced, Blocks.CHEST.defaultBlockState(), 3);
    var blocked = (ChestBlockEntity) level.getBlockEntity(misplaced); blocked.setItem(0, new ItemStack(Items.EMERALD, 9));
    long chunk = new ChunkPos(misplaced).toLong(); var data = WorldData.get(level); data.protection.put(chunk, p.owner);
    try {
      p.clearObstacle(w, misplaced, level.getBlockState(misplaced));
      h.assertTrue(level.getBlockEntity(misplaced) == blocked && blocked.getItem(0).getCount() == 9, "Broke protected chest");
      h.assertTrue(dropped(level, misplaced, Items.CHEST) == 0, "Protected chest dropped duplicate item");
    } finally { data.protection.remove(chunk); }
    h.succeed();
  }
}
