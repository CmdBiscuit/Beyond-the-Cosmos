package com.beyondthecosmos.workbench;

import com.mojang.serialization.MapCodec;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LevelEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

public final class WorkbenchBlock extends HorizontalDirectionalBlock {
    public static final MapCodec<WorkbenchBlock> CODEC = simpleCodec(WorkbenchBlock::new);
    public static final EnumProperty<Half> HALF = EnumProperty.create("half", Half.class);

    public enum Half implements StringRepresentable {
        VISE("vise"), PRINT("print");
        private final String name;
        Half(String name) { this.name = name; }
        @Override public String getSerializedName() { return name; }
    }

    public static Consumer<BlockPos> opener = pos -> {};

    private static final Map<Direction, VoxelShape> VISE_SHAPES = shapes(true), PRINT_SHAPES = shapes(false);

    public WorkbenchBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HALF, Half.VISE));
    }

    @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec() { return CODEC; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, HALF);
    }

    public static Direction toOther(BlockState state) {
        Direction facing = state.getValue(FACING);
        return state.getValue(HALF) == Half.VISE ? facing.getCounterClockWise() : facing.getClockWise();
    }

    @Nullable @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction facing = context.getHorizontalDirection().getOpposite();
        BlockPos other = context.getClickedPos().relative(facing.getCounterClockWise());
        Level level = context.getLevel();
        return level.getBlockState(other).canBeReplaced(context) && level.getWorldBorder().isWithinBounds(other)
                ? defaultBlockState().setValue(FACING, facing).setValue(HALF, Half.VISE) : null;
    }

    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide) return;
        level.setBlock(pos.relative(toOther(state)), state.setValue(HALF, Half.PRINT), Block.UPDATE_ALL);
        level.blockUpdated(pos, Blocks.AIR);
        state.updateNeighbourShapes(level, pos, Block.UPDATE_ALL);
    }

    @Override protected BlockState updateShape(BlockState state, Direction direction, BlockState neighbour, LevelAccessor level, BlockPos pos, BlockPos neighbourPos) {
        if (direction != toOther(state)) return super.updateShape(state, direction, neighbour, level, pos, neighbourPos);
        return neighbour.is(this) && neighbour.getValue(HALF) != state.getValue(HALF) && neighbour.getValue(FACING) == state.getValue(FACING)
                ? state : Blocks.AIR.defaultBlockState();
    }

    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && (player.isCreative() || !player.hasCorrectToolForDrops(state)) && state.getValue(HALF) == Half.PRINT) {
            BlockPos other = pos.relative(toOther(state));
            BlockState there = level.getBlockState(other);
            if (there.is(this) && there.getValue(HALF) == Half.VISE) {
                level.setBlock(other, Blocks.AIR.defaultBlockState(), Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_ALL);
                level.levelEvent(player, LevelEvent.PARTICLES_DESTROY_BLOCK, other, Block.getId(there));
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide) opener.accept(pos.immutable());
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return (state.getValue(HALF) == Half.VISE ? VISE_SHAPES : PRINT_SHAPES).get(state.getValue(FACING));
    }

    @Override protected boolean isPathfindable(BlockState state, PathComputationType type) { return false; }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("block.beyondthecosmos.workbench.hint").withStyle(ChatFormatting.GRAY));
    }

    private static Map<Direction, VoxelShape> shapes(boolean vise) {
        double legX = vise ? 12 : 1;
        var shapes = new EnumMap<Direction, VoxelShape>(Direction.class);
        for (Direction facing : Direction.Plane.HORIZONTAL)
            shapes.put(facing, Shapes.or(turned(facing, 0, 12, 0, 16, 16, 16), turned(facing, legX, 0, 1, legX + 3, 12, 4),
                    turned(facing, legX, 0, 12, legX + 3, 12, 15), turned(facing, 0, 16, 13, 16, 24, 16)));
        return shapes;
    }

    private static VoxelShape turned(Direction facing, double x1, double y1, double z1, double x2, double y2, double z2) {
        return switch (facing) {
            case EAST -> Block.box(16 - z2, y1, x1, 16 - z1, y2, x2);
            case SOUTH -> Block.box(16 - x2, y1, 16 - z2, 16 - x1, y2, 16 - z1);
            case WEST -> Block.box(z1, y1, 16 - x2, z2, y2, 16 - x1);
            default -> Block.box(x1, y1, z1, x2, y2, z2);
        };
    }
}
