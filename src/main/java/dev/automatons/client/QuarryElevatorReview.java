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
  private static int ticks, stage;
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
        "automatons-0162-elevator-" + name + ".png",
        mc.getMainRenderTarget(),
        c -> {});
    System.out.println("QUARRY_ELEVATOR_SHOT " + name);
  }

  public static void tick() {
    var mc = Minecraft.getInstance();
    if(ticks>0 && !ready)return;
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
          ready=true;
          });
    }
    if (t == 65) {
      shot("complete-quarry");
      server(p -> p.connection.teleport(3, 76, 16, -162, 0));
    }
    if (t == 95) shot("upper-dock");
    if (t > 100 && !done)
      server(
          player -> {
            var l = player.serverLevel();
            var project = WorldData.get(l).buildings.get(siteId);
            if (project == null) return;
            var s = (Station) l.getBlockEntity(project.anchor);
            var lift = QuarryElevator.get(s);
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
            } else {
              boolean busy = false;
              for (var w : team) busy |= lift.travel(w, true);
              if (!busy) done = true;
            }
          });
    for (Entity e : mc.level.entitiesForRendering())
      if (e instanceof QuarryElevator lift) {
        if (lift.moving()) {
          if(previousMoving && previousAscending==lift.ascending()
              && (lift.ascending()?lift.getY()<previous-.001:lift.getY()>previous+.001))reverseSteps++;
          for (Entity rider : lift.getPassengers())
            maxFootError = Math.max(maxFootError, Math.abs(rider.getY() - lift.getY() - 1));
          samples++;
          if (lift.getY() > 74 && lift.getY() < 76 && Math.abs(lift.getY() - previous) > .001)
            shot(
                (lift.ascending() ? "ascent-" : "descent-")
                    + (lift.getPassengers().isEmpty() ? "empty" : "loaded"));
        }
        previous = lift.getY();
        previousMoving=lift.moving();previousAscending=lift.ascending();
      }
    if (done && t > 180) {
      shot("returned-to-surface");
      System.out.println(
          "QUARRY_ELEVATOR_CLIENT_CONTACT samples=" + samples + " maxError=" + maxFootError+" reverseSteps="+reverseSteps);
      System.out.println(
          shots.size() >= 7 && maxFootError < .25
              ? "QUARRY_ELEVATOR_REVIEW_COMPLETE"
              : "QUARRY_ELEVATOR_REVIEW_FAILED shots=" + shots);
      mc.stop();
    }
    if (t > 1800) {
      System.out.println("QUARRY_ELEVATOR_REVIEW_FAILED timeout stage=" + stage);
      mc.stop();
    }
  }
}
