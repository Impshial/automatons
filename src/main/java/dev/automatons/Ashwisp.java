package dev.automatons;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.*;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.ai.control.FlyingMoveControl;
import net.minecraft.world.entity.ai.goal.*;
import net.minecraft.world.entity.ai.goal.target.*;
import net.minecraft.world.entity.ai.navigation.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.Vec3;

public final class Ashwisp extends FlyingMob implements Enemy {
  private static final EntityDataAccessor<Integer> FLARE = SynchedEntityData.defineId(Ashwisp.class, EntityDataSerializers.INT);
  private int cooldown = TownBalance.ASHWISP_COOLDOWN;
  public Ashwisp(EntityType<? extends Ashwisp> type, Level level) {
    super(type, level); moveControl = new FlyingMoveControl(this, 20, true); setNoGravity(true); xpReward = 5;
  }
  public static AttributeSupplier.Builder attributes() {
    return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, TownBalance.ASHWISP_HEALTH)
        .add(Attributes.MOVEMENT_SPEED, .22).add(Attributes.FLYING_SPEED, .25)
        .add(Attributes.ATTACK_DAMAGE, TownBalance.ASHWISP_DAMAGE).add(Attributes.FOLLOW_RANGE, 24);
  }
  @Override protected void defineSynchedData() { super.defineSynchedData(); entityData.define(FLARE, 0); }
  public int flare() { return entityData.get(FLARE); }
  @Override protected PathNavigation createNavigation(Level level) {
    FlyingPathNavigation nav = new FlyingPathNavigation(this, level); nav.setCanFloat(true); return nav;
  }
  @Override protected void registerGoals() {
    goalSelector.addGoal(7, new Goal() {
      { setFlags(java.util.EnumSet.of(Flag.MOVE)); }
      @Override public boolean canUse() { return getTarget() == null && random.nextInt(40) == 0; }
      @Override public void start() {
        BlockPos p = blockPosition().offset(random.nextInt(13)-6,random.nextInt(7)-3,random.nextInt(13)-6);
        if (level().hasChunkAt(p) && level().isEmptyBlock(p)) getNavigation().moveTo(p.getX()+.5,p.getY(),p.getZ()+.5,.8);
      }
    });
    goalSelector.addGoal(8, new LookAtPlayerGoal(this, Player.class, 12));

    targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, true));
    targetSelector.addGoal(3, new NearestAttackableTargetGoal<>(this, Lumberton.class, true));
  }
  @Override public void aiStep() {
    super.aiStep(); setNoGravity(true);
    if (level().isClientSide) {
      if(tickCount%8==0)level().addParticle(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(.7f,.25f,1),.6f),getX(),getY()+.5,getZ(),0,.01,0);
      return;
    }
    if (cooldown > 0) cooldown--;
    LivingEntity target = getTarget();
    if (target == null || !target.isAlive()) { entityData.set(FLARE, 0); return; }
    getLookControl().setLookAt(target, 30, 30);
    double distance = distanceToSqr(target);
    if (flare() > 0) {
      getNavigation().stop(); setDeltaMovement(getDeltaMovement().scale(.8));
      entityData.set(FLARE, flare() - 1);
      if (flare() == 0) {
        if (distance <= TownBalance.ASHWISP_RANGE * TownBalance.ASHWISP_RANGE && hasLineOfSight(target)) {
          target.hurt(damageSources().mobAttack(this), TownBalance.ASHWISP_DAMAGE);
          var server = (net.minecraft.server.level.ServerLevel) level();
          for (int i = 0; i < 12; i++) {
            Vec3 at = getEyePosition().lerp(target.getEyePosition(), i / 12.0);
            server.sendParticles(new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(.7f, .25f, 1), 1), at.x, at.y, at.z, 1, .03, .03, .03, 0);
          }
        }
        cooldown = TownBalance.ASHWISP_COOLDOWN;
      }
    } else if (cooldown == 0 && distance <= TownBalance.ASHWISP_RANGE * TownBalance.ASHWISP_RANGE && hasLineOfSight(target)) {
      entityData.set(FLARE, TownBalance.ASHWISP_TELEGRAPH); playSound(TownContent.WISP_SOUND.get(), .7f, 1.3f);
    } else if (tickCount % 10 == 0 && (distance > 36 || !hasLineOfSight(target)))
      getNavigation().moveTo(target.getX(), target.getY() + 1.5, target.getZ(), 1);
  }
  @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source,float amount) {
    boolean hit=super.hurt(source,amount);
    if(hit&&!level().isClientSide&&source.getEntity() instanceof LivingEntity attacker&&!(attacker instanceof Ashwisp))setTarget(attacker);
    return hit;
  }
  public static boolean canSpawn(EntityType<Ashwisp> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos p, RandomSource random) {
    if (level.getDifficulty() == Difficulty.PEACEFUL || !level.getLevel().dimensionType().ultraWarm()
        || !level.isEmptyBlock(p) || !level.isEmptyBlock(p.above())) return false;
    for (int y = 1; y <= 6; y++) for (int dx = -3; dx <= 3; dx += 3) for (int dz = -3; dz <= 3; dz += 3) {
      BlockPos check = p.offset(dx, -y, dz);
      if (level.hasChunkAt(check) && level.getFluidState(check).is(FluidTags.LAVA)) return true;
    }
    return false;
  }
  @Override protected SoundEvent getAmbientSound() { return TownContent.WISP_SOUND.get(); }
  @Override protected float getSoundVolume() { return .35f; }
  @Override public void addAdditionalSaveData(CompoundTag n) { super.addAdditionalSaveData(n); n.putInt("FlareCooldown", cooldown); }
  @Override public void readAdditionalSaveData(CompoundTag n) { super.readAdditionalSaveData(n); cooldown = Math.max(TownBalance.ASHWISP_TELEGRAPH, n.getInt("FlareCooldown")); entityData.set(FLARE, 0); }
}
