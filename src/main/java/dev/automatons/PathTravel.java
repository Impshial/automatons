package dev.automatons;

import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;

/** Optional network waypoints are committed only by travel calls, never reachability probes. */
public final class PathTravel {
  private static final Map<Lumberton,Journey> journeys=new WeakHashMap<>();
  private static final class Journey {BlockPos target;List<TownPaths.Step> route=List.of();int cursor;long retry;boolean following;}
  private record Queue(BlockPos p,double cost){}
  public static boolean emergency(Lumberton w){return w.threats.escaping||w.emergency.recovering||w.combat.busy()||w.onClimbable()||w.isPassenger();}
  public static boolean follow(Lumberton w,BlockPos target,String activity) {
    if(!(w.level() instanceof ServerLevel level)||w.owner==null||w.homeId==null||emergency(w)
        || Math.abs(w.getY()-target.getY())>6 || w.distanceToSqr(Vec3.atCenterOf(target))<36)return false;
    Journey j=journeys.computeIfAbsent(w,k->new Journey());if(j.following)return false;
    if(!target.equals(j.target)){j.target=target.immutable();j.route=List.of();j.cursor=0;j.retry=0;}
    if(j.route.isEmpty()&&level.getGameTime()>=j.retry){j.retry=level.getGameTime()+100;j.route=plan(w,target);j.cursor=0;}
    if(j.cursor>=j.route.size())return false;
    var step=j.route.get(j.cursor);
    if(QuarryAccess.forbiddenFeet(w,step.feet)){j.route=List.of();return false;}
    if(!level.hasChunkAt(step.feet)){w.state("Path area unloaded");return true;}
    if(!PathRules.usable(level,step)){
      if(!PathRules.built(level,step))TownPaths.get(level).damaged(step.feet);
      j.route=List.of();return false;
    }
    if(w.distanceToSqr(Vec3.atBottomCenterOf(step.feet))<2.25){j.cursor++;if(j.cursor>=j.route.size())return false;step=j.route.get(j.cursor);}
    j.following=true;try {WorkerMovement.walkGround(w,step.feet,activity+" — following settlement path");}finally{j.following=false;}
    return true;
  }
  private static List<TownPaths.Step> plan(Lumberton w,BlockPos target) {
    ServerLevel l=(ServerLevel)w.level();var data=TownPaths.get(l);
    Map<BlockPos,TownPaths.Step> nodes=new HashMap<>();Map<BlockPos,Set<BlockPos>> edges=new HashMap<>();
    for(var r:data.routes.values()) {
      if(!r.complete||!r.owner.equals(w.owner)||!r.home.equals(w.homeId))continue;
      BlockPos prev=null;
      for(var step:r.steps) {
        if(!l.hasChunkAt(step.feet)||QuarryAccess.forbiddenFeet(w,step.feet)){prev=null;continue;}
        nodes.put(step.feet,step);
        if(prev!=null&&prev.distSqr(step.feet)<=4){edges.computeIfAbsent(prev,k->new HashSet<>()).add(step.feet);edges.computeIfAbsent(step.feet,k->new HashSet<>()).add(prev);}
        prev=step.feet;
      }
    }
    if(nodes.isEmpty())return List.of();
    BlockPos start=nodes.keySet().stream().filter(p->w.distanceToSqr(Vec3.atCenterOf(p))<=256)
        .min(Comparator.comparingDouble(p->w.distanceToSqr(Vec3.atCenterOf(p)))).orElse(null);
    if(start==null)return List.of();
    Map<BlockPos,Double> distances=new HashMap<>();Map<BlockPos,BlockPos> previous=new HashMap<>();
    PriorityQueue<Queue> queue=new PriorityQueue<>(Comparator.comparingDouble(Queue::cost));queue.add(new Queue(start,0));distances.put(start,0.0);
    double direct=Math.sqrt(w.distanceToSqr(Vec3.atCenterOf(target))), best=direct;BlockPos exit=null;
    int visited=0;
    while(!queue.isEmpty()&&visited++<2048) {
      var node=queue.poll();if(node.cost>distances.getOrDefault(node.p,Double.MAX_VALUE))continue;
      double after=Math.sqrt(node.p.distSqr(target)),join=Math.sqrt(w.distanceToSqr(Vec3.atCenterOf(start)));
      double score=join+node.cost*.35+after;
      if(after<direct*.65&&join+node.cost+after<=direct*1.75+4&&score<best){exit=node.p;best=score;}
      for(BlockPos next:edges.getOrDefault(node.p,Set.of())) {
        double cost=node.cost+Math.sqrt(node.p.distSqr(next));
        if(cost<distances.getOrDefault(next,Double.MAX_VALUE)){distances.put(next,cost);previous.put(next,node.p);queue.add(new Queue(next,cost));}
      }
    }
    if(exit==null)return List.of();List<TownPaths.Step> route=new ArrayList<>();
    for(BlockPos p=exit;p!=null;p=previous.get(p))route.add(nodes.get(p));Collections.reverse(route);return route;
  }
  /** Scoped to one search. Probes do not mutate committed destinations or cached journeys. */
  public static java.util.function.Predicate<BlockPos> transit(Lumberton w,Set<BlockPos> targets) {
    if(!(w.level() instanceof ServerLevel l)||emergency(w))return p->true;
    var paths=TownPaths.get(l); if(paths.corridors.isEmpty())return p->true;
    var rules=new PathRules(l,w.owner,w.homeId);
    var areas=WorldData.get(l).buildings.values().stream().filter(b->paths.corridors.containsKey(b.id)).toList();
    var destinations=WorldData.get(l).buildings.values().stream()
        .filter(b->b.ready&&Objects.equals(b.owner,w.owner)&&Objects.equals(b.home,w.homeId)
            &&targets.stream().anyMatch(t->b.contains(l,t))).toList();
    var free=new HashSet<UUID>();
    var structureTargets=new HashSet<UUID>();
    for(var b:areas) {
      if(targets.stream().anyMatch(t->b.contains(l,t)))structureTargets.add(b.id);
      // Work targets remain accessible to their assigned profession. Starting inside a
      // workspace also permits getting out; visitors otherwise use its single corridor.
      if(rules.area(b,w.blockPosition()) || Objects.equals(WorkerStock.siteId(w),b.totem)&&targets.stream().anyMatch(p->rules.area(b,p)))free.add(b.id);
    }
    return p->{
      for(var b:areas) if(!free.contains(b.id)&&rules.area(b,p)) {
        var c=paths.corridors.get(b.id);
        if(c.footprint.contains(TownPaths.column(p))||rules.sharedCorridor(b,p))continue;
        // Container, doorway, tower and shelter movement inside the actual structure.
        if(structureTargets.contains(b.id)&&b.structure(l,p.below()))continue;
        // A lumber work radius may overlap another building. Its actual floors remain
        // accessible through that building's corridor; open-ground shortcuts stay restricted.
        if(Objects.equals(b.owner,w.owner)&&Objects.equals(b.home,w.homeId)
            &&rules.openLumberGround(b,p)&&destinations.stream().anyMatch(d->d.structure(l,p.below())))continue;
        return false;
      }
      return true;
    };
  }
  public static boolean incompleteBridge(Lumberton w,BlockPos p) {
    if(w.job()==WorkerJob.LANDSCAPER||!(w.level() instanceof ServerLevel l))return false;
    if(w.job()==WorkerJob.BUILDINGTON&&RepairRequests.get(l).bridgeAccess(w,p))return false;
    var columns=TownPaths.get(l).incompleteBridgeColumns;
    return columns.contains(p.asLong())||columns.contains(p.above().asLong())||columns.contains(p.below().asLong());
  }
}
