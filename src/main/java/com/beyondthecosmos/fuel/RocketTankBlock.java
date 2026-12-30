package com.beyondthecosmos.fuel;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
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
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidUtil;

/** A rocket's propellant tank. */
public class RocketTankBlock extends BaseEntityBlock {
    public static final MapCodec<RocketTankBlock> CODEC = RecordCodecBuilder.mapCodec(it -> it.group(
            Propellant.CODEC.fieldOf("propellant").forGetter(block -> block.propellant), propertiesCodec()).apply(it, RocketTankBlock::new));
    public static final Map<Direction, BooleanProperty> JOINED = PipeBlock.PROPERTY_BY_DIRECTION;
    public static final IntegerProperty FILL = IntegerProperty.create("fill", 0, 8);

    public final Propellant propellant;

    public RocketTankBlock(Propellant propellant, Properties properties) {
        super(properties);
        this.propellant = propellant;
        BlockState state = stateDefinition.any().setValue(FILL, 0);
        for (var joined : JOINED.values()) state = state.setValue(joined, false);
        registerDefaultState(state);
    }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(PipeBlock.NORTH, PipeBlock.EAST, PipeBlock.SOUTH, PipeBlock.WEST, PipeBlock.UP, PipeBlock.DOWN, FILL);
    }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    public static int fillOf(int millibuckets) {
        return millibuckets <= 0 ? 0 : Math.clamp(Math.round(millibuckets * 8f / RocketTankBlockEntity.CAPACITY), 1, 8);
    }

    @Override protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState old, boolean moving) {
        super.onPlace(state, level, pos, old, moving);
        if (!level.isClientSide && !moving && !old.is(this)) level.scheduleTick(pos, this, 1);
    }
    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        TankGroup.reform(level, pos, this);
    }
    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState now, boolean moving) {
        boolean gone = !now.is(this);
        super.onRemove(state, level, pos, now, moving);
        if (gone && !level.isClientSide && !moving) TankGroup.reform(level, pos, this);
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) {
        BlockState turned = state;
        for (Direction side : Direction.Plane.HORIZONTAL) turned = turned.setValue(JOINED.get(rotation.rotate(side)), state.getValue(JOINED.get(side)));
        return turned;
    }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        BlockState turned = state;
        for (Direction side : Direction.Plane.HORIZONTAL) turned = turned.setValue(JOINED.get(mirror.mirror(side)), state.getValue(JOINED.get(side)));
        return turned;
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (FluidUtil.getFluidHandler(stack).isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (FluidUtil.interactWithFluidHandler(player, hand, level, pos, hit.getDirection())) return ItemInteractionResult.sidedSuccess(level.isClientSide);
        if (!level.isClientSide) player.displayClientMessage(Component.translatable("message.beyondthecosmos.rocket_tank.wrong", propellant.title()), true);
        return ItemInteractionResult.CONSUME;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof RocketTankBlockEntity tank) {
            TankGroup group = tank.group();
            player.displayClientMessage(Component.translatable("message.beyondthecosmos.rocket_tank", propellant.title(),
                    buckets(group.amount()), buckets(group.capacity()), group.shape()), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    public static String buckets(int millibuckets) { return String.format(Locale.ROOT, "%,.1f", millibuckets / 1000.0); }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("block.beyondthecosmos.rocket_tank.holds", propellant.title()).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("block.beyondthecosmos.rocket_tank.joins").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("block.beyondthecosmos.rocket_tank.fill").withStyle(ChatFormatting.GRAY));
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new RocketTankBlockEntity(pos, state); }
}
