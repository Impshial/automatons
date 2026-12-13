package dev.automatons;

import dev.luminancy.EmptyTankIngredient;
import dev.luminancy.Luminall;
import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_recipes")
@PrefixGameTestTemplate(false)
public final class InfrastructureRecipeGameTests {
  @GameTest(template = "empty")
  public static void single_limbs_use_the_center_and_pairs_use_the_outer_columns(GameTestHelper h) {
    var level = h.getLevel();
    var recipes = level.getRecipeManager();
    for (String name : List.of("automaton_arm", "automaton_leg")) {
      var pair = (ShapedRecipe) recipes.byKey(Automatons.id(name)).orElseThrow();
      var single = (ShapedRecipe) recipes.byKey(Automatons.id(name + "_single")).orElseThrow();
      var parts = name.equals("automaton_arm") ? List.of(Items.STRIPPED_OAK_LOG, Items.IRON_INGOT)
          : List.of(Items.STRIPPED_OAK_LOG, Items.BIRCH_PLANKS, Items.IRON_INGOT);
      h.assertTrue(single.getWidth() == 3 && single.getHeight() == parts.size(), "Wrong recipe-book layout");
      for (int start = 0; start + parts.size() <= 3; start++) {
        for (var columns : List.of(List.of(1), List.of(0, 2), List.of(0), List.of(2))) {
          var grid = CraftingPlan.grid(single, List.of());
          for (int row = 0; row < parts.size(); row++)
            for (int column : columns) grid.setItem(3 * (row + start) + column, new ItemStack(parts.get(row)));
          boolean center = columns.equals(List.of(1));
          boolean outerPair = columns.size() == 2;
          h.assertTrue(single.matches(grid, level) == center && pair.matches(grid, level) == outerPair,
              "Unexpected " + name + " match in columns " + columns);
          if (center || outerPair) {
            var match = recipes.getRecipeFor(RecipeType.CRAFTING, grid, level).orElseThrow();
            var result = match.assemble(grid, level.registryAccess());
            h.assertTrue(match.getId().equals((center ? single : pair).getId())
                && result.is(pair.getResultItem(level.registryAccess()).getItem())
                && result.getCount() == columns.size(), "Wrong table result for " + name);
            grid.setItem(center ? 0 : 1, new ItemStack(Items.IRON_INGOT));
            h.assertTrue(!single.matches(grid, level) && !pair.matches(grid, level), "Accepted an extra ingredient");
          }
        }
      }
    }
    h.succeed();
  }

  @GameTest(template="empty",timeoutTicks=60)
  public static void upgrade_and_wheel_patterns_match_table_and_planner(GameTestHelper h) {
    for(String id:List.of("speed_module","inventory_module","health_module","charge_module","wheel","utility_scooter")) {
      var recipe=(ShapedRecipe)h.getLevel().getRecipeManager().byKey(Automatons.id(id)).orElseThrow();
      List<ItemStack> inputs=recipe.getIngredients().stream()
          .map(i->i.isEmpty()?ItemStack.EMPTY:i.getItems()[0].copy()).toList();
      var grid=CraftingPlan.grid(recipe,inputs);
      h.assertTrue(recipe.matches(grid,h.getLevel()),"Table pattern failed: "+id);
      var output=recipe.assemble(grid,h.getLevel().registryAccess());
      h.assertTrue(output.getCount()==(id.equals("wheel")?2:1),"Wrong output count: "+id);
      var plan=CraftingPlan.next(h.getLevel(),output.getItem(),output.getCount(),inputs,List.of(),Set.of(RecipeType.SMELTING));
      h.assertTrue(plan.step()!=null && plan.step().recipe().getId().equals(recipe.getId()),
          "Planner failed: "+id+" "+plan.reason());
    }
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=60)
  public static void filled_tanks_are_rejected_and_rubber_can_be_smelted(GameTestHelper h) {
    var recipe=(ShapedRecipe)h.getLevel().getRecipeManager().byKey(Automatons.id("charge_module")).orElseThrow();
    List<ItemStack> inputs=new ArrayList<>(recipe.getIngredients().stream()
        .map(i->i.isEmpty()?ItemStack.EMPTY:i.getItems()[0].copy()).toList());
    var tank=inputs.get(1);
    tank.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).orElseThrow(IllegalStateException::new)
        .fill(new FluidStack(Luminall.SOURCE.get(),1000),IFluidHandler.FluidAction.EXECUTE);
    h.assertTrue(!recipe.matches(CraftingPlan.grid(recipe,inputs),h.getLevel()),"Crafting discarded stored fluid");
    var planned=CraftingPlan.next(h.getLevel(),Automatons.CHARGE_MODULE.get(),inputs);
    h.assertTrue(planned.step()==null || !planned.step().recipe().getId().equals(recipe.getId()),
        "Planner accepted filled Tank");
    tank.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM).orElseThrow(IllegalStateException::new).drain(1000,IFluidHandler.FluidAction.EXECUTE);
    planned=CraftingPlan.next(h.getLevel(),Automatons.CHARGE_MODULE.get(),inputs);
    h.assertTrue(planned.step()!=null&&planned.step().recipe().getId().equals(recipe.getId()),"Planner rejected drained Tank");
    var stored=net.minecraft.world.item.BlockItem.getBlockEntityData(tank);stored.put("Bottle",new ItemStack(Items.GLASS_BOTTLE).save(new net.minecraft.nbt.CompoundTag()));
    h.assertTrue(!new EmptyTankIngredient().test(tank),"Recipe consumes Tank containing bottle");
    var rubber=(SmeltingRecipe)h.getLevel().getRecipeManager().byKey(Automatons.id("rubber")).orElseThrow();
    h.assertTrue(rubber.matches(new SimpleContainer(new ItemStack(Items.SLIME_BALL)),h.getLevel())
        && rubber.getResultItem(h.getLevel().registryAccess()).is(Automatons.RUBBER.get()),"Wrong rubber smelting output");
    var smelt=CraftingPlan.next(h.getLevel(),Automatons.RUBBER.get(),1,List.of(new ItemStack(Items.SLIME_BALL)),List.of(),Set.of(RecipeType.SMELTING));
    h.assertTrue(smelt.step()!=null && smelt.step().cooking(),"Crafter cannot plan rubber furnace work");
    h.succeed();
  }
}
