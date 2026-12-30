package com.beyondthecosmos.world;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.world.GargantuaLandforms.Column;
import com.beyondthecosmos.world.GargantuaLandforms.Planet;
import com.beyondthecosmos.world.GargantuaLandforms.Region;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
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
import org.jetbrains.annotations.Nullable;

/** The ground of Gargantua's three planets, column by column. */
public final class GargantuaGeography {
    public static CelestialBody body(Planet planet) {
        return switch (planet) {
            case PANTAGRUEL -> CelestialBodies.PANTAGRUEL;
            case PANURGE -> CelestialBodies.PANURGE;
            case THELEME -> CelestialBodies.THELEME;
        };
    }
    @Nullable
    public static Planet planet(@Nullable CelestialBody body) {
        return body == CelestialBodies.PANTAGRUEL ? Planet.PANTAGRUEL : body == CelestialBodies.PANURGE ? Planet.PANURGE
                : body == CelestialBodies.THELEME ? Planet.THELEME : null;
    }

    private static final class Slot { Planet planet; long x = Long.MIN_VALUE, z; Column column; }
    private static final ThreadLocal<Slot[]> CACHE = ThreadLocal.withInitial(() -> {
        Slot[] slots = new Slot[256];
        for (int i = 0; i < slots.length; i++) slots[i] = new Slot();
        return slots;
    });

    public static Column at(Planet planet, double blockX, double blockZ) {
        long x = (long) Math.floor(blockX), z = (long) Math.floor(blockZ);
        Slot slot = CACHE.get()[(int) ((x & 15) << 4 | (z & 15))];
        if (slot.planet == planet && slot.x == x && slot.z == z) return slot.column;
        Column column = compute(planet, x, z);
        slot.planet = planet; slot.x = x; slot.z = z; slot.column = column;
        return column;
    }
    public static double groundHeight(Planet planet, double blockX, double blockZ) { return at(planet, blockX, blockZ).height(); }
    public static int surfaceY(Planet planet, double blockX, double blockZ) { return (int) Math.ceil(at(planet, blockX, blockZ).height()); }
    public static int waterDepth(Planet planet, double blockX, double blockZ) {
        int level = planet.waterLevel();
        return level == Integer.MIN_VALUE ? 0 : Math.max(0, level - surfaceY(planet, blockX, blockZ));
    }

    private static Column compute(Planet planet, long x, long z) {
        CelestialBody body = body(planet);
        Vec3 d = body.bodyDirectionAt(x + 0.5, z + 0.5);
        Vec3 east = beside(body, d, x + 1.5, z + 0.5, x - 0.5, z + 0.5), south = beside(body, d, x + 0.5, z + 1.5, x + 0.5, z - 0.5);
        return GargantuaLandforms.column(planet, new double[] {d.x, d.y, d.z}, new double[] {east.x, east.y, east.z},
                new double[] {south.x, south.y, south.z}, x + 0.5, z + 0.5);
    }
    private static Vec3 beside(CelestialBody body, Vec3 d, double nextX, double nextZ, double beforeX, double beforeZ) {
        Vec3 next = body.bodyDirectionAt(nextX, nextZ);
        return next.distanceTo(d) < 1.0E-3 ? next : body.bodyDirectionAt(beforeX, beforeZ);
    }

    private static final Codec<Planet> PLANET = Codec.STRING.comapFlatMap(name -> {
        for (Planet planet : Planet.values()) if (planet.id.equals(name)) return DataResult.success(planet);
        return DataResult.error(() -> "No planet of Gargantua's named " + name);
    }, planet -> planet.id);

    public static final class Density implements DensityFunction.SimpleFunction {
        public static final MapCodec<Density> MAP_CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                PLANET.fieldOf("planet").forGetter(density -> density.planet),
                Codec.BOOL.optionalFieldOf("clouds", true).forGetter(density -> density.clouds)
        ).apply(instance, Density::new));
        private static final KeyDispatchDataCodec<Density> CODEC = KeyDispatchDataCodec.of(MAP_CODEC);
        private final Planet planet;
        private final boolean clouds;
        public Density(Planet planet, boolean clouds) { this.planet = planet; this.clouds = clouds; }

        @Override public double compute(FunctionContext context) {
            Column column = at(planet, context.blockX(), context.blockZ());
            int y = context.blockY();
            double d = column.height() - y;
            if (clouds && d < 0 && GargantuaLandforms.inCloud(column.clouds(), y)) d = 1;
            return Math.clamp(d / 24, -16, 16);
        }
        @Override public double minValue() { return -16; }
        @Override public double maxValue() { return 16; }
        @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return CODEC; }
        @Override public boolean equals(Object other) { return other instanceof Density density && density.planet == planet && density.clouds == clouds; }
        @Override public int hashCode() { return planet.hashCode() * 31 + (clouds ? 7 : 3); }
        @Override public String toString() { return "GargantuaGeography.Density[" + planet.id + (clouds ? "" : ", ground only") + "]"; }
    }

    public static final class Biomes extends BiomeSource {
        public static final MapCodec<Biomes> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
                PLANET.fieldOf("planet").forGetter(source -> source.planet),
                Codec.unboundedMap(Codec.STRING, Biome.CODEC).fieldOf("biomes").forGetter(source -> source.biomes)
        ).apply(instance, Biomes::new));
        private final Planet planet;
        private final Map<String, Holder<Biome>> biomes;
        private final Holder<Biome>[] byRegion;
        @SuppressWarnings("unchecked")
        public Biomes(Planet planet, Map<String, Holder<Biome>> biomes) {
            this.planet = planet;
            this.biomes = Map.copyOf(biomes);
            byRegion = new Holder[Region.values().length];
            Holder<Biome> any = biomes.values().iterator().next();
            for (Region region : Region.values()) byRegion[region.ordinal()] = biomes.getOrDefault(region.key(), any);
        }
        @Override protected MapCodec<? extends BiomeSource> codec() { return CODEC; }
        @Override protected Stream<Holder<Biome>> collectPossibleBiomes() { return biomes.values().stream().distinct(); }
        @Override public Holder<Biome> getNoiseBiome(int x, int y, int z, Climate.Sampler sampler) {
            return byRegion[at(planet, QuartPos.toBlock(x) + 2, QuartPos.toBlock(z) + 2).region().ordinal()];
        }
    }

    private GargantuaGeography() {}
}
