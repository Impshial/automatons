package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** Incremental A* over supported outdoor surfaces; long gaps are single, fully checked edges. */
public final class PathPlanner {
  private record Node(BlockPos pos,double cost,double score) {}
  private record Link(BlockPos from,List<TownPaths.Step> edge) {}
  private final PathRules rules;
  private final BlockPos start;
  private final Set<BlockPos> goals;
  private final UUID corridor;
  private final PriorityQueue<Node> open=new PriorityQueue<>(Comparator.comparingDouble(Node::score));
  private final Map<BlockPos,Double> scores=new HashMap<>();
  private final Map<BlockPos,Link> links=new HashMap<>();
  private final Set<BlockPos> closed=new HashSet<>();
  public List<TownPaths.Step> result;
  public boolean done;
  public String issue="Planning complete connection";
  public PathPlanner(PathRules rules,BlockPos start,Collection<BlockPos> goals,UUID corridor) {
    this.rules=rules;this.start=start;this.goals=Set.copyOf(goals);this.corridor=corridor;
    scores.put(start,0.0);open.add(new Node(start,0,estimate(start)));
  }
  private double estimate(BlockPos p) {return goals.stream().mapToDouble(g->Math.abs(g.getX()-p.getX())+Math.abs(g.getZ()-p.getZ())+Math.abs(g.getY()-p.getY())).min().orElse(0)*.25;}
  public void advance() {
    for(int budget=0;budget<TownBalance.PLAN_NODES_PER_TICK&&!done;budget++) {
      if(open.isEmpty()||closed.size()>=TownBalance.PLAN_NODE_LIMIT) {done=true;issue=rules.reason;return;}
      Node node=open.poll();if(!closed.add(node.pos))continue;
      if(goals.contains(node.pos)) {finish(node.pos);return;}
      for(Direction d:Direction.Plane.HORIZONTAL) {
        if(node.pos.distSqr(start)>TownBalance.PLAN_RANGE*TownBalance.PLAN_RANGE)continue;
        List<TownPaths.Step> edge=edge(node.pos,d);
        if(edge==null)continue;
        BlockPos end=edge.get(edge.size()-1).feet;
        if(closed.contains(end))continue;
        double extra=0;
        for(var s:edge) {
          extra+=s.bridge?6:rules.level.getBlockState(s.feet.below()).is(Blocks.DIRT_PATH)?.25:1.0;
          extra+=Math.abs(s.feet.getY()-node.pos.getY())*.5;
          for(BlockPos p:s.walking())for(int y=0;y<3;y++)if(rules.tree(p.above(y)))extra+=12;
        }
        double cost=node.cost+extra;
        if(cost>=scores.getOrDefault(end,Double.MAX_VALUE))continue;
        scores.put(end,cost);links.put(end,new Link(node.pos,edge));open.add(new Node(end,cost,cost+estimate(end)));
      }
    }
  }
  private List<TownPaths.Step> edge(BlockPos from,Direction direction) {
    Direction side=direction.getClockWise();
    for(int dy:new int[]{0,1,-1}) {
      BlockPos feet=from.relative(direction).above(dy);
      var s=new TownPaths.Step(feet,side,false);
      if(rules.step(s,corridor))return List.of(s);
    }
    List<TownPaths.Step> crossing=new ArrayList<>();
    for(int distance=1;distance<=TownBalance.MAX_BRIDGE_LENGTH+1;distance++) {
      BlockPos feet=from.relative(direction,distance);
      var land=new TownPaths.Step(feet,side,false);
      if(distance>1&&rules.step(land,corridor)) {crossing.add(land);return crossing;}
      if(distance>TownBalance.MAX_BRIDGE_LENGTH) {rules.reason="Crossing exceeds 16 blocks";break;}
      var s=new TownPaths.Step(feet,side,true);
      if(!rules.step(s,corridor))break;
      crossing.add(s);
    }
    return null;
  }
  private void finish(BlockPos end) {
    List<List<TownPaths.Step>> reverse=new ArrayList<>();
    while(!end.equals(start)) {Link l=links.get(end);if(l==null){done=true;issue="Incomplete route";return;}reverse.add(l.edge);end=l.from;}
    Collections.reverse(reverse);List<TownPaths.Step> path=new ArrayList<>();
    if(!reverse.isEmpty())path.add(new TownPaths.Step(start,reverse.get(0).get(0).side,false));
    for(var edge:reverse)path.addAll(edge);
    if(!PathStairs.plan(rules.level,path)){done=true;issue="Path needs more room between opposite slopes";return;}
    for(var step:path)if(!rules.step(step,corridor)){done=true;issue=rules.reason;return;}
    if(!compatibleFootprints(path)){done=true;issue="Bridge approach conflicts with railing";return;}
    result=List.copyOf(path);done=true;issue="";
  }
  static boolean compatibleFootprints(List<TownPaths.Step> path) {
    Set<BlockPos> walking=new HashSet<>(), rails=new HashSet<>();
    for(var step:path) {
      for(var p:step.walking())for(int y=0;y<3;y++)walking.add(p.above(y));
      if(step.bridge){rails.add(step.feet.relative(step.side,-1));rails.add(step.feet.relative(step.side,2));}
    }
    return Collections.disjoint(walking,rails);
  }

}
