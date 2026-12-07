package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_indoor")
@PrefixGameTestTemplate(false)
public final class NavigationRegressionGameTests {
  private static Lumberton guard(GameTestHelper h) {
    TownExpansionGameTests.ground(h);
    var w=Automatons.GUARDINGTON.get().create(h.getLevel());
    w.setJob(WorkerJob.GUARDINGTON);w.packing=true;
    w.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(6,1,16))));
    w.setOnGround(true);h.getLevel().addFreshEntity(w);
    for(int i=0;i<w.tools.getSlots();i++)w.tools.setStackInSlot(i,ItemStack.EMPTY);
    return w;
  }

  @GameTest(template="empty",batch="navigationTerrain",timeoutTicks=60)
  public static void path_search_rechecks_terrain_after_a_wall_changes(GameTestHelper h) {
    var w=guard(h);var target=h.absolutePos(new BlockPos(25,1,16));
    var open=w.getNavigation().createPath(target,0);
    h.assertTrue(open!=null&&open.canReach(),"Open guard route was rejected");
    for(int x=21;x<=28;x++)for(int z=12;z<=20;z++)if(x==21||x==28||z==12||z==20)
      for(int y=1;y<=4;y++)h.setBlock(new BlockPos(x,y,z),Blocks.STONE);
    var blocked=w.getNavigation().createPath(target,0);
    h.assertTrue(blocked==null||!blocked.canReach(),"Terrain cache survived into a later search");
    for(int z=14;z<=18;z++)for(int y=1;y<=4;y++)h.setBlock(new BlockPos(21,y,z),Blocks.AIR);
    var reopened=w.getNavigation().createPath(target,0);
    h.assertTrue(reopened!=null&&reopened.canReach(),"New opening retained a cached obstruction");
    w.discard();h.succeed();
  }

  @GameTest(template="empty",batch="navigationBudget",timeoutTicks=60)
  public static void moving_target_reuses_recent_reachability_without_another_path_budget(GameTestHelper h) {
    var w=guard(h);var target=EntityType.COW.create(h.getLevel());target.setNoAi(true);
    target.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(24,1,16))));
    h.getLevel().addFreshEntity(target);
    h.assertTrue(w.combat.canEngage(target),"Initial route was not reachable");
    while(WorldEvents.pathBudget()) {}
    target.setPos(target.position().add(1,0,0));
    h.assertTrue(w.combat.canEngage(target),"A one-block movement discarded a still-valid pursuit when the budget was busy");
    for(int x=21;x<=28;x++)for(int z=12;z<=20;z++)if(x==21||x==28||z==12||z==20)
      for(int y=1;y<=4;y++)h.setBlock(new BlockPos(x,y,z),Blocks.STONE);
    h.runAtTickTime(25,()->{
      h.assertTrue(!w.combat.canEngage(target),"Expired reachability ignored a newly built wall");
      w.discard();target.discard();h.succeed();
    });
  }

  @GameTest(template="mine_test",batch="overlappingCorridors",timeoutTicks=80)
  public static void neighboring_entrance_can_cross_open_lumber_ground_without_crosscut_permission(GameTestHelper h) {
    var r=TownExpansionGameTests.rig(h,WorksitePurpose.LUMBER,WorkerJob.LUMBERTON);
    var level=h.getLevel();var lumber=r.site().project();
    for(int x=0;x<=48;x++)for(int z=0;z<=40;z++)h.setBlock(new BlockPos(x,0,z),Blocks.GRASS_BLOCK);
    var other=new BuildingProject();other.anchor=h.absolutePos(new BlockPos(24,1,16));
    other.purpose=WorksitePurpose.LANDSCAPE;other.owner=lumber.owner;other.home=lumber.home;
    other.totem=UUID.randomUUID();other.ready=other.approved=true;
    WorldData.get(level).buildings.put(other.totem,other);
    var start=BuildingEntrances.settlement(other,level).outside();
    var goal=h.absolutePos(new BlockPos(43,1,16));
    var rules=new PathRules(level,lumber.owner,lumber.home);
    var planner=new PathPlanner(rules,start,List.of(goal),other.id);
    TownExpansionGameTests.plan(planner);
    h.assertTrue(planner.result!=null,"Overlapping lumber range blocked neighboring entrance: "+planner.issue);
    var shared=planner.result.stream().flatMap(s->s.walking().stream())
        .filter(at->rules.area(lumber,at)&&rules.openLumberGround(lumber,at)&&!rules.area(other,at)).findFirst().orElseThrow();
    h.assertTrue(!rules.allowedArea(shared,null),"Undesignated lumber crosscut was allowed");
    var c=new TownPaths.Corridor();c.building=other.id;c.owner=other.owner;c.home=other.home;c.steps.addAll(planner.result);
    var paths=TownPaths.get(level);paths.corridors.put(other.id,c);paths.index();
    var accepted=new PathRules(level,lumber.owner,lumber.home);
    h.assertTrue(accepted.allowedArea(shared,null),"Accepted neighboring corridor could not be built or used");
    h.assertTrue(!new PathRules(level,UUID.randomUUID(),lumber.home).allowedArea(shared,other.id),"Foreign ownership bypassed restrictions");
    h.assertTrue(paths.reserved(shared),"Shared corridor was not reserved against tree planting");
    r.worker().discard();h.succeed();
  }

  @GameTest(template="empty",batch="overlappingCorridors",timeoutTicks=40)
  public static void existing_corridor_still_rejects_unrelated_crosscuts_and_building_overlaps(GameTestHelper h) {
    TownExpansionGameTests.lumber_corridor_does_not_authorize_crosscuts_or_overlapping_workspaces(h);
  }
  @GameTest(template="empty",batch="guardAccess",timeoutTicks=80)
  public static void guard_rechecks_an_unreachable_mob_when_access_opens(GameTestHelper h) {
    WorkerThreatGameTests.unreachable_open_air_mob_is_ignored_and_rechecked_when_access_opens(h);
  }

  @GameTest(template="empty",batch="guardAccess",timeoutTicks=60)
  public static void guard_selects_reachable_surface_target_instead_of_hidden_mob(GameTestHelper h) {
    WorkerThreatGameTests.guards_ignore_inaccessible_underground_target_and_select_surface_threat(h);
  }

}
