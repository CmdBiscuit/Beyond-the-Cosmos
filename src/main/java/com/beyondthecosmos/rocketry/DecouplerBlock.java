package com.beyondthecosmos.rocketry;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.EnumMap;
import java.util.List;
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

public class DecouplerBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.FACING;
    public static final BooleanProperty FIRED = BooleanProperty.create("fired");
    public static final MapCodec<DecouplerBlock> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            propertiesCodec(), StringRepresentable.fromEnum(Kind::values).fieldOf("kind").forGetter(DecouplerBlock::kind)).apply(instance, DecouplerBlock::new));

    public enum Kind implements StringRepresentable {
        STACK("stack", 2.0),
        RADIAL("radial", 3.5);
        public final String id;
        public final double parting;
        Kind(String id, double parting) {
            this.id = id;
            this.parting = parting;
        }
        @Override public String getSerializedName() { return id; }
    }

    private static final Map<Direction, VoxelShape> RADIAL_ARMED = new EnumMap<>(Direction.class), RADIAL_FIRED = new EnumMap<>(Direction.class);
    static {
        for (Direction facing : Direction.values()) {
            VoxelShape back = Shapes.or(box(facing, 2, 2, 13, 14, 14, 16), box(facing, 5, 5, 3, 11, 11, 13));
            RADIAL_FIRED.put(facing, back);
            RADIAL_ARMED.put(facing, Shapes.or(back, box(facing, 3, 3, 0, 13, 13, 3)));
        }
    }

    private final Kind kind;

    public DecouplerBlock(Properties properties, Kind kind) {
        super(properties);
        this.kind = kind;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.UP).setValue(FIRED, false));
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

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) { builder.add(FACING, FIRED); }
    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getClickedFace());
    }
    @Override public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.getBlockEntity(pos) instanceof DecouplerBlockEntity decoupler) decoupler.setPowered(level.hasNeighborSignal(pos));
    }
    @Override protected BlockState rotate(BlockState state, Rotation rotation) { return state.setValue(FACING, rotation.rotate(state.getValue(FACING))); }
    @Override protected BlockState mirror(BlockState state, Mirror mirror) { return state.rotate(mirror.getRotation(state.getValue(FACING))); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (kind == Kind.STACK) return Shapes.block();
        return (state.getValue(FIRED) ? RADIAL_FIRED : RADIAL_ARMED).get(state.getValue(FACING));
    }
    @Override protected RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }

    @Override protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block neighbour, BlockPos neighbourPos, boolean moved) {
        super.neighborChanged(state, level, pos, neighbour, neighbourPos, moved);
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof DecouplerBlockEntity decoupler)) return;
        boolean powered = level.hasNeighborSignal(pos);
        boolean pulse = powered && !decoupler.powered();
        decoupler.setPowered(powered);
        if (pulse && !state.getValue(FIRED)) Coupling.fire(decoupler);
    }

    @Override protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!stack.is(Items.GUNPOWDER)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!state.getValue(FIRED)) {
            if (!level.isClientSide) player.displayClientMessage(Component.translatable("message.beyondthecosmos.decoupler_armed_already"), true);
            return ItemInteractionResult.CONSUME;
        }
        if (level.isClientSide) return ItemInteractionResult.SUCCESS;
        if (!player.getAbilities().instabuild) stack.shrink(1);
        level.setBlock(pos, state.setValue(FIRED, false), Block.UPDATE_ALL);
        level.playSound(null, pos, SoundEvents.CROSSBOW_LOADING_END.value(), SoundSource.BLOCKS, 0.8f, 1.1f);
        player.displayClientMessage(Component.translatable("message.beyondthecosmos.decoupler_rearmed"), true);
        return ItemInteractionResult.CONSUME;
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof DecouplerBlockEntity decoupler)
            player.displayClientMessage(Coupling.describe(decoupler), true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        var kept = stack.get(DataComponents.BLOCK_STATE);
        Boolean fired = kept == null ? null : kept.get(FIRED);
        tooltip.add(Component.translatable("block.beyondthecosmos." + kind.id + "_decoupler.hint").withStyle(ChatFormatting.GRAY));
        if (fired != null && fired) tooltip.add(Component.translatable("block.beyondthecosmos.decoupler_fired").withStyle(ChatFormatting.RED));
        tooltip.add(Component.translatable("block.beyondthecosmos.decoupler_use").withStyle(ChatFormatting.DARK_GRAY));
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return RocketryContent.DECOUPLER_ENTITY.get().create(pos, state); }
}
