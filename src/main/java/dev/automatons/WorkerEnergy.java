package dev.automatons;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;

/** Milli-Lumina accounting, driven only by ticks of the loaded entity. */
public final class WorkerEnergy {
  public static final int CAPACITY = 400_000, SERVICE_CAPACITY = 800_000, LOW = 4_000;
  private final Lumberton worker;
  private int elapsed, drinkTicks, retry;

  public WorkerEnergy(Lumberton worker) {
    this.worker = worker;
  }

  public CompoundTag save() {
    var n = new CompoundTag();
    LuminaUnits.stamp(n);
    n.putInt("Operating", worker.operating());
    n.putInt("Service", worker.serviceReserve());
    n.putInt("Elapsed", elapsed);
    n.putInt("DrinkTicks", drinkTicks);
    return n;
  }

  public void load(CompoundTag n) {
    LuminaUnits.migrate(n, "Operating", "Service");
    worker.operating(n.contains("Operating") ? n.getInt("Operating") : CAPACITY);
    worker.serviceReserve(n.getInt("Service"));
    elapsed = Math.floorMod(n.getInt("Elapsed"), 1200);
    drinkTicks = Math.max(0, Math.min(31, n.getInt("DrinkTicks")));
    retry = 0;
  }

  public static boolean fullBottle(ItemStack stack) {
    return stack.is(Luminall.BOTTLE.get())
        && LuminallBottle.amount(stack) == 250
        && LuminallBottle.volume(stack) == 250;
  }

  public boolean feed(Player player, InteractionHand hand) {
    if (!worker.owns(player)
        || worker.operating() >= worker.chargeCapacity()
        || !fullBottle(player.getItemInHand(hand))) return false;
    if (!worker.level().isClientSide) {
      player.setItemInHand(hand, new ItemStack(Items.GLASS_BOTTLE));
      worker.operating(worker.operating() + 250_000);
      if (player instanceof net.minecraft.server.level.ServerPlayer server
          && player.getUUID().equals(worker.owner)) TownAdvancements.award(server, "recharge");
      worker.state("Recharged");
    }
    return true;
  }

  static int bottleSlot(Lumberton worker) {
    for (int i = 0; i < worker.cargo.getSlots(); i++)
      if (fullBottle(worker.cargo.getStackInSlot(i))) return i;
    return -1;
  }

  /** Replace the consumed bottle in its own slot, even when the cargo hold is full. */
  static boolean rescue(Lumberton target, Lumberton carrier, int slot) {
    if (target.operating() != 0 || slot < 0
        || !fullBottle(carrier.cargo.getStackInSlot(slot))) return false;
    carrier.cargo.setStackInSlot(slot, new ItemStack(Items.GLASS_BOTTLE));
    target.operating(target.operating() + 250_000);
    target.shutdown.wake();
    target.state("Recharged");
    TownAdvancements.award(target, "recharge");
    return true;
  }

  public boolean drink(boolean service) {
    if (service && worker.job() != WorkerJob.LUMINARITON) return false;
    for (int i = 0; i < worker.cargo.getSlots(); i++) {
      if (!fullBottle(worker.cargo.getStackInSlot(i))) continue;
      if (++drinkTicks < 32) {
        worker.showActionItem(Luminall.BOTTLE.get());
        worker.state(service ? "Filling service reserve" : "Drinking Luminall");
        return true;
      }
      worker.cargo.setStackInSlot(i, new ItemStack(Items.GLASS_BOTTLE));
      if (service) worker.serviceReserve(worker.serviceReserve() + 250_000);
      else {
        int before = worker.operating();
        worker.operating(before + 250_000);
        if (worker.operating() > before) TownAdvancements.award(worker, "recharge");
      }
      drinkTicks = 0;
      worker.showActionItem(Items.AIR);
      return true;
    }
    drinkTicks = 0;
    return false;
  }

  public void passiveTick() {
    if (Housing.recharge(worker)) return;
    if (++elapsed >= 1200) {
      elapsed = 0;
      worker.operating(worker.operating() - 2000);
    }
  }

  /**
   * Returns true while work must remain suspended. Passive accounting is separate from decisions.
   */
  public boolean tick() {
    if (worker.operating() > LOW) return false;
    if (Housing.residence(worker) != null && worker.threats.tick()) return true;
    worker.clearChop();
    worker.hunting.release();
    worker.ranching.release();
    worker.fishing.release();
    worker.building.release();
    worker.farming.release();
    worker.mining.releaseWork();
    if (worker.getVehicle() instanceof Machine machine) {
      machine.halt("Operator needs Luminall");
      Vec3 exit = machine.getDismountLocationForPassenger(worker);
      worker.stopRiding();
      worker.setPos(exit);
    }
    if (worker.operating() == 0) {
      worker.getNavigation().stop();
      worker.setDeltaMovement(Vec3.ZERO);
      worker.state("Waiting for a Runnerton");
      return true;
    }
    if (worker.threats.tick()) {
      if (worker.threats.stayingInside()) drink(false);
      return true;
    }
    if (worker.mining.returnToSurface()) return true;
    if (worker.isGuard() && drink(false)) return true;
    Station site = worker.isGuard() ? worker.guarding.rechargePoint() : worker.station();
    if (site == null && !worker.isGuard()
        && worker.home != null
        && worker.level().hasChunkAt(worker.home)
        && worker.level().getBlockEntity(worker.home) instanceof Station home
        && java.util.Objects.equals(home.owner, worker.owner)) site = home;
    if (site == null) {
      worker.getNavigation().stop();
      worker.state("Low charge — supply point unavailable");
      return true;
    }
    for (int slot = 0; slot < worker.cargo.getSlots(); slot++) {
      if (!fullBottle(worker.cargo.getStackInSlot(slot))) continue;
      if (worker.travelTo(site.getBlockPos(), "Returning for recharge", "Recharging"))
        drink(false);
      return true;
    }
    if (retry > worker.tickCount) {
      worker.state("Low charge — waiting for Luminall");
      return true;
    }
    for (var pos : WorkSupplies.supplyChests(worker, site)) {
      if (worker.job() == WorkerJob.RUNNERTON
          && !Storage.logisticsChest((ServerLevel) worker.level(), site, pos)) continue;
      var stock = Storage.handler((ServerLevel) worker.level(), pos, site);
      if (stock == null || (site.flags(pos) & 2) == 0) continue;
      for (int slot = 0; slot < stock.getSlots(); slot++) {
        if (!fullBottle(stock.getStackInSlot(slot))
            || !Storage.accepts(worker.cargo, stock.getStackInSlot(slot))) continue;
        if (!worker.canReach(pos)) continue;
        if (worker.travelTo(pos, "Returning for Luminall", "Collecting Luminall"))
          BuildingProject.move(stock, slot, worker.cargo, 1);
        return true;
      }
    }
    if (worker.job() == WorkerJob.RUNNERTON) {
      // If its own reserve is empty, a courier may fetch a replacement only from the Wizard.
      var level = (ServerLevel) worker.level();
      var network = LogisticsNetwork.get(worker);
      network.refresh(level);
      for (var report : network.reports.values()) {
        if (!report.loaded || !report.supply) continue;
        for (ItemStack item : report.contents) {
          if (!fullBottle(item)
              || network.availableForCrafting(level, report, item) <= 0
              || !Storage.accepts(worker.cargo, item)) continue;
          var pos = network.position(level, report.endpoint);
          if (pos == null || !worker.canReach(pos)) continue;
          if (worker.travelTo(pos, "Returning to Wizard for Luminall", "Collecting Luminall")) {
            var stock = network.handler(level, report.endpoint, item);
            if (stock == null) continue;
            for (int slot = 0; slot < stock.getSlots(); slot++)
              if (fullBottle(stock.getStackInSlot(slot))) {
                BuildingProject.move(stock, slot, worker.cargo, 1);
                network.changed(level);
                break;
              }
          }
          return true;
        }
      }
      retry = worker.tickCount + 40;
      worker.state("Low charge — waiting for Wizard Luminall");
      return true;
    }
    if (worker.travelTo(site.getBlockPos(), "Returning for recharge", "Waiting for Luminall"))
      retry = worker.tickCount + 40;
    return true;
  }
}
