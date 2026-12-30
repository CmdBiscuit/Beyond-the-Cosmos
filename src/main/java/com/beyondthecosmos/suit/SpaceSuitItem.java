package com.beyondthecosmos.suit;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** A piece of the space suit. */
public final class SpaceSuitItem extends ArmorItem {
    public SpaceSuitItem(ArmorItem.Type type, Item.Properties properties) { super(SuitContent.MATERIAL, type, properties); }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        if (getType() == ArmorItem.Type.CHESTPLATE) {
            lines.add(Component.translatable("item.beyondthecosmos.suit.oxygen", Suit.clock(Suit.oxygen(stack))).withStyle(ChatFormatting.AQUA));
            lines.add(Component.translatable("item.beyondthecosmos.suit.propellant", Suit.propellant(stack) * 100 / Suit.propellantFull(stack)).withStyle(ChatFormatting.GOLD));
            if (Suit.tanks(stack) > 0) lines.add(Component.translatable("item.beyondthecosmos.suit.tanks." + Suit.tanks(stack), Suit.clock(Suit.oxygenFull(stack))).withStyle(ChatFormatting.DARK_AQUA));
            if (Suit.lined(stack)) lines.add(Component.translatable("item.beyondthecosmos.suit.heat_liner").withStyle(ChatFormatting.GOLD));
            if (Suit.fusion(stack)) lines.add(Component.translatable("item.beyondthecosmos.suit.fusion_pack", Suit.clock(Suit.propellantFull(stack))).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        if (stack.is(SuitContent.MAGNETIC_BOOTS.get())) lines.add(Component.translatable("item.beyondthecosmos.magnetic_boots.info").withStyle(ChatFormatting.DARK_AQUA));
        lines.add(Component.translatable("item.beyondthecosmos.suit.all_four").withStyle(ChatFormatting.GRAY));
    }
    @Override public boolean shouldCauseReequipAnimation(ItemStack from, ItemStack to, boolean slotChanged) {
        return slotChanged || from.getItem() != to.getItem();
    }
}
