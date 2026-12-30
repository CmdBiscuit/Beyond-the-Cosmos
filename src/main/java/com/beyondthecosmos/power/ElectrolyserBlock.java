package com.beyondthecosmos.power;

import com.beyondthecosmos.fuel.FuelContent;
import com.beyondthecosmos.fuel.Propellant;
import com.beyondthecosmos.fuel.PropellantCanisterItem;
import com.beyondthecosmos.fuel.RocketTankBlock;
import com.beyondthecosmos.rooms.Rooms;
import com.beyondthecosmos.suit.Suit;
import com.beyondthecosmos.suit.SuitContent;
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
import net.neoforged.neoforge.fluids.FluidUtil;
import org.jetbrains.annotations.Nullable;

public class ElectrolyserBlock extends BaseEntityBlock {
    public static final MapCodec<ElectrolyserBlock> CODEC = simpleCodec(ElectrolyserBlock::new);
    public static final EnumProperty<Lamp> LAMP = EnumProperty.create("lamp", Lamp.class);

    public enum Lamp implements StringRepresentable {
        OFF, RUN, DRY, IDLE;
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public ElectrolyserBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LAMP, Lamp.DRY));
    }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(LAMP); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof ElectrolyserBlockEntity it)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (stack.is(FuelContent.CANISTER.get())) {
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;
            int moved = it.fillCanister(stack);
            if (moved > 0) {
                level.playSound(null, pos, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 0.6f, 1.3f);
                var held = PropellantCanisterItem.held(stack);
                var propellant = Propellant.of(held);
                if (propellant != null) player.displayClientMessage(Component.translatable("item.beyondthecosmos.propellant_canister.holds", propellant.title(),
                        RocketTankBlock.buckets(held.getAmount()), RocketTankBlock.buckets(PropellantCanisterItem.CAPACITY)), true);
            } else player.displayClientMessage(Component.translatable("message.beyondthecosmos.electrolyser.no_propellant"), true);
            return ItemInteractionResult.CONSUME;
        }
        if (FluidUtil.getFluidHandler(stack).isPresent()) {
            return FluidUtil.interactWithFluidHandler(player, hand, level, pos, hit.getDirection()) ? ItemInteractionResult.sidedSuccess(level.isClientSide)
                    : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (ElectrolyserBlockEntity.water(stack) > 0) {
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;
            if (it.melt(stack, 1) > 0) {
                if (!player.getAbilities().instabuild) stack.shrink(1);
                level.playSound(null, pos, SoundEvents.BUCKET_EMPTY, SoundSource.BLOCKS, 0.5f, 1.4f);
            } else player.displayClientMessage(Component.translatable("message.beyondthecosmos.electrolyser.tank_full"), true);
            return ItemInteractionResult.CONSUME;
        }
        if (stack.is(SuitContent.OXYGEN_TANK.get()) || stack.is(SuitContent.TORSO.get())) {
            if (level.isClientSide) return ItemInteractionResult.SUCCESS;
            int moved = it.fill(stack);
            if (moved > 0) level.playSound(null, pos, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.7f, 0.9f);
            player.displayClientMessage(moved > 0 ? Component.translatable("message.beyondthecosmos.electrolyser.filled", Rooms.clock(moved),
                    Suit.clock(Suit.oxygen(stack))) : Component.translatable("message.beyondthecosmos.electrolyser.no_oxygen"), true);
            return ItemInteractionResult.CONSUME;
        }
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ElectrolyserBlockEntity it)
            player.displayClientMessage(player.isShiftKeyDown() ? it.saysPropellant() : it.says(), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("block.beyondthecosmos.electrolyser.hint").withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("block.beyondthecosmos.electrolyser.use").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("block.beyondthecosmos.electrolyser.propellant").withStyle(ChatFormatting.GRAY));
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new ElectrolyserBlockEntity(pos, state); }
    @Nullable @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, PowerContent.ELECTROLYSER_ENTITY.get(), ElectrolyserBlockEntity::serverTick);
    }
}
