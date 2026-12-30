package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.world.CosmosContent;
import com.beyondthecosmos.world.IcyMoonGeography;
import com.beyondthecosmos.world.IcyMoonLandforms;
import com.beyondthecosmos.world.IcyMoonLandforms.Moon;
import com.beyondthecosmos.world.IcyMoonLandforms.Region;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The worlds of Saturn's icy moons, Rhea, Dione and Iapetus. */
@GameTestHolder(BeyondTheCosmos.MOD_ID)
@PrefixGameTestTemplate(false)
public final class IcyMoonsGameTests {
    private static final String BATCH = "icy_moons";

    public static Vec3 surfaceAt(CelestialBody body, double lat, double lon) {
        double[] d = IcyMoonLandforms.direction(lat, lon);
        double toFace = body.halfSize() / Math.max(Math.abs(d[0]), Math.max(Math.abs(d[1]), Math.abs(d[2])));
        Vec3 space = body.center(0).add(body.toSpaceDirection(new Vec3(d[0], d[1], d[2]).scale(toFace), 0));
        return body.surfacePosition(space, 0, 0, 0);
    }
    static IcyMoonGeography.Column column(Moon moon, double lat, double lon) {
        Vec3 at = surfaceAt(IcyMoonGeography.body(moon), lat, lon);
        return IcyMoonGeography.at(moon, at.x, at.z);
    }
    static IcyMoonLandforms.Field field(Moon moon, double lat, double lon) {
        double[] d = IcyMoonLandforms.direction(lat, lon);
        return IcyMoonLandforms.at(moon, d[0], d[1], d[2]);
    }
    public static boolean icy(BlockState state) {
        return state.is(CosmosContent.ICE_REGOLITH.get()) || state.is(CosmosContent.DUSKY_ICE_REGOLITH.get()) || state.is(CosmosContent.HARD_ICE.get())
                || state.is(CosmosContent.BRIGHT_ICE.get()) || state.is(CosmosContent.CASSINI_DUST.get());
    }
    public static boolean rightTop(Region region, BlockState top) {
        return switch (region) {
            case CRATERED_PLAINS -> top.is(CosmosContent.ICE_REGOLITH.get());
            case DUSKY_PLAINS -> top.is(CosmosContent.DUSKY_ICE_REGOLITH.get());
            case FRESH_ICE -> top.is(CosmosContent.BRIGHT_ICE.get());
            case DARK_GROUND -> top.is(CosmosContent.CASSINI_DUST.get());
            case RIDGE -> top.is(CosmosContent.CASSINI_DUST.get()) || top.is(CosmosContent.HARD_ICE.get());
        };
    }
    public static boolean settled(Moon moon, int x, int z, Region region) {
        int cellX = 4 * Math.floorDiv(x - 2, 4) + 2, cellZ = 4 * Math.floorDiv(z - 2, 4) + 2;
        for (int dx = 0; dx <= 4; dx += 4) for (int dz = 0; dz <= 4; dz += 4)
            if (IcyMoonGeography.at(moon, cellX + dx, cellZ + dz).region() != region) return false;
        return IcyMoonGeography.at(moon, x, z).region() == region;
    }
    public static BlockPos find(Moon moon, double lat, double lon, Region region, double reach) {
        CelestialBody body = IcyMoonGeography.body(moon);
        for (int ring = 0; ring * 0.05 <= reach + 1.0E-9; ring++) {
            double out = ring * 0.05;
            int spokes = ring == 0 ? 1 : 6 * ring;
            for (int k = 0; k < spokes; k++) {
                double bearing = 2 * Math.PI * k / spokes, la = lat + out * Math.sin(bearing);
                Vec3 at = surfaceAt(body, la, lon + out * Math.cos(bearing) / Math.cos(Math.toRadians(la)));
                int x = (int) Math.floor(at.x), z = (int) Math.floor(at.z);
                if (settled(moon, x, z, region)) return new BlockPos(x, 0, z);
            }
        }
        return null;
    }

    private record Site(Moon moon, String what, double lat, double lon, Region region, double reach) {}
    private static final List<Site> SITES = List.of(
            new Site(IcyMoonLandforms.RHEA, "Rhea's cratered plains", 10, IcyMoonLandforms.west(80), Region.CRATERED_PLAINS, 0.5),
            new Site(IcyMoonLandforms.RHEA, "the rim of Inktomi", -14.1 + 1.8, IcyMoonLandforms.west(112.1), Region.FRESH_ICE, 1.0),
            new Site(IcyMoonLandforms.DIONE, "Dione's leading plains", 0, IcyMoonLandforms.west(90), Region.CRATERED_PLAINS, 0.5),
            new Site(IcyMoonLandforms.DIONE, "Dione's dusky trailing side", 0, IcyMoonLandforms.west(270), Region.DUSKY_PLAINS, 0.5),
            new Site(IcyMoonLandforms.DIONE, "an ice cliff of Padua Chasmata", 0, IcyMoonLandforms.west(238), Region.FRESH_ICE, 1.5),
            new Site(IcyMoonLandforms.IAPETUS, "Iapetus's dark leading side", 20, IcyMoonLandforms.west(90), Region.DARK_GROUND, 0.5),
            new Site(IcyMoonLandforms.IAPETUS, "Iapetus's bright trailing side", 0, IcyMoonLandforms.west(270), Region.CRATERED_PLAINS, 0.5));
    private static final double RIDGE_LON = IcyMoonLandforms.west(88);
    private static double ridgeCrest() {
        double best = 0, highest = -1.0E9;
        for (double lat = -1.5; lat <= 1.5001; lat += 0.05) {
            double height = column(IcyMoonLandforms.IAPETUS, lat, RIDGE_LON).height();
            if (height > highest) { highest = height; best = lat; }
        }
        return best;
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void icy_moon_ground_follows_the_painted_landforms(GameTestHelper helper) {
        Moon rhea = IcyMoonLandforms.RHEA, dione = IcyMoonLandforms.DIONE, iapetus = IcyMoonLandforms.IAPETUS;
        var exact = field(rhea, -23.5, 141.25);
        helper.assertTrue(Math.abs(exact.lat() + 23.5) < 1e-9 && Math.abs(exact.lon() - 141.25) < 1e-9, "The landform field must map latitude and longitude back exactly");
        for (Moon moon : List.of(rhea, dione, iapetus)) {
            CelestialBody body = IcyMoonGeography.body(moon);
            for (double[] place : new double[][] {{10, -80}, {-14.1, -112.1}, {0, 122}, {20, -90}, {0, 90}, {65, 30}, {-40, 170}}) {
                Vec3 at = surfaceAt(body, place[0], place[1]);
                double[] d = IcyMoonLandforms.direction(place[0], place[1]);
                Vec3 back = body.bodyDirectionAt(at.x, at.z);
                helper.assertTrue(back.dot(new Vec3(d[0], d[1], d[2])) > 1 - 1.0E-9, "A place on " + moon.name + "'s map must be that place on its ground: "
                        + place[0] + ", " + place[1] + " came back as " + back);
            }
            Vec3 under = surfaceAt(body, 0, 0);
            for (double time : new double[] {0, 1_234_567, 3_333_333}) {
                Vec3 toSaturn = CelestialBodies.SATURN.center(time).subtract(body.spacePosition(new Vec3(under.x, IcyMoonLandforms.DATUM, under.z), time)).normalize();
                double up = body.frameAt(under.x, under.z, time).up().dot(toSaturn);
                helper.assertTrue(up > Math.cos(Math.toRadians(6)), "Saturn must stand overhead at longitude 0 on " + moon.name + ": " + Math.toDegrees(Math.acos(Math.clamp(up, -1, 1))) + " degrees off");
            }
        }

        var plains = column(rhea, 10, IcyMoonLandforms.west(80));
        double inktomiFloor = field(rhea, -14.1, IcyMoonLandforms.west(112.1)).height(), inktomiRim = field(rhea, -14.1 + 1.8, IcyMoonLandforms.west(112.1)).height();
        int fresh = 0;
        for (double bearing = 0; bearing < 360; bearing += 15) {
            double lat = -14.1 + 1.8 * Math.sin(Math.toRadians(bearing)), lon = IcyMoonLandforms.west(112.1) + 1.8 * Math.cos(Math.toRadians(bearing)) / Math.cos(Math.toRadians(lat));
            if (column(rhea, lat, lon).region() == Region.FRESH_ICE) fresh++;
        }
        System.out.println("COSMOS_PROBE: Rhea's plains " + plains + "; Inktomi's floor " + inktomiFloor + ", its rim " + inktomiRim + ", clean ice at " + fresh + " of 24 places round it");
        helper.assertTrue(plains.region() == Region.CRATERED_PLAINS, "Rhea's leading side must be bright cratered plains: " + plains);
        helper.assertTrue(inktomiRim > inktomiFloor + 25, "Inktomi must be deep inside its rim: floor " + inktomiFloor + ", rim " + inktomiRim);
        helper.assertTrue(fresh >= 20, "Inktomi's rim must be clean ice all round: " + fresh + " of 24 places");

        var leading = column(dione, 0, IcyMoonLandforms.west(90));
        var trailing = column(dione, 0, IcyMoonLandforms.west(270));
        double step = 0, stepAt = 0;
        Region stepRegion = null;
        for (double west = 237; west < 239.5; west += 0.02) {
            var low = field(dione, 0, IcyMoonLandforms.west(west));
            var high = field(dione, 0, IcyMoonLandforms.west(west + 0.02));
            if (Math.abs(high.height() - low.height()) > step) { step = Math.abs(high.height() - low.height()); stepAt = west; stepRegion = low.region(); }
        }
        System.out.println("COSMOS_PROBE: Dione's leading side " + leading + ", its trailing side " + trailing + "; Padua Chasmata's face " + step + " blocks at " + stepAt + " degrees west, " + stepRegion);
        helper.assertTrue(leading.region() == Region.CRATERED_PLAINS && trailing.region() == Region.DUSKY_PLAINS,
                "Dione's leading side must be cratered plains and its trailing side dusky: " + leading + ", " + trailing);
        helper.assertTrue(step > 25 && stepRegion == Region.FRESH_ICE, "Padua Chasmata must stand as a sheer face of clean ice at the equator: " + step + " blocks, " + stepRegion);

        var dark = column(iapetus, 20, IcyMoonLandforms.west(90));
        var bright = column(iapetus, 0, IcyMoonLandforms.west(270));
        double crest = ridgeCrest();
        var ridge = column(iapetus, crest, RIDGE_LON);
        var north = column(iapetus, crest + 3, RIDGE_LON);
        System.out.println("COSMOS_PROBE: Iapetus's dark side " + dark + ", its bright side " + bright + "; its ridge at " + crest + " degrees north " + ridge + ", 3 degrees north of it " + north
                + "; on the equator itself " + column(iapetus, 0, RIDGE_LON) + ", 3 degrees north of that " + column(iapetus, 3, RIDGE_LON));
        helper.assertTrue(dark.region() == Region.DARK_GROUND && field(iapetus, 20, IcyMoonLandforms.west(90)).ice() < 0.5, "Iapetus's leading side must be dark ground: " + dark);
        helper.assertTrue(bright.region() == Region.CRATERED_PLAINS, "Iapetus's trailing side must be bright cratered plains: " + bright);
        for (double lat : new double[] {75, -75}) for (double lon = -180; lon < 180; lon += 30) {
            Region region = column(iapetus, lat, lon).region();
            helper.assertTrue(region != Region.DARK_GROUND && region != Region.RIDGE, "Iapetus's poles must be bright ice: " + region + " at " + lat + ", " + lon);
        }
        helper.assertTrue(ridge.region() == Region.RIDGE && ridge.height() > north.height() + 40,
                "Iapetus's ridge must stand at least 40 blocks over the ground 3 degrees north of it: " + ridge + " against " + north);
        helper.assertTrue(field(iapetus, 0, RIDGE_LON).height() > field(iapetus, 3, RIDGE_LON).height() + 40,
                "On the equator at 88 degrees west Iapetus's ridge must stand at least 40 blocks over the ground 3 degrees north: "
                        + field(iapetus, 0, RIDGE_LON).height() + " against " + field(iapetus, 3, RIDGE_LON).height());

        for (Moon moon : List.of(rhea, dione, iapetus)) {
            var seen = EnumSet.noneOf(Region.class);
            double lowest = 1.0E9, highest = -1.0E9;
            for (double lat = -87; lat <= 87; lat += 3) for (double lon = -180; lon < 180; lon += 3) {
                Vec3 at = surfaceAt(IcyMoonGeography.body(moon), lat, lon);
                if (Math.abs(at.x) > 29_000_000 || Math.abs(at.z) > 29_000_000) continue;
                var c = IcyMoonGeography.at(moon, at.x, at.z);
                seen.add(c.region());
                lowest = Math.min(lowest, c.height());
                highest = Math.max(highest, c.height());
            }
            int exit = IcyMoonGeography.body(moon).exitAltitude();
            System.out.println("COSMOS_PROBE: " + moon.name + "'s ground from Y " + lowest + " to " + highest + " (every 3 degrees), its regions " + seen + "; exit height " + exit);
            helper.assertTrue(lowest > -47 && highest < 299 && highest + 40 < exit, moon.name + "'s ground must stay inside its world, well under its edge of space: " + lowest + " to " + highest);
            var wanted = moon == iapetus ? EnumSet.of(Region.CRATERED_PLAINS, Region.FRESH_ICE, Region.DARK_GROUND, Region.RIDGE)
                    : EnumSet.of(Region.CRATERED_PLAINS, Region.DUSKY_PLAINS, Region.FRESH_ICE);
            helper.assertTrue(seen.containsAll(wanted), "Each of " + moon.name + "'s regions must turn up: " + seen + ", wanted " + wanted);
            if (moon != iapetus) helper.assertTrue(!seen.contains(Region.DARK_GROUND) && !seen.contains(Region.RIDGE), "Only Iapetus has dark ground and a ridge: " + moon.name + " " + seen);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 1200)
    public static void icy_moon_worlds_generate_the_mapped_ground(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        for (Site site : SITES) {
            CelestialBody body = IcyMoonGeography.body(site.moon());
            ServerLevel level = server.getLevel(body.surfaceDimension());
            helper.assertTrue(level != null, "The world of " + site.moon().name + " must exist");
            helper.assertTrue(!level.dimensionType().ultraWarm() && level.dimensionType().hasSkyLight(), site.moon().name + "'s world must be wired as the Moon's is");
            BlockPos pos = find(site.moon(), site.lat(), site.lon(), site.region(), site.reach());
            helper.assertTrue(pos != null, "No " + site.region() + " within " + site.reach() + " degrees of " + site.what() + " (" + site.lat() + ", " + site.lon()
                    + "; there " + column(site.moon(), site.lat(), site.lon()) + ")");
            String wrong = ground(level, site.moon(), pos.getX(), pos.getZ(), site.what());
            helper.assertTrue(wrong == null, String.valueOf(wrong));
        }
        Moon iapetus = IcyMoonLandforms.IAPETUS;
        ServerLevel level = server.getLevel(CelestialBodies.IAPETUS_DIMENSION);
        double crest = ridgeCrest();
        Vec3 high = surfaceAt(CelestialBodies.IAPETUS, crest, RIDGE_LON), low = surfaceAt(CelestialBodies.IAPETUS, crest + 3, RIDGE_LON);
        int highX = (int) Math.floor(high.x), highZ = (int) Math.floor(high.z), lowX = (int) Math.floor(low.x), lowZ = (int) Math.floor(low.z);
        helper.assertTrue(settled(iapetus, highX, highZ, Region.RIDGE), "The crest of Iapetus's ridge must be ridge all round: " + IcyMoonGeography.at(iapetus, highX, highZ));
        String wrong = ground(level, iapetus, highX, highZ, "the crest of Iapetus's ridge");
        helper.assertTrue(wrong == null, String.valueOf(wrong));
        level.getChunk(new BlockPos(lowX, 0, lowZ));
        int ridge = level.getHeight(Heightmap.Types.MOTION_BLOCKING, highX, highZ), north = level.getHeight(Heightmap.Types.MOTION_BLOCKING, lowX, lowZ);
        System.out.println("COSMOS_PROBE: Iapetus's ridge stands at Y " + ridge + " (" + highX + ", " + highZ + "), the ground 3 degrees north of it at Y " + north + " (" + lowX + ", " + lowZ + ")");
        helper.assertTrue(ridge >= north + 40, "Iapetus's ridge must stand at least 40 blocks over the ground 3 degrees north of it: Y " + ridge + " against " + north);
        helper.succeed();
    }

    private static String ground(ServerLevel level, Moon moon, int x, int z, String what) {
        level.getChunk(new BlockPos(x, 0, z));
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        var column = IcyMoonGeography.at(moon, x, z);
        BlockState[] layers = new BlockState[5];
        for (int down = 1; down <= 4; down++) layers[down] = level.getBlockState(new BlockPos(x, ground - down, z));
        System.out.println("COSMOS_PROBE: " + what + " at " + x + ", " + z + ": ground " + ground + ", mapped " + column + ", from the top " + layers[1].getBlock() + ", "
                + layers[2].getBlock() + ", " + layers[3].getBlock() + ", " + layers[4].getBlock());
        if (Math.abs(ground - column.height()) > 1) return what + ": the ground must stand where its map has it: generated Y " + ground + ", mapped " + column.height();
        if (!rightTop(column.region(), layers[1])) return what + ": wrong top block for " + column.region() + ": " + layers[1];
        var frost = CosmosContent.ICE_REGOLITH.get();
        var hard = CosmosContent.HARD_ICE.get();
        boolean right = switch (column.region()) {
            case CRATERED_PLAINS -> layers[2].is(frost) && layers[3].is(frost) && layers[4].is(hard);
            case DUSKY_PLAINS -> layers[2].is(CosmosContent.DUSKY_ICE_REGOLITH.get()) && layers[3].is(CosmosContent.DUSKY_ICE_REGOLITH.get()) && layers[4].is(hard);
            case FRESH_ICE -> layers[2].is(CosmosContent.BRIGHT_ICE.get()) && layers[3].is(hard);
            case DARK_GROUND -> layers[2].is(frost) && layers[3].is(frost) && layers[4].is(hard);
            case RIDGE -> layers[2].is(hard);
        };
        if (!right) return what + ": wrong layers under the top for " + column.region() + ": " + layers[2] + ", " + layers[3] + ", " + layers[4];
        if (!level.getBlockState(new BlockPos(x, level.getMinBuildHeight(), z)).is(Blocks.BEDROCK)) return what + ": the world's floor must be bedrock";
        if (!level.getFluidState(new BlockPos(x, ground, z)).isEmpty() || !level.getFluidState(new BlockPos(x, ground - 1, z)).isEmpty()) return what + ": there must be no sea";
        BlockPos over = new BlockPos(x, ground, z);
        if (level.getBiome(over).value().shouldSnow(level, over)) return what + ": no snow may settle on an airless moon";
        return null;
    }

    private static final List<Entity> MADE = new ArrayList<>();
    private static final List<ServerLevel> FORCED = new ArrayList<>();
    private static final int FALL_X = 600, FALL_Z = 300, FALL_TICKS = 40;
    private static final double PUSH = 0.05;

    @AfterBatch(batch = BATCH)
    public static void clearUp(ServerLevel level) {
        MADE.forEach(Entity::discard);
        MADE.clear();
        for (ServerLevel forced : FORCED) forced.setChunkForced(FALL_X >> 4, FALL_Z >> 4, false);
        FORCED.clear();
    }

    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 1200)
    public static void a_fall_on_an_icy_moon_is_never_slowed(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        List<CelestialBody> moons = CelestialBodies.ICY_MOON_WORLDS;
        int count = moons.size();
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
                        double real = moon == CelestialBodies.RHEA ? 0.0269 : moon == CelestialBodies.DIONE ? 0.0236 : 0.0227;
                        helper.assertTrue(Math.abs(factor - real) < 1.0E-9 && factor == CelestialBodies.moonGravity(moon), moon.id() + " must pull " + real + " of Earth's pull: " + factor);
                        SpaceEnvironment.update(still[i]);
                        helper.assertTrue(Math.abs(base - 0.08) < 1.0E-9 && Math.abs(still[i].getAttributeValue(Attributes.GRAVITY) - base * factor) < 1.0E-8,
                                "A creature on " + moon.id() + " must have its pull: " + still[i].getAttributeValue(Attributes.GRAVITY) + " against " + base * factor);
                        var fall = new LivingFallEvent(still[i], 100, 1);
                        NeoForge.EVENT_BUS.post(fall);
                        helper.assertTrue(!fall.isCanceled() && Math.abs(fall.getDamageMultiplier() - factor) < 1.0E-6, "A fall on " + moon.id() + " must hurt by its pull: " + fall.getDamageMultiplier());
                    }
                })
                .thenWaitUntil(() -> {
                    for (int i = 0; i < count; i++) helper.assertTrue(still[i].tickCount >= FALL_TICKS && pushed[i].tickCount >= FALL_TICKS,
                            "The creatures on " + moons.get(i).id() + " must be ticked " + FALL_TICKS + " times: " + still[i].tickCount + " and " + pushed[i].tickCount);
                })
                .thenExecute(() -> {
                    double[][] numbers = new double[count][];
                    for (int i = 0; i < count; i++) {
                        double pull = 0.08 * SpaceEnvironment.gravityFactor(moons.get(i).surfaceDimension());
                        int ticks = still[i].tickCount, pushedTicks = pushed[i].tickCount;
                        double fall = -still[i].getDeltaMovement().y, free = ticks * pull, slowed = 49 * pull * (1 - Math.pow(0.98, ticks));
                        double pushedFall = -pushed[i].getDeltaMovement().y, pushedFree = PUSH + pushedTicks * pull;
                        double pushedSlowed = PUSH * Math.pow(0.98, pushedTicks) + 49 * pull * (1 - Math.pow(0.98, pushedTicks));
                        numbers[i] = new double[] {fall, free, pushedFall, pushedFree};
                        System.out.println(String.format(Locale.ROOT, "COSMOS_TEST: a fall on %s (%.6f blocks a tick each tick): let go at rest, after %d ticks %.5f blocks a tick down (free fall %.5f, under Minecraft's slowing %.5f);"
                                        + " let go at %.2f down, after %d ticks %.5f (free fall %.5f, slowed %.5f); stood on the ground for %d ticks: on the ground to Minecraft %s, at Y %.3f, moving %.5f",
                                moons.get(i).id(), pull, ticks, fall, free, slowed, PUSH, pushedTicks, pushedFall, pushedFree, pushedSlowed,
                                resting[i].tickCount, resting[i].onGround(), resting[i].getY(), resting[i].getDeltaMovement().y));
                    }
                    List<String> wrong = new ArrayList<>();
                    for (int i = 0; i < count; i++) {
                        String id = moons.get(i).id();
                        if (!(Math.abs(numbers[i][2] / numbers[i][3] - 1) < 0.05)) wrong.add("Falling on " + id + ", a creature must gain its pull every tick and lose nothing to air: "
                                + numbers[i][2] + " blocks a tick, " + numbers[i][3] + " in free fall");
                        if (!(Math.abs(numbers[i][0] / numbers[i][1] - 1) < 0.05)) wrong.add("Let go at rest on " + id + ", a creature must fall freely: " + numbers[i][0] + " blocks a tick, "
                                + numbers[i][1] + " in free fall (its pull, " + numbers[i][1] / still[i].tickCount + " a tick, is under the 0.003 below which Minecraft stops a creature each tick)");
                        if (!resting[i].onGround()) wrong.add("Stood on the ground of " + id + ", a creature must be on the ground to Minecraft (it walks, steps up and jumps only so): it is not, after "
                                + resting[i].tickCount + " ticks at Y " + resting[i].getY());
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
    public static void the_icy_moons_are_worlds_to_land_in(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        List<CelestialBody> all = CelestialBodies.ALL;
        helper.assertTrue(all.size() >= 10 && all.subList(0, 7).equals(List.of(CelestialBodies.EARTH, CelestialBodies.MOON, CelestialBodies.MARS, CelestialBodies.VENUS,
                        CelestialBodies.MERCURY, CelestialBodies.JUPITER, CelestialBodies.SATURN)),
                "The worlds before the icy moons must keep their places in the list: " + all.stream().map(CelestialBody::id).toList());
        helper.assertTrue(CelestialBodies.ICY_MOON_WORLDS.size() == 3 && CelestialBodies.ICY_MOON_WORLDS.containsAll(List.of(CelestialBodies.RHEA, CelestialBodies.DIONE, CelestialBodies.IAPETUS)),
                "The icy moons with worlds are Rhea, Dione and Iapetus");
        for (CelestialBody moon : CelestialBodies.ICY_MOON_WORLDS) {
            var dimension = moon.surfaceDimension();
            String id = moon.id();
            helper.assertTrue(dimension.location().equals(CelestialBodies.id(id)), id + "'s world must be beyondthecosmos:" + id + ": " + dimension.location());
            helper.assertTrue(CelestialBodies.forSurface(dimension).orElse(null) == moon, id + " must be found by its dimension");
            helper.assertTrue(all.indexOf(moon) > all.indexOf(CelestialBodies.SATURN), id + " must stand among the worlds to cross into, after Saturn");
            helper.assertTrue(!CelestialBodies.NO_WORLD_YET.contains(moon) && !CelestialBodies.noWorldYet(moon), id + " must no longer be among the worlds with no world of their own");
            helper.assertTrue(CelestialBodies.isCosmos(dimension), id + "'s world must be airless, under space's sky");
            helper.assertTrue(CelestialBodies.icyMoonWorld(moon) && CelestialBodies.icyMoonOf(dimension) == moon, id + " must be known as an icy moon with a world");
            helper.assertTrue(CelestialBodies.VISIBLE.contains(moon) && CelestialBodies.saturnMoon(moon) && CelestialBodies.parent(moon) == CelestialBodies.SATURN,
                    id + " must still stand in space as a moon of Saturn's");
            helper.assertTrue(IcyMoonGeography.moon(moon) != null && IcyMoonGeography.body(IcyMoonGeography.moon(moon)) == moon, id + "'s landforms must be its own");
            helper.assertTrue(moon.exitAltitude() == CelestialBodies.MOON.exitAltitude(), id + "'s edge of space must stand as high as the Moon's: " + moon.exitAltitude());
            helper.assertTrue(server.getLevel(dimension) != null, id + "'s dimension must be there");
        }
        var titan = CelestialBodies.TITAN;
        helper.assertTrue(!CelestialBodies.noWorldYet(titan) && all.contains(titan) && CelestialBodies.forSurface(CelestialBodies.TITAN_DIMENSION).orElse(null) == titan,
                "Titan must have a world of its own (TitanGameTests)");
        helper.assertTrue(CelestialBodies.icyMoonOf(CelestialBodies.TITAN_DIMENSION) == null && !CelestialBodies.icyMoonWorld(titan) && !CelestialBodies.isCosmos(CelestialBodies.TITAN_DIMENSION),
                "Titan's world, with air, must not be taken for one of the airless icy three's");
        for (CelestialBody world : CelestialBodies.BELT_WORLDS) helper.assertTrue(CelestialBodies.noWorldYet(world) && !all.contains(world), world.id() + " must still have no world of its own");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void up_from_an_icy_moon_and_down_again_keeps_place_and_motion(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var space = server.getLevel(CelestialBodies.SPACE);
        double[][] places = {{10, IcyMoonLandforms.west(80)}, {0, IcyMoonLandforms.west(270)}, {20, IcyMoonLandforms.west(90)}};
        int which = 0;
        for (CelestialBody body : List.of(CelestialBodies.RHEA, CelestialBodies.DIONE, CelestialBodies.IAPETUS)) {
            ServerLevel level = server.getLevel(body.surfaceDimension());
            helper.assertTrue(level != null && space != null, "The world of " + body.id() + " and space must exist");
            Vec3 site = surfaceAt(body, places[which][0], places[which][1]);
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
                helper.assertTrue(SpaceTravel.coolingDown(current), "A crossing must not be followed by one straight back");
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

    private IcyMoonsGameTests() {}
}
