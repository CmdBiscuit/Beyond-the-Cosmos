package com.beyondthecosmos.rooms;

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
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

/** The Oxygen Supply. */
public class OxygenSupplyBlock extends BaseEntityBlock {
    public static final MapCodec<OxygenSupplyBlock> CODEC = simpleCodec(OxygenSupplyBlock::new);
    public static final EnumProperty<Lamp> LAMP = EnumProperty.create("lamp", Lamp.class);
    public static final IntegerProperty LEVEL = IntegerProperty.create("level", 0, 4);

    public enum Lamp implements StringRepresentable {
        OFF, SEALED, OPEN, LEAK;
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public OxygenSupplyBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(LAMP, Lamp.OFF).setValue(LEVEL, 0));
    }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(LAMP, LEVEL); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    public static int level(int oxygen) { return oxygen <= 0 ? 0 : Math.min(4, 1 + (int) ((long) (oxygen - 1) * 4 / Rooms.STORE_FULL)); }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(SuitContent.OXYGEN_TANK.get())) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof OxygenSupplyBlockEntity supply)) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        int held = Suit.oxygen(stack);
        if (held <= 0) player.displayClientMessage(Component.translatable("message.beyondthecosmos.oxygen_supply.tank_empty"), true);
        else if (supply.oxygen() >= Rooms.STORE_FULL) player.displayClientMessage(Component.translatable("message.beyondthecosmos.oxygen_supply.full"), true);
        else {
            int poured = supply.add(held);
            if (!player.getAbilities().instabuild) Suit.oxygen(stack, held - poured);
            level.playSound(null, pos, SoundEvents.BOTTLE_EMPTY, SoundSource.BLOCKS, 0.8f, 0.7f);
            player.displayClientMessage(Component.translatable("message.beyondthecosmos.oxygen_supply.poured", Rooms.clock(poured), Rooms.clock(supply.oxygen())), true);
        }
        return ItemInteractionResult.CONSUME;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof OxygenSupplyBlockEntity supply) player.displayClientMessage(supply.says(), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("item.beyondthecosmos.suit.oxygen", Rooms.clock(stack.getOrDefault(SuitContent.OXYGEN.get(), 0))).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("block.beyondthecosmos.oxygen_supply.hint").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("block.beyondthecosmos.oxygen_supply.use").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new OxygenSupplyBlockEntity(pos, state); }
    @Nullable @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, RoomsContent.OXYGEN_SUPPLY_ENTITY.get(), OxygenSupplyBlockEntity::serverTick);
    }
}
