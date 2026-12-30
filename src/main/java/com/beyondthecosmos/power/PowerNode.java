package com.beyondthecosmos.power;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

/** A block of a grid: a cable, a sealed cable, a solar panel or a battery. */
public abstract class PowerNode extends BlockEntity {
    protected PowerNode(BlockEntityType<?> type, BlockPos pos, BlockState state) { super(type, pos, state); }

    @Override public void onLoad() {
        super.onLoad();
        if (level instanceof ServerLevel server) PowerGrids.joined(server, this);
    }
    @Override public void setRemoved() {
        super.setRemoved();
        if (level instanceof ServerLevel server) PowerGrids.left(server, this);
    }
    @Override public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (level instanceof ServerLevel server) PowerGrids.left(server, this);
    }

    @Nullable public Grid grid() { return level instanceof ServerLevel server ? PowerGrids.of(server, worldPosition) : null; }

    public final IEnergyStorage outside = new IEnergyStorage() {
        @Override public int receiveEnergy(int most, boolean simulate) {
            Grid grid = grid();
            return grid == null ? 0 : (int) grid.accept(most, simulate);
        }
        @Override public int extractEnergy(int most, boolean simulate) {
            Grid grid = grid();
            return grid == null ? 0 : (int) grid.give(most, simulate);
        }
        @Override public int getEnergyStored() {
            Grid grid = grid();
            return grid == null ? 0 : (int) Math.min(Integer.MAX_VALUE, grid.stored());
        }
        @Override public int getMaxEnergyStored() {
            Grid grid = grid();
            return grid == null ? 0 : (int) Math.min(Integer.MAX_VALUE, grid.capacity());
        }
        @Override public boolean canExtract() { return true; }
        @Override public boolean canReceive() { return true; }
    };
}
