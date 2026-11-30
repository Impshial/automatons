package dev.automatons;

import net.minecraft.nbt.CompoundTag;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.templates.FluidTank;

/** An extraction-only source. Infinity is determined by block/item type, never saved fluid NBT. */
public final class CreativeLuminallTank extends FluidTank {
  public CreativeLuminallTank(int capacity) {
    super(capacity);
  }

  @Override
  public FluidStack getFluid() {
    return new FluidStack(Luminall.SOURCE.get(), getCapacity());
  }

  @Override
  public FluidStack getFluidInTank(int tank) {
    return tank == 0 ? getFluid() : FluidStack.EMPTY;
  }

  @Override
  public int getFluidAmount() {
    return getCapacity();
  }

  @Override
  public boolean isEmpty() {
    return false;
  }

  @Override
  public int getSpace() {
    return 0;
  }

  @Override
  public boolean isFluidValid(FluidStack stack) {
    return false;
  }

  @Override
  public int fill(FluidStack resource, FluidAction action) {
    return 0;
  }

  @Override
  public FluidStack drain(FluidStack resource, FluidAction action) {
    return resource.getFluid().isSame(Luminall.SOURCE.get())
        ? drain(resource.getAmount(), action)
        : FluidStack.EMPTY;
  }

  @Override
  public FluidStack drain(int amount, FluidAction action) {
    int supplied = Math.max(0, Math.min(amount, getCapacity()));
    return supplied == 0 ? FluidStack.EMPTY : new FluidStack(Luminall.SOURCE.get(), supplied);
  }

  @Override
  public void setFluid(FluidStack fluid) {}

  @Override
  public FluidTank readFromNBT(CompoundTag tag) {
    return this;
  }

  @Override
  public CompoundTag writeToNBT(CompoundTag tag) {
    return getFluid().writeToNBT(tag);
  }
}
