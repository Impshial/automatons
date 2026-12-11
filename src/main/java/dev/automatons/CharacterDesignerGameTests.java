package dev.automatons;

import com.mojang.authlib.GameProfile;
import java.util.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_designer")
@PrefixGameTestTemplate(false)
public final class CharacterDesignerGameTests {
  private record Rig(Station site, FakePlayer p, WorkMenu menu) {}

  private static Rig rig(GameTestHelper h) {
    var pos = h.absolutePos(new BlockPos(3, 2, 3));
    h.getLevel().setBlock(pos, Automatons.PEDESTAL.get().defaultBlockState(), 3);
    var site = (Station) h.getLevel().getBlockEntity(pos);
    var p = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "Designer"));
    p.moveTo(Vec3.atBottomCenterOf(pos.south()));
    p.getInventory().clearContent();
    site.owner = p.getUUID();
    var menu = new WorkMenu(1, p.getInventory(), site, null);
    p.containerMenu = menu;
    return new Rig(site, p, menu);
  }

  @GameTest(template="empty",timeoutTicks=40)
  public static void legacy_eyes_persist_on_worker_item_and_pending_result(GameTestHelper h) {
    for(int eye=5;eye<=7;eye++) {
      var rig=rig(h);
      fill(rig,false,1);
      var pending=rig.site.pendingAppearance.save();
      var expected=WorkerAppearance.initial(129+eye);
      expected.putInt("EyeShape",0);
      var retired=expected.copy(); retired.putInt("EyeShape",eye);
      pending.put("Appearance",retired.copy()); pending.put("OriginalAppearance",retired.copy());
      rig.site.pendingAppearance.load(pending);
      var preview=rig.site.pendingAppearance.preview(rig.site).getOrCreateTag().getCompound("Automaton");
      h.assertTrue(preview.getCompound("Appearance").equals(expected)
          &&rig.site.pendingAppearance.original().equals(expected),"Pending or original eye "+eye);
      var worker=Automatons.LUMBERTON.get().create(h.getLevel());
      var portable=WorkerIdentity.portable(worker);
      portable.put("Appearance",retired.copy()); portable.put("OriginalAppearance",retired.copy());
      portable.putInt("Job",WorkerJob.QUARRYTON);
      WorkerNames.writeName(portable,"Quarryton");
      WorkerIdentity.apply(worker,WorkerIdentity.item(portable).getOrCreateTag().getCompound("Automaton"));
      h.assertTrue(worker.appearance().equals(expected) && worker.originalAppearance().equals(expected)
          && worker.getDisplayName().getString().equals("Quarryton") && worker.job()==WorkerJob.QUARRYTON,
          "Packed migration changed identity or style "+eye);
      var clone=Automatons.LUMBERTON.get().create(h.getLevel());
      clone.load(worker.saveWithoutId(new CompoundTag()));
      h.assertTrue(clone.appearance().equals(expected) && clone.originalAppearance().equals(expected),"Entity save/reload "+eye);
    }
    h.succeed();
  }

  private static void fill(Rig r, boolean guard, int count) {
    Item[] parts =
        guard
            ? new Item[] {
              Automatons.ARMORED_HEAD.get(),
              Automatons.ARMORED_ARM.get(),
              Automatons.ARMORED_BODY.get(),
              Automatons.ARMORED_ARM.get(),
              Automatons.ARMORED_LEG.get(),
              Automatons.ARMORED_LEG.get()
            }
            : new Item[] {
              Automatons.HEAD.get(),
              Automatons.ARM.get(),
              Automatons.BODY.get(),
              Automatons.ARM.get(),
              Automatons.LEG.get(),
              Automatons.LEG.get()
            };
    for (int i = 0; i < 6; i++) r.site.inventory.setStackInSlot(i, new ItemStack(parts[i], count));
    r.menu.broadcastChanges();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void sixth_component_rolls_once_without_identity_or_ledger(GameTestHelper h) {
    var r = rig(h);
    int ledger = Ledger.get(h.getLevel().getServer()).workers.size();
    fill(r, false, 1);
    var first = r.site.pendingAppearance.save();
    var preview = r.menu.getSlot(6).getItem().getOrCreateTag().getCompound("Automaton");
    h.assertTrue(
        preview.getCompound("Appearance").getInt("Silhouette") == 0 && preview.getInt("Job") == 0,
        "First preview is not Neutral/unassigned");
    for (int i = 0; i < 40; i++) r.menu.broadcastChanges();
    h.assertTrue(
        first.equals(r.site.pendingAppearance.save())
            && !preview.hasUUID("Id")
            && Ledger.get(h.getLevel().getServer()).workers.size() == ledger,
        "Refresh rolled or registered a preview");
    var saved = r.site.saveWithFullMetadata();
    r.site.load(saved);
    r.menu.broadcastChanges();
    h.assertTrue(first.equals(r.site.pendingAppearance.save()), "Reload rerolled pending assembly");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void blocked_shift_click_and_normal_pickup_transfer_exact_design(GameTestHelper h) {
    var r = rig(h);
    fill(r, false, 1);
    var appearance = r.site.pendingAppearance.appearance();
    var original = r.site.pendingAppearance.original();
    String name = r.site.pendingAppearance.name();
    for (int i = 0; i < 36; i++) r.p.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
    r.menu.quickMoveStack(r.p, 6);
    h.assertTrue(
        r.site.ready() && appearance.equals(r.site.pendingAppearance.appearance()),
        "Full inventory changed assembly");
    r.menu.clicked(6, 0, ClickType.PICKUP, r.p);
    var result = r.menu.getCarried().getOrCreateTag().getCompound("Automaton");
    h.assertTrue(
        appearance.equals(result.getCompound("Appearance"))
            && result.hasUUID("Id")
            && !r.site.ready(),
        "Normal pickup changed identity or failed to consume");
    var w = Automatons.LUMBERTON.get().create(h.getLevel());
    WorkerIdentity.apply(w, result);
    h.assertTrue(w.appearance().equals(appearance), "Deployment changed appearance");
    h.assertTrue(w.originalAppearance().equals(original), "Pickup lost crafted original");
    h.assertTrue(
        !name.isBlank() && w.getDisplayName().getString().equals(name),
        "Pending name changed on pickup");
    h.assertTrue(
        name.equals(Ledger.get(h.getLevel().getServer()).names.name(w.getUUID())),
        "Name reservation not transferred");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void stacked_assemblies_and_guard_swaps_never_inherit_drafts(GameTestHelper h) {
    var r = rig(h);
    fill(r, false, 2);
    var first = r.site.pendingAppearance.appearance();
    first.putInt("Silhouette", 2);
    r.site.pendingAppearance.commit(first);
    r.menu.quickMoveStack(r.p, 6);
    var next = r.site.pendingAppearance.appearance();
    h.assertTrue(
        next.getInt("Silhouette") == 0 && next.getLong("Seed") != first.getLong("Seed"),
        "Consecutive assembly reused appearance");
    fill(r, true, 1);
    var guard = r.menu.getSlot(6).getItem();
    h.assertTrue(
        guard.getOrCreateTag().getCompound("Automaton").getBoolean("Armored")
            && guard.getHoverName().getString().equals("Guardian")
            && r.site.pendingAppearance.appearance().isEmpty(),
        "Guard preview is ordinary");
    r.menu.beginDesign();
    h.assertTrue(r.menu.designSession == null, "Guard designer opened");
    r.site.inventory.setStackInSlot(0, new ItemStack(Automatons.HEAD.get()));
    r.menu.broadcastChanges();
    h.assertTrue(r.menu.getSlot(6).getItem().isEmpty(), "Mixed recipe preview accepted");
    fill(r, false, 1);
    h.assertTrue(
        r.site.pendingAppearance.appearance().getInt("Silhouette") == 0, "Guard draft leaked");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void reset_randomize_and_cancel_are_atomic_and_scoped(GameTestHelper h) {
    var r = rig(h);
    fill(r, false, 1);
    var original = r.site.pendingAppearance.appearance();
    r.menu.beginDesign();
    var draft = original.copy();
    WorkerAppearance.randomBody(draft, RandomSource.create(45));
    h.assertTrue(
        AppearanceActions.handle(
            r.p, new AppearanceActions.Save(1, r.menu.designSession, draft, new CompoundTag())),
        "Save rejected");
    var edited = r.site.pendingAppearance.appearance();
    h.assertTrue(
        r.site.pendingAppearance.original().equals(original), "Save overwrote crafted original");
    r.site.load(r.site.saveWithFullMetadata());
    r.menu.beginDesign();
    draft = r.site.pendingAppearance.original();
    h.assertTrue(draft.equals(original), "Reload changed original");
    r.menu.endDesign();
    h.assertTrue(
        r.site.pendingAppearance.appearance().equals(edited), "Cancel after Reset committed draft");
    r.menu.beginDesign();
    h.assertTrue(
        AppearanceActions.handle(
            r.p, new AppearanceActions.Save(1, r.menu.designSession, draft, new CompoundTag())),
        "Reset save rejected");
    h.assertTrue(
        r.site.pendingAppearance.appearance().equals(original),
        "Reset failed full-field comparison");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void randomizer_covers_every_editable_field_and_valid_bounds(GameTestHelper h) {
    Map<String, Set<String>> seen = new HashMap<>();
    for (String key : WorkerAppearance.BODY) seen.put(key, new HashSet<>());
    for (int i = 0; i < 200; i++) {
      var n = WorkerAppearance.initial(i);
      h.assertTrue(n.getInt("Silhouette") == 0, "Initial random frame not Neutral");
      var original = n.copy();
      WorkerAppearance.randomBody(n, RandomSource.create(i * 37L));
      WorkerAppearance.editBody(original, n);
      for (String key : WorkerAppearance.BODY) seen.get(key).add(n.get(key).toString());
    }
    for (var e : seen.entrySet())
      h.assertTrue(e.getValue().size() > 1, "Randomizer omitted " + e.getKey());
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void original_survives_legacy_migration_edits_entity_and_portable_reload(
      GameTestHelper h) {
    var r = rig(h);
    var m = live(r, h, 4);
    var w = m.worker;
    var before = w.appearance();
    var legacy = new CompoundTag();
    w.addAdditionalSaveData(legacy);
    legacy.remove("OriginalAppearance");
    var restored = Automatons.LUMBERTON.get().create(h.getLevel());
    restored.readAdditionalSaveData(legacy);
    h.assertTrue(
        restored.originalAppearance().equals(before),
        "Legacy fallback did not capture current appearance");
    var edited = before.copy();
    WorkerAppearance.randomAccessories(edited, RandomSource.create(99));
    restored.appearance(edited);
    var saved = new CompoundTag();
    restored.addAdditionalSaveData(saved);
    w.readAdditionalSaveData(saved);
    h.assertTrue(
        w.originalAppearance().equals(before), "Reload replaced original with edited accessory");
    WorkerIdentity.apply(restored, WorkerIdentity.portable(w));
    h.assertTrue(
        restored.originalAppearance().equals(before) && restored.appearance().equals(edited),
        "Portable lost original/current distinction");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void eye_art_masks_preserve_ids_openings_and_mirror_direction(GameTestHelper h) {
    h.assertTrue(
        WorkerAppearance.EYES.subList(0, 3).equals(List.of("Square", "Round", "Slit")),
        "Legacy IDs changed");
    h.assertTrue(WorkerAppearance.EYES.size() == 5, "Retired styles offered");
    for (int id = 5; id <= 7; id++) {
      var original = WorkerAppearance.initial(42L);
      original.putInt("EyeShape", id);
      var expected = original.copy();
      expected.putInt("EyeShape", 0);
      h.assertTrue(WorkerAppearance.migrated(original).equals(expected)
          && WorkerAppearance.value(original, "EyeShape") == 0, "Legacy eye migration changed other fields");
    }
    for (int shape : List.of(3, 4)) h.assertTrue(EyeArtwork.fixed(shape)
        && EyeArtwork.opening(shape, 1) == 3, "Fixed eye resized");
    for (int opening = 1; opening <= 3; opening++) {
      var mask = EyeArtwork.mask(1, opening, true, false);
      h.assertTrue(
          mask.length == (opening == 1 ? 1 : opening == 2 ? 3 : 6), "Round masks collapse");
      h.assertTrue(
          Arrays.stream(mask).anyMatch(row -> row.contains("C") && row.contains("W")),
          "Round pupil/whites missing");
    }
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void all_dyes_validate_without_changing_legacy_palette_or_guards(GameTestHelper h) {
    var n = WorkerAppearance.initial(0);
    h.assertTrue(
        WorkerDyes.IDS.size() == 16 && new HashSet<>(WorkerDyes.IDS).size() == 16, "Dye coverage");
    for (var id : WorkerDyes.IDS) {
      var draft = n.copy();
      draft.putString("EyeDye", id);
      WorkerAppearance.editBody(n, draft);
      draft = n.copy();
      draft.putString("GlassesDye", id);
      draft.putString("FlowerDye", id);
      WorkerAppearance.editAccessories(n, draft);
      for (var p : WorkerOutfits.professions())
        if (p.job() != WorkerJob.GUARDINGTON) {
          var wardrobe = new CompoundTag();
          var colors = new CompoundTag();
          for (var g : p.garments()) colors.putString(g.id(), id);
          wardrobe.put(p.id(), colors);
          WorkerAppearance.editWardrobe(new CompoundTag(), wardrobe, p.job());
        }
    }
    var legacy = n.copy();
    legacy.remove("EyeDye");
    legacy.putInt("EyeColor", 0);
    h.assertTrue(WorkerDyes.eyes(legacy) == 0xa86dde, "Legacy eye color changed");
    h.assertTrue(
        WorkerOutfits.profession(13).garments().stream()
            .noneMatch(g -> g.colors().contains("dye_white")),
        "Guard palette changed");
    h.succeed();
  }

  private static WorkMenu live(Rig r, GameTestHelper h, int job) {
    var w = Automatons.LUMBERTON.get().create(h.getLevel());
    w.owner = r.p.getUUID();
    w.homeId = r.site.identity;
    w.home = r.site.getBlockPos();
    w.homeDimension = h.getLevel().dimension().location().toString();
    w.moveTo(r.p.position());
    w.appearance(WorkerAppearance.initial(72));
    w.setJob(job);
    h.getLevel().addFreshEntity(w);
    var m = new WorkMenu(2, r.p.getInventory(), null, w);
    r.p.containerMenu = m;
    return m;
  }

  @GameTest(template = "empty", timeoutTicks = 60)
  public static void live_edit_pauses_resumes_and_rejects_body_and_stale_sessions(
      GameTestHelper h) {
    var r = rig(h);
    var m = live(r, h, 4);
    var w = m.worker;
    w.authorized = false;
    var body = w.appearance();
    var wardrobe = w.outfits.save();
    m.beginDesign();
    var token = m.designSession;
    h.assertTrue(w.isNoAi() && !w.authorized, "Designer did not temporarily pause");
    var during = new CompoundTag();
    w.addAdditionalSaveData(during);
    h.assertTrue(!during.getBoolean("NoAI"), "Transient edit pause persisted as NoAI");
    var draft = body.copy();
    draft.putInt("Silhouette", 1);
    h.assertTrue(
        !AppearanceActions.handle(r.p, new AppearanceActions.Save(2, token, draft, wardrobe)),
        "Deployed body edit accepted");
    draft = body.copy();
    WorkerAppearance.randomAccessories(draft, RandomSource.create(5));
    WorkerAppearance.randomWardrobe(wardrobe, 4, RandomSource.create(7));
    h.assertTrue(
        AppearanceActions.handle(r.p, new AppearanceActions.Save(2, token, draft, wardrobe)),
        "Live cosmetic save rejected");
    h.assertTrue(
        !w.isNoAi() && !w.authorized && w.appearance().equals(draft),
        "Prior pause state or preview lost");
    h.assertTrue(
        !AppearanceActions.handle(r.p, new AppearanceActions.Save(2, token, draft, wardrobe)),
        "Replayed token accepted");
    var saved = w.activeOutfit();
    w.setJob(1);
    w.setJob(4);
    h.assertTrue(saved.equals(w.activeOutfit()), "Profession color edits forgotten");
    m.beginDesign();
    w.setJob(5);
    h.assertTrue(!m.designValid(), "Changed profession session stayed valid");
    m.endDesign();
    m.beginDesign();
    r.p.containerMenu = r.p.inventoryMenu;
    w.tick();
    h.assertTrue(w.designerMenu == null && !w.isNoAi(), "Disconnect/menu loss left paused worker");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 40)
  public static void save_pack_seed_and_two_tracking_observers_preserve_appearance(
      GameTestHelper h) {
    var r = rig(h);
    var m = live(r, h, 4);
    var w = m.worker;
    var saved = new CompoundTag();
    w.addAdditionalSaveData(saved);
    var restored = Automatons.LUMBERTON.get().create(h.getLevel());
    restored.readAdditionalSaveData(saved);
    h.assertTrue(w.appearance().equals(restored.appearance()), "Entity save lost appearance");
    var a = Automatons.LUMBERTON.get().create(h.getLevel());
    var b = Automatons.LUMBERTON.get().create(h.getLevel());
    var buf = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
    try {
      new net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket(
              w.getId(), w.getEntityData().getNonDefaultValues())
          .write(buf);
      var packet = new net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket(buf);
      a.getEntityData().assignValues(packet.packedItems());
      b.getEntityData().assignValues(packet.packedItems());
    } finally {
      buf.release();
    }
    h.assertTrue(
        a.appearance().equals(w.appearance()) && b.appearance().equals(a.appearance()),
        "Two observers differ");
    var portable = WorkerIdentity.portable(w);
    WorkerIdentity.apply(restored, portable);
    h.assertTrue(restored.appearance().equals(w.appearance()), "Packing lost appearance");
    var twin = Automatons.LUMBERTON.get().create(h.getLevel());
    twin.appearance(w.appearance());
    twin.setJob(4);
    h.assertTrue(
        twin.activeOutfit().equals(w.activeOutfit()),
        "Cosmetic seed does not determine first wardrobe");
    saved.remove("Appearance");
    restored.readAdditionalSaveData(saved);
    h.assertTrue(restored.appearance().isEmpty(), "Legacy body was rerolled");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 50)
  public static void access_recipe_change_and_manual_pause_remain_authoritative(GameTestHelper h) {
    var r = rig(h);
    fill(r, false, 1);
    r.menu.beginDesign();
    var stale = r.menu.designSession;
    var draft = r.site.pendingAppearance.appearance();
    r.site.inventory.setStackInSlot(0, ItemStack.EMPTY);
    fill(r, false, 1);
    h.assertTrue(
        !AppearanceActions.handle(
            r.p, new AppearanceActions.Save(1, stale, draft, new CompoundTag())),
        "Invalidated assembly accepted stale edit");
    var m = live(r, h, 0);
    m.beginDesign();
    h.assertTrue(m.designSession == null, "Unassigned editor accepted");
    m.worker.setJob(4);
    m.worker.setNoAi(true);
    m.beginDesign();
    var before = m.worker.appearance();
    var original = m.worker.outfits.save();
    var edited = original.copy();
    WorkerAppearance.randomWardrobe(edited, 4, RandomSource.create(98));
    WorkerAppearance.randomAccessories(draft = before.copy(), RandomSource.create(43));
    var p = WorkerOutfits.profession(4);
    edited.getCompound(p.id()).putString(p.garments().get(0).id(), "invalid");
    h.assertTrue(
        !AppearanceActions.handle(
                r.p, new AppearanceActions.Save(2, m.designSession, draft, edited))
            && m.worker.appearance().equals(before)
            && m.worker.outfits.save().equals(original),
        "Invalid color partially committed");
    m.endDesign();
    h.assertTrue(m.worker.isNoAi(), "Cancel removed existing NoAI");
    m.worker.owner = UUID.randomUUID();
    m.beginDesign();
    h.assertTrue(m.designSession == null, "Foreign editor accepted");
    h.succeed();
  }

  @GameTest(template = "empty", timeoutTicks = 220)
  public static void shortest_and_tallest_stocky_workers_walk_through_standard_door(
      GameTestHelper h) {
    var l = h.getLevel();
    var workers = new ArrayList<Lumberton>();
    var destinations = new ArrayList<BlockPos>();
    for (int i = 0; i < 2; i++) {
      var start = new BlockPos(8800 + i * 12, 120, 8800);
      for (int cx = (start.getX() - 3) >> 4; cx <= (start.getX() + 3) >> 4; cx++)
        for (int cz = (start.getZ() - 2) >> 4; cz <= (start.getZ() + 10) >> 4; cz++)
          l.setChunkForced(cx, cz, true);
      for (var pos : BlockPos.betweenClosed(start.offset(-2, -1, -1), start.offset(2, 3, 9)))
        l.setBlock(
            pos,
            pos.getY() == 119 || pos.getY() == 122 || pos.getX() != start.getX()
                ? net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()
                : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
            18);
      var door = start.south(3);
      var state =
          net.minecraft.world.level.block.Blocks.OAK_DOOR
              .defaultBlockState()
              .setValue(
                  net.minecraft.world.level.block.DoorBlock.FACING,
                  net.minecraft.core.Direction.SOUTH);
      l.setBlock(door, state, 3);
      l.setBlock(
          door.above(),
          state.setValue(
              net.minecraft.world.level.block.DoorBlock.HALF,
              net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER),
          3);
      var w = Automatons.LUMBERTON.get().create(l);
      w.owner = UUID.randomUUID();
      w.setJob(4);
      w.operating(200000);
      var n = WorkerAppearance.initial(i);
      n.putInt("Height", i * 4);
      n.putInt("Build", 2);
      w.appearance(n);
      w.moveTo(Vec3.atBottomCenterOf(start));
      w.setOnGround(true);
      var vanilla = Automatons.LUMBERTON.get().create(l);
      h.assertTrue(
          w.getBbWidth() == vanilla.getBbWidth() && w.getBbHeight() == vanilla.getBbHeight(),
          "Appearance changed collision");
      var target = start.south(7);
      h.assertTrue(
          w.getNavigation().moveTo(w.getNavigation().createPath(target,0),1),
          "Door route unavailable");
      workers.add(w);
      destinations.add(target);
    }
    h.onEachTick(
        () -> {
          boolean complete = true;
          for (int i = 0; i < workers.size(); i++) {
            var w = workers.get(i);
            var goal=destinations.get(i);
            if(w.distanceToSqr(Vec3.atBottomCenterOf(goal))<1) continue;
            w.tickCount++;
            w.doors.tick();
            if(w.getNavigation().isDone()) w.getNavigation().moveTo(w.getNavigation().createPath(goal,0),1);
            w.getNavigation().tick();
            w.getMoveControl().tick();
            w.travel(new Vec3(w.xxa, w.yya, w.zza));
            complete &= w.distanceToSqr(Vec3.atBottomCenterOf(destinations.get(i))) < 1;
          }
          if (complete) h.succeed();
          else if(h.getTick()==215) h.fail("Door traversal "+workers.stream().map(w -> w.position()+" "+w.getNavigation().isDone()).toList());
        });
  }
}
