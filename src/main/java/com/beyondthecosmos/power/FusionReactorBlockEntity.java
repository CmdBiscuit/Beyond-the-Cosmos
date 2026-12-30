package com.beyondthecosmos.power;

import com.beyondthecosmos.ores.OresContent;
import com.beyondthecosmos.rooms.Rooms;
import com.beyondthecosmos.space.CosmosConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.items.IItemHandler;

/** The fusion reactor: power anywhere. */
public class FusionReactorBlockEntity extends BlockEntity {
    public static final int OUTPUT = 640, BURN = 72_000, FUEL_MOST = 16, ENERGY_MOST = 64_000;
    public static int output() { return Math.clamp(CosmosConfig.get(CosmosConfig.FUSION_OUTPUT), 1, ENERGY_MOST / 4); }
    public static int burn() { return Math.max(1, CosmosConfig.get(CosmosConfig.FUSION_BURN_MINUTES) * 1_200); }
    private static final int BURN_MOST = 600 * 1_200;
    private final class Cell extends EnergyStorage {
        Cell() { super(ENERGY_MOST, 0, ENERGY_MOST); }
        @Override public int extractEnergy(int most, boolean simulate) {
            int got = super.extractEnergy(most, simulate);
            if (got > 0 && !simulate) setChanged();
            return got;
        }
        int room() { return capacity - energy; }
        void add(int fe) { energy = Math.min(capacity, energy + fe); }
        void set(int held) { energy = Math.clamp(held, 0, capacity); }
    }
    private final Cell cell = new Cell();
    private int helium, deuterium, burning;
    private int shownAt = -100;

    public FusionReactorBlockEntity(BlockPos pos, BlockState state) { super(PowerContent.FUSION_REACTOR_ENTITY.get(), pos, state); }

    public static void serverTick(Level level, BlockPos pos, BlockState state, FusionReactorBlockEntity it) {
        if (level instanceof ServerLevel server) it.tick(server);
    }
    void tick(ServerLevel level) {
        int output = output();
        if (burning <= 0 && helium > 0 && deuterium > 0 && cell.room() >= output) {
            helium--;
            deuterium--;
            burning = burn();
            setChanged();
        }
        if (burning > 0 && cell.room() >= output) {
            cell.add(output);
            burning--;
            setChanged();
            if (level.getGameTime() % 80 == 0) level.playSound(null, worldPosition, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 0.35f, 0.6f);
        }
        for (Direction side : Direction.values()) {
            if (cell.getEnergyStored() <= 0) break;
            BlockPos next = worldPosition.relative(side);
            if (level.getBlockState(next).getBlock() instanceof PowerBlock || level.getBlockState(next).isAir()) continue;
            IEnergyStorage machine = level.getCapability(Capabilities.EnergyStorage.BLOCK, next, side.getOpposite());
            if (machine == null || !machine.canReceive()) continue;
            int given = machine.receiveEnergy(cell.getEnergyStored(), false);
            if (given > 0) cell.extractEnergy(given, false);
        }
        show(level);
    }

    public FusionReactorBlock.Lamp lamp() {
        if (burning > 0 || helium > 0 && deuterium > 0) return cell.room() >= output() ? FusionReactorBlock.Lamp.RUN : FusionReactorBlock.Lamp.IDLE;
        return FusionReactorBlock.Lamp.OFF;
    }
    private void show(ServerLevel level) {
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof FusionReactorBlock)) return;
        var lamp = lamp();
        if (state.getValue(FusionReactorBlock.LAMP) == lamp) return;
        int tick = level.getServer().getTickCount();
        if (tick - shownAt < 20 && tick >= shownAt) return;
        shownAt = tick;
        level.setBlock(worldPosition, state.setValue(FusionReactorBlock.LAMP, lamp), Block.UPDATE_CLIENTS);
    }

    public static int fuel(ItemStack stack) {
        if (stack.is(OresContent.HELIUM3.get())) return 0;
        if (stack.is(OresContent.DEUTERIUM.get())) return 1;
        return -1;
    }
    public int feed(ItemStack stack, int most) {
        int which = fuel(stack);
        if (which < 0) return 0;
        int held = which == 0 ? helium : deuterium, count = Math.max(0, Math.min(Math.min(most, stack.getCount()), FUEL_MOST - held));
        if (count <= 0) return 0;
        if (which == 0) helium += count; else deuterium += count;
        setChanged();
        return count;
    }
    private final IItemHandler inlet = new IItemHandler() {
        @Override public int getSlots() { return 2; }
        @Override public ItemStack getStackInSlot(int slot) {
            return slot == 0 ? new ItemStack(OresContent.HELIUM3.get(), helium) : new ItemStack(OresContent.DEUTERIUM.get(), deuterium);
        }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (fuel(stack) != slot) return stack;
            int held = slot == 0 ? helium : deuterium, count = Math.min(stack.getCount(), FUEL_MOST - held);
            if (count <= 0) return stack;
            if (!simulate) feed(stack, count);
            return stack.copyWithCount(stack.getCount() - count);
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
        @Override public int getSlotLimit(int slot) { return FUEL_MOST; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return fuel(stack) == slot; }
    };
    public IItemHandler inlet() { return inlet; }
    public IEnergyStorage energy() { return cell; }

    public int helium() { return helium; }
    public int deuterium() { return deuterium; }
    public int burning() { return burning; }
    public int energyStored() { return cell.getEnergyStored(); }
    public void setEnergy(int fe) { cell.set(fe); setChanged(); }

    Component says() {
        String state = switch (lamp()) {
            case RUN -> "message.beyondthecosmos.fusion_reactor.burning";
            case IDLE -> "message.beyondthecosmos.fusion_reactor.full";
            default -> "message.beyondthecosmos.fusion_reactor.no_fuel";
        };
        return Component.translatable("message.beyondthecosmos.fusion_reactor", Component.translatable(state, output()), helium, deuterium,
                Rooms.clock(burning), BatteryBlockEntity.amount(cell.getEnergyStored()));
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Energy", cell.getEnergyStored());
        tag.putInt("Helium3", helium);
        tag.putInt("Deuterium", deuterium);
        tag.putInt("Burning", burning);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        cell.set(tag.getInt("Energy"));
        helium = Math.clamp(tag.getInt("Helium3"), 0, FUEL_MOST);
        deuterium = Math.clamp(tag.getInt("Deuterium"), 0, FUEL_MOST);
        burning = Math.clamp(tag.getInt("Burning"), 0, BURN_MOST);
    }
}
