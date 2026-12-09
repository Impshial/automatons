package dev.automatons;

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
  private UUID routeId;
  private long nextAction,nextDecoration;
  private BlockPos breaking, decorationTarget;
  private BlockPos occupiedCell;
  private BlockPos recheckedStep;
  private long occupiedSince;
  private int breakTicks;
  private int lookUntil = -1;
  private record Approach(TownPaths.Step step, BlockPos target, BlockState state, String activity) {}
  private Approach approach;
  public Landscaping(Lumberton w){this.w=w;}
  public CompoundTag save(){var n=new CompoundTag();if(routeId!=null)n.putUUID("Route",routeId);if(breaking!=null)n.putLong("Breaking",breaking.asLong());n.putInt("Progress",breakTicks);if(decorationTarget!=null)n.putLong("Decoration",decorationTarget.asLong());return n;}
  public void load(CompoundTag n){routeId=n.hasUUID("Route")?n.getUUID("Route"):null;breaking=n.contains("Breaking")?BlockPos.of(n.getLong("Breaking")):null;breakTicks=n.getInt("Progress");decorationTarget=n.contains("Decoration")?BlockPos.of(n.getLong("Decoration")):null;}
  public Map<Item,Integer> supplies(){return Map.of(Items.DIRT,64,Items.OAK_PLANKS,64,Items.OAK_FENCE,32,Items.COBBLESTONE_STAIRS,32,Items.OAK_STAIRS,32);}
  public boolean needsShovel(){for(int i=0;i<w.tools.getSlots();i++)if(Inventories.shovel(w.tools.getStackInSlot(i)))return false;return true;}
  public boolean needsPick(){for(int i=0;i<w.tools.getSlots();i++)if(Inventories.pick(w.tools.getStackInSlot(i)))return false;return true;}
  public void tick(Station site) {
    ServerLevel level=(ServerLevel)w.level();TownPaths paths=TownPaths.get(level);
    paths.maintain(level);
    TownPaths.Route route=routeId==null?null:paths.routes.get(routeId);
    if(route==null || !canClaim(route,level.getGameTime()))
      route=paths.routes.values().stream().filter(r->canClaim(r,level.getGameTime())).findFirst().orElse(null);
    if(route==null) {
      approach=null;
      String planning=PathNetworkPlanning.tick(w);
      if(!planning.isEmpty()){w.state(planning);return;}
      if(decorate(site))return;
      if(WorkSupplies.deposit(w,site,keep()))return;
      if (w.patientBed.idle()) return;
      w.running.idle("Paths maintained — waiting at Landscaper's Shack");return;
    }
    if(!route.id.equals(routeId))recheckedStep=null;
    routeId=route.id;route.worker=w.getUUID();route.lease=level.getGameTime()+100;
    if(level.getGameTime()<nextAction)return;
    if(needsShovel()){if(!WorkSupplies.equipment(w,site,Inventories::shovel))w.state("Waiting for a usable shovel");return;}
    if(needsPick()){if(!WorkSupplies.equipment(w,site,Inventories::pick))w.state("Waiting for a usable pickaxe");return;}
    if(WorkSupplies.full(w)&&WorkSupplies.deposit(w,site,keep()))return;
    for(var help:paths.trees.values())if(help.route.equals(route.id)) {waitForTree(help);return;}
    if(route.cursor>=route.steps.size()) {
      if(recoverOldStair(site,paths,route))return;
      // Register only after the entire connection and all bridge railings really exist.
      for(var s:route.steps) {
        if(!level.hasChunkAt(s.feet)){w.state("Route area unloaded");return;}
        if(!PathRules.usable(level,s)){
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
    if(approach!=null && approach.step()==route.steps.get(route.cursor)
        && level.hasChunkAt(approach.target()) && level.getBlockState(approach.target()).equals(approach.state())
        && !w.inReach(approach.target()) && !w.travelStalled(approach.target())) {
      reach(approach.target(),approach.activity());
      return;
    }
    approach=null;
    var rules=new PathRules(level,w.owner,w.homeId);
    // A shared stretch can already be paved. Advance several finished rows without a work cooldown.
    for(int checked=0; checked<8 && route.cursor<route.steps.size(); checked++) {
      if(!buildRow(site,paths,route,rules))return;
      route.cursor++;
      paths.setDirty();
    }
  }

  private boolean canClaim(TownPaths.Route route,long now) {
    return !route.designated && !route.complete && route.blockedAt==null
        && Objects.equals(route.owner,w.owner) && Objects.equals(route.home,w.homeId)
        && (route.worker==null || route.worker.equals(w.getUUID()) || route.lease<now);
  }

  private boolean buildRow(Station site,TownPaths paths,TownPaths.Route route,PathRules rules) {
    var level=rules.level;
    var step=route.steps.get(route.cursor);
    if(!rules.step(step,null)){
      if(step.floors().stream().allMatch(level::hasChunkAt)){
        PathNetworkPlanning.blocked(w,route,step.feet);breaking=null;breakTicks=0;
      } else w.state("Route area unloaded");
      return false;
    }
    for(BlockPos floor:step.floors()) for(int y=1;y<=3;y++) {
      BlockPos p=floor.above(y);BlockState s=level.getBlockState(p);
      if(step.bridge&&y==1&&s.is(Blocks.OAK_FENCE))continue;
      if(s.isAir())continue;
      if(rules.tree(p)) {
        BlockPos root=treeRoot(level,p);
        if(root!=null){waitForTree(paths.request(route,root));return false;}
        if(s.is(BlockTags.LOGS)){w.state("Waiting for Lumberton — tree cannot be safely identified");return false;}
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
      } else if(!current.is(Blocks.DIRT_PATH)&&!WorldData.get(level).buildingProtected(level,floor)
          && !WorldData.get(level).placedBlocks.contains(floor.asLong())&&PathRules.replacement(current)) {
        surface(site,floor,current);return false;
      }
    }
    if(step.bridge) for(BlockPos rail:List.of(step.feet.relative(step.side,-1),step.feet.relative(step.side,2))) {
      if(!level.getBlockState(rail).is(Blocks.OAK_FENCE)){place(site,rail,Blocks.OAK_FENCE.defaultBlockState(),Items.OAK_FENCE);return false;}
    }
    return true;
  }
  private Map<Item,Integer> keep(){var m=new HashMap<>(supplies());m.put(Luminall.BOTTLE.get(),1);for(int i=0;i<w.cargo.getSlots();i++){var s=w.cargo.getStackInSlot(i);if(decoration(s))m.put(s.getItem(),16);}return m;}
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
    if(route!=null&&route.cursor<route.steps.size()&&!route.complete&&route.blockedAt==null&&w.level().hasChunkAt(p)){
      if(!w.pathDeferred&&w.travelStalled(p)){
        PathNetworkPlanning.blocked(w,route,p);breaking=null;breakTicks=0;
        approach=null;
      } else if(approach==null) approach=new Approach(route.steps.get(route.cursor),p,w.level().getBlockState(p),action);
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
      if(route!=null && route.cursor<route.steps.size())PathNetworkPlanning.blocked(w,route,pos);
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
    if(MiningRules.place(w,p,Blocks.DIRT_PATH.defaultBlockState())) {
      WorldData.get(l).placedBlocks.remove(p.asLong());w.wear(1);worked();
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
  private void waitForTree(TownPaths.TreeHelp help) {
    ServerLevel l=(ServerLevel)w.level();
    if(!l.hasChunkAt(help.root)){w.state("Waiting for tree area to load");return;}
    var tree=TreeFinder.inspect(l,help.root,null).tree();
    int radius=tree==null?12:Math.min(64,4+tree.logs().stream().mapToInt(p->p.getY()-help.root.getY()).max().orElse(8));
    if(w.blockPosition().distSqr(help.root)<radius*radius) {
      for(Direction d:Direction.Plane.HORIZONTAL) {
        BlockPos waiting=help.root.relative(d,radius);
        if(WorkerMovement.standingPoint(w,waiting)!=null&&w.canReach(waiting)){WorkerMovement.walk(w,waiting,"Waiting safely for Lumberton at "+help.root.toShortString());return;}
      }
    }
    w.getNavigation().stop();w.state(help.status+" at "+help.root.toShortString());
  }
  public static boolean decoration(ItemStack s) {
    if(!(s.getItem() instanceof BlockItem block)||!net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block.getBlock()).getNamespace().equals("minecraft"))return false;
    return block.getBlock() instanceof LeavesBlock||s.is(ItemTags.FLOWERS)&&!s.is(Items.WITHER_ROSE);
  }
  private boolean decorate(Station site) {
    ServerLevel l=(ServerLevel)w.level();if(l.getGameTime()<nextDecoration)return false;nextDecoration=l.getGameTime()+40;
    if(!site.landscapeFlowers&&!site.landscapeShrubs){decorationTarget=null;return false;}
    PathRules rules=new PathRules(l,w.owner,w.homeId);TownPaths paths=TownPaths.get(l);
    for(int tries=0;tries<16;tries++) {
      BlockPos at=decorationTarget!=null?decorationTarget:w.blockPosition().offset(w.getRandom().nextInt(17)-8,0,w.getRandom().nextInt(17)-8);
      decorationTarget=null;
      if(!l.hasChunkAt(at))continue;
      at=l.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,at);
      if(!l.isEmptyBlock(at)||!rules.outsideAreas(at)||paths.reserved(at)||!PathRules.soil(l.getBlockState(at.below()))
          || !Permissions.allowed(l,at,w.owner,Permissions.Action.PROCESS))continue;
      boolean clear=true;
      for(BlockPos near:BlockPos.betweenClosed(at.offset(-1,0,-1),at.offset(1,2,1)))
        if(paths.reserved(near)||l.getBlockEntity(near)!=null||l.getBlockState(near).getBlock() instanceof DoorBlock)clear=false;
      if(!clear)continue;
      for(int slot=0;slot<w.cargo.getSlots();slot++) {
        ItemStack stack=w.cargo.getStackInSlot(slot);if(!decoration(stack))continue;
        Block block=((BlockItem)stack.getItem()).getBlock();boolean shrub=block instanceof LeavesBlock;
        if(shrub?!site.landscapeShrubs:!site.landscapeFlowers)continue;
        BlockState state=shrub?block.defaultBlockState().setValue(LeavesBlock.PERSISTENT,true):FlowerPlanting.at(stack,l,at);
        if(state.isAir()||!state.canSurvive(l,at)||block instanceof DoublePlantBlock&&!l.isEmptyBlock(at.above()))continue;
        decorationTarget=at;
        if(!reach(at,"Decorating settlement"))return true;
        decorationTarget=null;
        if(!MiningRules.place(w,at,state))return false;
        if(block instanceof DoublePlantBlock&&!MiningRules.place(w,at.above(),state.setValue(DoublePlantBlock.HALF,net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER))) {l.setBlock(at,Blocks.AIR.defaultBlockState(),3);WorldData.get(l).placedBlocks.remove(at.asLong());WorldData.get(l).placedPlants.remove(at.asLong());return false;}
        w.cargo.extractItem(slot,1,false);paths.decorations.put(at.asLong(),w.owner);
        if(block instanceof DoublePlantBlock)paths.decorations.put(at.above().asLong(),w.owner);
        paths.setDirty();worked();return true;
      }
    }
    for(BlockPos chest:site.chests) {
      var stock=Storage.handler(l,chest,site);if(stock==null)continue;
      for(int i=0;i<stock.getSlots();i++) {var s=stock.getStackInSlot(i);
        if(decoration(s)&&(((BlockItem)s.getItem()).getBlock() instanceof LeavesBlock?site.landscapeShrubs:site.landscapeFlowers)&&w.mining.carried(s.getItem())<16)return WorkSupplies.take(w,site,s.getItem(),16);}
    }
    return false;
  }
}
