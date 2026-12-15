package dev.automatons;

import dev.luminancy.Infuser;
import dev.luminancy.Lumina;
import dev.luminancy.LuminaConfig;
import dev.luminancy.LuminaDrain;
import dev.luminancy.Luminall;
import dev.luminancy.LuminallBottle;
import dev.luminancy.Luminancy;
import dev.luminancy.LumiteShardItem;
import dev.luminancy.LuminallTankBlockEntity;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler.FluidAction;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_update")
@PrefixGameTestTemplate(false)
public final class Update0170GameTests {
  private static int serial;

  static BlockPos origin(GameTestHelper h) {
    BlockPos p = new BlockPos(20000 + 1024 * ++serial, 100, 20000);
    h.getLevel().getChunk(p);
    return p;
  }

  static ServerPlayer player(GameTestHelper h, BlockPos pos) {
    var p =
        FakePlayerFactory.get(
            h.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "UpdateTest"));
    p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
    p.setPos(Vec3.atBottomCenterOf(pos));
    return p;
  }

  static Station home(GameTestHelper h, BlockPos pos, UUID owner) {
    h.getLevel().getChunk(pos);
    h.getLevel().setBlock(pos, Automatons.PEDESTAL.get().defaultBlockState(), 3);
    var s = (Station) h.getLevel().getBlockEntity(pos);
    s.owner = owner;
    s.registerHome();
    return s;
  }







  @GameTest(template = "empty", timeoutTicks = 60)
  public static void network_boundaries_and_persistent_unloaded_regions(GameTestHelper h) {
    BlockPos at = origin(h);
    UUID owner = UUID.randomUUID();
    Station s = home(h, at, owner);
    ItemStack fresh = new ItemStack(Automatons.PEDESTAL.get());
    h.assertTrue(
        PedestalNetworks.eligible(h.getLevel(), owner, at.offset(128, 90, 0)).contains(s.identity),
        "128 boundary excluded");
    h.assertTrue(
        PedestalNetworks.eligible(h.getLevel(), owner, at.offset(144, 0, 0)).isEmpty(),
        "Ninth chunk accepted");
    for (int d : new int[] {255, 256})
      h.assertTrue(
          !PedestalNetworks.placementIssue(
                  h.getLevel(), UUID.randomUUID(), at.offset(d, 150, 0), fresh)
              .isEmpty(),
          "Touching/overlapping region accepted");
    h.assertTrue(
        PedestalNetworks.placementIssue(h.getLevel(), owner, at.east(272), fresh).isEmpty(),
        "Adjacent disjoint network rejected");
    h.assertTrue(
        !PedestalNetworks.placementIssue(h.getLevel(), owner, at.offset(181, 0, 181), fresh)
            .isEmpty(),
        "Diagonal overlap missed");
    h.assertTrue(
        PedestalNetworks.placementIssue(h.getLevel(), owner, at.offset(256, 0, 272), fresh)
            .isEmpty(),
        "Diagonal separation rejected");
    WorldData restored = WorldData.load(WorldData.get(h.getLevel()).save(new CompoundTag()));
    h.assertTrue(
        restored.homes.get(s.identity).pos().equals(at), "Persistent unloaded position lost");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void totem_without_pedestal_keeps_item_and_creates_no_session(GameTestHelper h) {
    BlockPos at = origin(h);
    var p = player(h, at);
    var stack = new ItemStack(Automatons.TOTEM.get(), 2);
    p.setItemInHand(InteractionHand.MAIN_HAND, stack);
    h.assertTrue(
        !TotemPlacement.begin(p, stack, at, Direction.NORTH)
            && stack.getCount() == 2
            && TotemPlacement.session(p) == null,
        "Rejected Totem created escrow/session or consumed item");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void moved_pedestal_preserves_identity_and_rejects_copied_token(GameTestHelper h) {
    BlockPos at = origin(h);
    var p = player(h, at);
    Station old = home(h, at, p.getUUID());
    UUID id = old.identity;
    old.inventory.setStackInSlot(0, new ItemStack(Luminancy.LUMINA_CORE.get()));
    WorldData data = WorldData.get(h.getLevel());
    UUID site = UUID.randomUUID();
    data.siteLinks.put(site, new WorldData.SiteLink(id, p.getUUID(), at.east(128)));
    ItemStack carried = PedestalNetworks.pack(old);
    h.getLevel().setBlock(at, Blocks.AIR.defaultBlockState(), 3);
    h.assertTrue(!data.homes.get(id).exists(), "Carried home still active");
    h.assertTrue(
        !PedestalNetworks.placementIssue(h.getLevel(), p.getUUID(), at.west(), carried).isEmpty(),
        "Unloaded linked Totem range ignored");
    BlockPos next = at.east(2);
    h.getLevel().setBlock(next.below(), Blocks.STONE.defaultBlockState(), 3);
    p.setItemInHand(InteractionHand.MAIN_HAND, carried.copy());
    var result =
        p.getMainHandItem()
            .useOn(
                new UseOnContext(
                    p,
                    InteractionHand.MAIN_HAND,
                    new BlockHitResult(
                        Vec3.atCenterOf(next.below()), Direction.UP, next.below(), false)));
    h.assertTrue(
        result.consumesAction() && h.getLevel().getBlockEntity(next) instanceof Station,
        "Normal carried item placement failed");
    Station placed = (Station) h.getLevel().getBlockEntity(next);
    h.assertTrue(
        placed.identity.equals(id) && !placed.inventory.getStackInSlot(0).isEmpty(),
        "Moved inventory or identity lost");
    h.assertTrue(
        !PedestalNetworks.placementIssue(h.getLevel(), p.getUUID(), at.east(5), carried).isEmpty(),
        "Copied move token was reusable");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void loader_square_covers_whole_chunks_and_stops_at_adjacent_network(GameTestHelper h) {
    BlockPos a = new BlockPos(0, 64, 0), b = a.east(272);
    var first = LoaderTickets.coverage(a);
    var second = LoaderTickets.coverage(b);
    h.assertTrue(
        first.contains(net.minecraft.world.level.ChunkPos.asLong(8, 0)),
        "Exact radius edge chunk absent");
    h.assertTrue(
        first.size()==289 && first.contains(net.minecraft.world.level.ChunkPos.asLong(8, 8)) && first.contains(net.minecraft.world.level.ChunkPos.asLong(-8,-8)),
        "Square corners missing");
    var common = new HashSet<>(first);
    common.retainAll(second);
    h.assertTrue(common.isEmpty(), "Adjacent square networks share a chunk");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void reservoir_infuses_at_eight_with_exact_saved_fraction(GameTestHelper h) {
    BlockPos at = origin(h);
    var level = h.getLevel();
    level.getChunk(at.east(8));
    level.setBlock(at, Luminancy.INFUSER.get().defaultBlockState(), 3);
    level.setBlock(at.east(8), Luminall.TANK.get().defaultBlockState(), 3);
    Infuser inf = (Infuser) level.getBlockEntity(at);
    LuminallTankBlockEntity source = (LuminallTankBlockEntity) level.getBlockEntity(at.east(8));
    source.tank.fill(new FluidStack(Luminall.SOURCE.get(), 1), FluidAction.EXECUTE);
    var shard = new ItemStack(Luminancy.LUMITE_SHARD.get());
    shard = LumiteShardItem.charge(shard, LumiteShardItem.CAPACITY - 1);
    inf.place(0, shard, UUID.randomUUID());
    for (int i = 0; i < LuminaConfig.INFUSE_INTERVAL.get(); i++) inf.advance(id -> null);
    h.assertTrue(
        inf.shards[0].is(Luminancy.INFUSED_LUMITE.get()) && source.tank.getFluidAmount() == 0,
        "Source at eight did not finish shard");
    CompoundTag saved = inf.saveWithoutMetadata();
    h.assertTrue(saved.getInt("FluidCreditThirds") == 2, "Paid sub-point remainder lost");
    inf.load(saved);
    inf.shards[0] = ItemStack.EMPTY;
    inf.place(0, new ItemStack(Luminancy.LUMITE_SHARD.get()), UUID.randomUUID());
    for (int i = 0; i < LuminaConfig.INFUSE_INTERVAL.get(); i++) inf.advance(id -> null);
    h.assertTrue(
        LumiteShardItem.paid(inf.shards[0]) == 2 && source.tank.getFluidAmount() == 0,
        "Saved remainder lost or duplicated");
    h.assertTrue(Infuser.TransferSource.block(at.east(8)).equals(inf.transferSource(0)),
        "Saved fluid credit lost its tank origin");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void infusion_rejects_outside_sphere_and_wrong_fluid(GameTestHelper h) {
    BlockPos at = origin(h);
    var level = h.getLevel();
    level.getChunk(at.east(9));
    level.setBlock(at, Luminancy.INFUSER.get().defaultBlockState(), 3);
    level.setBlock(at.east(9), Luminall.TANK.get().defaultBlockState(), 3);
    Infuser inf = (Infuser) level.getBlockEntity(at);
    LuminallTankBlockEntity source = (LuminallTankBlockEntity) level.getBlockEntity(at.east(9));
    source.tank.fill(new FluidStack(Luminall.SOURCE.get(), 200), FluidAction.EXECUTE);
    inf.place(0, new ItemStack(Luminancy.LUMITE_SHARD.get()), UUID.randomUUID());
    for (int i = 0; i < 20; i++) inf.advance(id -> null);
    h.assertTrue(
        LumiteShardItem.paid(inf.shards[0]) == 0 && source.tank.getFluidAmount() == 200,
        "Outside source drawn");
    level.setBlock(at.west(), Luminall.TANK.get().defaultBlockState(), 3);
    LuminallTankBlockEntity wrong = (LuminallTankBlockEntity) level.getBlockEntity(at.west());
    wrong.tank.fill(
        new FluidStack(net.minecraft.world.level.material.Fluids.WATER, 1000), FluidAction.EXECUTE);
    // A new source scan must inspect the incompatible reservoir too.
    inf.load(inf.saveWithoutMetadata());
    for (int i = 0; i < 20; i++) inf.advance(id -> null);
    h.assertTrue(
        LumiteShardItem.paid(inf.shards[0]) == 0 && wrong.tank.getFluidAmount() == 1000,
        "Incompatible fluid was charged");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 500)
  public static void legacy_builder_upgrade_cuts_flush_floor_pays_gates_and_recalls_once(
      GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.NORTH, 3);
    var level = h.getLevel();
    var lift = QuarryElevator.get(r.site());
    CompoundTag saved = lift.saveWithoutId(new CompoundTag());
    saved.getCompound("Motion").putBoolean("GatesInstalled", false);
    lift.load(saved);
    var project = r.site().project();
    Ledger ledger = Ledger.get(level.getServer());
    boolean upgradeRelease =
        net.minecraftforge.fml.ModList.get()
            .getModContainerById(Automatons.ID)
            .orElseThrow()
            .getModInfo()
            .getVersion()
            .toString()
            .equals("0.17.0");
    h.assertTrue(
        ledger.quarryUpgrade0170 == upgradeRelease,
        "One-time quarry discovery must run only in the 0.17.0 release");
    // Simulate a world that already completed discovery in 0.17.0 before this quarry existed.
    ledger.quarryUpgrade0170 = true;
    QuarryUpgrade.schedule(level.getServer());
    h.assertTrue(!project.elevatorUpgrade, "A later quarry was scheduled by a repeated scan");
    project.elevatorUpgrade = true;
    var quarry = r.site().mine.quarry;
    for (int i = 0; i < 225; i++)
      level.setBlock(quarry.cell(r.site().mine, i), Blocks.AIR.defaultBlockState(), 18);
    int desired = r.layout().top - 4;
    var w = Automatons.LUMBERTON.get().create(level);
    w.owner = r.home().owner;
    w.home = r.home().getBlockPos();
    w.homeId = r.home().identity;
    w.setJob(WorkerJob.BUILDINGTON);
    w.setNoAi(true);
    w.tools.setStackInSlot(0, new ItemStack(Automatons.HAMMER.get()));
    w.cargo.setStackInSlot(0, new ItemStack(Items.OAK_FENCE_GATE, 2));
    BlockPos chest = project.chests(level).get(0);
    BlockPos stance = chest.relative(project.front);
    for (Direction d : Direction.Plane.HORIZONTAL) {
      BlockPos candidate = chest.relative(d);
      if (MiningRules.supported(level, candidate)
          && level.noCollision(
              w, w.getDimensions(w.getPose()).makeBoundingBox(Vec3.atBottomCenterOf(candidate)))) {
        stance = candidate;
        break;
      }
    }
    w.setPos(Vec3.atBottomCenterOf(stance));
    level.addFreshEntity(w);
    var recalled = QuarryElevatorGameTests.worker(h, r, 0);
    recalled.setPos(Vec3.atBottomCenterOf(r.layout().lower.get(0).atY(desired + 1)));
    ledger.quarryRecall0170.add(recalled.getUUID());
    Ledger reloadedLedger = Ledger.load(ledger.save(new CompoundTag()));
    h.assertTrue(
        reloadedLedger.quarryUpgrade0170
            && reloadedLedger.quarryRecall0170.contains(recalled.getUUID()),
        "World upgrade marker or pending recall lost on reload");
    h.assertTrue(
        QuarryUpgrade.recall(recalled) && !ledger.quarryRecall0170.contains(recalled.getUUID()),
        "Upgrade did not return Quarry Miner home");
    h.assertTrue(
        recalled.blockPosition().distSqr(r.home().getBlockPos()) < 30,
        "Quarry Miner not returned to Pedestal");
    h.assertTrue(!QuarryUpgrade.recall(recalled), "Quarry Miner recalled twice");
    boolean[] reloaded = {false};
    h.onEachTick(
        () -> {
          BuildingProject active = r.site().project();
          QuarryUpgrade.tick(w, r.site(), r.site(), active);
          w.getNavigation().tick();
          w.getMoveControl().tick();
          if (!reloaded[0] && w.mining.carried(Items.OAK_FENCE_GATE) == 1) {
            WorldData.get(level).buildings.put(active.totem, BuildingProject.load(active.save()));
            reloaded[0] = true;
          }
          if (!r.site().project().elevatorUpgrade) {
            h.assertTrue(
                reloaded[0] && lift.gatesInstalled() && w.mining.carried(Items.OAK_FENCE_GATE) == 0,
                "Gate payment or reload wrong");
            h.assertTrue(
                quarry.elevatorDepth == 4 && lift.lowerY() == desired,
                "Upgrade did not publish flush lower stop");
            h.assertTrue(w.mining.carried(Items.DIRT) == 6, "Upgrade excavation lost normal drops");
            for (BlockPos pos : r.layout().floor)
              h.assertTrue(
                  level.isEmptyBlock(pos.atY(desired))
                      && level.getBlockState(pos.atY(desired - 1)).is(Blocks.DIRT),
                  "Upgrade over/under excavation");
            h.succeed();
          }
          if (h.getTick() % 100 == 0)
            System.out.println(
                "UPGRADE_TEST "
                    + w.position()
                    + " "
                    + w.status()
                    + " gates="
                    + w.mining.carried(Items.OAK_FENCE_GATE));
        });
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void drain_and_machine_use_one_millibucket_per_point(GameTestHelper h) {
    BlockPos pos = origin(h);
    var player = player(h, pos);
    Lumina.addThirds(player, 300);
    h.getLevel().setBlock(pos, Luminall.TANK.get().defaultBlockState(), 3);
    LuminallTankBlockEntity tank = (LuminallTankBlockEntity) h.getLevel().getBlockEntity(pos);
    int moved = LuminaDrain.transfer(player, tank);
    h.assertTrue(
        moved == 10 && tank.tank.getFluidAmount() == 10 && Lumina.thirds(player) == 270,
        "Drain changed physical production or exchange rate");
    var machine = MachineParts.ENTITY.get().create(h.getLevel());
    var result = machine.refuelContainer(LuminallBottle.create(250));
    CompoundTag saved = machine.saveWithoutId(new CompoundTag());
    h.assertTrue(
        result.is(Items.GLASS_BOTTLE) && saved.getInt("Fuel") == 750,
        "Machine bottle exchange rate wrong: " + saved);
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 300)
  public static void loader_menu_tickets_and_unattended_work(GameTestHelper h) {
    BlockPos at = origin(h);
    var level = h.getLevel();
    var p = player(h, at.above());
    Station first = home(h, at, p.getUUID()), second = home(h, at.east(256), p.getUUID());
    WorkMenu menu = new WorkMenu(1, p.getInventory(), first, null);
    p.containerMenu = menu;
    p.getInventory().setItem(9, new ItemStack(Automatons.LOADER.get(), 2));
    menu.quickMoveStack(p, 8);
    h.assertTrue(
        first.loader.getStackInSlot(0).getCount() == 1
            && p.getInventory().getItem(9).getCount() == 1,
        "Loader shift-click consumed wrong count");
    h.assertTrue(
        !menu.slots.get(7).mayPlace(new ItemStack(Items.DIRT))
            && first.inventory.getStackInSlot(0).isEmpty(),
        "Loader shares assembly inputs or accepts other items");
    second.loader.setStackInSlot(0, new ItemStack(Automatons.LOADER.get()));
    long edge =
        LoaderTickets.coverage(at).stream()
            .filter(LoaderTickets.coverage(at.east(256))::contains)
            .findFirst()
            .orElseThrow();
    var chunks =
        level
            .getDataStorage()
            .computeIfAbsent(
                net.minecraft.world.level.ForcedChunksSavedData::load,
                net.minecraft.world.level.ForcedChunksSavedData::new,
                "chunks");
    h.assertTrue(
        chunks.getEntityForcedChunks().getTickingChunks().values().stream()
                .filter(set -> set.contains(edge))
                .count()
            == 2,
        "Shared edge lacks two independent tickets");
    menu.quickMoveStack(p, 7);
    h.assertTrue(
        first.loader.getStackInSlot(0).isEmpty()
            && chunks.getEntityForcedChunks().getTickingChunks().values().stream()
                    .filter(set -> set.contains(edge))
                    .count()
                == 1,
        "Removing one Loader removed shared coverage");
    BlockPos infPos = second.getBlockPos().east(80);
    level.setBlock(infPos, Luminancy.INFUSER.get().defaultBlockState(), 3);
    level.setBlock(infPos.east(), Luminall.TANK.get().defaultBlockState(), 3);
    Infuser inf = (Infuser) level.getBlockEntity(infPos);
    LuminallTankBlockEntity tank = (LuminallTankBlockEntity) level.getBlockEntity(infPos.east());
    tank.tank.fill(new FluidStack(Luminall.SOURCE.get(), 50), FluidAction.EXECUTE);
    inf.place(0, new ItemStack(Luminancy.LUMITE_SHARD.get()), p.getUUID());
    // No player is registered near these chunks. Only Loader tickets tick the reservoir and
    // infuser.
    h.succeedWhen(
        () -> {
          h.assertTrue(
              inf.shards[0].is(Luminancy.INFUSED_LUMITE.get()),
              "Unattended work has not completed");
          h.assertTrue(
              tank.tank.getFluidAmount() == 0 && inf.fluidCreditThirds == 0,
              "Unattended infusion payment differs from 50 mB");
          ItemStack carried = PedestalNetworks.pack(second);
          h.assertTrue(
              chunks.getEntityForcedChunks().getTickingChunks().values().stream()
                  .noneMatch(set -> set.contains(edge)),
              "Packing Pedestal left tickets active");
          h.assertTrue(
              Ledger.get(level.getServer())
                      .pedestalMoves
                      .get(second.identity)
                      .getCompound("Station")
                      .getCompound("Loader")
                      .getList("Items", 10)
                      .size()
                  == 1,
              "Packing lost installed Loader");
        });
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void mixed_infusion_donors_share_speed_and_fair_corners(GameTestHelper h) {
    BlockPos at = origin(h);
    var level = h.getLevel();
    var player = player(h, at.east());
    var home = home(h, at.west(20), player.getUUID());
    level.setBlock(at.west(10), Automatons.TOTEM.get().defaultBlockState(), 3);
    Station site = (Station) level.getBlockEntity(at.west(10));
    site.owner = player.getUUID();
    site.logisticsHome = home.identity;
    WorksiteGameTests.readyFixture(site, WorksitePurpose.LUMINA);
    level.setChunkForced(at.getX() >> 4, (at.getZ() - 1) >> 4, true);
    var wizard = Automatons.LUMBERTON.get().create(level);
    wizard.owner = player.getUUID();
    wizard.homeId = home.identity;
    wizard.home = home.getBlockPos();
    wizard.setJob(WorkerJob.LUMINARITON);
    wizard.setPos(Vec3.atBottomCenterOf(at.north()));
    wizard.setNoAi(true);
    level.addFreshEntity(wizard);
    wizard.assign(site);
    wizard.authorized = true;
    wizard.serviceReserve(10000);
    h.runAfterDelay(
        5,
        () -> {
          h.assertTrue(
              level.getEntity(wizard.getUUID()) == wizard, "Wizard fixture is not entity-ticking");
          level.setBlock(at, Luminancy.INFUSER.get().defaultBlockState(), 3);
          level.setBlock(at.south(), Luminall.COLLECTOR.get().defaultBlockState(), 3);
          var inf = (Infuser) level.getBlockEntity(at);
          var collector = (LuminallTankBlockEntity) level.getBlockEntity(at.south());
          collector.tank.fill(new FluidStack(Luminall.SOURCE.get(), 100), FluidAction.EXECUTE);
          Lumina.addThirds(player, 100);
          inf.place(0, new ItemStack(Luminancy.LUMITE_SHARD.get()), player.getUUID());
          inf.place(1, new ItemStack(Luminancy.LUMITE_SHARD.get()), wizard.getUUID());
          inf.place(2, new ItemStack(Luminancy.LUMITE_SHARD.get()), UUID.randomUUID());
          inf.place(3, new ItemStack(Luminancy.LUMITE_SHARD.get()), UUID.randomUUID());
          for (int i = 0; i < LuminaConfig.INFUSE_INTERVAL.get() * 2; i++)
            inf.advance(id -> id.equals(player.getUUID()) ? player : null);
          for (ItemStack shard : inf.shards)
            h.assertTrue(
                LumiteShardItem.paid(shard) == 3,
                "Corners did not share one transfer budget fairly");
          h.assertTrue(
              Lumina.thirds(player) == 97
                  && wizard.serviceReserve() == 9000
                  && collector.tank.getFluidAmount() == 98,
              "Mixed donor payment player="
                  + Lumina.thirds(player)
                  + " wizard="
                  + wizard.serviceReserve()
                  + " available="
                  + wizard.luminaService.available()
                  + " fluid="
                  + collector.tank.getFluidAmount());
          var clientCopy = new Infuser(at, inf.getBlockState());
          clientCopy.load(inf.getUpdateTag());
          h.assertTrue(Infuser.TransferSource.entity(player.getId()).equals(clientCopy.transferSource(0)),
              "Player-funded corner did not synchronize its player");
          h.assertTrue(Infuser.TransferSource.entity(wizard.getId()).equals(clientCopy.transferSource(1)),
              "Wizard-funded corner did not synchronize its wizard");
          var fromCollector = Infuser.TransferSource.block(collector.getBlockPos());
          h.assertTrue(fromCollector.equals(clientCopy.transferSource(2)) && fromCollector.equals(clientCopy.transferSource(3)),
              "Collector-funded corners did not synchronize their collector");
          player.setPos(Vec3.atCenterOf(at.east(16)));
          for (int i = 0; i < LuminaConfig.INFUSE_INTERVAL.get(); i++)
            inf.advance(id -> id.equals(player.getUUID()) ? player : null);
          clientCopy.load(inf.getUpdateTag());
          h.assertTrue(fromCollector.equals(clientCopy.transferSource(0)) && Lumina.thirds(player) == 97,
              "A distant shard owner was shown or charged for a collector transfer");
          h.succeed();
        });
  }


}
