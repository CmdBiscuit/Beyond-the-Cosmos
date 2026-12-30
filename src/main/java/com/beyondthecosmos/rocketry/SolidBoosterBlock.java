package com.beyondthecosmos.rocketry;

import com.beyondthecosmos.fuel.Fuel;
import com.beyondthecosmos.ores.OresContent;
import com.beyondthecosmos.space.BlockHeat;
import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

public class SolidBoosterBlock extends ThrusterBlock {
    public static final double THRUST = 5 * BASIC_THRUST;
    public static final int QUARTERS = 4, QUARTER_TICKS = (int) Math.round(75 * Fuel.STRETCH),
            BURN_TICKS = QUARTERS * QUARTER_TICKS;
    public static final IntegerProperty FUEL = IntegerProperty.create("fuel", 0, QUARTERS);
    public static final MapCodec<SolidBoosterBlock> BOOSTER_CODEC = simpleCodec(SolidBoosterBlock::new);

    public SolidBoosterBlock(Properties properties) {
        super(properties, THRUST, BlockHeat.ENGINE, 0, 0.8f);
        registerDefaultState(defaultBlockState().setValue(FUEL, QUARTERS));
    }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return BOOSTER_CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(FUEL);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(OresContent.PERCHLORATE.get())) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        boolean lit = level.getBlockEntity(pos) instanceof ThrusterBlockEntity booster && booster.lit();
        if (lit || state.getValue(FUEL) >= QUARTERS) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable(lit
                    ? "message.beyondthecosmos.booster_burning" : "message.beyondthecosmos.booster_full"), true);
            return ItemInteractionResult.CONSUME;
        }
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        int fuel = state.getValue(FUEL) + 1;
        level.setBlock(pos, state.setValue(FUEL, fuel), Block.UPDATE_ALL);
        if (!player.getAbilities().instabuild) stack.shrink(1);
        level.playSound(null, pos, SoundEvents.SAND_PLACE, SoundSource.BLOCKS, 0.8f, 0.8f);
        player.displayClientMessage(Component.translatable("message.beyondthecosmos.booster_filled", fuel * 100 / QUARTERS), true);
        return ItemInteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        var kept = stack.get(DataComponents.BLOCK_STATE);
        Integer fuel = kept == null ? null : kept.get(FUEL);
        int quarters = fuel == null ? QUARTERS : fuel;
        lines.add(Component.translatable("block.beyondthecosmos.solid_rocket_booster.fill", quarters * 100 / QUARTERS).withStyle(quarters > 0 ? ChatFormatting.GOLD : ChatFormatting.RED));
        lines.add(Component.translatable("block.beyondthecosmos.solid_rocket_booster.info", BURN_TICKS / 20).withStyle(ChatFormatting.GRAY));
    }
}
