package com.beyondthecosmos.power;

import com.beyondthecosmos.fuel.Fuel;
import com.beyondthecosmos.fuel.Propellant;
import com.beyondthecosmos.fuel.PropellantCanisterItem;
import com.beyondthecosmos.fuel.RocketTankBlock;
import com.beyondthecosmos.fuel.RocketTankBlockEntity;
import com.beyondthecosmos.ores.OresContent;
import com.beyondthecosmos.rooms.OxygenSupplyBlockEntity;
import com.beyondthecosmos.rooms.Rooms;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.suit.Suit;
import com.beyondthecosmos.world.CosmosContent;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.energy.EnergyStorage;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;
import net.neoforged.neoforge.items.IItemHandler;

/** The electrolyser: power splits water into oxygen and hydrogen. */
public class ElectrolyserBlockEntity extends BlockEntity {
    public static final int FE_PER_BREATH = 20, MOST_EACH = 2;
    public static int fePerBreath() { return Math.max(1, CosmosConfig.get(CosmosConfig.ELECTROLYSER_FE)); }
    public static final int BREATH_PER_BUCKET = Suit.OXYGEN_FULL;
    public static final int WATER_MOST = 16_000, OXYGEN_MOST = Suit.OXYGEN_FULL;
    public static final int ENERGY_MOST = 8_000, ENERGY_IN = 400;
    public static final int HYDROGEN_MOST = 4_000, LIQUID_OXYGEN_MOST = 2_000, MONOPROPELLANT_MOST = 2_000;
    public static final int PROPELLANT_EACH = 2;
    public static int fePerPropellant() { return 10 * fePerBreath(); }
    private static final int WANTED_FOR = 200;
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
    private final FluidTank water = new FluidTank(WATER_MOST, fluid -> fluid.getFluid().isSame(Fluids.WATER)) {
        @Override protected void onContentsChanged() { setChanged(); }
    };
    private int oxygen;
    private double waterUsed;
    private int madeNow;
    private long madeAt = Long.MIN_VALUE;
    private int shownAt = -100;
    private int hydrogen, liquidOxygen, monopropellant;
    private double hydrogenKept;
    private long fuelWantedUntil = Long.MIN_VALUE, monoWantedUntil = Long.MIN_VALUE;
    private boolean monoTurn;
    private int propellantNow;
    private long propellantAt = Long.MIN_VALUE;

    public ElectrolyserBlockEntity(BlockPos pos, BlockState state) { super(PowerContent.ELECTROLYSER_ENTITY.get(), pos, state); }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ElectrolyserBlockEntity it) {
        if (level instanceof ServerLevel server) it.tick(server);
    }
    void tick(ServerLevel level) {
        if (oxygen > 0) oxygen -= toSupplies(level, oxygen);
        int room = OXYGEN_MOST - oxygen + supplyRoom(level);
        int fe = fePerBreath(), byPower = energy.getEnergyStored() / fe;
        int byWater = (int) Math.min(Integer.MAX_VALUE, (long) Math.floor((water.getFluidAmount() - waterUsed) * BREATH_PER_BUCKET / 1000.0));
        madeNow = Math.max(0, Math.min(Math.min(MOST_EACH, room), Math.min(byPower, byWater)));
        if (madeNow > 0) {
            energy.use(madeNow * fe);
            waterUsed += madeNow * 1000.0 / BREATH_PER_BUCKET;
            int drawn = (int) Math.floor(waterUsed);
            if (drawn > 0) {
                water.drain(drawn, IFluidHandler.FluidAction.EXECUTE);
                waterUsed -= drawn;
            }
            int placed = toSupplies(level, madeNow);
            oxygen = Math.min(OXYGEN_MOST, oxygen + madeNow - placed);
            madeAt = level.getGameTime();
            setChanged();
            if (level.getGameTime() % 60 == 0)
                level.playSound(null, worldPosition, SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundSource.BLOCKS, 0.15f, 1.2f);
        }
        propellantNow = 0;
        if (Fuel.enabled()) propellant(level);
        show(level);
    }

    private void propellant(ServerLevel level) {
        hydrogenKept += madeNow * 1000.0 / BREATH_PER_BUCKET;
        int kept = (int) hydrogenKept;
        if (kept > 0) {
            hydrogen = Math.min(HYDROGEN_MOST, hydrogen + kept);
            hydrogenKept -= kept;
        }
        boolean[] room = feedTanks(level);
        long now = level.getGameTime();
        boolean fuel = (room[0] || room[1] || now < fuelWantedUntil) && hydrogen + 2 <= HYDROGEN_MOST && liquidOxygen + 1 <= LIQUID_OXYGEN_MOST;
        boolean mono = (room[2] || now < monoWantedUntil) && monopropellant + 1 <= MONOPROPELLANT_MOST;
        if (!fuel && !mono) return;
        int fe = fePerPropellant();
        int units = (int) Math.min(PROPELLANT_EACH, Math.min(energy.getEnergyStored() / fe, (long) Math.floor((water.getFluidAmount() - waterUsed) / 2)));
        for (int i = 0; i < units; i++) {
            boolean makeMono = mono && (!fuel || monoTurn);
            monoTurn = !monoTurn;
            if (makeMono) {
                if (monopropellant + 1 > MONOPROPELLANT_MOST) break;
                monopropellant++;
            } else {
                if (hydrogen + 2 > HYDROGEN_MOST || liquidOxygen + 1 > LIQUID_OXYGEN_MOST) break;
                hydrogen += 2;
                liquidOxygen++;
            }
            energy.use(fe);
            water.drain(2, IFluidHandler.FluidAction.EXECUTE);
            propellantNow += 2;
        }
        if (propellantNow > 0) {
            propellantAt = now;
            feedTanks(level);
            setChanged();
            if (madeNow <= 0 && now % 60 == 0)
                level.playSound(null, worldPosition, SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundSource.BLOCKS, 0.15f, 1.2f);
        }
    }
    private boolean[] feedTanks(ServerLevel level) {
        boolean[] room = new boolean[3];
        for (Direction side : Direction.values()) {
            if (!(level.getBlockEntity(worldPosition.relative(side)) instanceof RocketTankBlockEntity tank)) continue;
            var propellant = tank.propellant();
            int held = store(propellant);
            if (held > 0) {
                int put = tank.group().fill(held, true);
                if (put > 0) store(propellant, held - put);
            }
            var group = tank.group();
            if (group.amount() < group.capacity()) room[propellant.ordinal()] = true;
        }
        return room;
    }
    public int store(Propellant propellant) {
        return switch (propellant) {
            case HYDROGEN -> hydrogen;
            case OXYGEN -> liquidOxygen;
            case MONOPROPELLANT -> monopropellant;
        };
    }
    private void store(Propellant propellant, int held) {
        switch (propellant) {
            case HYDROGEN -> hydrogen = Math.clamp(held, 0, HYDROGEN_MOST);
            case OXYGEN -> liquidOxygen = Math.clamp(held, 0, LIQUID_OXYGEN_MOST);
            case MONOPROPELLANT -> monopropellant = Math.clamp(held, 0, MONOPROPELLANT_MOST);
        }
        setChanged();
    }
    public int drawPropellant(Propellant propellant, int most, boolean execute) {
        if (level != null) {
            long until = level.getGameTime() + WANTED_FOR;
            if (propellant == Propellant.MONOPROPELLANT) monoWantedUntil = until; else fuelWantedUntil = until;
        }
        int held = store(propellant), taken = Math.max(0, Math.min(most, held));
        if (execute && taken > 0) store(propellant, held - taken);
        return taken;
    }
    private int toSupplies(ServerLevel level, int amount) {
        int given = 0;
        for (Direction side : Direction.values()) {
            if (given >= amount) break;
            if (level.getBlockEntity(worldPosition.relative(side)) instanceof OxygenSupplyBlockEntity supply) given += supply.add(amount - given);
        }
        return given;
    }
    private int supplyRoom(ServerLevel level) {
        int room = 0;
        for (Direction side : Direction.values())
            if (level.getBlockEntity(worldPosition.relative(side)) instanceof OxygenSupplyBlockEntity supply)
                room += Rooms.STORE_FULL - supply.oxygen();
        return room;
    }

    public ElectrolyserBlock.Lamp lamp() {
        if (water.getFluidAmount() <= 0) return ElectrolyserBlock.Lamp.DRY;
        if (level != null && Math.max(madeAt, propellantAt) > level.getGameTime() - 20) return ElectrolyserBlock.Lamp.RUN;
        if (level instanceof ServerLevel server && OXYGEN_MOST - oxygen + supplyRoom(server) <= 0) return ElectrolyserBlock.Lamp.IDLE;
        return ElectrolyserBlock.Lamp.OFF;
    }
    private void show(ServerLevel level) {
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof ElectrolyserBlock)) return;
        var lamp = lamp();
        if (state.getValue(ElectrolyserBlock.LAMP) == lamp) return;
        int tick = level.getServer().getTickCount();
        if (tick - shownAt < 10 && tick >= shownAt) return;
        shownAt = tick;
        level.setBlock(worldPosition, state.setValue(ElectrolyserBlock.LAMP, lamp), Block.UPDATE_CLIENTS);
    }

    public static int water(ItemStack stack) {
        if (stack.is(Items.ICE)) return 1000;
        if (stack.is(Items.PACKED_ICE)) return 9000;
        if (stack.is(Items.SNOW_BLOCK)) return 500;
        if (stack.is(Items.SNOWBALL)) return 125;
        if (stack.is(CosmosContent.HARD_ICE_ITEM.get()) || stack.is(CosmosContent.BRIGHT_ICE_ITEM.get()) || stack.is(CosmosContent.GROOVED_ICE_ITEM.get())
                || stack.is(OresContent.HEAVY_ICE.get())) return 1000;
        if (stack.is(CosmosContent.STAINED_ICE_ITEM.get())) return 750;
        if (stack.is(CosmosContent.ICE_REGOLITH_ITEM.get()) || stack.is(CosmosContent.DUSKY_ICE_REGOLITH_ITEM.get()) || stack.is(CosmosContent.DIRTY_ICE_ITEM.get())) return 500;
        return 0;
    }
    public int roomFor(ItemStack stack) {
        int worth = water(stack);
        return worth <= 0 ? 0 : Math.min(stack.getCount(), (WATER_MOST - water.getFluidAmount()) / worth);
    }
    public int melt(ItemStack stack, int most) {
        int count = Math.min(most, roomFor(stack));
        if (count > 0) water.fill(new FluidStack(Fluids.WATER, count * water(stack)), IFluidHandler.FluidAction.EXECUTE);
        return count;
    }

    public IEnergyStorage energy() { return energy; }
    private static final Propellant[] OUT = Propellant.values();
    private final IFluidHandler tank = new IFluidHandler() {
        @Override public int getTanks() { return 1 + OUT.length; }
        @Override public FluidStack getFluidInTank(int which) {
            return which <= 0 ? water.getFluid() : which <= OUT.length ? OUT[which - 1].stack(store(OUT[which - 1])) : FluidStack.EMPTY;
        }
        @Override public int getTankCapacity(int which) {
            if (which <= 0) return WATER_MOST;
            return switch (which) { case 1 -> HYDROGEN_MOST; case 2 -> LIQUID_OXYGEN_MOST; default -> MONOPROPELLANT_MOST; };
        }
        @Override public boolean isFluidValid(int which, FluidStack stack) {
            return which <= 0 ? water.isFluidValid(stack) : which <= OUT.length && Propellant.of(stack) == OUT[which - 1];
        }
        @Override public int fill(FluidStack resource, FluidAction action) { return water.fill(resource, action); }
        @Override public FluidStack drain(FluidStack resource, FluidAction action) {
            var propellant = Propellant.of(resource);
            return propellant == null ? FluidStack.EMPTY : propellant.stack(drawPropellant(propellant, resource.getAmount(), action.execute()));
        }
        @Override public FluidStack drain(int most, FluidAction action) {
            for (var propellant : OUT) if (store(propellant) > 0) return propellant.stack(drawPropellant(propellant, most, action.execute()));
            drawPropellant(Propellant.HYDROGEN, 0, false);
            return FluidStack.EMPTY;
        }
    };
    public IFluidHandler tank() { return tank; }
    private final IItemHandler inlet = new IItemHandler() {
        @Override public int getSlots() { return 1; }
        @Override public ItemStack getStackInSlot(int slot) { return ItemStack.EMPTY; }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            int count = roomFor(stack);
            if (count <= 0) return stack;
            if (!simulate) melt(stack, count);
            return stack.copyWithCount(stack.getCount() - count);
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
        @Override public int getSlotLimit(int slot) { return 64; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return water(stack) > 0; }
    };
    public IItemHandler inlet() { return inlet; }

    public int fill(ItemStack tank) {
        int held = Suit.oxygen(tank), room = Suit.oxygenFull(tank) - held, moved = Math.min(room, oxygen);
        if (moved <= 0) return 0;
        Suit.oxygen(tank, held + moved);
        oxygen -= moved;
        setChanged();
        return moved;
    }

    public int fillCanister(ItemStack canister) {
        var content = new PropellantCanisterItem.Content(canister);
        var held = Propellant.of(content.getFluid());
        var propellant = held;
        if (propellant == null) {
            double best = -1;
            for (var each : Propellant.values()) {
                double share = store(each) / (double) tank.getTankCapacity(1 + each.ordinal());
                if (share > best) { best = share; propellant = each; }
            }
        }
        int room = content.getTankCapacity(0) - content.getFluid().getAmount();
        int moved = drawPropellant(propellant, room, false);
        if (moved <= 0) return 0;
        moved = content.fill(propellant.stack(moved), IFluidHandler.FluidAction.EXECUTE);
        drawPropellant(propellant, moved, true);
        return moved;
    }

    public int water() { return water.getFluidAmount(); }
    public int oxygen() { return oxygen; }
    public int energyStored() { return energy.getEnergyStored(); }
    public int madeNow() { return madeNow; }
    public int propellantNow() { return propellantNow; }
    public void setStore(Propellant propellant, int millibuckets) { store(propellant, millibuckets); }
    public void setWater(int millibuckets) { water.setFluid(millibuckets <= 0 ? FluidStack.EMPTY : new FluidStack(Fluids.WATER, Math.min(WATER_MOST, millibuckets))); }
    public void setOxygen(int held) { oxygen = Math.clamp(held, 0, OXYGEN_MOST); setChanged(); }
    public void setEnergy(int fe) { energy.set(fe); setChanged(); }

    Component says() {
        String state = switch (lamp()) {
            case RUN -> "message.beyondthecosmos.electrolyser.making";
            case DRY -> "message.beyondthecosmos.electrolyser.dry";
            case IDLE -> "message.beyondthecosmos.electrolyser.full";
            default -> "message.beyondthecosmos.electrolyser.no_power";
        };
        Component people = Component.translatable("message.beyondthecosmos.electrolyser.people." + Math.clamp(madeNow, 1, MOST_EACH));
        return Component.translatable("message.beyondthecosmos.electrolyser", Component.translatable(state, people),
                String.format(Locale.ROOT, "%.1f", water.getFluidAmount() / 1000.0), Rooms.clock(oxygen), BatteryBlockEntity.amount(energy.getEnergyStored()));
    }
    Component saysPropellant() {
        String state = !Fuel.enabled() ? "message.beyondthecosmos.electrolyser.propellant.off"
                : level != null && propellantAt > level.getGameTime() - 20 ? "message.beyondthecosmos.electrolyser.propellant.making"
                : "message.beyondthecosmos.electrolyser.propellant.idle";
        return Component.translatable("message.beyondthecosmos.electrolyser.propellant", Component.translatable(state),
                RocketTankBlock.buckets(hydrogen), RocketTankBlock.buckets(liquidOxygen),
                RocketTankBlock.buckets(monopropellant));
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Energy", energy.getEnergyStored());
        tag.put("Water", water.writeToNBT(registries, new CompoundTag()));
        tag.putInt("Oxygen", oxygen);
        tag.putDouble("WaterUsed", waterUsed);
        tag.putInt("LiquidHydrogen", hydrogen);
        tag.putInt("LiquidOxygen", liquidOxygen);
        tag.putInt("Monopropellant", monopropellant);
        tag.putDouble("HydrogenKept", hydrogenKept);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        energy.set(tag.getInt("Energy"));
        water.readFromNBT(registries, tag.getCompound("Water"));
        oxygen = Math.clamp(tag.getInt("Oxygen"), 0, OXYGEN_MOST);
        waterUsed = tag.getDouble("WaterUsed");
        hydrogen = Math.clamp(tag.getInt("LiquidHydrogen"), 0, HYDROGEN_MOST);
        liquidOxygen = Math.clamp(tag.getInt("LiquidOxygen"), 0, LIQUID_OXYGEN_MOST);
        monopropellant = Math.clamp(tag.getInt("Monopropellant"), 0, MONOPROPELLANT_MOST);
        hydrogenKept = tag.getDouble("HydrogenKept");
    }
}
