package dev.automatons;

import dev.luminancy.Luminancy;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.*;
import net.minecraftforge.registries.ForgeRegistries;

@GameTestHolder("automatons_village")
@PrefixGameTestTemplate(false)
public class VillageGameTests {
  @GameTest(template = "empty")
  public static void network_deadlines_and_population_limit(GameTestHelper h) {
    var a = UUID.randomUUID();
    var b = UUID.randomUUID();
    var schedule = new Wildlife();
    Runnable dirty = () -> {};
    h.assertTrue(schedule.advance(Set.of(), 0, dirty).isEmpty(), "Idle roll");
    h.assertTrue(schedule.advance(Set.of(a), 10, dirty).isEmpty(), "Activation roll");
    schedule.advance(Set.of(a, b), 100, dirty);
    schedule.advance(Set.of(a, b), 1208, dirty);
    var saved = new Wildlife();
    saved.load(schedule.save());
    h.assertTrue(saved.advance(Set.of(a, b), 1209, dirty).isEmpty(), "Reload altered schedule");
    h.assertTrue(
        saved.advance(Set.of(a, b), 1210, dirty).equals(List.of(a)), "First network deadline");
    h.assertTrue(saved.advance(Set.of(a, b), 1210, dirty).isEmpty(), "Duplicate roll");
    h.assertTrue(
        saved.advance(Set.of(a, b), 1300, dirty).equals(List.of(b)), "Second network deadline");
    saved.advance(Set.of(b), 2000, dirty);
    h.assertTrue(saved.advance(Set.of(a, b), 2010, dirty).isEmpty(), "Reactivation roll");
    h.assertTrue(saved.advance(Set.of(a, b), 10000, dirty).size() == 2, "Missed interval burst");
    for (int n : List.of(19, 22, 23, 24, 27))
      h.assertTrue(Wildlife.allowance(n, 5) == Math.max(0, 24 - n), "Population ceiling at " + n);
    h.succeed();
  }

  @GameTest(template = "empty", batch = "wildlife_admission")
  public static void wildlife_claims_protection_and_spawn_vetoes(GameTestHelper h) {
    var level = h.getLevel();
    var center = h.absolutePos(new BlockPos(5, 3, 5));
    var data = WorldData.get(level);
    var chunk = new net.minecraft.world.level.ChunkPos(center).toLong();
    data.protection.put(chunk, UUID.randomUUID());
    h.assertTrue(!Wildlife.safeSite(level, data, center), "Protected chunk");
    data.protection.remove(chunk);
    level.setBlock(center, Blocks.WATER.defaultBlockState(), 3);
    h.assertTrue(
        !Wildlife.safeSite(level, data, center)
            && !Wildlife.admit(level, center, center, EntityType.COW),
        "Wet terrain");
    var rules =
        level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBSPAWNING);
    boolean original = rules.get();
    try {
      rules.set(false, level.getServer());
      h.assertTrue(
          !Wildlife.opportunity(
              level,
              () -> {
                throw new AssertionError("Unexpected roll");
              }),
          "Disabled spawning");
      rules.set(true, level.getServer());
      h.assertTrue(
          !Wildlife.opportunity(level, () -> false) && Wildlife.opportunity(level, () -> true),
          "Shared chance");
    } finally {
      rules.set(original, level.getServer());
    }
    var cows = new ArrayList<net.minecraft.world.entity.animal.Cow>();
    var hunter = Automatons.LUMBERTON.get().create(level);
    for (int i = 0; i < 26; i++) {
      var cow = EntityType.COW.create(level);
      cow.moveTo(Vec3.atCenterOf(center));
      cow.setNoAi(true);
      level.addFreshEntity(cow);
      cows.add(cow);
      if (i == 0) AnimalTasks.claim(cow, hunter, "Hunt");
      if (i >= 18)
        h.assertTrue(
            Wildlife.population(level, center) == Math.min(24, i + 1), "Count at " + (i + 1));
    }
    h.assertTrue(
        Wildlife.population(level, center.east(20)) == 24,
        "Adjacent territory omitted existing animals");
    h.assertTrue(
        Wildlife.populationForAdmission(level, center.offset(30000, 0, 30000)) == Wildlife.LIMIT,
        "Spawn in an uncounted territory");
    cows.forEach(Entity::discard);
    h.succeed();
  }

  @GameTest(template = "empty")
  public static void house_rooms_rotate_and_end_at_door(GameTestHelper h) {
    for (var design : HouseDesign.values()) {
      var p = new BuildingProject();
      p.purpose = WorksitePurpose.HOUSE;
      p.houseDesign = design;
      p.anchor = h.absolutePos(new BlockPos(4, 2, 4));
      var t = p.template(h.getLevel());
      for (var facing : Direction.Plane.HORIZONTAL) {
        p.front = facing;
        for (int slot = 0; slot < 2; slot++)
          h.assertTrue(
              t.insideChargingRoom(
                  p.anchor, facing, Housing.restPosition(h.getLevel(), p, slot), p.purpose),
              design + " rest " + slot + " facing " + facing);
        var entry = BuildingEntrances.settlement(p, h.getLevel());
        h.assertTrue(
            !t.insideChargingRoom(p.anchor, facing, entry.outside(), p.purpose),
            design + " exterior door");
      }
    }
    var tower = BuildingTemplate.load(h.getLevel(), WorksitePurpose.GUARD_TOWER.blueprint);
    h.assertTrue(
        tower.chargingRoom(WorksitePurpose.GUARD_TOWER).stream().anyMatch(p -> p.getY() > 4),
        "Tower upper floor");
    h.succeed();
  }

  @GameTest(template = "empty")
  public static void recharger_inventory_and_recovery(GameTestHelper h) {
    var level = h.getLevel();
    var homePos = h.absolutePos(new BlockPos(3, 2, 3));
    level.setBlock(homePos, Automatons.PEDESTAL.get().defaultBlockState(), 3);
    var home = (Station) level.getBlockEntity(homePos);
    var owner = FakePlayerFactory.getMinecraft(level);
    home.owner = owner.getUUID();
    home.registerHome();
    var station = HousingGameTests.house(h, home, homePos.east(9), HouseDesign.OAK_GABLE, true);
    var p = station.project();
    var at = Housing.restPosition(level, p, 1);
    var visitor = Automatons.LUMBERTON.get().create(level);
    visitor.moveTo(Vec3.atBottomCenterOf(at));
    visitor.operating(0);
    level.addFreshEntity(visitor);
    var item = new ItemStack(VillageEquipment.RECHARGER.get());
    h.assertTrue(
        !station.recharger.insertItem(0, new ItemStack(Items.DIRT), false).isEmpty(),
        "Accepted dirt");
    owner.moveTo(Vec3.atCenterOf(station.getBlockPos()));
    var menu = new WorkMenu(1, owner.getInventory(), station, null);
    owner.getInventory().setItem(9, item.copy());
    menu.quickMoveStack(owner, 1);
    h.assertTrue(
        station.recharger.getStackInSlot(0).is(item.getItem()), "Owner shift-click install");
    var tag = station.saveWithoutMetadata();
    station.load(tag);
    h.assertTrue(station.recharger.getStackInSlot(0).getCount() == 1, "Lost item on reload");
    Station.tick(level, station.getBlockPos(), station.getBlockState(), station);
    h.assertTrue(visitor.operating() == 5, "Depleted visitor did not charge");
    long now = level.getGameTime();
    for (int i = 0; i < 20; i++) {
      Housing.passiveCharge(visitor, now + i);
      Housing.passiveCharge(visitor, now + i);
    }
    h.assertTrue(visitor.operating() == 100, "Overlapping recovery changed rate");
    visitor.operating(400000);
    Housing.passiveCharge(visitor, now + 20);
    h.assertTrue(visitor.operating() == 400000, "Overcharged");
    menu.quickMoveStack(owner, 0);
    h.assertTrue(station.recharger.getStackInSlot(0).isEmpty(), "Shift-click removal");
    station.recharger.insertItem(0, item.copy(), false);
    station.owner = UUID.randomUUID();
    h.assertTrue(
        !menu.getSlot(0).mayPickup(owner) && !menu.getSlot(0).mayPlace(item), "Unauthorized slot");
    level.destroyBlock(station.getBlockPos(), false);
    h.assertTrue(
        level
                .getEntitiesOfClass(
                    ItemEntity.class,
                    new AABB(station.getBlockPos()).inflate(2),
                    e -> e.getItem().is(item.getItem()))
                .size()
            == 1,
        "Permanent removal did not return one unit");
    visitor.discard();
    h.succeed();
  }

  @GameTest(template = "empty")
  public static void crafting_plan_batches_and_exact_equipment_recipes(GameTestHelper h) {
    var level = h.getLevel();
    var frame = ForgeRegistries.ITEMS.getValue(Automatons.id("machine_frame"));
    var plan =
        CraftingPlan.next(
            level,
            frame,
            11,
            List.of(new ItemStack(Items.IRON_INGOT, 12), new ItemStack(Items.COPPER_INGOT, 12)),
            List.of(),
            Set.of());
    h.assertTrue(
        plan.missing().isEmpty()
            && plan.step() != null
            && plan.step().output().getCount() == 4
            && plan.step().batches() == 3,
        "Frame batches for 11: " + plan);
    var recipes = level.getRecipeManager();
    for (String kind :
        List.of("sword", "shovel", "hoe", "pickaxe", "axe", "lantern", "recharger")) {
      String name =
          kind.equals("lantern")
              ? "lumina_lantern"
              : kind.equals("recharger") ? kind : "polished_deepslate_" + kind;
      var id = Automatons.id(name);
      var recipe = recipes.byKey(id).orElseThrow();
      var inputs =
          recipe.getIngredients().stream()
              .map(ing -> ing.isEmpty() ? ItemStack.EMPTY : ing.getItems()[0].copy())
              .toList();
      var grid = CraftingPlan.grid(recipe, inputs);
      var matches =
          recipes.getRecipesFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, level);
      h.assertTrue(
          matches.size() == 1 && matches.get(0).getId().equals(id), "Ambiguous recipe " + name);
      for (int i = 0; i < 9; i++) {
        if (grid.getItem(i).is(Items.POLISHED_DEEPSLATE))
          grid.setItem(i, new ItemStack(Items.COBBLED_DEEPSLATE));
        if (kind.equals("lantern") && i == 4) grid.setItem(i, new ItemStack(Items.TORCH));
      }
      if (!kind.equals("recharger")) {
        var vanilla =
            recipes
                .getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING, grid, level)
                .orElseThrow();
        h.assertTrue(
            vanilla.getId().getPath().equals(kind.equals("lantern") ? "lantern" : "stone_" + kind),
            "Vanilla recipe " + kind);
      }
      if (kind.equals("lantern")) {
        grid.setItem(
            4, new ItemStack(ForgeRegistries.ITEMS.getValue(Luminancy.id("lumite_shard"))));
        h.assertTrue(!matches.get(0).matches(grid, level), "Raw shard accepted");
      }
    }
    h.succeed();
  }

  @GameTest(template = "empty")
  public static void materials_lantern_and_selector(GameTestHelper h) {
    var jobs =
        Map.of(
            "pickaxe",
            WorkerJob.MININGTON,
            "axe",
            WorkerJob.LUMBERTON,
            "hoe",
            WorkerJob.FARMINGTON,
            "shovel",
            WorkerJob.LANDSCAPER,
            "sword",
            WorkerJob.HUNTERTON);
    jobs.forEach(
        (kind, job) -> {
          var id = Automatons.id("polished_deepslate_" + kind);
          var stack = new ItemStack(ForgeRegistries.ITEMS.getValue(id));
          h.assertTrue(
              stack.getMaxDamage() == 190
                  && Inventories.tool(job, stack)
                  && h.getLevel().getRecipeManager().byKey(id).isPresent(),
              kind);
          if (kind.equals("pickaxe")) {
            h.assertTrue(
                stack.isCorrectToolForDrops(Blocks.IRON_ORE.defaultBlockState()),
                "Stone-grade access");
            for (var block : List.of(Blocks.DIAMOND_ORE, Blocks.GOLD_ORE, Blocks.REDSTONE_ORE))
              h.assertTrue(
                  !stack.isCorrectToolForDrops(block.defaultBlockState()),
                  "Higher-tier access " + block);
          }
        });
    h.assertTrue(
        VillageEquipment.SLATE.getSpeed() == 5 && VillageEquipment.SLATE.getEnchantmentValue() == 9,
        "Slate tier");
    var lamp = Luminancy.LANTERN.get();
    var support = new BlockPos(4, 3, 4);
    h.setBlock(support, Blocks.STONE);
    h.setBlock(support.above(), lamp);
    h.assertTrue(lamp.defaultBlockState().getLightEmission() == 15, "Lantern brightness");
    h.setBlock(support, Blocks.AIR);
    h.assertTrue(h.getBlockState(support.above()).isAir(), "Unsupported lantern");
    var choices = WorksitePurpose.BUILD_CHOICES;
    var layout = new BuildingChooser(choices.size() - 2, 0);
    var seen = new HashSet<BuildingChooser.Cell>();
    for (int i = 0; i < choices.size(); i++)
      h.assertTrue(seen.add(layout.visible(i)), "Overlapping chooser buttons");
    h.assertTrue(
        choices.size() == 16
            && layout.visible(14).iconX() == 8
            && layout.visible(15).iconX() == 124
            && layout.visible(14).y() == 174,
        "Final row");
    h.assertTrue(
        new BuildingChooser(24, 0).visible(24) == null
            && new BuildingChooser(24, 3).visible(0) == null
            && new BuildingChooser(24, 3).visible(25) != null,
        "Scrolling");
    h.succeed();
  }
}
