package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.HeldWorlds;
import com.beyondthecosmos.client.space.IcyMoonDimensionEffects;
import com.beyondthecosmos.client.space.IoPlumes;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.SpaceScene;
import com.beyondthecosmos.client.space.SpaceSkyRenderer;
import com.beyondthecosmos.ores.OresContent;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.world.CosmosContent;
import com.beyondthecosmos.world.IcyMoonGeography;
import com.beyondthecosmos.world.IcyMoonLandforms;
import com.beyondthecosmos.world.IcyMoonLandforms.Region;
import com.beyondthecosmos.world.JupiterMoonGeography;
import com.beyondthecosmos.world.JupiterMoonLandforms;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

final class IcyMoonsSmoke {
    private static List<CelestialBody> MOONS = List.of(CelestialBodies.RHEA, CelestialBodies.DIONE, CelestialBodies.IAPETUS);
    private static boolean jupiter;
    private static final int PLACES = 0, DAY = 1, SATURN_BY_DAY = 2, FALL = 3, JUMP = 4, NIGHT = 5, SATURNSHINE = 6, DARK = 7, BRIGHT = 8, UP = 9, DOWN = 10, NEXT = 11, HOME = 12,
            LAVA = 13, OCEAN = 14;
    private static CelestialBody planet(CelestialBody moon) { return CelestialBodies.parent(moon); }
    private static String planetName(CelestialBody moon) { return planet(moon) == CelestialBodies.JUPITER ? "Jupiter" : "Saturn"; }
    private static String planetSaid() { return jupiter ? "Jupiter" : "Saturn"; }
    private static String prefix() { return jupiter ? "jmw-" : "icy-"; }
    private static final double DROP = 30, PUSH = 0.05, NIGHT_FLOOR = 0.03;

    record Place(double lat, double lon, double sun, double saturn, double lit, boolean clear) {
        String say() {
            return String.format(Locale.ROOT, "%.0f north, %.0f east (the Sun %.0f degrees up, %s %.0f, %.0f%% of its face lit)", lat, lon,
                    Math.toDegrees(Math.asin(Math.clamp(sun, -1, 1))), planetSaid(), Math.toDegrees(Math.asin(Math.clamp(saturn, -1, 1))), 100 * lit);
        }
    }
    private record Places(Place day, boolean saturnByDay, Place nightFar, Place nightNear, Place dark, Place bright, Place home) {}
    private record Standing(Vec3 feet, int ground, BlockState under, BlockState cover, Enum<?> region) {}
    private static final Map<ResourceKey<Level>, Supplier<? extends Block>> ORES = Map.of(
            CelestialBodies.RHEA_DIMENSION, OresContent.OXYGEN_FROST, CelestialBodies.DIONE_DIMENSION, OresContent.SILICA_FROST,
            CelestialBodies.IAPETUS_DIMENSION, OresContent.THOLIN_CRUST, CelestialBodies.IO_DIMENSION, OresContent.FORSTERITE_ORE,
            CelestialBodies.EUROPA_DIMENSION, OresContent.SALT_CRUST, CelestialBodies.GANYMEDE_DIMENSION, OresContent.MAGNETITE_ORE,
            CelestialBodies.CALLISTO_DIMENSION, OresContent.DEUTERIUM_ICE);
    private static final boolean ORE_UNDERFOOT = Boolean.getBoolean("beyondthecosmos.smoke.icymoons.oreUnderfoot"),
            OWN_ORE_OFF = Boolean.getBoolean("beyondthecosmos.smoke.icymoons.ownOre.off");
    private enum View { LEVEL, DOWN, SATURN }

    private static int step = -1, ticks, moonAt;
    private static final List<String> FAILURES = new ArrayList<>();
    private static volatile Places places;
    private static volatile Standing standing;
    private static int shotAt, meshedFor;
    private static BufferedImage shot;
    private static float daylight, stars;
    private static int light;
    private static double[] sunAt, saturnAt;
    private static Vec3 saturnWay = Vec3.ZERO;
    private static double saturnRadius, saturnLit;
    private static double dayGround;
    private static int letGoAt, timedFrom, jumpedAt, apexAt;
    private static double timedY, timedSpeed, jumpFrom, highest;
    private static Vec3 home = Vec3.ZERO;
    private static int crossAt, arrivedAt, landedAt, swaps, respawns;
    private static boolean inSpace;
    private static double[] darkColour;
    private static boolean darkStood;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        boolean pack = CosmosClientSmoke.shaderPackRun();
        if (step < 0) {
            jupiter = String.valueOf(System.getProperty("beyondthecosmos.smoke.only")).startsWith("jmoonworlds");
            MOONS = jupiter ? CelestialBodies.JUPITER_MOON_WORLDS : List.of(CelestialBodies.RHEA, CelestialBodies.DIONE, CelestialBodies.IAPETUS);
            if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next(PLACES);
            CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            return false;
        }
        CelestialBody moon = MOONS.get(moonAt);
        switch (step) {
            case PLACES -> choose(game, moon);
            case DAY -> day(game, moon, pack);
            case SATURN_BY_DAY -> saturnByDay(game, moon, pack);
            case FALL -> fall(game, moon);
            case JUMP -> jump(game, moon);
            case NIGHT -> night(game, moon, pack);
            case SATURNSHINE -> saturnshine(game, moon, pack);
            case DARK -> tones(game, moon, pack, true);
            case BRIGHT -> tones(game, moon, pack, false);
            case UP -> up(game, moon);
            case DOWN -> down(game, moon);
            case LAVA -> lava(game, moon, pack);
            case OCEAN -> ocean(game, moon);
            case NEXT -> {
                dayGround = 0;
                if (++moonAt < MOONS.size()) next(PLACES);
                else { moonAt = MOONS.size() - 1; next(HOME); }
            }
            case HOME -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                    player.teleportTo(player.server.overworld(), 4200.5, 300, -1300.5, 0, 0);
                });
                if (ticks > 20 && CosmosClientSmoke.ready(Level.OVERWORLD)) {
                    say(FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES));
                    CosmosClientSmoke.require(FAILURES.isEmpty(), (jupiter ? "Jupiter's moons' worlds: " : "Saturn's icy moons' worlds: ") + String.join("; ", FAILURES));
                    step = -1; ticks = 0; moonAt = 0;
                    return true;
                }
                CosmosClientSmoke.require(ticks < 900, "The player never came back to Earth");
            }
            default -> throw new AssertionError("COSMOS_SMOKE: icy moons: no step " + step);
        }
        return false;
    }

    static boolean walks() { return step == FALL || step == JUMP; }

    private static void choose(Minecraft game, CelestialBody moon) {
        if (ticks == 1) {
            places = null;
            double share = SpaceSkyRenderer.sunShare(moon, game.level.getGameTime());
            CosmosClientSmoke.server(player -> places = places(moon, player.server.overworld().getGameTime(), share));
            return;
        }
        if (places == null) {
            CosmosClientSmoke.require(ticks < 600, "The places on " + moon.id() + " were never worked out");
            return;
        }
        next(DAY);
    }

    static Place place(CelestialBody moon, double lat, double lon, double time) {
        Vec3 site = IcyMoonsGameTests.surfaceAt(moon, lat, lon);
        Vec3 eye = moon.spacePosition(new Vec3(site.x, IcyMoonLandforms.DATUM, site.z), time);
        Vec3 up = moon.frameAt(site.x, site.z, time).up();
        CelestialBody planet = planet(moon);
        Vec3 toSaturn = planet.center(time).subtract(eye).normalize();
        double sun = up.dot(CelestialBodies.moonWorldSurfaceSun(moon, site.x, site.z, time).subtract(eye).normalize());
        double lit = (1 - CelestialBodies.sunPosition(time).subtract(planet.center(time)).normalize().dot(toSaturn)) / 2;
        Vec3 fromEye = planet.center(time).subtract(eye);
        double between = Math.acos(Math.clamp(CelestialBodies.moonWorldSurfaceSun(moon, site.x, site.z, time).subtract(eye).normalize().dot(toSaturn), -1, 1));
        boolean clear = between > Math.atan(planet.halfSize() * 1.45 / fromEye.length()) + Math.toRadians(6);
        return new Place(lat, lon, sun, up.dot(toSaturn), lit, clear);
    }
    private static Enum<?> open(CelestialBody moon, double lat, double lon) {
        Vec3 site = IcyMoonsGameTests.surfaceAt(moon, lat, lon);
        if (Math.abs(site.z) > 6 * moon.halfSize() * moon.surfaceScale()) return null;
        Enum<?> region = region(moon, site.x, site.z);
        if (region == Region.RIDGE || region == Region.FRESH_ICE) return null;
        if (region instanceof JupiterMoonLandforms.Region j && switch (j) {
            case MOUNTAINS, LAVA_LAKE, CHAOS, EUROPA_FRESH_ICE, GANYMEDE_FRESH_ICE, CALLISTO_FRESH_ICE -> true;
            default -> false;
        }) return null;
        for (int dx = -40; dx <= 40; dx += 40) for (int dz = -40; dz <= 40; dz += 40)
            if (region(moon, site.x + dx, site.z + dz) != region) return null;
        return region;
    }
    private static Enum<?> region(CelestialBody moon, double x, double z) {
        var icy = IcyMoonGeography.moon(moon);
        return icy != null ? IcyMoonGeography.at(icy, x, z).region() : JupiterMoonGeography.at(JupiterMoonGeography.moon(moon), x, z).region();
    }
    private static double height(CelestialBody moon, double x, double z) {
        var icy = IcyMoonGeography.moon(moon);
        return icy != null ? IcyMoonGeography.at(icy, x, z).height() : JupiterMoonGeography.at(JupiterMoonGeography.moon(moon), x, z).height();
    }
    private static Places places(CelestialBody moon, double time, double sunShare) {
        Place day = null, lone = null, far = null, near = null, dark = null, bright = null;
        boolean iapetus = moon == CelestialBodies.IAPETUS, sunShows = sunShare > 0.999;
        for (double lat : new double[] {0, 20, -20, 40, -40, 65, -65}) for (double lon = -180; lon < 180; lon += 5) {
            Enum<?> region = open(moon, lat, lon);
            if (region == null) continue;
            Place p = place(moon, lat, lon, time);
            if (Math.abs(lat) <= 40) {
                if (p.clear() && p.sun() >= 0.25 && p.saturn() >= 0.15 && (day == null || Math.min(p.sun(), p.saturn()) > Math.min(day.sun(), day.saturn()))) day = p;
                if (p.clear() && p.sun() >= 0.25 && (lone == null || p.saturn() > lone.saturn())) lone = p;
                if (p.sun() <= -0.2 && p.saturn() <= -0.1 && (far == null || away(p) > away(far))) far = p;
                if (p.sun() <= -0.2 && p.saturn() >= 0.15 && (near == null || p.saturn() * p.lit() > near.saturn() * near.lit())) near = p;
            }
            if (iapetus && p.clear() && p.sun() >= 0.1) {
                if (region == Region.DARK_GROUND && (dark == null || p.sun() > dark.sun())) dark = p;
                if (region == Region.CRATERED_PLAINS && (bright == null || p.sun() > bright.sun())) bright = p;
            }
        }
        if (iapetus) {
            Place named = place(moon, 20, IcyMoonLandforms.west(90), time);
            if (named.clear() && named.sun() >= 0.1 && open(moon, named.lat(), named.lon()) == Region.DARK_GROUND) dark = named;
            named = place(moon, 0, IcyMoonLandforms.west(270), time);
            if (named.clear() && named.sun() >= 0.1 && open(moon, named.lat(), named.lon()) == Region.CRATERED_PLAINS) bright = named;
        }
        String id = moon.id(), planet = planetName(moon);
        say(String.format(Locale.ROOT, "%s at game time %.0f: %.0f%% of the Sun shows past %s", id, time, 100 * sunShare, planet));
        boolean saturnByDay = true;
        if (!sunShows) {
            say(id + " is in " + planet + "'s shadow now: no day anywhere on it, so its day views and Iapetus's tones are left out");
            day = null; dark = null; bright = null;
        } else if (day == null && lone != null) {
            day = lone;
            saturnByDay = false;
            say(id + ": the Sun is not well up anywhere " + planet + " is now; the lit place nearest " + planet + "'s side is taken, where " + planet + " is low or under the horizon (the look at it by day is left out)");
        }
        say(id + " by day: " + (day == null ? "no place" : day.say()));
        say(id + " by night away from " + planet + ": " + (far == null ? "no place now (the Sun is up over all of that side that has no " + planet + " in its sky)" : far.say()));
        say(id + " by night under " + planet + ": " + (near == null ? "no place now" : near.say()));
        if (iapetus) say(id + "'s dark ground by day: " + (dark == null ? "no place" : dark.say()) + "; its bright ground by day: " + (bright == null ? "no place" : bright.say()));
        Place home = day != null ? day : far != null ? far : near != null ? near : place(moon, 0, 0, time);
        return new Places(day, saturnByDay, far, near, dark, bright, home);
    }
    private static double away(Place p) { return -Math.cos(Math.toRadians(p.lat())) * Math.cos(Math.toRadians(p.lon())); }

    private static void stand(ServerPlayer player, CelestialBody moon, Place place, View view, double lift, boolean flying) {
        ServerLevel level = player.server.getLevel(moon.surfaceDimension());
        Vec3 site = IcyMoonsGameTests.surfaceAt(moon, place.lat(), place.lon());
        int x = (int) Math.floor(site.x), z = (int) Math.floor(site.z), bestX = x, bestZ = z;
        double best = -1.0E9;
        for (int dx = -12; dx <= 12; dx += 2) for (int dz = -12; dz <= 12; dz += 2) {
            double height = height(moon, x + dx, z + dz);
            if (height > best) { best = height; bestX = x + dx; bestZ = z + dz; }
        }
        level.getChunk(bestX >> 4, bestZ >> 4);
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bestX, bestZ);
        Vec3 feet = new Vec3(bestX + 0.5, ground, bestZ + 0.5);
        long time = level.getGameTime();
        var frame = moon.frameAt(feet.x, feet.z, time);
        Vec3 eye = moon.spacePosition(feet.add(0, player.getEyeHeight(), 0), time);
        Vec3 sun = frame.toSurface(CelestialBodies.moonWorldSurfaceSun(moon, feet.x, feet.z, time).subtract(eye).normalize());
        Vec3 saturn = frame.toSurface(planet(moon).center(time).subtract(eye).normalize());
        Vec3 look = switch (view) {
            case LEVEL -> clearOf(sun, saturn, Math.toRadians(8));
            case DOWN -> clearOf(sun, saturn, Math.toRadians(-22));
            case SATURN -> saturn;
        };
        Vec3 at = feet.add(0, lift, 0);
        if (!player.level().dimension().equals(moon.surfaceDimension())) player.teleportTo(level, at.x, at.y, at.z, 0, 0);
        player.getAbilities().flying = flying;
        player.onUpdateAbilities();
        CosmosClientSmoke.look(player, at, at.add(look.scale(100)));
        BlockPos foot = new BlockPos(bestX, ground - 1, bestZ);
        var ore = ORES.get(moon.surfaceDimension());
        if (ORE_UNDERFOOT && ore != null) level.setBlock(foot, ore.get().defaultBlockState(), Block.UPDATE_CLIENTS);
        BlockState under = level.getBlockState(foot);
        BlockState cover = ownOre(moon, under) ? cover(moon, level, bestX, bestZ) : under;
        Enum<?> region = region(moon, bestX, bestZ);
        say(String.format(Locale.ROOT, "%s: the player put at %d, %d, the ground there at Y %d (%s, %s)%s; the Sun %.0f degrees up there, %s %.0f", moon.id(), bestX, bestZ, ground,
                on(under, cover), region, lift > 0 ? String.format(Locale.ROOT, ", %.0f blocks over it", lift) : "", Math.toDegrees(Math.asin(Math.clamp(sun.y, -1, 1))),
                planetName(moon), Math.toDegrees(Math.asin(Math.clamp(saturn.y, -1, 1)))));
        standing = new Standing(feet, ground, under, cover, region);
    }
    private static boolean ownOre(CelestialBody moon, BlockState state) {
        var ore = ORES.get(moon.surfaceDimension());
        return !OWN_ORE_OFF && ore != null && state.is(ore.get());
    }
    private static BlockState cover(CelestialBody moon, ServerLevel level, int x, int z) {
        for (int cx = (x - 6) >> 4; cx <= (x + 6) >> 4; cx++) for (int cz = (z - 6) >> 4; cz <= (z + 6) >> 4; cz++) level.getChunk(cx, cz);
        Map<BlockState, Integer> count = new HashMap<>();
        BlockState under = null;
        for (int dx = -6; dx <= 6; dx++) for (int dz = -6; dz <= 6; dz++) {
            BlockState top = level.getBlockState(new BlockPos(x + dx, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x + dx, z + dz) - 1, z + dz));
            if (dx == 0 && dz == 0) under = top;
            if (!ownOre(moon, top)) count.merge(top, 1, Integer::sum);
        }
        return count.isEmpty() ? under : count.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
    }
    private static String on(BlockState under, BlockState cover) {
        return under == cover ? String.valueOf(under.getBlock()) : under.getBlock() + ", the moon's own ore, come up to the top; the ground round it " + cover.getBlock();
    }
    private static Vec3 clearOf(Vec3 sun, Vec3 saturn, double pitch) {
        Vec3 best = new Vec3(Math.cos(pitch), Math.sin(pitch), 0);
        double most = -1;
        for (int k = 0; k < 16; k++) {
            double round = k * Math.PI / 8;
            Vec3 way = new Vec3(Math.cos(round) * Math.cos(pitch), Math.sin(pitch), Math.sin(round) * Math.cos(pitch));
            double apart = Math.PI;
            if (sun.y > -0.1) apart = Math.min(apart, Math.acos(Math.clamp(way.dot(sun), -1, 1)));
            if (saturn.y > -0.2) apart = Math.min(apart, Math.acos(Math.clamp(way.dot(saturn), -1, 1)));
            if (apart > most + 1.0E-9) { most = apart; best = way; }
        }
        return best;
    }

    private static boolean viewed(Minecraft game, CelestialBody moon, Place place, View view, String file) {
        if (ticks == 1) {
            standing = null; shotAt = 0; meshedFor = 0; shot = null;
            CosmosClientSmoke.server(player -> stand(player, moon, place, view, 0, true));
            return false;
        }
        Standing s = standing;
        if (s == null) {
            CosmosClientSmoke.require(ticks < 1200, "The player was never put on " + moon.id() + " for " + file);
            return false;
        }
        if (shotAt == 0) {
            boolean there = CosmosClientSmoke.ready(moon.surfaceDimension()) && game.player.position().distanceTo(s.feet()) < 3 && game.levelRenderer.hasRenderedAllSections();
            meshedFor = there ? meshedFor + 1 : 0;
            if (ticks > 40 && meshedFor > 20 && (chunksRound(game, 4) || ticks > 500)) {
                shotAt = ticks;
                measure(game);
                CosmosClientSmoke.capture(file);
            }
            CosmosClientSmoke.require(ticks < 1500, "The view of " + moon.id() + " for " + file + " never loaded: the player at " + game.player.position() + " in "
                    + game.level.dimension().location() + ", wanted at " + s.feet());
            return false;
        }
        if (ticks < shotAt + 30 || CosmosClientSmoke.capturing()) return false;
        shot = JupiterSmoke.shot(game, file);
        CosmosClientSmoke.require(shot != null || ticks < shotAt + 300, "The shot " + file + " was never read");
        return shot != null;
    }
    private static boolean chunksRound(Minecraft game, int radius) {
        int cx = game.player.getBlockX() >> 4, cz = game.player.getBlockZ() >> 4;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++)
            if (!game.level.getChunkSource().hasChunk(cx + dx, cz + dz)) return false;
        return true;
    }
    private static void measure(Minecraft game) {
        SpaceScene scene = SpaceScene.from(game.level, game.gameRenderer.getMainCamera(), 0);
        double time = scene.gameTime();
        CelestialBody planet = planet(MOONS.get(moonAt));
        Vec3 toSaturn = planet.center(time).subtract(scene.observerPosition());
        saturnWay = scene.directionToLocal(toSaturn.normalize());
        saturnRadius = Math.asin(Math.min(1, planet.halfSize() / toSaturn.length()));
        saturnLit = (1 - CelestialBodies.sunPosition(time).subtract(planet.center(time)).normalize().dot(toSaturn.normalize())) / 2;
        sunAt = onScreen(game, scene.directionToLocal(scene.sunDirection()), Math.toRadians(1));
        saturnAt = onScreen(game, saturnWay, saturnRadius);
        daylight = IcyMoonDimensionEffects.daylight(game.level, 0);
        stars = SpaceSkyRenderer.daylightStars(game.level, 0);
        light = CosmosClientSmoke.lightmapSample(game) & 0xFF;
    }
    private static double[] onScreen(Minecraft game, Vec3 way, double angle) {
        var camera = game.gameRenderer.getMainCamera();
        var view = new Vector3f((float) way.x, (float) way.y, (float) way.z).normalize().rotate(new Quaternionf(camera.rotation()).conjugate());
        double fov = HyperdriveSmoke.shownFov();
        var clip = game.gameRenderer.getProjectionMatrix(fov).transform(new Vector4f(view, 1));
        if (clip.w <= 1.0E-4) return null;
        var target = game.getMainRenderTarget();
        return new double[] {(clip.x / clip.w + 1) / 2 * target.width, (1 - clip.y / clip.w) / 2 * target.height,
                target.height / 2.0 * Math.tan(angle) / Math.tan(Math.toRadians(fov) / 2)};
    }
    private static void stoodOnIce(Minecraft game, CelestialBody moon, String where) {
        Standing s = standing;
        if (!game.level.dimension().equals(moon.surfaceDimension())) fail(where + ": the player must be in " + moon.id() + "'s own world: in " + game.level.dimension().location());
        boolean own = jupiter ? jovian(s.under()) : IcyMoonsGameTests.icy(s.under());
        if (!own && !ownOre(moon, s.under())) fail(where + ": the player must stand on one of the moon's own blocks or its own ore: " + s.under());
        if (Math.abs(game.player.getY() - s.ground()) > 0.5) fail(where + ": the player must stand on the ground (Y " + s.ground() + "): at Y " + game.player.getY());
    }

    private static void day(Minecraft game, CelestialBody moon, boolean pack) {
        Place place = places.day();
        if (place == null) { next(FALL); return; }
        String file = prefix() + moon.id() + "-day.png";
        if (!viewed(game, moon, place, View.LEVEL, file)) return;
        Standing s = standing;
        double sky = sky(shot), ground = ground(shot), tone = tone(s.cover());
        say(String.format(Locale.ROOT, "%s: %s by day at %.0f north, %.0f east, standing on %s: daylight %.3f, %.3f of the stars showing, the lightmap's red for open ground %d;"
                        + " the sky away from the Sun and %s %.1f of 255, the ground in view %.1f (%.0f%% of its block's own %.0f)", file, moon.id(), place.lat(), place.lon(),
                on(s.under(), s.cover()), daylight, stars, light, planetName(moon), sky, ground, 100 * ground / tone, tone));
        stoodOnIce(game, moon, file);
        if (daylight < 0.95) fail(file + ": by day " + moon.id() + "'s daylight must be full: " + daylight);
        if (stars > 0.05) fail(file + ": by day no stars may show on " + moon.id() + ": " + stars + " of them");
        if (light < 200) fail(file + ": by day open ground on " + moon.id() + " must be fully lit: lightmap red " + light);
        if (!pack) {
            if (Double.isNaN(sky)) say(file + ": no sky clear of the Sun and " + planetName(moon) + " in this view; its blackness is not judged");
            else if (sky > 8) fail(file + ": " + moon.id() + " has no air: its sky away from the Sun and " + planetName(moon) + " must be black by day: " + sky + " of 255");
            if (ground < 0.5 * tone) fail(file + ": the ground in view on " + moon.id() + " must be lit by day: " + ground + " of 255, its block's own " + tone);
        }
        dayGround = ground / tone;
        next(SATURN_BY_DAY);
    }

    private static void saturnByDay(Minecraft game, CelestialBody moon, boolean pack) {
        Place place = places.day();
        if (place == null || !places.saturnByDay()) { next(FALL); return; }
        String file = prefix() + moon.id() + "-day-" + planetSaid().toLowerCase(Locale.ROOT) + ".png";
        if (!viewed(game, moon, place, View.SATURN, file)) return;
        saturnSeen(file, moon, pack, "by day");
        next(FALL);
    }
    private static void saturnSeen(String file, CelestialBody moon, boolean pack, String when) {
        double most = saturnAt == null ? 0 : JupiterSmoke.most(shot, saturnAt, Math.max(4, saturnAt[2] * 1.1));
        boolean inView = saturnAt != null && saturnAt[0] > 0 && saturnAt[1] > 0 && saturnAt[0] < shot.getWidth() && saturnAt[1] < shot.getHeight();
        String planet = planetName(moon);
        say(String.format(Locale.ROOT, "%s: %s from %s %s: %.1f degrees up, %.1f degrees across, %.0f%% of its face lit; %s, %.0f px in radius; its brightest %.1f of 255", file, planet, moon.id(), when,
                Math.toDegrees(Math.asin(Math.clamp(saturnWay.y, -1, 1))), Math.toDegrees(2 * saturnRadius), 100 * saturnLit,
                saturnAt == null ? "behind the view" : String.format(Locale.ROOT, "at %.0f, %.0f of the view", saturnAt[0], saturnAt[1]), saturnAt == null ? 0 : saturnAt[2], most));
        if (!inView) fail(file + ": looking at " + planet + " from " + moon.id() + " it must be in the view");
        else if (!pack && saturnLit >= 0.1 && most < 30) fail(file + ": from " + moon.id() + " " + when + " something bright must be drawn where " + planet + " stands: " + most + " of 255");
    }

    private static void fall(Minecraft game, CelestialBody moon) {
        var player = game.player;
        var dimension = moon.surfaceDimension();
        double pull = 0.08 * SpaceEnvironment.gravityFactor(dimension);
        if (ticks == 1) {
            standing = null; letGoAt = 0; timedFrom = 0;
            player.getAbilities().flying = false;
            Place place = places.home();
            CosmosClientSmoke.server(p -> stand(p, moon, place, View.LEVEL, DROP, false));
            return;
        }
        Standing s = standing;
        if (s == null) {
            CosmosClientSmoke.require(ticks < 1200, "The player was never lifted over " + moon.id() + "'s ground");
            return;
        }
        home = s.feet();
        if (letGoAt == 0) {
            player.setDeltaMovement(Vec3.ZERO);
            boolean there = CosmosClientSmoke.ready(dimension) && Math.abs(player.getX() - s.feet().x) < 1 && Math.abs(player.getZ() - s.feet().z) < 1
                    && player.getY() > s.feet().y + DROP - 4 && !player.getAbilities().flying && game.level.getChunkSource().hasChunk(player.getBlockX() >> 4, player.getBlockZ() >> 4);
            if (there) {
                letGoAt = ticks;
                say(String.format(Locale.ROOT, "%s: let go at rest %.1f blocks over the ground (Y %d), its pull %.6f blocks a tick each tick (%.4f of Earth's); the player's own gravity %.6f",
                        moon.id(), player.getY() - s.ground(), s.ground(), pull, pull / 0.08, player.getAttributeValue(Attributes.GRAVITY)));
            } else if (ticks > 900) {
                fail(moon.id() + ": the player was never let go over the ground: at " + player.position() + ", flying " + player.getAbilities().flying);
                next(JUMP);
            }
            return;
        }
        if (timedFrom == 0) {
            if (ticks < letGoAt + 40) return;
            double down = -player.getDeltaMovement().y, free = 40 * pull;
            say(String.format(Locale.ROOT, "%s: 40 ticks after being let go the player falls at %.5f blocks a tick (free fall %.5f, under Minecraft's own slowing %.5f), %.2f blocks down",
                    moon.id(), down, free, 49 * pull * (1 - Math.pow(0.98, 40)), s.feet().y + DROP - player.getY()));
            if (down < 0.6 * free) {
                fail(moon.id() + ": let go at rest the player must start to fall: after 40 ticks " + down + " blocks a tick down, " + free + " in free fall (the pull, " + pull
                        + " a tick, is under the 0.003 below which Minecraft stops a creature each tick)");
                Vec3 moving = player.getDeltaMovement();
                player.setDeltaMovement(moving.x, -PUSH, moving.z);
                say(moon.id() + ": pushed off at " + PUSH + " blocks a tick down, to time the rest of the fall");
            } else if (Math.abs(down / free - 1) > 0.15) fail(moon.id() + ": 40 ticks into a fall the player must go as fast as free fall has it: " + down + " against " + free);
            timedFrom = ticks;
            timedY = player.getY();
            timedSpeed = -player.getDeltaMovement().y;
            return;
        }
        if (player.onGround()) {
            double drop = timedY - player.getY();
            int took = ticks - timedFrom, free = fallTicks(drop, timedSpeed, pull, 1), slowed = fallTicks(drop, timedSpeed, pull, 0.98);
            say(String.format(Locale.ROOT, "%s: the last %.2f blocks of the fall, begun at %.5f blocks a tick, took %d ticks (free fall %d, under Minecraft's own slowing %d); the whole fall %d ticks (free fall from rest %d)",
                    moon.id(), drop, timedSpeed, took, free, slowed, ticks - letGoAt, fallTicks(DROP, 0, pull, 1)));
            if (Math.abs(took - free) > Math.max(5, 0.08 * free)) fail(moon.id() + ": a fall must take as long as free fall at its pull: " + took + " ticks, " + free + " in free fall (" + slowed + " if slowed as in air)");
            next(JUMP);
        } else if (ticks > timedFrom + 3 * fallTicks(DROP, 0, pull, 1) + 200) {
            fail(moon.id() + ": the player let fall never came down: at Y " + player.getY() + " (the ground at " + s.ground() + "), moving " + player.getDeltaMovement().y + " a tick");
            next(JUMP);
        }
    }
    private static int fallTicks(double drop, double speed, double pull, double keep) {
        int count = 0;
        for (double fallen = 0; fallen < drop - 1.0E-6 && count < 200_000; count++) {
            fallen += speed;
            speed = (speed + pull) * keep;
        }
        return count;
    }

    private static void jump(Minecraft game, CelestialBody moon) {
        var player = game.player;
        double pull = 0.08 * SpaceEnvironment.gravityFactor(moon.surfaceDimension());
        if (ticks == 1) {
            jumpedAt = 0; apexAt = 0;
            if (player.getY() > home.y + 0.6) {
                Place place = places.home();
                CosmosClientSmoke.server(p -> stand(p, moon, place, View.LEVEL, 0, false));
            }
            return;
        }
        double rise = 0;
        int climb = 0;
        for (double speed = 0.42F; speed > 0; speed -= pull, climb++) rise += speed;
        if (jumpedAt == 0) {
            boolean stands = Math.abs(player.getY() - home.y) < 0.6 && Math.abs(player.getDeltaMovement().y) < 0.01 && !player.getAbilities().flying;
            if (ticks > 30 && stands) {
                say(String.format(Locale.ROOT, "%s: standing still on the ground (Y %.2f): on the ground to Minecraft %s, moving %.5f blocks a tick up or down", moon.id(), player.getY(),
                        player.onGround() ? "yes" : "NO", player.getDeltaMovement().y));
                if (!player.onGround()) fail(moon.id() + ": standing still on the ground the player must be on the ground to Minecraft, which lets only those jump and step up: not so (the pull, "
                        + pull + " a tick, is under the 0.003 below which Minecraft stops a creature each tick, so nothing moves them down onto the ground)");
                jumpedAt = ticks;
                jumpFrom = highest = player.getY();
                player.jumpFromGround();
            } else if (ticks > 300) {
                fail(moon.id() + ": the player never stood on the ground for the jump: at " + player.position() + ", moving " + player.getDeltaMovement().y + " a tick");
                endJump();
            }
            return;
        }
        highest = Math.max(highest, player.getY());
        if (apexAt == 0) {
            if (ticks > jumpedAt + 2 && player.getDeltaMovement().y <= 0) {
                apexAt = ticks;
                say(String.format(Locale.ROOT, "%s: a jump rose %.2f blocks in %d ticks (free flight at its pull: %.2f blocks in %d ticks; on Earth 1.25 blocks)", moon.id(), highest - jumpFrom,
                        apexAt - jumpedAt, rise, climb));
                if (Math.abs(highest - jumpFrom - rise) > 0.1 * rise) fail(moon.id() + ": a jump must rise as high as free flight at its pull has it: " + (highest - jumpFrom) + " blocks, " + rise + " wanted");
            } else if (ticks > jumpedAt + 3 * climb + 200) {
                fail(moon.id() + ": a jump never topped out: " + (player.getY() - jumpFrom) + " blocks up, moving " + player.getDeltaMovement().y + " a tick");
                endJump();
            }
            return;
        }
        if (player.onGround()) {
            say(String.format(Locale.ROOT, "%s: the jump came down again %d ticks after its top, %d ticks in all (free flight: %d)", moon.id(), ticks - apexAt, ticks - jumpedAt, 2 * climb));
            endJump();
        } else if (ticks > apexAt + 60 && Math.abs(player.getY() - highest) < 0.05) {
            fail(moon.id() + ": a jump must come down again: the player hangs " + (player.getY() - jumpFrom) + " blocks up, moving " + player.getDeltaMovement().y
                    + " a tick (the pull, " + pull + " a tick, is under the 0.003 below which Minecraft stops a creature each tick)");
            endJump();
        } else if (ticks > apexAt + 3 * climb + 200) {
            fail(moon.id() + ": a jump never came down: " + (player.getY() - jumpFrom) + " blocks up, moving " + player.getDeltaMovement().y + " a tick");
            endJump();
        }
    }
    private static void endJump() {
        CosmosClientSmoke.server(player -> {
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
        next(NIGHT);
    }

    private static void night(Minecraft game, CelestialBody moon, boolean pack) {
        Place place = places.nightFar();
        if (place == null) { next(SATURNSHINE); return; }
        String file = prefix() + moon.id() + "-night.png";
        if (!viewed(game, moon, place, View.LEVEL, file)) return;
        Standing s = standing;
        double ground = ground(shot), tone = tone(s.cover());
        say(String.format(Locale.ROOT, "%s: %s by night away from %s at %.0f north, %.0f east, standing on %s: daylight %.4f (the night's floor %.2f), %.3f of the stars showing,"
                        + " the lightmap's red for open ground %d; the ground in view %.1f of 255 (%.0f%% of its block's own %.0f; by day %.0f%%)", file, moon.id(), planetName(moon), place.lat(), place.lon(),
                on(s.under(), s.cover()), daylight, NIGHT_FLOOR, stars, light, ground, 100 * ground / tone, tone, 100 * dayGround));
        stoodOnIce(game, moon, file);
        if (Math.abs(daylight - NIGHT_FLOOR) > 0.004) fail(file + ": by night away from " + planetName(moon) + " " + moon.id() + "'s light must be the night's floor, " + NIGHT_FLOOR + ": " + daylight);
        if (stars < 0.95) fail(file + ": by night the stars must be out on " + moon.id() + ": " + stars + " of them");
        if (light >= 96) fail(file + ": by night open ground on " + moon.id() + " must be dark: lightmap red " + light);
        if (!pack && (ground > 0.5 * tone || dayGround > 0 && ground / tone > 0.5 * dayGround))
            fail(file + ": by night the ground in view on " + moon.id() + " must be dark: " + ground + " of 255, its block's own " + tone + " (by day " + 100 * dayGround + "% of it)");
        next(SATURNSHINE);
    }

    private static void saturnshine(Minecraft game, CelestialBody moon, boolean pack) {
        Place place = places.nightNear();
        if (place == null) { next(DARK); return; }
        String planet = planetName(moon), file = prefix() + moon.id() + "-" + planet.toLowerCase(Locale.ROOT) + "shine.png";
        if (!viewed(game, moon, place, View.SATURN, file)) return;
        double size = 6.26 * Math.sin(saturnRadius), shine = 0.12 * Math.min(1.5, size * size) * Math.max(0, saturnWay.y) * saturnLit;
        say(String.format(Locale.ROOT, "%s: %s by night under %s at %.0f north, %.0f east: daylight %.4f (the night's floor %.2f; %sshine should add %.4f), %.3f of the stars showing,"
                + " the lightmap's red for open ground %d", file, moon.id(), planet, place.lat(), place.lon(), daylight, NIGHT_FLOOR, planet, shine, stars, light));
        stoodOnIce(game, moon, file);
        saturnSeen(file, moon, pack, "by night");
        if (daylight < NIGHT_FLOOR - 0.001 || daylight > 0.3) fail(file + ": by night under " + planet + " " + moon.id() + "'s light must be the night's floor and " + planet + "'s on top: " + daylight);
        if (shine > 0.002 && daylight < NIGHT_FLOOR + 0.5 * shine) fail(file + ": " + planet + " must light " + moon.id() + "'s night under it (" + planet + "shine): daylight " + daylight + ", some " + (NIGHT_FLOOR + shine) + " wanted");
        if (stars < 0.95) fail(file + ": by night the stars must be out on " + moon.id() + ": " + stars + " of them");
        next(DARK);
    }

    private static void tones(Minecraft game, CelestialBody moon, boolean pack, boolean dark) {
        if (moon != CelestialBodies.IAPETUS || places.dark() == null || places.bright() == null) {
            if (dark && moon == CelestialBodies.IAPETUS) say("iapetus: its two tones are not compared now: no place by day on " + (places.dark() == null ? "its dark ground" : "its bright ground"));
            next(dark ? BRIGHT : UP);
            return;
        }
        Place place = dark ? places.dark() : places.bright();
        String file = dark ? "icy-iapetus-dark.png" : "icy-iapetus-bright.png";
        if (!viewed(game, moon, place, View.DOWN, file)) return;
        Standing s = standing;
        double[] colour = colour(shot, 0.15, 0.45, 0.85, 0.95);
        double mean = (colour[0] + colour[1] + colour[2]) / 3;
        say(String.format(Locale.ROOT, "%s: Iapetus's %s ground by day at %.0f north, %.0f east, standing on %s (%s): daylight %.3f; the ground in view %.0f, %.0f, %.0f of 255 (red, green, blue), %.1f bright",
                file, dark ? "dark" : "bright", place.lat(), place.lon(), on(s.under(), s.cover()), s.region(), daylight, colour[0], colour[1], colour[2], mean));
        stoodOnIce(game, moon, file);
        boolean stood = s.cover().is(dark ? CosmosContent.CASSINI_DUST.get() : CosmosContent.ICE_REGOLITH.get()) && daylight > 0.95;
        if (!stood) fail(file + ": Iapetus's " + (dark ? "dark ground must be Cassini dust" : "bright ground must be ice regolith") + ", in full daylight: " + on(s.under(), s.cover()) + ", daylight " + daylight);
        if (dark) {
            darkColour = colour;
            darkStood = stood;
            next(BRIGHT);
            return;
        }
        if (!pack && stood && darkStood) {
            double darkMean = (darkColour[0] + darkColour[1] + darkColour[2]) / 3;
            say(String.format(Locale.ROOT, "iapetus: its dark ground %.1f bright against its bright ground's %.1f (%.0f%% of it)", darkMean, mean, 100 * darkMean / mean));
            if (darkMean > 0.4 * mean) fail("Iapetus's dark ground must be far darker than its bright ground: " + darkMean + " against " + mean);
            if (darkColour[0] < darkColour[2] + 5) fail("Iapetus's dark ground must be dark brown: " + darkColour[0] + ", " + darkColour[1] + ", " + darkColour[2]);
            if (mean < 100 || Math.abs(colour[0] - colour[2]) > 25) fail("Iapetus's bright ground must be pale grey: " + colour[0] + ", " + colour[1] + ", " + colour[2]);
        }
        next(UP);
    }

    private static void up(Minecraft game, CelestialBody moon) {
        var dimension = moon.surfaceDimension();
        int exit = moon.exitAltitude();
        Vec3 from = home;
        if (ticks == 1) {
            crossAt = 0; arrivedAt = 0; inSpace = false;
            CosmosClientSmoke.server(player -> {
                Vec3 at = new Vec3(from.x, exit - 30, from.z);
                if (!player.level().dimension().equals(dimension)) player.teleportTo(player.server.getLevel(dimension), at.x, at.y, at.z, 0, 0);
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                CosmosClientSmoke.look(player, at, at.add(200, -60, 120));
            });
            return;
        }
        if (crossAt == 0) {
            boolean held = HeldWorlds.held(CelestialBodies.SPACE) != null;
            if (ticks > 60 && CosmosClientSmoke.ready(dimension) && Math.abs(game.player.getY() - (exit - 30)) < 3 && (held || ticks > 400)) {
                crossAt = ticks;
                swaps = HeldWorlds.switches;
                respawns = HeldWorlds.respawns;
                say(String.format(Locale.ROOT, "%s: 30 blocks under its edge of space (Y %d) after %d ticks, space %s in the player's game (%d worlds held); climbing past it", moon.id(), exit, ticks,
                        held ? "held ready" : "NOT held ready", HeldWorlds.heldCount()));
                CosmosClientSmoke.server(player -> CosmosClientSmoke.look(player, new Vec3(from.x, exit + 1, from.z), new Vec3(from.x + 200, exit - 60, from.z + 120)));
            }
            CosmosClientSmoke.require(ticks < 900, "The player never got under " + moon.id() + "'s edge of space: at " + game.player.position() + " in " + game.level.dimension().location());
            return;
        }
        if (arrivedAt == 0) {
            if (CosmosClientSmoke.ready(CelestialBodies.SPACE)) arrivedAt = ticks;
            else if (ticks > crossAt + 600) {
                fail(moon.id() + ": climbing past its edge of space the player must come out in space: still in " + game.level.dimension().location() + " at " + game.player.position());
                next(NEXT);
            }
            return;
        }
        if (ticks == arrivedAt + 60) {
            long time = game.level.getGameTime();
            String slot = SpaceFrame.at(game.player.position()).id();
            double over = moon.distanceToSurface(CosmosClientSmoke.truly(game.player.position(), time), time);
            int swapped = HeldWorlds.switches - swaps, respawned = HeldWorlds.respawns - respawns;
            say(String.format(Locale.ROOT, "%s: up past its edge: in space after %d ticks, in the slot %s, %.1f blocks over the moon (where you leave it: %.1f); %d swap(s) into a world held ready, %d change(s) of world",
                    moon.id(), arrivedAt - crossAt, slot, over, moon.launchClearance(), swapped, respawned));
            inSpace = true;
            if (!slot.equals(moon.id())) fail(moon.id() + ": out of its world the player must be in its own slot of space: " + slot);
            if (Math.abs(over - moon.launchClearance()) > 60) fail(moon.id() + ": out of its world the player must be just over where they left it: " + over + " blocks over it, " + moon.launchClearance() + " wanted");
            if (PlanetShape.round() && !(swapped == 1 && respawned == 0)) fail(moon.id() + ": with realistic planets the way up must be a swap into space held ready: " + swapped + " swaps, " + respawned + " changes of world");
            CosmosClientSmoke.capture(prefix() + moon.id() + "-space.png");
        }
        if (ticks > arrivedAt + 110 && !CosmosClientSmoke.capturing()) next(DOWN);
    }

    private static void down(Minecraft game, CelestialBody moon) {
        if (!inSpace) { next(NEXT); return; }
        int exit = moon.exitAltitude();
        Vec3 from = home;
        if (ticks == 1) {
            landedAt = 0;
            swaps = HeldWorlds.switches;
            respawns = HeldWorlds.respawns;
            boolean held = HeldWorlds.held(moon.surfaceDimension()) != null;
            say(moon.id() + ": going down again, its world " + (held ? "held ready" : "NOT held ready") + " in the player's game");
            CosmosClientSmoke.server(player -> {
                long time = player.level().getGameTime();
                CosmosClientSmoke.lookTrue(player, moon.spacePosition(new Vec3(from.x, exit - 40, from.z), time), moon.spacePosition(new Vec3(from.x + 200, 64, from.z + 120), time));
            });
            return;
        }
        if (ticks > 20 && CosmosClientSmoke.ready(moon.surfaceDimension())) {
            if (landedAt == 0) landedAt = ticks;
            if (ticks < landedAt + 40) return;
            Vec3 at = game.player.position();
            double off = Math.hypot(at.x - from.x, at.z - from.z);
            int swapped = HeldWorlds.switches - swaps, respawned = HeldWorlds.respawns - respawns;
            say(String.format(Locale.ROOT, "%s: down again after %d ticks: at %.1f %.1f %.1f in its world, %.1f blocks from over where the player left; %d swap(s) into a world held ready, %d change(s) of world",
                    moon.id(), landedAt, at.x, at.y, at.z, off, swapped, respawned));
            if (at.y < exit - 80 || at.y > exit) fail(moon.id() + ": the way down must arrive high over its ground, under its edge of space: Y " + at.y);
            if (off > 64) fail(moon.id() + ": the way down must come down over the ground below: " + off + " blocks off");
            if (PlanetShape.round() && !(swapped == 1 && respawned == 0)) fail(moon.id() + ": with realistic planets the way down must be a swap into its world held ready: " + swapped + " swaps, " + respawned + " changes of world");
            next(moon == CelestialBodies.IO ? LAVA : moon == CelestialBodies.EUROPA ? OCEAN : NEXT);
        } else if (ticks > 900) {
            fail(moon.id() + ": put inside its way in, the player must be taken down into its world: still in " + game.level.dimension().location() + " at " + game.player.position());
            next(NEXT);
        }
    }

    private static void lava(Minecraft game, CelestialBody moon, boolean pack) {
        String file = prefix() + "io-pele.png";
        if (ticks == 1) {
            standing = null; shotAt = 0; meshedFor = 0; shot = null;
            CosmosClientSmoke.server(player -> {
                ServerLevel level = player.server.getLevel(moon.surfaceDimension());
                double[] pele = JupiterMoonLandforms.volcano(0);
                Vec3 middle = JupiterMoonGeography.groundOf(JupiterMoonLandforms.IO, pele[0], pele[1]);
                var lake = JupiterMoonGeography.at(JupiterMoonLandforms.IO, middle.x, middle.z);
                Vec3 shore = middle;
                for (int out = 0; out < 2000; out += 2) {
                    var c = JupiterMoonGeography.at(JupiterMoonLandforms.IO, middle.x + out, middle.z);
                    if (Double.isNaN(c.lava()) && c.height() > lake.lava() + 1) { shore = new Vec3(middle.x + out + 3, 0, middle.z); break; }
                }
                level.getChunk((int) Math.floor(shore.x) >> 4, (int) Math.floor(shore.z) >> 4);
                int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(shore.x), (int) Math.floor(shore.z));
                Vec3 at = new Vec3(Math.floor(shore.x) + 0.5, ground + 2, Math.floor(shore.z) + 0.5);
                player.teleportTo(level, at.x, at.y, at.z, 0, 0);
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                CosmosClientSmoke.look(player, at, new Vec3(middle.x, lake.lava() + 25, middle.z));
                level.getChunk((int) Math.floor(middle.x) >> 4, (int) Math.floor(middle.z) >> 4);
                int lavaTop = (int) Math.floor(lake.lava());
                boolean molten = level.getFluidState(new BlockPos((int) Math.floor(middle.x), lavaTop - 1, (int) Math.floor(middle.z))).is(FluidTags.LAVA);
                say(String.format(Locale.ROOT, "io: Pele's lake at %.0f, %.0f, its lava's top Y %d, lava there %s; the player on its shore at %.0f, %.0f, the ground at Y %d", middle.x, middle.z, lavaTop,
                        molten ? "yes" : "NO", at.x, at.z, ground));
                if (!molten) fail("io: Pele's lake must be lava to its top");
                BlockState shoreTop = level.getBlockState(new BlockPos((int) Math.floor(at.x), ground - 1, (int) Math.floor(at.z)));
                standing = new Standing(at, ground, shoreTop, shoreTop, region(moon, at.x, at.z));
            });
            return;
        }
        Standing s = standing;
        if (s == null) { CosmosClientSmoke.require(ticks < 1200, "The player was never put by Pele's lake"); return; }
        if (shotAt == 0) {
            boolean there = CosmosClientSmoke.ready(moon.surfaceDimension()) && game.player.position().distanceTo(s.feet()) < 4 && game.levelRenderer.hasRenderedAllSections();
            meshedFor = there ? meshedFor + 1 : 0;
            if (ticks > 40 && meshedFor > 20 && (chunksRound(game, 4) || ticks > 500)) {
                shotAt = ticks;
                measure(game);
                CosmosClientSmoke.capture(file);
            }
            CosmosClientSmoke.require(ticks < 1500, "The view of Pele's lake never loaded");
            return;
        }
        if (ticks < shotAt + 30 || CosmosClientSmoke.capturing()) return;
        shot = JupiterSmoke.shot(game, file);
        if (shot == null) { CosmosClientSmoke.require(ticks < shotAt + 300, "The shot " + file + " was never read"); return; }
        int plumes = IoPlumes.drawn();
        double[] low = colour(shot, 0.2, 0.55, 0.8, 0.95);
        say(String.format(Locale.ROOT, "%s: plumes drawn %d; the lower view %.0f, %.0f, %.0f of 255 (red, green, blue)", file, plumes, low[0], low[1], low[2]));
        if (plumes < 1) fail(file + ": Io's plumes must be drawn there (Pele's at least)");
        if (!pack && low[0] < low[2] + 10) fail(file + ": Pele's lava lake must glow orange in the view: " + low[0] + ", " + low[1] + ", " + low[2]);
        next(NEXT);
    }

    private static void ocean(Minecraft game, CelestialBody moon) {
        if (ticks == 1) {
            standing = null;
            Vec3 from = home;
            CosmosClientSmoke.server(player -> {
                ServerLevel level = player.server.getLevel(moon.surfaceDimension());
                var column = JupiterMoonGeography.at(JupiterMoonLandforms.EUROPA, from.x, from.z);
                int bottom = (int) Math.ceil(column.iceBottom());
                Vec3 at = new Vec3(Math.floor(from.x) + 0.5, bottom - 30, Math.floor(from.z) + 0.5);
                player.teleportTo(level, at.x, at.y, at.z, 0, 0);
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                CosmosClientSmoke.look(player, at, at.add(100, 40, 30));
                BlockPos foot = BlockPos.containing(at);
                boolean water = level.getFluidState(foot).is(FluidTags.WATER) && level.getFluidState(foot.below(40)).is(FluidTags.WATER);
                boolean ice = level.getBlockState(new BlockPos(foot.getX(), bottom + 1, foot.getZ())).is(CosmosContent.HARD_ICE.get());
                say(String.format(Locale.ROOT, "europa: in its ocean at Y %.0f, the ice's underside at Y %d (%.0f blocks of ice over it), the floor at Y %.0f: water round the player %s, ice over %s",
                        at.y, bottom, column.height() - column.iceBottom(), column.seafloor(), water ? "yes" : "NO", ice ? "yes" : "NO"));
                if (!water) fail("europa: under its ice there must be its ocean");
                if (!ice) fail("europa: over its ocean there must be its ice shell");
                standing = new Standing(at, bottom, level.getBlockState(foot), level.getBlockState(foot), JupiterMoonLandforms.Region.ICE_PLAINS);
            });
            return;
        }
        Standing s = standing;
        if (s == null) { CosmosClientSmoke.require(ticks < 1200, "The player was never put in Europa's ocean"); return; }
        if (ticks == 120) {
            say("europa: in the player's own game, in water: " + game.player.isInWater() + ", at Y " + game.player.getY());
            if (!game.player.isInWater()) fail("europa: in its ocean the player must be in water in their own game");
            CosmosClientSmoke.capture(prefix() + "europa-ocean.png");
        }
        if (ticks > 170 && !CosmosClientSmoke.capturing()) next(NEXT);
    }

    private static boolean jovian(BlockState state) {
        for (var block : List.of(CosmosContent.SULPHUR_REGOLITH, CosmosContent.RED_SULPHUR, CosmosContent.SULPHUR_FROST, CosmosContent.IONIAN_BASALT, CosmosContent.IONIAN_ROCK,
                CosmosContent.STAINED_ICE, CosmosContent.DARK_REGOLITH, CosmosContent.GROOVED_ICE, CosmosContent.CALLISTAN_DUST, CosmosContent.DIRTY_ICE))
            if (state.is(block.get())) return true;
        return IcyMoonsGameTests.icy(state);
    }

    private static double tone(BlockState state) {
        if (state.is(CosmosContent.SULPHUR_REGOLITH.get())) return 149;
        if (state.is(CosmosContent.RED_SULPHUR.get())) return 82;
        if (state.is(CosmosContent.SULPHUR_FROST.get())) return 219;
        if (state.is(CosmosContent.IONIAN_BASALT.get()) || state.is(CosmosContent.CALLISTAN_DUST.get())) return 36;
        if (state.is(CosmosContent.IONIAN_ROCK.get())) return 118;
        if (state.is(CosmosContent.STAINED_ICE.get())) return 98;
        if (state.is(CosmosContent.DARK_REGOLITH.get())) return 61;
        if (state.is(CosmosContent.GROOVED_ICE.get())) return 175;
        if (state.is(CosmosContent.DIRTY_ICE.get())) return 99;
        if (state.is(CosmosContent.CASSINI_DUST.get())) return 35;
        if (state.is(CosmosContent.BRIGHT_ICE.get())) return 235;
        if (state.is(CosmosContent.ICE_REGOLITH.get())) return 202;
        if (state.is(CosmosContent.DUSKY_ICE_REGOLITH.get())) return 141;
        return 144;
    }
    private static double sky(BufferedImage image) {
        List<Double> seen = new ArrayList<>();
        for (int k = 1; k <= 9; k++) {
            double x = image.getWidth() * k / 10.0, y = image.getHeight() * 0.07;
            if (sunAt != null && Math.hypot(x - sunAt[0], y - sunAt[1]) < image.getHeight() * 0.17) continue;
            if (saturnAt != null && Math.hypot(x - saturnAt[0], y - saturnAt[1]) < saturnAt[2] * 3.4 + image.getHeight() * 0.04) continue;
            seen.add(JupiterSmoke.mean(image, new double[] {x, y}, 12));
        }
        return middle(seen);
    }
    private static double ground(BufferedImage image) {
        List<Double> seen = new ArrayList<>();
        for (int k = 2; k <= 8; k++) seen.add(JupiterSmoke.mean(image, new double[] {image.getWidth() * k / 10.0, image.getHeight() * 0.88}, 14));
        return middle(seen);
    }
    private static double middle(List<Double> values) {
        if (values.isEmpty()) return Double.NaN;
        values.sort(null);
        return values.get(values.size() / 2);
    }
    private static double[] colour(BufferedImage image, double left, double top, double right, double bottom) {
        double r = 0, g = 0, b = 0;
        int count = 0;
        for (int y = (int) (image.getHeight() * top); y < image.getHeight() * bottom; y += 3) for (int x = (int) (image.getWidth() * left); x < image.getWidth() * right; x += 3) {
            int rgb = image.getRGB(x, y);
            r += (rgb >> 16) & 255; g += (rgb >> 8) & 255; b += rgb & 255;
            count++;
        }
        return count == 0 ? new double[3] : new double[] {r / count, g / count, b / count};
    }

    private static void next(int to) {
        step = to; ticks = 0;
        System.out.println("COSMOS_SMOKE: " + (jupiter ? "jmw" : "icy moons") + " step " + to + " (" + MOONS.get(moonAt).id() + ")");
    }
    private static void say(String what) { System.out.println("COSMOS_SMOKE: " + (jupiter ? "jmw" : "icy moons") + ": " + what); }
    private static void fail(String what) {
        System.out.println("COSMOS_SMOKE: " + (jupiter ? "jmw" : "icy moons") + ": FAILED: " + what);
        synchronized (FAILURES) { FAILURES.add(what); }
    }
    private IcyMoonsSmoke() {}
}
