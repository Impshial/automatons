package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_settlement")
@PrefixGameTestTemplate(false)
public final class SettlementGameTests {
  @GameTest(template="empty")
  public static void hall_landings_cover_both_leaves_in_every_rotation(GameTestHelper h) {
    var hall=new BuildingProject();hall.purpose=WorksitePurpose.PEDESTAL_HALL;
    hall.anchor=Update0170GameTests.origin(h);
    for(Direction front:Direction.Plane.HORIZONTAL){
      hall.front=front;
      var expected=new HashSet<BlockPos>();
      for(var leaf:BuildingEntrances.of(hall,h.getLevel()))expected.add(leaf.outside());
      var actual=new HashSet<>(BuildingEntrances.hallThreshold(hall,h.getLevel(),false).walking());
      actual.addAll(BuildingEntrances.hallThreshold(hall,h.getLevel(),true).walking());
      h.assertTrue(actual.size()==4 && actual.equals(expected),"Landing missed a door leaf at "+front);
    }
    h.succeed();
  }

  @GameTest(template="empty",batch="hall_initial_paths",timeoutTicks=3000)
  public static void initial_survey_connects_both_hall_doors(GameTestHelper h) {
    checkHallPaths(h,false);
  }

  @GameTest(template="empty",batch="hall_saved_paths",timeoutTicks=3000)
  public static void saved_village_connects_the_missing_hall_door(GameTestHelper h) {
    checkHallPaths(h,true);
  }

  private static BuildingProject placeHall(GameTestHelper h,TownExpansionGameTests.Rig rig) {
    var level=h.getLevel();
    var worker=rig.worker();
    var hall=new BuildingProject();
    hall.purpose=WorksitePurpose.PEDESTAL_HALL;hall.ready=true;hall.approved=true;hall.created=-1;
    hall.owner=worker.owner;hall.home=worker.homeId;hall.totem=rig.home().identity;
    hall.anchor=h.absolutePos(new BlockPos(20,1,19));
    WorldData.get(level).buildings.put(hall.totem,hall);
    var template=hall.template(level);
    for(var cell:template.cells)
      level.setBlock(template.world(hall.anchor,hall.front,cell.local()),cell.state().rotate(template.rotationFor(hall.front)),18);
    return hall;
  }

  @GameTest(template="empty",batch="hall_added",timeoutTicks=900)
  public static void new_hall_connects_each_door_when_its_landing_is_clear(GameTestHelper h) {
    var level=h.getLevel();
    var rig=TownExpansionGameTests.rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);
    var paths=TownPaths.get(level);
    var street=TownExpansionGameTests.route(rig,h.absolutePos(new BlockPos(15,1,8)),h.absolutePos(new BlockPos(16,1,8)));
    street.complete=true;street.cursor=2;
    paths.roots.put(street.home,street.building);paths.surveyedHomes.add(street.home);
    PathNetworkPlanning.tick(rig.worker());
    var hall=placeHall(h,rig);
    var rear=BuildingEntrances.hallThreshold(hall,level,true);
    var obstacle=rear.walking().get(1);
    level.setBlock(obstacle,Blocks.BRICKS.defaultBlockState(),2);
    boolean[] cleared={false};
    h.onEachTick(()->{
      PathNetworkPlanning.tick(rig.worker());
      var roads=paths.routes.values().stream().filter(r->hall.id.equals(r.building) && !r.draft).toList();
      if(roads.isEmpty())return;
      if(!cleared[0]){
        h.assertTrue(roads.size()==1 && !roads.get(0).rearEntrance && level.getBlockState(obstacle).is(Blocks.BRICKS),
            "Blocked rear door interfered with the front path");
        level.removeBlock(obstacle,false);paths.terrainChanged(obstacle);cleared[0]=true;
        return;
      }
      if(roads.size()<2)return;
      h.assertTrue(roads.size()==2 && roads.stream().anyMatch(r->r.rearEntrance && r.steps.get(0).walking().containsAll(rear.walking()))
          && street.complete && street.cursor==2,"New Hall failed to join the saved network at both doors");
      h.succeed();
    });
  }

  private static void checkHallPaths(GameTestHelper h,boolean existing) {
    var level=h.getLevel();
    var rig=TownExpansionGameTests.rig(h,WorksitePurpose.LANDSCAPE,WorkerJob.LANDSCAPER);
    var worker=rig.worker();
    var hall=placeHall(h,rig);
    var paths=TownPaths.get(level);
    var front=BuildingEntrances.hallThreshold(hall,level,false);
    var rear=BuildingEntrances.hallThreshold(hall,level,true);
    var legacy=new TownPaths.Route();
    if(existing){
      paths.roots.put(hall.home,rig.site().project().id);paths.surveyedHomes.add(hall.home);
      legacy.owner=hall.owner;legacy.home=hall.home;legacy.building=hall.id;legacy.complete=true;
      var outward=BuildingEntrances.settlement(hall,level).outward();
      for(int i=0;i<8;i++)legacy.steps.add(new TownPaths.Step(front.feet.relative(outward,i),front.side,false));
      legacy.cursor=legacy.steps.size();paths.routes.put(legacy.id,legacy);
      var corridor=new TownPaths.Corridor();corridor.owner=hall.owner;corridor.home=hall.home;corridor.building=hall.id;
      corridor.steps.add(front);paths.corridors.put(hall.id,corridor);
      for(var row:legacy.steps)for(var floor:row.floors())level.setBlock(floor,Blocks.DIRT_PATH.defaultBlockState(),2);
      paths.index();
    }
    var helper=TownExpansionGameTests.hireLandscaper(rig.site(),worker);
    worker.tools.setStackInSlot(0,new ItemStack(Items.IRON_SHOVEL));
    worker.tools.setStackInSlot(1,new ItemStack(Items.IRON_PICKAXE));
    long[] published={-1};
    h.onEachTick(()->{
      var status=PathNetworkPlanning.tick(worker);PathNetworkPlanning.tick(helper);
      var roads=paths.routes.values().stream().filter(r->hall.home.equals(r.home)).toList();
      if(h.getTick()==2990)h.fail("Hall path stalled: "+status+", "+worker.status()+" at "+worker.blockPosition()+", rows="
          + roads.stream().map(r->r.cursor+"/"+r.steps.size()+" next "+(r.cursor<r.steps.size()?r.steps.get(r.cursor).feet:"done")+" "+r.issue).toList());
      if(roads.size()<2 || roads.stream().anyMatch(r->r.draft))return;
      h.assertTrue(roads.size()==2,"Scheduled a duplicate Hall route");
      if(published[0]<0){published[0]=h.getTick();worker.setNoAi(false);}
      if(h.getTick()<published[0]+TownBalance.NETWORK_RECHECK_TICKS+1)return;
      if(roads.stream().anyMatch(r->!r.complete))return;
      for(var landing:List.of(front,rear))for(var floor:landing.floors())
        h.assertTrue(level.getBlockState(floor).is(Blocks.DIRT_PATH),"Unpaved Hall landing at "+floor);
      var back=roads.stream().filter(r->r.rearEntrance).findFirst().orElseThrow();
      var first=roads.stream().filter(r->r!=back).findFirst().orElseThrow();
      var original=new HashSet<BlockPos>();first.steps.forEach(s->original.addAll(s.walking()));
      h.assertTrue(original.containsAll(front.walking()) && back.steps.get(0).walking().containsAll(rear.walking())
          && original.contains(back.steps.get(back.steps.size()-1).feet),"Hall doors did not join the same road");
      var restored=TownPaths.load(paths.save(new net.minecraft.nbt.CompoundTag()));
      restored.maintain(level);
      h.assertTrue(restored.routes.get(back.id).entranceId().equals(TownPaths.hallRearId(hall.id))
          && restored.corridors.containsKey(TownPaths.hallRearId(hall.id))
          && rear.walking().stream().allMatch(p->restored.inCorridor(hall.id,p)),"Lost rear connection on reload");
      var rules=new PathRules(level,hall.owner,hall.home);
      h.assertTrue(back.steps.stream().allMatch(s->rules.step(s,null)),"Rear path crosses a protected cell");
      if(existing)h.assertTrue(first==legacy && legacy.complete && legacy.cursor==8 && legacy.steps.size()==8,
          "Existing Hall road was rebuilt");
      h.succeed();
    });
  }

  private static final long WAVE_HIT_SEED = 4096L; // Hits both greeting rolls.
  private static final long PLAYER_ONLY_WAVE_SEED = 6144L; // Hits one in two, misses one in four.
  @GameTest(template="empty", batch="wave")
  public static void passing_workers_exchange_one_wave_without_leaving_their_route(GameTestHelper h) {
    var level = h.getLevel();
    var at = Update0170GameTests.origin(h);
    var first = Automatons.LUMBERTON.get().create(level);
    var second = Automatons.GUARDINGTON.get().create(level);
    first.moveTo(Vec3.atBottomCenterOf(at));
    second.moveTo(Vec3.atBottomCenterOf(at.east(3)));
    first.setOnGround(true);
    second.setOnGround(true);
    level.addFreshEntity(first);
    level.addFreshEntity(second);
    long now = level.getGameTime();
    first.getRandom().setSeed(WAVE_HIT_SEED);
    first.wave.encounter(List.of(second),now);
    h.assertTrue(first.waveStart() == -1 && second.waveStart() == -1,"Stationary workers greeted each other");
    first.setDeltaMovement(.12,0,0);
    var wall = at.east();
    for (int y=0; y<4; y++) level.setBlock(wall.above(y),Blocks.STONE.defaultBlockState(),2);
    first.wave.encounter(List.of(second),now);
    h.assertTrue(first.waveStart() == -1,"Worker greeted through a wall");
    for (int y=0; y<4; y++) level.removeBlock(wall.above(y),false);
    first.getRandom().setSeed(PLAYER_ONLY_WAVE_SEED);
    first.wave.encounter(List.of(second),now);
    first.getRandom().setSeed(WAVE_HIT_SEED);
    first.wave.encounter(List.of(second),now);
    h.assertTrue(first.waveStart() == -1,"Same encounter rolled again");
    first.wave.encounter(List.of(),now);
    first.tickCount += Math.floorMod(-first.getId() - first.tickCount,12);
    first.wave.tick();
    h.assertTrue(first.waveStart() == now && second.waveStart() == now + WorkerWave.REPLY_DELAY,
        "Passing worker and Guardian did not exchange a timed greeting");
    h.assertTrue(first.wave.looking() && !second.wave.looking() && first.getDeltaMovement().x == .12,
        "Greeting changed movement or skipped the reply delay");
    first.wave.look();
    h.assertTrue(Math.abs(first.getLookControl().getWantedX() - second.getX()) < .001,"Wrong greeting target");
    first.operating(0);
    first.wave.tick();
    h.assertTrue(first.waveStart() == -1,"Shutdown retained the wave");
    first.discard();
    second.discard();
    h.succeed();
  }

  @GameTest(template="empty", batch="wave_player")
  public static void nearby_player_gets_a_greeting_and_a_shared_cooldown(GameTestHelper h) {
    var level = h.getLevel();
    var at = Update0170GameTests.origin(h);
    var player = h.makeMockPlayer();
    player.setPos(Vec3.atBottomCenterOf(at));
    long now = level.getGameTime();
    var first = Automatons.LUMBERTON.get().create(level);
    first.moveTo(Vec3.atBottomCenterOf(at.east(2)));
    first.getRandom().setSeed(1); // Misses both rolls.
    first.wave.encounter(List.of(player), now);
    h.assertTrue(first.waveStart() == -1, "Player greeted on a missed roll");
    first.wave.encounter(List.of(), now);
    first.getRandom().setSeed(PLAYER_ONLY_WAVE_SEED);
    first.wave.encounter(List.of(player), now);
    h.assertTrue(first.waveStart() == now, "Nearby player missed the greeting");
    var second = Automatons.LUMBERTON.get().create(level);
    second.moveTo(Vec3.atBottomCenterOf(at.east(3)));
    second.getRandom().setSeed(WAVE_HIT_SEED);
    second.wave.encounter(List.of(player), now + 45 * 20 - 1);
    h.assertTrue(second.waveStart() == -1, "Another worker greeted the player before 45 seconds");
    second.wave.encounter(List.of(player), now + 90 * 20);
    h.assertTrue(second.waveStart() == now + 90 * 20, "Player still on cooldown after 90 seconds");
    player.discard();
    h.succeed();
  }

  @GameTest(template="empty")
  public static void negative_center_chunk_includes_entire_square(GameTestHelper h) {
    var center=new BlockPos(-1,80,-16);
    var first=LoaderTickets.coverage(center);
    h.assertTrue(first.size()==289 && first.equals(LoaderTickets.coverage(new BlockPos(-16,-50,-1))),"Shifted territory");
    for (int x=-10;x<=8;x++) for(int z=-10;z<=8;z++) {
      boolean inside=x>=-9 && x<=7 && z>=-9 && z<=7;
      var chunk=new ChunkPos(x,z);
      for(var pos:List.of(chunk.getWorldPosition(),new BlockPos(chunk.getMaxBlockX(),240,chunk.getMaxBlockZ())))
        h.assertTrue(inside==PedestalNetworks.contains(center,pos) && inside==first.contains(chunk.toLong()),"Chunk "+chunk);
    }
    h.succeed();
  }

  private static boolean click(ServerPlayer player,BlockPos p,Direction face) {
    var event=new PlayerInteractEvent.RightClickBlock(player,InteractionHand.MAIN_HAND,p,
        new BlockHitResult(Vec3.atCenterOf(p),face,p,false));
    WorkerDoors.playerDoor(event);
    return event.isCanceled();
  }

  @GameTest(template="empty")
  public static void hall_kit_uses_fresh_cut_copper_and_accepts_aged_roof(GameTestHelper h) {
    var hall = new BuildingProject();
    hall.purpose = WorksitePurpose.PEDESTAL_HALL;
    var kit = TestingCommands.materials(h.getLevel(), hall.purpose);
    h.assertTrue(kit.getOrDefault(Items.CUT_COPPER, 0) == 4 && kit.getOrDefault(Items.CUT_COPPER_STAIRS, 0) == 16
        && !kit.containsKey(Items.WAXED_WEATHERED_CUT_COPPER) && !kit.containsKey(Items.WAXED_WEATHERED_CUT_COPPER_STAIRS),
        "Incorrect copper in Hall kit");
    var stair = Blocks.CUT_COPPER_STAIRS.defaultBlockState();
    for (var installed : List.of(Blocks.WEATHERED_CUT_COPPER_STAIRS, Blocks.WAXED_WEATHERED_CUT_COPPER_STAIRS)) {
      var aged = installed.withPropertiesOf(stair);
      h.assertTrue(hall.matchesExisting(aged, stair), "Patina marked the Hall roof as damaged");
      h.assertTrue(!hall.matchesExisting(aged.rotate(Rotation.CLOCKWISE_90), stair), "Accepted a misaligned stair");
    }
    h.assertTrue(!hall.matchesExisting(Blocks.COPPER_BLOCK.defaultBlockState(), Blocks.CUT_COPPER.defaultBlockState()),
        "Accepted uncut copper");
    h.succeed();
  }

  @GameTest(template="empty")
  public static void players_operate_both_pairs_of_actual_hall_doors(GameTestHelper h) {
    var level=h.getLevel(); var t=BuildingTemplate.load(level,"pedestal_hall");
    var origin=Update0170GameTests.origin(h);
    var leaves=new ArrayList<BlockPos>();
    for(var cell:t.cells) if(cell.state().getBlock() instanceof DoorBlock) {
      var p=t.world(origin,Direction.NORTH,cell.local());
      if(cell.state().getValue(DoorBlock.HALF)==DoubleBlockHalf.LOWER) {
        leaves.add(p); level.setBlock(p.below(),Blocks.STONE.defaultBlockState(),2);
      }
      level.setBlock(p,cell.state(),18);
    }
    var first=Update0170GameTests.player(h,origin);
    var observer=Update0170GameTests.player(h,origin);
    for(var leaf:leaves) for(var face:List.of(Direction.NORTH,Direction.SOUTH)) {
      var mate=leaves.stream().filter(p -> p.distManhattan(leaf)==1).findFirst().orElseThrow();
      var second=level.getBlockState(mate);
      level.setBlock(mate,second.setValue(DoorBlock.OPEN,true),3);
      first.setPos(Vec3.atBottomCenterOf(leaf.relative(face)));
      h.assertTrue(click(first,leaf.above(),face),"Upper leaf ignored");
      for(var check:leaves) h.assertTrue(level.getBlockState(check).getValue(DoorBlock.OPEN)
          == (check.equals(leaf)||check.equals(mate)),"Other entrance changed");
      h.assertTrue(click(observer,leaf,face.getOpposite()) && !level.getBlockState(mate.above()).getValue(DoorBlock.OPEN),
          "Second player could not close the pair");
    }
    var leaf=leaves.get(0);
    level.removeBlock(leaves.get(1),false);
    h.assertTrue(!click(first,leaf,Direction.NORTH),"Single door intercepted");
    h.succeed();
  }

  @GameTest(template="empty",batch="post_stock")
  public static void posts_follow_bends_share_junctions_and_keep_shack_stock(GameTestHelper h) {
    var r=RunnerSupplyGameTests.rig(h,WorksitePurpose.LANDSCAPE);
    var level=r.level(); var paths=TownPaths.get(level);
    var landscaper=RunnerSupplyGameTests.worker(level,r.home(),r.source());
    var start=Update0170GameTests.origin(h);
    var route=new TownPaths.Route();
    route.home=r.home().identity;route.owner=r.home().owner;route.building=r.source().project().id;
    for(int i=0;i<=30;i++) {
      var feet=start.east(Math.min(i,15)).south(Math.max(0,i-15));
      var side=i<=15?Direction.SOUTH:Direction.WEST;
      route.steps.add(new TownPaths.Step(feet,side,false));
      for(int lane=-1;lane<=2;lane++) level.setBlock(feet.relative(side,lane).below(),Blocks.STONE.defaultBlockState(),2);
    }
    paths.routes.put(route.id,route);paths.index();
    var first=PathLights.inspect(level,r.source());
    h.assertTrue(first.fences()==6 && first.torches()==3 && route.posts.size()==3,"Incorrect initial post bill: "+first);
    h.assertTrue(route.posts.get(10).equals(start.east(10).south(2))
        && route.posts.get(20).equals(start.east(16).south(5)), "Wrong spacing or side around corner");
    var duplicate=TownPaths.Route.load(route.save()); duplicate.id=UUID.randomUUID();duplicate.posts.clear();
    paths.routes.put(duplicate.id,duplicate);paths.index();
    r.source().lightsReview=0;
    r.stock().insertItem(0,new ItemStack(Items.OAK_FENCE,2),false);
    r.stock().insertItem(1,new ItemStack(Items.TORCH),false);
    r.refresh();
    h.assertTrue(route.posts.equals(duplicate.posts),"Overlapping route planned duplicate posts");
    for(Item item:List.of(Items.OAK_FENCE,Items.TORCH)) {
      var d=r.network().demands.values().stream().filter(q -> q.kind.equals("site_path") && q.item==item).findFirst().orElseThrow();
      h.assertTrue(d.quantity==(item==Items.TORCH ? 2:4),"Staged stock counted twice");
      for(var chest:r.source().project().chests(level)) {
        var alias=new LogisticsNetwork.Endpoint(r.warehouse().identity,chest,null);
        h.assertTrue(!r.network().pickupSourceAllowed(level,alias,new ItemStack(item)),"Shack alias offered stock");
      }
    }
    var base=route.posts.get(10);
    level.setBlock(base,Blocks.OAK_FENCE.defaultBlockState(),3);
    level.setBlock(base.above(),Blocks.OAK_FENCE.defaultBlockState(),3);
    var repair=PathLights.inspect(level,r.source());
    h.assertTrue(repair.fences()==4 && repair.torches()==3 && TownPaths.Route.load(route.save()).posts.equals(route.posts),
        "Interrupted post counted again");
    for (Item item : List.of(Items.TORCH,Items.OAK_FENCE)) {
      r.stock().insertItem(item==Items.TORCH ? 1:0,new ItemStack(item,60),false);
      r.refresh();
      for (var chest:r.source().project().chests(level)) {
        var alias=new LogisticsNetwork.Endpoint(r.warehouse().identity,chest,null);
        h.assertTrue(!r.network().pickupSourceAllowed(level,alias,new ItemStack(item)),"Overstocked shack offered "+item);
      }
    }
    level.removeBlock(base.above(),false);
    level.removeBlock(base,false);
    r.source().lightsReview=0;
    landscaper.cargo.setStackInSlot(1,new ItemStack(Items.OAK_FENCE,2));
    landscaper.cargo.setStackInSlot(2,new ItemStack(Items.TORCH));
    landscaper.speed.set(5);
    h.onEachTick(() -> {
      landscaper.setPos(Vec3.atBottomCenterOf(base.north()));
      landscaper.landscaping.buildLight(r.source(),level,base);
      if(level.getBlockState(base.above(2)).is(Blocks.TORCH)) {
        h.assertTrue(level.getBlockState(base).is(Blocks.OAK_FENCE) && level.getBlockState(base.above()).is(Blocks.OAK_FENCE)
            && landscaper.mining.carried(Items.OAK_FENCE)==0 && landscaper.mining.carried(Items.TORCH)==0,
            "Post was built without its exact materials");
        landscaper.discard();r.finish(h);
      } else if(h.getTick()==90) h.fail("Post placement stopped at "+landscaper.status()
          +" with "+level.getBlockState(base)+", "+level.getBlockState(base.above())+", "+level.getBlockState(base.above(2))
          +"; fences="+landscaper.mining.carried(Items.OAK_FENCE)+" torches="+landscaper.mining.carried(Items.TORCH));
    });
  }

  @GameTest(template="empty",batch="wizard_stock")
  public static void wizard_prefers_flowers_and_uses_available_bone_meal_once(GameTestHelper h) {
    var r=RunnerSupplyGameTests.rig(h,WorksitePurpose.LUMINA);
    var w=RunnerSupplyGameTests.worker(r.level(),r.home(),r.source());
    var layout=new SiteLayout(r.source().project(),r.level());
    var cells=layout.plantingCells();
    var plot=cells.stream().min(Comparator.comparingDouble(p -> p.distSqr(r.chest()))).orElseThrow();
    for(var cell:cells) r.level().setBlock(cell,Blocks.STONE.defaultBlockState(),2);
    r.level().setBlock(plot.below(),Blocks.GRASS_BLOCK.defaultBlockState(),2);
    r.level().removeBlock(plot,false);
    w.setPos(Vec3.atBottomCenterOf(plot.above()));
    h.assertTrue(!w.luminaService.maintainBeds(r.source(),layout),"Garden started work without stock");
    w.cargo.setStackInSlot(1,new ItemStack(Items.BONE_MEAL,2));
    w.cargo.setStackInSlot(2,new ItemStack(Items.POPPY));
    h.assertTrue(w.luminaService.maintainBeds(r.source(),layout) && r.level().getBlockState(plot).is(Blocks.POPPY)
        && w.mining.carried(Items.BONE_MEAL)==2,"Carried flower did not take priority");
    h.assertTrue(!w.luminaService.maintainBeds(r.source(),layout),"Full bed used bone meal");
    r.level().removeBlock(plot,false);
    w.luminaService.maintainBeds(r.source(),layout);
    h.assertTrue(!r.level().isEmptyBlock(plot) && w.mining.carried(Items.BONE_MEAL)==1,"Carried bone meal not used exactly once");
    w.cargo.setStackInSlot(1,ItemStack.EMPTY);
    r.level().removeBlock(plot,false);
    // Register an accessible tower supply chest at garden level.
    var chest=plot.east();
    r.level().setBlock(chest,Blocks.CHEST.defaultBlockState(),3);
    r.source().chests.add(chest);
    var stock=Storage.handler(r.level(),chest,r.source());
    h.assertTrue(stock!=null,"Garden supply chest unavailable");
    stock.insertItem(0,new ItemStack(Items.BONE_MEAL,2),false);
    w.setPos(Vec3.atBottomCenterOf(plot.above()));
    w.luminaService.maintainBeds(r.source(),layout);
    h.assertTrue(w.mining.carried(Items.BONE_MEAL)==1 && stock.getStackInSlot(0).getCount()==1,"Chest bone meal transfer: "+w.status()+" carried="+w.mining.carried(Items.BONE_MEAL));
    w.setPos(Vec3.atBottomCenterOf(plot.above()));
    w.luminaService.maintainBeds(r.source(),layout);
    h.assertTrue(!r.level().isEmptyBlock(plot) && w.mining.carried(Items.BONE_MEAL)==0,"Fetched bone meal application");
    r.level().setBlock(plot,Blocks.GRASS.defaultBlockState(),2);
    stock.insertItem(1,new ItemStack(Items.DANDELION),false);
    w.setPos(Vec3.atBottomCenterOf(plot.above()));
    w.luminaService.maintainBeds(r.source(),layout);
    w.setPos(Vec3.atBottomCenterOf(plot.above()));
    w.luminaService.maintainBeds(r.source(),layout);
    h.assertTrue(r.level().getBlockState(plot).is(Blocks.DANDELION) && stock.getStackInSlot(0).getCount()==1,
        "Fresh flower delivery did not replace garden grass");
    w.discard();r.finish(h);
  }

  @GameTest(template="empty",batch="garden")
  public static void grass_growth_stays_in_collector_bed(GameTestHelper h) {
    var level=h.getLevel(); var pos=Update0170GameTests.origin(h);
    for(var p:BlockPos.betweenClosed(pos.offset(-9,-1,-9),pos.offset(9,-1,9)))
      level.setBlock(p,Blocks.GRASS_BLOCK.defaultBlockState(),2);
    var w=Automatons.LUMBERTON.get().create(level); w.owner=UUID.randomUUID();
    Set<BlockPos> bed=Set.of(pos,pos.east(),pos.south(),pos.south().east());
    boolean grew=false;
    for(int i=0;i<5 && !grew;i++) grew=LuminaService.growInBed(level,w,pos,bed);
    h.assertTrue(grew,"Vanilla grass growth produced no permitted placements");
    for(var p:BlockPos.betweenClosed(pos.offset(-9,0,-9),pos.offset(9,0,9)))
      h.assertTrue(bed.contains(p) || level.isEmptyBlock(p),"Growth escaped the bed at "+p);
    var protectedPos=pos.west(3);
    WorldData.get(level).protection.put(new ChunkPos(protectedPos).toLong(),w.owner);
    h.assertTrue(!LuminaService.growInBed(level,w,protectedPos,Set.of(protectedPos)),"Protected plot fertilized");
    WorldData.get(level).protection.remove(new ChunkPos(protectedPos).toLong());
    h.succeed();
  }
}
