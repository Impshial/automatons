package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.Vec3;

/** One immutable, oriented block plan, shared by preview, billing, building and repairs. */
public final class BridgePlan {
  public static final int MAX_SPAN=128;
  public final BlockPos anchor,end,start;
  public final Direction direction,side;
  public final int width,length;
  public final boolean wood;
  public final Map<BlockPos,BlockState> blocks;
  private BuildingTemplate template;

  private BridgePlan(BlockPos anchor,BlockPos end,int width,boolean wood,Map<BlockPos,BlockState> saved) {
    this.anchor=anchor.immutable();this.width=width;this.wood=wood;
    int dx=end.getX()-anchor.getX(),dz=end.getZ()-anchor.getZ();
    direction=Math.abs(dx)>Math.abs(dz)?(dx<0?Direction.WEST:Direction.EAST):(dz<0?Direction.NORTH:Direction.SOUTH);
    side=direction.getClockWise();this.end=end.immutable();
    length=Math.max(0,Math.max(Math.abs(dx),Math.abs(dz))-1);
    start=horizontal(0);
    blocks=Collections.unmodifiableMap(saved==null?generate():new LinkedHashMap<>(saved));
  }
  public static BridgePlan create(BlockPos anchor,BlockPos endpoint,int width,boolean wood) {
    return new BridgePlan(anchor,endpoint,Math.max(3,Math.min(5,width)),wood,null);
  }
  public BlockPos feet(int row) {
    int y=Math.min(Math.max(anchor.getY(),end.getY())+2,
        Math.min(anchor.getY()+row,end.getY()+length-row));
    return horizontal(row).atY(y);
  }
  private BlockPos horizontal(int row) {
    int minor=(end.getX()-anchor.getX())*side.getStepX()+(end.getZ()-anchor.getZ())*side.getStepZ();
    return anchor.relative(direction,row+1).relative(side,(int)Math.round(minor*(row+1d)/(length+1)));
  }
  private int ascent() {return 2+Math.max(0,end.getY()-anchor.getY());}
  public boolean stair(int row) {return row>0&&row<length&&(row<=ascent()||row>=length-(2+Math.max(0,anchor.getY()-end.getY())));}
  private Map<BlockPos,BlockState> generate() {
    Map<BlockPos,BlockState> result=new LinkedHashMap<>();
    BlockState deck=(wood?Blocks.OAK_PLANKS:Blocks.COBBLESTONE).defaultBlockState();
    // Lay the deck progressively from the starting bank. Rails follow their supporting row.
    for(int row=0;row<=length;row++) {
      BlockPos feet=feet(row);boolean stairs=stair(row);
      BlockState tread=(wood?Blocks.OAK_STAIRS:Blocks.COBBLESTONE_STAIRS).defaultBlockState()
          .setValue(StairBlock.FACING,row<=ascent()?direction:direction.getOpposite());
      for(int col=-1;col<=width;col++) {
        BlockPos p=feet.relative(side,col-width/2);
        result.put(p.below(),stairs&&col>=0&&col<width?tread:deck);
      }
      for(int col:List.of(-1,width)) {
        BlockPos p=feet.relative(side,col-width/2);
        result.put(p,Blocks.OAK_FENCE.defaultBlockState());
        // A short extra post joins stepped rails at the higher neighbour's rail height.
        if(row>0&&feet(row-1).getY()>feet.getY()||row<length&&feet(row+1).getY()>feet.getY())
          result.put(p.above(),Blocks.OAK_FENCE.defaultBlockState());
      }
    }
    // Adjacent voxel rows can shift sideways by one block. Join their outer
    // railing corners outside the walking lane, with a deck block under each post.
    for(int row=1;row<=length;row++)for(int col:List.of(-1,width)) {
      BlockPos a=feet(row-1).relative(side,col-width/2),b=feet(row).relative(side,col-width/2);
      if(a.getX()==b.getX()||a.getZ()==b.getZ())continue;
      int y=Math.max(a.getY(),b.getY());
      for(var p:List.of(new BlockPos(a.getX(),y,b.getZ()),new BlockPos(b.getX(),y,a.getZ()))) {
        int r=rowOf(p),offset=(p.getX()-feet(r).getX())*side.getStepX()+(p.getZ()-feet(r).getZ())*side.getStepZ()+width/2;
        if(offset>=0&&offset<width)continue;
        result.putIfAbsent(p.below(),deck);result.put(p,Blocks.OAK_FENCE.defaultBlockState());
        break;
      }
    }
    // Connect fences against the same future blocks used by the Builder, never live terrain.
    result.replaceAll((p,state)->{
      if(!state.is(Blocks.OAK_FENCE))return state;
      for(Direction d:Direction.Plane.HORIZONTAL) {
        var adjacent=result.get(p.relative(d));
        var property=switch(d){case NORTH->FenceBlock.NORTH;case SOUTH->FenceBlock.SOUTH;case EAST->FenceBlock.EAST;default->FenceBlock.WEST;};
        state=state.setValue(property,adjacent!=null
            &&(adjacent.is(Blocks.OAK_FENCE)||adjacent.is(Blocks.OAK_PLANKS)||adjacent.is(Blocks.COBBLESTONE)));
      }return state;
    });
    result.put(anchor,Automatons.TOTEM.get().defaultBlockState());return result;
  }
  public BuildingTemplate template() {
    if(template==null) {
      // Complete the walking surface from the bank outward before the side decks
      // and rails. Derive this from geometry so saved, partially built plans use it too.
      Map<BlockPos,BlockState> ordered=new LinkedHashMap<>();
      for(int row=0;row<=length;row++)for(int col=0;col<width;col++) {
        var pos=feet(row).relative(side,col-width/2).below();
        var state=blocks.get(pos);if(state!=null)ordered.put(pos,state);
      }
      blocks.entrySet().stream().sorted(Comparator
          .comparingInt((Map.Entry<BlockPos,BlockState> e)->rowOf(e.getKey()))
          .thenComparingInt(e->e.getKey().getY()))
          .forEach(e->ordered.putIfAbsent(e.getKey(),e.getValue()));
      template=BuildingTemplate.generated(anchor,ordered);
    }
    return template;
  }
  public String geometryIssue() {
    if(length>=MAX_SPAN)return "Bridge span exceeds 128 blocks";
    if(Math.abs(anchor.getY()-end.getY())>32)return "Landing heights differ by more than 32 blocks";
    if(length<6+Math.abs(anchor.getY()-end.getY()))return "Span is too short for both stair approaches";
    return "";
  }
  public String validate(Level level,UUID owner) {
    String issue=geometryIssue();if(!issue.isEmpty())return issue;
    // The Totem is the supported starting anchor. Its first deck row can extend
    // over the edge; requiring ground under that row rejects every shore-edge aim.
    for(var p:List.of(anchor,end)) {
      if(!level.hasChunkAt(p))return "Bridge area unloaded";
      if(!level.getFluidState(p.below()).isEmpty()||!level.getBlockState(p.below()).isFaceSturdy(level,p.below(),Direction.UP))
        return (p.equals(anchor)?"Starting anchor":"End anchor")+" needs solid ground at "+p.below().toShortString();
    }
    for(var cell:blocks.entrySet()) {
      var p=cell.getKey();var expected=cell.getValue();
      if(p.getY()<level.getMinBuildHeight()||p.getY()>=level.getMaxBuildHeight()||!level.getWorldBorder().isWithinBounds(p))return "Outside world boundary";
      if(!level.hasChunkAt(p))return "Bridge area unloaded";
      if(level instanceof ServerLevel server&&(WorldData.get(server).protectedAt(p)||WorldData.get(server).mineProtected(p,null)
          ||!Permissions.allowed(server,p,owner,Permissions.Action.PROCESS)))return "Bridge position protected at "+p.toShortString();
      var actual=level.getBlockState(p);
      if(Construction.matches(actual,expected))continue;
      boolean bankDeck=(rowOf(p)==0||rowOf(p)==length)&&p.getY()==feet(rowOf(p)).getY()-1;
      if(!actual.isAir()&&!(bankDeck&&PathRules.replacement(actual))&&!PathRules.small(actual)&&!replacesWater(p,actual))
        return "Bridge obstructed at "+p.toShortString();
    }
    for(int row=0;row<=length;row++)for(int col=0;col<width;col++) {
      var p=feet(row).relative(side,col-width/2);
      for(int h=0;h<3;h++) {
        var pos=p.above(h);var actual=level.getBlockState(pos);
        if(!blocks.containsKey(pos)&&!actual.isAir()&&!PathRules.small(actual))return "Bridge headroom obstructed at "+pos.toShortString();
      }
    }
    return "";
  }
  boolean replacesWater(BlockPos p,BlockState actual) {
    // Only deck cells may displace ordinary water, never waterlogged containers.
    var planned=blocks.get(p);
    return actual.getBlock() instanceof LiquidBlock&&actual.getFluidState().is(FluidTags.WATER)
        &&planned!=null&&(planned.is(Blocks.OAK_PLANKS)||planned.is(Blocks.COBBLESTONE)||planned.getBlock() instanceof StairBlock);
  }
  private int rowOf(BlockPos p) {return (p.getX()-start.getX())*direction.getStepX()+(p.getZ()-start.getZ())*direction.getStepZ();}
  private boolean reaches(Lumberton w,Vec3 feet,BlockPos target) {
    if(w.getDimensions(w.getPose()).makeBoundingBox(feet).inflate(.02)
        .intersects(new net.minecraft.world.phys.AABB(target)))return false;
    Vec3 eye=feet.add(0,w.getEyeHeight(),0),aim=Vec3.atCenterOf(target);
    if(eye.distanceToSqr(aim)>Math.pow(Balance.MINING_REACH.get(),2))return false;
    var hit=w.level().clip(new net.minecraft.world.level.ClipContext(eye,aim,
        net.minecraft.world.level.ClipContext.Block.COLLIDER,
        net.minecraft.world.level.ClipContext.Fluid.NONE,w));
    if(hit.getType()==net.minecraft.world.phys.HitResult.Type.MISS||hit.getBlockPos().equals(target))return true;
    // The completed row's edge can conceal a descending tread's empty cell.
    // Permit attachment at that edge, never through unrelated terrain or a distant row.
    var expected=blocks.get(hit.getBlockPos());
    return hit.getBlockPos().distManhattan(target)<=2&&expected!=null
        &&Construction.matches(w.level().getBlockState(hit.getBlockPos()),expected);
  }
  boolean approach(Lumberton w,BlockPos target) {
    w.building.perimeterRoute(null);
    if(w.onGround()&&reaches(w,w.position(),target)) {
      w.getNavigation().stop();((WorkerMoveControl)w.getMoveControl()).stop();w.building.lookAt(target);return true;
    }
    // Choose from completed walking lanes, including the higher row behind a descent.
    // General block-work navigation searches only one block above its target cell.
    List<BlockPos> stances=new ArrayList<>();int at=rowOf(target);
    for(int row=Math.max(0,at-3);row<=Math.min(length,at+3);row++)for(int col=0;col<width;col++) {
      var pos=feet(row).relative(side,col-width/2);var point=WorkerMovement.standingPoint(w,pos);
      if(point!=null&&reaches(w,point,target))stances.add(pos);
    }
    stances.sort(Comparator.comparingDouble(p->w.distanceToSqr(Vec3.atBottomCenterOf(p))));
    if(!stances.isEmpty()) {
      var feet=stances.get(0);
      var point=WorkerMovement.standingPoint(w,feet);
      // A route can end on the lower half of a tread. Finish the short approach
      // with normal stepping/jumping instead of replanning from that half-height.
      if(WorkerMovement.walkGround(w,feet,"Walking along bridge construction")
          ||w.getNavigation().isDone()&&w.position().distanceToSqr(point)<2.25)
        ((WorkerMoveControl)w.getMoveControl()).approach(point);
      return false;
    }
    return w.travelTo(target,"Walking along bridge construction","Building bridge");
  }
  public void registerPath(ServerLevel level,BuildingProject project) {
    var data=TownPaths.get(level);var corridor=new TownPaths.Corridor();
    corridor.building=project.id;corridor.owner=project.owner;corridor.home=project.home;
    var route=new TownPaths.Route();route.id=project.id;route.building=project.id;route.owner=project.owner;route.home=project.home;
    route.designated=true;route.complete=true;
    for(int row=0;row<=length;row++) {
      var step=new TownPaths.Step(feet(row).relative(side,-width/2),side,true);step.width=width;
      step.deck=(wood?Blocks.OAK_PLANKS:Blocks.COBBLESTONE).defaultBlockState();
      if(stair(row))step.stair=blocks.get(step.feet.below());
      corridor.steps.add(step);route.steps.add(step);
    }
    data.corridors.put(project.id,corridor);data.routes.put(project.id,route);data.index();data.setDirty();
  }
  public CompoundTag save() {
    var n=new CompoundTag();n.putLong("Anchor",anchor.asLong());n.putLong("End",end.asLong());n.putInt("Width",width);n.putBoolean("Wood",wood);
    var list=new ListTag();blocks.forEach((p,s)->{var b=new CompoundTag();b.putLong("Pos",p.asLong());b.put("State",NbtUtils.writeBlockState(s));list.add(b);});n.put("Blocks",list);return n;
  }
  public static BridgePlan load(CompoundTag n) {
    Map<BlockPos,BlockState> blocks=new LinkedHashMap<>();for(var tag:n.getList("Blocks",10)) {var b=(CompoundTag)tag;
      blocks.put(BlockPos.of(b.getLong("Pos")),NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(),b.getCompound("State")));}
    return new BridgePlan(BlockPos.of(n.getLong("Anchor")),BlockPos.of(n.getLong("End")),n.getInt("Width"),n.getBoolean("Wood"),blocks.isEmpty()?null:blocks);
  }
}
