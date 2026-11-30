package dev.automatons;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.util.*;
import net.minecraftforge.gametest.*;

@GameTestHolder("automatons_pedestal")
@PrefixGameTestTemplate(false)
public final class PedestalSlotGameTests {
  private record Rig(Station station, FakePlayer player) {}
  private static Rig rig(GameTestHelper h) {
    BlockPos pos=h.absolutePos(new BlockPos(3,2,3));
    h.getLevel().setBlock(pos,Automatons.PEDESTAL.get().defaultBlockState(),3);
    Station s=(Station)h.getLevel().getBlockEntity(pos);
    FakePlayer p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"PedestalSlots"));
    p.moveTo(Vec3.atBottomCenterOf(pos.south())); p.gameMode.changeGameModeForPlayer(GameType.SURVIVAL);
    s.owner=p.getUUID(); p.getInventory().clearContent();
    return new Rig(s,p);
  }

  @GameTest(template="empty",timeoutTicks=40)
  public static void all_parts_limit_handler_insertion_to_one(GameTestHelper h) {
    Rig r=rig(h);
    for (Item[] parts : new Item[][] {
        {Automatons.HEAD.get(),Automatons.ARM.get(),Automatons.BODY.get(),Automatons.ARM.get(),Automatons.LEG.get(),Automatons.LEG.get()},
        {Automatons.ARMORED_HEAD.get(),Automatons.ARMORED_ARM.get(),Automatons.ARMORED_BODY.get(),Automatons.ARMORED_ARM.get(),Automatons.ARMORED_LEG.get(),Automatons.ARMORED_LEG.get()}}) {
      for (int i=0;i<6;i++) {
        r.station.inventory.setStackInSlot(i,ItemStack.EMPTY);
        h.assertTrue(r.station.inventory.insertItem(i,new ItemStack(parts[i],32),true).getCount()==31
            && r.station.inventory.getStackInSlot(i).isEmpty(),"Simulation changed inventory or allowed a stack");
        h.assertTrue(r.station.inventory.insertItem(i,new ItemStack(parts[i],32),false).getCount()==31
            && r.station.inventory.getStackInSlot(i).getCount()==1,"Handler accepted multiple parts");
        h.assertTrue(r.station.inventory.insertItem(i,new ItemStack(parts[i]),false).getCount()==1,
            "Occupied slot accepted another part");
      }
      h.assertTrue(r.station.ready(),"Single-part assembly not ready");
    }
    h.succeed();
  }

  @GameTest(template="empty",timeoutTicks=40)
  public static void normal_click_and_shift_click_preserve_extra_parts(GameTestHelper h) {
    Rig r=rig(h); WorkMenu m=(WorkMenu)r.station.createMenu(1,r.player.getInventory(),r.player);
    m.setCarried(new ItemStack(Automatons.HEAD.get(),12));
    m.clicked(0,0,ClickType.PICKUP,r.player);
    h.assertTrue(r.station.inventory.getStackInSlot(0).getCount()==1 && m.getCarried().getCount()==11,
        "Normal click inserted or lost surplus heads");
    m.setCarried(ItemStack.EMPTY);
    r.player.getInventory().setItem(9,new ItemStack(Automatons.ARM.get(),12));
    m.quickMoveStack(r.player,7);
    h.assertTrue(r.station.inventory.getStackInSlot(1).getCount()==1
        && r.station.inventory.getStackInSlot(3).getCount()==1
        && r.player.getInventory().getItem(9).getCount()==10,"Shift-click did not fill one arm per side");
    for(int i=0;i<6;i++) h.assertTrue(m.slots.get(i).getMaxStackSize()==1,"GUI slot limit differs from handler");
    h.succeed();
  }

  @GameTest(template="empty",timeoutTicks=40)
  public static void old_stacks_return_once_and_overflow_drops_on_ground(GameTestHelper h) {
    Rig r=rig(h);
    r.station.inventory.setStackInSlot(0,new ItemStack(Automatons.HEAD.get(),12));
    CompoundTag saved=r.station.saveWithFullMetadata(); r.station.load(saved);
    r.station.createMenu(1,r.player.getInventory(),r.player);
    h.assertTrue(r.station.inventory.getStackInSlot(0).getCount()==1
        && r.player.getInventory().countItem(Automatons.HEAD.get())==11,"Saved surplus was lost");
    r.station.createMenu(2,r.player.getInventory(),r.player);
    h.assertTrue(r.player.getInventory().countItem(Automatons.HEAD.get())==11,"Repeated opening duplicated surplus");
    r.player.gameMode.changeGameModeForPlayer(GameType.CREATIVE);
    for(int i=0;i<36;i++)r.player.getInventory().setItem(i,new ItemStack(Items.STONE,64));
    r.station.inventory.setStackInSlot(4,new ItemStack(Automatons.LEG.get(),5));
    r.station.createMenu(3,r.player.getInventory(),r.player);
    int dropped=h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(r.station.getBlockPos()).inflate(5))
        .stream().filter(e->e.getItem().is(Automatons.LEG.get())).mapToInt(e->e.getItem().getCount()).sum();
    h.assertTrue(r.station.inventory.getStackInSlot(4).getCount()==1 && dropped==4,"Full inventory lost surplus legs");
    h.succeed();
  }

  @GameTest(template="empty",timeoutTicks=60)
  public static void assembly_consumes_six_parts_once(GameTestHelper h) {
    ModGameTests.pedestal_commits_six_parts_once(h);
  }
}
