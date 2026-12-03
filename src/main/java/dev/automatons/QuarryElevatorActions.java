package dev.automatons;

import java.util.Optional;
import net.minecraftforge.network.NetworkDirection;

public final class QuarryElevatorActions {
  public record Request(int entity) {}

  public static void register() {
    Network.CHANNEL.registerMessage(
        10,
        Request.class,
        (m, b) -> b.writeInt(m.entity),
        b -> new Request(b.readInt()),
        (m, c) -> {
          var context = c.get();
          context.enqueueWork(
              () -> {
                var player = context.getSender();
                if (player != null
                    && player.serverLevel().getEntity(m.entity) instanceof QuarryElevator lift)
                  lift.request(player);
              });
          context.setPacketHandled(true);
        },
        Optional.of(NetworkDirection.PLAY_TO_SERVER));
  }
}
