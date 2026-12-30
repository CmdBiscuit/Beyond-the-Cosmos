package com.beyondthecosmos.rocketry;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

public class RcsThrusterBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final MapCodec<RcsThrusterBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            propertiesCodec(), Codec.DOUBLE.optionalFieldOf("nozzle_thrust", RcsThrusterBlockEntity.NOZZLE_THRUST)
                    .forGetter(RcsThrusterBlock::nozzleThrust)).apply(instance, RcsThrusterBlock::new));
    private static final Map<Direction, VoxelShape> SHAPES = new EnumMap<>(Direction.class);
    static {
        for (Direction facing : Direction.values()) SHAPES.put(facing, Shapes.or(
                box(facing, 4, 4, 14, 12, 12, 16), box(facing, 5, 5, 8, 11, 11, 14), box(facing, 6, 6, 7, 10, 10, 8),
                box(facing, 2, 6.5, 9.5, 14, 9.5, 12.5), box(facing, 6.5, 2, 9.5, 9.5, 14, 12.5)));
    }

    private final double nozzleThrust;

    public RcsThrusterBlock(Properties properties) { this(properties, RcsThrusterBlockEntity.NOZZLE_THRUST); }
    public RcsThrusterBlock(Properties properties, double nozzleThrust) {
        super(properties);
        this.nozzleThrust = nozzleThrust;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP));
    }
    public double nozzleThrust() { return nozzleThrust; }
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

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace());
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPES.get(state.getValue(FACING));
    }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return RocketryContent.RCS_ENTITY.get().create(pos, state); }
    @Nullable @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return createTickerHelper(type, RocketryContent.RCS_ENTITY.get(),
                level.isClientSide ? RcsThrusterBlockEntity::clientTick : RcsThrusterBlockEntity::serverTick);
    }
}
