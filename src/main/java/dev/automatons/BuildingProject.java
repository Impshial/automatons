package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.items.*;

/** One build journal per anchor totem. The existing anchor is never placed or deserialized. */
public final class BuildingProject {
  public UUID home, owner, totem;
  public UUID id = UUID.randomUUID();
  public WorksitePurpose purpose = WorksitePurpose.WAREHOUSE;
  public String customName = "";

  public String displayName() {
    return customName.isBlank() ? purpose.label : customName;
  }

  public HouseDesign houseDesign = HouseDesign.OAK_GABLE;
  final UUID[] residents = new UUID[2];
  public long created, generation;
  public final Set<Integer> completedFrames = new HashSet<>();
  public final Set<Integer> completedStands = new HashSet<>();
  public BlockPos anchor;
  public Direction front = Direction.NORTH;
  public BridgePlan bridge;

  public void bridge(BridgePlan plan) {
    bridge=plan;template=null;order=null;structuralCells=null;chestLocations=null;
  }
  public boolean approved, ready, paused;
  public String reason = "Choose warehouse orientation";
  public final Map<Long, BlockState> original = new LinkedHashMap<>();
  public final Set<Long> completed = new HashSet<>();
  public int cursor;
  public int blueprintVersion = 15;
  public boolean elevatorUpgrade;
  public UUID elevatorId;
  public final Set<Long> stagingChests = new HashSet<>();
  // Primary remains in old saves and identifies the single shared logistics request.
  public UUID builder;
  private final Set<UUID> helpers = new LinkedHashSet<>();

  public Set<UUID> builders() {
    Set<UUID> result = new LinkedHashSet<>();
    if (builder != null) result.add(builder);
    result.addAll(helpers);
    return result;
  }

  public boolean assigned(UUID worker) {
    return worker.equals(builder) || helpers.contains(worker);
  }

  public List<Lumberton> loadedBuilders(ServerLevel level) {
    return builders().stream()
        .map(level::getEntity)
        .filter(Lumberton.class::isInstance)
        .map(Lumberton.class::cast)
        .filter(
            w ->
                w.isAlive()
                    && w.job() == WorkerJob.BUILDINGTON
                    && Objects.equals(w.owner, owner)
                    && Objects.equals(w.homeId, home))
        .toList();
  }

  public int carried(ServerLevel level, Item item) {
    return loadedBuilders(level).stream().mapToInt(w -> w.mining.carried(item)).sum();
  }

  public final ConstructionSupply supplies = new ConstructionSupply(this);
  final BuildingFoundation foundation = new BuildingFoundation(this);
  public final BuildingTrees trees = new BuildingTrees(this);
  public CompoundTag issue = new CompoundTag();

  public void blocked(Lumberton worker, BlockPos pos, String reason, String remedy) {
    worker.blocked(pos, reason, remedy);
    issue = worker.workIssue.copy();
    this.reason = reason;
  }

  private BuildingTemplate template;
  private List<BlockPos> chestLocations;
  private BlockPos chestAnchor;
  private Direction chestFront;
  private boolean chestExpansion;
  private List<BuildingTemplate.Cell> order;
  private int verifyCursor;

  private static final class WorkPosition {
    BlockPos buildingStance;
    long nextBuildAction, nextStanceSearch, stanceProgressAt;
    Vec3 stanceProgress;
  }

  private final Map<UUID, WorkPosition> positions = new HashMap<>();

  private WorkPosition position(Lumberton worker) {
    return positions.computeIfAbsent(worker.getUUID(), id -> new WorkPosition());
  }

  private Set<Long> structuralCells;
  private BlockPos structureAnchor;
  private Direction structureFront;
  boolean siteCleared;
  private List<BlockPos> clearance;
  private int clearanceCursor;
  private final Map<BlockPos, BlockState> clearanceTargets = new HashMap<>();

  public AABB clearingArea(ServerLevel level) {
    AABB area = bounds(level);
    return new AABB(
        area.minX,
        Math.max(area.minY, anchor.getY()),
        area.minZ,
        area.maxX,
        Math.min(level.getMaxBuildHeight(), Math.max(area.maxY, anchor.getY() + 16)),
        area.maxZ);
  }

  public boolean matchesExisting(BlockState actual, BlockState target) {
    if (ready && purpose == WorksitePurpose.INFIRMARY && target.is(Blocks.WATER_CAULDRON)
        && (actual.is(Blocks.WATER_CAULDRON) || actual.is(Blocks.CAULDRON))) return true;
    if (Construction.matches(actual, target)) return true;
    if (purpose == WorksitePurpose.PEDESTAL_HALL
        && (target.is(Blocks.CUT_COPPER) || target.is(Blocks.CUT_COPPER_STAIRS))) {
      // A patina or wax on an installed piece, including an older Hall roof, is not damage.
      var unwaxed = HoneycombItem.WAX_OFF_BY_BLOCK.get().getOrDefault(actual.getBlock(), actual.getBlock());
      return WeatheringCopper.getFirst(unwaxed) == target.getBlock()
          && Construction.matches(target.getBlock().withPropertiesOf(actual), target);
    }
    if (blueprintVersion >= 7) return false;
    // Keep old buildings intact. Only missing parts of pre-oak projects require new oak stock.
    var registry = net.minecraft.core.registries.BuiltInRegistries.BLOCK;
    String oldId = registry.getKey(actual.getBlock()).toString();
    String oakId =
        oldId
            .replace("minecraft:spruce_", "minecraft:oak_")
            .replace("minecraft:dark_oak_", "minecraft:oak_")
            .replace("minecraft:stripped_spruce_", "minecraft:stripped_oak_")
            .replace("minecraft:stripped_dark_oak_", "minecraft:stripped_oak_");
    return !oldId.equals(oakId)
        && registry.getKey(target.getBlock()).toString().equals(oakId)
        && Construction.matches(target.getBlock().withPropertiesOf(actual), target);
  }

  public boolean preserveDuringClearing(ServerLevel level, BlockPos pos) {
    if (pos.equals(anchor)) return true;
    BlockState desired = clearanceTargets.get(pos);
    if (desired != null)
      return !desired.isAir() && matchesExisting(level.getBlockState(pos), desired);
    for (var cell : template(level).cells)
      if (!cell.state().isAir() && template.world(anchor, front, cell.local()).equals(pos))
        return matchesExisting(
            level.getBlockState(pos), cell.state().rotate(template.rotationFor(front)));
    return false;
  }

  /** Clear the whole blueprint volume before the first new placement, including omitted air. */
  public boolean clearSite(Lumberton worker, Station station) {
    if(bridge!=null)return validate(worker,station);
    if ((siteCleared || ready) && !trees.active()) return true;
    ServerLevel level = (ServerLevel) worker.level();
    issue = new CompoundTag();
    if (!validate(worker, station)) {
      worker.state(reason);
      return false;
    }
    if (trees.active()) {
      trees.tick(worker);
      return false;
    }
    if (clearance == null) {
      clearance = new ArrayList<>();
      for (var cell : template(level).cells)
        clearanceTargets.put(
            template.world(anchor, front, cell.local()),
            cell.state().rotate(template.rotationFor(front)));
      AABB area = clearingArea(level);
      for (int y = (int) area.minY; y < area.maxY; y++)
        for (int x = (int) area.minX; x < area.maxX; x++)
          for (int z = (int) area.minZ; z < area.maxZ; z++) clearance.add(new BlockPos(x, y, z));
    }
    while (clearanceCursor < clearance.size()) {
      BlockPos pos = clearance.get(clearanceCursor);
      if (!level.hasChunkAt(pos)) {
        worker.state("Waiting for worksite chunks");
        return false;
      }
      BlockState actual = level.getBlockState(pos);
      BlockState target = clearanceTargets.getOrDefault(pos, Blocks.AIR.defaultBlockState());
      if (pos.equals(anchor)
          || matchesExisting(actual, target)
          || !Construction.naturalObstacle(actual) && !removableChest(level, pos)) {
        clearanceCursor++;
        continue;
      }
      if (WorldData.get(level).protectedAt(pos) || WorldData.get(level).mineProtected(pos, null)) {
        blocked(
            worker,
            pos,
            "Construction site clearing is protected",
            "Allow clearing at this coordinate or relocate the worksite.");
        return false;
      }
      if (!clearingStance(worker, pos)) return false;
      if (!actionReady(worker)) return false;
      clearObstacle(worker, pos, actual);
      if (level.getBlockState(pos).isAir()) {
        clearanceCursor++;
        worker.state("Clearing construction site");
      }
      return false;
    }
    siteCleared = true;
    clearance = null;
    clearanceTargets.clear();
    worker.state("Construction site cleared");
    return true;
  }

  public BuildingTemplate template(ServerLevel l) {
    if(bridge!=null)return template=bridge.template();
    if (template == null) template = BuildingTemplate.load(l, blueprintName());
    return template;
  }

  private String blueprintName() {
    String name = purpose == WorksitePurpose.HOUSE ? houseDesign.blueprint : purpose.blueprint;
    return switch (purpose) {
      case LUMINA -> blueprintVersion < 4 ? "luminariton_tower_courtyard_v1" : name;
      case LUMBER -> blueprintVersion < 5 ? "lumber_v1" : name;
      case WAREHOUSE -> blueprintVersion < 12 ? "warehouse_v11" : blueprintVersion < 13 ? "warehouse_v12" : name;
      case INFIRMARY -> blueprintVersion < 14 ? "infirmary_v13" : name;
      case FISH, CRAFT, LANDSCAPE, QUARRY, RANCH, HOUSE -> {
        if (purpose == WorksitePurpose.FISH && blueprintVersion < 9) yield "fisherton_hut_dock_v1";
        if (purpose == WorksitePurpose.CRAFT && blueprintVersion < 6) yield "crafterton_workshop_v1";
        yield blueprintVersion < 15 ? "v14/" + name : name;
      }
      default -> name;
    };
  }

  public BlockPos at(ServerLevel l, int x, int y, int z) {
    return template(l).world(anchor, front, new BlockPos(x, y, z));
  }

  public AABB bounds(ServerLevel l) {
    BuildingTemplate t = template(l);
    BlockPos a = t.world(anchor, front, BlockPos.ZERO);
    BlockPos b = t.world(anchor, front, t.size.offset(-1, -1, -1));
    return new AABB(
        Math.min(a.getX(), b.getX()),
        Math.min(a.getY(), b.getY()),
        Math.min(a.getZ(), b.getZ()),
        Math.max(a.getX(), b.getX()) + 1,
        Math.max(a.getY(), b.getY()) + 1,
        Math.max(a.getZ(), b.getZ()) + 1);
  }

  public BlockPos entrance(ServerLevel l) {
    return template(l)
        .feature(
            anchor,
            front,
            "door",
            template(l)
                .feature(
                    anchor, front, "healing_position", at(l, template(l).anchor.getX(), 1, 0)));
  }

  public boolean contains(ServerLevel l, BlockPos p) {
    return bounds(l).intersects(new AABB(p))
        || BuildingEntrances.of(this, l).stream()
            .anyMatch(e -> p.equals(e.outside()) || p.equals(e.outside().above()));
  }

  public boolean structure(ServerLevel l, BlockPos p) {
    if (!bounds(l).intersects(new AABB(p))) return false;
    if (structuralCells == null
        || !Objects.equals(anchor, structureAnchor)
        || front != structureFront) {
      structuralCells = new HashSet<>();
      structureAnchor = anchor;
      structureFront = front;
      for (var cell : template(l).cells)
        // Quarry rungs are runtime access, including old schematic starter rungs.
        // Their own MinePlan protects/repairs them as the working floor descends.
        if (!cell.state().isAir()
            && !(purpose == WorksitePurpose.QUARRY && cell.state().is(Blocks.LADDER)))
          structuralCells.add(template.world(anchor, front, cell.local()).asLong());
    }
    return structuralCells.contains(p.asLong());
  }

  /** Used by the Totem preview and by the first registration of a new project. */
  boolean reserveForPlacement(ServerLevel level) {
    if (purpose == WorksitePurpose.HOUSE) {
      var network = WorldData.get(level).homes.get(home);
      var area = bounds(level);
      if (network == null || !network.exists() || !Objects.equals(owner, network.owner()))
        return fail("House requires an active Pedestal");
      for (int x : new int[] {(int) area.minX, (int) area.maxX - 1})
        for (int z : new int[] {(int) area.minZ, (int) area.maxZ - 1})
          if (!PedestalNetworks.contains(network.pos(), new BlockPos(x, anchor.getY(), z)))
            return fail("House extends outside the Pedestal network");
    }
    if (purpose == WorksitePurpose.QUARRY) {
      String issue = new SiteLayout(this, level).quarryPlacementIssue();
      if (!issue.isEmpty()) return fail(issue);
    }
    return reserve(level);
  }

  public boolean reserve(ServerLevel l) {
    if(purpose==WorksitePurpose.BRIDGE) {
      if(bridge==null)return fail("Place a new Totem to choose both bridge banks");
      String issue=bridge.validate(l,owner);if(!issue.isEmpty())return fail(issue);
    }
    var conflicts = BuildConflicts.find(l, this);
    if (!conflicts.isEmpty()) return fail("Overlaps " + conflicts.get(0).name());
    String waterIssue = new SiteLayout(this, l).waterIssue();
    if (!waterIssue.isEmpty()) return fail(waterIssue);
    for (BuildingProject other : WorldData.get(l).buildings.values()) {
      if (other == this) continue;
      if (bounds(l).intersects(other.bounds(l))
          || BuildingEntrances.of(other, l).stream().anyMatch(e -> contains(l, e.outside()))
          || BuildingEntrances.of(this, l).stream().anyMatch(e -> other.contains(l, e.outside())))
        return fail("Overlaps another worksite");
    }
    for (var cell : template(l).cells) {
      BlockPos p = template.world(anchor, front, cell.local());
      if (!l.hasChunkAt(p)) return fail("Worksite area unloaded");
      if (WorldData.get(l).farms.values().stream().anyMatch(f -> f.contains(p)))
        return fail("Overlaps a registered field");
      if (WorldData.get(l).protectedAt(p) || WorldData.get(l).mineProtected(p, null))
        return fail("Worksite protected or reserved");
    }
    approved = true;
    reason = "Awaiting Builder";
    return true;
  }

  public List<BlockPos> chests(ServerLevel l) {
    // These are blueprint coordinates, not inventory contents. Logistics queries them for every
    // candidate item; walking thousands of schematic cells each time stalls the whole server.
    boolean expansion = warehouseExpansion();
    if (chestLocations == null || !Objects.equals(chestAnchor, anchor) || chestFront != front
        || chestExpansion != expansion) {
      var t = expansion ? BuildingTemplate.load(l, "warehouse") : template(l);
      List<BlockPos> positions = new ArrayList<>();
      for (var cell : t.cells)
        if (cell.state().is(Blocks.CHEST)) positions.add(t.world(anchor, front, cell.local()));
      chestLocations = List.copyOf(positions);
      chestAnchor = anchor;
      chestFront = front;
      chestExpansion = expansion;
    }
    return chestLocations;
  }

  private boolean warehouseExpansion() {
    // Old approvals keep their construction bill, but may use added warehouse storage.
    return ready && purpose == WorksitePurpose.WAREHOUSE && blueprintVersion < 13;
  }

  public IItemHandler handler(ServerLevel l, BlockPos p) {
    if (!ready || !l.hasChunkAt(p) || !chests(l).contains(p)
        || !warehouseExpansion() && !completed.contains(p.asLong()))
      return null;
    BlockState s = l.getBlockState(p);
    if (!s.is(Blocks.CHEST) || s.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return null;
    BlockPos other = p.relative(ChestBlock.getConnectedDirection(s));
    if (!l.hasChunkAt(other) || !chests(l).contains(other)
        || !warehouseExpansion() && !completed.contains(other.asLong()))
      return null;
    var container = ChestBlock.getContainer((ChestBlock) Blocks.CHEST, s, l, p, false);
    return container == null || container.getContainerSize() != 54
        ? null
        : new net.minecraftforge.items.wrapper.InvWrapper(container);
  }

  public Map<Item, Integer> remaining(ServerLevel l) {
    Map<Item, Integer> result = new LinkedHashMap<>();
    // Completion closes the construction bill. Player renovations and later blueprint
    // revisions must not create new supply requests for an already finished building.
    if (ready) {
      int gates = QuarryUpgrade.gatesNeeded(l, this);
      if (gates > 0) result.put(Items.OAK_FENCE_GATE, gates);
      return result;
    }
    remainingPlacements(l, (cost, extra) -> {
      result.merge(cost.getItem(), cost.getCount(), Integer::sum);
      if (extra != null) result.merge(extra, 1, Integer::sum);
    });
    int fill = foundation.remaining(l);
    if (fill > 0) result.merge(Items.DIRT, fill, Integer::sum);
    return result;
  }

  void remainingPlacements(ServerLevel l, java.util.function.BiConsumer<ItemStack, Item> visit) {
    for (var c : template(l).cells) {
      BlockPos p = template.world(anchor, front, c.local());
      if (movingEquipment(l, p)) continue;
      if (template.terrain.containsKey(c.local())
          && l.hasChunkAt(p)
          && BuildingTerrain.soil(l.getBlockState(p))) continue;
      if (l.hasChunkAt(p)
          && matchesExisting(l.getBlockState(p), c.state().rotate(template.rotationFor(front))))
        continue;
      ItemStack cost = BuildingTemplate.cost(c.state());
      if (!cost.isEmpty()) visit.accept(cost, BuildingTemplate.extraCost(c.state()));
    }
    for (int index = 0; index < template(l).frames.size(); index++)
      if (!completedFrames.contains(index) && !existingFrame(l, index)) {
        visit.accept(new ItemStack(Items.ITEM_FRAME), template(l).frames.get(index).item());
      }
    for (int index = 0; index < template(l).stands.size(); index++)
      if (!completedStands.contains(index) && !existingStand(l, index))
        visit.accept(new ItemStack(Items.ARMOR_STAND), null);
  }

  /** Survey only after confirmation; recovering a deleted plot never replaces matching blocks. */
  public void reuseExisting(ServerLevel level) {
    foundation.ensureSurvey(level);
    for (var cell : template(level).cells) {
      BlockPos pos = template.world(anchor, front, cell.local());
      if (!pos.equals(anchor) && !cell.state().isAir() && matchesCell(level, cell))
        completed.add(pos.asLong());
    }
    for (int index = 0; index < template.frames.size(); index++)
      if (existingFrame(level, index)) completedFrames.add(index);
    for (int index = 0; index < template.stands.size(); index++)
      if (existingStand(level, index)) completedStands.add(index);
  }

  private boolean existingFrame(ServerLevel level, int index) {
    var display = template(level).frames.get(index);
    BlockPos pos = template.world(anchor, front, display.local());
    Direction facing = template.rotationFor(front).rotate(display.facing());
    return level.hasChunkAt(pos)
        && !level
            .getEntitiesOfClass(
                net.minecraft.world.entity.decoration.ItemFrame.class,
                new AABB(pos).inflate(.5),
                frame ->
                    frame.getPos().equals(pos)
                        && frame.getDirection() == facing
                        && frame.getItem().is(display.item()))
            .isEmpty();
  }

  private boolean existingStand(ServerLevel level, int index) {
    BlockPos pos = template(level).world(anchor, front, template.stands.get(index));
    return level.hasChunkAt(pos)
        && !level
            .getEntitiesOfClass(
                net.minecraft.world.entity.decoration.ArmorStand.class,
                new AABB(pos).inflate(.25),
                stand ->
                    !stand.isMarker()
                        && !stand.isBaby()
                        && stand.position().distanceToSqr(Vec3.atBottomCenterOf(pos)) < .0625)
            .isEmpty();
  }

  /** Smallest payable placement still needing this item (double slabs require two). */
  public int minimumWorkingAmount(ServerLevel level, Item item) {
    if (item == Items.DIRT && foundation.remaining(level) > 0) return 1;
    if (item == Items.ARMOR_STAND && completedStands.size() < template(level).stands.size())
      return 1;
    int minimum = Integer.MAX_VALUE;
    for (var cell : template(level).cells) {
      ItemStack cost = BuildingTemplate.cost(cell.state());
      if (item == BuildingTemplate.extraCost(cell.state())) cost = new ItemStack(item);
      if (!cost.is(item)) continue;
      BlockPos pos = template.world(anchor, front, cell.local());
      if (template.terrain.containsKey(cell.local())
          && level.hasChunkAt(pos)
          && BuildingTerrain.soil(level.getBlockState(pos))) continue;
      if (level.hasChunkAt(pos)
          && matchesExisting(
              level.getBlockState(pos), cell.state().rotate(template.rotationFor(front)))) continue;
      minimum = Math.min(minimum, cost.getCount());
    }
    for (int i = 0; i < template(level).frames.size(); i++)
      if (!completedFrames.contains(i)
          && (item == Items.ITEM_FRAME || template.frames.get(i).item() == item)) minimum = 1;
    return minimum;
  }

  private boolean finishFrames(Lumberton w, Station station) {
    ServerLevel l = (ServerLevel) w.level();
    Item missing = null;
    for (int index = 0; index < template(l).frames.size(); index++) {
      if (completedFrames.contains(index)) continue;
      var display = template.frames.get(index);
      BlockPos p = template.world(anchor, front, display.local());
      if (!l.hasChunkAt(p)) {
        w.state("Display area unloaded");
        return false;
      }
      if (existingFrame(l, index)) {
        completedFrames.add(index);
        dirty(l);
        continue;
      }
      if (w.mining.carried(Items.ITEM_FRAME) == 0 || w.mining.carried(display.item()) == 0) {
        if (missing == null) missing = w.mining.carried(Items.ITEM_FRAME) == 0 ? Items.ITEM_FRAME : display.item();
        continue;
      }
      if (!outsideStance(w, p)) return false;
      if (!actionReady(w)) return false;
      if (!assigned(w.getUUID()) || !Inventories.tool(WorkerJob.BUILDINGTON, w.activeTool()))
        return false;
      Direction displayFacing = template.rotationFor(front).rotate(display.facing());
      if (WorldData.get(l).protectedAt(p)
          || MiningRules.breakPermission(
                  w,
                  p.relative(displayFacing.getOpposite()),
                  l.getBlockState(p.relative(displayFacing.getOpposite())))
              < 0) {
        w.state("Display placement protected");
        return false;
      }
      var frame = new net.minecraft.world.entity.decoration.ItemFrame(l, p, displayFacing);
      frame.getPersistentData().putUUID("AutomatonsProject", id);
      frame.getPersistentData().putInt("AutomatonsDisplay", index);
      frame.setItem(new ItemStack(display.item()), false);
      if (!frame.survives() || !l.addFreshEntity(frame)) {
        w.state("Display needs clear support");
        return false;
      }
      consume(w, Items.ITEM_FRAME, 1);
      consume(w, display.item(), 1);
      w.wear(1);
      worked(w);
      w.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
      completedFrames.add(index);
      dirty(l);
      return false;
    }
    if (missing == null) return true;
    if (!restock(w, station, missing, 1))
      w.state("Needs display " + new ItemStack(missing).getHoverName().getString());
    return false;
  }

  private boolean finishStands(Lumberton w, Station station) {
    ServerLevel level = (ServerLevel) w.level();
    for (int i = 0; i < template(level).stands.size(); i++) {
      if (completedStands.contains(i)) continue;
      BlockPos pos = template.world(anchor, front, template.stands.get(i));
      if (existingStand(level, i)) {
        completedStands.add(i);
        dirty(level);
        continue;
      }
      if (w.mining.carried(Items.ARMOR_STAND) == 0) {
        if (!restock(w, station, Items.ARMOR_STAND, 1)) w.state("Needs armor stand");
        return false;
      }
      if (!outsideStance(w, pos) || !actionReady(w)) return false;
      if (!level.hasChunkAt(pos) || WorldData.get(level).protectedAt(pos)) return false;
      var stand =
          new net.minecraft.world.entity.decoration.ArmorStand(
              level, pos.getX() + .5, pos.getY(), pos.getZ() + .5);
      stand.setYRot(front.toYRot());
      stand.getPersistentData().putUUID("AutomatonsProject", id);
      stand.getPersistentData().putInt("AutomatonsDisplay", i);
      stand.getPersistentData().putBoolean("AutomatonsDisplayArmor", true);
      if (!level.noCollision(stand) || !level.addFreshEntity(stand)) {
        w.state("Clear armor stand position");
        return false;
      }
      consume(w, Items.ARMOR_STAND, 1);
      completedStands.add(i);
      worked(w);
      dirty(level);
      return false;
    }
    return true;
  }

  public static void consume(Lumberton w, Item item, int amount) {
    for (int slot = 0; slot < w.cargo.getSlots() && amount > 0; slot++)
      if (w.cargo.getStackInSlot(slot).is(item))
        amount -= w.cargo.extractItem(slot, amount, false).getCount();
    if (amount != 0) throw new IllegalStateException("Construction stock changed during commit");
  }

  String hallObstruction(ServerLevel level, net.minecraft.server.level.ServerPlayer player) {
    var template = template(level);
    Map<BlockPos,BlockState> expected = new HashMap<>();
    for (var cell : template.cells) expected.put(template.world(anchor,front,cell.local()),
        cell.state().rotate(template.rotationFor(front)));
    var bounds = bounds(level);
    for (BlockPos pos : BlockPos.betweenClosed(BlockPos.containing(bounds.minX,bounds.minY,bounds.minZ),
        BlockPos.containing(bounds.maxX-1,bounds.maxY-1,bounds.maxZ-1))) {
      if (!level.mayInteract(player,pos) || WorldData.get(level).protectedAt(pos)) return "Protected area";
      BlockState actual = level.getBlockState(pos);
      if (actual.canBeReplaced() && actual.getFluidState().isEmpty()) continue;
      if (actual.getBlock() == Blocks.BEDROCK || actual.hasBlockEntity()) return "Hall obstructed at " + pos.toShortString();
      if (pos.getY() == anchor.getY()-1 && Construction.naturalObstacle(actual)) continue;
      BlockState desired = expected.get(pos);
      if (desired == null || !matchesExisting(actual,desired)) return "Hall obstructed at " + pos.toShortString();
    }
    return "";
  }

  Station constructionStation(ServerLevel level) {
    BlockPos pos = anchor;
    if (purpose == WorksitePurpose.PEDESTAL_HALL) {
      var network = WorldData.get(level).homes.get(home);
      if (network == null || !network.exists()) return null;
      pos = network.pos();
    }
    return level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof Station s && s.identity.equals(totem) ? s : null;
  }

  public boolean validate(Lumberton w, Station station) {
    ServerLevel l = (ServerLevel) w.level();
    if (station == null || constructionStation(l) != station)
      return fail("Worksite anchor changed");
    return approved || reserve(l);
  }

  private boolean fail(String text) {
    reason = text;
    return false;
  }

  private void dirty(ServerLevel l) {
    WorldData.get(l).setDirty();
  }

  public boolean claim(Lumberton w) {
    if (w.job() != WorkerJob.BUILDINGTON
        || !Objects.equals(owner, w.owner)
        || home != null && !Objects.equals(home, w.homeId)) return false;
    if (!assigned(w.getUUID())) {
      if (builder == null) builder = w.getUUID();
      else helpers.add(w.getUUID());
      generation++;
      dirty((ServerLevel) w.level());
    }
    return true;
  }

  public void release(UUID worker) {
    if (!assigned(worker)) return;
    helpers.remove(worker);
    if (worker.equals(builder)) {
      builder = helpers.stream().findFirst().orElse(null);
      helpers.remove(builder);
    }
    positions.remove(worker);
    supplies.release(worker);
    generation++;
  }

  public void repair(ServerLevel l) {
    if (approved && ready) RepairRequests.get(l).checkBuilding(l, this);
  }

  /** The former repair button reopened even intact finished buildings. */
  boolean recoverRepairCheck(ServerLevel l) {
    if (ready || !approved || !reason.equals("Repairing warehouse")) return false;
    var t = template(l);
    if (completedFrames.size() != t.frames.size() || completedStands.size() != t.stands.size()) return false;
    for (var cell : t.cells) {
      BlockPos pos = t.world(anchor, front, cell.local());
      if (pos.equals(anchor) || cell.state().isAir()) continue;
      if (!completed.contains(pos.asLong()) || !matchesCell(l, cell)) return false;
    }
    ready = true;
    PatientBed.housing(l,this,true);
    if (purpose == WorksitePurpose.HOUSE) Housing.reconcile(l);
    reason = purpose.label + " ready";
    dirty(l);
    return true;
  }

  public void tick(Lumberton w, Station s) {
    ServerLevel l = (ServerLevel) w.level();
    issue = new CompoundTag();
    if (paused
        && (reason.startsWith("Worksite block changed ")
            || reason.startsWith("Site changed at "))) paused = false;
    if (paused) {
      w.state("Construction suspended");
      return;
    }
    if (ready) return;
    if (approved) {
      var cells = template(l).cells;
      var cell = cells.get(Math.floorMod(verifyCursor++, cells.size()));
      BlockPos pos = template.world(anchor, front, cell.local());
      if (!pos.equals(anchor)
          && completed.contains(pos.asLong())
          && l.hasChunkAt(pos)
          && !matchesExisting(
              l.getBlockState(pos), cell.state().rotate(template.rotationFor(front)))) {
        completed.remove(pos.asLong());
        cursor = 0;
      }
    }
    if (!claim(w)) {
      w.running.idle("Waiting for Builder");
      return;
    }
    if (!approved) {
      if (w.tickCount % 20 != 0) {
        w.state(reason);
        return;
      }
      if (!validate(w, s)) {
        w.state(reason);
        return;
      }
    }
    if (order == null) {
      order = new ArrayList<>();
      // Only essential interior headroom is cleared. Eave air and surrounding terrain are
      // untouched.
      for (var cell : template(l).cells)
        if (cell.state().isAir()
            && (template(l).explicitAir
                || (cell.local().getY() > 0
                    && cell.local().getY() <= 2
                    && cell.local().getX() > 0
                    && cell.local().getX() < template.size.getX() - 1
                    && cell.local().getZ() > 0
                    && cell.local().getZ() < template.size.getZ() - 1))) order.add(cell);
      // No temporary access hole is needed when the worker stays outside. Such a hole
      // also incorrectly demanded demolition of an already-correct stone foundation.
      order.addAll(template(l).placements());
      if (bridge != null) cursor = 0;
    }
    if (!BuildingTerrain.prepare(this, w, s)) return;
    int fill = foundation.remaining(l);
    if (fill > 0 && w.mining.carried(Items.DIRT) > 0) {
      if (!Inventories.tool(WorkerJob.BUILDINGTON, w.activeTool())) {
        w.state("Needs Hammer");
        return;
      }
      foundation.fill(w, s);
      return;
    }
    if (cursor >= order.size()) cursor = 0;
    int visited = 0;
    boolean missing = fill > 0;
    Item nextMaterial = missing ? Items.DIRT : null;
    if (missing) reason = "Waiting for materials: Dirt";
    while (visited++ < order.size()) {
      cursor = Math.floorMod(cursor, order.size());
      var c = order.get(cursor);
      BlockPos p = template.world(anchor, front, c.local());
      if (!l.hasChunkAt(p)) {
        w.state("Waiting for worksite chunks");
        return;
      }
      BlockState target = c.state().rotate(template.rotationFor(front));
      BlockState now = l.getBlockState(p);
      if (template.terrain.containsKey(c.local())) {
        completed.add(p.asLong());
        cursor++;
        continue;
      }
      if (target.is(Blocks.GRASS_BLOCK) && !FarmPlan.soil(now))
        target = Blocks.DIRT.defaultBlockState();
      if (WorldData.get(l).protectedAt(p)) {
        blocked(
            w, p, "Construction protected", "Allow construction here or relocate this worksite.");
        return;
      }
      if (completed.contains(p.asLong())) {
        cursor++;
        continue;
      }
      // Air is not a required building block. Clear loose terrain for headroom, but
      // leave extra player workstations/containers alone instead of demanding tools
      // for demolition and preventing the remaining structure from being finished.
      if (target.isAir()
          && !Construction.soft(now)
          && !now.is(net.minecraft.tags.BlockTags.LOGS)
          && !now.is(net.minecraft.tags.BlockTags.LEAVES)
          && !removableChest(l, p)
          && !template(l).explicitAir) {
        cursor++;
        continue;
      }
      if (now.hasBlockEntity() && !matchesExisting(now, target) && !removableChest(l, p)) {
        missing = true;
        blocked(
            w,
            p,
            "Container or workstation occupies a required building cell",
            "Move this block and its contents. The builder will not destroy a valuable container.");
        cursor++;
        continue;
      }
      if (movingEquipment(l, p) || matchesExisting(now, target)) {
        if (!target.isAir()) completed.add(p.asLong());
        cursor++;
        dirty(l);
        continue;
      }
      ItemStack cost = BuildingTemplate.cost(target);
      Item shortage = !cost.isEmpty() && w.mining.carried(cost.getItem()) < cost.getCount()
          ? cost.getItem() : null;
      Item extra = BuildingTemplate.extraCost(target);
      if (shortage == null && extra != null && w.mining.carried(extra) == 0) shortage = extra;
      if (shortage != null) {
        if (nextMaterial == null) {
          nextMaterial = shortage;
          reason = "Waiting for materials: " + shortage.getDescription().getString();
        }
        missing = true;
        // Every earlier bridge tread is part of the route to later work. Skipping
        // an unavailable stair can strand the builder on an incomplete approach.
        if (bridge != null) break;
        cursor++;
        continue;
      }
      if (!now.isAir() && now.getDestroySpeed(l, p) < 0) {
        w.getNavigation().stop();
        ((WorkerMoveControl) w.getMoveControl()).stop();
        blocked(
            w,
            p,
            "Unbreakable " + now.getBlock().getName().getString() + " at " + p.toShortString(),
            "Relocate the worksite or remove this obstruction manually if permitted.");
        return;
      }
      // Replacing temporary ground beneath a paid door would break it.
      if (target.getBlock() instanceof DoorBlock
          && target.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER
          && !p.below().equals(anchor)
          && structure(l, p.below())
          && !completed.contains(p.below().asLong())) {
        cursor++;
        continue;
      }
      if (target.getBlock() instanceof DoorBlock
          && target.getValue(DoorBlock.HALF) == DoubleBlockHalf.UPPER) {
        // The lower half pays for the complete door. A partial kit must wait for it;
        // an existing paid lower half can have its missing upper half repaired.
        BlockState lower = target.setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER);
        if (!matchesExisting(l.getBlockState(p.below()), lower)) {
          cursor++;
          continue;
        }
      }
      if (target.getBlock() instanceof GuardDoor
          && target.getValue(GuardDoor.PART) != 0
          && !(l.getBlockState(GuardDoor.root(p, target)).getBlock() instanceof GuardDoor)) {
        cursor++;
        continue;
      }
      // A bed item pays for both halves at the foot. Only repair a head on its own
      // when its matching foot already exists, otherwise keep scanning for a working load.
      if (target.getBlock() instanceof BedBlock && target.getValue(BedBlock.PART) == BedPart.HEAD) {
        BlockPos foot = p.relative(target.getValue(BedBlock.FACING).getOpposite());
        BlockState expectedFoot = target.setValue(BedBlock.PART, BedPart.FOOT);
        if (!l.hasChunkAt(foot) || !matchesExisting(l.getBlockState(foot), expectedFoot)) {
          cursor++;
          continue;
        }
      }
      if (!target.canSurvive(l, p)) {
        cursor++;
        continue;
      }
      // Construction targets need not be walkable. In particular an empty foundation cell
      // must be filled from the perimeter, without finding a route into the hole or roof.
      if (!outsideStance(w, p)) return;
      if (!actionReady(w)) return;
      if (!assigned(w.getUUID()) || !validate(w, s)) return;
      if (WorldData.get(l).protectedAt(p)) {
        w.state("Worksite protected");
        return;
      }
      if (!now.getFluidState().isEmpty() && !target.is(Blocks.WATER)
          && !(bridge != null && bridge.replacesWater(p, now))) {
        blocked(
            w,
            p,
            "Fluid occupies a building cell",
            "Remove this fluid manually before construction continues.");
        return;
      }
      if (!now.isAir() && now.getFluidState().isEmpty()) {
        if(bridge!=null&&!PathRules.replacement(now)&&!PathRules.small(now)) {
          blocked(w,p,"Bridge plan obstructed","Remove the changed block or cancel this project.");return;
        }
        clearObstacle(w, p, now);
        return;
      }
      if (target.isAir()) continue;
      if (!Inventories.tool(WorkerJob.BUILDINGTON, w.activeTool())) {
        w.state("Needs Hammer");
        return;
      }
      if (target.getBlock() instanceof DoorBlock
          && target.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
        BlockPos upperPos = p.above();
        if (WorldData.get(l).protectedAt(upperPos)) {
          w.state("Worksite door placement protected");
          return;
        }
        BlockState above = l.getBlockState(upperPos);
        BlockState upper = target.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
        if (!above.isAir() && above.getFluidState().isEmpty() && !matchesExisting(above, upper)) {
          clearObstacle(w, upperPos, above);
          return;
        }
      }
      ItemStackHandler fluidAfter = null;
      if (target.is(Blocks.WATER) || target.is(Blocks.WATER_CAULDRON)) {
        // Masonry must be complete before releasing real source water.
        if (target.is(Blocks.WATER) && template(l).cells.stream()
            .anyMatch(
                cell ->
                    !cell.state().isAir()
                        && !cell.state().is(Blocks.WATER)
                        && !cell.state().is(Automatons.TOTEM.get())
                        && !matchesCell(l, cell))) {
          cursor++;
          continue;
        }
        int bucket = -1;
        for (int i = 0; i < w.cargo.getSlots(); i++)
          if (w.cargo.getStackInSlot(i).is(Items.WATER_BUCKET)) {
            bucket = i;
            break;
          }
        if (bucket >= 0)
          fluidAfter = LuminaService.exchanged(w.cargo, bucket, new ItemStack(Items.BUCKET));
        if (fluidAfter == null) {
          blocked(
              w,
              p,
              "No cargo space for returned bucket",
              "Free one cargo slot or space for an empty bucket. The water bucket is retained until"
                  + " its empty container fits.");
          return;
        }
      }
      boolean placed =
          target.getBlock() instanceof GuardDoor
              ? GuardDoor.build(w, GuardDoor.root(p, target), target.setValue(GuardDoor.PART, 0))
              : MiningRules.place(w, p, target);
      if (!placed) {
        w.state("Waiting for safe placement");
        return;
      }
      if (target.getBlock() instanceof DoorBlock
          && target.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
        BlockState upper = target.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
        if (!MiningRules.place(w, p.above(), upper)) {
          l.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
          w.state("Worksite door placement protected");
          return;
        }
        completed.add(p.above().asLong());
      }
      if (extra != null && extra != Items.WATER_BUCKET) consume(w, extra, 1);
      if (fluidAfter != null) w.cargo.deserializeNBT(fluidAfter.serializeNBT());
      int left = target.is(Blocks.WATER) ? 0 : cost.getCount();
      for (int i = 0; i < w.cargo.getSlots() && left > 0; i++)
        if (w.cargo.getStackInSlot(i).is(cost.getItem()))
          left -= w.cargo.extractItem(i, left, false).getCount();
      completed.add(p.asLong());
      w.wear(1);
      worked(w);
      cursor++;
      w.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
      w.building.lookAt(p);
      dirty(l);
      return;
    }
    if (missing) {
      // Use the materials already carried before interrupting construction for stock.
      if (issue.isEmpty()
          && nextMaterial != null
          && restock(w, s, nextMaterial, Math.min(64, remaining(l).getOrDefault(nextMaterial, 1))))
        return;
      w.getNavigation().stop();
      ((WorkerMoveControl) w.getMoveControl()).stop();
      w.state(issue.isEmpty() ? reason : issue.getString("Reason"));
      if (!issue.isEmpty()) w.workIssue = issue.copy();
      w.alerts = 16;
      return;
    }
    boolean incomplete =
        template(l).cells.stream()
            .anyMatch(
                c -> {
                  BlockPos p = template.world(anchor, front, c.local());
                  if (p.equals(anchor) || c.state().isAir()) return false;
                  if (!l.hasChunkAt(p)) return true;
                  if (matchesCell(l, c)) return false;
                  completed.remove(p.asLong());
                  return true;
                });
    if (incomplete) {
      cursor = 0;
      dirty(l);
      return;
    }
    if (!foundation.complete(l)) {
      w.state("Waiting for foundation chunks");
      return;
    }
    for (BlockPos chest : chests(l)) {
      BlockState state = l.getBlockState(chest);
      if (!state.is(Blocks.CHEST)
          || ChestBlock.getContainer((ChestBlock) Blocks.CHEST, state, l, chest, false) == null) {
        blocked(
            w,
            chest.above(),
            "Worksite chest lid blocked",
            "Clear the space above the chest so construction can finish.");
        return;
      }
    }
    if (!finishFrames(w, s)) return;
    if (!finishStands(w, s)) return;
    if (!new SiteLayout(this, l).waterValid()) {
      w.state("Fishing water has changed — restore source water");
      return;
    }
    ready = true;
    PatientBed.housing(l,this,true);
    if (purpose == WorksitePurpose.HOUSE) Housing.reconcile(l);
    reason = purpose.label + " ready";
    if (purpose == WorksitePurpose.QUARRY) QuarryElevator.initialize(s);
    TownAdvancements.construction(w, this);
    if (supplies.chest == null) release(w.getUUID());
    if (purpose == WorksitePurpose.MINE && (s.mine == null || s.mine.entrance == null)) {
      if (s.mine == null) s.mine = new MinePlan();
      s.mine.entrance = at(l, 3, 1, 3);
      s.mine.forward = front;
      s.mine.rustic = true;
      s.mine.openAccess = true;
      s.mine.entranceComplete = true;
      s.mine.stage = MinePlan.Stage.SHAFT;
      s.mine.strip = new StripMine();
      s.mine.shaftDepth = s.mine.strip.depth();
      s.mine.edgeQuarry = false;
      s.mine.reason = "Preparing shaft";
      WorldData.get(l).mines.put(s.mine.id, s.mine);
    }
    dirty(l);
    s.refreshStorage();
    s.changed();
    WorksiteCleanup.finishBridge(l, this);
  }

  boolean removableChest(ServerLevel level, BlockPos pos) {
    return level.getBlockEntity(pos)
            instanceof net.minecraft.world.level.block.entity.ChestBlockEntity
        && clearingArea(level).intersects(new AABB(pos))
        && !Objects.equals(supplies.chest, pos)
        && !ConstructionSupply.reserved(level, pos)
        && !preserveDuringClearing(level, pos);
  }

  void clearObstacle(Lumberton w, BlockPos p, BlockState now) {
    ServerLevel l = (ServerLevel) w.level();
    if (preserveDuringClearing(l, p)) return;
    if (trees.intercept(w, p, now)) return;
    boolean chestCleanup = removableChest(l, p);
    if (now.hasBlockEntity() && !chestCleanup) {
      blocked(
          w,
          p,
          "Container or workstation blocks construction",
          "Move this block and its contents before continuing.");
      return;
    }
    if (!workAllowed(l, p)) {
      blocked(w, p, "Worksite protected", "Allow building actions here or move the worksite.");
      return;
    }
    if (now.getDestroySpeed(l, p) < 0) {
      blocked(
          w,
          p,
          "Unbreakable " + now.getBlock().getName().getString(),
          "Remove this obstruction manually if permitted, or relocate the worksite.");
      return;
    }
    var drops =
        !chestCleanup
                && (!now.requiresCorrectToolForDrops() || w.activeTool().isCorrectToolForDrops(now))
            ? Block.getDrops(now, l, p, l.getBlockEntity(p), w, w.activeTool())
            : List.<ItemStack>of();
    if (!chestCleanup && !Inventories.fits(w.cargo, drops)) {
      supplies.unloadClearing(w, p, drops);
      return;
    }
    if (MiningRules.breakPermission(w, p, now) < 0) {
      blocked(
          w,
          p,
          "Block removal denied",
          "Check claim or protection permissions at this coordinate.");
      return;
    }
    // Vanilla destruction runs the chest's removal hook and spills its own inventory, including
    // only the broken half of a double chest. Never extract, erase or duplicate its contents.
    boolean removed =
        chestCleanup
            ? l.destroyBlock(p, true, w)
            : l.setBlock(p, Blocks.AIR.defaultBlockState(), 3);
    if (!removed) {
      w.state("Worksite protected");
      return;
    }
    // Chest loot was already dropped by vanilla; ordinary clearing loot goes into cargo.
    for (var drop : chestCleanup ? List.<ItemStack>of() : drops) {
      ItemStack rest = Inventories.insert(w.cargo, drop, false);
      if (!rest.isEmpty()) Block.popResource(l, p, rest);
    }
    if (!Construction.soft(now)) w.wear(1);
    w.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
    worked(w);
    if (!chestCleanup) l.levelEvent(2001, p, Block.getId(now));
    original.put(p.asLong(), Blocks.AIR.defaultBlockState());
    dirty(l);
  }

  void worked(Lumberton worker) {
    position(worker).nextBuildAction = worker.level().getGameTime() + worker.speed.duration(4);
  }

  boolean actionReady(Lumberton worker) {
    return worker.level().getGameTime() >= position(worker).nextBuildAction;
  }

  boolean movingEquipment(ServerLevel level, BlockPos pos) {
    return purpose == WorksitePurpose.QUARRY
        && elevatorId != null
        && (new QuarryElevatorLayout(this, level).floor.contains(pos)
            || !elevatorUpgrade && new QuarryElevatorLayout(this, level).gates.contains(pos));
  }

  boolean matchesCell(ServerLevel level, BuildingTemplate.Cell cell) {
    BlockPos p = template(level).world(anchor, front, cell.local());
    if (!level.hasChunkAt(p)) return false;
    if (movingEquipment(level, p)) return true;
    var role = template.terrain.get(cell.local());
    return role == null
        ? matchesExisting(level.getBlockState(p), cell.state().rotate(template.rotationFor(front)))
        : BuildingTerrain.finished(level.getBlockState(p), role);
  }

  boolean workAllowed(ServerLevel level, BlockPos pos) {
    WorldData data = WorldData.get(level);
    UUID ownMine = null;
    if (elevatorUpgrade
        && new QuarryElevatorLayout(this, level).column(pos)
        && level.getBlockEntity(anchor) instanceof Station station
        && station.mine != null) ownMine = station.mine.id;
    return !data.protectedAt(pos)
        && !data.mineProtected(pos, ownMine)
        && !data.farmProtected(pos)
        && data.buildings.values().stream()
            .noneMatch(other -> other != this && other.approved && other.contains(level, pos));
  }

  boolean approachWork(Lumberton w, BlockPos pos, String activity) {
    if (!outsideStance(w, pos)) return false;
    w.state(activity);
    return true;
  }

  /** Clearing, terrain, blocks and decorations all share the same chest-side work position. */
  boolean clearingStance(Lumberton worker, BlockPos target) {
    return approachWork(worker, target, "Clearing construction site from ground level");
  }

  BlockPos workCenter(ServerLevel level) {
    // A fully reused building can finish without buying a temporary chest.
    return supplies.chest != null
        ? supplies.chest
        : BuildingEntrances.settlement(this, level).outside();
  }

  boolean withinWorkRadius(Vec3 position, ServerLevel level) {
    return position.distanceToSqr(Vec3.atBottomCenterOf(workCenter(level))) <= 16;
  }

  private boolean safeStance(Lumberton w, BlockPos feet) {
    ServerLevel l = (ServerLevel) w.level();
    AABB box =
        w.getDimensions(net.minecraft.world.entity.Pose.STANDING)
            .makeBoundingBox(Vec3.atBottomCenterOf(feet));
    AABB site = bounds(l);
    boolean outside =
        box.maxX <= site.minX
            || box.minX >= site.maxX
            || box.maxZ <= site.minZ
            || box.minZ >= site.maxZ;
    return outside
        && !QuarryAccess.forbidden(w, box)
        && withinWorkRadius(Vec3.atBottomCenterOf(feet), l)
        && l.hasChunkAt(feet)
        && l.hasChunkAt(feet.above())
        && MiningRules.supported(l, feet)
        && l.noCollision(w, box);
  }

  /** Keep one safe spot within four blocks of the supply chest, regardless of target cell. */
  private boolean outsideStance(Lumberton w, BlockPos target) {
    if(bridge!=null)return bridge.approach(w,target);
    ServerLevel l = (ServerLevel) w.level();
    WorkPosition work = position(w);
    AABB site = bounds(l);
    if (supplies.chest == null && !remaining(l).isEmpty()) {
      w.getNavigation().stop();
      w.state("Waiting for construction chest");
      return false;
    }
    if (safeStance(w, w.blockPosition())
        && withinWorkRadius(w.position(), l)
        && w.onGround()
        && !w.getBoundingBox().intersects(site)) {
      w.building.access.reset();
      w.getNavigation().stop();
      ((WorkerMoveControl) w.getMoveControl()).stop();
      work.buildingStance = w.blockPosition();
      w.building.lookAt(target);
      w.state("Building beside construction chest");
      return true;
    }
    if (w.building.access.active() && w.building.access.advance(this)) return false;
    if (!w.getBoundingBox().intersects(site)) w.building.perimeterRoute(site);
    if (work.buildingStance != null && !safeStance(w, work.buildingStance)) {
      work.buildingStance = null;
      work.nextStanceSearch = 0;
      w.getNavigation().stop();
    }
    if (work.buildingStance != null) {
      Vec3 center = Vec3.atBottomCenterOf(work.buildingStance);
      if (work.stanceProgress == null || w.position().distanceToSqr(work.stanceProgress) > .25) {
        work.stanceProgress = w.position();
        work.stanceProgressAt = l.getGameTime();
      } else if (l.getGameTime() - work.stanceProgressAt >= 100) {
        work.buildingStance = null;
        work.stanceProgress = null;
        w.resetWorkPath();
      }
      if (work.buildingStance != null
          && w.getNavigation().isDone()
          && w.position().distanceToSqr(center) < 2.25) {
        w.getMoveControl().setWantedPosition(center.x, center.y, center.z, 1);
        w.state("Approaching construction chest");
        return false;
      }
      if (!w.getNavigation().isDone()) {
        w.state("Approaching construction chest");
        return false;
      }
    }
    if (l.getGameTime() < work.nextStanceSearch || !WorldEvents.pathBudget()) return false;
    work.nextStanceSearch = l.getGameTime() + 40;
    Set<BlockPos> options = new HashSet<>();
    BlockPos center = workCenter(l);
    for (BlockPos feet : BlockPos.betweenClosed(center.offset(-4, -3, -4), center.offset(4, 3, 4)))
      if (safeStance(w, feet)) options.add(feet.immutable());
    var path = options.isEmpty() ? null : w.getNavigation().createPath(options, 0);
    // Once beside the chest, a detour must not take the worker around the house again.
    boolean local = withinWorkRadius(w.position(), l);
    if (path != null && local)
      for (int i = 0; i < path.getNodeCount(); i++)
        if (!withinWorkRadius(Vec3.atBottomCenterOf(path.getNode(i).asBlockPos()), l)) {
          path = null;
          break;
        }
    if (path != null && path.canReach()) {
      work.buildingStance = path.getTarget();
      work.stanceProgress = w.position();
      work.stanceProgressAt = l.getGameTime();
      w.getNavigation().moveTo(path, 1);
      w.state("Approaching construction chest");
      return false;
    }
    work.buildingStance = null;
    if (!options.isEmpty() && w.distanceToSqr(Vec3.atBottomCenterOf(center)) > 32 * 32)
      w.travelTo(center, "Travelling to construction chest", "Approaching construction chest");
    else {
      w.getNavigation().stop();
      blocked(
          w,
          center,
          "No safe working spot near construction chest",
          "Provide solid ground and two blocks of headroom within four blocks of the construction"
              + " chest, outside the building footprint.");
    }
    return false;
  }

  public static void count(IItemHandler h, Map<Item, Integer> counts) {
    for (int i = 0; i < h.getSlots(); i++) {
      ItemStack stack = h.getStackInSlot(i);
      if (!stack.isEmpty()) counts.merge(stack.getItem(), stack.getCount(), Integer::sum);
    }
  }

  public static void countConstructionSupply(IItemHandler h, Map<Item, Integer> counts) {
    for (int i = 0; i < h.getSlots(); i++) {
      ItemStack stack = h.getStackInSlot(i);
      if (!stack.isEmpty()) counts.merge(stack.getItem(), stack.getCount(), Integer::sum);
    }
  }

  boolean restock(Lumberton w, Station s, Item item, int target) {
    if (supplies.chest != null) return supplies.refill(w, item);
    for (Station supply : w.station() == s ? List.of(s) : List.of(w.station(), s))
      for (BlockPos p : supply.chests) {
        var h = Storage.handler((ServerLevel) w.level(), p, supply);
        if (h == null) continue;
        for (int i = 0; i < h.getSlots(); i++)
          if (h.getStackInSlot(i).is(item)) {
            if (!Storage.accepts(w.cargo, h.getStackInSlot(i)) || !w.canReach(p)) continue;
            if (w.travelTo(
                p, "Collecting construction materials", "Collecting construction materials")) {
              var load = ConstructionLoad.forWorker(this, w, h, false, item);
              ConstructionLoad.collect(w, h, load, item);
            }
            return true;
          }
      }
    return false;
  }

  public static int move(IItemHandler from, int slot, IItemHandler to, int maximum) {
    if (maximum <= 0) return 0;
    ItemStack preview = from.extractItem(slot, maximum, true);
    int amount = preview.getCount() - ItemHandlerHelper.insertItem(to, preview, true).getCount();
    if (amount <= 0) return 0;
    ItemStack actual = from.extractItem(slot, amount, false);
    int extracted = actual.getCount();
    ItemStack rest = ItemHandlerHelper.insertItem(to, actual, false);
    if (!rest.isEmpty()) {
      ItemStack refused = from.insertItem(slot, rest, false);
      if (!refused.isEmpty())
        throw new IllegalStateException("Inventory violated simulated transfer");
    }
    return extracted - rest.getCount();
  }

  public CompoundTag save() {
    CompoundTag n = new CompoundTag();
    if (home != null) n.putUUID("Home", home);
    n.putUUID("Project", id);
    n.put("ConstructionSupply", supplies.save());
    foundation.save(n);
    n.put("TreeCleanup", trees.save());
    n.putInt("Purpose", purpose.ordinal());
    if (!customName.isBlank()) n.putString("BuildingName", customName);
    if (purpose == WorksitePurpose.HOUSE) {
      n.putInt("HouseDesign", houseDesign.ordinal());
      for (int i = 0; i < residents.length; i++)
        if (residents[i] != null) n.putUUID("Resident" + i, residents[i]);
    }
    if(bridge!=null)n.put("Bridge",bridge.save());
    n.putLong("Created", created);
    n.putLong("Generation", generation);
    if (builder != null) n.putUUID("Builder", builder);
    ListTag team = new ListTag();
    for (UUID helper : helpers) team.add(NbtUtils.createUUID(helper));
    n.put("Builders", team);
    n.putIntArray("Frames", completedFrames.stream().mapToInt(Integer::intValue).toArray());
    n.putIntArray("Stands", completedStands.stream().mapToInt(Integer::intValue).toArray());
    n.putUUID("Owner", owner);
    n.putUUID("Totem", totem);
    n.putLong("Anchor", anchor.asLong());
    n.putInt("Front", front.get2DDataValue());
    n.putBoolean("Approved", approved);
    n.putBoolean("Ready", ready);
    n.putBoolean("ElevatorUpgrade0170", elevatorUpgrade);
    n.putBoolean("Paused", paused);
    n.putInt("Cursor", cursor);
    n.putInt("BlueprintVersion", blueprintVersion);
    if (elevatorId != null) n.putUUID("Elevator", elevatorId);
    n.putBoolean("SiteCleared", siteCleared);
    n.putLongArray("StagingChests", stagingChests.stream().mapToLong(Long::longValue).toArray());
    n.putString("Reason", reason);
    n.putLongArray("Completed", completed.stream().mapToLong(Long::longValue).toArray());
    ListTag before = new ListTag();
    original.forEach(
        (pos, state) -> {
          CompoundTag b = new CompoundTag();
          b.putLong("Pos", pos);
          b.put("State", NbtUtils.writeBlockState(state));
          before.add(b);
        });
    n.put("Original", before);
    return n;
  }

  public static BuildingProject load(CompoundTag n) {
    BuildingProject p = new BuildingProject();
    p.customName = n.getString("BuildingName");
    for (int index : n.getIntArray("Stands")) p.completedStands.add(index);
    p.supplies.load(n.getCompound("ConstructionSupply"));
    p.foundation.load(n);
    p.trees.load(n.getCompound("TreeCleanup"));
    p.home = n.hasUUID("Home") ? n.getUUID("Home") : null;
    p.id = n.hasUUID("Project") ? n.getUUID("Project") : UUID.randomUUID();
    p.purpose =
        n.contains("Purpose") ? WorksitePurpose.of(n.getInt("Purpose")) : WorksitePurpose.WAREHOUSE;
    p.created = n.getLong("Created");
    if (p.purpose == WorksitePurpose.HOUSE) {
      p.houseDesign = HouseDesign.of(n.getInt("HouseDesign"));
      for (int i = 0; i < p.residents.length; i++)
        if (n.hasUUID("Resident" + i)) p.residents[i] = n.getUUID("Resident" + i);
    }
    p.generation = n.getLong("Generation");
    p.builder = n.hasUUID("Builder") ? n.getUUID("Builder") : null;
    for (Tag helper : n.getList("Builders", Tag.TAG_INT_ARRAY))
      p.helpers.add(NbtUtils.loadUUID(helper));
    for (int frame : n.getIntArray("Frames")) p.completedFrames.add(frame);
    p.owner = n.getUUID("Owner");
    p.totem = n.getUUID("Totem");
    p.anchor = BlockPos.of(n.getLong("Anchor"));
    if(n.contains("Bridge"))p.bridge=BridgePlan.load(n.getCompound("Bridge"));
    p.front = Direction.from2DDataValue(n.getInt("Front"));
    p.approved = n.getBoolean("Approved");
    p.ready = n.getBoolean("Ready");
    p.elevatorUpgrade = n.getBoolean("ElevatorUpgrade0170");
    p.paused = n.getBoolean("Paused");
    p.cursor = n.getInt("Cursor");
    p.siteCleared = n.getBoolean("SiteCleared");
    if (n.hasUUID("Elevator")) p.elevatorId = n.getUUID("Elevator");
    p.blueprintVersion = n.contains("BlueprintVersion") ? n.getInt("BlueprintVersion") : 1;
    if (!p.approved && n.getLongArray("Completed").length == 0)
      p.blueprintVersion = Math.max(3, p.blueprintVersion);
    for (long at : n.getLongArray("StagingChests")) p.stagingChests.add(at);
    p.reason = n.getString("Reason");
    for (long at : n.getLongArray("Completed")) p.completed.add(at);
    for (Tag t : n.getList("Original", 10)) {
      CompoundTag b = (CompoundTag) t;
      p.original.put(
          b.getLong("Pos"),
          NbtUtils.readBlockState(
              net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup(),
              b.getCompound("State")));
    }
    return p;
  }
}
