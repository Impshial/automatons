package dev.automatons.client;

import dev.automatons.*;
import net.minecraft.client.*;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = Automatons.ID, value = Dist.CLIENT)
public final class QuarryElevatorClient {
  public static final KeyMapping CONTROL =
      new KeyMapping("key.automatons.elevator", GLFW.GLFW_KEY_V, "key.categories.automatons");
  private static boolean shown;

  @SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.LOWEST)
  public static void render(TickEvent.RenderTickEvent event) {
    if (event.phase != TickEvent.Phase.START) return;
    var player = Minecraft.getInstance().player;
    if (player != null && player.getVehicle() instanceof QuarryElevator lift)
      lift.alignClientPassengers();
  }

  @Mod.EventBusSubscriber(
      modid = Automatons.ID,
      value = Dist.CLIENT,
      bus = Mod.EventBusSubscriber.Bus.MOD)
  public static final class Registration {
    @SubscribeEvent
    public static void keys(RegisterKeyMappingsEvent event) {
      event.register(CONTROL);
    }
  }

  @SubscribeEvent
  public static void tick(TickEvent.ClientTickEvent event) {
    if (event.phase != TickEvent.Phase.END) return;
    Minecraft mc = Minecraft.getInstance();
    if (mc.player == null || mc.level == null) {
      shown = false;
      while (CONTROL.consumeClick()) {}
      return;
    }
    QuarryElevator selected = null;
    int action = 0;
    // Vertical range includes deep lifts parked at the surface; only tracked entities are queried.
    for (QuarryElevator lift :
        mc.level.getEntitiesOfClass(
            QuarryElevator.class, mc.player.getBoundingBox().inflate(4, 384, 4))) {
      int candidate = lift.playerAction(mc.player);
      if (candidate > 0) {
        selected = lift;
        action = candidate;
        break;
      }
    }
    if (mc.screen != null) action = 0;
    if (action > 0) {
      Component text =
          action == 4
              ? Component.literal("Elevator departing")
              : Component.translatable(
                  "message.automatons.elevator.activate", CONTROL.getTranslatedKeyMessage());
      mc.player.displayClientMessage(text, true);
      shown = true;
    } else if (shown) {
      mc.player.displayClientMessage(Component.empty(), true);
      shown = false;
    }
    while (CONTROL.consumeClick())
      if (action > 0 && action != 4 && selected != null)
        Network.CHANNEL.sendToServer(new QuarryElevatorActions.Request(selected.getId()));
  }
}
