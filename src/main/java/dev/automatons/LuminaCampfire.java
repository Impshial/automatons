package dev.automatons;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.*;

/** Vanilla cooking inventory/timers, with finite independently persisted healing charge. */
public final class LuminaCampfire extends CampfireBlockEntity {
  public int charge;

  public LuminaCampfire(BlockPos p, BlockState s) {
    super(p, s);
  }

  @Override
  public BlockEntityType<?> getType() {
    return TownContent.CAMPFIRE_BE.get();
  }

  @Override
  protected void saveAdditional(CompoundTag n) {
    super.saveAdditional(n);
    LuminaUnits.stamp(n);
    n.putInt("Charge", charge);
  }

  @Override
  public void load(CompoundTag n) {
    super.load(n);
    LuminaUnits.migrate(n, "Charge");
    charge = Math.max(0, Math.min(TownBalance.CAMP_CAPACITY, n.getInt("Charge")));
  }

  public boolean fuel() {
    if (charge > TownBalance.CAMP_CAPACITY - TownBalance.CAMP_FUEL) return false;
    charge += TownBalance.CAMP_FUEL;
    setChanged();
    return true;
  }

  @SubscribeEvent(priority = EventPriority.LOWEST)
  public static void hurt(LivingDamageEvent e) {
    if (e.getEntity() instanceof ServerPlayer p && e.getAmount() > 0)
      p.getPersistentData().putLong("AutomatonsLastDamage", p.level().getGameTime());
  }

  public static void tick(Level l, BlockPos p, BlockState s, LuminaCampfire fire) {
    if (l.isClientSide) {
      if (s.getValue(CampfireBlock.LIT)) CampfireBlockEntity.particleTick(l, p, s, fire);
      return;
    }
    if (!s.getValue(CampfireBlock.LIT)) {
      CampfireBlockEntity.cooldownTick(l, p, s, fire);
      return;
    }
    CampfireBlockEntity.cookTick(l, p, s, fire);
    if (fire.charge <= 0 || l.getGameTime() % 20 != Math.floorMod(p.asLong(), 20)) return;
    for (ServerPlayer player : ((ServerLevel) l).players()) {
      if (fire.charge <= 0) break;
      fire.heal(player);
    }
  }

  public float heal(ServerPlayer player) {
    if (level == null
        || !getBlockState().getValue(CampfireBlock.LIT)
        || player.level() != level
        || !player.isAlive()
        || player.isSpectator()
        || charge <= 0
        || player.tickCount < TownBalance.CAMP_SAFE_TICKS
        || player.getHealth() >= player.getMaxHealth()) return 0;
    long now = level.getGameTime();
    var n = player.getPersistentData();
    if (now - n.getLong("AutomatonsLastDamage") < TownBalance.CAMP_SAFE_TICKS
        || n.contains("AutomatonsLastRestHeal")
            && now - n.getLong("AutomatonsLastRestHeal") < TownBalance.CAMP_HEAL_TICKS) return 0;
    Vec3 start = Vec3.atCenterOf(worldPosition).add(0, .55, 0);
    if (player.distanceToSqr(Vec3.atCenterOf(worldPosition))
            > TownBalance.CAMP_RANGE * TownBalance.CAMP_RANGE
        || level
                .clip(
                    new ClipContext(
                        start,
                        player.getEyePosition(),
                        ClipContext.Block.COLLIDER,
                        ClipContext.Fluid.NONE,
                        player))
                .getType()
            != HitResult.Type.MISS) return 0;
    float amount =
        Math.min(
            TownBalance.CAMP_HEAL,
            Math.min(
                charge / (float) TownBalance.CAMP_HEAL_COST,
                player.getMaxHealth() - player.getHealth()));
    float before = player.getHealth();
    player.heal(amount);
    if (player.getHealth() > before + amount) player.setHealth(before + amount);
    float accepted = Math.max(0, player.getHealth() - before);
    if (accepted > 0) {
      charge -= Math.min(charge, (int) Math.ceil(accepted * TownBalance.CAMP_HEAL_COST));
      n.putLong("AutomatonsLastRestHeal", now);
      setChanged();
    }
    return accepted;
  }
}
