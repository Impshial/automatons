package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_repairs")
@PrefixGameTestTemplate(false)
public final class RepairGameTests {
  @GameTest(template="empty",timeoutTicks=400)
  public static void repair_claim_reload_materials_and_player_replacements(GameTestHelper h) {
    var r=TownExpansionGameTests.rig(h,WorksitePurpose.BUILDER,WorkerJob.BUILDINGTON);
    var w=r.worker();var level=h.getLevel();var project=r.site().project();project.approved=true;
    w.tools.setStackInSlot(0,new ItemStack(Automatons.HAMMER.get()));
    w.cargo.setStackInSlot(0,new ItemStack(Items.OAK_PLANKS,3));w.setOnGround(true);
    var target=w.blockPosition().east(2);var replaced=target.south();
    var reports=RepairRequests.get(level);
    for(int i=0;i<3;i++)reports.report(level,project.id,w.owner,w.homeId,"Workshop",false,target,Blocks.OAK_PLANKS.defaultBlockState());
    reports.report(level,project.id,w.owner,w.homeId,"Workshop",false,replaced,Blocks.OAK_PLANKS.defaultBlockState());
    h.assertTrue(reports.requests.size()==1&&reports.requests.get(project.id).missing.size()==2,"Duplicate repair reports");
    var restored=RepairRequests.load(reports.save(new CompoundTag()));
    level.getDataStorage().set("automatons_repairs",restored);
    level.setBlock(replaced,Blocks.CHEST.defaultBlockState(),3);
    var chest=(ChestBlockEntity)level.getBlockEntity(replaced);chest.setItem(0,new ItemStack(Items.DIAMOND,7));
    h.onEachTick(()->{
      restored.tick(w,r.site());
      if(restored.requests.isEmpty()) {
        h.assertTrue(level.getBlockState(target).is(Blocks.OAK_PLANKS),"Missing block not repaired");
        h.assertTrue(level.getBlockEntity(replaced)==chest&&chest.getItem(0).getCount()==7,"Replacement inventory changed");
        h.assertTrue(w.mining.carried(Items.OAK_PLANKS)==2,"Repair charged twice or charged player replacement");
        w.discard();h.succeed();
      }
    });
  }
  @GameTest(template="empty",timeoutTicks=60)
  public static void builder_does_not_steal_landscaper_route_repair(GameTestHelper h) {
    var r=TownExpansionGameTests.rig(h,WorksitePurpose.BUILDER,WorkerJob.BUILDINGTON);
    var w=r.worker();var level=h.getLevel();var target=w.blockPosition().east(2);
    var route=TownExpansionGameTests.route(r,target);route.issue="Repairing damaged route";
    route.worker=UUID.randomUUID();route.lease=level.getGameTime()+100;
    level.setBlock(target.below(),Blocks.AIR.defaultBlockState(),3);
    var reports=RepairRequests.get(level);
    reports.report(level,route.id,w.owner,w.homeId,"Town path",true,target.below(),Blocks.DIRT_PATH.defaultBlockState());
    h.assertTrue(!reports.tick(w,r.site()),"Builder stole an active Landscaper repair");
    h.assertTrue(reports.requests.get(route.id).worker==null,"Competing repair claim assigned");
    level.setBlock(target.below(),Blocks.DIRT_PATH.defaultBlockState(),3);
    var loaded=RepairRequests.load(reports.save(new CompoundTag()));loaded.tick(w,r.site());
    h.assertTrue(loaded.requests.isEmpty(),"Already repaired route stayed pending");
    w.discard();h.succeed();
  }
}
