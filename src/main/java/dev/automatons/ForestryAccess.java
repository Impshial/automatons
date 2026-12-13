package dev.automatons;

import dev.luminancy.SourceReserves;
import java.util.*;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

/** A real inventory-funded jump pillar. Its journal is also the recovery work queue. */
public final class ForestryAccess {
  private final Lumberton worker;
  private BlockPos base, target;
  private UUID constructionId;
  private final LinkedHashMap<BlockPos, BlockState> placed = new LinkedHashMap<>();
  private boolean cleaning;
  private int stuck, recoveryTicks, required;

  public ForestryAccess(Lumberton worker) {
    this.worker = worker;
  }

  private ServerLevel level() {
    return (ServerLevel) worker.level();
  }

  public boolean cleaning() {
    return cleaning && !placed.isEmpty();
  }

  public boolean active() {
    return !placed.isEmpty();
  }

  boolean climbingTo(BlockPos pos) {
    return pos.equals(target);
  }

  public void finish() {
    cleaning = true;
    target = null;
  }

  public static boolean buildingBlock(ItemStack stack) {
    return stack.is(Items.DIRT) || stack.is(net.minecraft.tags.ItemTags.PLANKS);
  }

  private boolean logMaterial(ItemStack stack) {
    return worker.job() == WorkerJob.LUMBERTON && stack.getItem() instanceof BlockItem
        && stack.is(net.minecraft.tags.ItemTags.LOGS);
  }

  private boolean material(ItemStack stack) {
    return worker.job() == WorkerJob.QUARRYTON ? stack.is(Items.COBBLESTONE) : logMaterial(stack) || buildingBlock(stack);
  }

  private int material() {
    for (int i = 0; i < worker.cargo.getSlots(); i++)
      if (logMaterial(worker.cargo.getStackInSlot(i))) return i;
    for (int i = 0; i < worker.cargo.getSlots(); i++)
      if (material(worker.cargo.getStackInSlot(i))) return i;
    return -1;
  }

  private boolean safe(BlockPos p) {
    Station s = worker.station();
    WorldData data = WorldData.get(level());
    BuildingProject construction =
        worker.job() == WorkerJob.BUILDINGTON ? worker.building.active() : null;
    if (construction == null && constructionId != null)
      construction =
          data.buildings.values().stream()
              .filter(pj -> pj.id.equals(constructionId))
              .findFirst()
              .orElse(null);
    boolean buildArea =
        construction != null
            && (construction.clearingArea(level()).inflate(2, 0, 2).contains(Vec3.atCenterOf(p))
                || construction.trees.accessArea(p));
    MinePlan mine = s == null ? null : s.mine;
    boolean quarryArea = worker.job() == WorkerJob.QUARRYTON && mine != null && mine.quarry != null
        && mine.quarry.contains(p) && !mine.quarry.accessCell(mine, p)
        && p.getY() >= mine.quarry.y() && p.getY() <= mine.quarry.topY + 1;
    boolean structure = data.buildingProtected(level(), p);
    if (buildArea) {
      BuildingProject clearingProject = construction;
      structure =
          data.buildings.values().stream()
              .anyMatch(
                  project ->
                      project != clearingProject && project.contains(level(), p)
                          || project == clearingProject
                              && !placed.containsKey(p)
                              && clearingProject.preserveDuringClearing(level(), p));
    }
    return (quarryArea || buildArea || worker.job() != WorkerJob.QUARRYTON && s != null && TreeFinder.within(s, p) || placed.containsKey(p))
        && level().hasChunkAt(p)
        && !level().isOutsideBuildHeight(p)
        && level().getFluidState(p).isEmpty()
        && !data.protectedAt(p)
        && !data.mineProtected(p, quarryArea ? mine.id : null)
        && !structure
        && !data.farmProtected(p)
        && (buildArea || !SiteLayout.protectedBed(level(), p))
        && (buildArea || quarryArea
            ? MiningRules.breakPermission(worker, p, level().getBlockState(p)) >= 0
            : Permissions.allowed(level(), p, worker.owner, Permissions.Action.CUT));
  }

  /** Planning is read-only; no blocks are placed until the claimed job approaches its target. */
  public boolean plan(BlockPos log) {
    if (worker.job() == WorkerJob.BUILDINGTON) return false;
    if (target != null && target.equals(log)) return true;
    if (active() || log.getY() < worker.getY() + 2) return false;
    var choices = new ArrayList<BlockPos>();
    for (int dx = -1; dx <= 1; dx++) {
      for (int dz = -1; dz <= 1; dz++) {
        var column = log.offset(dx, 0, dz);
        for (int down = 2; down <= Balance.LUMBER_SCAN_HEIGHT + 2; down++) {
          var feet = column.below(down);
          if (!level().hasChunkAt(feet)) break;
          if (!MiningRules.supported(level(), feet) || !level().isEmptyBlock(feet)) continue;
          if(worker.job()==WorkerJob.LUMBERTON && TreeFinder.cuttableFallFoliage(level(),feet.below()))continue;
          choices.add(feet);
          break;
        }
      }
    }
    choices.sort(Comparator.comparingDouble(p -> worker.distanceToSqr(Vec3.atBottomCenterOf(p))));
    int stock = carriedMaterial();
    for (BlockPos feet : choices) {
      int height = climbHeight(feet, log);
      if (height < 0) continue;
      if (stock < height && !stockLogs(height - stock, false)) continue;
      if (!WorldEvents.pathBudget()) {
        worker.pathDeferred = true;
        return false;
      }
      var path = worker.getNavigation().createPath(feet, 0);
      if (!worker.blockPosition().equals(feet) && (path == null || !path.canReach())) continue;
      base = feet;
      required = height;
      target = log.immutable();
      cleaning = false;
      stuck = 0;
      return true;
    }
    return false;
  }

  private int climbHeight(BlockPos feet, BlockPos log) {
    for (int up = 0; feet.getY() + up <= log.getY(); up++) {
      BlockPos step = feet.above(up);
      if (!safe(step) || !climbSpace(step) || !climbSpace(step.above())) break;
      if (worker.visibleWorkTarget(Vec3.atBottomCenterOf(step).add(0, worker.getEyeHeight(), 0), log))
        return up;
    }
    return -1;
  }

  private boolean climbSpace(BlockPos p) {
    return level().isEmptyBlock(p) || trimAllowed(p);
  }

  private boolean trimAllowed(BlockPos p) {
    if(worker.job()!=WorkerJob.LUMBERTON || !level().hasChunkAt(p))return false;
    var data=WorldData.get(level());
    var state=level().getBlockState(p);
    return !data.placedBlocks.contains(p.asLong()) && !SourceReserves.get(level()).isPlacedPlant(p.asLong())
        && (TreeFinder.cuttableFallFoliage(level(),p) || state.is(Blocks.VINE))
        && safe(p);
  }

  private boolean clearJumpSpace(BlockPos next) {
    int height=(int)Math.ceil(worker.getBbHeight()+1.02);
    for(int dy=0;dy<height;dy++){
      var p=next.above(dy);
      var state=level().getBlockState(p);
      if(state.isAir())continue;
      if(!trimAllowed(p) || !worker.inReach(p) || MiningRules.breakPermission(worker,p,state)<0){
        finish();return false;
      }
      var drops=Block.getDrops(state,level(),p,null,worker,worker.activeTool());
      if(!Inventories.fits(worker.cargo,drops)){
        worker.state("No room for foliage drops");finish();return false;
      }
      if(level().destroyBlock(p,false,worker)){
        for(var drop:drops)Inventories.insert(worker.cargo,drop,false);
        worker.swing(net.minecraft.world.InteractionHand.MAIN_HAND);worker.wear(1);
        stuck=0;worker.state("Clearing overhead foliage");
      }
      return false;
    }
    return true;
  }

  private int carriedMaterial() {
    int count = 0;
    for (int i = 0; i < worker.cargo.getSlots(); i++) {
      ItemStack stack = worker.cargo.getStackInSlot(i);
      if (material(stack)) count += stack.getCount();
    }
    return count;
  }

  /** Count available yard logs while planning; only withdraw them at the chest. */
  private boolean stockLogs(int missing, boolean collect) {
    Station yard = worker.station();
    if (worker.job() != WorkerJob.LUMBERTON || yard == null) return false;
    for (BlockPos chest : yard.chests) {
      if ((yard.flags(chest) & 2) == 0) continue;
      var inventory = Storage.handler(level(), chest, yard);
      if (inventory == null) continue;
      for (int i = 0; i < inventory.getSlots(); i++) {
        var stack = inventory.extractItem(i, missing, true);
        if (!logMaterial(stack) || stack.isEmpty()) continue;
        if (collect) {
          if (!worker.canReach(chest)) {
            if (worker.pathDeferred) return true;
            break;
          }
          if (!worker.travelTo(chest, "Fetching climbing logs", "Collecting climbing logs")) return true;
          missing -= BuildingProject.move(inventory, i, worker.cargo, missing);
        } else missing -= stack.getCount();
        if (missing <= 0) return true;
      }
    }
    return false;
  }

  public boolean approach(BlockPos log) {
    if (worker.inReach(log) && worker.onGround()) return false;
    if (!plan(log)) return false;
    if (++stuck > 400) {
      finish();
      return true;
    }
    if (placed.isEmpty() && carriedMaterial() < required) {
      if (!stockLogs(required - carriedMaterial(), true)) finish();
      return true;
    }
    BlockPos next = base.above(placed.size());
    Vec3 feet = Vec3.atBottomCenterOf(next);
    double horizontal = worker.position().subtract(feet).horizontalDistanceSqr();
    if (horizontal > .025 || worker.getY() < next.getY() - .1) {
      if (horizontal < 2 && Math.abs(worker.getY() - next.getY()) < .3) {
        worker.getNavigation().stop();
        worker.getMoveControl().setWantedPosition(feet.x, feet.y, feet.z, 1);
      } else WorkerMovement.walkGround(worker, next, "Approaching climbing position");
      return true;
    }
    worker.getNavigation().stop();
    ((WorkerMoveControl) worker.getMoveControl()).stop();
    worker.state("Building temporary climbing blocks");
    if(worker.job()==WorkerJob.LUMBERTON && !clearJumpSpace(next))return true;
    if (worker.job() == WorkerJob.BUILDINGTON && worker.building.active() != null) {
      for (int up = 1; up <= 3; up++) {
        BlockPos obstruction = next.above(up);
        var state = level().getBlockState(obstruction);
        if (safe(obstruction)
            && Construction.naturalObstacle(state)
            && worker.inReach(obstruction)) {
          worker.building.active().clearObstacle(worker, obstruction, state);
          return true;
        }
      }
    }
    int slot = material();
    if (slot < 0 || !safe(next) || !level().getBlockState(next).isAir()) {
      finish();
      return true;
    }
    if (worker.onGround()) worker.getJumpControl().jump();
    if (worker.getY() >= next.getY() + 1.01) {
      BlockState state =
          ((BlockItem) worker.cargo.getStackInSlot(slot).getItem()).getBlock().defaultBlockState();
      if (MiningRules.place(worker, next, state)) {
        worker.cargo.extractItem(slot, 1, false);
        placed.put(next, state);
        if (state.is(net.minecraft.tags.BlockTags.LOGS)) {
          // A later player placement at this position sets placedBlocks again.
          var data = WorldData.get(level());
          SourceReserves.get(level()).setPlacedLog(next.asLong(), true);
          data.placedBlocks.remove(next.asLong());
          data.setDirty();
        }
        if (worker.job() == WorkerJob.QUARRYTON && worker.station() != null) {
          worker.station().mine.supports.add(next.asLong());
          worker.station().changed();
        }
        stuck = 0;
      }
    }
    return true;
  }

  public boolean cleanup() {
    if (placed.isEmpty()) {
      base = target = null;
      constructionId = null;
      cleaning = false;
      return false;
    }
    BlockPos p = new ArrayList<>(placed.keySet()).get(placed.size() - 1);
    if (!level().hasChunkAt(p)) {
      worker.state("Climbing blocks unloaded");
      return true;
    }
    BlockState state = placed.get(p);
    if (!level().getBlockState(p).equals(state)
        || state.is(net.minecraft.tags.BlockTags.LOGS) && WorldData.get(level()).placedBlocks.contains(p.asLong())) {
      forget(p);
      return true;
    }
    if (!safe(p)) {
      worker.state("Climbing block recovery protected");
      return true;
    }
    if (ForestryHelp.needsPickaxe(state) && worker.job() != WorkerJob.QUARRYTON) {
      ForestryHelp.request(worker, p, null);
      worker.state("Waiting for Tunnel Miner to recover stone support");
      return true;
    }
    // Descend one block at a time under gravity; never remove a support under another entity.
    if (!level()
        .getEntitiesOfClass(
            net.minecraft.world.entity.LivingEntity.class,
            new AABB(p).expandTowards(0, 2, 0),
            e -> e != worker)
        .isEmpty()) {
      worker.state("Waiting to recover climbing blocks");
      return true;
    }
    if (!worker.inReach(p)) {
      worker.travelTo(p, "Returning for climbing blocks", "Recovering climbing blocks");
      return true;
    }
    worker.getNavigation().stop();
    if (!worker.onGround()) return true;
    if (MiningRules.breakPermission(worker, p, state) < 0) {
      worker.state("Climbing block recovery protected");
      return true;
    }
    if (worker.job() == WorkerJob.QUARRYTON) {
      if (MiningRules.select(worker, state) < 0) {
        worker.state("Needs pickaxe to recover climbing blocks");
        return true;
      }
      if (++recoveryTicks < worker.speed.duration(MiningRules.duration(worker.activeTool(), state, level(), p, worker.station()))) return true;
    }
    var drops = Block.getDrops(state, level(), p, null, worker, worker.activeTool());
    if (level().setBlock(p, Blocks.AIR.defaultBlockState(), 3)) {
      if (state.is(net.minecraft.tags.BlockTags.LOGS)) {
        var data = WorldData.get(level());
        SourceReserves.get(level()).setPlacedLog(p.asLong(), false);
        SourceReserves.get(level()).setPlacedPlant(p.asLong(), false);
        data.setDirty();
      }
      for (ItemStack drop : drops) {
        ItemStack rest = Inventories.insert(worker.cargo, drop, false);
        if (!rest.isEmpty()) Block.popResource(level(), p, rest);
      }
      level().levelEvent(2001, p, Block.getId(state));
      if (worker.job() == WorkerJob.QUARRYTON) worker.wear(1);
      forget(p);
      worker.state("Recovering climbing blocks");
    }
    return true;
  }

  private void forget(BlockPos p) {
    placed.remove(p);
    recoveryTicks = 0;
    Station site = worker.station();
    if (worker.job() == WorkerJob.QUARRYTON && site != null && site.mine != null) {
      site.mine.supports.remove(p.asLong());
      site.changed();
    }
  }

  public CompoundTag save() {
    CompoundTag n = new CompoundTag();
    if (constructionId != null) n.putUUID("Construction", constructionId);
    if (base != null) n.putLong("Base", base.asLong());
    if (target != null) n.putLong("Target", target.asLong());
    n.putInt("Required", required);
    n.putBoolean("Cleaning", cleaning);
    ListTag blocks = new ListTag();
    placed.forEach(
        (p, s) -> {
          CompoundTag b = new CompoundTag();
          b.putLong("Pos", p.asLong());
          b.put("State", NbtUtils.writeBlockState(s));
          blocks.add(b);
        });
    n.put("Blocks", blocks);
    return n;
  }

  public void load(CompoundTag n) {
    constructionId = n.hasUUID("Construction") ? n.getUUID("Construction") : null;
    base = n.contains("Base") ? BlockPos.of(n.getLong("Base")) : null;
    target = n.contains("Target") ? BlockPos.of(n.getLong("Target")) : null;
    required = n.getInt("Required");
    cleaning = n.getBoolean("Cleaning");
    placed.clear();
    for (Tag tag : n.getList("Blocks", Tag.TAG_COMPOUND)) {
      CompoundTag b = (CompoundTag) tag;
      placed.put(
          BlockPos.of(b.getLong("Pos")),
          NbtUtils.readBlockState(
              worker.level().holderLookup(net.minecraft.core.registries.Registries.BLOCK),
              b.getCompound("State")));
    }
    if (target == null) cleaning = true;
  }
}
