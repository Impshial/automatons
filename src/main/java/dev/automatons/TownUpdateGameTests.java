package dev.automatons;

import dev.luminancy.LuminallBottle;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

/** Short integration fixtures, not full profession or quarry playthroughs. */
@GameTestHolder("automatons_town")
@PrefixGameTestTemplate(false)
public final class TownUpdateGameTests {
  private static Lumberton worker(GameTestHelper h, int job) {
    Lumberton worker = (job == WorkerJob.GUARDINGTON ? Automatons.GUARDINGTON : Automatons.LUMBERTON).get().create(h.getLevel());
    worker.owner = UUID.randomUUID(); worker.homeId = UUID.randomUUID(); worker.setNoAi(true);
    worker.setJob(job); worker.authorized = true;
    worker.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3, 2, 3))));
    h.getLevel().addFreshEntity(worker); return worker;
  }
  private static boolean earned(GameTestHelper h, UUID owner, String milestone) {
    return TownAdvancements.get(h.getLevel().getServer()).earned.getOrDefault(owner, Set.of()).contains(milestone);
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void visible_tree_registered_and_all_twelve_required(GameTestHelper h) {
    var server = h.getLevel().getServer();
    h.assertTrue(net.minecraft.advancements.CriteriaTriggers.<TownAdvancements.Milestone>getCriterion(TownAdvancements.ID) == TownAdvancements.TRIGGER, "Custom criterion unregistered");
    var nodes = server.getAdvancements().getAllAdvancements().stream()
        .filter(a -> a.getId().getNamespace().equals("automatons") && a.getId().getPath().startsWith("town/")).toList();
    h.assertTrue(nodes.size() == 20, "Expected exactly twenty loaded advancements, got " + nodes.size());
    for (var node : nodes) {
      h.assertTrue(node.getDisplay() != null && !node.getDisplay().getIcon().isEmpty(), "Missing display/icon: " + node.getId());
      if (!node.getId().getPath().equals("town/root")) h.assertTrue(node.getParent() != null, "Missing parent");
    }
    var many = server.getAdvancements().getAdvancement(Automatons.id("town/many_hands_make_light_work"));
    h.assertTrue(many.getCriteria().keySet().equals(TownAdvancements.PROFESSIONS), "Meta criteria differ from twelve professions");
    h.assertTrue(many.getRequirements().length == 12 && Arrays.stream(many.getRequirements()).allMatch(r -> r.length == 1), "Meta must require ALL twelve");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void offline_owner_milestones_persist_without_cross_credit(GameTestHelper h) {
    var server = h.getLevel().getServer(); UUID a = UUID.randomUUID(), b = UUID.randomUUID();
    TownAdvancements.award(server, a, "lumber"); TownAdvancements.award(server, a, "lumber");
    TownAdvancements.award(server, b, "fisher");
    var restored = TownAdvancements.load(TownAdvancements.get(server).save(new CompoundTag()));
    h.assertTrue(restored.earned.get(a).equals(Set.of("lumber")), "Offline duplicate or incorrect credit");
    h.assertTrue(restored.earned.get(b).equals(Set.of("fisher")), "Cross-owner credit");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void login_replays_offline_credit_and_meta_waits_for_twelfth_profession(GameTestHelper h) {
    var server = h.getLevel().getServer(); UUID owner = UUID.randomUUID();
    // Forge explicitly rejects advancement awards to FakePlayer. Use a real player fixture.
    var player = new net.minecraft.server.level.ServerPlayer(server, h.getLevel(),
        new com.mojang.authlib.GameProfile(owner, "MilestoneReplay"));
    player.connection = net.minecraftforge.common.util.FakePlayerFactory.getMinecraft(h.getLevel()).connection;
    var progress = player.getAdvancements();
    var many = server.getAdvancements().getAdvancement(Automatons.id("town/many_hands_make_light_work"));
    var parent = server.getAdvancements().getAdvancement(Automatons.id("town/some_assembly_required"));
    for (String profession : TownAdvancements.PROFESSIONS)
      if (!profession.equals("guard")) TownAdvancements.award(server, owner, profession);
    h.assertTrue(!progress.getOrStartProgress(many).isDone(), "Offline credit appeared before replay");
    TownAdvancements.login(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(player));
    int completed = 0;
    for (String ignored : progress.getOrStartProgress(many).getCompletedCriteria()) completed++;
    h.assertTrue(completed == 11, "Replay did not supply all eleven earned criteria");
    h.assertTrue(!progress.getOrStartProgress(many).isDone(), "Eleven professions incorrectly completed meta");
    h.assertTrue(!progress.getOrStartProgress(parent).isDone(), "Display parents became artificial prerequisites or rewards");
    TownAdvancements.award(server, owner, "guard");
    TownAdvancements.login(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent(player));
    h.assertTrue(progress.getOrStartProgress(many).isDone(), "All twelve professions did not complete meta after replay");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void neighborhood_counts_distinct_completed_types_for_project_owner(GameTestHelper h) {
    Lumberton w = worker(h, WorkerJob.BUILDINGTON); UUID owner = UUID.randomUUID();
    BuildingProject project = new BuildingProject(); project.owner = owner; project.purpose = WorksitePurpose.BUILDER;
    TownAdvancements.construction(w, project);
    h.assertTrue(!earned(h, owner, "builder"), "Unfinished construction counted");
    project.ready = true;
    TownAdvancements.construction(w, project); TownAdvancements.construction(w, project);
    project.purpose = WorksitePurpose.FARM; TownAdvancements.construction(w, project);
    h.assertTrue(!earned(h, owner, "neighborhood"), "Duplicate type counted");
    project.purpose = WorksitePurpose.LUMBER; TownAdvancements.construction(w, project);
    h.assertTrue(earned(h, owner, "builder") && earned(h, owner, "neighborhood"), "Project owner missing milestone");
    h.assertTrue(!earned(h, w.owner, "builder"), "Worker owner incorrectly received somebody else's building");
    var restored = TownAdvancements.load(TownAdvancements.get(h.getLevel().getServer()).save(new CompoundTag()));
    h.assertTrue(restored.workplaces.get(owner).size() == 3, "Distinct workplace types not saved");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void guard_damage_is_not_a_kill_and_arrow_kill_credits_shooter(GameTestHelper h) {
    Lumberton guard = worker(h, WorkerJob.GUARDINGTON);
    var enemy = EntityType.ZOMBIE.create(h.getLevel()); enemy.setNoAi(true); enemy.setPos(guard.position().add(3, 0, 0)); h.getLevel().addFreshEntity(enemy);
    enemy.hurt(guard.damageSources().mobAttack(guard), 1);
    h.assertTrue(!earned(h, guard.owner, "guard"), "Damage alone credited a kill");
    var arrow = new net.minecraft.world.entity.projectile.Arrow(h.getLevel(), guard);
    enemy.invulnerableTime = 0; enemy.hurt(guard.damageSources().arrow(arrow, guard), 100);
    h.assertTrue(earned(h, guard.owner, "guard"), "Guard projectile kill was not credited");
    Lumberton other = worker(h, WorkerJob.GUARDINGTON);
    var cow = EntityType.COW.create(h.getLevel()); cow.setPos(other.position()); h.getLevel().addFreshEntity(cow);
    cow.hurt(other.damageSources().mobAttack(other), 100);
    h.assertTrue(!earned(h, other.owner, "guard"), "Non-threat credited a guard kill"); h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void healer_requires_other_worker_and_positive_health(GameTestHelper h) {
    Lumberton healer = worker(h, WorkerJob.LUMINARITON); healer.setHealth(20); healer.serviceReserve(10000);
    var level=h.getLevel();
    BlockPos homePos=h.absolutePos(new BlockPos(8,2,8)), sitePos=h.absolutePos(new BlockPos(10,2,8));
    level.setBlock(homePos,Automatons.PEDESTAL.get().defaultBlockState(),3);
    level.setBlock(sitePos,Automatons.TOTEM.get().defaultBlockState(),3);
    Station home=(Station)level.getBlockEntity(homePos), site=(Station)level.getBlockEntity(sitePos);
    home.owner=site.owner=healer.owner; home.registerHome(); site.logisticsHome=home.identity;
    WorksiteGameTests.readyFixture(site,WorksitePurpose.LUMINA);
    healer.homeId=home.identity; healer.home=homePos; healer.assign(site); healer.authorized=true;
    h.assertTrue(healer.luminaService.available(),"Healing fixture lacks an available Wizard worksite");
    healer.luminaService.healNearby();
    h.assertTrue(!earned(h, healer.owner, "healer"), "Self healing counted");
    Lumberton recipient = worker(h, WorkerJob.BUILDINGTON); recipient.owner = healer.owner; recipient.homeId = healer.homeId; recipient.setHealth(15);
    h.runAfterDelay(21, () -> {
      healer.setHealth(healer.getMaxHealth()); healer.luminaService.healNearby();
      h.assertTrue(recipient.getHealth() > 15 && earned(h, healer.owner, "healer"), "Actual healing was not credited"); h.succeed();
    });
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void recharge_requires_charge_gain_and_full_bottle(GameTestHelper h) {
    Lumberton w = worker(h, WorkerJob.BUILDINGTON);
    w.operating(200000); w.cargo.setStackInSlot(0, LuminallBottle.create(250));
    for (int i = 0; i < 32; i++) w.energy.drink(false);
    h.assertTrue(!earned(h, w.owner, "recharge"), "Full charge counted");
    w.operating(10000); w.cargo.setStackInSlot(0, LuminallBottle.create(250));
    for (int i = 0; i < 32; i++) w.energy.drink(false);
    h.assertTrue(w.operating() > 10000 && earned(h, w.owner, "recharge"), "Bottle recharge missing credit"); h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void excavation_and_replant_evidence_survives_save(GameTestHelper h) {
    StripMine mine = new StripMine(); mine.current().branches.get(0).cell = 12; mine.current().branches.get(0).excavated = true;
    StripMine restoredMine = StripMine.load(mine.save());
    h.assertTrue(restoredMine.current().branches.get(0).excavated && restoredMine.current().branches.get(0).cell == 12, "Passage evidence lost");
    QuarryPlan quarry = new QuarryPlan(); quarry.minimum = BlockPos.ZERO; quarry.maximum = new BlockPos(14, 0, 14);
    quarry.excavatedLayer = quarry.excavatedAny = true; quarry.finish(7, false);
    QuarryPlan restoredQuarry = QuarryPlan.load(quarry.save());
    h.assertTrue(restoredQuarry.excavatedLayer && restoredQuarry.excavatedAny && restoredQuarry.done.get(7), "Layer evidence lost");
    restoredQuarry.next(); h.assertTrue(!restoredQuarry.excavatedLayer && restoredQuarry.excavatedAny, "Next layer inherited excavation credit");
    FarmPlan farm = new FarmPlan(); BlockPos cropSoil = new BlockPos(3, 64, 9); farm.replant.put(cropSoil.asLong(), Items.WHEAT_SEEDS);
    FarmPlan restoredFarm = FarmPlan.load(farm.save());
    h.assertTrue(restoredFarm.replant.size() == 1 && restoredFarm.replant.get(cropSoil.asLong()) == Items.WHEAT_SEEDS, "Crop-position replant evidence lost");
    h.succeed();
  }
}
