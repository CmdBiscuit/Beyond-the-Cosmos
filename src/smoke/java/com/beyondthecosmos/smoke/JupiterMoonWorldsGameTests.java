package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.world.CosmosContent;
import com.beyondthecosmos.world.JupiterMoonGeography;
import com.beyondthecosmos.world.JupiterMoonLandforms;
import com.beyondthecosmos.world.JupiterMoonLandforms.Moon;
import com.beyondthecosmos.world.JupiterMoonLandforms.Region;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.SurfaceRules;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The worlds of Jupiter's four big moons, Io, Europa, Ganymede and Callisto. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class JupiterMoonWorldsGameTests {
    private static final String BATCH = "jupiter_moon_worlds";
    private static final Moon IO = JupiterMoonLandforms.IO, EUROPA = JupiterMoonLandforms.EUROPA, GANYMEDE = JupiterMoonLandforms.GANYMEDE,
            CALLISTO = JupiterMoonLandforms.CALLISTO;

    static JupiterMoonGeography.Column column(Moon moon, double lat, double lon) {
        Vec3 at = IcyMoonsGameTests.surfaceAt(JupiterMoonGeography.body(moon), lat, lon);
        return JupiterMoonGeography.at(moon, at.x, at.z);
    }
    static JupiterMoonLandforms.Field ground(Moon moon, double lat, double lon) {
        double[] d = JupiterMoonLandforms.direction(lat, lon);
        return JupiterMoonLandforms.ground(moon, d[0], d[1], d[2]);
    }
    public static boolean settled(Moon moon, int x, int z, Region region) {
        int cellX = 4 * Math.floorDiv(x - 2, 4) + 2, cellZ = 4 * Math.floorDiv(z - 2, 4) + 2;
        for (int dx = 0; dx <= 4; dx += 4) for (int dz = 0; dz <= 4; dz += 4)
            if (JupiterMoonGeography.at(moon, cellX + dx, cellZ + dz).region() != region) return false;
        return JupiterMoonGeography.at(moon, x, z).region() == region;
    }
    public static BlockPos find(Moon moon, double lat, double lon, Region region, double reach) {
        CelestialBody body = JupiterMoonGeography.body(moon);
        for (int ring = 0; ring * 0.025 <= reach + 1.0E-9; ring++) {
            double out = ring * 0.025;
            int spokes = ring == 0 ? 1 : 6 * ring;
            for (int k = 0; k < spokes; k++) {
                double bearing = 2 * Math.PI * k / spokes, la = lat + out * Math.sin(bearing);
                Vec3 at = IcyMoonsGameTests.surfaceAt(body, la, lon + out * Math.cos(bearing) / Math.cos(Math.toRadians(la)));
                int x = (int) Math.floor(at.x), z = (int) Math.floor(at.z);
                if (settled(moon, x, z, region)) return new BlockPos(x, 0, z);
            }
        }
        return null;
    }
    public static boolean rightTop(Region region, BlockState top) {
        return switch (region) {
            case SULPHUR_PLAINS -> top.is(CosmosContent.SULPHUR_REGOLITH.get());
            case RED_SULPHUR -> top.is(CosmosContent.RED_SULPHUR.get());
            case SULPHUR_FROST -> top.is(CosmosContent.SULPHUR_FROST.get());
            case LAVA_FLOWS, LAVA_LAKE -> top.is(CosmosContent.IONIAN_BASALT.get());
            case MOUNTAINS -> top.is(CosmosContent.IONIAN_ROCK.get()) || top.is(CosmosContent.SULPHUR_REGOLITH.get());
            case ICE_PLAINS, POLAR_FROST -> top.is(CosmosContent.ICE_REGOLITH.get());
            case LINEAE -> top.is(CosmosContent.STAINED_ICE.get());
            case CHAOS -> top.is(CosmosContent.STAINED_ICE.get()) || top.is(CosmosContent.BRIGHT_ICE.get());
            case EUROPA_FRESH_ICE, GANYMEDE_FRESH_ICE, CALLISTO_FRESH_ICE -> top.is(CosmosContent.BRIGHT_ICE.get());
            case DARK_TERRAIN -> top.is(CosmosContent.DARK_REGOLITH.get());
            case GROOVED_TERRAIN -> top.is(CosmosContent.GROOVED_ICE.get());
            case DARK_PLAINS -> top.is(CosmosContent.CALLISTAN_DUST.get());
            case BASIN -> top.is(CosmosContent.ICE_REGOLITH.get()) || top.is(CosmosContent.BRIGHT_ICE.get());
        };
    }

    private record Site(Moon moon, String what, double lat, double lon, Region region, double reach) {}
    private static final double LOKI_LAT = 13.0, LOKI_LON = JupiterMoonLandforms.west(308.8), PELE_LAT = -18.7, PELE_LON = JupiterMoonLandforms.west(255.3);
    private static final List<Site> SITES = List.of(
            new Site(IO, "Io's sulphur plains", 5, JupiterMoonLandforms.west(20), Region.SULPHUR_PLAINS, 2.0),
            new Site(IO, "the lava lake of Loki Patera", LOKI_LAT + 1.6, LOKI_LON, Region.LAVA_LAKE, 1.5),
            new Site(IO, "the lava lake of Pele", PELE_LAT, PELE_LON, Region.LAVA_LAKE, 1.0),
            new Site(IO, "Pele's red ring", PELE_LAT + 17.0, PELE_LON, Region.RED_SULPHUR, 3.0),
            new Site(IO, "Boosaule Montes", -5.2, JupiterMoonLandforms.west(87.4), Region.MOUNTAINS, 1.5),
            new Site(EUROPA, "Europa's bright plains", 10, JupiterMoonLandforms.west(60), Region.ICE_PLAINS, 3.0),
            new Site(EUROPA, "Thera Macula's broken ice", -46.7, JupiterMoonLandforms.west(181.2), Region.CHAOS, 1.5),
            new Site(GANYMEDE, "Galileo Regio's dark lands", 35.6, JupiterMoonLandforms.west(137.6), Region.DARK_TERRAIN, 3.0),
            new Site(GANYMEDE, "a pale band by Uruk Sulcus", 0, JupiterMoonLandforms.west(163), Region.GROOVED_TERRAIN, 3.0),
            new Site(GANYMEDE, "Ganymede's northern frost", 72, JupiterMoonLandforms.west(100), Region.POLAR_FROST, 3.0),
            new Site(CALLISTO, "Callisto's dark plains", 0, JupiterMoonLandforms.west(200), Region.DARK_PLAINS, 2.0),
            new Site(CALLISTO, "the bright middle of Valhalla", 14.7, JupiterMoonLandforms.west(56.0), Region.BASIN, 2.0));

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 2400)
    public static void jupiter_moon_ground_follows_the_painted_landforms(GameTestHelper helper) {
        for (Moon moon : JupiterMoonLandforms.MOONS) {
            CelestialBody body = JupiterMoonGeography.body(moon);
            helper.assertTrue(JupiterMoonGeography.moon(body) == moon, moon.name + "'s landforms must be its own");
            for (double[] place : new double[][] {{10, -80}, {-14.1, -112.1}, {0, 122}, {20, -90}, {0, 90}, {65, 30}, {-40, 170}}) {
                Vec3 at = IcyMoonsGameTests.surfaceAt(body, place[0], place[1]);
                double[] d = JupiterMoonLandforms.direction(place[0], place[1]);
                Vec3 back = body.bodyDirectionAt(at.x, at.z);
                helper.assertTrue(back.dot(new Vec3(d[0], d[1], d[2])) > 1 - 1.0E-9, "A place on " + moon.name + "'s map must be that place on its ground: "
                        + place[0] + ", " + place[1] + " came back as " + back);
            }
            Vec3 under = IcyMoonsGameTests.surfaceAt(body, 0, 0);
            for (double time : new double[] {0, 1_234_567, 3_333_333}) {
                Vec3 toJupiter = CelestialBodies.JUPITER.center(time).subtract(body.spacePosition(new Vec3(under.x, JupiterMoonLandforms.DATUM, under.z), time)).normalize();
                double up = body.frameAt(under.x, under.z, time).up().dot(toJupiter);
                helper.assertTrue(up > Math.cos(Math.toRadians(6)), "Jupiter must stand overhead at longitude 0 on " + moon.name + ": " + Math.toDegrees(Math.acos(Math.clamp(up, -1, 1))) + " degrees off");
            }
        }

        for (double[] lake : new double[][] {{LOKI_LAT, LOKI_LON, 3.1}, {PELE_LAT, PELE_LON, 1.5}}) {
            String name = lake[0] == LOKI_LAT ? "Loki Patera" : "Pele";
            BlockPos at = find(IO, lake[0] + (lake[0] == LOKI_LAT ? 1.6 : 0), lake[1], Region.LAVA_LAKE, 1.5);
            helper.assertTrue(at != null, name + " must hold a lava lake");
            var c = JupiterMoonGeography.at(IO, at.getX(), at.getZ());
            var plains = column(IO, lake[0] + lake[2] * 2.2, lake[1]);
            System.out.println("COSMOS_PROBE: " + name + "'s lake " + c + "; the plains beyond it " + plains);
            helper.assertTrue(!Double.isNaN(c.lava()) && c.lava() - c.height() >= 2.5 && c.lava() - c.height() <= 3.5, name + "'s lava must lie some three blocks deep: " + c);
            helper.assertTrue(plains.height() > c.lava() + 6, name + "'s lake must be sunk under the plains round it: " + c + " against " + plains);
        }
        var island = column(IO, LOKI_LAT, LOKI_LON);
        helper.assertTrue(Double.isNaN(island.lava()) && island.region() != Region.LAVA_LAKE, "Loki Patera's island must stand out of its lake: " + island);
        JupiterMoonGeography.Column boosaule = column(IO, -5.2, JupiterMoonLandforms.west(87.4)), beside = column(IO, -5.2, JupiterMoonLandforms.west(82.4));
        System.out.println("COSMOS_PROBE: Boosaule Montes " + boosaule + ", 5 degrees east of it " + beside);
        helper.assertTrue(boosaule.region() == Region.MOUNTAINS && boosaule.height() > beside.height() + 60, "Boosaule Montes must stand at least 60 blocks over the plains: " + boosaule + " against " + beside);

        BlockPos plainsAt = find(EUROPA, 10, JupiterMoonLandforms.west(60), Region.ICE_PLAINS, 3), theraAt = find(EUROPA, -46.7, JupiterMoonLandforms.west(181.2), Region.CHAOS, 1.5);
        helper.assertTrue(plainsAt != null && theraAt != null, "Europa must have bright plains and broken ice where its map has them: " + plainsAt + ", " + theraAt);
        JupiterMoonGeography.Column plains = JupiterMoonGeography.at(EUROPA, plainsAt.getX(), plainsAt.getZ()), thera = JupiterMoonGeography.at(EUROPA, theraAt.getX(), theraAt.getZ());
        double shell = plains.height() - plains.iceBottom(), thin = thera.height() - thera.iceBottom(), ocean = plains.iceBottom() - plains.seafloor();
        System.out.println(String.format(Locale.ROOT, "COSMOS_PROBE: Europa's plains %s: ice %.1f thick over %.1f of ocean; Thera Macula %s: ice %.1f thick", plains, shell, ocean, thera, thin));
        helper.assertTrue(shell > 80 && shell < 135, "Europa's ice shell must be some 100 blocks thick over its plains: " + shell);
        helper.assertTrue(thin < shell - 5, "Europa's ice must be thinner under its broken ice: " + thin + " against " + shell);
        helper.assertTrue(ocean > 200 && plains.iceBottom() <= JupiterMoonLandforms.OCEAN_TOP && thera.iceBottom() <= JupiterMoonLandforms.OCEAN_TOP,
                "Europa's ocean must be at least 200 blocks deep, its top no higher than its sea level: " + ocean);
        double[] crest = crackCrest();
        helper.assertTrue(crest != null && crest[1] - crest[2] >= 2.5, "Europa's cracks must stand as ridges: " + (crest == null ? "no crack crossed" : crest[1] + " against " + crest[2] + " beside it"));

        BlockPos osiris = find(GANYMEDE, -38.0 + 1.9, JupiterMoonLandforms.west(166.4), Region.GANYMEDE_FRESH_ICE, 1.0);
        BlockPos burr = find(CALLISTO, 42.5 + 1.4, JupiterMoonLandforms.west(135.5), Region.CALLISTO_FRESH_ICE, 1.0);
        helper.assertTrue(osiris != null, "The rim of Ganymede's young crater Osiris must be clean ice");
        helper.assertTrue(burr != null, "The rim of Callisto's young crater Burr must be clean ice");
        for (Site site : SITES) helper.assertTrue(find(site.moon(), site.lat(), site.lon(), site.region(), site.reach()) != null,
                "No " + site.region() + " within " + site.reach() + " degrees of " + site.what() + ": there " + column(site.moon(), site.lat(), site.lon()));

        for (Object[] bowl : new Object[][] {{GANYMEDE, -56.5, -6.5}, {CALLISTO, 72.0, 144.5}}) {
            Moon moon = (Moon) bowl[0];
            var deepest = column(moon, (double) bowl[1], (double) bowl[2]);
            System.out.println("COSMOS_PROBE: " + moon.name + "'s deepest painted bowl at " + bowl[1] + " north, " + bowl[2] + " east: " + deepest);
            helper.assertTrue(deepest.height() > JupiterMoonLandforms.DATUM - JupiterMoonLandforms.DEEPEST - 25,
                    moon.name + "'s deepest bowl must be levelled well inside its world: its floor at Y " + deepest.height());
        }

        for (Moon moon : JupiterMoonLandforms.MOONS) {
            var seen = EnumSet.noneOf(Region.class);
            double lowest = 1.0E9, highest = -1.0E9;
            for (double lat = -87; lat <= 87; lat += 3) for (double lon = -180; lon < 180; lon += 3) {
                Vec3 at = IcyMoonsGameTests.surfaceAt(JupiterMoonGeography.body(moon), lat, lon);
                if (Math.abs(at.x) > 29_000_000 || Math.abs(at.z) > 29_000_000) continue;
                var c = JupiterMoonGeography.at(moon, at.x, at.z);
                seen.add(c.region());
                lowest = Math.min(lowest, c.height());
                highest = Math.max(highest, c.height());
            }
            int exit = JupiterMoonGeography.body(moon).exitAltitude();
            double floor = moon == EUROPA ? JupiterMoonLandforms.OCEAN_TOP + 30 : moon == IO ? -40 : -48;
            System.out.println("COSMOS_PROBE: " + moon.name + "'s ground from Y " + lowest + " to " + highest + " (every 3 degrees), its regions " + seen + "; exit height " + exit);
            helper.assertTrue(lowest > floor + 1 && highest < 299 && highest + 40 < exit, moon.name + "'s ground must stay inside its world, well under its edge of space: " + lowest + " to " + highest);
            var wanted = moon == IO ? EnumSet.of(Region.SULPHUR_PLAINS, Region.RED_SULPHUR, Region.SULPHUR_FROST, Region.LAVA_FLOWS, Region.MOUNTAINS)
                    : moon == EUROPA ? EnumSet.of(Region.ICE_PLAINS, Region.LINEAE, Region.CHAOS)
                    : moon == GANYMEDE ? EnumSet.of(Region.DARK_TERRAIN, Region.GROOVED_TERRAIN, Region.POLAR_FROST)
                    : EnumSet.of(Region.DARK_PLAINS, Region.CALLISTO_FRESH_ICE, Region.BASIN);
            helper.assertTrue(seen.containsAll(wanted), "Each of " + moon.name + "'s regions must turn up: " + seen + ", wanted " + wanted);
        }
        helper.succeed();
    }

    private static double[] crackCrest() {
        double lon = JupiterMoonLandforms.west(200), perBlock = 0.45 / EUROPA.unit;
        for (double lat = -30; lat < 30; lat += perBlock) {
            var field = ground(EUROPA, lat, lon);
            var paint = field.paint();
            if (paint.lineKind != JupiterMoonLandforms.CRACK || paint.lineWhole < 0.8 || Math.abs(paint.line) > perBlock) continue;
            double top = -1.0E9, sideA = 0, sideB = 0;
            for (int k = -6; k <= 6; k++) top = Math.max(top, ground(EUROPA, lat + k * perBlock, lon).height());
            for (int k = 15; k <= 20; k++) { sideA += ground(EUROPA, lat + k * perBlock, lon).height() / 6; sideB += ground(EUROPA, lat - k * perBlock, lon).height() / 6; }
            return new double[] {lat, top, Math.max(sideA, sideB)};
        }
        return null;
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 2400)
    public static void jupiter_moon_worlds_generate_the_mapped_ground(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        for (Site site : SITES) {
            CelestialBody body = JupiterMoonGeography.body(site.moon());
            ServerLevel level = server.getLevel(body.surfaceDimension());
            helper.assertTrue(level != null, "The world of " + site.moon().name + " must exist");
            helper.assertTrue(!level.dimensionType().ultraWarm() && level.dimensionType().hasSkyLight(), site.moon().name + "'s world must be wired as the Moon's is");
            BlockPos pos = find(site.moon(), site.lat(), site.lon(), site.region(), site.reach());
            helper.assertTrue(pos != null, "No " + site.region() + " within " + site.reach() + " degrees of " + site.what());
            String wrong = generated(level, site.moon(), pos.getX(), pos.getZ(), site.what());
            helper.assertTrue(wrong == null, String.valueOf(wrong));
        }
        helper.succeed();
    }
    private static String generated(ServerLevel level, Moon moon, int x, int z, String what) {
        level.getChunk(new BlockPos(x, 0, z));
        var column = JupiterMoonGeography.at(moon, x, z);
        int ground = level.getHeight(Heightmap.Types.OCEAN_FLOOR, x, z);
        BlockState top = level.getBlockState(new BlockPos(x, ground - 1, z)), under = level.getBlockState(new BlockPos(x, ground - 6, z));
        System.out.println("COSMOS_PROBE: " + what + " at " + x + ", " + z + ": ground " + ground + ", mapped " + column + ", on top " + top.getBlock() + ", six down " + under.getBlock());
        if (Math.abs(ground - column.height()) > 1) return what + ": the ground must stand where its map has it: generated Y " + ground + ", mapped " + column.height();
        if (!rightTop(column.region(), top)) return what + ": wrong top block for " + column.region() + ": " + top;
        if (!level.getBlockState(new BlockPos(x, level.getMinBuildHeight(), z)).is(Blocks.BEDROCK)) return what + ": the world's floor must be bedrock";
        if (column.region() == Region.LAVA_LAKE) {
            int lavaTop = (int) Math.floor(column.lava());
            for (int y = ground; y < lavaTop; y++)
                if (!level.getFluidState(new BlockPos(x, y, z)).is(FluidTags.LAVA)) return what + ": lava must fill the lake from its floor to its top: none at Y " + y;
            if (!level.getBlockState(new BlockPos(x, lavaTop, z)).isAir()) return what + ": over the lava there must be nothing: " + level.getBlockState(new BlockPos(x, lavaTop, z));
        } else if (!level.getFluidState(new BlockPos(x, ground, z)).isEmpty()) return what + ": there must be nothing liquid on the ground: " + level.getFluidState(new BlockPos(x, ground, z));
        if (moon == EUROPA) {
            int bottom = (int) Math.ceil(column.iceBottom()), floor = (int) Math.floor(column.seafloor());
            BlockState ice = level.getBlockState(new BlockPos(x, bottom + 2, z));
            boolean water = level.getFluidState(new BlockPos(x, bottom - 3, z)).is(FluidTags.WATER)
                    && level.getFluidState(new BlockPos(x, (bottom + floor) / 2, z)).is(FluidTags.WATER)
                    && level.getFluidState(new BlockPos(x, floor + 3, z)).is(FluidTags.WATER);
            BlockState rock = level.getBlockState(new BlockPos(x, floor - 3, z));
            System.out.println("COSMOS_PROBE: under " + what + ": ice to Y " + bottom + " (" + ice.getBlock() + "), water down to Y " + floor + ": " + water + ", then " + rock.getBlock());
            if (!ice.is(CosmosContent.HARD_ICE.get())) return what + ": the ice shell must be hard ice down to its underside: " + ice;
            if (!water) return what + ": under the ice there must be water, all the way down to the ocean's floor";
            if (!rock.is(CosmosContent.SEAFLOOR_ROCK.get())) return what + ": the ocean's floor must be its rock: " + rock;
        }
        BlockPos over = new BlockPos(x, ground, z);
        if (level.getBiome(over).value().shouldSnow(level, over)) return what + ": no snow may settle on an airless moon";
        return null;
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void slope_blocks_stay_near_the_top(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        SurfaceRules.RuleSource old = SurfaceRules.RuleSource.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(
                "{\"type\": \"minecraft:sequence\", \"sequence\": [{\"type\": \"minecraft:condition\", \"if_true\": {\"type\": \"minecraft:steep\"},"
                        + " \"then_run\": {\"type\": \"minecraft:block\", \"result_state\": {\"Name\": \"beyondthecosmos:bright_ice\"}}}]}")).result().orElseThrow();
        String found = slopeDownTheColumn(SurfaceRules.RuleSource.CODEC.encodeStart(JsonOps.INSTANCE, old).result().orElseThrow(), false, "beyondthecosmos:hard_ice");
        helper.assertTrue(found != null, "The check must find a slope's block laid down the whole column, as Europa's chaos had it");
        List<String> wrong = new ArrayList<>();
        int slopes = 0;
        for (CelestialBody body : CelestialBodies.MOON_WORLDS) {
            ServerLevel level = server.getLevel(body.surfaceDimension());
            helper.assertTrue(level != null, "The world of " + body.id() + " must exist");
            helper.assertTrue(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator, body.id() + "'s world must be made by its noise settings");
            var settings = ((NoiseBasedChunkGenerator) level.getChunkSource().getGenerator()).generatorSettings().value();
            JsonElement rule = SurfaceRules.RuleSource.CODEC.encodeStart(JsonOps.INSTANCE, settings.surfaceRule()).result().orElseThrow();
            String deep = BuiltInRegistries.BLOCK.getKey(settings.defaultBlock().getBlock()).toString();
            int here = count(rule, "minecraft:steep");
            slopes += here;
            String w = slopeDownTheColumn(rule, false, deep);
            System.out.println("COSMOS_TEST: " + body.id() + "'s surface rule (deep block " + deep + ", " + here + " slope rules): "
                    + (w == null ? "every slope's own block near the top" : w));
            if (w != null) wrong.add(body.id() + ": " + w);
        }
        helper.assertTrue(slopes > 0, "The moon worlds' surface rules must have been read: no slope rule in any of them");
        helper.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
        helper.succeed();
    }
    static String slopeDownTheColumn(JsonElement rule, boolean nearTop, String deep) {
        if (rule.isJsonArray()) {
            for (JsonElement each : rule.getAsJsonArray()) {
                String w = slopeDownTheColumn(each, nearTop, deep);
                if (w != null) return w;
            }
            return null;
        }
        if (!rule.isJsonObject()) return null;
        JsonObject o = rule.getAsJsonObject();
        String type = o.has("type") ? o.get("type").getAsString() : "";
        if (type.equals("minecraft:condition")) {
            String test = o.getAsJsonObject("if_true").get("type").getAsString();
            if (test.equals("minecraft:steep") && !nearTop)
                for (String block : laid(o.get("then_run"), new LinkedHashSet<>()))
                    if (!block.equals(deep)) return "a steep slope lays " + block + " down the whole column";
            return slopeDownTheColumn(o.get("then_run"), nearTop || test.equals("minecraft:stone_depth"), deep);
        }
        return type.equals("minecraft:sequence") ? slopeDownTheColumn(o.get("sequence"), nearTop, deep) : null;
    }
    private static Set<String> laid(JsonElement rule, Set<String> into) {
        if (rule.isJsonArray()) rule.getAsJsonArray().forEach(each -> laid(each, into));
        else if (rule.isJsonObject()) {
            JsonObject o = rule.getAsJsonObject();
            if (o.has("result_state")) into.add(o.getAsJsonObject("result_state").get("Name").getAsString());
            o.entrySet().forEach(entry -> laid(entry.getValue(), into));
        }
        return into;
    }
    private static int count(JsonElement rule, String type) {
        int n = 0;
        if (rule.isJsonArray()) for (JsonElement each : rule.getAsJsonArray()) n += count(each, type);
        else if (rule.isJsonObject())
            for (var entry : rule.getAsJsonObject().entrySet()) {
                if (entry.getKey().equals("type") && entry.getValue().isJsonPrimitive() && entry.getValue().getAsString().equals(type)) n++;
                else n += count(entry.getValue(), type);
            }
        return n;
    }

    private static final List<Entity> MADE = new ArrayList<>();
    private static final List<ServerLevel> FORCED = new ArrayList<>();
    private static final int FALL_X = 696, FALL_Z = -300, FALL_TICKS = 40;
    private static final double PUSH = 0.05;

    @AfterBatch(batch = BATCH)
    public static void clearUp(ServerLevel level) {
        MADE.forEach(Entity::discard);
        MADE.clear();
        for (ServerLevel forced : FORCED) forced.setChunkForced(FALL_X >> 4, FALL_Z >> 4, false);
        FORCED.clear();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 1200)
    public static void a_fall_on_a_jupiter_moon_is_never_slowed(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        List<CelestialBody> moons = CelestialBodies.JUPITER_MOON_WORLDS;
        int count = moons.size();
        double[] real = {0.1831, 0.1340, 0.1456, 0.1259};
        ServerLevel[] levels = new ServerLevel[count];
        LivingEntity[] still = new LivingEntity[count], pushed = new LivingEntity[count], resting = new LivingEntity[count];
        BlockPos spot = new BlockPos(FALL_X, 0, FALL_Z);
        helper.startSequence()
                .thenExecute(() -> {
                    for (int i = 0; i < count; i++) {
                        levels[i] = server.getLevel(moons.get(i).surfaceDimension());
                        helper.assertTrue(levels[i] != null, "The world of " + moons.get(i).id() + " must exist");
                        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) levels[i].getChunk((FALL_X >> 4) + dx, (FALL_Z >> 4) + dz);
                        levels[i].setChunkForced(FALL_X >> 4, FALL_Z >> 4, true);
                        FORCED.add(levels[i]);
                    }
                })
                .thenWaitUntil(() -> {
                    for (int i = 0; i < count; i++) helper.assertTrue(levels[i].isPositionEntityTicking(spot), "The spot on " + moons.get(i).id() + " must be loaded and ticking");
                })
                .thenExecute(() -> {
                    for (int i = 0; i < count; i++) {
                        CelestialBody moon = moons.get(i);
                        int ground = levels[i].getHeight(Heightmap.Types.MOTION_BLOCKING, FALL_X, FALL_Z);
                        still[i] = stand(levels[i], FALL_X + 0.5, ground + 100, FALL_Z + 0.5);
                        pushed[i] = stand(levels[i], FALL_X + 6.5, ground + 100, FALL_Z + 0.5);
                        pushed[i].setDeltaMovement(0, -PUSH, 0);
                        resting[i] = stand(levels[i], FALL_X + 3.5, levels[i].getHeight(Heightmap.Types.MOTION_BLOCKING, FALL_X + 3, FALL_Z), FALL_Z + 0.5);
                        double factor = SpaceEnvironment.gravityFactor(moon.surfaceDimension()), base = still[i].getAttributeBaseValue(Attributes.GRAVITY);
                        helper.assertTrue(Math.abs(factor - real[i]) < 1.0E-9 && factor == CelestialBodies.moonGravity(moon), moon.id() + " must pull " + real[i] + " of Earth's pull: " + factor);
                        SpaceEnvironment.update(still[i]);
                        helper.assertTrue(Math.abs(still[i].getAttributeValue(Attributes.GRAVITY) - base * factor) < 1.0E-8,
                                "A creature on " + moon.id() + " must have its pull: " + still[i].getAttributeValue(Attributes.GRAVITY) + " against " + base * factor);
                        var fall = new LivingFallEvent(still[i], 100, 1);
                        NeoForge.EVENT_BUS.post(fall);
                        helper.assertTrue(!fall.isCanceled() && Math.abs(fall.getDamageMultiplier() - factor) < 1.0E-6, "A fall on " + moon.id() + " must hurt by its pull: " + fall.getDamageMultiplier());
                    }
                })
                .thenWaitUntil(() -> {
                    for (int i = 0; i < count; i++) helper.assertTrue(still[i].tickCount >= FALL_TICKS && pushed[i].tickCount >= FALL_TICKS,
                            "The creatures on " + moons.get(i).id() + " must be ticked " + FALL_TICKS + " times: the one let go at rest "
                                    + still[i].tickCount + ", the one pushed " + pushed[i].tickCount);
                })
                .thenExecute(() -> {
                    List<String> wrong = new ArrayList<>();
                    for (int i = 0; i < count; i++) {
                        String id = moons.get(i).id();
                        double pull = 0.08 * SpaceEnvironment.gravityFactor(moons.get(i).surfaceDimension());
                        int ticks = still[i].tickCount, pushedTicks = pushed[i].tickCount;
                        double fall = -still[i].getDeltaMovement().y, free = ticks * pull, pushedFall = -pushed[i].getDeltaMovement().y, pushedFree = PUSH + pushedTicks * pull;
                        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a fall on %s (%.5f blocks a tick each tick): let go at rest, after %d ticks %.4f down (free fall %.4f); let go at %.2f, after %d ticks %.4f (free %.4f); stood on the ground: %s",
                                id, pull, ticks, fall, free, PUSH, pushedTicks, pushedFall, pushedFree, resting[i].onGround()));
                        if (!(Math.abs(pushedFall / pushedFree - 1) < 0.05)) wrong.add("Falling on " + id + ", a creature must gain its pull every tick and lose nothing to air: " + pushedFall + " against " + pushedFree);
                        if (!(Math.abs(fall / free - 1) < 0.05)) wrong.add("Let go at rest on " + id + ", a creature must fall freely: " + fall + " against " + free);
                        if (!resting[i].onGround()) wrong.add("Stood on the ground of " + id + ", a creature must be on the ground to Minecraft");
                    }
                    clearUp(helper.getLevel());
                    helper.assertTrue(wrong.isEmpty(), String.join("; ", wrong));
                })
                .thenSucceed();
    }
    private static LivingEntity stand(ServerLevel level, double x, double y, double z) {
        LivingEntity stand = EntityType.ARMOR_STAND.create(level);
        stand.moveTo(x, y, z, 0, 0);
        level.addFreshEntity(stand);
        MADE.add(stand);
        return stand;
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void jupiters_moons_are_worlds_to_land_in(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        List<CelestialBody> all = CelestialBodies.ALL;
        helper.assertTrue(all.size() >= 14 && all.subList(0, 10).equals(List.of(CelestialBodies.EARTH, CelestialBodies.MOON, CelestialBodies.MARS, CelestialBodies.VENUS,
                        CelestialBodies.MERCURY, CelestialBodies.JUPITER, CelestialBodies.SATURN, CelestialBodies.RHEA, CelestialBodies.DIONE, CelestialBodies.IAPETUS)),
                "The worlds before Jupiter's moons must keep their places in the list: " + all.stream().map(CelestialBody::id).toList());
        helper.assertTrue(CelestialBodies.JUPITER_MOON_WORLDS.equals(List.of(CelestialBodies.IO, CelestialBodies.EUROPA, CelestialBodies.GANYMEDE, CelestialBodies.CALLISTO)),
                "Jupiter's moons with worlds are Io, Europa, Ganymede and Callisto");
        for (CelestialBody moon : CelestialBodies.JUPITER_MOON_WORLDS) {
            var dimension = moon.surfaceDimension();
            String id = moon.id();
            helper.assertTrue(dimension.location().equals(CelestialBodies.id(id)), id + "'s world must be beyondthecosmos:" + id + ": " + dimension.location());
            helper.assertTrue(CelestialBodies.forSurface(dimension).orElse(null) == moon, id + " must be found by its dimension");
            helper.assertTrue(all.indexOf(moon) > all.indexOf(CelestialBodies.IAPETUS), id + " must stand among the worlds to cross into, after Saturn's icy moons");
            helper.assertTrue(!CelestialBodies.NO_WORLD_YET.contains(moon) && !CelestialBodies.noWorldYet(moon), id + " must no longer be among the worlds with no world of their own");
            helper.assertTrue(CelestialBodies.isCosmos(dimension), id + "'s world must be airless, under space's sky");
            helper.assertTrue(CelestialBodies.jupiterMoonWorld(moon) && CelestialBodies.jupiterMoonOf(dimension) == moon && CelestialBodies.airlessMoonOf(dimension) == moon,
                    id + " must be known as a moon of Jupiter's with a world");
            helper.assertTrue(CelestialBodies.icyMoonOf(dimension) == null, id + " must not be taken for one of Saturn's icy moons");
            helper.assertTrue(CelestialBodies.VISIBLE.contains(moon) && CelestialBodies.jupiterMoon(moon) && CelestialBodies.parent(moon) == CelestialBodies.JUPITER,
                    id + " must still stand in space as a moon of Jupiter's");
            helper.assertTrue(moon.exitAltitude() == CelestialBodies.MOON.exitAltitude(), id + "'s edge of space must stand as high as the Moon's: " + moon.exitAltitude());
            helper.assertTrue(server.getLevel(dimension) != null, id + "'s dimension must be there");
        }
        var titan = CelestialBodies.TITAN;
        helper.assertTrue(!CelestialBodies.noWorldYet(titan) && all.indexOf(titan) > all.indexOf(CelestialBodies.CALLISTO)
                && CelestialBodies.jupiterMoonOf(CelestialBodies.TITAN_DIMENSION) == null && CelestialBodies.airlessMoonOf(CelestialBodies.TITAN_DIMENSION) == null,
                "Titan's world must come after Jupiter's four, and not be taken for one of theirs (it has air): " + all.stream().map(CelestialBody::id).toList());
        for (CelestialBody world : CelestialBodies.BELT_WORLDS) helper.assertTrue(CelestialBodies.noWorldYet(world) && !all.contains(world), world.id() + " must still have no world of its own");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void up_from_a_jupiter_moon_and_down_again_keeps_place_and_motion(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var space = server.getLevel(CelestialBodies.SPACE);
        double[][] places = {{5, JupiterMoonLandforms.west(20)}, {10, JupiterMoonLandforms.west(60)}, {35.6, JupiterMoonLandforms.west(137.6)}, {0, JupiterMoonLandforms.west(200)}};
        int which = 0;
        for (CelestialBody body : CelestialBodies.JUPITER_MOON_WORLDS) {
            ServerLevel level = server.getLevel(body.surfaceDimension());
            helper.assertTrue(level != null && space != null, "The world of " + body.id() + " and space must exist");
            Vec3 site = IcyMoonsGameTests.surfaceAt(body, places[which][0], places[which][1]);
            which++;
            var slot = SpaceFrame.of(body);
            helper.assertTrue(slot.follows() == body, body.id() + " must have its own slot of space");
            double moment = 2_000_000 + 1_000 * which;
            Vec3 inside = body.spacePosition(new Vec3(site.x, body.exitAltitude() - 20, site.z), moment), outside = body.spacePosition(new Vec3(site.x, body.exitAltitude() + 20, site.z), moment);
            helper.assertTrue(entered(inside, moment) == body, "A place just inside " + body.id() + "'s way in must be taken into its world: " + entered(inside, moment));
            helper.assertTrue(entered(outside, moment) == null, "A place just outside " + body.id() + "'s way in must stay in space: " + entered(outside, moment));
            Entity entity = EntityType.ARMOR_STAND.create(level);
            entity.moveTo(site.x, body.exitAltitude(), site.z, 35, -20);
            entity.setNoGravity(true);
            level.addFreshEntity(entity);
            Entity current = entity;
            try {
                Vec3 motion = new Vec3(0.25, 0.5, -0.125);
                entity.setDeltaMovement(motion);
                current = SpaceTravel.launch(entity, body);
                helper.assertTrue(current != null && current.level().dimension().equals(CelestialBodies.SPACE), "The way up from " + body.id() + " failed");
                long arrived = current.level().getGameTime();
                helper.assertTrue(SpaceFrame.at(current.position()).equals(slot), "Leaving " + body.id() + " must come out in its own slot of space: " + SpaceFrame.at(current.position()).id());
                double over = body.distanceToSurface(SpaceFrame.toTrue(current.position(), arrived), arrived);
                helper.assertTrue(Math.abs(over - body.launchClearance()) < 0.01, "Leaving " + body.id() + " must arrive just above it in space: " + over + " blocks over it, " + body.launchClearance() + " wanted");
                SpaceEnvironment.update((LivingEntity) current);
                helper.assertTrue(((LivingEntity) current).getAttributeValue(Attributes.GRAVITY) == 0, "Space must have no gravity of Minecraft's own beside " + body.id());
                current = SpaceTravel.land(current, body);
                helper.assertTrue(current != null && current.level().dimension().equals(body.surfaceDimension()), "The way down onto " + body.id() + " failed");
                helper.assertTrue(Math.abs(current.getX() - site.x) < 1.0E-6 && Math.abs(current.getZ() - site.z) < 1.0E-6, "Up from " + body.id() + " and down again changed place: "
                        + current.getX() + ", " + current.getZ() + " against " + site.x + ", " + site.z);
                helper.assertTrue(Math.abs(current.getY() - (body.exitAltitude() - 16)) < 1.0E-6, "The way down onto " + body.id() + " must arrive 16 blocks under its edge of space: Y " + current.getY());
                helper.assertTrue(current.getDeltaMovement().distanceTo(motion) < 1.0E-6, "Coming down onto " + body.id() + " must give back the motion it left with: " + current.getDeltaMovement());
                Entity deep = EntityType.ARMOR_STAND.create(space);
                Vec3 middle = slot.toLocal(body.center(space.getGameTime()), space.getGameTime());
                deep.moveTo(middle.x, middle.y, middle.z, 0, 0);
                space.addFreshEntity(deep);
                Entity landed = SpaceTravel.land(deep, body);
                helper.assertTrue(landed != null && landed.level().dimension().equals(body.surfaceDimension()) && landed.getY() >= body.exitAltitude() - 64 && landed.getY() > 320,
                        "A deep entry into " + body.id() + " must come down above its terrain: " + (landed == null ? "none" : "Y " + landed.getY()));
                if (landed != null) landed.discard();
                else deep.discard();
            } finally { if (current != null) current.discard(); }
        }
        helper.succeed();
    }
    private static CelestialBody entered(Vec3 place, double time) {
        for (CelestialBody body : CelestialBodies.ALL)
            if (body.distanceToSurface(place, time) + body.halfSize() <= body.entryHalfSize()) return body;
        return null;
    }

    private JupiterMoonWorldsGameTests() {}
}
