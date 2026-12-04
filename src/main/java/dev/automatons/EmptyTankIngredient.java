package dev.automatons;

import com.google.gson.*;
import java.util.stream.Stream;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.crafting.*;

/** Accept the ordinary tank only when its real fluid capability is empty. */
public final class EmptyTankIngredient extends AbstractIngredient {
  public static final IIngredientSerializer<EmptyTankIngredient> SERIALIZER =
      new IIngredientSerializer<>() {
        public EmptyTankIngredient parse(FriendlyByteBuf b) { return new EmptyTankIngredient(); }
        public EmptyTankIngredient parse(JsonObject json) { return new EmptyTankIngredient(); }
        public void write(FriendlyByteBuf b, EmptyTankIngredient ingredient) {}
      };

  public EmptyTankIngredient() {
    super(Stream.of(new Ingredient.ItemValue(new ItemStack(Luminall.TANK_ITEM.get()))));
  }

  @Override public boolean test(ItemStack stack) {
    return empty(stack);
  }
  public static boolean empty(ItemStack stack) {
    if(stack==null||!stack.is(Luminall.TANK_ITEM.get()))return false;
    var data=net.minecraft.world.item.BlockItem.getBlockEntityData(stack);
    if(data!=null&&(!ItemStack.of(data.getCompound("Bottle")).isEmpty()
        ||data.getInt("MachineFuelThirds")>0||data.getDouble("MachineFuelFraction")>0))return false;
    return stack.is(Luminall.TANK_ITEM.get())
        && stack.getCapability(ForgeCapabilities.FLUID_HANDLER_ITEM)
            .map(tank -> tank.getFluidInTank(0).isEmpty()).orElse(false);
  }
  @Override public boolean isSimple() { return false; }
  @Override public IIngredientSerializer<? extends Ingredient> getSerializer() { return SERIALIZER; }
  @Override public JsonElement toJson() {
    var json = new JsonObject(); json.addProperty("type","automatons:empty_tank"); return json;
  }
}
