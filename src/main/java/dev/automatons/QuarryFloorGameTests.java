package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_quarry_floor")
@PrefixGameTestTemplate(false)
public final class QuarryFloorGameTests {
  @GameTest(template="empty",timeoutTicks=40)
  public static void guard_burst_accounting_and_recovery(GameTestHelper h) {
    TownExpansionGameTests.guard_burst_crossing_spends_exact_energy_filters_targets_and_persists(h);
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void guard_reserve_and_fatal_hit(GameTestHelper h) {
    TownExpansionGameTests.guard_low_reserve_retreats_and_fatal_hit_stays_fatal(h);
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void burst_reaches_sixteen_blocks_with_triple_damage_and_leaves_world_intact(GameTestHelper h) {
    var l=h.getLevel();var g=Automatons.GUARDINGTON.get().create(l);
    g.setJob(WorkerJob.GUARDINGTON);g.owner=UUID.randomUUID();g.setNoAi(true);
    g.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(16,3,16))));l.addFreshEntity(g);
    List<Ashwisp> enemies=new ArrayList<>();
    for(Vec3 offset:List.of(new Vec3(16,0,0),new Vec3(0,16,0),new Vec3(16.1,0,0),new Vec3(13,0,13))) {
      var e=TownContent.ASHWISP.get().create(l);e.setNoAi(true);e.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);e.setHealth(100);
      e.setPos(g.position().add(offset));l.addFreshEntity(e);enemies.add(e);
    }
    BlockPos block=g.blockPosition().east(5);l.setBlock(block,Blocks.GLASS.defaultBlockState(),18);
    var item=new net.minecraft.world.entity.item.ItemEntity(l,g.getX()+3,g.getY(),g.getZ(),new ItemStack(Items.DIAMOND));l.addFreshEntity(item);
    g.operating(200000);g.setHealth(6);g.emergency.damaged(7);
    h.assertTrue(g.operating()==10000,"Reserve was not exactly ten Lumina");
    for(int i=0;i<4;i++) h.assertTrue(Math.abs(enemies.get(i).getHealth()-(i<2?43:100))<.01,"Spherical damage mismatch "+i+": "+enemies.get(i).getHealth());
    h.assertTrue(l.getBlockState(block).is(Blocks.GLASS)&&item.isAlive(),"Burst changed blocks or dropped items");
    h.assertTrue(TownBalance.BURST_FLASH_TICKS==40&&TownBalance.BURST_VOLUME==4,"Visual/audio balance mismatch");
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void runner_foot_particles_follow_actual_motion_and_keep_speed(GameTestHelper h) {
    var w=Automatons.LUMBERTON.get().create(h.getLevel());w.setJob(WorkerJob.RUNNERTON);
    w.setSprinting(true);w.setOnGround(true);w.setPos(h.absolutePos(new BlockPos(2,2,2)).getX(),100,0);
    w.running.updateFootMotion();h.assertTrue(!w.canSpawnSprintParticle(),"Spawn/idle emitted sprint dust");
    w.setDeltaMovement(.2,0,0);w.running.updateFootMotion();h.assertTrue(!w.canSpawnSprintParticle(),"Blocked velocity emitted dust");
    w.setPos(w.getX()+.2,w.getY(),w.getZ());w.running.updateFootMotion();
    h.assertTrue(w.canSpawnSprintParticle(),"Moving runner lost dust");
    w.running.updateFootMotion();h.assertTrue(!w.canSpawnSprintParticle()&&w.isSprinting(),"Stopped runner emitted dust or lost sprint speed");
    w.setPos(w.getX()+20,w.getY(),w.getZ());w.running.updateFootMotion();h.assertTrue(!w.canSpawnSprintParticle(),"Teleport emitted sprint dust");
    h.succeed();
  }





  private static Lumberton guard(GameTestHelper h,UUID owner,UUID home,int x) {
    var g=Automatons.GUARDINGTON.get().create(h.getLevel());g.setJob(WorkerJob.GUARDINGTON);g.owner=owner;g.homeId=home;
    g.authorized=true;g.operating(200000);g.setOnGround(true);g.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(x,2,16))));h.getLevel().addFreshEntity(g);
    Ledger.get(h.getLevel().getServer()).workers.put(g.getUUID(),new CompoundTag());return g;
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void attacked_guard_calls_all_available_network_guards_without_stealing_fights(GameTestHelper h) {
    for(int x=1;x<31;x++)for(int z=1;z<31;z++)h.setBlock(new BlockPos(x,1,z),Blocks.STONE);
    UUID owner=UUID.randomUUID(),home=UUID.randomUUID();var caller=guard(h,owner,home,5);
    var a=guard(h,owner,home,9);var b=guard(h,owner,home,13);var busy=guard(h,owner,home,17);
    var recovering=guard(h,owner,home,21);recovering.emergency.recovering=true;
    var foreign=guard(h,UUID.randomUUID(),home,25);var otherNetwork=guard(h,owner,UUID.randomUUID(),29);
    var enemy=TownContent.ASHWISP.get().create(h.getLevel());enemy.setNoAi(true);enemy.setPos(caller.position().add(0,0,6));h.getLevel().addFreshEntity(enemy);
    busy.combat.fight(enemy);caller.hurt(caller.damageSources().mobAttack(enemy),1);
    h.assertTrue(a.guarding.responding()&&b.guarding.responding(),"Available guards were not called");
    h.assertTrue(!busy.guarding.responding()&&!recovering.guarding.responding()&&!foreign.guarding.responding()&&!otherNetwork.guarding.responding(),"Busy/recovering/foreign guard recruited");
    h.assertTrue(a.guarding.respond()&&a.combat.busy(),"Help call did not override routine patrol");
    CompoundTag saved=b.guarding.save();b.guarding.load(saved);h.assertTrue(b.guarding.respond(),"Help call lost on reload");
    enemy.discard();h.assertTrue(!b.guarding.respond()&&!b.guarding.responding(),"Dead/unloaded target left stale help");
    a.guarding.load(saved);a.emergency.recovering=true;h.assertTrue(!a.guarding.respond(),"Help overrode emergency retreat");
    h.succeed();
  }
}
