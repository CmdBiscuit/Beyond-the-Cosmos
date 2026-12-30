package com.beyondthecosmos.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/** A Jupiter moon's regions follow its landforms, so surface materials can. */
public final class JupiterMoonBiomeSource extends BiomeSource {
    public static final MapCodec<JupiterMoonBiomeSource> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Codec.STRING.fieldOf("moon").forGetter(source -> source.name),
            Codec.unboundedMap(Codec.STRING, Biome.CODEC).fieldOf("biomes").forGetter(source -> source.biomes)
    ).apply(instance, JupiterMoonBiomeSource::new));
    private final String name;
    private final JupiterMoonLandforms.Moon moon;
    private final Map<String, Holder<Biome>> biomes;
    private final Holder<Biome>[] byRegion;

    @SuppressWarnings("unchecked")
    public JupiterMoonBiomeSource(String name, Map<String, Holder<Biome>> biomes) {
        this.name = name; this.moon = JupiterMoonLandforms.of(name); this.biomes = Map.copyOf(biomes);
        byRegion = new Holder[JupiterMoonLandforms.Region.values().length];
        Holder<Biome> any = biomes.values().iterator().next();
        for (var region : JupiterMoonLandforms.Region.values())
            byRegion[region.ordinal()] = biomes.getOrDefault(region.name().toLowerCase(Locale.ROOT), any);
    }
    @Override protected MapCodec<? extends BiomeSource> codec() { return CODEC; }
    @Override protected Stream<Holder<Biome>> collectPossibleBiomes() { return biomes.values().stream().distinct(); }

    @Override public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
        return byRegion[JupiterMoonGeography.at(moon, QuartPos.toBlock(x) + 2, QuartPos.toBlock(z) + 2).region().ordinal()];
    }
}
