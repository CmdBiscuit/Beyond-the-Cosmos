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
import net.minecraft.network.chat.Component;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/** A side landing leg, in three sizes: KSP's radial legs. */
public class SideLandingStrutBlock extends LandingStrutBlock {
    public static final MapCodec<SideLandingStrutBlock> SIDE_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            propertiesCodec(), StringRepresentable.fromEnum(Size::values).fieldOf("size").forGetter(LandingStrutBlock::size)).apply(instance, SideLandingStrutBlock::new));

    private static final Map<Size, Map<Direction, VoxelShape>> BRACKETS = new EnumMap<>(Size.class);
    static {
        for (Size size : Size.values()) {
            Map<Direction, VoxelShape> shapes = new EnumMap<>(Direction.class);
            int p = size.plate, d = size.plateDepth, t = tube(size), out = hingeOut(size), up = hingeUp(size), low = plateLow(size);
            for (Direction facing : Direction.Plane.HORIZONTAL) shapes.put(facing, Shapes.or(
                    box(facing, 8 - p, low, 16 - d, 8 + p, 16 - low, 16),
                    box(facing, 8 - t - 2, up - 2, 16 - out - 2, 8 - t, up + 2, 16 - d),
                    box(facing, 8 + t, up - 2, 16 - out - 2, 8 + t + 2, up + 2, 16 - d),
                    box(facing, 8 - t - 3, up - 1, 16 - out - 1, 8 + t + 3, up + 1, 16 - out + 1)));
            BRACKETS.put(size, shapes);
        }
    }

    public SideLandingStrutBlock(Properties properties, Size size) {
        super(properties, size);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
    }
    @Override protected MapCodec<? extends BaseEntityBlock> codec() { return SIDE_CODEC; }
    @Override public boolean folds() { return true; }

    public static String blockId(Size size) { return size.id + "_side_landing_strut"; }
    public static int tube(Size size) { return size.housing - 2; }
    public static int hingeOut(Size size) { return size.plateDepth + tube(size) + 1; }
    public static int hingeUp(Size size) { return tube(size) + 1; }
    public static int plateLow(Size size) { return size == Size.SMALL ? 2 : 1; }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        Direction face = context.getClickedFace();
        return defaultBlockState().setValue(FACING, face.getAxis().isHorizontal() ? face : context.getHorizontalDirection());
    }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        Direction facing = state.getValue(FACING);
        return BRACKETS.get(size()).get(facing.getAxis().isHorizontal() ? facing : Direction.NORTH);
    }

    @Override public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("block.beyondthecosmos.side_landing_strut.info", (int) size().reach, (int) size().rated).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("block.beyondthecosmos.side_landing_strut.folds").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("block.beyondthecosmos.landing_strut.breaks", String.format(Locale.ROOT, "%.0f", size().breaksAt)).withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable("block.beyondthecosmos.landing_strut.use").withStyle(ChatFormatting.DARK_GRAY));
    }
}
