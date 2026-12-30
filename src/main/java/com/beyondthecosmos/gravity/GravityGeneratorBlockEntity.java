package com.beyondthecosmos.gravity;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** A Gravity Generator's power and switch. */
public class GravityGeneratorBlockEntity extends BlockEntity {
    public static final int ENERGY_MOST = 4_000, ENERGY_IN = 100;
    public static final int RESTART_TICKS = 20;
    public static int feUse() { return Math.max(0, CosmosConfig.get(CosmosConfig.GRAVITY_POWER)); }

    public enum Rest { NONE, OFF, REDSTONE, NOT_SPACE, NOT_SHIP, NO_POWER }

    private final class Cell extends EnergyStorage {
        Cell() { super(ENERGY_MOST, ENERGY_IN, 0); }
        @Override public int receiveEnergy(int most, boolean simulate) {
            int got = super.receiveEnergy(most, simulate);
            if (got > 0 && !simulate) setChanged();
            return got;
        }
        void use(int fe) { energy = Math.max(0, energy - fe); setChanged(); }
        void set(int held) { energy = Math.clamp(held, 0, capacity); }
    }
    private final Cell energy = new Cell();
    private boolean on = true;
    private boolean starved;
    private Rest rest = Rest.NOT_SPACE;

    public GravityGeneratorBlockEntity(BlockPos pos, BlockState state) { super(GravityContent.GRAVITY_GENERATOR_ENTITY.get(), pos, state); }

    public IEnergyStorage energy() { return energy; }
    public int stored() { return energy.getEnergyStored(); }
    public boolean switchedOn() { return on; }
    public Rest rest() { return rest; }
    public void charge(int fe) { energy.set(fe); setChanged(); }

    public boolean toggle() {
        on = !on;
        setChanged();
        if (level instanceof ServerLevel server) tick(server);
        return on;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, GravityGeneratorBlockEntity it) {
        if (level instanceof ServerLevel server) it.tick(server);
    }
    void tick(ServerLevel level) {
        rest = why(level, true);
        boolean pulling = rest == Rest.NONE;
        int use = feUse();
        if (pulling && use > 0) energy.use(use);
        BlockState state = getBlockState();
        if (state.getBlock() instanceof GravityGeneratorBlock && state.getValue(GravityGeneratorBlock.LIT) != pulling)
            level.setBlock(worldPosition, state.setValue(GravityGeneratorBlock.LIT, pulling), Block.UPDATE_ALL);
    }
    private Rest why(ServerLevel level, boolean update) {
        if (!on) return Rest.OFF;
        if (level.hasNeighborSignal(worldPosition)) return Rest.REDSTONE;
        if (!level.dimension().equals(CelestialBodies.SPACE)) return Rest.NOT_SPACE;
        if (!GravityField.onShip(level, worldPosition)) return Rest.NOT_SHIP;
        int use = feUse();
        if (use > 0) {
            int stored = energy.getEnergyStored();
            boolean dry = starved ? stored < Math.min(ENERGY_MOST, use * RESTART_TICKS) : stored < use;
            if (update) starved = dry;
            if (dry) return Rest.NO_POWER;
        }
        return Rest.NONE;
    }

    public Component says(Level level) {
        if (level instanceof ServerLevel server) rest = why(server, false);
        String key = "message.beyondthecosmos.gravity_generator.";
        Component now = switch (rest) {
            case NONE -> Component.translatable(key + "pulling");
            case OFF -> null;
            case REDSTONE -> Component.translatable(key + "redstone");
            case NOT_SPACE -> Component.translatable(key + "not_space");
            case NOT_SHIP -> Component.translatable(key + "not_ship");
            case NO_POWER -> Component.translatable(key + "no_power", feUse(), energy.getEnergyStored(), ENERGY_MOST);
        };
        return now == null ? Component.translatable(key + "off") : Component.translatable(key + "on", now);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Energy", energy.getEnergyStored());
        tag.putBoolean("On", on);
        tag.putBoolean("Starved", starved);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy.set(tag.getInt("Energy"));
        on = !tag.contains("On") || tag.getBoolean("On");
        starved = tag.getBoolean("Starved");
    }
}
