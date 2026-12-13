package dev.automatons;

import dev.luminancy.Luminall;
import dev.luminancy.LuminallBottle;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_guard_tower")
@PrefixGameTestTemplate(false)
public final class GuardTowerGameTests {
  record Rig(Station home, Station site, BuildingProject project) {}

  static Rig rig(GameTestHelper h, Direction front) {
    for (int x = 0; x < 32; x++)
      for (int z = 0; z < 32; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
    h.setBlock(new BlockPos(28, 1, 28), Automatons.PEDESTAL.get());
    var home = (Station) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(28, 1, 28)));
    home.owner = UUID.randomUUID();
    home.registerHome();
    BlockPos anchor = h.absolutePos(new BlockPos(16, 1, 16));
    h.getLevel().setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    var site = (Station) h.getLevel().getBlockEntity(anchor);
    site.owner = home.owner;
    site.logisticsHome = home.identity;
    site.orientation = front;
    WorksiteGameTests.readyFixture(site, WorksitePurpose.GUARD_TOWER);
    var p = site.project();
    p.front = front;
    p.approved = true;
    for (var cell : p.template(h.getLevel()).cells) {
      BlockPos at = p.template(h.getLevel()).world(anchor, front, cell.local());
      if (at.equals(anchor)) continue;
      h.getLevel()
          .setBlock(at, cell.state().rotate(p.template(h.getLevel()).rotationFor(front)), 2);
      if (!cell.state().isAir()) p.completed.add(at.asLong());
    }
    site.refreshStorage();
    site.changed();
    return new Rig(home, site, p);
  }

  static Lumberton guard(GameTestHelper h, Rig r, Vec3 position) {
    var w = Automatons.GUARDINGTON.get().create(h.getLevel());
    w.owner = r.home.owner;
    w.homeId = r.home.identity;
    w.home = r.home.getBlockPos();
    w.homeDimension = h.getLevel().dimension().location().toString();
    w.setJob(WorkerJob.GUARDINGTON);
    w.moveTo(position);
    h.getLevel().addFreshEntity(w);
    w.authorized = true;
    WorkerIdentity.update(w, "Deployed");
    return w;
  }

  @GameTest(template = "empty", batch = "creeperGuard", timeoutTicks = 650)
  public static void healthy_guard_hides_from_creeper_then_returns_to_patrol(GameTestHelper h) {
    var level = h.getLevel();
    level.setDayTime(6000);
    var r = rig(h, Direction.NORTH);
    var door = BuildingEntrances.settlement(r.project, level).door();
    var seam = GuardDoor.seam(door, level.getBlockState(door));
    var w = guard(h, r, seam.add(0, 0, -3));
    w.operating(WorkerEnergy.CAPACITY);
    w.tools.setStackInSlot(0, new ItemStack(Items.IRON_SWORD));
    var creeper = net.minecraft.world.entity.EntityType.CREEPER.create(level);
    creeper.moveTo(seam.add(0, 0, -11));
    creeper.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
    level.addFreshEntity(creeper);
    boolean[] sheltered = {false};
    h.onEachTick(() -> {
      if (!sheltered[0] && r.project.bounds(level).contains(w.position())
          && w.status().equals("Sheltering from Creeper")) {
        sheltered[0] = true;
        h.assertTrue(w.getHealth() == w.getMaxHealth(), "Guard waited for damage before retreating");
        creeper.discard();
      }
      if (sheltered[0] && !w.towerVisit.active && !r.project.bounds(level).contains(w.position())) {
        w.discard(); h.succeed();
      }
      if (h.getTick() == 620) h.fail("Guard at " + w.position() + " activity " + w.status()
          + " tower " + w.towerVisit.save());
    });
  }

  @GameTest(template = "empty", batch = "guardDawnPatrol", timeoutTicks = 950)
  public static void guards_resume_quarry_patrol_from_inactive_tower_exit(GameTestHelper h) {
    Rig r = rig(h, Direction.WEST);
    var level = h.getLevel();
    level.setDayTime(23950);
    var quarryPos = h.absolutePos(new BlockPos(6, 1, 18));
    level.setBlock(quarryPos, Automatons.TOTEM.get().defaultBlockState(), 3);
    var quarry = (Station) level.getBlockEntity(quarryPos);
    quarry.owner = r.home.owner;
    quarry.purpose = WorksitePurpose.QUARRY;
    var door = BuildingEntrances.settlement(r.project, level).door();
    var doorway = GuardDoor.seam(door, level.getBlockState(door));
    var guards = new ArrayList<Lumberton>();
    for (int i = 0; i < 2; i++) {
      var w = guard(h, r, doorway.add(3 + i, 0, i * 2 - 1));
      w.guarding.protect(quarry);
      w.setHealth(71.7f);
      w.operating(374000);
      w.tools.setStackInSlot(0, new ItemStack(Items.IRON_SWORD));
      var saved = w.towerVisit.save();
      saved.putBoolean("Active", false);
      saved.putInt("Stage", 4);
      saved.putBoolean("WeaponsOnly", true);
      w.towerVisit.load(saved);
      guards.add(w);
    }
    boolean[] enteredExit = new boolean[2];
    h.onEachTick(() -> {
      if (h.getTick() == 40) level.setDayTime(1000);
      for (int i = 0; i < guards.size(); i++) {
        var w = guards.get(i);
        enteredExit[i] |= w.towerVisit.active;
        if (enteredExit[i] && r.project.bounds(level).contains(w.position()))
          h.assertTrue(w.towerVisit.active, "Guard resumed patrol while still inside");
        h.assertTrue(quarry.identity.equals(w.guarding.site) && !w.guarding.circuit, "Lost quarry patrol assignment");
      }
      if (enteredExit[0] && enteredExit[1] && guards.stream().allMatch(w -> !w.towerVisit.active
          && !r.project.bounds(level).inflate(2, 0, 2).contains(w.position())
          && w.status().equals("Patrolling assigned totem"))) {
        guards.forEach(Lumberton::discard);
        h.succeed();
      } else if (h.getTick() == 920) {
        var nearby=BlockPos.betweenClosedStream(door.offset(-3,0,-1),door.offset(1,2,0))
            .filter(p->!level.getBlockState(p).isAir()).map(p->p.toShortString()+" "+level.getBlockState(p)).toList();
        h.fail("Patrol stalled: " + guards.stream().map(w -> w.position() + " " + w.status() + " " + w.towerVisit.save()).toList()+" at "+nearby);
      }
    });
  }

  @GameTest(template = "empty", timeoutTicks = 50)
  public static void guard_keeps_cargo_and_only_recovers_arrows(GameTestHelper h) {
    Rig r = rig(h, Direction.NORTH);
    var level = h.getLevel();
    var pos = h.absolutePos(new BlockPos(5, 1, 5));
    var guard = guard(h, r, Vec3.atBottomCenterOf(pos));
    guard.setNoAi(true);
    guard.cargo.setStackInSlot(0, new ItemStack(Items.COAL, 11));
    var flower = pos.east();
    level.setBlock(flower, Blocks.POPPY.defaultBlockState(), 3);
    var sword = new ItemEntity(level, guard.getX(), guard.getY(), guard.getZ(), new ItemStack(Items.IRON_SWORD));
    var arrows = new ItemEntity(level, guard.getX(), guard.getY(), guard.getZ(), new ItemStack(Items.ARROW, 3));
    var tipped = PotionUtils.setPotion(new ItemStack(Items.TIPPED_ARROW), Potions.POISON);
    var embedded = new net.minecraft.world.entity.projectile.Arrow(level, guard.getX(), guard.getY() + .3, guard.getZ());
    embedded.setEffectsFromItem(tipped);
    embedded.pickup = net.minecraft.world.entity.projectile.AbstractArrow.Pickup.ALLOWED;
    var restricted = new net.minecraft.world.entity.projectile.SpectralArrow(level, guard.getX(), guard.getY() + .3, guard.getZ());
    restricted.pickup = net.minecraft.world.entity.projectile.AbstractArrow.Pickup.CREATIVE_ONLY;
    level.addFreshEntity(sword);
    level.addFreshEntity(arrows);
    level.addFreshEntity(embedded);
    level.addFreshEntity(restricted);
    guard.pickupNearbyItems();
    h.assertTrue(sword.isAlive() && !arrows.isAlive() && guard.mining.carried(Items.ARROW) == 3
        && embedded.isAlive(), "Ground loot or airborne arrow collected incorrectly");
    h.assertTrue(!OpportunisticFlowers.collectNearby(guard) && level.getBlockState(flower).is(Blocks.POPPY),
        "Guard harvested a wildflower");
    h.runAtTickTime(24, () -> {
      guard.pickupNearbyItems();
      h.assertTrue(!embedded.isAlive() && restricted.isAlive()
          && java.util.stream.IntStream.range(0, guard.cargo.getSlots()).mapToObj(guard.cargo::getStackInSlot)
              .anyMatch(stack -> ItemStack.isSameItemSameTags(stack, tipped)), "Embedded arrow pickup lost its potion or ignored pickup permissions");
      var chest = r.project.chests(level).get(0);
      guard.setPos(Vec3.atBottomCenterOf(chest.above()));
      h.assertTrue(!WorkSupplies.deposit(guard, r.site, Map.of()) && guard.mining.carried(Items.COAL) == 11,
          "Guard started unloading existing cargo");
      guard.guarding.tick(false);
      h.assertTrue(!guard.status().equals("Storing cargo") && guard.mining.carried(Items.COAL) == 11,
          "Patrol service tried to store cargo");
      var personal = r.home.getBlockPos().east(2);
      level.setBlock(personal, Blocks.CHEST.defaultBlockState(), 3);
      r.site.chests.add(personal);
      h.assertTrue(!WorkSupplies.supplyChests(guard, r.site).contains(personal)
          && WorkSupplies.supplyChests(guard, r.site).contains(chest)
          && WorkSupplies.supplyChests(guard, r.home).isEmpty(), "Guard accepted an unrelated supply chest");
      guard.discard();
      h.succeed();
    });
  }

  @GameTest(template = "empty", timeoutTicks = 50)
  public static void exact_source_materials_rotations_chest_and_ground(GameTestHelper h) {
    for (Direction front : Direction.Plane.HORIZONTAL) {
      Rig r = rig(h, front);
      var t = r.project.template(h.getLevel());
      h.assertTrue(
          t.materials.equals(
              Map.of(
                  Items.STONE_BRICKS,
                  157,
                  Items.STONE_BRICK_SLAB,
                  52,
                  Items.LIGHT_BLUE_STAINED_GLASS_PANE,
                  16,
                  Items.CHEST,
                  2,
                  Items.STONE,
                  64,
                  Automatons.GUARD_DOOR.get().asItem(),
                  1)),
          "Source bill changed " + t.materials);
      h.assertTrue(
          t.world(r.project.anchor, front, t.anchor).equals(r.project.anchor), "Totem pivot moved");
      for (var pos : r.project.chests(h.getLevel())) {
        var stock = Storage.handler(h.getLevel(), pos, r.site);
        h.assertTrue(
            stock != null && stock.getSlots() == 54, "Unmerged chest at " + front + " " + pos);
        h.assertTrue(
            Storage.logisticsChest(h.getLevel(), r.site, pos), "Chest half not registered");
      }
      for (int x = 0; x < 8; x++)
        for (int z = 0; z < 8; z++)
          h.assertTrue(
              h.getLevel()
                  .getBlockState(t.logicalWorld(r.project.anchor, front, new BlockPos(x, -1, z)))
                  .is(Blocks.STONE),
              "Stone floor missing");
      for (var c : t.cells)
        if (c.state().getBlock() instanceof GuardDoor) {
          var at = t.world(r.project.anchor, front, c.local());
          var s = h.getLevel().getBlockState(at);
          h.assertTrue(
              GuardDoor.complete(h.getLevel(), GuardDoor.root(at, s), s),
              "Incomplete rotated door");
        }
      // Remove this fixture before reusing the same pivot for the next rotation.
      for (var c : t.cells)
        h.getLevel()
            .setBlock(
                t.world(r.project.anchor, front, c.local()), Blocks.AIR.defaultBlockState(), 2);
      WorldData.get(h.getLevel()).buildings.remove(r.site.identity);
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void each_door_section_drops_exactly_one_item(GameTestHelper h) {
    Rig r = rig(h, Direction.NORTH);
    var l = h.getLevel();
    BlockPos door = BuildingEntrances.settlement(r.project, l).door();
    var state = l.getBlockState(door);
    for (int section = 0; section < 6; section++) {
      for (int i = 0; i < 6; i++)
        l.setBlock(GuardDoor.cell(door, state, i), state.setValue(GuardDoor.PART, i), 2);
      l.destroyBlock(GuardDoor.cell(door, state, section), true);
      for (int i = 0; i < 6; i++)
        h.assertTrue(
            l.getBlockState(GuardDoor.cell(door, state, i)).isAir(), "Orphan section " + section);
    }
    int drops =
        l.getEntitiesOfClass(ItemEntity.class, new AABB(door).inflate(4)).stream()
            .filter(e -> e.getItem().is(Automatons.GUARD_DOOR.get().asItem()))
            .mapToInt(e -> e.getItem().getCount())
            .sum();
    h.assertTrue(drops == 6, "Door duplication or loss: " + drops);
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 140)
  public static void wide_door_shared_hold_stationary_occupancy_and_collider(GameTestHelper h) {
    Rig r = rig(h, Direction.NORTH);
    var l = h.getLevel();
    var door = BuildingEntrances.settlement(r.project, l).door();
    var state = l.getBlockState(door);
    h.assertTrue(
        state.is(net.minecraft.tags.BlockTags.DOORS),
        "Guard Door is missing vanilla movement's door exemption");
    var a = guard(h, r, GuardDoor.seam(door, state).add(0, 0, -2));
    var b = guard(h, r, GuardDoor.seam(door, state).add(0, 0, 2));
    a.setNoAi(true);
    b.setNoAi(true);
    for (var w : List.of(a, b)) {
      var n = new CompoundTag();
      n.putBoolean("Active", true);
      n.putUUID("Tower", r.site.identity);
      w.towerVisit.load(n);
    }
    a.doors.open(door);
    h.assertTrue(l.getBlockState(door).getValue(GuardDoor.OPEN), "Guard cannot open tower door");
    h.assertTrue(
        !l.getBlockCollisions(
                a, a.getDimensions(a.getPose()).makeBoundingBox(GuardDoor.seam(door, state)))
            .iterator()
            .hasNext(),
        "Guard collider cannot cross open seam");
    h.runAfterDelay(30, () -> b.doors.open(GuardDoor.cell(door, state, 5)));
    h.runAfterDelay(
        55, () -> h.assertTrue(!a.doors.closeWhenClear(door), "Second arrival did not renew hold"));
    h.runAfterDelay(65, () -> a.setPos(GuardDoor.seam(door, state)));
    h.runAfterDelay(
        72,
        () -> {
          h.assertTrue(!b.doors.closeWhenClear(door), "Closed on stationary guard");
          a.setPos(GuardDoor.seam(door, state).add(0, 0, -4));
          b.setPos(GuardDoor.seam(door, state).add(0, 0, 4));
        });
    h.runAfterDelay(
        120,
        () -> {
          h.assertTrue(a.doors.closeWhenClear(door), "Door failed to close after passage cleared");
          a.discard();
          b.discard();
          h.succeed();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 600)
  public static void two_armored_guards_cross_in_opposite_directions(GameTestHelper h) {
    Rig r = rig(h, Direction.NORTH);
    var l = h.getLevel();
    BlockPos door = BuildingEntrances.settlement(r.project, l).door();
    var state = l.getBlockState(door);
    Vec3 seam = GuardDoor.seam(door, state);
    var entering = guard(h, r, seam.add(0, 0, -2.5));
    var leaving = guard(h, r, seam.add(0, 0, 2));
    var in = new CompoundTag();
    in.putBoolean("Active", true);
    in.putUUID("Tower", r.site.identity);
    in.putInt("Stage", 1);
    entering.towerVisit.load(in);
    var out = in.copy();
    out.putInt("Stage", 3);
    leaving.towerVisit.load(out);
    boolean[] entered = {false};
    h.onEachTick(
        () -> {
          if (r.project.bounds(l).contains(entering.position())) entered[0] = true;
          if (entered[0] && !entering.towerVisit.active && !leaving.towerVisit.active) {
            entering.discard();
            leaving.discard();
            h.succeed();
          }
          if (h.getTick() > 570)
            h.fail(
                "Opposed door traffic: "
                    + entering.position()
                    + " "
                    + entering.status()
                    + " / "
                    + leaving.position()
                    + " "
                    + leaving.status());
        });
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void live_and_packed_health_migrate_once_with_modifiers(GameTestHelper h) {
    var w = Automatons.GUARDINGTON.get().create(h.getLevel());
    w.setJob(WorkerJob.GUARDINGTON);
    w.getAttribute(Attributes.MAX_HEALTH).setBaseValue(60);
    w.setHealth(30);
    var n = new CompoundTag();
    w.saveWithoutId(n);
    n.remove("GuardHealthVersion");
    var loaded = Automatons.GUARDINGTON.get().create(h.getLevel());
    loaded.load(n);
    h.assertTrue(
        loaded.getMaxHealth() == 80 && loaded.getHealth() == 40, "Legacy live fraction lost");
    var again = new CompoundTag();
    loaded.saveWithoutId(again);
    loaded.load(again);
    h.assertTrue(loaded.getHealth() == 40, "Reload granted healing");
    var packed = WorkerIdentity.portable(w);
    packed.remove("GuardHealthVersion");
    packed.remove("Attributes");
    WorkerIdentity.apply(loaded, packed);
    h.assertTrue(loaded.getHealth() == 40, "Legacy packed fraction lost");
    var modifier =
        new AttributeModifier(
            UUID.randomUUID(), "test", .25, AttributeModifier.Operation.MULTIPLY_TOTAL);
    w.getAttribute(Attributes.MAX_HEALTH).addPermanentModifier(modifier);
    w.setHealth(w.getMaxHealth() / 2);
    n = new CompoundTag();
    w.saveWithoutId(n);
    n.remove("GuardHealthVersion");
    loaded.load(n);
    h.assertTrue(loaded.getMaxHealth() == 100 && loaded.getHealth() == 50, "Health modifier lost");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 1400)
  public static void physical_recovery_uses_second_chest_half_and_resumes_only_at_both_thresholds(
      GameTestHelper h) {
    recovery(h, Direction.NORTH);
  }

  @GameTest(template = "empty", timeoutTicks = 900)
  public static void physical_recovery_east(GameTestHelper h) {
    recovery(h, Direction.EAST);
  }

  @GameTest(template = "empty", timeoutTicks = 900)
  public static void physical_recovery_south(GameTestHelper h) {
    recovery(h, Direction.SOUTH);
  }

  @GameTest(template = "empty", timeoutTicks = 900)
  public static void physical_recovery_west(GameTestHelper h) {
    recovery(h, Direction.WEST);
  }

  private static void recovery(GameTestHelper h, Direction front) {
    Rig r = rig(h, front);
    var l = h.getLevel();
    var door = BuildingEntrances.settlement(r.project, l).door();
    var s = l.getBlockState(door);
    var w =
        guard(h, r, GuardDoor.seam(door, s).add(Vec3.atLowerCornerOf(front.getNormal()).scale(5)));
    w.setHealth(20);
    w.operating(1000);
    var stock = Storage.handler(l, r.project.chests(l).get(0), r.site);
    for (int i = 27; i < 37; i++)
      stock.insertItem(
          i, PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.HEALING), false);
    stock.insertItem(40, LuminallBottle.create(250), false);
    boolean[] entered = {false}, armed = {false};
    h.onEachTick(
        () -> {
          if (r.project.bounds(l).contains(w.position())) entered[0] = true;
          if (w.towerVisit.active) armed[0] = true;
          if (armed[0] && !w.towerVisit.active) {
            h.assertTrue(entered[0], "Never physically entered tower");
            h.assertTrue(w.getHealth() >= 60 && w.operating() >= 100000, "Returned too early");
            int empty = w.mining.carried(Items.GLASS_BOTTLE);
            for (int i = 0; i < stock.getSlots(); i++)
              if (stock.getStackInSlot(i).is(Items.GLASS_BOTTLE))
                empty += stock.getStackInSlot(i).getCount();
            h.assertTrue(empty == 11, "Potion/bottle accounting: " + empty);
            w.discard();
            h.succeed();
          }
          if (h.getTick() > 870)
            h.fail(
                "Guard "
                    + w.position()
                    + " "
                    + w.status()
                    + " visit="
                    + w.towerVisit.save()
                    + " HP="
                    + w.getHealth()
                    + " charge="
                    + w.operating());
        });
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void stale_tree_and_duplicate_tool_do_not_block_storage(GameTestHelper h) {
    var l = h.getLevel();
    var at = h.absolutePos(new BlockPos(10, 1, 10));
    l.setBlock(at, Automatons.TOTEM.get().defaultBlockState(), 3);
    var site = (Station) l.getBlockEntity(at);
    site.owner = UUID.randomUUID();
    site.purpose = WorksitePurpose.LUMBER;
    BlockPos chest = at.east(2);
    l.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
    site.chests.add(chest);
    site.chestFlags.put(chest.asLong(), 3);
    var w = Automatons.LUMBERTON.get().create(l);
    w.owner = site.owner;
    w.totemId = site.identity;
    w.totem = at;
    w.totemDimension = l.dimension().location().toString();
    w.setJob(WorkerJob.LUMBERTON);
    w.setPos(Vec3.atBottomCenterOf(chest.north()));
    BlockPos root = at.west(3);
    site.trees.put(root.asLong(), new TreeFinder.Tree(root, List.of(root), List.of(), 1));
    h.assertTrue(
        !w.expectedOutput().isEmpty() && Storage.anySpace(w, site),
        "Stale root reports empty storage full");
    var stock = Storage.handler(l, chest, site);
    stock.insertItem(0, new ItemStack(Items.IRON_AXE), false);
    w.tools.setStackInSlot(0, new ItemStack(Items.STONE_AXE));
    h.assertTrue(
        Storage.choose(w, site, true) == null, "Duplicate axe selected for endless restocking");
    w.cargo.setStackInSlot(0, new ItemStack(Items.OAK_LOG, 8));
    Storage.transfer(w, site, chest);
    h.assertTrue(w.cargoEmpty(), "Unloading failed with valid space");
    h.assertTrue(w.tools.getStackInSlot(1).isEmpty(), "Duplicate tool extracted");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 80)
  public static void thresholds_emergency_rearm_and_network_isolation(GameTestHelper h) {
    Rig r = rig(h, Direction.NORTH);
    var l = h.getLevel();
    var w = guard(h, r, Vec3.atBottomCenterOf(r.site.getBlockPos().south(4)));
    w.setHealth(21);
    w.hurt(l.damageSources().magic(), 1);
    h.assertTrue(w.getHealth() == 20, "Damage threshold fixture");
    w.towerVisit.tick();
    h.assertTrue(w.towerVisit.active, "20 HP did not begin recovery");
    w.invulnerableTime = 0;
    w.hurt(l.damageSources().magic(), 14);
    h.assertTrue(
        w.emergency.recovering && w.operating() == WorkerEnergy.CAPACITY / 20,
        "Crossing six HP while retreating did not retain exact reserve");
    w.setHealth(40);
    w.operating(GuardTowerVisit.RETURN_ENERGY);
    w.emergency.rearm();
    h.assertTrue(
        !w.emergency.recovering && w.towerVisit.active, "Emergency rearm dismissed tower visit");
    var snapshot = w.towerVisit.save();
    w.towerVisit.load(snapshot);
    h.assertTrue(w.towerVisit.active, "Visit lost on reload");
    UUID original = r.project.home;
    r.project.home = UUID.randomUUID();
    h.assertTrue(!GuardTowerVisit.eligible(w, r.project), "Same owner second Network accepted");
    r.project.home = original;
    UUID owner = r.project.owner;
    r.project.owner = UUID.randomUUID();
    h.assertTrue(!GuardTowerVisit.eligible(w, r.project), "Foreign owner tower accepted");
    r.project.owner = owner;
    r.project.ready = false;
    h.assertTrue(!GuardTowerVisit.eligible(w, r.project), "Unbuilt tower accepted");
    r.project.ready = true;
    r.project.paused = true;
    h.assertTrue(!GuardTowerVisit.eligible(w, r.project), "Paused tower accepted");
    r.project.paused = false;
    var n = new CompoundTag();
    n.putBoolean("Active", true);
    n.putUUID("Tower", r.site.identity);
    n.putInt("Stage", 2);
    w.towerVisit.load(n);
    w.setHealth(60);
    w.operating(GuardTowerVisit.RETURN_ENERGY - 1);
    w.towerVisit.tick();
    h.assertTrue(
        w.towerVisit.save().getInt("Stage") == 2, "Energy below equality allowed departure");
    w.setHealth(59);
    w.operating(GuardTowerVisit.RETURN_ENERGY);
    w.towerVisit.tick();
    h.assertTrue(
        w.towerVisit.save().getInt("Stage") == 2, "Health below equality allowed departure");
    w.setHealth(60);
    w.operating(GuardTowerVisit.RETURN_ENERGY);
    w.towerVisit.tick();
    h.assertTrue(
        w.towerVisit.save().getInt("Stage") == 3, "Exact thresholds did not allow departure");
    var departure = w.towerVisit.save();
    w.setHealth(59);
    w.towerVisit.load(departure);
    w.towerVisit.tick();
    h.assertTrue(
        w.towerVisit.save().getInt("Stage") == 2,
        "Reloaded departing guard resumed duty below health threshold");
    departure.putInt("Stage", 4);
    w.setHealth(60);
    w.operating(GuardTowerVisit.RETURN_ENERGY - 1);
    w.towerVisit.load(departure);
    w.towerVisit.tick();
    h.assertTrue(
        w.towerVisit.save().getInt("Stage") == 2,
        "Exiting guard resumed duty below charge threshold");
    w.discard();
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 2600)
  public static void builder_constructs_with_exact_bill_and_reload_then_repairs_door(
      GameTestHelper h) {
    Rig r = rig(h, Direction.NORTH);
    var l = h.getLevel();
    for (var cell : r.project.template(l).cells) {
      BlockPos pos = r.project.template(l).world(r.project.anchor, r.project.front, cell.local());
      if (!pos.equals(r.project.anchor)) l.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
    }
    r.project.completed.clear();
    r.project.ready = false;
    BlockPos chest = r.project.entrance(l).north(3);
    l.setBlock(chest, Blocks.CHEST.defaultBlockState(), 3);
    var box = (net.minecraft.world.level.block.entity.ChestBlockEntity) l.getBlockEntity(chest);
    box.getPersistentData().putUUID("AutomatonsConstructionChest", r.project.id);
    r.project.supplies.chest = chest;
    r.project.supplies.stocked = true;
    var w = Automatons.LUMBERTON.get().create(l);
    w.owner = r.home.owner;
    w.homeId = r.home.identity;
    w.home = r.home.getBlockPos();
    w.homeDimension = l.dimension().location().toString();
    w.setJob(WorkerJob.BUILDINGTON);
    w.authorized = true;
    w.moveTo(Vec3.atBottomCenterOf(chest.east()));
    l.addFreshEntity(w);
    w.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get()));
    w.selectTool();
    r.project
        .template(l)
        .materials
        .forEach(
            (item, count) ->
                h.assertTrue(
                    Inventories.insert(w.cargo, new ItemStack(item, count), false).isEmpty(),
                    "Kit did not fit"));
    BuildingProject[] project = {r.project};
    boolean[] restored = {false}, repair = {false};
    h.onEachTick(
        () -> {
          project[0].tick(w, r.site);
          if (!restored[0] && project[0].completed.size() > 40 && !project[0].ready) {
            project[0] = BuildingProject.load(project[0].save());
            WorldData.get(l).buildings.put(r.site.identity, project[0]);
            restored[0] = true;
          }
          if (project[0].ready) {
            if (!repair[0]) {
              h.assertTrue(restored[0], "Build never resumed partial save");
              for (var cost : project[0].template(l).materials.keySet())
                h.assertTrue(w.mining.carried(cost) == 0, "Material not consumed: " + cost);
              var door = BuildingEntrances.settlement(project[0], l).door();
              l.destroyBlock(door, true);
              project[0].ready = false;
              project[0].completed.clear();
              w.cargo.setStackInSlot(0, new ItemStack(Automatons.GUARD_DOOR.get().asItem()));
              repair[0] = true;
            } else {
              var door = BuildingEntrances.settlement(project[0], l).door();
              h.assertTrue(
                  GuardDoor.complete(l, door, l.getBlockState(door))
                      && w.mining.carried(Automatons.GUARD_DOOR.get().asItem()) == 0,
                  "Door repair accounting failed");
              w.discard();
              h.succeed();
            }
          }
          if (h.getTick() > 2500)
            h.fail(
                "Construction stalled: "
                    + w.status()
                    + " reason="
                    + project[0].reason
                    + " remaining="
                    + project[0].remaining(l));
        });
  }

  @GameTest(template = "empty", timeoutTicks = 200)
  public static void twenty_hp_without_tower_uses_outdoor_escape_without_spending_burst(
      GameTestHelper h) {
    Rig r = rig(h, Direction.NORTH);
    WorldData.get(h.getLevel()).buildings.remove(r.site.identity);
    var w = guard(h, r, Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(10, 1, 8))));
    w.setHealth(20);
    w.operating(200000);
    var z = net.minecraft.world.entity.EntityType.ZOMBIE.create(h.getLevel());
    z.setNoAi(true);
    z.moveTo(w.position().add(-3, 0, 0));
    h.getLevel().addFreshEntity(z);
    double initial = w.distanceToSqr(z);
    h.succeedWhen(
        () -> {
          h.assertTrue(
              w.towerVisit.active && !w.emergency.recovering && w.operating() > 190000,
              "Normal retreat incorrectly burst or spent reserve");
          h.assertTrue(w.distanceToSqr(z) > initial + 16, "No physical retreat without tower");
          w.discard();
          z.discard();
        });
  }

  @GameTest(template = "empty", timeoutTicks = 4800)
  public static void runner_stocks_tower_from_authorized_warehouse_and_wizard(GameTestHelper h) {
    Rig r = rig(h, Direction.NORTH);
    var l = h.getLevel();
    for (int x = 0; x < 64; x++)
      for (int z = 0; z < 64; z++) h.setBlock(new BlockPos(x, 0, z), Blocks.GRASS_BLOCK);
    var origin = new net.minecraft.world.level.ChunkPos(h.absolutePos(BlockPos.ZERO));
    for (int x = 0; x < 5; x++)
      for (int z = 0; z < 3; z++) l.setChunkForced(origin.x + x, origin.z + z, true);
    var guard = guard(h, r, Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(28, 1, 20))));
    guard.setNoAi(true);
    List<Station> sources = new ArrayList<>();
    int offset = 34;
    for (var purpose : List.of(WorksitePurpose.WAREHOUSE, WorksitePurpose.LUMINA)) {
      var pos = h.absolutePos(new BlockPos(offset, 1, 15));
      offset += 18;
      l.setBlock(pos, Automatons.TOTEM.get().defaultBlockState(), 3);
      var site = (Station) l.getBlockEntity(pos);
      site.owner = r.home.owner;
      site.logisticsHome = r.home.identity;
      WorksiteGameTests.readyFixture(site, purpose);
      site.project().front = Direction.SOUTH;
      var template = site.project().template(l);
      for (var cell : template.cells)
        if (cell.state().is(Blocks.CHEST)
            || purpose == WorksitePurpose.LUMINA && !cell.state().isAir()) {
          var at = template.world(pos, site.project().front, cell.local());
          l.setBlock(at, cell.state().rotate(template.rotationFor(site.project().front)), 2);
          site.project().completed.add(at.asLong());
        }
      site.chests.clear();
      site.chests.addAll(site.project().chests(l));
      for (var chest : site.chests) site.chestFlags.put(chest.asLong(), 3);
      site.storageComplete = true;
      sources.add(site);
    }
    var warehouse = sources.get(0);
    var wizard = sources.get(1);
    var stock = Storage.handler(l, warehouse.chests.get(0), warehouse);
    for (int i = 0; i < 10; i++)
      stock.insertItem(
          i, PotionUtils.setPotion(new ItemStack(Items.POTION), Potions.HEALING), false);
    var bottleStock = Storage.handler(l, wizard.chests.get(0), wizard);
    for (int slot = 0; slot < 16; slot++)
      h.assertTrue(
          bottleStock.insertItem(slot, LuminallBottle.create(250), false).isEmpty(),
          "Wizard fixture could not stock a full bottle");
    var runner = Automatons.LUMBERTON.get().create(l);
    runner.owner = r.home.owner;
    runner.homeId = r.home.identity;
    runner.home = r.home.getBlockPos();
    runner.homeDimension = l.dimension().location().toString();
    runner.moveTo(Vec3.atBottomCenterOf(warehouse.getBlockPos().south(2)));
    l.addFreshEntity(runner);
    runner.assign(warehouse);
    runner.authorized = true;
    runner.cargo.setStackInSlot(0, new ItemStack(Luminall.BOTTLE.get()));
    WorkerIdentity.update(runner, "Deployed");
    var network = LogisticsNetwork.get(runner);
    for (int i = 0; i < 8; i++) {
      network.changed(l);
      network.refresh(l);
    }
    h.succeedWhen(
        () -> {
          var target = Storage.handler(l, r.project.chests(l).get(0), r.site);
          int potions = 0, bottles = 0;
          for (int i = 0; i < target.getSlots(); i++) {
            var item = target.getStackInSlot(i);
            if (GuardTowerVisit.healingPotion(item)) potions += item.getCount();
            if (WorkerEnergy.fullBottle(item)) bottles += item.getCount();
          }
          h.assertTrue(
              potions == 10 && bottles >= 1,
              "Tower delivery incomplete: "
                  + potions
                  + " potions, "
                  + bottles
                  + " bottles; "
                  + runner.status()
                  + " at "
                  + runner.position()
                  + " parcel="
                  + network.save().get("Parcels")
                  + " door="
                  + l.getBlockState(BuildingEntrances.settlement(r.project, l).door())
                  + " path="
                  + runner.getNavigation().getTargetPos()
                  + " next="
                  + (runner.getNavigation().getPath() == null || runner.getNavigation().isDone()
                      ? "done"
                      : runner.getNavigation().getPath().getNextNodePos())
                  + " move="
                  + runner.getMoveControl().getWantedX()
                  + ","
                  + runner.getMoveControl().getWantedZ()
                  + " bounds="
                  + runner.getBoundingBox());
          h.assertTrue(
              !network.pickupSourceAllowed(
                  l,
                  new LogisticsNetwork.Endpoint(r.site.identity, r.project.chests(l).get(0), null),
                  new ItemStack(Luminall.BOTTLE.get())),
              "Runner may reclaim tower reserve");
          runner.discard();
          guard.discard();
        });
  }
}
