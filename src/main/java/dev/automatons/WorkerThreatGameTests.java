package dev.automatons;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.*;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_threats")
@PrefixGameTestTemplate(false)
public final class WorkerThreatGameTests {
  private static BlockPos arena(GameTestHelper h,int index) {
    var level=h.getLevel(); level.getServer().setDifficulty(Difficulty.NORMAL,true);
    var p=h.absolutePos(new BlockPos(1200+index*80,150,5));
    for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++)
      level.setChunkForced((p.getX()>>4)+x,(p.getZ()>>4)+z,true);
    for (var b:BlockPos.betweenClosed(p.offset(-10,-1,-10),p.offset(10,-1,10)))
      level.setBlock(b,Blocks.STONE.defaultBlockState(),18);
    return p;
  }
  private static Lumberton worker(GameTestHelper h,BlockPos p) {
    var w=Automatons.LUMBERTON.get().create(h.getLevel());
    w.setPos(Vec3.atBottomCenterOf(p));w.operating(0);h.getLevel().addFreshEntity(w);return w;
  }
  private static <T extends Mob> T mob(GameTestHelper h,EntityType<T> type,BlockPos p) {
    var m=type.create(h.getLevel());m.setPos(Vec3.atBottomCenterOf(p));
    m.setPersistenceRequired();h.getLevel().addFreshEntity(m);return m;
  }
  @GameTest(template="empty",timeoutTicks=100)
  public static void standard_monster_goals_accept_every_powered_down_profession(GameTestHelper h) {
    var p=arena(h,0);var w=worker(h,p);
    h.startSequence().thenWaitUntil(()->h.assertTrue(w.tickCount>0,"Waiting for entity chunk"))
        .thenExecute(()->{
    List<EntityType<? extends Mob>> types=List.of(EntityType.ZOMBIE,EntityType.HUSK,
        EntityType.SKELETON,EntityType.STRAY,EntityType.WITHER_SKELETON,EntityType.WITCH,
        EntityType.CREEPER,EntityType.PILLAGER,EntityType.VINDICATOR,EntityType.EVOKER,
        EntityType.VEX,EntityType.RAVAGER,EntityType.BLAZE,EntityType.GHAST,
        EntityType.PHANTOM,EntityType.GUARDIAN,EntityType.SHULKER,EntityType.SILVERFISH);
    for(var type:types) for(int job=0;job<=WorkerJob.LANDSCAPER;job++) {
      w.setJob(job);
      var m=mob(h,type,p.east(5));
      for(int i=0;i<100 && m.getTarget()==null;i++) m.targetSelector.tick();
      h.assertTrue(m.getTarget()==w,"No worker target: "+type+" / "+job
          +" eligible="+HostileWorkerAI.aggressive(m,w)+" seen="+m.getSensing().hasLineOfSight(w)
          +" alive="+w.isAlive()+" position="+w.position()+" mob="+m.position()
          +" nearby="+h.getLevel().getEntitiesOfClass(Lumberton.class,m.getBoundingBox().inflate(32)).size()
          +" goals="+m.targetSelector.getAvailableGoals().stream().map(g->g.getGoal().getClass().getName()).toList());
      h.assertTrue(Threats.supported(m),"Classification differs from targeting");
      m.discard();
    }
    w.discard();
    }).thenSucceed();
  }
  @GameTest(template="empty",timeoutTicks=100)
  public static void neutral_conditions_allies_and_existing_targets_are_preserved(GameTestHelper h) {
    var p=arena(h,1);var w=worker(h,p);
    var spider=new Spider(EntityType.SPIDER,h.getLevel()) {
      @Override public float getLightLevelDependentMagicValue() {return 1;}
    };
    spider.setPos(Vec3.atBottomCenterOf(p.east(4)));h.getLevel().addFreshEntity(spider);
    h.assertTrue(!HostileWorkerAI.aggressive(spider,w),"Daylight Spider became hostile");
    var piglin=mob(h,EntityType.ZOMBIFIED_PIGLIN,p.east(4));
    h.assertTrue(!HostileWorkerAI.aggressive(piglin,w),"Neutral Piglin became hostile");
    piglin.setPersistentAngerTarget(w.getUUID());piglin.setRemainingPersistentAngerTime(200);
    h.assertTrue(HostileWorkerAI.aggressive(piglin,w),"Angry Piglin ignored worker");
    var zombie=mob(h,EntityType.ZOMBIE,p.east(4));
    var villager=EntityType.VILLAGER.create(h.getLevel());villager.setPos(Vec3.atBottomCenterOf(p.east(5)));
    h.getLevel().addFreshEntity(villager);zombie.setTarget(villager);
    for(int i=0;i<40;i++) zombie.targetSelector.tick();
    h.assertTrue(zombie.getTarget()==villager,"Worker goal stole valid target");
    spider.discard();piglin.discard();zombie.discard();villager.discard();w.discard();h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=60)
  public static void slime_and_magma_cube_use_native_contact_damage(GameTestHelper h) {
    var p=arena(h,2);
    var w=worker(h,p);
    h.runAfterDelay(5,()->{
    for(var type:List.of(EntityType.SLIME,EntityType.MAGMA_CUBE)) {
      w.setHealth(w.getMaxHealth());w.invulnerableTime=0;
      var slime=mob(h,type,p);slime.setSize(2,true);
      HostileWorkerAI.tick(slime);
      h.assertTrue(w.getHealth()<w.getMaxHealth(),"Native contact attack missing: "+type);
      slime.discard();
    }
    w.setHealth(w.getMaxHealth());w.invulnerableTime=0;
    var tiny=mob(h,EntityType.SLIME,p);tiny.setSize(1,true);
    HostileWorkerAI.tick(tiny);
    h.assertTrue(w.getHealth()==w.getMaxHealth(),"Tiny Slime started dealing damage");
    tiny.discard();w.discard();h.succeed();
    });
  }
  @GameTest(template="empty",timeoutTicks=160)
  public static void piglin_brain_uses_its_native_attack_target(GameTestHelper h) {
    var p=arena(h,3);var w=worker(h,p);
    Piglin piglin=mob(h,EntityType.PIGLIN,p.east(4));piglin.setImmuneToZombification(true);
    piglin.setItemSlot(EquipmentSlot.MAINHAND,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLDEN_SWORD));
    h.succeedWhen(()->{
      h.assertTrue(piglin.tickCount>10,"Waiting for Piglin brain ticks");
      h.assertTrue(piglin.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null)==w,
          "Piglin did not enter native combat");
      piglin.discard();w.discard();
    });
  }
  @GameTest(template="empty",timeoutTicks=60)
  public static void warden_keeps_native_sensory_anger_requirement(GameTestHelper h) {
    var p=arena(h,4);var w=worker(h,p);Warden ward=mob(h,EntityType.WARDEN,p.east(4));
    h.assertTrue(ward.canTargetEntity(w),"Warden cannot sense worker");
    h.assertTrue(!HostileWorkerAI.aggressive(ward,w),"Warden skipped anger threshold");
    ward.increaseAngerAt(w,150,false);
    h.assertTrue(HostileWorkerAI.aggressive(ward,w),"Warden ignored native anger");
    ward.discard();w.discard();h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=600)
  public static void daylight_witch_throws_native_potions_at_shutdown_worker(GameTestHelper h) {
    var p=arena(h,5);var w=worker(h,p);var witch=mob(h,EntityType.WITCH,p.east(6));
    h.getLevel().setDayTime(6000);
    h.onEachTick(()->{if(h.getTick()%50==0)System.out.println("WITCH "+h.getTick()+" tick="+witch.tickCount+" pos="+witch.position()+" target="+witch.getTarget()+" worker="+w.position()+" health="+w.getHealth());});
    h.succeedWhen(()->{
      h.assertTrue(w.getHealth()<w.getMaxHealth()||!w.getActiveEffects().isEmpty(),"Waiting for native Witch potion hit");
      h.assertTrue(w.operating()==0,"Potion unexpectedly recharged worker");witch.discard();w.discard();
    });
  }
}
