package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.pathfinder.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_quarry_access")
@PrefixGameTestTemplate(false)
public final class QuarryAccessGameTests {
  private static int serial;
  private record Fixture(ServerLevel level, BuildingProject project, SiteLayout layout) {
    AABB pit() { return layout.quarry(); }
    void register() { WorldData.get(level).buildings.put(project.id, project); }
    void floor() {
      AABB b = pit().minmax(new AABB(project.anchor)).inflate(6);
      for (int cx = (int)b.minX >> 4; cx <= (int)b.maxX >> 4; cx++)
        for (int cz = (int)b.minZ >> 4; cz <= (int)b.maxZ >> 4; cz++) level.setChunkForced(cx, cz, true);
      for (int x=(int)b.minX; x< b.maxX; x++) for(int z=(int)b.minZ; z<b.maxZ; z++)
        level.setBlock(new BlockPos(x, project.anchor.getY()-1, z), Blocks.STONE.defaultBlockState(), 18);
    }
    Lumberton worker(int job) {
      Lumberton w = new Lumberton(job == WorkerJob.GUARDINGTON ? Automatons.GUARDINGTON.get() : Automatons.LUMBERTON.get(), level);
      w.owner = UUID.randomUUID(); w.homeId = UUID.randomUUID(); w.home = project.anchor;
      w.setJob(job); w.operating(137); w.setNoAi(true); w.setOnGround(true);
      w.getAttribute(Attributes.FOLLOW_RANGE).setBaseValue(64);
      w.setPos(pit().minX-3, project.anchor.getY(), pit().minZ+7.5);
      return w;
    }
  }
  private static Fixture fixture(GameTestHelper h, Direction front) {
    BuildingProject p = new BuildingProject();
    p.purpose=WorksitePurpose.QUARRY; p.anchor=new BlockPos(16000 + ++serial*96,120,16000);
    p.front=front; p.owner=UUID.randomUUID(); p.home=UUID.randomUUID(); p.totem=UUID.randomUUID();
    // The disposable GameTest world can be reused after a failed run.
    WorldData.get(h.getLevel()).buildings.values().removeIf(old -> p.anchor.equals(old.anchor));
    return new Fixture(h.getLevel(),p,new SiteLayout(p,h.getLevel()));
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void every_profession_and_rotation_respects_pit_and_shaft_not_surface_hut(GameTestHelper h) {
    for(Direction front:Direction.Plane.HORIZONTAL) {
      Fixture f=fixture(h,front); f.register();
      for(int job=0;job<=WorkerJob.LANDSCAPER;job++) {
        Lumberton w=f.worker(job); boolean restricted=job!=WorkerJob.QUARRYTON;
        for(int dy:new int[]{-80,0,40}) {
          h.assertTrue(QuarryAccess.forbiddenFeet(w,f.layout.logical(new BlockPos(7,dy,17)))==restricted,
              WorkerJob.name(job)+" pit restriction wrong at "+front+" depth "+dy);
          for (BlockPos column : new QuarryElevatorLayout(f.project, f.level).floor)
            h.assertTrue(QuarryAccess.forbiddenFeet(w,column.above(dy))==restricted,
                WorkerJob.name(job)+" elevator shaft restriction wrong at "+front);
        }
        h.assertTrue(QuarryAccess.forbiddenFeet(w,f.layout.logical(new BlockPos(11,0,8)))==restricted, "Fenced elevator approach was not restricted");
        h.assertTrue(!QuarryAccess.forbiddenFeet(w,f.layout.logical(new BlockPos(6,0,-1))), "Rear land entrance was restricted");
        h.assertTrue(!QuarryAccess.forbiddenFeet(w,f.layout.logical(new BlockPos(5,0,3))), "Surface storage was restricted");
      }
    }
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void paused_unfinished_foreign_and_reloaded_projects_keep_the_boundary(GameTestHelper h) {
    Fixture f=fixture(h,Direction.SOUTH); f.project.paused=true; f.project.ready=false; f.project.approved=false;
    f.register(); Lumberton w=f.worker(WorkerJob.RUNNERTON);
    BlockPos inside=f.layout.logical(new BlockPos(7,0,17));
    h.assertTrue(QuarryAccess.forbiddenFeet(w,inside), "Unfinished or foreign quarry was ignored");
    var saved=BuildingProject.load(f.project.save());
    WorldData.get(f.level).buildings.put(saved.id,saved);
    h.assertTrue(QuarryAccess.forbiddenFeet(w,inside), "Reload lost boundary");
    WorldData.get(f.level).buildings.remove(saved.id);
    h.assertTrue(!QuarryAccess.forbiddenFeet(w,inside), "Deleted quarry left a stale restriction");
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void direct_movement_knockback_and_diagonals_cannot_cross_the_pit(GameTestHelper h) {
    Fixture f=fixture(h,Direction.SOUTH);f.floor();f.register();
    for(int job=0;job<=WorkerJob.LANDSCAPER;job++) {
      if(job==WorkerJob.QUARRYTON)continue;
      Lumberton w=f.worker(job);
      w.move(MoverType.SELF,new Vec3(30,0,0));
      h.assertTrue(!QuarryAccess.forbidden(w,w.getBoundingBox()) && w.getBoundingBox().maxX<=f.pit().minX,
          WorkerJob.name(job)+" crossed the pit on a direct approach");
      w.setPos(f.pit().minX-3,120,f.pit().minZ-3);
      w.move(MoverType.PISTON,new Vec3(9,0,9));
      h.assertTrue(!QuarryAccess.forbidden(w,w.getBoundingBox()), WorkerJob.name(job)+" cut a diagonal corner");
    }
    Lumberton quarry=f.worker(WorkerJob.QUARRYTON);
    quarry.move(MoverType.SELF,new Vec3(8,0,0));
    h.assertTrue(quarry.getX()>f.pit().minX+4, "Quarry Miner was blocked from its own work");
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void guard_body_and_emergency_motion_are_not_exempt(GameTestHelper h) {
    Fixture f=fixture(h,Direction.WEST);f.floor();f.register();
    Lumberton guard=f.worker(WorkerJob.GUARDINGTON);
    guard.setPos(f.pit().minX-.25,120,f.pit().minZ+7);
    h.assertTrue(QuarryAccess.forbidden(guard,guard.getBoundingBox()),"Only the Guard's center was checked");
    guard.setPos(f.pit().minX-3,120,f.pit().minZ+7);
    guard.emergency.recovering=true;guard.threats.escaping=true;
    guard.move(MoverType.SELF,new Vec3(10,0,0));
    h.assertTrue(guard.getBoundingBox().maxX<=f.pit().minX,"Emergency movement entered quarry");
    BlockPos inside=f.layout.logical(new BlockPos(7,0,17));
    h.assertTrue(!WorkerMovement.walk(guard,inside,"Fleeing") && guard.getNavigation().isDone(), "Emergency walk accepted quarry target");
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void real_navigation_routes_around_quarry_and_preserves_probe_destination(GameTestHelper h) {
    Fixture f=fixture(h,Direction.SOUTH);f.floor();f.register();
    Lumberton w=f.worker(WorkerJob.RUNNERTON);
    BlockPos target=new BlockPos((int)f.pit().maxX+3,120,(int)f.pit().minZ+7);
    Path route=w.getNavigation().createPath(target,0);
    h.assertTrue(WorkerMovement.advances(w,route,target),"No useful route around quarry");
    h.assertTrue(w.getNavigation().moveTo(route,1),"Safe route rejected");
    BlockPos committed=w.getNavigation().getTargetPos();
    w.getNavigation().createPath(f.layout.logical(new BlockPos(7,0,17)),0);
    h.assertTrue(committed.equals(w.getNavigation().getTargetPos()),"Probe changed the committed goal");
    // Production movement accepts bounded partial routes, then searches again at the endpoint.
    boolean arrived=false;
    for(int segment=0;segment<4 && !arrived;segment++) {
      h.assertTrue(WorkerMovement.advances(w,route,target),"Partial route stopped making progress");
      for(int i=0;i<route.getNodeCount();i++) {
        h.assertTrue(!QuarryAccess.forbiddenNode(w,route.getNode(i).asBlockPos()),"Route entered quarry");
        Vec3 next=Vec3.atBottomCenterOf(route.getNode(i).asBlockPos());
        w.move(MoverType.SELF,next.subtract(w.position()));
        h.assertTrue(w.position().distanceToSqr(next)<.001,"Route cut across a forbidden corner");
      }
      arrived=route.canReach();w.getNavigation().stop();w.setOnGround(true);
      if(!arrived)route=w.getNavigation().createPath(target,0);
    }
    h.assertTrue(arrived,"Bounded route segments never reached the other side");
    BlockPos hut=f.layout.logical(new BlockPos(5,0,3));
    h.assertTrue(WorkerMovement.standingPoint(w,hut)!=null,"Surface courier access blocked");
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void already_committed_routes_stop_when_a_quarry_is_registered(GameTestHelper h) {
    Fixture f=fixture(h,Direction.SOUTH);f.floor();
    Lumberton w=f.worker(WorkerJob.BUILDINGTON);
    BlockPos target=f.layout.logical(new BlockPos(7,0,17));
    Path route=w.getNavigation().createPath(target,0);
    h.assertTrue(route!=null && route.canReach() && w.getNavigation().moveTo(route,1),"Fixture route missing");
    f.register();w.getNavigation().tick();
    h.assertTrue(w.getNavigation().isDone(),"Old committed path remained active");
    h.assertTrue(!w.getNavigation().moveTo(route,1),"Cached path was accepted again");
    h.assertTrue(!WorkerMovement.walkGround(w,target,"Building"),"Direct approach accepted quarry");
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void legacy_worker_recovery_preserves_cargo_energy_and_assignment(GameTestHelper h) {
    Fixture f=fixture(h,Direction.EAST);f.floor();f.register();
    Lumberton w=f.worker(WorkerJob.RUNNERTON);w.totemId=f.project.totem;
    w.cargo.setStackInSlot(0,new ItemStack(Items.DIAMOND,7));
    w.setPos(Vec3.atBottomCenterOf(f.layout.logical(new BlockPos(7,-20,17))));
    CompoundTag saved=w.saveWithoutId(new CompoundTag());
    Lumberton restored=f.worker(WorkerJob.RUNNERTON);restored.load(saved);
    h.assertTrue(QuarryAccess.recover(restored),"Loaded worker was not recovered");
    h.assertTrue(!QuarryAccess.forbidden(restored,restored.getBoundingBox())
        && WorkerMovement.standingPoint(restored,restored.blockPosition())!=null,"Recovery did not find safe outside ground");
    h.assertTrue(restored.operating()==137 && restored.totemId.equals(f.project.totem)
        && restored.cargo.getStackInSlot(0).is(Items.DIAMOND) && restored.cargo.getStackInSlot(0).getCount()==7,
        "Recovery lost cargo, energy or assignment");
    h.assertTrue(f.project.completed.isEmpty() && f.project.cursor==0,"Recovery changed construction progress");
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void unknown_quarries_do_not_load_chunks_and_no_exit_is_reported(GameTestHelper h) {
    Fixture f=fixture(h,Direction.SOUTH); f.project.anchor=new BlockPos(2_000_000,120,2_000_000);
    f=new Fixture(f.level,f.project,new SiteLayout(f.project,f.level));f.register();
    Lumberton w=f.worker(WorkerJob.BUILDINGTON);
    w.setPos(Vec3.atBottomCenterOf(f.layout.logical(new BlockPos(7,-10,17))));
    h.assertTrue(QuarryAccess.recover(w) && w.status().startsWith("Quarry exit blocked"),"No safe exit was not reported");
    h.assertTrue(f.level.getChunkSource().getChunkNow(2_000_000>>4,2_000_000>>4)==null,"Boundary loaded an unknown chunk");
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void old_shared_roads_cannot_route_visitors_through_a_new_quarry(GameTestHelper h) {
    Fixture f=fixture(h,Direction.SOUTH);f.floor();f.register();
    Lumberton w=f.worker(WorkerJob.RUNNERTON);
    var route=new TownPaths.Route();route.complete=true;route.owner=w.owner;route.home=w.homeId;route.building=f.project.id;
    BlockPos target=new BlockPos((int)f.pit().maxX+4,120,(int)f.pit().minZ+7);
    for(int x=(int)f.pit().minX-3;x<=target.getX();x++)
      route.steps.add(new TownPaths.Step(new BlockPos(x,120,target.getZ()),Direction.SOUTH,false));
    TownPaths.get(f.level).routes.put(route.id,route);
    h.assertTrue(!PathTravel.follow(w,target,"Delivering"),"Old shared road still traversed quarry");
    h.assertTrue(route.complete && route.issue.isEmpty(),"Visitor restriction incorrectly scheduled global road repairs");
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=60)
  public static void machine_cannot_carry_an_operator_through_the_boundary(GameTestHelper h) {
    Fixture f=fixture(h,Direction.SOUTH);f.floor();f.register();
    Lumberton w=f.worker(WorkerJob.OPERATORTON);
    Machine m=new Machine(MachineParts.ENTITY.get(),f.level);
    m.grid=w.blockPosition();m.snap();
    h.assertTrue(w.startRiding(m),"Operator did not board test Machine");
    m.setPos(Vec3.atBottomCenterOf(f.layout.logical(new BlockPos(7,0,17))));
    m.positionRider(w,(entity,x,y,z)->entity.setPos(x,y,z));
    h.assertTrue(!w.isPassenger() && !QuarryAccess.forbidden(w,w.getBoundingBox()),"Machine carried operator into quarry");
    h.succeed();
  }
}
