package dev.automatons.client;

import dev.automatons.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/** Opt-in screenshots of the release tower, isolated by the existing smoke launcher. */
public final class GuardUpdateReview {
  private static int ticks;
  private static boolean waiting;
  private static BuildingProject project;
  private static BlockPos door, first, second;
  private static BlockState firstState, secondState;

  private static void server(java.util.function.Consumer<ServerPlayer> action) {
    var mc = Minecraft.getInstance();
    waiting = true;
    mc.getSingleplayerServer()
        .execute(
            () -> {
              try {
                action.accept(
                    mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID()));
              } catch (Throwable error) {
                error.printStackTrace();
                mc.execute(mc::stop);
              } finally {
                mc.execute(() -> waiting = false);
              }
            });
  }

  private static void setup(ServerPlayer p) {
    var l = p.serverLevel();
    BlockPos anchor = new BlockPos(1800, 80, 1800);
    for (BlockPos at :
        BlockPos.betweenClosed(anchor.offset(-16, -1, -20), anchor.offset(16, 10, 16)))
      l.setBlock(at, (at.getY() == 79 ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
    l.setDayTime(6000);
    l.setWeatherParameters(0, 100000, false, false);
    l.setBlock(anchor, Automatons.TOTEM.get().defaultBlockState(), 3);
    var site = (Station) l.getBlockEntity(anchor);
    site.owner = p.getUUID();
    WorksiteGameTests.readyFixture(site, WorksitePurpose.GUARD_TOWER);
    project = site.project();
    project.front = Direction.NORTH;
    for (var cell : project.template(l).cells) {
      var at = project.template(l).world(anchor, project.front, cell.local());
      if (!at.equals(anchor)) l.setBlock(at, cell.state(), 2);
      project.completed.add(at.asLong());
    }
    door = BuildingEntrances.settlement(project, l).door();
    first = project.chests(l).get(0);
    second = project.chests(l).get(1);
    firstState = l.getBlockState(first);
    secondState = l.getBlockState(second);
    p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
    p.getAbilities().flying = true;
    p.onUpdateAbilities();
    Vec3 seam = GuardDoor.seam(door, l.getBlockState(door));
    p.teleportTo(l, seam.x - 3, seam.y + 1, seam.z - 7, -23, 12);
  }

  private static void shot(String label) {
    var mc = Minecraft.getInstance();
    Screenshot.grab(
        mc.gameDirectory, "automatons-0173-" + label + ".png", mc.getMainRenderTarget(), c -> {});
  }

  public static void tick() {
    var mc = Minecraft.getInstance();
    if (waiting) return;
    int t = ++ticks;
    if (t == 1) {
      mc.options.hideGui = true;
      server(GuardUpdateReview::setup);
    }
    if (t == 80) shot("tower-door-closed");
    if (t == 90)
      server(
          p -> {
            // Exercise the complete six-part door through its block interaction.
            p.setItemInHand(
                net.minecraft.world.InteractionHand.MAIN_HAND,
                net.minecraft.world.item.ItemStack.EMPTY);
            var l = p.serverLevel();
            Automatons.GUARD_DOOR
                .get()
                .use(
                    l.getBlockState(door),
                    l,
                    door,
                    p,
                    net.minecraft.world.InteractionHand.MAIN_HAND,
                    new net.minecraft.world.phys.BlockHitResult(
                        Vec3.atCenterOf(door), Direction.NORTH, door, false));
          });
    if (t == 120) shot("tower-door-open");
    if (t == 130)
      server(
          p -> {
            var l = p.serverLevel();
            l.setBlock(first, Blocks.AIR.defaultBlockState(), 3);
            l.setBlock(second, Blocks.AIR.defaultBlockState(), 3);
            l.setBlock(first, Construction.chestState(l, first, firstState), 3);
            p.teleportTo(l, first.getX() + 3, first.getY(), first.getZ() - 2.5, 35, 25);
          });
    if (t == 170) shot("single-chest-stone-floor");
    if (t == 180)
      server(
          p ->
              p.serverLevel()
                  .setBlock(
                      second, Construction.chestState(p.serverLevel(), second, secondState), 3));
    if (t == 210) shot("joined-chest-stone-floor");
    if (t == 230) {
      System.out.println("GUARD_UPDATE_REVIEW_COMPLETE");
      mc.stop();
    }
  }
}
