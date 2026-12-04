package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_mourning")
@PrefixGameTestTemplate(false)
public final class MourningGameTests {
  @GameTest(template="empty", timeoutTicks=40)
  public static void legacy_exact_death_recovery(GameTestHelper h) {
    ExpansionGameTests.actual_death_keeps_exact_items_and_only_one_grave(h);
  }
  @GameTest(template="empty", timeoutTicks=40)
  public static void legacy_recovery_journal_reload(GameTestHelper h) {
    ExpansionGameTests.blocked_grave_retains_items_across_reload_without_replacing_lava(h);
  }

  private static BlockPos floor(GameTestHelper h) {
    BlockPos feet = h.absolutePos(new BlockPos(16, 3, 16));
    for (BlockPos p : BlockPos.betweenClosed(feet.offset(-14, -1, -14), feet.offset(14, -1, 14)))
      h.getLevel().setBlock(p, Blocks.STONE.defaultBlockState(), 2);
    for (BlockPos p : BlockPos.betweenClosed(feet.offset(-14, 0, -14), feet.offset(14, 5, 14)))
      h.getLevel().setBlock(p, Blocks.AIR.defaultBlockState(), 2);
    return feet;
  }
  private static Lumberton worker(GameTestHelper h, BlockPos pos, UUID town, UUID owner, boolean guard) {
    var w = (guard ? Automatons.GUARDINGTON : Automatons.LUMBERTON).get().create(h.getLevel());
    w.owner = owner; w.homeId = town; w.homeDimension = h.getLevel().dimension().location().toString();
    w.setNoAi(true); w.setPos(Vec3.atBottomCenterOf(pos)); w.setOnGround(true);
    h.getLevel().addFreshEntity(w); return w;
  }
  private static void die(GameTestHelper h, Lumberton dead) {
    dead.hurt(h.getLevel().damageSources().genericKill(), Float.MAX_VALUE);
  }
  private static void done(GameTestHelper h, Lumberton... workers) {
    for (Lumberton w : workers) w.discard(); h.succeed();
  }
  private static void pose(GameTestHelper h, Lumberton w) {
    var visit = Graves.get(h.getLevel()).next(w);
    h.assertTrue(visit != null, "Visit was not scheduled");
    visit.spot = w.blockPosition(); w.mourning.tick();
    h.assertTrue(w.mourningPose(), "Visitor did not stop and bow");
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void worksite_death_preserves_support_neighbours_and_exact_inventory(GameTestHelper h) {
    BlockPos p = floor(h);
    var l = h.getLevel(); l.setDayTime(6000);
    var w = worker(h, p, UUID.randomUUID(), UUID.randomUUID(), false);
    l.setBlock(p.below(), Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
    l.setBlock(p.east(), Blocks.COBBLESTONE.defaultBlockState(), 2);
    l.setBlock(p.west(), Blocks.OAK_LOG.defaultBlockState(), 2);
    Map<BlockPos, BlockState> before = new HashMap<>();
    for (BlockPos n : BlockPos.betweenClosed(p.offset(-3,-1,-3), p.offset(3,3,3)))
      if (!n.equals(p) && !n.equals(p.above())) before.put(n.immutable(), l.getBlockState(n));
    ItemStack tool = new ItemStack(Items.DIAMOND_PICKAXE); tool.setDamageValue(47);
    tool.setHoverName(net.minecraft.network.chat.Component.literal("Recovery test"));
    w.tools.setStackInSlot(0, tool.copy());
    w.modules.setStackInSlot(0, new ItemStack(Automatons.INVENTORY_MODULE.get()));
    w.modules.setStackInSlot(1, new ItemStack(Automatons.SPEED_MODULE.get()));
    w.cargo.setStackInSlot(w.cargo.getSlots()-1, new ItemStack(Items.EMERALD, 17));
    die(h, w);
    h.assertTrue(l.getBlockEntity(p) instanceof ChestBlockEntity, "No chest at worker's original feet");
    var chest = (ChestBlockEntity) l.getBlockEntity(p);
    int emeralds=0, tools=0, modules=0;
    for (int i=0;i<27;i++) {
      var item = chest.getItem(i);
      if (item.is(Items.EMERALD)) emeralds += item.getCount();
      if (ItemStack.isSameItemSameTags(item,tool)) tools += item.getCount();
      if (item.getItem() instanceof WorkerModuleItem) modules += item.getCount();
    }
    h.assertTrue(emeralds==17 && tools==1 && modules==2, "Recovery lost tool NBT, module or extended cargo");
    before.forEach((n,state) -> h.assertTrue(l.getBlockState(n).equals(state), "Grave replaced terrain at "+n));
    var saved = chest.saveWithFullMetadata();
    Graves.get(l).capture(w); Graves.get(l).retry(l);
    h.assertTrue(saved.equals(chest.saveWithFullMetadata()), "Repeated capture duplicated recovery");
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void blocked_recovery_retries_after_reload_without_replacing_lava_or_terrain(GameTestHelper h) {
    var l=h.getLevel(); BlockPos p=h.absolutePos(new BlockPos(20,12,20));
    for (BlockPos n:BlockPos.betweenClosed(p.offset(-9,-9,-9),p.offset(9,10,9)))
      l.setBlock(n,Blocks.STONE.defaultBlockState(),2);
    var w=Automatons.LUMBERTON.get().create(l); w.setPos(Vec3.atBottomCenterOf(p));
    w.cargo.setStackInSlot(0,new ItemStack(Items.DIAMOND,9));
    var journal=new Graves(); journal.capture(w);
    h.assertTrue(journal.pendingCount()==1 && w.cargoEmpty(),"Unsafe placement did not defer exact inventory");
    var saved=Graves.load(journal.save(new CompoundTag()));
    l.setBlock(p,Blocks.LAVA.defaultBlockState(),2); l.setBlock(p.above(),Blocks.AIR.defaultBlockState(),2);
    saved.retry(l);
    h.assertTrue(saved.pendingCount()==1 && l.getBlockState(p).is(Blocks.LAVA),"Recovery replaced lava");
    BlockPos safe=p.east(2); l.setBlock(safe,Blocks.AIR.defaultBlockState(),2); l.setBlock(safe.above(),Blocks.AIR.defaultBlockState(),2);
    saved.retry(l);
    h.assertTrue(saved.pendingCount()==0 && l.getBlockEntity(safe) instanceof ChestBlockEntity,
        "Journal did not retry in newly available safe space");
    var chest=(ChestBlockEntity)l.getBlockEntity(safe);
    int count=0; for(int i=0;i<27;i++)if(chest.getItem(i).is(Items.DIAMOND))count+=chest.getItem(i).getCount();
    h.assertTrue(count==9 && l.getBlockState(safe.below()).is(Blocks.STONE),"Retry lost items or support");
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void marker_matches_stone_mining_and_chest_opens_in_all_rotations(GameTestHelper h) {
    var l=h.getLevel();BlockPos base=floor(h);int i=0;
    var player=h.makeMockPlayer();
    for(Direction facing:Direction.Plane.HORIZONTAL) {
      BlockPos p=base.offset(i++*3-6,0,0);
      l.setBlock(p,Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING,facing),3);
      var stone=Graves.STONE.get().defaultBlockState().setValue(GravestoneBlock.FACING,facing);
      l.setBlock(p.above(),stone,3);
      h.assertTrue(((ChestBlock)Blocks.CHEST).getMenuProvider(l.getBlockState(p),l,p)!=null,"Marker blocked chest opening "+facing);
      h.assertTrue(stone.is(net.minecraft.tags.BlockTags.MINEABLE_WITH_PICKAXE),"Missing pickaxe tag");
      for(Item tool:List.of(Items.AIR,Items.WOODEN_PICKAXE,Items.DIAMOND_PICKAXE,Items.IRON_AXE)) {
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(tool));
        h.assertTrue(stone.getDestroyProgress(player,l,p.above())==Blocks.STONE.defaultBlockState().getDestroyProgress(player,l,p.above()),
            "Gravestone mining time differs from stone with "+tool);
      }
      var bounds=stone.getShape(l,p.above()).bounds();
      h.assertTrue(Math.abs((facing.getAxis()==Direction.Axis.Z?bounds.getXsize():bounds.getZsize())-.875)<.001
          &&Math.abs((facing.getAxis()==Direction.Axis.Z?bounds.getZsize():bounds.getXsize())-.4375)<.001,"Wrong headstone dimensions");
    }
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void town_audience_excludes_other_towns_and_survives_reload(GameTestHelper h) {
    BlockPos p=floor(h);var l=h.getLevel();l.setDayTime(6000);UUID town=UUID.randomUUID(),owner=UUID.randomUUID();
    var dead=worker(h,p,town,owner,false);
    var visitor=worker(h,p.east(5),town,owner,true);
    var stranger=worker(h,p.west(5),UUID.randomUUID(),owner,false);
    var unloaded=worker(h,p.north(5),town,owner,false);WorkerIdentity.update(unloaded,"Deployed");unloaded.discard();
    die(h,dead);
    var journal=Graves.get(l);
    h.assertTrue(journal.next(visitor)!=null && journal.next(stranger)==null
        &&journal.visits.containsKey(unloaded.getUUID()),"Wrong town audience");
    pose(h,visitor);for(int t=0;t<73;t++)visitor.mourning.tick();
    var restored=Graves.load(journal.save(new CompoundTag()));
    h.assertTrue(restored.next(visitor).remaining==427 && restored.next(visitor).arrived,"Reload reset independent timer");
    l.removeBlock(p.above(),false);done(h,visitor,stranger);
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void removal_during_travel_clears_navigation_and_preserves_assignment_and_cargo(GameTestHelper h) {
    BlockPos p=floor(h);var l=h.getLevel();l.setDayTime(6000);UUID town=UUID.randomUUID(),owner=UUID.randomUUID();
    var dead=worker(h,p,town,owner,false);var visitor=worker(h,p.east(10),town,owner,false);
    UUID assignment=UUID.randomUUID();visitor.totemId=assignment;visitor.cargo.setStackInSlot(0,new ItemStack(Items.IRON_INGOT,11));
    die(h,dead);visitor.mourning.tick();
    h.assertTrue(visitor.mourning.active() && !visitor.mourningPose(),"Visitor never started travelling");
    l.removeBlock(p.above(),false);
    h.assertTrue(!visitor.mourning.active() && !visitor.mourningPose() && visitor.getNavigation().isDone()
        && Graves.get(l).next(visitor)==null,"Removal did not immediately cancel travelling visitor");
    h.assertTrue(assignment.equals(visitor.totemId)&&visitor.cargo.getStackInSlot(0).getCount()==11,"Visit changed assignment/cargo");
    done(h,visitor);
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void removal_during_silence_lifts_head_and_reopens_eyes_immediately(GameTestHelper h) {
    BlockPos p=floor(h);var l=h.getLevel();l.setDayTime(6000);UUID town=UUID.randomUUID(),owner=UUID.randomUUID();
    var dead=worker(h,p,town,owner,false);var visitor=worker(h,p.east(3),town,owner,false);
    visitor.state("Mining");die(h,dead);pose(h,visitor);
    h.assertTrue(visitor.getXRot()==30,"Head not bowed");
    l.removeBlock(p.above(),false);
    h.assertTrue(!visitor.mourningPose() && visitor.face()!=3 && visitor.getXRot()==0 && Graves.get(l).next(visitor)==null,"Pose persisted after removal");
    done(h,visitor);
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void silence_is_exactly_500_ticks_independent_of_test_speed(GameTestHelper h) {
    BlockPos p=floor(h);var l=h.getLevel();l.setDayTime(6000);UUID town=UUID.randomUUID(),owner=UUID.randomUUID();
    var dead=worker(h,p,town,owner,false);var visitor=worker(h,p.east(3),town,owner,false);
    visitor.speed.set(5);die(h,dead);pose(h,visitor);
    for(int t=0;t<499;t++)visitor.mourning.tick();
    h.assertTrue(visitor.mourningPose() && Graves.get(l).next(visitor).remaining==1,"Silence ended before 500 ticks");
    visitor.mourning.tick();h.assertTrue(!visitor.mourningPose() && Graves.get(l).next(visitor)==null,"Silence did not end at 500 ticks");
    done(h,visitor);
  }

  @GameTest(template="empty", timeoutTicks=850)
  public static void crowded_grave_uses_independent_arrival_timers_without_pushing(GameTestHelper h) {
    BlockPos p=floor(h);var l=h.getLevel();l.setDayTime(6000);UUID town=UUID.randomUUID(),owner=UUID.randomUUID();
    var dead=worker(h,p,town,owner,false);
    var a=worker(h,p.east(5),town,owner,false);var b=worker(h,p.west(10),town,owner,false);var c=worker(h,p.north(8),town,owner,true);
    List<net.minecraft.world.entity.npc.Villager> crowd=new ArrayList<>();
    for(BlockPos spot:List.of(p.north(2),p.south(2),p.east(2),p.west(2))) {
      var v=EntityType.VILLAGER.create(l);v.setPos(Vec3.atBottomCenterOf(spot));v.setNoAi(true);v.setNoGravity(true);l.addFreshEntity(v);crowd.add(v);
    }
    var positions=crowd.stream().map(Entity::position).toList();
    die(h,dead);a.setNoAi(false);c.setNoAi(false);
    h.runAtTickTime(80,()->b.setNoAi(false));
    Map<UUID,Integer> arrivals=new HashMap<>(),finishes=new HashMap<>();
    h.onEachTick(()->{
      int time=(int)h.getTick();
      for(var w:List.of(a,b,c)) {
        if(w.mourningPose())arrivals.putIfAbsent(w.getUUID(),time);
        if(arrivals.containsKey(w.getUUID())&&!w.mourningPose()&&!finishes.containsKey(w.getUUID())) {
          finishes.put(w.getUUID(),time);w.setNoAi(true);
          h.assertTrue(time-arrivals.get(w.getUUID())==500,"Real-tick timer was not 500: "+(time-arrivals.get(w.getUUID())));
        }
      }
      if(finishes.size()==3) {
        System.out.println("MOURNING_TIMERS arrivals="+arrivals+" finishes="+finishes);
        h.assertTrue(new HashSet<>(arrivals.values()).size()>1,"Fixture did not produce independent arrivals");
        for(int j=0;j<crowd.size();j++)h.assertTrue(crowd.get(j).position().distanceToSqr(positions.get(j))<.001,"Mourner pushed crowd");
        crowd.forEach(Entity::discard);done(h,a,b,c);
      }
    });
  }

  @GameTest(template="empty", timeoutTicks=100)
  public static void wide_guard_bows_when_navigation_reaches_its_offset_endpoint(GameTestHelper h) {
    BlockPos p=floor(h);var l=h.getLevel();l.setDayTime(6000);UUID town=UUID.randomUUID(),owner=UUID.randomUUID();
    var dead=worker(h,p,town,owner,false);var guard=worker(h,p.east(4).south(4),town,owner,true);
    die(h,dead);guard.setNoAi(false);
    h.succeedWhen(()->h.assertTrue(guard.mourningPose(),"Wide Guard finished approach without starting silence: "+guard.position()));
  }

  @GameTest(template="empty", timeoutTicks=300)
  public static void blocked_approach_stops_at_reachable_side_of_wall(GameTestHelper h) {
    BlockPos p=floor(h);var l=h.getLevel();l.setDayTime(6000);UUID town=UUID.randomUUID(),owner=UUID.randomUUID();
    var dead=worker(h,p,town,owner,false);var visitor=worker(h,p.west(9),town,owner,false);
    for(BlockPos block:BlockPos.betweenClosed(p.offset(-3,0,-14),p.offset(-3,4,14)))l.setBlock(block,Blocks.STONE.defaultBlockState(),2);
    die(h,dead);visitor.setNoAi(false);
    h.succeedWhen(()->{
      h.assertTrue(visitor.mourningPose(),"Visitor did not stop at obstruction: "+visitor.status());
      h.assertTrue(visitor.getX()<p.getX()-3,"Visitor crossed solid wall");
      h.assertTrue(visitor.getX()>p.getX()-8,"Visitor never approached reachable side");
    });
  }

  @GameTest(template="empty", batch="night", timeoutTicks=40)
  public static void nighttime_death_waits_for_dawn_and_removal_cancels_before_departure(GameTestHelper h) {
    BlockPos p=floor(h);var l=h.getLevel();l.setDayTime(18000);UUID town=UUID.randomUUID(),owner=UUID.randomUUID();
    var dead=worker(h,p,town,owner,false);var a=worker(h,p.east(4),town,owner,false);var b=worker(h,p.west(4),town,owner,false);
    die(h,dead);var journal=Graves.get(l);
    h.assertTrue(journal.visits.containsKey(a.getUUID()) && journal.next(a)==null && !a.mourning.tick(),"Night death woke worker");
    // Confirm the morning condition, then remove the grave before either worker departs.
    l.setDayTime(24000);h.assertTrue(journal.next(a)!=null,"Dawn did not release queued visit");
    l.removeBlock(p.above(),false);
    h.assertTrue(!a.mourning.tick() && !b.mourning.tick() && !journal.visits.containsKey(a.getUUID()),"Morning visit survived marker removal");
    l.setDayTime(6000);done(h,a,b);
  }
}
