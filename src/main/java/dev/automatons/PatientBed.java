package dev.automatons;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.phys.Vec3;

/** Called from idle branches after normal work discovery. Reservations are loaded-world leases. */
@net.minecraftforge.fml.common.Mod.EventBusSubscriber(modid = "automatons")
public final class PatientBed {
  private final Lumberton w;
  private final MedicalClaim claim;
  private Station site;
  private BlockPos head;
  private Vec3 progress;
  private long nextSearch, movedAt, nextHeal;
  private final Map<BlockPos, Long> rejected = new HashMap<>();
  boolean offered;

  PatientBed(Lumberton w) {
    this.w = w;
    claim = new MedicalClaim(w);
  }

  boolean active() {
    return head != null;
  }

  boolean lying() {
    return head != null && w.getPose() == Pose.SLEEPING;
  }

  boolean occupies(BlockPos pos) {
    return pos.equals(head) && lying();
  }

  void release() {
    if (head != null && w.getPose() == Pose.SLEEPING) w.setPose(Pose.STANDING);
    claim.release();
    head = null;
    site = null;
    progress = null;
    nextHeal = 0;
  }

  // Keep the two authored white beds out of vanilla villagers' HOME POIs, including after repair.
  static void housing(ServerLevel level, BuildingProject project, boolean medical) {
    if (project.purpose != WorksitePurpose.INFIRMARY) return;
    var template = project.template(level);
    var poi = level.getPoiManager();
    for (var entry : template.worksite().getAsJsonArray("patient_beds")) {
      var pos = template.logicalWorld(project.anchor, project.front, BuildingTemplate.point(entry));
      if (!level.hasChunkAt(pos)) continue;
      var type =
          net.minecraft.world.entity.ai.village.poi.PoiTypes.forState(level.getBlockState(pos));
      if (type.isEmpty() || !type.get().is(net.minecraft.world.entity.ai.village.poi.PoiTypes.HOME))
        continue;
      if (medical
          && poi.getType(pos)
              .filter(t -> t.is(net.minecraft.world.entity.ai.village.poi.PoiTypes.HOME))
              .isPresent()) poi.remove(pos);
      if (!medical && poi.getType(pos).isEmpty()) poi.add(pos, type.get());
    }
  }

  @net.minecraftforge.eventbus.api.SubscribeEvent
  public static void useBed(
      net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
    if (!(event.getLevel() instanceof ServerLevel level)) return;
    var pos = event.getPos();
    var state = level.getBlockState(pos);
    if (!(state.getBlock() instanceof BedBlock)) return;
    var head =
        state.getValue(BedBlock.PART) == BedPart.HEAD
            ? pos
            : pos.relative(state.getValue(BedBlock.FACING));
    for (var project : WorldData.get(level).buildings.values()) {
      if (project.purpose != WorksitePurpose.INFIRMARY
          || !project.ready
          || !project.bounds(level).contains(Vec3.atCenterOf(head))) continue;
      var template = project.template(level);
      for (var cell : template.worksite().getAsJsonArray("patient_beds")) {
        if (template
            .logicalWorld(project.anchor, project.front, BuildingTemplate.point(cell))
            .equals(head)) {
          event.setUseBlock(net.minecraftforge.eventbus.api.Event.Result.DENY);
          return;
        }
      }
    }
  }

  static boolean valid(ServerLevel l, BlockPos pos) {
    if (!l.hasChunkAt(pos)) return false;
    var s = l.getBlockState(pos);
    if (!(s.getBlock() instanceof BedBlock)
        || s.getValue(BedBlock.PART) != BedPart.HEAD
        || s.getValue(BedBlock.OCCUPIED)) return false;
    var foot = pos.relative(s.getValue(BedBlock.FACING).getOpposite());
    return l.hasChunkAt(foot)
        && l.getBlockState(foot).equals(s.setValue(BedBlock.PART, BedPart.FOOT));
  }

  boolean idle() {
    if (!(w.level() instanceof ServerLevel l)
        || w.getHealth() >= w.getMaxHealth()
        || w.isPassenger()
        || w.operating() <= 0
        || w.packing
        || w.threats.escaping
        || Threats.nightOrStorm(l)) {
      release();
      return false;
    }
    long now = l.getGameTime();
    if (head != null && (!Infirmary.member(w, site) || !valid(l, head) || !claim.take(head)))
      release();
    if (head == null) {
      if (now < nextSearch) return false;
      nextSearch = now + 40;
      rejected.values().removeIf(t -> t <= now);
      double closest = Double.MAX_VALUE;
      for (var p : WorldData.get(l).buildings.values()) {
        if (p.purpose != WorksitePurpose.INFIRMARY
            || !l.hasChunkAt(p.anchor)
            || !(l.getBlockEntity(p.anchor) instanceof Station s)
            || !Infirmary.member(w, s)) continue;
        for (var bed : Infirmary.fixtures(s, "patient_beds")) {
          double distance = bed.distToCenterSqr(w.position());
          if (distance < closest
              && !rejected.containsKey(bed)
              && valid(l, bed)
              && claim.available(bed)
              && WorkerMovement.standingPoint(w, bed.above()) != null) {
            closest = distance;
            site = s;
            head = bed;
          }
        }
      }
      if (head == null || !claim.take(head)) {
        release();
        return false;
      }
    }
    offered = true;
    var point = WorkerMovement.standingPoint(w, head.above());
    if (point == null || !lying() && progress != null && now - movedAt > 140) {
      rejected.put(head, now + 200);
      release();
      return false;
    }
    if (w.position().distanceToSqr(point) > .49) {
      if (lying()) {
        release();
        return false;
      }
      if (progress == null || progress.distanceToSqr(w.position()) > .25) {
        progress = w.position();
        movedAt = now;
      }
      WorkerMovement.walk(w, head.above(), "Walking to patient bed");
      return true;
    }
    w.getNavigation().stop();
    ((WorkerMoveControl) w.getMoveControl()).stop();
    w.setYRot(l.getBlockState(head).getValue(BedBlock.FACING).toYRot());
    w.setPose(Pose.SLEEPING);
    w.state("Resting in Infirmary");
    if (nextHeal == 0) nextHeal = now + 100;
    if (now >= nextHeal) {
      w.heal(1);
      nextHeal = now + 100;
    }
    if (w.getHealth() >= w.getMaxHealth()) release();
    return true;
  }
}
