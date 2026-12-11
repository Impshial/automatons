package dev.automatons;

import java.util.*;
import java.util.function.Predicate;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** Incremental A* over supported outdoor surfaces; long gaps are single, fully checked edges. */
public final class PathPlanner {
  private record Arrival(BlockPos pos,Direction heading,boolean climbed) {}
  private record Node(Arrival at,double cost,double score) {}
  private record Link(Arrival from,List<TownPaths.Step> edge) {}
  private record Move(BlockPos from,Direction direction) {}
  private final PathRules rules;
  private final BlockPos start;
  private final Set<BlockPos> goals;
  private final Map<BlockPos,Double> goalDistances=new HashMap<>();
  private final UUID corridor;
  private final BlockPos obstruction;
  private final Predicate<List<TownPaths.Step>> joins;
  private final Set<Move> rejected=new HashSet<>();
  private boolean oppositeSide;
  private final PriorityQueue<Node> open=new PriorityQueue<>(Comparator.comparingDouble(Node::score));
  private final Map<Arrival,Double> scores=new HashMap<>();
  private final Map<Arrival,Link> links=new HashMap<>();
  private final Set<Arrival> closed=new HashSet<>();
  public List<TownPaths.Step> result;
  public boolean done;
  public String issue="Planning complete connection";
  public PathPlanner(PathRules rules,BlockPos start,Collection<BlockPos> goals,UUID corridor) {
    this(rules,start,goals,corridor,null,path->true);
  }
  PathPlanner(PathRules rules,BlockPos start,Collection<BlockPos> goals,UUID corridor,
      BlockPos obstruction,Predicate<List<TownPaths.Step>> joins) {
    this.rules=rules;this.start=start;this.goals=Set.copyOf(goals);this.corridor=corridor;
    this.obstruction=obstruction;this.joins=joins;
    restart();
  }
  private void restart() {
    open.clear();closed.clear();links.clear();scores.clear();
    var origin=new Arrival(start,null,false);
    scores.put(origin,0.0);open.add(new Node(origin,0,estimate(start)));
  }
  private double estimate(BlockPos p) {
    double distance=goalDistances.computeIfAbsent(p, pos -> goals.stream().mapToDouble(g->Math.abs(g.getX()-pos.getX())
        +Math.abs(g.getZ()-pos.getZ())+Math.abs(g.getY()-pos.getY())).min().orElse(0));
    // First favor existing cheap paths. On the second search, prioritize reaching the connection.
    return distance*(oppositeSide?1:.25);
  }
  public void advance() {
    for(int budget=0;budget<TownBalance.PLAN_NODES_PER_TICK&&!done;budget++) {
      if(open.isEmpty()||closed.size()>=TownBalance.PLAN_NODE_LIMIT) {otherSide();return;}
      Node node=open.poll();if(!closed.add(node.at))continue;
      BlockPos pos=node.at.pos;
      if(goals.contains(pos)) {
        if(!start.equals(pos)){finish(node.at);return;}
        for(Direction side:Direction.Plane.HORIZONTAL){
          var single=List.of(new TownPaths.Step(start,side,false));
          if(allowed(single.get(0))&&joins.test(single)){result=single;done=true;issue="";return;}
        }
      }
      for(Direction d:Direction.Plane.HORIZONTAL) {
        if(pos.distSqr(start)>TownBalance.PLAN_RANGE*TownBalance.PLAN_RANGE)continue;
        if(node.at.heading!=null && (d==node.at.heading.getOpposite() || node.at.climbed && d!=node.at.heading))continue;
        if(rejected.contains(new Move(pos,d)))continue;
        List<TownPaths.Step> edge=edge(pos,d);
        if(edge==null)continue;
        BlockPos end=edge.get(edge.size()-1).feet;
        int rise=end.getY()-pos.getY();
        if(rise!=0 && node.at.heading!=null && d!=node.at.heading || rise<0 && node.at.climbed)continue;
        var arrival=new Arrival(end,d,rise>0);
        if(end.equals(start)||closed.contains(arrival))continue;
        double extra=0;
        for(var s:edge) {
          extra+=s.bridge?6:rules.level.getBlockState(s.feet.below()).is(Blocks.DIRT_PATH)?.25:1.0;
          extra+=Math.abs(s.feet.getY()-pos.getY())*.5;
          for(BlockPos p:s.walking())for(int y=0;y<3;y++)if(rules.tree(p.above(y)))extra+=12;
        }
        double cost=node.cost+extra;
        if(cost>=scores.getOrDefault(arrival,Double.MAX_VALUE))continue;
        scores.put(arrival,cost);links.put(arrival,new Link(node.at,edge));open.add(new Node(arrival,cost,cost+estimate(end)));
      }
    }
  }
  private List<TownPaths.Step> edge(BlockPos from,Direction direction) {
    Direction side=oppositeSide?direction.getCounterClockWise():direction.getClockWise();
    if(from.equals(start)&&!allowed(new TownPaths.Step(start,side,false)))return null;
    for(int dy:new int[]{0,1,-1}) {
      BlockPos feet=from.relative(direction).above(dy);
      var s=new TownPaths.Step(feet,side,false);
      if(allowed(s))return List.of(s);
    }
    List<TownPaths.Step> crossing=new ArrayList<>();
    for(int distance=1;distance<=TownBalance.MAX_BRIDGE_LENGTH+1;distance++) {
      BlockPos feet=from.relative(direction,distance);
      var land=new TownPaths.Step(feet,side,false);
      if(distance>1&&allowed(land)) {crossing.add(land);return crossing;}
      if(distance>TownBalance.MAX_BRIDGE_LENGTH) {rules.reason="Crossing exceeds 16 blocks";break;}
      var s=new TownPaths.Step(feet,side,true);
      if(!allowed(s))break;
      crossing.add(s);
    }
    return null;
  }
  private boolean allowed(TownPaths.Step step) {
    if(obstruction!=null && step.floors().stream().anyMatch(p->TownPaths.column(p)==TownPaths.column(obstruction)))return false;
    return rules.step(step,corridor);
  }
  private void otherSide() {
    if(oppositeSide){done=true;if(issue.equals("Planning complete connection"))issue=rules.reason;return;}
    oppositeSide=true;rejected.clear();restart();
  }
  private void detour(List<TownPaths.Step> path,int index,String reason) {
    issue=reason;
    int entry=Math.max(1,index);
    while(entry>1&&path.get(entry-1).bridge)entry--;
    var from=path.get(entry-1).feet;
    var to=path.get(entry).feet;
    Direction d=Direction.fromDelta(to.getX()-from.getX(),0,to.getZ()-from.getZ());
    if(d==null||rejected.size()>=8||!rejected.add(new Move(from,d)))otherSide();
    else restart();
  }
  private void finish(Arrival end) {
    List<List<TownPaths.Step>> reverse=new ArrayList<>();
    while(end.heading!=null) {Link l=links.get(end);if(l==null){done=true;issue="Incomplete route";return;}reverse.add(l.edge);end=l.from;}
    Collections.reverse(reverse);List<TownPaths.Step> path=new ArrayList<>();
    if(!reverse.isEmpty())path.add(new TownPaths.Step(start,reverse.get(0).get(0).side,false));
    for(var edge:reverse)path.addAll(edge);
    int slope=PathStairs.conflict(rules.level,path);
    if(slope>=0){detour(path,slope,"Path needs more room between opposite slopes");return;}
    path=TownPaths.Step.withTurns(path);
    for(int i=0;i<path.size();i++)if(!allowed(path.get(i))){detour(path,i,rules.reason);return;}
    int rail=railConflict(path);
    if(rail>=0){detour(path,rail,"Bridge approach conflicts with railing");return;}
    int overlap=Footprint.conflict(path);
    if(overlap>=0){detour(path,overlap,"Path rows require conflicting blocks");return;}
    if(!joins.test(path)){detour(path,path.size()-1,"Blocked connection to entrance corridor");return;}
    result=List.copyOf(path);done=true;issue="";
  }
  static boolean compatibleFootprints(List<TownPaths.Step> path) {
    return PathStairs.misaligned(path)<0 && railConflict(path)<0 && Footprint.conflict(path)<0;
  }
  /** A branch may share level path cells but must preserve every previously scheduled tread and railing. */
  static final class Footprint {
    private final Map<Long,TownPaths.Step> lanes=new HashMap<>();
    private final Set<Long> rails=new HashSet<>();
    static int conflict(List<TownPaths.Step> steps) {
      var seen=new Footprint();
      for(int i=0;i<steps.size();i++){
        var row=List.of(steps.get(i));
        if(!seen.accepts(row))return i;
        seen.add(row);
      }
      return -1;
    }
    void add(List<TownPaths.Step> steps) {
      for(var step:steps){
        for(var p:step.walking())lanes.put(TownPaths.column(p),step);
        if(step.bridge){
          rails.add(TownPaths.column(step.feet.relative(step.side,-1)));
          rails.add(TownPaths.column(step.feet.relative(step.side,step.width)));
        }
      }
    }
    boolean accepts(List<TownPaths.Step> steps) {
      for(var step:steps){
        if(step.bridge && (lanes.containsKey(TownPaths.column(step.feet.relative(step.side,-1)))
            || lanes.containsKey(TownPaths.column(step.feet.relative(step.side,step.width)))))return false;
        for(var p:step.walking()){
          long column=TownPaths.column(p);
          var prior=lanes.get(column);
          if(rails.contains(column) || prior!=null && (prior.feet.getY()!=p.getY()
              || prior.bridge!=step.bridge || !Objects.equals(prior.stair,step.stair)))return false;
        }
      }
      return true;
    }
  }
  private static int railConflict(List<TownPaths.Step> path) {
    Set<BlockPos> rails=new HashSet<>();
    for(var s:path)if(s.bridge){rails.add(s.feet.relative(s.side,-1));rails.add(s.feet.relative(s.side,s.width));}
    for(int i=0;i<path.size();i++)for(var p:path.get(i).walking())
      for(int y=0;y<3;y++)if(rails.contains(p.above(y)))return i;
    return -1;
  }

}
