package dev.automatons;

import java.util.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;

/** Bounded recipe simulation. No inventory is mutated; committed outputs are counted once. */
final class RecipeQuantities {
  private final ServerLevel level;
  private final List<Recipe<?>> recipes;
  private int budget = 384;
  private final Map<Item, List<Recipe<?>>> byOutput = new HashMap<>();
  private final Set<Item> visiting = new HashSet<>();

  private static final class Plan {
    final List<ItemStack> stock = new ArrayList<>();
    final List<CraftingPlan.Step> steps = new ArrayList<>();
    final Map<Item, Integer> missing = new LinkedHashMap<>(), held = new LinkedHashMap<>();

    Plan copy() {
      Plan p = new Plan();
      stock.forEach(s -> p.stock.add(s.copy()));
      p.steps.addAll(steps);
      p.missing.putAll(missing);
      p.held.putAll(held);
      return p;
    }

    void replace(Plan p) {
      stock.clear();
      stock.addAll(p.stock);
      steps.clear();
      steps.addAll(p.steps);
      missing.clear();
      missing.putAll(p.missing);
      held.clear();
      held.putAll(p.held);
    }
  }

  RecipeQuantities(ServerLevel level, Set<RecipeType<?>> cooking) {
    this.level = level;
    recipes = new ArrayList<>(level.getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING));
    if (cooking.contains(RecipeType.BLASTING))
      recipes.addAll(level.getRecipeManager().getAllRecipesFor(RecipeType.BLASTING));
    if (cooking.contains(RecipeType.SMELTING))
      recipes.addAll(level.getRecipeManager().getAllRecipesFor(RecipeType.SMELTING));
    if (cooking.contains(RecipeType.SMOKING))
      recipes.addAll(level.getRecipeManager().getAllRecipesFor(RecipeType.SMOKING));
    for (Recipe<?> recipe : recipes)
      if (!recipe.isSpecial()
          && !recipe.getIngredients().isEmpty()
          && recipe.getIngredients().size() <= 9)
        byOutput
            .computeIfAbsent(
                recipe.getResultItem(level.registryAccess()).getItem(), key -> new ArrayList<>())
            .add(recipe);
  }

  CraftingPlan.Result next(
      Item wanted, int quantity, List<ItemStack> available, List<ItemStack> committed) {
    Plan plan = new Plan();
    available.forEach(s -> plan.stock.add(s.copy()));
    committed.forEach(s -> plan.stock.add(s.copy()));
    obtain(wanted, Math.max(1, Math.min(256, quantity)), plan, 0);
    for (CraftingPlan.Step step : plan.steps) {
      int ready = step.batches();
      Map<Item, Integer> perBatch = new LinkedHashMap<>();
      for (ItemStack input : step.inputs())
        if (!input.isEmpty()) perBatch.merge(input.getItem(), input.getCount(), Integer::sum);
      for (var input : perBatch.entrySet()) {
        int count =
            available.stream()
                .filter(CraftingPlan::ordinary)
                .filter(s -> s.is(input.getKey()))
                .mapToInt(ItemStack::getCount)
                .sum();
        ready = Math.min(ready, count / input.getValue());
      }
      if (ready > 0)
        return new CraftingPlan.Result(
            new CraftingPlan.Step(step.recipe(), step.inputs(), step.output(), ready),
            plan.missing,
            step.cooking() ? "Ready to cook" : "Ready to craft",
            plan.held);
    }
    String reason =
        plan.missing.isEmpty()
            ? plan.steps.isEmpty()
                ? "Stock available"
                : "Waiting for committed furnace output or delivery"
            : "Needs ingredients";
    if (!plan.missing.isEmpty() && plan.steps.isEmpty() && !byOutput.containsKey(wanted))
      reason = "Unsupported recipe";
    return new CraftingPlan.Result(null, plan.missing, reason, plan.held);
  }

  /** Simulate the whole queue against one inventory, sharing leftovers between recipes. */
  record Purchases(Map<Item, Integer> localUsed, Map<Item, Integer> needed) {}

  Purchases purchases(Map<Item, Integer> outputs, List<ItemStack> local,
      List<ItemStack> external, Map<Item, Integer> finishedStock) {
    Plan plan = new Plan();
    local.forEach(s -> plan.stock.add(s.copy()));
    int start = plan.stock.size();
    external.forEach(s -> plan.stock.add(s.copy()));
    // productionNeed already assigned these finished items to their original recipients.
    finishedStock.forEach((item, n) -> take(plan.stock, Ingredient.of(item), n));
    int[] before = plan.stock.stream().mapToInt(ItemStack::getCount).toArray();
    for (var output : outputs.entrySet()) {
      if (!byOutput.containsKey(output.getKey())) continue;
      budget = 384;
      obtain(output.getKey(), output.getValue(), plan, 0);
    }
    // All inputs here are planning copies. This allocates shared workshop stock to one producer.
    Map<Item, Integer> localUsed = new LinkedHashMap<>();
    for (int i = 0; i < start; i++) {
      int left = plan.stock.get(i).getCount();
      if (before[i] > left) localUsed.merge(local.get(i).getItem(), before[i] - left, Integer::sum);
      local.get(i).setCount(left);
    }
    Map<Item, Integer> result = new LinkedHashMap<>();
    for (int i = start; i < before.length; i++) {
      int used = before[i] - plan.stock.get(i).getCount();
      if (used > 0) result.merge(external.get(i - start).getItem(), used, Integer::sum);
    }
    plan.missing.forEach((item, n) -> {
      if (plan.held.containsKey(item)) result.merge(item, n, Integer::sum);
    });
    return new Purchases(localUsed, result);
  }

  private static int take(List<ItemStack> stock, Ingredient ingredient, int count) {
    for (ItemStack s : stock)
      if (CraftingPlan.ordinary(s) && ingredient.test(s)) {
        int n = Math.min(count, s.getCount());
        s.shrink(n);
        count -= n;
        if (count == 0) break;
      }
    return count;
  }

  private int available(Ingredient ingredient, Plan plan) {
    return plan.stock.stream()
        .filter(CraftingPlan::ordinary)
        .filter(ingredient::test)
        .mapToInt(ItemStack::getCount)
        .sum();
  }

  private int score(Recipe<?> recipe, Plan plan) {
    return recipe.getIngredients().stream()
        .filter(i -> !i.isEmpty())
        .mapToInt(i -> Math.min(64, available(i, plan)))
        .sum();
  }

  private boolean compressionCycle(Ingredient ingredient, Plan plan) {
    if (available(ingredient, plan) > 0) return false;
    ItemStack[] options = ingredient.getItems();
    if (options.length == 0) return false;
    for (ItemStack item : options) {
      List<Recipe<?>> candidates = byOutput.getOrDefault(item.getItem(), List.of());
      if (candidates.isEmpty()
          || candidates.stream()
              .anyMatch(
                  r ->
                      r.getIngredients().stream()
                          .noneMatch(
                              i ->
                                  !i.isEmpty()
                                      && Arrays.stream(i.getItems())
                                          .allMatch(s -> visiting.contains(s.getItem())))))
        return false;
    }
    return true;
  }

  private Item option(Ingredient ingredient, Plan plan) {
    return Arrays.stream(ingredient.getItems())
        .filter(CraftingPlan::ordinary)
        .filter(s -> !visiting.contains(s.getItem()))
        .sorted(
            Comparator.<ItemStack>comparingInt(
                    s ->
                        -plan.stock.stream()
                            .filter(p -> ItemStack.isSameItemSameTags(p, s))
                            .mapToInt(ItemStack::getCount)
                            .sum())
                .thenComparingInt(
                    s ->
                        -byOutput.getOrDefault(s.getItem(), List.of()).stream()
                            .mapToInt(r -> score(r, plan))
                            .max()
                            .orElse(0))
                .thenComparingInt(s -> rawMetal(s.getItem()) ? 0 : 1)
                .thenComparing(s -> BuiltInRegistries.ITEM.getKey(s.getItem()).toString()))
        .map(ItemStack::getItem)
        .findFirst()
        .orElse(null);
  }

  private static boolean rawMetal(Item item) {
    return item == Items.RAW_IRON || item == Items.RAW_COPPER || item == Items.RAW_GOLD;
  }

  private static boolean rawMetalRecipe(Recipe<?> recipe) {
    return recipe instanceof AbstractCookingRecipe && recipe.getIngredients().stream()
        .anyMatch(i -> Arrays.stream(i.getItems()).anyMatch(s -> rawMetal(s.getItem())));
  }

  private void obtain(Item wanted, int quantity, Plan plan, int depth) {
    int missing = take(plan.stock, Ingredient.of(wanted), quantity);
    if (missing == 0) return;
    if (depth >= 8 || budget-- <= 0 || !visiting.add(wanted)) {
      plan.missing.merge(wanted, missing, Integer::sum);
      return;
    }
    try {
      List<Recipe<?>> choices =
          byOutput.getOrDefault(wanted, List.of()).stream()
              .sorted(
                  Comparator.<Recipe<?>>comparingInt(r -> -score(r, plan))
                      .thenComparingInt(r -> rawMetalRecipe(r) ? 0 : 1)
                      .thenComparingInt(
                          r ->
                              r.getType() == RecipeType.BLASTING
                                  ? 0
                                  : r.getType() == RecipeType.SMELTING ? 1 : 2)
                      .thenComparing(r -> r.getId().toString()))
              .limit(24)
              .toList();
      Plan best = null;
      for (Recipe<?> recipe : choices) {
        if (budget-- <= 0) break;
        ItemStack result = recipe.getResultItem(level.registryAccess());
        int batches = (missing + result.getCount() - 1) / result.getCount();
        Plan candidate = plan.copy();
        Plan selection = plan.copy();
        List<ItemStack> inputs = new ArrayList<>();
        Map<Item, Integer> needed = new LinkedHashMap<>();
        boolean valid = true;
        for (Ingredient ingredient : recipe.getIngredients()) {
          if (ingredient.isEmpty()) {
            inputs.add(ItemStack.EMPTY);
            continue;
          }
          if (compressionCycle(ingredient, candidate)) {
            valid = false;
            break;
          }
          Item selected = option(ingredient, selection);
          if (selected == null) {
            valid = false;
            break;
          }
          inputs.add(new ItemStack(selected));
          needed.merge(selected, batches, Integer::sum);
          take(selection.stock, Ingredient.of(selected), batches);
        }
        if (!valid) continue;
        for (var need : needed.entrySet()) {
          candidate.held.merge(need.getKey(), need.getValue(), Integer::sum);
          obtain(need.getKey(), need.getValue(), candidate, depth + 1);
        }
        if (recipe instanceof CraftingRecipe crafting) {
          var grid = CraftingPlan.grid(recipe, inputs);
          if (!crafting.matches(grid, level)) continue;
          result = crafting.assemble(grid, level.registryAccess());
          if (result.isEmpty() || !result.is(wanted)) continue;
        }
        candidate.steps.add(new CraftingPlan.Step(recipe, inputs, result.copy(), batches));
        if (result.getCount() * batches > missing)
          candidate.stock.add(result.copyWithCount(result.getCount() * batches - missing));
        if (best == null
            || candidate.missing.values().stream().mapToInt(Integer::intValue).sum()
                < best.missing.values().stream().mapToInt(Integer::intValue).sum())
          best = candidate;
        if (candidate.missing.isEmpty()) break;
      }
      if (best == null) plan.missing.merge(wanted, missing, Integer::sum);
      else plan.replace(best);
    } finally {
      visiting.remove(wanted);
    }
  }
}
