package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

/** Work-area restrictions are intersections: every overlapping area must permit the corridor. */
public final class PathRules {
  public final ServerLevel level;
  public final UUID owner, home;
  public String reason = "Inaccessible ground";
  private final List<BuildingProject> buildings;
  private final Map<UUID,AABB> bounds = new HashMap<>();
  private final Set<Long> sharedCorridorColumns = new HashSet<>();
  TownPaths.SurveyHold survey;
  public PathRules(ServerLevel level, UUID owner, UUID home) {
    this.level=level;this.owner=owner;this.home=home;buildings=List.copyOf(WorldData.get(level).buildings.values());
    for(var c:TownPaths.get(level).corridors.values())
      if(Objects.equals(owner,c.owner)&&Objects.equals(home,c.home))sharedCorridorColumns.addAll(c.footprint);
  }
  public boolean area(BuildingProject b, BlockPos p) {
    AABB box=bounds.computeIfAbsent(b.id,id->b.bounds(level));
    if (b.purpose==WorksitePurpose.LUMBER) {
      int radius=Balance.LUMBER.get();
      return Math.abs(p.getX()-b.anchor.getX())<=radius && Math.abs(p.getZ()-b.anchor.getZ())<=radius;
    }
    if (b.purpose==WorksitePurpose.FARM) {
      FarmPlan f=WorldData.get(level).farms.get(b.totem);
      if(f!=null && f.contains(p))return true;
    }
    return p.getX()>=box.minX&&p.getX()<box.maxX&&p.getZ()>=box.minZ&&p.getZ()<box.maxZ;
  }
  public boolean allowedArea(BlockPos p, UUID corridorBeingPlanned) {
    for(BuildingProject b:buildings) if(area(b,p)) {
      if(!b.ready||!Objects.equals(owner,b.owner)||!Objects.equals(home,b.home)) {reason="Reserved area: "+b.purpose.label;return false;}
      SiteLayout layout=new SiteLayout(b,level);
      if(b.purpose==WorksitePurpose.QUARRY && xz(layout.quarry(),p)
          || b.purpose==WorksitePurpose.RANCH && xz(layout.pen(),p)
          || b.purpose==WorksitePurpose.LUMINA && layout.beds().stream().anyMatch(box->xz(box,p))) {
        reason="Reserved working area: "+b.purpose.label; return false;
      }
      if(b.purpose==WorksitePurpose.FARM && WorldData.get(level).farmProtected(p)) {reason="Reserved crop beds";return false;}
      // A neighboring building can designate its own exit through the same town's open
      // lumber grounds. Only the resulting corridor is shared; the shed stays protected.
      if(openLumberGround(b,p) && (corridorBeingPlanned!=null || sharedCorridorColumns.contains(TownPaths.column(p))))continue;
      var corridor=TownPaths.get(level).corridors.get(b.id);
      if(!b.id.equals(corridorBeingPlanned) && (corridor==null||!corridor.footprint.contains(TownPaths.column(p)))) {
        reason="Outside designated entrance corridor: "+b.purpose.label;return false;
      }
    }
    return true;
  }
  boolean openLumberGround(BuildingProject b, BlockPos p) {
    return b.purpose==WorksitePurpose.LUMBER && !xz(bounds.computeIfAbsent(b.id,id->b.bounds(level)),p);
  }
  boolean sharedCorridor(BuildingProject b, BlockPos p) {
    return Objects.equals(owner,b.owner)&&Objects.equals(home,b.home)
        && openLumberGround(b,p)&&sharedCorridorColumns.contains(TownPaths.column(p));
  }
  static boolean xz(AABB box, BlockPos p) {return p.getX()>=box.minX&&p.getX()<box.maxX&&p.getZ()>=box.minZ&&p.getZ()<box.maxZ;}
  public boolean outsideAreas(BlockPos p) {return buildings.stream().noneMatch(b->area(b,p));}
  public static boolean soil(BlockState s) {return s.is(Blocks.GRASS_BLOCK)||s.is(Blocks.DIRT)||s.is(Blocks.COARSE_DIRT)||s.is(Blocks.ROOTED_DIRT)||s.is(Blocks.PODZOL)||s.is(Blocks.MYCELIUM);}
  public static boolean replacement(BlockState s) {return soil(s)||s.is(Blocks.STONE)||s.is(Blocks.ANDESITE)||s.is(Blocks.DIORITE)||s.is(Blocks.GRANITE)||s.is(Blocks.DEEPSLATE)||s.is(Blocks.SAND)||s.is(Blocks.RED_SAND)||s.is(Blocks.GRAVEL);}
  static boolean needsPaving(ServerLevel level,BlockPos floor,BlockState state) {
    var data=WorldData.get(level);
    return replacement(state) && !data.buildingProtected(level,floor)
        && (soil(state) || !data.placedBlocks.contains(floor.asLong()));
  }
  public static boolean small(BlockState s) {return s.is(Blocks.GRASS)||s.is(Blocks.TALL_GRASS)||s.is(Blocks.FERN)||s.is(Blocks.LARGE_FERN)||s.is(BlockTags.FLOWERS)||s.is(BlockTags.REPLACEABLE_BY_TREES)&&!s.is(BlockTags.LOGS)&&!s.is(BlockTags.LEAVES)&&s.getFluidState().isEmpty();}
  public boolean permit(BlockPos p) {
    boolean loaded=level.hasChunkAt(p);
    if(survey!=null){
      long chunk=net.minecraft.world.level.ChunkPos.asLong(p);
      survey.checked.add(chunk);
      if(!loaded)survey.unloaded.add(chunk);
    }
    if(!loaded) {reason="Area unloaded";return false;}
    if(WorldData.get(level).protectedAt(p)||WorldData.get(level).mineProtected(p,null)) {reason="Protected area";return false;}
    return true;
  }
  public boolean tree(BlockPos p) {
    var s=level.getBlockState(p);var d=WorldData.get(level);
    return (s.is(BlockTags.LOGS)||s.is(BlockTags.LEAVES))&&!d.placedLogs.contains(p.asLong())&&!d.placedPlants.contains(p.asLong())
        && !(s.hasProperty(LeavesBlock.PERSISTENT)&&s.getValue(LeavesBlock.PERSISTENT));
  }
  /** No digging headroom or tunnels. Only small plants and identifiable natural trees may obstruct. */
  public boolean step(TownPaths.Step step, UUID corridor) {
    for(BlockPos floor:step.floors()) {
      if(!permit(floor)||!allowedArea(floor.above(),corridor))return false;
      var state=level.getBlockState(floor);
      boolean plannedStair=step.stair!=null && step.walking().contains(floor.above());
      if(plannedStair && !PathStairs.matches(state,step.stair)){
        var data=WorldData.get(level);
        if(data.buildingProtected(level,floor) || data.placedBlocks.contains(floor.asLong())
            || !(state.isAir() || replacement(state) || state.is(Blocks.DIRT_PATH) || state.is(BlockTags.PLANKS)
                || state.is(step.stair.getBlock()))
            || !Permissions.allowed(level,floor,owner,Permissions.Action.CUT)
            || !Permissions.allowed(level,floor,owner,Permissions.Action.PROCESS)){
          reason="Path stair position protected or occupied";
          return false;
        }
      }
      boolean missingStair=plannedStair && state.isAir()
          && level.getBlockState(floor.below()).isFaceSturdy(level,floor.below(),Direction.UP);
      if(step.bridge) {
        if(!(state.isAir()||state.getFluidState().is(net.minecraft.tags.FluidTags.WATER)||state.is(Blocks.OAK_PLANKS)
            ||plannedStair&&state.is(step.stair.getBlock()))) {reason="Bridge deck obstructed";return false;}
      } else if(!missingStair && (dangerous(state)||state.getCollisionShape(level,floor).isEmpty()||!state.getFluidState().isEmpty()
          || state.is(BlockTags.LEAVES)||state.getBlock() instanceof FenceBlock||state.getBlock() instanceof WallBlock)) return false;
      if(!step.bridge && needsPaving(level,floor,state)
          && !Permissions.allowed(level,floor,owner,Permissions.Action.CUT)) {reason="Protected area";return false;}
      for(int y=1;y<=3;y++) {
        BlockPos air=floor.above(y);
        if(!permit(air))return false;
        var obstruction=level.getBlockState(air);
        boolean railing=step.bridge&&(floor.equals(step.feet.relative(step.side,-1).below())||floor.equals(step.feet.relative(step.side,2).below()));
        if(railing&&y==1&&obstruction.is(Blocks.OAK_FENCE))continue;
        if(obstruction.isAir())continue;
        if(!obstruction.getFluidState().isEmpty()||WorldData.get(level).buildingProtected(level,air)
            || WorldData.get(level).placedBlocks.contains(air.asLong())||(!small(obstruction)&&!tree(air))) {
          reason="Inaccessible ground at "+air.toShortString();return false;
        }
        if(!Permissions.allowed(level,air,owner,Permissions.Action.CUT)) {reason="Protected area";return false;}
      }
    }
    return true;
  }
  public static boolean dangerous(BlockState s) { return s.is(Blocks.MAGMA_BLOCK)||s.is(Blocks.CACTUS)||s.is(Blocks.CAMPFIRE)||s.is(Blocks.SOUL_CAMPFIRE)
      // ||s.is(TownContent.CAMPFIRE.get())
      ||s.is(Blocks.SWEET_BERRY_BUSH); }
  /** Inspect the built surface. Clearance for a particular traveler is checked when it walks here. */
  static boolean built(ServerLevel level,TownPaths.Step step) {
    for(var floor:step.floors()){
      if(!level.hasChunkAt(floor))return false;
      var actual=level.getBlockState(floor);
      if(step.stair!=null && step.walking().contains(floor.above())){
        if(!PathStairs.matches(actual,step.stair))return false;
      }else if(step.bridge){
        if(!actual.is(step.deck.getBlock()))return false;
      }else if(actual.getCollisionShape(level,floor).isEmpty() || !actual.getFluidState().isEmpty()
          || needsPaving(level,floor,actual))return false;
    }
    return !step.bridge || level.getBlockState(step.feet.relative(step.side,-1)).is(Blocks.OAK_FENCE)
        && level.getBlockState(step.feet.relative(step.side,step.width)).is(Blocks.OAK_FENCE);
  }
  public static boolean usable(ServerLevel level,TownPaths.Step s) {
    for(BlockPos p:s.walking()) {
      if(s.stair!=null && !PathStairs.matches(level.getBlockState(p.below()),s.stair))return false;
      if(!level.hasChunkAt(p)||dangerous(level.getBlockState(p.below()))||!level.getFluidState(p).isEmpty()||level.getBlockState(p.below()).getCollisionShape(level,p.below()).isEmpty())return false;
      // A 1.4-wide, 2.5-high Guard must fit, centered between the two walking columns.
      Vec3 center=Vec3.atBottomCenterOf(p).add(s.side.getStepX()*.5,0,s.side.getStepZ()*.5);
      if(p.equals(s.feet)&&!stairClearance(level,new AABB(center.x-.7,center.y,center.z-.7,center.x+.7,center.y+2.5,center.z+.7)))return false;
    }
    if(s.bridge) {
      for(BlockPos floor:s.floors())if(!(s.stair!=null&&s.walking().contains(floor.above())
          ?PathStairs.matches(level.getBlockState(floor),s.stair):level.getBlockState(floor).is(s.deck.getBlock())))return false;
      if(!level.getBlockState(s.feet.relative(s.side,-1)).is(Blocks.OAK_FENCE)||!level.getBlockState(s.feet.relative(s.side,s.width)).is(Blocks.OAK_FENCE))return false;
    }
    return true;
  }
  private static boolean stairClearance(ServerLevel level,AABB body) {
    for(var pos:BlockPos.betweenClosed(BlockPos.containing(body.minX,body.minY,body.minZ),
        BlockPos.containing(body.maxX,body.maxY,body.maxZ))) {
      var block=level.getBlockState(pos);
      // The navigation solver handles the half-step under the leading edge of a wide rider.
      // It is footing, not a headroom obstruction; stairs above foot height still obstruct.
      if(pos.getY()<=body.minY&&block.getBlock() instanceof StairBlock
          &&block.getValue(StairBlock.HALF)==net.minecraft.world.level.block.state.properties.Half.BOTTOM)continue;
      if(net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(
          net.minecraft.world.phys.shapes.Shapes.create(body),block.getCollisionShape(level,pos).move(pos.getX(),pos.getY(),pos.getZ()),
          net.minecraft.world.phys.shapes.BooleanOp.AND))return false;
    }
    return true;
  }
}
