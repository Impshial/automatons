package dev.automatons;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;

/** Blocks and cosmetic displays, never schematic inventories or a replacement live totem. */
public final class BuildingTemplate {
  public record Cell(BlockPos local, BlockState state) {}

  public record Frame(BlockPos local, Item item, Direction facing) {}

  public final List<Cell> cells;
  public final BlockPos anchor;
  public final BlockPos size;
  public final List<Frame> frames;
  public final Map<Item, Integer> materials;
  public final JsonObject metadata;
  public final List<BlockPos> stands;
  public final boolean explicitAir;

  private Set<BlockPos> chargingRoom;

  Set<BlockPos> chargingRoom(WorksitePurpose purpose) {
    if (chargingRoom == null) chargingRoom = ChargingRoom.cells(this, purpose);
    return chargingRoom;
  }

  boolean insideChargingRoom(BlockPos origin, Direction front, BlockPos feet, WorksitePurpose purpose) {
    var rotation = rotationFor(front);
    var inverse = rotation.getRotated(Rotation.CLOCKWISE_180);
    if (rotation == Rotation.NONE || rotation == Rotation.CLOCKWISE_180) inverse = rotation;
    return chargingRoom(purpose).contains(feet.subtract(origin).rotate(inverse).offset(anchor));
  }

  public enum Terrain {
    GRASS,
    PATH,
    SUPPORT
  }

  public final Map<BlockPos, Terrain> terrain = new LinkedHashMap<>();
  private final Map<Direction, Map<BlockPos, BlockPos>> collectorRotations =
      new EnumMap<>(Direction.class);
  private final Map<Direction, net.minecraft.world.phys.AABB> outlines = new EnumMap<>(Direction.class);

  private BuildingTemplate(
      List<Cell> cells, BlockPos anchor, BlockPos size, List<Frame> frames, JsonObject metadata) {
    this.cells = List.copyOf(cells);
    this.anchor = anchor;
    this.size = size;
    this.frames = List.copyOf(frames);
    this.metadata = metadata;
    explicitAir = metadata.has("version") && metadata.get("version").getAsInt() >= 4;
    if (worksite().has("terrain_operations"))
      for (JsonElement value : worksite().getAsJsonArray("terrain_operations")) {
        JsonObject op = value.getAsJsonObject();
        terrain.put(
            logicalLocal(point(op.get("pos"))),
            Terrain.valueOf(op.get("role").getAsString().toUpperCase(Locale.ROOT)));
      }
    stands = new ArrayList<>();
    if (metadata.has("armor_stands"))
      metadata.getAsJsonArray("armor_stands").forEach(p -> stands.add(point(p)));
    Map<Item, Integer> counted = new LinkedHashMap<>();
    for (Cell c : cells) {
      if (extraCost(c.state) != null) counted.merge(extraCost(c.state), 1, Integer::sum);
      ItemStack cost = cost(c.state);
      if (!cost.isEmpty()) counted.merge(cost.getItem(), cost.getCount(), Integer::sum);
    }
    for (Frame frame : frames) {
      counted.merge(Items.ITEM_FRAME, 1, Integer::sum);
      counted.merge(frame.item, 1, Integer::sum);
    }
    if (!stands.isEmpty()) counted.merge(Items.ARMOR_STAND, stands.size(), Integer::sum);
    this.materials = Collections.unmodifiableMap(counted);
  }

  public static BuildingTemplate load(net.minecraft.world.level.Level level, String name) {
    if (name.equals("bridge"))
      return BridgePlan.create(BlockPos.ZERO, new BlockPos(0, 0, -13), 3, true).template();
    try (InputStream in =
        BuildingTemplate.class.getResourceAsStream(
            "/data/automatons/buildings/" + name + ".json")) {
      if (in == null) throw new IOException("Missing blueprint " + name);
      JsonObject data =
          JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
              .getAsJsonObject();
      List<Cell> cells = new ArrayList<>();
      for (JsonElement value : data.getAsJsonArray("blocks")) {
        JsonObject b = value.getAsJsonObject();
        cells.add(
            new Cell(
                new BlockPos(b.get("x").getAsInt(), b.get("y").getAsInt(), b.get("z").getAsInt()),
                BlockStateParser.parseForBlock(
                        level.holderLookup(Registries.BLOCK), b.get("state").getAsString(), false)
                    .blockState()));
      }
      JsonArray a = data.getAsJsonArray("anchor");
      JsonArray size = data.getAsJsonArray("size");
      List<Frame> frames = new ArrayList<>();
      if (data.has("frames"))
        for (JsonElement value : data.getAsJsonArray("frames")) {
          JsonObject f = value.getAsJsonObject();
          JsonArray tile = f.getAsJsonArray("tile");
          Item item =
              net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                  new net.minecraft.resources.ResourceLocation(f.get("item").getAsString()));
          if (item == Items.AIR) throw new IOException("Unregistered display item");
          frames.add(
              new Frame(
                  new BlockPos(
                      tile.get(0).getAsInt(), tile.get(1).getAsInt(), tile.get(2).getAsInt()),
                  item,
                  f.has("facing")
                      ? Direction.from3DDataValue(f.get("facing").getAsInt())
                      : Direction.NORTH));
        }
      return new BuildingTemplate(
          cells,
          new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt()),
          new BlockPos(size.get(0).getAsInt(), size.get(1).getAsInt(), size.get(2).getAsInt()),
          frames,
          data);
    } catch (Exception e) {
      throw new IllegalStateException("Invalid building blueprint " + name, e);
    }
  }

  public static Rotation rotation(Direction front) {
    return switch (front) {
      case EAST -> Rotation.CLOCKWISE_90;
      case SOUTH -> Rotation.CLOCKWISE_180;
      case WEST -> Rotation.COUNTERCLOCKWISE_90;
      default -> Rotation.NONE;
    };
  }

  public BlockPos world(BlockPos origin, Direction front, BlockPos local) {
    BlockPos offset =
        collectorRotations
            .computeIfAbsent(front, this::collectorOffsets)
            .getOrDefault(local, local.subtract(anchor).rotate(rotationFor(front)));
    return origin.offset(offset);
  }

  /** The original construction border, at the anchor's height, around the authored cells. */
  public net.minecraft.world.phys.AABB footprint(BlockPos origin, Direction front) {
    return outlines.computeIfAbsent(front, facing -> {
      var x = new IntSummaryStatistics();
      var z = new IntSummaryStatistics();
      for (var cell : cells) {
        var p = world(BlockPos.ZERO, facing, cell.local());
        x.accept(p.getX());
        z.accept(p.getZ());
      }
      return new net.minecraft.world.phys.AABB(x.getMin(), 0, z.getMin(),
          x.getMax() + 1, 0, z.getMax() + 1);
    }).move(origin);
  }

  public static BlockPos point(JsonElement e) {
    JsonArray a = e.getAsJsonArray();
    return new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
  }

  public Rotation rotationFor(Direction front) {
    if (metadata.has("world_axes")) return Rotation.NONE;
    return rotation(metadata.has("default_front") ? front.getOpposite() : front);
  }

  public BlockPos logicalLocal(BlockPos logical) {
    return logical.subtract(
        metadata.has("logical_min") ? point(metadata.get("logical_min")) : BlockPos.ZERO);
  }

  public BlockPos logicalWorld(BlockPos origin, Direction front, BlockPos logical) {
    return origin.offset(logicalLocal(logical).subtract(anchor).rotate(rotationFor(front)));
  }

  public int placementLift() {
    return metadata.has("placement_anchor_lift")
        ? metadata.get("placement_anchor_lift").getAsInt()
        : 0;
  }

  public JsonObject worksite() {
    return metadata.has("worksite") ? metadata.getAsJsonObject("worksite") : new JsonObject();
  }

  public BlockPos feature(BlockPos origin, Direction front, String name, BlockPos fallback) {
    JsonObject features =
        metadata.has("features") ? metadata.getAsJsonObject("features") : new JsonObject();
    return features.has(name) ? logicalWorld(origin, front, point(features.get(name))) : fallback;
  }

  private Map<BlockPos, BlockPos> collectorOffsets(Direction front) {
    Map<BlockPos, BlockPos> swaps = new HashMap<>();
    if (!worksite().has("collector_beds")) return swaps;
    for (JsonElement value : worksite().getAsJsonArray("collector_beds")) {
      JsonObject bed = value.getAsJsonObject();
      JsonArray bounds = bed.getAsJsonArray("bounds_xz");
      BlockPos original = logicalLocal(point(bed.get("collector")));
      int y = point(bed.get("collector")).getY();
      BlockPos a =
          logicalWorld(
              BlockPos.ZERO,
              front,
              new BlockPos(
                  bounds.get(0).getAsJsonArray().get(0).getAsInt(),
                  y,
                  bounds.get(0).getAsJsonArray().get(1).getAsInt()));
      BlockPos b =
          logicalWorld(
              BlockPos.ZERO,
              front,
              new BlockPos(
                  bounds.get(1).getAsJsonArray().get(0).getAsInt(),
                  y,
                  bounds.get(1).getAsJsonArray().get(1).getAsInt()));
      BlockPos desired =
          new BlockPos(
              Math.min(a.getX(), b.getX()) + 1, a.getY(), Math.min(a.getZ(), b.getZ()) + 1);
      Rotation inverse =
          switch (rotationFor(front)) {
            case CLOCKWISE_90 -> Rotation.COUNTERCLOCKWISE_90;
            case COUNTERCLOCKWISE_90 -> Rotation.CLOCKWISE_90;
            default -> rotationFor(front);
          };
      BlockPos displaced = desired.rotate(inverse).offset(anchor);
      swaps.put(original, desired);
      swaps.put(displaced, original.subtract(anchor).rotate(rotationFor(front)));
    }
    return swaps;
  }

  static Item extraCost(BlockState state) {
    if (state.is(Blocks.WATER_CAULDRON)) return Items.WATER_BUCKET;
    if (state.getBlock() instanceof FlowerPotBlock pot && pot.getContent() != Blocks.AIR) return pot.getContent().asItem();
    return null;
  }

  public static ItemStack cost(BlockState state) {
    if (state.getBlock() instanceof GuardDoor && state.getValue(GuardDoor.PART) != 0)
      return ItemStack.EMPTY;
    if (state.is(Automatons.PEDESTAL.get())) return ItemStack.EMPTY;
    if (state.getBlock() instanceof FlowerPotBlock) return new ItemStack(Items.FLOWER_POT);
    if (state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.FARMLAND) || state.is(Blocks.DIRT_PATH))
      return new ItemStack(Items.DIRT);
    if (state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART) == BedPart.HEAD) return ItemStack.EMPTY;
    if (state.is(Blocks.WATER_CAULDRON)) return new ItemStack(Items.CAULDRON);
    if (state.is(Blocks.WATER))
      return state.getFluidState().isSource() ? new ItemStack(Items.WATER_BUCKET) : ItemStack.EMPTY;
    if (state.isAir()
        || state.is(Automatons.TOTEM.get())
        || state.getBlock() instanceof DoorBlock
            && state.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) return ItemStack.EMPTY;
    return new ItemStack(
        state.getBlock() instanceof WallTorchBlock ? Items.TORCH : state.getBlock().asItem(),
        state.getBlock() instanceof SlabBlock && state.getValue(SlabBlock.TYPE) == SlabType.DOUBLE
            ? 2
            : 1);
  }

  /** Build upward from the foundation; attach lights and door after their supports exist. */
  public List<Cell> placements() {
    if (metadata.has("world_axes")) return cells.stream()
        .filter(c -> !c.state.isAir() && !c.state.is(Automatons.TOTEM.get()) && !c.state.is(Automatons.PEDESTAL.get())).toList();
    return cells.stream()
        .filter(c -> !c.state.isAir() && !c.state.is(Automatons.TOTEM.get()) && !c.state.is(Automatons.PEDESTAL.get()))
        .sorted(
            Comparator.comparingInt(
                    (Cell c) -> {
                      if (c.state.is(Blocks.WATER)) return 200;
                      if (c.state.getBlock() instanceof BedBlock) return c.state.getValue(BedBlock.PART) == BedPart.FOOT ? 80 : 81;
                      if (c.state.getBlock() instanceof GuardDoor
                          || c.state.getBlock() instanceof DoorBlock) return 100 + c.local.getY();
                      if (c.state.getBlock() instanceof LanternBlock
                          || c.state.getBlock() instanceof TorchBlock) return 90;
                      return c.local.getY();
                    })
                .thenComparingLong(c -> c.local.asLong()))
        .toList();
  }

  /** A generated plan already contains its final orientation and construction order. */
  static BuildingTemplate generated(BlockPos origin, Map<BlockPos, BlockState> blocks) {
    int x=origin.getX(),y=origin.getY(),z=origin.getZ(),xx=x,yy=y,zz=z;
    for (var p:blocks.keySet()) { x=Math.min(x,p.getX()); y=Math.min(y,p.getY()); z=Math.min(z,p.getZ());
      xx=Math.max(xx,p.getX()); yy=Math.max(yy,p.getY()); zz=Math.max(zz,p.getZ()); }
    var min=new BlockPos(x,y,z);var meta=new JsonObject();meta.addProperty("world_axes",true);
    List<Cell> cells=new ArrayList<>();blocks.forEach((p,s)->cells.add(new Cell(p.subtract(min),s)));
    return new BuildingTemplate(cells,origin.subtract(min),new BlockPos(xx-x+1,yy-y+1,zz-z+1),List.of(),meta);
  }
}
