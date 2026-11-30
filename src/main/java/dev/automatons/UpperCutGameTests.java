package dev.automatons;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_pedestal")
@PrefixGameTestTemplate(false)
public final class UpperCutGameTests {
  @GameTest(template="empty",timeoutTicks=100)
  public static void player_ground_cut(GameTestHelper h) {
    CurrentRunGameTests.first_second_third_trunk_cuts_include_stump(h);
  }
  @GameTest(template="empty",timeoutTicks=100)
  public static void player_second_log_leaves_stump(GameTestHelper h) {
    CurrentRunGameTests.second_trunk_cut_preserves_logs_and_ignores_entities(h);
  }
  @GameTest(template="empty",timeoutTicks=100)
  public static void player_third_log_leaves_stump(GameTestHelper h) {
    CurrentRunGameTests.third_trunk_cut_preserves_logs_and_ignores_entities(h);
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void upper_branches_and_player_placed_logs_excluded(GameTestHelper h) {
    CurrentRunGameTests.fourth_level_branch_and_placed_logs_are_not_trunk_cuts(h);
  }
  @GameTest(template="empty",timeoutTicks=100)
  public static void lumberton_second_log_leaves_stump(GameTestHelper h) { workerCut(h,1); }
  @GameTest(template="empty",timeoutTicks=100)
  public static void lumberton_third_log_leaves_stump(GameTestHelper h) { workerCut(h,2); }

  private static void workerCut(GameTestHelper h,int height) {
    for(int x=1;x<31;x++)for(int z=1;z<31;z++) h.setBlock(new BlockPos(x,0,z),Blocks.GRASS_BLOCK);
    BlockPos local=new BlockPos(16,1,16), root=h.absolutePos(local);
    for(int y=0;y<5;y++)h.setBlock(local.above(y),Blocks.OAK_LOG);
    for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)for(int y=3;y<=5;y++)
      if(x!=0 || z!=0 || y==5)h.setBlock(local.offset(x,y,z),Blocks.OAK_LEAVES.defaultBlockState()
          .setValue(LeavesBlock.PERSISTENT,false).setValue(LeavesBlock.DISTANCE,1));
    BlockPos stationPos=h.absolutePos(new BlockPos(8,1,8));
    h.getLevel().setBlock(stationPos,Automatons.TOTEM.get().defaultBlockState(),3);
    Station station=(Station)h.getLevel().getBlockEntity(stationPos);
    station.owner=UUID.randomUUID();
    WorksiteGameTests.readyFixture(station,WorksitePurpose.LUMBER);
    Lumberton worker=Automatons.LUMBERTON.get().create(h.getLevel());
    worker.owner=station.owner; worker.setNoAi(true);
    worker.tools.setStackInSlot(0,new ItemStack(Items.IRON_AXE));
    worker.setPos(Vec3.atBottomCenterOf(root.south(5))); h.getLevel().addFreshEntity(worker);
    TreeFinder.Tree original=TreeFinder.inspect(h.getLevel(),root,station).tree();
    h.assertTrue(original!=null,"Natural tree fixture not found");
    BlockPos cut=root.above(height);
    TreeFinder.Tree section=TreeFinder.fallingSection(original,cut);
    TreeFinder.Landing landing=TreeFinder.landing(h.getLevel(),section,station,station.owner,worker);
    h.assertTrue(landing!=null,"Upper section has no safe landing");
    Timber job=Timber.commitCut(h.getLevel(),original,cut,landing,worker,station);
    h.assertTrue(job!=null && job.wood.size()==5-height,"Worker moved the stump or lost logs");
    for(int y=0;y<height;y++)h.assertTrue(h.getLevel().getBlockState(root.above(y)).is(Blocks.OAK_LOG),
        "Worker removed a lower stump log");
    h.runAfterDelay(75,()->{
      h.assertTrue(job.hasPlacedBlocks(),"Worker's upper tree did not land");
      for(BlockPos p:job.targets)h.getLevel().destroyBlock(p,true);
      for(int y=0;y<height;y++){
        BlockPos p=root.above(y);
        h.assertTrue(h.getLevel().getBlockState(p).is(Blocks.OAK_LOG)
            && !Timber.reserves(h.getLevel(),p,null),"Stump cannot be harvested");
        h.getLevel().destroyBlock(p,true);
      }
      int count=h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(root).inflate(14)).stream()
          .filter(e->e.getItem().is(Items.OAK_LOG)).mapToInt(e->e.getItem().getCount()).sum();
      h.assertTrue(count==5,"Worker fall duplicated or lost logs: "+count); h.succeed();
    });
  }
  @GameTest(template="empty",timeoutTicks=160)
  public static void stalled_fall_still_recovers(GameTestHelper h) {
    TimberRecoveryGameTests.lost_support_recovers_saved_tree_exactly_once(h);
  }
  @GameTest(template="empty",timeoutTicks=90)
  public static void temporary_obstruction_does_not_replay_fall(GameTestHelper h) {
    TimberRecoveryGameTests.temporary_obstruction_resumes_without_replaying_fall(h);
  }
  @GameTest(template="empty",timeoutTicks=100)
  public static void ordinary_worker_harvest_unchanged(GameTestHelper h) {
    TimberRecoveryGameTests.normal_worker_landing_and_harvest(h);
  }
}
