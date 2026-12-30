package com.beyondthecosmos.rooms;

import com.beyondthecosmos.rooms.sable.SableRooms;
import com.beyondthecosmos.suit.Suit;
import com.beyondthecosmos.suit.SuitContent;
import java.util.Arrays;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.items.IItemHandler;

/** An Oxygen Supply's store and what it remembers. */
public class OxygenSupplyBlockEntity extends BlockEntity {
    private static final boolean SABLE = ModList.get().isLoaded("sable");
    private int oxygen;
    private final float[] kept = new float[6];
    long seen = Long.MIN_VALUE;
    private boolean sealed, air, leak;
    private int cells;
    private float fullest;
    private final float[] now = new float[6];
    private Room counted;
    private int shownAt = -100;

    public OxygenSupplyBlockEntity(BlockPos pos, BlockState state) { super(RoomsContent.OXYGEN_SUPPLY_ENTITY.get(), pos, state); }

    public static void serverTick(Level level, BlockPos pos, BlockState state, OxygenSupplyBlockEntity supply) {
        if (!(level instanceof ServerLevel server)) return;
        if (SABLE && SableRooms.leftBehind(supply)) return;
        supply.seen = level.getGameTime();
        Rooms.seen(server, supply);
        if (supply.oxygen < Rooms.STORE_FULL && level.getGameTime() % 20 == 0 && Suit.breathable(level.dimension())) supply.add(Rooms.STORE_FILL);
    }

    public int oxygen() { return oxygen; }
    public int take(int want) {
        int got = Math.clamp(want, 0, oxygen);
        if (got > 0) { oxygen -= got; setChanged(); }
        return got;
    }
    public int add(int given) {
        int taken = Math.clamp(given, 0, Rooms.STORE_FULL - oxygen);
        if (taken > 0) { oxygen += taken; setChanged(); }
        return taken;
    }
    public void set(int held) { oxygen = Math.clamp(held, 0, Rooms.STORE_FULL); setChanged(); }
    public int roomFor(ItemStack stack) {
        int worth = Rooms.worth(stack);
        return worth <= 0 ? 0 : Math.min(stack.getCount(), (Rooms.STORE_FULL - oxygen) / worth);
    }
    public int put(ItemStack stack, int most) {
        int count = Math.min(most, roomFor(stack));
        if (count > 0) add(count * Rooms.worth(stack));
        return count;
    }

    private final IItemHandler inlet = new IItemHandler() {
        @Override public int getSlots() { return 1; }
        @Override public ItemStack getStackInSlot(int slot) { return ItemStack.EMPTY; }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            int count = roomFor(stack);
            if (count <= 0) return stack;
            if (!simulate) add(count * Rooms.worth(stack));
            return stack.copyWithCount(stack.getCount() - count);
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
        @Override public int getSlotLimit(int slot) { return 64; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return Rooms.worth(stack) > 0; }
    };
    public IItemHandler inlet() { return inlet; }

    float kept(Direction face) { return kept[face.get3DDataValue()]; }

    void clearRooms() {
        sealed = air = leak = false;
        cells = 0;
        fullest = 0;
        counted = null;
        Arrays.fill(now, 0);
    }
    void touches(Room room, Direction face) {
        if (room.draining) { leak = true; return; }
        sealed = true;
        air |= room.breathable();
        fullest = Math.max(fullest, room.pressure);
        now[face.get3DDataValue()] = room.pressure;
        if (counted != room) { cells += room.size(); counted = room; }
    }
    void show(ServerLevel level) {
        boolean changed = false;
        for (int face = 0; face < 6; face++) {
            if (kept[face] != now[face] && (Math.abs(kept[face] - now[face]) >= 0.02f || now[face] == 0 || now[face] == 1)) { kept[face] = now[face]; changed = true; }
        }
        if (changed) setChanged();
        BlockState state = getBlockState();
        if (!(state.getBlock() instanceof OxygenSupplyBlock)) return;
        var lamp = lamp();
        int gauge = OxygenSupplyBlock.level(oxygen);
        if (state.getValue(OxygenSupplyBlock.LAMP) == lamp && state.getValue(OxygenSupplyBlock.LEVEL) == gauge) return;
        int tick = level.getServer().getTickCount();
        if (lamp != OxygenSupplyBlock.Lamp.LEAK && tick - shownAt < 5 && tick >= shownAt) return;
        shownAt = tick;
        level.setBlock(worldPosition, state.setValue(OxygenSupplyBlock.LAMP, lamp).setValue(OxygenSupplyBlock.LEVEL, gauge), Block.UPDATE_ALL);
    }
    public OxygenSupplyBlock.Lamp lamp() {
        if (leak) return OxygenSupplyBlock.Lamp.LEAK;
        if (sealed) return air || oxygen > 0 ? OxygenSupplyBlock.Lamp.SEALED : OxygenSupplyBlock.Lamp.OFF;
        return oxygen > 0 ? OxygenSupplyBlock.Lamp.OPEN : OxygenSupplyBlock.Lamp.OFF;
    }
    Component says() {
        String store = Rooms.clock(oxygen);
        if (leak) return Component.translatable("message.beyondthecosmos.oxygen_supply.leak", store);
        if (sealed) return Component.translatable("message.beyondthecosmos.oxygen_supply.sealed", store, cells, Math.round(fullest * 100));
        return Component.translatable("message.beyondthecosmos.oxygen_supply.open", store);
    }
    public boolean sealed() { return sealed; }
    public boolean leaking() { return leak; }
    public int cells() { return cells; }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Oxygen", oxygen);
        for (int face = 0; face < 6; face++) if (kept[face] > 0) tag.putFloat("Air" + face, kept[face]);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        oxygen = Math.clamp(tag.getInt("Oxygen"), 0, Rooms.STORE_FULL);
        for (int face = 0; face < 6; face++) kept[face] = Math.clamp(tag.getFloat("Air" + face), 0, 1);
    }
    @Override protected void applyImplicitComponents(BlockEntity.DataComponentInput input) {
        super.applyImplicitComponents(input);
        oxygen = Math.clamp(input.getOrDefault(SuitContent.OXYGEN.get(), 0), 0, Rooms.STORE_FULL);
    }
    @Override protected void collectImplicitComponents(DataComponentMap.Builder builder) {
        super.collectImplicitComponents(builder);
        builder.set(SuitContent.OXYGEN.get(), oxygen);
    }
    @Override public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove("Oxygen");
        for (int face = 0; face < 6; face++) tag.remove("Air" + face);
    }
}
