package dev.automatons.client;

import dev.automatons.*;
import java.util.LinkedHashSet;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.*;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.*;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

/** Integer-positioned client view of a server-owned Totem escrow session. */
@Mod.EventBusSubscriber(modid = Automatons.ID, value = Dist.CLIENT)
public final class GhostPlacement {
  static UUID token;
  static BlockPos anchor;
  static Direction front;
  static WorksitePurpose purpose = WorksitePurpose.UNCONFIGURED;
  static BuildingTemplate template;
  static String reason = "", dimension = "";
  static boolean frozen;
  private static boolean chooseNetwork;
  private static net.minecraft.nbt.ListTag networks = new net.minecraft.nbt.ListTag();
  private static boolean pending, released, suppressOpening;
  private static int revision, ticks;
  private static long sequence, movedAt;
  private static BlockPos sentAnchor;
  private static Direction sentFront;
  private static final LinkedHashSet<UUID> dismissed = new LinkedHashSet<>();

  public static boolean active() {
    return token != null;
  }

  public static void receive(CompoundTag n) {
    var mc = Minecraft.getInstance();
    if (!n.hasUUID("Token")) return;
    UUID incoming = n.getUUID("Token");
    if (dismissed.contains(incoming)) return;
    if (n.getBoolean("Ended")) {
      if (incoming.equals(token)) clear();
      return;
    }
    boolean fresh = !incoming.equals(token);
    if (!fresh && n.getInt("Revision") < revision) return;
    if (fresh) {
      clear();
      token = incoming;
      sequence = 0;
      movedAt = 0;
    }
    boolean changedStage = fresh || n.getInt("Revision") != revision;
    chooseNetwork = n.getBoolean("ChooseNetwork");
    networks = n.getList("Networks", 10);
    revision = n.getInt("Revision");
    if (changedStage || n.getLong("Sequence") >= movedAt) {
      anchor = BlockPos.of(n.getLong("Anchor"));
      front = Direction.from3DDataValue(n.getInt("Front"));
      reason = n.getString("Reason");
    }
    frozen = n.getBoolean("Frozen");
    dimension = n.getString("Dimension");
    WorksitePurpose selected = WorksitePurpose.of(n.getInt("Purpose"));
    if (selected != purpose || fresh) {
      purpose = selected;
      template =
          selected == WorksitePurpose.UNCONFIGURED || mc.level == null
              ? null
              : BuildingTemplate.load(mc.level, selected.blueprint);
    }
    if (changedStage || n.getLong("Sequence") >= sequence) pending = false;
    if (purpose == WorksitePurpose.UNCONFIGURED) {
      if (!(mc.screen instanceof Selector) || changedStage) mc.setScreen(new Selector());
    } else if (mc.screen instanceof Selector) {
      suppressOpening = true;
      mc.setScreen(null);
      suppressOpening = false;
      released = false;
      sentAnchor = null;
    }
  }

  private static void send(int operation, int selected, boolean reposition) {
    if (!active()) return;
    Network.CHANNEL.sendToServer(
        new TotemPlacement.Action(
            token, ++sequence, revision, operation, selected, anchor, front, reposition));
    if (operation == TotemPlacement.MOVE) movedAt = sequence;
  }

  public static void cancel() {
    send(TotemPlacement.CANCEL, 0, false);
    clear();
  }

  private static void clear() {
    if (token != null) {
      dismissed.add(token);
      if (dismissed.size() > 64) dismissed.remove(dismissed.iterator().next());
    }
    token = null;
    template = null;
    purpose = WorksitePurpose.UNCONFIGURED;
    frozen = pending = released = false;
    sentAnchor = null;
    sentFront = null;
    var mc = Minecraft.getInstance();
    if (mc.screen instanceof Selector) {
      suppressOpening = true;
      mc.setScreen(null);
      suppressOpening = false;
    }
    mc.options.keyUse.setDown(false);
  }

  private static void move() {
    if (frozen || purpose == WorksitePurpose.UNCONFIGURED) return;
    send(TotemPlacement.MOVE, 0, false);
    sentAnchor = anchor;
    sentFront = front;
    reason = "Checking placement…";
  }

  @SubscribeEvent
  public static void tick(TickEvent.ClientTickEvent e) {
    if (e.phase != TickEvent.Phase.END || !active()) return;
    var mc = Minecraft.getInstance();
    if (mc.level == null || mc.player == null) {
      clear();
      return;
    }
    if (!dimension.equals(mc.level.dimension().location().toString())) {
      cancel();
      return;
    }
    if (mc.screen != null || purpose == WorksitePurpose.UNCONFIGURED) return;
    mc.options.keyUse.setDown(false);
    // The selector may have opened while the initial placement click was still held.
    if (!released
        && GLFW.glfwGetMouseButton(mc.getWindow().getWindow(), GLFW.GLFW_MOUSE_BUTTON_RIGHT)
            == GLFW.GLFW_RELEASE) {
      released = true;
      send(TotemPlacement.RELEASE, 0, false);
    }
    if (!frozen && !pending) {
      Vec3 eye = mc.player.getEyePosition();
      var hit =
          mc.level.clip(
              new ClipContext(
                  eye,
                  eye.add(mc.player.getLookAngle().scale(TotemPlacement.AIM_RANGE)),
                  ClipContext.Block.OUTLINE,
                  ClipContext.Fluid.NONE,
                  mc.player));
      if (hit.getType() == HitResult.Type.BLOCK) {
        BlockPos target = hit.getBlockPos();
        anchor =
            (mc.level.getBlockState(target).canBeReplaced()
                    ? target
                    : target.relative(hit.getDirection()))
                .above(template == null ? 0 : template.placementLift());
      }
      if (++ticks % 3 == 0 && (!anchor.equals(sentAnchor) || front != sentFront)) move();
    }
  }

  @SubscribeEvent(priority = EventPriority.HIGHEST)
  public static void mouse(InputEvent.MouseButton.Pre e) {
    if (!active()
        || Minecraft.getInstance().screen != null
        || e.getButton() != GLFW.GLFW_MOUSE_BUTTON_RIGHT) return;
    e.setCanceled(true);
    if (e.getAction() == GLFW.GLFW_RELEASE) {
      released = true;
      send(TotemPlacement.RELEASE, 0, false);
      return;
    }
    if (e.getAction() != GLFW.GLFW_PRESS
        || !released
        || pending
        || purpose == WorksitePurpose.UNCONFIGURED) return;
    released = false;
    var player = Minecraft.getInstance().player;
    if (!frozen) move();
    else if (player == null || !TotemPlacement.hitsTotem(player, anchor)) return;
    pending = true;
    send(TotemPlacement.PRESS, 0, player != null && player.isShiftKeyDown());
  }

  @SubscribeEvent(priority = EventPriority.HIGHEST)
  public static void interaction(InputEvent.InteractionKeyMappingTriggered e) {
    if (!active()) return;
    e.setCanceled(true);
    e.setSwingHand(false);
  }

  @SubscribeEvent
  public static void key(InputEvent.Key e) {
    if (!active() || Minecraft.getInstance().screen != null || pending || frozen) return;
    if (e.getKey() == GLFW.GLFW_KEY_R
        && e.getAction() == GLFW.GLFW_PRESS
        && purpose != WorksitePurpose.UNCONFIGURED) {
      front = front.getClockWise();
      move();
    }
  }

  @SubscribeEvent(priority = EventPriority.HIGHEST)
  public static void opening(ScreenEvent.Opening e) {
    if (!active() || suppressOpening || e.getNewScreen() instanceof Selector) return;
    if (e.getNewScreen() instanceof PauseScreen) {
      e.setCanceled(true);
      cancel();
    } else if (e.getNewScreen() != null) cancel();
  }

  @SubscribeEvent
  public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
    clear();
  }

  @SubscribeEvent
  public static void hud(RenderGuiEvent.Post e) {
    var mc = Minecraft.getInstance();
    if (!active() || template == null || mc.screen != null) return;
    GuiGraphics g = e.getGuiGraphics();
    String controls =
        frozen
            ? "Right-click Totem: Confirm · Shift + Right-click Totem: Reposition · Esc: Cancel"
            : "R: Rotate · Right-click: Freeze · Esc: Cancel";
    int width = Math.min(mc.getWindow().getGuiScaledWidth() - 16, 400);
    var lines = mc.font.split(Component.literal(controls), width - 16);
    int x = (mc.getWindow().getGuiScaledWidth() - width) / 2;
    int height = 40 + lines.size() * 10;
    int top = Math.max(8, mc.getWindow().getGuiScaledHeight() - height - 65);
    VanillaGui.panel(g, x, top, width, height);
    g.drawString(
        mc.font,
        purpose.label + " · " + anchor.toShortString() + " · " + front.getName(),
        x + 8,
        top + 7,
        0x303030,
        false);
    String status =
        pending
            ? "Waiting for server…"
            : reason.isEmpty()
                ? frozen ? "Frozen — inspect, then click the Totem" : "Placement available"
                : reason;
    g.drawString(
        mc.font,
        mc.font.plainSubstrByWidth(status, width - 16),
        x + 8,
        top + 19,
        reason.isEmpty() ? 0x235c27 : 0x9b2424,
        false);
    int y = top + 32;
    for (var line : lines) {
      g.drawString(mc.font, line, x + 8, y, 0x303030, false);
      y += 10;
    }
  }

  static final class Selector extends Screen {
    Selector() {
      super(Component.literal(chooseNetwork ? "Choose Automaton Pedestal" : "Choose a building"));
    }

    @Override
    protected void init() {
      int w = Math.min(390, width - 24), x = (width - w) / 2, y = Math.max(12, (height - 220) / 2);
      int rowHeight = Math.min(25, (height - 76) / ((WorksitePurpose.values().length) / 2));
      if (chooseNetwork) {
        for (int i = 0; i < networks.size(); i++) {
          final int index = networks.getCompound(i).getInt("Index");
          addRenderableWidget(
              Button.builder(
                      Component.literal(networks.getCompound(i).getString("Label")),
                      b -> {
                        if (!pending) {
                          pending = true;
                          send(TotemPlacement.NETWORK, index, false);
                        }
                      })
                  .bounds(x + 8, y + 34 + i * 24, w - 16, 20)
                  .build());
        }
      } else
        for (WorksitePurpose option : WorksitePurpose.values()) {
          if (option == WorksitePurpose.UNCONFIGURED) continue;
          int i = option.ordinal() - 1;
          addRenderableWidget(
              Button.builder(
                      Component.literal(option.label),
                      button -> {
                        if (pending) return;
                        pending = true;
                        send(TotemPlacement.SELECT, option.ordinal(), false);
                        children()
                            .forEach(
                                child -> {
                                  if (child instanceof Button b) b.active = false;
                                });
                      })
                  .bounds(x + 8 + (i % 2) * (w / 2), y + 34 + (i / 2) * rowHeight, w / 2 - 16, 20)
                  .build());
        }
      addRenderableWidget(
          Button.builder(Component.literal("Cancel"), button -> cancel())
              .bounds(
                  x + w / 2 - 50,
                  y + 36 + rowHeight * (WorksitePurpose.values().length / 2),
                  100,
                  20)
              .build());
    }

    @Override
    public boolean isPauseScreen() {
      return false;
    }

    @Override
    public void onClose() {
      cancel();
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
      renderBackground(g);
      int w = Math.min(390, width - 24), x = (width - w) / 2, y = Math.max(12, (height - 220) / 2);
      int rowHeight = Math.min(25, (height - 76) / ((WorksitePurpose.values().length) / 2));
      VanillaGui.panel(g, x, y, w, 64 + rowHeight * (WorksitePurpose.values().length / 2));
      g.drawString(font, title, x + 8, y + 10, 0x303030, false);
      g.drawString(
          font,
          chooseNetwork
              ? "Select the network for this Totem"
              : "Preview and inspect before placing the Totem",
          x + 8,
          y + 22,
          0x303030,
          false);
      super.render(g, mouseX, mouseY, partialTick);
    }
  }
}
