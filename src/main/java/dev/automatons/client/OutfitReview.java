package dev.automatons.client;

import com.google.gson.*;
import dev.automatons.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

/** Opt-in packaged-client checks on the disposable lab world only. */
public final class OutfitReview {
  private static int ticks;
  private static volatile Map<UUID, CompoundTag> expected = Map.of();
  private static volatile Map<UUID, CompoundTag> bodies = Map.of();
  private static CompoundTag originalBody;
  private static volatile List<UUID> farmIds = List.of(), jobIds = List.of();
  private static volatile String failure;
  private static int multiplayerStage;
  private static volatile int unloadStage;
  private static CompoundTag originalFarm;
  private static boolean connecting;
  private static String observedPhase = "";

  private static void server(java.util.function.Consumer<ServerPlayer> action) {
    var mc = Minecraft.getInstance();
    mc.getSingleplayerServer().execute(() -> {
      try { action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID())); }
      catch (Exception e) { failure = e.toString(); e.printStackTrace(); }
    });
  }

  private static void check(boolean condition, String message) {
    if (!condition) throw new IllegalStateException(message);
  }

  private static Lumberton spawn(ServerPlayer p, int job, int index) {
    var w = (job == 13 ? Automatons.GUARDINGTON : Automatons.LUMBERTON).get().create(p.level());
    if(Boolean.getBoolean("automatons.characterNetwork") && job!=13)w.appearance(WorkerAppearance.initial(index*314159L+7));
    w.owner = p.getUUID(); w.setNoAi(true); w.showNames(false);
    w.setJob(job); w.setPos(-10 + index%7*3,64,-5+index/7*4);
    p.serverLevel().addFreshEntity(w);
    return w;
  }

  private static void setup(ServerPlayer p) {
    var l = p.serverLevel();
    l.setDayTime(6000); l.setWeatherParameters(6000,0,false,false);
    p.getServer().setDifficulty(net.minecraft.world.Difficulty.PEACEFUL,true);
    for(var w:l.getEntitiesOfClass(Lumberton.class,new net.minecraft.world.phys.AABB(-25,55,-25,25,85,25)))w.discard();
    for(var b:BlockPos.betweenClosed(new BlockPos(-16,63,-12),new BlockPos(16,69,14)))
      l.setBlock(b,b.getY()==63?Blocks.GRASS_BLOCK.defaultBlockState():Blocks.AIR.defaultBlockState(),18);
    var sites = new Station[3];
    for(int i=0;i<3;i++) {
      var pos = new BlockPos(-6+i*5,64,10);
      l.setBlock(pos,Automatons.TOTEM.get().defaultBlockState(),3);
      sites[i]=(Station)l.getBlockEntity(pos); sites[i].owner=p.getUUID();
      sites[i].purpose=i==2?WorksitePurpose.LUMBER:WorksitePurpose.FARM;
    }
    var looks = new LinkedHashMap<UUID,CompoundTag>(); var farms = new ArrayList<UUID>(); var jobs = new ArrayList<UUID>();
    for(int i=0;i<6;i++) {
      var w=spawn(p,0,i); w.assign(sites[0]); farms.add(w.getUUID()); looks.put(w.getUUID(),w.activeOutfit());
    }
    for(int job=1;job<=14;job++) {
      var w=spawn(p,job,job+5); jobs.add(w.getUUID()); looks.put(w.getUUID(),w.activeOutfit());
    }
    // Exercise actual assignment calls on a server entity while its client is tracking it.
    var w=(Lumberton)l.getEntity(farms.get(0)); var original=w.activeOutfit();
    w.assign(sites[1]);check(w.activeOutfit().equals(original),"New farm rerolled outfit");
    w.assign(sites[2]);check(w.job()==1,"Lumber assignment failed");
    w.assign(sites[1]);check(w.activeOutfit().equals(original),"Returning farm rerolled outfit");
    System.out.println("OUTFIT_REAL_ASSIGNMENT_RETURN_PASS");
    var legacy=spawn(p,5,20); var saved=new CompoundTag();legacy.addAdditionalSaveData(saved);saved.remove("Outfits");legacy.readAdditionalSaveData(saved);
    check(!legacy.activeOutfit().isEmpty(),"Legacy migration missing");looks.put(legacy.getUUID(),legacy.activeOutfit());
    farmIds=List.copyOf(farms); jobIds=List.copyOf(jobs); expected=Map.copyOf(looks);
    writeExpected();
    if(Boolean.getBoolean("automatons.outfitHost")) {
      Minecraft.getInstance().getSingleplayerServer().setUsesAuthentication(false);
      check(Minecraft.getInstance().getSingleplayerServer().publishServer(net.minecraft.world.level.GameType.CREATIVE,false,25577),"Cannot open disposable LAN server");
      writeMarker("outfit-phase.txt","initial");
      System.out.println("OUTFIT_LAN_READY port=25577");
    }
    p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);p.connection.teleport(0,66,9,180,15);
  }

  private static void writeExpected() {
    if(Boolean.getBoolean("automatons.characterNetwork")) {
      var found=new LinkedHashMap<UUID,CompoundTag>();var level=Minecraft.getInstance().getSingleplayerServer().overworld();
      for(var id:expected.keySet())if(level.getEntity(id) instanceof Lumberton w)found.put(id,w.appearance());bodies=Map.copyOf(found);
    }
    var root=new JsonObject();var outfits=new JsonObject();var appearances=new JsonObject();bodies.forEach((id,n)->appearances.addProperty(id.toString(),n.toString()));root.add("appearances",appearances);
    expected.forEach((id,tag)->outfits.addProperty(id.toString(),tag.toString()));root.add("outfits",outfits);
    var farms=new JsonArray();farmIds.forEach(id->farms.add(id.toString()));root.add("farms",farms);
    var jobs=new JsonArray();jobIds.forEach(id->jobs.add(id.toString()));root.add("jobs",jobs);
    try { Files.writeString(Minecraft.getInstance().gameDirectory.toPath().resolve("outfit-expectations.json"),root.toString()); }
    catch(Exception e) {throw new IllegalStateException(e);}
  }

  private static void reload(ServerPlayer p) {
    try {
      var root=JsonParser.parseString(Files.readString(Minecraft.getInstance().gameDirectory.toPath().resolve("outfit-expectations.json"))).getAsJsonObject();
      var looks=new LinkedHashMap<UUID,CompoundTag>();
      for(var entry:root.getAsJsonObject("outfits").entrySet()) {
        var id=UUID.fromString(entry.getKey());var outfit=TagParser.parseTag(entry.getValue().getAsString());
        check(p.serverLevel().getEntity(id) instanceof Lumberton,"Worker missing after restart "+id);
        var w=(Lumberton)p.serverLevel().getEntity(id);
        check(w.activeOutfit().equals(outfit),"Restart changed outfit "+id);looks.put(id,outfit);
      }
      farmIds=ids(root.getAsJsonArray("farms"));jobIds=ids(root.getAsJsonArray("jobs"));expected=Map.copyOf(looks);
      System.out.println("OUTFIT_WORLD_RESTART_PASS count="+expected.size());
    } catch(Exception e) {throw new IllegalStateException(e);}
  }

  private static List<UUID> ids(JsonArray array) {
    var ids=new ArrayList<UUID>();array.forEach(e->ids.add(UUID.fromString(e.getAsString())));return List.copyOf(ids);
  }

  private static List<Lumberton> workers(List<UUID> ids) {
    var l=Minecraft.getInstance().level;var result=new ArrayList<Lumberton>();
    for(var id:ids)for(var e:l.entitiesForRendering())if(e.getUUID().equals(id)&&e instanceof Lumberton w)result.add(w);
    return result;
  }

  private static void verifyClient() {
    check(!expected.isEmpty(),"No server expectations");
    var found=workers(new ArrayList<>(expected.keySet()));
    check(found.size()==expected.size(),"Client missing workers "+found.size()+"/"+expected.size());
    for(var w:found)check(w.activeOutfit().equals(expected.get(w.getUUID())),"Client outfit disagrees with server "+w.getUUID());
    for(var w:found)if(bodies.containsKey(w.getUUID()))check(w.appearance().equals(bodies.get(w.getUUID())),"Client body/accessories disagree with server");
    System.out.println("OUTFIT_CLIENT_SYNC_PASS count="+found.size()+" appearances="+bodies.size());
  }

  private static void shot(String name) {
    var mc=Minecraft.getInstance();Screenshot.grab(mc.gameDirectory,"automatons-outfits-"+name+".png",mc.getMainRenderTarget(),c->{});
    System.out.println("OUTFIT_SCREENSHOT "+name);
  }

  public static void tick() {
    var mc=Minecraft.getInstance(); int t=++ticks;
    try {
      if(failure!=null)throw new IllegalStateException(failure);
      if(t==1) {mc.setScreen(null);mc.options.hideGui=false;server(p->{if(Boolean.getBoolean("automatons.outfitReload"))reload(p);else setup(p);});}
      if(t==100) {mc.getToasts().clear();verifyClient();mc.setScreen(new Sheet(workers(farmIds),"Assigned Farmingtons",false));}
      if(t==125)shot(Boolean.getBoolean("automatons.outfitReload")?"farms-after-restart":"farms-front");
      if(t==130)mc.setScreen(new Sheet(workers(farmIds),"Farmington clothing",true));
      if(t==155)shot("farms-back");
      if(t==160)mc.setScreen(new Sheet(workers(jobIds),"Profession outfits",false));
      if(t==185)shot("professions-front");
      if(t==190)mc.setScreen(new Sheet(workers(jobIds),"Profession outfits",true));
      if(t==215)shot("professions-back");
      if(t>=225 && Boolean.getBoolean("automatons.outfitHost")) {
        if(t%20==0) multiplayerHost();
        if(t>6000)throw new IllegalStateException("Observer did not finish");
      } else if(t>=225 && Boolean.getBoolean("automatons.outfitReload")) {
        if(t==225) {mc.setScreen(null);server(p->{
          p.serverLevel().setDefaultSpawnPos(new BlockPos(1024,64,1024),0);
          p.connection.teleport(1024,72,1024,180,0);unloadStage=1;
        });}
        if(t%20==0 && unloadStage==1)server(p->{
          if(expected.keySet().stream().allMatch(id->p.serverLevel().getEntity(id)==null)) {
            System.out.println("OUTFIT_ACTUAL_CHUNK_UNLOAD_PASS count="+expected.size());
            p.serverLevel().setDefaultSpawnPos(new BlockPos(0,64,0),0);
            p.connection.teleport(0,66,9,180,15);unloadStage=2;
          }
        });
        if(t%20==0 && unloadStage==2 && workers(new ArrayList<>(expected.keySet())).size()==expected.size()) {
          verifyClient();server(p->{
            for(var entry:expected.entrySet())check(p.serverLevel().getEntity(entry.getKey()) instanceof Lumberton w && w.activeOutfit().equals(entry.getValue()),"Chunk reload changed outfit");
            System.out.println("OUTFIT_ACTUAL_CHUNK_RELOAD_PASS count="+expected.size());unloadStage=3;
          });
        }
        if(unloadStage==3){System.out.println("OUTFIT_REVIEW_COMPLETE");mc.stop();}
        if(t>4000)throw new IllegalStateException("Chunk unload/reload timed out at "+unloadStage);
      } else if(t==225){verifyClient();System.out.println("OUTFIT_REVIEW_COMPLETE");mc.setScreen(null);mc.stop();}
    } catch(Exception e) {System.out.println("OUTFIT_REVIEW_FAILED "+e);e.printStackTrace();mc.stop();}
  }

  private static Path directory() {return Minecraft.getInstance().gameDirectory.toPath();}
  private static void writeMarker(String name,String text) {
    try {Files.writeString(directory().resolve(name),text);}catch(Exception e){throw new IllegalStateException(e);}
  }
  private static void multiplayerHost() {
    var mc=Minecraft.getInstance();
    server(p->{for(var other:p.getServer().getPlayerList().getPlayers())
      if(!other.getUUID().equals(p.getUUID())&&other.distanceToSqr(p)>900)
        other.connection.teleport(0,66,9,180,15);});
    String phase=multiplayerStage==0?"initial":multiplayerStage==1?"changed":"restored";
    if(!Files.exists(directory().resolve("outfit-observer-"+phase+".pass")))return;
    verifyClient();
    if(multiplayerStage==2) {
      System.out.println("OUTFIT_TWO_CLIENTS_LATE_JOIN_AND_JOB_CHANGE_PASS");
      System.out.println("OUTFIT_REVIEW_COMPLETE");mc.setScreen(null);mc.stop();return;
    }
    int next=++multiplayerStage;
    server(p->{
      var w=(Lumberton)p.serverLevel().getEntity(farmIds.get(0));
      if(next==1) {originalFarm=w.activeOutfit();originalBody=w.appearance();}
      if(Boolean.getBoolean("automatons.characterNetwork")) {var n=w.appearance();WorkerAppearance.randomAccessories(n,net.minecraft.util.RandomSource.create(62));w.appearance(next==1?n:originalBody);}
      w.assign((Station)p.serverLevel().getBlockEntity(new BlockPos(next==1?4:-1,64,10)));
      if(next==2)check(w.activeOutfit().equals(originalFarm),"MP return changed original outfit");
      var looks=new LinkedHashMap<>(expected);looks.put(w.getUUID(),w.activeOutfit());expected=Map.copyOf(looks);writeExpected();
      writeMarker("outfit-phase.txt",next==1?"changed":"restored");
    });
  }

  public static void observerTick() {
    var mc=Minecraft.getInstance();++ticks;
    try {
      if(!connecting && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen
          && Files.exists(Path.of(System.getProperty("automatons.outfitObserver")).resolve("outfit-phase.txt"))) {
        connecting=true;
        net.minecraft.client.gui.screens.ConnectScreen.startConnecting(mc.screen,mc,
          net.minecraft.client.multiplayer.resolver.ServerAddress.parseString("127.0.0.1:25577"),
          new net.minecraft.client.multiplayer.ServerData("Outfit review","127.0.0.1:25577",true),false);
      }
      if(mc.level==null||mc.player==null||ticks%20!=0)return;
      Path host=Path.of(System.getProperty("automatons.outfitObserver"));
      String phase=Files.readString(host.resolve("outfit-phase.txt"));
      if(phase.equals(observedPhase))return;
      var root=JsonParser.parseString(Files.readString(host.resolve("outfit-expectations.json"))).getAsJsonObject();
      var appearances=new LinkedHashMap<UUID,CompoundTag>();if(root.has("appearances"))for(var e:root.getAsJsonObject("appearances").entrySet())appearances.put(UUID.fromString(e.getKey()),TagParser.parseTag(e.getValue().getAsString()));bodies=Map.copyOf(appearances);
      var looks=new LinkedHashMap<UUID,CompoundTag>();
      for(var entry:root.getAsJsonObject("outfits").entrySet())looks.put(UUID.fromString(entry.getKey()),TagParser.parseTag(entry.getValue().getAsString()));
      farmIds=ids(root.getAsJsonArray("farms"));jobIds=ids(root.getAsJsonArray("jobs"));expected=Map.copyOf(looks);
      var found=workers(new ArrayList<>(expected.keySet()));
      if(found.size()!=expected.size())return;
      for(var w:found)if(!w.activeOutfit().equals(expected.get(w.getUUID())) || bodies.containsKey(w.getUUID()) && !w.appearance().equals(bodies.get(w.getUUID())))return;
      verifyClient();
      mc.setScreen(new Sheet(workers(farmIds),"Multiplayer outfits: "+phase,false));
      if(phase.equals("initial"))shot("late-observer");
      observedPhase=phase;Files.writeString(host.resolve("outfit-observer-"+phase+".pass"),"Verified "+expected.size()+" synchronized workers");
      System.out.println("OUTFIT_OBSERVER_PASS "+phase);
      if(phase.equals("restored")){System.out.println("OUTFIT_REVIEW_COMPLETE");mc.stop();}
    } catch(Exception e){System.out.println("OUTFIT_OBSERVER_FAILED "+e);e.printStackTrace();mc.stop();}
  }

  private static final class Sheet extends Screen {
    final List<Lumberton> workers;final boolean back;
    Sheet(List<Lumberton> workers,String title,boolean back){super(Component.literal(title));this.workers=workers;this.back=back;}
    public boolean isPauseScreen(){return false;}
    public void render(GuiGraphics g,int mouseX,int mouseY,float partial) {
      g.fill(0,0,width,height,0xff242933);g.drawCenteredString(font,title,width/2,8,0xffeee5ce);
      int cols=workers.size()>6?5:3, rows=(workers.size()+cols-1)/cols, cw=width/cols, rh=(height-30)/rows;
      for(int i=0;i<workers.size();i++) {
        var w=workers.get(i);int x=i%cols*cw,y=25+i/cols*rh,bottom=y+rh-20;
        g.fill(x+2,y,x+cw-2,y+rh-3,0xffb7bbc2);
        float old=w.yBodyRot; float oldY=w.getYRot();float oldHead=w.yHeadRot;
        if(back) {
          // Inventory renderer fixes body yaw internally; rotate the model via its standard view angle.
          InventoryScreen.renderEntityInInventory(g,x+cw/2,bottom,(int)(Math.min(cw/2,rh*.47)*(w.isGuard()?.65:1)),
              new org.joml.Quaternionf().rotateZ((float)Math.PI),null,w);
        } else InventoryScreen.renderEntityInInventoryFollowsMouse(g,x+cw/2,bottom,(int)(Math.min(cw/2,rh*.47)*(w.isGuard()?.65:1)),14,-3,w);
        w.yBodyRot=old;w.setYRot(oldY);w.yHeadRot=oldHead;
        g.drawCenteredString(font,WorkerJob.name(w.job()),x+cw/2,bottom+6,0xff252a33);
      }
    }
  }
}
