package dev.automatons;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.DynamicCommandExceptionType;
import java.util.*;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.items.ItemHandlerHelper;
import net.minecraftforge.items.wrapper.PlayerMainInvWrapper;

/** Explicit operator-only testing tools; no changes to projects or ordinary survival supplies. */
public final class TestingCommands {
  private static final Map<String, WorksitePurpose> NAMES = names();
  private static final DynamicCommandExceptionType UNKNOWN =
      new DynamicCommandExceptionType(
          name ->
              Component.literal(
                  "Unknown building '" + name + "'. Use /automatons kit for the list."));

  public static String key(WorksitePurpose purpose) {
    return switch (purpose) {
      case BUILDER -> "builder";
      case WAREHOUSE -> "runner";
      case FARM -> "farmer";
      case FISH -> "fisher";
      case RANCH -> "rancher";
      case LUMINA -> "wizard";
      case LUMBER -> "lumber";
      case LANDSCAPE -> "landscaper";
      case MINE -> "miner";
      case QUARRY -> "quarry";
      case CRAFT -> "crafter";
      case HUNT -> "hunter";
      case GUARD_TOWER -> "guard";
      case BRIDGE -> "bridge";
      case INFIRMARY -> "infirmary";
      case HOUSE -> "house";
      case PEDESTAL_HALL -> "pedestal_hall";
      default -> throw new IllegalArgumentException("No building");
    };
  }

  private static String normalize(String name) {
    return name.toLowerCase(Locale.ROOT)
        .replace("'", "")
        .replace("’", "")
        .replace("\"", "")
        .replace('_', ' ')
        .replace('-', ' ')
        .trim()
        .replaceAll("\\s+", " ");
  }

  private static Map<String, WorksitePurpose> names() {
    Map<String, WorksitePurpose> names = new LinkedHashMap<>();
    for (var purpose : WorksitePurpose.values()) {
      if (purpose == WorksitePurpose.UNCONFIGURED) continue;
      for (String name : List.of(key(purpose), purpose.label, purpose.name(), purpose.blueprint))
        names.put(normalize(name), purpose);
    }
    names.put("wizard", WorksitePurpose.LUMINA);
    names.put("wizard tower", WorksitePurpose.LUMINA);
    names.put("landscaper", WorksitePurpose.LANDSCAPE);
    names.put("landscaper shack", WorksitePurpose.LANDSCAPE);
    names.put("builder shed", WorksitePurpose.BUILDER);
    names.put("builders shed", WorksitePurpose.BUILDER);
    names.put("fishing hut", WorksitePurpose.FISH);
    return Collections.unmodifiableMap(names);
  }

  public static List<String> keys() {
    return Arrays.stream(WorksitePurpose.values())
        .filter(p -> p != WorksitePurpose.UNCONFIGURED)
        .map(TestingCommands::key)
        .toList();
  }

  @SubscribeEvent
  public static void register(RegisterCommandsEvent event) {
    event
        .getDispatcher()
        .register(
            Commands.literal("automatons")
                .then(WorkerTestCommands.speed())
                .then(WorkerTestCommands.teleport())
                .then(WorkerTestCommands.teleportHere())
                .then(WorkerTestCommands.professionSpeed("setlumberspeed", WorkerJob.LUMBERTON))
                .then(WorkerTestCommands.professionSpeed("setminingspeed", WorkerJob.MININGTON))
                .then(WorkerTestCommands.professionSpeed("quarryspeed", WorkerJob.QUARRYTON))
                .then(WorkerTestCommands.professionSpeed("setquarryspeed", WorkerJob.QUARRYTON))
                .then(
                    Commands.literal("kit")
                        .requires(source -> source.hasPermission(2))
                        .executes(
                            context -> {
                              context
                                  .getSource()
                                  .sendSuccess(
                                      () ->
                                          Component.literal(
                                              "Usage: /automatons kit <building>. Buildings: "
                                                  + String.join(", ", keys())),
                                      false);
                              return 0;
                            })
                        .then(
                            Commands.argument("building", StringArgumentType.greedyString())
                                .suggests(
                                    (context, builder) ->
                                        SharedSuggestionProvider.suggest(keys(), builder))
                                .executes(
                                    context ->
                                        give(
                                            context.getSource(),
                                            StringArgumentType.getString(context, "building")))))
                .then(
                    Commands.literal("oreregen")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> ore(context.getSource(), "start"))
                        .then(
                            Commands.literal("status").executes(c -> ore(c.getSource(), "status")))
                        .then(
                            Commands.literal("cancel").executes(c -> ore(c.getSource(), "cancel")))
                        .then(
                            Commands.literal("resume")
                                .executes(c -> ore(c.getSource(), "resume")))));
  }

  private static int ore(CommandSourceStack source, String action) {
    var level = source.getServer().overworld();
    var job = OreRegen.get(level);
    if (action.equals("start")) {
      UUID owner =
          source.getEntity() instanceof ServerPlayer player ? player.getUUID() : new UUID(0, 0);
      if (!job.start(level, owner)) {
        source.sendFailure(
            Component.literal(
                job.status() + " Use status, resume, or cancel; no duplicate sweep started."));
        return 0;
      }
      source.sendSuccess(
          () ->
              Component.literal(
                  "Started an ore-generation sweep of all already-generated Overworld chunks. It"
                      + " runs in the background. /automatons oreregen status shows progress;"
                      + " /automatons oreregen cancel stops it."),
          true);
    } else {
      if (action.equals("cancel")) job.cancel(level);
      if (action.equals("resume")) job.resume();
      source.sendSuccess(() -> Component.literal(job.status()), false);
    }
    return 1;
  }

  /** The full current blueprint bill, not a particular project's already-reduced shortage. */
  public static Map<Item, Integer> materials(ServerLevel level, WorksitePurpose purpose) {
    if (purpose == WorksitePurpose.UNCONFIGURED) throw new IllegalArgumentException("No building");
    Map<Item, Integer> bill =
        new LinkedHashMap<>(BuildingTemplate.load(level, purpose.blueprint).materials);
    bill.merge(Items.CHEST, 1, Integer::sum);
    bill.merge((purpose==WorksitePurpose.PEDESTAL_HALL ? Automatons.PEDESTAL : Automatons.TOTEM).get().asItem(), 1, Integer::sum);
    return bill;
  }

  private static int give(CommandSourceStack source, String name) throws CommandSyntaxException {
    ServerPlayer player = source.getPlayerOrException();
    WorksitePurpose purpose = NAMES.get(normalize(name));
    if (purpose == null) throw UNKNOWN.create(name);
    Map<Item, Integer> bill;
    boolean usesProject = purpose == WorksitePurpose.BRIDGE || purpose == WorksitePurpose.HOUSE;
    if (usesProject) {
      var project = WorldData.get(source.getLevel()).buildings.values().stream()
          .filter(p -> p.purpose == purpose && p.approved && !p.ready && Objects.equals(p.owner, player.getUUID()))
          .min(Comparator.comparingDouble(p -> p.anchor.distToCenterSqr(player.position()))).orElse(null);
      if (project == null) {
        source.sendFailure(Component.literal("Confirm a " + purpose.label + " plan first."));
        return 0;
      }
      bill = new LinkedHashMap<>(project.remaining(source.getLevel()));
      bill.merge(Items.CHEST, 1, Integer::sum);
    } else {
      bill = materials(source.getLevel(), purpose);
    }
    // Use a real inventory handler: Inventory.add may discard overflow in creative mode.
    var inventory = new PlayerMainInvWrapper(player.getInventory());
    int total = 0, dropped = 0;
    for (var entry : bill.entrySet()) {
      int remaining = entry.getValue();
      while (remaining > 0) {
        ItemStack stack =
            new ItemStack(entry.getKey(), Math.min(remaining, entry.getKey().getMaxStackSize()));
        remaining -= stack.getCount();
        total += stack.getCount();
        ItemStack overflow = ItemHandlerHelper.insertItemStacked(inventory, stack, false);
        if (!overflow.isEmpty()) {
          dropped += overflow.getCount();
          var entity =
              new ItemEntity(
                  player.serverLevel(), player.getX(), player.getY() + .5, player.getZ(), overflow);
          entity.setNoPickUpDelay();
          entity.setTarget(player.getUUID());
          player.serverLevel().addFreshEntity(entity);
        }
      }
    }
    player.getInventory().setChanged();
    player.containerMenu.broadcastChanges();
    int count = total, overflow = dropped;
    source.sendSuccess(
        () ->
            Component.literal(
                "Gave "
                    + purpose.label
                    + " kit: "
                    + count
                    + (usesProject ? " items for the nearest unfinished " + purpose.label + " and a construction chest.":" items, including a Totem and construction chest.")
                    + (overflow > 0
                        ? " Inventory full: " + overflow + " items dropped at your feet."
                        : "")
                    + " Put building materials in the Builder's Workshop supply chests."),
        false);
    return total;
  }

  private TestingCommands() {}
}
