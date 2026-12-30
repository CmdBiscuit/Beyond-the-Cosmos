package com.beyondthecosmos.power;

import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.EnergyStorage;

/** The battery: stores a million Forge Energy. */
public class BatteryBlockEntity extends PowerNode {
    public static final int CAPACITY = 1_000_000, MOST_EACH = 2_000;
    private final Cell cell = new Cell();
    private int shownAt = -100;

    final class Cell extends EnergyStorage {
        Cell() { super(CAPACITY, MOST_EACH, MOST_EACH); }
        @Override public int receiveEnergy(int most, boolean simulate) {
            int got = super.receiveEnergy(most, simulate);
            if (got > 0 && !simulate) changed();
            return got;
        }
        @Override public int extractEnergy(int most, boolean simulate) {
            int got = super.extractEnergy(most, simulate);
            if (got > 0 && !simulate) changed();
            return got;
        }
        void set(int held) { energy = Math.clamp(held, 0, capacity); changed(); }
    }

    public BatteryBlockEntity(BlockPos pos, BlockState state) { super(PowerContent.BATTERY_ENTITY.get(), pos, state); }

    public EnergyStorage cell() { return cell; }
    public int energy() { return cell.getEnergyStored(); }
    public void set(int held) { cell.set(held); }

    private void changed() {
        setChanged();
        Level level = this.level;
        if (!(level instanceof ServerLevel server)) return;
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof BatteryBlock)) return;
        int gauge = BatteryBlock.level(cell.getEnergyStored());
        if (state.getValue(BatteryBlock.LEVEL) == gauge) return;
        int tick = server.getServer().getTickCount();
        if (tick - shownAt < 5 && tick >= shownAt && gauge != 0 && gauge != 4) return;
        shownAt = tick;
        level.setBlock(worldPosition, state.setValue(BatteryBlock.LEVEL, gauge), Block.UPDATE_CLIENTS);
    }

    Component says() {
        Grid grid = grid();
        double flow = grid == null ? 0 : grid.chargedEach() - grid.drawnEach();
        return Component.translatable("message.beyondthecosmos.battery", amount(cell.getEnergyStored()), amount(CAPACITY),
                Component.translatable(flow > 0.05 ? "message.beyondthecosmos.battery.charging" : flow < -0.05 ? "message.beyondthecosmos.battery.giving"
                        : "message.beyondthecosmos.battery.still", PanelBlockEntity.fe(Math.abs(flow))));
    }
    static String amount(long fe) {
        if (fe >= 1_000_000) return String.format(Locale.ROOT, "%.2fM", fe / 1_000_000.0);
        if (fe >= 10_000) return String.format(Locale.ROOT, "%.0fk", fe / 1000.0);
        return Long.toString(fe);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Energy", cell.getEnergyStored());
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        cell.set(tag.getInt("Energy"));
    }
    @Override protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        cell.set(input.getOrDefault(PowerContent.ENERGY.get(), 0));
    }
    @Override protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        builder.set(PowerContent.ENERGY.get(), cell.getEnergyStored());
    }
    @Override public void removeComponentsFromTag(CompoundTag tag) { tag.remove("Energy"); }
}
