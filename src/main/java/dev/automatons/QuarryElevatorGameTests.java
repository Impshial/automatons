package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_elevator")
@PrefixGameTestTemplate(false)
public final class QuarryElevatorGameTests {
  record Rig(Station site, Station home, QuarryElevatorLayout layout) {}

  @GameTest(template = "empty", batch = "elevatorGateSounds", timeoutTicks = 60)
  public static void gate_pair_sounds_once_per_transition_at_lower_dock(GameTestHelper h) {
    var rig = rig(h, Direction.EAST, 5);
    var lift = QuarryElevator.get(rig.site());
    var save = lift.saveWithoutId(new CompoundTag());
    save.putBoolean("Upper", false);
    save.putInt("Elapsed", 5);
    var motion = save.getCompound("Motion");
    motion.putBoolean("Upper", false);
    motion.putInt("Duration", 5);
    motion.putDouble("From", rig.layout().top);
    motion.putDouble("To", lift.lowerY());
    var events = new ArrayList<net.minecraft.sounds.SoundEvent>();
    var open = net.minecraft.sounds.SoundEvents.FENCE_GATE_OPEN;
    var close = net.minecraft.sounds.SoundEvents.FENCE_GATE_CLOSE;
    java.util.function.Consumer<net.minecraftforge.event.PlayLevelSoundEvent.AtPosition> listener = event -> {
      var sound = event.getSound().value();
      if (event.getLevel() == h.getLevel() && (sound == open || sound == close)) {
        var middle = lift.gatePosition(0).lerp(lift.gatePosition(1), .5).add(.5, .5, .5);
        h.assertTrue(event.getPosition().distanceToSqr(middle) < .01
            && event.getSource() == net.minecraft.sounds.SoundSource.BLOCKS, "Incorrect gate sound origin");
        events.add(sound);
      }
    };
    var bus = net.minecraftforge.common.MinecraftForge.EVENT_BUS;
    bus.addListener(net.minecraftforge.eventbus.api.EventPriority.NORMAL, false,
        net.minecraftforge.event.PlayLevelSoundEvent.AtPosition.class, listener);
    try {
      lift.load(save);
      lift.tick();
      h.assertTrue(lift.atLower() && lift.gatesOpen(), "Gates did not open on arrival");
      save = lift.saveWithoutId(new CompoundTag());
      save.putLong("Docked", h.getLevel().getGameTime() - QuarryElevator.BOARD_TICKS - 1);
      lift.load(save);
      var blocker = EntityType.PIG.create(h.getLevel());
      blocker.moveTo(lift.gatePosition(1).add(.5, 0, .5));
      h.getLevel().addFreshEntity(blocker);
      lift.tick();
      h.assertTrue(lift.gatesOpen() && events.equals(List.of(open)), "Blocked departure made a closing sound");
      blocker.discard();
      lift.tick();
      lift.tick();
      h.assertTrue(lift.moving() && !lift.gatesOpen() && events.equals(List.of(open, close)),
          "Expected one open and one close for the pair, heard " + events);
    } finally {
      bus.unregister(listener);
    }
    h.succeed();
  }

  @GameTest(template = "empty", batch = "player_elevator_calls", timeoutTicks = 400)
  public static void players_call_from_two_rows_at_either_dock(GameTestHelper h) {
    var rig = rig(h, Direction.EAST, 5);
    var lift = QuarryElevator.get(rig.site());
    var player = net.minecraftforge.common.util.FakePlayerFactory.get(h.getLevel(),
        new com.mojang.authlib.GameProfile(UUID.randomUUID(), "ElevatorCaller"));
    h.getLevel().addNewPlayer(player);
    checkCallArea(h, lift, player, rig.layout().lower, lift.lowerY() + 1);
    lift.request(player);
    boolean[] calledTop = {false};
    h.onEachTick(() -> {
      if (!calledTop[0] && lift.atLower()) {
        h.assertTrue(lift.playerAction(player) == 0, "Lower landing still offers a call after arrival");
        checkCallArea(h, lift, player, rig.layout().upper, rig.layout().top + 1);
        lift.request(player);
        var persisted = lift.saveWithoutId(new CompoundTag()).getList("PlayerCalls", Tag.TAG_COMPOUND);
        h.assertTrue(persisted.size() == 1 && persisted.getCompound(0).getBoolean("UpperDock"),
            "Surface call did not record the requested dock");
        calledTop[0] = true;
      } else if (calledTop[0] && lift.atUpper()) {
        h.assertTrue(lift.playerAction(player) == 0, "Upper landing still offers a call after arrival");
        h.getLevel().removePlayerImmediately(player, Entity.RemovalReason.DISCARDED);
        h.succeed();
      }
    });
  }

  private static void checkCallArea(GameTestHelper h, QuarryElevator lift,
      net.minecraft.server.level.ServerPlayer player, List<BlockPos> rows, int y) {
    for (int i = 0; i < rows.size(); i++) {
      player.setPos(Vec3.atBottomCenterOf(rows.get(i).atY(y)));
      h.assertTrue(lift.playerAction(player) == (i < 4 ? 1 : 0), "Incorrect call area at " + player.blockPosition());
    }
    BlockPos outer = rows.get(3).atY(y);
    BlockPos sideways = rows.get(3).subtract(rows.get(2));
    for (BlockPos outside : List.of(outer.offset(sideways), outer.above(), outer.below())) {
      player.setPos(Vec3.atBottomCenterOf(outside));
      h.assertTrue(lift.playerAction(player) == 0, "Accepted a call outside the landing at " + outside);
    }
    player.setPos(Vec3.atBottomCenterOf(outer));
  }

  static Rig rig(GameTestHelper h, Direction front, int depth) {
    return rig(h, front, depth, h.absolutePos(new BlockPos(44, 20, 44)));
  }

  static Rig rig(GameTestHelper h, Direction front, int depth, BlockPos anchor) {
    var l = h.getLevel();
    // The landing crosses chunk boundaries well outside GameTest's small default ticket.
    // Keep the entire fixture entity-ticking; production never force-loads elevator chunks.
    for (int x = (anchor.getX() - 30) >> 4; x <= (anchor.getX() + 30) >> 4; x++)
      for (int z = (anchor.getZ() - 30) >> 4; z <= (anchor.getZ() + 30) >> 4; z++)
        l.setChunkForced(x, z, true);
    // A bounded terrain volume, with all four rotated structures inside this fixture.
    for (BlockPos pos :
        BlockPos.betweenClosed(anchor.offset(-30, -depth - 6, -30), anchor.offset(30, -1, 30)))
      l.setBlock(pos, Blocks.DIRT.defaultBlockState(), 18);
    l.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 18);
    l.setBlock(anchor.offset(-28, 0, -28), Automatons.PEDESTAL.get().defaultBlockState(), 18);
    Station site = (Station) l.getBlockEntity(anchor),
        home = (Station) l.getBlockEntity(anchor.offset(-28, 0, -28));
    home.owner = UUID.randomUUID();
    home.registerHome();
    site.owner = home.owner;
    site.logisticsHome = home.identity;
    WorksiteGameTests.readyFixture(site, WorksitePurpose.QUARRY);
    BuildingProject p = site.project();
    p.front = front;
    p.approved = true;
    for (var c : p.template(l).cells) {
      BlockPos pos = p.template(l).world(anchor, front, c.local());
      if (!pos.equals(anchor))
        l.setBlock(pos, c.state().rotate(p.template(l).rotationFor(front)), 18);
      p.completed.add(pos.asLong());
    }
    QuarryElevatorLayout layout = new QuarryElevatorLayout(p, l);
    site.mine = new MinePlan();
    site.mine.quarry = QuarryPlan.create(l, p);
    site.mine.entrance = new SiteLayout(p, l).shaft();
    site.mine.forward = front;
    site.mine.stage = MinePlan.Stage.READY;
    site.mine.depotRequired = false;
    site.mine.quarry.layer = depth;
    site.mine.quarry.elevatorDepth = depth;
    for (BlockPos cell : layout.floor)
      for (int d = 1; d <= depth; d++)
        l.setBlock(cell.below(d), Blocks.AIR.defaultBlockState(), 18);
    for (int i = 0; i < 225; i++)
      for (int d = 0; d < depth; d++)
        l.setBlock(
            site.mine.quarry.cell(site.mine, i).atY(site.mine.quarry.topY - d),
            Blocks.AIR.defaultBlockState(),
            18);
    h.assertTrue(QuarryElevator.initialize(site), "Platform initialization failed");
    return new Rig(site, home, layout);
  }

  static Lumberton worker(GameTestHelper h, Rig r, int index) {
    var w = Automatons.LUMBERTON.get().create(h.getLevel());
    w.owner = r.home.owner;
    w.home = r.home.getBlockPos();
    w.homeId = r.home.identity;
    w.homeDimension = h.getLevel().dimension().location().toString();
    w.setJob(WorkerJob.QUARRYTON);
    w.setPos(Vec3.atBottomCenterOf(r.layout.upper.get(index % 4)));
    h.getLevel().addFreshEntity(w);
    w.assign(r.site);
    w.authorized = true;
    w.setNoAi(true);
    w.tools.setStackInSlot(0, new ItemStack(Items.DIAMOND_PICKAXE));
    w.tools.setStackInSlot(1, new ItemStack(Items.DIAMOND_SHOVEL));
    w.cargo.setStackInSlot(0, new ItemStack(Items.TORCH, 64));
    return w;
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void blueprint_rotation_single_paid_platform_and_reload(GameTestHelper h) {
    var r = rig(h, Direction.EAST, 0);
    var p = r.site.project();
    var lift = QuarryElevator.get(r.site);
    h.assertTrue(
        r.layout.floor.size() == 6 && r.layout.deck.getXsize() * r.layout.deck.getZsize() == 6,
        "Wrong deck dimensions");
    h.assertTrue(
        p.template(h.getLevel()).materials.get(Items.OAK_PLANKS) == 128,
        "Plank bill differs from schematic");
    h.assertTrue(
        r.layout.floor.stream().allMatch(h.getLevel()::isEmptyBlock),
        "Authoring planks were not converted");
    h.assertTrue(
        p.template(h.getLevel()).cells.stream().noneMatch(c -> c.state().is(Blocks.LADDER)),
        "Old ladder retained");
    h.assertTrue(
        QuarryElevator.initialize(r.site) && QuarryElevator.get(r.site) == lift,
        "Duplicate platform");
    var saved = BuildingProject.load(p.save());
    WorldData.get(h.getLevel()).buildings.put(r.site.identity, saved);
    h.assertTrue(QuarryElevator.get(r.site) == lift, "Reload lost platform identity");
    for (var c : saved.template(h.getLevel()).cells)
      if (r.layout.floor.contains(
          saved.template(h.getLevel()).world(saved.anchor, saved.front, c.local())))
        h.assertTrue(saved.matchesCell(h.getLevel(), c), "Builder would replace moving floor");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void short_south_round_trip(GameTestHelper h) {
    ride(h, Direction.SOUTH, 1, 1, false);
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void deep_north_shared_round_trip(GameTestHelper h) {
    ride(h, Direction.NORTH, 12, 2, false);
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void east_round_trip_reloads_mid_travel(GameTestHelper h) {
    ride(h, Direction.EAST, 6, 1, true);
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void west_four_riders_round_trip(GameTestHelper h) {
    ride(h, Direction.WEST, 4, 4, false);
  }

  private static void ride(
      GameTestHelper h, Direction front, int depth, int count, boolean reload) {
    Rig r = rig(h, front, depth);
    List<UUID> ids = new ArrayList<>();
    for (int i = 0; i < count; i++) ids.add(worker(h, r, i).getUUID());
    int[] stage = {0};
    long[] landed = {0};
    boolean[] reloaded = {false};
    double[] previous = {r.layout.top};
    int[] fractional = {0};
    Set<String> trips = new HashSet<>();
    int[] peak = {0};
    h.onEachTick(
        () -> {
          var lift = QuarryElevator.get(r.site);
          List<Lumberton> workers =
              ids.stream().map(id -> (Lumberton) h.getLevel().getEntity(id)).toList();
          h.assertTrue(
              lift != null && workers.stream().noneMatch(Objects::isNull),
              "Lift or passenger disappeared");
          if (lift.moving()) {
            String key =
                (lift.getY() < previous[0] ? "down" : "up")
                    + (lift.getPassengers().isEmpty() ? " empty" : " loaded");
            if (Math.abs(lift.getY() - previous[0]) > .0001) trips.add(key);
            h.assertTrue(
                Math.abs(lift.getY() - previous[0]) < .25, "Deck snapped between block levels");
            if (Math.abs(lift.getY() - Math.rint(lift.getY())) > .01) fractional[0]++;
            peak[0] = Math.max(peak[0], lift.getPassengers().size());
            for (Entity passenger : lift.getPassengers())
              h.assertTrue(
                  Math.abs(passenger.getY() - lift.getY() - 1) < .2, "Rider lost deck contact");
            if (reload && !reloaded[0] && h.getTick() > 60) {
              CompoundTag n = new CompoundTag();
              h.assertTrue(lift.save(n), "Lift failed save");
              for (Entity passenger : List.copyOf(lift.getPassengers())) passenger.discard();
              lift.discard();
              Entity copy = EntityType.loadEntityRecursive(n, h.getLevel(), e -> e);
              h.getLevel().addFreshEntityWithPassengers(copy);
              reloaded[0] = true;
              lift = QuarryElevator.get(r.site);
            }
          }
          previous[0] = lift.getY();
          for (var w : workers) {
            w.getNavigation().tick();
            w.getMoveControl().tick();
          }
          if (stage[0] == 0) {
            for (var w : workers) lift.travel(w, false);
            if (workers.stream()
                .allMatch(
                    w ->
                        !w.isPassenger()
                            && w.elevatorExit == null
                            && r.site.mine.quarry.contains(w.blockPosition())
                            && w.getY() < r.layout.top + .2)) {
              stage[0] = 1;
              landed[0] = h.getTick();
            }
          } else if (stage[0] == 1) {
            if (lift.atUpper() && h.getTick() - landed[0] > 60) stage[0] = 2;
          } else {
            boolean busy = false;
            for (var w : workers) busy |= lift.travel(w, true);
            if (!busy) {
              h.assertTrue(
                  trips.containsAll(List.of("down loaded", "up empty", "down empty", "up loaded")),
                  "Missing trip: " + trips);
              h.assertTrue(
                  fractional[0] > 5 && peak[0] >= Math.min(2, count), "No continuous/shared ride");
              h.assertTrue(!reload || reloaded[0], "Reload never occurred");
              h.succeed();
            }
          }
          if (h.getTick() % 100 == 0)
            System.out.println(
                "ELEVATOR "
                    + front
                    + " stage="
                    + stage[0]
                    + " y="
                    + lift.getY()
                    + " passengers="
                    + lift.getPassengers().size()
                    + " "
                    + lift.diagnostic()
                    + " workers="
                    + workers.stream()
                        .map(w -> w.position() + " exit=" + w.elevatorExit + " " + w.status())
                        .toList());
        });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void motion_profile_is_symmetric_bounded_and_distance_scaled(GameTestHelper h) {
    for (int depth : List.of(1, 2, 16, 80)) {
      int duration = QuarryElevator.travelTicks(depth);
      double previous = 0;
      for (int t = 0; t <= duration; t++) {
        double f = QuarryElevator.fraction(t, duration);
        h.assertTrue(f >= previous && f <= 1, "Nonmonotonic trip");
        h.assertTrue((f - previous) * depth < .19, "Travel exceeds speed bound");
        h.assertTrue(
            Math.abs(f + QuarryElevator.fraction(duration - t, duration) - 1) < .000001,
            "Different ascent/descent profiles");
        previous = f;
      }
    }
    h.assertTrue(
        QuarryElevator.travelTicks(1) < QuarryElevator.travelTicks(16),
        "Short trip is not shorter");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 6000)
  public static void builder_constructs_complete_quarry_from_exact_materials(GameTestHelper h) {
    Rig r = rig(h, Direction.SOUTH, 0);
    var level = h.getLevel();
    var p = r.site.project();
    QuarryElevator.get(r.site).discard();
    p.elevatorId = null;
    p.ready = false;
    p.completed.clear();
    r.site.mine = null;
    for (var cell : p.template(level).cells) {
      BlockPos pos = p.template(level).world(p.anchor, p.front, cell.local());
      if (!pos.equals(p.anchor)) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 18);
    }
    BlockPos supply = p.anchor.west(12);
    level.setBlock(supply, Blocks.CHEST.defaultBlockState(), 18);
    var chest =
        (net.minecraft.world.level.block.entity.ChestBlockEntity) level.getBlockEntity(supply);
    chest.getPersistentData().putUUID("AutomatonsConstructionChest", p.id);
    p.supplies.chest = supply;
    p.supplies.stocked = true;
    int slot = 0;
    for (var entry : p.template(level).materials.entrySet()) {
      int n = entry.getValue();
      while (n > 0) {
        int count = Math.min(n, entry.getKey().getMaxStackSize());
        chest.setItem(slot++, new ItemStack(entry.getKey(), count));
        n -= count;
      }
    }
    BlockPos workshop = p.anchor.west(24);
    level.setBlock(workshop, Automatons.TOTEM.get().defaultBlockState(), 18);
    Station home = (Station) level.getBlockEntity(workshop);
    home.owner = r.home.owner;
    home.logisticsHome = r.home.identity;
    WorksiteGameTests.readyFixture(home, WorksitePurpose.BUILDER);
    var w = Automatons.LUMBERTON.get().create(level);
    w.owner = r.home.owner;
    w.homeId = r.home.identity;
    w.home = r.home.getBlockPos();
    w.homeDimension = level.dimension().location().toString();
    w.setJob(WorkerJob.BUILDINGTON);
    w.setPos(Vec3.atBottomCenterOf(supply.north()));
    level.addFreshEntity(w);
    w.assign(home);
    w.authorized = true;
    w.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get()));
    level.setDayTime(6000);
    h.onEachTick(
        () -> {
          if (h.getTick() % 400 == 0)
            System.out.println(
                "ELEVATOR_BUILD "
                    + p.completed.size()
                    + " ready="
                    + p.ready
                    + " "
                    + w.position()
                    + " "
                    + w.status()
                    + " "
                    + w.workIssue);
          if (!p.ready) return;
          h.assertTrue(QuarryElevator.get(r.site) != null, "Completed quarry lacks elevator");
          h.assertTrue(
              w.tools.getStackInSlot(0).getDamageValue() > 0, "Builder did not perform work");
          for (var cell : p.template(level).cells)
            if (!cell.state().isAir())
              h.assertTrue(
                  p.matchesCell(level, cell),
                  "Completed quarry differs from preview: " + cell.local());
          h.assertTrue(
              w.mining.carried(Items.OAK_PLANKS) == 0,
              "Platform material was not consumed exactly once");
          var q = QuarryPlan.create(level, p);
          for (int i = 0; i < 225; i++)
            h.assertTrue(
                level.getBlockState(q.cell(newMine(r.site, q), i)).is(Blocks.DIRT),
                "Builder pre-excavated quarry terrain");
          w.setNoAi(true);
          h.succeed();
        });
  }

  private static MinePlan newMine(Station site, QuarryPlan q) {
    MinePlan m = new MinePlan();
    m.quarry = q;
    m.entrance =
        new SiteLayout(site.project(), (net.minecraft.server.level.ServerLevel) site.getLevel())
            .shaft();
    m.forward = site.project().front;
    return m;
  }

  @GameTest(template = "empty", timeoutTicks = 1600)
  public static void fifth_worker_waits_for_capacity_and_opposite_calls_are_served(
      GameTestHelper h) {
    Rig r = rig(h, Direction.SOUTH, 3);
    List<Lumberton> workers = new ArrayList<>();
    for (int i = 0; i < 5; i++) {
      var w = worker(h, r, Math.min(i, 3));
      if (i == 4) w.setPos(Vec3.atBottomCenterOf(r.layout.upper.get(4)));
      workers.add(w);
    }
    var returning = worker(h, r, 0);
    returning.setPos(Vec3.atBottomCenterOf(r.layout.lower.get(2).below(3)));
    h.onEachTick(
        () -> {
          var lift = QuarryElevator.get(r.site);
          boolean busy = false;
          for (int i = 0; i < workers.size(); i++) {
            var w = workers.get(i);
            boolean travelling = lift.travel(w, false);
            busy |= travelling;
            if (!travelling)
              WorkerMovement.walk(
                  w, r.layout.lower.get(0).below(3).south(5).east(i), "Returning to work");
            w.getNavigation().tick();
            w.getMoveControl().tick();
          }
          busy |= lift.travel(returning, true);
          returning.getNavigation().tick();
          returning.getMoveControl().tick();
          h.assertTrue(lift.getPassengers().size() <= 4, "Platform capacity exceeded");
          if (!busy) h.succeed();
          if (h.getTick() % 200 == 0)
            System.out.println(
                "LIFT_QUEUE "
                    + lift.diagnostic()
                    + " workers="
                    + workers.stream()
                        .map(w -> w.position() + " exit=" + w.elevatorExit + " " + w.status())
                        .toList()
                    + " returning="
                    + returning.position()
                    + " exit="
                    + returning.elevatorExit
                    + " "
                    + returning.status());
        });
  }

  @GameTest(template = "empty", timeoutTicks = 100)
  public static void blocked_extension_preserves_stop_tools_and_unmined_cells(GameTestHelper h) {
    Rig r = rig(h, Direction.SOUTH, 0);
    var w = worker(h, r, 0);
    var q = r.site.mine.quarry;
    for (int i = 0; i < 225; i++)
      h.getLevel().setBlock(q.cell(r.site.mine, i), Blocks.AIR.defaultBlockState(), 18);
    w.setPos(Vec3.atBottomCenterOf(r.layout.lower.get(0).atY(q.topY)));
    q.done.set(0, 225);
    BlockPos blocker = r.layout.floor.get(4).below();
    h.getLevel().setBlock(blocker, Blocks.BEDROCK.defaultBlockState(), 18);
    h.onEachTick(() -> w.mining.tick(r.site));
    h.runAfterDelay(
        80,
        () -> {
          h.assertTrue(q.elevatorDepth == 0 && q.layer == 0, "Blocked shaft activated deeper stop");
          h.assertTrue(
              h.getLevel().getBlockState(blocker).is(Blocks.BEDROCK), "Unbreakable block changed");
          h.assertTrue(QuarryElevator.get(r.site).atUpper(), "Blocked extension moved platform");
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 24000)
  public static void complete_two_layers_through_mining_and_return(GameTestHelper h) {
    Rig r = rig(h, Direction.SOUTH, 0);
    var w = worker(h, r, 0);
    int[] phase = {0};
    w.setNoAi(false);

    System.out.println(
        "QUARRY_GEOMETRY top="
            + r.layout.top
            + " lower="
            + r.layout.lower
            + " floor="
            + r.layout.floor
            + " pit="
            + r.site.mine.quarry.minimum
            + ".."
            + r.site.mine.quarry.maximum);
    h.getLevel().setDayTime(6000);
    h.onEachTick(
        () -> {
          // Isolate mining/navigation from refuelling in this long excavation fixture.
          w.operating(WorkerEnergy.CAPACITY);
          if (w.isPassenger() || w.elevatorExit != null) {
            if (h.getTick() % 1000 == 0)
              System.out.println(
                  "QUARRY_TRANSIT "
                      + w.position()
                      + " "
                      + w.elevatorExit
                      + " "
                      + QuarryElevator.get(r.site).diagnostic());
            return;
          }
          if (phase[0] == 0) {
            if (r.site.mine.quarry.layer == 2) {
              phase[0] = 1;
              r.site.recalled = true;
            }
          } else if (w.getY() >= r.layout.top + 1 - .2 && !r.layout.column(w.blockPosition())) {
            h.assertTrue(
                r.site.mine.quarry.layer == 2, "Elevator advanced independently of mining layers");
            h.assertTrue(
                w.mining.carried(Items.DIRT) == 462,
                "Two layers and lift footprint lost or duplicated drops: "
                    + w.mining.carried(Items.DIRT));
            h.assertTrue(w.getY() >= r.layout.top + 1 - .2, "Return completed below the surface");
            h.succeed();
          }
          if (h.getTick() % 500 == 0)
            System.out.println(
                "QUARRY_CYCLE layer="
                    + r.site.mine.quarry.layer
                    + " cells="
                    + r.site.mine.quarry.done.cardinality()
                    + " "
                    + w.position()
                    + " "
                    + w.mining.diagnostic()
                    + " lower="
                    + r.layout.lowerFloor(h.getLevel(), r.site.mine.quarry)
                    + " depth="
                    + r.site.mine.quarry.elevatorDepth);
        });
  }

  @GameTest(template = "empty", timeoutTicks = 1200)
  public static void two_extensions_pay_drops_and_resume_partial_excavation(GameTestHelper h) {
    Rig r = rig(h, Direction.SOUTH, 0);
    var w = worker(h, r, 0);
    var q = r.site.mine.quarry;
    for (int i = 0; i < 225; i++)
      h.getLevel().setBlock(q.cell(r.site.mine, i), Blocks.AIR.defaultBlockState(), 18);
    w.setPos(Vec3.atBottomCenterOf(r.layout.lower.get(0).atY(q.topY)));
    q.done.set(0, 225);
    boolean[] reloaded = {false};
    h.onEachTick(
        () -> {
          var plan = r.site.mine.quarry;
          w.mining.tick(r.site);
          w.getNavigation().tick();
          w.getMoveControl().tick();
          long cut =
              r.layout.floor.stream()
                  .filter(p -> h.getLevel().getBlockState(p.below()).isAir())
                  .count();
          if (!reloaded[0] && cut >= 2 && cut < 6) {
            r.site.mine = MinePlan.load(r.site.mine.save());
            reloaded[0] = true;
          }
          if (plan.elevatorDepth == 1 && plan.layer == 1) {
            for (int i = 0; i < 225; i++)
              h.getLevel().setBlock(plan.cell(r.site.mine, i), Blocks.AIR.defaultBlockState(), 18);
            plan.done.set(0, 225);
            w.setPos(Vec3.atBottomCenterOf(r.layout.lower.get(0).atY(plan.y())));
          }
          if (plan.elevatorDepth == 2) {
            h.assertTrue(reloaded[0], "No partial excavation reload");
            h.assertTrue(
                w.mining.carried(Items.DIRT) == 12,
                "Six cells per layer did not yield exactly twelve drops: "
                    + w.mining.carried(Items.DIRT));
            for (BlockPos p : r.layout.floor) {
              h.assertTrue(h.getLevel().isEmptyBlock(p.below(2)), "Unfinished extension");
              h.assertTrue(
                  h.getLevel().getBlockState(p.below(3)).is(Blocks.DIRT),
                  "Excavated more than one layer");
            }
            h.succeed();
          }
          if (h.getTick() % 100 == 0)
            System.out.println(
                "EXTENSION "
                    + plan.elevatorDepth
                    + " "
                    + w.position()
                    + " "
                    + w.status()
                    + " dirt="
                    + w.mining.carried(Items.DIRT));
        });
  }
}
