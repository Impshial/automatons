package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_indoor")
@PrefixGameTestTemplate(false)
public final class IndoorBehaviorGameTests {
  private static void weather(ServerLevel level, boolean rain, boolean thunder) {
    level.setWeatherParameters(0, 100000, rain, thunder);
    level.setRainLevel(rain ? 1 : 0);
    level.setThunderLevel(thunder ? 1 : 0);
  }

  @BeforeBatch(batch = "indoorDay")
  public static void day(ServerLevel level) {
    level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
    level.setDayTime(6000); weather(level, false, false);
  }

  @BeforeBatch(batch = "indoorStorm")
  public static void storm(ServerLevel level) { day(level); weather(level, true, true); }

  @AfterBatch(batch = "indoorStorm")
  public static void clearStorm(ServerLevel level) { day(level); }

  private static void drive(Lumberton w) {
    w.doors.tick();
  }

  @GameTest(template = "mine_test", batch = "indoorDay", timeoutTicks = 1000)
  public static void runners_wait_inside_separately_and_depart_for_new_request(GameTestHelper h) {
    var r = RunningGameTests.rig(h); var level = h.getLevel();
    var p = RunningGameTests.built(h, r);
    var entrance = BuildingEntrances.settlement(p, level);
    List<Lumberton> runners = new ArrayList<>(); runners.add(r.runner());
    for (int i = 0; i < 2; i++)
      runners.add(RunningGameTests.worker(level, r.home(), r.anchor(), entrance.outside().relative(entrance.outward(), 2 + i)));
    for (int i = 0; i < runners.size(); i++) {
      var w = runners.get(i); w.setNoAi(false); w.packing=true; w.speed.set(1);
      w.moveTo(Vec3.atBottomCenterOf(entrance.outside().relative(entrance.outward(), 2).relative(entrance.outward().getClockWise(), i * 2)));
      w.setOnGround(true);
    }
    int[] settled = {-1}; Lumberton[] recipient = {null};
    h.onEachTick(() -> {
      for (var w : runners) { w.running.tick(r.anchor()); drive(w); }
      if (h.getTick() == 900) h.fail("Idle/delivery stalled: " + runners.stream().map(w -> w.status() + " " + w.position()).toList());
      if (settled[0] < 0) {
        if (!runners.stream().allMatch(w -> w.status().equals("Waiting for deliveries"))) return;
        for (var w : runners) {
          h.assertTrue(p.bounds(level).deflate(1, 0, 1).contains(w.position()) && ShelterFinder.enclosed(w, w.blockPosition()),
              "Runner waited outside: " + w.position());
          h.assertTrue(entrance.outward().getAxis() == Direction.Axis.X
                  ? w.blockPosition().getZ() != entrance.door().getZ()
                  : w.blockPosition().getX() != entrance.door().getX(), "Runner blocks entrance aisle");
          for (var other : runners) if (w != other)
            h.assertTrue(w.distanceToSqr(other) > .64, "Idle runners overlap");
        }
        settled[0] = (int) h.getTick();
      }
      if (recipient[0] == null && h.getTick() - settled[0] > 45) {
        BlockPos sitePos = h.absolutePos(new BlockPos(40, 2, 12));
        level.setBlock(sitePos, Automatons.TOTEM.get().defaultBlockState(), 3);
        Station site = (Station) level.getBlockEntity(sitePos); site.owner = r.home().owner;
        recipient[0] = RunningGameTests.worker(level, r.home(), site, sitePos.south(2));
        recipient[0].setJob(WorkerJob.LUMBERTON); recipient[0].setNoAi(true);
        recipient[0].tools.setStackInSlot(0, ItemStack.EMPTY);
        WorkerIdentity.update(recipient[0], "Deployed");
        p.handler(level, p.chests(level).get(0)).insertItem(0, new ItemStack(Items.IRON_AXE), false);
        var network = LogisticsNetwork.get(r.runner());
        for (int i = 0; i < 16; i++) { network.changed(level); network.refresh(level); }
      }
      if (recipient[0] != null && recipient[0].tools.getStackInSlot(0).is(Items.IRON_AXE)) {
        h.assertTrue(runners.stream().anyMatch(w -> !p.bounds(level).contains(w.position())), "Delivery happened without leaving warehouse");
        runners.forEach(Entity::discard); recipient[0].discard(); h.succeed();
      }
    });
  }

  private static BuildingProject warehouse(GameTestHelper h, int x) {
    var level = h.getLevel(); var p = new BuildingProject();
    p.anchor = new BlockPos(x, 120, 18000); p.front = Direction.NORTH;
    p.owner = UUID.randomUUID(); p.totem = UUID.randomUUID(); p.purpose = WorksitePurpose.WAREHOUSE;
    for (int cx = (x - 20) >> 4; cx <= (x + 30) >> 4; cx++)
      for (int cz = 17970 >> 4; cz <= 18020 >> 4; cz++) level.setChunkForced(cx, cz, true);
    for (BlockPos pos : BlockPos.betweenClosed(p.anchor.offset(-12, -1, -15), p.anchor.offset(12, -1, 12)))
      level.setBlock(pos, Blocks.STONE.defaultBlockState(), 18);
    var t = p.template(level);
    for (var cell : t.cells) {
      if (cell.local().getY() == 0 && cell.state().isAir()) continue;
      level.setBlock(t.world(p.anchor, p.front, cell.local()), cell.state().rotate(t.rotationFor(p.front)), 18);
    }
    p.ready = true; WorldData.get(level).buildings.put(p.totem, p); return p;
  }

  private static Lumberton worker(ServerLevel level, BlockPos feet) {
    var w = Automatons.LUMBERTON.get().create(level);
    w.owner = UUID.randomUUID(); w.setJob(WorkerJob.RUNNERTON); w.operating(400000);
    w.packing=true; w.moveTo(Vec3.atBottomCenterOf(feet)); w.setOnGround(true);
    level.addFreshEntity(w); return w;
  }

  @GameTest(template = "empty", batch = "indoorStorm", timeoutTicks = 700)
  public static void storm_enters_holds_doors_and_resumes_only_after_weather_and_night_clear(GameTestHelper h) {
    var level = h.getLevel(); var p = warehouse(h, 18000);
    var door = BuildingEntrances.settlement(p, level).door();
    var w = worker(level, door.north(4));
    int[] arrived = {-1}; boolean[] cleared = {false};
    h.assertTrue(!Threats.afterDusk(level) && level.isThundering(), "Expected daytime thunderstorm");
    h.onEachTick(() -> {
      boolean sheltering = w.threats.tick(); drive(w);
      if (w.threats.stayingInside() && arrived[0] < 0) arrived[0] = (int) h.getTick();
      if (arrived[0] < 0) return;
      if (!cleared[0]) {
        h.assertTrue(sheltering && p.bounds(level).contains(w.position()), "Left storm shelter");
        h.assertTrue(!DoorSafety.safeToOpen(w, door), "Storm shelter reopens door");
        if (h.getTick() - arrived[0] < 60) return;
        h.assertTrue(!level.getBlockState(door).getValue(DoorBlock.OPEN), "Door remained open in storm");
        weather(level, true, false); level.setDayTime(13000);
        h.assertTrue(w.threats.tick(), "Storm ending at night released worker");
        level.setDayTime(6000); cleared[0] = true;
      } else if (!sheltering) {
        h.assertTrue(level.isRaining() && !level.isThundering(), "Fixture should retain ordinary rain");
        h.assertTrue(!w.threats.escaping && DoorSafety.safeToOpen(w, door), "Daytime rain retained shelter lock");
        w.discard(); h.succeed();
      }
    });
  }

  @GameTest(template = "empty", batch = "indoorDay", timeoutTicks = 900)
  public static void hostile_inside_shelter_causes_physical_evacuation_to_other_house(GameTestHelper h) {
    var level = h.getLevel(); var first = warehouse(h, 18200); var second = warehouse(h, 18215);
    var door = BuildingEntrances.settlement(first, level).door();
    var w = worker(level, door.north(3));
    var hostile = EntityType.HUSK.create(level); hostile.setNoAi(true);
    hostile.moveTo(Vec3.atBottomCenterOf(door.north(6))); hostile.setTarget(w); level.addFreshEntity(hostile);
    int[] arrived = {-1}; boolean[] entered = {false};
    h.onEachTick(() -> {
      w.threats.tick(); drive(w);
      if (h.getTick() == 800) h.fail("Evacuation stalled: " + w.status() + " " + w.position());
      if (arrived[0] < 0 && w.threats.stayingInside()) arrived[0] = (int) h.getTick();
      if (arrived[0] < 0) return;
      if (!entered[0]) {
        h.assertTrue(first.bounds(level).contains(w.position()), "Worker fled a safe house because hostile was outside");
        if (h.getTick() - arrived[0] < 50) return;
        hostile.moveTo(Vec3.atBottomCenterOf(first.at(level, 3, 1, 6)));
        entered[0] = true;
      } else if (w.threats.stayingInside() && second.bounds(level).contains(w.position())) {
        h.assertTrue(!first.bounds(level).contains(w.position()), "Worker retained invaded shelter");
        w.discard(); hostile.discard(); h.succeed();
      }
    });
  }

  @GameTest(template = "empty", batch = "indoorDay", timeoutTicks = 60)
  public static void guard_immediately_switches_to_unclassified_attacker_during_tower_visit(GameTestHelper h) {
    var level = h.getLevel(); var p = warehouse(h, 18400);
    BlockPos at = p.anchor.south(6);
    var guard = Automatons.GUARDINGTON.get().create(level);
    guard.owner = UUID.randomUUID(); guard.operating(400000); guard.moveTo(Vec3.atBottomCenterOf(at));
    guard.setOnGround(true); guard.tools.setStackInSlot(0, new ItemStack(Items.IRON_SWORD));
    level.addFreshEntity(guard);
    var previous = EntityType.HUSK.create(level); previous.setNoAi(true); previous.moveTo(guard.position().add(-2, 0, 0)); level.addFreshEntity(previous);
    // A neutral type stands in for a modded Mob absent from all hostile categories.
    var attacker = EntityType.COW.create(level); attacker.setNoAi(true); attacker.moveTo(guard.position().add(2, 0, 0)); level.addFreshEntity(attacker);
    h.assertTrue(!Threats.guardTarget(guard, attacker), "Fixture is already a recognized hostile");
    guard.combat.fight(previous); guard.towerVisit.active = true;
    guard.tickCount += 30;
    h.assertTrue(guard.hurt(level.damageSources().mobAttack(attacker), 1), "Attack did not land");
    h.assertTrue(guard.getTarget() == attacker && guard.combat.guardTarget() == attacker, "Damage did not immediately replace target");
    h.succeedWhen(() -> {
      h.assertTrue(attacker.getHealth() < attacker.getMaxHealth(), "Guard did not attack new aggressor");
      guard.discard(); previous.discard(); attacker.discard();
    });
  }

  @GameTest(template = "empty", batch = "indoorDay", timeoutTicks = 40)
  public static void guard_help_keeps_busy_and_recovering_guards_out_of_other_calls(GameTestHelper h) {
    QuarryFloorGameTests.attacked_guard_calls_all_available_network_guards_without_stealing_fights(h);
  }

  @GameTest(template = "empty", batch = "indoorDay", timeoutTicks = 60)
  public static void ordinary_worker_damage_calls_own_available_guards_and_preserves_call_on_reload(GameTestHelper h) {
    var level = h.getLevel(); var p = warehouse(h, 18600);
    var caller = worker(level, p.anchor.south(5)); caller.homeId = UUID.randomUUID();
    var guards = new ArrayList<Lumberton>();
    for (int i = 0; i < 4; i++) {
      var g = Automatons.GUARDINGTON.get().create(level);
      g.owner = i == 2 ? UUID.randomUUID() : caller.owner;
      g.homeId = i == 3 ? UUID.randomUUID() : caller.homeId;
      g.authorized=true; g.operating(400000); g.moveTo(caller.position().add(3 + i * 2, 0, 0)); g.setOnGround(true);
      g.tools.setStackInSlot(0, new ItemStack(Items.IRON_SWORD)); level.addFreshEntity(g);
      Ledger.get(level.getServer()).workers.put(g.getUUID(), new net.minecraft.nbt.CompoundTag());
      guards.add(g);
    }
    var attacker = EntityType.COW.create(level); attacker.setNoAi(true);
    attacker.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
    attacker.setHealth(100);
    attacker.moveTo(caller.position().add(2, 0, 0)); level.addFreshEntity(attacker);
    // Forced chunks begin entity ticking after the fixture is created.
    h.runAtTickTime(5, () -> {
      h.assertTrue(level.getEntity(guards.get(0).getUUID()) == guards.get(0), "Guard chunk not entity-ticking");
      h.assertTrue(caller.hurt(level.damageSources().mobAttack(attacker), 1), "Worker damage did not land");
      h.assertTrue(guards.get(0).guarding.responding() && guards.get(1).guarding.responding(), "Non-guard worker sent no immediate Help call");
      h.assertTrue(!guards.get(2).guarding.responding() && !guards.get(3).guarding.responding(), "Help crossed owner or town boundary");
      var saved = guards.get(1).guarding.save(); guards.get(1).guarding.load(saved);
      h.assertTrue(guards.get(0).guarding.respond() && guards.get(0).getTarget() == attacker, "Available guard did not engage unclassified attacker");
      h.assertTrue(attacker.getHealth()<100, "Friendly-fire filter cancelled defense against the Help caller's unclassified attacker");
      h.assertTrue(guards.get(1).guarding.respond(), "Reload lost Help call");
      attacker.discard(); h.assertTrue(!guards.get(1).guarding.respond() && !guards.get(1).guarding.responding(), "Dead attacker left stale Help request");
      guards.forEach(Entity::discard); caller.discard(); h.succeed();
    });
  }
}
