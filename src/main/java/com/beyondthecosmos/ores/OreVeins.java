package com.beyondthecosmos.ores;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.world.CosmosContent;
import com.beyondthecosmos.world.TitanContent;
import com.mojang.serialization.Codec;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** The worlds' own ores laid into their ground as it is made. */
public final class OreVeins extends Feature<NoneFeatureConfiguration> {
    public static final int FROST_LINE = 190;
    public static final int EUROPA_SEA_FROM = -20, EUROPA_SEA_TO = -383;

    record Rule(Supplier<? extends Block> ore, Predicate<BlockState> host, Predicate<BlockState> under, int veins, double size,
                int shallow, int deep, Shape shape, int lowestTop) {
        Rule(Supplier<? extends Block> ore, Predicate<BlockState> host, Predicate<BlockState> under, int veins, double size, int shallow, int deep, Shape shape) {
            this(ore, host, under, veins, size, shallow, deep, shape, Integer.MIN_VALUE);
        }
        Rule sized(double times) { return new Rule(ore, host, under, veins, size * times, shallow, deep, shape, lowestTop); }
    }
    static int scaled(int count, double times, RandomSource random) {
        double want = count * times;
        int whole = (int) Math.floor(want);
        return want > whole && random.nextDouble() < want - whole ? whole + 1 : whole;
    }
    enum Shape { LUMP, LENS, PATCH, SEABED }

    private static Predicate<BlockState> any(Supplier<?>... blocks) {
        return state -> {
            for (Supplier<?> block : blocks) if (state.is((Block) block.get())) return true;
            return false;
        };
    }
    private static final Predicate<BlockState> ANYWHERE = state -> true;

    private static Map<ResourceKey<Level>, List<Rule>> rules;
    static Map<ResourceKey<Level>, List<Rule>> rules() {
        if (rules != null) return rules;
        var mareBasalt = any(CosmosContent.MARE_BASALT);
        var sand = any(CosmosContent.MARTIAN_SAND);
        var venusGround = any(CosmosContent.VENUSIAN_TESSERA, CosmosContent.VENUSIAN_BASALT, CosmosContent.VENUSIAN_REGOLITH);
        var mercuryRock = any(CosmosContent.MERCURIAN_ROCK);
        var hardIce = any(CosmosContent.HARD_ICE);
        var iceGround = any(CosmosContent.ICE_REGOLITH, CosmosContent.DUSKY_ICE_REGOLITH, CosmosContent.BRIGHT_ICE, CosmosContent.CASSINI_DUST, CosmosContent.HARD_ICE);
        var darkGround = any(CosmosContent.CASSINI_DUST, CosmosContent.DUSKY_ICE_REGOLITH);
        var darkOrIce = any(CosmosContent.CASSINI_DUST, CosmosContent.DUSKY_ICE_REGOLITH, CosmosContent.HARD_ICE);
        var ioBasalt = any(CosmosContent.IONIAN_BASALT);
        var stained = any(CosmosContent.STAINED_ICE);
        var darkRegolith = any(CosmosContent.DARK_REGOLITH);
        var shoreMud = any(TitanContent.THOLIN_MUD);
        rules = Map.ofEntries(
                Map.entry(CelestialBodies.MOON_DIMENSION, List.of(new Rule(OresContent.ILMENITE_ORE, mareBasalt, ANYWHERE, 8, 8, 4, 24, Shape.LUMP))),
                Map.entry(CelestialBodies.MARS_DIMENSION, List.of(new Rule(OresContent.PERCHLORATE_CRUST, any(CosmosContent.MARTIAN_STONE, CosmosContent.MARTIAN_SAND), sand, 4, 14, 3, 7, Shape.LENS))),
                Map.entry(CelestialBodies.VENUS_DIMENSION, List.of(new Rule(OresContent.METAL_FROST, venusGround, venusGround, 6, 2, 0, 1, Shape.PATCH, FROST_LINE))),
                Map.entry(CelestialBodies.MERCURY_DIMENSION, List.of(new Rule(OresContent.GRAPHITE_ORE, mercuryRock, ANYWHERE, 8, 8, 3, 80, Shape.LUMP))),
                Map.entry(CelestialBodies.RHEA_DIMENSION, List.of(new Rule(OresContent.OXYGEN_FROST, hardIce, ANYWHERE, 8, 8, 3, 50, Shape.LUMP))),
                Map.entry(CelestialBodies.DIONE_DIMENSION, List.of(new Rule(OresContent.SILICA_FROST, iceGround, ANYWHERE, 7, 7, 0, 6, Shape.LUMP))),
                Map.entry(CelestialBodies.IAPETUS_DIMENSION, List.of(new Rule(OresContent.THOLIN_CRUST, darkOrIce, darkGround, 9, 10, 0, 8, Shape.LUMP))),
                Map.entry(CelestialBodies.IO_DIMENSION, List.of(new Rule(OresContent.FORSTERITE_ORE, any(CosmosContent.IONIAN_BASALT, CosmosContent.IONIAN_ROCK), ioBasalt, 7, 7, 1, 10, Shape.LUMP))),
                Map.entry(CelestialBodies.EUROPA_DIMENSION, List.of(
                        new Rule(OresContent.SALT_CRUST, any(CosmosContent.STAINED_ICE, CosmosContent.HARD_ICE), stained, 6, 6, 0, 4, Shape.LUMP),
                        new Rule(OresContent.SALT_CRUST, any(CosmosContent.SEAFLOOR_ROCK), ANYWHERE, 3, 12, EUROPA_SEA_FROM, EUROPA_SEA_TO, Shape.SEABED))),
                Map.entry(CelestialBodies.GANYMEDE_DIMENSION, List.of(new Rule(OresContent.MAGNETITE_ORE, any(CosmosContent.DARK_REGOLITH, CosmosContent.DIRTY_ICE), darkRegolith, 8, 8, 0, 5, Shape.LUMP))),
                Map.entry(CelestialBodies.CALLISTO_DIMENSION, List.of(new Rule(OresContent.DEUTERIUM_ICE, any(CosmosContent.DIRTY_ICE), ANYWHERE, 8, 8, 3, 40, Shape.LUMP))),
                Map.entry(CelestialBodies.TITAN_DIMENSION, List.of(new Rule(OresContent.HYDROCARBON_CRUST,
                        any(TitanContent.THOLIN_MUD, TitanContent.ORGANIC_SAND), shoreMud, 5, 3, 0, 1, Shape.PATCH))));
        return rules;
    }

    public OreVeins(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        List<Rule> here = rules().get(level.getLevel().dimension());
        if (here == null) return false;
        RandomSource random = context.random();
        int x0 = context.origin().getX() & ~15, z0 = context.origin().getZ() & ~15;
        boolean placed = false;
        double many = CosmosConfig.get(CosmosConfig.ORE_VEINS);
        double big = CosmosConfig.get(CosmosConfig.ORE_VEIN_SIZE);
        for (Rule rule : here) {
            BlockState ore = rule.ore().get().defaultBlockState();
            int veins = scaled(rule.veins(), many, random);
            Rule sized = big == 1 ? rule : rule.sized(big);
            for (int v = 0; v < veins; v++) {
                int x = x0 + random.nextInt(16), z = z0 + random.nextInt(16);
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                if (top <= level.getMinBuildHeight() + 6) continue;
                if (!rule.under().test(level.getBlockState(new BlockPos(x, top, z)))) continue;
                switch (rule.shape()) {
                    case PATCH -> placed |= patch(level, random, sized, ore, x, z);
                    case LENS -> placed |= lens(level, random, sized, ore, x, top - between(random, rule.shallow(), rule.deep()), z);
                    case LUMP -> placed |= lump(level, random, sized, ore, x, top - between(random, rule.shallow(), rule.deep()), z);
                    case SEABED -> {
                        var at = new BlockPos.MutableBlockPos(x, rule.shallow(), z);
                        for (int y = rule.shallow(); y >= Math.max(rule.deep(), level.getMinBuildHeight() + 1); y--) {
                            at.setY(y);
                            if (!rule.host().test(level.getBlockState(at))) continue;
                            if (level.getBlockState(at.above()).getFluidState().isEmpty()) break;
                            placed |= lens(level, random, sized, ore, x, y, z);
                            break;
                        }
                    }
                }
            }
        }
        return placed;
    }

    private static int between(RandomSource random, int a, int b) { return a + random.nextInt(Math.max(1, b - a + 1)); }

    private static boolean lump(WorldGenLevel level, RandomSource random, Rule rule, BlockState ore, int cx, int cy, int cz) {
        double r = Math.cbrt(rule.size() / 5.0);
        double sx = 1, sy = 1, sz = 1;
        switch (random.nextInt(3)) { case 0 -> sx = 1.5; case 1 -> sy = 1.4; default -> sz = 1.5; }
        int reach = (int) Math.ceil(r * 1.5) + 1;
        boolean placed = false;
        var pos = new BlockPos.MutableBlockPos();
        for (int dx = -reach; dx <= reach; dx++) for (int dy = -reach; dy <= reach; dy++) for (int dz = -reach; dz <= reach; dz++) {
            double d = (dx / sx) * (dx / sx) + (dy / sy) * (dy / sy) + (dz / sz) * (dz / sz);
            if (d > r * r * (0.55 + 0.45 * random.nextFloat())) continue;
            placed |= set(level, pos.set(cx + dx, cy + dy, cz + dz), rule, ore);
        }
        return placed;
    }

    private static boolean lens(WorldGenLevel level, RandomSource random, Rule rule, BlockState ore, int cx, int cy, int cz) {
        double r = Math.sqrt(rule.size() / Math.PI) + 0.5;
        int reach = (int) Math.ceil(r);
        boolean placed = false;
        var pos = new BlockPos.MutableBlockPos();
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            double d = dx * dx + dz * dz;
            if (d > r * r * (0.6 + 0.4 * random.nextFloat())) continue;
            placed |= set(level, pos.set(cx + dx, cy, cz + dz), rule, ore);
            if (d < r * r * 0.35 && random.nextBoolean()) placed |= set(level, pos.set(cx + dx, cy - 1, cz + dz), rule, ore);
        }
        return placed;
    }

    private static boolean patch(WorldGenLevel level, RandomSource random, Rule rule, BlockState ore, int cx, int cz) {
        double r = rule.size() + random.nextFloat() * 1.5;
        int reach = (int) Math.ceil(r);
        boolean placed = false;
        var pos = new BlockPos.MutableBlockPos();
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) {
            if (dx * dx + dz * dz > r * r * (0.5 + 0.5 * random.nextFloat())) continue;
            int x = cx + dx, z = cz + dz;
            int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
            if (top < rule.lowestTop()) continue;
            placed |= set(level, pos.set(x, top, z), rule, ore);
            if (random.nextInt(3) == 0) placed |= set(level, pos.set(x, top - 1, z), rule, ore);
        }
        return placed;
    }

    private static boolean set(WorldGenLevel level, BlockPos.MutableBlockPos pos, Rule rule, BlockState ore) {
        if (!rule.host().test(level.getBlockState(pos))) return false;
        level.setBlock(pos, ore, Block.UPDATE_CLIENTS);
        return true;
    }
}
