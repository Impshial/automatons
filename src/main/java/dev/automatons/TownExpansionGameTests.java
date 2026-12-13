package dev.automatons;

import dev.luminancy.Luminancy;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.gametest.*;
import net.minecraftforge.common.util.FakePlayerFactory;
import com.mojang.authlib.GameProfile;

@GameTestHolder("automatons_landscape")
@PrefixGameTestTemplate(false)
public final class TownExpansionGameTests {
  record Rig(Station home,Station site,Lumberton worker) {}
  static void ground(GameTestHelper h) {for(int x=0;x<32;x++)for(int z=0;z<32;z++)h.setBlock(new BlockPos(x,0,z),Blocks.GRASS_BLOCK);}
  static Rig rig(GameTestHelper h,WorksitePurpose purpose,int job) {
    ground(h);h.setBlock(new BlockPos(1,1,1),Automatons.PEDESTAL.get());h.setBlock(new BlockPos(6,1,6),Automatons.TOTEM.get());
    Station home=(Station)h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(1,1,1)));
    Station site=(Station)h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(6,1,6)));
    home.owner=UUID.randomUUID();home.registerHome();site.owner=home.owner;site.logisticsHome=home.identity;
    WorksiteGameTests.readyFixture(site,purpose);
    Lumberton w=(job==WorkerJob.GUARDINGTON?Automatons.GUARDINGTON:Automatons.LUMBERTON).get().create(h.getLevel());
    w.owner=home.owner;w.homeId=home.identity;w.home=home.getBlockPos();w.homeDimension=h.getLevel().dimension().location().toString();
    w.setJob(job);w.setNoAi(true);w.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(16,1,16))));h.getLevel().addFreshEntity(w);w.assign(site);w.authorized=true;
    return new Rig(home,site,w);
  }
  static TownPaths.Route route(Rig r,BlockPos... positions) {
    var route=new TownPaths.Route();route.owner=r.home.owner;route.home=r.home.identity;route.building=r.site.project().id;
    for(var p:positions)route.steps.add(new TownPaths.Step(p,Direction.SOUTH,false));
    var data=TownPaths.get((ServerLevel)r.home.getLevel());data.routes.put(route.id,route);data.index();return route;
  }
  static void plan(PathPlanner planner) {for(int i=0;i<200&&!planner.done;i++)planner.advance();}

  static Lumberton hireLandscaper(Station site,Lumberton first) {
    var level=(ServerLevel)site.getLevel();
    var helper=Automatons.LUMBERTON.get().create(level);
    helper.owner=first.owner;helper.homeId=first.homeId;helper.home=first.home;helper.homeDimension=first.homeDimension;
    helper.setNoAi(true);helper.setPos(first.position());level.addFreshEntity(helper);helper.assign(site);
    return helper;
  }

  @GameTest(template="empty",timeoutTicks=240)
  public static void landscaper_resumes_the_saved_connection_after_an_obstruction(GameTestHelper h) {
    var r=rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);
    var level=h.getLevel();
    var paths=TownPaths.get(level);
    BlockPos start=h.absolutePos(new BlockPos(14,1,18)), end=start.east(8), blocked=start.east(4);
    h.setBlock(new BlockPos(27,1,5),Automatons.TOTEM.get());
    var other=(Station)level.getBlockEntity(h.absolutePos(new BlockPos(27,1,5)));
    other.owner=r.home.owner;other.logisticsHome=r.home.identity;
    WorksiteGameTests.readyFixture(other,WorksitePurpose.LANDSCAPE);
    other.project().created=r.site.project().created+1;
    for(var entry:Map.of(other.project().id,start,r.site.project().id,end).entrySet()) {
      var c=new TownPaths.Corridor();c.building=entry.getKey();c.owner=other.owner;c.home=other.logisticsHome;
      c.steps.add(new TownPaths.Step(entry.getValue(),Direction.SOUTH,false));paths.corridors.put(c.building,c);
    }
    var route=route(r,start,blocked,end);route.building=other.project().id;route.cursor=1;
    paths.index();
    r.worker.tools.setStackInSlot(0,new ItemStack(Items.IRON_SHOVEL));
    r.worker.tools.setStackInSlot(1,new ItemStack(Items.IRON_PICKAXE));
    for(int y=0;y<4;y++)level.setBlock(blocked.above(y),Blocks.BRICKS.defaultBlockState(),3);
    var savedSteps=route.steps.stream().map(TownPaths.Step::save).toList();
    boolean[] observed={false};
    h.onEachTick(()->{
      r.worker.landscaping.tick(r.site);
      if(route.blockedAt!=null){
        observed[0]=true;
        var reloaded=TownPaths.load(paths.save(new CompoundTag())).routes.get(route.id);
        h.assertTrue(blocked.equals(reloaded.blockedAt) && reloaded.cursor==1,"Lost blocked cell or progress");
        for(int y=0;y<4;y++)level.removeBlock(blocked.above(y),false);
        return;
      }
      if(!observed[0])return;
      h.assertTrue(paths.routes.size()>=1 && paths.routes.get(route.id)==route
          && route.steps.stream().map(TownPaths.Step::save).toList().equals(savedSteps)
          && paths.corridors.containsKey(other.project().id),"Obstruction changed the accepted path or entrance");
      h.succeed();
    });
  }

  @GameTest(template="empty",timeoutTicks=40)
  public static void dead_end_gate_tries_other_sides_before_nearby_exits(GameTestHelper h) {
    BlockPos door=h.absolutePos(new BlockPos(10,1,15));
    BlockPos deadEnd=door.east(4), nearby=deadEnd.north(), north=door.north(4), west=door.west(4);
    var goals=List.of(deadEnd,nearby,north,west);
    h.assertTrue(PathNetworkPlanning.alternativeExits(door,goals,Set.of(deadEnd)).equals(List.of(north,west)),
        "Retried the same side while another exit direction was available");
    h.assertTrue(PathNetworkPlanning.alternativeExits(door,goals,Set.of(deadEnd,north,west)).equals(List.of(nearby)),
        "Dropped a viable second exit on a previously tried side");
    h.succeed();
  }

  @GameTest(template="empty",timeoutTicks=40)
  public static void failed_survey_sleeps_until_the_surveyed_area_or_network_changes(GameTestHelper h) {
    var r=rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);var level=h.getLevel();
    var pos=r.site.getBlockPos();var id=r.site.project().id;
    var paths=TownPaths.get(level);var hold=new TownPaths.SurveyHold();hold.branches=2;
    hold.checked.add(net.minecraft.world.level.ChunkPos.asLong(pos));paths.failedSurveys.put(id,hold);
    var saved=TownPaths.load(paths.save(new CompoundTag()));
    saved.terrainChanged(pos.east(128));
    h.assertTrue(!saved.needsSurvey(level,id,2),"Unrelated edits restarted a saved survey");
    saved.terrainChanged(pos);
    h.assertTrue(saved.needsSurvey(level,id,2),"Clearing the surveyed entrance did not wake the job");
    saved.failedSurveys.put(id,hold);
    h.assertTrue(saved.needsSurvey(level,id,3),"New branch did not offer a new connection");
    h.succeed();
  }

  @GameTest(template="empty",timeoutTicks=40)
  public static void planner_tries_a_different_approach_to_a_blocked_junction(GameTestHelper h) {
    ground(h);
    BlockPos start=h.absolutePos(new BlockPos(10,1,15)),end=start.east(6);
    for(int i=0;i<=6;i++)h.getLevel().setBlock(start.east(i).below(),Blocks.DIRT_PATH.defaultBlockState(),3);
    boolean[] rejected={false};
    var planner=new PathPlanner(new PathRules(h.getLevel(),UUID.randomUUID(),UUID.randomUUID()),start,List.of(end),null,null,
        path->{
          if(path.get(path.size()-2).feet.equals(end.west())){rejected[0]=true;return false;}
          return true;
        });
    plan(planner);
    h.assertTrue(rejected[0] && planner.result!=null && planner.result.get(planner.result.size()-1).feet.equals(end),
        "Planner failed to approach the junction from another direction");
    h.succeed();
  }
  static LuminaCampfire fire(GameTestHelper h,BlockPos pos) {h.setBlock(pos,TownContent.CAMPFIRE.get());return (LuminaCampfire)h.getLevel().getBlockEntity(h.absolutePos(pos));}
  static ServerPlayer resting(GameTestHelper h,BlockPos pos) {
    var p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"TownRestTest"));p.setPos(Vec3.atBottomCenterOf(h.absolutePos(pos)));p.tickCount=300;p.setHealth(10);
    p.getPersistentData().putLong("AutomatonsLastDamage",h.getLevel().getGameTime()-300);return p;
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void route_journal_uses_project_ids_and_preserves_interrupted_jobs(GameTestHelper h) {
    var r=rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);var p=h.absolutePos(new BlockPos(16,1,16));var route=route(r,p,p.east());route.cursor=1;route.worker=r.worker.getUUID();
    var data=TownPaths.get(h.getLevel());var c=new TownPaths.Corridor();c.building=route.building;c.owner=route.owner;c.home=route.home;c.steps.addAll(route.steps);data.corridors.put(c.building,c);data.index();
    h.setBlock(new BlockPos(19,1,16),Blocks.OAK_LOG);var help=data.request(route,p.east(3));help.lumberton=UUID.randomUUID();data.decorations.put(p.south(3).asLong(),route.owner);
    var restored=TownPaths.load(data.save(new CompoundTag()));restored.maintain(h.getLevel());
    h.assertTrue(restored.routes.containsKey(route.id)&&restored.corridors.containsKey(route.building)&&restored.routes.get(route.id).cursor==1,"Maintenance discarded a real project or its progress");
    h.assertTrue(restored.trees.containsKey(help.id)&&restored.trees.get(help.id).lumberton==null&&restored.reserved(p),"Tree request, claim release or corridor persistence failed");
    WorldData.get(h.getLevel()).buildings.remove(r.site.identity);restored.maintain(h.getLevel());
    h.assertTrue(restored.decorations.containsKey(p.south(3).asLong()),"Decoration ownership lost on reload");h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void path_planner_reuses_existing_path_and_does_not_change_terrain(GameTestHelper h) {
    ground(h);var l=h.getLevel();BlockPos start=h.absolutePos(new BlockPos(3,1,10)),goal=start.east(18);
    for(int x=3;x<=21;x++)for(int z=11;z<=12;z++)h.setBlock(new BlockPos(x,0,z),Blocks.DIRT_PATH);
    var p=new PathPlanner(new PathRules(l,UUID.randomUUID(),UUID.randomUUID()),start,List.of(goal),null);plan(p);
    h.assertTrue(p.done&&p.result!=null,"No feasible open-ground route: "+p.issue);
    h.assertTrue(p.result.stream().filter(s->l.getBlockState(s.feet.below()).is(Blocks.DIRT_PATH)).count()>10,"Ignored inexpensive existing path");
    h.assertTrue(l.getBlockState(start.below()).is(Blocks.GRASS_BLOCK),"Planner mutated terrain before accepting complete route");h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void bridges_require_complete_four_wide_deck_and_railings(GameTestHelper h) {
    ground(h);var r=rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);BlockPos feet=h.absolutePos(new BlockPos(18,1,18));var step=new TownPaths.Step(feet,Direction.SOUTH,true);
    var route=route(r,feet);route.steps.clear();route.steps.add(step);TownPaths.get(h.getLevel()).index();
    h.assertTrue(step.floors().size()==4&&step.walking().size()==2,"Incorrect bridge dimensions");
    h.assertTrue(!PathPlanner.compatibleFootprints(List.of(step,new TownPaths.Step(feet.north(),Direction.EAST,false))),"Bridge railing intersects a planned walking approach");
    for(var floor:step.floors())h.getLevel().setBlock(floor,Blocks.OAK_PLANKS.defaultBlockState(),3);
    h.assertTrue(!PathRules.usable(h.getLevel(),step),"Unrailed deck became usable");
    for(var rail:List.of(feet.north(),feet.south(2)))h.getLevel().setBlock(rail,Blocks.OAK_FENCE.defaultBlockState(),3);
    h.assertTrue(PathRules.usable(h.getLevel(),step),"Complete bridge does not have Guard clearance");
    var guard=Automatons.GUARDINGTON.get().create(h.getLevel());guard.setJob(WorkerJob.GUARDINGTON);
    h.assertTrue(PathTravel.incompleteBridge(guard,feet),"Other workers can use unregistered bridge");route.complete=true;TownPaths.get(h.getLevel()).index();
    h.assertTrue(!PathTravel.incompleteBridge(guard,feet),"Complete bridge remains forbidden");
    h.getLevel().removeBlock(feet.north(),false);TownPaths.get(h.getLevel()).damaged(feet);
    h.assertTrue(!route.complete&&PathTravel.incompleteBridge(guard,feet),"Damage did not schedule repair and close bridge");h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void bridge_planning_crosses_small_gap_and_rejects_oversized_gap(GameTestHelper h) {
    ground(h);var l=h.getLevel();for(int x=8;x<13;x++)for(int z=0;z<32;z++){h.setBlock(new BlockPos(x,0,z),Blocks.WATER);h.setBlock(new BlockPos(x,-1,z),Blocks.WATER);}
    BlockPos start=h.absolutePos(new BlockPos(5,1,16)),goal=h.absolutePos(new BlockPos(17,1,16));
    var p=new PathPlanner(new PathRules(l,UUID.randomUUID(),UUID.randomUUID()),start,List.of(goal),null);plan(p);
    h.assertTrue(p.result!=null&&p.result.stream().anyMatch(s->s.bridge),"Small water crossing was not planned: "+p.issue);
    h.assertTrue(p.result.stream().filter(s->s.bridge).count()<=16,"Unsupported limit exceeded");
    for(int x=7;x<25;x++)for(int z=0;z<32;z++){h.setBlock(new BlockPos(x,0,z),Blocks.WATER);h.setBlock(new BlockPos(x,-1,z),Blocks.WATER);}
    var q=new PathPlanner(new PathRules(l,UUID.randomUUID(),UUID.randomUUID()),start,List.of(h.absolutePos(new BlockPos(28,1,16))),null);plan(q);
    h.assertTrue(q.result==null||q.result.stream().filter(s->s.bridge).count()<=16,"Oversized direct crossing accepted");h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void lumber_corridor_does_not_authorize_crosscuts_or_overlapping_workspaces(GameTestHelper h) {
    var r=rig(h,WorksitePurpose.LUMBER,WorkerJob.LUMBERTON);var p=h.absolutePos(new BlockPos(16,1,16));var data=TownPaths.get(h.getLevel());
    var c=new TownPaths.Corridor();c.building=r.site.project().id;c.owner=r.home.owner;c.home=r.home.identity;c.steps.add(new TownPaths.Step(p,Direction.SOUTH,false));data.corridors.put(c.building,c);data.index();
    var rules=new PathRules(h.getLevel(),r.home.owner,r.home.identity);
    h.assertTrue(rules.allowedArea(p,null)&&!rules.allowedArea(p.east(3),null),"Lumber corridor permits a crosscut");
    var other=new BuildingProject();other.anchor=p;other.purpose=WorksitePurpose.LANDSCAPE;other.owner=r.home.owner;other.home=r.home.identity;other.totem=UUID.randomUUID();other.ready=true;
    WorldData.get(h.getLevel()).buildings.put(other.totem,other);
    h.assertTrue(!new PathRules(h.getLevel(),r.home.owner,r.home.identity).allowedArea(p,null),"Corridor bypassed a second overlapping workspace");
    h.assertTrue(data.reserved(p)&&data.reserved(p.south()),"Both corridor columns must prevent replanting");h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void guard_burst_crossing_spends_exact_energy_filters_targets_and_persists(GameTestHelper h) {
    var r=rig(h,WorksitePurpose.HUNT,WorkerJob.GUARDINGTON);var g=r.worker;g.operating(50000);g.setHealth(7);
    var enemy=EntityType.SPIDER.create(h.getLevel());enemy.setNoAi(true);enemy.setPos(g.position().add(3,0,0));h.getLevel().addFreshEntity(enemy);
    var outside=EntityType.SPIDER.create(h.getLevel());outside.setNoAi(true);outside.setPos(g.position().add(13,0,13));h.getLevel().addFreshEntity(outside);
    var sheep=EntityType.SHEEP.create(h.getLevel());sheep.setNoAi(true);sheep.setPos(g.position().add(2,0,0));h.getLevel().addFreshEntity(sheep);float sheepHealth=sheep.getHealth();
    h.assertTrue(g.hurt(g.damageSources().magic(),2),"Damage was rejected");
    h.assertTrue(g.emergency.recovering&&g.operating()==10000,"Downward crossing did not retain exactly 10 Lumina");
    h.assertTrue(Math.abs(enemy.getHealth()-4)<.01&&outside.getHealth()==16&&sheep.getHealth()==sheepHealth,"Damage scale or spherical/animal filtering incorrect: "+enemy.getHealth());
    g.emergency.damaged(7);h.assertTrue(enemy.getHealth()==4&&g.operating()==10000,"Repeated event duplicated burst");
    var restored=Automatons.GUARDINGTON.get().create(h.getLevel());restored.setJob(WorkerJob.GUARDINGTON);restored.emergency.load(g.emergency.save());
    h.assertTrue(restored.emergency.recovering,"Recovery lost on load");
    g.setHealth(g.getMaxHealth()/2);g.operating(99999);h.assertTrue(g.emergency.tick(),"Rearmed before half charge");g.operating(100000);h.assertTrue(!g.emergency.tick()&&!g.emergency.recovering,"Did not rearm after both halves recovered");h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void guard_low_reserve_retreats_and_fatal_hit_stays_fatal(GameTestHelper h) {
    var r=rig(h,WorksitePurpose.HUNT,WorkerJob.GUARDINGTON);var g=r.worker;g.operating(9000);g.setHealth(7);g.hurt(g.damageSources().magic(),2);
    h.assertTrue(g.emergency.recovering&&g.operating()==9000,"Low reserve spent energy or skipped retreat");
    var fatal=Automatons.GUARDINGTON.get().create(h.getLevel());fatal.setJob(WorkerJob.GUARDINGTON);fatal.setHealth(7);fatal.operating(200000);h.getLevel().addFreshEntity(fatal);fatal.hurt(fatal.damageSources().fellOutOfWorld(),1000);
    h.assertTrue(!fatal.isAlive()&&!fatal.emergency.recovering&&fatal.operating()==200000,"Fatal damage resurrected or burst");h.succeed();
  }
  // @GameTest(template="empty",timeoutTicks=40)
  public static void campfire_whole_fuel_save_type_and_shared_healing_budget(GameTestHelper h) {
    ground(h);var a=fire(h,new BlockPos(10,1,10));var b=fire(h,new BlockPos(12,1,10));var p=resting(h,new BlockPos(11,1,12));
    h.assertTrue(a.fuel()&&a.charge==25000,"Shard fuel incorrect");a.charge=76000;h.assertTrue(!a.fuel()&&a.charge==76000,"Partial fuel accepted");a.charge=100000;b.charge=100000;
    h.assertTrue(a.heal(p)==1&&a.charge==98000&&p.getHealth()==11,"Rest healing/accounting incorrect");
    h.assertTrue(b.heal(p)==0&&b.charge==100000,"Overlapping campfires multiplied healing");
    CompoundTag save=a.saveWithFullMetadata();h.assertTrue(save.getString("id").equals("automatons:lumina_campfire"),"Custom block entity saved vanilla type");
    var restored=BlockEntity.loadStatic(a.getBlockPos(),a.getBlockState(),save);h.assertTrue(restored instanceof LuminaCampfire c&&c.charge==98000,"Campfire reserve did not survive reload");h.succeed();
  }
  // @GameTest(template="empty",timeoutTicks=40)
  public static void campfire_damage_delay_barriers_extinguishing_and_fractional_healing(GameTestHelper h) {
    ground(h);var f=fire(h,new BlockPos(10,1,10));f.charge=100000;var p=resting(h,new BlockPos(10,1,13));
    p.getPersistentData().putLong("AutomatonsLastDamage",h.getLevel().getGameTime());h.assertTrue(f.heal(p)==0,"Damage did not reset safe delay");p.getPersistentData().putLong("AutomatonsLastDamage",h.getLevel().getGameTime()-200);
    for(int y=1;y<=3;y++)h.setBlock(new BlockPos(10,y,12),Blocks.STONE);h.assertTrue(f.heal(p)==0,"Healed through solid barrier");for(int y=1;y<=3;y++)h.setBlock(new BlockPos(10,y,12),Blocks.AIR);
    h.getLevel().setBlock(f.getBlockPos(),f.getBlockState().setValue(CampfireBlock.LIT,false),3);h.assertTrue(f.heal(p)==0,"Extinguished campfire healed");h.getLevel().setBlock(f.getBlockPos(),f.getBlockState().setValue(CampfireBlock.LIT,true),3);
    p.setHealth(19.5f);h.assertTrue(f.heal(p)==.5f&&f.charge==99000,"Charged for healing beyond actual missing health");h.succeed();
  }

  // @GameTest(template="empty",timeoutTicks=40)
  public static void new_recipes_and_campfire_drop_preserve_charge(GameTestHelper h) {
    for(String name:List.of("lumina_lamp","lumina_lantern","lumina_campfire"))h.assertTrue(h.getLevel().getRecipeManager().byKey(Automatons.id(name)).isPresent(),"Recipe failed to load: "+name);
    var f=fire(h,new BlockPos(10,1,10));f.charge=37000;
    var drops=Block.getDrops(f.getBlockState(),h.getLevel(),f.getBlockPos(),f);
    h.assertTrue(drops.size()==1&&drops.get(0).is(TownContent.CAMPFIRE.get().asItem()),"Campfire did not drop exactly one reusable block");
    var saved=BlockItem.getBlockEntityData(drops.get(0));h.assertTrue(saved!=null&&saved.getInt("Charge")==37000,"Pickup lost reserve");
    h.assertTrue(TownContent.LAMP.get().defaultBlockState().getLightEmission()==15&&Luminancy.LANTERN.get().defaultBlockState().getLightEmission()==15,"Light levels differ from defaults");h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void paused_lights_and_ashwisp_are_absent(GameTestHelper h) {
    var level=h.getLevel();
    for(String name:List.of("lumina_lamp","lumina_lantern","lumina_campfire","lumina_ember","ashwisp_spawn_egg")){
      var id=Automatons.id(name);
      h.assertTrue(!net.minecraftforge.registries.ForgeRegistries.ITEMS.containsKey(id),"Registered item "+id);
      h.assertTrue(!net.minecraftforge.registries.ForgeRegistries.BLOCKS.containsKey(id),"Registered block "+id);
      h.assertTrue(level.getRecipeManager().byKey(id).isEmpty(),"Loaded recipe "+id);
    }
    h.assertTrue(!net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.containsKey(Automatons.id("ashwisp"))
        && !net.minecraftforge.registries.ForgeRegistries.SOUND_EVENTS.containsKey(Automatons.id("ashwisp"))
        && !net.minecraftforge.registries.ForgeRegistries.BLOCK_ENTITY_TYPES.containsKey(Automatons.id("lumina_campfire")),
        "Ashwisp or campfire is still registered");
    h.assertTrue(Automatons.BURST_SOUND.isPresent() && Automatons.MOURNING_SOUND.isPresent(),"Missing active town sounds");
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void idle_landscaper_plants_only_beside_completed_paths(GameTestHelper h) {
    var r=rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);
    var w=r.worker;var level=h.getLevel();var data=TownPaths.get(level);
    var road=route(r,w.blockPosition().east(2));road.complete=true;
    for(var floor:road.steps.get(0).floors())level.setBlock(floor,Blocks.DIRT_PATH.defaultBlockState(),3);
    data.index();w.setOnGround(true);
    var target=road.steps.get(0).feet.north();
    var offRoad=w.blockPosition().west();
    var tag=new CompoundTag();tag.putLong("Decoration",offRoad.asLong());
    w.cargo.setStackInSlot(0,new ItemStack(Items.OAK_LEAVES,2));
    w.cargo.setStackInSlot(1,new ItemStack(Items.DANDELION,2));
    r.site.landscapeFlowers=false;w.landscaping.load(tag);w.landscaping.tick(r.site);
    h.assertTrue(w.mining.carried(Items.DANDELION)==2,"Flowers planted while disabled");
    var restored=new Station(r.site.getBlockPos(),r.site.getBlockState());restored.load(r.site.saveWithoutMetadata());
    h.assertTrue(!restored.landscapeFlowers,"Lost the flower setting on reload");
    r.site.landscapeFlowers=true;w.landscaping.load(tag);w.landscaping.tick(r.site);
    h.assertTrue(level.getBlockState(target).is(Blocks.DANDELION) && data.decorations.containsKey(target.asLong())
        && level.isEmptyBlock(offRoad) && w.mining.carried(Items.OAK_LEAVES)==2
        && w.mining.carried(Items.DANDELION)==1,"Expected one supplied flower on the saved path border");
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void tree_help_is_one_owned_request_outside_normal_lumber_range(GameTestHelper h) {
    var r=rig(h,WorksitePurpose.LUMBER,WorkerJob.LUMBERTON);var root=r.site.getBlockPos().east(r.site.workRange()+5);var l=h.getLevel();l.setBlock(root.below(),Blocks.GRASS_BLOCK.defaultBlockState(),2);
    for(int y=0;y<5;y++)l.setBlock(root.above(y),Blocks.OAK_LOG.defaultBlockState(),2);
    for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)l.setBlock(root.offset(x,5,z),Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE,1),2);
    var tree=TreeFinder.inspect(l,root,null).tree();h.assertTrue(tree!=null&&!TreeFinder.rootWithin(r.site,tree),"Tree fixture is not outside ordinary range");
    var route=route(r,root);var data=TownPaths.get(l);Landscaping.requestTrees(l,data,route);var request=data.trees.values().stream()
        .filter(t->t.route.equals(route.id)).findFirst().orElseThrow();h.assertTrue(data.request(route,root)==request,"Duplicate tree-removal request");
    h.assertTrue(TreeFinder.rootWithin(r.site,tree)&&PathTreeHelp.claim(r.worker)==request,"Approved obstruction cannot be claimed outside normal harvesting area");
    var copy=TownPaths.load(data.save(new CompoundTag()));h.assertTrue(copy.trees.get(request.id).root.equals(root)&&copy.reserved(root),"Reload lost the exact obstruction or no-replant corridor");
    r.worker.setJob(WorkerJob.LANDSCAPER);copy.maintain(l);h.assertTrue(copy.trees.get(request.id).lumberton==null,"Reassignment retained stale tree claim");h.succeed();
  }
  // @GameTest(template="empty",timeoutTicks=40)
  public static void ash_wisp_telegraphs_damage_without_terrain_changes(GameTestHelper h) {
    ground(h);var l=h.getLevel();var wisp=TownContent.ASHWISP.get().create(l);wisp.setNoAi(true);wisp.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(12,2,12))));l.addFreshEntity(wisp);
    var sheep=EntityType.SHEEP.create(l);sheep.setNoAi(true);sheep.setPos(wisp.position().add(3,0,0));l.addFreshEntity(sheep);wisp.setTarget(sheep);float before=sheep.getHealth();
    for(int i=0;i<TownBalance.ASHWISP_COOLDOWN;i++)wisp.aiStep();h.assertTrue(wisp.flare()==20&&sheep.getHealth()==before,"Flare was not telegraphed before damage");
    for(int i=0;i<20;i++)wisp.aiStep();h.assertTrue(sheep.getHealth()==before-3&&wisp.flare()==0,"Flare damage/cooldown incorrect");
    h.assertTrue(l.getBlockState(h.absolutePos(new BlockPos(12,0,12))).is(Blocks.GRASS_BLOCK),"Flare destroyed terrain");
    var n=new CompoundTag();wisp.addAdditionalSaveData(n);var restored=TownContent.ASHWISP.get().create(l);restored.readAdditionalSaveData(n);h.assertTrue(restored.flare()==0&&n.getInt("FlareCooldown")==80,"Reload resumed an untelegraphed attack");h.succeed();
  }
}

