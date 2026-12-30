package com.beyondthecosmos.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/** An icy moon's regions follow its landforms, so surface materials can. */
public final class IcyMoonBiomeSource extends BiomeSource {
    public static final MapCodec<IcyMoonBiomeSource> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.STRING.fieldOf("moon").forGetter(source -> source.name),
            Biome.CODEC.fieldOf("cratered_plains").forGetter(source -> source.cratered),
            Biome.CODEC.fieldOf("dusky_plains").forGetter(source -> source.dusky),
            Biome.CODEC.fieldOf("fresh_ice").forGetter(source -> source.fresh),
            Biome.CODEC.fieldOf("dark_ground").forGetter(source -> source.dark),
            Biome.CODEC.fieldOf("ridge").forGetter(source -> source.ridge)
    ).apply(instance, IcyMoonBiomeSource::new));
    private final String name;
    private final IcyMoonLandforms.Moon moon;
    private final Holder<Biome> cratered, dusky, fresh, dark, ridge;

    public IcyMoonBiomeSource(String name, Holder<Biome> cratered, Holder<Biome> dusky, Holder<Biome> fresh, Holder<Biome> dark, Holder<Biome> ridge) {
        this.name = name; this.moon = IcyMoonLandforms.of(name);
        this.cratered = cratered; this.dusky = dusky; this.fresh = fresh; this.dark = dark; this.ridge = ridge;
    }
    @Override protected MapCodec<? extends BiomeSource> codec() { return CODEC; }
    @Override protected Stream<Holder<Biome>> collectPossibleBiomes() { return Stream.of(cratered, dusky, fresh, dark, ridge); }

    @Override public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
        return switch (IcyMoonGeography.at(moon, QuartPos.toBlock(x) + 2, QuartPos.toBlock(z) + 2).region()) {
            case CRATERED_PLAINS -> cratered;
            case DUSKY_PLAINS -> dusky;
            case FRESH_ICE -> fresh;
            case DARK_GROUND -> dark;
            case RIDGE -> ridge;
        };
    }
}
