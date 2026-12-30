package com.beyondthecosmos.rocketry;

import com.mojang.serialization.MapCodec;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

/** A heat shield: a block of ablator in a honeycomb on a steel backing. */
public class HeatShieldBlock extends Block {
    public static final MapCodec<HeatShieldBlock> CODEC = simpleCodec(HeatShieldBlock::new);
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final int FULL = 8;
    public static final IntegerProperty ABLATOR = IntegerProperty.create("ablator", 0, FULL);
    public static final BooleanProperty TOP = BooleanProperty.create("top"), BOTTOM = BooleanProperty.create("bottom"),
            LEFT = BooleanProperty.create("left"), RIGHT = BooleanProperty.create("right");
    private static final Direction[] TOP_OF = new Direction[6], LEFT_OF = new Direction[6];
    static {
        set(Direction.NORTH, Direction.UP, Direction.EAST);
        set(Direction.SOUTH, Direction.UP, Direction.WEST);
        set(Direction.EAST, Direction.UP, Direction.SOUTH);
        set(Direction.WEST, Direction.UP, Direction.NORTH);
        set(Direction.UP, Direction.SOUTH, Direction.EAST);
        set(Direction.DOWN, Direction.NORTH, Direction.EAST);
    }
    private static void set(Direction facing, Direction top, Direction left) {
        TOP_OF[facing.get3DDataValue()] = top;
        LEFT_OF[facing.get3DDataValue()] = left;
    }

    public HeatShieldBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ABLATOR, FULL)
                .setValue(TOP, false).setValue(BOTTOM, false).setValue(LEFT, false).setValue(RIGHT, false));
    }
    @Override protected MapCodec<? extends Block> codec() { return CODEC; }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, ABLATOR, TOP, BOTTOM, LEFT, RIGHT);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getClickedFace();
        BlockState against = context.getLevel().getBlockState(context.getClickedPos().relative(context.getClickedFace().getOpposite()));
        if (against.getBlock() instanceof HeatShieldBlock) facing = against.getValue(FACING);
        return joined(defaultBlockState().setValue(FACING, facing), context.getLevel(), context.getClickedPos());
    }
    @Override protected BlockState updateShape(BlockState state, Direction side, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        int facing = state.getValue(FACING).get3DDataValue();
        Direction top = TOP_OF[facing], left = LEFT_OF[facing];
        if (side == top) return state.setValue(TOP, joins(neighbour, state));
        if (side == top.getOpposite()) return state.setValue(BOTTOM, joins(neighbour, state));
        if (side == left) return state.setValue(LEFT, joins(neighbour, state));
        if (side == left.getOpposite()) return state.setValue(RIGHT, joins(neighbour, state));
        return state;
    }
    public static BlockState joined(BlockState state, LevelAccessor level, BlockPos pos) {
        int facing = state.getValue(FACING).get3DDataValue();
        Direction top = TOP_OF[facing], left = LEFT_OF[facing];
        return state.setValue(TOP, joins(level.getBlockState(pos.relative(top)), state))
                .setValue(BOTTOM, joins(level.getBlockState(pos.relative(top.getOpposite())), state))
                .setValue(LEFT, joins(level.getBlockState(pos.relative(left)), state))
                .setValue(RIGHT, joins(level.getBlockState(pos.relative(left.getOpposite())), state));
    }
    private static boolean joins(BlockState other, BlockState own) {
        return other.getBlock() instanceof HeatShieldBlock && other.getValue(FACING) == own.getValue(FACING);
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        var kept = stack.get(DataComponents.BLOCK_STATE);
        Integer left = kept == null ? null : kept.get(ABLATOR);
        int share = Math.round(100f * (left == null ? FULL : left) / FULL);
        tooltip.add(Component.translatable("block.beyondthecosmos.heat_shield.ablator", share).withStyle(share > 25 ? ChatFormatting.GRAY : ChatFormatting.RED));
        tooltip.add(Component.translatable("block.beyondthecosmos.heat_shield.hint").withStyle(ChatFormatting.DARK_GRAY));
    }
}
