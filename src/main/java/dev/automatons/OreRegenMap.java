package dev.automatons;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.Util;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraftforge.network.*;

/** Durable, cumulative completion coverage. Map requests never read or load terrain. */
public final class OreRegenMap extends SavedData {
  public static final int MAX_SIDE = 16, QUERY_TICKS = 10;
  private final Map<Long, BitSet> regions = new HashMap<>();
  private long total;
  private boolean imported, listed;
  private final List<Long> pending = new ArrayList<>();
  private int cursor;
  private transient CompletableFuture<?> io;
  private transient boolean listing;
  private transient long retryAt;
  private String error = "";
  private static final Map<ServerPlayer, Long> nextQuery = new WeakHashMap<>();
  public record Query(int serial, int x, int z, int width, int height) {
    public boolean valid() {
      return Math.abs((long)x) <= 60_000 && Math.abs((long)z) <= 60_000
          && width > 0 && height > 0 && width <= MAX_SIDE && height <= MAX_SIDE;
    }
  }
  public static OreRegenMap get(ServerLevel level) {
    return level.getServer().overworld().getDataStorage().computeIfAbsent(
        OreRegenMap::load, OreRegenMap::new, "automatons_ore_map");
  }
  public static void register() {
    Network.CHANNEL.registerMessage(8, Query.class,
        (q,b)->{b.writeInt(q.serial);b.writeInt(q.x);b.writeInt(q.z);b.writeInt(q.width);b.writeInt(q.height);},
        b->new Query(b.readInt(),b.readInt(),b.readInt(),b.readInt(),b.readInt()), (q,ctx)-> {
          var c=ctx.get(); c.enqueueWork(()-> {
            var p=c.getSender(); if(p==null || !q.valid())return;
            long now=p.server.overworld().getGameTime();
            if(now<nextQuery.getOrDefault(p,Long.MIN_VALUE))return;
            nextQuery.put(p,now+QUERY_TICKS);
            Network.CHANNEL.send(PacketDistributor.PLAYER.with(()->p),
                new Network.ClientData(12,0,get(p.serverLevel()).snapshot(q)));
          }); c.setPacketHandled(true);
        }, Optional.of(NetworkDirection.PLAY_TO_SERVER));
  }
  public void completed(ChunkPos chunk) {
    long region=ChunkPos.asLong(chunk.x>>5,chunk.z>>5);
    var bits=regions.computeIfAbsent(region,k->new BitSet(1024));
    int bit=(chunk.x&31)+(chunk.z&31)*32;
    if(!bits.get(bit)) {bits.set(bit);total++;setDirty();}
  }
  public boolean contains(ChunkPos chunk) {
    var bits=regions.get(ChunkPos.asLong(chunk.x>>5,chunk.z>>5));
    return bits!=null && bits.get((chunk.x&31)+(chunk.z&31)*32);
  }
  public void importReceipt(ChunkPos pos, CompoundTag receipt) {
    if(receipt.hasUUID("Job") && receipt.getBoolean("Done"))completed(pos);
  }
  public CompoundTag snapshot(Query q) {
    var n=new CompoundTag(); n.putInt("Serial",q.serial);
    n.putString("Dimension",Level.OVERWORLD.location().toString());
    n.putLong("Total",total); n.putBoolean("Importing",!imported);n.putString("Error",error);
    var tiles=new ListTag();n.put("Tiles",tiles);
    if(!q.valid())return n;
    for(int z=q.z;z<q.z+q.height;z++)for(int x=q.x;x<q.x+q.width;x++) {
      long key=ChunkPos.asLong(x,z);var bits=regions.get(key);
      if(bits!=null && !bits.isEmpty()) {var t=new CompoundTag();t.putLong("Region",key);
        t.putLongArray("Bits",bits.toLongArray());tiles.add(t);}
    }
    return n;
  }
  /** One-time upgrade of surviving 0.14.6 receipts. Async NBT reads, no chunk tickets. */
  @SuppressWarnings("unchecked")
  public void importStep(ServerLevel level) {
    if(imported || level.getGameTime()%2!=0 || level.getGameTime()<retryAt)return;
    try {
      if(io!=null) {
        if(!io.isDone())return;
        Object value=io.join();io=null;
        if(listing) {pending.addAll((List<Long>)value);listed=true;listing=false;}
        else {
          var saved=(Optional<CompoundTag>)value;
          saved.ifPresent(n->importReceipt(new ChunkPos(pending.get(cursor)),
              n.getCompound("ForgeCaps").getCompound("automatons:ore_sweep")));
          cursor++;
        }
        error="";setDirty();return;
      }
      if(!listed) {
        if(OreRegen.get(level).id==null) {imported=true;setDirty();return;}
        Path path=level.getServer().getWorldPath(LevelResource.ROOT).resolve("region");
        listing=true;io=CompletableFuture.supplyAsync(()-> {
          if(!Files.isDirectory(path))return List.<Long>of();
          try(var files=Files.list(path)) {
            return files.filter(p->p.getFileName().toString().matches("r\\.-?\\d+\\.-?\\d+\\.mca"))
                .sorted().flatMap(p->OreRegen.header(p).stream()).toList();
          } catch(java.io.IOException e) {throw new CompletionException(e);}
        },Util.ioPool());return;
      }
      if(cursor>=pending.size()) {imported=true;pending.clear();cursor=0;setDirty();return;}
      io=level.getChunkSource().chunkMap.read(new ChunkPos(pending.get(cursor)));
    } catch(Exception e) {
      io=null;error="Previous ore coverage import waiting for readable region data.";
      retryAt=level.getGameTime()+200;
      org.slf4j.LoggerFactory.getLogger("automatons.ore_map").warn(error,e);
    }
  }
  public static OreRegenMap load(CompoundTag n) {
    var d=new OreRegenMap();d.imported=n.getBoolean("Imported");d.listed=n.getBoolean("Listed");
    for(var tag:n.getList("Regions",10)) {
      var t=(CompoundTag)tag;var bits=BitSet.valueOf(t.getLongArray("Bits"));bits.clear(1024,Math.max(1024,bits.length()));
      if(!bits.isEmpty()) {d.regions.put(t.getLong("Region"),bits);d.total+=bits.cardinality();}
    }
    for(long key:n.getLongArray("Pending"))d.pending.add(key);
    d.cursor=Math.max(0,Math.min(n.getInt("Cursor"),d.pending.size()));return d;
  }
  @Override public CompoundTag save(CompoundTag n) {
    n.putBoolean("Imported",imported);n.putBoolean("Listed",listed);n.putInt("Cursor",cursor);
    n.putLongArray("Pending",pending.stream().mapToLong(Long::longValue).toArray());
    var list=new ListTag();regions.forEach((key,bits)-> {var t=new CompoundTag();
      t.putLong("Region",key);t.putLongArray("Bits",bits.toLongArray());list.add(t);});
    n.put("Regions",list);return n;
  }
}
