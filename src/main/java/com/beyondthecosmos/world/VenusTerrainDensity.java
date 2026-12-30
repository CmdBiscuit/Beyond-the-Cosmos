package com.beyondthecosmos.world;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

public record VenusTerrainDensity() implements DensityFunction.SimpleFunction {
    public static final MapCodec<VenusTerrainDensity> MAP_CODEC = MapCodec.unit(new VenusTerrainDensity());
    private static final KeyDispatchDataCodec<VenusTerrainDensity> CODEC = KeyDispatchDataCodec.of(MAP_CODEC);

    @Override public double compute(FunctionContext context) {
        return Math.clamp((VenusGeography.at(context.blockX(), context.blockZ()).height() - context.blockY()) / 24, -16, 16);
    }
    @Override public double minValue() { return -16; }
    @Override public double maxValue() { return 16; }
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return CODEC; }
}
