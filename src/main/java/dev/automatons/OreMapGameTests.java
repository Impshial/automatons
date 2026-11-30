package dev.automatons;

import java.util.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_map")
@PrefixGameTestTemplate(false)
public final class OreMapGameTests {
  @GameTest(template="empty", timeoutTicks=40)
  public static void exact_chunk_bits_at_positive_and_negative_region_boundaries(GameTestHelper h) {
    var map=new OreRegenMap();
    var points=List.of(new ChunkPos(-33,-33),new ChunkPos(-32,-32),new ChunkPos(-1,-1),
        new ChunkPos(0,0),new ChunkPos(31,31),new ChunkPos(32,32));
    for(var p:points) {map.completed(p);map.completed(p);}
    var snapshot=map.snapshot(new OreRegenMap.Query(7,-2,-2,4,4));
    h.assertTrue(snapshot.getLong("Total")==points.size(),"Repeated passes duplicated coverage");
    Set<Long> actual=new HashSet<>();
    for(var tag:snapshot.getList("Tiles",10)) {
      var tile=(CompoundTag)tag;var region=new ChunkPos(tile.getLong("Region"));
      var bits=BitSet.valueOf(tile.getLongArray("Bits"));
      for(int b=bits.nextSetBit(0);b>=0;b=bits.nextSetBit(b+1))
        actual.add(ChunkPos.asLong(region.x*32+b%32,region.z*32+b/32));
    }
    h.assertTrue(actual.equals(new HashSet<>(points.stream().map(ChunkPos::toLong).toList())),"Shifted or invented chunk cells");
    h.assertTrue(snapshot.getInt("Serial")==7 && snapshot.getString("Dimension").equals("minecraft:overworld"),"Bad session/dimension metadata");
    h.succeed();
  }
  @GameTest(template="empty", timeoutTicks=40)
  public static void only_finished_receipts_count_even_when_no_ores_were_added(GameTestHelper h) {
    var map=new OreRegenMap();var p=new ChunkPos(4,5);var receipt=new CompoundTag();
    receipt.putBoolean("Done",true);map.importReceipt(p,receipt);
    h.assertTrue(!map.contains(p),"Receipt without a job marked complete");
    receipt.putUUID("Job",UUID.randomUUID());receipt.putBoolean("Done",false);receipt.putInt("Placed",12);
    map.importReceipt(p,receipt);h.assertTrue(!map.contains(p),"Partial work marked complete");
    receipt.putBoolean("Done",true);receipt.putInt("Placed",0);map.importReceipt(p,receipt);
    h.assertTrue(map.contains(p) && !map.contains(new ChunkPos(5,5)),"Finished zero-yield pass lost / skipped neighbor included");
    receipt.putBoolean("Done",false);map.importReceipt(p,receipt);
    h.assertTrue(map.contains(p),"An unfinished repeat erased historical completion");h.succeed();
  }
  @GameTest(template="empty", timeoutTicks=40)
  public static void map_queries_and_reload_preserve_history_without_changing_sweep(GameTestHelper h) {
    var map=new OreRegenMap();map.completed(new ChunkPos(-1,2));map.completed(new ChunkPos(9000,9000));
    var restored=OreRegenMap.load(map.save(new CompoundTag()));
    var job=new OreRegen();job.start(h.getLevel(),UUID.randomUUID());
    var before=job.save(new CompoundTag());
    for(int i=0;i<20;i++)restored.snapshot(new OreRegenMap.Query(i,-1,0,2,2));
    h.assertTrue(before.equals(job.save(new CompoundTag())),"Display queries altered regeneration");
    h.assertTrue(restored.contains(new ChunkPos(-1,2)) && restored.contains(new ChunkPos(9000,9000)),"Reload lost distant completed chunks");
    h.assertTrue(!h.getLevel().hasChunkAt(new ChunkPos(9000,9000).getWorldPosition()),"Map loaded distant terrain");
    job.cancel(h.getLevel());h.succeed();
  }
  @GameTest(template="empty", timeoutTicks=40)
  public static void viewport_packets_are_bounded_and_invalid_queries_are_rejected(GameTestHelper h) {
    var map=new OreRegenMap();
    for(int z=0;z<17*32;z++)for(int x=0;x<17*32;x++)map.completed(new ChunkPos(x,z));
    var n=map.snapshot(new OreRegenMap.Query(1,0,0,16,16));
    h.assertTrue(n.getList("Tiles",10).size()==256,"Viewport bound failed");
    for(var t:n.getList("Tiles",10))h.assertTrue(((CompoundTag)t).getLongArray("Bits").length<=16,"Tile grew beyond 1024 chunks");
    h.assertTrue(map.snapshot(new OreRegenMap.Query(2,0,0,Integer.MAX_VALUE,1)).getList("Tiles",10).isEmpty(),"Oversized query accepted");
    h.assertTrue(!new OreRegenMap.Query(1,Integer.MIN_VALUE,0,1,1).valid(),"Coordinate overflow accepted");
    h.assertTrue(map.snapshot(new OreRegenMap.Query(3,-2,-2,1,1)).getList("Tiles",10).isEmpty(),"Viewport disclosed unrelated coverage");h.succeed();
  }
  @GameTest(template="empty", timeoutTicks=400)
  public static void imports_old_saved_receipts_without_loading_or_regenerating_chunks(GameTestHelper h) {
    var level=h.getLevel();var a=new ChunkPos(12100,12100);var b=new ChunkPos(12101,12100);
    var storage=level.getChunkSource().chunkMap;
    for(var p:List.of(a,b)) {
      var chunk=new LevelChunk(level,p);var receipt=OreRegenChunk.get(chunk);
      receipt.begin(UUID.randomUUID(),List.of());receipt.done=p.equals(a);
      storage.write(p,ChunkSerializer.write(level,chunk));
    }
    var saved=new CompoundTag();saved.putBoolean("Listed",true);
    saved.putLongArray("Pending",new long[]{a.toLong(),b.toLong()});
    var map=OreRegenMap.load(saved);
    h.onEachTick(()-> {
      map.importStep(level);
      if(map.snapshot(new OreRegenMap.Query(0,0,0,1,1)).getBoolean("Importing"))return;
      h.assertTrue(map.contains(a) && !map.contains(b),"Old receipt import misidentified completion");
      h.assertTrue(!level.hasChunkAt(a.getWorldPosition()) && !level.hasChunkAt(b.getWorldPosition()),"History import loaded chunks");
      var restored=OreRegenMap.load(map.save(new CompoundTag()));
      h.assertTrue(restored.contains(a) && restored.save(new CompoundTag()).getBoolean("Imported"),"Import completion lost on reload");h.succeed();
    });
  }
}
