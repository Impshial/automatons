package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;
import net.minecraftforge.items.ItemHandlerHelper;

@GameTestHolder("automatons_housing")
@PrefixGameTestTemplate(false)
public class HousingGameTests {
  @GameTest(template="empty")
  public static void rear_wall_placements_keep_saved_buildings_at_their_original_anchors(GameTestHelper h) {
    for (var design : HouseDesign.values())
      checkRearWall(h, WorksitePurpose.HOUSE, design, null);
    checkRearWall(h, WorksitePurpose.CRAFT, null, new BlockPos(3, 1, 1));
    checkRearWall(h, WorksitePurpose.RANCH, null, new BlockPos(1, 1, 8));
    checkRearWall(h, WorksitePurpose.LANDSCAPE, null, new BlockPos(1, 1, 0));
    checkRearWall(h, WorksitePurpose.QUARRY, null, new BlockPos(8, 1, 0));
    checkRearWall(h, WorksitePurpose.FISH, null, new BlockPos(5, 2, 0));
    h.succeed();
  }

  private static void checkRearWall(GameTestHelper h, WorksitePurpose purpose, HouseDesign design, BlockPos oldPivot) {
    var project = new BuildingProject();
    project.purpose = purpose;
    if (design != null) project.houseDesign = design;
    project.owner = UUID.randomUUID();
    project.totem = UUID.randomUUID();
    project.anchor = h.absolutePos(new BlockPos(2, 1, 2));
    var template = project.template(h.getLevel());
    var name = design == null ? purpose.blueprint : design.blueprint;
    var preview = BuildingTemplate.load(h.getLevel(), name);
    h.assertTrue(preview.anchor.equals(template.anchor) && preview.cells.equals(template.cells),
        name + " preview and build differ");
    h.assertTrue(template.cells.stream().filter(c -> c.state().is(Automatons.TOTEM.get()))
        .map(BuildingTemplate.Cell::local).toList().equals(List.of(template.anchor))
        && template.placements().stream().noneMatch(c -> c.local().equals(template.anchor)),
        name + " must use the placed totem exactly once");
    for (var front : Direction.Plane.HORIZONTAL) {
      project.front = front;
      var entrance = BuildingEntrances.settlement(project, h.getLevel());
      var outward = entrance.outward();
      var offset = entrance.door().subtract(project.anchor);
      h.assertTrue(offset.getX() * outward.getStepX() + offset.getZ() * outward.getStepZ() >= 2
          && template.feature(project.anchor, front, "totem", BlockPos.ZERO).equals(project.anchor),
          name + " rear wall or entrance incorrect facing " + front);
      for (var side : List.of(outward.getClockWise(), outward.getCounterClockWise())) {
        var expected = project.anchor.relative(side);
        h.assertTrue(template.cells.stream().anyMatch(c -> !c.state().isAir()
            && template.world(project.anchor, front, c.local()).equals(expected)), name + " rear wall gap");
      }
      for (boolean ready : List.of(false, true)) {
        var saved = project.save();
        saved.putInt("BlueprintVersion", 14);
        saved.putBoolean("Ready", ready);
        var restored = BuildingProject.load(saved);
        var legacy = restored.template(h.getLevel());
        h.assertTrue(restored.ready == ready && restored.anchor.equals(project.anchor)
            && (design == null ? legacy.anchor.equals(oldPivot)
                : BuildingEntrances.settlement(restored, h.getLevel()).door().equals(project.anchor.relative(front.getOpposite(), 2))),
            name + " moved an existing project facing " + front);
      }
    }
  }

  private static Station network(GameTestHelper h) {
    for (int x = 1; x < 35; x++)
      for (int z = 1; z < 32; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
    var pos = h.absolutePos(new BlockPos(18, 1, 27));
    var level = h.getLevel();
    level.setBlock(pos, Automatons.PEDESTAL.get().defaultBlockState(), 3);
    var home = (Station) level.getBlockEntity(pos);
    home.owner = UUID.randomUUID();
    home.registerHome();
    return home;
  }

  private static Station house(GameTestHelper h, Station home, int x, HouseDesign design, boolean finished) {
    return house(h, home, h.absolutePos(new BlockPos(x, 1, 12)), design, finished);
  }

  static Station house(GameTestHelper h, Station home, BlockPos anchor, HouseDesign design, boolean finished) {
    var level = h.getLevel();
    level.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    var site = (Station) level.getBlockEntity(anchor);
    site.owner = home.owner;
    site.logisticsHome = home.identity;
    h.assertTrue(site.configure(WorksitePurpose.HOUSE, null, design), site.setupIssue);
    var p = site.project();
    if (finished) {
      var t = p.template(level);
      for (var cell : t.placements()) {
        var pos = t.world(anchor, p.front, cell.local());
        level.setBlock(pos, cell.state().rotate(t.rotationFor(p.front)), 2);
        p.completed.add(pos.asLong());
      }
      p.ready = true;
    }
    return site;
  }

  private static Lumberton worker(ServerLevel level, Station pedestal, BlockPos pos) {
    var w = Automatons.LUMBERTON.get().create(level);
    w.owner = pedestal.owner;
    w.homeId = pedestal.identity;
    w.home = pedestal.getBlockPos();
    w.homeDimension = level.dimension().location().toString();
    w.authorized = true;
    w.moveTo(Vec3.atBottomCenterOf(pos));
    w.setOnGround(true);
    w.operating(100_000);
    level.addFreshEntity(w);
    WorkerIdentity.update(w, "Deployed");
    return w;
  }

  @GameTest(template="empty", batch="house_build", timeoutTicks=1650)
  public static void builders_finish_two_houses_and_allocate_stable_slots(GameTestHelper h) {
    var level = h.getLevel();
    var home = network(h);
    var houses = List.of(house(h, home, 9, HouseDesign.OAK_GABLE, false),
        house(h, home, 26, HouseDesign.CORNER_NOOK, false));
    var all = new ArrayList<Lumberton>();
    for (var site : houses) {
      var p = site.project();
      var pos = p.entrance(level).relative(p.front, 3);
      level.setBlock(pos, Blocks.CHEST.defaultBlockState(), 3);
      level.getBlockEntity(pos).getPersistentData().putUUID("AutomatonsConstructionChest", p.id);
      p.supplies.chest = pos;
      var w = worker(level, home, pos.east());
      all.add(w);
      w.setNoAi(true);
      w.setJob(WorkerJob.BUILDINGTON);
      w.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get()));
      w.speed.set(5);
      p.claim(w);
      for (var e : p.template(level).materials.entrySet())
        for (int remaining = e.getValue(); remaining > 0; remaining -= e.getKey().getMaxStackSize())
          h.assertTrue(ItemHandlerHelper.insertItem(p.supplies.handler(level),
              new ItemStack(e.getKey(), Math.min(remaining, e.getKey().getMaxStackSize())), false).isEmpty(),
              "House materials did not fit");
    }
    for (int i = 0; i < 3; i++) {
      var w = worker(level, home, home.getBlockPos().west(i+2));
      w.setNoAi(true);
      all.add(w);
    }
    Housing.reconcile(level);
    h.assertTrue(all.stream().noneMatch(w -> Housing.residence(w) != null), "Unfinished house assigned residents");
    h.onEachTick(() -> {
      for (int i = 0; i < houses.size(); i++) {
        var site = houses.get(i);
        var p = site.project();
        if (!p.ready && p.clearSite(all.get(i), site)) p.tick(all.get(i), site);
        if (h.getTick() == 30) WorldData.get(level).buildings.put(site.identity, BuildingProject.load(p.save()));
        if (h.getTick() == 1600) h.assertTrue(p.ready, p.houseDesign + " " + all.get(i).status() + " " + p.reason);
      }
      if (houses.stream().anyMatch(s -> !s.worksiteReady())) return;
      Set<UUID> ids = new HashSet<>();
      for (var site : houses) {
        var p = site.project();
        var t = p.template(level);
        for (var cell : t.cells)
          h.assertTrue(p.matchesExisting(level.getBlockState(t.world(p.anchor, p.front, cell.local())),
              cell.state().rotate(t.rotationFor(p.front))), "Finished house mismatch at " + cell.local());
        for (UUID id : p.residents) h.assertTrue(id != null && ids.add(id), "Missing or duplicate resident");
        WorldData.get(level).buildings.put(site.identity, BuildingProject.load(p.save()));
      }
      var unhoused = all.stream().filter(w -> !ids.contains(w.getUUID())).findFirst().orElseThrow();
      Housing.reconcile(level);
      Housing.reconcile(level);
      h.assertTrue(Housing.residence(unhoused) == null, "Reload moved an existing resident");
      var first = houses.get(0).project();
      var other = first.residents[1];
      var departing = (Lumberton) level.getEntity(first.residents[0]);
      departing.homeId = UUID.randomUUID();
      WorkerIdentity.update(departing, "Deployed");
      Housing.reconcile(level);
      h.assertTrue(first.residents[0].equals(unhoused.getUUID()) && first.residents[1].equals(other),
          "Network departure did not refill just the vacant slot");
      WorksiteCleanup.removeSite(level, first.totem, null);
      h.assertTrue(Housing.residence(unhoused) == null, "Removed house retained residents");
      all.forEach(Lumberton::discard);
      h.succeed();
    });
  }

  @GameTest(template = "empty", batch = "house_emergency", timeoutTicks = 700)
  public static void attacked_resident_visits_full_house_then_returns_home(GameTestHelper h) {
    var level = h.getLevel();
    var home = network(h);
    var near = house(h, home, 9, HouseDesign.OAK_GABLE, true).project();
    var residents = List.of(worker(level, home, Housing.restPosition(level, near, 0)),
        worker(level, home, Housing.restPosition(level, near, 1)));
    Housing.reconcile(level);
    var far = house(h, home, 26, HouseDesign.CORNER_NOOK, true).project();
    var traveler = worker(level, home, BuildingEntrances.settlement(near, level).outside().east());
    Housing.reconcile(level);
    h.assertTrue(Housing.residence(traveler) == far && residents.stream().allMatch(w -> Housing.residence(w) == near),
        "Fixture did not fill the nearby house before assigning the traveler");
    for (var w : residents) w.moveTo(Vec3.atBottomCenterOf(Housing.restPosition(w, near)));
    level.setWeatherParameters(20000, 0, false, false);
    level.setDayTime(12500);
    int[] arrival = {-1};
    h.onEachTick(() -> {
      if (h.getTick() == 6) {
        var attacker = net.minecraft.world.entity.EntityType.ZOMBIE.create(level);
        attacker.moveTo(traveler.position().add(0, 0, -2));
        attacker.setNoAi(true);
        level.addFreshEntity(attacker);
        h.assertTrue(traveler.hurt(level.damageSources().mobAttack(attacker), 1), "Attack did not land");
        attacker.discard();
      }
      if (arrival[0] < 0 && traveler.threats.stayingInside() && near.contains(level, traveler.blockPosition())) {
        h.assertTrue(!traveler.threats.restingAtHome() && traveler.operating() == 100_000,
            "Visitor received resident charge");
        arrival[0] = (int) h.getTick();
      }
      if (arrival[0] >= 0 && traveler.threats.restingAtHome()) {
        h.assertTrue(Housing.residence(traveler) == far && far.contains(level, traveler.blockPosition())
            && Arrays.asList(near.residents).containsAll(residents.stream().map(Lumberton::getUUID).toList()),
            "Emergency visit changed residency");
        level.setDayTime(24000);
        traveler.discard();
        residents.forEach(Lumberton::discard);
        h.succeed();
      }
      if (h.getTick() == 650) h.fail("Emergency route stopped at " + traveler.position()
          + " (" + traveler.status() + "), visitor arrival tick " + arrival[0]);
    });
  }

  @GameTest(template="empty", batch="house_night", timeoutTicks=700)
  public static void two_residents_walk_inside_charge_and_resume_at_sunrise(GameTestHelper h) {
    var level = h.getLevel();
    var home = network(h);
    var site = house(h, home, 17, HouseDesign.CORNER_NOOK, true);
    var entrance = BuildingEntrances.settlement(site.project(), level);
    var residents = List.of(worker(level, home, entrance.door().relative(entrance.outward(), 3).west()),
        worker(level, home, entrance.door().relative(entrance.outward(), 4).east()));
    Housing.reconcile(level);
    level.setWeatherParameters(20000, 0, false, false);
    level.setDayTime(12000);
    int[] entered = {-1};
    var journeyCharge = new HashMap<UUID, Integer>();
    residents.forEach(w -> journeyCharge.put(w.getUUID(), w.operating()));
    h.onEachTick(() -> {
      if (entered[0] < 0) {
        for (var w : residents)
          if (!w.threats.restingAtHome()) h.assertTrue(w.operating() == journeyCharge.get(w.getUUID()), "Travel earned charge");
        if (h.getTick() == 600) h.fail("Residents did not enter: " + residents.stream().map(w -> w.status()+w.position()).toList());
        if (!residents.stream().allMatch(w -> w.threats.restingAtHome())) return;
        entered[0] = (int)h.getTick();
        residents.forEach(w -> w.operating(100_000));
      } else if (h.getTick() == entered[0]+40) {
        for (var w : residents) h.assertTrue(w.operating() == 100_000 + 40*Housing.REST_MILLI_LUMINA_PER_TICK,
            "Incorrect rest credit " + w.operating());
        level.setDayTime(24000);
      } else if (h.getTick() == entered[0]+55) {
        for (var w : residents) {
          h.assertTrue(!w.threats.escaping && !w.threats.restingAtHome() && w.operating() == 100_200,
              "Daylight did not resume work or credited skipped time");
          w.discard();
        }
        h.succeed();
      }
    });
  }
}
