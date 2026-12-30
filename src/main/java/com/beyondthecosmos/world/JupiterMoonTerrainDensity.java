package com.beyondthecosmos.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

public final class JupiterMoonTerrainDensity implements DensityFunction.SimpleFunction {
    public static final MapCodec<JupiterMoonTerrainDensity> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.STRING.fieldOf("moon").forGetter(density -> density.name)
    ).apply(instance, JupiterMoonTerrainDensity::new));
    private static final KeyDispatchDataCodec<JupiterMoonTerrainDensity> CODEC = KeyDispatchDataCodec.of(MAP_CODEC);
    private final String name;
    private final JupiterMoonLandforms.Moon moon;

    public JupiterMoonTerrainDensity(String name) {
        this.name = name;
        this.moon = JupiterMoonLandforms.of(name);
    }

    @Override public double compute(FunctionContext context) {
        var column = JupiterMoonGeography.at(moon, context.blockX(), context.blockZ());
        double y = context.blockY(), d = column.height() - y;
        if (moon == JupiterMoonLandforms.EUROPA) {
            double ice = column.iceBottom(), floor = column.seafloor();
            if (y + 0.5 >= ice) d = Math.min(d, y + 0.5 - ice);
            else if (y + 0.5 >= floor) d = Math.max(y + 0.5 - ice, floor - y - 0.5);
            else d = floor - y - 0.5;
        }
        return Math.clamp(d / 24, -16, 16);
    }
    @Override public double minValue() { return -16; }
    @Override public double maxValue() { return 16; }
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return CODEC; }
    @Override public boolean equals(Object other) { return other instanceof JupiterMoonTerrainDensity density && density.name.equals(name); }
    @Override public int hashCode() { return name.hashCode() * 31 + 11; }
    @Override public String toString() { return "JupiterMoonTerrainDensity[" + name + "]"; }
}
