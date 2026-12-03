package dev.automatons.client;

import dev.automatons.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;

/** Opt-in two-client acceptance fixture in disposable smoke worlds only. */
public final class ElevatorMultiplayerReview {
  private static int phase, peak, samples, openingBaseline;
  private static long landed;
  private static double error;
  private static boolean connecting, observing, sawLower;
  private static boolean playersHealthy;
  private static UUID observedLift;
  private static int stableClientTicks;
  private static String positioningPhase = "";
  private static final java.lang.reflect.Field TELEPORT_PENDING =
      net.minecraftforge.fml.util.ObfuscationReflectionHelper.findField(
          net.minecraft.server.network.ServerGamePacketListenerImpl.class, "f_9766_");

  static boolean teleportPending(ServerPlayer player) {
    try {
      return TELEPORT_PENDING.get(player.connection) != null;
    } catch (IllegalAccessException e) {
      throw new IllegalStateException(e);
    }
  }

  private static final java.util.concurrent.atomic.AtomicInteger openings =
      new java.util.concurrent.atomic.AtomicInteger();

  private static Path directory() {
    return Minecraft.getInstance().gameDirectory.toPath();
  }

  private static void marker(String name, String value) {
    try {
      Files.writeString(directory().resolve(name), value);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  public static void sound(net.minecraft.client.resources.sounds.SoundInstance sound) {
    if (sound.getLocation().toString().equals("minecraft:block.fence_gate.open"))
      openings.incrementAndGet();
  }

  public static void open() {
    var server = Minecraft.getInstance().getSingleplayerServer();
    server.setUsesAuthentication(false);
    if (!server.publishServer(GameType.SPECTATOR, false, 25578))
      throw new IllegalStateException("Disposable elevator LAN port unavailable");
    marker("elevator-lan.ready", "25578");
    System.out.println("ELEVATOR_LAN_READY port=25578");
  }

  /** Do not start a ride while either client is still applying the fixture's initial teleport. */
  public static void positioned() {
    var mc = Minecraft.getInstance();
    if (mc.level == null || mc.player == null) return;
    Path host =
        System.getProperty("automatons.elevatorObserver") == null
            ? directory()
            : Path.of(System.getProperty("automatons.elevatorObserver"));
    try {
      if (!Files.exists(host.resolve("elevator-lan.phase"))) return;
      String phase = Files.readString(host.resolve("elevator-lan.phase"));
      if (!phase.equals(positioningPhase)) {
        positioningPhase = phase;
        stableClientTicks = 0;
      }
      boolean returning = phase.equals("reboarding");
      if (!returning && !phase.equals("boarding")) return;
      if (mc.getOverlay() != null || mc.screen != null) {
        stableClientTicks = 0;
        return;
      }
      if (++stableClientTicks < 40) return;
      Path ready =
          host.resolve(
              (returning ? "elevator-repositioned-" : "elevator-positioned-")
                  + mc.player.getUUID());
      if (Files.exists(ready)) return;
      for (var e : mc.level.entitiesForRendering())
        if (e instanceof QuarryElevator lift
            && (returning ? lift.atLower() : lift.atUpper())
            && lift.supported(mc.player)) {
          Files.writeString(ready, "Client applied the fixture teleport onto the stationary deck");
          return;
        }
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  public static boolean host(ServerPlayer host, QuarryElevator lift, List<Lumberton> workers) {
    observedLift = lift.getUUID();
    var level = host.serverLevel();
    var observer =
        level.getServer().getPlayerList().getPlayers().stream()
            .filter(p -> p != host)
            .findFirst()
            .orElse(null);
    if (observer == null && phase != 4) return false;
    var project = WorldData.get(level).buildings.get(lift.site);
    var layout = new QuarryElevatorLayout(project, level);
    if (phase == 0) {
      openingBaseline = openings.get();
      marker("elevator-lan.phase", "boarding");
      int index = 2;
      for (var p : List.of(host, observer)) {
        var seat = layout.seats.get(index++);
        p.setGameMode(GameType.SURVIVAL);
        p.setHealth(p.getMaxHealth());
        p.connection.teleport(seat.getX() + .5, seat.getY(), seat.getZ() + .5, 0, 25);
      }
      for (int i = 0; i < workers.size(); i++)
        workers.get(i).setPos(net.minecraft.world.phys.Vec3.atBottomCenterOf(layout.upper.get(i)));
      phase = -1;
      landed = 0;
      return false;
    }
    if (phase == -1) {
      if (teleportPending(host) || teleportPending(observer)) return false;
      if (!Files.exists(directory().resolve("elevator-positioned-" + host.getUUID()))
          || !Files.exists(directory().resolve("elevator-positioned-" + observer.getUUID())))
        return false;
      if (landed == 0) landed = level.getGameTime();
      if (level.getGameTime() - landed < 20) return false;
      marker("elevator-lan.phase", "start");
      phase = 1;
    }
    if (phase == -2) {
      if (teleportPending(host) || teleportPending(observer)) return false;
      if (!Files.exists(directory().resolve("elevator-repositioned-" + host.getUUID()))
          || !Files.exists(directory().resolve("elevator-repositioned-" + observer.getUUID())))
        return false;
      if (landed == 0) landed = level.getGameTime();
      if (level.getGameTime() - landed < 20) return false;
      marker("elevator-lan.phase", "return");
      phase = 3;
    }
    if (phase == 1) {
      boolean busy = false;
      for (var w : workers) busy |= lift.travel(w, false);
      if (!busy && lift.atLower()) {
        phase = 2;
        landed = level.getGameTime();
      }
    } else if (phase == 2 && level.getGameTime() - landed >= 40) {
      // Unloading workers can push standing players into the gate threshold. Stage the
      // next boarding only after they have exited, just as players step back inside.
      int index = 2;
      for (var p : List.of(host, observer)) {
        var seat = layout.seats.get(index++);
        p.connection.teleport(seat.getX() + .5, lift.getY() + 1, seat.getZ() + .5, 0, 25);
      }
      marker("elevator-lan.phase", "reboarding");
      phase = -2;
      landed = 0;
    } else if (phase == 3) {
      boolean busy = false;
      for (var w : workers) busy |= lift.travel(w, true);
      if (!busy && lift.atUpper()) {
        playersHealthy =
            host.getHealth() == host.getMaxHealth()
                && observer.getHealth() == observer.getMaxHealth();
        phase = 4;
        marker("elevator-lan.phase", "done");
      }
    } else if (phase == 4 && Files.exists(directory().resolve("elevator-observer.pass"))) {
      int sounds = openings.get() - openingBaseline;
      boolean ok = peak == 4 && samples > 40 && error < .01 && sounds == 1 && playersHealthy;
      System.out.println(
          (ok ? "ELEVATOR_MULTIPLAYER_COMPLETE" : "ELEVATOR_MULTIPLAYER_FAILED")
              + " peak="
              + peak
              + " playerSamples="
              + samples
              + " footError="
              + error
              + " openings="
              + sounds);
      if (!ok) {
        phase = 5;
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().stop());
        throw new IllegalStateException("Multiplayer elevator acceptance failed");
      }
      return true;
    }
    return false;
  }

  static void serverSample(net.minecraft.server.MinecraftServer server) {
    if (phase != 1 && phase != 3) return;
    for (var p : server.getPlayerList().getPlayers()) {
      if (!(p.getVehicle() instanceof QuarryElevator lift)
          || !lift.getUUID().equals(observedLift)
          || !lift.moving()) continue;
      peak = Math.max(peak, lift.getPassengers().size());
      samples++;
      double gap = Math.abs(p.getY() - lift.getY() - 1);
      if (gap > error && gap > .01)
        System.out.println(
            "ELEVATOR_END_TICK_GAP player="
                + p.getGameProfile().getName()
                + " feet="
                + p.getY()
                + " deck="
                + (lift.getY() + 1));
      error = Math.max(error, gap);
    }
  }

  public static void observerTick() {
    var mc = Minecraft.getInstance();
    var host = Path.of(System.getProperty("automatons.elevatorObserver"));
    try {
      if (!connecting
          && mc.screen instanceof net.minecraft.client.gui.screens.TitleScreen
          && Files.exists(host.resolve("elevator-lan.ready"))) {
        connecting = true;
        net.minecraft.client.gui.screens.ConnectScreen.startConnecting(
            mc.screen,
            mc,
            net.minecraft.client.multiplayer.resolver.ServerAddress.parseString("127.0.0.1:25578"),
            new net.minecraft.client.multiplayer.ServerData(
                "Elevator test", "127.0.0.1:25578", true),
            false);
      }
      if (mc.level == null
          || mc.player == null
          || !Files.exists(host.resolve("elevator-lan.phase"))) return;
      String stage = Files.readString(host.resolve("elevator-lan.phase"));
      if (!observing) {
        observing = true;
        openingBaseline = openings.get();
      }
      for (var entity : mc.level.entitiesForRendering())
        if (entity instanceof QuarryElevator lift) {
          if (lift.atLower()) sawLower = true;
          if (lift.moving() && mc.player.getVehicle() == lift) {
            samples++;
            error = Math.max(error, Math.abs(mc.player.getY() - lift.getY() - 1));
            peak = Math.max(peak, lift.getPassengers().size());
          }
        }
      if (stage.equals("done")) {
        int sounds = openings.get() - openingBaseline;
        boolean ok =
            ElevatorRenderReview.finish()
                && sawLower
                && samples > 20
                && error < .25
                && peak == 4
                && sounds == 1
                && mc.player.getHealth() == mc.player.getMaxHealth();
        System.out.println(
            (ok ? "ELEVATOR_OBSERVER_COMPLETE" : "ELEVATOR_OBSERVER_FAILED")
                + " samples="
                + samples
                + " footError="
                + error
                + " peak="
                + peak
                + " openings="
                + sounds);
        if (ok)
          Files.writeString(
              host.resolve("elevator-observer.pass"),
              "Verified two players plus two workers, both directions, gate opening once");
        net.minecraft.client.Screenshot.grab(
            mc.gameDirectory,
            "automatons-0170-elevator-multiplayer.png",
            mc.getMainRenderTarget(),
            c -> {});
        mc.stop();
      }
    } catch (Exception e) {
      System.out.println("ELEVATOR_OBSERVER_FAILED " + e);
      mc.stop();
    }
  }
}
