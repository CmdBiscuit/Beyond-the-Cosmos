package com.beyondthecosmos.suit;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** A spare tank for the space suit: oxygen, or propellant for the pack. */
public final class TankItem extends Item {
    private final boolean oxygen;
    public TankItem(Item.Properties properties, boolean oxygen) {
        super(properties);
        this.oxygen = oxygen;
    }
    public boolean oxygen() { return oxygen; }
    public int held(ItemStack stack) { return oxygen ? Suit.oxygen(stack) : Suit.propellant(stack); }
    public int full() { return oxygen ? Suit.oxygenTank() : Suit.propellantTank(); }

    @Override public boolean isBarVisible(ItemStack stack) { return held(stack) < full(); }
    @Override public int getBarWidth(ItemStack stack) { return Math.round(13f * held(stack) / full()); }
    @Override public int getBarColor(ItemStack stack) { return oxygen ? 0x5FC8E8 : 0xFFB43C; }
    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        if (oxygen) lines.add(Component.translatable("item.beyondthecosmos.suit.oxygen", Suit.clock(held(stack))).withStyle(ChatFormatting.AQUA));
        else lines.add(Component.translatable("item.beyondthecosmos.suit.propellant", held(stack) * 100 / full()).withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("item.beyondthecosmos.suit.tank").withStyle(ChatFormatting.GRAY));
    }
    @Override public boolean shouldCauseReequipAnimation(ItemStack from, ItemStack to, boolean slotChanged) {
        return slotChanged || from.getItem() != to.getItem();
    }
}
