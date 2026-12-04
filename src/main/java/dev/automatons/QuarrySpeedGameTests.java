package dev.automatons;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_quarry_revision")
@PrefixGameTestTemplate(false)
public final class QuarrySpeedGameTests {
  static Lumberton worker(GameTestHelper h, int job, String name) {
    var w =
        (job == WorkerJob.GUARDINGTON ? Automatons.GUARDINGTON.get() : Automatons.LUMBERTON.get())
            .create(h.getLevel());
    w.setJob(job);
    w.setNoAi(true);
    w.setPos(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3, 5, 3))));
    h.getLevel().addFreshEntity(w);
    w.setCustomName(Component.literal(name));
    return w;
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void collective_commands_apply_without_player_aim_and_named_override_wins(
      GameTestHelper h) throws Exception {
    var server = h.getLevel().getServer();
    var dispatcher = server.getCommands().getDispatcher();
    var source = server.createCommandSourceStack().withPermission(2);
    var ledger = Ledger.get(server);
    var before = new HashMap<>(ledger.testSpeeds);
    long revision = ledger.speedRevision;
    try {
      Map<String, Integer> commands =
          Map.of(
              "setquarryspeed",
              WorkerJob.QUARRYTON,
              "setlumberspeed",
              WorkerJob.LUMBERTON,
              "setminingspeed",
              WorkerJob.MININGTON);
      for (var entry : commands.entrySet()) {
        var a = worker(h, entry.getValue(), "SpeedAlpha" + entry.getValue());
        var b = worker(h, entry.getValue(), "SpeedBeta" + entry.getValue());
        var runner = worker(h, WorkerJob.RUNNERTON, "OtherSpeed" + entry.getValue());
        for (int speed = 1; speed <= 5; speed++) {
          h.assertTrue(
              dispatcher.execute("automatons " + entry.getKey() + " " + speed, source) == 1,
              "Group command failed");
          h.assertTrue(
              a.speed.setting() == speed && b.speed.setting() == speed, "Group missed worker");
          h.assertTrue(
              a.getAttributeValue(Attributes.MOVEMENT_SPEED)
                  == Balance.WALK.get() * (1 << (speed - 1)),
              "Movement rate wrong");
          h.assertTrue(a.mining.miningDuration(32) == 32 / (1 << (speed - 1)), "Work rate wrong");
          h.assertTrue(runner.speed.setting() == 1, "Another profession changed");
        }
        CompoundTag stale = new CompoundTag();
        a.addAdditionalSaveData(stale);
        dispatcher.execute(
            "automatons setspeed "
                + StringArgumentType.escapeIfRequired(a.getName().getString())
                + " 2",
            source);
        h.assertTrue(
            a.speed.setting() == 2 && b.speed.setting() == 5, "Named override changed group");
        dispatcher.execute("automatons " + entry.getKey() + " 3", source);
        h.assertTrue(a.speed.setting() == 3, "Later collective command did not replace override");
        var loaded = Automatons.LUMBERTON.get().create(h.getLevel());
        loaded.readAdditionalSaveData(stale);
        h.assertTrue(loaded.speed.setting() == 3, "Unloaded worker missed collective update");
        var fresh = worker(h, entry.getValue(), "NewSpeed" + entry.getValue());
        h.assertTrue(fresh.speed.setting() == 3, "New worker missed collective setting");
        WorkerIdentity.apply(loaded, WorkerIdentity.portable(a));
        h.assertTrue(loaded.speed.setting() == 3, "Packing lost effective speed");
      }
      dispatcher.execute("automatons quarryspeed 1", source);
      h.assertTrue(
          ledger.testSpeeds.get(WorkerJob.QUARRYTON).setting() == 1, "Old command alias failed");
      var restored = Ledger.load(ledger.save(new CompoundTag()));
      h.assertTrue(
          restored.testSpeeds.equals(ledger.testSpeeds)
              && restored.speedRevision == ledger.speedRevision,
          "World settings lost on reload");
    } finally {
      ledger.testSpeeds.clear();
      ledger.testSpeeds.putAll(before);
      ledger.speedRevision = revision;
      for (var level : server.getAllLevels())
        for (var entity : level.getAllEntities())
          if (entity instanceof Lumberton worker) worker.speed.updateMovement();
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void named_speed_all_jobs_quotes_completion_validation_and_persistence(
      GameTestHelper h) throws Exception {
    var server = h.getLevel().getServer();
    var d = server.getCommands().getDispatcher();
    var source = server.createCommandSourceStack().withPermission(2);
    for (int job = 0; job <= 14; job++) {
      var w = worker(h, job, "NamedSpeed" + job);
      for (int speed = 1; speed <= 5; speed++) {
        d.execute(
            "automatons setspeed "
                + StringArgumentType.escapeIfRequired(w.getName().getString())
                + " "
                + speed,
            source);
        h.assertTrue(w.speed.setting() == speed, "Named command failed profession " + job);
        double normal = job == WorkerJob.RUNNERTON ? Balance.RUNNER_WALK.get() : Balance.WALK.get();
        h.assertTrue(
            w.getAttributeValue(Attributes.MOVEMENT_SPEED) == normal * w.speed.multiplier(),
            "Profession base speed lost");
      }
      CompoundTag saved = new CompoundTag();
      w.addAdditionalSaveData(saved);
      var restored = (Lumberton) w.getType().create(h.getLevel());
      restored.readAdditionalSaveData(saved);
      h.assertTrue(restored.speed.setting() == 5, "Entity reload lost rate");
      WorkerIdentity.apply(restored, WorkerIdentity.portable(w));
      h.assertTrue(restored.speed.setting() == 5, "Packed worker lost rate");
      d.execute(
          "automatons setspeed "
              + StringArgumentType.escapeIfRequired(w.getName().getString())
              + " 1",
          source);
      h.assertTrue(w.speed.multiplier() == 1, "Reset failed");
    }
    var special = worker(h, WorkerJob.LUMBERTON, "Émile the \"Miner\"");
    String input = "automatons setspeed Ém";
    var suggestions = d.getCompletionSuggestions(d.parse(input, source)).join().getList();
    String expected = StringArgumentType.escapeIfRequired(special.getName().getString());
    var named = suggestions.stream().filter(s -> s.getText().equals(expected)).findFirst();
    h.assertTrue(named.isPresent(), "Prefix completion failed");
    d.execute(named.get().apply(input) + " 4", source);
    h.assertTrue(special.speed.setting() == 4, "Quoted accented name did not round trip");
    var a = worker(h, WorkerJob.LUMBERTON, "DuplicateSpeed");
    var b = worker(h, WorkerJob.LUMBERTON, "DuplicateSpeed");
    input = "automatons setspeed DuplicateS";
    suggestions = d.getCompletionSuggestions(d.parse(input, source)).join().getList();
    h.assertTrue(suggestions.size() == 2, "Duplicate names not distinguished");
    rejects(h, () -> d.execute("automatons setspeed DuplicateSpeed 5", source));
    d.execute(suggestions.get(0).apply(input) + " 5", source);
    h.assertTrue(
        (a.speed.setting() == 5) != (b.speed.setting() == 5), "Ambiguous name changed two workers");
    for (String value : List.of("0", "6", "-1", "2.5"))
      rejects(h, () -> d.execute("automatons setspeed Missing " + value, source));
    rejects(h, () -> d.execute("automatons setspeed Missing 3", source));
    rejects(h, () -> d.execute("automatons setspeed Missing 3", source.withPermission(0)));
    for (String command :
        List.of("quarryspeed", "setquarryspeed", "setlumberspeed", "setminingspeed")) {
      rejects(h, () -> d.execute("automatons " + command + " 6", source));
      rejects(h, () -> d.execute("automatons " + command + " 5", source.withPermission(0)));
    }
    var legacy = worker(h, WorkerJob.QUARRYTON, "LegacySpeed");
    CompoundTag n = new CompoundTag(), mining = new CompoundTag();
    mining.putInt("QuarryTestSpeed", 4);
    n.put("Mining", mining);
    legacy.speed.load(n);
    h.assertTrue(legacy.speed.setting() == 4, "0.17.7 setting lost");
    legacy.speed.load(new CompoundTag());
    h.assertTrue(legacy.speed.setting() == 1, "Old saves do not default to normal");
    h.succeed();
  }

  interface Action {
    void run() throws Exception;
  }

  static void rejects(GameTestHelper h, Action action) throws Exception {
    boolean denied = false;
    try {
      action.run();
    } catch (CommandSyntaxException expected) {
      denied = true;
    }
    h.assertTrue(denied, "Invalid command was accepted");
  }
}
