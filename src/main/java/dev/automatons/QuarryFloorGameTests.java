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
  @GameTest(template="empty",timeoutTicks=40)
  public static void new_quarry_layout_and_access_rotate_with_anchor_and_preserve_old_blueprint(GameTestHelper h) {
    for(Direction facing:Direction.Plane.HORIZONTAL) {
      var p=new BuildingProject();p.purpose=WorksitePurpose.QUARRY;p.anchor=h.absolutePos(new BlockPos(16,2,16));p.front=facing;
      var t=p.template(h.getLevel());var layout=new SiteLayout(p,h.getLevel());
      h.assertTrue(t.materials.getOrDefault(Items.LADDER,0)==0&&t.materials.get(Items.OAK_DOOR)==2,"Starter ladder or rear door bill wrong");
      Map<BlockPos,net.minecraft.world.level.block.state.BlockState> cells=new HashMap<>();
      for(var c:t.cells)cells.put(t.world(p.anchor,p.front,c.local()),c.state().rotate(t.rotationFor(p.front)));
      for(int x:new int[]{5,6,8,9}) h.assertTrue(cells.get(layout.logical(new BlockPos(x,0,9))).isAir(),"Fence blocks two-block ladder clearance");
      for(int x:new int[]{4,10})for(int z=7;z<=9;z++)h.assertTrue(cells.get(layout.logical(new BlockPos(x,0,z))).is(Blocks.OAK_FENCE),"Fence does not return to hut");
      h.assertTrue(!cells.containsKey(layout.shaft().below()),"Blueprint pre-digs or places shaft below ground");
      var door=BuildingEntrances.settlement(p,h.getLevel());
      h.assertTrue(door.door().equals(layout.logical(new BlockPos(6,0,0)))&&door.outward()==facing.getOpposite(),"Rear door rotation wrong");
      h.assertTrue(cells.get(door.door()).getValue(DoorBlock.FACING)==door.outward(),"Door block facing differs from approach");
      h.assertTrue(BuildingEntrances.of(p,h.getLevel()).size()==2,"Pit door removed");
      h.assertTrue(BuildingEntrances.exitWaypoint(p,h.getLevel()).equals(door.door().relative(door.outward(),3)),"Courier exit points toward quarry pit");
      h.assertTrue(p.workCenter(h.getLevel()).equals(door.outside()),"Build work center is on wrong side of rear door");
      h.assertTrue(!p.bounds(h.getLevel()).intersects(new net.minecraft.world.phys.AABB(door.outside())),"Rear approach fixture must be outside footprint");
      var farm=new FarmPlan();farm.cells.add(door.outside().asLong());
      var data=WorldData.get(h.getLevel());UUID field=UUID.randomUUID();data.farms.put(field,farm);
      try {
        h.assertTrue(BuildConflicts.find(h.getLevel(),p).stream().anyMatch(c->c.name().equals("Reserved farm field")),"Rear approach fails to protect neighboring field");
      } finally {data.farms.remove(field);}
    }
    var old=new BuildingProject();old.purpose=WorksitePurpose.QUARRY;old.blueprintVersion=7;
    h.assertTrue(old.template(h.getLevel()).materials.get(Items.LADDER)==4&&old.template(h.getLevel()).materials.get(Items.OAK_DOOR)==1,"Old construction bill changed");
    old.anchor=h.absolutePos(new BlockPos(16,2,16));
    h.assertTrue(!old.structure(h.getLevel(),new SiteLayout(old,h.getLevel()).shaft().below()), "Legacy rungs remain immutable building blocks");
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=60)
  public static void fresh_floor_needs_zero_rungs_and_next_layer_exactly_one(GameTestHelper h) {
    var m=QuarryRecoveryGameTests.pit(h,Direction.SOUTH,0);
    h.getLevel().setBlock(m.ladder(1),Blocks.STONE.defaultBlockState(),18);
    h.onEachTick(()->{
      if(!m.quarry.recover(h.getLevel(),m))return;
      h.assertTrue(m.shaftDepth==0&&m.ladderCount()==0&&m.stage==MinePlan.Stage.READY,"New quarry wants a starter rung");
      m.quarry.next();h.assertTrue(m.quarry.ladderDepth(m)==1&&m.ladder(1).getY()==m.quarry.y()+1,"Next rung below walkable floor");
      h.succeed();
    });
  }
  @GameTest(template="empty",timeoutTicks=150)
  public static void worker_on_legacy_extra_rung_climbs_to_floor(GameTestHelper h) {
    var m=QuarryRecoveryGameTests.pit(h,Direction.SOUTH,3);var l=h.getLevel();
    var w=Automatons.LUMBERTON.get().create(l);w.setJob(WorkerJob.QUARRYTON);w.operating(200000);
    w.setPos(Vec3.atBottomCenterOf(m.ladder(4)));boolean[] started={false};
    h.onEachTick(()->{
      if(!m.quarry.recover(l,m))return;
      if(!started[0]){var n=new CompoundTag();n.put("Access",m.save());w.mining.load(n);WorldData.get(l).mines.put(m.id,m);started[0]=true;}
      w.tickCount++;w.mining.motionTick();w.travel(Vec3.ZERO);
      if(w.getY()>=m.quarry.y()+1-.1&&w.getZ()>m.entrance.getZ()+1)h.succeed();
      if(h.getTick()>140)h.fail(w.mining.diagnostic()+" at "+w.position());
    });
  }
  @GameTest(template="empty",timeoutTicks=120)
  public static void extra_rung_repair_preserves_items_and_resumes_after_reload(GameTestHelper h) {
    var l=h.getLevel();var m=QuarryRecoveryGameTests.pit(h,Direction.SOUTH,2);
    m.quarry.layer=2;m.quarry.recovered=true;m.shaftDepth=2;m.stage=MinePlan.Stage.READY;
    BlockPos sitePos=m.entrance.relative(Direction.NORTH,5);
    l.setBlock(sitePos,Automatons.TOTEM.get().defaultBlockState(),18);Station s=(Station)l.getBlockEntity(sitePos);
    s.owner=UUID.randomUUID();s.logisticsHome=UUID.randomUUID();s.purpose=WorksitePurpose.QUARRY;s.mine=m;
    var w=Automatons.LUMBERTON.get().create(l);w.owner=s.owner;w.homeId=s.logisticsHome;w.setJob(WorkerJob.QUARRYTON);w.authorized=true;w.operating(200000);
    w.tools.setStackInSlot(0,new ItemStack(Items.DIAMOND_PICKAXE));w.cargo.setStackInSlot(0,new ItemStack(Items.DIRT,4));w.cargo.setStackInSlot(1,new ItemStack(Items.TORCH,8));
    w.setPos(Vec3.atBottomCenterOf(m.ladder(2).relative(Direction.SOUTH)));w.setOnGround(true);
    boolean[] reloaded={false};
    h.onEachTick(()->{
      w.tickCount++;w.mining.tick(s);
      if(!reloaded[0]&&l.getBlockState(m.ladder(3)).isAir()){
        h.assertTrue(s.mine.quarry.footFillDepth==3,"Repair journal missing before filler placement");
        s.mine=MinePlan.load(s.mine.save());WorldData.get(l).mines.put(s.mine.id,s.mine);reloaded[0]=true;
      }
      if(l.getBlockState(m.ladder(3)).is(Blocks.DIRT)){
        h.assertTrue(reloaded[0]&&w.mining.carried(Items.DIRT)==3&&w.mining.carried(Items.LADDER)==1,"Repair lost/duplicated ladder or filler");
        h.assertTrue(s.mine.quarry.footFillDepth==0&&s.mine.quarry.plugs.contains(m.ladder(3).asLong()),"Repair journal did not finish");h.succeed();
      }
      if(h.getTick()>110)h.fail(w.mining.diagnostic());
    });
  }
  private static Lumberton guard(GameTestHelper h,UUID owner,UUID home,int x) {
    var g=Automatons.GUARDINGTON.get().create(h.getLevel());g.setJob(WorkerJob.GUARDINGTON);g.owner=owner;g.homeId=home;
    g.authorized=true;g.operating(200000);g.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(x,2,16))));h.getLevel().addFreshEntity(g);
    Ledger.get(h.getLevel().getServer()).workers.put(g.getUUID(),new CompoundTag());return g;
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void attacked_guard_calls_all_available_network_guards_without_stealing_fights(GameTestHelper h) {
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
