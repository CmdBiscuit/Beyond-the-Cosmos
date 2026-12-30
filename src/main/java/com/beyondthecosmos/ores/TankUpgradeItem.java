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

/** Bigger tanks for the space suit's pack. */
public final class TankUpgradeItem extends Item {
    private final int level;

    public TankUpgradeItem(Properties properties, int level) {
        super(properties);
        this.level = level;
    }
    public int level() { return level; }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        ItemStack torso = Suit.torso(player);
        if (torso.isEmpty()) {
            if (!world.isClientSide) player.displayClientMessage(Component.translatable("message.beyondthecosmos.tanks.no_torso"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (Suit.tanks(torso) >= level) {
            if (!world.isClientSide) player.displayClientMessage(Component.translatable("message.beyondthecosmos.tanks.already"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!world.isClientSide) {
            torso.set(SuitContent.TANKS.get(), level);
            if (!player.getAbilities().instabuild) stack.shrink(1);
            world.playSound(null, player.blockPosition(), SoundEvents.ARMOR_EQUIP_IRON.value(), SoundSource.PLAYERS, 1, 1.1f);
            player.displayClientMessage(Component.translatable("message.beyondthecosmos.tanks.fitted", Suit.clock(Suit.oxygenFull(torso))), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, world.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        int times = level == 1 ? 2 : 4, oxygen = times * Suit.oxygenTank(), propellant = times * Suit.propellantTank();
        lines.add(Component.translatable("item.beyondthecosmos.tanks.holds", Suit.clock(oxygen), Suit.clock(propellant)).withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable("item.beyondthecosmos.tanks.how").withStyle(ChatFormatting.GRAY));
    }
}
