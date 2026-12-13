package dev.automatons;

import dev.luminancy.LuminaHarvest;
import java.util.*;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.*;
import net.minecraftforge.gametest.*;
import net.minecraftforge.common.util.FakePlayerFactory;

@GameTestHolder("automatons_maintenance")
@PrefixGameTestTemplate(false)
public final class FarmPersistenceGameTests {
  @GameTest(template="empty",timeoutTicks=40)
  public static void broken_farmland_forgets_soil_strip_replant_and_claim_after_reload(GameTestHelper h) {
    var s=site(h);choose(s);var level=h.getLevel();
    var soil=BlockPos.of(s.farm.cells.iterator().next());
    level.setBlock(soil,net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState(),3);
    UUID worker=UUID.randomUUID();s.farm.claim(soil,worker);
    var player=new net.minecraft.server.level.ServerPlayer(level.getServer(),level,new GameProfile(s.owner,"FarmBreakTest"));
    var event=new net.minecraftforge.event.level.BlockEvent.BreakEvent(level,soil,level.getBlockState(soil),player);
    LuminaHarvest.broken(event);
    h.assertTrue(s.farm.cells.contains(soil.asLong()),"Pre-break event forgot farmland before actual removal");
    level.setBlock(soil,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),3);
    h.runAfterDelay(2,()->{
      h.assertTrue(!s.farm.cells.contains(soil.asLong()) && !s.farm.strips.containsKey(soil.asLong())
          && !s.farm.replant.containsKey(soil.asLong()) && !s.farm.owned(soil,worker),"Removed farmland retained field state");
      var restored=WorldData.load(WorldData.get(level).save(new CompoundTag())).farms.get(s.identity);
      h.assertTrue(restored.cells.isEmpty() && restored.replant.isEmpty() && restored.strips.isEmpty()
          && restored.crops[0]==1 && restored.discovered,"Reload restored the broken soil or erased crop settings");
      WorldData.get(level).farms.remove(s.identity);h.succeed();
    });
  }

  @GameTest(template="empty",timeoutTicks=40)
  public static void cancelled_soil_break_and_crop_harvest_preserve_farmland_memory(GameTestHelper h) {
    var s=site(h);choose(s);var level=h.getLevel();
    var soil=BlockPos.of(s.farm.cells.iterator().next());
    level.setBlock(soil,net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState(),3);
    level.setBlock(soil.above(),net.minecraft.world.level.block.Blocks.WHEAT.defaultBlockState(),3);
    var player=new net.minecraft.server.level.ServerPlayer(level.getServer(),level,new GameProfile(s.owner,"FarmCancelTest"));
    var event=new net.minecraftforge.event.level.BlockEvent.BreakEvent(level,soil,level.getBlockState(soil),player);
    event.setCanceled(true);LuminaHarvest.broken(event);
    LuminaHarvest.broken(new net.minecraftforge.event.level.BlockEvent.BreakEvent(level,soil.above(),level.getBlockState(soil.above()),player));
    level.setBlock(soil.above(),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),3);
    h.runAfterDelay(2,()->{
      h.assertTrue(s.farm.cells.contains(soil.asLong()) && s.farm.strips.containsKey(soil.asLong())
          && s.farm.replant.containsKey(soil.asLong()),"Cancelled break or harvested crop erased intact farmland");
      WorldData.get(level).farms.remove(s.identity);h.succeed();
    });
  }
  private static Station site(GameTestHelper h) {
    h.setBlock(new BlockPos(4,2,4), Automatons.TOTEM.get());
    var s=(Station)h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(4,2,4)));
    s.owner=UUID.randomUUID();s.purpose=WorksitePurpose.FARM;s.bindFarm();return s;
  }
  private static void choose(Station s) {
    s.farm.select(0,new ItemStack(Items.WHEAT_SEEDS));
    s.farm.select(1,new ItemStack(Items.CARROT));
    s.farm.select(2,new ItemStack(Items.BEETROOT_SEEDS));
    s.farm.boneMeal=false;s.farm.discovered=true;
    var soil=s.getBlockPos().south(3).below();
    s.farm.cells.add(soil.asLong());s.farm.strips.put(soil.asLong(),2);
    s.farm.replant.put(soil.asLong(),Items.BEETROOT_SEEDS);
  }
  private static void verify(GameTestHelper h,Station s,FarmPlan canonical) {
    h.assertTrue(s.farm==canonical,"Totem and world registry use different farm records");
    h.assertTrue(Arrays.equals(s.farm.crops,new int[]{1,2,4})&&!s.farm.boneMeal,"Selections or bone-meal toggle lost");
    h.assertTrue(s.farm.cells.size()==1&&s.farm.replant.size()==1&&s.farm.discovered,"Field progress lost");
    var player=FakePlayerFactory.get(h.getLevel(),new GameProfile(s.owner,"FarmReloadTest"));
    var menu=new WorkMenu(1,player.getInventory(),s,null);
    h.assertTrue(Arrays.equals(menu.describe().getIntArray("Crops"),new int[]{1,2,4}),"Farm GUI did not restore the saved samples");
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void full_save_reload_rebinds_before_any_worker_or_menu(GameTestHelper h) {
    var s=site(h);choose(s);var data=WorldData.get(h.getLevel());
    var stationTag=s.saveWithFullMetadata();var restoredWorld=WorldData.load(data.save(new CompoundTag()));
    var saved=restoredWorld.farms.get(s.identity);data.farms.put(s.identity,saved);
    var restored=new Station(s.getBlockPos(),s.getBlockState());restored.load(stationTag);restored.setLevel(h.getLevel());
    h.assertTrue(restored.farm==null,"Test did not model unloaded block entity");
    restored.onLoad();verify(h,restored,saved);
    // An intentional empty selection also survives the next load; it must not resurrect old defaults.
    restored.farm.select(1,ItemStack.EMPTY);
    var again=FarmPlan.load(WorldData.load(data.save(new CompoundTag())).farms.get(s.identity).save());
    h.assertTrue(again.crops[1]==0&&again.crops[0]==1&&again.crops[2]==4,"Cleared selection was not preserved");
    data.farms.remove(s.identity);h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void chunk_reload_and_worker_fallback_reuse_the_existing_record(GameTestHelper h) {
    var s=site(h);choose(s);var saved=s.farm;
    var loaded=new Station(s.getBlockPos(),s.getBlockState());loaded.load(s.saveWithFullMetadata());loaded.setLevel(h.getLevel());loaded.onLoad();verify(h,loaded,saved);
    loaded.farm=null;loaded.bindFarm();verify(h,loaded,saved);
    h.assertTrue(WorldData.get(h.getLevel()).farms.get(s.identity)==saved,"Fallback replaced existing field");
    WorldData.get(h.getLevel()).farms.remove(s.identity);h.succeed();
  }
  @GameTest(template="empty",timeoutTicks=40)
  public static void new_farm_registers_once_without_stealing_other_totem_settings(GameTestHelper h) {
    var s=site(h);choose(s);var first=s.farm;
    var other=new Station(s.getBlockPos().east(3),s.getBlockState());other.purpose=WorksitePurpose.FARM;other.setLevel(h.getLevel());other.bindFarm();var fresh=other.farm;other.bindFarm();
    h.assertTrue(fresh==other.farm&&fresh!=first&&Arrays.equals(fresh.crops,new int[3])&&fresh.boneMeal,"New farm inherited another farm's settings or was recreated");
    var data=WorldData.get(h.getLevel());data.farms.remove(s.identity);data.farms.remove(other.identity);h.succeed();
  }
}
