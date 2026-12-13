package dev.automatons.client;

import dev.luminancy.Luminall;
import dev.automatons.*;
import java.util.*;
import java.util.function.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;

/** Normal inventory widgets and concise, profession-specific views share one authoritative menu. */
public final class ProfessionScreen extends FittedContainerScreen<WorkMenu> {
  private final List<Runnable> bindings = new ArrayList<>();
  private int tab, scroll, rosterPage, guardPage, purposeSeen = -1, jobSeen = -1;
  private int chooserScroll;
  private boolean renaming, assigning, missingOnly;
  private boolean choosingProject;
  private UUID projectChoice;
  private int projectPage;
  private static final int PROJECT_ROWS = 6;
  private String layoutSeen = "";
  private int mouseX, mouseY, candidatePage;
  public boolean buildPopup, issuePopup;
  private boolean networkBuildPopup;
  private final NetworkBuildListsDialog projects = new NetworkBuildListsDialog(() -> list("ActiveBuilds"));
  private boolean requestsPopup, globalRequests;
  private int requestScroll, detailScroll;
  private static final int REQUEST_ROWS = 7, ROW_TOP = 48, ROW_HEIGHT = 25;
  private static final int LIST_END = ROW_TOP + REQUEST_ROWS * ROW_HEIGHT;
  private UUID requestSelection;
  private int buildScroll, issuePage, issueLines;
  private UUID selected;
  private EditBox name;

  public ProfessionScreen(WorkMenu menu, Inventory inventory, Component title) {
    super(menu, inventory, title);
    imageWidth = 360;
    imageHeight = 250 + menu.cargoLayoutExtra;
    inventoryLabelY = 140 + menu.cargoLayoutExtra;
  }

  @Override
  protected int minimumViewportHeight() {
    return 280;
  }

  private CompoundTag data() {
    return menu.snapshot;
  }

  private WorksitePurpose purpose() {
    return WorksitePurpose.of(data().getInt("Purpose"));
  }

  private boolean editable() {
    return data().getBoolean("Editable");
  }

  private void action(int value) {
    minecraft.gameMode.handleInventoryButtonClick(menu.containerId, value);
  }

  private void send(String kind, String value) {
    Network.CHANNEL.sendToServer(new WorkActions.Action(menu.containerId, kind, value));
  }

  private void tab(int value) {
    tab = value;
    scroll = 0;
    renaming = assigning = false;
    rebuild();
  }

  private void button(
      int x,
      int y,
      int width,
      Supplier<String> label,
      Runnable click,
      BooleanSupplier enabled,
      String hint) {
    Button b =
        addRenderableWidget(
            Button.builder(Component.literal(label.get()), ignored -> click.run())
                .bounds(leftPos + x, topPos + y, width, 18)
                .build());
    if (!hint.isBlank()) b.setTooltip(Tooltip.create(Component.literal(hint)));
    bindings.add(
        () -> {
          String value = label.get();
          b.setMessage(
              Component.literal(
                  font.width(value) > width - 8
                      ? font.plainSubstrByWidth(value, width - 17) + "…"
                      : value));
          b.active = enabled.getAsBoolean();
          if (hint.isBlank() && font.width(value) > width - 8)
            b.setTooltip(Tooltip.create(Component.literal(value)));
        });
  }

  private void button(int x, int y, int width, String label, Runnable click) {
    button(x, y, width, () -> label, click, this::editable, "");
  }

  @Override
  protected void init() {
    super.init();
    rebuild();
  }

  private ListTag list(String key) {
    return data().getList(key, 10);
  }

  private List<CompoundTag> roster() {
    List<CompoundTag> result = new ArrayList<>();
    for (String key : List.of("Production", "Protectors"))
      for (Tag item : list(key)) result.add((CompoundTag) item);
    return result;
  }

  private CompoundTag selected() {
    return roster().stream()
        .filter(n -> n.hasUUID("Id") && n.getUUID("Id").equals(selected))
        .findFirst()
        .orElse(new CompoundTag());
  }

  private void rebuild() {
    clearWidgets();
    bindings.clear();
    boolean house = menu.isTotem && purpose() == WorksitePurpose.HOUSE;
    boolean ready = data().getBoolean("WorksiteReady");
    if (menu.isTotem && !data().getBoolean("HasBuild")) buildPopup = false;
    imageWidth = menu.isWorker && tab == 1 && !renaming ? 244 : 360;
    imageHeight =
        choosingProject ? 216 : renaming
            ? 128
            : assigning
                ? 288
                : menu.isWorker
                    ? tab == 1
                        ? 250 + menu.inventoryOffset + menu.cargoLayoutExtra
                        : data().getInt("Job") == WorkerJob.GUARDINGTON
                            ? 250
                            : data().getInt("Job") == WorkerJob.BUILDINGTON
                                ? 246
                                : (data().getInt("Job") == WorkerJob.CRAFTERTON
                                        || data().getInt("Job") == WorkerJob.RUNNERTON)
                                    ? 230
                                    : data().getInt("Job") == WorkerJob.LUMINARITON ? 240 : 218
                    : tab == 1 && purpose() != WorksitePurpose.UNCONFIGURED
                        ? Math.max(
                            170,
                            105
                                + 32 * list("Production").size()
                                + (list("Protectors").isEmpty()
                                    ? 0
                                    : 18 + 32 * Math.min(3, list("Protectors").size())))
                        : tab >= 2 ? 234 : house && ready ? 161 : 250;
    inventoryLabelY = 140 + menu.cargoLayoutExtra + menu.inventoryOffset;
    super.init();
    boolean chooser = menu.isTotem && purpose() == WorksitePurpose.UNCONFIGURED;
    menu.view = chooser || renaming || assigning || choosingProject ? -1 : tab;
    if (choosingProject) {
      projectControls();
      return;
    }
    if (assigning) {
      assignmentControls();
      return;
    }
    if (renaming) {
      name =
          addRenderableWidget(
              new EditBox(font, leftPos + 12, topPos + 62, 336, 20, Component.literal("Name")));
      name.setMaxLength(40);
      name.setValue(data().getString("Name"));
      setInitialFocus(name);
      button(
          12,
          100,
          160,
          "Save name",
          () -> {
            send("name", name.getValue());
            renaming = false;
            rebuild();
          });
      button(
          188,
          100,
          160,
          "Cancel",
          () -> {
            renaming = false;
            rebuild();
          });
      return;
    }
    if (chooser) {
      for (int i = 0; i < WorksitePurpose.BUILD_CHOICES.size(); i++) {
        WorksitePurpose p = WorksitePurpose.BUILD_CHOICES.get(i);
        var cell = chooserLayout().visible(i);
        if (cell == null) continue;
        button(cell.buttonX(), cell.y(), BuildingChooser.BUTTON_WIDTH,
            () -> chooserLabel(p), () -> action(160 + p.ordinal()), this::editable, siteName(p));
      }
      if (chooserLayout().maxScroll() > 0) {
        button(204, 213, 68, () -> "Previous", () -> scrollChooser(-1), () -> chooserScroll > 0, "");
        button(278, 213, 68, () -> "Next", () -> scrollChooser(1), () -> chooserScroll < chooserLayout().maxScroll(), "");
      }
      button(
          12,
          213,
          162,
          () -> "Entrance: " + data().getString("Orientation"),
          () -> action(66),
          this::editable,
          "Rotate before choosing a building");
      return;
    }
    String[] tabs =
        menu.isWorker
            ? new String[] {"Status", "Inventory"}
            : house ? new String[] {"Overview"} : new String[] {"Overview", "Workers", "Settings"};
    boolean chargingRoom = menu.isTotem && data().getBoolean("ChargingRoom");
    int tabWidth = 348 / (tabs.length + (chargingRoom ? 1 : 0));
    if (chargingRoom) button(8 + tabs.length * tabWidth, 24, tabWidth - 4, () -> "Recharger",
        () -> tab(3), () -> tab != 3, "Charges Automatons inside this building");
    for (int i = 0; i < tabs.length; i++) {
      final int index = i;
      button(8 + i * tabWidth, 24, tabWidth - 4, () -> tabs[index], () -> tab(index), () -> tab != index, "");
    }
    button(
        imageWidth - 82,
        3,
        74,
        "Rename…",
        () -> {
          renaming = true;
          rebuild();
        });
    if (!list("Blockers").isEmpty() && tab == 0)
      button(
          284,
          menu.isWorker ? 75 : 49,
          64,
          () -> "Details",
          () -> {
            issuePopup = true;
            issuePage = 0;
          },
          () -> true,
          "What is blocked, where it is, and how to fix it");
    if (menu.isWorker) {
      workerControls();
      return;
    }
    if (tab == 0) {
      if (RangeOverlay.available(menu.station))
        button(
            188,
            207,
            160,
            () -> RangeOverlay.shown(menu.station) ? "Hide Range" : "Show Range",
            () -> RangeOverlay.toggle(menu.station),
            () -> true,
            "Outline the work range in yellow. Close this screen to view it.");
      if (data().getBoolean("HasBuild")) {
        button(
            12,
            127,
            160,
            () -> "Build List",
            () -> {
              buildPopup = true;
              buildScroll = 0;
            },
            () -> data().getBoolean("HasBuild"),
            "Materials for this worksite");
        button(
            188,
            127,
            160,
            () ->
                data().getBoolean("WarehousePaused") ? "Resume Construction" : "Pause Construction",
            () -> action(data().getBoolean("WarehousePaused") ? 40 : 41),
            this::editable,
            "");
      } else if (ready && !house) {
        button(
            12,
            207,
            160,
            () -> data().getBoolean("WorkPaused") ? "Resume Work" : "Pause Work",
            () -> action(240),
            this::editable,
            "");
      }
    } else if (tab == 1) rosterControls();
    else if (tab == 2) settingsControls();
  }

  private void workerRow(String key, int index, int y) {
    CompoundTag row = list(key).getCompound(index);
    UUID id = row.getUUID("Id");
    button(
        12,
        y,
        188,
        () -> list(key).getCompound(index).getString("Label"),
        () -> {
          selected = id;
          send("open", id.toString());
        },
        () -> editable() && list(key).getCompound(index).getBoolean("Loaded"),
        "Open worker; move within eight blocks first");
    button(
        204,
        y,
        78,
        () -> "Find Worker",
        () -> {
          selected = id;
          send("find", id.toString());
        },
        () -> editable() && list(key).getCompound(index).getBoolean("Loaded"),
        "Highlight this worker for 30 seconds");
    button(286, y, 62, () -> "Unassign", () -> send("unassign", id.toString()), this::editable, "");
  }

  private void rosterControls() {
    for (int i = 0; i < list("Production").size(); i++) workerRow("Production", i, 62 + 32 * i);
    int guardsY = 80 + 32 * list("Production").size();
    int guards = list("Protectors").size();
    rosterPage = Math.min(rosterPage, Math.max(0, (guards - 1) / 3));
    for (int i = 0; i < 3 && i + rosterPage * 3 < guards; i++)
      workerRow("Protectors", i + rosterPage * 3, guardsY + 32 * i);
    if (guards > 3) {
      button(
          284,
          guardsY - 20,
          28,
          () -> "<",
          () -> {
            rosterPage--;
            rebuild();
          },
          () -> rosterPage > 0,
          "Previous guards");
      button(
          320,
          guardsY - 20,
          28,
          () -> ">",
          () -> {
            rosterPage++;
            rebuild();
          },
          () -> (rosterPage + 1) * 3 < guards,
          "More guards");
    }
    if (purpose() != WorksitePurpose.GUARD_TOWER)
      button(
          12,
          imageHeight - 34,
          160,
          "Assign…",
          () -> {
            assigning = true;
            candidatePage = 0;
            rebuild();
          });
  }

  private void assignmentControls() {
    var candidates = list("Candidates");
    candidatePage = Math.min(candidatePage, Math.max(0, (candidates.size() - 1) / 6));
    for (int i = 0; i < 6 && i + candidatePage * 6 < candidates.size(); i++) {
      final int at = i + candidatePage * 6;
      button(
          12,
          46 + i * 32,
          336,
          () ->
              list("Candidates").getCompound(at).getString("Label")
                  + " — "
                  + jobName(list("Candidates").getCompound(at).getInt("Job")),
          () -> {
            send("assign", list("Candidates").getCompound(at).getUUID("Id").toString());
            assigning = false;
            rebuild();
          },
          this::editable,
          "Assign this nearby worker to the worksite");
    }
    button(
        12,
        254,
        80,
        "Cancel",
        () -> {
          assigning = false;
          rebuild();
        });
    if (candidates.size() > 6) {
      button(
          270,
          254,
          32,
          () -> "<",
          () -> {
            candidatePage--;
            rebuild();
          },
          () -> candidatePage > 0,
          "Previous candidates");
      button(
          316,
          254,
          32,
          () -> ">",
          () -> {
            candidatePage++;
            rebuild();
          },
          () -> (candidatePage + 1) * 6 < candidates.size(),
          "More candidates");
    }
  }

  private void workerControls() {
    if (tab != 0) return;
    if (data().getInt("Job") != WorkerJob.GUARDINGTON)
      button(
          12,
          imageHeight - 57,
          336,
          () -> "Clothing and Accessories",
          () -> openDesigner(menu),
          () -> editable() && data().getInt("Job") > 0,
          "Assign a profession to edit its uniform and personal accessories");
    button(
        12,
        imageHeight - 35,
        160,
        () -> data().getBoolean("Authorized") ? "Work enabled" : "Start work",
        () -> action(6),
        () -> editable() && !data().getBoolean("Authorized"),
        "");
    button(188, imageHeight - 35, 160, "Change Home…", () -> action(3));
    int requestsY = switch (data().getInt("Job")) {
      case WorkerJob.GUARDINGTON -> 195;
      case WorkerJob.LUMINARITON -> 159;
      default -> 137;
    };
    button(
        12,
        requestsY,
        160,
        "Requests",
        () -> {
          requestsPopup = true;
          globalRequests = false;
          requestSelection = null;
          requestScroll = detailScroll = 0;
        });
    if (data().getInt("Job") == WorkerJob.CRAFTERTON)
      button(
          188,
          137,
          160,
          "Ingredients",
          () -> {
            buildPopup = true;
            buildScroll = 0;
          });
    if (data().getInt("Job") == WorkerJob.BUILDINGTON) {
      button(
          188,
          137,
          160,
          () -> "Build List",
          () -> {
            buildPopup = true;
            buildScroll = 0;
          },
          () -> data().getBoolean("HasBuild"),
          data().getBoolean("HasBuild")
              ? "Only this builder's current construction project"
              : "No construction project assigned.");
      button(188, 159, 160, () -> "Select Project", () -> {
        choosingProject = true;
        projectChoice = data().hasUUID("SelectedBuildProject") ? data().getUUID("SelectedBuildProject") : null;
        projectPage = 0;
        var projects = list("BuildProjects");
        for (int i = 0; i < projects.size(); i++)
          if (projects.getCompound(i).getUUID("Id").equals(projectChoice)) projectPage = i / PROJECT_ROWS;
        rebuild();
      }, () -> editable() && list("BuildProjects").size() > 1, "");
    }
    if (data().getInt("Job") == WorkerJob.GUARDINGTON) {
      button(
          12,
          145,
          160,
          () -> "Network circuit",
          () -> action(190),
          () -> editable() && !data().getCompound("Guarding").getBoolean("Circuit"),
          "");
      button(
          188,
          145,
          160,
          () -> "Assigned totem",
          () -> action(191),
          () -> editable() && data().getCompound("Guarding").hasUUID("Site"),
          "");
      button(
          12,
          174,
          24,
          () -> "<",
          () -> guardPage = Math.max(0, guardPage - 1),
          () -> guardPage > 0,
          "");
      button(
          324,
          174,
          24,
          () -> ">",
          () -> guardPage++,
          () -> guardPage + 1 < list("GuardSites").size(),
          "");
      button(
          40,
          174,
          280,
          () ->
              list("GuardSites").isEmpty()
                  ? "No configured totems"
                  : list("GuardSites")
                      .getCompound(Math.min(guardPage, list("GuardSites").size() - 1))
                      .getString("Label"),
          () -> {
            var rows = list("GuardSites");
            if (!rows.isEmpty())
              send(
                  "guard",
                  rows.getCompound(Math.min(guardPage, rows.size() - 1)).getUUID("Id").toString());
          },
          () ->
              editable()
                  && !list("GuardSites").isEmpty()
                  && list("GuardSites")
                      .getCompound(Math.min(guardPage, list("GuardSites").size() - 1))
                      .getBoolean("Loaded"),
          "Scroll to choose an owned totem, then click to assign protection");
    }
  }

  private void projectControls() {
    var projects = list("BuildProjects");
    int lastPage = Math.max(0, (projects.size() - 1) / PROJECT_ROWS);
    projectPage = Math.min(projectPage, lastPage);
    int first = projectPage * PROJECT_ROWS;
    for (int i = first; i < Math.min(first + PROJECT_ROWS, projects.size()); i++) {
      var row = projects.getCompound(i);
      UUID id = row.getUUID("Id");
      button(12, 29 + (i - first) * 22, 336, () -> row.getString("Label"),
          () -> projectChoice = id, () -> !id.equals(projectChoice), "");
    }
    if (lastPage > 0) {
      button(12, 163, 80, () -> "Previous", () -> { projectPage--; rebuild(); }, () -> projectPage > 0, "");
      button(268, 163, 80, () -> "Next", () -> { projectPage++; rebuild(); }, () -> projectPage < lastPage, "");
    }
    button(12, 188, 160, () -> "Cancel", () -> { choosingProject = false; rebuild(); }, () -> true, "");
    button(188, 188, 160, () -> "Select", () -> {
      if (projectChoice == null) return;
      send("select_project", projectChoice.toString());
      choosingProject = false;
      rebuild();
    }, () -> editable() && projects.size() > 1
        && projects.stream().anyMatch(t -> ((CompoundTag) t).getUUID("Id").equals(projectChoice)), "");
  }

  private void settingsControls() {
    switch (purpose()) {
      case LANDSCAPE -> button(12,84,152,
          () -> "Flowers: " + (data().getBoolean("LandscapeFlowers") ? "ON" : "OFF"),
          () -> send("flowers", ""), this::editable, "Gather wildflowers and plant flowers beside completed paths");
      case FARM -> {
        button(
            188,
            119,
            160,
            () -> "Bone meal: " + (data().getBoolean("BoneMeal") ? "ON" : "OFF"),
            () -> action(70),
            this::editable,
            "");
      }
      case RANCH -> {
        for (int i = 0; i < 4; i++) {
          final int species = i;
          button(190, 64 + i * 21, 24, "-", () -> action(210 + species));
          button(253, 64 + i * 21, 24, "+", () -> action(220 + species));
          button(
              285,
              64 + i * 21,
              63,
              () -> data().getCompound("Ranch").getBoolean("Enabled" + species) ? "ON" : "OFF",
              () -> action(200 + species),
              this::editable,
              "Population Management: breeding and culling. Shearing, milking and egg collection"
                  + " continue.");
        }
      }
      case CRAFT -> {}
      case MINE -> button(
          12,
          115,
          152,
          () -> data().getBoolean("MinePaused") ? "Resume mine" : "Pause mine",
          () -> action(data().getBoolean("MinePaused") ? 32 : 33),
          this::editable,
          "");
      case QUARRY -> {
        EditBox bottom =
            new EditBox(
                font, leftPos + 12, topPos + 82, 94, 18, Component.literal("Quarry bottom Y"));
        bottom.setMaxLength(7);
        bottom.setValue(Integer.toString(data().getInt("QuarryBottom")));
        bottom.setFilter(value -> value.matches("-?[0-9]*"));
        bottom.setEditable(editable());
        addRenderableWidget(bottom);
        button(112, 82, 52, "Set Y", () -> send("quarry_y", bottom.getValue()));
        button(
            12,
            105,
            152,
            "Dig to Bottom",
            () -> {
              send("quarry_y", "default");
              bottom.setValue(Integer.toString(data().getInt("DimensionBottom")));
            });
        button(
            188,
            114,
            160,
            () -> data().getString("QuarryPauseAction"),
            () -> action(data().getBoolean("MinePaused") ? 32 : 33),
            this::editable,
            "");
      }
      case BUILDER -> {
        button(12, 115, 152, "Check building repairs", () -> action(43));
        button(188, 115, 160, () -> "Build Lists", () -> {
          projects.open();
          networkBuildPopup = true;
        }, () -> true, "");
      }
      default -> {}
    }
  }

  @Override
  public void containerTick() {
    super.containerTick();
    if (menu.worker != null && data().contains("CargoCapacity")) {
      int capacity = data().getInt("CargoCapacity");
      if (capacity > 0 && capacity <= menu.ownSlots-5 && menu.worker.cargo.getSlots()!=capacity)
        Inventories.resize(menu.worker.cargo,capacity);
    }
    int purpose = data().getInt("Purpose"), job = data().getInt("Job");
    if (purpose != purposeSeen || job != jobSeen) {
      if (job != WorkerJob.BUILDINGTON) choosingProject = false;
      if (purpose != WorksitePurpose.BUILDER.ordinal()) networkBuildPopup = false;
      if (purposeSeen >= 0 && purpose != purposeSeen) tab = 0;
      purposeSeen = purpose;
      jobSeen = job;
      rebuild();
    }
    String layout =
        list("Production").stream().map(t -> ((CompoundTag) t).getUUID("Id").toString()).toList()
            + ":"
            + list("Protectors").stream()
                .map(t -> ((CompoundTag) t).getUUID("Id").toString())
                .toList()
            + ":"
            + list("Candidates").stream()
                .map(t -> ((CompoundTag) t).getUUID("Id").toString())
                .toList()
            + ":"
            + list("Blockers").isEmpty()
            + ":"
            + data().getBoolean("ChargingRoom")
            + data().getBoolean("HasBuild")
            + ":"
            + data().getBoolean("WorksiteReady")
            + (choosingProject ? list("BuildProjects").toString() : "");
    if (!layout.equals(layoutSeen) && !renaming) {
      layoutSeen = layout;
      rebuild();
    }
    bindings.forEach(Runnable::run);
  }

  private void text(GuiGraphics g, String value, int x, int y, int width) {
    drawLabel(g, GuiWords.readable(value), x, y, width);
  }

  private void drawLabel(GuiGraphics g, String value, int x, int y, int width) {
    if (font.width(value) > width
        && mouseX >= leftPos + x
        && mouseX < leftPos + x + width
        && mouseY >= topPos + y
        && mouseY < topPos + y + 10
        && !buildPopup
        && !issuePopup && !networkBuildPopup) setTooltipForNextRenderPass(font.split(Component.literal(value), 300));
    String shown =
        font.width(value) > width
            ? font.plainSubstrByWidth(value, width - font.width("…")) + "…"
            : value;
    g.drawString(font, shown, x, y, 0xff38332c, false);
  }

  private void lines(GuiGraphics g, String key, int x, int y, int width, int count) {
    ListTag values = data().getList(key, 8);
    for (int i = 0; i < count && i + scroll < values.size(); i++) {
      String value = values.getString(i + scroll);
      if (value.startsWith("\u001e")) {
        Component c = Component.Serializer.fromJson(value.substring(1));
        value = c == null ? "" : c.getString();
      }
      text(g, value, x, y + i * 12, width);
    }
  }

  private void bar(
      GuiGraphics g, String label, float value, float maximum, int x, int y, int width, int color) {
    text(
        g,
        label + ": " + String.format(Locale.ROOT, "%.1f", value) + " / " + (int) maximum,
        x,
        y,
        width);
    g.fill(x, y + 11, x + width, y + 17, 0xff55514c);
    g.fill(
        x + 1,
        y + 12,
        x + 1 + (int) ((width - 2) * Math.max(0, Math.min(1, value / maximum))),
        y + 16,
        color);
  }

  @Override
  protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
    VanillaGui.panel(g, leftPos, topPos, imageWidth, imageHeight);
    for (var slot : menu.slots)
      if (slot.isActive()) {
        int x = leftPos + slot.x, y = topPos + slot.y;
        VanillaGui.slot(g, x, y);
      }
  }

  @Override
  protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
    if (choosingProject) {
      text(g, "Select Project", 12, 10, 336);
      if (list("BuildProjects").isEmpty()) text(g, "No available projects", 12, 33, 336);
      return;
    }
    boolean buildingHeader = menu.isTotem && purpose() != WorksitePurpose.UNCONFIGURED && !assigning;
    int nameX = buildingHeader ? 29 : 8;
    if (buildingHeader) g.renderItem(icon(purpose()), 8, 4);
    drawLabel(g, assigning ? "Assign a worker" : data().getString("Name"), nameX, 8, imageWidth - 88 - nameX);
    if (assigning) {
      text(g, "Eligible nearby workers", 12, 29, 336);
      if (list("Candidates").isEmpty()) text(g, "No eligible workers nearby.", 12, 66, 336);
      for (int i = 0; i < 6 && i + candidatePage * 6 < list("Candidates").size(); i++)
        text(
            g,
            workerStats(list("Candidates").getCompound(i + candidatePage * 6)),
            16,
            66 + 32 * i,
            328);
      return;
    }
    if (renaming) {
      text(g, menu.isTotem ? "Building name" : "Choose a name", 12, 44, 336);
      return;
    }
    if (menu.isTotem && purpose() == WorksitePurpose.UNCONFIGURED) {
      text(g, "Choose a building", 12, 34, 336);
      for (int i = 0; i < WorksitePurpose.BUILD_CHOICES.size(); i++) {
        var cell = chooserLayout().visible(i);
        if (cell != null) g.renderItem(icon(WorksitePurpose.BUILD_CHOICES.get(i)), cell.iconX(), cell.y() + 1);
      }
      text(
          g,
          data().getString("Feedback").isEmpty()
              ? data().getString("SiteStatus")
              : data().getString("Feedback"),
          12,
          202,
          336);
      return;
    }
    if (menu.isWorker) renderWorker(g);
    else if (tab == 0) renderOverview(g);
    else if (tab == 1) renderWorkers(g);
    else if (tab == 3) {
      text(g, "Recharger", 16, 52, 170);
      text(g, "Charges indoor Automatons by 0.1 per second.", 44, 71, 285);
    } else renderSettings(g);
    if (menu.showInventory()) text(g, "Your Inventory", 8, inventoryLabelY, 162);
    if (menu.isTotem && tab == 2) text(g, data().getString("Feedback"), 188, 214, 160);
    else text(g, data().getString("Feedback"), 12, imageHeight - 12, 336);
  }

  private static String jobName(int job) {
    return job == WorkerJob.HEALERTON ? Component.translatable("automatons.infirmary.profession").getString() : WorkerJob.name(job);
  }

  private BuildingChooser chooserLayout() {
    return new BuildingChooser(WorksitePurpose.BUILD_CHOICES.size() - 2, chooserScroll);
  }

  private void scrollChooser(int delta) {
    chooserScroll = Math.max(0, Math.min(chooserLayout().maxScroll(), chooserScroll + delta));
    rebuild();
  }

  private String chooserLabel(WorksitePurpose p) { return chooserLabel(p,font,BuildingChooser.BUTTON_WIDTH); }

  static String chooserLabel(WorksitePurpose p, net.minecraft.client.gui.Font font, int width) {
    String full = siteName(p);
    if (font.width(full) <= width - 8) return full;
    return switch (p) {
      case BUILDER -> "Builder’s Shop";
      case CRAFT -> "Crafting Shop";
      case LANDSCAPE -> "Landscaper";
      default -> full;
    };
  }

  private static String siteName(WorksitePurpose purpose) {
    return purpose == WorksitePurpose.INFIRMARY ? Component.translatable("automatons.infirmary.building").getString() : purpose.label;
  }

  private void renderWorker(GuiGraphics g) {
    if (tab == 1) {
      text(g, "Equipment", 26, 46, 140);
      text(g, "Upgrades", 170, 46, 68);
      text(g, "Cargo", 8, 79, 160);
      return;
    }
    text(g, jobName(data().getInt("Job")), 80, 49, 268);
    text(g, "Home worksite: " + data().getString("Assignment"), 80, 64, 268);
    String activity = GuiWords.activity(data().getString("Activity"));
    if (data().getString("Assignment").equals("Unassigned")
        && (activity.equals("Waiting for assignment") || activity.equals("Unassigned")))
      activity = "Idle";
    text(g, "Activity: " + activity, 80, 80, list("Blockers").isEmpty() ? 268 : 196);
    if (menu.worker != null) {
      boolean names = menu.worker.showNames();
      menu.worker.showNames(false);
      try {
        net.minecraft.client.gui.screens.inventory.InventoryScreen
            .renderEntityInInventoryFollowsMouse(
                g,
                40,
                103,
                menu.worker.isGuard() ? 20 : 28,
                40 - (mouseX - leftPos),
                75 - (mouseY - topPos),
                menu.worker);
      } finally {
        menu.worker.showNames(names);
      }
    }
    bar(
        g,
        "Health",
        data().getFloat("Health"),
        data().getFloat("MaxHealth"),
        12,
        112,
        160,
        0xffc84949);
    bar(
        g,
        "Charge",
        data().getInt("Operating") / 1000f,
        (data().contains("ChargeCapacity") ? data().getInt("ChargeCapacity") : WorkerEnergy.CAPACITY) / 1000f,
        188,
        112,
        160,
        0xffd8ac38);
    if (data().getInt("Job") == WorkerJob.BUILDINGTON) {
      String building = data().getString("BuildingName");
      text(
          g,
          building.isEmpty() ? "No construction project assigned" : "Project: " + building,
          12,
          159,
          168);
      if (!building.isEmpty()) text(g, data().getString("BuildingLocation"), 12, 171, 168);
    }
    if (data().getInt("Job") == WorkerJob.LUMINARITON)
      bar(
          g,
          "Lumina Reserve",
          data().getInt("Service") / 1000f,
          WorkerEnergy.SERVICE_CAPACITY / 1000f,
          12,
          135,
          264,
          0xffa569ca);
    if (data().getInt("Job") == WorkerJob.CRAFTERTON)
      text(g, "Making: " + data().getString("CraftGoal"), 12, 159, 336);
    if (data().getInt("Job") == WorkerJob.GUARDINGTON)
      text(g, "Armor: " + data().getInt("Armor"), 12, 132, 264);
  }

  private void renderOverview(GuiGraphics g) {
    text(g, data().getString("SiteStatus"), 12, 54, list("Blockers").isEmpty() ? 336 : 264);
    boolean house = purpose() == WorksitePurpose.HOUSE;
    if (!house) text(
        g,
        purpose() == WorksitePurpose.GUARD_TOWER
            ? "Shared Guardian recovery"
            : "Workers: "
                + data().getInt("ProductionCount")
                + "/6   Guards: "
                + list("Protectors").size()
                + "   Storage: "
                + data().getInt("StorageCount"),
        12,
        74,
        336);
    if (!data().getBoolean("WorksiteReady")) {
      int total = data().getInt("BuildTotal"), done = data().getInt("BuildDone");
      text(
          g,
          "Construction: "
              + done
              + " / "
              + total
              + " blocks  |  Entrance: "
              + data().getString("Orientation"),
          12,
          112,
          336);
      var missing = BuildListDialog.visible(list("WarehouseBuild"), true);
      if (missing.isEmpty()) text(g, "Construction materials available", 12, 161, 336);
      for (int i = 0; i < 3 && i < missing.size(); i++) {
        CompoundTag row = missing.getCompound(i);
        ItemStack stack = ItemStack.of(row.getCompound("Item"));
        g.renderItem(stack, 12, 153 + i * 18);
        text(
            g,
            "Missing " + row.getInt("Missing") + " × " + stack.getHoverName().getString(),
            34,
            157 + i * 18,
            314);
      }
      return;
    }
    List<String> details = new ArrayList<>();
    details.add("Entrance: " + data().getString("Orientation"));
    switch (purpose()) {
      case INFIRMARY -> medicalDetails(details);
      case HOUSE -> {
        details.add(data().getString("HouseDesign"));
        details.add("Residents: " + list("Residents").size() + " / 2");
        for (Tag t : list("Residents")) details.add(((CompoundTag) t).getString("Label"));
      }
      case MINE -> {
        for (Tag t : data().getList("MiningLines", 8)) details.add(t.getAsString());
      }
      case QUARRY -> {
        details.add(
            data().getBoolean("QuarryActive")
                ? "Working at Y " + data().getInt("QuarryY")
                : "Awaiting Quarry Miner");
        details.add("Blocks cleared: " + data().getInt("QuarryDone") + "/225");
        details.add("Unbreakable: " + data().getInt("QuarryUnbreakable"));
        details.add(data().getString("QuarryReason"));
      }
      case FISH -> {
        details.add(
            "Stored rods: "
                + data().getInt("Rods")
                + " | "
                + (data().getBoolean("WaterValid") ? "Water ready" : "Fishing water incomplete"));
        var slots = data().getList("DockPlaces", 8);
        for (int i = 0; i < 6; i++)
          details.add(
              "Place " + (i + 1) + ": " + (i < slots.size() ? slots.getString(i) : "Empty"));
      }
      case RANCH -> {
        int[] adults = data().getIntArray("Adults"), babies = data().getIntArray("Babies");
        for (int i = 0; i < 4; i++)
          details.add(
              new String[] {"Sheep", "Cows", "Chickens", "Pigs"}[i]
                  + ": "
                  + (adults.length > i ? adults[i] : 0)
                  + " adult, "
                  + (babies.length > i ? babies[i] : 0)
                  + " young");
        details.add("Buckets: " + data().getInt("Buckets") + " | Leads: " + data().getInt("Leads"));
        details.add(
            data().getInt("MilkCapacity") == 0
                ? "No milk tank"
                : "Milk: " + data().getInt("Milk") + " / " + data().getInt("MilkCapacity") + " mB");
      }
      case LUMINA -> {
        details.add("Luminall bottles: " + data().getInt("Bottles"));
        details.add(
            "Raw shards: "
                + data().getInt("RawShards")
                + " | Infused shards: "
                + data().getInt("InfusedShards"));
        details.add(
            data().getInt("LuminaCapacity") == 0
                ? "No loaded Wizards"
                : "Workers' Lumina Reserve: "
                    + data().getInt("LuminaReserve") / 1000
                    + " / "
                    + data().getInt("LuminaCapacity") / 1000);
        details.add(
            data().getInt("TankCapacity") == 0
                ? "No Luminall tank"
                : "Luminall: "
                    + data().getInt("TankAmount")
                    + " / "
                    + data().getInt("TankCapacity")
                    + " mB");
      }
      case HUNT -> details.add("Stored arrows: " + data().getInt("Arrows"));
      case LUMBER -> {
        for (Tag t : data().getList("ForestryLines", 8)) details.add(t.getAsString());
      }
      default -> {}
    }
    if (!house) for (Tag t : list("Production")) {
      CompoundTag worker = (CompoundTag) t;
      details.add(worker.getString("Label") + ": " + GuiWords.activity(worker.getString("Activity")));
    }
    for (Tag t : list("SupplyNeeds")) {
      CompoundTag row = (CompoundTag) t;
      details.add(
          "Needs " + row.getInt("Need") + " × " + ItemStack.of(row).getHoverName().getString());
    }
    int detailsY = house ? 74 : 94;
    scroll = Math.min(scroll, Math.max(0, details.size() - 8));
    for (int i = 0; i < 8 && i + scroll < details.size(); i++)
      text(g, details.get(i + scroll), 12, detailsY + 12 * i, 336);
    if (details.size() > 8) {
      g.fill(350, detailsY, 353, detailsY + 92, 0xff8b8b8b);
      int thumb = detailsY + 72 * scroll / (details.size() - 8);
      g.fill(350, thumb, 353, thumb + 20, 0xffeeeeee);
    }
  }

  private void medicalDetails(List<String> details) {
    int reserve=data().getInt("MedicalReserve");
    for (String key : List.of("HealingStock","StrongStock")) {
      int stored=data().getInt(key);
      var potion=net.minecraft.world.item.alchemy.PotionUtils.setPotion(new ItemStack(Items.POTION),
          key.equals("HealingStock") ? net.minecraft.world.item.alchemy.Potions.HEALING : net.minecraft.world.item.alchemy.Potions.STRONG_HEALING);
      details.add(Component.translatable("automatons.infirmary.stock",
          key.equals("HealingStock") ? potion.getHoverName() : Component.translatable("automatons.infirmary.strong"),
          stored,reserve,Math.max(0,stored-reserve)).getString());
    }
    int index=0;
    for (Tag t:list("BrewingStands")) {
      var row=(CompoundTag)t;
      var status=!row.contains("Remaining") ? Component.translatable("automatons.infirmary.unavailable")
          : row.getInt("Remaining")==0 ? Component.translatable("automatons.infirmary.idle")
          : Component.translatable("automatons.infirmary.progress",ItemStack.of(row.getCompound("Ingredient")).getHoverName(),
              (row.getInt("Remaining")+19)/20);
      details.add(Component.translatable("automatons.infirmary.stand",++index,status).getString());
    }
    index=0;
    for (Tag t:list("PatientBeds")) {
      var row=(CompoundTag)t;
      var status=row.contains("Name") ? Component.translatable("automatons.infirmary.patient",row.getString("Name"),
          (int)Math.ceil(row.getFloat("Health")),(int)Math.ceil(row.getFloat("Max")))
          : Component.translatable(row.getBoolean("Valid") ? "automatons.infirmary.free" : "automatons.infirmary.unavailable");
      details.add(Component.translatable("automatons.infirmary.bed",++index,status).getString());
    }
  }

  private String workerStats(CompoundTag row) {
    return (row.getBoolean("Loaded")
            ? (int) row.getFloat("Health")
                + " HP · Charge "
                + row.getInt("Operating") / 1000
                + "/400 · "
            : "")
        + GuiWords.activity(row.getString("Activity"));
  }

  private void renderWorkers(GuiGraphics g) {
    text(
        g,
        purpose() == WorksitePurpose.GUARD_TOWER
            ? "Shared recovery; no worker assignment"
            : "Workers: " + data().getInt("ProductionCount") + "/6",
        12,
        49,
        336);
    if (list("Production").isEmpty() && list("Protectors").isEmpty())
      text(g, "No workers assigned", 12, 65, 336);
    for (int i = 0; i < list("Production").size(); i++)
      text(g, workerStats(list("Production").getCompound(i)), 16, 82 + i * 32, 328);
    if (!list("Protectors").isEmpty()) {
      int y = 80 + 32 * list("Production").size();
      text(g, "Guards: " + list("Protectors").size(), 12, y - 13, 264);
      for (int i = 0; i < 3 && i + rosterPage * 3 < list("Protectors").size(); i++)
        text(
            g,
            workerStats(list("Protectors").getCompound(i + rosterPage * 3)),
            16,
            y + 20 + i * 32,
            328);
    }
  }

  private void renderSettings(GuiGraphics g) {
    text(g, siteName(purpose()) + " settings", 12, 47, 166);
    switch (purpose()) {
      case LANDSCAPE -> { }
      case FARM -> {
        int[] crops = data().getIntArray("Crops");
        for (int i = 0; i < 3; i++) {
          int x = 28 + 52 * i;
          text(g, new String[] {"Left", "Middle", "Right"}[i], 12 + 52 * i, 64, 50);
          g.fill(x - 1, 77, x + 17, 95, 0xff555555);
          g.fill(x, 78, x + 16, 94, 0xffaaaaaa);
          if (crops.length > i && crops[i] > 0 && crops[i] <= 4)
            g.renderItem(new ItemStack(FarmPlan.PLANTS.get(crops[i] - 1)), x, 78);
        }
        for (int i = 0; i < 3; i++) {
          String crop =
              crops.length > i && crops[i] > 0 && crops[i] <= 4
                  ? new ItemStack(FarmPlan.PLANTS.get(crops[i] - 1)).getHoverName().getString()
                  : "None";
          text(g, crop.equals("Wheat Seeds") ? "Wheat" : crop, 12 + 52 * i, 99, 50);
          if (mouseX >= leftPos + 12 + 52 * i
              && mouseX < leftPos + 60 + 52 * i
              && mouseY >= topPos + 64
              && mouseY < topPos + 110)
            setTooltipForNextRenderPass(
                font.split(
                    Component.literal(
                        crop
                            + "\n"
                            + "Click with a crop sample to select it. Click with an empty cursor to"
                            + " remove the selection. Samples are not consumed."),
                    240));
        }
      }
      case RANCH -> {
        text(g, "Population Target", 167, 49, 115);
        text(g, "Manage", 284, 49, 66);
        text(g, "Population Management", 188, 146, 160);
        text(g, "Breeding and culling only", 188, 158, 160);
        int[] targets = data().getCompound("Ranch").getIntArray("Targets");
        for (int i = 0; i < 4; i++) {
          text(g, new String[] {"Sheep", "Cows", "Chickens", "Pigs"}[i], 12, 69 + i * 21, 160);
          text(g, Integer.toString(targets.length > i ? targets[i] : 8), 224, 69 + i * 21, 24);
        }
      }
      case CRAFT -> {
        text(g, "Orders are automatic.", 12, 70, 164);
        text(g, "Open a worker’s Requests.", 12, 84, 164);
        for (int i = 0; i < 6 && i + scroll < list("CraftOrders").size(); i++) {
          ItemStack stack = ItemStack.of(list("CraftOrders").getCompound(i + scroll));
          g.renderItem(stack, 188, 51 + i * 22);
          text(
              g,
              stack.getCount() + " × " + stack.getHoverName().getString(),
              210,
              55 + i * 22,
              138);
        }
      }
      case QUARRY -> text(g, "Bottom Y", 12, 66, 164);
      case MINE, BUILDER -> {}
      default -> text(g, "No additional settings for this worksite.", 12, 72, 336);
    }
  }

  static ItemStack icon(WorksitePurpose p) {
    return new ItemStack(
        switch (p) {
          case LUMBER -> Items.IRON_AXE;
          case MINE -> Items.IRON_PICKAXE;
          case FARM -> Items.WHEAT;
          case WAREHOUSE -> Items.CHEST;
          case BUILDER -> Automatons.HAMMER.get();
          case HUNT -> Items.BOW;
          case CRAFT -> Items.CRAFTING_TABLE;
          case FISH -> Items.FISHING_ROD;
          case RANCH -> Items.LEAD;
          case QUARRY -> Items.DIAMOND_PICKAXE;
          case LUMINA -> Luminall.BOTTLE.get();
          case LANDSCAPE -> Items.IRON_SHOVEL;
          case GUARD_TOWER -> Automatons.GUARD_DOOR.get().asItem();
          case BRIDGE -> Items.OAK_STAIRS;
          case INFIRMARY -> Items.BREWING_STAND;
          case HOUSE -> Items.OAK_DOOR;
          default -> Automatons.TOTEM.get().asItem();
        });
  }

  @Override
  protected boolean clickFitted(double x, double y, int button) {
    if (networkBuildPopup) {
      if (button == 0 && projects.click(x, y, width, height)) networkBuildPopup = false;
      return true;
    }
    if (requestsPopup) {
      int px = (width - 360) / 2, py = (height - 280) / 2;
      if (x >= px + 336 && x < px + 360 && y >= py && y < py + 24) {
        requestsPopup = false;
        return true;
      }
      if (button == 0 && y >= py + 24 && y < py + 44 && x >= px + 6 && x < px + 354) {
        boolean global = x >= px + 180;
        if (global != globalRequests) {
          globalRequests = global;
          requestScroll = detailScroll = 0;
          requestSelection = null;
        }
        return true;
      }
      var rows = requestRows();
      for (int i = 0; i < REQUEST_ROWS && requestScroll + i < rows.size(); i++)
        if (x >= px + 6 && x < px + 354 && y >= py + ROW_TOP + i * ROW_HEIGHT
            && y < py + ROW_TOP + (i + 1) * ROW_HEIGHT - 1) {
          var row = rows.getCompound(requestScroll + i);
          requestSelection = row.getUUID("Id");
          detailScroll = 0;
          if (button == 0 && x >= px + 300 && x < px + 350
              && y >= py + ROW_TOP + i * ROW_HEIGHT + 2 && y < py + ROW_TOP + i * ROW_HEIGHT + 20 && editable())
            send("delete_request", requestSelection.toString());
        }
      return true;
    }
    if (buildPopup || issuePopup) {
      int w = buildPopup ? 320 : 360, h = buildPopup ? 216 : 224;
      int px = (width - w) / 2, py = (height - h) / 2;
      if (buildPopup && BuildListDialog.filterHit(x, y, px, py)) {
        missingOnly = !missingOnly;
        buildScroll = 0;
      }
      if (x >= px + w - 24 && x < px + w && y >= py && y < py + 25) buildPopup = issuePopup = false;
      return true;
    }
    if (menu.isTotem
        && tab == 2
        && purpose() == WorksitePurpose.FARM
        && !renaming
        && !assigning
        && editable())
      for (int i = 0; i < 3; i++)
        if (x >= leftPos + 27 + 52 * i
            && x < leftPos + 45 + 52 * i
            && y >= topPos + 77
            && y < topPos + 95) {
          if (button == 0 || button == 1) action(180 + i);
          return true;
        }
    return super.clickFitted(x, y, button);
  }

  @Override
  protected boolean scrollFitted(double x, double y, double amount) {
    if (networkBuildPopup) {
      projects.scroll(amount);
      return true;
    }
    int delta = amount > 0 ? -1 : 1;
    if (menu.isTotem && purpose() == WorksitePurpose.UNCONFIGURED && chooserLayout().maxScroll() > 0) {
      scrollChooser(delta);
      return true;
    }
    if (requestsPopup) {
      if (y < (height - 280) / 2 + LIST_END)
        requestScroll =
            Math.max(0, Math.min(Math.max(0, requestRows().size() - REQUEST_ROWS), requestScroll + delta));
      else detailScroll = Math.max(0, detailScroll + delta);
      return true;
    }
    if (buildPopup) {
      buildScroll =
          Math.max(
              0,
              Math.min(
                  Math.max(
                      0, BuildListDialog.visible(list("WarehouseBuild"), missingOnly).size() - 6),
                  buildScroll + delta));
      return true;
    }
    if (issuePopup) {
      issuePage = Math.max(0, Math.min(Math.max(0, issueLines - 14), issuePage + delta * 3));
      return true;
    }
    if (menu.isWorker && data().getInt("Job") == WorkerJob.GUARDINGTON && tab == 0)
      guardPage =
          Math.max(0, Math.min(Math.max(0, list("GuardSites").size() - 1), guardPage + delta));
    else if (menu.isTotem && tab == 1 && y >= topPos + 202)
      guardPage =
          Math.max(0, Math.min(Math.max(0, list("Candidates").size() - 1), guardPage + delta));
    else scroll = Math.max(0, Math.min(100, scroll + delta));
    return true;
  }

  @Override
  protected void renderFitted(GuiGraphics g, int x, int y, float partial) {
    mouseX = x;
    mouseY = y;
    renderBackground(g);
    super.renderFitted(g, x, y, partial);
    if (networkBuildPopup) projects.render(g, font, width, height, x, y);
    else if (requestsPopup) renderRequests(g);
    else if (buildPopup)
      buildScroll =
          BuildListDialog.render(
              g,
              font,
              width,
              height,
              data().getString("BuildTitle").isEmpty()
                  ? "Builder — Build List"
                  : data().getString("BuildTitle"),
              list("WarehouseBuild"),
              buildScroll,
              missingOnly,
              x,
              y);
    else if (issuePopup) renderIssue(g);
    else renderTooltip(g, x, y);
  }

  @Override
  public boolean keyPressed(int key, int scan, int modifiers) {
    if (designKey(key)) return true;
    if (networkBuildPopup) {
      if (projects.key(key, key == 256 || minecraft.options.keyInventory.matches(key, scan))) networkBuildPopup = false;
      return true;
    }
    if (requestsPopup) {
      if (key == 256) requestsPopup = false;
      return true;
    }
    if (buildPopup || issuePopup) {
      if (key == 256 || key == 257 || key == 335 || key == 32) buildPopup = issuePopup = false;
      if (key == 264 || key == 267) mouseScrolled(0, 0, -1);
      if (key == 265 || key == 266) mouseScrolled(0, 0, 1);
      return true;
    }
    if (key == 256 && (renaming || assigning || choosingProject)) {
      renaming = assigning = choosingProject = false;
      rebuild();
      return true;
    }
    // Inventory binding must not dismiss these dialogs; text boxes still receive typing.
    if (minecraft.options.keyInventory.matches(key, scan)) {
      if (getFocused() instanceof EditBox field) field.keyPressed(key, scan, modifiers);
      return true;
    }
    return super.keyPressed(key, scan, modifiers);
  }

  @Override
  protected boolean releaseFitted(double x, double y, int button) {
    return networkBuildPopup || requestsPopup || buildPopup || issuePopup || super.releaseFitted(x, y, button);
  }

  @Override
  protected boolean dragFitted(double x, double y, int button, double dx, double dy) {
    return networkBuildPopup || requestsPopup || buildPopup || issuePopup || super.dragFitted(x, y, button, dx, dy);
  }

  private ListTag requestRows() {
    var rows = list("Requests");
    if (globalRequests) return rows;
    ListTag own = new ListTag();
    for (Tag tag : rows) if (((CompoundTag) tag).getBoolean("PersonalRequest")) own.add(tag);
    return own;
  }

  private void renderRequests(GuiGraphics g) {
    int x = (width - 360) / 2, y = (height - 280) / 2;
    g.pose().pushPose();
    g.pose().translate(0, 0, 500);
    g.fill(0, 0, width, height, 0xa0000000);
    VanillaGui.panel(g, x, y, 360, 280);
    g.drawString(font, "Requests", x + 10, y + 10, 0x303030, false);
    g.drawString(font, "X", x + 342, y + 10, 0x303030, false);
    VanillaGui.button(g, x + 6, y + 24, 173, 20, "This Automaton", globalRequests, false, mouseX, mouseY);
    VanillaGui.button(g, x + 180, y + 24, 174, 20, "Global Requests", !globalRequests, false, mouseX, mouseY);
    var rows = requestRows();
    requestScroll = Math.min(requestScroll, Math.max(0, rows.size() - REQUEST_ROWS));
    if (rows.size() > REQUEST_ROWS)
      g.drawString(font, (requestScroll + 1) + "–" + Math.min(rows.size(), requestScroll + REQUEST_ROWS)
          + " / " + rows.size(), x + 247, y + 10, 0x404040, false);
    if (rows.isEmpty()) g.drawString(font, "No pending requests", x + 10, y + ROW_TOP + 5, 0x404040, false);
    CompoundTag selectedRow = null;
    for (int i = 0; i < rows.size(); i++) {
      var row = rows.getCompound(i);
      if (row.getUUID("Id").equals(requestSelection)) selectedRow = row;
    }
    for (int i = 0; i < REQUEST_ROWS && i + requestScroll < rows.size(); i++) {
      var r = rows.getCompound(i + requestScroll);
      int top = y + ROW_TOP + i * ROW_HEIGHT;
      g.fill(
          x + 6,
          top,
          x + 354,
          top + ROW_HEIGHT - 1,
          r.getUUID("Id").equals(requestSelection) ? 0xffa5a5bd : 0xffb1b1b1);
      String title =
          (r.getBoolean("SelectedWorker") ? "* " : "")
              + r.getInt("Remaining")
              + " × "
              + r.getString("Output")
              + " → "
              + r.getString("Recipient");
      g.drawString(font, font.plainSubstrByWidth(title, 280), x + 10, top + 3, 0x303030, false);
      g.drawString(
          font,
          font.plainSubstrByWidth(r.getString("Assigned") + ": " + r.getString("Next"), 285),
          x + 10,
          top + 14,
          0x404040,
          false);
      if (editable()) {
        g.fill(x + 300, top + 2, x + 350, top + 20, 0xff777777);
        g.drawString(font, "Delete", x + 308, top + 7, 0xffffff, false);
      }
    }
    g.drawString(
        font, "* Selected worker · Scroll list or details", x + 10, y + LIST_END + 3, 0x404040, false);
    List<String> lines = new ArrayList<>();
    if (selectedRow == null) lines.add("Select a request for details.");
    else {
      lines.add(selectedRow.getString("Output") + " for " + selectedRow.getString("Recipient"));
      for (Tag t : selectedRow.getList("Details", 8)) lines.add(t.getAsString());
    }
    List<net.minecraft.util.FormattedCharSequence> wrapped = new ArrayList<>();
    for (String line : lines) wrapped.addAll(font.split(Component.literal(line), 338));
    int detailRows = 3;
    detailScroll = Math.min(detailScroll, Math.max(0, wrapped.size() - detailRows));
    for (int i = 0; i < detailRows && i + detailScroll < wrapped.size(); i++)
      g.drawString(font, wrapped.get(i + detailScroll), x + 10, y + LIST_END + 18 + i * 11, 0x303030, false);
    g.pose().popPose();
  }

  private void renderIssue(GuiGraphics g) {
    int x = (width - 360) / 2, y = (height - 224) / 2;
    g.pose().pushPose();
    g.pose().translate(0, 0, 400);
    g.fill(0, 0, width, height, 0xa0000000);
    VanillaGui.panel(g, x, y, 360, 224);
    g.drawString(font, "Work needs attention", x + 10, y + 9, 0xff404040, false);
    VanillaGui.button(g, x + 334, y + 4, 20, 20, "X", true, true, -1, -1);
    ListTag issues = list("Blockers");
    List<net.minecraft.util.FormattedCharSequence> lines = new java.util.ArrayList<>();
    if (issues.isEmpty())
      lines.add(Component.literal("The blocking issue has cleared.").getVisualOrderText());
    for (int i = 0; i < issues.size(); i++) {
      CompoundTag issue = issues.getCompound(i);
      List<String> details = new ArrayList<>();
      if (issues.size() > 1) details.add("Issue " + (i + 1) + " / " + issues.size());
      if (!issue.getString("Worker").isEmpty()) details.add(issue.getString("Worker"));
      details.add(issue.getString("Reason"));
      if (!issue.getString("Block").isEmpty()) details.add("Block: " + issue.getString("Block"));
      if (!issue.getString("Coordinates").isEmpty())
        details.add("Location: " + issue.getString("Coordinates"));
      if (!issue.getString("Dimension").isEmpty())
        details.add("Dimension: " + GuiWords.dimension(issue.getString("Dimension")));
      details.add("Action: " + issue.getString("Action"));
      details.add(" ");
      for (String line : details)
        lines.addAll(font.split(Component.literal(GuiWords.readable(line)), 330));
    }
    issueLines = lines.size();
    issuePage = Math.min(issuePage, Math.max(0, issueLines - 14));
    for (int i = 0; i < 14 && issuePage + i < lines.size(); i++)
      g.drawString(font, lines.get(issuePage + i), x + 12, y + 36 + i * 11, 0xff404040, false);
    if (issueLines > 14) {
      g.fill(x + 350, y + 34, x + 354, y + 193, 0xff8b8b8b);
      int thumb = y + 34 + 135 * issuePage / (issueLines - 14);
      g.fill(x + 350, thumb, x + 354, thumb + 24, 0xff713c35);
    }
    g.drawString(
        font,
        issueLines > 14 ? "Scroll for details | ESC to close" : "ESC to close",
        x + 12,
        y + 207,
        0xff404040,
        false);
    g.pose().popPose();
  }
}
