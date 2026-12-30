package com.beyondthecosmos.ores;

import com.beyondthecosmos.suit.Suit;
import com.beyondthecosmos.suit.SuitContent;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** An oxygen candle of Martian perchlorate. */
public final class OxygenCandleItem extends Item {
    public static final int MINUTES = 10, TICKS = MINUTES * 60 * 20;

    public OxygenCandleItem(Properties properties) { super(properties); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        ItemStack into = Suit.torso(player);
        if (into.isEmpty() || Suit.oxygen(into) >= Suit.oxygenFull(into)) into = emptiestTank(player);
        if (into.isEmpty()) {
            if (!world.isClientSide) player.displayClientMessage(Component.translatable("message.beyondthecosmos.candle.nothing"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!world.isClientSide) {
            Suit.oxygen(into, Suit.oxygen(into) + TICKS);
            if (!player.getAbilities().instabuild) stack.shrink(1);
            world.playSound(null, player.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.6f, 1.4f);
            if (world instanceof ServerLevel level)
                level.sendParticles(ParticleTypes.SMOKE, player.getX(), player.getY() + 1.2, player.getZ(), 8, 0.2, 0.2, 0.2, 0.01);
            player.displayClientMessage(Component.translatable("message.beyondthecosmos.candle.burned", Suit.clock(Suit.oxygen(into))), true);
        }
        return InteractionResultHolder.sidedSuccess(stack, world.isClientSide);
    }

    private static ItemStack emptiestTank(Player player) {
        ItemStack best = ItemStack.EMPTY;
        for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
            ItemStack tank = player.getInventory().getItem(slot);
            if (!tank.is(SuitContent.OXYGEN_TANK.get()) || Suit.oxygen(tank) >= Suit.oxygenFull(tank)) continue;
            if (best.isEmpty() || Suit.oxygen(tank) < Suit.oxygen(best)) best = tank;
        }
        return best;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.beyondthecosmos.oxygen_candle.info", MINUTES).withStyle(ChatFormatting.GRAY));
    }
}
