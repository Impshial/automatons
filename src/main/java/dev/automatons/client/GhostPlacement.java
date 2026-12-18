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
  static HouseDesign houseDesign = HouseDesign.OAK_GABLE;
  static BridgePlan bridge;
  private static BlockPos endpoint;
  private static int bridgeWidth=3;
  private static boolean bridgeWood=true;
  private static net.minecraft.nbt.ListTag bridgeBill=new net.minecraft.nbt.ListTag();
  static String reason = "", dimension = "";
  static boolean frozen;
  private static boolean chooseNetwork;
  private static net.minecraft.nbt.ListTag networks = new net.minecraft.nbt.ListTag();
  private static boolean pending, released, suppressOpening;
  private static int revision, ticks;
  private static int sessionSlot = -1, placedSlot = -1;
  private static long sequence, movedAt;
  private static BlockPos sentAnchor;
  private static Direction sentFront;
  private static final LinkedHashSet<UUID> dismissed = new LinkedHashSet<>();

  public static boolean active() {
    return token != null;
  }

  static boolean showFootprints() {
    var player = Minecraft.getInstance().player;
    if (player == null || !player.isAlive() || player.isSpectator()) return false;
    int slot = player.getInventory().selected;
    var held = player.getMainHandItem();
    return slot != placedSlot && (held.is(Automatons.TOTEM.get().asItem())
        || slot == sessionSlot && active() && held.isEmpty());
  }

  public static void receive(CompoundTag n) {
    var mc = Minecraft.getInstance();
    if (!n.hasUUID("Token")) return;
    UUID incoming = n.getUUID("Token");
    if (dismissed.contains(incoming)) return;
    if (n.getBoolean("Ended")) {
      if (incoming.equals(token)) {
        placedSlot = n.contains("PlacedSlot") ? n.getInt("PlacedSlot") : -1;
        clear();
      }
      return;
    }
    boolean fresh = !incoming.equals(token);
    if (!fresh && n.getInt("Revision") < revision) return;
    if (fresh) {
      clear();
      token = incoming;
      sessionSlot = n.contains("HotbarSlot") ? n.getInt("HotbarSlot") : -1;
      placedSlot = -1;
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
      if(n.contains("Bridge")) {
        bridge=BridgePlan.load(n.getCompound("Bridge"));endpoint=bridge.end;
        bridgeWidth=bridge.width;bridgeWood=bridge.wood;bridgeBill=n.getList("BridgeBill",10);
        template=bridge.template();front=bridge.direction;
      }
    }
    frozen = n.getBoolean("Frozen");
    dimension = n.getString("Dimension");
    WorksitePurpose selected = WorksitePurpose.of(n.getInt("Purpose"));
    HouseDesign design = HouseDesign.of(n.getInt("HouseDesign"));
    if (selected != purpose || fresh || selected == WorksitePurpose.HOUSE && design != houseDesign) {
      purpose = selected;
      houseDesign = design;
      template =
          selected == WorksitePurpose.BRIDGE&&bridge!=null?bridge.template():selected == WorksitePurpose.UNCONFIGURED || mc.level == null
              ? null
              : BuildingTemplate.load(mc.level, selected == WorksitePurpose.HOUSE ? design.blueprint : selected.blueprint);
    }
    if (changedStage || n.getLong("Sequence") >= sequence) pending = false;
    if (purpose == WorksitePurpose.UNCONFIGURED) {
      if (!(mc.screen instanceof Selector) || changedStage) mc.setScreen(new Selector());
    } else if (mc.screen instanceof Selector||mc.screen instanceof BridgeOptions) {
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
            token, ++sequence, revision, operation, selected,
            purpose==WorksitePurpose.BRIDGE&&operation==TotemPlacement.MOVE&&endpoint!=null?endpoint:anchor,
            front, reposition,bridgeWidth,bridgeWood));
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
    sessionSlot = -1;
    template = null;
    bridge=null;endpoint=null;bridgeBill=new net.minecraft.nbt.ListTag();
    purpose = WorksitePurpose.UNCONFIGURED;
    frozen = pending = released = false;
    sentAnchor = null;
    sentFront = null;
    var mc = Minecraft.getInstance();
    if (mc.screen instanceof Selector || mc.screen instanceof BridgeOptions || mc.screen instanceof HouseOptions) {
      suppressOpening = true;
      mc.setScreen(null);
      suppressOpening = false;
    }
    mc.options.keyUse.setDown(false);
  }

  private static void move() {
    if (frozen || purpose == WorksitePurpose.UNCONFIGURED) return;
    send(TotemPlacement.MOVE, 0, false);
    sentAnchor = purpose==WorksitePurpose.BRIDGE?endpoint:anchor;
    sentFront = front;
    reason = "Checking placement…";
  }

  @SubscribeEvent
  public static void tick(TickEvent.ClientTickEvent e) {
    if (e.phase != TickEvent.Phase.END) return;
    var mc = Minecraft.getInstance();
    if (mc.player == null || mc.player.getInventory().selected != placedSlot
        || !mc.player.getMainHandItem().is(Automatons.TOTEM.get().asItem())) placedSlot = -1;
    if (!active()) return;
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
                  eye.add(mc.player.getLookAngle().scale(purpose==WorksitePurpose.BRIDGE?BridgePlan.MAX_SPAN:TotemPlacement.AIM_RANGE)),
                  ClipContext.Block.OUTLINE,
                  purpose==WorksitePurpose.BRIDGE?ClipContext.Fluid.ANY:ClipContext.Fluid.NONE,
                  mc.player));
      if (hit.getType() == HitResult.Type.BLOCK) {
        BlockPos target = hit.getBlockPos();
        if(purpose==WorksitePurpose.BRIDGE) {
          var aim=target.above();
          if(!mc.level.getFluidState(target).isEmpty())aim=aim.atY(anchor.getY());
          var next=BridgePlan.create(anchor,aim,bridgeWidth,bridgeWood);
          if(bridge==null||!next.end.equals(bridge.end)||next.direction!=bridge.direction) {
            bridge=next;endpoint=next.end;template=bridge.template();front=bridge.direction;
          }
        } else anchor =
            (mc.level.getBlockState(target).canBeReplaced()
                    ? target
                    : target.relative(hit.getDirection()))
                .above(template == null ? 0 : template.placementLift());
      }
      var candidate=purpose==WorksitePurpose.BRIDGE?endpoint:anchor;
      if (++ticks % 3 == 0 && candidate!=null&&(!candidate.equals(sentAnchor) || front != sentFront)) move();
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
    else if (player == null || purpose!=WorksitePurpose.BRIDGE&&!TotemPlacement.hitsAnchor(player, anchor, purpose)) return;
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
    if (!active() || Minecraft.getInstance().screen != null || pending) return;
    if (purpose == WorksitePurpose.HOUSE && e.getKey() == GLFW.GLFW_KEY_B && e.getAction() == GLFW.GLFW_PRESS) {
      Minecraft.getInstance().setScreen(new HouseOptions());
      return;
    }
    if (frozen) return;
    if(purpose==WorksitePurpose.BRIDGE) {
      if(e.getKey()==GLFW.GLFW_KEY_B&&e.getAction()==GLFW.GLFW_PRESS)Minecraft.getInstance().setScreen(new BridgeOptions());
      return;
    }
    if (e.getKey() == GLFW.GLFW_KEY_R
        && e.getAction() == GLFW.GLFW_PRESS
        && purpose != WorksitePurpose.UNCONFIGURED) {
      front = front.getClockWise();
      move();
    }
  }

  @SubscribeEvent(priority = EventPriority.HIGHEST)
  public static void opening(ScreenEvent.Opening e) {
    if (!active() || suppressOpening || e.getNewScreen() instanceof Selector
        || e.getNewScreen() instanceof BridgeOptions || e.getNewScreen() instanceof HouseOptions) return;
    if (e.getNewScreen() instanceof PauseScreen) {
      e.setCanceled(true);
      cancel();
    } else if (e.getNewScreen() != null) cancel();
  }

  @SubscribeEvent
  public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
    placedSlot = -1;
    clear();
  }

  @SubscribeEvent
  public static void hud(RenderGuiEvent.Post e) {
    var mc = Minecraft.getInstance();
    if (!active() || template == null || mc.screen != null) return;
    GuiGraphics g = e.getGuiGraphics();
    String controls =
        purpose==WorksitePurpose.BRIDGE?(frozen?"Right-click: Confirm · Shift + Right-click: Reposition · Esc: Cancel":"Aim at the end landing · Right-click: Freeze · B: Bridge options · Esc: Cancel"):frozen
            ? "Right-click Totem: Confirm · Shift + Right-click Totem: Reposition · Esc: Cancel"
            : "R: Rotate · Right-click: Freeze · Esc: Cancel";
    if (purpose == WorksitePurpose.PEDESTAL_HALL) controls = controls.replace("Totem", "Pedestal");
    if (purpose == WorksitePurpose.HOUSE) controls += " · B: House designs";
    int width = Math.min(mc.getWindow().getGuiScaledWidth() - 16, 400);
    var lines = mc.font.split(Component.literal(controls), width - 16);
    int x = (mc.getWindow().getGuiScaledWidth() - width) / 2;
    int height = 40 + lines.size() * 10+(bridge==null?0:14+bridgeBill.size()*10);
    int top = Math.max(8, mc.getWindow().getGuiScaledHeight() - height - 65);
    VanillaGui.panel(g, x, top, width, height);
    g.drawString(
        mc.font,
        (purpose == WorksitePurpose.HOUSE ? houseDesign.selection() : purpose.label)
            + " · " + anchor.toShortString() + " · " + front.getName(),
        x + 8,
        top + 7,
        0x303030,
        false);
    String status =
        pending
            ? "Waiting for server…"
            : reason.isEmpty()
                ? frozen ? (bridge==null?"Frozen — inspect, then click the Totem":"Frozen — inspect, then right-click to confirm") : "Placement available"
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
    if(bridge!=null) {
      g.drawString(mc.font,"Clear width: "+bridge.width+" · Total: "+(bridge.width+2)+" · Span: "+(bridge.length+1),x+8,y+2,0x303030,false);y+=14;
      for(var tag:bridgeBill) {var row=(CompoundTag)tag;
        var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(new net.minecraft.resources.ResourceLocation(dev.luminancy.FuelPieceItem.canonical(row.getString("Item"))));
        g.drawString(mc.font,row.getInt("Count")+" × "+item.getDescription().getString(),x+8,y,0x303030,false);y+=10;
      }
    }
  }

  static final class Selector extends Screen {
    private int scroll;
    private BuildingChooser layout() { return new BuildingChooser(WorksitePurpose.BUILD_CHOICES.size()-2,scroll); }
    private int rows() { return chooseNetwork ? Math.max(1, networks.size()) : Math.min(BuildingChooser.VISIBLE_ROWS,layout().finalRow()+1); }
    @Override public boolean mouseScrolled(double x,double y,double delta) {
      if (chooseNetwork || layout().maxScroll()==0) return super.mouseScrolled(x,y,delta);
      scroll=Math.max(0,Math.min(layout().maxScroll(),scroll-(int)Math.signum(delta)));
      rebuildWidgets();
      return true;
    }
    private int rowHeight() { return Math.min(24, (height - 70) / rows()); }
    private int panelHeight() { return 64 + rows() * rowHeight(); }
    Selector() {
      super(Component.literal(chooseNetwork ? "Choose Automaton Pedestal" : "Choose a building"));
    }

    @Override
    protected void init() {
      int w = Math.min(390, width - 24), x = (width - w) / 2, y = (height - panelHeight()) / 2;
      int rowHeight = rowHeight();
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
                  .bounds(x + 8, y + 34 + i * rowHeight, w - 16, Math.min(rowHeight, 20))
                  .build());
        }
      } else
        for (int i = 0; i < WorksitePurpose.BUILD_CHOICES.size(); i++) {
          var cell = layout().visible(i);
          if (cell == null) continue;
          int column = cell.column(), row = cell.row();
          int colWidth = (w-8)/BuildingChooser.COLUMNS;
          WorksitePurpose option = WorksitePurpose.BUILD_CHOICES.get(i);
          addRenderableWidget(
              Button.builder(
                      Component.literal(ProfessionScreen.chooserLabel(option,font,colWidth-22)),
                      button -> {
                        if (pending) return;
                        if(option==WorksitePurpose.BRIDGE){Minecraft.getInstance().setScreen(new BridgeOptions());return;}
                        pending = true;
                        send(TotemPlacement.SELECT, option.ordinal(), false);
                        children()
                            .forEach(
                                child -> {
                                  if (child instanceof Button b) b.active = false;
                                });
                      })
                  .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.literal(option.label)))
                  .bounds(x+24+column*colWidth,y+34+row*rowHeight,colWidth-22,Math.min(rowHeight,20))
                  .build());
        }
      addRenderableWidget(
          Button.builder(Component.literal("Cancel"), button -> cancel())
              .bounds(
                  x + w - 108,
                  y + 38 + rowHeight * rows(),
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
      int w = Math.min(390, width - 24), x = (width - w) / 2, y = (height - panelHeight()) / 2;
      VanillaGui.panel(g, x, y, w, panelHeight());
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
      if (!chooseNetwork) for (int i=0;i<WorksitePurpose.BUILD_CHOICES.size();i++) {
        var cell=layout().visible(i);
        if (cell!=null) g.renderItem(ProfessionScreen.icon(WorksitePurpose.BUILD_CHOICES.get(i)),
            x+7+(cell.column())*((w-8)/3),y+35+(cell.row())*rowHeight());
      }
      super.render(g, mouseX, mouseY, partialTick);
    }
  }

  static final class HouseOptions extends Screen {
    HouseOptions() { super(Component.literal("House design")); }
    @Override public boolean isPauseScreen() { return false; }
    private void cycle(int step) {
      if (pending) return;
      pending = true;
      send(TotemPlacement.CYCLE_HOUSE, step, false);
    }
    @Override protected void init() {
      int x = width / 2, y = height - 64;
      addRenderableWidget(Button.builder(Component.literal("<"), b -> cycle(-1)).bounds(x-125,y,24,20).build());
      addRenderableWidget(Button.builder(Component.literal(">"), b -> cycle(1)).bounds(x+101,y,24,20).build());
      addRenderableWidget(Button.builder(Component.literal("Done"), b -> onClose()).bounds(x-40,y+23,80,20).build());
    }
    @Override public boolean mouseScrolled(double x, double y, double delta) {
      if (Math.abs(x - width / 2.0) > 125 || y < height-64 || y >= height-44 || delta == 0)
        return super.mouseScrolled(x, y, delta);
      cycle(delta > 0 ? -1 : 1);
      return true;
    }
    @Override public void render(GuiGraphics g, int x, int y, float partial) {
      VanillaGui.panel(g, width/2-132, height-70, 264, 54);
      String label = houseDesign.selection();
      g.drawString(font, label, (width - font.width(label)) / 2, height - 58, 0x303030, false);
      super.render(g, x, y, partial);
    }
  }

  static final class BridgeOptions extends Screen {
    BridgeOptions(){super(Component.literal("Bridge"));}
    @Override protected void init() {
      int x=width/2-120,y=height/2-65;
      addRenderableWidget(Button.builder(Component.literal(bridgeWood?"Material: Wood":"Material: Cobblestone"),b->{bridgeWood=!bridgeWood;b.setMessage(Component.literal(bridgeWood?"Material: Wood":"Material: Cobblestone"));}).bounds(x,y+30,240,20).build());
      addRenderableWidget(Button.builder(Component.literal("Clear width: "+bridgeWidth),b->{bridgeWidth=bridgeWidth==5?3:bridgeWidth+1;b.setMessage(Component.literal("Clear width: "+bridgeWidth));}).bounds(x,y+55,240,20).build());
      addRenderableWidget(Button.builder(Component.literal("Place"),b->{if(pending)return;pending=true;send(purpose==WorksitePurpose.BRIDGE?TotemPlacement.BRIDGE_OPTIONS:TotemPlacement.SELECT,WorksitePurpose.BRIDGE.ordinal(),false);}).bounds(x,y+85,115,20).build());
      addRenderableWidget(Button.builder(Component.literal("Cancel"),b->cancel()).bounds(x+125,y+85,115,20).build());
    }
    @Override public boolean isPauseScreen(){return false;}
    @Override public void onClose(){cancel();}
    @Override public void render(GuiGraphics g,int mx,int my,float tick){renderBackground(g);VanillaGui.panel(g,width/2-130,height/2-75,260,130);g.drawString(font,title,width/2-120,height/2-65,0x303030,false);super.render(g,mx,my,tick);}
  }
}
