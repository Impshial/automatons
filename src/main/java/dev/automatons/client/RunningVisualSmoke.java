package dev.automatons.client;

import dev.automatons.*;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;

/** Explicit opt-in, isolated-world views of the packaged runtime rig and imported structures. */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(
    modid = Automatons.ID,
    value = net.minecraftforge.api.distmarker.Dist.CLIENT)
public final class RunningVisualSmoke {
  private static final BlockPos HOME = new BlockPos(-3, 64, 0), ANCHOR = new BlockPos(8, 64, -2);
  private static final List<UUID> models = new ArrayList<>();
  private static UUID courierId, recipientId;
  private static volatile int passagePhase, finishAt;
  private static volatile String pendingShot = "";
  private static boolean doorOpened;
  private static final BlockPos PASSAGE_DOOR = new BlockPos(-8, 64, 5);

  @net.minecraftforge.eventbus.api.SubscribeEvent
  public static void observeDoor(net.minecraftforge.event.TickEvent.ServerTickEvent event) {
    if (!Boolean.getBoolean("automatons.runningReview")
        || courierId == null
        || event.phase != net.minecraftforge.event.TickEvent.Phase.END
        || doorOpened) return;
    var server = Minecraft.getInstance().getSingleplayerServer();
    if (server == null) return;
    var state = server.overworld().getBlockState(PASSAGE_DOOR);
    if (state.getBlock() instanceof DoorBlock && state.getValue(DoorBlock.OPEN)) {
      doorOpened = true;
      System.out.println("AUTOMATONS_RUNNING_DOOR_OPEN " + state);
    }
  }

  private static void server(java.util.function.Consumer<ServerPlayer> action) {
    var mc = Minecraft.getInstance();
    mc.getSingleplayerServer()
        .execute(
            () -> {
              var p = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
              if (p != null) action.accept(p);
            });
  }

  private static void shot(String name) {
    var mc = Minecraft.getInstance();
    Screenshot.grab(
        mc.gameDirectory,
        "automatons-running-" + name + ".png",
        mc.getMainRenderTarget(),
        c -> System.out.println("AUTOMATONS_RUNNING_IMAGE " + name));
  }

  private static void camera(double x, double y, double z, float yaw, float pitch) {
    server(p -> p.teleportTo(p.serverLevel(), x, y, z, yaw, pitch));
  }

  public static void tick(int tick) {
    var mc = Minecraft.getInstance();
    if (tick == 5)
      server(
          p -> {
            var l = p.serverLevel();
            l.getEntitiesOfClass(Lumberton.class, new AABB(-20, 60, -20, 24, 90, 24))
                .forEach(Lumberton::discard);
            Station home = (Station) l.getBlockEntity(HOME);
            home.showNames(false);
            l.setBlock(ANCHOR, Automatons.TOTEM.get().defaultBlockState(), 3);
            Station anchor = (Station) l.getBlockEntity(ANCHOR);
            anchor.owner = p.getUUID();
            anchor.logisticsHome = home.identity;
            anchor.purpose = WorksitePurpose.WAREHOUSE;
            BuildingProject warehouse = new BuildingProject();
            warehouse.anchor = ANCHOR;
            warehouse.home = home.identity;
            warehouse.owner = p.getUUID();
            warehouse.totem = anchor.identity;
            var template = warehouse.template(l);
            for (var c : template.cells) {
              BlockPos at = template.world(ANCHOR, Direction.NORTH, c.local());
              if (at.equals(ANCHOR)) continue;
              l.setBlock(at, c.state(), 2);
              if (!c.state().isAir()) warehouse.completed.add(at.asLong());
            }
            warehouse.ready = warehouse.approved = true;
            warehouse.reason = "Warehouse ready";
            WorldData.get(l).buildings.put(anchor.identity, warehouse);
            for (BlockPos at : warehouse.chests(l))
              if (warehouse.handler(l, at) == null)
                throw new IllegalStateException("Client warehouse lid blocked");
            MinePlan mine = new MinePlan();
            mine.rustic = true;
            mine.entrance = new BlockPos(-8, 64, -8);
            mine.stage = MinePlan.Stage.READY;
            var minehead = mine.minehead(l);
            for (var c : minehead.cells)
              l.setBlock(minehead.world(mine.entrance, Direction.NORTH, c.local()), c.state(), 2);
            for (int job = 0; job <= 3; job++) {
              Lumberton w = Automatons.LUMBERTON.get().create(l);
              w.owner = p.getUUID();
              w.homeId = home.identity;
              w.home = HOME;
              w.homeDimension = l.dimension().location().toString();
              w.setJob(job);
              w.setNoAi(true);
              w.showNames(false);
              w.moveTo(-6 + job * 4 + .5, 64, 4.5, 0, 0);
              l.addFreshEntity(w);
              if (job == WorkerJob.RUNNERTON) w.assign(anchor);
              w.authorized = false;
              w.state("Waiting for deliveries");
              home.workers.add(w.getUUID());
              models.add(w.getUUID());
              if (job == 3)
                for (int i = 0; i < 18; i++)
                  w.cargo.setStackInSlot(
                      i, new ItemStack(i % 2 == 0 ? Items.COBBLESTONE : Items.TORCH, i + 1));
            }
            LogisticsNetwork.get((Lumberton) l.getEntity(models.get(3))).refresh(l);
            System.out.println(
                "AUTOMATONS_RUNNING_FIXTURE chestBlocks="
                    + warehouse.chests(l).size()
                    + " anchorPreserved="
                    + (l.getBlockEntity(ANCHOR) == anchor));
            p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            p.teleportTo(l, .5, 66, 14, 180, 15);
          });
    if (tick == 40) {
      mc.options.hideGui = true;
      server(
          p -> {
            p.closeContainer();
            var l = p.serverLevel();
            for (UUID id : models) if (l.getEntity(id) != null) l.getEntity(id).discard();
            Station home = (Station) l.getBlockEntity(HOME),
                anchor = (Station) l.getBlockEntity(ANCHOR);
            WorldData.get(l).buildings.get(anchor.identity).ready = true;
            anchor.changed();
            for (int x = -15; x <= -2; x++)
              for (int z = 4; z <= 18; z++) {
                l.setBlock(new BlockPos(x, 63, z), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 64; y <= 65; y++)
                  l.setBlock(new BlockPos(x, y, z), Blocks.STONE.defaultBlockState(), 3);
              }
            for (int x = -14; x <= -2; x++)
              for (int y = 64; y <= 65; y++)
                l.setBlock(new BlockPos(x, y, 5), Blocks.AIR.defaultBlockState(), 3);
            for (int z = 5; z <= 17; z++)
              for (int y = 64; y <= 65; y++)
                l.setBlock(new BlockPos(-14, y, z), Blocks.AIR.defaultBlockState(), 3);
            var door =
                Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST);
            l.setBlock(PASSAGE_DOOR, door, 2);
            l.setBlock(
                PASSAGE_DOOR.above(),
                door.setValue(
                    DoorBlock.HALF,
                    net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER),
                2);
            BlockPos site = new BlockPos(-14, 64, 18);
            l.setBlock(site, Automatons.TOTEM.get().defaultBlockState(), 3);
            Station work = (Station) l.getBlockEntity(site);
            work.owner = home.owner;
            WorksiteGameTests.readyFixture(work, WorksitePurpose.LUMBER);
            Lumberton recipient = Automatons.LUMBERTON.get().create(l);
            recipient.owner = home.owner;
            recipient.homeId = home.identity;
            recipient.home = HOME;
            recipient.homeDimension = l.dimension().location().toString();
            recipient.setJob(1);
            recipient.setNoAi(true);
            recipient.showNames(false);
            recipient.moveTo(-13.5, 64, 17.5, 180, 0);
            l.addFreshEntity(recipient);
            recipient.assign(work);
            recipientId = recipient.getUUID();
            Lumberton courier = Automatons.LUMBERTON.get().create(l);
            courier.owner = home.owner;
            courier.homeId = home.identity;
            courier.home = HOME;
            courier.homeDimension = l.dimension().location().toString();
            courier.setJob(3);
            courier.showNames(false);
            courier.moveTo(-3.5, 64, 5.5, 90, 0);
            l.addFreshEntity(courier);
            courier.assign(anchor);
            courierId = courier.getUUID();
            Balance.DEBUG_WORK.set(true);
            BuildingProject warehouse = WorldData.get(l).buildings.get(anchor.identity);
            RunningGameTests.carriedParcel(courier, recipient, new ItemStack(Items.IRON_AXE));
          });
    }
    if (tick > 45 && tick % 5 == 0 && finishAt == 0)
      server(
          p -> {
            var l = p.serverLevel();
            Lumberton courier = (Lumberton) l.getEntity(courierId),
                recipient = (Lumberton) l.getEntity(recipientId);
            if (courier == null || recipient == null) return;
            if (tick % 200 == 0)
              System.out.println(
                  "AUTOMATONS_RUNNING_ROUTE tick="
                      + tick
                      + " status="
                      + courier.status()
                      + " position="
                      + courier.position()
                      + " path="
                      + courier.getNavigation().getPath()
                      + " cargo="
                      + courier.cargo.serializeNBT()
                      + " reports="
                      + LogisticsNetwork.get(courier).reports.values().stream()
                          .filter(r -> r.loaded)
                          .count());
            p.teleportTo(l, courier.getX(), courier.getY() + 6, courier.getZ() + 4, 180, 58);
            doorOpened |= l.getBlockState(PASSAGE_DOOR).getValue(DoorBlock.OPEN);
            if (passagePhase == 0
                && courier.getX() < -5
                && courier.getZ() > 4
                && courier.getZ() < 6) {
              passagePhase = 1;
              pendingShot = "corridor-door";
            }
            if (passagePhase == 1 && courier.getX() < -12 && courier.getZ() > 7) {
              passagePhase = 2;
              pendingShot = "corridor-corner";
            }
            if (Inventories.axe(recipient.activeTool())) {
              if (!doorOpened || passagePhase != 2 || courier.distanceToSqr(recipient) > 30) {
                System.out.println(
                    "AUTOMATONS_RUNNING_PASSAGE_FAILED door="
                        + doorOpened
                        + " phase="
                        + passagePhase
                        + " distance="
                        + courier.distanceToSqr(recipient)
                        + " courier="
                        + courier.position()
                        + " recipient="
                        + recipient.position());
                Minecraft.getInstance().execute(() -> Minecraft.getInstance().stop());
                return;
              }
              courier.setNoAi(true);
              pendingShot = "physical-handoff";
              finishAt = tick + 30;
              System.out.println(
                  "AUTOMATONS_RUNNING_PASSAGE door=true corner=true physicalHandoff=true width="
                      + courier.getBbWidth()
                      + " height="
                      + courier.getBbHeight());
            }
          });
    if (!pendingShot.isEmpty()) {
      shot(pendingShot);
      pendingShot = "";
    }
    if (finishAt > 0 && tick >= finishAt) {
      System.out.println("AUTOMATONS_RUNNING_VISUAL_COMPLETE");
      mc.stop();
    }
    if (tick == 2200) {
      System.out.println("AUTOMATONS_RUNNING_PASSAGE_FAILED timeout");
      mc.stop();
    }
  }
}
