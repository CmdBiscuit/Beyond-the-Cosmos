package com.beyondthecosmos.rocketry;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** A heat shield of Mercury's carbon. */
public class CarbonHeatShieldBlock extends HeatShieldBlock {
    public static final double LIMIT = 3800, SPENT = 2600;
    public static final double ABLATION = 0.5;

    public static final MapCodec<CarbonHeatShieldBlock> CARBON_CODEC = simpleCodec(CarbonHeatShieldBlock::new);

    public CarbonHeatShieldBlock(Properties properties) { super(properties); }
    @Override protected MapCodec<? extends Block> codec() { return CARBON_CODEC; }

    public static double ablation(BlockState state) {
        return state.getBlock() instanceof CarbonHeatShieldBlock ? ABLATION : 1;
    }
}
