package dev.automatons;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_testing")
@PrefixGameTestTemplate(false)
public final class OreRegenGameTests {
  private static LevelChunk rock(GameTestHelper h,ChunkPos pos) {
    var chunk=new LevelChunk(h.getLevel(),pos);
    var plains=h.getLevel().registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS);
    chunk.fillBiomesFromNoise((x,y,z,sampler)->plains,null);
    for(int sy=0;sy<chunk.getSectionsCount();sy++) {
      var section=chunk.getSection(sy); int base=chunk.getSectionYFromSectionIndex(sy)*16;
      for(int y=0;y<16;y++)for(int x=0;x<16;x++)for(int z=0;z<16;z++)
        section.setBlockState(x,y,z,(base+y<0?Blocks.DEEPSLATE:Blocks.STONE).defaultBlockState(),false);
    }
    return chunk;
  }
  private static OreRegenPlan plan(GameTestHelper h,LevelChunk chunk,long seed) {
    var plan=new OreRegenPlan(h.getLevel(),chunk,seed); int remaining=200;
    while(!plan.step() && --remaining>0) {}
    h.assertTrue(remaining>0,"Ore plan failed to finish");return plan;
  }
  @GameTest(template="empty", timeoutTicks=80)
  public static void native_features_make_only_ores_without_touching_world(GameTestHelper h) {
    var chunk=rock(h,new ChunkPos(9000,9000));var plan=plan(h,chunk,42);
    var features=OreRegenPlan.features(chunk);
    h.assertTrue(features.size()>10,"Missing ordinary biome ore features");
    h.assertTrue(!plan.changes().isEmpty(),"No ore candidates");
    Set<String> kinds=new HashSet<>();
    for(var c:plan.changes()) {
      h.assertTrue(chunk.getBlockState(c.pos()).equals(c.before()),"Planning wrote to original chunk");
      h.assertTrue(new ChunkPos(c.pos()).equals(chunk.getPos()),"Crossed chunk boundary");
      h.assertTrue(c.before().is(BlockTags.STONE_ORE_REPLACEABLES) || c.before().is(BlockTags.DEEPSLATE_ORE_REPLACEABLES),"Non-rock changed");
      kinds.add(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(c.after().getBlock()).toString());
    }
    h.assertTrue(kinds.stream().anyMatch(s->s.contains("diamond")) && kinds.stream().anyMatch(s->s.contains("iron")),"Standard ore types missing");
    h.assertTrue(kinds.stream().anyMatch(s->s.contains("lumite")),"Lumite missing from configured Overworld features");
    h.assertTrue(!h.getLevel().hasChunkAt(chunk.getPos().getWorldPosition()),"Planning loaded terrain");
    h.succeed();
  }
  @GameTest(template="empty", timeoutTicks=80)
  public static void additional_pass_uses_new_positions_and_preserves_old_ores(GameTestHelper h) {
    var chunk=rock(h,new ChunkPos(9020,9000)); UUID owner=UUID.randomUUID();
    var first=plan(h,chunk,42);int added=0;
    for(var c:first.changes())if(OreRegen.apply(h.getLevel(),chunk,c,owner))added++;
    h.assertTrue(added>0,"First pass placed nothing");
    var second=plan(h,chunk,179);Set<BlockPos> positions=new HashSet<>();first.changes().forEach(c->positions.add(c.pos()));
    h.assertTrue(!second.changes().isEmpty() && second.changes().stream().noneMatch(c->positions.contains(c.pos())),"Second sweep replaced old ore or produced no new positions");
    h.succeed();
  }
  @GameTest(template="empty", timeoutTicks=40)
  public static void protections_player_blocks_and_intervening_edits_are_respected(GameTestHelper h) {
    var chunk=rock(h,new ChunkPos(9040,9000));var p=chunk.getPos().getBlockAt(3,20,3);var data=WorldData.get(h.getLevel());
    var c=new OreRegenChunk.Change(p,Blocks.STONE.defaultBlockState(),Blocks.DIAMOND_ORE.defaultBlockState());
    UUID owner=UUID.randomUUID();
    data.protection.put(chunk.getPos().toLong(),owner);
    h.assertTrue(!OreRegen.apply(h.getLevel(),chunk,c,owner),"Protected chunk modified");data.protection.remove(chunk.getPos().toLong());
    LumiteChunkData.get(chunk).playerPlaced.add(p.asLong());
    h.assertTrue(!OreRegen.apply(h.getLevel(),chunk,c,owner),"Player's stone modified");LumiteChunkData.get(chunk).playerPlaced.clear();
    var building=new BuildingProject();building.purpose=WorksitePurpose.LANDSCAPE;building.anchor=p;building.front=Direction.NORTH;
    data.buildings.put(building.id,building);
    h.assertTrue(!OreRegen.apply(h.getLevel(),chunk,c,owner),"Building footprint modified");data.buildings.remove(building.id);
    chunk.getSection(chunk.getSectionIndex(p.getY())).setBlockState(p.getX()&15,p.getY()&15,p.getZ()&15,Blocks.AIR.defaultBlockState());
    h.assertTrue(!OreRegen.apply(h.getLevel(),chunk,c,owner),"Refilled a player excavation made after planning");
    h.succeed();
  }
  @GameTest(template="empty", timeoutTicks=40)
  public static void journal_roundtrip_retains_cursor_and_finished_receipt(GameTestHelper h) {
    var journal=new OreRegenChunk();var id=UUID.randomUUID();
    journal.begin(id,List.of(new OreRegenChunk.Change(new BlockPos(1,2,3),Blocks.STONE.defaultBlockState(),Blocks.COAL_ORE.defaultBlockState()),
        new OreRegenChunk.Change(new BlockPos(2,2,3),Blocks.STONE.defaultBlockState(),Blocks.IRON_ORE.defaultBlockState())));
    journal.next=1;journal.placed=1;var saved=journal.serializeNBT();var restored=new OreRegenChunk();restored.deserializeNBT(saved);
    h.assertTrue(restored.serializeNBT().equals(saved),"In-progress chunk receipt changed on load");
    journal.done=true;journal.changes.clear();journal.next=0;restored.deserializeNBT(journal.serializeNBT());
    h.assertTrue(restored.done && restored.job.equals(id) && restored.placed==1,"Completion lost on reload");h.succeed();
  }
  @GameTest(template="empty", timeoutTicks=40)
  public static void repeat_commands_reject_parallel_jobs_and_reload_requires_resume(GameTestHelper h) {
    var job=new OreRegen();var owner=UUID.randomUUID();
    h.assertTrue(job.start(h.getLevel(),owner),"Could not start sweep");var first=job.id;
    h.assertTrue(!job.start(h.getLevel(),owner) && job.id.equals(first),"Parallel sweep accepted");
    var restored=OreRegen.load(job.save(new CompoundTag()));
    h.assertTrue(restored.state==OreRegen.State.PAUSED && restored.id.equals(first),"Reload did not preserve/pause sweep");
    restored.resume();h.assertTrue(restored.state==OreRegen.State.SCANNING,"Resume lost scan phase");
    restored.cancel(h.getLevel());h.assertTrue(restored.start(h.getLevel(),owner) && !restored.id.equals(first),"Cannot start fresh pass after cancellation");
    restored.cancel(h.getLevel());job.cancel(h.getLevel());h.succeed();
  }
  @GameTest(template="empty", timeoutTicks=20000)
  public static void saved_unloaded_chunk_is_processed_without_generating_neighbors(GameTestHelper h) {
    var level=h.getLevel();var chunk=rock(h,new ChunkPos(12000,12000));var pos=chunk.getPos();
    ChunkPos partial=new ChunkPos(pos.x+1,pos.z),missing=new ChunkPos(pos.x+2,pos.z),protectedPos=new ChunkPos(pos.x+3,pos.z);
    var storage=level.getChunkSource().chunkMap;
    storage.write(pos,ChunkSerializer.write(level,chunk));
    var partialTag=ChunkSerializer.write(level,rock(h,partial));partialTag.putString("Status","minecraft:noise");storage.write(partial,partialTag);
    storage.write(protectedPos,ChunkSerializer.write(level,rock(h,protectedPos)));
    WorldData.get(level).protection.put(protectedPos.toLong(),UUID.randomUUID());
    var n=new CompoundTag();n.putString("State","RUNNING");n.putString("Resume","RUNNING");n.putUUID("Id",UUID.randomUUID());n.putUUID("Owner",UUID.randomUUID());
    n.putBoolean("Listed",true);n.putLongArray("Chunks",new long[]{pos.toLong(),partial.toLong(),missing.toLong(),protectedPos.toLong()});
    var job=OreRegen.load(n);job.resume();
    h.onEachTick(()-> {
      job.step(level);
      h.assertTrue(job.state!=OreRegen.State.PAUSED,"Sweep paused: "+job.status());
      if(job.state!=OreRegen.State.COMPLETED)return;
      h.assertTrue(job.status().contains("1 processed, 3 skipped") && !job.status().contains(", 0 ore blocks"),"Wrong sweep result: "+job.status());
      var saved=storage.read(pos).join().orElseThrow();
      h.assertTrue(saved.getString("Status").equals("minecraft:full"),"Changed generation stage");
      h.assertTrue(saved.getCompound("ForgeCaps").getCompound("automatons:ore_sweep").getBoolean("Done"),"Finished receipt not saved with chunk");
      var map=OreRegenMap.get(level);
      h.assertTrue(map.contains(pos) && !map.contains(partial) && !map.contains(missing) && !map.contains(protectedPos),
          "Map confused a successfully flushed chunk with skipped chunks");
      h.assertTrue(storage.read(missing).join().isEmpty(),"Generated a missing chunk");
      h.assertTrue(storage.read(partial).join().orElseThrow().getString("Status").equals("minecraft:noise"),"Advanced a partial chunk");
      var path=level.getServer().getWorldPath(LevelResource.ROOT).resolve("region/r."+(pos.x>>5)+"."+(pos.z>>5)+".mca");
      h.assertTrue(new HashSet<>(OreRegen.header(path)).equals(Set.of(pos.toLong(),partial.toLong(),protectedPos.toLong())),"Sweep generated extra neighboring chunks");
      WorldData.get(level).protection.remove(protectedPos.toLong());h.succeed();
    });
  }
}
