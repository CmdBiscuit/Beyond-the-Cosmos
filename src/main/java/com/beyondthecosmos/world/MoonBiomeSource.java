package com.beyondthecosmos.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/** The Moon's regions follow its landforms, so surface materials can. */
public final class MoonBiomeSource extends BiomeSource {
    public static final MapCodec<MoonBiomeSource> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Biome.CODEC.fieldOf("highlands").forGetter(source -> source.highlands),
            Biome.CODEC.fieldOf("maria").forGetter(source -> source.maria),
            Biome.CODEC.fieldOf("mountains").forGetter(source -> source.mountains),
            Biome.CODEC.fieldOf("rayed_highlands").forGetter(source -> source.rayedHighlands),
            Biome.CODEC.fieldOf("rayed_maria").forGetter(source -> source.rayedMaria),
            Biome.CODEC.fieldOf("polar_ice").forGetter(source -> source.ice)
    ).apply(instance, MoonBiomeSource::new));
    private final Holder<Biome> highlands, maria, mountains, rayedHighlands, rayedMaria, ice;

    public MoonBiomeSource(Holder<Biome> highlands, Holder<Biome> maria, Holder<Biome> mountains, Holder<Biome> rayedHighlands,
                           Holder<Biome> rayedMaria, Holder<Biome> ice) {
        this.highlands = highlands; this.maria = maria; this.mountains = mountains;
        this.rayedHighlands = rayedHighlands; this.rayedMaria = rayedMaria; this.ice = ice;
    }
    @Override protected MapCodec<? extends BiomeSource> codec() { return CODEC; }
    @Override protected Stream<Holder<Biome>> collectPossibleBiomes() { return Stream.of(highlands, maria, mountains, rayedHighlands, rayedMaria, ice); }

    @Override public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
        return switch (MoonGeography.at(QuartPos.toBlock(x) + 2, QuartPos.toBlock(z) + 2).region()) {
            case HIGHLANDS -> highlands;
            case MARIA -> maria;
            case MOUNTAINS -> mountains;
            case RAYED_HIGHLANDS -> rayedHighlands;
            case RAYED_MARIA -> rayedMaria;
            case POLAR_ICE -> ice;
        };
    }
}
