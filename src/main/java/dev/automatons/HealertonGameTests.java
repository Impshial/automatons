package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;
import net.minecraftforge.items.*;

@GameTestHolder("automatons_infirmary")
@PrefixGameTestTemplate(false)
public final class HealertonGameTests {
  private record Rig(Station home, Station site, ServerLevel level) {}

  private record Weather(
      long day, int clear, int rain, int thunder, boolean raining, boolean thundering) {}

  private static Weather before;

  @BeforeBatch(batch = "infirmary")
  public static void workingHours(ServerLevel level) {
    var data = level.getServer().getWorldData().overworldData();
    before =
        new Weather(
            level.getDayTime(),
            data.getClearWeatherTime(),
            data.getRainTime(),
            data.getThunderTime(),
            data.isRaining(),
            data.isThundering());
    level.setDayTime(1000);
    level.setWeatherParameters(20000, 0, false, false);
    level.setRainLevel(0);
    level.setThunderLevel(0);
  }

  @AfterBatch(batch = "infirmary")
  public static void restoreWeather(ServerLevel level) {
    var data = level.getServer().getWorldData().overworldData();
    level.setDayTime(before.day());
    level.setWeatherParameters(
        before.clear(), before.rain(), before.raining(), before.thundering());
    data.setThunderTime(before.thunder());
    level.setRainLevel(before.raining() ? 1 : 0);
    level.setThunderLevel(before.thundering() ? 1 : 0);
  }

  private static Rig rig(GameTestHelper h, Direction front, boolean built) {
    var level = h.getLevel();
    for (int x = 1; x <= 32; x++)
      for (int z = 1; z <= 32; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
    h.setBlock(new BlockPos(29, 1, 29), Automatons.PEDESTAL.get());
    var home = (Station) level.getBlockEntity(h.absolutePos(new BlockPos(29, 1, 29)));
    home.owner = UUID.randomUUID();
    home.registerHome();
    h.setBlock(new BlockPos(15, 1, 15), Automatons.TOTEM.get());
    var site = (Station) level.getBlockEntity(h.absolutePos(new BlockPos(15, 1, 15)));
    site.owner = home.owner;
    site.logisticsHome = home.identity;
    site.orientation = front;
    h.assertTrue(
        site.configure(WorksitePurpose.INFIRMARY),
        "Infirmary selection failed: " + site.setupIssue);
    var p = site.project();
    var t = p.template(level);
    if (built) {
      for (var cell : t.placements()) {
        var pos = t.world(p.anchor, p.front, cell.local());
        var state = cell.state().rotate(t.rotationFor(front));
        level.setBlock(pos, state, 2);
        p.completed.add(pos.asLong());
      }
      p.ready = true;
    }
    return new Rig(home, site, level);
  }

  private static Lumberton worker(Rig r, BlockPos pos, boolean guard) {
    var w = (guard ? Automatons.GUARDINGTON : Automatons.LUMBERTON).get().create(r.level);
    w.home = r.home.getBlockPos();
    w.homeId = r.home.identity;
    w.owner = r.home.owner;
    w.homeDimension = r.level.dimension().location().toString();
    w.setJob(guard ? WorkerJob.GUARDINGTON : 0);
    w.moveTo(Vec3.atBottomCenterOf(pos));
    w.setOnGround(true);
    w.authorized = true;
    w.operating(200000);
    r.level.addFreshEntity(w);
    return w;
  }

  private static Lumberton healer(Rig r, BlockPos pos) {
    var w = worker(r, pos, false);
    w.assign(r.site);
    w.authorized = true;
    return w;
  }

  private static void stock(Rig r, ItemStack stack, int quantity) {
    for (int i = 0; i < quantity; i++) {
      var rest = stack.copy();
      for (var chest : Infirmary.storage(r.site).values())
        rest = ItemHandlerHelper.insertItem(chest, rest, false);
      if (!rest.isEmpty()) throw new AssertionError("Fixture storage full");
    }
  }

  private static void layout(GameTestHelper h, Direction front) {
    var r = rig(h, front, true);
    var p = r.site.project();
    var t = p.template(r.level);
    h.assertTrue(
        t.size.equals(new BlockPos(9, 8, 8)) && p.bounds(r.level).minY == p.anchor.getY() - 1,
        "Foundation depth");
    var entrance = BuildingEntrances.settlement(p, r.level);
    var ghost = BuildingTemplate.load(r.level, WorksitePurpose.INFIRMARY.blueprint);
    h.assertTrue(
        ghost.anchor.equals(new BlockPos(4, 1, 0))
            && ghost.world(p.anchor, front, ghost.anchor).equals(p.anchor)
            && entrance.door().equals(p.anchor.relative(front, 6))
            && ghost.feature(p.anchor, front, "door", p.anchor).equals(entrance.door()),
        "Ghost pivot or confirmed door moved in " + front);
    h.assertTrue(
        entrance.outward() == front
            && entrance.door().getY() == p.anchor.getY()
            && !p.anchor.equals(entrance.outside())
            && r.level.getBlockState(entrance.outside()).isAir(),
        "Entrance/porch alignment");
    h.assertTrue(
        Infirmary.storage(r.site).size() == 2
            && Infirmary.storage(r.site).values().stream().allMatch(hdl -> hdl.getSlots() == 54),
        "Double chests unavailable in " + front);
    h.assertTrue(
        Infirmary.fixtures(r.site, "patient_beds").stream()
            .allMatch(b -> PatientBed.valid(r.level, b)),
        "Bed halves");
    h.assertTrue(
        Infirmary.fixtures(r.site, "brewing_stands").stream()
            .allMatch(pos -> r.level.getBlockEntity(pos) instanceof BrewingStandBlockEntity),
        "Missing stands");
    h.assertTrue(
        t.materials.get(Items.WHITE_BED) == 2
            && t.materials.get(Items.OAK_DOOR) == 1
            && t.materials.get(Items.CHEST) == 4
            && t.materials.get(Items.WATER_BUCKET) == 1
            && !t.materials.containsKey(Items.BARREL),
        "Material bill");
    for (var cell : t.cells) {
      var pos = t.world(p.anchor, front, cell.local());
      h.assertTrue(
          r.level.getBlockState(pos).canSurvive(r.level, pos),
          "Unsupported " + cell.state() + " at " + pos);
    }
    h.succeed();
  }

  @GameTest(batch = "infirmary", template = "empty", timeoutTicks = 80)
  public static void independent_reserves_span_both_chests_and_saved_parcels(GameTestHelper h) {
    var r = rig(h, Direction.NORTH, true);
    var w = worker(r, r.site.getBlockPos().north(2), false);
    w.setNoAi(true);
    var map = Infirmary.storage(r.site);
    var positions = List.copyOf(map.keySet());
    var regular = Infirmary.bottle(Potions.HEALING);
    var strong = Infirmary.bottle(Potions.STRONG_HEALING);
    for (int i = 0; i < 15; i++)
      ItemHandlerHelper.insertItem(map.get(positions.get(i % 2)), regular.copy(), false);
    for (int i = 0; i < 12; i++)
      ItemHandlerHelper.insertItem(map.get(positions.get(i % 2)), strong.copy(), false);
    var net = LogisticsNetwork.get(w);
    net.refresh(r.level);
    var first = new LogisticsNetwork.Parcel();
    first.source = new LogisticsNetwork.Endpoint(r.site.identity, positions.get(0), null);
    first.destination = new LogisticsNetwork.Endpoint(r.site.identity, positions.get(1), null);
    first.item = regular;
    first.quantity = 4;
    first.runner = UUID.randomUUID();
    first.request = "test healing";
    first.touched = r.level.getGameTime();
    var other = new LogisticsNetwork.Parcel();
    other.source = first.destination;
    other.destination = first.source;
    other.item = regular;
    other.quantity = 6;
    other.runner = w.getUUID();
    other.request = first.request;
    h.assertTrue(net.pickupAllowance(r.level, other) == 6, "Expected 6 regular surplus");
    other.item = strong;
    h.assertTrue(net.pickupAllowance(r.level, other) == 3, "Expected 3 strong surplus");
    other.item = regular;
    net.parcels.put(first.runner, first);
    var restored = LogisticsNetwork.load(net.save());
    restored.refresh(r.level);
    h.assertTrue(
        restored.pickupAllowance(r.level, other) == 2,
        "Lost cross-chest parcel reservation after reload");
    var handler = map.get(positions.get(0));
    for (int i = 0; i < 3; i++)
      handler.extractItem(
          Infirmary.slot(handler, s -> Infirmary.potion(s, Potions.HEALING)), 1, false);
    h.assertTrue(
        restored.pickupAllowance(r.level, other) == 0
            && restored.pickupAllowance(r.level, first) == 3,
        "A worker or player withdrew stock after dispatch");
    other.item = strong;
    h.assertTrue(restored.pickupAllowance(r.level, other) == 3, "Strengths share a reserve");
    var medical = net.demands.values().stream().filter(d -> "site_medical".equals(d.kind)).toList();
    h.assertTrue(medical.size() == 7, "Missing brewing supply requests");
    var water = medical.stream().filter(d -> d.item == Items.POTION).findFirst().orElseThrow();
    h.assertTrue(
        net.matches(r.level, water, Infirmary.bottle(Potions.WATER))
            && !net.matches(r.level, water, regular),
        "Potion NBT ignored");
    h.succeed();
  }

  @GameTest(batch = "infirmary", template = "empty", timeoutTicks = 200)
  public static void simultaneous_visits_and_recovery_during_animation(GameTestHelper h) {
    var r = rig(h, Direction.SOUTH, true);
    var at = BuildingEntrances.settlement(r.site.project(), r.level).outside().south(3);
    var a = healer(r, at);
    var b = healer(r, at.east());
    var one = worker(r, at.west(), false);
    var two = worker(r, at.east(2), false);
    for (var w : List.of(one, two)) {
      w.setNoAi(true);
      w.setHealth(w.getMaxHealth() * .8f);
    }
    float initial = two.getHealth();
    for (var w : List.of(a, b)) w.cargo.setStackInSlot(0, Infirmary.bottle(Potions.HEALING));
    boolean[] both = {false};
    h.onEachTick(
        () -> {
          if (!both[0]
              && a.status().equals("Administering healing potion")
              && b.status().equals(a.status())) {
            one.setHealth(one.getMaxHealth());
            both[0] = true;
          }
          if (!both[0] || two.getHealth() != initial + 4) return;
          h.assertTrue(
              Infirmary.count(a.cargo, s -> Infirmary.potion(s, Potions.HEALING))
                      + Infirmary.count(b.cargo, s -> Infirmary.potion(s, Potions.HEALING))
                      + Infirmary.count(r.site, s -> Infirmary.potion(s, Potions.HEALING))
                  == 1,
              "Wasted medicine on recovered patient");
          h.succeed();
        });
  }

  @GameTest(batch = "infirmary", template = "empty", timeoutTicks = 850)
  public static void existing_stand_resumes_strong_healing(GameTestHelper h) {
    var r = rig(h, Direction.SOUTH, true);
    var at = Infirmary.fixtures(r.site, "brewing_stands").get(0);
    var be = (BrewingStandBlockEntity) r.level.getBlockEntity(at);
    for (int i = 0; i < 3; i++) be.setItem(i, Infirmary.bottle(Potions.HEALING));
    stock(r, Infirmary.bottle(Potions.HEALING), 9);
    stock(r, new ItemStack(Items.GLOWSTONE_DUST), 1);
    stock(r, new ItemStack(Items.BLAZE_POWDER), 1);
    var w = healer(r, r.site.project().at(r.level, 4, 1, 3));
    boolean[] interrupted = {false};
    h.onEachTick(
        () -> {
          if (!interrupted[0] && MedicalBrewing.time(be) > 0) {
            w.suspendWork();
            w.setNoAi(true);
            interrupted[0] = true;
            h.runAfterDelay(60, () -> w.setNoAi(false));
          }
          if (h.getTick() == 840)
            h.assertTrue(
                false, "Strong batch stalled: " + w.status() + " / " + be.saveWithoutMetadata());
          if (Infirmary.count(r.site, s -> Infirmary.potion(s, Potions.STRONG_HEALING)) < 3) return;
          h.assertTrue(
              interrupted[0]
                  && Infirmary.count(r.site, s -> Infirmary.potion(s, Potions.HEALING)) == 9,
              "Stand progress or regular reserve changed");
          h.succeed();
        });
  }

  private static Station otherSite(Rig r, BlockPos anchor, WorksitePurpose purpose) {
    r.level.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    var site = (Station) r.level.getBlockEntity(anchor);
    site.owner = r.home.owner;
    site.logisticsHome = r.home.identity;
    WorksiteGameTests.readyFixture(site, purpose);
    var p = site.project();
    p.approved = true;
    p.front = Direction.SOUTH;
    var t = p.template(r.level);
    for (var c : t.placements()) {
      var pos = t.world(anchor, p.front, c.local());
      r.level.setBlock(pos, c.state().rotate(t.rotationFor(p.front)), 2);
      p.completed.add(pos.asLong());
    }
    site.refreshStorage();
    site.changed();
    return site;
  }

  @GameTest(batch = "infirmary", template = "empty", timeoutTicks = 8500)
  public static void courier_delivers_ingredients_and_surplus_to_tower(GameTestHelper h) {
    var r = rig(h, Direction.SOUTH, true);
    for (int x = 1; x < 63; x++)
      for (int z = 1; z < 49; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
    var tower = otherSite(r, h.absolutePos(new BlockPos(36, 1, 16)), WorksitePurpose.GUARD_TOWER);
    var warehouse = otherSite(r, h.absolutePos(new BlockPos(20, 1, 38)), WorksitePurpose.WAREHOUSE);
    var p = warehouse.project();
    var chest = p.chests(r.level).get(0);
    var stock = Storage.handler(r.level, chest, warehouse);
    for (var supply : Infirmary.Supply.values())
      for (int i = 0; i < supply.target; i++)
        ItemHandlerHelper.insertItem(
            stock,
            supply == Infirmary.Supply.WATER
                ? Infirmary.bottle(Potions.WATER)
                : new ItemStack(supply.item),
            false);
    stock(r, Infirmary.bottle(Potions.HEALING), 10);
    stock(r, Infirmary.bottle(Potions.STRONG_HEALING), 10);
    var runner = worker(r, warehouse.getBlockPos().south(2), false);
    runner.assign(warehouse);
    runner.authorized = true;
    WorkerIdentity.update(runner, "Deployed");
    var net = LogisticsNetwork.get(runner);
    for (int i = 0; i < 10; i++) {
      net.changed(r.level);
      net.refresh(r.level);
    }
    h.succeedWhen(
        () -> {
          var output = Storage.handler(r.level, tower.project().chests(r.level).get(0), tower);
          h.assertTrue(
              Infirmary.count(output, s -> Infirmary.potion(s, Potions.HEALING)) == 1
                  && Infirmary.count(output, s -> Infirmary.potion(s, Potions.STRONG_HEALING)) == 1,
              "Tower delivery incomplete: " + runner.status() + " / " + net.save().get("Parcels"));
          for (var supply : Infirmary.Supply.values())
            h.assertTrue(
                Infirmary.count(r.site, supply::matches) == supply.target,
                "Missing " + supply + " / " + runner.status());
          h.assertTrue(
              Infirmary.count(r.site, s -> Infirmary.potion(s, Potions.HEALING)) == 9
                  && Infirmary.count(r.site, s -> Infirmary.potion(s, Potions.STRONG_HEALING)) == 9,
              "Reserve breached");
        });
  }

  @GameTest(batch = "infirmary", template = "empty", timeoutTicks = 260)
  public static void full_storage_and_no_glowstone_preserve_finished_batch(GameTestHelper h) {
    var r = rig(h, Direction.EAST, true);
    var stands = Infirmary.fixtures(r.site, "brewing_stands");
    var be = (BrewingStandBlockEntity) r.level.getBlockEntity(stands.get(0));
    be.setItem(0, Infirmary.bottle(Potions.HEALING));
    for (var chest : Infirmary.storage(r.site).values())
      for (int i = 0; i < chest.getSlots(); i++)
        chest.insertItem(i, new ItemStack(Items.STONE, 64), false);
    var w = healer(r, r.site.project().at(r.level, 4, 1, 3));
    h.runAfterDelay(
        50,
        () -> {
          h.assertTrue(
              Infirmary.potion(be.getItem(0), Potions.HEALING) && w.cargoEmpty(),
              "Full chests lost a dose");
          Infirmary.storage(r.site).values().iterator().next().extractItem(0, 64, false);
        });
    h.succeedWhen(
        () ->
            h.assertTrue(
                be.getItem(0).isEmpty()
                    && Infirmary.count(r.site, s -> Infirmary.potion(s, Potions.HEALING)) == 1,
                "Did not collect the finished dose when space opened"));
  }

  @GameTest(batch = "infirmary", template = "empty", timeoutTicks = 100)
  public static void rest_and_field_claims_do_not_survive_unload_or_cross_networks(
      GameTestHelper h) {
    var r = rig(h, Direction.SOUTH, true);
    var bed = Infirmary.fixtures(r.site, "patient_beds").get(0);
    var a = worker(r, bed, false);
    a.setNoAi(true);
    a.setHealth(a.getMaxHealth() - 2);
    var b = worker(r, bed, false);
    b.setNoAi(true);
    b.setHealth(b.getMaxHealth() - 2);
    a.setPos(Vec3.atBottomCenterOf(bed).add(0, .5625, 0));
    h.assertTrue(
        a.patientBed.idle() && a.patientBed.occupies(bed), "First patient did not lie down");
    h.assertTrue(b.patientBed.idle() && !b.patientBed.occupies(bed), "Two patients in one bed");
    a.discard();
    b.patientBed.release();
    b.setPos(Vec3.atBottomCenterOf(bed).add(0, .5625, 0));
    h.runAfterDelay(
        50,
        () -> {
          h.assertTrue(
              b.patientBed.idle() && b.patientBed.occupies(bed), "Removed entity kept its bed");
          b.homeId = UUID.randomUUID();
          h.assertTrue(
              !b.patientBed.idle() && !Healing.eligible(b, r.site),
              "Network departure retained service");
          r.level.removeBlock(bed, false);
          h.assertTrue(!PatientBed.valid(r.level, bed), "Destroyed bed remains available");
          h.succeed();
        });
  }

  @GameTest(batch = "infirmary", template = "empty", timeoutTicks = 600)
  public static void unreachable_guard_does_not_block_field_visit_or_cancel_forestry(
      GameTestHelper h) {
    var r = rig(h, Direction.SOUTH, true);
    var at = BuildingEntrances.settlement(r.site.project(), r.level).outside().south(5);
    var medic = healer(r, at);
    medic.cargo.setStackInSlot(0, Infirmary.bottle(Potions.HEALING));
    var trapped = worker(r, at.east(4), true);
    trapped.setNoAi(true);
    trapped.setHealth(3);
    // Guard bodies are wider than one block. Leave a 3-by-3 interior clear.
    for (int dx = -2; dx <= 2; dx++) {
      for (int dz = -2; dz <= 2; dz++) {
        if (Math.abs(dx) != 2 && Math.abs(dz) != 2) continue;
        for (int y = 0; y < 4; y++)
          r.level.setBlock(
              trapped.blockPosition().offset(dx, y, dz), Blocks.STONE.defaultBlockState(), 3);
      }
    }
    var logger = worker(r, at.west(), false);
    logger.setNoAi(true);
    logger.setJob(WorkerJob.LUMBERTON);
    logger.setHealth(logger.getMaxHealth() * .8f);
    float start = logger.getHealth();
    var log = at.west(4);
    r.level.setBlock(log, Blocks.OAK_LOG.defaultBlockState(), 3);
    var data = WorldData.get(r.level);
    h.assertTrue(data.reserve(List.of(log), logger.getUUID()), "Forestry claim unavailable");
    logger.cargo.setStackInSlot(0, new ItemStack(Items.OAK_LOG, 7));
    h.succeedWhen(
        () -> {
          h.assertTrue(
              logger.getHealth() == start + 4, "Reachable patient waiting: " + medic.status());
          h.assertTrue(
              trapped.getHealth() == 3
                  && logger.job() == WorkerJob.LUMBERTON
                  && logger.getUUID().equals(data.reservations.get(log.asLong()))
                  && logger.cargo.getStackInSlot(0).getCount() == 7,
              "Guard HP "
                  + trapped.getHealth()
                  + ". Job "
                  + logger.job()
                  + ". Claim "
                  + data.reservations.get(log.asLong())
                  + ". Cargo "
                  + logger.cargo.getStackInSlot(0));
        });
  }

  @GameTest(batch = "infirmary", template = "empty")
  public static void patient_beds_do_not_register_housing(GameTestHelper h) {
    var r = rig(h, Direction.WEST, true);
    var head = Infirmary.fixtures(r.site, "patient_beds").get(0);
    var foot = head.relative(r.level.getBlockState(head).getValue(BedBlock.FACING).getOpposite());
    PatientBed.housing(r.level, r.site.project(), true);
    h.assertTrue(r.level.getPoiManager().getType(head).isEmpty(), "Residential bed POI");
    for (var pos : List.of(head, foot)) {
      var hit =
          new net.minecraft.world.phys.BlockHitResult(
              Vec3.atCenterOf(pos), Direction.UP, pos, false);
      var use =
          new net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock(
              net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(r.level),
              net.minecraft.world.InteractionHand.MAIN_HAND,
              pos,
              hit);
      PatientBed.useBed(use);
      h.assertTrue(
          use.getUseBlock() == net.minecraftforge.eventbus.api.Event.Result.DENY,
          "Player can claim medical bed");
    }
    h.succeed();
  }

  @GameTest(batch = "infirmary", template = "empty", timeoutTicks = 1250)
  public static void surplus_regular_batch_can_be_strengthened_without_fresh_ingredients(
      GameTestHelper h) {
    var r = rig(h, Direction.SOUTH, true);
    stock(r, Infirmary.bottle(Potions.HEALING), 12);
    stock(r, new ItemStack(Items.GLOWSTONE_DUST), 1);
    stock(r, new ItemStack(Items.BLAZE_POWDER), 1);
    var w = healer(r, r.site.project().at(r.level, 4, 1, 3));
    h.succeedWhen(
        () -> {
          h.assertTrue(
              Infirmary.count(r.site, s -> Infirmary.potion(s, Potions.STRONG_HEALING)) == 3,
              "Stored potions were not strengthened: " + w.status());
          h.assertTrue(
              Infirmary.count(r.site, s -> Infirmary.potion(s, Potions.HEALING)) == 9,
              "Regular stock accounting");
        });
  }

  @GameTest(batch = "infirmary", template = "empty")
  public static void north_layout(GameTestHelper h) {
    layout(h, Direction.NORTH);
  }

  @GameTest(batch = "infirmary", template = "empty")
  public static void east_layout(GameTestHelper h) {
    layout(h, Direction.EAST);
  }

  @GameTest(batch = "infirmary", template = "empty")
  public static void south_layout(GameTestHelper h) {
    layout(h, Direction.SOUTH);
  }

  @GameTest(batch = "infirmary", template = "empty")
  public static void west_layout(GameTestHelper h) {
    layout(h, Direction.WEST);
  }

  @GameTest(batch = "infirmary", template = "empty", timeoutTicks = 1200)
  public static void build_from_paid_kit(GameTestHelper h) {
    var r = rig(h, Direction.SOUTH, false);
    buildFromSupplyChest(h, r, r.site.project());
  }

  @GameTest(batch = "infirmary", template = "empty", timeoutTicks = 1200)
  public static void resume_legacy_infirmary_at_unpaid_bed_head(GameTestHelper h) {
    var r = rig(h, Direction.WEST, false);
    var journal = r.site.project().save();
    journal.putInt("BlueprintVersion", 13);
    journal.putBoolean("SiteCleared", true);
    journal.putInt("Cursor", 239);
    var p = BuildingProject.load(journal);
    WorldData.get(r.level).buildings.put(r.site.identity, p);
    var t = p.template(r.level);
    var next = t.placements().get(p.cursor).state();
    h.assertTrue(t.anchor.equals(new BlockPos(3, 1, 7))
            && next.is(Blocks.WHITE_BED) && next.getValue(BedBlock.PART) == BedPart.HEAD,
        "Expected the saved porch layout and cursor at a bed head");
    buildFromSupplyChest(h, r, p);
  }

  private static void buildFromSupplyChest(GameTestHelper h, Rig r, BuildingProject p) {
    var pos = BuildingEntrances.settlement(p, r.level).outside().relative(p.front, 2);
    r.level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 3);
    r.level.getBlockEntity(pos).getPersistentData().putUUID("AutomatonsConstructionChest", p.id);
    p.supplies.chest = pos;
    var w = worker(r, pos.relative(p.front.getClockWise()), false);
    w.setJob(WorkerJob.BUILDINGTON);
    w.setNoAi(true);
    w.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get()));
    w.speed.set(5);
    p.claim(w);
    for (var e : p.template(r.level).materials.entrySet()) {
      int count = e.getValue();
      while (count > 0) {
        int n = Math.min(count, e.getKey().getMaxStackSize());
        h.assertTrue(
            ItemHandlerHelper.insertItem(
                    p.supplies.handler(r.level), new ItemStack(e.getKey(), n), false)
                .isEmpty(),
            "Staging capacity");
        count -= n;
      }
    }
    h.onEachTick(
        () -> {
          if (p.clearSite(w, r.site)) p.tick(w, r.site);
          if (h.getTick() == 1150)
            h.assertTrue(
                p.ready,
                "Construction stalled: "
                    + p.reason
                    + " / "
                    + w.status()
                    + " / "
                    + p.remaining(r.level));
          if (!p.ready) return;
          h.assertTrue(
              Infirmary.storage(r.site).size() == 2
                  && Infirmary.fixtures(r.site, "patient_beds").stream()
                      .allMatch(b -> PatientBed.valid(r.level, b)),
              "Incomplete fixtures");
          h.assertTrue(
              w.mining.carried(Items.BUCKET) + p.supplies.count(r.level, Items.BUCKET) == 1
                  && w.mining.carried(Items.WHITE_BED) == 0
                  && w.mining.carried(Items.CAULDRON) == 0,
              "Unpaid kit");
          h.succeed();
        });
  }

  @GameTest(batch = "infirmary", template = "empty", timeoutTicks = 180)
  public static void field_treatment_prioritizes_critical_guard_preserves_charge(GameTestHelper h) {
    var r = rig(h, Direction.SOUTH, true);
    var outside = BuildingEntrances.settlement(r.site.project(), r.level).outside().south(3);
    var w = healer(r, outside);
    var mild = worker(r, outside.east(), false);
    mild.setNoAi(true);
    mild.setHealth(mild.getMaxHealth() * .7f);
    var critical = worker(r, outside.west(), true);
    critical.setHealth(10);
    critical.operating(0);
    Vec3 start = critical.position();
    float before = mild.getHealth();
    w.cargo.setStackInSlot(0, Infirmary.bottle(Potions.HEALING));
    w.cargo.setStackInSlot(1, Infirmary.bottle(Potions.STRONG_HEALING));
    h.succeedWhen(
        () -> {
          h.assertTrue(
              critical.getHealth() == 18, "Critical guard did not receive 8 HP: " + w.status());
          h.assertTrue(
              mild.getHealth() == before
                  && critical.operating() == 0
                  && start.distanceToSqr(critical.position()) < .001,
              "Priority or shutdown changed");
          h.assertTrue(
              Infirmary.count(w.cargo, s -> s.is(Items.GLASS_BOTTLE)) == 1, "Bottle accounting");
        });
  }

  @GameTest(batch = "infirmary", template = "empty", timeoutTicks = 170)
  public static void milk_and_recovered_patient(GameTestHelper h) {
    var r = rig(h, Direction.SOUTH, true);
    var outside = BuildingEntrances.settlement(r.site.project(), r.level).outside().south(3);
    var w = healer(r, outside);
    var patient = worker(r, outside.east(), false);
    patient.setNoAi(true);
    patient.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 1000));
    patient.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 1000));
    w.cargo.setStackInSlot(0, new ItemStack(Items.MILK_BUCKET));
    var before = patient.getHealth();
    h.succeedWhen(
        () -> {
          h.assertTrue(!patient.hasEffect(MobEffects.WEAKNESS), "Missing treatment: " + w.status());
          h.assertTrue(
              !patient.hasEffect(MobEffects.MOVEMENT_SPEED)
                  && patient.getHealth() == before
                  && Infirmary.count(w.cargo, s -> s.is(Items.BUCKET)) == 1,
              "Vanilla milk exchange");
        });
  }

  @GameTest(batch = "infirmary", template = "empty", timeoutTicks = 420)
  public static void idle_patient_walks_and_releases_bed_on_assignment(GameTestHelper h) {
    var r = rig(h, Direction.SOUTH, true);
    var p = r.site.project();
    var inside = p.at(r.level, 4, 1, 3);
    var w = worker(r, inside, false);
    w.setHealth(w.getMaxHealth() - 3);
    float before = w.getHealth();
    h.succeedWhen(
        () -> {
          h.assertTrue(
              w.getHealth() == before + 1 && w.patientBed.lying(),
              "Bed visit: " + w.status() + " " + w.position());
          h.assertTrue(!Healing.eligible(w, r.site), "Bed patient offered for field treatment");
          w.assign(r.site);
          h.assertTrue(
              !w.patientBed.active() && w.job() == WorkerJob.HEALERTON,
              "Assignment did not preempt the bed");
        });
  }

  @GameTest(batch = "infirmary", template = "empty", timeoutTicks = 1800)
  public static void real_brewing_without_glowstone(GameTestHelper h) {
    var r = rig(h, Direction.SOUTH, true);
    var p = r.site.project();
    stock(r, new ItemStack(Items.GLASS_BOTTLE, 3), 1);
    stock(r, new ItemStack(Items.BLAZE_POWDER), 1);
    stock(r, new ItemStack(Items.NETHER_WART), 1);
    stock(r, new ItemStack(Items.GLISTERING_MELON_SLICE), 1);
    var w = healer(r, p.at(r.level, 4, 1, 3));
    boolean[] interrupted = {false};
    h.onEachTick(
        () -> {
          var stand =
              (BrewingStandBlockEntity)
                  r.level.getBlockEntity(Infirmary.fixtures(r.site, "brewing_stands").get(0));
          if (!interrupted[0] && MedicalBrewing.time(stand) > 100) {
            w.suspendWork();
            interrupted[0] = true;
          }
          if (h.getTick() == 1750)
            h.assertTrue(
                false,
                "Brewing stalled: "
                    + w.status()
                    + " "
                    + w.cargo.serializeNBT()
                    + " "
                    + stand.saveWithoutMetadata());
          if (Infirmary.count(r.site, s -> Infirmary.potion(s, Potions.HEALING)) < 3) return;
          h.assertTrue(
              r.level.getBlockState(Infirmary.fixtures(r.site, "water").get(0)).is(Blocks.CAULDRON),
              "Free cauldron water");
          h.assertTrue(
              Infirmary.count(
                      r.site,
                      s ->
                          s.is(Items.BLAZE_POWDER)
                              || s.is(Items.NETHER_WART)
                              || s.is(Items.GLISTERING_MELON_SLICE))
                  == 0,
              "Inputs not consumed");
          h.succeed();
        });
  }
}
