package dev.automatons;

import dev.luminancy.DeadVegetation;
import dev.luminancy.LuminaCollection;
import dev.luminancy.LuminaHarvest;
import com.google.gson.*;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.packs.resources.*;
import net.minecraft.tags.*;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.IPlantable;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * Plantability never grants source energy. Both the plant and existing source predicate must agree.
 */
public final class FlowerPlanting extends SimpleJsonResourceReloadListener {
  private static final TagKey<Block> INCLUDED =
      TagKey.create(Registries.BLOCK, Automatons.id("planting_flowers"));
  private static final TagKey<Block> EXCLUDED =
      TagKey.create(Registries.BLOCK, Automatons.id("planting_excluded"));
  private static Map<Item, Block> mappings = Map.of();

  public FlowerPlanting() {
    super(new Gson(), "automatons_planting");
  }

  public static boolean flower(BlockState state) {
    return !state.is(EXCLUDED)
        && !state.is(BlockTags.SAPLINGS)
        && !state.is(BlockTags.LEAVES)
        && !(state.getBlock() instanceof SaplingBlock)
        && !(state.getBlock() instanceof LeavesBlock)
        && !state.is(Blocks.WITHER_ROSE)
        && !state.is(Blocks.AZALEA)
        && !state.is(Blocks.FLOWERING_AZALEA)
        && !DeadVegetation.isDead(state)
        && (state.is(BlockTags.SMALL_FLOWERS)
            || state.is(BlockTags.TALL_FLOWERS)
            || state.is(Blocks.PINK_PETALS)
            || state.is(INCLUDED));
  }

  public static BlockState offered(ItemStack stack) {
    if (stack.isEmpty() || stack.is(ItemTags.SAPLINGS)) return Blocks.AIR.defaultBlockState();
    Block mapped = mappings.get(stack.getItem());
    Block block =
        stack.getItem() instanceof BlockItem item
            ? item.getBlock()
            : stack.getItem() instanceof IPlantable ? mapped : null;
    if (block == null) return Blocks.AIR.defaultBlockState();
    BlockState state = block.defaultBlockState();
    return flower(state) && LuminaHarvest.tagged(state, "flowers")
        ? state
        : Blocks.AIR.defaultBlockState();
  }

  public static BlockState at(ItemStack stack, ServerLevel level, BlockPos pos) {
    BlockState offered = offered(stack);
    if (offered.isAir() || !level.hasChunkAt(pos)) return Blocks.AIR.defaultBlockState();
    BlockState actual =
        stack.getItem() instanceof IPlantable plantable ? plantable.getPlant(level, pos) : offered;
    return actual.getBlock() == offered.getBlock()
            && flower(actual)
            && LuminaCollection.category(level, pos, actual).equals("flowers")
            && actual.canSurvive(level, pos)
        ? actual
        : Blocks.AIR.defaultBlockState();
  }

  @Override
  protected void apply(
      Map<ResourceLocation, JsonElement> resources,
      ResourceManager manager,
      ProfilerFiller profiler) {
    Map<Item, Block> next = new HashMap<>();
    resources.entrySet().stream()
        .sorted(Map.Entry.comparingByKey())
        .forEach(
            entry -> {
              JsonObject data = entry.getValue().getAsJsonObject();
              ResourceLocation item = ResourceLocation.tryParse(data.get("item").getAsString()),
                  block = ResourceLocation.tryParse(data.get("block").getAsString());
              if (item == null
                  || block == null
                  || !ForgeRegistries.ITEMS.containsKey(item)
                  || !ForgeRegistries.BLOCKS.containsKey(block)) {
                if (data.has("optional") && data.get("optional").getAsBoolean()) return;
                throw new JsonParseException("Unknown planting item/block in " + entry.getKey());
              }
              next.put(
                  ForgeRegistries.ITEMS.getValue(item), ForgeRegistries.BLOCKS.getValue(block));
            });
    mappings = Map.copyOf(next);
  }
}
