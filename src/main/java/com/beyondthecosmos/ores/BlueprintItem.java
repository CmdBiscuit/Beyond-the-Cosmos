package com.beyondthecosmos.ores;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ItemLike;

/** A blueprint found in a lost mission. */
public final class BlueprintItem extends Item {
    private final Supplier<? extends ItemLike> part;

    public BlueprintItem(Properties properties, Supplier<? extends ItemLike> part) {
        super(properties);
        this.part = part;
    }

    public ItemLike part() { return part.get(); }

    @Override public boolean hasCraftingRemainingItem(ItemStack stack) { return true; }
    @Override public ItemStack getCraftingRemainingItem(ItemStack stack) { return stack.copyWithCount(1); }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.beyondthecosmos.blueprint.part", part.get().asItem().getDescription()).withStyle(ChatFormatting.GOLD));
        lines.add(Component.translatable("item.beyondthecosmos.blueprint.kept").withStyle(ChatFormatting.GRAY));
    }
}
