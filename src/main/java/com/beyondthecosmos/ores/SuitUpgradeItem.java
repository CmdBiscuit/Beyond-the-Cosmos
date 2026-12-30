package com.beyondthecosmos.ores;

import com.beyondthecosmos.suit.Suit;
import com.beyondthecosmos.suit.SuitContent;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

public final class SuitUpgradeItem extends Item {
    public enum Kind { HEAT_LINER, FUSION_PACK }
    private final Kind kind;

    public SuitUpgradeItem(Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
    }
    public Kind kind() { return kind; }

    private boolean fitted(ItemStack torso) { return kind == Kind.HEAT_LINER ? Suit.lined(torso) : Suit.fusion(torso); }
    private String name() { return kind == Kind.HEAT_LINER ? "heat_liner" : "fusion_pack"; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        ItemStack torso = Suit.torso(player);
        if (torso.isEmpty()) {
            if (!world.isClientSide) player.displayClientMessage(Component.translatable("message.beyondthecosmos." + name() + ".no_torso"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (fitted(torso)) {
            if (!world.isClientSide) player.displayClientMessage(Component.translatable("message.beyondthecosmos." + name() + ".already"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!world.isClientSide) {
            torso.set(kind == Kind.HEAT_LINER ? SuitContent.HEAT_LINER.get() : SuitContent.FUSION_PACK.get(), true);
            if (!player.getAbilities().instabuild) stack.shrink(1);
            world.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_NETHERITE.value(), SoundSource.PLAYERS, 1, kind == Kind.HEAT_LINER ? 0.9f : 1.2f);
            player.displayClientMessage(kind == Kind.HEAT_LINER
                    ? Component.translatable("message.beyondthecosmos.heat_liner.fitted")
                    : Component.translatable("message.beyondthecosmos.fusion_pack.fitted", Suit.clock(Suit.propellantFull(torso))), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, world.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        if (kind == Kind.HEAT_LINER)
            lines.add(Component.translatable("item.beyondthecosmos.heat_liner.info", Math.round((1 - Suit.HEAT_LINER_LETS_THROUGH) * 100)).withStyle(ChatFormatting.GOLD));
        else lines.add(Component.translatable("item.beyondthecosmos.fusion_pack.info", Suit.FUSION_TIMES).withStyle(ChatFormatting.LIGHT_PURPLE));
        lines.add(Component.translatable("item.beyondthecosmos.suit_upgrade.how").withStyle(ChatFormatting.GRAY));
    }
}
