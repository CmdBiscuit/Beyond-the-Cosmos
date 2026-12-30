package com.beyondthecosmos.rocketry;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionResult;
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
import net.minecraft.world.level.block.state.properties.DirectionProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** A landing leg, in three sizes. */
public class LandingStrutBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final MapCodec<LandingStrutBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            propertiesCodec(), StringRepresentable.fromEnum(Size::values).fieldOf("size").forGetter(LandingStrutBlock::size)).apply(instance, LandingStrutBlock::new));
    public static final double EARTH_G = 11;
    public static final double RATED_IN = 0.6;

    public enum Size implements StringRepresentable {
        SMALL("small", 1, 0.4, 20, 8, 0.25, 1, 6, 2, 4),
        MEDIUM("medium", 2, 0.7, 60, 10, 0.375, 2, 7, 2, 5),
        LARGE("large", 3, 1.0, 200, 12, 0.5, 3, 8, 3, 6);
        public final String id;
        public final double reach, travel, rated, breaksAt, pad;
        public final int sections, plate, plateDepth, housing;
        Size(String id, double reach, double travel, double rated, double breaksAt, double pad, int sections, int plate, int plateDepth, int housing) {
            this.id = id;
            this.reach = reach;
            this.travel = travel;
            this.rated = rated;
            this.breaksAt = breaksAt;
            this.pad = pad;
            this.sections = sections;
            this.plate = plate;
            this.plateDepth = plateDepth;
            this.housing = housing;
        }
        @Override public String getSerializedName() { return id; }
        public String blockId() { return this == MEDIUM ? "landing_strut" : id + "_landing_strut"; }
        public double spring() { return rated * EARTH_G / (RATED_IN * travel); }
        public double speed() { return reach / 1.5; }
    }

    private static final Map<Size, Map<Direction, VoxelShape>> SHAPES = new EnumMap<>(Size.class);
    static {
        for (Size size : Size.values()) {
            Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);
            int p = size.plate, h = size.housing, pad = (int) Math.round(size.pad * 16);
            for (Direction facing : Direction.values()) shapes.put(facing, Shapes.or(
                    box(facing, 8 - p, 8 - p, 16 - size.plateDepth, 8 + p, 8 + p, 16),
                    box(facing, 8 - h, 8 - h, 2, 8 + h, 8 + h, 16 - size.plateDepth),
                    box(facing, 8 - pad, 8 - pad, 0, 8 + pad, 8 + pad, 2)));
            SHAPES.put(size, shapes);
        }
    }

    public static Consumer<BlockPos> opener = pos -> {};

    private final Size size;

    public LandingStrutBlock(Properties properties, Size size) {
        super(properties);
        this.size = size;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.DOWN));
    }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    public Size size() { return size; }
    public boolean folds() { return false; }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) { return defaultBlockState().setValue(FACING, context.getClickedFace()); }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPES.get(size).get(state.getValue(FACING)); }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    static VoxelShape box(Direction facing, double x0, double y0, double z0, double x1, double y1, double z1) {
        return switch (facing) {
            case NORTH -> Block.box(x0, y0, z0, x1, y1, z1);
            case SOUTH -> Block.box(16 - x1, y0, 16 - z1, 16 - x0, y1, 16 - z0);
            case EAST -> Block.box(16 - z1, y0, x0, 16 - z0, y1, x1);
            case WEST -> Block.box(z0, y0, 16 - x1, z1, y1, 16 - x0);
            case DOWN -> Block.box(x0, z0, 16 - y1, x1, z1, 16 - y0);
            case UP -> Block.box(x0, 16 - z1, y0, x1, 16 - z0, y1);
        };
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (level.isClientSide) opener.accept(pos);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("block.beyondthecosmos.landing_strut.info", (int) size.reach, (int) size.rated).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("block.beyondthecosmos.landing_strut.breaks", String.format(Locale.ROOT, "%.0f", size.breaksAt)).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("block.beyondthecosmos.landing_strut.use").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return RocketryContent.LANDING_STRUT_ENTITY.get().create(pos, state); }
    @Nullable @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, RocketryContent.LANDING_STRUT_ENTITY.get(), LandingStrutBlockEntity::serverTick);
    }
}
