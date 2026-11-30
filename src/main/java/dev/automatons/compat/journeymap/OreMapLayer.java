package dev.automatons.compat.journeymap;

import com.mojang.blaze3d.platform.NativeImage;
import dev.automatons.*;
import java.nio.file.*;
import java.util.*;
import journeymap.api.v2.client.IClientAPI;
import journeymap.api.v2.client.display.ImageOverlay;
import journeymap.api.v2.client.fullscreen.*;
import journeymap.api.v2.client.model.MapImage;
import journeymap.api.v2.common.Context;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.*;
import net.minecraftforge.fml.loading.FMLPaths;

/** Viewport-only images: at most 256 tiles, never one map object per world chunk. */
final class OreMapLayer {
  private record Tile(ImageOverlay overlay, ResourceLocation texture, long[] bits) {}
  private final Map<Long,Tile> tiles=new HashMap<>();
  private final IClientAPI api;
  private boolean enabled=readEnabled(), visible;
  private String view="", note="";
  private int serial;
  private long nextRequest;
  private IThemeButton button;
  OreMapLayer(IClientAPI api) {this.api=api;}

  private static Path preferences() {return FMLPaths.CONFIGDIR.get().resolve("automatons-journeymap.properties");}
  private static Properties read() {
    var p=new Properties();
    if(Files.isRegularFile(preferences()))try(var in=Files.newBufferedReader(preferences())) {p.load(in);}
    catch(java.io.IOException e) {log().warn("Cannot read ore map preference",e);}
    return p;
  }
  private static org.slf4j.Logger log() {return org.slf4j.LoggerFactory.getLogger("automatons.journeymap");}
  private static boolean readEnabled() {return Boolean.parseBoolean(read().getProperty("oreCoverage","true"));}
  void addButton(ThemeButtonDisplay display) {
    button=display.addThemeToggleButton("Ore Regen On","Ore Regen Off",
        new ResourceLocation("minecraft","textures/item/diamond.png"),enabled,b->{
          enabled=!enabled;b.setToggled(enabled);
          var p=read();p.setProperty("oreCoverage",Boolean.toString(enabled));
          try(var out=Files.newBufferedWriter(preferences())) {p.store(out,"Automatons JourneyMap visibility");}
          catch(java.io.IOException e) {log().warn("Cannot save ore map preference",e);}
          clear();
        });
    button.setTooltip("Ore Regen On/Off","Cyan chunks: at least one completed ore-regeneration pass.",
        "Includes Lumite. Skipped or unfinished chunks are not marked.",
        "Display only: never starts, pauses or cancels regeneration.");
  }
  void tick() {
    var mc=Minecraft.getInstance();var state=api.getUIState(Context.UI.Fullscreen);
    if(!enabled || state==null || !state.active || !Level.OVERWORLD.equals(state.dimension)) {
      if(visible || !tiles.isEmpty())clear();return;
    }
    var b=state.blockBounds;
    int x=(int)Math.floor(b.minX/512),z=(int)Math.floor(b.minZ/512);
    int width=(int)Math.ceil(b.maxX/512)-x,height=(int)Math.ceil(b.maxZ/512)-z;
    var query=new OreRegenMap.Query(serial,x,z,width,height);
    if(!query.valid()) {
      if(visible || !tiles.isEmpty())clear();
      note="Ore Regen: zoom in to see completed chunks";return;
    }
    String key=x+":"+z+":"+width+":"+height;
    if(!key.equals(view)) {clear();view=key;}
    visible=true;
    long now=Util.getMillis();
    if(now>=nextRequest && mc.getConnection()!=null
        && Network.CHANNEL.isRemotePresent(mc.getConnection().getConnection())) {
      nextRequest=now+5000;
      Network.CHANNEL.sendToServer(new OreRegenMap.Query(serial,x,z,width,height));
    }
  }
  void receive(CompoundTag n) {
    if(!enabled || !visible || n.getInt("Serial")!=serial
        || !Level.OVERWORLD.location().toString().equals(n.getString("Dimension")))return;
    note="Ore Regen: "+n.getLong("Total")+" completed chunks"
        +(n.getBoolean("Importing")?" (reading earlier coverage...)":"");
    if(!n.getString("Error").isBlank())note="Ore Regen: "+n.getString("Error");
    Set<Long> keep=new HashSet<>();
    for(var tag:n.getList("Tiles",10)) {
      if(keep.size()>=OreRegenMap.MAX_SIDE*OreRegenMap.MAX_SIDE)break;
      var t=(CompoundTag)tag;long key=t.getLong("Region");long[] words=t.getLongArray("Bits");
      if(words.length>16)continue;
      keep.add(key);var old=tiles.get(key);
      if(old!=null && Arrays.equals(old.bits,words))continue;
      if(old!=null)remove(old);
      var bits=BitSet.valueOf(words);var image=new NativeImage(128,128,true);
      for(int bit=bits.nextSetBit(0);bit>=0 && bit<1024;bit=bits.nextSetBit(bit+1)) {
        int px=(bit%32)*4,pz=(bit/32)*4;
        for(int dz=0;dz<4;dz++)for(int dx=0;dx<4;dx++)
          image.setPixelRGBA(px+dx,pz+dz,(dx==0 || dz==0?0x90:0x38)<<24 | 0xE8D53E);
      }
      var texture=Minecraft.getInstance().getTextureManager().register("automatons_ore_map",new DynamicTexture(image));
      var region=new ChunkPos(key);int bx=region.x*512,bz=region.z*512;
      var overlay=new ImageOverlay(Automatons.ID,new BlockPos(bx,0,bz),new BlockPos(bx+512,0,bz+512),
          new MapImage(texture,128,128).setBlur(false));
      overlay.setDimension(Level.OVERWORLD).setActiveUIs(Context.UI.Fullscreen).setDisplayOrder(-10)
          .setOverlayGroupName("Ore regeneration coverage");
      // Tile bounds include transparent unprocessed cells: no misleading whole-tile hover title.
      tiles.put(key,new Tile(overlay,texture,words.clone()));
      try {api.show(overlay);}catch(Exception e) {log().warn("Cannot show ore coverage",e);}
    }
    tiles.entrySet().removeIf(e->{if(keep.contains(e.getKey()))return false;remove(e.getValue());return true;});
  }
  void draw(journeymap.api.v2.client.event.FullscreenRenderEvent event) {
    if(enabled && !note.isEmpty() && Level.OVERWORLD.equals(event.getFullscreen().getUiState().dimension)) {
      var mc=Minecraft.getInstance();
      event.getGraphics().drawString(mc.font,note,8,44,0x81E5F0,true);
    }
  }
  private void remove(Tile tile) {api.remove(tile.overlay);Minecraft.getInstance().getTextureManager().release(tile.texture);}
  void clear() {tiles.values().forEach(this::remove);tiles.clear();visible=false;view="";note="";serial++;nextRequest=0;}

  void review(int stage,IThemeButton automaton) {
    if(button==null)throw new IllegalStateException("Missing ore toggle");
    if(stage==0) {
      if(button.getButton().getX()!=automaton.getButton().getX()
          || button.getButton().getY()>=automaton.getButton().getY())
        throw new IllegalStateException("Ore toggle is not directly above Automaton toggle");
      if(!enabled || tiles.isEmpty() || tiles.values().stream().anyMatch(t->!api.exists(t.overlay)))
        throw new IllegalStateException("Missing ore coverage images");
      button.getButton().onPress();
      if(enabled || readEnabled() || !tiles.isEmpty())throw new IllegalStateException("Ore hide/persistence failed");
    } else if(stage==1) {
      button.getButton().onPress();
      if(!enabled || !readEnabled())throw new IllegalStateException("Ore show/persistence failed");
    } else if(stage==2 && tiles.isEmpty())throw new IllegalStateException("Ore coverage did not return");
  }
}
