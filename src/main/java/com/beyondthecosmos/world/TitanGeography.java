package com.beyondthecosmos.world;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.world.TitanLandforms.Region;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.phys.Vec3;

/** The ground of Titan's world, column by column. */
public final class TitanGeography {
    public record Column(double height, Region region) {}

    private static final class Slot { long x = Long.MIN_VALUE, z; Column column; }
    private static final ThreadLocal<Slot[]> CACHE = ThreadLocal.withInitial(() -> {
        Slot[] slots = new Slot[256];
        for (int i = 0; i < slots.length; i++) slots[i] = new Slot();
        return slots;
    });

    public static Column at(double blockX, double blockZ) {
        long x = (long) Math.floor(blockX), z = (long) Math.floor(blockZ);
        Slot slot = CACHE.get()[(int) ((x & 15) << 4 | (z & 15))];
        if (slot.x == x && slot.z == z) return slot.column;
        Column column = compute(x + 0.5, z + 0.5);
        slot.x = x; slot.z = z; slot.column = column;
        return column;
    }

    private static Column compute(double blockX, double blockZ) {
        Vec3 d = CelestialBodies.TITAN.bodyDirectionAt(blockX, blockZ);
        var field = TitanLandforms.at(d.x, d.y, d.z);
        double height = field.height();
        Region region = field.region();
        if (region == Region.SEA || region == Region.LAKE) {
            height += (noise(blockX / 18, blockZ / 18, 3) - 0.5) * 3;
            return new Column(Math.min(height, TitanLandforms.SEA_LEVEL - 2), region);
        }
        double lat = Math.toDegrees(Math.asin(Math.clamp(d.y, -1, 1))), lon = Math.toDegrees(Math.atan2(-d.z, d.x));
        height += TitanLandforms.duneRelief(field, lat, lon);
        if (field.rugged() > 0.1) height += Math.floor(field.rugged() * crags(blockX, blockZ) / 2) * 2;
        height += (noise(blockX / 40, blockZ / 40, 5) - 0.5) * 2.5 + (noise(blockX / 9, blockZ / 9, 7) - 0.5) * 1.2;
        return new Column(Math.clamp(height, TitanLandforms.SEA_LEVEL + 0.5, 300), region);
    }

    private static double crags(double x, double z) {
        double n = noise(x / 34, z / 34, 101) * 0.65 + noise(x / 11, z / 11, 102) * 0.35;
        return Math.max(0, n - 0.35) * 24;
    }
    private static double noise(double x, double z, int seed) { return TitanLandforms.noise(x, 0, z, 2620L * 31 + seed); }

    public static final class Density implements DensityFunction.SimpleFunction {
        public static final MapCodec<Density> MAP_CODEC = MapCodec.unit(Density::new);
        private static final KeyDispatchDataCodec<Density> CODEC = KeyDispatchDataCodec.of(MAP_CODEC);
        @Override public double compute(FunctionContext context) {
            return Math.clamp((at(context.blockX(), context.blockZ()).height() - context.blockY()) / 24, -16, 16);
        }
        @Override public double minValue() { return -16; }
        @Override public double maxValue() { return 16; }
        @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return CODEC; }
        @Override public boolean equals(Object other) { return other instanceof Density; }
        @Override public int hashCode() { return 2575; }
    }

    public static final class Biomes extends BiomeSource {
        public static final MapCodec<Biomes> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                Codec.unboundedMap(Codec.STRING, Biome.CODEC).fieldOf("biomes").forGetter(source -> source.biomes)
        ).apply(instance, Biomes::new));
        private final Map<String, Holder<Biome>> biomes;
        private final Holder<Biome>[] byRegion;
        @SuppressWarnings("unchecked")
        public Biomes(Map<String, Holder<Biome>> biomes) {
            this.biomes = Map.copyOf(biomes);
            byRegion = new Holder[Region.values().length];
            Holder<Biome> any = biomes.values().iterator().next();
            for (Region region : Region.values()) byRegion[region.ordinal()] = biomes.getOrDefault(region.name().toLowerCase(Locale.ROOT), any);
        }
        @Override protected MapCodec<? extends BiomeSource> codec() { return CODEC; }
        @Override protected Stream<Holder<Biome>> collectPossibleBiomes() { return biomes.values().stream().distinct(); }
        @Override public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
            return byRegion[at(QuartPos.toBlock(x) + 2, QuartPos.toBlock(z) + 2).region().ordinal()];
        }
    }

    private TitanGeography() {}
}
