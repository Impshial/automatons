package dev.automatons.client;

import dev.automatons.*;
import java.util.UUID;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.network.NetworkHooks;

/** Opt-in worker status layout review in the isolated smoke world. */
public final class WorkerMenuReview {
  private static int ticks;
  private static volatile boolean ready;
  private static UUID worker;
  private static final BlockPos SITE = new BlockPos(80,80,0);

  private static void server(java.util.function.Consumer<ServerPlayer> action) {
    var mc=Minecraft.getInstance();ready=false;
    mc.getSingleplayerServer().execute(()->{
      try {action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()));ready=true;}
      catch(Throwable ex){ex.printStackTrace();mc.execute(mc::stop);}
    });
  }
  private static void open(ServerPlayer p,int job,boolean project) {
    p.closeContainer();var level=p.serverLevel();
    if(worker!=null&&level.getEntity(worker)!=null)level.getEntity(worker).discard();
    var w=(job==WorkerJob.GUARDINGTON?Automatons.GUARDINGTON:Automatons.LUMBERTON).get().create(level);
    w.owner=p.getUUID();w.setJob(job);w.setNoAi(true);w.authorized=true;w.packing=true;
    w.moveTo(82.5,80,2.5);w.setCustomName(Component.literal("Status review"));level.addFreshEntity(w);worker=w.getUUID();
    w.operating(208000);
    var site=(Station)level.getBlockEntity(SITE);
    w.homeId = site.logisticsHome;
    w.home = SITE.west(10);
    w.homeDimension = level.dimension().location().toString();
    w.assign(site);w.setJob(job);
    site.project().builder=project?worker:null;
    w.state(job==WorkerJob.BUILDINGTON?"Waiting for Oak Planks":"Idle");
    NetworkHooks.openScreen(p,w,b->{b.writeBoolean(true);b.writeInt(w.getId());b.writeVarInt(w.cargo.getSlots());});
  }
  private static ProfessionScreen screen() {
    if(!(Minecraft.getInstance().screen instanceof ProfessionScreen s))throw new IllegalStateException("Worker menu missing");
    return s;
  }
  private static Button button(String label) {
    return screen().children().stream().filter(c -> c instanceof Button b && b.getMessage().getString().equals(label))
        .map(c -> (Button)c).findFirst().orElseThrow();
  }
  private static void shot(String name) {
    var mc=Minecraft.getInstance();var s=screen();
    var buttons=s.children().stream().filter(c->c instanceof Button b&&b.visible).map(c->(Button)c).toList();
    for(int i=0;i<buttons.size();i++)for(int j=i+1;j<buttons.size();j++) {
      var a=buttons.get(i);var b=buttons.get(j);
      if(a.getX()<b.getX()+b.getWidth()&&b.getX()<a.getX()+a.getWidth()
          &&a.getY()<b.getY()+b.getHeight()&&b.getY()<a.getY()+a.getHeight())
        throw new IllegalStateException("Overlapping buttons: "+a.getMessage().getString()+" / "+b.getMessage().getString());
    }
    Screenshot.grab(mc.gameDirectory,"automatons-0182-"+name+".png",mc.getMainRenderTarget(),c->{});
    System.out.println("WORKER_MENU_IMAGE "+name);
  }
  public static void tick() {
    if(ticks>0&&!ready)return;
    var mc=Minecraft.getInstance();int t=++ticks;
    try {
      if(t==1){mc.options.guiScale().set(2);mc.resizeDisplay();server(p->{
        var level=p.serverLevel();p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        for(int x=-4;x<9;x++)for(int z=-4;z<9;z++){
          level.setBlock(SITE.offset(x,-1,z),Blocks.STONE.defaultBlockState(),2);
          for(int y=0;y<5;y++)level.setBlock(SITE.offset(x,y,z),Blocks.AIR.defaultBlockState(),2);
        }
        level.setBlock(SITE,Automatons.TOTEM.get().defaultBlockState(),3);
        var site=(Station)level.getBlockEntity(SITE);site.owner=p.getUUID();
        level.setBlock(SITE.west(10), Automatons.PEDESTAL.get().defaultBlockState(), 3);
        var home = (Station)level.getBlockEntity(SITE.west(10));
        home.owner = p.getUUID(); home.registerHome(); site.logisticsHome = home.identity;
        WorksiteGameTests.readyFixture(site,WorksitePurpose.BUILDER);
        p.teleportTo(level,82.5,80,4.5,180,0);open(p,WorkerJob.BUILDINGTON,false);
      });}
      if(t==35) {
        if (button("Select Project").active) throw new IllegalStateException("Enabled project selector with no builds");
        shot("builder-no-project-scale2");
      }
      if(t==40){mc.options.guiScale().set(3);mc.resizeDisplay();}
      if(t==65)shot("builder-no-project-scale3");
      if(t==70)server(p->{
        open(p,WorkerJob.BUILDINGTON,true);
        var level = p.serverLevel();
        for (int i = 1; i <= 2; i++) {
          var pos = SITE.south(i * 12);
          level.setBlock(pos, Automatons.TOTEM.get().defaultBlockState(), 3);
          var site = (Station)level.getBlockEntity(pos);
          site.owner=p.getUUID(); site.logisticsHome=((Station)level.getBlockEntity(SITE)).logisticsHome;
          WorksiteGameTests.readyFixture(site, WorksitePurpose.HOUSE);
          site.project().ready=false;
        }
      });
      if(t==95)shot("builder-project-scale3");
      if(t==97) {
        var select = button("Select Project");
        if (!select.active) throw new IllegalStateException("Project selector disabled with two builds");
        select.onPress();
      }
      if(t==101) button("House (" + SITE.south(24).toShortString() + ")").onPress();
      if(t==104) {shot("builder-select-project"); button("Select").onPress();}
      if(t==114) server(p -> {
        var w = (Lumberton)p.serverLevel().getEntity(worker);
        w.building.tick((Station)p.serverLevel().getBlockEntity(SITE));
        if (w.building.active() == null || !w.building.active().anchor.equals(SITE.south(24)))
          throw new IllegalStateException("Dialog did not assign the selected House");
      });
      if(t==118) button("Requests").onPress();
      if(t==123) shot("builder-requests");
      if(t==128)server(p->open(p,WorkerJob.GUARDINGTON,false));
      if(t==145)shot("guard-status");
      if(t==150)server(p->open(p,WorkerJob.LUMINARITON,false));
      if(t==175)shot("luminariton-status");
      if(t==180)server(p->open(p,WorkerJob.MININGTON,false));
      if(t==205)shot("miner-status");
      if(t==210)server(p->open(p,WorkerJob.CRAFTERTON,false));
      if(t==235)shot("crafter-status");
      if(t==240)server(p->open(p,WorkerJob.RUNNERTON,false));
      if(t==265){shot("runner-status");System.out.println("WORKER_MENU_REVIEW_COMPLETE");mc.stop();}
    }catch(Throwable ex){ex.printStackTrace();mc.stop();}
  }
}
