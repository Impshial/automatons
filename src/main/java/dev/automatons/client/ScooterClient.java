package dev.automatons.client;

import java.util.*;
import dev.automatons.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=Automatons.ID,value=Dist.CLIENT)
public final class ScooterClient {
  static final Map<String,ScooterPlayerRenderer> riders=new HashMap<>();
  @SubscribeEvent public static void rider(net.minecraftforge.client.event.RenderPlayerEvent.Pre e) {
    if(!(e.getEntity().getVehicle() instanceof Scooter)||e.getRenderer() instanceof ScooterPlayerRenderer)return;
    var player=(net.minecraft.client.player.AbstractClientPlayer)e.getEntity();
    var renderer=riders.get(player.getModelName());if(renderer==null)return;
    e.setCanceled(true);
    renderer.render(player,player.getYRot(),e.getPartialTick(),e.getPoseStack(),e.getMultiBufferSource(),e.getPackedLight());
  }
  private static final Map<Scooter,Motor> motors=new WeakHashMap<>();
  private static boolean held;
  private static int vehicle=-1,ticks;
  private static float forward,turn;
  @SubscribeEvent public static void tick(TickEvent.ClientTickEvent e) {
    if(e.phase!=TickEvent.Phase.END)return;
    var mc=Minecraft.getInstance();ticks++;
    boolean key=MachineClient.ENGINE.isDown(),pressed=key&&!held;held=key;
    if(mc.level==null){motors.values().forEach(Motor::end);motors.clear();vehicle=-1;return;}
    if(ticks%10==0){motors.values().removeIf(Motor::isStopped);for(var entity:mc.level.entitiesForRendering())
      if(entity instanceof Scooter s&&s.ignition()&&!motors.containsKey(s)){var motor=new Motor(s);motors.put(s,motor);mc.getSoundManager().play(motor);}}
    if(mc.player==null||!(mc.player.getVehicle() instanceof Scooter s)){vehicle=-1;return;}
    if(vehicle!=s.getId()){vehicle=s.getId();mc.player.setYRot(s.getYRot());mc.player.yRotO=s.getYRot();mc.player.setXRot(20);mc.player.xRotO=20;}
    float nextForward=mc.screen==null?(mc.options.keyUp.isDown()?1:mc.options.keyDown.isDown()?-1:0):0;
    float nextTurn=mc.screen==null?(mc.options.keyLeft.isDown()?1:mc.options.keyRight.isDown()?-1:0):0;
    if(nextForward!=forward||nextTurn!=turn||pressed||ticks%5==0)
      Network.CHANNEL.sendToServer(new ScooterActions.Input(s.getId(),nextForward,nextTurn,pressed&&mc.screen==null));
    forward=nextForward;turn=nextTurn;
  }
  private static final class Motor extends AbstractTickableSoundInstance {
    private final Scooter scooter;
    Motor(Scooter s){super(ScooterContent.RUN.get(),SoundSource.NEUTRAL,RandomSource.create());scooter=s;looping=true;delay=0;volume=.22f;}
    public void end(){stop();}
    @Override public void tick(){if(scooter.isRemoved()||!scooter.ignition()){stop();return;}x=scooter.getX();y=scooter.getY();z=scooter.getZ();
      double motion=Math.hypot(scooter.getX()-scooter.xo,scooter.getZ()-scooter.zo);pitch=.85f+(float)Math.min(.45,motion*.8);}
  }
}
