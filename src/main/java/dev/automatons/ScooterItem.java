package dev.automatons;

import java.util.UUID;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

public final class ScooterItem extends Item {
  public ScooterItem(){super(new Properties().stacksTo(1));}
  @Override public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer) {
    consumer.accept(new net.minecraftforge.client.extensions.common.IClientItemExtensions(){
      private dev.automatons.client.PackedScooterRenderer renderer;
      public net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer getCustomRenderer(){if(renderer==null)renderer=new dev.automatons.client.PackedScooterRenderer();return renderer;}
    });
  }
  static CompoundTag vehicle(ItemStack stack){return stack.hasTag()?stack.getTag().getCompound("Scooter"):new CompoundTag();}
  public static Scooter place(ServerLevel level,UUID owner,ItemStack stack,BlockPos pos,float yaw) {
    if(!stack.is(ScooterContent.ITEM.get())||!level.hasChunkAt(pos)||!level.getWorldBorder().isWithinBounds(pos)
        ||!Permissions.allowed(level,pos,owner,Permissions.Action.PROCESS))return null;
    var data=vehicle(stack);if(data.hasUUID("Owner")&&!data.getUUID("Owner").equals(owner))return null;
    if(data.hasUUID("Vehicle")&&level.getEntity(data.getUUID("Vehicle"))!=null)return null;
    var scooter=ScooterContent.ENTITY.get().create(level);scooter.readVehicle(data);scooter.owner=owner;
    if(data.hasUUID("Vehicle"))scooter.setUUID(data.getUUID("Vehicle"));
    scooter.moveTo(Vec3.atBottomCenterOf(pos));scooter.setYRot(yaw);
    if(!level.getBlockState(pos.below()).isFaceSturdy(level,pos.below(),Direction.UP)
        ||!level.noCollision(scooter,scooter.getBoundingBox())||!level.getFluidState(pos).isEmpty())return null;
    scooter.setOnGround(true);
    if(!level.addFreshEntity(scooter))return null;
    stack.shrink(1);return scooter;
  }
  @Override public InteractionResult useOn(UseOnContext c) {
    var p=c.getPlayer();if(p==null||!p.mayBuild()||p.isSpectator())return InteractionResult.FAIL;
    if(c.getLevel().isClientSide)return InteractionResult.SUCCESS;
    var pos=c.getClickedPos().relative(c.getClickedFace());
    var result=place((ServerLevel)c.getLevel(),p.getUUID(),c.getItemInHand(),pos,p.getYRot());
    if(result==null)p.displayClientMessage(net.minecraft.network.chat.Component.literal("Scooter needs clear space on solid ground"),true);
    return result==null?InteractionResult.FAIL:InteractionResult.CONSUME;
  }
}
