package dev.automatons;

import java.util.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;

/** A menu-bound atomic cosmetic commit; the two editors have disjoint field permissions. */
public final class AppearanceActions {
  public record Save(int menu, UUID token, CompoundTag appearance, CompoundTag outfits) {}

  public static void register() {
    Network.CHANNEL.registerMessage(
        9,
        Save.class,
        (m, b) -> {
          b.writeVarInt(m.menu);
          b.writeUUID(m.token);
          b.writeNbt(m.appearance);
          b.writeNbt(m.outfits);
        },
        b -> new Save(b.readVarInt(), b.readUUID(), b.readNbt(), b.readNbt()),
        (m, s) -> {
          var c = s.get();
          c.enqueueWork(() -> handle(c.getSender(), m));
          c.setPacketHandled(true);
        },
        Optional.of(NetworkDirection.PLAY_TO_SERVER));
  }

  public static boolean handle(ServerPlayer p, Save m) {
    if (p == null
        || !(p.containerMenu instanceof WorkMenu menu)
        || menu.containerId != m.menu
        || !Objects.equals(menu.designSession, m.token)
        || !menu.designValid()
        || m.appearance == null
        || m.outfits == null) return false;
    try {
      if (menu.worker == null) {
        menu.station.pendingAppearance.commit(
            m.appearance.equals(menu.station.pendingAppearance.original())
                ? menu.station.pendingAppearance.original()
                : WorkerAppearance.editBody(
                    menu.station.pendingAppearance.appearance(), m.appearance));
        menu.station.changed();
      } else {
        var w = menu.worker;
        var appearance = WorkerAppearance.editAccessories(w.appearance(), m.appearance);
        var wardrobe = WorkerAppearance.editWardrobe(w.outfits.save(), m.outfits, w.job());
        w.appearance(appearance);
        w.outfits.load(wardrobe);
        w.refreshOutfit();
        WorkerIdentity.update(w, "Deployed");
      }
      menu.endDesign();
      menu.broadcastChanges();
      Network.snapshot(p, menu.containerId, menu.describe());
      return true;
    } catch (IllegalArgumentException invalid) {
      menu.feedback = invalid.getMessage();
      Network.snapshot(p, menu.containerId, menu.describe());
      return false;
    }
  }
}
