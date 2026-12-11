package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;

/** Missing recorded blocks only. Existing replacements and inventory contents are never removed. */
public final class RepairRequests extends SavedData {
  static final class Request {
    UUID id,owner,home,worker;String site,status="Waiting for a Builder";
    boolean route,dismissed;long lease,nextAction;
    final Map<BlockPos,BlockState> missing=new LinkedHashMap<>();
  }
  final Map<UUID,Request> requests=new LinkedHashMap<>();
  private final Map<UUID,Integer> scanCursors=new HashMap<>();
  private long nextReconcile;
  public static RepairRequests get(ServerLevel level) {
    return level.getDataStorage().computeIfAbsent(RepairRequests::load,RepairRequests::new,"automatons_repairs");
  }
  void forget(UUID id) {
    requests.remove(id);
    scanCursors.remove(id);
    setDirty();
  }
  void report(ServerLevel level,UUID id,UUID owner,UUID home,String site,boolean route,BlockPos pos,BlockState expected) {
    if(owner==null||home==null||expected.isAir()||!level.hasChunkAt(pos)||!level.getBlockState(pos).isAir())return;
    var r=requests.computeIfAbsent(id,key->{var n=new Request();n.id=id;n.owner=owner;n.home=home;n.site=site;n.route=route;return n;});
    if(r.missing.putIfAbsent(pos.immutable(),expected)==null)setDirty();
  }
  public static void observe(Lumberton w) {
    if(w.owner==null||w.homeId==null||(w.tickCount+w.getId())%40!=0)return;
    ServerLevel level=(ServerLevel)w.level();var data=get(level);
    for(var p:WorldData.get(level).buildings.values()) {
      if(!p.approved||!p.ready||p.purpose==WorksitePurpose.BRIDGE||!Objects.equals(p.owner,w.owner)||!Objects.equals(p.home,w.homeId)
          ||!p.bounds(level).inflate(8).contains(w.position()))continue;
      var t=p.template(level);if(t.cells.isEmpty())continue;
      int cursor=data.scanCursors.getOrDefault(p.id,0);
      for(int i=0;i<16;i++) {
        data.checkCell(level,p,t,t.cells.get((cursor+i)%t.cells.size()));
      }
      data.scanCursors.put(p.id,(cursor+16)%t.cells.size());
    }
    for(var route:TownPaths.get(level).routes.values()) {
      if(route.designated)continue; // Legacy designated bridge records are retired with their project.
      if(!Objects.equals(route.owner,w.owner)||!Objects.equals(route.home,w.homeId)
          ||!route.complete&&!route.issue.equals("Repairing damaged route"))continue;
      for(var step:route.steps) {
        if(step.feet.distSqr(w.blockPosition())>64)continue;
        for(var floor:step.floors()) {
          var expected=step.stair!=null&&step.walking().contains(floor.above())?step.stair:
              (step.bridge?Blocks.OAK_PLANKS:Blocks.DIRT_PATH).defaultBlockState();
          data.report(level,route.id,route.owner,route.home,"Town path",true,floor,expected);
        }
        if(step.bridge)for(var rail:List.of(step.feet.relative(step.side,-1),step.feet.relative(step.side,2)))
          data.report(level,route.id,route.owner,route.home,"Town bridge",true,rail,Blocks.OAK_FENCE.defaultBlockState());
      }
    }
  }
  static ItemStack cost(BlockState state) {
    return state.is(Blocks.DIRT_PATH)?new ItemStack(Items.DIRT):BuildingTemplate.cost(state);
  }
  private void checkCell(ServerLevel level,BuildingProject p,BuildingTemplate t,BuildingTemplate.Cell cell) {
    var pos=t.world(p.anchor,p.front,cell.local());
    if(pos.equals(p.anchor)||cell.state().isAir()||t.terrain.containsKey(cell.local())
        ||p.movingEquipment(level,pos)||!p.completed.contains(pos.asLong()))return;
    report(level,p.id,p.owner,p.home,p.purpose.label,false,pos,cell.state().rotate(t.rotationFor(p.front)));
  }
  void checkBuilding(ServerLevel level,BuildingProject p) {
    if(!p.approved||!p.ready||p.purpose==WorksitePurpose.BRIDGE)return;
    var t=p.template(level);
    for(var cell:t.cells)checkCell(level,p,t,cell);
  }
  private boolean reconcile(ServerLevel level,Request r) {
    if(r.route?!TownPaths.get(level).routes.containsKey(r.id):WorldData.get(level).buildings.values().stream()
        .noneMatch(p->p.id.equals(r.id)&&p.approved&&p.purpose!=WorksitePurpose.BRIDGE&&Objects.equals(p.owner,r.owner)&&Objects.equals(p.home,r.home)))return true;
    boolean changed=r.missing.entrySet().removeIf(e->level.hasChunkAt(e.getKey())
        &&!level.getBlockState(e.getKey()).isAir());
    if(changed)setDirty();
    if(!r.missing.isEmpty())return false;
    if(r.route||TownPaths.get(level).routes.containsKey(r.id)) {
      var route=TownPaths.get(level).routes.get(r.id);
      if(route!=null&&route.steps.stream().allMatch(s->PathRules.built(level,s))) {
        route.complete=true;route.worker=null;route.issue="";
        TownPaths.get(level).index();TownPaths.get(level).setDirty();
      }
    }
    return true;
  }
  public Map<Item,Integer> supplies(Lumberton w) {
    Map<Item,Integer> items=new LinkedHashMap<>();
    for(var r:requests.values())if(!r.dismissed&&w.getUUID().equals(r.worker))
      for(var block:r.missing.values()) {
        if (BuildingTemplate.extraCost(block) != null) items.merge(BuildingTemplate.extraCost(block),1,Integer::sum);
        var cost=cost(block);if(!cost.isEmpty())items.merge(cost.getItem(),cost.getCount(),Integer::sum);
      }
    items.replaceAll((item,count)->Math.min(item.getMaxStackSize(),count));return items;
  }
  public boolean bridgeAccess(Lumberton w,BlockPos pos) {
    var paths=TownPaths.get((ServerLevel)w.level());
    for(var r:requests.values())if(!r.dismissed&&w.getUUID().equals(r.worker)) {
      var route=paths.routes.get(r.id);
      if(route!=null&&route.steps.stream().anyMatch(s->s.walking().stream().anyMatch(p->p.getX()==pos.getX()&&p.getZ()==pos.getZ()&&Math.abs(p.getY()-pos.getY())<=1)))return true;
    }
    return false;
  }
  public boolean tick(Lumberton w,Station supply) {
    ServerLevel level=(ServerLevel)w.level();long now=level.getGameTime();
    if(now>=nextReconcile){nextReconcile=now+20;if(requests.values().removeIf(r->reconcile(level,r)))setDirty();}
    Request selected=requests.values().stream().filter(r->!r.dismissed&&!r.missing.isEmpty()&&Objects.equals(r.owner,w.owner)&&Objects.equals(r.home,w.homeId))
        .filter(r->r.worker==null||r.worker.equals(w.getUUID())||r.lease<now)
        .filter(r->{var route=r.route?TownPaths.get(level).routes.get(r.id):null;return route==null||route.worker==null||route.worker.equals(w.getUUID())||route.lease<now;})
        .min(Comparator.<Request>comparingInt(r->w.getUUID().equals(r.worker)?0:1)
            .thenComparingDouble(r->r.missing.keySet().stream().mapToDouble(p->p.distSqr(w.blockPosition())).min().orElse(Double.MAX_VALUE))).orElse(null);
    if(selected==null)return false;
    var r=selected;
    if(!w.getUUID().equals(r.worker)){w.building.release();r.worker=w.getUUID();setDirty();}
    r.lease=now+100;
    if(r.route) {
      var route=TownPaths.get(level).routes.get(r.id);
      if(route==null){requests.remove(r.id);setDirty();return false;}
      route.worker=w.getUUID();route.lease=r.lease;route.complete=false;route.issue="Repairing damaged route";
    }
    if(now<r.nextAction)return true;
    var cell=r.missing.entrySet().iterator().next();var pos=cell.getKey();var state=cell.getValue();
    if (state.getBlock() instanceof BedBlock && state.getValue(BedBlock.PART)==net.minecraft.world.level.block.state.properties.BedPart.HEAD) {
      var foot=pos.relative(state.getValue(BedBlock.FACING).getOpposite());
      if (r.missing.containsKey(foot)) { pos=foot; state=r.missing.get(foot); }
    }
    if(!level.hasChunkAt(pos)){status(w,r,"Repair area unloaded");return true;}
    // Restoring a recorded missing block is placement, not destructive work. PROCESS rejects
    // the very building cells we repair. Claim mods still veto MiningRules.place below.
    if(WorldData.get(level).protectedAt(pos)) {
      status(w,r,"Repair blocked by protected chunk");return true;
    }
    if(!WorkSupplies.tool(w,supply)){status(w,r,"Waiting for a Hammer");return true;}
    var cost=cost(state);
    if(!cost.isEmpty()&&w.mining.carried(cost.getItem())<cost.getCount()) {
      if(!WorkSupplies.take(w,supply,cost.getItem(),supplies(w).getOrDefault(cost.getItem(),cost.getCount())))
        status(w,r,"Waiting for "+cost.getHoverName().getString());
      else r.status=w.status();
      return true;
    }
    if(!w.travelTo(pos,"Walking to repair","Repairing "+state.getBlock().getName().getString())) {r.status=w.status();return true;}
    // Recheck after travel and immediately before the cancellable placement event.
    if(!level.getBlockState(pos).isAir())return true;
    net.minecraftforge.items.ItemStackHandler after=null;
    if (state.is(Blocks.WATER_CAULDRON)) {
      int bucket=Infirmary.slot(w.cargo,s -> s.is(Items.WATER_BUCKET));
      if (bucket<0) { WorkSupplies.take(w,supply,Items.WATER_BUCKET,1); return true; }
      after=LuminaService.exchanged(w.cargo,bucket,new ItemStack(Items.BUCKET));
      if (after==null) {status(w,r,"Needs space for empty bucket");return true;}
    }
    Item extra = BuildingTemplate.extraCost(state);
    if (extra != null && extra != Items.WATER_BUCKET && w.mining.carried(extra) < 1) {
      WorkSupplies.take(w,supply,extra,1); return true;
    }
    if(!MiningRules.place(w,pos,state)){status(w,r,"Repair placement blocked");return true;}
    if (extra != null && extra != Items.WATER_BUCKET) BuildingProject.consume(w,extra,1);
    if(after!=null) w.cargo.deserializeNBT(after.serializeNBT());
    if(!cost.isEmpty())for(int i=0,left=cost.getCount();i<w.cargo.getSlots()&&left>0;i++)
      if(w.cargo.getStackInSlot(i).is(cost.getItem()))left-=w.cargo.extractItem(i,left,false).getCount();
    w.wear(1);r.missing.remove(pos);r.nextAction=now+w.speed.duration(20);setDirty();return true;
  }
  private void status(Lumberton w,Request r,String status){r.status=status;w.state(status);}
  public void append(ServerLevel level,Lumberton w,ListTag rows) {
    for(var r:requests.values()) {
      if(r.dismissed||!Objects.equals(r.owner,w.owner)||!Objects.equals(r.home,w.homeId)||r.missing.isEmpty())continue;
      var n=new CompoundTag();n.putUUID("Id",r.id);n.putInt("Remaining",r.missing.size());n.putString("Output","Repair");
      n.putString("Recipient",r.site);n.putString("Next",r.status);n.putBoolean("SelectedWorker",w.getUUID().equals(r.worker));
      n.putBoolean("PersonalRequest", w.getUUID().equals(r.worker));
      n.putString("Assigned",r.worker!=null&&level.getEntity(r.worker) instanceof Lumberton builder?builder.getName().getString():"Unassigned Builder");
      var details=new ListTag();
      for(var cell:r.missing.entrySet()) {
        if(details.size()>=128){details.add(StringTag.valueOf("Additional missing blocks: "+(r.missing.size()-128)));break;}
        var cost=cost(cell.getValue());
        details.add(StringTag.valueOf(cell.getKey().toShortString()+": "+cell.getValue().getBlock().getName().getString()
            +(cost.isEmpty()?" (existing support)":" — "+cost.getCount()+" × "+cost.getHoverName().getString())));
      }
      n.put("Details",details);rows.add(n);
    }
  }
  public boolean dismiss(UUID owner,UUID id) {
    var r=requests.get(id);if(r==null||!Objects.equals(owner,r.owner))return false;
    r.dismissed=true;r.worker=null;setDirty();return true;
  }
  @Override public CompoundTag save(CompoundTag n) {
    var list=new ListTag();for(var r:requests.values()) {
      var v=new CompoundTag();v.putUUID("Id",r.id);v.putUUID("Owner",r.owner);v.putUUID("Home",r.home);
      if(r.worker!=null)v.putUUID("Worker",r.worker);v.putString("Site",r.site);v.putString("Status",r.status);
      v.putBoolean("Route",r.route);v.putBoolean("Dismissed",r.dismissed);
      var blocks=new ListTag();r.missing.forEach((p,s)->{var b=new CompoundTag();b.putLong("Pos",p.asLong());b.put("State",NbtUtils.writeBlockState(s));blocks.add(b);});
      v.put("Blocks",blocks);list.add(v);
    }n.put("Requests",list);return n;
  }
  public static RepairRequests load(CompoundTag n) {
    var data=new RepairRequests();for(var tag:n.getList("Requests",10)) {
      var v=(CompoundTag)tag;var r=new Request();r.id=v.getUUID("Id");r.owner=v.getUUID("Owner");r.home=v.getUUID("Home");
      r.worker=v.hasUUID("Worker")?v.getUUID("Worker"):null;r.site=v.getString("Site");r.status=v.getString("Status");
      r.route=v.getBoolean("Route");r.dismissed=v.getBoolean("Dismissed");
      for(var entry:v.getList("Blocks",10)){var b=(CompoundTag)entry;r.missing.put(BlockPos.of(b.getLong("Pos")),NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(),b.getCompound("State")));}
      data.requests.put(r.id,r);
    }return data;
  }
}
