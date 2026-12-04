package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_bridges")
@PrefixGameTestTemplate(false)
public final class BridgeGameTests {
  private static int serial;
  record Rig(ServerLevel level,BlockPos origin,ServerPlayer player,Station home,BridgePlan plan) {}
  private static Rig rig(GameTestHelper h,int width,int drop,boolean wood) {
    var level=h.getLevel();var origin=new BlockPos(14000+160*++serial,200,14000);
    var plan=BridgePlan.create(origin,origin.north(19).below(drop),width,wood);
    for(int x=-3;x<=2;x++)for(int z=-3;z<=2;z++)level.setChunkForced((origin.getX()>>4)+x,(origin.getZ()>>4)+z,true);
    for(int x=-42;x<=8;x++)for(int z=-24;z<=10;z++) {
      var p=origin.offset(x,-1,z);
      for(int y=-6;y<=6;y++)level.setBlock(p.above(y),Blocks.AIR.defaultBlockState(),18);
      if(z>=-1)level.setBlock(p,Blocks.STONE.defaultBlockState(),18);
      else if(z<=-19)level.setBlock(p.below(drop),Blocks.STONE.defaultBlockState(),18);
      else level.setBlock(p.below(drop+1),Blocks.WATER.defaultBlockState(),18);
    }
    var player=FakePlayerFactory.get(level,new com.mojang.authlib.GameProfile(UUID.randomUUID(),"BridgeTest"));
    player.setGameMode(GameType.SURVIVAL);player.getAbilities().mayBuild=true;player.getInventory().clearContent();
    player.setPos(Vec3.atBottomCenterOf(origin.south(3)));
    player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Automatons.TOTEM.get(),2));
    var homePos=origin.west(30).south(5);level.setBlock(homePos,Automatons.PEDESTAL.get().defaultBlockState(),3);
    var home=(Station)level.getBlockEntity(homePos);home.owner=player.getUUID();home.registerHome();
    return new Rig(level,origin,player,home,plan);
  }
  @GameTest(template="empty",timeoutTicks=60)
  public static void geometry_bill_stair_counts_and_saved_plan(GameTestHelper h) {
    for(int width=3;width<=5;width++)for(int drop:List.of(0,3))for(Direction d:Direction.Plane.HORIZONTAL) {
      var origin=new BlockPos(-41,90,-38);var a=BridgePlan.create(origin,origin.relative(d,19).below(drop),width,true);
      h.assertTrue(a.geometryIssue().isEmpty(),"Valid geometry rejected");
      h.assertTrue(a.feet(0).getY()==90&&a.feet(3).getY()==92&&a.feet(a.length).getY()==90-drop,"Deck or landing height incorrect");
      long count=a.blocks.values().stream().filter(s->s.is(Blocks.OAK_STAIRS)).count();
      h.assertTrue(count==(4+drop)*width,"Stair count incorrect "+count);
      var b=BridgePlan.create(origin,origin.relative(d,20).below(drop),width,true);
      h.assertTrue(b.template().materials.get(Items.OAK_PLANKS)-a.template().materials.get(Items.OAK_PLANKS)==width+2,"One extra row has wrong deck bill");
      h.assertTrue(b.template().materials.get(Items.OAK_FENCE)-a.template().materials.get(Items.OAK_FENCE)==2,"One extra row has wrong rail bill");
      h.assertTrue(BridgePlan.load(a.save()).blocks.equals(a.blocks),"Saved bridge plan changed");
      for(var cell:a.template().cells)h.assertTrue(a.blocks.get(a.template().world(origin,d,cell.local())).equals(cell.state()),"Ghost coordinate differs from approved block plan");
    }
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=80)
  public static void banks_clearance_obstruction_and_existing_credit(GameTestHelper h) {
    var r=rig(h,3,0,true);var plan=r.plan();
    h.assertTrue(plan.validate(r.level(),r.player().getUUID()).isEmpty(),"Valid bridge rejected: "+plan.validate(r.level(),r.player().getUUID()));
    var p=new BuildingProject();p.owner=r.player().getUUID();p.home=r.home().identity;p.totem=UUID.randomUUID();p.purpose=WorksitePurpose.BRIDGE;p.anchor=r.origin();p.bridge(plan);
    var at=plan.feet(7).below();int original=p.remaining(r.level()).get(Items.OAK_PLANKS);
    r.level().setBlock(at,Blocks.OAK_PLANKS.defaultBlockState(),3);
    h.assertTrue(p.remaining(r.level()).get(Items.OAK_PLANKS)==original-1,"Existing correct block was charged again");
    r.level().setBlock(at.above(),Blocks.CHEST.defaultBlockState(),3);
    h.assertTrue(plan.validate(r.level(),p.owner).contains("headroom"),"Headroom container accepted");
    r.level().setBlock(at.above(),Blocks.AIR.defaultBlockState(),3);r.level().setBlock(at.below(),Blocks.WATER.defaultBlockState(),3);
    h.assertTrue(plan.validate(r.level(),p.owner).contains("two clear"),"Low water clearance accepted");
    h.assertTrue(BridgePlan.create(r.origin(),r.origin().north(19).above(),3,true).geometryIssue().contains("at or below"),"Higher bank accepted");
    h.assertTrue(BridgePlan.create(r.origin(),r.origin().north(5),3,true).geometryIssue().contains("short"),"Overlapping stairs accepted");
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=80)
  public static void bridge_preview_keeps_first_bank_and_requires_two_released_clicks(GameTestHelper h) {
    var r=rig(h,4,3,false);var player=r.player();long seq=0;
    h.assertTrue(TotemPlacement.begin(player,player.getMainHandItem(),r.origin(),Direction.NORTH),"Placement did not begin");
    var s=TotemPlacement.session(player);
    TotemPlacement.handle(player,new TotemPlacement.Action(s.token,++seq,s.revision,TotemPlacement.SELECT,WorksitePurpose.BRIDGE.ordinal(),r.origin(),Direction.NORTH,false,4,false));
    TotemPlacement.handle(player,new TotemPlacement.Action(s.token,++seq,s.revision,TotemPlacement.MOVE,0,r.plan().end,Direction.NORTH,false));
    h.assertTrue(s.anchor.equals(r.origin()),"First bank moved during aiming");
    h.assertTrue(s.reason.isEmpty(),"Bridge preview rejected: "+s.reason);
    TotemPlacement.handle(player,new TotemPlacement.Action(s.token,++seq,s.revision,TotemPlacement.RELEASE,0,r.origin(),Direction.NORTH,false));
    TotemPlacement.handle(player,new TotemPlacement.Action(s.token,++seq,s.revision,TotemPlacement.PRESS,0,r.origin(),Direction.NORTH,false));
    var frozen=s.plan(player).bridge.save();
    TotemPlacement.handle(player,new TotemPlacement.Action(s.token,++seq,s.revision,TotemPlacement.PRESS,0,r.origin(),Direction.NORTH,false));
    TotemPlacement.handle(player,new TotemPlacement.Action(s.token,++seq,s.revision,TotemPlacement.MOVE,0,r.origin().north(30),Direction.NORTH,false));
    h.assertTrue(s.frozen&&s.plan(player).bridge.save().equals(frozen)&&r.level().getBlockState(r.origin()).isAir(),"Held click confirmed or frozen preview moved");
    TotemPlacement.handle(player,new TotemPlacement.Action(s.token,++seq,s.revision,TotemPlacement.RELEASE,0,r.origin(),Direction.NORTH,false));
    TotemPlacement.handle(player,new TotemPlacement.Action(s.token,++seq,s.revision,TotemPlacement.PRESS,0,r.origin(),Direction.NORTH,false));
    h.assertTrue(TotemPlacement.session(player)==null,"Confirm failed: "+s.reason);
    var approved=((Station)r.level().getBlockEntity(r.origin())).project();
    h.assertTrue(approved.bridge.save().equals(frozen)&&player.getMainHandItem().getCount()==1,"Confirmed plan or Totem payment differs");
    h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=6500)
  public static void builder_walks_along_bridge_and_pays_exact_plan(GameTestHelper h) {
    buildBridge(h,3,0,true);
  }
  @GameTest(template="empty",timeoutTicks=6500)
  public static void builder_constructs_wide_bridge_to_lower_bank(GameTestHelper h) {
    buildBridge(h,5,3,false);
  }
  private static void buildBridge(GameTestHelper h,int width,int drop,boolean wood) {
    var r=rig(h,width,drop,wood);var level=r.level();
    level.setBlock(r.origin(),Automatons.TOTEM.get().defaultBlockState(),3);var site=(Station)level.getBlockEntity(r.origin());
    site.owner=r.player().getUUID();site.logisticsHome=r.home().identity;site.orientation=Direction.NORTH;
    h.assertTrue(site.configure(WorksitePurpose.BRIDGE,r.plan()),"Bridge refused: "+site.setupIssue);var p=site.project();
    var shedPos=r.origin().west(30);level.setBlock(shedPos,Automatons.TOTEM.get().defaultBlockState(),3);var shed=(Station)level.getBlockEntity(shedPos);
    shed.owner=site.owner;shed.logisticsHome=r.home().identity;WorksiteGameTests.readyFixture(shed,WorksitePurpose.BUILDER);
    var w=Automatons.LUMBERTON.get().create(level);w.owner=site.owner;w.homeId=r.home().identity;w.home=r.home().getBlockPos();w.homeDimension=level.dimension().location().toString();
    w.setJob(WorkerJob.BUILDINGTON);w.assign(shed);w.moveTo(Vec3.atBottomCenterOf(r.origin().east(2)));w.tools.setStackInSlot(0,new ItemStack(Automatons.HAMMER.get()));w.operating(400000);w.speed.set(2);
    var bill=new LinkedHashMap<>(p.remaining(level));bill.forEach((item,count)->Inventories.insert(w.cargo,new ItemStack(item,count),false));
    w.selectTool();Map<Item,Integer> salvage=new HashMap<>();
    for(var cell:r.plan().blocks.entrySet()) {
      var old=level.getBlockState(cell.getKey());
      if(!old.isAir()&&!Construction.matches(old,cell.getValue())
          &&(!old.requiresCorrectToolForDrops()||w.activeTool().isCorrectToolForDrops(old)))
        for(var dropStack:Block.getDrops(old,level,cell.getKey(),null,w,w.activeTool()))
          salvage.merge(dropStack.getItem(),dropStack.getCount(),Integer::sum);
    }
    // Direct project execution isolates construction movement from the already-covered stock trip.
    w.packing=true;p.claim(w);level.addFreshEntity(w);
    h.onEachTick(()->{
      w.selectTool();p.tick(w,site);
      if(h.getTick()%200==0)System.out.println("BRIDGE "+h.getTick()+" "+w.position()+" "+w.status()+" cursor="+p.cursor+" left="+p.remaining(level));
      if(h.getTick()==400&&drop>0) {
        var c=p.template(level).placements().get(p.cursor);var at=p.template(level).world(p.anchor,p.front,c.local());
        System.out.println("BRIDGE_TARGET "+at+" expected="+c.state()+" actual="+level.getBlockState(at)+" eye="+w.getEyePosition());
        for(Direction d:Direction.values())System.out.println("BRIDGE_NEIGHBOR "+d+" "+level.getBlockState(at.relative(d))+" reachable="+w.inReach(at.relative(d)));
      }
      h.assertTrue(w.getY()>=r.origin().getY()-drop-.1,"Builder fell into water");
      if(p.ready) {
        h.assertTrue(w.getZ()<r.origin().getZ()-8,"Builder remotely built entire bridge from bank");
        for(var cell:r.plan().blocks.entrySet())h.assertTrue(Construction.matches(level.getBlockState(cell.getKey()),cell.getValue()),"Finished bridge differs from preview: "+cell.getKey());
        for(var item:bill.keySet())h.assertTrue(w.mining.carried(item)==salvage.getOrDefault(item,0),
            "Bridge material balance differs for "+item+": remaining="+w.mining.carried(item)+", recovered="+salvage.getOrDefault(item,0));
        h.assertTrue(TownPaths.get(level).routes.get(p.id).complete,"Finished bridge not registered for navigation");
        w.discard();h.succeed();
      }
    });
  }
}
