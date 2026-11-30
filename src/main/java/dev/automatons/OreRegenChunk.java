package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraftforge.common.capabilities.*;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Candidates and their cursor save with the changed chunk, so a reload cannot repeat a pass. */
@AutoRegisterCapability
@Mod.EventBusSubscriber(modid=Automatons.ID)
public final class OreRegenChunk implements ICapabilitySerializable<CompoundTag> {
  public record Change(BlockPos pos, BlockState before, BlockState after) {}
  public UUID job;
  public int next, placed;
  public boolean done;
  public final List<Change> changes = new ArrayList<>();
  private static final Capability<OreRegenChunk> CAP = CapabilityManager.get(new CapabilityToken<>() {});
  private final LazyOptional<OreRegenChunk> optional = LazyOptional.of(() -> this);

  public static OreRegenChunk get(LevelChunk c) {
    return c.getCapability(CAP).orElseThrow(() -> new IllegalStateException("Missing ore sweep journal"));
  }
  public void begin(UUID id, List<Change> candidates) {
    job=id; next=0; placed=0; done=false; changes.clear(); changes.addAll(candidates);
  }
  @Override public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
    return cap==CAP ? optional.cast() : LazyOptional.empty();
  }
  @Override public CompoundTag serializeNBT() {
    var n=new CompoundTag(); if(job!=null)n.putUUID("Job",job);
    n.putInt("Next",next); n.putInt("Placed",placed); n.putBoolean("Done",done);
    var list=new ListTag();
    for(var c:changes) {var t=new CompoundTag(); t.putLong("Pos",c.pos.asLong());
      t.put("Before",NbtUtils.writeBlockState(c.before)); t.put("After",NbtUtils.writeBlockState(c.after)); list.add(t);}
    n.put("Changes",list); return n;
  }
  @Override public void deserializeNBT(CompoundTag n) {
    job=n.hasUUID("Job")?n.getUUID("Job"):null; next=n.getInt("Next"); placed=n.getInt("Placed"); done=n.getBoolean("Done");
    changes.clear();
    for(var t:n.getList("Changes",10)) {var c=(CompoundTag)t;
      changes.add(new Change(BlockPos.of(c.getLong("Pos")),
          NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(),c.getCompound("Before")),
          NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(),c.getCompound("After"))));}
    next=Math.max(0,Math.min(next,changes.size()));
  }
  @SubscribeEvent public static void attach(AttachCapabilitiesEvent<LevelChunk> event) {
    var data=new OreRegenChunk(); event.addCapability(Automatons.id("ore_sweep"),data); event.addListener(data.optional::invalidate);
  }
}
