package dev.automatons.client;

import dev.automatons.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(
    modid = Automatons.ID,
    bus = Mod.EventBusSubscriber.Bus.MOD,
    value = Dist.CLIENT)
public final class ClientSetup {
  public static final Set<Long> protectedChunks = new HashSet<>();
  public static int lumina, luminaThirds;
  public static String protectionDimension = "";

  @SubscribeEvent
  public static void setup(FMLClientSetupEvent e) {
    e.enqueueWork(
        () -> {
          MenuScreens
              .<WorkMenu,
                  net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<WorkMenu>>
                  register(
                      Automatons.MENU.get(),
                      (menu, inventory, title) ->
                          menu.isWorker || menu.isTotem
                              ? new ProfessionScreen(menu, inventory, title)
                              : new WorkScreen(menu, inventory, title));
          MenuScreens.register(MachineParts.MENU.get(), MachineScreen::new);
          // net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(TownContent.CAMPFIRE.get(), net.minecraft.client.renderer.RenderType.cutout());
          net.minecraft.client.renderer.ItemBlockRenderTypes.setRenderLayer(VillageEquipment.LANTERN.get(), net.minecraft.client.renderer.RenderType.cutout());
          if (net.minecraftforge.fml.ModList.get().isLoaded("jeresources"))
            dev.automatons.compat.jer.AutomatonsJerPlugin.initialize();
        });
  }

  @SubscribeEvent
  public static void guides(RegisterClientReloadListenersEvent e) {
    e.registerReloadListener(
        (net.minecraft.server.packs.resources.ResourceManagerReloadListener)
            manager -> WorkerSurfaces.reload());
    // Register before the first resource reload prepares its guide list. Client setup can run
    // later.
    Handbook.register();
  }

  @SubscribeEvent
  public static void renderers(EntityRenderersEvent.RegisterRenderers e) {
    // e.registerEntityRenderer(TownContent.ASHWISP.get(), AshwispRenderer::new);
    // e.registerBlockEntityRenderer(TownContent.CAMPFIRE_BE.get(), net.minecraft.client.renderer.blockentity.CampfireRenderer::new);
    e.registerEntityRenderer(Automatons.LUMINA_ORB.get(), LuminaOrbRenderer::new);
    e.registerEntityRenderer(Automatons.FISHING_HOOK.get(), WorkerFishingHookRenderer::new);
    e.registerBlockEntityRenderer(Automatons.INFUSER_BE.get(), InfuserRenderer::new);
    e.registerEntityRenderer(Automatons.LUMBERTON.get(), LumbertonRenderer::new);
    e.registerEntityRenderer(Automatons.GUARDINGTON.get(), c -> new LumbertonRenderer(c, true));
    e.registerEntityRenderer(Automatons.TIMBER.get(), TimberRenderer::new);
    e.registerEntityRenderer(Automatons.QUARRY_ELEVATOR.get(), QuarryElevatorRenderer::new);
    e.registerEntityRenderer(MachineParts.ENTITY.get(), MachineRenderer::new);
    e.registerEntityRenderer(ScooterContent.ENTITY.get(), ScooterRenderer::new);
    e.registerBlockEntityRenderer(Automatons.STATION.get(), TotemRenderer::new);
  }

  @SubscribeEvent
  public static void layers(EntityRenderersEvent.RegisterLayerDefinitions e) {
    e.registerLayerDefinition(LumbertonModel.LAYER, LumbertonModel::layer);
  }

  @SubscribeEvent
  public static void scooterRiders(EntityRenderersEvent.AddLayers e) {
    ScooterClient.riders.clear();
    for(String skin:e.getSkins())ScooterClient.riders.put(skin,new ScooterPlayerRenderer(e.getContext(),skin.equals("slim")));
  }

  public static void receive(Network.ClientData message) {
    var mc = Minecraft.getInstance();
    CompoundTag n = message.data();
    if (n == null) return;
    if (message.kind() == Network.PEDESTAL_CREATED) PedestalNotice.show();
    if (message.kind() == Network.PLACEMENT_PERIMETER) RangeOverlay.placementPerimeter(n);
    if (message.kind() == 13) MourningAudio.receive(n);
    if (message.kind() == 10) SettlementMapClient.snapshot.accept(n);
    if (message.kind() == 11) SettlementMapClient.find.accept(n);
    if (message.kind() == 9) TownEffects.receive(n);
    if (message.kind() == 8) GhostPlacement.receive(n);
    if (message.kind() == 7) WorldOverlay.buildConflicts(n);
    if (message.kind() == 6
        && mc.player != null
        && mc.player.containerMenu instanceof MachineMenu menu
        && menu.containerId == message.menu()) menu.snapshot = n;
    if (message.kind() == 5) TimberSweep.receive(n);
    if (message.kind() == 0
        && mc.player != null
        && mc.player.containerMenu instanceof WorkMenu menu
        && menu.containerId == message.menu()) menu.snapshot = n;
    if (message.kind() == 1) {
      protectedChunks.clear();
      for (long chunk : n.getLongArray("Chunks")) protectedChunks.add(chunk);
      protectionDimension = n.getString("Dimension");
    }
    if (message.kind() == 4 && mc.level != null) {
      var orb = mc.level.getEntity(n.getInt("Orb"));
      var player = mc.level.getEntity(n.getInt("Player"));
      if (orb instanceof LuminaOrb && player instanceof net.minecraft.world.entity.player.Player)
        mc.particleEngine.add(
            new net.minecraft.client.particle.ItemPickupParticle(
                mc.getEntityRenderDispatcher(), mc.renderBuffers(), mc.level, orb, player));
    }
    if (message.kind() == 3) {
      lumina = Math.max(0, n.getInt("Lumina"));
      luminaThirds = Math.max(0, Math.min(2, n.getInt("Thirds")));
    }
    if (message.kind() == 2) {
      Screen previous = mc.screen;
      mc.setScreen(
          new ConfirmScreen(
              yes -> {
                Network.CHANNEL.sendToServer(new Network.Confirm(n.getUUID("Token"), yes));
                mc.setScreen(previous);
              },
              Component.literal(
                  n.getBoolean("Protect") ? "Protect this chunk?" : "Revoke chunk protection?"),
              Component.literal(
                  "Chunk " + n.getInt("X") + ", " + n.getInt("Z") + " — all heights")));
    }
  }
}
