package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** One incremental planning job per Network, regardless of Landscaper count. */
@Mod.EventBusSubscriber(modid=Automatons.ID)
public final class PathNetworkPlanning {
  private static final Map<ServerLevel,Map<UUID,State>> STATES=new WeakHashMap<>();
  private enum Stage { ENTRANCE, JOIN, DIRECT }
  private static final class State {
    long tick=-1,next,surveyorLastActive=-1; PathPlanner planner; UUID building; Stage stage;
    String issue="";
    TownPaths.SurveyHold survey;
    final Map<UUID,Map<BlockPos,Long>> failedGates=new HashMap<>();
  }
  @SubscribeEvent(priority=EventPriority.LOWEST)
  public static void blockRemoved(BlockEvent.BreakEvent event) {
    if(event.getPlayer() instanceof ServerPlayer player && !(player instanceof FakePlayer))
      TownPaths.get(player.serverLevel()).terrainChanged(event.getPos());
  }
  @SubscribeEvent(priority=EventPriority.LOWEST)
  public static void blockPlaced(BlockEvent.EntityPlaceEvent event) {
    if(event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer))
      TownPaths.get(player.serverLevel()).terrainChanged(event.getPos());
  }
  private static void defer(TownPaths data,UUID building,TownPaths.SurveyHold survey,int branches) {
    survey.branches=branches;data.failedSurveys.put(building,survey);data.setDirty();
  }
  private static void retryExit(State state,TownPaths paths,UUID building,long now) {
    var corridor=paths.corridors.remove(building);
    if(corridor==null)return;
    state.failedGates.computeIfAbsent(building,k->new HashMap<>()).put(corridor.gate(),now+2400);
    paths.index();paths.setDirty();
  }
  static List<BlockPos> alternativeExits(BlockPos door,List<BlockPos> goals,Set<BlockPos> failed) {
    if(failed.isEmpty())return goals;
    Set<Direction> tried=EnumSet.noneOf(Direction.class);
    for(var p:failed)tried.add(Direction.getNearest(p.getX()-door.getX(),0,p.getZ()-door.getZ()));
    var remaining=goals.stream().filter(p->!failed.contains(p)).toList();
    var otherSides=remaining.stream().filter(p->!tried.contains(
        Direction.getNearest(p.getX()-door.getX(),0,p.getZ()-door.getZ()))).toList();
    return otherSides.isEmpty()?remaining:otherSides;
  }
  static void blocked(Lumberton worker,TownPaths.Route route,BlockPos at) {
    if(route.designated || route.complete)return;
    var level=(ServerLevel)worker.level();
    route.blockedAt=at.immutable();
    route.retryAt=level.getGameTime()+TownBalance.NETWORK_RECHECK_TICKS;
    route.issue="Saved path blocked at "+at.toShortString();
    TownPaths.get(level).setDirty();
    worker.resetWorkPath();
    worker.state(route.issue);
  }

  private static List<TownPaths.Step> connection(TownPaths.Corridor entrance, TownPaths.Corridor trunk,
      List<TownPaths.Step> middle) {
    var steps=new ArrayList<>(entrance.steps);
    steps.addAll(middle);
    if(trunk!=null) {
      var tail=new ArrayList<>(trunk.steps);
      Collections.reverse(tail);steps.addAll(tail);
    }
    return TownPaths.Step.withTurns(steps);
  }

  // The original trunk included the first building's entrance but recorded only the other endpoint.
  private static UUID originalRoot(ServerLevel level,List<BuildingProject> sites,List<TownPaths.Route> roads,TownPaths data) {
    if(!roads.isEmpty() && !roads.get(0).steps.isEmpty()){
      var road=roads.get(0);
      var end=road.steps.get(road.steps.size()-1).feet;
      for(var site:sites){
        var corridor=data.corridors.get(site.id);
        if(corridor!=null && (corridor.steps.get(0).feet.equals(end) || corridor.gate().equals(end))
            || BuildingEntrances.settlement(site,level).outside().equals(end))return site.id;
      }
      // A saved road still serves its destination if the original root has been removed.
      return road.building;
    }
    return sites.get(0).id;
  }

  // Older detours deleted entrance permissions even though the original rows were still on disk.
  // A saved branch starts at the door and repeats its exit cell where the middle section begins.
  private static void restoreEntrance(ServerLevel level,TownPaths data,BuildingProject b,List<TownPaths.Step> rows) {
    if(data.corridors.containsKey(b.id) || rows.isEmpty()
        || !BuildingEntrances.settlement(b,level).outside().equals(rows.get(0).feet))return;
    var corridor=new TownPaths.Corridor();corridor.building=b.id;corridor.owner=b.owner;corridor.home=b.home;
    var rules=new PathRules(level,b.owner,b.home);
    BlockPos previous=null;
    for(var row:rows){
      corridor.steps.add(row);
      if(row.feet.equals(previous) || row.walking().stream().allMatch(rules::outsideAreas))break;
      previous=row.feet;
    }
    data.corridors.put(b.id,corridor);
  }

  private static void adoptSavedRoads(ServerLevel level,TownPaths data,List<BuildingProject> sites,
      List<TownPaths.Route> roads,UUID root) {
    if(roads.isEmpty())return;
    var byId=new HashMap<UUID,BuildingProject>();
    sites.forEach(b->byId.put(b.id,b));
    for(var road:roads){
      var site=byId.get(road.building);
      if(site!=null)restoreEntrance(level,data,site,road.steps);
      if(!road.complete && !road.awaitingRepair())road.draft=true;
      if(!road.needsRegrade && road.blockedAt!=null){
        road.cursor=Math.min(road.cursor,road.steps.size());
        road.blockedAt=null;road.worker=null;road.issue="";
      }
    }
    var first=roads.get(0);
    var tail=new ArrayList<>(first.steps);Collections.reverse(tail);
    var site=byId.get(root);
    if(site!=null && !root.equals(first.building))restoreEntrance(level,data,site,tail);
    var corridor=data.corridors.get(root);
    if(corridor!=null && !root.equals(first.building) && !tail.isEmpty() && tail.get(0).feet.equals(corridor.gate())
        && !corridor.gate().equals(corridor.steps.get(0).feet)){
      // Some old branches ended at the gate and omitted the already surveyed walk to the root door.
      boolean included=roads.stream().flatMap(r->r.steps.stream()).anyMatch(s->s.feet.equals(corridor.steps.get(0).feet));
      if(!included){
        var entrance=new ArrayList<>(corridor.steps);Collections.reverse(entrance);
        first.steps.addAll(entrance);first.complete=false;first.draft=true;first.treesSurveyed=false;first.issue="";
      }
    }
    data.index();data.setDirty();
  }

  public static String tick(Lumberton w) {
    var level=(ServerLevel)w.level();
    var data=TownPaths.get(level);
    data.maintain(level);
    long now=level.getGameTime();
    var state=STATES.computeIfAbsent(level,k->new HashMap<>()).computeIfAbsent(w.homeId,k->new State());
    if(!data.surveyedHomes.contains(w.homeId)){
      data.assignSurveyor(w);
      if(state.surveyorLastActive<0)state.surveyorLastActive=now;
      if(!w.getUUID().equals(data.surveyors.get(w.homeId))){
        // A replacement can finish the same survey if the first worker stops working.
        if(now-state.surveyorLastActive<=2*TownBalance.NETWORK_RECHECK_TICKS)return "Waiting for village path plan";
        data.surveyors.put(w.homeId,w.getUUID());data.setDirty();
      }
      state.surveyorLastActive=now;
    }
    if(state.tick==now || state.planner==null && now<state.next)return state.issue;
    state.tick=now;
    var sites=WorldData.get(level).buildings.values().stream()
        .filter(b->b.ready && b.purpose!=WorksitePurpose.BRIDGE && Objects.equals(b.owner,w.owner) && Objects.equals(b.home,w.homeId))
        .sorted(Comparator.comparingLong((BuildingProject b)->b.created).thenComparing(b->b.id)).toList();
    var roads=data.routes.values().stream().filter(r->!r.designated && w.homeId.equals(r.home) && w.owner.equals(r.owner)).toList();
    if(sites.isEmpty()){state.planner=null;state.next=now+TownBalance.NETWORK_RECHECK_TICKS;return state.issue="";}
    UUID root=data.roots.get(w.homeId);
    if(root==null || roads.isEmpty() && sites.stream().noneMatch(b->b.id.equals(data.roots.get(w.homeId)))) {
      root=originalRoot(level,sites,roads,data);data.roots.put(w.homeId,root);
      adoptSavedRoads(level,data,sites,roads,root);data.setDirty();
    }
    var trunk=data.corridors.get(root);
    var network=roads.stream().filter(r->!r.needsRegrade).toList();
    if(state.planner!=null) {
      var building=sites.stream().filter(b->b.id.equals(state.building)).findFirst().orElse(null);
      if(building==null || (state.stage==Stage.JOIN && (data.corridors.get(building.id)==null || network.isEmpty() && trunk==null)
          || state.stage==Stage.DIRECT && network.isEmpty())) {
        state.planner=null;state.next=0;return state.issue="Updating path plan";
      }
      state.planner.advance();
      if(!state.planner.done)return state.issue="Surveying path to "+building.displayName();
      var result=state.planner.result;
      state.planner=null;state.next=0;
      if(result==null || result.isEmpty()) {
        if(state.stage==Stage.JOIN) {
          retryExit(state,data,building.id,now);
          // Try another exit during the survey. Published roads keep their original entrances.
          if(state.failedGates.getOrDefault(building.id,Map.of()).size()==1)
            return state.issue="Checking another exit from "+building.displayName();
        }
        defer(data,building.id,state.survey,network.size());
        return state.issue="No accessible path to "+building.displayName();
      }
      if(state.stage==Stage.ENTRANCE) {
        var c=new TownPaths.Corridor();c.building=building.id;c.home=w.homeId;c.owner=w.owner;c.steps.addAll(result);
        data.corridors.put(c.building,c);
      } else {
        var r=roads.stream().filter(q->q.building.equals(building.id) && q.needsRegrade)
            .findFirst().orElseGet(TownPaths.Route::new);
        r.home=w.homeId;r.owner=w.owner;r.building=building.id;
        r.steps.clear();r.posts.clear();r.helpers.clear();r.helperEnd=Integer.MAX_VALUE;
        if(state.stage==Stage.DIRECT){
          r.steps.addAll(result);
          var rules=new PathRules(level,w.owner,w.homeId);
          int gate=0;
          for(int i=0;i<result.size();i++)
            if(result.get(i).walking().stream().anyMatch(p->!rules.outsideAreas(p)))gate=Math.min(i+1,result.size()-1);
          var corridor=new TownPaths.Corridor();corridor.building=building.id;corridor.owner=w.owner;corridor.home=w.homeId;
          corridor.steps.addAll(result.subList(0,gate+1));data.corridors.put(building.id,corridor);
        }else r.steps.addAll(connection(data.corridors.get(building.id),network.isEmpty()?trunk:null,result));
        r.needsRegrade=false;r.draft=true;r.cursor=0;r.blockedAt=null;r.worker=null;r.issue="";
        data.routes.put(r.id,r);
        Landscaping.requestTrees(level,data,r);
      }
      data.index();data.setDirty();
      return state.issue="Saving village path plan";
    }
    state.next=now+TownBalance.NETWORK_RECHECK_TICKS;
    var served=new HashSet<UUID>();
    network.forEach(r->served.add(r.building));
    // Only the first trunk needs two entrance surveys. Subsequent buildings join a saved road.
    if(!network.isEmpty())served.add(root);
    var remaining=sites.stream().filter(b->!served.contains(b.id) && data.needsSurvey(level,b.id,network.size())).toList();
    PathRules rules=null;
    if(!remaining.isEmpty())rules=new PathRules(level,w.owner,w.homeId);
    for(var b:remaining) {
      if(!network.isEmpty())break;
      // Once the trunk has both entrances, later branches can survey directly from door to road.
      if(trunk!=null && remaining.stream().anyMatch(site->level.hasChunkAt(site.anchor) && !site.id.equals(data.roots.get(w.homeId))
          && data.corridors.containsKey(site.id)))break;
      if(data.corridors.containsKey(b.id) || !level.hasChunkAt(b.anchor))continue;
      rules.survey=new TownPaths.SurveyHold();
      var goals=entranceGoals(b,level,rules,state);
      if(goals.isEmpty()){defer(data,b.id,rules.survey,network.size());continue;}
      state.building=b.id;state.stage=Stage.ENTRANCE;state.survey=rules.survey;
      state.planner=new PathPlanner(rules,BuildingEntrances.settlement(b,level).outside(),goals,b.id);
      state.next=0;return state.issue="Surveying entrance to "+b.displayName();
    }
    if(network.isEmpty() && trunk==null){
      for(var b:remaining)if(data.corridors.containsKey(b.id)){
        root=b.id;trunk=data.corridors.get(root);data.roots.put(w.homeId,root);data.setDirty();break;
      }
    }
    for(var b:remaining) {
      if(b.id.equals(root) && network.isEmpty())continue;
      var entrance=data.corridors.get(b.id);
      if(!level.hasChunkAt(b.anchor) || network.isEmpty() && (trunk==null || entrance==null))continue;
      var goals=new LinkedHashSet<BlockPos>();
      var start=entrance==null?BuildingEntrances.settlement(b,level).outside():entrance.gate();
      rules.survey=new TownPaths.SurveyHold();
      if(network.isEmpty())goals.add(trunk.gate());
      else for(var road:network)for(var step:road.steps)
        if(!step.bridge && step.stair==null && rules.permit(step.feet)
            && start.distSqr(step.feet)<=TownBalance.PLAN_RANGE*TownBalance.PLAN_RANGE)goals.add(step.feet);
      if(goals.isEmpty()){defer(data,b.id,rules.survey,network.size());continue;}
      var tail=network.isEmpty()?trunk:null;
      var savedFootprint=new PathPlanner.Footprint();
      for(var road:network)savedFootprint.add(road.steps);
      var joinRules=rules;
      state.building=b.id;state.stage=entrance==null?Stage.DIRECT:Stage.JOIN;state.survey=rules.survey;
      state.planner=new PathPlanner(rules,start,goals,entrance==null?b.id:null,null,path->{
        var branch=entrance==null?path:connection(entrance,tail,path);
        return PathPlanner.compatibleFootprints(branch) && savedFootprint.accepts(branch)
            && branch.stream().filter(row->row.walking().size()>row.width).allMatch(row->joinRules.step(row,entrance==null?b.id:null));
      });
      state.next=0;return state.issue="Planning connection to "+b.displayName();
    }
    for(var road:network)if(road.draft) {
      if(!road.treesSurveyed)Landscaping.requestTrees(level,data,road);
      road.draft=false;data.setDirty();
    }
    if((!network.isEmpty() || trunk!=null) && data.surveyedHomes.add(w.homeId)){
      data.surveyors.remove(w.homeId);data.setDirty();
    }
    return state.issue="";
  }

  private static List<BlockPos> entranceGoals(BuildingProject b,ServerLevel level,PathRules rules,State state) {
      var door=BuildingEntrances.settlement(b,level);
      BlockPos start=door.outside();
      List<BlockPos> goals=new ArrayList<>();
      // Each ray exits the relevant workspace. A* chooses the practical short corridor.
      for(Direction d:Direction.Plane.HORIZONTAL)for(int offset=-4;offset<=4;offset++) {
        BlockPos p=start.relative(d.getClockWise(),offset);
        for(int radius=1;radius<=96;radius++) {
          BlockPos candidate=p.relative(d,radius);
          if(rules.outsideAreas(candidate)) {
            for(int y=-3;y<=3;y++){
              BlockPos gate=candidate.above(y);
              if(rules.step(new TownPaths.Step(gate,d.getClockWise(),false),b.id)
                  ||rules.step(new TownPaths.Step(gate,d.getCounterClockWise(),false),b.id))goals.add(gate);
            }
            break;
          }
        }
      }
      var failed=state.failedGates.get(b.id);
      if(failed!=null){
        failed.values().removeIf(until->until<=level.getGameTime());
        goals=alternativeExits(start,goals,failed.keySet());
        if(failed.isEmpty())state.failedGates.remove(b.id);
      }
    return goals;
  }
}
