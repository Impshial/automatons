package dev.automatons;

import java.util.*;
import java.util.function.Function;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

public final class Infuser extends BlockEntity {
  private static final int RESERVOIR_RANGE = 8;

  /** The actual payer of a transfer. Entity IDs are only sent to tracking clients. */
  public record TransferSource(BlockPos block, int entityId) {
    static TransferSource block(BlockPos pos) { return new TransferSource(pos, -1); }
    static TransferSource entity(int id) { return new TransferSource(null, id); }

    void write(CompoundTag corner) {
      if (block != null) corner.putLong("SourceBlock", block.asLong());
      else corner.putInt("SourceEntity", entityId);
    }

    static TransferSource read(CompoundTag corner) {
      if (corner.contains("SourceBlock")) return block(BlockPos.of(corner.getLong("SourceBlock")));
      return corner.contains("SourceEntity") ? entity(corner.getInt("SourceEntity")) : null;
    }
  }

  private final TransferSource[] transferSources = new TransferSource[4];
  private BlockPos fluidCreditSource;
  public final ItemStack[] shards = {
    ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY
  };
  public final UUID[] donors = new UUID[4];
  public final long[] lastTransfer = {-1000, -1000, -1000, -1000};
  public final boolean[] transferring = new boolean[4];
  public ItemStack recovery = ItemStack.EMPTY;
  public UUID recoveryDonor;
  private int transferTicks, nextCorner;
  private long nextTransferSound, lastWizardTransfer = -1000;
  public int fluidCreditThirds;
  private final Map<UUID, Integer> wizardCredit = new HashMap<>();
  private final List<BlockPos> sources = new ArrayList<>();
  private long nextSourceScan;

  public Infuser(BlockPos pos, BlockState state) {
    super(Automatons.INFUSER_BE.get(), pos, state);
  }

  public static Vec3 offset(int corner) {
    return new Vec3((corner & 1) == 0 ? .25 : .75, 1.17 + 3.0 / 16, (corner & 2) == 0 ? .25 : .75);
  }

  public Vec3 shardPosition(int corner) {
    return Vec3.atLowerCornerOf(worldPosition).add(offset(corner));
  }

  public TransferSource transferSource(int corner) {
    return transferring[corner] ? transferSources[corner] : null;
  }

  public void changed() {
    setChanged();
    if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
  }

  public static void tick(Level level, BlockPos pos, BlockState state, Infuser s) {
    if (level instanceof ServerLevel server)
      s.advance(id -> server.getServer().getPlayerList().getPlayer(id));
  }

  private boolean eligible(int i, ServerPlayer p) {
    return shards[i].is(Automatons.LUMITE_SHARD.get())
        && p != null
        && p.getUUID().equals(donors[i])
        && p.isAlive()
        && p.level() == level
        && p.distanceToSqr(shardPosition(i)) <= Math.pow(Balance.INFUSE_RANGE.get(), 2)
        && Lumina.thirds(p) > 0;
  }

  private UUID owner(int corner) {
    UUID donor = donors[corner];
    if (donor == null) return null;
    var record = Ledger.get(((ServerLevel) level).getServer()).workers.get(donor);
    return record != null && record.hasUUID("Owner") ? record.getUUID("Owner") : donor;
  }

  private void scanSources() {
    if (level.getGameTime() < nextSourceScan) return;
    nextSourceScan = level.getGameTime() + 40;
    sources.clear();
    for (BlockPos at :
        BlockPos.betweenClosed(worldPosition.offset(-RESERVOIR_RANGE, -RESERVOIR_RANGE, -RESERVOIR_RANGE),
            worldPosition.offset(RESERVOIR_RANGE, RESERVOIR_RANGE, RESERVOIR_RANGE)))
      if (at.distSqr(worldPosition) <= RESERVOIR_RANGE * RESERVOIR_RANGE
          && level.hasChunkAt(at)
          && level.getBlockEntity(at) instanceof Reservoir) sources.add(at.immutable());
    sources.sort(
        Comparator.comparingDouble((BlockPos p) -> p.distSqr(worldPosition))
            .thenComparingLong(BlockPos::asLong));
  }

  private TransferSource fluidPayment(int corner) {
    if (fluidCreditThirds > 0) {
      fluidCreditThirds--;
      // Older saves and portable credit have no recorded reservoir.
      return TransferSource.block(fluidCreditSource == null ? worldPosition : fluidCreditSource);
    }
    UUID owner = owner(corner);
    if (owner == null) return null;
    ServerLevel server = (ServerLevel) level;
    var actor =
        net.minecraftforge.common.util.FakePlayerFactory.get(
            server, new com.mojang.authlib.GameProfile(owner, "[Automatons]"));
    for (BlockPos at : sources) {
      if (!level.hasChunkAt(at) || !(level.getBlockEntity(at) instanceof Reservoir reservoir))
        continue;
      UUID claim =
          WorldData.get(server).protection.get(new net.minecraft.world.level.ChunkPos(at).toLong());
      if (claim != null && !claim.equals(owner) || !server.mayInteract(actor, at)) continue;
      var handler =
          reservoir
              .getCapability(
                  net.minecraftforge.common.capabilities.ForgeCapabilities.FLUID_HANDLER,
                  net.minecraft.core.Direction.DOWN)
              .orElse(null);
      if (handler == null) continue;
      var paid =
          handler.drain(
              new net.minecraftforge.fluids.FluidStack(Luminall.SOURCE.get(), 1),
              net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
      if (paid.getAmount() == 1 && paid.getFluid().isSame(Luminall.SOURCE.get())) {
        fluidCreditThirds = 2;
        fluidCreditSource = at;
        return TransferSource.block(at);
      }
    }
    return null;
  }

  private TransferSource payment(int corner, ServerPlayer player) {
    if (eligible(corner, player) && -Lumina.addThirds(player, -1) == 1)
      return TransferSource.entity(player.getId());
    Lumberton wizard = wizard(corner);
    if (wizardPayment(wizard)) return TransferSource.entity(wizard.getId());
    return fluidPayment(corner);
  }

  private Lumberton wizard(int corner) {
    return donors[corner] != null
            && ((ServerLevel) level).getEntity(donors[corner]) instanceof Lumberton wizard
            && wizard.luminaService.available()
            && wizard.distanceToSqr(shardPosition(corner)) <= 16
        ? wizard : null;
  }

  private boolean wizardPayment(Lumberton wizard) {
    if (wizard != null) {
      int credit = wizardCredit.getOrDefault(wizard.getUUID(), 0), cost = (1000 - credit + 2) / 3;
      if (wizard.serviceReserve() >= cost) {
        wizard.serviceReserve(wizard.serviceReserve() - cost);
        wizardCredit.put(wizard.getUUID(), credit + cost * 3 - 1000);
        return true;
      }
    }
    return false;
  }

  private void completed(int corner, ServerPlayer player) {
    if (player != null) TownAdvancements.award(player, "spark");
    Vec3 at = shardPosition(corner);
    ((ServerLevel) level)
        .sendParticles(
            net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,
            at.x,
            at.y,
            at.z,
            8,
            .08,
            .12,
            .08,
            .02);
    level.playSound(
        null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, .5f, 1.2f);
  }

  void advance(Function<UUID, ServerPlayer> players) {
    if (!(level instanceof ServerLevel server)) return;
    boolean any = Arrays.stream(shards).anyMatch(s -> s.is(Automatons.LUMITE_SHARD.get()));
    boolean update = false;
    for (int i = 0; i < 4; i++)
      if (transferring[i]
          && (level.getGameTime() - lastTransfer[i] > Balance.INFUSE_INTERVAL.get() + 1
              || !shards[i].is(Automatons.LUMITE_SHARD.get()))) {
        transferring[i] = false;
        update = true;
      }
    if (!any) transferTicks = 0;
    else if (++transferTicks >= Balance.INFUSE_INTERVAL.get()) {
      transferTicks = 0;
      scanSources();
      int budget =
          6; // Two new points = one old point per unchanged interval, shared by all sources.
      while (budget > 0) {
        int selected = -1;
        ServerPlayer player = null;
        for (int n = 0; n < 4; n++) {
          int i = (nextCorner + n) % 4;
          if (!shards[i].is(Automatons.LUMITE_SHARD.get())) continue;
          ServerPlayer candidate = donors[i] == null ? null : players.apply(donors[i]);
          TransferSource source = payment(i, candidate);
          if (source != null) {
            transferSources[i] = source;
            selected = i;
            player = candidate;
            break;
          }
        }
        if (selected < 0) break;
        int i = selected;
        nextCorner = (i + 1) % 4;
        shards[i] = LumiteShardItem.charge(shards[i], 1);
        // Testing rates accelerate only this wizard's paid work, not other donors or tanks.
        Lumberton wizard = wizard(i);
        int rate = wizard == null ? 1 : wizard.speed.paidWorkUnits();
        for (int extra = 1; extra < rate && shards[i].is(Automatons.LUMITE_SHARD.get()); extra++) {
          if (!wizardPayment(wizard)) break;
          shards[i] = LumiteShardItem.charge(shards[i], 1);
        }
        lastTransfer[i] = level.getGameTime();
        transferring[i] = shards[i].is(Automatons.LUMITE_SHARD.get());
        if (!transferring[i]) completed(i, player);
        budget--;
        update = true;
      }
      if (budget < 6) transferSound();
    }
    if (update) changed();
    else if (any) setChanged();
  }

  public boolean place(int corner, ItemStack raw, UUID donor) {
    if (!(level instanceof ServerLevel)
        || corner < 0
        || corner >= 4
        || !shards[corner].isEmpty()
        || !raw.is(Automatons.LUMITE_SHARD.get())) return false;
    shards[corner] = raw.copyWithCount(1);
    donors[corner] = donor;
    transferring[corner] = false;
    lastTransfer[corner] = -1000;
    changed();
    level.playSound(
        null, worldPosition, SoundEvents.AMETHYST_BLOCK_PLACE, SoundSource.BLOCKS, .5f, 1.35f);
    return true;
  }

  public boolean infuseFrom(Lumberton wizard, int corner) {
    if (!(level instanceof ServerLevel)
        || corner < 0
        || corner >= 4
        || !wizard.luminaService.available()
        || !shards[corner].is(Automatons.LUMITE_SHARD.get())
        || wizard.distanceToSqr(shardPosition(corner)) > 16) return false;
    // The block's interval owns payment and fair scheduling for every donor type.
    donors[corner] = wizard.getUUID();
    setChanged();
    return true;
  }

  private void transferSound() {
    if (level.getGameTime() < nextTransferSound) return;
    level.playSound(
        null,
        worldPosition,
        SoundEvents.AMETHYST_BLOCK_CHIME,
        SoundSource.BLOCKS,
        TownBalance.INFUSION_VOLUME,
        .65f + level.random.nextFloat() * .12f);
    nextTransferSound = level.getGameTime() + 12;
  }

  @Override
  protected void saveAdditional(CompoundTag n) {
    super.saveAdditional(n);
    n.putInt("Version", 3);
    n.putInt("FluidCreditThirds", fluidCreditThirds);
    if (fluidCreditThirds > 0 && fluidCreditSource != null)
      n.putLong("FluidCreditSource", fluidCreditSource.asLong());
    ListTag credits = new ListTag();
    wizardCredit.forEach(
        (id, amount) -> {
          CompoundTag c = new CompoundTag();
          c.putUUID("Id", id);
          c.putInt("Credit", amount);
          credits.add(c);
        });
    n.put("WizardCredits", credits);
    n.putInt("TransferTicks", transferTicks);
    n.putInt("NextCorner", nextCorner);
    ListTag contents = new ListTag();
    for (int i = 0; i < 4; i++) {
      CompoundTag c = new CompoundTag();
      c.put("Item", shards[i].save(new CompoundTag()));
      if (donors[i] != null) c.putUUID("Donor", donors[i]);
      contents.add(c);
    }
    n.put("Corners", contents);
    n.put("Recovery", recovery.save(new CompoundTag()));
    if (recoveryDonor != null) n.putUUID("RecoveryDonor", recoveryDonor);
  }

  @Override
  public void load(CompoundTag n) {
    super.load(n);
    sources.clear();
    nextSourceScan = 0;
    fluidCreditThirds = Math.max(0, Math.min(2, n.getInt("FluidCreditThirds")));
    fluidCreditSource = fluidCreditThirds > 0 && n.contains("FluidCreditSource")
        ? BlockPos.of(n.getLong("FluidCreditSource")) : null;
    if (fluidCreditSource != null && fluidCreditSource.distSqr(worldPosition) > RESERVOIR_RANGE * RESERVOIR_RANGE)
      fluidCreditSource = null;
    wizardCredit.clear();
    for (Tag value : n.getList("WizardCredits", 10)) {
      CompoundTag c = (CompoundTag) value;
      if (c.hasUUID("Id"))
        wizardCredit.put(c.getUUID("Id"), Math.max(0, Math.min(2, c.getInt("Credit"))));
    }
    Arrays.fill(shards, ItemStack.EMPTY);
    Arrays.fill(donors, null);
    Arrays.fill(transferring, false);
    Arrays.fill(transferSources, null);
    transferTicks =
        Math.max(0, Math.min(Balance.INFUSE_INTERVAL.get() - 1, n.getInt("TransferTicks")));
    nextCorner = Math.floorMod(n.getInt("NextCorner"), 4);
    ListTag list = n.getList("Corners", 10);
    for (int i = 0; i < Math.min(4, list.size()); i++) {
      CompoundTag c = list.getCompound(i);
      shards[i] = ItemStack.of(c.getCompound("Item").copy());
      donors[i] = c.hasUUID("Donor") ? c.getUUID("Donor") : null;
      transferring[i] = c.getBoolean("Transferring");
      transferSources[i] = TransferSource.read(c);
      lastTransfer[i] = c.contains("LastTransfer") ? c.getLong("LastTransfer") : -1000;
    }
    recovery = ItemStack.of(n.getCompound(n.getInt("Version") < 3 ? "Core" : "Recovery").copy());
    String key = n.getInt("Version") < 3 ? "Donor" : "RecoveryDonor";
    recoveryDonor = n.hasUUID(key) ? n.getUUID(key) : null;
    if (!recovery.isEmpty()
        && recoveryDonor != null
        && CoreItem.charge(recovery) > 0
        && recovery.is(Automatons.EMPTY_CORE.get()))
      recovery.getOrCreateTag().putUUID("CreditOwner", recoveryDonor);
  }

  @Override
  public CompoundTag getUpdateTag() {
    CompoundTag n = saveWithoutMetadata();
    ListTag list = n.getList("Corners", 10);
    for (int i = 0; i < 4; i++) {
      CompoundTag corner = list.getCompound(i);
      corner.putBoolean("Transferring", transferring[i]);
      corner.putLong("LastTransfer", lastTransfer[i]);
      TransferSource source = transferSource(i);
      if (source != null) source.write(corner);
    }
    return n;
  }

  @Override
  public ClientboundBlockEntityDataPacket getUpdatePacket() {
    return ClientboundBlockEntityDataPacket.create(this);
  }

  @Override
  public AABB getRenderBoundingBox() {
    return new AABB(worldPosition).inflate(Math.max(RESERVOIR_RANGE, Balance.INFUSE_RANGE.get()) + 2);
  }
}
