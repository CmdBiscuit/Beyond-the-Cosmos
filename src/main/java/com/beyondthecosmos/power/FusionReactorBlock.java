package com.beyondthecosmos.power;

import com.mojang.serialization.MapCodec;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** The fusion reactor: black. */
public class FusionReactorBlock extends BaseEntityBlock {
    public static final MapCodec<FusionReactorBlock> CODEC = simpleCodec(FusionReactorBlock::new);
    public static final EnumProperty<Lamp> LAMP = EnumProperty.create("lamp", Lamp.class);

    public enum Lamp implements StringRepresentable {
        OFF, RUN, IDLE;
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public FusionReactorBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LAMP, Lamp.OFF));
    }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(LAMP); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (FusionReactorBlockEntity.fuel(stack) < 0) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof FusionReactorBlockEntity it)) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        int fed = it.feed(stack, 1);
        if (fed > 0) {
            if (!player.getAbilities().instabuild) stack.shrink(fed);
            level.playSound(null, pos, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 0.4f, 1.6f);
        }
        player.displayClientMessage(fed > 0 ? it.says() : Component.translatable("message.beyondthecosmos.fusion_reactor.fuel_full"), true);
        return ItemInteractionResult.CONSUME;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof FusionReactorBlockEntity it) player.displayClientMessage(it.says(), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("block.beyondthecosmos.fusion_reactor.hint", FusionReactorBlockEntity.output()).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("block.beyondthecosmos.fusion_reactor.use").withStyle(ChatFormatting.GRAY));
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new FusionReactorBlockEntity(pos, state); }
    @Nullable @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, PowerContent.FUSION_REACTOR_ENTITY.get(), FusionReactorBlockEntity::serverTick);
    }
}
