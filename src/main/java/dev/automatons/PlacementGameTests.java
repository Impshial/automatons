package dev.automatons;

import dev.luminancy.Luminall;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.*;

/** Placement transactions and the first-settlement construction sequence. */
@GameTestHolder("automatons_placement")
@PrefixGameTestTemplate(false)
public final class PlacementGameTests {
  private static int serial;

  private static final class Fixture implements AutoCloseable {
    final GameTestHelper h;
    final ServerPlayer p;
    final BlockPos anchor;
    long sequence;

    Fixture(GameTestHelper h) { this(h,false); }

    Fixture(GameTestHelper h, boolean newVillage) {
      this.h = h;
      anchor = new BlockPos(1000 + 512 * ++serial, 80, 1000);
      for (int x = -2; x <= 2; x++)
        for (int z = -2; z <= 2; z++)
          h.getLevel().getChunk((anchor.getX() >> 4) + x, (anchor.getZ() >> 4) + z);
      p =
          FakePlayerFactory.get(
              h.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "GhostTest"));
      p.setGameMode(GameType.SURVIVAL);
      p.getAbilities().mayBuild = true;
      p.getInventory().clearContent();
      p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Automatons.TOTEM.get(), 2));
      h.getLevel().setBlock(anchor, Blocks.AIR.defaultBlockState(), 3);
      h.getLevel().setBlock(anchor.below(), Blocks.GRASS_BLOCK.defaultBlockState(), 3);
      if (newVillage) {
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Automatons.PEDESTAL.get()));
        aim();
        return;
      }
      BlockPos pedestal = anchor.offset(-28, 0, -28);
      h.getLevel().setBlock(pedestal, Automatons.PEDESTAL.get().defaultBlockState(), 3);
      Station home = (Station) h.getLevel().getBlockEntity(pedestal);
      home.owner = p.getUUID();
      home.registerHome();
      aim();
    }

    void aim() {
      p.setPos(anchor.getX() + .5, anchor.getY(), anchor.getZ() - 3);
      p.setYRot(0);
      p.setXRot((float) Math.toDegrees(Math.atan2(p.getEyeY() - (anchor.getY() + .55), 3.5)));
    }

    TotemPlacement.Session s() {
      return TotemPlacement.session(p);
    }

    void begin() {
      h.assertTrue(
          TotemPlacement.begin(p, p.getMainHandItem(), anchor, Direction.NORTH), "Could not begin");
    }

    void action(int op) {
      action(op, 0, anchor, Direction.NORTH, false);
    }

    void action(int op, int purpose, BlockPos at, Direction front, boolean reposition) {
      var s = s();
      TotemPlacement.handle(
          p,
          new TotemPlacement.Action(
              s.token, ++sequence, s.revision, op, purpose, at, front, reposition));
    }

    void select(WorksitePurpose purpose) {
      action(TotemPlacement.SELECT, purpose.ordinal(), anchor, Direction.NORTH, false);
    }

    void click() {
      action(TotemPlacement.RELEASE);
      action(TotemPlacement.PRESS);
    }

    int items() {
      return p.getInventory().countItem(Automatons.TOTEM.get().asItem());
    }

    @Override
    public void close() {
      TotemPlacement.cancel(p);
      var data = WorldData.get(h.getLevel());
      for (var plan : new ArrayList<>(data.buildings.values()))
        if (p.getUUID().equals(plan.owner))
          WorksiteCleanup.removeSite(h.getLevel(), plan.totem, null);
      h.getLevel().setBlock(anchor, Blocks.AIR.defaultBlockState(), 3);
    }
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void placing_a_totem_starts_and_commits_facing_away_from_the_player(GameTestHelper h) {
    for (Direction facing : Direction.Plane.HORIZONTAL) {
      try (Fixture f = new Fixture(h)) {
        f.p.setPos(Vec3.atBottomCenterOf(f.anchor.relative(facing.getOpposite(), 3)));
        f.p.setYRot(facing.toYRot());
        var ground = f.anchor.below();
        var hit = new BlockHitResult(Vec3.atCenterOf(ground).add(0, .5, 0), Direction.UP, ground, false);
        var context = new net.minecraft.world.item.context.UseOnContext(f.p, InteractionHand.MAIN_HAND, hit);
        f.p.getMainHandItem().useOn(context);
        f.select(WorksitePurpose.BUILDER);
        h.assertTrue(f.s().anchor.equals(f.anchor) && f.s().plan(f.p).front == facing,
            "Incorrect initial ghost facing for player looking " + facing);
        f.click();
        f.click();
        h.assertTrue(h.getLevel().getBlockEntity(f.anchor) instanceof Station site
                && site.orientation == facing && site.project().front == facing,
            "Confirmed worksite differs from the ghost for " + facing);
      }
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void infirmary_ghost_rotates_around_back_wall_and_confirms_at_same_anchor(
      GameTestHelper h) {
    try (Fixture f = new Fixture(h)) {
      f.begin();
      f.select(WorksitePurpose.INFIRMARY);
      for (Direction facing : Direction.Plane.HORIZONTAL) {
        f.action(TotemPlacement.MOVE, 0, f.anchor, facing, false);
        var plan = f.s().plan(f.p);
        var template = plan.template(h.getLevel());
        h.assertTrue(template.world(plan.anchor, plan.front, new BlockPos(4, 1, 0)).equals(f.anchor)
                && plan.entrance(h.getLevel()).equals(f.anchor.relative(facing, 6)),
            "Incorrect Infirmary preview geometry for " + facing);
      }
      var expectedDoor = f.s().plan(f.p).entrance(h.getLevel());
      f.click();
      f.click();
      h.assertTrue(h.getLevel().getBlockEntity(f.anchor) instanceof Station site
              && site.purpose == WorksitePurpose.INFIRMARY
              && expectedDoor.equals(site.project().entrance(h.getLevel())),
          "Confirmed Infirmary differs from the last preview");
    }
    h.succeed();
  }

  @GameTest(template="empty",timeoutTicks=80)
  public static void fresh_hall_preview_rotation_cancellation_confirmation_and_reload(GameTestHelper h) {
    var level=h.getLevel();
    try (Fixture f=new Fixture(h,true)) {
      f.begin();
      h.assertTrue(f.s().purpose==WorksitePurpose.PEDESTAL_HALL && level.isEmptyBlock(f.anchor),"Live block before confirmation");
      for (var direction:Direction.Plane.HORIZONTAL) {
        f.action(TotemPlacement.MOVE,0,f.anchor,direction,false);
        var plan=f.s().plan(f.p);
        var t=plan.template(level);
        h.assertTrue(t.anchor.equals(new BlockPos(5,1,5)) && t.size.equals(new BlockPos(12,12,12))
            && t.world(f.anchor,direction,t.anchor).equals(f.anchor),"Wrong rotated hall anchor");
        var roof=t.world(f.anchor,direction,new BlockPos(0,10,0));
        level.setBlock(roof,Blocks.OBSIDIAN.defaultBlockState(),3);
        h.assertTrue(!TotemPlacement.validate(f.p,f.s()).isEmpty(),"Roof obstruction accepted");
        level.removeBlock(roof,false);
        h.assertTrue(TotemPlacement.validate(f.p,f.s()).isEmpty(),f.s().reason);
      }
      TotemPlacement.cancel(f.p);
      h.assertTrue(f.p.getInventory().countItem(Automatons.PEDESTAL.get().asItem())==1
          && level.getBlockEntity(f.anchor)==null,"Cancel failed to return pedestal");
      f.p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Automatons.PEDESTAL.get()));
      f.begin(); f.click(); f.click();
      h.assertTrue(f.s()==null && level.getBlockEntity(f.anchor) instanceof Station,"Hall confirmation failed");
      Station live=(Station)level.getBlockEntity(f.anchor);
      var hall=live.project();
      h.assertTrue(hall!=null && hall.approved && hall.home.equals(live.identity)
          && live.owner.equals(f.p.getUUID()) && hall.reason.contains("Workshop"),"Missing network or prerequisite");
      var bill=hall.remaining(level);
      h.assertTrue(bill.get(Items.OAK_DOOR)==4 && bill.get(Items.FLOWER_POT)==4 && bill.get(Items.POPPY)==2
          && bill.get(Items.OXEYE_DAISY)==1 && bill.get(Items.DANDELION)==1
          && !bill.containsKey(Automatons.PEDESTAL.get().asItem()),"Hall survival bill");
      var id=UUID.randomUUID(); live.workers.add(id);
      live.inventory.setStackInSlot(0,new ItemStack(Automatons.HEAD.get()));
      var saved=WorldData.load(WorldData.get(level).save(new CompoundTag())).buildings.get(live.identity);
      live.load(live.saveWithoutMetadata());
      h.assertTrue(saved.home.equals(live.identity) && saved.remaining(level).equals(bill)
          && live.workers.contains(id) && live.inventory.getStackInSlot(0).is(Automatons.HEAD.get()),"Reload lost hall or pedestal data");
    }
    h.succeed();
  }

  @GameTest(template="empty",batch="hallBootstrap",timeoutTicks=3600)
  public static void first_builder_completes_workshop_then_hall_through_saved_journal(GameTestHelper h) {
    var f=new Fixture(h,true);
    var level=h.getLevel();
    var chunks = net.minecraft.world.level.ChunkPos.rangeClosed(new net.minecraft.world.level.ChunkPos(f.anchor.offset(-16,0,-16)),
        new net.minecraft.world.level.ChunkPos(f.anchor.offset(48,0,16))).toList();
    chunks.forEach(c -> level.setChunkForced(c.x,c.z,true));
    for(var p:BlockPos.betweenClosed(f.anchor.offset(-12,-1,-14),f.anchor.offset(46,-1,14)))
      level.setBlock(p,Blocks.DIRT.defaultBlockState(),2);
    f.begin(); f.click(); f.click();
    h.assertTrue(f.s()==null && level.getBlockEntity(f.anchor) instanceof Station,"Pedestal confirmation");
    var pedestal=(Station)level.getBlockEntity(f.anchor);
    var parts=List.of(Automatons.HEAD.get(),Automatons.ARM.get(),Automatons.BODY.get(),
        Automatons.ARM.get(),Automatons.LEG.get(),Automatons.LEG.get());
    for(int i=0;i<parts.size();i++)pedestal.inventory.setStackInSlot(i,new ItemStack(parts.get(i)));
    var item=WorkerIdentity.assemble(f.p,pedestal);
    var worker=Automatons.LUMBERTON.get().create(level);
    WorkerIdentity.apply(worker,item.getOrCreateTag().getCompound("Automaton"));
    worker.setPos(Vec3.atBottomCenterOf(f.anchor.east(2)));
    worker.setNoAi(true); level.addFreshEntity(worker);
    var shedPos=f.anchor.east(26);
    f.p.setPos(shedPos.getX()+.5,shedPos.getY(),shedPos.getZ()-3);
    f.p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Automatons.TOTEM.get()));
    h.assertTrue(TotemPlacement.begin(f.p,f.p.getMainHandItem(),shedPos,Direction.NORTH),"Workshop preview");
    f.select(WorksitePurpose.BUILDER);f.click();f.click();
    h.assertTrue(level.getBlockEntity(shedPos) instanceof Station,"Workshop commit");
    var shed=(Station)level.getBlockEntity(shedPos);
    shed.project().created=pedestal.project().created+1;
    worker.assign(shed);worker.speed.set(5);
    worker.tools.setStackInSlot(0,new ItemStack(Automatons.HAMMER.get()));worker.activateTool(0);
    h.assertTrue(worker.building.assignment(shed)==shed.project(),"Hall preempted first workshop");
    pedestal.inventory.setStackInSlot(0,new ItemStack(Automatons.HEAD.get()));
    UUID workerId=worker.getUUID();
    boolean[] resumed={false};
    // Both site chests contain the exact survival bill. Exercise ordinary material collection and block placement.
    for(var plan:List.of(shed.project(),pedestal.project())) {
      var bounds=plan.bounds(level);
      var chest=new BlockPos((int)bounds.maxX+1,plan.anchor.getY(),plan.anchor.getZ());
      WorksiteGameTests.materialsChest(h,plan,chest);
      plan.supplies.stocked=true;
      var handler=plan.supplies.handler(level);
      plan.remaining(level).forEach((material,n) -> {
        var left=net.minecraftforge.items.ItemHandlerHelper.insertItemStacked(handler,new ItemStack(material,n),false);
        h.assertTrue(left.isEmpty(),"Could not stage "+material);
      });
    }
    h.onEachTick(() -> {
      var hall=pedestal.project();
      var project=shed.project().ready ? hall : shed.project();
      var station=project==hall ? pedestal : shed;
      if(project==hall && !resumed[0] && hall.completed.size()>150) {
        project=BuildingProject.load(hall.save());
        WorldData.get(level).buildings.put(pedestal.identity,project);
        resumed[0]=true;
      }
      var chest=project.supplies.chest;
      if (!project.ready) {
        worker.setPos(Vec3.atBottomCenterOf(chest.east()));worker.setOnGround(true);
        if(project==hall && !project.assigned(workerId)) {
          shed.project().release(workerId);
          if(worker.building.assignment(shed)!=project) return;
        }
        if (project.clearSite(worker,station) && project.supplies.prepare(worker,station)) project.tick(worker,station);
      }
      if(pedestal.project().ready) {
        var completed=pedestal.project();
        h.assertTrue(resumed[0] && pedestal.workers.contains(workerId) && pedestal.inventory.getStackInSlot(0).is(Automatons.HEAD.get())
            && level.getBlockEntity(f.anchor)==pedestal,"Live pedestal lost during construction");
        for(var cell:completed.template(level).cells) h.assertTrue(completed.matchesCell(level,cell),"Missing hall cell "+cell.local());
        worker.discard();f.close();chunks.forEach(c -> level.setChunkForced(c.x,c.z,false));h.succeed();
      } else if(h.getTick()==3500) h.fail(project.purpose+" "+worker.status()+" cells="+project.completed.size()+" materials="+project.remaining(level));
    });
  }

  private static final String QUARRY_FLUID_ERROR = "Quarry cannot be placed over fluids.";

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void house_cycle_freeze_and_commit_match_saved_plan(GameTestHelper h) {
    var level = h.getLevel();
    try (Fixture f = new Fixture(h)) {
      f.begin();
      f.select(WorksitePurpose.HOUSE);
      HouseDesign first = f.s().houseDesign;
      for (int step : List.of(-1, 1)) {
        Set<HouseDesign> seen = EnumSet.noneOf(HouseDesign.class);
        for (int i = 0; i < HouseDesign.values().length; i++) {
          var previous = f.s().houseDesign;
          f.action(TotemPlacement.CYCLE_HOUSE, step, f.anchor, Direction.NORTH, false);
          var p = f.s().plan(f.p);
          h.assertTrue(p.houseDesign == previous.cycle(step) && seen.add(p.houseDesign), "Cycle order");
          for (var front : Direction.Plane.HORIZONTAL) {
            f.action(TotemPlacement.MOVE, 0, f.anchor, front, false);
            var t = p.template(level);
            var door = t.cells.stream().filter(c -> c.state().getBlock() instanceof DoorBlock
                && c.state().getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER)
                .findFirst().orElseThrow();
            h.assertTrue(p.entrance(level).equals(t.world(f.anchor, front, door.local()))
                && p.bounds(level).minY == f.anchor.getY()-1, "Door or floor height " + p.houseDesign);
            var saved = BuildingProject.load(p.save());
            h.assertTrue(saved.front == front && saved.anchor.equals(f.anchor) && saved.houseDesign == p.houseDesign
                && saved.remaining(level).equals(p.remaining(level)), "Reload changed the materials");
            for (var cell : t.cells) {
              var real = t.world(f.anchor, front, cell.local());
              h.assertTrue(p.bounds(level).contains(Vec3.atCenterOf(real)), "Roof outside reservation");
            }
          }
        }
        h.assertTrue(f.s().houseDesign == first, "Design cycle did not wrap");
      }
      f.action(TotemPlacement.MOVE, 0, f.anchor, Direction.EAST, false);
      f.click();
      f.action(TotemPlacement.MOVE, 0, f.anchor.north(4), Direction.WEST, false);
      f.action(TotemPlacement.CYCLE_HOUSE, 1, f.anchor, Direction.NORTH, false);
      var ghost = f.s().plan(f.p);
      h.assertTrue(f.s().frozen && ghost.anchor.equals(f.anchor) && ghost.front == Direction.EAST,
          "Cycling during inspection moved the ghost");
      f.click();
      var station = (Station) level.getBlockEntity(f.anchor);
      var built = station.project();
      h.assertTrue(f.s() == null && built.houseDesign == ghost.houseDesign && built.front == ghost.front
          && built.bounds(level).equals(ghost.bounds(level)) && built.remaining(level).equals(ghost.remaining(level)),
          "Committed a different preview");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void larger_house_revalidates_frozen_footprint_before_commit(GameTestHelper h) {
    try (Fixture f = new Fixture(h)) {
      f.begin();
      f.select(WorksitePurpose.HOUSE);
      while (f.s().houseDesign != HouseDesign.OAK_HIP)
        f.action(TotemPlacement.CYCLE_HOUSE, 1, f.anchor, Direction.NORTH, false);
      var level = h.getLevel();
      var data = WorldData.get(level);
      // Place the small house just inside the Pedestal boundary. The longer design crosses it.
      var border=new net.minecraft.world.level.ChunkPos(f.anchor);
      var edge=new BlockPos(f.anchor.getX(),f.anchor.getY(),border.getMinBlockZ()+4);
      f.action(TotemPlacement.MOVE,0,edge,Direction.NORTH,false);
      data.setHome(f.s().home,f.p.getUUID(),edge.south(128),false,true);
      f.click();
      h.assertTrue(f.s().reason.isEmpty(), "Small design rejected: " + f.s().reason);
      while (f.s().houseDesign != HouseDesign.SPRUCE_LEAN_TO)
        f.action(TotemPlacement.CYCLE_HOUSE, 1, f.anchor, Direction.NORTH, false);
      h.assertTrue(f.s().reason.contains("network"), "Cycling did not revalidate the larger roof");
      f.click();
      h.assertTrue(f.s() != null && f.s().frozen && f.s().reason.contains("network")
          && data.buildings.get(f.s().token) == null, "Invalid roof footprint committed");
      f.action(TotemPlacement.CANCEL);
      h.assertTrue(f.s() == null && f.items() == 2, "House cancellation lost the Totem");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void quarry_checks_only_the_three_surface_layers_inside_the_fence(GameTestHelper h) {
    try (Fixture f = new Fixture(h)) {
      f.begin();
      f.select(WorksitePurpose.QUARRY);
      var level = h.getLevel();
      for (Direction facing : Direction.Plane.HORIZONTAL) {
        f.action(TotemPlacement.MOVE, 0, f.anchor, facing, false);
        h.assertTrue(f.s().reason.isEmpty(), "Dry Quarry rejected for " + facing);
        var layout = new SiteLayout(f.s().plan(f.p), level);
        // Authored fence corners surround logical X=0..14, Z=10..24.
        for (var local : List.of(new BlockPos(-1, -1, 9), new BlockPos(15, 1, 9),
            new BlockPos(-1, 0, 25), new BlockPos(15, -1, 25), new BlockPos(7, 1, 17))) {
          var pos = layout.logical(local);
          level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
          h.assertTrue(TotemPlacement.validate(f.p, f.s()).equals(QUARRY_FLUID_ERROR),
              "Missed water at " + local + " facing " + facing);
          level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
        for (var local : List.of(new BlockPos(-2, 0, 17), new BlockPos(16, 0, 17),
            new BlockPos(7, 0, 8), new BlockPos(7, 0, 26),
            new BlockPos(7, -2, 17), new BlockPos(7, 2, 17))) {
          var pos = layout.logical(local);
          level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
          h.assertTrue(TotemPlacement.validate(f.p, f.s()).isEmpty(),
              "Fluid outside the placement volume at " + local + " blocked " + facing);
          level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
        }
      }
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void quarry_rejects_flowing_water_lava_waterlogging_and_modded_fluid(GameTestHelper h) {
    try (Fixture f = new Fixture(h)) {
      f.begin();
      f.select(WorksitePurpose.QUARRY);
      var level = h.getLevel();
      var layout = new SiteLayout(f.s().plan(f.p), level);
      var pos = layout.logical(new BlockPos(7, 0, 15));
      for (var state : List.of(Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 3),
          Blocks.LAVA.defaultBlockState(), Blocks.LAVA.defaultBlockState().setValue(LiquidBlock.LEVEL, 2),
          Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true),
          Luminall.LIQUID.get().defaultBlockState())) {
        level.setBlock(pos, state, 2);
        h.assertTrue(TotemPlacement.validate(f.p, f.s()).equals(QUARRY_FLUID_ERROR),
            "Accepted " + state);
      }
      var flooded = BlockPos.betweenClosed(layout.logical(new BlockPos(-1, 0, 9)),
          layout.logical(new BlockPos(15, 0, 25)));
      for (var cell : flooded) level.setBlock(cell, Blocks.WATER.defaultBlockState(), 2);
      h.assertTrue(TotemPlacement.validate(f.p, f.s()).equals(QUARRY_FLUID_ERROR),
          "Fully flooded Quarry accepted");
      for (var cell : flooded) level.setBlock(cell, Blocks.AIR.defaultBlockState(), 2);
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void quarry_rechecks_fluids_on_rotation_move_freeze_and_confirm(GameTestHelper h) {
    try (Fixture f = new Fixture(h)) {
      var level = h.getLevel();
      var water = f.anchor.north(15);
      level.setBlock(water, Blocks.WATER.defaultBlockState(), 2);
      f.begin();
      f.select(WorksitePurpose.QUARRY);
      h.assertTrue(f.s().reason.equals(QUARRY_FLUID_ERROR), "Initial wet preview accepted");
      f.action(TotemPlacement.MOVE, 0, f.anchor, Direction.SOUTH, false);
      h.assertTrue(f.s().reason.isEmpty(), "Rotated dry preview rejected");
      f.action(TotemPlacement.MOVE, 0, f.anchor.east(10), Direction.NORTH, false);
      h.assertTrue(f.s().reason.isEmpty(), "Moved dry preview rejected");
      level.setBlock(water, Blocks.AIR.defaultBlockState(), 2);
      f.action(TotemPlacement.MOVE, 0, f.anchor, Direction.NORTH, false);
      level.setBlock(water, Blocks.WATER.defaultBlockState(), 2);
      f.click();
      h.assertTrue(f.s().frozen && f.s().reason.equals(QUARRY_FLUID_ERROR), "Freeze missed new water");
      level.setBlock(water, Blocks.AIR.defaultBlockState(), 2);
      f.action(TotemPlacement.RELEASE);
      f.action(TotemPlacement.PRESS, 0, f.anchor, Direction.NORTH, true);
      h.assertTrue(!f.s().frozen && f.s().reason.isEmpty(), "Reposition retained a stale error");
      f.click();
      h.assertTrue(f.s().frozen && f.s().reason.isEmpty(), "Dry freeze failed");
      level.setBlock(water, Blocks.LAVA.defaultBlockState(), 2);
      f.click();
      h.assertTrue(f.s() != null && f.s().frozen && f.s().reason.equals(QUARRY_FLUID_ERROR)
              && level.getBlockEntity(f.anchor) == null && !WorldData.get(level).buildings.containsKey(f.s().token),
          "Late lava allowed a reservation or Totem");
      level.setBlock(water, Blocks.AIR.defaultBlockState(), 2);
      f.click();
      h.assertTrue(f.s() == null && level.getBlockEntity(f.anchor) instanceof Station site
          && site.purpose == WorksitePurpose.QUARRY && f.items() == 1, "Drained Quarry failed to commit");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void quarry_placement_refuses_an_unloaded_perimeter(GameTestHelper h) {
    try (Fixture f = new Fixture(h)) {
      f.begin();
      f.select(WorksitePurpose.QUARRY);
      var anchor = f.anchor.south(72);
      var edge = anchor.south(25);
      f.p.setPos(Vec3.atBottomCenterOf(anchor.north(3)));
      h.getLevel().getChunkAt(anchor);
      h.assertTrue(!h.getLevel().hasChunkAt(edge), "Fixture perimeter already loaded");
      f.action(TotemPlacement.MOVE, 0, anchor, Direction.SOUTH, false);
      h.assertTrue(f.s().reason.equals("Worksite area unloaded") && !h.getLevel().hasChunkAt(edge),
          "Placement accepted or loaded an unknown area");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void quarry_fluid_rule_applies_only_when_registering_a_new_site(GameTestHelper h) {
    try (Fixture f = new Fixture(h)) {
      var level = h.getLevel();
      level.setBlock(f.anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
      var station = (Station) level.getBlockEntity(f.anchor);
      station.orientation = Direction.NORTH;
      station.owner = f.p.getUUID();
      var pit = f.anchor.north(15);
      level.setBlock(pit, Blocks.WATER.defaultBlockState(), 2);
      h.assertTrue(!station.configure(WorksitePurpose.QUARRY) && station.setupIssue.equals(QUARRY_FLUID_ERROR)
          && station.project() == null, "Unconfigured Totem registered a flooded Quarry");
      level.setBlock(pit, Blocks.AIR.defaultBlockState(), 2);
      h.assertTrue(station.configure(WorksitePurpose.QUARRY), "Dry Quarry registration failed");
      var saved = BuildingProject.load(station.project().save());
      WorldData.get(level).buildings.put(station.identity, saved);
      level.setBlock(pit, Blocks.WATER.defaultBlockState(), 2);
      h.assertTrue(saved.reserve(level),
          "Placement fluid rule applied to a saved project: " + saved.reason);
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void fishing_dock_still_requires_source_water_and_confirms_over_it(GameTestHelper h) {
    try (Fixture f = new Fixture(h)) {
      f.begin();
      f.select(WorksitePurpose.FISH);
      h.assertTrue(f.s().reason.equals("Fishing dock needs a 7 by 10 area of source water"),
          "Dry Fishing Dock accepted");
      var layout = new SiteLayout(f.s().plan(f.p), h.getLevel());
      for (var cell : BlockPos.betweenClosed(layout.logical(new BlockPos(2, -2, 7)),
          layout.logical(new BlockPos(8, -2, 16)))) {
        h.getLevel().setBlock(cell, Blocks.WATER.defaultBlockState(), 2);
      }
      f.click();
      h.assertTrue(f.s().reason.isEmpty(), "Valid source water rejected: " + f.s().reason);
      f.click();
      h.assertTrue(f.s() == null && h.getLevel().getBlockEntity(f.anchor) instanceof Station site
          && site.purpose == WorksitePurpose.FISH, "Valid Fishing Dock failed to commit");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void every_schematic_uses_integer_anchor_pivot_in_all_four_rotations(
      GameTestHelper h) {
    BlockPos origin = new BlockPos(-31, 80, -17);
    for (WorksitePurpose purpose : WorksitePurpose.values()) {
      if (purpose == WorksitePurpose.UNCONFIGURED) continue;
      var t = BuildingTemplate.load(h.getLevel(), purpose.blueprint);
      for (Direction front : Direction.Plane.HORIZONTAL) {
        h.assertTrue(
            t.world(origin, front, t.anchor).equals(origin),
            "Anchor moved: " + purpose + " " + front);
        for (var cell : t.cells)
          h.assertTrue(
              t.world(origin, front, cell.local())
                  .equals(
                      origin.offset(cell.local().subtract(t.anchor).rotate(t.rotationFor(front)))),
              "Original offsets changed: " + purpose);
      }
      h.assertTrue(
          Direction.NORTH.getClockWise().getClockWise().getClockWise().getClockWise()
              == Direction.NORTH,
          "Four rotations failed");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void preview_freeze_reposition_changes_no_world_or_materials(GameTestHelper h) {
    try (Fixture f = new Fixture(h)) {
      int projects = WorldData.get(h.getLevel()).buildings.size();
      BlockPos terrain = f.anchor.offset(1, 2, 0);
      h.getLevel().setBlock(terrain, Blocks.OAK_LOG.defaultBlockState(), 3);
      f.begin();
      f.select(WorksitePurpose.LUMBER);
      h.assertTrue(
          f.items() == 1 && h.getLevel().getBlockState(f.anchor).isAir(),
          "Totem not held provisionally");
      f.action(TotemPlacement.MOVE, 0, f.anchor.offset(-1, 0, -1), Direction.WEST, false);
      h.assertTrue(
          f.s().anchor.equals(f.anchor.offset(-1, 0, -1)) && f.s().front == Direction.WEST,
          "Move did not snap/rotate");
      f.action(TotemPlacement.MOVE, 0, f.anchor, Direction.EAST, false);
      f.click();
      h.assertTrue(f.s().frozen, "First click did not freeze");
      f.action(TotemPlacement.MOVE, 0, f.anchor.offset(10, 0, 0), Direction.SOUTH, false);
      h.assertTrue(
          f.s().anchor.equals(f.anchor) && f.s().front == Direction.EAST, "Frozen preview moved");
      f.action(TotemPlacement.RELEASE);
      f.action(TotemPlacement.PRESS, 0, f.anchor, Direction.EAST, true);
      h.assertTrue(
          !f.s().frozen && f.s().purpose == WorksitePurpose.LUMBER && f.s().front == Direction.EAST,
          "Reposition lost selection/rotation");
      h.assertTrue(
          WorldData.get(h.getLevel()).buildings.size() == projects
              && h.getLevel().getBlockEntity(f.anchor) == null,
          "Preview registered a worksite");
      h.assertTrue(
          h.getLevel().getBlockState(terrain).is(Blocks.OAK_LOG), "Preview cleared terrain");
      TotemPlacement.cancel(f.p);
      TotemPlacement.cancel(f.p);
      h.assertTrue(f.items() == 2, "Cancellation duplicated or lost Totem");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void separate_release_and_totem_hit_required_before_exactly_one_commit(
      GameTestHelper h) {
    try (Fixture f = new Fixture(h)) {
      f.begin();
      f.select(WorksitePurpose.BUILDER);
      UUID token = f.s().token;
      f.action(TotemPlacement.PRESS);
      h.assertTrue(!f.s().frozen, "Initial held button froze");
      f.click();
      int frozenRevision = f.s().revision;
      f.action(TotemPlacement.PRESS);
      f.action(TotemPlacement.PRESS);
      h.assertTrue(f.s() != null && f.s().frozen, "Held/duplicate button confirmed");
      f.p.setYRot(180);
      f.click();
      h.assertTrue(
          f.s() != null && h.getLevel().getBlockState(f.anchor).isAir(),
          "Click elsewhere confirmed");
      f.aim();
      h.assertTrue(TotemPlacement.hitsTotem(f.p, f.anchor), "Fixture does not aim at Totem");
      f.action(TotemPlacement.RELEASE);
      var confirm =
          new TotemPlacement.Action(
              token,
              ++f.sequence,
              frozenRevision,
              TotemPlacement.PRESS,
              0,
              f.anchor,
              Direction.NORTH,
              false);
      TotemPlacement.handle(f.p, confirm);
      TotemPlacement.handle(f.p, confirm);
      h.assertTrue(f.s() == null && f.items() == 1, "Commit did not consume exactly one item");
      Station station = (Station) h.getLevel().getBlockEntity(f.anchor);
      h.assertTrue(
          station != null
              && f.p.getUUID().equals(station.owner)
              && station.purpose == WorksitePurpose.BUILDER
              && station.orientation == Direction.NORTH,
          "Committed Totem settings wrong");
      h.assertTrue(
          station.project() != null && !station.project().ready,
          "Existing construction was not queued");
      TotemPlacement.cancel(f.p);
      h.assertTrue(f.items() == 1, "Refunded committed Totem");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void frozen_invalid_and_late_protection_cannot_commit(GameTestHelper h) {
    try (Fixture f = new Fixture(h)) {
      f.begin();
      f.select(WorksitePurpose.LUMBER);
      f.click();
      var data = WorldData.get(h.getLevel());
      long chunk = new net.minecraft.world.level.ChunkPos(f.anchor).toLong();
      data.protection.put(chunk, UUID.randomUUID());
      try {
        f.click();
        h.assertTrue(
            f.s() != null && f.s().frozen && f.s().reason.equals("Protected area"),
            "Late protection accepted");
        h.assertTrue(
            h.getLevel().getBlockState(f.anchor).isAir(), "Invalid confirmation placed a Totem");
      } finally {
        data.protection.remove(chunk);
      }
      f.click();
      h.assertTrue(f.s() == null, "Resolved conflict did not permit confirmation");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void full_pasture_reservation_blocks_even_paused_and_at_different_elevation(
      GameTestHelper h) {
    try (Fixture f = new Fixture(h)) {
      f.begin();
      f.select(WorksitePurpose.RANCH);
      var original = f.s().plan(f.p);
      var area = original.bounds(h.getLevel());
      BuildingProject other = new BuildingProject();
      other.totem = UUID.randomUUID();
      other.owner = UUID.randomUUID();
      other.purpose = WorksitePurpose.LUMBER;
      other.anchor = BlockPos.containing(area.maxX - 2, f.anchor.getY() + 20, area.maxZ - 2);
      other.paused = true;
      var data = WorldData.get(h.getLevel());
      data.buildings.put(other.totem, other);
      try {
        h.assertTrue(
            TotemPlacement.validate(f.p, f.s()).startsWith("Overlaps Lumber Yard"),
            "Full reserved footprint not checked");
        f.click();
        h.assertTrue(
            f.s().frozen && !f.s().reason.isEmpty(), "Invalid preview cannot be inspected");
        f.click();
        h.assertTrue(f.s() != null, "Paused project overlap committed");
      } finally {
        data.buildings.remove(other.totem);
      }
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void token_ownership_stale_revision_and_remote_position_are_rejected(
      GameTestHelper h) {
    try (Fixture f = new Fixture(h)) {
      f.begin();
      f.select(WorksitePurpose.MINE);
      TotemPlacement.handle(
          f.p,
          new TotemPlacement.Action(
              UUID.randomUUID(),
              100,
              f.s().revision,
              TotemPlacement.CANCEL,
              0,
              f.anchor,
              Direction.NORTH,
              false));
      h.assertTrue(f.s() != null, "Wrong token canceled session");
      f.action(TotemPlacement.MOVE, 0, f.anchor.offset(1000, 0, 0), Direction.NORTH, false);
      h.assertTrue(f.s().anchor.equals(f.anchor), "Remote candidate accepted");
      f.click();
      f.action(TotemPlacement.RELEASE);
      TotemPlacement.handle(
          f.p,
          new TotemPlacement.Action(
              f.s().token,
              ++f.sequence,
              f.s().revision - 1,
              TotemPlacement.PRESS,
              0,
              f.anchor,
              Direction.NORTH,
              false));
      h.assertTrue(f.s() != null && f.s().frozen, "Pre-freeze revision confirmed");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void refunds_preserve_custom_item_data_and_full_inventory_drops_once(
      GameTestHelper h) {
    try (Fixture f = new Fixture(h)) {
      ItemStack item = new ItemStack(Automatons.TOTEM.get());
      item.setHoverName(net.minecraft.network.chat.Component.literal("My Quarry"));
      item.getOrCreateTag().putString("TestMarker", "retained");
      f.p.setItemInHand(InteractionHand.MAIN_HAND, item);
      f.begin();
      for (int i = 0; i < f.p.getInventory().items.size(); i++)
        f.p.getInventory().items.set(i, new ItemStack(Items.STONE, 64));
      TotemPlacement.cancel(f.p);
      TotemPlacement.cancel(f.p);
      var drops =
          h.getLevel()
              .getEntitiesOfClass(
                  ItemEntity.class,
                  f.p.getBoundingBox().inflate(3),
                  e -> e.getItem().is(Automatons.TOTEM.get().asItem()));
      h.assertTrue(
          drops.stream().mapToInt(d -> d.getItem().getCount()).sum() == 1,
          "Full inventory duplicated/lost refund");
      h.assertTrue(
          drops.get(0).getItem().getHoverName().getString().equals("My Quarry")
              && drops.get(0).getItem().getTag().getString("TestMarker").equals("retained"),
          "Item metadata lost");
      drops.forEach(ItemEntity::discard);
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void logout_death_and_reload_recovery_are_idempotent(GameTestHelper h) {
    try (Fixture f = new Fixture(h)) {
      f.begin();
      f.select(WorksitePurpose.LUMBER);
      TotemPlacement.logout(new PlayerEvent.PlayerLoggedOutEvent(f.p));
      TotemPlacement.login(new PlayerEvent.PlayerLoggedInEvent(f.p));
      h.assertTrue(f.items() == 2 && f.s() == null, "Logout/login refund wrong");
      f.begin();
      TotemPlacement.death(
          new net.minecraftforge.event.entity.living.LivingDeathEvent(
              f.p, f.p.damageSources().generic()));
      TotemPlacement.cancel(f.p);
      h.assertTrue(f.items() == 2, "Death refund wrong");
      f.begin();
      CompoundTag disk =
          f.p
              .getPersistentData()
              .getCompound(net.minecraft.world.entity.player.Player.PERSISTED_NBT_TAG)
              .copy();
      // Simulate a reload with the saved escrow but no live session; login must only refund once.
      TotemPlacement.login(new PlayerEvent.PlayerLoggedInEvent(f.p));
      TotemPlacement.login(new PlayerEvent.PlayerLoggedInEvent(f.p));
      h.assertTrue(
          disk.contains(TotemPlacement.ESCROW) && f.items() == 2 && f.s() == null,
          "Reload recovery wrong");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void creative_preview_cancel_retains_original_stack_without_extra_items(
      GameTestHelper h) {
    try (Fixture f = new Fixture(h)) {
      f.p.setGameMode(GameType.CREATIVE);
      f.begin();
      f.select(WorksitePurpose.LUMBER);
      h.assertTrue(f.items() == 2, "Creative stack debited");
      TotemPlacement.cancel(f.p);
      TotemPlacement.cancel(f.p);
      h.assertTrue(f.items() == 2, "Creative cancellation duplicated items");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void overlapping_legacy_networks_reject_shared_chunks_and_keep_explicit_links(
      GameTestHelper h) {
    try (Fixture f = new Fixture(h)) {
      BlockPos second = f.anchor.offset(28, 0, -28);
      h.getLevel().setBlock(second, Automatons.PEDESTAL.get().defaultBlockState(), 3);
      Station home = (Station) h.getLevel().getBlockEntity(second);
      home.owner = f.p.getUUID();
      home.registerHome();
      h.assertTrue(!TotemPlacement.begin(f.p,f.p.getMainHandItem(),f.anchor,Direction.NORTH)
          && f.items()==2 && f.s()==null,"Conflicting placement consumed an item or opened a preview");
      h.assertTrue(PedestalNetworks.totemIssue(h.getLevel(),f.p.getUUID(),f.anchor,null).contains("overlapping"),
          "Missing legacy conflict diagnostic");
      // The two existing identities survive. Register a tower in the second settlement's exclusive area.
      var safe=f.anchor.east(120);
      for(int x=-1;x<=1;x++) for(int z=-1;z<=1;z++) h.getLevel().getChunk((safe.getX()>>4)+x,(safe.getZ()>>4)+z);
      f.p.setPos(safe.getX()+.5,safe.getY(),safe.getZ()-3);
      h.assertTrue(TotemPlacement.begin(f.p,f.p.getMainHandItem(),safe,Direction.NORTH),"Exclusive chunk rejected");
      f.select(WorksitePurpose.GUARD_TOWER);
      f.click();
      f.click();
      h.assertTrue(f.s() == null, "Guard Tower confirmation failed");
      Station tower = (Station) h.getLevel().getBlockEntity(safe);
      h.assertTrue(
          tower.workers.isEmpty()
              && home.identity.equals(tower.logisticsHome)
              && home.identity.equals(tower.project().home),
          "Zero-worker tower missing network Build List membership");
      h.assertTrue(
          WorldData.get(h.getLevel()).siteLinks.get(tower.identity).home().equals(home.identity),
          "Unloaded membership was not registered");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void pedestal_does_not_adopt_unassigned_totems(GameTestHelper h) {
    try (Fixture f = new Fixture(h)) {
      h.getLevel().setBlock(f.anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
      Station site = (Station) h.getLevel().getBlockEntity(f.anchor);
      site.owner = f.p.getUUID();
      h.assertTrue(site.configure(WorksitePurpose.LUMBER), "Legacy fixture failed");
      Station home = (Station) h.getLevel().getBlockEntity(f.anchor.offset(-28, 0, -28));
      home.registerHome();
      h.assertTrue(
          site.logisticsHome == null && site.project().home == null,
          "Placed Pedestal adopted legacy unassigned Totem");
    }
    h.succeed();
  }
}
