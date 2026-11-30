package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_worker_fixes")
@PrefixGameTestTemplate(false)
public final class WorkerFixGameTests {
  @GameTest(template="empty",timeoutTicks=40)
  public static void one_tool_per_kind_preserves_rejected_items_and_existing_saves(GameTestHelper h) {
    for(int job=1; job<=WorkerJob.LANDSCAPER;job++) {
      final int kind=job;var tools=new Inventories.Tools(()->{},()->kind);
      for(Item item:List.of(Items.IRON_AXE,Items.IRON_PICKAXE,Items.IRON_SHOVEL,Items.IRON_HOE,
          Items.FISHING_ROD,Items.SHEARS,Items.BOW,Items.IRON_SWORD,Automatons.HAMMER.get(),Automatons.WRENCH.get())) {
        ItemStack stack=new ItemStack(item);
        if(!Inventories.tool(job,stack))continue;
        tools.setSize(3);
        h.assertTrue(Inventories.insert(tools,stack,false).isEmpty(),"First tool rejected "+job);
        h.assertTrue(Inventories.insert(tools,stack,true).getCount()==1,"Simulation accepts duplicate "+job);
        h.assertTrue(Inventories.insert(tools,stack,false).getCount()==1,"Duplicate lost "+job);
        if(item==Items.IRON_PICKAXE) {
          h.assertTrue(!Inventories.insert(tools,new ItemStack(Items.DIAMOND_PICKAXE),false).isEmpty(),"Different tier duplicates kind");
          h.assertTrue(Inventories.insert(tools,new ItemStack(Items.IRON_SHOVEL),false).isEmpty(),"Distinct kind rejected");
        }
        var saved=tools.serializeNBT();tools.deserializeNBT(saved);
        h.assertTrue(tools.getStackInSlot(0).is(item),"Reload lost equipment");
      }
    }
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=100)
  public static void concurrent_door_users_share_one_close_delay(GameTestHelper h) {
    var l=h.getLevel();BlockPos door=h.absolutePos(new BlockPos(5,2,5));
    l.setBlock(door.below(),Blocks.STONE.defaultBlockState(),18);
    l.setBlock(door,Blocks.OAK_DOOR.defaultBlockState(),18);
    l.setBlock(door.above(),Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER),18);
    var a=Automatons.LUMBERTON.get().create(l);var b=Automatons.LUMBERTON.get().create(l);
    a.setPos(Vec3.atBottomCenterOf(door.west(4)));b.setPos(Vec3.atBottomCenterOf(door.east(4)));
    a.doors.open(door);h.assertTrue(l.getBlockState(door).getValue(DoorBlock.OPEN),"Opening failed");
    h.runAfterDelay(30,()->{b.doors.open(door.above());h.assertTrue(!a.doors.closeWhenClear(door),"Other worker closed fresh lease");});
    h.runAfterDelay(55,()->h.assertTrue(!a.doors.closeWhenClear(door)&&l.getBlockState(door).getValue(DoorBlock.OPEN),"Door chattered between users"));
    h.runAfterDelay(75,()->{h.assertTrue(a.doors.closeWhenClear(door)&&!l.getBlockState(door).getValue(DoorBlock.OPEN),"Idle doorway did not close");h.succeed();});
  }
  @GameTest(template="empty",timeoutTicks=60)
  public static void bonemeal_growth_is_natural_and_missing_bottom_logs_keep_whole_tree(GameTestHelper h) {
    var l=h.getLevel();BlockPos root=h.absolutePos(new BlockPos(12,2,12));
    for(BlockPos p:BlockPos.betweenClosed(root.offset(-6,0,-6),root.offset(6,18,6)))l.setBlock(p,Blocks.AIR.defaultBlockState(),18);
    for(BlockPos p:BlockPos.betweenClosed(root.offset(-6,-1,-6),root.offset(6,-1,6)))l.setBlock(p,Blocks.DIRT.defaultBlockState(),18);
    l.setBlock(root,Blocks.BIRCH_SAPLING.defaultBlockState().setValue(SaplingBlock.STAGE,1),18);
    LuminaHarvest.markPlaced(l,root,l.getBlockState(root));
    var player=FakePlayerFactory.get(l,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"GrowthTest"));
    player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.BONE_MEAL,64));
    var context=new UseOnContext(player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(root),Direction.UP,root,false));
    for(int i=0;i<40 && l.getBlockState(root).is(Blocks.BIRCH_SAPLING);i++)ForgeHooks.onPlaceItemIntoWorld(context);
    h.assertTrue(l.getBlockState(root).is(Blocks.BIRCH_LOG),"Bonemeal failed to grow fixture");
    var tree=TreeFinder.atTrunkCut(l,root,null).tree();
    h.assertTrue(tree!=null && tree.logs().size()>=4,"Real bonemeal transaction marked tree structural");
    for(var p:tree.logs())h.assertTrue(!WorldData.get(l).placedLogs.contains(p.asLong()),"Grown log recorded as player structure");
    var site=new Station(root.west(5),Automatons.TOTEM.get().defaultBlockState());site.setLevel(l);site.owner=player.getUUID();
    l.setBlock(root,Blocks.AIR.defaultBlockState(),18);l.setBlock(root.above(),Blocks.AIR.defaultBlockState(),18);
    var floating=TreeFinder.work(l,root.above(2),site).tree();
    h.assertTrue(floating!=null && !TreeFinder.loose(floating) && floating.logs().size()==tree.logs().size()-2,"Floating crown degraded to individual logs");
    h.assertTrue(TreeFinder.revalidate(l,floating,site,site.owner),"Floating tree cannot be felled");
    BlockPos structural=root.east(5);l.setBlock(structural,Blocks.OAK_LOG.defaultBlockState(),18);LuminaHarvest.markPlaced(l,structural,l.getBlockState(structural));
    h.assertTrue(TreeFinder.work(l,structural,site).tree()==null,"Player building wood unprotected");
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=300)
  public static void quarry_round_trip_through_real_ladder_collision_all_rotations(GameTestHelper h) {
    var l=h.getLevel();List<MinePlan> mines=new ArrayList<>();List<Lumberton> workers=new ArrayList<>();int[] stage=new int[4];
    for(Direction dir:Direction.Plane.HORIZONTAL) {
      var m=QuarryRecoveryGameTests.pit(h,dir,4);m.shaftDepth=4;m.quarry.layer=4;m.quarry.recovered=true;
      l.setBlock(m.ladder(5),Blocks.STONE.defaultBlockState(),18);
      var w=Automatons.LUMBERTON.get().create(l);w.setJob(WorkerJob.QUARRYTON);w.setNoAi(true);w.operating(200000);
      w.setPos(Vec3.atBottomCenterOf(m.surfaceExit()));w.setOnGround(true);
      var n=new CompoundTag();n.put("Access",m.save());w.mining.load(n);WorldData.get(l).mines.put(m.id,m);
      mines.add(m);workers.add(w);
    }
    h.onEachTick(()->{
      for(int i=0;i<4;i++) {
        var w=workers.get(i);var m=mines.get(i);w.tickCount++;
        if(stage[i]==0) {
          w.mining.goUnderground(m.ladder(4));
          if(w.getY()<m.ladder(4).getY()+.1 && w.position().distanceToSqr(Vec3.atBottomCenterOf(m.ladder(4).relative(m.forward)))<.04)stage[i]=1;
        } else if(stage[i]==1 && !w.mining.returnToSurface() && w.getY()>=m.entrance.getY()-.1)stage[i]=2;
        w.mining.motionTick();w.getNavigation().tick();w.getMoveControl().tick();w.travel(Vec3.ZERO);
        if(h.getTick()>280 && stage[i]!=2)h.fail(m.forward+" stage "+stage[i]+" "+w.position()+" "+w.mining.diagnostic());
      }
      if(Arrays.stream(stage).allMatch(s->s==2))h.succeed();
    });
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void dock_foundation_and_water_validation_preserve_legacy_buildings(GameTestHelper h) {
    for(Direction dir:Direction.Plane.HORIZONTAL) {
      var p=new BuildingProject();p.purpose=WorksitePurpose.FISH;p.front=dir;p.anchor=h.absolutePos(new BlockPos(16,6,16));
      var t=p.template(h.getLevel());var layout=new SiteLayout(p,h.getLevel());
      h.assertTrue(t.placementLift()==1 && t.materials.get(Items.COBBLESTONE)==98,"Foundation height/cost mismatch");
      long count=t.cells.stream().filter(c->c.state().is(Blocks.COBBLESTONE)&&t.world(p.anchor,p.front,c.local()).getY()==p.anchor.getY()-2).count();
      h.assertTrue(count==49,"Missing lower foundation layer at "+dir);
      var old=new BuildingProject();old.purpose=WorksitePurpose.FISH;old.blueprintVersion=8;
      h.assertTrue(old.template(h.getLevel()).materials.get(Items.COBBLESTONE)==49,"Old building changed after reload");
    }
    TownServiceGameTests.fishing_side_door_and_surface_validation_all_rotations(h);
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void fish_pickup_reaches_below_dock_and_preserves_capacity_and_ownership(GameTestHelper h) {
    var l=h.getLevel();BlockPos anchor=h.absolutePos(new BlockPos(8,4,8));l.setBlock(anchor,Automatons.TOTEM.get().defaultBlockState(),18);
    Station site=(Station)l.getBlockEntity(anchor);site.owner=UUID.randomUUID();site.purpose=WorksitePurpose.FISH;
    var p=new BuildingProject();p.purpose=WorksitePurpose.FISH;p.anchor=anchor;p.totem=site.identity;p.owner=site.owner;p.ready=true;
    WorldData.get(l).buildings.put(site.identity,p);var layout=new SiteLayout(p,l);
    BlockPos feet=layout.dockSlots().get(0);l.setBlock(feet.below(),Blocks.OAK_PLANKS.defaultBlockState(),18);
    var w=Automatons.LUMBERTON.get().create(l);w.setJob(WorkerJob.FISHERTON);w.owner=site.owner;w.setNoAi(true);w.tickCount=10;w.setPos(Vec3.atBottomCenterOf(feet));
    var item=new ItemEntity(l,feet.getX()-.2,feet.getY()-1.1,feet.getZ()+.5,new ItemStack(Items.COD,3));item.setNoPickUpDelay();l.addFreshEntity(item);
    w.fishing.collectNearbyFish(site);h.assertTrue(!item.isAlive()&&w.mining.carried(Items.COD)==3,"Fish stuck beside deck");
    var other=new ItemEntity(l,feet.getX()-.2,feet.getY()-1.1,feet.getZ()+.5,new ItemStack(Items.SALMON));other.setNoPickUpDelay();other.setTarget(UUID.randomUUID());l.addFreshEntity(other);
    w.fishing.collectNearbyFish(site);h.assertTrue(other.isAlive(),"Collected another player's reserved fish");
    for(int i=0;i<w.cargo.getSlots();i++)w.cargo.setStackInSlot(i,new ItemStack(Items.STONE,64));other.setTarget(w.owner);
    w.fishing.collectNearbyFish(site);h.assertTrue(other.isAlive()&&other.getItem().getCount()==1,"Full inventory lost fish");
    other.discard();h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void guard_melee_cancels_stale_movement_and_retains_target(GameTestHelper h) {
    var l=h.getLevel();var w=Automatons.GUARDINGTON.get().create(l);w.setJob(WorkerJob.GUARDINGTON);w.operating(200000);w.owner=UUID.randomUUID();w.authorized=true;
    w.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(8,2,8))));
    var target=TownContent.ASHWISP.get().create(l);target.setPos(w.position().add(1.5,0,0));target.setNoAi(true);l.addFreshEntity(target);
    w.tools.setStackInSlot(0,new ItemStack(Items.IRON_SWORD));w.getMoveControl().setWantedPosition(w.getX()-5,w.getY(),w.getZ(),1);
    float before=target.getHealth();w.combat.fight(target);
    h.assertTrue(!w.getMoveControl().hasWanted()&&target.getHealth()<before,"Guard kept walking away during melee");
    h.assertTrue(w.combat.guardTarget()==target,"Live combat target was forgotten");
    w.emergency.recovering=true;h.assertTrue(!w.guarding.engage(false),"Combat overrode emergency recovery");target.discard();h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=800)
  public static void quarry_work_does_not_interrupt_dismount_and_pause_returns_both_workers(GameTestHelper h) {
    var l=h.getLevel();var m=QuarryRecoveryGameTests.pit(h,Direction.SOUTH,4);
    m.shaftDepth=4;m.quarry.layer=4;m.quarry.recovered=true;l.setBlock(m.ladder(5),Blocks.STONE.defaultBlockState(),18);
    BlockPos at=m.surfaceExit().relative(Direction.NORTH,3);l.setBlock(at.below(),Blocks.STONE.defaultBlockState(),18);
    l.setBlock(at,Automatons.TOTEM.get().defaultBlockState(),18);Station site=(Station)l.getBlockEntity(at);site.owner=UUID.randomUUID();site.purpose=WorksitePurpose.QUARRY;site.mine=m;
    List<Lumberton> workers=new ArrayList<>();Set<UUID> down=new HashSet<>();
    for(int i=0;i<2;i++) {
      var w=Automatons.LUMBERTON.get().create(l);w.setJob(WorkerJob.QUARRYTON);w.owner=site.owner;w.totemId=site.identity;w.totem=at;w.operating(200000);w.authorized=true;w.setNoAi(true);
      w.tools.setStackInSlot(0,new ItemStack(Items.DIAMOND_PICKAXE));w.tools.setStackInSlot(1,new ItemStack(Items.DIAMOND_SHOVEL));w.cargo.setStackInSlot(0,new ItemStack(Items.TORCH,64));w.cargo.setStackInSlot(1,new ItemStack(Items.COBBLESTONE,32));
      w.setPos(Vec3.atBottomCenterOf(m.surfaceExit().relative(Direction.EAST,i)));w.setOnGround(true);
      l.addFreshEntity(w);site.workers.add(w.getUUID());workers.add(w);
    }
    h.onEachTick(()->{
      for(var w:workers) {
        w.mining.tick(site);w.getNavigation().tick();w.getMoveControl().tick();w.mining.motionTick();w.travel(new Vec3(w.xxa,w.yya,w.zza));
        if(w.getY()<m.entrance.getY()-3.8 && m.quarry.contains(w.blockPosition()) && !w.onClimbable())down.add(w.getUUID());
      }
      if(down.size()==2)m.paused=true;
      if(m.paused&&workers.stream().allMatch(w->w.getY()>=m.entrance.getY()-.1&&!m.quarry.contains(w.blockPosition()))) {workers.forEach(Lumberton::discard);h.succeed();}
      if(h.getTick()>780)h.fail("descended="+down.size()+" "+workers.stream().map(w->w.mining.diagnostic()).toList());
    });
  }
  @GameTest(template="empty",timeoutTicks=300)
  public static void scan_discovers_loose_logs_at_twenty_five_but_not_twenty_six(GameTestHelper h) {
    var l=h.getLevel();BlockPos at=h.absolutePos(new BlockPos(12,2,12));
    l.setBlock(at,Automatons.TOTEM.get().defaultBlockState(),18);Station site=(Station)l.getBlockEntity(at);site.owner=UUID.randomUUID();site.purpose=WorksitePurpose.LUMBER;
    BlockPos inside=at.east(2).above(25),outside=at.west(2).above(26);
    l.setBlock(inside,Blocks.OAK_LOG.defaultBlockState(),18);l.setBlock(outside,Blocks.OAK_LOG.defaultBlockState(),18);
    h.onEachTick(()->{site.scanWork(l);
      if(site.trees.containsKey(inside.asLong())) {
        h.assertTrue(TreeFinder.work(l,outside,site).tree()==null,"Scans exceed 25-block height");
        h.assertTrue(!site.trees.containsKey(outside.asLong()),"Out-of-range log cached");h.succeed();
      }
    });
  }
}
