package dev.automatons.client;

import com.google.gson.*;
import dev.automatons.*;
import guideme.*;
import guideme.color.SymbolicColor;
import guideme.document.block.*;
import guideme.document.flow.LytFlowContent;
import guideme.scene.LytGuidebookScene;
import guideme.ui.GuideUiHost;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.decoration.*;

/** Explicit opt-in review; only the disposable client loads these scenes. */
public final class HandbookCatalogReview {
  private static int tick;
  private static Guide guide;
  private static JsonObject catalog;
  private static final List<String> views = new ArrayList<>();
  private static final Map<String, LytGuidebookScene> scenes = new HashMap<>();

  private static void require(boolean condition, String error) {
    if (!condition) throw new IllegalStateException(error);
  }

  private static void validate() throws Exception {
    var mc = Minecraft.getInstance();
    guide = Guides.getById(HandbookItem.GUIDE_ID);
    require(guide != null && guide.getPages().size() >= 55, "Expected the current handbook pages");
    try (var reader =
        mc.getResourceManager()
            .getResourceOrThrow(
                Automatons.id("guides/automatons/handbook/assets/building-materials.json"))
            .openAsReader()) {
      catalog = JsonParser.parseReader(reader).getAsJsonObject();
    }
    for (var pageSource : guide.getPages()) {
      String path = pageSource.getId().getPath();
      var page = guide.getPage(pageSource.getId());
      require(page != null, "Page not compiled: " + path);
      page.document()
          .visit(
              new LytVisitor() {
                @Override
                public Result beforeFlowContent(LytFlowContent content) {
                  require(
                      content.getStyle().color() != SymbolicColor.ERROR_TEXT,
                      "Guide compiler error on " + path + ": " + page.document().getTextContent());
                  return Result.CONTINUE;
                }

                @Override
                public Result beforeNode(LytNode node) {
                  if (node instanceof LytGuidebookScene scene) {
                    require(
                        scene.getScene() != null && scene.isInteractive(),
                        "Missing interactive scene: " + path);
                    scenes.put(path, scene);
                  }
                  return Result.CONTINUE;
                }
              },
              true);
    }
    for (var purpose : WorksitePurpose.values()) {
      if (purpose == WorksitePurpose.UNCONFIGURED || purpose == WorksitePurpose.BRIDGE || purpose == WorksitePurpose.HOUSE) continue;
      var entry = catalog.getAsJsonObject(purpose.blueprint);
      require(entry != null, "Missing building " + purpose);
      var template = BuildingTemplate.load(mc.level, purpose.blueprint);
      JsonObject actual = new JsonObject();
      template.materials.forEach(
          (item, amount) ->
              actual.addProperty(BuiltInRegistries.ITEM.getKey(item).toString(), amount));
      require(
          actual.equals(entry.getAsJsonObject("materials")),
          "Wrong runtime costs for " + purpose + ": " + actual);
      String path = entry.get("page").getAsString();
      require(
          scenes.containsKey(path),
          "Missing building preview " + path + "; found " + scenes.keySet());
      int frames = 0, stands = 0;
      for (var entity : scenes.get(path).getScene().getLevel().getEntitiesForRendering()) {
        if (entity instanceof ItemFrame) frames++;
        if (entity instanceof ArmorStand) stands++;
      }
      require(
          frames == template.frames.size() && stands == template.stands.size(),
          "Missing decorations: " + path);
      views.add(path);
    }
    for (int job = 1; job <= WorkerJob.HEALERTON; job++) {
      String path =
          "professions/"
              + WorkerOutfits.profession(job).id()
              + ".md";
      var scene = scenes.get(path);
      require(scene != null, "Missing worker model " + path);
      int count = 0;
      for (var entity : scene.getScene().getLevel().getEntitiesForRendering()) {
        require(entity instanceof Lumberton, "Wrong entity in " + path);
        var worker = (Lumberton) entity;
        require(
            worker.job() == job && worker.isGuard() == (job == 13) && worker.operating() > 0,
            "Wrong worker appearance: " + path);
        count++;
      }
      require(count == 1, "Expected one worker model: " + path);
      views.add(path);
    }
    require(scenes.containsKey("network/automatons.md"), "Missing unassigned worker preview");
    views.add("network/automatons.md");
    for (var entry : catalog.entrySet())
      views.add(
          entry.getValue().getAsJsonObject().get("page").getAsString() + "#building-materials");
    System.out.println(
        "HANDBOOK_CATALOG_VALID pages="
            + guide.getPages().size()
            + " buildings=" + catalog.size() + " workerModels=16 runtimeCosts=" + catalog.size());
  }

  private static void navigate(String view) {
    String[] parts = view.split("#", 2);
    ((GuideUiHost) Minecraft.getInstance().screen)
        .navigateTo(new PageAnchor(Automatons.id(parts[0]), parts.length > 1 ? parts[1] : null));
  }

  private static void shot(String label) {
    var mc = Minecraft.getInstance();
    Screenshot.grab(
        mc.gameDirectory,
        "automatons-catalog-" + label.replace('/', '-').replace('#', '-') + ".png",
        mc.getMainRenderTarget(),
        c -> {});
    System.out.println("HANDBOOK_CATALOG_IMAGE " + label);
  }

  public static void tick() {
    var mc = Minecraft.getInstance();
    int t = ++tick;
    try {
      if (t == 1) {
        mc.options.guiScale().set(2);
        mc.resizeDisplay();
        mc.getSingleplayerServer()
            .execute(
                () -> {
                  var player =
                      mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
                  GuidesCommon.openGuide(player, HandbookItem.GUIDE_ID);
                });
      }
      if (t == 35) {
        require(mc.screen instanceof GuideUiHost, "Handbook did not open");
        validate();
      }
      int index = (t - 40) / 16, phase = (t - 40) % 16;
      if (t >= 40 && index < views.size()) {
        if (phase == 0) navigate(views.get(index));
        if (phase == 12) shot(views.get(index));
      }
      int finish = 40 + views.size() * 16;
      if (t == finish) {
        mc.options.guiScale().set(3);
        mc.resizeDisplay();
        navigate("worksites/luminariton-tower.md");
      }
      if (t == finish + 15) {
        shot("tower-scale3");
        navigate("professions/guardington.md");
      }
      if (t == finish + 30) {
        shot("guard-scale3");
        navigate("worksites/builders-shed.md#building-materials");
      }
      if (t == finish + 45) {
        shot("materials-scale3");
        System.out.println("HANDBOOK_CATALOG_PAGES_COMPLETE");
      }
      if (t > finish + 45) GuardNetworkReview.tick(t - finish - 45);
    } catch (Throwable failure) {
      failure.printStackTrace();
      System.out.println("HANDBOOK_CATALOG_REVIEW_FAILED " + failure);
      mc.stop();
    }
  }
}
