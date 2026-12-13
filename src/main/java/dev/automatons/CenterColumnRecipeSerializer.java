package dev.automatons;

import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipe;

/** Keep the outside columns empty when matching, displaying, and autofilling a crafting table. */
final class CenterColumnRecipeSerializer extends ShapedRecipe.Serializer {
  @Override
  public ShapedRecipe fromJson(ResourceLocation id, JsonObject json) {
    var recipe = super.fromJson(id, json);
    if (recipe.getWidth() != 1) throw new JsonSyntaxException(id + " needs a single column");
    // Vanilla trims the JSON pattern. Restore its padding in the shape sent to clients.
    var grid = NonNullList.withSize(3 * recipe.getHeight(), Ingredient.EMPTY);
    for (int row = 0; row < recipe.getHeight(); row++) {
      grid.set(3 * row + 1, recipe.getIngredients().get(row));
    }
    return new ShapedRecipe(id, recipe.getGroup(), recipe.category(), 3, recipe.getHeight(),
        grid, recipe.getResultItem(RegistryAccess.EMPTY), recipe.showNotification());
  }
}
