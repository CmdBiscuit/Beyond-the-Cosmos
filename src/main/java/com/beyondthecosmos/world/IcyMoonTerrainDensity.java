package com.beyondthecosmos.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

public final class IcyMoonTerrainDensity implements DensityFunction.SimpleFunction {
    public static final MapCodec<IcyMoonTerrainDensity> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.STRING.fieldOf("moon").forGetter(density -> density.name)
    ).apply(instance, IcyMoonTerrainDensity::new));
    private static final KeyDispatchDataCodec<IcyMoonTerrainDensity> CODEC = KeyDispatchDataCodec.of(MAP_CODEC);
    private final String name;
    private final IcyMoonLandforms.Moon moon;

    public IcyMoonTerrainDensity(String name) {
        this.name = name;
        this.moon = IcyMoonLandforms.of(name);
    }

    @Override public double compute(FunctionContext context) {
        return Math.clamp((IcyMoonGeography.at(moon, context.blockX(), context.blockZ()).height() - context.blockY()) / 24, -16, 16);
    }
    @Override public double minValue() { return -16; }
    @Override public double maxValue() { return 16; }
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return CODEC; }
    @Override public boolean equals(Object other) { return other instanceof IcyMoonTerrainDensity density && density.name.equals(name); }
    @Override public int hashCode() { return name.hashCode() * 31 + 7; }
    @Override public String toString() { return "IcyMoonTerrainDensity[" + name + "]"; }
}
