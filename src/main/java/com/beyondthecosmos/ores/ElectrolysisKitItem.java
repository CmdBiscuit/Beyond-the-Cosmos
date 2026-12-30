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
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;

/** Europa's electrolysis kit. */
public final class ElectrolysisKitItem extends Item {
    public static final int COOLDOWN = 40;

    public ElectrolysisKitItem(Properties properties) { super(properties); }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        ItemStack into = Suit.torso(player);
        if (into.isEmpty() || Suit.oxygen(into) >= Suit.oxygenFull(into)) into = emptiestTank(player);
        if (into.isEmpty()) {
            if (!world.isClientSide) player.displayClientMessage(Component.translatable("message.beyondthecosmos.electrolysis.nothing"), true);
            return InteractionResultHolder.fail(stack);
        }
        int water = waterSlot(player, hand);
        if (water < 0) {
            if (!world.isClientSide) player.displayClientMessage(Component.translatable("message.beyondthecosmos.electrolysis.no_water"), true);
            return InteractionResultHolder.fail(stack);
        }
        if (!world.isClientSide) {
            Suit.oxygen(into, Suit.oxygenFull(into));
            if (!player.getAbilities().instabuild) {
                if (water == OFF_HAND) player.setItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, new ItemStack(Items.BUCKET));
                else player.getInventory().setItem(water, new ItemStack(Items.BUCKET));
            }
            world.playSound(null, player.blockPosition(), SoundEvents.BREWING_STAND_BREW, SoundSource.PLAYERS, 0.8f, 1.3f);
            if (world instanceof ServerLevel level)
                level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 1.1, player.getZ(), 6, 0.2, 0.15, 0.2, 0.01);
            player.displayClientMessage(Component.translatable("message.beyondthecosmos.electrolysis.filled", Suit.clock(Suit.oxygen(into))), true);
        }
        player.getCooldowns().addCooldown(this, COOLDOWN);
        return InteractionResultHolder.sidedSuccess(stack, world.isClientSide);
    }

    private static final int OFF_HAND = -2;
    private static int waterSlot(Player player, InteractionHand hand) {
        if (player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND).is(Items.WATER_BUCKET)) return OFF_HAND;
        for (int slot = 0; slot < player.getInventory().items.size(); slot++)
            if (player.getInventory().items.get(slot).is(Items.WATER_BUCKET)) return slot;
        return -1;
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
        lines.add(Component.translatable("item.beyondthecosmos.electrolysis_kit.info").withStyle(ChatFormatting.AQUA));
    }
}
