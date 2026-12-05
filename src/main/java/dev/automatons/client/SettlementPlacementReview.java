package dev.automatons.client;

import dev.automatons.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;

/** Extra placement evidence in the opt-in disposable world copy. */
public final class SettlementPlacementReview {
  private static int ticks;
  private static volatile boolean ready=true;
  private static final BlockPos A=new BlockPos(8000,100,8000);
  private static void server(java.util.function.Consumer<ServerPlayer> action) {
    ready=false;var mc=Minecraft.getInstance();
    mc.getSingleplayerServer().execute(()->{
      try{action.accept(mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()));ready=true;}
      catch(Throwable e){e.printStackTrace();mc.execute(mc::stop);}
    });
  }
  private static void preview(ServerPlayer p,BlockPos end) {
    p.teleportTo(p.serverLevel(),A.getX()+.5,A.getY(),A.getZ()+3,180,0);
    p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Automatons.TOTEM.get()));
    if(!TotemPlacement.begin(p,p.getMainHandItem(),A,Direction.EAST))throw new IllegalStateException("Bridge preview did not begin");
    var s=TotemPlacement.session(p);
    TotemPlacement.handle(p,new TotemPlacement.Action(s.token,1,s.revision,TotemPlacement.SELECT,WorksitePurpose.BRIDGE.ordinal(),A,Direction.EAST,false,3,true));
    TotemPlacement.handle(p,new TotemPlacement.Action(s.token,2,s.revision,TotemPlacement.MOVE,0,end,Direction.EAST,false));
    TotemPlacement.handle(p,new TotemPlacement.Action(s.token,3,s.revision,TotemPlacement.RELEASE,0,A,Direction.EAST,false));
    TotemPlacement.handle(p,new TotemPlacement.Action(s.token,4,s.revision,TotemPlacement.PRESS,0,A,Direction.EAST,false));
    if(!s.reason.isEmpty()||!s.frozen||!end.equals(s.endpoint))throw new IllegalStateException("Bridge preview mismatch: "+s.reason);
    p.getAbilities().flying=true;p.onUpdateAbilities();
    p.teleportTo(p.serverLevel(),(A.getX()+end.getX())/2.0,A.getY()+15,
        Math.max(A.getZ(),end.getZ())+23,180,35);
    System.out.println("SETTLEMENT_BRIDGE_PREVIEW endpoint="+end);
  }
  private static void cancel(ServerPlayer p) {
    var s=TotemPlacement.session(p);
    if(s!=null)TotemPlacement.handle(p,new TotemPlacement.Action(s.token,s.sequence+1,s.revision,TotemPlacement.CANCEL,0,A,Direction.EAST,false));
  }
  private static void shot(String name) {
    var mc=Minecraft.getInstance();
    if(name.endsWith("ghost")&&(GhostPlacement.bridge==null||!GhostPlacement.frozen||!GhostPlacement.reason.isEmpty()))
      throw new IllegalStateException("Client ghost did not receive valid frozen bridge");
    Screenshot.grab(mc.gameDirectory,"automatons-0184-"+name+".png",mc.getMainRenderTarget(),c->{});
  }
  public static void tick() {
    if(!ready)return;int t=++ticks;var mc=Minecraft.getInstance();
    if(t==1)server(p->{
      var l=p.serverLevel();l.setDayTime(6000);p.setGameMode(GameType.CREATIVE);
      for(int x=(A.getX()-32)>>4;x<=(A.getX()+48)>>4;x++)for(int z=(A.getZ()-32)>>4;z<=(A.getZ()+32)>>4;z++)l.setChunkForced(x,z,true);
      for(var at:BlockPos.betweenClosed(A.offset(-28,-9,-25),A.offset(47,9,25)))
        l.setBlock(at,at.getY()==91?Blocks.STONE.defaultBlockState():Blocks.AIR.defaultBlockState(),18);
      for(var end:java.util.List.of(A,A.east(23).north(11),A.west(19).south(11).above(2)))
        for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)l.setBlock(end.offset(x,-1,z),Blocks.STONE.defaultBlockState(),18);
      var home=A.south(2);l.setBlock(home,Automatons.PEDESTAL.get().defaultBlockState(),3);
      var s=(Station)l.getBlockEntity(home);s.owner=p.getUUID();s.registerHome();
      preview(p,A.east(23).north(11));
    });
    if(t==60)shot("oblique-ravine-ghost");
    if(t==70)server(p->{cancel(p);p.setGameMode(GameType.CREATIVE);preview(p,A.west(19).south(11).above(2));});
    if(t==130)shot("reverse-oblique-ghost");
    if(t==140)server(p->{
      cancel(p);p.setGameMode(GameType.SPECTATOR);var l=p.serverLevel();var plan=BridgePlan.create(A,A.east(23).north(11),3,true);
      plan.blocks.forEach((at,state)->l.setBlock(at,state,2));
      p.teleportTo(l,A.getX()+10,A.getY()+13,A.getZ()+17,180,35);
    });
    if(t==190)shot("oblique-ravine-built");
    if(t==200)server(p->{
      var l=p.serverLevel();var anchor=A.east(40);var template=BuildingTemplate.load(l,"warehouse");
      for(var cell:template.cells)l.setBlock(template.world(anchor,Direction.NORTH,cell.local()),cell.state(),18);
      var chests=template.cells.stream().filter(c->c.state().is(Blocks.CHEST)).map(c->template.world(anchor,Direction.NORTH,c.local()))
          .map(at->Storage.canonical(l,at)).distinct().toList();
      if(chests.size()!=12)throw new IllegalStateException("Wrong warehouse chest count");
      for(var at:chests)if(ChestBlock.getContainer((ChestBlock)Blocks.CHEST,l.getBlockState(at),l,at,false)==null)
        throw new IllegalStateException("Warehouse chest blocked: "+at);
      p.teleportTo(l,anchor.getX()+1.2,anchor.getY()+.6,anchor.getZ()-3.5,90,8);
      System.out.println("SETTLEMENT_WAREHOUSE_STORAGE doubleChests="+chests.size());
    });
    if(t==250){shot("warehouse-three-tiers");System.out.println("SETTLEMENT_PLACEMENT_COMPLETE");mc.stop();}
  }
}
