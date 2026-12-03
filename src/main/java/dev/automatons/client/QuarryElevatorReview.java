package dev.automatons.client;

import dev.automatons.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;

/** Opt-in review in instance_smoke's disposable world; no player save is opened. */
public final class QuarryElevatorReview {
  private static int ticks;
  private static volatile int stage;
  private static boolean pressed;
  private static int playerSamples;
  private static double playerFootError;
  private static long landed;
  private static volatile boolean done, ready;
  private static UUID siteId;
  private static final List<UUID> workers = new ArrayList<>();
  private static final Set<String> shots = new HashSet<>();
  private static double previous, maxFootError;
  private static int samples, reverseSteps;
  private static boolean previousMoving, previousAscending;

  private static void server(java.util.function.Consumer<ServerPlayer> action) {
    var mc = Minecraft.getInstance();
    mc.getSingleplayerServer()
        .execute(
            () -> {
              var player =
                  mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
              if (player != null) action.accept(player);
            });
  }

  private static void shot(String name) {
    if (!shots.add(name)) return;
    var mc = Minecraft.getInstance();
    Screenshot.grab(
        mc.gameDirectory,
        "automatons-0170-elevator-" + name + ".png",
        mc.getMainRenderTarget(),
        c -> {});
    System.out.println("QUARRY_ELEVATOR_SHOT " + name);
  }

  public static void tick() {
    var mc = Minecraft.getInstance();
    if (ticks > 0 && !ready) return;
    int t = ++ticks;
    if (t == 1) {
      mc.setScreen(null);
      mc.options.hideGui = true;
      mc.options.fov().set(65);
      server(
          player -> {
            var l = player.serverLevel();
            l.setDayTime(6000);
            l.setWeatherParameters(6000, 0, false, false);
            for (Entity e :
                l.getEntitiesOfClass(
                    Entity.class,
                    new AABB(-35, 60, -35, 35, 100, 40),
                    e -> !(e instanceof net.minecraft.world.entity.player.Player))) e.discard();
            for (BlockPos b :
                BlockPos.betweenClosed(new BlockPos(-32, 69, -32), new BlockPos(32, 92, 35)))
              l.setBlock(
                  b,
                  b.getY() < 80 ? Blocks.DIRT.defaultBlockState() : Blocks.AIR.defaultBlockState(),
                  18);
            BlockPos anchor = new BlockPos(0, 80, 0), hp = new BlockPos(-15, 80, -5);
            l.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 18);
            l.setBlock(hp, Automatons.PEDESTAL.get().defaultBlockState(), 18);
            Station s = (Station) l.getBlockEntity(anchor), home = (Station) l.getBlockEntity(hp);
            home.owner = player.getUUID();
            home.registerHome();
            s.owner = home.owner;
            s.logisticsHome = home.identity;
            WorksiteGameTests.readyFixture(s, WorksitePurpose.QUARRY);
            var p = s.project();
            p.front = Direction.SOUTH;
            p.approved = true;
            for (var cell : p.template(l).cells) {
              var pos = p.template(l).world(anchor, p.front, cell.local());
              if (!pos.equals(anchor))
                l.setBlock(pos, cell.state().rotate(p.template(l).rotationFor(p.front)), 18);
            }
            s.mine = new MinePlan();
            s.mine.quarry = QuarryPlan.create(l, p);
            s.mine.quarry.layer = 8;
            s.mine.quarry.elevatorDepth = 8;
            s.mine.entrance = new SiteLayout(p, l).shaft();
            s.mine.forward = p.front;
            s.mine.depotRequired = false;
            s.mine.stage = MinePlan.Stage.READY;
            for (int i = 0; i < 225; i++)
              for (int y = 0; y < 8; y++)
                l.setBlock(
                    s.mine.quarry.cell(s.mine, i).atY(79 - y), Blocks.AIR.defaultBlockState(), 18);
            var geometry = new QuarryElevatorLayout(p, l);
            for (BlockPos cell : geometry.floor)
              for (int y = 1; y <= 8; y++)
                l.setBlock(cell.below(y), Blocks.AIR.defaultBlockState(), 18);
            QuarryElevator.initialize(s);
            siteId = s.identity;
            for (int i = 0; i < 2; i++) {
              var w = Automatons.LUMBERTON.get().create(l);
              w.owner = home.owner;
              w.home = hp;
              w.homeId = home.identity;
              w.homeDimension = l.dimension().location().toString();
              w.setJob(WorkerJob.QUARRYTON);
              w.setPos(Vec3.atBottomCenterOf(geometry.upper.get(i)));
              l.addFreshEntity(w);
              w.assign(s);
              w.authorized = true;
              w.setNoAi(true);
              workers.add(w.getUUID());
            }
            player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            player.connection.teleport(23, 95, 35, 137, 27);
            if (Boolean.getBoolean("automatons.elevatorHost")) ElevatorMultiplayerReview.open();
            ready = true;
          });
    }
    if (t == 30)
      server(
          player -> {
            player.connection.teleport(-14.5, 80, -4.5, 90, 15);
            var home = (Station) player.serverLevel().getBlockEntity(new BlockPos(-15, 80, -5));
            home.loader.setStackInSlot(
                0, new net.minecraft.world.item.ItemStack(Automatons.LOADER.get()));
            net.minecraftforge.network.NetworkHooks.openScreen(
                player,
                home,
                b -> {
                  b.writeBoolean(false);
                  b.writeBlockPos(home.getBlockPos());
                });
          });
    if (t == 50) shot("loader-slot");
    if (t == 55) {
      mc.player.closeContainer();
      mc.setScreen(null);
      server(p -> p.connection.teleport(23, 95, 35, 137, 27));
    }
    if (t == 90) {
      shot("complete-quarry");
      server(p -> p.connection.teleport(3, 76, 16, -162, 0));
    }
    if (t == 125) shot("upper-dock");
    if (t > 150 && !done)
      server(
          player -> {
            var l = player.serverLevel();
            var project = WorldData.get(l).buildings.get(siteId);
            if (project == null) return;
            var s = (Station) l.getBlockEntity(project.anchor);
            var lift = QuarryElevator.get(s);
            if (t % 200 == 0)
              System.out.println(
                  "ELEVATOR_REVIEW_PROGRESS stage="
                      + stage
                      + " "
                      + lift.riderStatus()
                      + " "
                      + lift.diagnostic());
            var team = workers.stream().map(id -> (Lumberton) l.getEntity(id)).toList();
            for (var w : team) {
              w.getNavigation().tick();
              w.getMoveControl().tick();
            }
            if (stage == 0) {
              boolean busy = false;
              for (var w : team) busy |= lift.travel(w, false);
              if (!busy) {
                stage = 1;
                landed = l.getGameTime();
              }
            } else if (stage == 1) {
              if (lift.atUpper() && l.getGameTime() - landed > 50) stage = 2;
            } else if (stage == 2) {
              boolean busy = false;
              for (var w : team) busy |= lift.travel(w, true);
              if (!busy) {
                for (var w : team) w.setPos(w.position().add(-3, 0, 0));
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                var geometry = new QuarryElevatorLayout(project, l);
                var seat = geometry.seats.get(0);
                player.connection.teleport(seat.getX() + .5, seat.getY(), seat.getZ() + .5, 0, 25);
                stage = 9;
              }
            } else if (stage == 9 && !ElevatorMultiplayerReview.teleportPending(player)) stage = 10;
            else if (stage == 11 && lift.moving()) stage = 12;
            else if (stage == 12 && lift.atLower() && !player.isPassenger()) {
              var geometry = new QuarryElevatorLayout(project, l);
              var landing = geometry.lower.get(0).atY(lift.lowerY() + 1);
              player.connection.teleport(
                  landing.getX() + .5, landing.getY(), landing.getZ() + .5, 180, 15);
              stage = 13;
            } else if (stage == 13 && lift.atUpper()) stage = 14;
            else if (stage == 15 && lift.atLower()) stage = 16;
            else if (stage == 17 && lift.moving()) stage = 18;
            else if (stage == 18 && lift.atUpper() && !player.isPassenger()) {
              done = !Boolean.getBoolean("automatons.elevatorHost");
              stage = 19;
            }
            if (stage == 19 && Boolean.getBoolean("automatons.elevatorHost"))
              done = ElevatorMultiplayerReview.host(player, lift, team);
          });
    if (stage >= 10) {
      mc.options.hideGui = false;
      if (stage == 10) {
        QuarryElevatorClient.CONTROL.setKey(
            com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM.getOrCreate(
                org.lwjgl.glfw.GLFW.GLFW_KEY_K));
        KeyMapping.resetMapping();
      }
      QuarryElevator current = null;
      for (Entity entity : mc.level.entitiesForRendering())
        if (entity instanceof QuarryElevator lift) current = lift;
      if (current != null) {
        int action = current.playerAction(mc.player);
        if (stage == 10 && action == 2) {
          shot("player-remapped-lower-prompt");
          KeyMapping.click(QuarryElevatorClient.CONTROL.getKey());
          stage = 11;
        }
        if (stage == 14 && action == 1) {
          shot("player-call-prompt");
          KeyMapping.click(QuarryElevatorClient.CONTROL.getKey());
          stage = 15;
        }
        if (stage == 16) {
          // Walk through the open gates using ordinary client input.
          mc.options.keyUp.setDown(true);
          if (action == 3 && mc.player.getZ() < current.getZ() + .4) {
            mc.options.keyUp.setDown(false);
            shot("player-raise-prompt");
            KeyMapping.click(QuarryElevatorClient.CONTROL.getKey());
            stage = 17;
          }
        }
      }
    }
    for (Entity e : mc.level.entitiesForRendering())
      if (e instanceof QuarryElevator lift) {
        if (lift.moving()) {
          if (previousMoving
              && previousAscending == lift.ascending()
              && (lift.ascending() ? lift.getY() < previous - .001 : lift.getY() > previous + .001))
            reverseSteps++;
          for (Entity rider : lift.getPassengers())
            maxFootError = Math.max(maxFootError, Math.abs(rider.getY() - lift.getY() - 1));
          samples++;
          if (lift.getY() > 74 && lift.getY() < 76 && Math.abs(lift.getY() - previous) > .001)
            shot(
                (lift.ascending() ? "ascent-" : "descent-")
                    + (lift.getPassengers().isEmpty() ? "empty" : "loaded"));
        }
        previous = lift.getY();
        previousMoving = lift.moving();
        previousAscending = lift.ascending();
      }
    if (done && t > 180) {
      shot("returned-to-surface");
      System.out.println(
          "QUARRY_ELEVATOR_CLIENT_CONTACT samples="
              + samples
              + " maxError="
              + maxFootError
              + " reverseSteps="
              + reverseSteps);
      mc.options.keyUp.setDown(false);
      System.out.println(
          "QUARRY_PLAYER_CONTACT samples="
              + playerSamples
              + " maxError="
              + playerFootError
              + " remappedKey="
              + QuarryElevatorClient.CONTROL.getTranslatedKeyMessage().getString());
      System.out.println(
          ElevatorRenderReview.finish()
                  && shots.size() >= 10
                  && maxFootError < .25
                  && playerSamples > 20
                  && playerFootError < .25
                  && reverseSteps == 0
              ? "QUARRY_ELEVATOR_REVIEW_COMPLETE"
              : "QUARRY_ELEVATOR_REVIEW_FAILED shots=" + shots);
      mc.stop();
    }
    if (t > (Boolean.getBoolean("automatons.elevatorHost") ? 6000 : 1800)) {
      System.out.println("QUARRY_ELEVATOR_REVIEW_FAILED timeout stage=" + stage);
      mc.stop();
    }
  }

  static void serverSample(net.minecraft.server.MinecraftServer server) {
    if (siteId == null) return;
    for (var player : server.getPlayerList().getPlayers())
      if (player.getVehicle() instanceof QuarryElevator lift && siteId.equals(lift.site)) {
        playerFootError = Math.max(playerFootError, Math.abs(player.getY() - lift.getY() - 1));
        playerSamples++;
      }
  }
}
