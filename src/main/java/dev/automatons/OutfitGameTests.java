package dev.automatons;

import io.netty.buffer.Unpooled;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_outfits")
@PrefixGameTestTemplate(false)
public final class OutfitGameTests {
  private static Lumberton worker(GameTestHelper h, int job) {
    var w = (job == 13 ? Automatons.GUARDINGTON : Automatons.LUMBERTON).get().create(h.getLevel());
    w.setNoAi(true);
    h.assertTrue(w.setJob(job), "Assignment rejected");
    return w;
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void every_profession_rolls_each_garment_independently(GameTestHelper h) {
    h.assertTrue(WorkerOutfits.professions().size() == 15, "Profession coverage changed");
    for (int job = 1; job <= WorkerJob.HEALERTON; job++) {
      var spec = WorkerOutfits.profession(job);
      h.assertTrue(spec != null, "Missing job " + job);
      var memory = new WorkerOutfits();
      var expected = RandomSource.create(1827);
      var look = memory.activate(job, RandomSource.create(1827)).getCompound("Garments");
      for (var g : spec.garments())
        h.assertTrue(
            look.getString(g.id())
                .equals(
                    job == WorkerJob.GUARDINGTON
                        ? g.colors().get(expected.nextInt(g.colors().size()))
                        : WorkerDyes.random(expected)),
            "Not independently rolled: " + spec.id() + "/" + g.id());
      var w = worker(h, job);
      h.assertTrue(!w.outfitColors().isEmpty(), "Missing synced rendering colors " + job);
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void cosmetic_rolls_do_not_change_worker_behavior_rng(GameTestHelper h) {
    var w = worker(h, 0);
    w.getRandom().setSeed(4782);
    var control = RandomSource.create(4782);
    w.refreshOutfit();
    w.setJob(5);
    w.setJob(1);
    w.setJob(5);
    h.assertTrue(w.getRandom().nextLong() == control.nextLong(), "Clothing consumed AI randomness");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void farm_palette_has_many_independent_combinations(GameTestHelper h) {
    Set<String> hats = new HashSet<>(),
        shirts = new HashSet<>(),
        overalls = new HashSet<>(),
        combinations = new HashSet<>();
    for (int seed = 0; seed < 256; seed++) {
      var g = new WorkerOutfits().activate(5, RandomSource.create(seed)).getCompound("Garments");
      hats.add(g.getString("hat"));
      shirts.add(g.getString("shirt"));
      overalls.add(g.getString("overalls"));
      combinations.add(g.toString());
    }
    h.assertTrue(
        hats.containsAll(WorkerDyes.IDS)
            && shirts.containsAll(WorkerDyes.IDS)
            && overalls.containsAll(WorkerDyes.IDS)
            && combinations.size() > 200,
        "Farm outfit diversity missing");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void real_site_reassignment_and_job_return_preserve_colors(GameTestHelper h) {
    var w = worker(h, 0);
    w.owner = UUID.randomUUID();
    Station[] sites = new Station[3];
    for (int i = 0; i < 3; i++) {
      var pos = h.absolutePos(new BlockPos(2 + i * 3, 2, 2));
      h.getLevel().setBlock(pos, Automatons.TOTEM.get().defaultBlockState(), 3);
      sites[i] = (Station) h.getLevel().getBlockEntity(pos);
      sites[i].owner = w.owner;
      sites[i].purpose = i == 2 ? WorksitePurpose.LUMBER : WorksitePurpose.FARM;
    }
    w.assign(sites[0]);
    var farm = w.activeOutfit();
    h.assertTrue(w.job() == 5 && !farm.isEmpty(), "First farm assignment failed");
    w.assign(sites[1]);
    h.assertTrue(w.activeOutfit().equals(farm), "Different farm rerolled outfit");
    w.assign(sites[2]);
    var lumber = w.activeOutfit();
    h.assertTrue(w.job() == 1 && !lumber.equals(farm), "Lumber assignment missing");
    w.assign(sites[0]);
    h.assertTrue(w.activeOutfit().equals(farm), "Returning farm rerolled outfit");
    w.setJob(0);
    h.assertTrue(
        w.activeOutfit().isEmpty() && w.outfitColors().isEmpty(), "Idle appearance changed");
    w.setJob(1);
    h.assertTrue(w.activeOutfit().equals(lumber), "Unassigned lost outfit memory");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void entity_reload_and_portable_identity_preserve_all_outfits(GameTestHelper h) {
    var w = worker(h, 5);
    var farm = w.activeOutfit();
    w.setJob(1);
    var lumber = w.activeOutfit();
    var saved = new CompoundTag();
    w.addAdditionalSaveData(saved);
    var restored = worker(h, 0);
    restored.readAdditionalSaveData(saved);
    h.assertTrue(
        restored.outfits.save().equals(w.outfits.save()) && restored.activeOutfit().equals(lumber),
        "Entity reload lost memory");
    var item = WorkerIdentity.item(WorkerIdentity.portable(restored));
    var redeployed = worker(h, 0);
    WorkerIdentity.apply(redeployed, item.getTag().getCompound("Automaton"));
    redeployed.setJob(5);
    h.assertTrue(redeployed.activeOutfit().equals(farm), "Packed redeploy lost farm colors");
    redeployed.setJob(1);
    h.assertTrue(redeployed.activeOutfit().equals(lumber), "Packed redeploy lost lumber colors");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void legacy_save_rolls_once_and_obsolete_garments_preserve_other_choices(
      GameTestHelper h) {
    var w = worker(h, 5);
    var saved = new CompoundTag();
    w.addAdditionalSaveData(saved);
    saved.remove("Outfits");
    w.readAdditionalSaveData(saved);
    var migrated = w.activeOutfit();
    var updated = new CompoundTag();
    w.addAdditionalSaveData(updated);
    w.readAdditionalSaveData(updated);
    h.assertTrue(w.activeOutfit().equals(migrated), "Migrated save rerolled");
    var memory = updated.getCompound("Outfits");
    var farm = memory.getCompound("farmington");
    String shirt = farm.getString("shirt"), overalls = farm.getString("overalls");
    farm.putString("hat", "removed_color");
    farm.remove("boots");
    w.readAdditionalSaveData(updated);
    var fixed = w.activeOutfit().getCompound("Garments");
    h.assertTrue(
        fixed.getString("shirt").equals(shirt) && fixed.getString("overalls").equals(overalls),
        "Migration rerolled unrelated garments");
    h.assertTrue(
        fixed.getString("hat").equals("tan") && fixed.getString("boots").equals("brown"),
        "Missing/obsolete fallback failed");
    h.succeed();
  }

  private static void receive(Lumberton source, boolean initial, Lumberton... recipients) {
    var buffer = new FriendlyByteBuf(Unpooled.buffer());
    try {
      new ClientboundSetEntityDataPacket(
              source.getId(),
              initial
                  ? source.getEntityData().getNonDefaultValues()
                  : source.getEntityData().packDirty())
          .write(buffer);
      var packet = new ClientboundSetEntityDataPacket(buffer);
      for (var recipient : recipients) recipient.getEntityData().assignValues(packet.packedItems());
    } finally {
      buffer.release();
    }
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void tracking_packet_roundtrip_and_job_changes_agree_for_two_observers(
      GameTestHelper h) {
    var source = worker(h, 5);
    var a = Automatons.LUMBERTON.get().create(h.getLevel());
    var late = Automatons.LUMBERTON.get().create(h.getLevel());
    receive(source, true, a, late);
    source.getEntityData().packDirty();
    h.assertTrue(
        a.activeOutfit().equals(source.activeOutfit())
            && a.outfitColors().equals(late.outfitColors()),
        "Late tracking diverged");
    source.setJob(1);
    receive(source, false, a, late);
    h.assertTrue(
        a.job() == 1
            && a.activeOutfit().equals(source.activeOutfit())
            && late.outfitColors().equals(source.outfitColors()),
        "Job update differs");
    source.setJob(0);
    receive(source, false, a);
    h.assertTrue(a.outfitColors().isEmpty(), "Stale outfit after unassignment");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void failed_equipment_assignment_does_not_create_or_replace_an_outfit(
      GameTestHelper h) {
    var w = worker(h, 5);
    var before = w.outfits.save();
    for (int i = 0; i < w.cargo.getSlots(); i++)
      w.cargo.setStackInSlot(i, new ItemStack(Items.COBBLESTONE, 64));
    w.tools.setStackInSlot(0, new ItemStack(Items.DIAMOND_HOE));
    h.assertTrue(
        !w.setJob(1) && w.job() == 5 && before.equals(w.outfits.save()),
        "Rejected assignment modified appearance");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 30)
  public static void armor_identity_and_functional_parts_remain_separate(GameTestHelper h) {
    var guard = worker(h, 13);
    var look = guard.activeOutfit();
    var packed = WorkerIdentity.portable(guard);
    var restored = worker(h, 13);
    WorkerIdentity.apply(restored, packed);
    h.assertTrue(
        restored.activeOutfit().equals(look) && !guard.setJob(5),
        "Armored identity or outfit changed");
    var colors = guard.outfitColors();
    h.assertTrue(
        !colors.containsKey("guard_core")
            && !colors.containsKey("guard_chestplate")
            && !colors.containsKey("guard_head"),
        "Functional armor/body recolored");
    var miner = worker(h, 2);
    h.assertTrue(
        !miner.outfitColors().containsKey("miner_lamp")
            && !miner.outfitColors().containsKey("miner_knee_r"),
        "Lamp or metal recolored");
    h.succeed();
  }
}
