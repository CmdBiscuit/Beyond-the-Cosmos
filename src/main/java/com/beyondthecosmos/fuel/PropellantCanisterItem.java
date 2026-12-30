package com.beyondthecosmos.fuel;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.SimpleFluidContent;
import net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack;

/** The Propellant Canister: eight buckets of any one propellant, carried by hand. */
public class PropellantCanisterItem extends Item {
    public static final int CAPACITY = RocketTankBlockEntity.CAPACITY;

    public PropellantCanisterItem(Properties properties) { super(properties); }

    public static final class Content extends FluidHandlerItemStack {
        public Content(ItemStack stack) { super(FuelContent.CANISTER_CONTENT, stack, CAPACITY); }
        @Override public boolean canFillFluidType(FluidStack fluid) { return Propellant.of(fluid) != null; }
        @Override public boolean isFluidValid(int tank, FluidStack stack) { return Propellant.of(stack) != null; }
    }

    public static FluidStack held(ItemStack stack) { return stack.getOrDefault(FuelContent.CANISTER_CONTENT.get(), SimpleFluidContent.EMPTY).copy(); }

    @Override public boolean isBarVisible(ItemStack stack) { return !held(stack).isEmpty(); }
    @Override public int getBarWidth(ItemStack stack) { return Math.round(13f * Math.min(CAPACITY, held(stack).getAmount()) / CAPACITY); }
    @Override public int getBarColor(ItemStack stack) {
        Propellant propellant = Propellant.of(held(stack));
        return propellant == null ? 0x808080 : propellant.colour & 0xFFFFFF;
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        FluidStack held = held(stack);
        Propellant propellant = Propellant.of(held);
        if (propellant == null) tooltip.add(Component.translatable("item.beyondthecosmos.propellant_canister.empty").withStyle(ChatFormatting.GRAY));
        else tooltip.add(Component.translatable("item.beyondthecosmos.propellant_canister.holds", propellant.title(),
                RocketTankBlock.buckets(held.getAmount()), RocketTankBlock.buckets(CAPACITY)).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.beyondthecosmos.propellant_canister.use").withStyle(ChatFormatting.GRAY));
    }
}
