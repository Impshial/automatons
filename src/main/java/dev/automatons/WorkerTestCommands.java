package dev.automatons;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.exceptions.SimpleCommandExceptionType;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** Named testing commands share selection and Minecraft's quoted-string completion. */
public final class WorkerTestCommands {
  public static LiteralArgumentBuilder<CommandSourceStack> professionSpeed(String name, int job) {
    return Commands.literal(name)
        .requires(s -> s.hasPermission(2))
        .then(
            Commands.argument("speed", IntegerArgumentType.integer(1, 5))
                .suggests(
                    (c, b) -> SharedSuggestionProvider.suggest(List.of("1", "2", "3", "4", "5"), b))
                .executes(
                    c -> {
                      int speed = IntegerArgumentType.getInteger(c, "speed");
                      Ledger ledger = Ledger.get(c.getSource().getServer());
                      ledger.testSpeeds.put(
                          job, new Ledger.TestSpeed(speed, ++ledger.speedRevision));
                      ledger.setDirty();
                      for (Lumberton worker : workers(c.getSource()))
                        if (worker.job() == job) worker.speed.updateMovement();
                      c.getSource()
                          .sendSuccess(
                              () ->
                                  Component.literal(
                                      "All "
                                          + WorkerJob.name(job)
                                          + "s speed: "
                                          + speed
                                          + " ("
                                          + (1 << (speed - 1))
                                          + "x walking and work)."),
                              false);
                      return 1;
                    }));
  }

  public static LiteralArgumentBuilder<CommandSourceStack> speed() {
    return Commands.literal("setspeed")
        .requires(s -> s.hasPermission(2))
        .then(
            Commands.argument("automaton", StringArgumentType.string())
                .suggests((c, b) -> suggest(c.getSource(), b))
                .then(
                    Commands.argument("speed", IntegerArgumentType.integer(1, 5))
                        .suggests(
                            (c, b) ->
                                SharedSuggestionProvider.suggest(
                                    List.of("1", "2", "3", "4", "5"), b))
                        .executes(
                            c -> {
                              Lumberton worker =
                                  find(c.getSource(), StringArgumentType.getString(c, "automaton"));
                              worker.speed.set(IntegerArgumentType.getInteger(c, "speed"));
                              WorkerIdentity.update(worker, "Deployed");
                              c.getSource()
                                  .sendSuccess(
                                      () ->
                                          Component.literal(
                                              worker.getName().getString()
                                                  + " speed: "
                                                  + worker.speed.setting()
                                                  + " ("
                                                  + worker.speed.multiplier()
                                                  + "x walking and work)."),
                                      false);
                              return 1;
                            })));
  }

  public static LiteralArgumentBuilder<CommandSourceStack> teleport() {
    return Commands.literal("tp")
        .requires(s -> s.hasPermission(2))
        .then(
            Commands.argument("automaton", StringArgumentType.string())
                .suggests((c, b) -> suggest(c.getSource(), b))
                .executes(
                    c ->
                        teleport(
                            c.getSource(),
                            find(c.getSource(), StringArgumentType.getString(c, "automaton")))));
  }

  public static LiteralArgumentBuilder<CommandSourceStack> teleportHere() {
    return Commands.literal("tphere")
        .requires(s -> s.hasPermission(2))
        .then(Commands.argument("automaton", StringArgumentType.string())
            .suggests((c, b) -> suggest(c.getSource(), b))
            .executes(c -> {
              var source = c.getSource();
              var player = source.getPlayerOrException();
              var worker = find(source, StringArgumentType.getString(c, "automaton"));
              var level = player.serverLevel();
              var destination = player.position();
              var body = worker.getDimensions(net.minecraft.world.entity.Pose.STANDING).makeBoundingBox(destination);
              if (!level.getWorldBorder().isWithinBounds(body)
                  || level.getBlockCollisions(worker, body).iterator().hasNext())
                throw error("There is too little room here for this automaton.");
              return move(source, worker, level, destination, "Teleported to player",
                  " teleported to " + player.getName().getString() + ".");
            }));
  }

  private static List<Lumberton> workers(CommandSourceStack source) {
    List<Lumberton> result = new ArrayList<>();
    for (ServerLevel level : source.getServer().getAllLevels())
      for (var e : level.getAllEntities())
        if (e instanceof Lumberton w && w.isAlive() && !w.packing) result.add(w);
    result.sort(Comparator.comparing(w -> w.getName().getString(), String.CASE_INSENSITIVE_ORDER));
    return result;
  }

  private static String label(Lumberton worker, List<Lumberton> workers) {
    String name = worker.getName().getString();
    return workers.stream().filter(w -> w.getName().getString().equalsIgnoreCase(name)).count() > 1
        ? name + " [" + worker.getUUID() + "]"
        : name;
  }

  private static CompletableFuture<Suggestions> suggest(
      CommandSourceStack source, SuggestionsBuilder builder) {
    String remaining = builder.getRemainingLowerCase();
    if (remaining.startsWith("\"")) remaining = remaining.substring(1);
    var workers = workers(source);
    for (Lumberton worker : workers) {
      String label = label(worker, workers);
      if (SharedSuggestionProvider.matchesSubStr(remaining, label.toLowerCase(Locale.ROOT)))
        builder.suggest(
            StringArgumentType.escapeIfRequired(label),
            Component.literal(
                WorkerJob.name(worker.job())
                    + " — "
                    + worker.level().dimension().location()
                    + " "
                    + worker.blockPosition().toShortString()));
    }
    return builder.buildFuture();
  }

  private static Lumberton find(CommandSourceStack source, String name)
      throws CommandSyntaxException {
    var workers = workers(source);
    var matches =
        workers.stream()
            .filter(
                w ->
                    w.getName().getString().equalsIgnoreCase(name)
                        || label(w, workers).equalsIgnoreCase(name))
            .toList();
    if (matches.isEmpty())
      throw error("No loaded automaton named '" + name + "'. Move near it and try again.");
    if (matches.size() != 1)
      throw error(
          "Multiple automatons named '"
              + name
              + "'. Choose an entry with its ID from autocomplete.");
    return matches.get(0);
  }

  private static CommandSyntaxException error(String text) {
    return new SimpleCommandExceptionType(Component.literal(text)).create();
  }

  private static int teleport(CommandSourceStack source, Lumberton worker)
      throws CommandSyntaxException {
    BlockPos totem = worker.isGuard() ? worker.guarding.sitePos : worker.totem;
    UUID id = worker.isGuard() ? worker.guarding.site : worker.totemId;
    if (totem == null || id == null) throw error("This automaton has no assigned totem.");
    ServerLevel level = (ServerLevel) worker.level();
    if (!worker.isGuard() && !worker.totemDimension.isEmpty()) {
      level = null;
      for (ServerLevel candidate : source.getServer().getAllLevels())
        if (candidate.dimension().location().toString().equals(worker.totemDimension))
          level = candidate;
    }
    if (level == null || !level.hasChunkAt(totem))
      throw error("Totem is unloaded. Move near its building and try again.");
    if (!(level.getBlockEntity(totem) instanceof Station site)
        || !site.isTotem()
        || !site.identity.equals(id)) throw error("Assigned totem no longer exists.");
    BuildingProject project = site.project();
    if (project == null || !project.ready) throw error("Totem building is not complete.");
    Vec3 destination = landing(worker, level, project, totem);
    if (destination == null)
      throw error(
          "No clear indoor space beside the totem. Clear floor space and headroom.");
    return move(source, worker, level, destination, "Teleported to assigned totem", " teleported to its totem.");
  }

  private static int move(CommandSourceStack source, Lumberton worker, ServerLevel level,
      Vec3 destination, String activity, String message) throws CommandSyntaxException {
    if (worker.designerMenu != null) worker.designerMenu.endDesign();
    worker.stopRiding();
    worker.suspendWork();
    worker.mining.cancelTravel();
    worker.elevatorExit = null;
    worker.resetWorkPath();
    ((WorkerMoveControl) worker.getMoveControl()).stop();
    worker.setDeltaMovement(Vec3.ZERO);
    worker.fallDistance = 0;
    if (!worker.teleportTo(
        level,
        destination.x,
        destination.y,
        destination.z,
        Set.of(),
        worker.getYRot(),
        worker.getXRot())) throw error("Could not teleport this automaton.");
    if (!(level.getEntity(worker.getUUID()) instanceof Lumberton arrived))
      throw error("Automaton did not arrive at the destination.");
    arrived.state(activity);
    WorkerIdentity.update(arrived, "Deployed");
    source.sendSuccess(
        () -> Component.literal(arrived.getName().getString() + message),
        false);
    return 1;
  }

  private static Vec3 landing(
      Lumberton worker, ServerLevel level, BuildingProject project, BlockPos totem) {
    var bounds = project.bounds(level);
    var candidates =
        BlockPos.betweenClosedStream(totem.offset(-4, 0, -4), totem.offset(4, 0, 4))
            .map(BlockPos::immutable)
            .sorted(Comparator.comparingDouble(totem::distSqr))
            .toList();
    for (BlockPos p : candidates) {
      Vec3 point = Vec3.atBottomCenterOf(p);
      var box = worker.getDimensions(worker.getPose()).makeBoundingBox(point);
      if (!bounds.contains(point)
          || !level.hasChunkAt(p)
          || !MiningRules.supported(level, p)
          || !level.getFluidState(p).isEmpty()
          || !level.getFluidState(p.above()).isEmpty()
          || !level.noCollision(worker, box)
          || !level
              .getEntitiesOfClass(LivingEntity.class, box, e -> e != worker && e.isAlive())
              .isEmpty()) continue;
      // A project can include an outdoor yard or pit. Require its actual roof above this spot.
      for (int y = p.getY() + 2; y < bounds.maxY; y++) {
        BlockPos roof = p.atY(y);
        if (!level.getBlockState(roof).getCollisionShape(level, roof).isEmpty()) return point;
      }
    }
    return null;
  }

  private WorkerTestCommands() {}
}
