package dev.automatons;

import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;

public final class ScooterActions {
  public record Input(int entity,float forward,float turn,boolean toggle) {}
  public static void register() {
    Network.CHANNEL.registerMessage(11,Input.class,(m,b)->{b.writeVarInt(m.entity);b.writeFloat(m.forward);b.writeFloat(m.turn);b.writeBoolean(m.toggle);},
        b->new Input(b.readVarInt(),b.readFloat(),b.readFloat(),b.readBoolean()),(m,ctx)->{
          var c=ctx.get();c.enqueueWork(()->handle(c.getSender(),m));c.setPacketHandled(true);
        },Optional.of(NetworkDirection.PLAY_TO_SERVER));
  }
  static void handle(ServerPlayer player,Input input) {
    if(player==null||!Float.isFinite(input.forward)||!Float.isFinite(input.turn))return;
    if(player.getVehicle() instanceof Scooter scooter&&scooter.getId()==input.entity&&scooter.getFirstPassenger()==player)
      scooter.input(input.forward,input.turn,input.toggle);
  }
}
