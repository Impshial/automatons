package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_gravel")
@PrefixGameTestTemplate(false)
public final class QuarryGravelGameTests {
  @GameTest(template = "empty", timeoutTicks = 1000)
  public static void descent_waits_for_nearest_workers_excavation(GameTestHelper h) {
    var r = QuarryElevatorGameTests.rig(h, Direction.SOUTH, 3);
    var q = r.site().mine.quarry;
    var lift = QuarryElevator.get(r.site());
    for (int i = 0; i < 225; i++)
      h.getLevel().setBlock(q.cell(r.site().mine, i), Blocks.AIR.defaultBlockState(), 18);
    var rider = QuarryElevatorGameTests.worker(h, r, 0);
    var far = QuarryElevatorGameTests.worker(h, r, 1);
    var near = QuarryElevatorGameTests.worker(h, r, 2);
    var entrance = r.layout().lower.get(0).atY(q.y());
    far.setPos(Vec3.atBottomCenterOf(entrance.south(6)));
    near.setPos(Vec3.atBottomCenterOf(entrance));
    near.speed.set(5);
    boolean[] requested = {false};
    h.onEachTick(() -> {
      if (!rider.isPassenger() && !requested[0]) lift.travel(rider, false);
      if (q.extensionWorker != null) {
        requested[0] = true;
        h.assertTrue(q.extensionWorker.equals(near.getUUID()), "Descent did not select nearest worker");
        h.assertTrue(lift.atUpper() && !lift.moving(), "Lift descended before excavation finished");
        near.mining.tick(r.site());
      }
      if (q.elevatorDepth < 4)
        h.assertTrue(lift.atUpper() && !lift.moving(), "Lift left its upper stop with unfinished shaft");
      if (requested[0] && lift.atLower()) {
        h.assertTrue(q.elevatorDepth == 4, "Lift descended to the stale stop");
        for (var cell : r.layout().floor)
          h.assertTrue(h.getLevel().getBlockState(cell.atY(lift.lowerY())).isAir(), "Unexcavated deck cell");
        rider.discard(); near.discard(); far.discard(); h.succeed();
      }
    });
  }
  @GameTest(template = "empty", timeoutTicks = 1400)
  public static void full_cargo_returns_through_unfinished_gravel_elevator_access(GameTestHelper h) {
    var r=QuarryElevatorGameTests.rig(h,Direction.SOUTH,3);
    var level=h.getLevel();var q=r.site().mine.quarry;var lift=QuarryElevator.get(r.site());
    for(int i=0;i<225;i++)level.setBlock(q.cell(r.site().mine,i),Blocks.AIR.defaultBlockState(),18);
    q.done.set(0,225);
    var cuts=r.layout().floor.stream().map(p->p.atY(lift.lowerY()-1)).toList();
    for(var pos:cuts)level.setBlock(pos,Blocks.GRAVEL.defaultBlockState(),3);
    var w=QuarryElevatorGameTests.worker(h,r,0);
    for(int i=1;i<w.cargo.getSlots();i++)w.cargo.setStackInSlot(i,new ItemStack(Items.DIAMOND,64));
    var original=w.cargo.serializeNBT();
    w.setPos(Vec3.atBottomCenterOf(r.layout().lower.get(0).atY(q.y())));
    w.speed.set(5);w.setOnGround(true);
    var saved=w.mining.save();saved.putBoolean("Servicing",true);saved.putString("Reason","Cargo full");
    w.mining.load(saved);w.setNoAi(false);
    int[] lastRemaining={cuts.size()};
    h.onEachTick(()->{
      int remaining=(int)cuts.stream().filter(p->level.getBlockState(p).is(Blocks.GRAVEL)).count();
      h.assertTrue(lastRemaining[0]-remaining<=1,"Multiple access blocks were cut in one tick");
      lastRemaining[0]=remaining;
      if(h.getTick()%200==0)System.out.println("FULL_CARGO_EXIT "+h.getTick()+" "+w.status()+" "+w.position());
      if(w.getY()>=r.layout().top+1-.2&&!w.isPassenger()&&w.elevatorExit==null) {
        w.setNoAi(true);
        h.assertTrue(q.elevatorDepth==4&&remaining==0,"Worker escaped without finishing the required access");
        h.assertTrue(w.cargo.serializeNBT().equals(original),"Access repair consumed or discarded existing cargo");
        int drops=level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
            new net.minecraft.world.phys.AABB(r.site().getBlockPos()).inflate(40),
            e->e.getPersistentData().hasUUID("AutomatonMine")&&e.getPersistentData().getUUID("AutomatonMine").equals(r.site().mine.id))
            .stream().mapToInt(e->e.getItem().getCount()).sum();
        h.assertTrue(drops==cuts.size(),"Access overflow was lost or duplicated: "+drops);
        w.discard();h.succeed();
      }
    });
  }
  @GameTest(template = "empty", timeoutTicks = 2400)
  public static void full_gravel_layer_is_mined_from_exposed_top_faces(GameTestHelper h) {
    var r = QuarryLiningGameTests.rig(h,Direction.SOUTH,112);
    var q = r.site().mine.quarry;
    q.done.clear();
    List<BlockPos> layer = new ArrayList<>();
    for (int i=0; i<225; i++) {
      var p = q.cell(r.site().mine,i); layer.add(p);
      h.getLevel().setBlock(p,Blocks.GRAVEL.defaultBlockState(),3);
    }
    var a = QuarryLiningGameTests.worker(h,r,layer.get(112));
    var b = QuarryLiningGameTests.worker(h,r,layer.get(145));
    a.setPos(Vec3.atBottomCenterOf(layer.get(112).above()));
    b.setPos(Vec3.atBottomCenterOf(layer.get(145).above()));
    a.speed.set(2); b.speed.set(2);
    h.onEachTick(() -> {
      h.assertTrue(a.getHealth()==30 && b.getHealth()==30,"Gravel cut injured worker");
      if (h.getTick()%200==0) System.out.println("FULL GRAVEL " + h.getTick() + " "
          + layer.stream().filter(p -> h.getLevel().getBlockState(p).is(Blocks.GRAVEL)).count()
          + " " + a.mining.diagnostic() + " " + b.mining.diagnostic());
      if (layer.stream().allMatch(p -> h.getLevel().getBlockState(p).isAir())) {
        a.setNoAi(true); b.setNoAi(true);
        h.assertTrue(a.mining.carried(Items.GRAVEL)+b.mining.carried(Items.GRAVEL)
            +a.mining.carried(Items.FLINT)+b.mining.carried(Items.FLINT)==225,"Layer drops differ");
        h.succeed();
      }
    });
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void retreat_accepts_the_same_two_block_clearance_as_mining(GameTestHelper h) {
    var r = QuarryLiningGameTests.rig(h, Direction.SOUTH, 112);
    var p = r.site().mine.quarry.cell(r.site().mine,112);
    for (var block : BlockPos.betweenClosed(p.offset(-5,-1,-5),p.offset(5,4,5)))
      h.getLevel().setBlock(block,Blocks.STONE.defaultBlockState(),18);
    for (int x=-2; x<=0; x++)
      for (int y=1; y<=3; y++) h.getLevel().setBlock(p.offset(x,y,0),Blocks.AIR.defaultBlockState(),18);
    h.getLevel().setBlock(p,Blocks.GRAVEL.defaultBlockState(),3);
    var w = QuarryLiningGameTests.worker(h,r,p);
    w.setNoAi(true);
    w.setPos(Vec3.atBottomCenterOf(p.west().above()));
    w.setOnGround(true);
    var refuge = p.west(2).above();
    h.assertTrue(MiningRules.safeFallingStance(w,p,Vec3.atBottomCenterOf(refuge)),
        "Fixture does not offer safe two-block refuge");
    w.mining.standBack(r.site(),p);
    h.assertTrue(w.getNavigation().getPath()!=null && w.getNavigation().getPath().canReach()
        && w.getNavigation().getPath().getTarget().equals(refuge),
        "Safe reachable refuge was excluded: " + w.status());
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 1400)
  public static void saved_corner_geometry_with_one_worker_below_gravel_ledge(GameTestHelper h) {
    var r = QuarryLiningGameTests.rig(h, Direction.WEST, 224);
    var q = r.site().mine.quarry;
    // Read-only snapshot of the reported ledge, translated into this disposable fixture.
    String[] rows = {"..GGD..........", ".GGG...........", ".GGG...........",
        ".GGG...........", ".GGG...........", ".DDD...........", ".DDD...........",
        ".DDD...........", ".DDD...........", ".DDD...........", ".DDD...........",
        ".DDD...........", ".DDD...........", ".DDD...........", ".DDD..........."};
    List<BlockPos> cuts = new ArrayList<>();
    for (int i = 0; i < 225; i++) {
      var p = q.cell(r.site().mine, i);
      char block = rows[p.getZ() - q.minimum.getZ()].charAt(p.getX() - q.minimum.getX());
      h.getLevel().setBlock(p.below(), Blocks.DEEPSLATE.defaultBlockState(), 18);
      if (block != '.') {
        q.done.clear(i); cuts.add(p);
        h.getLevel().setBlock(p, (block == 'G' ? Blocks.GRAVEL : Blocks.DEEPSLATE).defaultBlockState(), 3);
      }
    }
    // The original corner has walls above the ledge, not the low rim of the basic fixture.
    for (var p : BlockPos.betweenClosed(q.minimum.atY(q.y()).offset(-1,0,-1),
        q.maximum.atY(q.y()+3).offset(1,0,1)))
      if (!q.contains(p)) h.getLevel().setBlock(p, Blocks.DEEPSLATE.defaultBlockState(),18);
    var a = QuarryLiningGameTests.worker(h, r, cuts.get(0));
    var b = QuarryLiningGameTests.worker(h, r, cuts.get(0));
    a.setPos(q.minimum.getX()+.35,q.y(),q.minimum.getZ()+.35);
    b.setPos(q.minimum.getX()+5.082,q.y(),q.minimum.getZ()+12.04);
    b.speed.set(3);
    h.onEachTick(() -> {
      if (h.getTick() % 100 == 0) System.out.println("LEDGE tick=" + h.getTick()
          + " remaining=" + cuts.stream().filter(p -> !h.getLevel().getBlockState(p).isAir()).count()
          + " A=" + a.mining.diagnostic() + " B=" + b.mining.diagnostic());
      h.assertTrue(a.getHealth()==30 && b.getHealth()==30,"Ledge injured worker");
      if (cuts.stream().allMatch(p -> h.getLevel().getBlockState(p).isAir())) {
        a.setNoAi(true); b.setNoAi(true); h.succeed();
      }
    });
  }

  @GameTest(template = "empty", timeoutTicks = 1000)
  public static void two_workers_clear_gravel_terrace_at_corner(GameTestHelper h) {
    var r = QuarryLiningGameTests.rig(h, Direction.SOUTH, 224);
    var q = r.site().mine.quarry;
    var corner = q.cell(r.site().mine, 224);
    List<BlockPos> cuts = new ArrayList<>();
    for (int i = 0; i < 225; i++) {
      var p = q.cell(r.site().mine, i);
      if (Math.abs(p.getX() - corner.getX()) <= 3
          && Math.abs(p.getZ() - corner.getZ()) <= 3) {
        q.done.clear(i);
        cuts.add(p);
        h.getLevel().setBlock(p, Blocks.GRAVEL.defaultBlockState(), 3);
      }
    }
    var a = QuarryLiningGameTests.worker(h, r, corner);
    var b = QuarryLiningGameTests.worker(h, r, corner);
    a.setPos(Vec3.atBottomCenterOf(cuts.get(5).above()));
    b.setPos(Vec3.atBottomCenterOf(cuts.get(6).above()));
    h.onEachTick(() -> {
      if (h.getTick() % 100 == 0)
        System.out.println("GRAVEL tick=" + h.getTick() + " remaining="
            + cuts.stream().filter(p -> !h.getLevel().getBlockState(p).isAir()).count()
            + " A=" + a.mining.diagnostic() + " B=" + b.mining.diagnostic());
      h.assertTrue(a.getHealth() == 30 && b.getHealth() == 30, "Gravel injured a worker");
      if (cuts.stream().allMatch(p -> h.getLevel().getBlockState(p).isAir())) {
        a.setNoAi(true); b.setNoAi(true);
        int drops = a.mining.carried(Items.GRAVEL) + b.mining.carried(Items.GRAVEL)
            + a.mining.carried(Items.FLINT) + b.mining.carried(Items.FLINT);
        h.assertTrue(drops == cuts.size(), "Lost or duplicated gravel drops: " + drops);
        h.succeed();
      }
    });
  }
}
