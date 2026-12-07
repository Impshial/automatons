package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;

/** One incremental planning job per Network, regardless of Landscaper count. */
public final class PathNetworkPlanning {
  private static final Map<ServerLevel,Map<UUID,State>> STATES=new WeakHashMap<>();
  private static final class State {
    long tick=-1,next; PathPlanner planner; UUID building; boolean corridor;
    String issue=""; int repairCursor;
    final Map<UUID,Long> retry=new HashMap<>();
  }
  public static String tick(Lumberton w) {
    ServerLevel level=(ServerLevel)w.level();TownPaths data=TownPaths.get(level);data.maintain(level);
    State state=STATES.computeIfAbsent(level,k->new HashMap<>()).computeIfAbsent(w.homeId,k->new State());
    if(state.tick==level.getGameTime())return state.issue;state.tick=level.getGameTime();
    List<BuildingProject> buildings=WorldData.get(level).buildings.values().stream()
        .filter(b->b.ready&&b.purpose!=WorksitePurpose.BRIDGE&&!b.paused&&Objects.equals(b.owner,w.owner)&&Objects.equals(b.home,w.homeId))
        .sorted(Comparator.comparingLong((BuildingProject b)->b.created).thenComparing(b->b.id)).toList();
    PathRules rules=new PathRules(level,w.owner,w.homeId);
    if(state.planner!=null) {
      BuildingProject building=buildings.stream().filter(b->b.id.equals(state.building)).findFirst().orElse(null);
      if(building==null||!building.ready||!Objects.equals(building.home,w.homeId)) {state.planner=null;return "Connection cancelled — building changed";}
      state.planner.advance();if(!state.planner.done)return "Planning connection to "+building.purpose.label;
      if(state.planner.result==null||state.planner.result.isEmpty()) {
        state.issue=(state.corridor?"Blocked entrance: ":"Connection blocked: ")+state.planner.issue;
        state.retry.put(state.building,level.getGameTime()+400);
        state.planner=null;state.next=level.getGameTime()+20;return state.issue;
      }
      if(state.corridor) {
        var c=new TownPaths.Corridor();c.building=building.id;c.owner=w.owner;c.home=w.homeId;c.steps.addAll(state.planner.result);
        data.corridors.put(c.building,c);data.index();
      } else {
        var r=new TownPaths.Route();r.building=building.id;r.owner=w.owner;r.home=w.homeId;
        r.steps.addAll(data.corridors.get(building.id).steps);r.steps.addAll(state.planner.result);
        // The first connection must build the root entrance as well as the new building's.
        if(data.routes.values().stream().noneMatch(q->q.home.equals(w.homeId))) {
          var root=data.corridors.get(buildings.get(0).id);
          if(root!=null){var tail=new ArrayList<>(root.steps);Collections.reverse(tail);r.steps.addAll(tail);}
        }
        if(!PathPlanner.compatibleFootprints(r.steps)) {
          state.issue="Connection blocked: bridge approach conflicts with railing";
          state.retry.put(state.building,level.getGameTime()+400);state.planner=null;return state.issue;
        }
        data.routes.put(r.id,r);data.index();
      }
      data.setDirty();state.planner=null;state.issue="";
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
    for(BuildingProject b:buildings) if(!data.corridors.containsKey(b.id)) {
      if(state.retry.getOrDefault(b.id,0L)>level.getGameTime())continue;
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
            for(int y=-3;y<=3;y++)if(rules.step(new TownPaths.Step(candidate.above(y),d.getClockWise(),false),b.id))goals.add(candidate.above(y));
            break;
          }
        }
      }
      if(goals.isEmpty()){state.issue="Blocked entrance: "+b.purpose.label+" — "+rules.reason;continue;}
      state.building=b.id;state.corridor=true;state.planner=new PathPlanner(rules,start,goals,b.id);state.next=0;
      return "Planning entrance corridor: "+b.purpose.label;
    }
    if(buildings.size()<2)return "";
    BuildingProject root=buildings.get(0);
    for(BuildingProject b:buildings) {
      if(state.retry.getOrDefault(b.id,0L)>level.getGameTime())continue;
      if(b==root||!data.corridors.containsKey(b.id)||!data.corridors.containsKey(root.id)
          || data.routes.values().stream().anyMatch(r->r.building.equals(b.id)))continue;
      List<BlockPos> goals=new ArrayList<>();
      for(TownPaths.Route r:existing)for(TownPaths.Step s:r.steps)if(rules.outsideAreas(s.feet))goals.add(s.feet);
      if(goals.isEmpty())goals.add(data.corridors.get(root.id).gate());
      BlockPos start=data.corridors.get(b.id).gate();
      // Nearest network nodes, not all building pairs. The established trunk remains stable.
      goals=goals.stream().distinct().sorted(Comparator.comparingDouble(start::distSqr)).limit(128).toList();
      state.building=b.id;state.corridor=false;state.planner=new PathPlanner(rules,start,goals,null);state.next=0;
      return "Planning shared path: "+b.purpose.label;
    }
    return state.issue;
  }
}
