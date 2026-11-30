package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_infusion")
@PrefixGameTestTemplate(false)
public final class InfusionBuildingGameTests {
  @GameTest(template = "empty", timeoutTicks = 40)
  public static void infusion_retains_exact_shared_rate_and_completion(GameTestHelper h) {
    LuminaGameTests.four_corner_exact_thirds_and_shared_rate(h);
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void partial_shards_keep_charge_and_ownership_on_retrieval(GameTestHelper h) {
    LuminaGameTests.shard_ownership_partial_retrieval_reload_and_near_zero(h);
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void shard_retrieval_and_breaking_do_not_duplicate(GameTestHelper h) {
    // The legacy fixture places its pedestal outside the template's entity reset box.
    for (var item : h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
        new net.minecraft.world.phys.AABB(h.absolutePos(new BlockPos(8, 1, 8))).inflate(2))) item.discard();
    LuminaGameTests.all_prongs_targeted_full_pedestal_break_and_no_overwrite(h);
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void all_runtime_blueprints_and_materials_use_oak(GameTestHelper h) {
    Set<String> names = new HashSet<>();
    for (var purpose : WorksitePurpose.values()) if (purpose.blueprint != null) names.add(purpose.blueprint);
    names.addAll(List.of("lumber_v1", "luminariton_tower_courtyard_v1", "quarryton_surface_v1", "crafterton_workshop_v1"));
    for (String name : names) {
      if (name.isBlank()) continue;
      var template = BuildingTemplate.load(h.getLevel(), name);
      for (var cell : template.cells) {
        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(cell.state().getBlock()).toString();
        h.assertTrue(!id.contains("spruce") && !id.contains("dark_oak"), name + ": " + id);
      }
      for (Item item : template.materials.keySet()) {
        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString();
        h.assertTrue(!id.contains("spruce") && !id.contains("dark_oak"), "Wrong material: " + id);
        h.assertTrue(ConstructionMaterials.contains(new ItemStack(item)), "Missing construction stock protection: " + id);
      }
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void old_wood_is_preserved_without_accepting_wrong_new_wood(GameTestHelper h) {
    var p = new BuildingProject();
    var oak = Blocks.OAK_STAIRS.defaultBlockState();
    var spruce = Blocks.SPRUCE_STAIRS.defaultBlockState();
    h.assertTrue(!p.matchesExisting(spruce, oak), "New project accepted spruce");
    p.blueprintVersion = 6;
    h.assertTrue(p.matchesExisting(spruce, oak), "Old stairs require demolition");
    h.assertTrue(!p.matchesExisting(spruce.setValue(StairBlock.FACING, Direction.SOUTH), oak), "Wrong orientation accepted");
    h.assertTrue(p.matchesExisting(Blocks.DARK_OAK_PLANKS.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState()), "Old planks require demolition");
    h.assertTrue(!p.matchesExisting(Blocks.SPRUCE_LOG.defaultBlockState(), Blocks.OAK_PLANKS.defaultBlockState()), "Different part accepted");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 240)
  public static void builder_places_remote_blocks_without_leaving_chest(GameTestHelper h) {
    var level = h.getLevel();
    var p = new BuildingProject();
    p.anchor = new BlockPos(8800, 120, 8800); p.owner = UUID.randomUUID();
    p.purpose = WorksitePurpose.BUILDER; p.approved = true;
    for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
      level.setChunkForced((p.anchor.getX() >> 4) + x, (p.anchor.getZ() >> 4) + z, true);
      level.getChunk((p.anchor.getX() >> 4) + x, (p.anchor.getZ() >> 4) + z);
    }
    var t = p.template(level);
    for (var cell : t.cells) level.setBlock(t.world(p.anchor, p.front, cell.local()), cell.state(), 18);
    level.setBlock(p.anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    var station = (Station) level.getBlockEntity(p.anchor); station.owner = p.owner;
    p.totem = station.identity; WorldData.get(level).buildings.put(p.totem, p);
    var box = p.bounds(level);
    p.supplies.chest = new BlockPos((int)box.minX - 2, p.anchor.getY(), (int)box.minZ + 2);
    BlockPos feet = p.supplies.chest.west();
    level.setBlock(feet.below(), Blocks.STONE.defaultBlockState(), 3);
    level.setBlock(p.supplies.chest.below(), Blocks.STONE.defaultBlockState(), 3);
    level.setBlock(p.supplies.chest, Blocks.CHEST.defaultBlockState(), 3);
    var w = Automatons.LUMBERTON.get().create(level);
    w.owner = p.owner; w.setJob(WorkerJob.BUILDINGTON); w.setNoAi(true);
    w.setPos(Vec3.atBottomCenterOf(feet)); w.setOnGround(true);
    w.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get())); w.activateTool(0);
    var missing = t.cells.stream().filter(c -> c.state().is(Blocks.OAK_PLANKS))
        .sorted(Comparator.comparingDouble((BuildingTemplate.Cell c) -> t.world(p.anchor, p.front, c.local()).distSqr(feet)).reversed())
        .limit(24).toList();
    h.assertTrue(missing.size() == 24, "Not enough remote fixture cells");
    for (var cell : missing) level.setBlock(t.world(p.anchor, p.front, cell.local()), Blocks.AIR.defaultBlockState(), 18);
    w.cargo.setStackInSlot(0, new ItemStack(Items.OAK_PLANKS, 24));
    p.claim(w);
    Vec3 start = w.position();
    h.onEachTick(() -> {
      p.tick(w, station);
      if (h.getTick() % 40 == 0)
        System.out.println("CHEST_BUILD tick=" + h.getTick() + " status=" + w.status()
            + " left=" + w.mining.carried(Items.OAK_PLANKS) + " ready=" + p.ready + " reason=" + p.reason);
      h.assertTrue(w.position().equals(start) && !w.getMoveControl().hasWanted() && w.getNavigation().isDone(), "Builder left chest: " + w.status());
      if (w.mining.carried(Items.OAK_PLANKS) != 0) return;
      for (var cell : missing) h.assertTrue(p.matchesCell(level, cell), "Remote cell not built");
      h.assertTrue(w.tools.getStackInSlot(0).getDamageValue() == 24, "Wrong action cost");
      // Same radius for cleanup/terrain across all orientations, with no 12-action patrol.
      for (Direction direction : Direction.Plane.HORIZONTAL) {
        p.front = direction;
        h.assertTrue(p.withinWorkRadius(Vec3.atBottomCenterOf(p.supplies.chest.east(4)), level), "Four-block boundary rejected");
        h.assertTrue(!p.withinWorkRadius(Vec3.atBottomCenterOf(p.supplies.chest.east(5)), level), "Five-block boundary accepted");
      }
      WorldData.get(level).buildings.remove(p.totem);
      for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++)
        level.setChunkForced((p.anchor.getX() >> 4) + x, (p.anchor.getZ() >> 4) + z, false);
      h.succeed();
    });
  }
}
