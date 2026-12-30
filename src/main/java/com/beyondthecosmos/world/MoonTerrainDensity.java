package com.beyondthecosmos.world;

import com.mojang.serialization.MapCodec;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

public record MoonTerrainDensity() implements DensityFunction.SimpleFunction {
    public static final MapCodec<MoonTerrainDensity> MAP_CODEC = MapCodec.unit(new MoonTerrainDensity());
    private static final KeyDispatchDataCodec<MoonTerrainDensity> CODEC = KeyDispatchDataCodec.of(MAP_CODEC);

    @Override public double compute(FunctionContext context) {
        return Math.clamp((MoonGeography.at(context.blockX(), context.blockZ()).height() - context.blockY()) / 24, -16, 16);
    }
    @Override public double minValue() { return -16; }
    @Override public double maxValue() { return 16; }
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return CODEC; }
}
