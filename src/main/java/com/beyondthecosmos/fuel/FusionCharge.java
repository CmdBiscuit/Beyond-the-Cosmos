package com.beyondthecosmos.fuel;

import com.beyondthecosmos.ores.OresContent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;

/** The fusion torch's fuel: helium-3 and deuterium loaded into it. */
public final class FusionCharge {
    public static final int MOST = 16;
    public static final int PAIR_TICKS = (int) Math.round(2_400 * Fuel.STRETCH);
    private int helium, deuterium;
    private double burning;
    private final Runnable changed;

    public FusionCharge(Runnable changed) { this.changed = changed; }

    public int helium() { return helium; }
    public int deuterium() { return deuterium; }
    public double burning() { return burning; }
    public double ticksLeft() { return burning + Math.min(helium, deuterium) * (double) PAIR_TICKS; }

    public static int fuel(ItemStack stack) {
        if (stack.is(OresContent.HELIUM3.get())) return 0;
        if (stack.is(OresContent.DEUTERIUM.get())) return 1;
        return -1;
    }
    public int feed(ItemStack stack, int most) {
        int which = fuel(stack);
        if (which < 0) return 0;
        int held = which == 0 ? helium : deuterium, count = Math.max(0, Math.min(Math.min(most, stack.getCount()), MOST - held));
        if (count <= 0) return 0;
        if (which == 0) helium += count; else deuterium += count;
        changed.run();
        return count;
    }
    double burn(double need) {
        if (need <= 0) return 1;
        if (burning < need && helium > 0 && deuterium > 0) {
            helium--;
            deuterium--;
            burning += PAIR_TICKS;
        }
        double got = Math.min(burning, need);
        burning -= got;
        if (got > 0) changed.run();
        return got / need;
    }

    private final IItemHandler inlet = new IItemHandler() {
        @Override public int getSlots() { return 2; }
        @Override public ItemStack getStackInSlot(int slot) {
            return slot == 0 ? new ItemStack(OresContent.HELIUM3.get(), helium) : new ItemStack(OresContent.DEUTERIUM.get(), deuterium);
        }
        @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
            if (fuel(stack) != slot) return stack;
            int held = slot == 0 ? helium : deuterium, count = Math.min(stack.getCount(), MOST - held);
            if (count <= 0) return stack;
            if (!simulate) feed(stack, count);
            return stack.copyWithCount(stack.getCount() - count);
        }
        @Override public ItemStack extractItem(int slot, int amount, boolean simulate) { return ItemStack.EMPTY; }
        @Override public int getSlotLimit(int slot) { return MOST; }
        @Override public boolean isItemValid(int slot, ItemStack stack) { return fuel(stack) == slot; }
    };
    public IItemHandler inlet() { return inlet; }

    public void set(int helium, int deuterium, double burning) {
        this.helium = Math.clamp(helium, 0, MOST);
        this.deuterium = Math.clamp(deuterium, 0, MOST);
        this.burning = Math.clamp(burning, 0, PAIR_TICKS);
        changed.run();
    }

    public void save(CompoundTag tag) {
        tag.putInt("Helium3", helium);
        tag.putInt("Deuterium", deuterium);
        tag.putDouble("Burning", burning);
    }
    public void load(CompoundTag tag) {
        helium = Math.clamp(tag.getInt("Helium3"), 0, MOST);
        deuterium = Math.clamp(tag.getInt("Deuterium"), 0, MOST);
        burning = Math.clamp(tag.getDouble("Burning"), 0, PAIR_TICKS);
    }
}
