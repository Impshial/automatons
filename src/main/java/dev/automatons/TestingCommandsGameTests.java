package dev.automatons;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_testing")
@PrefixGameTestTemplate(false)
public final class TestingCommandsGameTests {
  private static ServerPlayer player(GameTestHelper h) {
    var p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "KitTest"));
    p.setPos(h.absolutePos(new BlockPos(3, 2, 3)).getCenter());
    p.getInventory().clearContent();
    p.setGameMode(GameType.SURVIVAL);
    return p;
  }

  private static int run(GameTestHelper h, ServerPlayer p, String command) throws Exception {
    return h.getLevel().getServer().getCommands().getDispatcher()
        .execute(command, p.createCommandSourceStack().withPermission(2));
  }

  private static Map<Item, Integer> received(GameTestHelper h, ServerPlayer p, boolean cleanup) {
    Map<Item, Integer> items = new HashMap<>();
    for (var stack : p.getInventory().items) {
      h.assertTrue(stack.getCount() <= stack.getMaxStackSize(), "Oversized inventory stack");
      if (!stack.isEmpty()) items.merge(stack.getItem(), stack.getCount(), Integer::sum);
    }
    for (var entity : h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(4))) {
      var saved = entity.saveWithoutId(new net.minecraft.nbt.CompoundTag());
      if (!saved.hasUUID("Owner") || !p.getUUID().equals(saved.getUUID("Owner"))) continue;
      var stack = entity.getItem();
      h.assertTrue(stack.getCount() <= stack.getMaxStackSize(), "Oversized dropped stack");
      items.merge(stack.getItem(), stack.getCount(), Integer::sum);
      if (cleanup) entity.discard();
    }
    return items;
  }

  @GameTest(template="empty", timeoutTicks=80)
  public static void every_building_grants_exact_current_bill(GameTestHelper h) throws Exception {
    var p = player(h);
    for (var purpose : WorksitePurpose.values()) {
      if (purpose == WorksitePurpose.UNCONFIGURED) continue;
      if (purpose == WorksitePurpose.BRIDGE || purpose == WorksitePurpose.HOUSE) {
        h.assertTrue(run(h, p, "automatons kit " + TestingCommands.key(purpose)) == 0,
            "Kit granted without a confirmed project");
        continue;
      }
      p.getInventory().clearContent();
      var expected = new HashMap<>(BuildingTemplate.load(h.getLevel(), purpose.blueprint).materials);
      expected.merge(Items.CHEST, 1, Integer::sum);
      expected.put(Automatons.TOTEM.get().asItem(), 1);
      int total = run(h, p, "automatons kit " + TestingCommands.key(purpose));
      h.assertTrue(total == expected.values().stream().mapToInt(Integer::intValue).sum(), "Wrong command result");
      h.assertTrue(received(h, p, true).equals(expected), "Lost/duplicated materials for " + purpose.label);
    }
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void house_kit_matches_committed_variant(GameTestHelper h) throws Exception {
    var player = player(h);
    var level = h.getLevel();
    var project = new BuildingProject();
    project.purpose = WorksitePurpose.HOUSE;
    project.houseDesign = HouseDesign.BIRCH_PORCH;
    project.owner = player.getUUID();
    project.totem = UUID.randomUUID();
    project.anchor = player.blockPosition().north(4);
    project.approved = true;
    WorldData.get(level).buildings.put(project.totem, project);
    try {
      var expected = new HashMap<>(project.remaining(level));
      expected.merge(Items.CHEST, 1, Integer::sum);
      run(h, player, "automatons kit house");
      h.assertTrue(expected.containsKey(Items.BIRCH_DOOR) && expected.equals(received(h, player, true)),
          "House kit differs from the confirmed Birch Porch");
    } finally {
      WorldData.get(level).buildings.remove(project.totem);
    }
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void friendly_names_spaces_quotes_and_aliases(GameTestHelper h) throws Exception {
    var p = player(h);
    for (String name : List.of("Wizard's Tower", "\"Wizard's Tower\"", "WIZARDS_TOWER", "wizard", "lumina", "luminariton_tower_courtyard")) {
      p.getInventory().clearContent();
      run(h, p, "automatons kit " + name);
      h.assertTrue(received(h, p, true).equals(TestingCommands.materials(h.getLevel(), WorksitePurpose.LUMINA)), "Name failed: " + name);
    }
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void full_creative_inventory_keeps_every_overflow_item(GameTestHelper h) throws Exception {
    var p = player(h); p.setGameMode(GameType.CREATIVE);
    for (int i=0;i<36;i++) p.getInventory().setItem(i, new ItemStack(Items.BEDROCK, 64));
    run(h, p, "automatons kit fishing_dock");
    var result = received(h, p, true);
    h.assertTrue(result.remove(Items.BEDROCK) == 36*64, "Changed existing inventory");
    h.assertTrue(result.equals(TestingCommands.materials(h.getLevel(), WorksitePurpose.FISH)), "Creative overflow lost");
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void partial_stacks_merge_without_loss(GameTestHelper h) throws Exception {
    var p = player(h);
    for (int i=0;i<36;i++) p.getInventory().setItem(i, new ItemStack(Items.BEDROCK, 64));
    p.getInventory().setItem(0, new ItemStack(Items.OAK_PLANKS, 63));
    run(h, p, "automatons kit farm");
    var result = received(h, p, true);
    h.assertTrue(p.getInventory().getItem(0).getCount()==64, "Did not fill partial stack");
    var expected = new HashMap<>(TestingCommands.materials(h.getLevel(), WorksitePurpose.FARM));
    expected.merge(Items.OAK_PLANKS, 63, Integer::sum); expected.put(Items.BEDROCK, 35*64);
    h.assertTrue(result.equals(expected), "Partial insertion lost/duplicated items"); h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void unauthorized_unknown_and_console_cannot_grant(GameTestHelper h) throws Exception {
    var p = player(h); var dispatcher = h.getLevel().getServer().getCommands().getDispatcher();
    boolean denied=false;
    try { dispatcher.execute("automatons kit farm", p.createCommandSourceStack().withPermission(0)); }
    catch (com.mojang.brigadier.exceptions.CommandSyntaxException expected) { denied=true; }
    h.assertTrue(denied, "Non-operator used kit");
    denied=false;
    try { run(h,p,"automatons kit nonexistent"); }
    catch (com.mojang.brigadier.exceptions.CommandSyntaxException expected) { denied=true; }
    h.assertTrue(denied, "Unknown building accepted");
    denied=false;
    try { dispatcher.execute("automatons kit farm", h.getLevel().getServer().createCommandSourceStack()); }
    catch (com.mojang.brigadier.exceptions.CommandSyntaxException expected) { denied=true; }
    h.assertTrue(denied && received(h,p,true).isEmpty(), "Console/invalid request granted items");
    h.succeed();
  }

  @GameTest(template="empty", timeoutTicks=40)
  public static void help_and_tab_completion_list_all_buildings(GameTestHelper h) throws Exception {
    var p = player(h); var dispatcher = h.getLevel().getServer().getCommands().getDispatcher();
    h.assertTrue(run(h,p,"automatons kit")==0 && received(h,p,true).isEmpty(), "Help granted a kit");
    var suggestions=dispatcher.getCompletionSuggestions(dispatcher.parse("automatons kit ",p.createCommandSourceStack().withPermission(2))).join();
    var names=suggestions.getList().stream().map(s->s.getText()).toList();
    h.assertTrue(names.containsAll(TestingCommands.keys()), "A building is missing from suggestions");
    h.succeed();
  }
}
