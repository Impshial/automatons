package dev.automatons;

import com.mojang.authlib.GameProfile;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Explicit, repeatable Overworld ore sweeps. Only existing FULL chunks receive read tickets. */
@Mod.EventBusSubscriber(modid=Automatons.ID)
public final class OreRegen extends SavedData {
  public enum State { IDLE, SCANNING, RUNNING, PAUSED, COMPLETED, CANCELLED }
  public static final int WRITE_BUDGET=96;
  private static final long WRITE_NANOS=3_000_000;
  private static final TicketType<Long> TICKET=TicketType.create("automatons_ore_sweep",Long::compare);
  private static final int READ_LEVEL=ChunkLevel.byStatus(ChunkStatus.EMPTY);
  private static final Map<ServerLevel,Set<Long>> LOADED=new WeakHashMap<>();
  public State state=State.IDLE;
  private State resume=State.SCANNING;
  public UUID id, owner;
  public String error="";
  private final List<String> regions=new ArrayList<>();
  private final List<Long> chunks=new ArrayList<>();
  private final Set<Long> known=new HashSet<>();
  private boolean listed;
  private int regionIndex,index,processed,skipped;
  private long placed;
  private transient CompletableFuture<?> io;
  private transient int ioKind,waiting;
  private transient Long ticket;
  private transient LevelChunk active;
  private transient OreRegenPlan plan;

  public static OreRegen get(ServerLevel level) {
    return level.getServer().overworld().getDataStorage().computeIfAbsent(OreRegen::load,OreRegen::new,"automatons_ore_sweep");
  }
  public boolean start(ServerLevel level,UUID actor) {
    if(state==State.SCANNING || state==State.RUNNING || state==State.PAUSED) return false;
    id=UUID.randomUUID(); owner=actor; error=""; regions.clear(); chunks.clear(); known.clear();
    regionIndex=index=processed=skipped=0; placed=0; listed=false;
    LOADED.getOrDefault(level,Set.of()).stream().sorted().forEach(this::include);
    state=State.SCANNING; resume=state; setDirty(); return true;
  }
  private void include(long key) {if(known.add(key))chunks.add(key);}
  public String status() {
    return "Overworld ore sweep: "+state.name().toLowerCase(Locale.ROOT)+"; "+index+"/"+chunks.size()
        +" chunks checked, "+processed+" processed, "+skipped+" skipped, "+placed+" ore blocks added."
        +(error.isEmpty()?"":" "+error);
  }
  public void cancel(ServerLevel level) {
    if(state!=State.SCANNING && state!=State.RUNNING && state!=State.PAUSED)return;
    // Any already-enqueued write contains the real chunk state; it is allowed to finish.
    io=null; ioKind=0; release(level); state=State.CANCELLED; error="Already-added ores remain."; setDirty();
  }
  public void resume() {
    if(state==State.PAUSED) {state=resume; error=""; setDirty();}
  }
  private void release(ServerLevel level) {
    if(ticket!=null) level.getChunkSource().chunkMap.getDistanceManager()
        .removeTicket(TICKET,new ChunkPos(ticket),READ_LEVEL,ticket);
    ticket=null; active=null; plan=null; waiting=0;
  }
  private void advance(ServerLevel level,boolean completed) {
    if(completed) {
      processed++;placed+=OreRegenChunk.get(active).placed;
      // Only publish completion after the changed chunk and its receipt have flushed.
      OreRegenMap.get(level).completed(active.getPos());
    } else skipped++;
    index++; release(level); setDirty();
  }
  private static boolean full(CompoundTag n) {
    return n.getString("Status").equals("minecraft:full") || n.getString("Status").equals("full");
  }
  static List<Long> header(Path path) {
    try(var file=FileChannel.open(path,StandardOpenOption.READ)) {
      var buffer=ByteBuffer.allocate(4096).order(ByteOrder.BIG_ENDIAN);
      while(buffer.hasRemaining()) if(file.read(buffer)<0)throw new java.io.IOException("Incomplete region header: "+path);
      buffer.flip(); String[] parts=path.getFileName().toString().split("\\.");
      int x=Integer.parseInt(parts[1])*32,z=Integer.parseInt(parts[2])*32;
      List<Long> result=new ArrayList<>();
      for(int i=0;i<1024;i++)if(buffer.getInt()!=0)result.add(ChunkPos.asLong(x+i%32,z+i/32));
      return result;
    } catch(Exception e) {throw new CompletionException(e);}
  }
  private static List<String> regions(Path path) {
    if(!Files.isDirectory(path))return List.of();
    try(var files=Files.list(path)) {
      return files.map(p->p.getFileName().toString()).filter(n->n.matches("r\\.-?\\d+\\.-?\\d+\\.mca")).sorted().toList();
    } catch(Exception e) {throw new CompletionException(e);}
  }

  /** Revalidate against live protections and changes made while a feature was being planned. */
  static boolean allowed(ServerLevel level,LevelChunk chunk,OreRegenChunk.Change c,UUID owner) {
    var p=c.pos(); var data=WorldData.get(level);
    if(c.before().isAir() || c.before().hasBlockEntity() || !c.before().getFluidState().isEmpty()
        || c.before().is(net.minecraftforge.common.Tags.Blocks.ORES) || !c.after().is(net.minecraftforge.common.Tags.Blocks.ORES)
        || !new ChunkPos(p).equals(chunk.getPos()) || !chunk.getBlockState(p).equals(c.before())
        || data.protectedAt(p) || data.reservations.containsKey(p.asLong()) || data.mineProtected(p,null)
        || data.farmProtected(p) || data.placedBlocks.contains(p.asLong())
        || LumiteChunkData.get(chunk).playerPlaced.contains(p.asLong()) || chunk.getBlockEntitiesPos().contains(p)
        || data.buildings.values().stream().anyMatch(b->b.bounds(level).contains(Vec3.atCenterOf(p)))) return false;
    var actor=FakePlayerFactory.get(level,new GameProfile(owner,"[Automatons]"));
    return !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level,p,c.before(),actor));
  }
  static boolean apply(ServerLevel level,LevelChunk chunk,OreRegenChunk.Change c,UUID owner) {
    if(!allowed(level,chunk,c,owner)) return false;
    if(chunk.setBlockState(c.pos(),c.after(),false)==null)return false;
    chunk.setUnsaved(true);
    if(level.getChunkSource().getChunkNow(chunk.getPos().x,chunk.getPos().z)==chunk)
      level.sendBlockUpdated(c.pos(),c.before(),c.after(),2);
    return true;
  }
  @SuppressWarnings("unchecked")
  public void step(ServerLevel level) {
    if(state!=State.SCANNING && state!=State.RUNNING)return;
    try {
      if(io!=null) {
        if(!io.isDone())return;
        Object value=io.join(); int kind=ioKind;io=null;ioKind=0;
        if(kind==1) {regions.addAll((List<String>)value);listed=true;setDirty();}
        if(kind==2) {for(long key:(List<Long>)value)include(key);regionIndex++;setDirty();}
        if(kind==3) {
          var saved=(Optional<CompoundTag>)value;
          if(saved.isEmpty() || !full(saved.get())) {advance(level,false);return;}
          ticket=chunks.get(index);
          level.getChunkSource().chunkMap.getDistanceManager().addTicket(TICKET,new ChunkPos(ticket),READ_LEVEL,ticket);
          return;
        }
        if(kind==4) {advance(level,true);return;}
      }
      if(state==State.SCANNING) {
        Path path=level.getServer().getWorldPath(LevelResource.ROOT).resolve("region");
        if(!listed) {ioKind=1;io=CompletableFuture.supplyAsync(()->regions(path),Util.ioPool());return;}
        if(regionIndex<regions.size()) {
          Path file=path.resolve(regions.get(regionIndex)); ioKind=2;
          io=CompletableFuture.supplyAsync(()->header(file),Util.ioPool());return;
        }
        state=State.RUNNING;resume=state;setDirty();return;
      }
      if(index>=chunks.size()) {
        state=State.COMPLETED;release(level);setDirty();notifyOwner(level,status());return;
      }
      long key=chunks.get(index); var pos=new ChunkPos(key);
      if(WorldData.get(level).protection.containsKey(key)) {advance(level,false);return;}
      if(active==null) {
        active=level.getChunkSource().getChunkNow(pos.x,pos.z);
        if(active==null) {
          if(ticket==null) {ioKind=3;io=level.getChunkSource().chunkMap.read(pos);return;}
          var future=level.getChunkSource().getChunkFuture(pos.x,pos.z,ChunkStatus.EMPTY,false);
          if(!future.isDone())return;
          var result=future.join().left();
          if(result.isEmpty()) {if(++waiting>200)throw new IllegalStateException("Chunk read unavailable: "+pos);return;}
          ChunkAccess read=result.get(); if(read instanceof ImposterProtoChunk wrapper)read=wrapper.getWrapped();
          if(!(read instanceof LevelChunk found))throw new IllegalStateException("Expected an already-generated FULL chunk: "+pos);
          active=found;
        }
        if(ticket==null) {ticket=key;level.getChunkSource().chunkMap.getDistanceManager().addTicket(TICKET,pos,READ_LEVEL,key);}
      }
      var journal=OreRegenChunk.get(active);
      if(!id.equals(journal.job)) {
        if(plan==null)plan=new OreRegenPlan(level,active,level.getSeed()^id.getMostSignificantBits()^key*341873128712L);
        if(!plan.step())return;
        journal.begin(id,plan.changes());plan=null;active.setUnsaved(true);return;
      }
      long deadline=System.nanoTime()+WRITE_NANOS;
      int budget=WRITE_BUDGET;
      while(!journal.done && journal.next<journal.changes.size() && budget-->0 && System.nanoTime()<deadline) {
        if(apply(level,active,journal.changes.get(journal.next),owner))journal.placed++;
        journal.next++;active.setUnsaved(true);
      }
      if(journal.done || journal.next>=journal.changes.size()) {
        journal.done=true;journal.changes.clear();journal.next=0;active.setUnsaved(true);
        level.getChunkSource().chunkMap.write(pos,ChunkSerializer.write(level,active));
        ioKind=4;io=CompletableFuture.runAsync(level.getChunkSource().chunkMap::flushWorker,Util.ioPool());
      }
    } catch(Exception failure) {
      error=failure.toString();resume=state;state=State.PAUSED;io=null;ioKind=0;release(level);setDirty();
      org.slf4j.LoggerFactory.getLogger("automatons.ore_sweep").error("Ore sweep paused",failure);
      notifyOwner(level,status()+" Use /automatons oreregen resume after resolving the problem.");
    }
  }
  private void notifyOwner(ServerLevel level,String text) {
    if(owner!=null) {var player=level.getServer().getPlayerList().getPlayer(owner);if(player!=null)player.sendSystemMessage(Component.literal(text));}
  }
  public static OreRegen load(CompoundTag n) {
    var d=new OreRegen();
    d.id=n.hasUUID("Id")?n.getUUID("Id"):null;d.owner=n.hasUUID("Owner")?n.getUUID("Owner"):new UUID(0,0);
    d.error=n.getString("Error");
    try {d.state=State.valueOf(n.getString("State"));d.resume=State.valueOf(n.getString("Resume"));}
    catch(IllegalArgumentException ignored) {d.state=State.PAUSED;d.error="Unknown saved ore-sweep state";}
    // A world reopen never starts terrain changes until an operator explicitly resumes.
    if(d.state==State.SCANNING || d.state==State.RUNNING) {d.resume=d.state;d.state=State.PAUSED;d.error="Paused after world reload; use /automatons oreregen resume.";}
    d.listed=n.getBoolean("Listed");d.regionIndex=n.getInt("RegionIndex");d.index=n.getInt("Index");
    d.processed=n.getInt("Processed");d.skipped=n.getInt("Skipped");d.placed=n.getLong("Placed");
    for(var t:n.getList("Regions",8))d.regions.add(t.getAsString());
    for(long key:n.getLongArray("Chunks"))d.include(key);
    return d;
  }
  @Override public CompoundTag save(CompoundTag n) {
    n.putInt("Version",1);n.putString("State",state.name());n.putString("Resume",resume.name());n.putString("Error",error);
    if(id!=null)n.putUUID("Id",id);if(owner!=null)n.putUUID("Owner",owner);
    n.putBoolean("Listed",listed);n.putInt("RegionIndex",regionIndex);n.putInt("Index",index);
    n.putInt("Processed",processed);n.putInt("Skipped",skipped);n.putLong("Placed",placed);
    var files=new ListTag();regions.forEach(s->files.add(StringTag.valueOf(s)));n.put("Regions",files);
    n.putLongArray("Chunks",chunks.stream().mapToLong(Long::longValue).toArray());return n;
  }
  @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
    if(event.phase==TickEvent.Phase.END) {
      var l=event.getServer().overworld();get(l).step(l);OreRegenMap.get(l).importStep(l);
    }
  }
  @SubscribeEvent public static void loadChunk(ChunkEvent.Load event) {
    if(event.getLevel() instanceof ServerLevel l && l.dimension()==Level.OVERWORLD && event.getChunk() instanceof LevelChunk c) {
      LOADED.computeIfAbsent(l,k->new HashSet<>()).add(c.getPos().toLong());
      var receipt=OreRegenChunk.get(c);
      if(receipt.job!=null && receipt.done)OreRegenMap.get(l).completed(c.getPos());
    }
  }
  @SubscribeEvent public static void unloadChunk(ChunkEvent.Unload event) {
    if(event.getLevel() instanceof ServerLevel l) {var entries=LOADED.get(l);if(entries!=null)entries.remove(event.getChunk().getPos().toLong());}
  }
  @SubscribeEvent public static void stop(net.minecraftforge.event.server.ServerStoppingEvent event) {
    var l=event.getServer().overworld();get(l).release(l);LOADED.clear();
  }
}
