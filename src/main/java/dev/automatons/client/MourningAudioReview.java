package dev.automatons.client;

import dev.automatons.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Opt-in two-client regression, restricted by the launcher to disposable worlds. */
@Mod.EventBusSubscriber(modid=Automatons.ID,value=Dist.CLIENT)
public final class MourningAudioReview {
  private static final BlockPos A=new BlockPos(80,81,0), B=A.east(10), C=A.west(10);
  private static final Map<BlockPos,SoundInstance> sounds=new HashMap<>();
  private static final Map<BlockPos,Integer> counts=new HashMap<>();
  private static final Map<BlockPos,Long> starts=new HashMap<>(), ends=new HashMap<>();
  private static final Set<String> checked=new HashSet<>(), serverChecks=new HashSet<>();
  private static final AtomicBoolean pending=new AtomicBoolean();
  private static final List<Lumberton> workers=new ArrayList<>();
  private static boolean opened,connecting,positioned,initialized,finished;
  private static long epoch,firstA=-1,firstC=-1;
  private static String stage="";
  private static Path host() {
    String observer=System.getProperty("automatons.mourningAudioObserver");
    return observer==null?Minecraft.getInstance().gameDirectory.toPath():Path.of(observer);
  }
  private static boolean enabled(){return Boolean.getBoolean("automatons.mourningAudioReview") || System.getProperty("automatons.mourningAudioObserver")!=null;}
  private static void require(boolean value,String message){if(!value)throw new IllegalStateException(message);}
  private static void phase(String next)throws Exception {
    if(stage.equals(next))return;stage=next;Files.writeString(host().resolve("mourning-audio.phase"),next);
    System.out.println("MOURNING_AUDIO_PHASE "+next);
  }
  @SubscribeEvent public static void play(net.minecraftforge.client.event.sound.PlaySoundEvent event) {
    if(!enabled()||event.getSound()==null||!event.getSound().getLocation().equals(Automatons.id("mourning_bagpipes")))return;
    var sound=event.getSound();BlockPos grave=BlockPos.containing(sound.getX(),sound.getY(),sound.getZ());
    counts.merge(grave,1,Integer::sum);sounds.put(grave,sound);starts.put(grave,System.nanoTime());
    require(!sound.isRelative() && sound.getAttenuation()==SoundInstance.Attenuation.LINEAR,"Audio lost positional attenuation");
    System.out.println("MOURNING_AUDIO_START "+grave+" count="+counts.get(grave));
  }
  private static boolean active(BlockPos grave){return sounds.containsKey(grave)&&Minecraft.getInstance().getSoundManager().isActive(sounds.get(grave));}
  private static Lumberton visitor(ServerLevel l,BlockPos grave,UUID town,int offset) {
    var w=Automatons.LUMBERTON.get().create(l);w.homeId=town;w.owner=new UUID(0,183);w.homeDimension=l.dimension().location().toString();
    w.setPos(grave.getX()+.5+offset,80,4.5);w.authorized=false;w.setNoAi(true);l.addFreshEntity(w);return w;
  }
  private static void death(ServerLevel l,BlockPos grave,UUID town) {
    var w=visitor(l,grave,town,0);w.setPos(grave.getX()+.5,80,.5);
    w.hurt(l.damageSources().genericKill(),Float.MAX_VALUE);
    require(l.getBlockState(grave).is(Graves.STONE.get()),"Missing review grave");
  }
  private static void setup(ServerLevel l)throws Exception {
    l.setDayTime(6000);l.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false,l.getServer());
    for(var e:l.getEntitiesOfClass(Entity.class,new net.minecraft.world.phys.AABB(A).inflate(40)))if(!(e instanceof net.minecraft.world.entity.player.Player))e.discard();
    for(BlockPos p:BlockPos.betweenClosed(A.offset(-24,-2,-16),A.offset(24,7,16)))l.setBlock(p,p.getY()==79?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),2);
    for(var p:l.players()){p.setGameMode(GameType.SPECTATOR);p.teleportTo(l,84,82,8,155,20);}
    UUID ta=UUID.randomUUID(),tb=UUID.randomUUID(),tc=UUID.randomUUID();
    workers.add(visitor(l,A,ta,0));workers.add(visitor(l,B,tb,-2));workers.add(visitor(l,B,tb,2));workers.add(visitor(l,C,tc,0));
    death(l,A,ta);death(l,B,tb);death(l,C,tc);initialized=true;epoch=l.getGameTime();phase("positioning");
  }
  private static void serverTick()throws Exception {
    var mc=Minecraft.getInstance();var server=mc.getSingleplayerServer();var l=server.overworld();
    if(!opened){server.setUsesAuthentication(false);require(server.publishServer(GameType.SPECTATOR,false,25579),"LAN port unavailable");Files.writeString(host().resolve("mourning-audio.ready"),"25579");opened=true;}
    if(server.getPlayerList().getPlayerCount()<2)return;
    if(!initialized){setup(l);return;}
    long now=l.getGameTime();
    if(stage.equals("positioning")) {
      for(var p:l.players())if(!Files.exists(host().resolve("mourning-positioned-"+p.getUUID())))return;
      epoch=now;workers.get(0).setNoAi(false);phase("playing");
    }
    long elapsed=now-epoch;
    if(elapsed>=80&&serverChecks.add("release-b1"))workers.get(1).setNoAi(false);
    if(elapsed>=120&&serverChecks.add("release-b2"))workers.get(2).setNoAi(false);
    if(firstA<0&&workers.get(0).mourningPose())firstA=now;
    require(firstA>=0||elapsed<250,"First mourner failed to arrive");
    if(firstA<0)return;
    long age=now-firstA;
    if(age>=520&&serverChecks.add("after-visit")){require(!workers.get(0).mourningPose(),"First worker did not finish 500-tick silence");workers.get(0).setNoAi(true);phase("after-visit");}
    if(age>=700&&serverChecks.add("removed-b")){require(!workers.get(1).mourningPose()&&!workers.get(2).mourningPose(),"Later visitors did not finish");l.removeBlock(B,false);phase("removed-b");}
    if(age>=880&&serverChecks.add("natural-end")){phase("natural-end");workers.get(3).setNoAi(false);}
    if(firstC<0&&workers.get(3).mourningPose())firstC=now;
    if(age>1100)require(firstC>=0,"Final mourner failed to arrive");
    if(firstC>=0&&now-firstC>=740&&serverChecks.add("removed-during-fade")){l.removeBlock(C,false);phase("removed-during-fade");}
    if(firstC>=0&&now-firstC>=760)phase("done");
  }
  public static void tick() {
    var mc=Minecraft.getInstance();if(finished)return;
    try {
      boolean observer=System.getProperty("automatons.mourningAudioObserver")!=null;
      if(observer&&!connecting&&mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen&&Files.exists(host().resolve("mourning-audio.ready"))) {
        connecting=true;net.minecraft.client.gui.screens.ConnectScreen.startConnecting(mc.screen,mc,
            net.minecraft.client.multiplayer.resolver.ServerAddress.parseString("127.0.0.1:25579"),
            new net.minecraft.client.multiplayer.ServerData("Mourning test","127.0.0.1:25579",true),false);
      }
      if(mc.level==null||mc.player==null)return;
      mc.options.pauseOnLostFocus=false;mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER).set(.25);
      mc.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.NEUTRAL).set(1.0);
      if(!observer&&pending.compareAndSet(false,true))mc.getSingleplayerServer().execute(()->{
        try{serverTick();}catch(Exception ex){ex.printStackTrace();mc.execute(mc::stop);}finally{pending.set(false);}
      });
      if(!Files.exists(host().resolve("mourning-audio.phase")))return;
      String phase=Files.readString(host().resolve("mourning-audio.phase"));
      if(!positioned&&phase.equals("positioning")&&mc.player.distanceToSqr(84,82,8)<1&&mc.screen==null&&mc.getOverlay()==null){
        Files.writeString(host().resolve("mourning-positioned-"+mc.player.getUUID()),"ready");positioned=true;
      }
      long now=System.nanoTime();
      for(var e:sounds.entrySet()) {
        if(active(e.getKey())&&now-starts.get(e.getKey())>2_000_000_000L)require(e.getValue().getPitch()==1,"Recording pitch changed");
        if(now-starts.get(e.getKey())>2_000_000_000L&&!active(e.getKey()))ends.putIfAbsent(e.getKey(),now);
      }
      counts.forEach((grave,count)->require(count==1,"Stacked/restarted recording at "+grave));
      if(phase.equals("after-visit")&&!checked.contains(phase)) {require(active(A)&&active(B),"Audio ended with last visit");checked.add(phase);System.out.println("MOURNING_AUDIO_AFTER_VISIT active=true");}
      if(phase.equals("removed-b")&&!active(B)&&!checked.contains(phase)){require(active(A),"Removing B stopped A");checked.add(phase);System.out.println("MOURNING_AUDIO_ISOLATED_STOP activeA=true");}
      if(phase.equals("natural-end")&&!checked.contains(phase)) {
        require(ends.containsKey(A),"Recording did not finish naturally");double seconds=(ends.get(A)-starts.get(A))/1e9;
        require(seconds>38&&seconds<43,"Recording speed/duration changed: "+seconds);checked.add(phase);
        System.out.println("MOURNING_AUDIO_NATURAL_END seconds="+seconds);
      }
      if(phase.equals("removed-during-fade")&&!active(C))checked.add(phase);
      if(phase.equals("done")) {
        require(checked.containsAll(List.of("after-visit","removed-b","natural-end","removed-during-fade"))&&counts.size()==3,"Missing audio evidence: "+checked+" sounds="+counts);
        if(!observer&&!Files.exists(host().resolve("mourning-observer.complete")))return;
        if(observer)Files.writeString(host().resolve("mourning-observer.complete"),"passed");
        System.out.println("MOURNING_AUDIO_REVIEW_COMPLETE observer="+observer+" counts="+counts);finished=true;mc.stop();
      }
    }catch(Exception ex){ex.printStackTrace();finished=true;mc.stop();}
  }
}
