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
  private static BuildingProject intactWorkshop(GameTestHelper h,TownExpansionGameTests.Rig r) {
    var p=r.site().project();p.approved=true;p.home=r.home().identity;
    var t=p.template(h.getLevel());
    for(var cell:t.cells) {
      var pos=t.world(p.anchor,p.front,cell.local());
      if(pos.equals(p.anchor))continue;
      h.getLevel().setBlock(pos,cell.state().rotate(t.rotationFor(p.front)),2);
      if(!cell.state().isAir())p.completed.add(pos.asLong());
    }
    for(int i=0;i<t.frames.size();i++)p.completedFrames.add(i);
    for(int i=0;i<t.stands.size();i++)p.completedStands.add(i);
    return p;
  }
  private static void checkButton(GameTestHelper h,Station site) {
    var player=net.minecraftforge.common.util.FakePlayerFactory.get(h.getLevel(),
        new com.mojang.authlib.GameProfile(site.owner,"RepairCheck"));
    player.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(site.getBlockPos().south()));
    var menu=new WorkMenu(1,player.getInventory(),site,null);
    h.assertTrue(menu.clickMenuButton(player,43),"Repair check button was rejected");
  }
  @GameTest(template="empty",timeoutTicks=60)
  public static void manual_repair_check_preserves_completion_and_queues_only_missing_cells(GameTestHelper h) {
    var r=TownExpansionGameTests.rig(h,WorksitePurpose.BUILDER,WorkerJob.BUILDINGTON);
    var p=intactWorkshop(h,r);var level=h.getLevel();var reports=RepairRequests.get(level);
    checkButton(h,r.site());
    h.assertTrue(p.ready&&!reports.requests.containsKey(p.id),
        "Checking an intact building reopened construction or created a repair");
    var t=p.template(level);var cell=t.cells.stream().filter(c->c.state().is(Blocks.OAK_PLANKS)).findFirst().orElseThrow();
    var pos=t.world(p.anchor,p.front,cell.local());level.removeBlock(pos,false);
    checkButton(h,r.site());
    h.assertTrue(p.ready&&p.completed.contains(pos.asLong())&&reports.requests.get(p.id).missing.containsKey(pos),
        "Missing wall did not enter the repair queue while preserving completed building status");
    level.setBlock(pos,Blocks.DIAMOND_BLOCK.defaultBlockState(),3);checkButton(h,r.site());
    h.assertTrue(level.getBlockState(pos).is(Blocks.DIAMOND_BLOCK),"Repair check replaced a player block");
    r.worker().discard();h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=60)
  public static void legacy_intact_repair_state_recovers_after_reload_without_changing_contents(GameTestHelper h) {
    var r=TownExpansionGameTests.rig(h,WorksitePurpose.BUILDER,WorkerJob.BUILDINGTON);
    var p=intactWorkshop(h,r);var level=h.getLevel();
    var chest=p.handler(level,p.chests(level).get(0));chest.insertItem(0,new ItemStack(Items.DIAMOND,7),false);
    p.ready=false;p.reason="Repairing warehouse";
    var restored=BuildingProject.load(p.save());WorldData.get(level).buildings.put(p.totem,restored);
    var outline = r.site().getUpdateTag();
    h.assertTrue(!restored.ready && outline.contains("BuildOutlineMin"),"Repair fixture lacks its original footprint");
    h.onEachTick(()->{
      Station.tick(level,r.site().getBlockPos(),r.site().getBlockState(),r.site());
      if(!restored.ready)return;
      var recovered = r.site().getUpdateTag();
      h.assertTrue(outline.get("BuildOutlineMin").equals(recovered.get("BuildOutlineMin"))
          && outline.get("BuildOutlineMax").equals(recovered.get("BuildOutlineMax")),
          "Recovering a finished workshop changed its placement footprint");
      h.assertTrue(chest.getStackInSlot(0).getCount()==7,"Recovery changed chest contents");
      for(var cell:restored.template(level).cells)if(!cell.state().isAir())
        h.assertTrue(restored.matchesCell(level,cell),"Recovery changed a building block");
      r.worker().discard();h.succeed();
    });
  }
  @GameTest(template="empty",timeoutTicks=60)
  public static void legacy_recovery_does_not_complete_missing_changed_or_unbuilt_cells(GameTestHelper h) {
    var r=TownExpansionGameTests.rig(h,WorksitePurpose.BUILDER,WorkerJob.BUILDINGTON);
    var p=intactWorkshop(h,r);var level=h.getLevel();var t=p.template(level);
    var cell=t.cells.stream().filter(c->c.state().is(Blocks.OAK_PLANKS)).findFirst().orElseThrow();
    var pos=t.world(p.anchor,p.front,cell.local());var expected=level.getBlockState(pos);
    p.ready=false;p.reason="Repairing warehouse";level.removeBlock(pos,false);
    h.assertTrue(!p.recoverRepairCheck(level),"Missing wall was marked complete");
    level.setBlock(pos,Blocks.DIAMOND_BLOCK.defaultBlockState(),2);
    h.assertTrue(!p.recoverRepairCheck(level),"Changed wall was marked complete");
    level.setBlock(pos,expected,2);p.completed.remove(pos.asLong());
    h.assertTrue(!p.recoverRepairCheck(level),"Unrecorded work was marked complete");
    p.completed.add(pos.asLong());p.reason="Waiting for materials";
    h.assertTrue(!p.recoverRepairCheck(level),"Unrelated construction state was changed");
    r.worker().discard();h.succeed();
  }
  private static BlockPos missingWorkshopWall(GameTestHelper h,TownExpansionGameTests.Rig r) {
    var level=h.getLevel();var project=r.site().project();project.approved=true;
    var template=project.template(level);
    var cell=template.cells.stream().filter(c->c.state().is(Blocks.OAK_PLANKS)
        &&template.world(project.anchor,project.front,c.local()).getY()==project.anchor.getY()+1)
        .findFirst().orElseThrow();
    var target=template.world(project.anchor,project.front,cell.local());
    project.completed.add(target.asLong());
    level.setBlock(target,cell.state(),3);level.removeBlock(target,false);
    var w=r.worker();w.moveTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(target.east(2).below()));
    level.setBlock(w.blockPosition().below(),Blocks.STONE.defaultBlockState(),3);w.setOnGround(true);
    w.tools.setStackInSlot(0,new ItemStack(Automatons.HAMMER.get()));
    w.cargo.setStackInSlot(0,new ItemStack(Items.OAK_PLANKS,3));
    w.tickCount=Math.floorMod(-w.getId(),40);
    for(int i=0;i<=template.cells.size()/16;i++)RepairRequests.observe(w);
    h.assertTrue(WorldData.get(level).buildingProtected(level,target),"Fixture is not a protected building cell");
    h.assertTrue(RepairRequests.get(level).requests.get(project.id).missing.containsKey(target),"Missing wall was not observed");
    return target;
  }
  @GameTest(template="empty",timeoutTicks=100)
  public static void builder_restores_observed_wall_inside_completed_building(GameTestHelper h) {
    var r=TownExpansionGameTests.rig(h,WorksitePurpose.BUILDER,WorkerJob.BUILDINGTON);
    var target=missingWorkshopWall(h,r);var reports=RepairRequests.get(h.getLevel());
    h.onEachTick(()->{
      reports.tick(r.worker(),r.site());
      if(h.getLevel().getBlockState(target).is(Blocks.OAK_PLANKS)) {
        h.assertTrue(r.worker().mining.carried(Items.OAK_PLANKS)==2,"Repair did not consume exactly one plank");
        r.worker().discard();h.succeed();
      }
    });
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void repair_retains_chunk_protection_and_placement_veto(GameTestHelper h) {
    var r=TownExpansionGameTests.rig(h,WorksitePurpose.BUILDER,WorkerJob.BUILDINGTON);
    var target=missingWorkshopWall(h,r);var level=h.getLevel();var w=r.worker();
    var reports=RepairRequests.get(level);var data=WorldData.get(level);
    long chunk=new net.minecraft.world.level.ChunkPos(target).toLong();
    var previous=data.protection.put(chunk,w.owner);
    try {
      reports.tick(w,r.site());
      h.assertTrue(w.status().equals("Repair blocked by protected chunk")&&level.getBlockState(target).isAir(),"Protected chunk was changed");
      h.assertTrue(w.mining.carried(Items.OAK_PLANKS)==3,"Blocked repair consumed materials");
    } finally {if(previous==null)data.protection.remove(chunk);else data.protection.put(chunk,previous);}
    boolean[] vetoed={false};
    java.util.function.Consumer<net.minecraftforge.event.level.BlockEvent.EntityPlaceEvent> veto=event->{
      if(event.getLevel()==level&&event.getPos().equals(target)){vetoed[0]=true;event.setCanceled(true);}
    };
    net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(veto);
    try {
      reports.tick(w,r.site());
      h.assertTrue(vetoed[0],"Repair never reached the Forge placement permission event: "+w.status());
      h.assertTrue(level.getBlockState(target).isAir()&&w.mining.carried(Items.OAK_PLANKS)==3,"Vetoed repair changed the block or consumed materials");
    } finally {net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(veto);}
    reports.tick(w,r.site());
    h.assertTrue(level.getBlockState(target).is(Blocks.OAK_PLANKS)&&w.mining.carried(Items.OAK_PLANKS)==2,"Repair failed to resume after permission was restored: "+w.status());
    w.discard();h.succeed();
  }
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
