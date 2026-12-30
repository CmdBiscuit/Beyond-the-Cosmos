package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.world.GargantuaGeography;
import com.beyondthecosmos.world.GargantuaLandforms;
import com.beyondthecosmos.world.GargantuaLandforms.Column;
import com.beyondthecosmos.world.GargantuaLandforms.Planet;
import com.beyondthecosmos.world.GargantuaLandforms.Region;
import com.beyondthecosmos.world.GargantuaWorlds;
import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The ground worlds of Gargantua's three planets. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GargantuaWorldsGameTests {
    private static final String BATCH = "gargantua_worlds";
    private static final Planet PANTAGRUEL = Planet.PANTAGRUEL, PANURGE = Planet.PANURGE, THELEME = Planet.THELEME;

    static Column column(Planet planet, double lat, double lon) {
        Vec3 at = IcyMoonsGameTests.surfaceAt(GargantuaGeography.body(planet), lat, lon);
        return GargantuaGeography.at(planet, at.x, at.z);
    }
    static boolean settled(Planet planet, int x, int z, Region region) {
        int cellX = 4 * Math.floorDiv(x - 2, 4) + 2, cellZ = 4 * Math.floorDiv(z - 2, 4) + 2;
        for (int dx = 0; dx <= 4; dx += 4) for (int dz = 0; dz <= 4; dz += 4)
            if (GargantuaGeography.at(planet, cellX + dx, cellZ + dz).region() != region) return false;
        return GargantuaGeography.at(planet, x, z).region() == region;
    }
    static BlockPos find(Planet planet, double lat, double lon, Region region, double reach, double step, Predicate<Column> also) {
        CelestialBody body = GargantuaGeography.body(planet);
        for (int ring = 0; ring * step <= reach + 1.0E-9; ring++) {
            double out = ring * step;
            int spokes = ring == 0 ? 1 : 6 * ring;
            for (int k = 0; k < spokes; k++) {
                double bearing = 2 * Math.PI * k / spokes, la = lat + out * Math.sin(bearing);
                Vec3 at = IcyMoonsGameTests.surfaceAt(body, la, lon + out * Math.cos(bearing) / Math.cos(Math.toRadians(la)));
                int x = (int) Math.floor(at.x), z = (int) Math.floor(at.z);
                if (settled(planet, x, z, region) && also.test(GargantuaGeography.at(planet, x, z))) return new BlockPos(x, 0, z);
            }
        }
        return null;
    }
    static BlockPos find(Planet planet, double lat, double lon, Region region, double reach) { return find(planet, lat, lon, region, reach, 0.025, c -> true); }
    private static ServerLevel level(GameTestHelper helper, Planet planet) {
        ServerLevel level = helper.getLevel().getServer().getLevel(GargantuaGeography.body(planet).surfaceDimension());
        helper.assertTrue(level != null, planet.id + "'s world must exist");
        return level;
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void gargantua_worlds_exist(GameTestHelper helper) {
        for (Planet planet : Planet.values()) {
            CelestialBody body = GargantuaGeography.body(planet);
            helper.assertTrue(GargantuaGeography.planet(body) == planet && body.id().equals(planet.id), planet.id + "'s ground must be its body's");
            helper.assertTrue(body.surfaceDimension().location().equals(CelestialBodies.id(planet.id)), planet.id + "'s world must be beyondthecosmos:" + planet.id);
            ServerLevel level = level(helper, planet);
            helper.assertTrue(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator, planet.id + "'s world must be made by its noise settings");
            helper.assertTrue(level.getChunkSource().getGenerator().getBiomeSource() instanceof GargantuaGeography.Biomes, planet.id + "'s biomes must follow its landforms");
            helper.assertTrue(level.dimensionType().hasSkyLight() && !level.dimensionType().ultraWarm(), planet.id + "'s world must have a sky, and water must stay water there");
            int sea = ((NoiseBasedChunkGenerator) level.getChunkSource().getGenerator()).generatorSettings().value().seaLevel();
            helper.assertTrue(planet == PANURGE ? sea <= level.getMinBuildHeight() : sea == planet.waterLevel(), planet.id + "'s water must stand at its level: " + sea);
        }
        helper.assertTrue(level(helper, PANURGE).getMaxBuildHeight() > GargantuaLandforms.CLOUD_TOP, "Panurge's world must be tall enough for its clouds: " + level(helper, PANURGE).getMaxBuildHeight());
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 2400)
    public static void gargantua_ground_is_sane(GameTestHelper helper) {
        for (Planet planet : Planet.values()) {
            CelestialBody body = GargantuaGeography.body(planet);
            var seen = EnumSet.noneOf(Region.class);
            double lowest = 1.0E9, highest = -1.0E9;
            int wet = 0, shallow = 0, dry = 0, flooded = 0;
            for (double lat = -87; lat <= 87; lat += 3) for (double lon = -180; lon < 180; lon += 3) {
                Vec3 at = IcyMoonsGameTests.surfaceAt(body, lat, lon);
                if (Math.abs(at.x) > 29_000_000 || Math.abs(at.z) > 29_000_000) continue;
                Column c = GargantuaGeography.at(planet, at.x, at.z);
                seen.add(c.region());
                lowest = Math.min(lowest, c.height());
                highest = Math.max(highest, c.height());
                int depth = GargantuaGeography.waterDepth(planet, at.x, at.z);
                if (depth > 0) { wet++; if (depth <= 2) shallow++; if (planet == THELEME && c.region() != Region.FROZEN_LAKE) flooded++; }
                else dry++;
            }
            System.out.println(String.format(Locale.ROOT, "COSMOS_PROBE: %s's ground from Y %.1f to %.1f (every 3 degrees), its regions %s; %d places under water (%d of them 1 or 2 blocks deep), %d dry",
                    planet.id, lowest, highest, seen, wet, shallow, dry));
            int exit = body.exitAltitude();
            switch (planet) {
                case PANTAGRUEL -> {
                    helper.assertTrue(lowest >= 60 && highest < 110, "Pantagruel's ground must stay round its sea: " + lowest + " to " + highest);
                    helper.assertTrue(wet > 0 && shallow >= 0.99 * wet, "Pantagruel's sea must be 1 or 2 blocks deep: " + shallow + " of " + wet + " places");
                    helper.assertTrue(wet > 0.8 * (wet + dry), "Pantagruel must be nearly all sea: " + wet + " wet, " + dry + " dry");
                    helper.assertTrue(seen.containsAll(EnumSet.of(Region.SILT_FLATS, Region.SANDBARS)), "Pantagruel's regions must turn up: " + seen);
                }
                case PANURGE -> {
                    helper.assertTrue(lowest >= 20 && highest <= GargantuaLandforms.PANURGE_HIGHEST && highest < GargantuaLandforms.CLOUD_BOTTOM - 40,
                            "Panurge's ground must stay inside its world, well under its clouds: " + lowest + " to " + highest);
                    helper.assertTrue(seen.containsAll(EnumSet.of(Region.ICE_SHEET, Region.GLACIER, Region.CREVASSES, Region.RIDGES)), "Panurge's regions must turn up: " + seen);
                }
                case THELEME -> {
                    helper.assertTrue(lowest >= GargantuaLandforms.LAKE_LEVEL - 9 && highest < 240, "Thélème's ground must stay inside its world: " + lowest + " to " + highest);
                    helper.assertTrue(flooded == 0, "No dry ground may lie under Thélème's lakes' level (it would flood): " + flooded + " places");
                    helper.assertTrue(seen.containsAll(EnumSet.of(Region.DESERT, Region.RUST_FLATS, Region.MESAS)), "Thélème's regions must turn up: " + seen);
                }
            }
            helper.assertTrue(highest + 40 < exit, planet.id + "'s ground must stay well under its edge of space (Y " + exit + "): " + highest);
        }
        for (int k = 0; k < GargantuaLandforms.lakes(); k++) {
            double[] lake = GargantuaLandforms.lake(k);
            Column middle = column(THELEME, lake[0], lake[1]);
            helper.assertTrue(middle.region() == Region.FROZEN_LAKE && middle.height() < GargantuaLandforms.LAKE_LEVEL - 1,
                    "Thélème's lake " + k + " must hold water in its middle: " + middle);
        }
        double[] biggest = GargantuaLandforms.shoal(0);
        Column reef = column(PANTAGRUEL, biggest[0], biggest[1]);
        helper.assertTrue(reef.region() == Region.SHOALS, "The biggest of Pantagruel's shoals must be rock in its middle: " + reef);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 2400)
    public static void pantagruel_is_a_shallow_sea(GameTestHelper helper) {
        ServerLevel level = level(helper, PANTAGRUEL);
        BlockPos silt = find(PANTAGRUEL, 10, -176, Region.SILT_FLATS, 6, 0.25, c -> true);
        helper.assertTrue(silt != null, "Pantagruel must have silt flats near 10 north, 176 west");
        BlockPos bar = barCrest();
        helper.assertTrue(bar != null, "Pantagruel must have a sandbar standing out of the water");
        double[] biggest = GargantuaLandforms.shoal(0);
        BlockPos shoal = find(PANTAGRUEL, biggest[0], biggest[1], Region.SHOALS, 0.5);
        helper.assertTrue(shoal != null, "Pantagruel's biggest shoal must be found");
        for (Object[] site : new Object[][] {{"the silt flats", silt}, {"a sandbar's crest", bar}, {"the biggest rocky shoal", shoal}}) {
            BlockPos pos = (BlockPos) site[1];
            String wrong = seaColumn(level, pos.getX(), pos.getZ(), (String) site[0]);
            helper.assertTrue(wrong == null, String.valueOf(wrong));
        }
        Column crest = GargantuaGeography.at(PANTAGRUEL, bar.getX(), bar.getZ());
        helper.assertTrue(Math.ceil(crest.height()) > GargantuaLandforms.SEA_LEVEL, "A sandbar's crest must stand out of the water: " + crest);
        int chunkX = silt.getX() >> 4, chunkZ = silt.getZ() >> 4, unlike = 0, deep = 0, flats = 0;
        for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) {
            int x = (chunkX << 4) + dx, z = (chunkZ << 4) + dz, ground = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
            int water = 0;
            for (int y = ground; y < GargantuaLandforms.SEA_LEVEL; y++) if (level.getFluidState(new BlockPos(x, y, z)).is(FluidTags.WATER)) water++;
            if (water != GargantuaGeography.waterDepth(PANTAGRUEL, x, z)) unlike++;
            if (GargantuaGeography.at(PANTAGRUEL, x, z).region() != Region.SILT_FLATS) continue;
            flats++;
            if (water < 1 || water > 2) deep++;
        }
        System.out.println("COSMOS_PROBE: Pantagruel's silt flats round " + silt + ": " + (flats - deep) + " of " + flats + " columns of silt 1 or 2 blocks deep; "
                + unlike + " of 256 columns' water unlike the map");
        helper.assertTrue(unlike == 0, "Pantagruel's sea must be as deep as its map has it in every column: " + unlike + " of 256 not");
        helper.assertTrue(flats > 0 && deep == 0, "Pantagruel's sea must be 1 or 2 blocks deep over its silt flats: " + deep + " of " + flats + " columns not");
        helper.succeed();
    }
    private static BlockPos barCrest() {
        CelestialBody body = GargantuaGeography.body(PANTAGRUEL);
        for (double lat = 10; lat > -40; lat -= 1) for (double lon = -180; lon < 180; lon += 1) {
            double[] d = GargantuaLandforms.direction(lat, lon);
            if (GargantuaLandforms.at(PANTAGRUEL, d[0], d[1], d[2]).bars() < 0.9) continue;
            Vec3 at = IcyMoonsGameTests.surfaceAt(body, lat, lon);
            for (int dz = -100; dz <= 100; dz++) for (int dx = -40; dx <= 40; dx += 8) {
                int x = (int) Math.floor(at.x) + dx, z = (int) Math.floor(at.z) + dz;
                if (settled(PANTAGRUEL, x, z, Region.SANDBARS) && GargantuaGeography.at(PANTAGRUEL, x, z).height() > GargantuaLandforms.SEA_LEVEL + 1.2)
                    return new BlockPos(x, 0, z);
            }
        }
        return null;
    }
    private static String seaColumn(ServerLevel level, int x, int z, String what) {
        level.getChunk(new BlockPos(x, 0, z));
        Column column = GargantuaGeography.at(PANTAGRUEL, x, z);
        int ground = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z), mapped = (int) Math.ceil(column.height());
        BlockState top = level.getBlockState(new BlockPos(x, ground - 1, z));
        System.out.println("COSMOS_PROBE: Pantagruel, " + what + " at " + x + ", " + z + ": ground " + ground + ", mapped " + column.height() + " (" + column.region() + "), on top " + top.getBlock());
        if (ground != mapped) return what + ": the ground must stand where its map has it: Y " + ground + ", mapped " + column.height();
        boolean right = switch (column.region()) {
            case SILT_FLATS -> top.is(GargantuaWorlds.TIDAL_SILT.get());
            case SANDBARS -> top.is(GargantuaWorlds.SHOAL_SAND.get());
            default -> top.is(GargantuaWorlds.SHOAL_ROCK.get());
        };
        if (!right) return what + ": wrong top block for " + column.region() + ": " + top;
        if (!level.getBlockState(new BlockPos(x, level.getMinBuildHeight(), z)).is(Blocks.BEDROCK)) return what + ": the world's floor must be bedrock";
        if (!level.getBlockState(new BlockPos(x, ground - 8, z)).is(GargantuaWorlds.SHOAL_ROCK.get())) return what + ": under the floor there must be the sea's rock: " + level.getBlockState(new BlockPos(x, ground - 8, z));
        for (int y = ground; y < GargantuaLandforms.SEA_LEVEL; y++)
            if (!level.getFluidState(new BlockPos(x, y, z)).is(FluidTags.WATER)) return what + ": water must fill the sea from its floor up to Y 62: none at Y " + y;
        if (!level.getBlockState(new BlockPos(x, Math.max(ground, GargantuaLandforms.SEA_LEVEL), z)).isAir()) return what + ": over the sea there must be air";
        return null;
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 2400)
    public static void panurge_clouds_float_high_over_its_ice(GameTestHelper helper) {
        ServerLevel level = level(helper, PANURGE);
        Vec3 near = IcyMoonsGameTests.surfaceAt(GargantuaGeography.body(PANURGE), -20, 30);
        BlockPos cloud = null;
        for (int r = 0; r <= 640 && cloud == null; r += 8) for (int k = 0; k < Math.max(1, r / 4) && cloud == null; k++) {
            double bearing = 2 * Math.PI * k / Math.max(1, r / 4);
            int x = (int) Math.floor(near.x + r * Math.cos(bearing)), z = (int) Math.floor(near.z + r * Math.sin(bearing));
            float[] clouds = GargantuaGeography.at(PANURGE, x, z).clouds();
            if (clouds.length >= 2 && clouds[1] - clouds[0] >= 6) cloud = new BlockPos(x, 0, z);
        }
        helper.assertTrue(cloud != null, "Panurge must have a cloud within 640 blocks of 20 south, 30 east");
        level.getChunk(cloud);
        Column column = GargantuaGeography.at(PANURGE, cloud.getX(), cloud.getZ());
        float[] clouds = column.clouds();
        int ground = (int) Math.ceil(column.height()), bottom = (int) Math.ceil(clouds[0]), middle = (int) Math.floor((clouds[0] + clouds[1]) / 2);
        System.out.println(String.format(Locale.ROOT, "COSMOS_PROBE: Panurge's cloud at %d, %d: ground Y %d (%s), the cloud from Y %.1f to %.1f; there %s",
                cloud.getX(), cloud.getZ(), ground, column.region(), clouds[0], clouds[1], level.getBlockState(cloud.atY(middle)).getBlock()));
        helper.assertTrue(clouds[0] >= GargantuaLandforms.CLOUD_BOTTOM - 1 && clouds[clouds.length - 1] <= GargantuaLandforms.CLOUD_TOP, "Panurge's clouds must float in their band: " + clouds[0] + " to " + clouds[clouds.length - 1]);
        helper.assertTrue(level.getBlockState(cloud.atY(middle)).is(GargantuaWorlds.CLOUD_ICE.get()), "A cloud must be cloud ice: " + level.getBlockState(cloud.atY(middle)));
        BlockState top = level.getBlockState(cloud.atY(ground - 1));
        helper.assertTrue(top.is(GargantuaWorlds.RIME_ICE.get()) || top.is(Blocks.PACKED_ICE) || top.is(Blocks.BLUE_ICE) || top.is(GargantuaWorlds.FROST_ROCK.get()),
                "Panurge's ground must be ice or frost rock where its map has it (Y " + (ground - 1) + "): " + top);
        for (int y = ground; y < bottom - 1; y++) {
            BlockState between = level.getBlockState(cloud.atY(y));
            helper.assertTrue(between.isAir() || between.is(Blocks.SNOW), "Between Panurge's ground and its clouds there must be nothing: Y " + y + " " + between);
        }
        int cloudBlocks = 0;
        for (int cx = -1; cx <= 1; cx++) for (int cz = -1; cz <= 1; cz++) {
            int x0 = ((cloud.getX() >> 4) + cx) << 4, z0 = ((cloud.getZ() >> 4) + cz) << 4;
            level.getChunk(new BlockPos(x0, 0, z0));
            for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) {
                int x = x0 + dx, z = z0 + dz, over = (int) Math.ceil(GargantuaGeography.groundHeight(PANURGE, x, z));
                for (int y = over; y < over + 40; y++)
                    helper.assertTrue(!level.getBlockState(new BlockPos(x, y, z)).is(GargantuaWorlds.CLOUD_ICE.get()), "No cloud ice may lie just over Panurge's ground: at " + x + ", " + y + ", " + z);
                for (int y = GargantuaLandforms.CLOUD_BOTTOM - 1; y <= GargantuaLandforms.CLOUD_TOP; y++)
                    if (level.getBlockState(new BlockPos(x, y, z)).is(GargantuaWorlds.CLOUD_ICE.get())) cloudBlocks++;
                for (int y = over + 40; y < GargantuaLandforms.CLOUD_BOTTOM - 1; y++)
                    helper.assertTrue(!level.getBlockState(new BlockPos(x, y, z)).is(GargantuaWorlds.CLOUD_ICE.get()), "Panurge's cloud ice must stay in its band: at " + x + ", " + y + ", " + z);
            }
        }
        System.out.println("COSMOS_PROBE: Panurge, nine chunks round the cloud: " + cloudBlocks + " blocks of cloud ice in the band");
        helper.assertTrue(cloudBlocks > 100, "The cloud must be there in blocks: " + cloudBlocks);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 2400)
    public static void theleme_lakes_are_frozen_and_its_canyons_deep(GameTestHelper helper) {
        ServerLevel level = level(helper, THELEME);
        int water = GargantuaLandforms.LAKE_LEVEL;
        double[] lake = GargantuaLandforms.lake(0);
        BlockPos middle = find(THELEME, lake[0], lake[1], Region.FROZEN_LAKE, 0.5, 0.025, c -> c.height() < water - 2);
        helper.assertTrue(middle != null, "Thélème's first lake must be found");
        level.getChunk(middle);
        Column column = GargantuaGeography.at(THELEME, middle.getX(), middle.getZ());
        int floor = (int) Math.ceil(column.height());
        BlockState ice = level.getBlockState(middle.atY(water - 1)), bed = level.getBlockState(middle.atY(floor - 1));
        System.out.println("COSMOS_PROBE: Thélème's lake at " + middle + ": floor Y " + floor + " (" + bed.getBlock() + "), at Y " + (water - 1) + " " + ice.getBlock());
        helper.assertTrue(ice.is(Blocks.ICE), "A lake's top must be ice: " + ice);
        for (int y = floor; y < water - 1; y++) helper.assertTrue(level.getFluidState(middle.atY(y)).is(FluidTags.WATER), "Under a lake's ice there must be water: none at Y " + y);
        helper.assertTrue(bed.is(GargantuaWorlds.GREY_BASALT.get()), "A lake's floor must be grey basalt: " + bed);
        helper.assertTrue(level.getBlockState(middle.atY(water)).isAir(), "Over a lake's ice there must be air");
        int open = 0, lakes = 0;
        int x0 = (middle.getX() >> 4) << 4, z0 = (middle.getZ() >> 4) << 4;
        for (int dx = 0; dx < 16; dx++) for (int dz = 0; dz < 16; dz++) {
            BlockPos at = new BlockPos(x0 + dx, water - 1, z0 + dz);
            if (GargantuaGeography.waterDepth(THELEME, at.getX(), at.getZ()) < 1) continue;
            lakes++;
            if (!level.getBlockState(at).is(Blocks.ICE)) open++;
        }
        System.out.println("COSMOS_PROBE: Thélème's lake chunk: " + (lakes - open) + " of " + lakes + " columns of water frozen at the top");
        helper.assertTrue(lakes > 0 && open == 0, "Every column of a lake must be frozen at the top: " + open + " of " + lakes + " open");
        BlockPos canyon = null;
        for (double lat = 0; lat > -60 && canyon == null; lat -= 0.25) for (double lon = -180; lon < 180 && canyon == null; lon += 0.25) {
            double[] d = GargantuaLandforms.direction(lat, lon);
            var field = GargantuaLandforms.at(THELEME, d[0], d[1], d[2]);
            if (field.line() < 6 && field.canyon() > 32 && field.mesa() < 1) canyon = find(THELEME, lat, lon, Region.CANYONS, 0.02, 0.0005, c -> true);
        }
        helper.assertTrue(canyon != null, "Thélème must have a canyon");
        level.getChunk(canyon);
        Column cut = GargantuaGeography.at(THELEME, canyon.getX(), canyon.getZ());
        int canyonFloor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, canyon.getX(), canyon.getZ());
        BlockState sand = level.getBlockState(canyon.atY(canyonFloor - 1));
        double rim = 0;
        for (int k = 0; k < 8; k++) rim = Math.max(rim, GargantuaGeography.groundHeight(THELEME, canyon.getX() + 150 * Math.cos(k * Math.PI / 4), canyon.getZ() + 150 * Math.sin(k * Math.PI / 4)));
        System.out.println("COSMOS_PROBE: Thélème's canyon at " + canyon + ": floor Y " + canyonFloor + " (mapped " + cut.height() + ", " + sand.getBlock() + "), the highest ground 150 blocks round " + rim);
        helper.assertTrue(Math.abs(canyonFloor - Math.ceil(cut.height())) < 1, "A canyon's floor must be where its map has it: " + canyonFloor + ", mapped " + cut.height());
        helper.assertTrue(rim - canyonFloor >= 25, "A canyon must be cut deep under the ground round it: " + canyonFloor + " against " + rim);
        helper.assertTrue(sand.is(GargantuaWorlds.OCHRE_SAND.get()), "A canyon's floor must be ochre sand: " + sand);
        BlockPos mesa = null;
        for (double lat = 10; lat > -60 && mesa == null; lat -= 0.5) for (double lon = -180; lon < 180 && mesa == null; lon += 0.5) {
            double[] d = GargantuaLandforms.direction(lat, lon);
            var field = GargantuaLandforms.at(THELEME, d[0], d[1], d[2]);
            if (field.mesa() > 45 && field.canyon() < 1) mesa = find(THELEME, lat, lon, Region.MESAS, 0.05, 0.005, c -> true);
        }
        helper.assertTrue(mesa != null, "Thélème must have a mesa");
        level.getChunk(mesa);
        int cap = level.getHeight(Heightmap.Types.OCEAN_FLOOR, mesa.getX(), mesa.getZ());
        BlockState caprock = level.getBlockState(mesa.atY(cap - 1));
        Vec3 d = GargantuaGeography.body(THELEME).bodyDirectionAt(mesa.getX() + 0.5, mesa.getZ() + 0.5);
        System.out.println("COSMOS_PROBE: Thélème's mesa at " + mesa + ": its top Y " + cap + " (" + caprock.getBlock() + "), the plain under it Y "
                + GargantuaLandforms.at(THELEME, d.x, d.y, d.z).base());
        helper.assertTrue(caprock.is(GargantuaWorlds.GREY_BASALT.get()), "A mesa must be capped with grey basalt: " + caprock);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void gargantua_slope_blocks_stay_near_the_top(GameTestHelper helper) {
        List<String> wrong = new ArrayList<>();
        for (Planet planet : Planet.values()) {
            ServerLevel level = level(helper, planet);
            var settings = ((NoiseBasedChunkGenerator) level.getChunkSource().getGenerator()).generatorSettings().value();
            JsonElement rule = SurfaceRules.RuleSource.CODEC.encodeStart(JsonOps.INSTANCE, settings.surfaceRule()).result().orElseThrow();
            String deep = BuiltInRegistries.BLOCK.getKey(settings.defaultBlock().getBlock()).toString();
            String w = JupiterMoonWorldsGameTests.slopeDownTheColumn(rule, false, deep);
            System.out.println("COSMOS_TEST: " + planet.id + "'s surface rule (deep block " + deep + "): " + (w == null ? "every slope's own block near the top" : w));
            if (w != null) wrong.add(planet.id + ": " + w);
        }
        helper.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
        helper.succeed();
    }

    private GargantuaWorldsGameTests() {}
}
