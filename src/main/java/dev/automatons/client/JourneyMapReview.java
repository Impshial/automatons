package dev.automatons.client;

import dev.automatons.*;
import java.util.UUID;
import net.minecraft.client.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.fml.ModList;

/** Opt-in harness restricted by the launcher to a disposable Automatons Lab. */
public final class JourneyMapReview {
  private static int ticks;
  private static UUID worker;
  private static volatile boolean ready;
  private static void server(java.util.function.Consumer<ServerPlayer> action) {
    var mc=Minecraft.getInstance(); mc.getSingleplayerServer().execute(() -> {
      try { action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID())); }
      catch(Throwable error) { error.printStackTrace(); System.out.println("JOURNEYMAP_REVIEW_FAILED"); mc.execute(mc::stop); }
    });
  }
  private static void check(int stage) throws ReflectiveOperationException {
    Class.forName("dev.automatons.compat.journeymap.AutomatonsJourneyMap").getMethod("review",int.class).invoke(null,stage);
  }
  private static void shot(String name) {
    var mc=Minecraft.getInstance(); Screenshot.grab(mc.gameDirectory,"automatons-map-"+name+".png",mc.getMainRenderTarget(),c->{});
  }
  public static void tick() {
    var mc=Minecraft.getInstance(); int t=++ticks;
    try {
      if(t==1) {
        mc.options.hideGui=false; mc.options.guiScale().set(2); mc.resizeDisplay(); mc.setScreen(null);
        server(p -> {
          var l=p.serverLevel(); l.setDayTime(6000); l.setWeatherParameters(6000,0,false,false);
          p.teleportTo(l,0,70,0,0,0); p.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
          var homePos=new BlockPos(-20,64,0); l.setBlock(homePos,Automatons.PEDESTAL.get().defaultBlockState(),3);
          Station home=(Station)l.getBlockEntity(homePos); home.owner=p.getUUID(); home.customName="Map Review Home";home.registerHome();
          var sitePos=new BlockPos(20,64,0);l.setBlock(sitePos,Automatons.TOTEM.get().defaultBlockState(),3);
          Station site=(Station)l.getBlockEntity(sitePos);site.owner=p.getUUID();site.logisticsHome=home.identity;
          WorksiteGameTests.readyFixture(site,WorksitePurpose.LUMBER);site.project().approved=true;site.customName="Lumber Yard";
          var w=Automatons.LUMBERTON.get().create(l);w.owner=p.getUUID();w.homeId=home.identity;w.home=homePos;
          w.homeDimension=l.dimension().location().toString();w.setJob(1);w.setCustomName(Component.literal("Consuelo"));
          w.setPos(12,64,-15);w.setNoAi(true);l.addFreshEntity(w);w.totemId=site.identity;w.totem=sitePos;
          w.totemDimension=w.homeDimension;site.workers.add(w.getUUID());w.operating(150_000);WorkerIdentity.update(w,"Deployed");worker=w.getUUID();
          var saved=WorkerIdentity.record(w).copy();saved.putUUID("Id",UUID.randomUUID());saved.putLong("Position",new BlockPos(-15,64,23).asLong());
          WorkerNames.writeName(saved,"Last-known worker");Ledger.get(l.getServer()).workers.put(saved.getUUID("Id"),saved);
          var quarry=new BuildingProject();quarry.owner=p.getUUID();quarry.home=home.identity;quarry.totem=UUID.randomUUID();
          quarry.purpose=WorksitePurpose.QUARRY;quarry.anchor=new BlockPos(40,64,40);quarry.approved=true;quarry.paused=true;
          quarry.issue.putString("Reason","Waiting for construction supplies");WorldData.get(l).buildings.put(quarry.totem,quarry);
          WorldData.get(l).protection.put(new net.minecraft.world.level.ChunkPos(-3,-3).toLong(),p.getUUID());ready=true;
          var coverage=OreRegenMap.get(l);
          for(int cz=-3;cz<=3;cz++)for(int cx=-3;cx<=3;cx++)
            if(cx!=0 || cz!=0)coverage.completed(new net.minecraft.world.level.ChunkPos(cx,cz));
          // A paused sweep must remain paused through both visual toggle directions.
          var sweep=OreRegen.get(l);sweep.state=OreRegen.State.PAUSED;
        });
      }
      if(!ModList.get().isLoaded("journeymap")) {
        if(t==100 && ready) {System.out.println("JOURNEYMAP_ABSENT_REVIEW_COMPLETE");mc.stop();} return;
      }
      if(t==140) {
        var key=java.util.Arrays.stream(mc.options.keyMappings).filter(k->k.getName().equals("key.journeymap.map_toggle_alt")).findFirst().orElseThrow();
        KeyMapping.click(key.getKey());
      }
      // A fresh JourneyMap profile opens its first-run About dialog before the map.
      if(t==160 && mc.screen!=null) {
        mc.screen.children().stream().filter(c -> c instanceof net.minecraft.client.gui.components.Button b
            && b.getMessage().getString().equals("Close"))
            .map(c -> (net.minecraft.client.gui.components.Button)c).findFirst().ifPresent(b -> b.onPress());
      }
      if(t==180 && mc.screen==null) {
        var key=java.util.Arrays.stream(mc.options.keyMappings).filter(k->k.getName().equals("key.journeymap.map_toggle_alt")).findFirst().orElseThrow();
        KeyMapping.click(key.getKey());
      }
      if(t==200) check(0);
      if(t==210) {shot("labels-on");check(5);}
      if(t==220) {shot("ores-off");check(6);}
      if(t==230) check(1);
      if(t==240) shot("labels-off");
      if(t==260) check(2);
      if(t==270) server(p->SettlementMap.find(p,(Lumberton)p.serverLevel().getEntity(worker)));
      if(t==290) {shot("find-worker");check(3);}
      if(t==310) {check(7);server(p->{
        if(OreRegen.get(p.serverLevel()).state!=OreRegen.State.PAUSED)
          throw new IllegalStateException("Map toggle changed sweep state");
      });}
      if(t==330) {check(4);System.out.println("JOURNEYMAP_REVIEW_COMPLETE");mc.stop();}
    } catch(Throwable error) {error.printStackTrace();System.out.println("JOURNEYMAP_REVIEW_FAILED");mc.stop();}
  }
}
