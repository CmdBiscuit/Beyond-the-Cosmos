package com.beyondthecosmos.rocketry;

import com.beyondthecosmos.rocketry.sable.PanelAssembly;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/** Pairs thrusters and RCS blocks with a rocket control panel. */
public class ThrusterLinkerItem extends Item {
    public ThrusterLinkerItem(Properties properties) { super(properties); }

    private static Boolean assembles;
    public static boolean assembles() {
        if (assembles == null) assembles = !ModList.get().isLoaded("aeronautics");
        return assembles;
    }

    @Override public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        var entity = context.getLevel().getBlockEntity(context.getClickedPos());
        return entity instanceof ControlPanelBlockEntity || entity instanceof RocketPart ? useOn(context) : InteractionResult.PASS;
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        var stack = context.getItemInHand();
        var entity = level.getBlockEntity(context.getClickedPos());
        if (entity instanceof ControlPanelBlockEntity panel) {
            if (player != null && player.isShiftKeyDown() && assembles()) {
                if (level instanceof ServerLevel server) PanelAssembly.click(player, server, panel);
                return InteractionResult.sidedSuccess(level.isClientSide);
            }
            if (!level.isClientSide) {
                stack.set(RocketryContent.LINKED_PANEL.get(), panel.network());
                tell(player, Component.translatable("message.beyondthecosmos.linker_set"));
                effect(level, context.getClickedPos().getCenter(), 1.4f);
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        if (entity instanceof RocketPart part) {
            boolean rcs = part instanceof RcsThrusterBlockEntity;
            if (!level.isClientSide) {
                var panel = stack.get(RocketryContent.LINKED_PANEL.get());
                if (player != null && player.isShiftKeyDown()) {
                    part.pair(null);
                    tell(player, Component.translatable(rcs ? "message.beyondthecosmos.linker_unpaired_rcs" : "message.beyondthecosmos.linker_unpaired"));
                    effect(level, context.getClickedPos().getCenter(), 0.7f);
                } else if (panel == null) {
                    tell(player, Component.translatable("message.beyondthecosmos.linker_needs_panel"));
                } else {
                    part.pair(panel);
                    tell(player, rcs ? Component.translatable("message.beyondthecosmos.linker_paired_rcs", RocketNetworks.rcs(level, panel))
                            : Component.translatable("message.beyondthecosmos.linker_paired", RocketNetworks.thrusters(level, panel)));
                    effect(level, context.getClickedPos().getCenter(), 1.8f);
                }
            }
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return InteractionResult.PASS;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown() && stack.has(RocketryContent.LINKED_PANEL.get())) {
            if (!level.isClientSide) {
                stack.remove(RocketryContent.LINKED_PANEL.get());
                tell(player, Component.translatable("message.beyondthecosmos.linker_cleared"));
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        return InteractionResultHolder.pass(stack);
    }

    @Override public boolean isFoil(ItemStack stack) { return stack.has(RocketryContent.LINKED_PANEL.get()); }
    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(stack.has(RocketryContent.LINKED_PANEL.get())
                ? "tooltip.beyondthecosmos.linker_linked" : "tooltip.beyondthecosmos.linker_empty").withStyle(ChatFormatting.GRAY));
        if (assembles()) lines.add(Component.translatable("tooltip.beyondthecosmos.linker_assembles").withStyle(ChatFormatting.GRAY));
    }

    private static void tell(Player player, Component message) { if (player != null) player.displayClientMessage(message, true); }
    private static void effect(Level level, Vec3 at, float pitch) {
        level.playSound(null, at.x, at.y, at.z, SoundEvents.NOTE_BLOCK_CHIME.value(), SoundSource.BLOCKS, 0.6f, pitch);
        if (level instanceof ServerLevel server) server.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y + 0.3, at.z, 8, 0.3, 0.3, 0.3, 0.05);
    }
}
