package dev.automatons;

import dev.luminancy.Luminall;
import dev.luminancy.SourceReserves;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Physical executor: each mutation checks stock, permission and normal drops before committing. */
public final class Landscaping {
  private final Lumberton w;
  private final FlowerForaging foraging=new FlowerForaging();
  private UUID routeId;
  private long nextAction,nextDecoration,nextStockCheck;
  private BlockPos breaking, decorationTarget;
  private BlockPos occupiedCell;
  private BlockPos recheckedStep;
  private long occupiedSince;
  private int breakTicks;
  private int flowerCursor;
  private int lookUntil = -1;
  private record Approach(TownPaths.Step step, BlockPos target, BlockState state, String activity) {}
  private Approach approach;
  private int helperRow=-1;
  private long nextHelperSearch;
  private TownPaths.Step workStep;
  public Landscaping(Lumberton w){this.w=w;}
  public CompoundTag save(){var n=new CompoundTag();if(routeId!=null)n.putUUID("Route",routeId);if(breaking!=null)n.putLong("Breaking",breaking.asLong());n.putInt("Progress",breakTicks);n.putInt("FlowerCursor",flowerCursor);if(decorationTarget!=null)n.putLong("Decoration",decorationTarget.asLong());return n;}
  public void load(CompoundTag n){routeId=n.hasUUID("Route")?n.getUUID("Route"):null;breaking=n.contains("Breaking")?BlockPos.of(n.getLong("Breaking")):null;breakTicks=n.getInt("Progress");flowerCursor=n.getInt("FlowerCursor");decorationTarget=n.contains("Decoration")?BlockPos.of(n.getLong("Decoration")):null;}
  public Map<Item,Integer> supplies(){return Map.of(Items.DIRT,64,Items.OAK_PLANKS,64,Items.COBBLESTONE_STAIRS,32,Items.OAK_STAIRS,32);}
  public boolean needsShovel(){for(int i=0;i<w.tools.getSlots();i++)if(Inventories.shovel(w.tools.getStackInSlot(i)))return false;return true;}
  public boolean needsPick(){for(int i=0;i<w.tools.getSlots();i++)if(Inventories.pick(w.tools.getStackInSlot(i)))return false;return true;}
  public void tick(Station site) {
    ServerLevel level=(ServerLevel)w.level();TownPaths paths=TownPaths.get(level);
    String planning=PathNetworkPlanning.tick(w);
    if(!paths.surveyedHomes.contains(w.homeId) && !w.getUUID().equals(paths.surveyors.get(w.homeId))){
      w.running.idle(planning);return;
    }
    long now=level.getGameTime();
    TownPaths.Route route=routeId==null?null:paths.routes.get(routeId);
    if(route==null || !canClaim(route,now))
      route=paths.routes.values().stream().filter(r->canClaim(r,now)).findFirst().orElse(null);
    if(route==null)route=helpWithRow(level,paths,now);
    else helperRow=-1;
    if(route==null) {
      routeId=null;workStep=null;approach=null;
      if(!planning.isEmpty()){w.running.idle(planning);return;}
      for(var pending:paths.routes.values())if(w.homeId.equals(pending.home) && w.owner.equals(pending.owner)
          && !pending.designated && !pending.complete && !pending.awaitingRepair()){
        w.running.idle(pending.blockedAt!=null?pending.issue:"Waiting for planned path work");return;
      }
      if(buildLight(site,level,null))return;
      if(decorate(site))return;
      if(WorkSupplies.deposit(w,site,keep()))return;
      if (w.patientBed.idle()) return;
      w.running.idle("Waiting for new buildings or flowers");return;
    }
    if(!route.id.equals(routeId))recheckedStep=null;
    foraging.cancel();
    routeId=route.id;
    if(helperRow<0){
      route.worker=w.getUUID();route.lease=now+100;
      if(route.blockedAt!=null){route.blockedAt=null;route.issue="";paths.setDirty();}
    }
    int row=helperRow<0?route.cursor:helperRow;
    workStep=row<route.steps.size()?route.steps.get(row):null;
    if(!route.treesSurveyed)requestTrees(level,paths,route);
    if(level.getGameTime()<nextAction)return;
    if(needsShovel()){if(!WorkSupplies.equipment(w,site,Inventories::shovel))w.state("Waiting for a usable shovel");return;}
    if(needsPick()){if(!WorkSupplies.equipment(w,site,Inventories::pick))w.state("Waiting for a usable pickaxe");return;}
    if(site.landscapeFlowers && now>=nextStockCheck && !carryingFlowers()){
      nextStockCheck=now+40;
      collectFlowers(site,level,true);
    }
    if(WorkSupplies.full(w)&&WorkSupplies.deposit(w,site,keep()))return;
    for(var help:paths.trees.values())if(help.home.equals(w.homeId) && help.owner.equals(w.owner)
        && help.root.closerThan(w.blockPosition(),12) && (help.timber!=null || help.lumberton!=null)){
      waitForTree(help);return;
    }
    if(route.cursor>=route.steps.size()) {
      if(recoverOldStair(site,paths,route))return;
      // Register only after the entire connection and all bridge railings really exist.
      for(var s:route.steps) {
        if(!level.hasChunkAt(s.feet)){w.state("Route area unloaded");return;}
        if(!PathRules.built(level,s)){
          if(s.feet.equals(recheckedStep)){
            recheckedStep=null;
            PathNetworkPlanning.blocked(w,route,s.feet);
          } else {
            recheckedStep=s.feet;route.cursor=route.steps.indexOf(s);paths.setDirty();
          }
          return;
        }
      }
      recheckedStep=null;route.complete=true;route.worker=null;route.issue="";paths.index();paths.setDirty();w.state("Path connection complete");return;
    }
    if(approach!=null && approach.step()==workStep
        && level.hasChunkAt(approach.target()) && level.getBlockState(approach.target()).equals(approach.state())
        && !w.inReach(approach.target()) && !w.travelStalled(approach.target())) {
      reach(approach.target(),approach.activity());
      return;
    }
    approach=null;
    var rules=new PathRules(level,w.owner,w.homeId);
    if(helperRow>=0){
      if(buildRow(site,route,rules)){
        var lamp=route.posts.get(helperRow);
        if(lamp!=null && buildLight(site,level,lamp))return;
        plantBesideRow(site,workStep,rules,paths);
        route.helpers.remove(helperRow);helperRow=-1;
      }
      return;
    }
    // A shared stretch can already be paved. Advance several finished rows without a work cooldown.
    for(int checked=0; checked<8 && route.cursor<route.steps.size(); checked++) {
      workStep=route.steps.get(route.cursor);
      if(!buildRow(site,route,rules))return;
      var lamp=route.posts.get(route.cursor);
      if(lamp!=null && buildLight(site,level,lamp))return;
      route.cursor++;
      paths.setDirty();
      if(plantBesideRow(site,workStep,rules,paths))return;
    }
  }

  boolean buildLight(Station site, ServerLevel level, BlockPos besideRow) {
    if (level.getGameTime()<nextAction) return true;
    for (var part : PathLights.current(level,site).posts()) {
      if (besideRow != null && (!besideRow.equals(part.base()) || slot(part.item()) < 0)) continue;
      var pos = part.pos();
      if (!level.hasChunkAt(pos) || !level.isEmptyBlock(pos) || !PathLights.valid(level,TownPaths.get(level),part.base())) continue;
      var state = part.block().defaultBlockState();
      if (!state.canSurvive(level,pos) || !level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP)
          && !level.getBlockState(pos.below()).is(Blocks.OAK_FENCE)) continue;
      if (slot(part.item()) < 0 && !WorkSupplies.take(w,site,part.item(),16)) continue;
      if (slot(part.item()) < 0) return true;
      // A stacked fence extends into the space above it. Aim at the supporting fence
      // when adding the upper section or the torch, just as a player would.
      var support = pos.equals(part.base()) ? pos : pos.below();
      if (!placementClear(pos,state) || !reach(support,"Building path light")) return true;
      if (!Permissions.allowed(level,pos,w.owner,Permissions.Action.PROCESS)) continue;
      if (MiningRules.place(w,pos,state)) {
        // Forge attributes worker placement to its permission-checking player.
        // Keep this path fixture eligible for the next section and future repairs.
        var data = WorldData.get(level);
        data.placedBlocks.remove(pos.asLong());
        data.setDirty();
        w.cargo.extractItem(slot(part.item()),1,false);
        site.lightsReview=0;
        worked();
        return true;
      }
    }
    return false;
  }

  private boolean pavingJob(TownPaths.Route route) {
    return !route.designated && !route.complete && !route.draft && !route.needsRegrade && !route.awaitingRepair()
        && Objects.equals(route.owner,w.owner) && Objects.equals(route.home,w.homeId);
  }
  private boolean canClaim(TownPaths.Route route,long now) {
    return pavingJob(route) && (route.blockedAt==null || now>=route.retryAt)
        && (route.worker==null || route.worker.equals(w.getUUID()) || route.lease<now);
  }

  private TownPaths.Route helpWithRow(ServerLevel level,TownPaths paths,long now) {
    var previous=paths.routes.get(routeId);
    if(previous!=null && helperRow>previous.cursor && pavingJob(previous)){
      var claim=previous.helpers.get(helperRow);
      if(claim!=null && w.getUUID().equals(claim.worker()) && helperRow<previous.steps.size()){
        previous.helpers.put(helperRow,new TownPaths.Route.RowClaim(w.getUUID(),now+100));
        return previous;
      }
    }
    helperRow=-1;
    if(now<nextHelperSearch)return null;
    nextHelperSearch=now+20;
    for(var road:paths.routes.values()){
      if(!pavingJob(road) || road.worker==null)continue;
      road.helpers.entrySet().removeIf(e->e.getKey()<=road.cursor || e.getValue().until()<now);
      // Start at the other end so the primary worker and helpers have room to pave.
      road.helperEnd=Math.min(road.helperEnd,road.steps.size()-1);
      for(int i=road.helperEnd;i>road.cursor;i--){
        var step=road.steps.get(i);
        if(road.helpers.containsKey(i) || !step.floors().stream().allMatch(level::hasChunkAt))continue;
        if(PathRules.built(level,step)){
          if(i==road.helperEnd)road.helperEnd--;
          continue;
        }
        helperRow=i;
        road.helpers.put(i,new TownPaths.Route.RowClaim(w.getUUID(),now+100));
        nextHelperSearch=now;
        return road;
      }
    }
    return null;
  }

  private void rowBlocked(TownPaths.Route route,BlockPos pos) {
    if(helperRow<0)PathNetworkPlanning.blocked(w,route,pos);
    else{
      // Leave this row to retry later while the crew keeps its other work.
      route.helpers.put(helperRow,new TownPaths.Route.RowClaim(null,w.level().getGameTime()+TownBalance.NETWORK_RECHECK_TICKS));
      helperRow=-1;w.resetWorkPath();
    }
    approach=null;breaking=null;breakTicks=0;
  }

  private boolean buildRow(Station site,TownPaths.Route route,PathRules rules) {
    var level=rules.level;
    var step=workStep;
    if(!rules.step(step,null)){
      if(step.floors().stream().allMatch(level::hasChunkAt)){
        rowBlocked(route,step.feet);
      } else w.state("Route area unloaded");
      return false;
    }
    for(BlockPos floor:step.floors()) for(int y=1;y<=3;y++) {
      BlockPos p=floor.above(y);BlockState s=level.getBlockState(p);
      if(step.bridge&&y==1&&s.is(Blocks.OAK_FENCE))continue;
      if(s.isAir())continue;
      if(rules.tree(p)) {
        BlockPos root=treeRoot(level,p);
        if(root!=null){waitForTree(TownPaths.get(level).request(route,root));return false;}
        if(s.is(BlockTags.LOGS)){w.state("Waiting for Lumberjack — tree cannot be safely identified");return false;}
      }
      if(PathRules.small(s)||s.is(BlockTags.LEAVES)) {clear(p,s);return false;}
    }
    for(BlockPos floor:step.floors()) {
      BlockState current=level.getBlockState(floor);
      if(step.stair!=null && step.walking().contains(floor.above())) {
        if(!PathStairs.matches(current,step.stair)){stair(site,floor,current,step.stair);return false;}
        continue;
      }
      if(step.bridge) {
        if(!current.is(Blocks.OAK_PLANKS)){place(site,floor,Blocks.OAK_PLANKS.defaultBlockState(),Items.OAK_PLANKS);return false;}
      } else if(PathRules.needsPaving(level,floor,current)) {
        surface(site,floor,current);return false;
      }
    }
    if(step.bridge) for(BlockPos rail:List.of(step.feet.relative(step.side,-1),step.feet.relative(step.side,2))) {
      if(!level.getBlockState(rail).is(Blocks.OAK_FENCE)){place(site,rail,Blocks.OAK_FENCE.defaultBlockState(),Items.OAK_FENCE);return false;}
    }
    return true;
  }
  private Map<Item,Integer> keep(){var m=new HashMap<>(supplies());m.put(Items.OAK_FENCE,64);m.put(Items.TORCH,64);m.put(Luminall.BOTTLE.get(),1);for(int i=0;i<w.cargo.getSlots();i++){var s=w.cargo.getStackInSlot(i);if(decoration(s))m.put(s.getItem(),16);}return m;}
  private int slot(Item item){for(int i=0;i<w.cargo.getSlots();i++)if(w.cargo.getStackInSlot(i).is(item))return i;return -1;}
  private boolean material(Station site,Item item){if(slot(item)>=0)return true;if(!WorkSupplies.take(w,site,item,supplies().getOrDefault(item,16)))w.state("Waiting for materials: "+item.getDescription().getString());return false;}
  private boolean reach(BlockPos p,String action) {
    lookUntil = w.tickCount + TownBalance.LANDSCAPE_WORK_TICKS;
    if(w.travelTo(p,action,action)) {
      w.getLookControl().setLookAt(Vec3.atCenterOf(p));
      var body=w.getBoundingBox();
      // The worker's feet can be inside the floor block on a path, slab, or lower stair tread.
      AABB sole=new AABB(body.minX+.001,body.minY-.001,body.minZ+.001,
          body.maxX-.001,body.minY,body.maxZ-.001);
      if(!w.isPassenger() && w.level().getBlockCollisions(w,sole).iterator().hasNext())return true;
      w.state("Waiting for footing");
      return false;
    }
    var route=TownPaths.get((ServerLevel)w.level()).routes.get(routeId);
    if(route!=null&&workStep!=null&&!route.complete&&w.level().hasChunkAt(p)){
      if(!w.pathDeferred&&w.travelStalled(p)){
        rowBlocked(route,p);
      } else if(approach==null) approach=new Approach(workStep,p,w.level().getBlockState(p),action);
    }
    return false;
  }

  boolean controlsLook() {
    return w.job() == WorkerJob.LANDSCAPER && w.authorized && w.tickCount <= lookUntil;
  }

  private boolean placementClear(BlockPos pos,BlockState desired) {
    ServerLevel level=(ServerLevel)w.level();
    if(level.isUnobstructed(desired,pos,net.minecraft.world.phys.shapes.CollisionContext.empty())){
      occupiedCell=null;
      return true;
    }
    if(!w.inReach(pos)){reach(pos,"Walking to path work");return false;}
    if(!pos.equals(occupiedCell)){occupiedCell=pos;occupiedSince=level.getGameTime();}
    if(level.getGameTime()-occupiedSince>=100){
      var paths=TownPaths.get(level);
      var route=paths.routes.get(routeId);
      if(route!=null && workStep!=null)rowBlocked(route,pos);
      else if(route!=null && route.retiredStairs.remove(pos)!=null)paths.setDirty();
      occupiedCell=null;
      return false;
    }
    var volume=desired.getCollisionShape(level,pos).move(pos.getX(),pos.getY(),pos.getZ());
    if(volume.toAabbs().stream().anyMatch(box->box.intersects(w.getBoundingBox()))){
      for(Direction d:Direction.Plane.HORIZONTAL)for(int dy:new int[]{1,0,2,-1}){
        BlockPos beside=pos.relative(d).above(dy);
        if(WorkerMovement.standingPoint(w,beside)!=null){
          WorkerMovement.walkGround(w,beside,"Stepping clear of path work");
          return false;
        }
      }
    }
    w.state("Waiting for path cell to clear");
    return false;
  }

  private boolean recoverOldStair(Station site,TownPaths paths,TownPaths.Route route) {
    ServerLevel level=(ServerLevel)w.level();
    var data=WorldData.get(level);
    var it=route.retiredStairs.entrySet().iterator();
    while(it.hasNext()){
      var cell=it.next();
      BlockPos pos=cell.getKey();
      if(!level.hasChunkAt(pos)){w.state("Route area unloaded");return true;}
      var current=level.getBlockState(pos);
      if(PathStairs.matches(current,cell.getValue())
          && !data.placedBlocks.contains(pos.asLong()) && !data.buildingProtected(level,pos)
          && !data.protectedAt(pos) && !data.mineProtected(pos,null) && !data.farmProtected(pos)
          && Permissions.allowed(level,pos,w.owner,Permissions.Action.CUT)
          && Permissions.allowed(level,pos,w.owner,Permissions.Action.PROCESS)
          && !(w.travelStalled(pos) && !w.pathDeferred && !w.inReach(pos))
          && paths.routes.values().stream().noneMatch(r->r.blockedAt==null && r.steps.stream()
              .anyMatch(s->(s.stair!=null || s.bridge) && s.floors().contains(pos)))) {
        // Reuse the normal paid dirt replacement and its exact-once drops. The original
        // terrain of an old route was never saved, so leave a supported surface here.
        surface(site,pos,current);
        if(!level.getBlockState(pos).equals(current)){
          it.remove();
          for(int i=0;i<route.steps.size();i++)
            if(route.steps.get(i).floors().contains(pos)){route.cursor=i;break;}
          paths.setDirty();
        }
        return true;
      }
      it.remove();paths.setDirty();
    }
    return false;
  }
  private void worked(){w.swing(InteractionHand.MAIN_HAND);nextAction=w.level().getGameTime()+w.speed.duration(TownBalance.LANDSCAPE_WORK_TICKS);}
  private void clear(BlockPos p,BlockState state) {
    ServerLevel l=(ServerLevel)w.level();
    if(!reach(p,"Clearing path vegetation"))return;
    if(!Permissions.allowed(l,p,w.owner,Permissions.Action.CUT)){w.state("Protected vegetation");return;}
    var drops=Block.getDrops(state,l,p,l.getBlockEntity(p),w,w.activeTool());
    if(!Inventories.fits(w.cargo,drops)){w.state("Unload path-clearing cargo");return;}
    if(l.destroyBlock(p,false,w)) {for(var drop:drops)Inventories.insert(w.cargo,drop,false);SourceReserves.get(l).forget(p);worked();}
  }
  private void surface(Station site,BlockPos p,BlockState original) {
    ServerLevel l=(ServerLevel)w.level();
    boolean soil=PathRules.soil(original);
    if(!soil&&!material(site,Items.DIRT))return;
    int tool=-1;
    for(int i=0;i<w.tools.getSlots();i++) {
      ItemStack stack=w.tools.getStackInSlot(i);
      if((soil||original.is(BlockTags.MINEABLE_WITH_SHOVEL)?Inventories.shovel(stack):Inventories.pick(stack))&&MiningRules.capable(stack,original)){tool=i;break;}
    }
    if(tool<0){w.state("Waiting for "+MiningRules.requiredTool(original));return;}
    w.activateTool(tool);
    if(!placementClear(p,(soil?Blocks.DIRT_PATH:Blocks.DIRT).defaultBlockState())||!reach(p,"Making settlement path"))return;
    if(!Permissions.allowed(l,p,w.owner,Permissions.Action.CUT)||MiningRules.breakPermission(w,p,original)<0){w.state("Protected path surface");return;}
    if(!soil) {
      if(!p.equals(breaking)){breaking=p;breakTicks=0;}
      if(++breakTicks<w.speed.duration(MiningRules.duration(w.activeTool(),original,l,p,site))){w.swing(InteractionHand.MAIN_HAND);return;}
      var drops=Block.getDrops(original,l,p,null,w,w.activeTool());
      if(!Inventories.fits(w.cargo,drops)){w.state("Unload path-clearing cargo");return;}
      // The supplied dirt is reserved before removing anything. A cancelled placement restores
      // the original cell, with no drops, consumption or durability change.
      l.setBlock(p,Blocks.AIR.defaultBlockState(),2);
      if(!MiningRules.place(w,p,Blocks.DIRT.defaultBlockState())){l.setBlock(p,original,3);w.state("Path replacement denied");return;}
      w.cargo.extractItem(slot(Items.DIRT),1,false);
      for(var drop:drops)Inventories.insert(w.cargo,drop,false);
      w.wear(1);breaking=null;breakTicks=0;
      // This is a path-owned replacement, not a player structure.
      WorldData.get(l).placedBlocks.remove(p.asLong());
      worked();return;
    }
    boolean playerSoil=WorldData.get(l).placedBlocks.contains(p.asLong());
    if(MiningRules.place(w,p,Blocks.DIRT_PATH.defaultBlockState())) {
      if(!playerSoil)WorldData.get(l).placedBlocks.remove(p.asLong());
      w.wear(1);worked();
    } else w.state("Path surface blocked");
  }
  private void place(Station site,BlockPos p,BlockState block,Item item) {
    if(!material(site,item)||!placementClear(p,block)||!reach(p,"Building safe bridge"))return;
    ServerLevel l=(ServerLevel)w.level();
    if(!Permissions.allowed(l,p,w.owner,Permissions.Action.PROCESS)){w.state("Protected bridge cell");return;}
    if(MiningRules.place(w,p,block)){w.cargo.extractItem(slot(item),1,false);worked();}else w.state("Bridge placement blocked");
  }
  private void stair(Station site,BlockPos p,BlockState original,BlockState desired) {
    ServerLevel level=(ServerLevel)w.level();
    var data=WorldData.get(level);
    boolean rotate=original.is(desired.getBlock());
    if(data.buildingProtected(level,p)||data.placedBlocks.contains(p.asLong())
        ||(!original.isAir()&&!PathRules.replacement(original)&&!original.is(Blocks.DIRT_PATH)
            &&!original.is(BlockTags.PLANKS)&&!rotate)) {w.state("Path stair position occupied");return;}
    Item item=desired.getBlock().asItem();
    if((!rotate&&!material(site,item))||!placementClear(p,desired)||!reach(p,"Building path stairs"))return;
    if(!original.isAir()) {
      int selected=-1;
      for(int i=0;i<w.tools.getSlots();i++) {
        var tool=w.tools.getStackInSlot(i);
        if((original.is(BlockTags.MINEABLE_WITH_SHOVEL)?Inventories.shovel(tool):Inventories.pick(tool))
            &&MiningRules.capable(tool,original)){selected=i;break;}
      }
      if(selected<0){w.state("Waiting for "+MiningRules.requiredTool(original));return;}
      w.activateTool(selected);
    }
    if(!Permissions.allowed(level,p,w.owner,Permissions.Action.CUT)
        ||!Permissions.allowed(level,p,w.owner,Permissions.Action.PROCESS)
        ||(!original.isAir()&&MiningRules.breakPermission(w,p,original)<0)){w.state("Protected path stair position");return;}
    if(rotate){
      if(MiningRules.place(w,p,desired)){
        data.placedBlocks.remove(p.asLong());data.setDirty();worked();
      } else w.state("Path stair placement blocked");
      return;
    }
    var drops=Block.getDrops(original,level,p,null,w,w.activeTool());
    if(!Inventories.fits(w.cargo,drops)){w.state("Unload path-clearing cargo");return;}
    level.setBlock(p,Blocks.AIR.defaultBlockState(),2);
    if(!MiningRules.place(w,p,desired)){level.setBlock(p,original,3);w.state("Path stair placement denied");return;}
    w.cargo.extractItem(slot(item),1,false);
    for(var drop:drops)Inventories.insert(w.cargo,drop,false);
    data.placedBlocks.remove(p.asLong());w.wear(1);worked();
  }
  public static BlockPos treeRoot(ServerLevel level,BlockPos at) {
    for(int radius=0;radius<=3;radius++)for(int x=-radius;x<=radius;x++)for(int z=-radius;z<=radius;z++) {
      if(Math.abs(x)!=radius&&Math.abs(z)!=radius)continue;
      BlockPos log=at.offset(x,0,z);if(!level.hasChunkAt(log)||!level.getBlockState(log).is(BlockTags.LOGS))continue;
      for(int y=0;y<48;y++) {BlockPos root=log.below(y);if(!level.hasChunkAt(root)||!level.getBlockState(root).is(BlockTags.LOGS))break;
        if(TreeFinder.isRoot(level,root)&&TreeFinder.inspect(level,root,null).tree()!=null)return root;}
    }
    return null;
  }
  static void requestTrees(ServerLevel level,TownPaths paths,TownPaths.Route route) {
    var rules=new PathRules(level,route.owner,route.home);
    var checked=new HashSet<BlockPos>();
    for(var step:route.steps)for(var floor:step.floors()){
      if(!level.hasChunkAt(floor))continue;
      for(int y=1;y<=3;y++){
        var p=floor.above(y);
        if(!checked.add(p) || !rules.tree(p))continue;
        var root=treeRoot(level,p);
        if(root!=null)paths.request(route,root);
      }
    }
    route.treesSurveyed=true;paths.setDirty();
  }
  private void waitForTree(TownPaths.TreeHelp help) {
    ServerLevel l=(ServerLevel)w.level();
    if(!l.hasChunkAt(help.root)){w.state("Waiting for tree area to load");return;}
    var tree=TreeFinder.inspect(l,help.root,null).tree();
    int radius=tree==null?12:Math.min(64,4+tree.logs().stream().mapToInt(p->p.getY()-help.root.getY()).max().orElse(8));
    if(w.blockPosition().distSqr(help.root)<radius*radius) {
      for(Direction d:Direction.Plane.HORIZONTAL) {
        BlockPos waiting=help.root.relative(d,radius);
        if(WorkerMovement.standingPoint(w,waiting)!=null&&w.canReach(waiting)){WorkerMovement.walk(w,waiting,"Waiting safely for Lumberjack at "+help.root.toShortString());return;}
      }
    }
    w.getNavigation().stop();w.state(help.status+" at "+help.root.toShortString());
  }
  public static boolean decoration(ItemStack s) {
    return s.getItem() instanceof BlockItem block && s.is(ItemTags.FLOWERS) && !s.is(Items.WITHER_ROSE)
        && net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block.getBlock()).getNamespace().equals("minecraft");
  }

  private boolean plantingSite(ServerLevel level,PathRules rules,TownPaths paths,BlockPos at) {
    if(paths.routes.values().stream().anyMatch(r -> r.posts.containsValue(at))) return false;
    if(!level.hasChunkAt(at) || !level.isEmptyBlock(at) || paths.reserved(at) || !rules.outsideAreas(at)
        || !rules.permit(at) || !PathRules.soil(level.getBlockState(at.below()))
        || !Permissions.allowed(level,at,w.owner,Permissions.Action.PROCESS))return false;
    for(var near:BlockPos.betweenClosed(at.offset(-1,0,-1),at.offset(1,2,1)))
      if(level.getBlockEntity(near)!=null || level.getBlockState(near).getBlock() instanceof DoorBlock)return false;
    return true;
  }

  // Each distinct plantable variety has one chance, regardless of stack size or slot order.
  private int flowerSlot(ServerLevel level,PathRules rules,BlockPos at) {
    var seen=new HashSet<Item>();
    int selected=-1, choices=0;
    for(int i=0;i<w.cargo.getSlots();i++){
      var stack=w.cargo.getStackInSlot(i);
      if(!decoration(stack) || !seen.add(stack.getItem()))continue;
      var state=FlowerPlanting.at(stack,level,at);
      if(state.isAir() || state.getBlock() instanceof DoublePlantBlock && (!level.isEmptyBlock(at.above())
          || !rules.permit(at.above()) || !Permissions.allowed(level,at.above(),w.owner,Permissions.Action.PROCESS)))continue;
      if(w.getRandom().nextInt(++choices)==0)selected=i;
    }
    return selected;
  }

  private boolean carryingFlowers() {
    for(int i=0;i<w.cargo.getSlots();i++)if(decoration(w.cargo.getStackInSlot(i)))return true;
    return false;
  }

  private boolean plantBesideRow(Station site,TownPaths.Step row,PathRules rules,TownPaths paths) {
    if(!site.landscapeFlowers || row.bridge || row.stair!=null || !carryingFlowers())return false;
    boolean left=w.getRandom().nextBoolean();
    for(int lane:left?new int[]{-1,row.width}:new int[]{row.width,-1}){
      var at=row.feet.relative(row.side,lane);
      if(!w.inReach(at) || !plantingSite(rules.level,rules,paths,at))continue;
      int slot=flowerSlot(rules.level,rules,at);
      if(slot>=0 && plant(rules.level,paths,at,slot))return true;
    }
    return false;
  }

  private boolean collectFlowers(Station site,ServerLevel level,boolean inPassing) {
    for(var chest:site.chests){
      if(inPassing && !w.inReach(chest))continue;
      if(ConstructionSupply.reserved(level,chest))continue;
      var stock=Storage.handler(level,chest,site);
      if(stock==null)continue;
      var varieties=new LinkedHashMap<Item,Integer>();
      for(int i=0;i<stock.getSlots();i++){
        var stack=stock.getStackInSlot(i);
        if(decoration(stack) && Storage.accepts(w.cargo,stack))varieties.putIfAbsent(stack.getItem(),i);
      }
      if(varieties.isEmpty() || !inPassing && !w.canReach(chest))continue;
      if(inPassing || w.travelTo(chest,"Collecting supplies","Collecting supplies")){
        var slots=new ArrayList<>(varieties.values());
        for(int i=slots.size()-1;i>0;i--)Collections.swap(slots,i,w.getRandom().nextInt(i+1));
        for(int slot:slots)BuildingProject.move(stock,slot,w.cargo,4);
      }
      return true;
    }
    return false;
  }

  private boolean decorate(Station site) {
    if(!site.landscapeFlowers){decorationTarget=null;foraging.cancel();return false;}
    var level=(ServerLevel)w.level();
    var paths=TownPaths.get(level);
    var border=paths.flowerBorders(w.homeId);
    long now=level.getGameTime();
    if(decorationTarget==null && now<nextDecoration)return false;
    if(!carryingFlowers()){
      if(now>=nextStockCheck){
        if(collectFlowers(site,level,false))return true;
        nextStockCheck=now+40;
      }
      return foraging.tick(w);
    }
    foraging.cancel();
    if(border.isEmpty()){decorationTarget=null;return false;}
    var rules=new PathRules(level,w.owner,w.homeId);
    if(decorationTarget!=null && (!border.contains(decorationTarget) || !plantingSite(level,rules,paths,decorationTarget)
        || w.travelStalled(decorationTarget) && !w.pathDeferred && !w.inReach(decorationTarget)))decorationTarget=null;
    for(int tries=0;decorationTarget==null && tries<Math.min(16,border.size());tries++){
      var at=border.get(Math.floorMod(flowerCursor++,border.size()));
      if(plantingSite(level,rules,paths,at) && flowerSlot(level,rules,at)>=0)decorationTarget=at;
    }
    if(decorationTarget==null){nextDecoration=now+40;return false;}
    var at=decorationTarget;
    if(!reach(at,"Planting flowers beside the path"))return true;
    decorationTarget=null;nextDecoration=now+40;
    int slot=flowerSlot(level,rules,at);
    return slot>=0 && plant(level,paths,at,slot);
  }

  private boolean plant(ServerLevel level,TownPaths paths,BlockPos at,int slot) {
    var state=FlowerPlanting.at(w.cargo.getStackInSlot(slot),level,at);
    if(state.isAir())return false;
    if(!MiningRules.place(w,at,state))return false;
    if(state.getBlock() instanceof DoublePlantBlock && !MiningRules.place(w,at.above(),state.setValue(
        DoublePlantBlock.HALF,net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER))){
      level.setBlock(at,Blocks.AIR.defaultBlockState(),3);
      WorldData.get(level).placedBlocks.remove(at.asLong());SourceReserves.get(level).setPlacedPlant(at.asLong(), false);
      return false;
    }
    w.cargo.extractItem(slot,1,false);paths.decorations.put(at.asLong(),w.owner);
    if(state.getBlock() instanceof DoublePlantBlock)paths.decorations.put(at.above().asLong(),w.owner);
    paths.setDirty();w.getLookControl().setLookAt(Vec3.atCenterOf(at));worked();return true;
  }
}
