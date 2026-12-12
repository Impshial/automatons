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
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** Opt-in worker status layout review in the isolated smoke world. */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid=Automatons.ID, value=net.minecraftforge.api.distmarker.Dist.CLIENT)
public final class WorkerMenuReview {
  private static int ticks;
  private static volatile boolean ready;
  private static UUID worker;
  private static final BlockPos SITE = new BlockPos(80,80,0);
  private static final BlockPos DOOR = SITE.east(4);
  private static int opens, closes;

  @net.minecraftforge.eventbus.api.SubscribeEvent
  public static void doorSound(net.minecraftforge.client.event.sound.PlaySoundEvent event) {
    if (!Boolean.getBoolean("automatons.workerMenuReview") || event.getSound() == null) return;
    var sound = event.getSound();
    var pos = BlockPos.containing(sound.getX(), sound.getY(), sound.getZ());
    if (!pos.equals(DOOR) && !pos.equals(DOOR.east())) return;
    var type = ((DoorBlock)Blocks.CHERRY_DOOR).type();
    if (sound.getLocation().equals(type.doorOpen().getLocation())) opens++;
    if (sound.getLocation().equals(type.doorClose().getLocation())) closes++;
  }

  private static void checkDoor(boolean open, int expectedOpens, int expectedCloses) {
    var level = Minecraft.getInstance().level;
    for (var pos : java.util.List.of(DOOR, DOOR.east())) {
      if (level.getBlockState(pos).getValue(DoorBlock.OPEN) != open)
        throw new IllegalStateException("Wrong door state at " + pos);
    }
    if (opens != expectedOpens || closes != expectedCloses)
      throw new IllegalStateException("Door sounds received: " + opens + " open, " + closes + " close");
  }

  private static void clickDoor(BlockPos pos) {
    var mc = Minecraft.getInstance();
    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
        new BlockHitResult(Vec3.atCenterOf(pos), Direction.SOUTH, pos, false));
  }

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
      if(t==265){shot("runner-status");server(p -> {
        var site = (Station)p.serverLevel().getBlockEntity(SITE);
        NetworkHooks.openScreen(p, site, b -> { b.writeBoolean(false); b.writeBlockPos(SITE); });
      });}
      if(t==285) button("Settings").onPress();
      if(t==288) {
        var builds = screen().getMenu().snapshot.getList("ActiveBuilds", 10);
        if (builds.size() != 2 || builds.getCompound(0).getList("Rows", 10).isEmpty())
          throw new IllegalStateException("Workshop did not list the two active houses and their materials");
        button("Build Lists").onPress();
      }
      if(t==292) {
        shot("workshop-build-lists");
        screen().keyPressed(258,0,0);
        screen().keyPressed(257,0,0);
      }
      if(t==298) {
        shot("workshop-project-materials");
        screen().keyPressed(256,0,0);
        screen().keyPressed(256,0,0);
        screen().onClose();
        server(p -> {
          var level=p.serverLevel();
          p.teleportTo(level, DOOR.getX()+0.9, DOOR.getY(), DOOR.getZ()+2.7, 180, 10);
          p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
          for (var pos : java.util.List.of(DOOR, DOOR.east())) {
            var state=Blocks.CHERRY_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH)
                .setValue(DoorBlock.HINGE, pos.equals(DOOR) ? DoorHingeSide.LEFT : DoorHingeSide.RIGHT);
            level.setBlock(pos, state, 18);
            level.setBlock(pos.above(), state.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 18);
          }
        });
      }
      if(t==315) {checkDoor(false,0,0); clickDoor(DOOR.above());}
      if(t==328) {checkDoor(true,1,0); clickDoor(DOOR.east());}
      if(t==341) {
        checkDoor(false,1,1);
        server(p -> {
          var w=(Lumberton)p.serverLevel().getEntity(worker);
          w.doors.open(DOOR);
          w.doors.open(DOOR.east());
        });
      }
      if(t==353) checkDoor(true,2,1);
      if(t==400) server(p -> ((Lumberton)p.serverLevel().getEntity(worker)).doors.closeWhenClear(DOOR));
      if(t==414) {
        checkDoor(false,2,2);
        System.out.println("PAIRED_DOOR_AUDIO_VERIFIED player=1/1 worker=1/1");
        System.out.println("WORKER_MENU_REVIEW_COMPLETE");
        mc.stop();
      }
    }catch(Throwable ex){ex.printStackTrace();mc.stop();}
  }
}
