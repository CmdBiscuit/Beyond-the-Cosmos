package com.beyondthecosmos.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/** Mars's regions follow its landforms, so surface materials can. */
public final class MarsBiomeSource extends BiomeSource {
    public static final MapCodec<MarsBiomeSource> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Biome.CODEC.fieldOf("plains").forGetter(source -> source.plains),
            Biome.CODEC.fieldOf("highlands").forGetter(source -> source.highlands),
            Biome.CODEC.fieldOf("volcanic").forGetter(source -> source.volcanic),
            Biome.CODEC.fieldOf("canyon").forGetter(source -> source.canyon),
            Biome.CODEC.fieldOf("polar").forGetter(source -> source.polar)
    ).apply(instance, MarsBiomeSource::new));
    private final Holder<Biome> plains, highlands, volcanic, canyon, polar;

    public MarsBiomeSource(Holder<Biome> plains, Holder<Biome> highlands, Holder<Biome> volcanic, Holder<Biome> canyon, Holder<Biome> polar) {
        this.plains = plains; this.highlands = highlands; this.volcanic = volcanic; this.canyon = canyon; this.polar = polar;
    }
    @Override protected MapCodec<? extends BiomeSource> codec() { return CODEC; }
    @Override protected Stream<Holder<Biome>> collectPossibleBiomes() { return Stream.of(plains, highlands, volcanic, canyon, polar); }

    @Override public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
        return switch (MarsGeography.at(QuartPos.toBlock(x) + 2, QuartPos.toBlock(z) + 2).region()) {
            case PLAINS -> plains;
            case HIGHLANDS -> highlands;
            case VOLCANIC -> volcanic;
            case CANYON -> canyon;
            case POLAR -> polar;
        };
    }
}
