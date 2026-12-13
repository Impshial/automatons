package dev.automatons;

import dev.luminancy.SourceReserves;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_worksites")
@PrefixGameTestTemplate(false)
public final class WorksiteGameTests {
  private static void placeWarehouseChests(ServerLevel level, Station station) {
    var project = station.project();
    var template = project.template(level);
    for (var cell : template.cells)
      if (cell.state().is(Blocks.CHEST)) {
        BlockPos pos = template.world(project.anchor, project.front, cell.local());
        level.setBlock(pos, cell.state().rotate(template.rotationFor(project.front)), 3);
        project.completed.add(pos.asLong());
      }
  }

  @GameTest(template = "empty", timeoutTicks = 2600)
  public static void whole_tree_preflight_preserves_structural_wood_then_resumes_after_reload(
      GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    var level = h.getLevel();
    BuildingProject initial = r.site.project();
    var box = initial.bounds(level);
    BlockPos root = new BlockPos((int) box.minX + 2, initial.anchor.getY(), (int) box.minZ + 2);
    List<BlockPos> tree = new ArrayList<>();
    for (int y = 0; y < 19; y++) {
      BlockPos at = root.above(y);
      level.setBlock(at, Blocks.OAK_LOG.defaultBlockState(), 2);
      tree.add(at);
    }
    for (int x = -2; x <= 2; x++)
      for (int z = -2; z <= 2; z++)
        if (x != 0 || z != 0) {
          BlockPos at = root.offset(x, 18, z);
          level.setBlock(
              at, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1), 2);
          tree.add(at);
        }
    Lumberton worker = worker(h, r, WorkerJob.BUILDINGTON, new BlockPos(21, 1, 15));
    worker.setNoAi(true);
    worker.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get()));
    worker.activateTool(0);
    initial.claim(worker);
    BlockPos protectedLog = root.above(17);
    SourceReserves.get(level).setPlacedLog(protectedLog.asLong(), true);
    initial.trees.intercept(worker, root, level.getBlockState(root));
    h.assertTrue(
        !initial.trees.active() && tree.stream().noneMatch(p -> level.getBlockState(p).isAir()),
        "Preflight made a partial cut");
    h.assertTrue(
        worker.workIssue.getLong("Position") == protectedLog.asLong(),
        "Wrong structural-wood blocker coordinate: " + worker.workIssue);
    SourceReserves.get(level).setPlacedLog(protectedLog.asLong(), false);
    var chest = materialsChest(h, initial, r.site.getBlockPos().east(6));
    chest.setItem(0, new ItemStack(Items.OAK_PLANKS, 64));
    initial.supplies.stocked = true;
    worker.setNoAi(false);
    boolean[] reloaded = {false};
    h.onEachTick(
        () -> {
          BuildingProject project = r.site.project();
          long gone = tree.stream().filter(p -> level.getBlockState(p).isAir()).count();
          if (gone > 0 && !reloaded[0]) {
            h.assertTrue(project.trees.active(), "No persistent whole-tree journal");
            BuildingProject restored = BuildingProject.load(project.save());
            WorldData.get(level).buildings.put(r.site.identity, restored);
            reloaded[0] = true;
          }
          if (gone < tree.size()) {
            h.assertTrue(
                project.completed.isEmpty(), "Construction started before whole tree finished");
            return;
          }
          h.assertTrue(reloaded[0], "Reload fixture never interrupted a cut");
          h.assertTrue(
              worker.forestryAccess.save().getList("Blocks", 10).isEmpty(),
              "Builder placed climbing blocks");
          worker.setNoAi(true);
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 100)
  public static void perimeter_rejects_hillside_overlap_and_covers_render_bounds(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, true);
    var original = r.site.project();
    BuildingProject raised = new BuildingProject();
    raised.anchor = original.anchor.above(30);
    raised.purpose = original.purpose;
    raised.front = original.front;
    raised.owner = original.owner;
    h.assertTrue(
        !raised.reserve(h.getLevel()) && raised.reason.contains("Reserved"),
        "Buildings with different floor heights overlap in plan view");
    var area = original.bounds(h.getLevel());
    r.site.buildOutlineMin = new BlockPos((int) area.minX, original.anchor.getY(), (int) area.minZ);
    r.site.buildOutlineMax = new BlockPos((int) area.maxX, original.anchor.getY(), (int) area.maxZ);
    var rendered = r.site.getRenderBoundingBox();
    h.assertTrue(
        rendered.contains(area.minX - .12, original.anchor.getY() + .07, area.minZ - .12)
            && rendered.contains(area.maxX + .12, original.anchor.getY() + .07, area.maxZ + .12),
        "Frustum bounds exclude yellow perimeter corners");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 2200)
  public static void builder_clears_sixteen_high_from_ground_without_climbing_blocks(
      GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    var project = r.site.project();
    var area = project.bounds(h.getLevel());
    BlockPos high =
        new BlockPos((int) area.minX + 2, project.anchor.getY() + 15, (int) area.minZ + 2);
    h.getLevel()
        .setBlock(high, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1), 2);
    h.getLevel().setBlock(high.above(), Blocks.GLASS.defaultBlockState(), 2);
    var w = worker(h, r, WorkerJob.BUILDINGTON, new BlockPos(21, 1, 15));
    w.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get()));
    var chest = materialsChest(h, project, r.site.getBlockPos().east(6));
    chest.setItem(0, new ItemStack(Items.SPRUCE_PLANKS, 64));
    project.supplies.stocked = true;
    double[] peak = {w.getY()};
    boolean[] climbed = {false};
    h.onEachTick(
        () -> {
          if (h.getTick() % 200 == 0)
            System.out.println(
                "HIGH_CLEAR "
                    + h.getTick()
                    + " "
                    + w.status()
                    + " "
                    + w.position()
                    + " "
                    + w.forestryAccess.save()
                    + " "
                    + w.workIssue);
          peak[0] = Math.max(peak[0], w.getY());
          climbed[0] |= w.forestryAccess.active();
          if (!h.getLevel().getBlockState(high).isAir()) {
            h.assertTrue(
                project.completed.isEmpty(),
                "Construction started before high obstruction was cleared");
            return;
          }
          if (w.forestryAccess.active()) return;
          h.assertTrue(
              !climbed[0] && peak[0] < project.anchor.getY() + 2,
              "Builder climbed instead of clearing leaves from ground level");
          h.assertTrue(
              h.getLevel().getBlockState(high.above()).is(Blocks.GLASS),
              "Clearing exceeded the requested sixteen-block height");
          h.assertTrue(w.mining.carried(Items.DIRT) == 0, "Builder fabricated climbing blocks");
          w.setNoAi(true);
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 100)
  public static void quarry_requires_pickaxe_and_explains_missing_or_broken_tool(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.QUARRY, true);
    var w = worker(h, r, WorkerJob.QUARRYTON, new BlockPos(24, 1, 20));
    w.setNoAi(true);
    for (int i = 0; i < 3; i++) w.tools.setStackInSlot(i, new ItemStack(Items.IRON_SHOVEL));
    h.assertTrue(w.mining.needsTool(), "Shovels incorrectly satisfy the required starting pickaxe");
    h.assertTrue(
        !w.mining.acceptsNeededTool(new ItemStack(Items.DIAMOND_SHOVEL)),
        "Another shovel replaces the required pickaxe");
    h.assertTrue(
        w.mining.replacementSlot(new ItemStack(Items.IRON_PICKAXE)) >= 0,
        "Full shovel slots prevent replacing one with a pickaxe");
    w.mining.tick(r.site);
    h.assertTrue(
        w.status().contains("Pickaxe") && w.workIssue.getString("Action").contains("shovel"),
        "Missing pickaxe diagnosis is vague");
    h.assertTrue(
        w.workIssue.getString("Coordinates").contains("Not selected"),
        "Invented a mining target before choosing one");
    ItemStack pick = new ItemStack(Items.IRON_PICKAXE);
    w.tools.setStackInSlot(0, pick);
    h.assertTrue(!w.mining.needsTool(), "Usable pickaxe did not release the tool requirement");
    pick.setDamageValue(pick.getMaxDamage());
    h.assertTrue(w.mining.needsTool(), "Broken pickaxe did not request replacement");
    h.assertTrue(
        MiningRules.requiredTool(Blocks.DIAMOND_ORE.defaultBlockState()).contains("Iron Pickaxe"),
        "Wrong ore harvest tier explanation");
    h.assertTrue(
        MiningRules.requiredTool(Blocks.OBSIDIAN.defaultBlockState()).contains("Diamond Pickaxe"),
        "Wrong obsidian harvest tier explanation");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 900)
  public static void recalled_quarry_workers_leave_lower_hillside_and_stay_home(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.QUARRY, true);
    MinePlan mine = new MinePlan();
    mine.entrance = h.absolutePos(new BlockPos(12, 5, 4));
    mine.stage = MinePlan.Stage.READY;
    mine.shaftDepth = 1;
    mine.quarry = new QuarryPlan();
    mine.quarry.minimum = h.absolutePos(new BlockPos(5, 0, 5));
    mine.quarry.maximum = h.absolutePos(new BlockPos(19, 0, 19));
    mine.quarry.topY = mine.entrance.getY() - 1;
    mine.quarry.bottomY = h.getLevel().getMinBuildHeight();
    r.site.mine = mine;
    WorldData.get(h.getLevel()).mines.put(mine.id, mine);
    List<Lumberton> workers = new ArrayList<>();
    for (int x : new int[] {3, 6}) {
      var w = worker(h, r, WorkerJob.QUARRYTON, new BlockPos(x, 1, 25));
      CompoundTag saved = new CompoundTag();
      saved.put("Access", mine.save());
      w.mining.load(saved);
      h.assertTrue(
          !w.mining.returnToSurface(),
          "Surface hillside incorrectly sends worker back to quarry shaft");
      workers.add(w);
    }
    WorldData.get(h.getLevel())
        .setHome(r.home.identity, r.home.owner, r.home.getBlockPos(), true, true);
    long[] arrived = {-1};
    h.onEachTick(
        () -> {
          boolean home =
              workers.stream()
                  .allMatch(w -> w.status().equals("Recalled") && w.inReach(r.home.getBlockPos()));
          if (arrived[0] < 0 && home) arrived[0] = h.getTick();
          if (arrived[0] >= 0) {
            h.assertTrue(home, "Recalled worker left the pedestal again");
            if (h.getTick() - arrived[0] >= 80) {
              workers.forEach(w -> w.setNoAi(true));
              h.succeed();
            }
          }
        });
  }

  @GameTest(template = "empty", timeoutTicks = 100)
  public static void rejected_totem_exposes_exact_protected_and_reserved_regions(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, true);
    BuildingProject existing = r.site.project();
    WorldData data = WorldData.get(h.getLevel());
    data.buildings.remove(r.site.identity);
    long chunk = new net.minecraft.world.level.ChunkPos(r.site.getBlockPos()).toLong();
    data.protection.put(chunk, r.home.owner);
    h.assertTrue(!r.site.configure(WorksitePurpose.BUILDER), "Protected chunk accepted a building");
    h.assertTrue(
        r.site.setupIssue.contains("Protected chunk") && !r.site.setupConflicts.isEmpty(),
        "Protected land lacks named green outline data");
    var packet = BuildConflicts.packet(h.getLevel(), r.site.setupConflicts);
    var box = packet.getList("Boxes", 10).getCompound(0);
    h.assertTrue(
        BlockPos.of(box.getLong("Max")).getX() - BlockPos.of(box.getLong("Min")).getX() == 15,
        "Protected outline must cover the full chunk");
    h.assertTrue(
        packet.getString("Dimension").equals(h.getLevel().dimension().location().toString()),
        "Outline lacks dimension");
    data.protection.remove(chunk);
    data.buildings.put(UUID.randomUUID(), existing);
    h.assertTrue(
        !r.site.configure(WorksitePurpose.BUILDER) && r.site.setupIssue.contains("Reserved"),
        "Overlapping building lacks reservation outline");
    data.buildings.values().removeIf(p -> p == existing);
    h.assertTrue(
        r.site.configure(WorksitePurpose.BUILDER) && r.site.setupConflicts.isEmpty(),
        "Resolved conflict did not clear outlines");
    h.succeed();
  }

  private record Rig(Station home, Station site) {}

  /**
   * Existing worker regression fixtures assume a completed worksite without testing its
   * construction.
   */
  public static void readyFixture(Station station, WorksitePurpose purpose) {
    station.purpose = purpose;
    BuildingProject p = new BuildingProject();
    p.anchor = station.getBlockPos();
    p.totem = station.identity;
    p.owner = station.owner;
    p.home = station.logisticsHome;
    p.purpose = purpose;
    p.ready = true;
    WorldData.get((ServerLevel) station.getLevel()).buildings.put(station.identity, p);
  }

  private static Rig rig(GameTestHelper h, WorksitePurpose purpose, boolean ready) {
    for (int x = 0; x < 28; x++)
      for (int z = 0; z < 28; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
    h.setBlock(new BlockPos(24, 1, 24), Automatons.PEDESTAL.get());
    h.setBlock(new BlockPos(15, 1, 15), Automatons.TOTEM.get());
    Station home = (Station) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(24, 1, 24)));
    Station site = (Station) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(15, 1, 15)));
    home.owner = UUID.randomUUID();
    home.registerHome();
    site.owner = home.owner;
    site.logisticsHome = home.identity;
    h.assertTrue(site.configure(purpose), "Purpose configuration failed");
    if (ready) site.project().ready = true;
    return new Rig(home, site);
  }

  private static Lumberton worker(GameTestHelper h, Rig r, int job, BlockPos at) {
    Lumberton w = Automatons.LUMBERTON.get().create(h.getLevel());
    w.owner = r.home.owner;
    w.homeId = r.home.identity;
    w.home = r.home.getBlockPos();
    w.homeDimension = h.getLevel().dimension().location().toString();
    w.setJob(job);
    w.moveTo(Vec3.atBottomCenterOf(h.absolutePos(at)));
    h.getLevel().addFreshEntity(w);
    w.assign(r.site);
    w.authorized = true;
    WorkerIdentity.update(w, "Deployed");
    return w;
  }

  static net.minecraft.world.level.block.entity.ChestBlockEntity materialsChest(
      GameTestHelper h, BuildingProject project, BlockPos at) {
    h.getLevel().setBlock(at, Blocks.CHEST.defaultBlockState(), 3);
    var chest =
        (net.minecraft.world.level.block.entity.ChestBlockEntity) h.getLevel().getBlockEntity(at);
    chest.getPersistentData().putUUID("AutomatonsConstructionChest", project.id);
    project.supplies.chest = at;
    return chest;
  }

  @GameTest(template = "empty", timeoutTicks = 6000)
  public static void builder_fetches_late_shed_materials_without_recycling_site_stock(
      GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, true);
    for (int x = 5; x < 27; x++)
      for (int z = 27; z < 44; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
    BlockPos remote = h.absolutePos(new BlockPos(15, 1, 35));
    h.getLevel().setBlock(remote, Automatons.TOTEM.get().defaultBlockState(), 3);
    var destination = (Station) h.getLevel().getBlockEntity(remote);
    destination.owner = r.home.owner;
    destination.logisticsHome = r.home.identity;
    h.assertTrue(destination.configure(WorksitePurpose.LUMBER), "Remote project rejected");
    var p = destination.project();
    BlockPos source = r.site.getBlockPos().east(6), second = r.site.getBlockPos().west(6);
    h.getLevel().setBlock(source, Blocks.CHEST.defaultBlockState(), 3);
    h.getLevel().setBlock(second, Blocks.CHEST.defaultBlockState(), 3);
    r.site.chests.add(source);
    r.site.chests.add(second);
    r.site.storageComplete = true;
    var inventory = Storage.handler(h.getLevel(), source, r.site);
    var otherInventory = Storage.handler(h.getLevel(), second, r.site);
    var w = worker(h, r, 4, new BlockPos(21, 1, 35));
    w.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get()));
    w.cargo.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 64));
    var kit = materialsChest(h, p, remote.east(6));
    kit.setItem(0, new ItemStack(Items.SPRUCE_SLAB, 16));
    p.supplies.stocked = true;
    p.claim(w);
    long[] waitingAt = {-1};
    boolean[] delivered = {false}, visitedShed = {false};
    h.onEachTick(
        () -> {
          if (waitingAt[0] < 0 && w.status().startsWith("Waiting for materials:"))
            waitingAt[0] = h.getTick();
          if (!delivered[0] && waitingAt[0] >= 0 && h.getTick() - waitingAt[0] >= 100) {
            h.assertTrue(
                !p.ready && p.completed.size() > 0, "Fixture never reached a partial build");
            int index = 0;
            for (var entry : p.remaining(h.getLevel()).entrySet())
              h.assertTrue(
                  net.minecraftforge.items.ItemHandlerHelper.insertItem(
                          index++ % 2 == 0 ? inventory : otherInventory,
                          new ItemStack(entry.getKey(), entry.getValue()),
                          false)
                      .isEmpty(),
                  "Late materials did not fit");
            delivered[0] = true;
          }
          if (delivered[0] && (w.inReach(source) || w.inReach(second))) visitedShed[0] = true;
          if (p.ready) {
            h.assertTrue(
                delivered[0] && visitedShed[0],
                "Builder did not fetch late materials physically from its shed");
            h.assertTrue(
                w.getUUID().equals(p.builder), "Late delivery replaced the accepted assignment");
            w.setNoAi(true);
            h.succeed();
          }
          if (h.getTick() % 200 == 0)
            System.out.println(
                "LATE_BUILDER_SUPPLIES "
                    + h.getTick()
                    + " "
                    + w.status()
                    + " "
                    + w.position()
                    + " "
                    + p.completed.size());
        });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void full_materials_chest_preserves_incoming_cargo_and_recovers(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    var p = r.site.project();
    var w = worker(h, r, 4, new BlockPos(20, 1, 15));
    w.setNoAi(true);
    w.setOnGround(true);
    p.claim(w);
    BlockPos at = r.site.getBlockPos().east(6);
    var stock = materialsChest(h, p, at);
    for (int i = 0; i < stock.getContainerSize(); i++)
      stock.setItem(i, new ItemStack(Items.DIRT, 64));
    ItemStack cargo = new ItemStack(Items.DIAMOND, 7);
    cargo.setHoverName(net.minecraft.network.chat.Component.literal("Preserve me"));
    w.cargo.setStackInSlot(0, cargo.copy());
    for (int i = 0; i < 20; i++) {
      h.assertTrue(!p.supplies.prepare(w, r.site), "Full chest allowed staging to finish");
      h.assertTrue(
          w.status().contains("chest full") && !w.status().contains("Waiting for materials"),
          "Wrong full chest status: " + w.status());
      h.assertTrue(ItemStack.matches(cargo, w.cargo.getStackInSlot(0)), "Cargo lost or changed");
    }
    h.assertTrue(
        w.workIssue.getLong("Position") == at.asLong()
            && w.workIssue.getString("BlockId").equals("minecraft:chest")
            && w.workIssue.getString("Action").contains("7 × Preserve me"),
        "Missing chest/item diagnostics");
    stock.setItem(0, ItemStack.EMPTY);
    p.supplies.prepare(w, r.site);
    h.assertTrue(
        w.mining.carried(Items.DIAMOND) == 0 && ItemStack.matches(stock.getItem(0), cargo),
        "Did not resume when space became available");
    h.assertTrue(w.workIssue.isEmpty() && p.issue.isEmpty(), "Resolved chest error persisted");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void builder_collects_multi_chest_load_before_returning(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    var p = r.site.project();
    var w = worker(h, r, WorkerJob.BUILDINGTON, new BlockPos(20, 1, 15));
    w.setNoAi(true);
    w.setOnGround(true);
    p.claim(w);
    var destination = materialsChest(h, p, r.site.getBlockPos().east(6));
    p.supplies.stocked = true;
    w.cargo.setStackInSlot(0, new ItemStack(Items.OAK_PLANKS, 3));
    BlockPos a = p.entrance(h.getLevel()).relative(p.front, 2).east(), b = a.west(2);
    h.getLevel().setBlock(a, Blocks.CHEST.defaultBlockState(), 3);
    h.getLevel().setBlock(b, Blocks.CHEST.defaultBlockState(), 3);
    r.site.chests.add(a);
    r.site.chests.add(b);
    r.site.storageComplete = true;
    var first = Storage.handler(h.getLevel(), a, r.site);
    var second = Storage.handler(h.getLevel(), b, r.site);
    for (Item missing : List.of(Items.STONECUTTER, Items.COBBLESTONE)) {
      h.assertTrue(!p.supplies.refill(w, missing), "Empty chest reported a pickup");
      String waiting = "Waiting for materials: " + missing.getDescription().getString();
      for (int i = 0; i < 12; i++) {
        if (i == 6) p.supplies.load(p.supplies.save());
        h.assertTrue(!p.supplies.prepare(w, r.site) && waiting.equals(w.status()),
            "Old cargo started a supply trip while waiting for " + missing + ": " + w.status());
      }
      h.assertTrue(w.mining.carried(Items.OAK_PLANKS) == 3, "Old working stock was lost");
    }
    // Split the requested masonry and a later required wood type across two chests.
    net.minecraftforge.items.ItemHandlerHelper.insertItem(
        first, new ItemStack(Items.COBBLESTONE, 64), false);
    net.minecraftforge.items.ItemHandlerHelper.insertItem(
        second, new ItemStack(Items.OAK_PLANKS, 125), false);
    net.minecraftforge.items.ItemHandlerHelper.insertItem(
        second, new ItemStack(Items.DIAMOND, 32), false);
    w.moveTo(Vec3.atBottomCenterOf(a.north()));
    w.setOnGround(true);
    for (int i = 0; i < 6; i++) {
      p.supplies.prepare(w, r.site);
      if (i == 0) p.supplies.load(p.supplies.save());
    }
    h.assertTrue(
        w.mining.carried(Items.COBBLESTONE)
            == Math.min(64, p.remaining(h.getLevel()).getOrDefault(Items.COBBLESTONE, 0)),
        "Blocker material missing from load");
    h.assertTrue(
        w.mining.carried(Items.OAK_PLANKS)
            == Math.min(128, p.remaining(h.getLevel()).getOrDefault(Items.OAK_PLANKS, 0)),
        "Builder returned before collecting useful wood from second shed chest");
    h.assertTrue(w.mining.carried(Items.DIAMOND) == 0, "Builder collected unrelated materials");
    p.supplies.load(p.supplies.save());
    w.moveTo(Vec3.atBottomCenterOf(destination.getBlockPos().west()));
    w.setOnGround(true);
    p.supplies.prepare(w, r.site);
    h.assertTrue(
        w.mining.carried(Items.OAK_PLANKS) == Math.min(128, p.remaining(h.getLevel()).get(Items.OAK_PLANKS))
            && w.mining.carried(Items.COBBLESTONE) == Math.min(64, p.remaining(h.getLevel()).get(Items.COBBLESTONE))
            && p.supplies.count(h.getLevel(), Items.OAK_PLANKS) == 0,
        "Builder unloaded its own working kit after resuming a supply trip");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void builder_cleanup_tops_up_cargo_before_home_trip(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, true);
    var p = r.site.project();
    var w = worker(h, r, WorkerJob.BUILDINGTON, new BlockPos(20, 1, 15));
    w.setNoAi(true);
    w.setOnGround(true);
    p.claim(w);
    var chest = materialsChest(h, p, r.site.getBlockPos().east(6));
    w.cargo.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 20));
    chest.setItem(0, new ItemStack(Items.COBBLESTONE, 44));
    chest.setItem(1, new ItemStack(Items.SPRUCE_PLANKS, 64));
    p.supplies.cleanup(w);
    h.assertTrue(
        w.mining.carried(Items.COBBLESTONE) == 64 && w.mining.carried(Items.SPRUCE_PLANKS) == 64,
        "Cleanup left with a partial load");
    h.assertTrue(
        w.mining.carried(Items.CHEST) == 1 && p.supplies.chest == null,
        "Empty construction chest was not recovered");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void full_materials_chest_reports_surplus_return_before_missing_materials(
      GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    var p = r.site.project();
    var w = worker(h, r, 4, new BlockPos(20, 1, 15));
    w.setNoAi(true);
    w.setOnGround(true);
    p.claim(w);
    var stock = materialsChest(h, p, r.site.getBlockPos().east(6));
    for (int i = 0; i < stock.getContainerSize(); i++)
      stock.setItem(i, new ItemStack(Items.DIRT, 64));
    w.cargo.setStackInSlot(0, new ItemStack(Items.DIAMOND, 5));
    p.supplies.stocked = true;
    h.assertTrue(
        p.supplies.refill(w, Items.COBBLESTONE),
        "Failed return fell through to generic material wait");
    h.assertTrue(
        w.status().contains("chest full") && w.mining.carried(Items.DIAMOND) == 5,
        "Surplus was lost or wrong error: " + w.status());
    stock.setItem(1, new ItemStack(Items.COBBLESTONE, 64));
    p.supplies.refill(w, Items.COBBLESTONE);
    h.assertTrue(
        w.status().contains("chest full") && w.mining.carried(Items.COBBLESTONE) == 0,
        "New stock concealed failed surplus return");
    stock.setItem(0, ItemStack.EMPTY);
    p.supplies.refill(w, Items.COBBLESTONE);
    h.assertTrue(
        w.mining.carried(Items.DIAMOND) == 0 && w.mining.carried(Items.COBBLESTONE) > 0,
        "Refill did not recover after clearing a slot");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void worker_build_list_only_exposes_accepted_project(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    var w = worker(h, r, 4, new BlockPos(20, 1, 15));
    w.setNoAi(true);
    var player = h.makeMockPlayer();
    var menu = new WorkMenu(1, player.getInventory(), null, w);
    h.assertTrue(
        !menu.describe().getBoolean("HasBuild")
            && menu.describe().getList("WarehouseBuild", 10).isEmpty(),
        "Idle builder displayed an unassigned project");
    r.site.project().claim(w);
    h.assertTrue(
        menu.describe().getString("BuildingName").equals("Builder's Workshop")
            && menu.describe()
                .getString("BuildingLocation")
                .equals(r.site.getBlockPos().toShortString()),
        "Assigned building or coordinates missing from Builder status");
    var workerRows = menu.describe().getList("WarehouseBuild", 10);
    var totemRows =
        new WorkMenu(2, player.getInventory(), r.site, null)
            .describe()
            .getList("WarehouseBuild", 10);
    h.assertTrue(
        !workerRows.isEmpty()
            && workerRows.equals(totemRows)
            && workerRows.equals(BuildMaterials.network(r.home).getCompound(0).getList("Rows", 10)),
        "Build lists disagree");
    r.site.project().release(w.getUUID());
    h.assertTrue(
        menu.describe().getList("WarehouseBuild", 10).isEmpty(),
        "Released project remains assigned");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 900)
  public static void builder_clears_natural_enclosure_and_keeps_authored_beam(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    var p = r.site.project();
    BlockPos start = h.absolutePos(new BlockPos(15, 1, 17));
    Set<BlockPos> obstacles = new HashSet<>();
    for (int dx = -1; dx <= 1; dx++)
      for (int dz = -1; dz <= 1; dz++) {
        if (dx == 0 && dz == 0) continue;
        for (int dy = 0; dy < 3; dy++) {
          BlockPos at = start.offset(dx, dy, dz);
          obstacles.add(at);
          h.getLevel()
              .setBlock(
                  at,
                  // A soil/foliage enclosure tests physical escape independently of tree
                  // identity. Eight touching one-log trunks are not a natural tree.
                  (dy < 2 ? Blocks.DIRT : Blocks.OAK_LEAVES).defaultBlockState(),
                  3);
        }
      }
    var cell =
        p.template(h.getLevel()).cells.stream()
            .filter(
                c ->
                    c.state().is(Blocks.OAK_LOG)
                        && !obstacles.contains(
                            p.template(h.getLevel()).world(p.anchor, p.front, c.local())))
            .findFirst()
            .orElseThrow();
    BlockPos beam = p.template(h.getLevel()).world(p.anchor, p.front, cell.local());
    var beamState = cell.state().rotate(p.template(h.getLevel()).rotationFor(p.front));
    h.getLevel().setBlock(beam, beamState, 3);
    var w = worker(h, r, 4, new BlockPos(15, 1, 17));
    w.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get()));
    w.cargo.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 64));
    materialsChest(h, p, p.anchor.east(6));
    p.supplies.stocked = true;
    p.claim(w);
    Vec3[] previous = {w.position()};
    h.onEachTick(
        () -> {
          h.assertTrue(
              w.position().distanceToSqr(previous[0]) < 4, "Builder teleported during clearance");
          previous[0] = w.position();
          h.assertTrue(
              h.getLevel().getBlockState(beam).equals(beamState),
              "Access clearing removed authored beam");
          if (obstacles.stream().anyMatch(at -> h.getLevel().getBlockState(at).isAir())
              && !p.bounds(h.getLevel()).intersects(w.getBoundingBox())
              && p.completed.size() > 2) {
            w.setNoAi(true);
            h.succeed();
          }
          if (h.getTick() % 100 == 0)
            System.out.println(
                "BUILDER_ACCESS "
                    + h.getTick()
                    + " "
                    + w.status()
                    + " "
                    + w.position()
                    + " "
                    + p.issue);
        });
  }

  @GameTest(template = "empty", timeoutTicks = 2400)
  public static void builder_clears_entire_volume_before_any_new_placement(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    var p = r.site.project();
    Set<BlockPos> cover = new HashSet<>();
    for (var cell : p.template(h.getLevel()).cells) {
      if (!cell.state().isAir() || cell.local().getY() < 1) continue;
      BlockPos at = p.template(h.getLevel()).world(p.anchor, p.front, cell.local());
      if (at.equals(p.anchor)) continue;
      cover.add(at);
      h.getLevel()
          .setBlock(at, Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, 1), 2);
    }
    h.assertTrue(
        cover.stream().anyMatch(at -> at.getY() > p.anchor.getY() + 2),
        "No upper-volume obstruction fixture");
    var w = worker(h, r, 4, new BlockPos(22, 1, 20));
    w.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get()));
    w.cargo.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 64));
    w.cargo.setStackInSlot(1, new ItemStack(Items.DIRT, 16));
    materialsChest(h, p, p.anchor.east(6));
    p.supplies.stocked = true;
    p.claim(w);
    h.onEachTick(
        () -> {
          boolean anyCover = cover.stream().anyMatch(at -> !h.getLevel().getBlockState(at).isAir());
          if (h.getTick() % 200 == 0)
            System.out.println(
                "VOLUME_CLEAR "
                    + h.getTick()
                    + " "
                    + w.status()
                    + " "
                    + w.position()
                    + " remaining="
                    + cover.stream().filter(at -> !h.getLevel().getBlockState(at).isAir()).count()
                    + " "
                    + w.workIssue);
          boolean placed = p.completed.stream().anyMatch(at -> !BlockPos.of(at).equals(p.anchor));
          h.assertTrue(
              !anyCover || !placed, "Construction began with trees/leaves still inside its volume");
          if (!anyCover && placed) {
            w.setNoAi(true);
            h.succeed();
          }
        });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void five_templates_preserve_anchors_materials_and_open_mine(GameTestHelper h) {
    ServerLevel l = h.getLevel();
    Map<String, Integer> totals =
        Map.of("builder", 257, "farm", 243, "lumber", 203, "warehouse", 236, "minehead", 152);
    for (var entry : totals.entrySet()) {
      var t = BuildingTemplate.load(l, entry.getKey());
      h.assertTrue(
          t.materials.values().stream().mapToInt(Integer::intValue).sum() == entry.getValue(),
          "Incorrect exact BOM: " + entry.getKey());
      h.assertTrue(t.frames.size() == 1, "Missing real identification frame");
      for (Direction front : Direction.Plane.HORIZONTAL) {
        BlockPos origin = h.absolutePos(new BlockPos(14, 1, 14));
        h.assertTrue(t.world(origin, front, t.anchor).equals(origin), "Anchor moves when rotated");
        for (var c : t.cells)
          if (c.state().is(Blocks.CHEST) && !entry.getKey().equals("warehouse"))
            h.assertTrue(
                Math.max(
                        Math.abs(c.local().getX() - t.anchor.getX()),
                        Math.abs(c.local().getZ() - t.anchor.getZ()))
                    <= 4,
                "Chest adjustment not exported");
      }
      if (entry.getKey().equals("minehead"))
        h.assertTrue(
            t.cells.stream().noneMatch(c -> c.state().getBlock() instanceof TrapDoorBlock),
            "Mine hatch returned");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void one_totem_range_covers_work_and_chests(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.LUMBER, true);
    Map<WorksitePurpose, Integer> ranges =
        Map.of(
            WorksitePurpose.LUMBER,
            Balance.LUMBER.get(),
            WorksitePurpose.FARM,
            Balance.FARM_RANGE.get(),
            WorksitePurpose.MINE,
            Balance.MINE_SITE_RANGE.get(),
            WorksitePurpose.BUILDER,
            Balance.BUILDER_RANGE.get(),
            WorksitePurpose.WAREHOUSE,
            Balance.WAREHOUSE_RANGE.get());
    for (var entry : ranges.entrySet()) {
      r.site.purpose = entry.getKey();
      h.assertTrue(
          r.site.workRange() == entry.getValue(), "Wrong purpose range: " + entry.getKey());
      BlockPos edge = r.site.getBlockPos().east(r.site.workRange());
      h.assertTrue(
          Storage.inRange(r.site, edge) && TreeFinder.within(r.site, edge),
          "Chest and work boundary differ");
      h.assertTrue(
          Storage.inRange(r.site, r.site.getBlockPos().east())
              && TreeFinder.within(r.site, r.site.getBlockPos().east()),
          "Inner exclusion remains");
      h.assertTrue(
          !Storage.inRange(r.site, edge.east()) && !TreeFinder.within(r.site, edge.east()),
          "Range leaks outward");
      r.site.inventory.setStackInSlot(0, new ItemStack(Automatons.UPGRADES.get("storage_1").get()));
      h.assertTrue(
          !Storage.inRange(r.site, edge.east(4)) && !TreeFinder.within(r.site, edge.east(4)),
          "Retired range upgrade still takes effect");
      r.site.inventory.setStackInSlot(0, ItemStack.EMPTY);
    }
    r.site.purpose = WorksitePurpose.BUILDER;
    BlockPos chest = r.site.getBlockPos().east(r.site.workRange() + 1);
    h.getLevel().setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
    r.site.chests.add(chest);
    h.assertTrue(
        Storage.handler(h.getLevel(), chest, r.site) == null,
        "Cached chest outside shared range is usable");
    r.site.inventory.setStackInSlot(0, new ItemStack(Automatons.UPGRADES.get("storage_1").get()));
    h.assertTrue(
        Storage.handler(h.getLevel(), chest, r.site) == null,
        "Retired range upgrade still allows extra chest access");
    r.site.inventory.setStackInSlot(0, ItemStack.EMPTY);
    h.assertTrue(
        Storage.handler(h.getLevel(), chest, r.site) == null,
        "Range reduction retained stale chest access");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void project_team_survives_save_and_releases_individual_builders(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    Lumberton a = worker(h, r, 4, new BlockPos(16, 1, 17)),
        b = worker(h, r, 4, new BlockPos(18, 1, 17));
    a.setNoAi(true);
    b.setNoAi(true);
    BuildingProject p = r.site.project();
    h.assertTrue(p.claim(a) && p.claim(b), "Builders could not share a site");
    BuildingProject saved = BuildingProject.load(p.save());
    h.assertTrue(
        saved.id.equals(p.id) && saved.builder.equals(a.getUUID()) && saved.assigned(b.getUUID()),
        "Reload discarded project ownership");
    long generation = saved.generation;
    saved.release(a.getUUID());
    h.assertTrue(
        saved.assigned(b.getUUID()) && !saved.assigned(a.getUUID()) && saved.generation > generation, "Release removed another Builder");
    h.assertTrue(
        !r.site.configure(WorksitePurpose.FARM), "Purpose change overwrote occupied project");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 100)
  public static void builder_team_splits_for_new_project_then_rejoins(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, true);
    var level = h.getLevel();
    Lumberton a = worker(h, r, WorkerJob.BUILDINGTON, new BlockPos(16, 1, 17));
    Lumberton b = worker(h, r, WorkerJob.BUILDINGTON, new BlockPos(18, 1, 17));
    a.setNoAi(true); b.setNoAi(true);
    BuildingProject first = teamProject(h, r, new BlockPos(15, 20, 15));
    h.assertTrue(a.building.assignment(r.site) == first && b.building.assignment(r.site) == first,
        "Idle Builders did not join the same project");
    BuildingProject second = teamProject(h, r, new BlockPos(15, 40, 15));
    h.runAfterDelay(41, () -> {
      h.assertTrue(a.building.assignment(r.site) == first && b.building.assignment(r.site) == second,
          "New project did not take exactly one helper");
      first.ready = true;
    });
    h.runAfterDelay(82, () -> {
      h.assertTrue(a.building.assignment(r.site) == second && b.building.assignment(r.site) == second,
          "Finished Builder did not rejoin the remaining project");
      var saved = BuildingProject.load(second.save());
      h.assertTrue(saved.builders().equals(second.builders()), "Reload changed team assignments");
      b.building.release();
      h.assertTrue(second.assigned(a.getUUID()) && !second.assigned(b.getUUID()), "Release removed whole team");
      h.succeed();
    });
  }

  @GameTest(template = "empty", timeoutTicks = 120)
  public static void builder_keeps_selected_project_until_finished(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, true);
    var w = worker(h, r, WorkerJob.BUILDINGTON, new BlockPos(20, 1, 15));
    w.setNoAi(true);
    w.setOnGround(true);
    var first = teamProject(h, r, new BlockPos(15, 20, 15));
    h.assertTrue(w.building.assignment(r.site) == first && !w.building.selectProject(first.id),
        "Selection was available for a single project");
    var second = teamProject(h, r, new BlockPos(15, 40, 15));
    second.paused = true;
    h.assertTrue(!w.building.selectProject(second.id), "Accepted a paused project");
    second.paused = false;
    second.home = UUID.randomUUID();
    h.assertTrue(!w.building.selectProject(second.id), "Accepted another network's project");
    second.home = r.home.identity;
    var kit = materialsChest(h, first, w.blockPosition().east());
    w.cargo.setStackInSlot(0, new ItemStack(Items.OAK_PLANKS, 7));
    h.assertTrue(w.building.selectProject(second.id) && w.building.assignment(r.site) == second,
        "Player could not redirect the only Builder");
    h.assertTrue(!first.assigned(w.getUUID()) && second.assigned(w.getUUID())
        && w.cargoEmpty() && kit.getItem(0).getCount() == 7, "Handoff lost assignment or supplies");
    var save = new CompoundTag();
    w.addAdditionalSaveData(save);
    w.building.preferredProject = null;
    w.readAdditionalSaveData(save);
    h.assertTrue(second.id.equals(w.building.preferredProject), "Reload lost selected project");
    h.runAfterDelay(41, () -> {
      h.assertTrue(w.building.assignment(r.site) == second, "Automatic scheduling overrode selection");
      second.ready = true;
    });
    h.runAfterDelay(82, () -> {
      h.assertTrue(w.building.assignment(r.site) == first && w.building.preferredProject == null,
          "Builder did not resume available work after completing selected project");
      h.succeed();
    });
  }

  static void bulkConstructionLoad(GameTestHelper h, boolean capacityTest) {
    Rig r = rig(h, WorksitePurpose.QUARRY, false);
    var p = r.site.project();
    var level = h.getLevel();
    var at = p.anchor.east(6);
    var chest = materialsChest(h, p, at);
    chest.setItem(0, new ItemStack(Items.OAK_PLANKS, 64));
    chest.setItem(1, new ItemStack(Items.OAK_PLANKS, 35));
    chest.setItem(2, new ItemStack(Items.DIAMOND));
    var a = worker(h, r, WorkerJob.BUILDINGTON, new BlockPos(20, 1, 15));
    a.setNoAi(true);
    a.setOnGround(true);
    a.setJob(WorkerJob.BUILDINGTON);
    h.assertTrue(p.claim(a), "Solo Builder did not join the build");
    p.supplies.stocked = true;
    if (capacityTest) {
      a.cargo.setSize(1);
      h.assertTrue(p.supplies.prepare(a, r.site) && a.mining.carried(Items.OAK_PLANKS) == 64
          && p.supplies.count(level, Items.OAK_PLANKS) == 35, "Last cargo slot or overflow was lost");
      a.cargo.extractItem(0, 64, false);
      h.assertTrue(p.supplies.refill(a, Items.OAK_PLANKS) && a.mining.carried(Items.OAK_PLANKS) == 35
          && p.supplies.count(level, Items.OAK_PLANKS) == 0, "Second load did not collect the balance");
      a.cargo.extractItem(0, 35, false);
      chest.setItem(0, new ItemStack(Items.OAK_PLANKS, 4));
      chest.setItem(1, new ItemStack(Items.COBBLESTONE, 4));
      var b = worker(h, r, WorkerJob.BUILDINGTON, new BlockPos(20, 1, 16));
      b.setJob(WorkerJob.BUILDINGTON);
      b.setNoAi(true);
      b.setOnGround(true);
      b.cargo.setSize(1);
      h.assertTrue(p.claim(b) && p.supplies.prepare(a, r.site) && p.supplies.prepare(b, r.site),
          "Two Builders could not pack a mixed kit");
      h.assertTrue(a.cargo.getStackInSlot(0).getCount() == 4 && b.cargo.getStackInSlot(0).getCount() == 4
          && !a.cargo.getStackInSlot(0).is(b.cargo.getStackInSlot(0).getItem())
          && p.supplies.count(level, Items.OAK_PLANKS) + p.supplies.count(level, Items.COBBLESTONE) == 0,
          "Splitting small stacks left part of a kit that fit across both bags");
    } else {
      chest.setItem(3, new ItemStack(Items.ITEM_FRAME));
      chest.setItem(4, new ItemStack(Items.STONE_PICKAXE));
      h.assertTrue(p.supplies.prepare(a, r.site) && a.mining.carried(Items.OAK_PLANKS) == 99
          && a.mining.carried(Items.ITEM_FRAME) == 1 && a.mining.carried(Items.STONE_PICKAXE) == 1,
          "Solo Builder did not pick up the complete available kit in one visit");
      var b = worker(h, r, WorkerJob.BUILDINGTON, new BlockPos(20, 1, 16));
      b.setNoAi(true);
      b.setOnGround(true);
      b.setJob(WorkerJob.BUILDINGTON);
      h.assertTrue(p.claim(b) && p.loadedBuilders(level).size() == 2, "Helper did not join the build");
      h.assertTrue(p.supplies.prepare(a, r.site) && p.supplies.prepare(b, r.site), "Crew could not load");
      int first = a.mining.carried(Items.OAK_PLANKS), second = b.mining.carried(Items.OAK_PLANKS);
      h.assertTrue(first + second == 99 && Math.abs(first - second) == 1,
          "Uneven split of available planks: " + first + "/" + second);
      for (var member : List.of(a, b))
        h.assertTrue(member.mining.carried(Items.ITEM_FRAME) == member.mining.carried(Items.STONE_PICKAXE),
            "Frame and pickaxe split between Builders");
      p.supplies.load(p.supplies.save());
      b.moveTo(Vec3.atBottomCenterOf(at.east(9)));
      h.assertTrue(p.supplies.prepare(b, r.site) && b.mining.carried(Items.OAK_PLANKS) == second,
          "Loaded Builder asked to return to the chest after reload");
    }
    h.assertTrue(p.supplies.count(level, Items.DIAMOND) == 1, "Unrelated material removed");
    h.succeed();
  }

  private static BuildingProject teamProject(GameTestHelper h, Rig r, BlockPos local) {
    BlockPos at = h.absolutePos(local);
    h.getLevel().setBlock(at, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) h.getLevel().getBlockEntity(at);
    site.owner = r.home.owner; site.logisticsHome = r.home.identity;
    readyFixture(site, WorksitePurpose.BUILDER);
    site.project().ready = false;
    return site.project();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void two_builders_place_separate_paid_blocks_in_same_tick(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    var level = h.getLevel(); var p = r.site.project(); var template = p.template(level);
    List<BlockPos> removed = new ArrayList<>();
    for (var cell : template.cells) {
      BlockPos at = template.world(p.anchor, p.front, cell.local());
      if (at.equals(p.anchor)) continue;
      var state = cell.state().rotate(template.rotationFor(p.front));
      level.setBlock(at, state, 18);
      if (state.is(Blocks.OAK_PLANKS) && cell.local().getY() > 0 && removed.size() < 12)
        removed.add(at);
    }
    removed.forEach(at -> level.setBlock(at, Blocks.AIR.defaultBlockState(), 18));
    p.approved = true;
    BlockPos chest = p.anchor.east(6);
    materialsChest(h, p, chest);
    Lumberton a = worker(h, r, WorkerJob.BUILDINGTON, new BlockPos(21, 1, 13));
    Lumberton b = worker(h, r, WorkerJob.BUILDINGTON, new BlockPos(21, 1, 17));
    for (Lumberton builder : List.of(a, b)) {
      builder.setNoAi(true); builder.setOnGround(true);
      builder.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get())); builder.activateTool(0);
      builder.cargo.setStackInSlot(0, new ItemStack(Items.OAK_PLANKS, 6));
      p.claim(builder);
    }
    p.tick(a, r.site); p.tick(b, r.site);
    h.assertTrue(a.mining.carried(Items.OAK_PLANKS) == 5 && b.mining.carried(Items.OAK_PLANKS) == 5,
        "Builders did not contribute independently: " + a.status() + " / " + b.status());
    h.assertTrue(removed.stream().filter(at -> level.getBlockState(at).is(Blocks.OAK_PLANKS)).count() == 2,
        "Duplicate cell or unpaid placement");
    p.tick(a, r.site); p.tick(b, r.site);
    h.assertTrue(p.carried(level, Items.OAK_PLANKS) == 10, "Per-worker action cooldown bypassed");
    var old = p.save(); old.remove("Builders");
    h.assertTrue(BuildingProject.load(old).builders().equals(Set.of(a.getUUID())), "Legacy single-builder save failed");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 6000)
  public static void first_buildington_physically_builds_shed_without_runner(GameTestHelper h) {
    bootstrapBuild(h, false);
  }

  @GameTest(template = "empty", timeoutTicks = 6000)
  public static void builder_finishes_with_materials_split_across_multiple_chests(
      GameTestHelper h) {
    bootstrapBuild(h, true);
  }

  private static void bootstrapBuild(GameTestHelper h, boolean multipleChests) {
    bootstrapBuild(h, multipleChests, false);
  }

  @GameTest(template = "empty", timeoutTicks = 6000)
  public static void two_builders_finish_shed_and_return_all_leftovers(GameTestHelper h) {
    bootstrapBuild(h, false, true);
  }

  private static void bootstrapBuild(GameTestHelper h, boolean multipleChests, boolean team) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    BlockPos chest = r.site.project().entrance(h.getLevel()).relative(r.site.project().front, 2).east();
    h.getLevel().setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
    r.site.chests.add(chest);
    r.site.storageComplete = true;
    var inventory = Storage.handler(h.getLevel(), chest, r.site);
    var second = inventory;
    if (multipleChests) {
      BlockPos other = chest.west(2);
      h.getLevel().setBlock(other, Blocks.CHEST.defaultBlockState(), 3);
      r.site.chests.add(other);
      second = Storage.handler(h.getLevel(), other, r.site);
      BlockPos empty = h.absolutePos(new BlockPos(15, 1, 18));
      h.getLevel().setBlock(empty, Blocks.CHEST.defaultBlockState(), 3);
      r.site.chests.add(empty);
    }
    int materialIndex = 0;
    for (var e : r.site.project().template(h.getLevel()).materials.entrySet()) {
      ItemStack rest =
          net.minecraftforge.items.ItemHandlerHelper.insertItem(
              materialIndex++ % 2 == 0 ? inventory : second,
              new ItemStack(e.getKey(), e.getValue()),
              false);
      h.assertTrue(rest.isEmpty(), "Bootstrap stock did not fit");
    }
    net.minecraftforge.items.ItemHandlerHelper.insertItem(
        inventory, new ItemStack(Items.CHEST), false);
    net.minecraftforge.items.ItemHandlerHelper.insertItem(
        inventory, new ItemStack(Automatons.HAMMER.get()), false);
    if (team) net.minecraftforge.items.ItemHandlerHelper.insertItem(
        inventory, new ItemStack(Automatons.HAMMER.get()), false);
    UUID identity = r.site.identity;
    Lumberton w = worker(h, r, 4, new BlockPos(17, 1, 17));
    Lumberton helper = team ? worker(h, r, 4, new BlockPos(19, 1, 17)) : null;
    h.onEachTick(
        () -> {
          if (h.getTick() % 200 == 0)
            System.out.println(
                "BUILDINGTON_BOOTSTRAP tick="
                    + h.getTick()
                    + " status="
                    + w.status()
                    + " pos="
                    + w.position()
                    + " completed="
                    + r.site.project().completed.size()
                    + " cargo="
                    + w.cargo.serializeNBT());
          if (!r.site.project().ready || r.site.project().builder != null) return;
          h.assertTrue(
              r.site.project().supplies.chest == null && w.cargoEmpty(),
              "Temporary chest or leftovers not returned home");
          h.assertTrue(
              r.site.identity.equals(identity)
                  && h.getLevel().getBlockEntity(r.site.getBlockPos()) == r.site,
              "Live Totem replaced");
          h.assertTrue(
              r.site.project().remaining(h.getLevel()).isEmpty(),
              "Ready with missing construction items");
          h.assertTrue(
              r.site.project().chests(h.getLevel()).stream()
                  .allMatch(p -> r.site.project().handler(h.getLevel(), p) != null),
              "Chest pairs or lids unusable");
          h.assertTrue(w.tools.getStackInSlot(0).getDamageValue() > 0, "Hammer not used");
          if (helper != null) {
            h.assertTrue(helper.tools.getStackInSlot(0).getDamageValue() > 0 && helper.cargoEmpty(),
                "Helper did not build or retained supplies");
            helper.setNoAi(true);
          }
          w.setNoAi(true);
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 4000)
  public static void builder_fills_air_foundation_from_outside(GameTestHelper h) {
    perimeterBuild(h, null);
  }

  @GameTest(template = "empty", timeoutTicks = 4000)
  public static void builder_leaves_chest_and_finishes_outside(GameTestHelper h) {
    perimeterBuild(h, Blocks.CHEST);
  }

  @GameTest(template = "empty", timeoutTicks = 4000)
  public static void builder_leaves_stonecutter_and_finishes_outside(GameTestHelper h) {
    perimeterBuild(h, Blocks.STONECUTTER);
  }

  @GameTest(template = "empty", timeoutTicks = 4000)
  public static void builder_leaves_crafting_table_and_finishes_outside(GameTestHelper h) {
    perimeterBuild(h, Blocks.CRAFTING_TABLE);
  }

  private static void perimeterBuild(GameTestHelper h, Block furniture) {
    perimeterBuild(h, furniture, false);
  }

  @GameTest(template = "empty", timeoutTicks = 5000)
  public static void builder_preserves_extra_interior_workstations_and_chest(GameTestHelper h) {
    perimeterBuild(h, null, true);
  }

  private static void perimeterBuild(GameTestHelper h, Block furniture, boolean extraInterior) {
    perimeterBuild(h, furniture, extraInterior, false);
  }

  @GameTest(template = "empty", timeoutTicks = 4000)
  public static void builder_waits_for_valuable_containers_and_resumes_after_player_removal(
      GameTestHelper h) {
    perimeterBuild(h, null, false, true);
  }

  private static void perimeterBuild(
      GameTestHelper h, Block furniture, boolean extraInterior, boolean obstructed) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    BuildingProject project = r.site.project();
    var template = project.template(h.getLevel());
    BlockPos extraCutter = project.at(h.getLevel(), 5, 1, 2);
    BlockPos extraChest = project.at(h.getLevel(), 4, 1, 3);
    if (extraInterior) {
      h.getLevel().setBlock(extraCutter, Blocks.STONECUTTER.defaultBlockState(), 3);
      h.getLevel().setBlock(extraChest, Blocks.CHEST.defaultBlockState(), 3);
      ((net.minecraft.world.level.block.entity.ChestBlockEntity)
              h.getLevel().getBlockEntity(extraChest))
          .setItem(0, new ItemStack(Items.DIAMOND, 7));
    }
    BlockPos start = h.absolutePos(new BlockPos(21, 1, 17));
    for (var cell : template.cells) {
      BlockPos at = template.world(project.anchor, project.front, cell.local());
      if (cell.local().getY() == 0 && !at.equals(project.anchor.below())) {
        h.getLevel()
            .setBlock(at, furniture == null ? Blocks.AIR.defaultBlockState() : cell.state(), 3);
      }
      if (furniture != null && cell.state().is(furniture)) {
        h.getLevel().setBlock(at, cell.state().rotate(BuildingTemplate.rotation(project.front)), 2);
        start = at.above();
      }
    }
    if (obstructed) {
      var placements = template.placements();
      Block[] obstacles = {Blocks.STONECUTTER, Blocks.OBSIDIAN, Blocks.CHEST};
      for (int index = 0; index < obstacles.length; index++) {
        BlockPos at = template.world(project.anchor, project.front, placements.get(index).local());
        h.getLevel().setBlock(at, obstacles[index].defaultBlockState(), 3);
        if (obstacles[index] == Blocks.CHEST)
          ((net.minecraft.world.level.block.entity.ChestBlockEntity)
                  h.getLevel().getBlockEntity(at))
              .setItem(0, new ItemStack(Items.DIAMOND, 7));
      }
    }
    if (obstructed) {
      for (var cell : template.cells)
        if (cell.state().getBlock() instanceof DoorBlock
            && cell.state().getValue(DoorBlock.HALF)
                == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER)
          h.getLevel()
              .setBlock(
                  template.world(project.anchor, project.front, cell.local()),
                  Blocks.BARREL.defaultBlockState(),
                  3);
    }
    BlockPos supply = project.anchor.east(6);
    h.getLevel().setBlock(supply, Blocks.CHEST.defaultBlockState(), 3);
    r.site.chests.add(supply);
    r.site.storageComplete = true;
    var inventory = Storage.handler(h.getLevel(), supply, r.site);
    for (var entry : template.materials.entrySet())
      h.assertTrue(
          net.minecraftforge.items.ItemHandlerHelper.insertItem(
                  inventory, new ItemStack(entry.getKey(), entry.getValue()), false)
              .isEmpty(),
          "Fixture supplies did not fit");
    net.minecraftforge.items.ItemHandlerHelper.insertItem(
        inventory, new ItemStack(Items.CHEST), false);
    net.minecraftforge.items.ItemHandlerHelper.insertItem(
        inventory, new ItemStack(Automatons.HAMMER.get()), false);
    Lumberton w = worker(h, r, 4, new BlockPos(21, 1, 17));
    w.setPos(Vec3.atBottomCenterOf(start));
    w.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get()));
    if (obstructed)
      h.runAfterDelay(
          600,
          () -> {
            BlockPos chest =
                template.world(project.anchor, project.front, template.placements().get(2).local());
            h.assertTrue(
                h.getLevel().getBlockEntity(chest)
                        instanceof net.minecraft.world.level.block.entity.ChestBlockEntity be
                    && be.getItem(0).is(Items.DIAMOND)
                    && be.getItem(0).getCount() == 7,
                "Builder changed a valuable existing container");
            for (var cell : template.cells) {
              BlockPos at = template.world(project.anchor, project.front, cell.local());
              if (h.getLevel().getBlockEntity(at) != null
                  && !at.equals(project.anchor)
                  && !Construction.matches(
                      h.getLevel().getBlockState(at),
                      cell.state().rotate(template.rotationFor(project.front))))
                h.getLevel().destroyBlock(at, true);
            }
          });
    int[] previousWear = {0};
    long[] lastPlacement = {-100};
    Set<BlockPos> workPositions = new HashSet<>();
    Set<String> workSides = new HashSet<>();
    boolean[] collecting = {false};
    int[] supplyTrips = {0};
    h.onEachTick(
        () -> {
          boolean atSupplies = w.status().equals("Collecting construction materials");
          if (atSupplies && !collecting[0]) supplyTrips[0]++;
          collecting[0] = atSupplies;
          int wear = w.tools.getStackInSlot(0).getDamageValue();
          if (wear > previousWear[0]) {
            h.assertTrue(
                h.getTick() - lastPlacement[0] >= 2,
                "Construction was not slowed to one action every two ticks");
            lastPlacement[0] = h.getTick();
            h.assertTrue(
                !w.getBoundingBox().intersects(project.bounds(h.getLevel())),
                "Builder placed while inside footprint/on furniture");
            workPositions.add(w.blockPosition());
            h.assertTrue(project.withinWorkRadius(w.position(), h.getLevel()),
                "Builder worked more than four blocks from construction chest");
            var bounds = project.bounds(h.getLevel());
            if (w.getX() < bounds.minX) workSides.add("west");
            if (w.getX() > bounds.maxX) workSides.add("east");
            if (w.getZ() < bounds.minZ) workSides.add("north");
            if (w.getZ() > bounds.maxZ) workSides.add("south");
            h.assertTrue(!w.getMoveControl().hasWanted(), "Stale movement during placement");
          }
          previousWear[0] = wear;
          if (w.status().equals("Moving outside building")
              && w.building.blocksRoute(new net.minecraft.world.phys.AABB(project.anchor))) {
            var path = w.getNavigation().getPath();
            if (path != null)
              for (int node = path.getNextNodeIndex(); node < path.getNodeCount(); node++)
                h.assertTrue(
                    !w.building.blocksRoute(
                        w.getDimensions(net.minecraft.world.entity.Pose.STANDING)
                            .makeBoundingBox(
                                Vec3.atBottomCenterOf(path.getNode(node).asBlockPos()))),
                    "Perimeter walk cuts through the structure");
          }
          if (h.getTick() % 200 == 0)
            System.out.println(
                "PERIMETER_BUILD "
                    + furniture
                    + " tick="
                    + h.getTick()
                    + " status="
                    + w.status()
                    + " pos="
                    + w.position()
                    + " completed="
                    + project.completed.size());
          if (!project.ready) return;
          if (obstructed) {
            int diamonds =
                h
                    .getLevel()
                    .getEntitiesOfClass(
                        net.minecraft.world.entity.item.ItemEntity.class,
                        project.bounds(h.getLevel()).inflate(3))
                    .stream()
                    .filter(e -> e.getItem().is(Items.DIAMOND))
                    .mapToInt(e -> e.getItem().getCount())
                    .sum();
            h.assertTrue(
                diamonds
                        + w.mining.carried(Items.DIAMOND)
                        + project.supplies.count(h.getLevel(), Items.DIAMOND)
                    == 7,
                "Demolished container lost or duplicated contents");
          }
          h.assertTrue(
              supplyTrips[0] <= 6, "Builder made repeated small supply trips: " + supplyTrips[0]);
          h.assertTrue(!workPositions.isEmpty(), "Builder never worked at the construction chest");
          if (extraInterior) {
            h.assertTrue(
                h.getLevel().getBlockState(extraCutter).is(Blocks.STONECUTTER),
                "Extra workstation demolished");
            var chest =
                (net.minecraft.world.level.block.entity.ChestBlockEntity)
                    h.getLevel().getBlockEntity(extraChest);
            h.assertTrue(
                chest != null
                    && chest.getItem(0).is(Items.DIAMOND)
                    && chest.getItem(0).getCount() == 7,
                "Extra chest or contents changed");
          }
          h.assertTrue(
              project.remaining(h.getLevel()).isEmpty(),
              "Incomplete foundation or upper structure");
          for (var cell : template.placements()) {
            BlockPos at = template.world(project.anchor, project.front, cell.local());
            h.assertTrue(
                Construction.matches(
                    h.getLevel().getBlockState(at),
                    cell.state().rotate(BuildingTemplate.rotation(project.front))),
                "Missing blueprint block at " + cell.local());
          }
          w.setNoAi(true);
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void builder_names_unbreakable_obstruction_without_spending_items(
      GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    Lumberton w = worker(h, r, 4, new BlockPos(21, 1, 17));
    w.setNoAi(true);
    w.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get()));
    BuildingProject p = r.site.project();
    var cell = p.template(h.getLevel()).placements().get(0);
    BlockPos at = p.template(h.getLevel()).world(p.anchor, p.front, cell.local());
    ItemStack cost = BuildingTemplate.cost(cell.state());
    w.cargo.setStackInSlot(0, new ItemStack(cost.getItem(), 32));
    h.getLevel().setBlock(at, Blocks.BEDROCK.defaultBlockState(), 3);
    p.tick(w, r.site);
    h.assertTrue(
        w.status()
            .equals("Unbreakable Bedrock at " + at.getX() + ", " + at.getY() + ", " + at.getZ()),
        "Misleading obstruction message: " + w.status());
    h.assertTrue(
        h.getLevel().getBlockState(at).is(Blocks.BEDROCK)
            && w.cargo.getStackInSlot(0).getCount() == 32
            && w.activeTool().getDamageValue() == 0,
        "Blocked construction spent items or broke obstacle");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void builder_keeps_needed_materials_when_all_cargo_slots_are_used(
      GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    BlockPos supply = r.site.getBlockPos().east(6);
    h.getLevel().setBlock(supply, Blocks.CHEST.defaultBlockState(), 3);
    r.site.chests.add(supply);
    r.site.storageComplete = true;
    Lumberton w = worker(h, r, 4, new BlockPos(20, 1, 15));
    w.setNoAi(true);
    w.setOnGround(true);
    w.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get()));
    var materials = new ArrayList<>(r.site.project().remaining(h.getLevel()).entrySet());
    for (int slot = 0; slot < w.cargo.getSlots(); slot++) {
      var material = materials.get(slot);
      w.cargo.setStackInSlot(
          slot, new ItemStack(material.getKey(), Math.min(64, material.getValue())));
    }
    h.assertTrue(WorkSupplies.full(w), "Cargo fixture is not full");
    w.building.tick(r.site);
    h.assertTrue(!w.status().equals("Storing cargo"), "Needed materials sent back to storage");
    var stock = Storage.handler(h.getLevel(), supply, r.site);
    for (int slot = 0; slot < stock.getSlots(); slot++)
      h.assertTrue(
          stock.getStackInSlot(slot).isEmpty(), "Construction materials deposited prematurely");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void broken_totem_releases_reservation_and_keeps_supply_items(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    Lumberton w = worker(h, r, 4, new BlockPos(21, 1, 17));
    w.setNoAi(true);
    BuildingProject p = r.site.project();
    p.claim(w);
    BlockPos supply = r.site.getBlockPos().east(6);
    h.getLevel().setBlock(supply, Blocks.CHEST.defaultBlockState(), 3);
    var chest =
        (net.minecraft.world.level.block.entity.ChestBlockEntity)
            h.getLevel().getBlockEntity(supply);
    chest.getPersistentData().putUUID("AutomatonsConstructionChest", p.id);
    chest.setItem(0, new ItemStack(Items.DIAMOND, 7));
    p.supplies.chest = supply;
    p.supplies.stocked = true;
    var saved = BuildingProject.load(p.save());
    h.assertTrue(
        saved.supplies.chest.equals(supply)
            && saved.supplies.stocked
            && saved.supplies.count(h.getLevel(), Items.DIAMOND) == 7,
        "Supply ownership lost on reload");
    h.getLevel().setBlock(r.site.getBlockPos(), Blocks.AIR.defaultBlockState(), 3);
    h.assertTrue(
        !WorldData.get(h.getLevel()).buildings.containsKey(r.site.identity)
            && w.building.active() == null,
        "Removed Totem kept project/claim");
    h.assertTrue(
        !ConstructionSupply.reserved(h.getLevel(), supply)
            && !chest.getPersistentData().hasUUID("AutomatonsConstructionChest")
            && chest.getItem(0).getCount() == 7,
        "Cancellation consumed or reserved chest contents");
    h.getLevel().setBlock(r.site.getBlockPos(), Automatons.TOTEM.get().defaultBlockState(), 3);
    Station replacement = (Station) h.getLevel().getBlockEntity(r.site.getBlockPos());
    replacement.owner = r.home.owner;
    replacement.logisticsHome = r.home.identity;
    h.assertTrue(
        replacement.configure(WorksitePurpose.BUILDER), "Deleted reservation blocks new site");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 1000)
  public static void workers_await_construction_at_main_pedestal(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.MINE, false);
    Lumberton w = worker(h, r, WorkerJob.MININGTON, new BlockPos(8, 1, 8));
    h.succeedWhen(
        () -> {
          h.assertTrue(
              w.status().contains("Waiting for worksite construction"),
              "Still returning: " + w.status());
          h.assertTrue(
              w.position().distanceToSqr(Vec3.atCenterOf(r.home.getBlockPos())) < 32,
              "Waiting away from main pedestal");
          w.setNoAi(true);
        });
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void runnerton_stocks_construction_chest_without_collecting_it(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    var level = h.getLevel();
    BuildingProject project = r.site.project();
    Lumberton builder = worker(h, r, WorkerJob.BUILDINGTON, new BlockPos(20, 1, 18));
    builder.setNoAi(true);
    project.claim(builder);
    BlockPos staged = r.site.getBlockPos().east(6).north(3);
    level.setBlock(staged, Blocks.CHEST.defaultBlockState(), 3);
    r.site.chests.add(staged);
    r.site.storageComplete = true;
    var staging =
        (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(staged);
    staging.getPersistentData().putUUID("AutomatonsConstructionChest", project.id);
    project.supplies.chest = staged;
    staging.setItem(0, new ItemStack(Items.COBBLESTONE, 8));
    BlockPos runnerSite = h.absolutePos(new BlockPos(6, 1, 15));
    level.setBlock(runnerSite, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station warehouse = (Station) level.getBlockEntity(runnerSite);
    warehouse.owner = r.home.owner;
    warehouse.logisticsHome = r.home.identity;
    readyFixture(warehouse, WorksitePurpose.WAREHOUSE);
    // Materials outside the Builder's Workshop are delivered by the courier.
    placeWarehouseChests(level, warehouse);
    BlockPos supply = Storage.canonical(level, warehouse.project().chests(level).get(0));
    warehouse.chests.add(supply);
    warehouse.storageComplete = true;
    var stock = Storage.handler(level, supply, warehouse);
    stock.insertItem(0, new ItemStack(Items.OAK_PLANKS, 32), false);
    stock.insertItem(1, new ItemStack(Items.TORCH, 8), false);
    stock.insertItem(2, new ItemStack(Items.IRON_PICKAXE), false);
    stock.insertItem(3, new ItemStack(Items.OAK_SAPLING, 8), false);
    Lumberton runner =
        worker(h, new Rig(r.home, warehouse), WorkerJob.RUNNERTON, new BlockPos(19, 1, 20));
    h.succeedWhen(
        () -> {
          h.assertTrue(
              project.supplies.count(level, Items.OAK_PLANKS) == 32,
              "Construction delivery pending: " + runner.status());
          h.assertTrue(
              runner.cargoEmpty() && builder.cargoEmpty(), "Delivery did not reach real chest");
          h.assertTrue(
              stock.getStackInSlot(0).isEmpty()
                  && stock.getStackInSlot(1).getCount() == 8
                  && stock.getStackInSlot(2).is(Items.IRON_PICKAXE)
                  && stock.getStackInSlot(3).getCount() == 8,
              "Construction courier took protected worker supplies");
          var network = LogisticsNetwork.get(runner);
          network.changed(level);
          network.refresh(level);
          h.assertTrue(
              project.supplies.count(level, Items.COBBLESTONE) == 8
                  && network.demands.values().stream()
                      .noneMatch(d -> d.source != null && staged.equals(d.source.pos())),
              "Staged stock advertised or taken as surplus");
          runner.setNoAi(true);
        });
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void construction_supply_reservations_coordinate_builder_and_runner(
      GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    var level = h.getLevel();
    var project = r.site.project();
    Lumberton builder = worker(h, r, WorkerJob.BUILDINGTON, new BlockPos(20, 1, 18));
    builder.setNoAi(true);
    project.claim(builder);
    var staged = materialsChest(h, project, r.site.getBlockPos().east(6));
    BlockPos shed = r.site.getBlockPos().west(5);
    level.setBlock(shed, Blocks.CHEST.defaultBlockState(), 3);
    r.site.chests.add(shed);
    r.site.storageComplete = true;
    var local = Storage.handler(level, shed, r.site);
    int required = project.remaining(level).get(Items.OAK_PLANKS);
    net.minecraftforge.items.ItemHandlerHelper.insertItem(
        local, new ItemStack(Items.OAK_PLANKS, required), false);
    BlockPos remote = h.absolutePos(new BlockPos(4, 1, 15));
    level.setBlock(remote, Automatons.TOTEM.get().defaultBlockState(), 3);
    Station depot = (Station) level.getBlockEntity(remote);
    depot.owner = r.home.owner;
    depot.logisticsHome = r.home.identity;
    readyFixture(depot, WorksitePurpose.WAREHOUSE);
    placeWarehouseChests(level, depot);
    BlockPos source = Storage.canonical(level, depot.project().chests(level).get(0));
    depot.chests.add(source);
    depot.storageComplete = true;
    var stock = Storage.handler(level, source, depot);
    stock.insertItem(0, new ItemStack(Items.OAK_PLANKS, 32), false);
    Lumberton runner =
        worker(h, new Rig(r.home, depot), WorkerJob.RUNNERTON, new BlockPos(4, 1, 11));
    runner.setNoAi(true);
    var network = LogisticsNetwork.get(runner);
    network.refresh(level);
    var demand =
        network.demands.values().stream()
            .filter(d -> "material".equals(d.kind) && d.item == Items.OAK_PLANKS)
            .findFirst()
            .orElseThrow();
    h.assertTrue(network.neededNow(level, demand) == 0, "Courier ignored stocked Builder's Workshop");
    for (int i = 0; i < local.getSlots(); i++) local.extractItem(i, 64, false);
    var parcel = network.claim(runner);
    h.assertTrue(
        parcel != null
            && parcel.destination.pos().equals(staged.getBlockPos())
            && parcel.destination.worker() == null
            && parcel.quantity == Math.min(32, required),
        "Missing remote supplies did not reserve real construction chest");
    int reserved = parcel.quantity;
    h.assertTrue(
        project.supplies.builderNeed(builder, Items.OAK_PLANKS, required) == required - reserved,
        "Builder ignored courier reservation");
    network = LogisticsNetwork.load(network.save());
    WorldData.get(level).logistics.put(r.home.identity, network);
    network.refresh(level);
    h.assertTrue(
        project.supplies.incoming(level, Items.OAK_PLANKS, null) == reserved,
        "Reload lost incoming construction materials");
    // Late shed stock may supply only the unreserved remainder.
    net.minecraftforge.items.ItemHandlerHelper.insertItem(
        local, new ItemStack(Items.OAK_PLANKS, required), false);
    builder.moveTo(Vec3.atBottomCenterOf(staged.getBlockPos().west()));
    builder.setOnGround(true);
    project.supplies.refill(builder, Items.OAK_PLANKS);
    builder.moveTo(Vec3.atBottomCenterOf(shed.north()));
    builder.setOnGround(true);
    project.supplies.prepare(builder, r.site);
    h.assertTrue(
        builder.mining.carried(Items.OAK_PLANKS) == required - reserved,
        "Builder fetched materials already reserved by courier");
    parcel = network.parcels.get(runner.getUUID());
    demand = network.demands.get(parcel.request);
    h.assertTrue(
        network.neededForParcel(level, parcel, demand, false) == 0,
        "Courier pickup ignored late shed stock");
    // Once physically carried, the delivery stays useful and takes precedence over late stock.
    BuildingProject.move(stock, 0, runner.cargo, reserved);
    parcel.picked = reserved;
    parcel.phase = LogisticsNetwork.Phase.CARRYING;
    h.assertTrue(
        network.neededForParcel(level, parcel, demand, true) == reserved,
        "Courier counted its own cargo as already delivered");
    runner.moveTo(Vec3.atBottomCenterOf(staged.getBlockPos().north()));
    runner.setOnGround(true);
    runner.running.tick(depot);
    h.assertTrue(
        project.supplies.count(level, Items.OAK_PLANKS) == reserved && runner.cargoEmpty(),
        "Physical delivery did not reach the construction chest");
    h.assertTrue(
        builder.mining.carried(Items.OAK_PLANKS) + project.supplies.count(level, Items.OAK_PLANKS)
            == required,
        "Builder and runner duplicated the project load");
    builder.discard();
    runner.discard();
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void farm_board_persists_replant_and_releases_only_cell_claims(GameTestHelper h) {
    FarmPlan f = new FarmPlan();
    BlockPos p = h.absolutePos(new BlockPos(4, 0, 4));
    UUID a = UUID.randomUUID(), b = UUID.randomUUID();
    f.cells.add(p.asLong());
    f.replant.put(p.asLong(), Items.CARROT);
    Arrays.fill(f.crops, 2);
    f.discovered = true;
    h.assertTrue(f.claim(p, a) && !f.claim(p, b), "Shared field double claim");
    FarmPlan saved = FarmPlan.load(f.save());
    h.assertTrue(
        saved.cells.contains(p.asLong()) && saved.replant.get(p.asLong()) == Items.CARROT,
        "Pending replant lost");
    f.release(a);
    h.assertTrue(
        f.claim(p, b) && f.replant.containsKey(p.asLong()),
        "Service visit deleted pending replant");
    h.assertTrue(saved.reserves(h.getLevel()).get(Items.CARROT) == 1, "Dual-use crop not reserved");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 1500)
  public static void farmington_harvests_and_replants_existing_irregular_cells(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.FARM, true);
    BlockPos soil = h.absolutePos(new BlockPos(5, 0, 8));
    r.site.farm = new FarmPlan();
    Arrays.fill(r.site.farm.crops, 2);
    WorldData.get(h.getLevel()).farms.put(r.site.identity, r.site.farm);
    for (BlockPos p : List.of(soil, soil.east(), soil.south(2))) {
      h.getLevel()
          .setBlock(p, Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE, 7), 3);
      h.getLevel()
          .setBlock(p.above(), Blocks.CARROTS.defaultBlockState().setValue(CropBlock.AGE, 7), 3);
    }
    Lumberton w = worker(h, r, 5, new BlockPos(7, 1, 8));
    w.tools.setStackInSlot(0, new ItemStack(Items.IRON_HOE));
    w.cargo.setStackInSlot(0, new ItemStack(Items.CARROT, 3));
    h.succeedWhen(
        () -> {
          h.assertTrue(r.site.farm != null && r.site.farm.discovered, "Field not adopted");
          h.assertTrue(
              !r.site.farm.generated && r.site.farm.cells.size() == 3,
              "Irregular field replaced/expanded");
          h.assertTrue(w.mining.carried(Items.CARROT) > 3, "No real crop drops collected");
          h.assertTrue(r.site.farm.replant.isEmpty(), "Harvest left pending replant");
          h.assertTrue(
              List.of(soil, soil.east(), soil.south(2)).stream()
                  .allMatch(
                      p ->
                          h.getLevel().getBlockState(p.above()).is(Blocks.CARROTS)
                              && h.getLevel().getBlockState(p.above()).getValue(CropBlock.AGE) < 7),
              "Crops not replanted");
          w.setNoAi(true);
        });
  }

  @GameTest(template = "mine_test", timeoutTicks = 60)
  public static void five_templates_have_usable_rotated_storage_doors_and_displays(
      GameTestHelper h) {
    var l = h.getLevel();
    for (WorksitePurpose purpose : WorksitePurpose.values()) {
      if (purpose == WorksitePurpose.UNCONFIGURED) continue;
      var t = BuildingTemplate.load(l, purpose.blueprint);
      for (Direction front : Direction.Plane.HORIZONTAL) {
        // Check each layout in the same isolated footprint. A gallery of all 44
        // rotations extends beyond the 64-block fixture into neighboring tests.
        BlockPos anchor = h.absolutePos(new BlockPos(32, 2, 32));
        l.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
        Station site = (Station) l.getBlockEntity(anchor);
        site.owner = UUID.randomUUID();
        BuildingProject project = new BuildingProject();
        project.anchor = anchor;
        project.totem = site.identity;
        project.owner = site.owner;
        project.purpose = purpose;
        project.front = front;
        project.ready = true;
        for (var cell : t.cells)
          project.completed.add(t.world(anchor, front, cell.local()).asLong());
        for (var cell : t.cells)
          if (!cell.local().equals(t.anchor))
            l.setBlock(
                t.world(anchor, front, cell.local()), cell.state().rotate(t.rotationFor(front)), 2);
        for (var cell : t.cells)
          if (!cell.state().isAir()) {
            BlockPos at = t.world(anchor, front, cell.local());
            var expected = cell.state().rotate(t.rotationFor(front));
            h.assertTrue(
                Construction.matches(l.getBlockState(at), expected),
                "Rotated cell mismatch: " + purpose + " " + front + " " + cell.local());
            h.assertTrue(
                expected.canSurvive(l, at), "Unsupported fixture: " + purpose + " " + cell.local());
          }
        for (BlockPos chest : project.chests(l)) {
          var inv = project.handler(l, chest);
          h.assertTrue(
              inv != null
                  && inv.getSlots()
                      == (l.getBlockState(chest).getValue(ChestBlock.TYPE)
                              == net.minecraft.world.level.block.state.properties.ChestType.SINGLE
                          ? 27
                          : 54),
              "Unusable authored chest: " + purpose + " " + front);
          for (int slot = 0; slot < inv.getSlots(); slot++)
            h.assertTrue(inv.getStackInSlot(slot).isEmpty(), "Schematic container copied loot");
        }
        for (var display : t.frames) {
          var frame =
              new net.minecraft.world.entity.decoration.ItemFrame(
                  l,
                  t.world(anchor, front, display.local()),
                  t.rotationFor(front).rotate(display.facing()));
          frame.setItem(new ItemStack(display.item()), false);
          h.assertTrue(frame.survives(), "Display has no valid support: " + purpose + " " + front);
          l.addFreshEntity(frame);
          frame.discard();
        }
        for (var cell : t.cells)
          l.setBlock(t.world(anchor, front, cell.local()), Blocks.AIR.defaultBlockState(), 2);
        l.setBlock(anchor, Blocks.AIR.defaultBlockState(), 2);
      }
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 1800)
  public static void partial_builder_kit_keeps_project_claim_without_door_fault(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    BlockPos chest = r.site.getBlockPos().east(6);
    h.getLevel().setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
    r.site.chests.add(chest);
    var stock = Storage.handler(h.getLevel(), chest, r.site);
    net.minecraftforge.items.ItemHandlerHelper.insertItem(
        stock, new ItemStack(Automatons.HAMMER.get()), false);
    net.minecraftforge.items.ItemHandlerHelper.insertItem(stock, new ItemStack(Items.CHEST), false);
    net.minecraftforge.items.ItemHandlerHelper.insertItem(
        stock, new ItemStack(Items.COBBLESTONE, 64), false);
    Lumberton w = worker(h, r, 4, new BlockPos(17, 1, 17));
    h.runAtTickTime(
        1600,
        () -> {
          h.assertTrue(
              !r.site.project().completed.isEmpty()
                  && r.site.project().remaining(h.getLevel()).getOrDefault(Items.COBBLESTONE, 0)
                      == 0,
              "Builder waited for the full kit instead of using available cobblestone");
          h.assertTrue(
              !r.site.project().ready && !r.site.project().paused,
              "Partial kit caused a permanent construction fault");
          h.assertTrue(
              w.status().startsWith("Waiting for materials:"),
              "Missing stock was not identified: " + w.status());
          h.assertTrue(
              w.getUUID().equals(r.site.project().builder),
              "Shortage abandoned the accepted project");
          w.setNoAi(true);
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 1400)
  public static void builder_leaves_shed_north_both_hinges(GameTestHelper h) {
    builderDoor(h, Direction.NORTH);
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void pedestal_build_lists_scope_progress_and_unloaded_projects(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.BUILDER, false);
    var project = r.site.project();
    var worker = worker(h, r, WorkerJob.BUILDINGTON, new BlockPos(20, 1, 20));
    worker.setNoAi(true);
    project.claim(worker);
    worker.cargo.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 13));
    var lists = BuildMaterials.network(r.home);
    h.assertTrue(lists.size() == 1, "Pedestal omitted its active build");
    h.assertTrue(lists.equals(BuildMaterials.network(r.site)), "Workshop material counts differ from the Pedestal");
    var rows = lists.getCompound(0).getList("Rows", 10);
    boolean found = false;
    for (var value : rows) {
      var row = (CompoundTag) value;
      if (!ItemStack.of(row.getCompound("Item")).is(Items.COBBLESTONE)) continue;
      found = true;
      h.assertTrue(
          row.getInt("Have") == 13 && row.getInt("Missing") == Math.max(0, row.getInt("Left") - 13),
          "Pedestal stock counts differ from worker build list");
    }
    h.assertTrue(found, "Build materials missing");
    project.ready = true;
    h.assertTrue(BuildMaterials.network(r.home).isEmpty(), "Completed building remains active");
    h.assertTrue(BuildMaterials.network(r.site).isEmpty(), "Completed project listed at the Workshop");
    project.ready = false;
    project.paused = true;
    h.assertTrue(
        BuildMaterials.network(r.home).size() == 1, "Paused unfinished project disappeared");
    UUID own = project.home;
    project.home = UUID.randomUUID();
    h.assertTrue(BuildMaterials.network(r.home).isEmpty(), "Another network's project leaked");
    h.assertTrue(BuildMaterials.network(r.site).isEmpty(), "Workshop listed a project from another network");
    project.home = own;
    var unloaded = new BuildingProject();
    unloaded.home = r.home.identity;
    unloaded.owner = r.home.owner;
    unloaded.totem = UUID.randomUUID();
    unloaded.anchor = new BlockPos(100000, 64, 100000);
    WorldData.get(h.getLevel()).buildings.put(unloaded.totem, unloaded);
    lists = BuildMaterials.network(r.home);
    h.assertTrue(lists.equals(BuildMaterials.network(r.site)), "Workshop omitted paused or unloaded projects");
    h.assertTrue(
        lists.size() == 2 && !h.getLevel().hasChunkAt(unloaded.anchor),
        "Unloaded project was omitted or force-loaded");
    h.assertTrue(
        java.util.stream.StreamSupport.stream(lists.spliterator(), false)
            .map(v -> (CompoundTag) v)
            .anyMatch(n -> !n.getBoolean("Loaded") && n.getList("Rows", 10).isEmpty()),
        "Unloaded stock counts were invented");
    WorldData.get(h.getLevel()).buildings.remove(unloaded.totem);
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 1400)
  public static void builder_leaves_shed_south_both_hinges(GameTestHelper h) {
    builderDoor(h, Direction.SOUTH);
  }

  @GameTest(template = "empty", timeoutTicks = 1400)
  public static void builder_leaves_shed_east_both_hinges(GameTestHelper h) {
    builderDoor(h, Direction.EAST);
  }

  @GameTest(template = "empty", timeoutTicks = 1400)
  public static void builder_leaves_shed_west_both_hinges(GameTestHelper h) {
    builderDoor(h, Direction.WEST);
  }

  private static void builderDoor(GameTestHelper h, Direction front) {
    Rig rig = rig(h, WorksitePurpose.BUILDER, true);
    rig.home.recall(true);
    var level = h.getLevel();
    var project = rig.site.project();
    project.front = front;
    var template = project.template(level);
    BlockPos door = null;
    for (var cell : template.cells) {
      var at = template.world(project.anchor, front, cell.local());
      if (at.equals(project.anchor)) continue;
      var state = cell.state().rotate(BuildingTemplate.rotation(front));
      level.setBlock(at, state, 2);
      if (state.getBlock() instanceof DoorBlock
          && state.getValue(DoorBlock.HALF)
              == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) door = at;
    }
    h.assertTrue(door != null, "Builder's Workshop fixture has no door");
    final BlockPos doorway = door;
    var worker = worker(h, rig, WorkerJob.BUILDINGTON, new BlockPos(15, 1, 12));
    worker.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get()));
    final int[] crossings = {0}, opens = {0};
    final boolean[] wasOpen = {false};
    java.util.function.Consumer<net.minecraft.world.level.block.state.properties.DoorHingeSide>
        start =
            hinge -> {
              for (var at : List.of(doorway, doorway.above())) {
                var state = level.getBlockState(at);
                level.setBlock(
                    at, state.setValue(DoorBlock.HINGE, hinge).setValue(DoorBlock.OPEN, false), 2);
              }
              var inside = Vec3.atBottomCenterOf(doorway.relative(front.getOpposite(), 1));
              // Offset toward the panel: following the block center alone collides with it.
              worker.moveTo(
                  inside.add(
                      front.getAxis() == Direction.Axis.Z ? .105 : 0,
                      0,
                      front.getAxis() == Direction.Axis.X ? .105 : 0));
              worker.setDeltaMovement(Vec3.ZERO);
              worker.getNavigation().stop();
              ((WorkerMoveControl) worker.getMoveControl()).stop();
              wasOpen[0] = false;
            };
    start.accept(net.minecraft.world.level.block.state.properties.DoorHingeSide.LEFT);
    h.onEachTick(
        () -> {
          boolean open = level.getBlockState(doorway).getValue(DoorBlock.OPEN);
          if (open && !wasOpen[0]) opens[0]++;
          wasOpen[0] = open;
          h.assertTrue(
              opens[0] <= 4, "Builder repeatedly reopened the door instead of crossing: " + front);
          if (worker.distanceToSqr(Vec3.atCenterOf(rig.home.getBlockPos())) < 25
              && !worker.getBoundingBox().intersects(project.bounds(level))) {
            if (++crossings[0] == 1) {
              start.accept(net.minecraft.world.level.block.state.properties.DoorHingeSide.RIGHT);
            } else {
              h.assertTrue(opens[0] >= 2, "Builder bypassed closed shed doors");
              worker.setNoAi(true);
              h.succeed();
            }
          }
        });
  }

  @GameTest(template = "empty", timeoutTicks = 11000)
  public static void two_farmers_share_one_field_bucket_and_optional_bone_meal(GameTestHelper h) {
    // The GameTest runner's origin ticket does not entity-tick this larger remote field.
    // Keep the isolated fixture ticking; production workers never force-load chunks.
    BlockPos origin = h.absolutePos(BlockPos.ZERO);
    for (int cx = origin.getX() >> 4; cx <= (origin.getX() + 95) >> 4; cx++)
      for (int cz = origin.getZ() >> 4; cz <= (origin.getZ() + 95) >> 4; cz++)
        h.getLevel().setChunkForced(cx, cz, true);
    for (int x = 0; x < 96; x++)
      for (int z = 0; z < 96; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
    h.setBlock(new BlockPos(55, 1, 55), Automatons.PEDESTAL.get());
    h.setBlock(new BlockPos(48, 1, 48), Automatons.TOTEM.get());
    Station home = (Station) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(55, 1, 55)));
    Station site = (Station) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(48, 1, 48)));
    home.owner = UUID.randomUUID();
    home.registerHome();
    site.owner = home.owner;
    site.logisticsHome = home.identity;
    h.assertTrue(site.configure(WorksitePurpose.FARM), "Farm site setup failed");
    site.project().ready = true;
    site.farm = new FarmPlan();
    site.farm.boneMeal = false;
    Arrays.fill(site.farm.crops, 2);
    WorldData.get(h.getLevel()).farms.put(site.identity, site.farm);
    BlockPos chest = site.getBlockPos().east(7);
    h.getLevel().setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
    site.chests.add(chest);
    var stock = Storage.handler(h.getLevel(), chest, site);
    for (ItemStack stack :
        List.of(
            new ItemStack(Items.WATER_BUCKET),
            new ItemStack(Items.GLASS),
            new ItemStack(Items.CARROT, 128),
            new ItemStack(Items.BONE_MEAL, 16)))
      h.assertTrue(
          net.minecraftforge.items.ItemHandlerHelper.insertItem(stock, stack, false).isEmpty(),
          "Farm stock did not fit");
    Rig r = new Rig(home, site);
    Lumberton a = worker(h, r, 5, new BlockPos(42, 1, 51)),
        b = worker(h, r, 5, new BlockPos(43, 1, 52));
    a.tools.setStackInSlot(0, new ItemStack(Items.IRON_HOE));
    b.tools.setStackInSlot(0, new ItemStack(Items.IRON_HOE));
    boolean[] planted = {false};
    h.onEachTick(
        () -> {
          FarmPlan f = site.farm;
          if (h.getTick() % 400 == 0)
            System.out.println(
                "FARM_SHARED tick="
                    + h.getTick()
                    + " cells="
                    + f.cells.size()
                    + " first="
                    + a.status()
                    + " second="
                    + b.status()
                    + " water="
                    + f.water
                    + " diag="
                    + a.diagnostic()
                    + " nav="
                    + a.getNavigation().getPath()
                    + " navdone="
                    + a.getNavigation().isDone()
                    + " wanted="
                    + a.getMoveControl().getWantedX()
                    + ","
                    + a.getMoveControl().getWantedY()
                    + ","
                    + a.getMoveControl().getWantedZ()
                    + " reach="
                    + (f.water != null && a.inReach(f.water))
                    + " cargo="
                    + a.cargo.serializeNBT()
                    + " waterState="
                    + (f.water == null ? "none" : h.getLevel().getBlockState(f.water)));
          if (!f.generated
              || f.cells.size() != 80
              || f.cells.stream()
                  .anyMatch(
                      p -> !h.getLevel().getBlockState(BlockPos.of(p).above()).is(Blocks.CARROTS)))
            return;
          h.assertTrue(
              f.water != null && h.getLevel().getFluidState(f.water).isSource(),
              "Field not irrigated");
          Map<Item, Integer> total = new HashMap<>();
          BuildingProject.count(stock, total);
          BuildingProject.count(a.cargo, total);
          BuildingProject.count(b.cargo, total);
          for (var e :
              h.getLevel()
                  .getEntitiesOfClass(
                      net.minecraft.world.entity.item.ItemEntity.class,
                      new net.minecraft.world.phys.AABB(f.water).inflate(16)))
            total.merge(e.getItem().getItem(), e.getItem().getCount(), Integer::sum);
          h.assertTrue(
              total.getOrDefault(Items.BUCKET, 0) == 1
                  && total.getOrDefault(Items.WATER_BUCKET, 0) == 0,
              "Water bucket was duplicated/lost");
          h.assertTrue(
              a.tools.getStackInSlot(0).getDamageValue()
                      + b.tools.getStackInSlot(0).getDamageValue()
                  == 80,
              "Wrong physical hoe wear");
          if (!planted[0]) {
            h.assertTrue(
                total.getOrDefault(Items.BONE_MEAL, 0) == 16, "Disabled bone meal was consumed");
            planted[0] = true;
            f.boneMeal = true;
            return;
          }
          if (total.getOrDefault(Items.BONE_MEAL, 0) < 16) {
            a.setNoAi(true);
            b.setNoAi(true);
            h.succeed();
          }
        });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void courier_rechecks_growing_field_reserve_before_pickup(GameTestHelper h) {
    Rig r = rig(h, WorksitePurpose.FARM, true);
    r.site.farm = new FarmPlan();
    r.site.farm.defaultPlant = Items.CARROT;
    Arrays.fill(r.site.farm.crops, 2);
    WorldData.get(h.getLevel()).farms.put(r.site.identity, r.site.farm);
    for (int n = 0; n < 8; n++)
      r.site.farm.cells.add(r.site.getBlockPos().west(10).offset(n, -1, 0).asLong());
    BlockPos chest = r.site.getBlockPos().east(6);
    h.getLevel().setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
    r.site.chests.add(chest);
    var stock = Storage.handler(h.getLevel(), chest, r.site);
    net.minecraftforge.items.ItemHandlerHelper.insertItem(
        stock, new ItemStack(Items.CARROT, 96), false);
    Lumberton farmer = worker(h, r, 5, new BlockPos(16, 1, 18)),
        runner = worker(h, r, 3, new BlockPos(17, 1, 18));
    farmer.setNoAi(true);
    runner.setNoAi(true);
    var network = LogisticsNetwork.get(runner);
    network.refresh(h.getLevel());
    var parcel = new LogisticsNetwork.Parcel();
    parcel.runner = runner.getUUID();
    parcel.item = new ItemStack(Items.CARROT);
    parcel.source = new LogisticsNetwork.Endpoint(r.site.identity, chest, null);
    parcel.destination =
        new LogisticsNetwork.Endpoint(r.site.identity, farmer.blockPosition(), farmer.getUUID());
    parcel.request = "collect:reserve-test";
    parcel.quantity = 32;
    parcel.phase = LogisticsNetwork.Phase.TO_SOURCE;
    network.parcels.put(runner.getUUID(), parcel);
    r.site.farm.cells.clear();
    for (int x = 0; x < 10; x++)
      for (int z = 0; z < 8; z++)
        r.site.farm.cells.add(r.site.getBlockPos().west(12).offset(x, -1, z).asLong());
    h.assertTrue(
        network.pickupAllowance(h.getLevel(), parcel) == 16,
        "Stale parcel would consume the 80-cell replant reserve");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void idle_builder_enters_north_shed_and_resumes_new_job(GameTestHelper h) {
    idleBuilder(h, Direction.NORTH);
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void idle_builder_enters_south_shed_and_resumes_new_job(GameTestHelper h) {
    idleBuilder(h, Direction.SOUTH);
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void idle_builder_enters_east_shed_and_resumes_new_job(GameTestHelper h) {
    idleBuilder(h, Direction.EAST);
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void idle_builder_enters_west_shed_and_resumes_new_job(GameTestHelper h) {
    idleBuilder(h, Direction.WEST);
  }

  private static void idleBuilder(GameTestHelper h, Direction front) {
    idleBuilder(h, front, false);
  }

  @GameTest(template = "empty", timeoutTicks = 2400)
  public static void idle_builder_returns_from_distant_home_with_segmented_path(GameTestHelper h) {
    idleBuilder(h, Direction.NORTH, true);
  }

  private static void idleBuilder(GameTestHelper h, Direction front, boolean distant) {
    Rig r = rig(h, WorksitePurpose.BUILDER, true);
    var level = h.getLevel();
    var shed = r.site.project();
    shed.front = front;
    var template = shed.template(level);
    BlockPos door = null;
    for (var cell : template.cells) {
      BlockPos at = template.world(shed.anchor, front, cell.local());
      if (at.equals(shed.anchor)) continue;
      var state = cell.state().rotate(BuildingTemplate.rotation(front));
      level.setBlock(at, state, 2);
      shed.completed.add(at.asLong());
      if (state.getBlock() instanceof DoorBlock
          && state.getValue(DoorBlock.HALF)
              == net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) door = at;
    }
    h.assertTrue(door != null, "Shed has no door");
    var w = worker(h, r, WorkerJob.BUILDINGTON, new BlockPos(24, 1, 24));
    if (distant) {
      BlockPos origin = h.absolutePos(BlockPos.ZERO);
      for (int cx = origin.getX() >> 4; cx <= (origin.getX() + 63) >> 4; cx++)
        for (int cz = origin.getZ() >> 4; cz <= (origin.getZ() + 63) >> 4; cz++)
          h.getLevel().setChunkForced(cx, cz, true);
      for (int x = 0; x < 64; x++)
        for (int z = 0; z < 64; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
      w.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(60, 1, 60))));
    } else w.moveTo(Vec3.atBottomCenterOf(door.relative(front, 3)));
    w.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get()));
    final long[] arrived = {-1};
    final Vec3[] parked = {null};
    final BuildingProject[] request = {null};
    h.onEachTick(
        () -> {
          if (h.getTick() % 200 == 0)
            System.out.println(
                "IDLE_BUILDER "
                    + front
                    + " tick="
                    + h.getTick()
                    + " status="
                    + w.status()
                    + " pos="
                    + w.position()
                    + " door="
                    + template.cells.stream()
                        .filter(c -> c.state().getBlock() instanceof DoorBlock)
                        .map(c -> template.world(shed.anchor, front, c.local()))
                        .toList()
                    + " arrived="
                    + arrived[0]
                    + " request="
                    + (request[0] == null ? "none" : request[0].builder)
                    + " path="
                    + w.getNavigation().getPath()
                    + " done="
                    + w.getNavigation().isDone());
          if (request[0] != null) {
            if (request[0].builder == null) return;
            h.assertTrue(
                w.getUUID().equals(request[0].builder), "New construction request was abandoned");
            if (!w.getBoundingBox().intersects(shed.bounds(level))) {
              h.assertTrue(
                  w.position().distanceToSqr(parked[0]) > 9, "Builder never left the shed");
              w.setNoAi(true);
              h.succeed();
            }
            return;
          }
          if (!w.status().equals("Waiting for construction requests")) return;
          h.assertTrue(
              shed.bounds(level).deflate(1, 0, 1).contains(w.position()),
              "Waiting outside the shed: " + w.position());
          if (arrived[0] < 0) {
            arrived[0] = level.getGameTime();
            parked[0] = w.position();
          }
          h.assertTrue(w.position().distanceToSqr(parked[0]) < .04, "Idle Builder keeps pacing");
          if (level.getGameTime() - arrived[0] < 30) return;
          BlockPos anchor = h.absolutePos(new BlockPos(25, 1, 8));
          level.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
          Station target = (Station) level.getBlockEntity(anchor);
          target.owner = r.home.owner;
          target.logisticsHome = r.home.identity;
          target.purpose = WorksitePurpose.LUMBER;
          BuildingProject next = new BuildingProject();
          next.owner = target.owner;
          next.home = target.logisticsHome;
          next.totem = target.identity;
          next.anchor = anchor;
          next.purpose = target.purpose;
          next.approved = true;
          WorldData.get(level).buildings.put(target.identity, next);
          BlockPos supply = anchor.west(5);
          level.setBlock(supply, Blocks.CHEST.defaultBlockState(), 3);
          level
              .getBlockEntity(supply)
              .getPersistentData()
              .putUUID("AutomatonsConstructionChest", next.id);
          next.supplies.chest = supply;
          next.supplies.stocked = true;
          w.cargo.setStackInSlot(0, new ItemStack(Items.COBBLESTONE, 64));
          request[0] = next;
          // The next normal AI tick, not this fixture, must claim the project.
        });
  }
}
