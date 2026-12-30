package com.beyondthecosmos.rocketry;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** A decoupler's state beyond its block's: whether redstone powers it. */
public class DecouplerBlockEntity extends BlockEntity {
    private boolean powered;

    public DecouplerBlockEntity(BlockPos pos, BlockState state) { super(RocketryContent.DECOUPLER_ENTITY.get(), pos, state); }

    public DecouplerBlock.Kind kind() { return getBlockState().getBlock() instanceof DecouplerBlock decoupler ? decoupler.kind() : DecouplerBlock.Kind.STACK; }
    public Direction facing() { return getBlockState().hasProperty(DecouplerBlock.FACING) ? getBlockState().getValue(DecouplerBlock.FACING) : Direction.UP; }
    public boolean fired() { return getBlockState().hasProperty(DecouplerBlock.FIRED) && getBlockState().getValue(DecouplerBlock.FIRED); }
    public boolean powered() { return powered; }
    void setPowered(boolean powered) {
        if (powered == this.powered) return;
        this.powered = powered;
        setChanged();
    }

    @Override public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) Coupling.add(this);
    }
    @Override public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (level != null && !level.isClientSide) Coupling.remove(this);
    }
    @Override public void setRemoved() {
        super.setRemoved();
        if (level != null && !level.isClientSide) Coupling.remove(this);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putBoolean("powered", powered);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        powered = tag.getBoolean("powered");
    }
}
