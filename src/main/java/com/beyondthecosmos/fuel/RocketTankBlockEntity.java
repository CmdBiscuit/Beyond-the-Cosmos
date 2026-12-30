package com.beyondthecosmos.fuel;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

/** One block of a propellant tank: the propellant in this block, up to CAPACITY. */
public class RocketTankBlockEntity extends BlockEntity {
    public static final int CAPACITY = 8_000;

    private int amount;
    @Nullable TankGroup group;

    public RocketTankBlockEntity(BlockPos pos, BlockState state) { super(FuelContent.TANK_ENTITY.get(), pos, state); }

    public Propellant propellant() { return getBlockState().getBlock() instanceof RocketTankBlock tank ? tank.propellant : Propellant.HYDROGEN; }
    public int amount() { return amount; }
    void amount(int millibuckets) {
        int now = Math.clamp(millibuckets, 0, CAPACITY);
        if (now == amount) return;
        amount = now;
        setChanged();
    }

    public TankGroup group() {
        if (group == null || group.stale() || level == null) group = TankGroup.of(this);
        return group;
    }

    private final IFluidHandler handler = new IFluidHandler() {
        @Override public int getTanks() { return 1; }
        @Override public FluidStack getFluidInTank(int which) { return propellant().stack(group().amount()); }
        @Override public int getTankCapacity(int which) { return group().capacity(); }
        @Override public boolean isFluidValid(int which, FluidStack stack) { return Propellant.of(stack) == propellant(); }
        @Override public int fill(FluidStack resource, FluidAction action) {
            if (level == null || level.isClientSide || Propellant.of(resource) != propellant()) return 0;
            return group().fill(resource.getAmount(), action.execute());
        }
        @Override public FluidStack drain(FluidStack resource, FluidAction action) {
            if (Propellant.of(resource) != propellant()) return FluidStack.EMPTY;
            return drain(resource.getAmount(), action);
        }
        @Override public FluidStack drain(int most, FluidAction action) {
            if (level == null || level.isClientSide) return FluidStack.EMPTY;
            return propellant().stack(group().drain(most, action.execute()));
        }
    };
    public IFluidHandler handler() { return handler; }

    @Override public void setRemoved() {
        super.setRemoved();
        if (group != null) group.stale(true);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Amount", amount);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        amount = Math.clamp(tag.getInt("Amount"), 0, CAPACITY);
        group = null;
    }
}
