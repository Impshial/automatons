package dev.automatons.client;

import dev.automatons.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.components.Button;
import net.minecraft.core.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.network.NetworkHooks;

/** Scripted evidence in the disposable lab only; never used in normal gameplay. */
public final class InfrastructureReview {
  private static int ticks;
  private static volatile boolean ready;
  private static UUID scooter,worker,guard;
  private static final BlockPos ORIGIN=new BlockPos(80,80,0);
  private static void server(java.util.function.Consumer<ServerPlayer> action) {
    var mc=Minecraft.getInstance();mc.getSingleplayerServer().execute(()->{
      try{action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()));}
      catch(Throwable ex){ex.printStackTrace();mc.execute(mc::stop);}
    });
  }
  private static Scooter scooter(ServerPlayer p){return (Scooter)p.serverLevel().getEntity(scooter);}
  private static void shot(String name){var mc=Minecraft.getInstance();Screenshot.grab(mc.gameDirectory,"automatons-0180-"+name+".png",mc.getMainRenderTarget(),c->{});System.out.println("INFRASTRUCTURE_IMAGE "+name);}
  private static void face(ServerPlayer p,double x,double y,double z,float yaw,float pitch){p.teleportTo(p.serverLevel(),x,y,z,yaw,pitch);}
  public static void tick() {
    var mc=Minecraft.getInstance();if(ticks>0&&!ready)return;int t=++ticks;
    try {
      if(t==1){mc.options.guiScale().set(2);mc.options.fov().set(70);mc.resizeDisplay();server(p->{
        var l=p.serverLevel();l.setDayTime(6000);l.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DAYLIGHT).set(false,l.getServer());
        for(int x=-10;x<=100;x++)for(int z=-12;z<=12;z++){
          l.setBlock(ORIGIN.offset(x,-1,z),Blocks.STONE_BRICKS.defaultBlockState(),2);
          for(int y=0;y<7;y++)l.setBlock(ORIGIN.offset(x,y,z),Blocks.AIR.defaultBlockState(),2);
        }
        for(var old:l.getEntitiesOfClass(net.minecraft.world.entity.Entity.class,new net.minecraft.world.phys.AABB(ORIGIN).inflate(40)))if(!(old instanceof net.minecraft.world.entity.player.Player))old.discard();
        var s=ScooterContent.ENTITY.get().create(l);s.owner=p.getUUID();s.setPos(80.5,80,.5);s.setYRot(-90);s.fuel(Scooter.CAPACITY/2);s.paint(0x7fbbb6);l.addFreshEntity(s);scooter=s.getUUID();
        p.setGameMode(GameType.CREATIVE);p.getInventory().clearContent();face(p,84,80,4,135,12);ready=true;
      });}
      if(t==65)shot("scooter-side");
      if(t==75)server(p->{p.startRiding(scooter(p));p.setYRot(-90);p.setXRot(30);});
      if(t==110)shot("dashboard-half-off");
      if(t==120)server(p->scooter(p).start());
      if(t==155)shot("dashboard-half-on");
      if(t==165)server(p->{scooter(p).fuel(0);scooter(p).stop();});
      if(t==200)shot("dashboard-empty");
      if(t==210)server(p->scooter(p).fuel(Scooter.CAPACITY));
      if(t==245)shot("dashboard-full");
      if(t==255)server(p->{scooter(p).fuel(Scooter.CAPACITY/2);p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.ORANGE_DYE));scooter(p).mobInteract(p,InteractionHand.MAIN_HAND);p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);});
      if(t==290)shot("dashboard-dyed-half");
      if(t==300)mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
      if(t==325)shot("player-seated-parked");
      if(t==330){mc.options.keyUp.setDown(true);server(p->scooter(p).start());}
      if(t==365)shot("player-seated-moving");
      if(t==370){mc.options.keyUp.setDown(false);server(p->scooter(p).stop());}
      if(t==380)shot("player-seated-coasting");
      if(t==430){mc.options.setCameraType(CameraType.FIRST_PERSON);server(p->{
        var s=scooter(p);p.stopRiding();s.stop();
        if(!s.stopped())throw new IllegalStateException("Scooter failed to stop");
        var stack=s.packed();var at=s.blockPosition();face(p,s.getX()+4,s.getY(),s.getZ()+4,135,15);s.discard();s=ScooterItem.place(p.serverLevel(),p.getUUID(),stack,at,-90);
        if(s==null)throw new IllegalStateException("Redeployment failed");scooter=s.getUUID();
        var w=Automatons.LUMBERTON.get().create(p.serverLevel());w.owner=p.getUUID();w.setJob(WorkerJob.HUNTERTON);w.authorized=true;w.packing=true;w.operating(400000);w.setCustomName(Component.literal("Scooter rider"));
        w.modules.setStackInSlot(0,new ItemStack(Automatons.SPEED_MODULE.get()));w.modules.setStackInSlot(1,new ItemStack(Automatons.HEALTH_MODULE.get()));
        w.setPos(s.getX(),s.getY(),s.getZ()+2);p.serverLevel().addFreshEntity(w);worker=w.getUUID();s.assigned=w.getUUID();w.scooterId=s.getUUID();w.startRiding(s);s.start();
        face(p,s.getX()+3,80,s.getZ()+3,135,15);
      });}
      if(t==465)shot("worker-seated");
      if(t==475)server(p->scooter(p).driveTo(scooter(p).blockPosition().east(32)));
      if(t>=500&&t<=525){server(p->{var s=scooter(p);if(s!=null)face(p,s.getX()+3,s.getY(),s.getZ()+3,135,15);});}
      if(t==525)shot("worker-riding");
      if(t==550)server(p->{
        var old=scooter(p);((Lumberton)p.serverLevel().getEntity(worker)).stopRiding();old.discard();
        var s=ScooterContent.ENTITY.get().create(p.serverLevel());s.owner=p.getUUID();s.setPos(144.5,80,.5);s.setYRot(-90);s.fuel(Scooter.CAPACITY/2);p.serverLevel().addFreshEntity(s);scooter=s.getUUID();
        var w=Automatons.GUARDINGTON.get().create(p.serverLevel());w.owner=p.getUUID();w.packing=true;w.authorized=true;w.operating(400000);
        w.setHealth(w.getMaxHealth());w.setNoAi(true);w.setCustomName(Component.literal("Guard rider"));w.setPos(s.getX(),s.getY(),s.getZ()+2);p.serverLevel().addFreshEntity(w);guard=w.getUUID();s.assigned=w.getUUID();w.scooterId=s.getUUID();
        if(!w.startRiding(s))throw new IllegalStateException("Guard failed to mount scooter");s.start();
        face(p,s.getX()+4,s.getY()+.5,s.getZ()+4,135,15);
      });
      if(t==570)server(p->{var w=p.serverLevel().getEntity(guard);if(w==null||w.getVehicle()!=scooter(p))throw new IllegalStateException("Guard left scooter before pose capture");});
      if(t==575)shot("guard-seated");
      if(t==590)server(p->{var g=p.serverLevel().getEntity(guard);if(g!=null)g.discard();scooter(p).stop();});
      if(t==600)server(p->{var w=(Lumberton)p.serverLevel().getEntity(worker);if(w.isPassenger())w.stopRiding();w.setNoAi(true);w.authorized=false;w.moveTo(84.5,80,1.5);face(p,84.5,80,4,180,12);
        NetworkHooks.openScreen(p,w,b->{b.writeBoolean(true);b.writeInt(w.getId());b.writeVarInt(w.cargo.getSlots());});});
      if(t==625)mc.screen.children().stream().filter(c->c instanceof Button b&&b.getMessage().getString().equals("Inventory")).map(c->(Button)c).findFirst().orElseThrow().onPress();
      if(t==630||t==636)mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId,3,0,net.minecraft.world.inventory.ClickType.PICKUP,mc.player);
      if(t==633)mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId,4,0,net.minecraft.world.inventory.ClickType.PICKUP,mc.player);
      if(t==640)server(p->{var w=(Lumberton)p.serverLevel().getEntity(worker);if(!w.modules.getStackInSlot(0).is(Automatons.HEALTH_MODULE.get())||!w.modules.getStackInSlot(1).is(Automatons.SPEED_MODULE.get()))throw new IllegalStateException("Inventory module swap failed");});
      if(t==650)shot("hunter-modules");
      if(t==660){mc.player.closeContainer();server(p->{var w=(Lumberton)p.serverLevel().getEntity(worker);w.setJob(WorkerJob.QUARRYTON);w.modules.setStackInSlot(0,new ItemStack(Automatons.INVENTORY_MODULE.get()));w.modules.setStackInSlot(1,new ItemStack(Automatons.CHARGE_MODULE.get()));
        for(int i=0;i<w.cargo.getSlots();i++)w.cargo.setStackInSlot(i,new ItemStack(Items.COBBLESTONE,i+1));NetworkHooks.openScreen(p,w,b->{b.writeBoolean(true);b.writeInt(w.getId());b.writeVarInt(w.cargo.getSlots());});});}
      if(t==685)mc.screen.children().stream().filter(c->c instanceof Button b&&b.getMessage().getString().equals("Inventory")).map(c->(Button)c).findFirst().orElseThrow().onPress();
      if(t==710)shot("quarry-modules-expanded-cargo");
      if(t==711)server(p->{var w=(Lumberton)p.serverLevel().getEntity(worker);for(int i=0;i<w.cargo.getSlots();i++)w.cargo.setStackInSlot(i,new ItemStack(Items.COBBLESTONE,64));});
      if(t==712)mc.gameMode.handleInventoryMouseClick(mc.player.containerMenu.containerId,3,0,net.minecraft.world.inventory.ClickType.PICKUP,mc.player);
      if(t==717)server(p->{var w=(Lumberton)p.serverLevel().getEntity(worker);if(w.cargo.getSlots()!=27||!w.modules.getStackInSlot(0).is(Automatons.INVENTORY_MODULE.get())||!p.containerMenu.getCarried().isEmpty())throw new IllegalStateException("Full Inventory module removal was not blocked");});
      if(t==720){mc.player.closeContainer();server(p->{
        var l=p.serverLevel();var a=new BlockPos(80,80,35);var plan=BridgePlan.create(a,a.east(23).below(3),5,false);
        for(int x=-3;x<=26;x++)for(int z=-5;z<=5;z++)for(int y=-6;y<=6;y++)l.setBlock(a.offset(x,y,z),y==-6?Blocks.WATER.defaultBlockState():Blocks.AIR.defaultBlockState(),2);
        for(int x=-3;x<=26;x++)for(int z=-5;z<=5;z++)if(x<=1||x>=23)
          for(int y=-6;y<=(x<=1?-1:-4);y++)l.setBlock(a.offset(x,y,z),Blocks.STONE.defaultBlockState(),2);
        for(var cell:plan.blocks.entrySet())l.setBlock(cell.getKey(),cell.getValue(),2);
        p.getAbilities().flying=true;p.onUpdateAbilities();face(p,91.5,89,56,180,25);
      });}
      if(t==760)shot("wide-unequal-bank-bridge");
      if(t==780)server(p->{
        var a=new BlockPos(80,80,35);var plan=BridgePlan.create(a,a.east(23).below(3),5,false);
        for(var cell:plan.blocks.entrySet())if(cell.getKey().getY()>=a.getY()-1||cell.getKey().getX()<103)p.serverLevel().setBlock(cell.getKey(),Blocks.AIR.defaultBlockState(),2);
        for(int x=-3;x<=1;x++)for(int z=-5;z<=5;z++)p.serverLevel().setBlock(a.offset(x,-1,z),Blocks.STONE.defaultBlockState(),2);
        var homePos=a.west(3);p.serverLevel().setBlock(homePos,Automatons.PEDESTAL.get().defaultBlockState(),3);
        var home=(Station)p.serverLevel().getBlockEntity(homePos);home.owner=p.getUUID();home.registerHome();
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Automatons.TOTEM.get()));
        TotemPlacement.begin(p,p.getMainHandItem(),a,Direction.EAST);var s=TotemPlacement.session(p);
        TotemPlacement.handle(p,new TotemPlacement.Action(s.token,1,s.revision,TotemPlacement.SELECT,WorksitePurpose.BRIDGE.ordinal(),a,Direction.EAST,false,5,false));
        TotemPlacement.handle(p,new TotemPlacement.Action(s.token,2,s.revision,TotemPlacement.MOVE,0,plan.end,Direction.EAST,false));
        TotemPlacement.handle(p,new TotemPlacement.Action(s.token,3,s.revision,TotemPlacement.RELEASE,0,a,Direction.EAST,false));
        TotemPlacement.handle(p,new TotemPlacement.Action(s.token,4,s.revision,TotemPlacement.PRESS,0,a,Direction.EAST,false));
      });
      if(t==810)shot("frozen-bridge-preview");
      if(t==820)server(p->{var w=(Lumberton)p.serverLevel().getEntity(worker);w.operating(0);face(p,w.getX()+2,w.getY(),w.getZ()+3,146,12);});
      if(t==850)shot("worker-zero-charge");
      if(t==900){System.out.println("INFRASTRUCTURE_REVIEW_COMPLETE");mc.stop();}
    } catch(Throwable ex){ex.printStackTrace();shot("failed");mc.stop();}
  }
}
