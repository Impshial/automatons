package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_map")
@PrefixGameTestTemplate(false)
public final class SettlementMapGameTests {
  @GameTest(template="empty", timeoutTicks=40)
  public static void find_worker_keeps_existing_roster_and_ownership_checks(GameTestHelper h) {
    CourtyardGameTests.find_worker_requires_current_owned_roster(h);
  }
  private static CompoundTag record(GameTestHelper h, UUID owner, int job) {
    var n = new CompoundTag(); n.putUUID("Id", UUID.randomUUID()); n.putUUID("Owner", owner);
    n.putString("State", "Deployed"); n.putString("Dimension", h.getLevel().dimension().location().toString());
    n.putLong("Position", h.absolutePos(new BlockPos(3, 2, 3)).asLong()); n.putInt("Job", job);
    n.putFloat("Health", 30); n.putFloat("MaxHealth", 30);
    var energy = new CompoundTag(); energy.putInt("Operating", 123_000); n.put("Energy", energy);
    n.putString("Status", "Travelling"); WorkerNames.writeName(n, "Map Worker"); return n;
  }
  private static List<CompoundTag> rows(CompoundTag n, String key) {
    return n.getList(key, 10).stream().map(t -> (CompoundTag)t).toList();
  }
  private static BuildingProject project(GameTestHelper h, UUID owner, WorksitePurpose purpose, Direction facing) {
    var p = new BuildingProject(); p.owner=owner; p.home=UUID.randomUUID(); p.totem=UUID.randomUUID();
    p.anchor=h.absolutePos(new BlockPos(5,2,5)); p.purpose=purpose; p.front=facing; p.approved=true;
    WorldData.get(h.getLevel()).buildings.put(p.totem,p); return p;
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void owner_dimension_and_deployed_state_filter(GameTestHelper h) {
    UUID owner=UUID.randomUUID(); var ledger=Ledger.get(h.getLevel().getServer());
    List<CompoundTag> records=new ArrayList<>();
    records.add(record(h,owner,1)); records.add(record(h,UUID.randomUUID(),1));
    for(String state:List.of("Packed","Destroyed")) {var n=record(h,owner,1); n.putString("State",state); records.add(n);}
    var other=record(h,owner,1); other.putString("Dimension","minecraft:the_nether"); records.add(other);
    records.forEach(n->ledger.workers.put(n.getUUID("Id"),n));
    var found=rows(SettlementMap.snapshot(h.getLevel(),owner),"Markers");
    h.assertTrue(found.size()==1 && found.get(0).getUUID("Worker").equals(records.get(0).getUUID("Id")),"Map disclosed foreign, packed, destroyed or other-dimension worker");
    records.forEach(n->ledger.workers.remove(n.getUUID("Id"))); h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void unloaded_worker_uses_saved_status_and_millilumina(GameTestHelper h) {
    var n=record(h,UUID.randomUUID(),WorkerJob.LUMINARITON); var row=SettlementMap.worker(n,null);
    h.assertTrue(!row.getBoolean("Live") && row.getString("Profession").equals("Wizard"),"Last-known Wizard mislabeled");
    h.assertTrue(row.getFloat("Charge")==123 && row.getFloat("MaxCharge")==WorkerEnergy.CAPACITY / 1000f,"Wrong charge units");
    h.assertTrue(row.getString("Status").equals("Travelling") && !row.contains("Energy") && !row.contains("Owner"),"Leaked internal record / lost activity");
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void live_position_health_and_problem_replace_stale_record(GameTestHelper h) {
    var w=Automatons.LUMBERTON.get().create(h.getLevel()); w.owner=UUID.randomUUID(); w.setJob(1);
    w.setPos(h.absolutePos(new BlockPos(4,2,4)).getX(),h.absolutePos(new BlockPos(4,2,4)).getY(),h.absolutePos(new BlockPos(4,2,4)).getZ());
    w.setHealth(5); w.operating(40_000); w.state("Needs tools");
    var n=record(h,w.owner,1); n.putUUID("Id",w.getUUID()); var row=SettlementMap.worker(n,w);
    h.assertTrue(row.getBoolean("Live") && row.getBoolean("Problem") && row.getFloat("Health")==5 && row.getFloat("Charge")==40,"Stale worker values");
    h.assertTrue(row.getLong("Position")==w.blockPosition().asLong(),"Stale worker position"); h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void quarry_and_reserved_footprints_follow_all_rotations(GameTestHelper h) {
    UUID owner=UUID.randomUUID();
    for(Direction facing:List.of(Direction.NORTH,Direction.EAST,Direction.SOUTH,Direction.WEST)) {
      var p=project(h,owner,WorksitePurpose.QUARRY,facing); p.paused=true;
      var snapshot=SettlementMap.snapshot(h.getLevel(),owner); var areas=rows(snapshot,"Areas");
      for(var pair:Map.of("plot:",p.bounds(h.getLevel()),"quarry:",new SiteLayout(p,h.getLevel()).quarry()).entrySet()) {
        var row=areas.stream().filter(n->n.getString("Id").equals(pair.getKey()+p.id)).findFirst().orElseThrow();
        var box=pair.getValue();
        h.assertTrue(row.getLong("Position")==BlockPos.containing(box.minX,box.minY,box.minZ).asLong()
            && row.getLong("Max")==BlockPos.containing(box.maxX,box.maxY,box.maxZ).asLong(),"Incorrect rotated footprint");
      }
      h.assertTrue(rows(snapshot,"Markers").get(0).getString("Status").equals("Construction paused"),"Paused reservation missing");
      WorldData.get(h.getLevel()).buildings.remove(p.totem);
    } h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void roamers_have_markers_but_no_fixed_work_range(GameTestHelper h) {
    UUID owner=UUID.randomUUID(); var p=project(h,owner,WorksitePurpose.HUNT,Direction.WEST);
    h.assertTrue(rows(SettlementMap.snapshot(h.getLevel(),owner),"Areas").stream().noneMatch(n->n.getString("Kind").equals("range")),"Hunter fixed range leaked");
    for(int job:List.of(WorkerJob.HUNTERTON,WorkerJob.OPERATORTON,WorkerJob.GUARDINGTON)) {
      h.assertTrue(!WorkerJob.hasWorkRange(job),"Roamer range offered");
      h.assertTrue(SettlementMap.worker(record(h,owner,job),null).hasUUID("Worker"),"Roamer marker lost");
    }
    WorldData.get(h.getLevel()).buildings.remove(p.totem); h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void removed_buildings_and_foreign_homes_are_not_returned(GameTestHelper h) {
    UUID owner=UUID.randomUUID(); var d=WorldData.get(h.getLevel());
    var p=project(h,owner,WorksitePurpose.LUMBER,Direction.NORTH);
    UUID foreign=UUID.randomUUID(); d.setHome(foreign,UUID.randomUUID(),p.anchor,false,true);
    h.assertTrue(rows(SettlementMap.snapshot(h.getLevel(),owner),"Markers").size()==1,"Foreign home leaked");
    d.buildings.remove(p.totem);
    h.assertTrue(rows(SettlementMap.snapshot(h.getLevel(),owner),"Markers").isEmpty(),"Deleted project retained");
    d.homes.remove(foreign); h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void distant_saved_building_does_not_load_its_chunk(GameTestHelper h) {
    UUID owner=UUID.randomUUID(); var p=project(h,owner,WorksitePurpose.FARM,Direction.EAST);
    p.anchor=new BlockPos(10_000_000,64,10_000_000);
    h.assertTrue(!h.getLevel().hasChunkAt(p.anchor),"Fixture already loaded");
    var snapshot=SettlementMap.snapshot(h.getLevel(),owner);
    h.assertTrue(!h.getLevel().hasChunkAt(p.anchor),"Map forced a chunk load");
    h.assertTrue(!rows(snapshot,"Markers").get(0).getBoolean("Live"),"Unloaded building claimed live");
    WorldData.get(h.getLevel()).buildings.remove(p.totem); h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void bounded_packet_contains_no_inventories(GameTestHelper h) {
    UUID owner=UUID.randomUUID(); var ledger=Ledger.get(h.getLevel().getServer()); var ids=new ArrayList<UUID>();
    for(int i=0;i<SettlementMap.LIMIT+5;i++) {var n=record(h,owner,1);n.putString("Cargo","secret");ids.add(n.getUUID("Id"));ledger.workers.put(n.getUUID("Id"),n);}
    var snapshot=SettlementMap.snapshot(h.getLevel(),owner);
    h.assertTrue(snapshot.getBoolean("Limited") && rows(snapshot,"Markers").size()==SettlementMap.LIMIT,"Snapshot unbounded");
    h.assertTrue(!snapshot.toString().contains("secret"),"Inventory leaked to map");
    ids.forEach(ledger.workers::remove); h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void protection_uses_complete_chunk_and_no_owner_identity(GameTestHelper h) {
    UUID owner=UUID.randomUUID(); var d=WorldData.get(h.getLevel()); var c=new ChunkPos(25,-33);
    d.protection.put(c.toLong(),owner);
    var row=rows(SettlementMap.snapshot(h.getLevel(),owner),"Areas").stream().filter(n->n.getString("Id").equals("protected:"+c.toLong())).findFirst().orElseThrow();
    BlockPos min=BlockPos.of(row.getLong("Position")), max=BlockPos.of(row.getLong("Max"));
    h.assertTrue(max.getX()-min.getX()==16 && max.getZ()-min.getZ()==16 && !row.hasUUID("Owner"),"Incorrect protection bounds/privacy");
    d.protection.remove(c.toLong()); h.succeed();
  }
}
