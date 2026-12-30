package com.beyondthecosmos.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/** Venus's regions follow its landforms, so surface materials can. */
public final class VenusBiomeSource extends BiomeSource {
    public static final MapCodec<VenusBiomeSource> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Biome.CODEC.fieldOf("plains").forGetter(source -> source.plains),
            Biome.CODEC.fieldOf("highlands").forGetter(source -> source.highlands),
            Biome.CODEC.fieldOf("mountains").forGetter(source -> source.mountains),
            Biome.CODEC.fieldOf("lava_fields").forGetter(source -> source.lavaFields),
            Biome.CODEC.fieldOf("volcanoes").forGetter(source -> source.volcanoes),
            Biome.CODEC.fieldOf("rifts").forGetter(source -> source.rifts)
    ).apply(instance, VenusBiomeSource::new));
    private final Holder<Biome> plains, highlands, mountains, lavaFields, volcanoes, rifts;

    public VenusBiomeSource(Holder<Biome> plains, Holder<Biome> highlands, Holder<Biome> mountains, Holder<Biome> lavaFields,
                            Holder<Biome> volcanoes, Holder<Biome> rifts) {
        this.plains = plains; this.highlands = highlands; this.mountains = mountains; this.lavaFields = lavaFields;
        this.volcanoes = volcanoes; this.rifts = rifts;
    }
    @Override protected MapCodec<? extends BiomeSource> codec() { return CODEC; }
    @Override protected Stream<Holder<Biome>> collectPossibleBiomes() { return Stream.of(plains, highlands, mountains, lavaFields, volcanoes, rifts); }

    @Override public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
        return switch (VenusGeography.at(QuartPos.toBlock(x) + 2, QuartPos.toBlock(z) + 2).region()) {
            case PLAINS -> plains;
            case HIGHLANDS -> highlands;
            case MOUNTAINS -> mountains;
            case LAVA_FIELDS -> lavaFields;
            case VOLCANOES -> volcanoes;
            case RIFTS -> rifts;
        };
    }
}
