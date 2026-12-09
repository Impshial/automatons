package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;

/** One incremental planning job per Network, regardless of Landscaper count. */
public final class PathNetworkPlanning {
  private static final Map<ServerLevel,Map<UUID,State>> STATES=new WeakHashMap<>();
  private static final class State {
    long tick=-1,next; PathPlanner planner; UUID building,root; boolean corridor;
    String issue=""; int repairCursor;
    final Map<UUID,Long> retry=new HashMap<>();
    final Map<UUID,Map<BlockPos,Long>> failedGates=new HashMap<>();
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
    if(route.designated||route.complete||route.blockedAt!=null)return;
    ServerLevel level=(ServerLevel)worker.level();
    TownPaths paths=TownPaths.get(level);
    route.blockedAt=at.immutable();route.retryAt=level.getGameTime()+400;route.worker=null;route.issue="Planning another path";
    paths.corridors.values().removeIf(c->c.home.equals(route.home)
        && c.footprint.contains(TownPaths.column(at)));
    paths.index();paths.setDirty();
    State state=STATES.computeIfAbsent(level,k->new HashMap<>()).computeIfAbsent(route.home,k->new State());
    state.planner=null;state.next=0;state.retry.remove(route.building);
    worker.resetWorkPath();
    worker.state(route.issue);
  }
  private static List<TownPaths.Step> connection(TownPaths data,BuildingProject building,BuildingProject root,
      List<TownPaths.Step> middle) {
    var steps=new ArrayList<>(data.corridors.get(building.id).steps);
    steps.addAll(middle);
    if(data.routes.values().stream().noneMatch(r->r.home.equals(building.home)&&!r.building.equals(building.id))) {
      var tail=new ArrayList<>(data.corridors.get(root.id).steps);
      Collections.reverse(tail);steps.addAll(tail);
    }
    return steps;
  }
  public static String tick(Lumberton w) {
    ServerLevel level=(ServerLevel)w.level();TownPaths data=TownPaths.get(level);data.maintain(level);
    State state=STATES.computeIfAbsent(level,k->new HashMap<>()).computeIfAbsent(w.homeId,k->new State());
    if(state.tick==level.getGameTime())return state.issue;state.tick=level.getGameTime();
    if(state.planner==null && level.getGameTime()<state.next)return state.issue;
    List<BuildingProject> buildings=WorldData.get(level).buildings.values().stream()
        .filter(b->b.ready&&b.purpose!=WorksitePurpose.BRIDGE&&!b.paused&&Objects.equals(b.owner,w.owner)&&Objects.equals(b.home,w.homeId))
        .sorted(Comparator.comparingLong((BuildingProject b)->b.created).thenComparing(b->b.id)).toList();
    if(state.planner!=null) {
      BuildingProject building=buildings.stream().filter(b->b.id.equals(state.building)).findFirst().orElse(null);
      if(building==null||!building.ready||!Objects.equals(building.home,w.homeId)) {state.planner=null;return "Connection cancelled — building changed";}
      if(!state.corridor&&(!buildings.get(0).id.equals(state.root)||!data.corridors.containsKey(building.id)||!data.corridors.containsKey(state.root))){
        state.planner=null;state.next=0;return "Rechecking entrance corridor";
      }
      state.planner.advance();if(!state.planner.done)return "Planning connection to "+building.purpose.label;
      if(state.planner.result==null||state.planner.result.isEmpty()) {
        state.issue=(state.corridor?"Blocked entrance: ":"Connection blocked: ")+state.planner.issue;
        long now=level.getGameTime();
        if(!state.corridor){
          // A valid exit can lead to a dead end. Keep the door and try leaving the worksite on another side.
          boolean triedBefore=state.failedGates.containsKey(state.building);
          retryExit(state,data,state.building,now);
          if(triedBefore&&data.routes.values().stream().noneMatch(r->r.home.equals(w.homeId)&&r.complete))
            retryExit(state,data,state.root,now);
        }
        state.retry.put(state.building,now+(state.corridor?400:20));
        state.planner=null;state.next=level.getGameTime()+20;return state.issue;
      }
      if(state.corridor) {
        var c=new TownPaths.Corridor();c.building=building.id;c.owner=w.owner;c.home=w.homeId;c.steps.addAll(state.planner.result);
        data.corridors.put(c.building,c);data.index();
      } else {
        var r=data.routes.values().stream().filter(q->q.building.equals(building.id)&&q.blockedAt!=null)
            .findFirst().orElseGet(TownPaths.Route::new);
        r.building=building.id;r.owner=w.owner;r.home=w.homeId;
        r.steps.clear();r.steps.addAll(connection(data,building,buildings.get(0),state.planner.result));
        r.cursor=0;r.blockedAt=null;r.issue="";r.worker=null;
        data.trees.values().removeIf(t->t.route.equals(r.id));
        data.routes.put(r.id,r);data.index();
      }
      data.setDirty();state.planner=null;state.issue="";
      if(!state.corridor)return "Starting path construction";
    }
    if(level.getGameTime()<state.next)return state.issue;
    state.next=level.getGameTime()+TownBalance.NETWORK_RECHECK_TICKS;
    // Inspect a few known segments per pass; damage queues repair, never a whole-town rebuild.
    List<TownPaths.Route> existing=data.routes.values().stream().filter(r->r.home.equals(w.homeId)&&r.complete).toList();
    if(!existing.isEmpty()) {
      TownPaths.Route r=existing.get(Math.floorMod(state.repairCursor,existing.size()));
      for(int i=0;i<4&&!r.steps.isEmpty();i++) {
        var step=r.steps.get(Math.floorMod(state.repairCursor++ / existing.size(),r.steps.size()));
        if(level.hasChunkAt(step.feet)&&!PathRules.usable(level,step)){r.complete=false;r.cursor=0;r.issue="Repairing damaged route";data.index();data.setDirty();break;}
      }
    }
    if(buildings.isEmpty())return "";
    BuildingProject root=buildings.get(0);
    var destinations=buildings.stream().filter(b->b!=root && state.retry.getOrDefault(b.id,0L)<=level.getGameTime()
        && data.routes.values().stream().noneMatch(r->r.building.equals(b.id)&&r.blockedAt==null)).toList();
    boolean canConnect=data.corridors.containsKey(root.id) && destinations.stream().anyMatch(b->data.corridors.containsKey(b.id));
    PathRules rules=new PathRules(level,w.owner,w.homeId);
    // Start the first available connection before surveying entrances for later jobs.
    List<BuildingProject> entrances = canConnect ? List.of() : buildings;
    for(BuildingProject b:entrances) {
      if(data.corridors.containsKey(b.id) || state.retry.getOrDefault(b.id,0L)>level.getGameTime())continue;
      if(!level.hasChunkAt(b.anchor)){state.issue="Building area unloaded";continue;}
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
      if(goals.isEmpty()){state.issue="Blocked entrance: "+b.purpose.label+" — "+rules.reason;continue;}
      BlockPos avoid=data.routes.values().stream().filter(r->r.blockedAt!=null&&r.retryAt>level.getGameTime()&&r.home.equals(w.homeId)
          &&rules.area(b,r.blockedAt)).map(r->r.blockedAt).findFirst().orElse(null);
      state.building=b.id;state.corridor=true;state.planner=new PathPlanner(rules,start,goals,b.id,avoid,path->true);state.next=0;
      return "Planning entrance corridor: "+b.purpose.label;
    }
    if(buildings.size()<2)return "";
    for(BuildingProject b:destinations) {
      if(!data.corridors.containsKey(b.id)||!data.corridors.containsKey(root.id))continue;
      List<BlockPos> goals=new ArrayList<>();
      for(TownPaths.Route r:existing)for(TownPaths.Step s:r.steps)if(s.stair==null&&rules.outsideAreas(s.feet))goals.add(s.feet);
      if(goals.isEmpty())goals.add(data.corridors.get(root.id).gate());
      BlockPos start=data.corridors.get(b.id).gate();
      // Nearest network nodes, not all building pairs. The established trunk remains stable.
      goals=goals.stream().distinct().sorted(Comparator.comparingDouble(start::distSqr)).limit(128).toList();
      var replacement=data.routes.values().stream().filter(r->r.building.equals(b.id)&&r.blockedAt!=null).findFirst();
      BlockPos avoid=replacement.filter(r->r.retryAt>level.getGameTime()).map(r->r.blockedAt).orElse(null);
      state.building=b.id;state.root=root.id;state.corridor=false;
      state.planner=new PathPlanner(rules,start,goals,null,avoid,
          path->PathPlanner.compatibleFootprints(connection(data,b,root,path)));state.next=0;
      return "Planning shared path: "+b.purpose.label;
    }
    return state.issue;
  }
}
