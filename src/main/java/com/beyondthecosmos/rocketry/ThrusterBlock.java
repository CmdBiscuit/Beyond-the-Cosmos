package com.beyondthecosmos.rocketry;

import com.beyondthecosmos.fuel.EngineFeed;
import com.beyondthecosmos.fuel.FusionCharge;
import com.beyondthecosmos.space.BlockHeat;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** A rocket engine: a mount plate. */
public class ThrusterBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final BooleanProperty BURNING = BooleanProperty.create("burning");
    public static final double BASIC_THRUST = 160;
    public static final double MEDIUM_THRUST = 4 * BASIC_THRUST, HEAVY_THRUST = 12 * BASIC_THRUST, FUSION_THRUST = 30 * BASIC_THRUST;
    public static final double SUPERALLOY_HEAT = 2800, FUSION_HEAT = 3000;
    public static final MapCodec<ThrusterBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            propertiesCodec(), Codec.DOUBLE.fieldOf("thrust").forGetter(ThrusterBlock::maxThrust),
            Codec.DOUBLE.optionalFieldOf("heat_limit", BlockHeat.ENGINE).forGetter(ThrusterBlock::heatLimit))
            .apply(instance, ThrusterBlock::new));
    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Direction.class);
    static {
        for (Direction facing : Direction.values()) SHAPES.put(facing, Shapes.or(
                box(facing, 1, 1, 14, 15, 15, 16), box(facing, 4, 4, 8, 12, 12, 14), box(facing, 11, 9, 9, 14, 13, 13),
                box(facing, 5, 5, 7, 11, 11, 8), box(facing, 4, 4, 6, 12, 12, 7), box(facing, 3, 3, 4, 13, 13, 6),
                box(facing, 2, 2, 2, 14, 14, 4), box(facing, 1, 1, 0, 15, 15, 2)));
    }
    private final double maxThrust, heatLimit;
    private final float nozzleOut, nozzleScale;

    public ThrusterBlock(Properties properties, double maxThrust) { this(properties, maxThrust, BlockHeat.ENGINE); }
    public ThrusterBlock(Properties properties, double maxThrust, double heatLimit) { this(properties, maxThrust, heatLimit, 0, 1); }
    public ThrusterBlock(Properties properties, double maxThrust, double heatLimit, float nozzleOut, float nozzleScale) {
        super(properties);
        this.maxThrust = maxThrust;
        this.heatLimit = heatLimit;
        this.nozzleOut = nozzleOut;
        this.nozzleScale = nozzleScale;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.DOWN).setValue(BURNING, false));
    }
    public double maxThrust() { return maxThrust; }
    public double heatLimit() { return heatLimit; }
    public float nozzleOut() { return nozzleOut; }
    public float nozzleScale() { return nozzleScale; }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }

    private static VoxelShape box(Direction facing, double x0, double y0, double z0, double x1, double y1, double z1) {
        return switch (facing) {
            case NORTH -> Block.box(x0, y0, z0, x1, y1, z1);
            case SOUTH -> Block.box(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
            case EAST -> Block.box(16 - z1, y0, x0, 16 - z0, y1, x1);
            case WEST -> Block.box(z0, y0, 16 - x1, z1, y1, 16 - x0);
            case DOWN -> Block.box(x0, z0, 16 - y1, x1, z1, 16 - y0);
            case UP -> Block.box(x0, 16 - z1, y0, x1, 16 - z0, y1);
        };
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, BURNING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace());
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        if (FusionCharge.fuel(stack) < 0 || !(level.getBlockEntity(pos) instanceof ThrusterBlockEntity engine) || engine.fusion() == null)
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        var fusion = engine.fusion();
        int took = fusion.feed(stack, player.isShiftKeyDown() ? stack.getCount() : 1);
        if (took > 0) {
            if (!player.getAbilities().instabuild) stack.shrink(took);
            level.playSound(null, pos, SoundEvents.ITEM_FRAME_ADD_ITEM, SoundSource.BLOCKS, 0.8f, 0.8f);
            player.displayClientMessage(Component.translatable("message.beyondthecosmos.fusion_torch.fed", fusion.helium(), fusion.deuterium()), true);
        } else player.displayClientMessage(Component.translatable("message.beyondthecosmos.fusion_torch.full", FusionCharge.MOST), true);
        return ItemInteractionResult.CONSUME;
    }
    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (this instanceof SolidBoosterBlock || !player.getMainHandItem().isEmpty() || !(level.getBlockEntity(pos) instanceof ThrusterBlockEntity engine))
            return InteractionResult.PASS;
        if (!level.isClientSide) player.displayClientMessage(EngineFeed.says(engine), false);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context,
            List<Component> lines, TooltipFlag flag) {
        boolean fusion = this == RocketryContent.FUSION_TORCH.get();
        lines.add(Component.translatable(fusion ? "block.beyondthecosmos.fusion_torch.fuel" : "block.beyondthecosmos.thruster.fuel")
                .withStyle(ChatFormatting.GRAY));
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return RocketryContent.THRUSTER_ENTITY.get().create(pos, state); }
    @Nullable @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, RocketryContent.THRUSTER_ENTITY.get(),
                level.isClientSide ? ThrusterBlockEntity::clientTick : ThrusterBlockEntity::serverTick);
    }
}
