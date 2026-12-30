package com.beyondthecosmos.world;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

/** Mercury's regions follow its landforms, so surface materials can. */
public final class MercuryBiomeSource extends BiomeSource {
    public static final MapCodec<MercuryBiomeSource> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            Biome.CODEC.fieldOf("cratered_terrain").forGetter(source -> source.cratered),
            Biome.CODEC.fieldOf("smooth_plains").forGetter(source -> source.plains),
            Biome.CODEC.fieldOf("massifs").forGetter(source -> source.massifs),
            Biome.CODEC.fieldOf("chaotic_terrain").forGetter(source -> source.chaotic),
            Biome.CODEC.fieldOf("bright_rays").forGetter(source -> source.rays),
            Biome.CODEC.fieldOf("hollows").forGetter(source -> source.hollows),
            Biome.CODEC.fieldOf("polar_ice").forGetter(source -> source.ice)
    ).apply(instance, MercuryBiomeSource::new));
    private final Holder<Biome> cratered, plains, massifs, chaotic, rays, hollows, ice;

    public MercuryBiomeSource(Holder<Biome> cratered, Holder<Biome> plains, Holder<Biome> massifs, Holder<Biome> chaotic,
                              Holder<Biome> rays, Holder<Biome> hollows, Holder<Biome> ice) {
        this.cratered = cratered; this.plains = plains; this.massifs = massifs; this.chaotic = chaotic;
        this.rays = rays; this.hollows = hollows; this.ice = ice;
    }
    @Override protected MapCodec<? extends BiomeSource> codec() { return CODEC; }
    @Override protected Stream<Holder<Biome>> collectPossibleBiomes() { return Stream.of(cratered, plains, massifs, chaotic, rays, hollows, ice); }

    @Override public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
        return switch (MercuryGeography.at(QuartPos.toBlock(x) + 2, QuartPos.toBlock(z) + 2).region()) {
            case CRATERED_TERRAIN -> cratered;
            case SMOOTH_PLAINS -> plains;
            case MASSIFS -> massifs;
            case CHAOTIC_TERRAIN -> chaotic;
            case BRIGHT_RAYS -> rays;
            case HOLLOWS -> hollows;
            case POLAR_ICE -> ice;
        };
    }
}
