package dev.automatons;

import java.util.List;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;

/** Current worker modules are separate from the saved, retired tiered upgrade items. */
public final class WorkerModuleItem extends Item {
  public enum Kind { SPEED, INVENTORY, HEALTH, CHARGE }
  public final Kind kind;

  public WorkerModuleItem(Kind kind) {
    super(new Item.Properties().stacksTo(1));
    this.kind = kind;
  }

  @Override
  public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
    lines.add(Component.literal(switch (kind) {
      case SPEED -> "1.5× walking and work speed at speed setting 1";
      case INVENTORY -> "+" + WorkerModules.CARGO_BONUS + " cargo slots";
      case HEALTH -> "+" + WorkerModules.HEALTH_BONUS + " maximum health";
      case CHARGE -> "+" + WorkerModules.CHARGE_BONUS / 1000 + " maximum charge";
    }));
  }
}
