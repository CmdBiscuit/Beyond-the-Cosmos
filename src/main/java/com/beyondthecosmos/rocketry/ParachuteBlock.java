package com.beyondthecosmos.rocketry;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

/** A parachute for a Create Aeronautics craft. */
public class ParachuteBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final EnumProperty<Stage> STAGE = EnumProperty.create("stage", Stage.class);
    public static final MapCodec<ParachuteBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            propertiesCodec(), StringRepresentable.fromEnum(Kind::values).fieldOf("kind").forGetter(ParachuteBlock::kind)).apply(instance, ParachuteBlock::new));

    public enum Kind implements StringRepresentable {
        DROGUE("drogue", 80, 2.5, 200, 16, 2.1f, 6.5f, 8, 2, 0.0),
        MAIN("main", 800, 0.6, 45, 50, 6.0f, 12.5f, 12, 4, 0.1875),
        SUPERSONIC_DROGUE("supersonic_drogue", 120, 4.0, 400, 14, 2.4f, 7.0f, 8, 3, 0.0),
        LARGE_MAIN("large_main", 2400, 0.9, 90, 60, 10.4f, 16.0f, 16, 6, 0.1875);
        public final String id;
        public final double area, machMax, pressureMax;
        public final int openTicks;
        public final float radius, lines;
        public final int gores, stringCost;
        public final double mouth;
        Kind(String id, double area, double machMax, double pressureMax, int openTicks, float radius, float lines, int gores, int stringCost, double mouth) {
            this.id = id;
            this.area = area;
            this.machMax = machMax;
            this.pressureMax = pressureMax;
            this.openTicks = openTicks;
            this.radius = radius;
            this.lines = lines;
            this.gores = gores;
            this.stringCost = stringCost;
            this.mouth = mouth;
        }
        @Override public String getSerializedName() { return id; }
        public boolean main() { return this == MAIN || this == LARGE_MAIN; }
    }

    public enum Stage implements StringRepresentable {
        PACKED, ARMED, OPEN, CUT, TORN;
        @Override public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
        public boolean spent() { return this == CUT || this == TORN; }
    }

    private static final Map<Direction, VoxelShape> DROGUE_CLOSED = new EnumMap<>(Direction.class), DROGUE_OPEN = new EnumMap<>(Direction.class),
            MAIN_CLOSED = new EnumMap<>(Direction.class), MAIN_OPEN = new EnumMap<>(Direction.class);
    static {
        for (Direction facing : Direction.values()) {
            VoxelShape drogue = Shapes.or(box(facing, 2, 2, 14, 14, 14, 16), box(facing, 3, 3, 8, 13, 13, 14));
            DROGUE_OPEN.put(facing, drogue);
            DROGUE_CLOSED.put(facing, Shapes.or(drogue, box(facing, 4, 4, 6, 12, 12, 8), box(facing, 6, 6, 5, 10, 10, 6)));
            VoxelShape main = Shapes.or(box(facing, 1, 1, 14, 15, 15, 16), box(facing, 2, 2, 5, 14, 14, 14));
            MAIN_OPEN.put(facing, main);
            MAIN_CLOSED.put(facing, Shapes.or(main, box(facing, 3, 3, 3, 13, 13, 5), box(facing, 5, 5, 2, 11, 11, 3)));
        }
    }

    private final Kind kind;

    public ParachuteBlock(Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(STAGE, Stage.PACKED));
    }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return CODEC; }
    public Kind kind() { return kind; }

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

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, STAGE); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace());
    }
    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        Stage stage = state.getValue(STAGE);
        if (stage == Stage.ARMED) level.setBlock(pos, state.setValue(STAGE, Stage.PACKED), Block.UPDATE_ALL);
        else if (stage == Stage.OPEN) level.setBlock(pos, state.setValue(STAGE, Stage.CUT), Block.UPDATE_ALL);
        if (level.getBlockEntity(pos) instanceof ParachuteBlockEntity chute) chute.setPowered(level.hasNeighborSignal(pos));
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        boolean closed = state.getValue(STAGE) == Stage.PACKED || state.getValue(STAGE) == Stage.ARMED;
        var shapes = !kind.main() ? closed ? DROGUE_CLOSED : DROGUE_OPEN : closed ? MAIN_CLOSED : MAIN_OPEN;
        return shapes.get(state.getValue(FACING));
    }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos neighbourPos, boolean moved) {
        super.neighborChanged(state, level, pos, neighbour, neighbourPos, moved);
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof ParachuteBlockEntity chute)) return;
        boolean powered = level.hasNeighborSignal(pos);
        if (powered && !chute.powered()) chute.press();
        chute.setPowered(powered);
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(Items.STRING)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!(level.getBlockEntity(pos) instanceof ParachuteBlockEntity chute) || !chute.repackable()) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        int cost = kind.stringCost;
        if (!player.getAbilities().instabuild && stack.getCount() < cost) {
            player.displayClientMessage(Component.translatable("message.beyondthecosmos.chute_needs_string", cost), true);
            return ItemInteractionResult.CONSUME;
        }
        if (!player.getAbilities().instabuild) stack.shrink(cost);
        chute.repack();
        level.playSound(null, pos, SoundEvents.ARMOR_EQUIP_LEATHER.value(), SoundSource.BLOCKS, 1, 0.9f);
        player.displayClientMessage(Component.translatable("message.beyondthecosmos.chute_repacked",
                Component.translatable("block.beyondthecosmos." + kind.id + "_chute"), cost), true);
        return ItemInteractionResult.CONSUME;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof ParachuteBlockEntity chute) {
            if (kind.main()) {
                int height = chute.nextDeployHeight();
                player.displayClientMessage(Component.translatable("message.beyondthecosmos.chute_deploy_height", height), true);
                level.playSound(null, pos, SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.BLOCKS, 0.4f, 1.4f);
            } else player.displayClientMessage(Component.translatable("message.beyondthecosmos.chute_drogue_info"), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        var kept = stack.get(DataComponents.BLOCK_STATE);
        Stage stage = kept == null ? null : kept.get(STAGE);
        tooltip.add(Component.translatable("block.beyondthecosmos." + kind.id + "_chute.hint").withStyle(ChatFormatting.GRAY));
        if (stage != null && stage.spent())
            tooltip.add(Component.translatable("block.beyondthecosmos.chute_spent", kind.stringCost).withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("block.beyondthecosmos.chute_use").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return RocketryContent.PARACHUTE_ENTITY.get().create(pos, state); }
    @Nullable @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide ? null : createTickerHelper(type, RocketryContent.PARACHUTE_ENTITY.get(), ParachuteBlockEntity::serverTick);
    }
}
