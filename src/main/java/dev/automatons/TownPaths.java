package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;

/** Per-dimension construction journal. Accepted footprints outlive individual workers. */
public final class TownPaths extends SavedData {
  public static final class Step {
    public final BlockPos feet;
    public final Direction side;
    public final boolean bridge;
    public net.minecraft.world.level.block.state.BlockState stair;
    public int width=2;
    private final Set<Direction> turns=EnumSet.noneOf(Direction.class);
    public net.minecraft.world.level.block.state.BlockState deck=net.minecraft.world.level.block.Blocks.OAK_PLANKS.defaultBlockState();
    public Step(BlockPos p, Direction side, boolean bridge) { this.feet = p.immutable(); this.side = side; this.bridge = bridge; }
    public List<BlockPos> walking() {
      var lanes=java.util.stream.IntStream.range(0,width).mapToObj(i->feet.relative(side,i)).toList();
      if(turns.isEmpty())return lanes;
      var result=new ArrayList<>(lanes);
      for(var turn:turns)for(var lane:lanes)result.add(lane.relative(turn));
      return result;
    }
    // Fill the 2x2 landing where the second walking lane changes sides at a flat turn.
    static List<Step> withTurns(List<Step> rows) {
      var result=new ArrayList<>(rows);
      for(int i=1;i<result.size();i++){
        var a=result.get(i-1);var b=result.get(i);
        if(a.bridge || b.bridge || a.stair!=null || b.stair!=null || a.feet.getY()!=b.feet.getY()
            || a.side.getAxis()==b.side.getAxis() || a.feet.distManhattan(b.feet)>1)continue;
        boolean pivotAtA=a.feet.equals(b.feet) || a.feet.get(a.side.getAxis())!=b.feet.get(a.side.getAxis());
        var pivot=pivotAtA?a:b;
        var turn=pivotAtA?b.side:a.side;
        if(pivot.turns.contains(turn))continue;
        var copy=new Step(pivot.feet,pivot.side,false);
        copy.width=pivot.width;copy.deck=pivot.deck;copy.turns.addAll(pivot.turns);copy.turns.add(turn);
        result.set(pivotAtA?i-1:i,copy);
      }
      return result;
    }
    public List<BlockPos> floors() {
      return bridge ? java.util.stream.IntStream.range(-1,width+1).mapToObj(i->feet.relative(side,i).below()).toList()
          : walking().stream().map(BlockPos::below).toList();
    }
    CompoundTag save() { var n = new CompoundTag(); n.putLong("Feet", feet.asLong()); n.putInt("Side", side.get3DDataValue()); n.putBoolean("Bridge", bridge);n.putInt("Width",width);if(!turns.isEmpty())n.putIntArray("Turns",turns.stream().mapToInt(Direction::get3DDataValue).toArray());n.put("Deck",NbtUtils.writeBlockState(deck)); if(stair!=null)n.put("Stair",NbtUtils.writeBlockState(stair)); return n; }
    static Step load(CompoundTag n) { var s=new Step(BlockPos.of(n.getLong("Feet")), Direction.from3DDataValue(n.getInt("Side")), n.getBoolean("Bridge"));s.width=n.contains("Width")?Math.max(2,Math.min(5,n.getInt("Width"))):2;for(int d:n.getIntArray("Turns")){var t=Direction.from3DDataValue(d);if(t.getAxis().isHorizontal() && t.getAxis()!=s.side.getAxis())s.turns.add(t);}if(n.contains("Deck"))s.deck=NbtUtils.readBlockState(net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup(),n.getCompound("Deck")); if(n.contains("Stair"))s.stair=NbtUtils.readBlockState(net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup(),n.getCompound("Stair")); return s; }
  }
  public static final class Route {
    public UUID id = UUID.randomUUID(), owner, home, building, worker;
    public final List<Step> steps = new ArrayList<>();
    final Map<Integer,BlockPos> posts = new TreeMap<>();
    public boolean complete;
    public boolean designated;
    boolean rearEntrance;
    UUID entranceId() { return rearEntrance ? hallRearId(building) : building; }
    boolean reviewOldWidth;
    int reviewFrom;
    public boolean draft, treesSurveyed, needsRegrade;
    public long lease;
    // Row claims are short-lived. The saved cursor and the physical road survive unloading.
    record RowClaim(UUID worker,long until) {}
    final Map<Integer,RowClaim> helpers=new HashMap<>();
    int helperEnd=Integer.MAX_VALUE;
    public String issue = "";
    public int cursor;
    public BlockPos blockedAt;
    public long retryAt;
    public final Map<BlockPos,BlockState> retiredStairs = new LinkedHashMap<>();
    boolean awaitingRepair() { return !complete && issue.equals("Repairing damaged route"); }
    public CompoundTag save() {
      var n = new CompoundTag(); n.putUUID("Id", id); n.putUUID("Owner", owner); n.putUUID("Home", home); n.putUUID("Building", building);
      if (worker != null) n.putUUID("Worker", worker);
      n.putBoolean("Complete", complete); n.putInt("Cursor", cursor); n.putString("Issue", issue);
      n.putBoolean("Designated",designated);
      if(rearEntrance)n.putBoolean("RearEntrance",true);
      n.putBoolean("WidthChecked",!reviewOldWidth);
      var lights = new ListTag();
      posts.forEach((row,pos) -> {
        var light = new CompoundTag();
        light.putInt("Row",row); light.putLong("Base",pos.asLong()); lights.add(light);
      });
      n.put("PathLights",lights);
      n.putBoolean("Draft",draft); n.putBoolean("TreesSurveyed",treesSurveyed);
      if(blockedAt!=null){n.putLong("BlockedAt",blockedAt.asLong());n.putLong("RetryAt",retryAt);}
      if(!retiredStairs.isEmpty()){
        var repairs=new ListTag();
        retiredStairs.forEach((p,state)->{
          var cell=new CompoundTag();cell.putLong("Pos",p.asLong());cell.put("Stair",NbtUtils.writeBlockState(state));repairs.add(cell);
        });
        n.put("RetiredStairs",repairs);
      }
      ListTag list = new ListTag(); for (Step s : steps) list.add(s.save()); n.put("Steps", list); return n;
    }
    static Route load(CompoundTag n) {
      Route r = new Route(); r.id=n.getUUID("Id"); r.owner=n.getUUID("Owner"); r.home=n.getUUID("Home"); r.building=n.getUUID("Building");
      r.worker=n.hasUUID("Worker")?n.getUUID("Worker"):null; r.complete=n.getBoolean("Complete"); r.cursor=n.getInt("Cursor"); r.issue=n.getString("Issue");
      r.designated=n.getBoolean("Designated");
      r.rearEntrance=n.getBoolean("RearEntrance");
      r.reviewOldWidth=r.complete && !r.designated && !n.getBoolean("WidthChecked");
      r.draft=n.getBoolean("Draft"); r.treesSurveyed=n.getBoolean("TreesSurveyed");
      if(n.contains("BlockedAt")){r.blockedAt=BlockPos.of(n.getLong("BlockedAt"));r.retryAt=n.getLong("RetryAt");}
      for (Tag tag : n.getList("Steps", 10)) r.steps.add(Step.load((CompoundTag)tag));
      for(Tag tag:n.getList("PathLights",10)) {
        var light=(CompoundTag)tag;
        int row=light.getInt("Row");
        if(row>=0 && row<r.steps.size()) r.posts.put(row,BlockPos.of(light.getLong("Base")));
      }
      for(Tag tag:n.getList("RetiredStairs",10)){
        var cell=(CompoundTag)tag;
        var stair=NbtUtils.readBlockState(net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup(),cell.getCompound("Stair"));
        if(stair.getBlock() instanceof StairBlock)r.retiredStairs.put(BlockPos.of(cell.getLong("Pos")),stair);
      }
      if(!r.designated)r.checkSavedSlopes();
      return r;
    }
    private void checkSavedSlopes() {
      for(int i=1;i<steps.size();i++){
        if(PathStairs.aligned(steps,i))continue;
        needsRegrade=true;
        int high=steps.get(i).feet.getY()>steps.get(i-1).feet.getY()?i:i-1;
        var row=steps.get(high);
        if(row.stair!=null && !row.bridge && (complete || high<=cursor))
          for(var feet:row.walking())retiredStairs.putIfAbsent(feet.below(),row.stair);
        if(blockedAt==null)blockedAt=row.feet;
      }
      if(blockedAt!=null){complete=false;worker=null;}
    }
  }
  public static final class Corridor {
    public UUID building, owner, home;
    boolean rearEntrance;
    public final List<Step> steps = new ArrayList<>();
    public final Set<Long> footprint = new HashSet<>();
    public BlockPos gate() { return steps.get(steps.size()-1).feet; }
    public void index() { footprint.clear(); for(Step s:steps) for(BlockPos p:s.walking()) footprint.add(column(p)); }
  }
  public static final class TreeHelp {
    public UUID id=UUID.randomUUID(), route, owner, home, lumberton;
    public BlockPos root, timberPos;
    public UUID timber;
    public long lease;
    public String status="Waiting for a Lumberjack";
    public CompoundTag save() { var n=new CompoundTag();n.putUUID("Id",id);n.putUUID("Route",route);n.putUUID("Owner",owner);n.putUUID("Home",home);n.putLong("Root",root.asLong()); if(lumberton!=null)n.putUUID("Worker",lumberton);n.putString("Status",status);if(timber!=null){n.putUUID("Timber",timber);n.putLong("TimberPos",timberPos.asLong());}return n; }
    static TreeHelp load(CompoundTag n) { var t=new TreeHelp();t.id=n.getUUID("Id");t.route=n.getUUID("Route");t.owner=n.getUUID("Owner");t.home=n.getUUID("Home");t.root=BlockPos.of(n.getLong("Root"));t.lumberton=n.hasUUID("Worker")?n.getUUID("Worker"):null;t.status=n.getString("Status");if(n.hasUUID("Timber")){t.timber=n.getUUID("Timber");t.timberPos=BlockPos.of(n.getLong("TimberPos"));}return t; }
  }
  public final Map<UUID, Route> routes = new LinkedHashMap<>();
  final Map<UUID, UUID> roots = new HashMap<>();
  final Map<UUID,UUID> surveyors = new HashMap<>();
  final Set<UUID> surveyedHomes = new HashSet<>();
  void assignSurveyor(Lumberton worker) {
    if(worker.homeId!=null && !surveyedHomes.contains(worker.homeId)
        && surveyors.putIfAbsent(worker.homeId,worker.getUUID())==null)setDirty();
  }
  static final class SurveyHold {
    final Set<Long> checked=new HashSet<>(), unloaded=new HashSet<>();
    int branches;
  }
  final Map<UUID,SurveyHold> failedSurveys=new HashMap<>();
  boolean needsSurvey(ServerLevel level,UUID building,int branches) {
    var hold=failedSurveys.get(building);
    if(hold==null)return true;
    if(hold.branches==branches && hold.unloaded.stream().noneMatch(c->
        level.hasChunk(net.minecraft.world.level.ChunkPos.getX(c),net.minecraft.world.level.ChunkPos.getZ(c))))return false;
    failedSurveys.remove(building);setDirty();return true;
  }
  void terrainChanged(BlockPos at) {
    long chunk=net.minecraft.world.level.ChunkPos.asLong(at);
    if(failedSurveys.values().removeIf(f->f.checked.contains(chunk)))setDirty();
  }
  public final Map<UUID, Corridor> corridors = new LinkedHashMap<>();
  static UUID hallRearId(UUID building) {
    return UUID.nameUUIDFromBytes(("pedestal_hall/rear/" + building).getBytes(java.nio.charset.StandardCharsets.UTF_8));
  }
  private final Map<UUID,Corridor> rearCorridors=new HashMap<>();
  boolean inCorridor(UUID building,BlockPos pos) {
    long column=column(pos);
    var front=corridors.get(building);
    var rear=rearCorridors.get(building);
    return front!=null && front.footprint.contains(column) || rear!=null && rear.footprint.contains(column);
  }
  boolean hasCorridor(UUID building) { return corridors.containsKey(building) || rearCorridors.containsKey(building); }
  public final Map<UUID, TreeHelp> trees = new LinkedHashMap<>();
  public final Map<Long, UUID> decorations = new HashMap<>();
  public final Set<Long> incompleteBridgeColumns = new HashSet<>();
  private final Set<Long> reservedColumns = new HashSet<>();
  private final Map<UUID,List<BlockPos>> flowerBorders = new HashMap<>();
  List<BlockPos> flowerBorders(UUID home) { return flowerBorders.getOrDefault(home,List.of()); }
  private long maintenance;
  public static long column(BlockPos p) { return BlockPos.asLong(p.getX(), 0, p.getZ()); }
  public static TownPaths get(ServerLevel level) { return level.getDataStorage().computeIfAbsent(TownPaths::load, TownPaths::new, "automatons_paths"); }
  public boolean reserved(BlockPos p) { return reservedColumns.contains(column(p)); }
  public void index() {
    reservedColumns.clear(); incompleteBridgeColumns.clear();
    rearCorridors.clear();
    for(Corridor c:corridors.values()) {
      c.index(); reservedColumns.addAll(c.footprint);
      if(c.rearEntrance)rearCorridors.put(c.building,c);
    }
    for(Route r:routes.values()) for(Step s:r.steps) { for(BlockPos p:s.floors()) reservedColumns.add(column(p)); if(s.bridge&&!r.complete)for(BlockPos p:s.walking())incompleteBridgeColumns.add(p.asLong()); }
    flowerBorders.clear();
    Map<UUID,Set<BlockPos>> edges = new HashMap<>();
    for (Route r : routes.values()) if (r.complete && !r.designated) {
      var border = edges.computeIfAbsent(r.home, key -> new LinkedHashSet<>());
      for (Step s : r.steps) if (!s.bridge && s.stair == null) {
        for (int lane : new int[]{-1, s.width}) {
          var edge = s.feet.relative(s.side,lane);
          if (!reserved(edge)) border.add(edge);
        }
      }
    }
    edges.forEach((home,border) -> flowerBorders.put(home,List.copyOf(border)));
  }
  public void maintain(ServerLevel level) {
    if(level.getGameTime()<maintenance)return; maintenance=level.getGameTime()+TownBalance.NETWORK_RECHECK_TICKS;
    var buildings=new HashSet<UUID>();
    for(var b:WorldData.get(level).buildings.values()) buildings.add(b.id);
    // Saved project records include unloaded sites. Only confirmed removal invalidates a job.
    boolean changed=corridors.values().removeIf(c->!buildings.contains(c.building));
    if(!failedSurveys.isEmpty()){
      var entrances=new HashSet<>(buildings);
      for(var b:WorldData.get(level).buildings.values())if(b.purpose==WorksitePurpose.PEDESTAL_HALL)entrances.add(hallRearId(b.id));
      changed |= failedSurveys.keySet().removeIf(id->!entrances.contains(id));
    }
    // Reopen only legacy roads with a missed soil lane, preserving their original rows.
    for(Route r:routes.values())if(r.reviewOldWidth && buildings.contains(r.building)){
      for(int scanned=0;scanned<128 && r.reviewFrom<r.steps.size();scanned++){
        var row=r.steps.get(r.reviewFrom);
        if(!row.floors().stream().allMatch(level::hasChunkAt))break;
        if(!row.bridge && row.stair==null && row.floors().stream().anyMatch(p ->
            WorldData.get(level).placedBlocks.contains(p.asLong()) && PathRules.soil(level.getBlockState(p))
                && PathRules.needsPaving(level,p,level.getBlockState(p)))){
          r.cursor=r.reviewFrom;r.complete=false;r.worker=null;r.reviewOldWidth=false;changed=true;break;
        }
        r.reviewFrom++;
      }
      if(r.reviewFrom>=r.steps.size()){r.reviewOldWidth=false;changed=true;}
    }
    for(Route r:routes.values())if(r.awaitingRepair() && r.steps.stream().allMatch(s->PathRules.built(level,s))){
      r.complete=true;r.worker=null;r.issue="";changed=true;
    }
    changed |= routes.values().removeIf(r->(!r.complete||r.designated)&&!buildings.contains(r.building));
    changed |= trees.values().removeIf(t->!routes.containsKey(t.route)
        || level.hasChunkAt(t.root)&&!level.getBlockState(t.root).is(net.minecraft.tags.BlockTags.LOGS)
            && (t.timber==null || level.hasChunkAt(t.timberPos)&&level.getEntity(t.timber)==null));
    for(TreeHelp t:trees.values()) if(t.lumberton!=null && (t.lease<level.getGameTime()
        || !(level.getEntity(t.lumberton) instanceof Lumberton w) || !w.isAlive() || w.job()!=WorkerJob.LUMBERTON
        || !Objects.equals(w.homeId,t.home)||!Objects.equals(w.owner,t.owner))) {t.lumberton=null;changed=true;}
    if(changed) { index();setDirty(); }
  }
  public TreeHelp request(Route route, BlockPos root) {
    for(TreeHelp t:trees.values()) if(t.root.equals(root)&&t.home.equals(route.home))return t;
    var t=new TreeHelp();t.root=root.immutable();t.route=route.id;t.owner=route.owner;t.home=route.home;trees.put(t.id,t);setDirty();return t;
  }
  public static boolean approvedTree(Station site, BlockPos root) {
    if (!(site.getLevel() instanceof ServerLevel level)) return false;
    return get(level).trees.values().stream().anyMatch(t->t.root.equals(root)&&Objects.equals(t.owner,site.owner)&&Objects.equals(t.home,site.logisticsHome));
  }
  public void damaged(BlockPos feet) {
    for(Route r:routes.values()) if(r.complete && r.steps.stream().anyMatch(s->s.feet.equals(feet))) {
      r.complete=false;r.cursor=0;r.issue="Repairing damaged route";index();setDirty();
    }
  }
  @Override public CompoundTag save(CompoundTag n) {
    var networks=new ListTag();
    roots.forEach((home,root)->{var v=new CompoundTag();v.putUUID("Home",home);v.putUUID("Root",root);
      v.putBoolean("Surveyed",surveyedHomes.contains(home));networks.add(v);});
    n.put("NetworkRoots",networks);
    var leaders=new ListTag();
    surveyors.forEach((home,worker)->{var v=new CompoundTag();v.putUUID("Home",home);v.putUUID("Worker",worker);leaders.add(v);});
    n.put("InitialSurveyors",leaders);
    var failed=new ListTag();
    failedSurveys.forEach((id,f)->{
      var v=new CompoundTag();v.putUUID("Building",id);v.putInt("Branches",f.branches);
      v.putLongArray("Checked",new ArrayList<>(f.checked));v.putLongArray("Unloaded",new ArrayList<>(f.unloaded));failed.add(v);
    });
    n.put("FailedSurveys",failed);
    var rs=new ListTag();for(Route r:routes.values())rs.add(r.save());n.put("Routes",rs);
    var cs=new ListTag();
    for(Corridor c:corridors.values()){
      var v=new CompoundTag();
      v.putUUID("Building",c.building);v.putUUID("Owner",c.owner);v.putUUID("Home",c.home);
      if(c.rearEntrance)v.putBoolean("RearEntrance",true);
      var steps=new ListTag();
      for(Step s:c.steps)steps.add(s.save());
      v.put("Steps",steps);cs.add(v);
    }
    n.put("Corridors",cs);
    var ts=new ListTag();for(TreeHelp t:trees.values())ts.add(t.save());n.put("Trees",ts);
    var ds=new ListTag();decorations.forEach((p,o)->{var v=new CompoundTag();v.putLong("Pos",p);v.putUUID("Owner",o);ds.add(v);});n.put("Decorations",ds); return n;
  }
  public static TownPaths load(CompoundTag n) {
    var data=new TownPaths();for(Tag tag:n.getList("Routes",10)) {Route r=Route.load((CompoundTag)tag);data.routes.put(r.id,r);}
    for(Tag tag:n.getList("NetworkRoots",10)) {
      var v=(CompoundTag)tag;var home=v.getUUID("Home");data.roots.put(home,v.getUUID("Root"));
      if(v.getBoolean("Surveyed") || !v.contains("Surveyed") && data.routes.values().stream()
          .anyMatch(r->home.equals(r.home) && !r.designated && !r.draft))data.surveyedHomes.add(home);
    }
    for(Tag tag:n.getList("InitialSurveyors",10)){
      var v=(CompoundTag)tag;data.surveyors.put(v.getUUID("Home"),v.getUUID("Worker"));
    }
    for(Tag tag:n.getList("FailedSurveys",10)){
      var v=(CompoundTag)tag;var hold=new SurveyHold();hold.branches=v.getInt("Branches");
      for(long c:v.getLongArray("Checked"))hold.checked.add(c);
      for(long c:v.getLongArray("Unloaded"))hold.unloaded.add(c);
      data.failedSurveys.put(v.getUUID("Building"),hold);
    }
    for(Tag tag:n.getList("Corridors",10)){
      var v=(CompoundTag)tag;var c=new Corridor();
      c.building=v.getUUID("Building");c.owner=v.getUUID("Owner");c.home=v.getUUID("Home");
      c.rearEntrance=v.getBoolean("RearEntrance");
      for(Tag s:v.getList("Steps",10))c.steps.add(Step.load((CompoundTag)s));
      if(!c.steps.isEmpty() && PathStairs.misaligned(c.steps)<0)data.corridors.put(c.rearEntrance?hallRearId(c.building):c.building,c);
    }
    for(Tag tag:n.getList("Trees",10)) {var t=TreeHelp.load((CompoundTag)tag);data.trees.put(t.id,t);}
    for(Tag tag:n.getList("Decorations",10)) {var v=(CompoundTag)tag;data.decorations.put(v.getLong("Pos"),v.getUUID("Owner"));}data.index();return data;
  }
}
