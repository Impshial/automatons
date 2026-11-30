package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.OreConfiguration;
import net.minecraft.world.level.levelgen.placement.*;
import net.minecraft.world.ticks.ProtoChunkTicks;
import net.minecraftforge.common.Tags;

/** Run actual biome ore features on private block palettes. Never rerun terrain or structures. */
public final class OreRegenPlan {
  private final ServerLevel level;
  private final ProtoChunk before, preview;
  private final WorldGenRegion region;
  private final List<PlacedFeature> features;
  private final RandomSource random;
  private int feature, scan;
  private final List<OreRegenChunk.Change> changes=new ArrayList<>();
  public static final int SCAN_BUDGET=4096;

  public static boolean oreFeature(PlacedFeature placed) {
    var configured=placed.feature().value();
    if(configured.config() instanceof LumiteConfiguration) return true;
    return (configured.feature()==Feature.ORE || configured.feature()==Feature.SCATTERED_ORE)
        && configured.config() instanceof OreConfiguration ore
        && !ore.targetStates.isEmpty() && ore.targetStates.stream().allMatch(t->t.state.is(Tags.Blocks.ORES));
  }
  public static List<PlacedFeature> features(LevelChunk chunk) {
    Set<Holder<Biome>> biomes=new LinkedHashSet<>();
    for(var section:chunk.getSections()) section.getBiomes().getAll(biomes::add);
    Set<PlacedFeature> result=new LinkedHashSet<>();
    for(var biome:biomes) for(var step:biome.value().getGenerationSettings().features())
      for(var entry:step) if(oreFeature(entry.value())) result.add(entry.value());
    return List.copyOf(result);
  }
  private static ProtoChunk copy(ServerLevel level, LevelChunk chunk) {
    var sections=Arrays.stream(chunk.getSections())
        .map(s->{
          var biomes=s.getBiomes().recreate();
          for(int x=0;x<4;x++)for(int y=0;y<4;y++)for(int z=0;z<4;z++)biomes.set(x,y,z,s.getBiomes().get(x,y,z));
          // A saved single-value palette needs its own resize callback, not the source's.
          var blocks=new PalettedContainer<>(Block.BLOCK_STATE_REGISTRY,s.getBlockState(0,0,0),PalettedContainer.Strategy.SECTION_STATES);
          for(int x=0;x<16;x++)for(int y=0;y<16;y++)for(int z=0;z<16;z++)blocks.set(x,y,z,s.getBlockState(x,y,z));
          return new LevelChunkSection(blocks,biomes);
        })
        .toArray(LevelChunkSection[]::new);
    var result=new ProtoChunk(chunk.getPos(),UpgradeData.EMPTY,sections,new ProtoChunkTicks<>(),new ProtoChunkTicks<>(),
        level,level.registryAccess().registryOrThrow(Registries.BIOME),null);
    result.setStatus(ChunkStatus.FEATURES);
    Heightmap.primeHeightmaps(result,EnumSet.allOf(Heightmap.Types.class));
    return result;
  }
  public OreRegenPlan(ServerLevel level, LevelChunk chunk, long seed) {
    this.level=level; before=copy(level,chunk); preview=copy(level,chunk);
    features=features(chunk); random=RandomSource.create(seed);
    var chunks=new ArrayList<ChunkAccess>(); var center=chunk.getPos();
    for(int z=center.z-1;z<=center.z+1;z++) for(int x=center.x-1;x<=center.x+1;x++) {
      if(x==center.x && z==center.z) chunks.add(preview);
      else {
        var empty=new ProtoChunk(new ChunkPos(x,z),UpgradeData.EMPTY,level,level.registryAccess().registryOrThrow(Registries.BIOME),null);
        empty.setStatus(ChunkStatus.FEATURES); chunks.add(empty);
      }
    }
    region=new WorldGenRegion(level,chunks,ChunkStatus.FEATURES,0) {
      @Override public long getSeed() { return seed; }
      @Override public boolean ensureCanWrite(BlockPos pos) {
        return new ChunkPos(pos).equals(center) && !isOutsideBuildHeight(pos);
      }
      @Override public Holder<Biome> getUncachedNoiseBiome(int x,int y,int z) {
        return preview.getNoiseBiome(Math.max(center.x*4,Math.min(center.x*4+3,x)),y,
            Math.max(center.z*4,Math.min(center.z*4+3,z)));
      }
      @Override public int getHeight(Heightmap.Types type,int x,int z) {
        return preview.getHeight(type,x&15,z&15)+1;
      }
    };
  }
  /** One configured feature or one block section per tick, before any real-world changes. */
  public boolean step() {
    if(feature<features.size()) {
      var original=features.get(feature++);
      // Check the saved terrain's actual biome. A generator override (notably superflat)
      // must not substitute its synthetic biome settings for this explicit ore-only sweep.
      List<PlacementModifier> modifiers=new ArrayList<>();
      for(var modifier:original.placement()) {
        if(modifier instanceof BiomeFilter) modifiers.add(new PlacementFilter() {
          @Override protected boolean shouldPlace(PlacementContext context,RandomSource random,BlockPos pos) {
            return region.getBiome(pos).value().getGenerationSettings().hasFeature(original);
          }
          @Override public PlacementModifierType<?> type() { return PlacementModifierType.BIOME_FILTER; }
        });
        else modifiers.add(modifier);
      }
      new PlacedFeature(original.feature(),modifiers).place(region,level.getChunkSource().getGenerator(),random,
          new BlockPos(preview.getPos().getMinBlockX(),0,preview.getPos().getMinBlockZ()));
      return false;
    }
    int end=Math.min(scan+SCAN_BUDGET,level.getHeight()*256);
    for(;scan<end;scan++) {
      var p=new BlockPos(preview.getPos().getMinBlockX()+(scan&15),level.getMinBuildHeight()+(scan>>8),
          preview.getPos().getMinBlockZ()+((scan>>4)&15));
      var old=before.getBlockState(p); var replacement=preview.getBlockState(p);
      if(old!=replacement && replacement.is(Tags.Blocks.ORES) && !old.is(Tags.Blocks.ORES)
          && !old.isAir() && !old.hasBlockEntity() && old.getFluidState().isEmpty())
        changes.add(new OreRegenChunk.Change(p,old,replacement));
    }
    return scan>=level.getHeight()*256;
  }
  public List<OreRegenChunk.Change> changes() { return List.copyOf(changes); }
}
