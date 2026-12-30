package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.CosmosFog;
import com.beyondthecosmos.client.space.HeldWorlds;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.SpaceScene;
import com.beyondthecosmos.client.space.SpaceSkyRenderer;
import com.beyondthecosmos.client.space.TitanDimensionEffects;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.world.CosmosContent;
import com.beyondthecosmos.world.TitanContent;
import com.beyondthecosmos.world.TitanGeography;
import com.beyondthecosmos.world.TitanLandforms;
import com.beyondthecosmos.world.TitanLandforms.Region;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

final class TitanSmoke {
    private static final CelestialBody TITAN = CelestialBodies.TITAN;
    private static final int PLACES = 0, DAY = 1, NIGHT = 2, HAZE_SATURN = 3, ABOVE = 4, FALL = 5, JUMP = 6, SWIM = 7, BOAT = 8, DUNES = 9, SHORE = 10,
            UP = 11, DOWN = 12, HOME = 13;
    private static final double DROP = 30, OVER_HAZE = 900, NOON = 0.34, NIGHT_LIGHT = 0.02;

    record Place(double lat, double lon, double sun, double saturn, double lit) {
        String say() {
            return String.format(Locale.ROOT, "%.0f north, %.0f east (the Sun %.0f degrees up, Saturn %.0f, %.0f%% of its face lit)", lat, lon,
                    Math.toDegrees(Math.asin(Math.clamp(sun, -1, 1))), Math.toDegrees(Math.asin(Math.clamp(saturn, -1, 1))), 100 * lit);
        }
    }
    private record Places(Place day, Place night, Place saturnSide, Place dunes, Place shoreSea, Place home) {}
    private record Standing(Vec3 feet, int ground, BlockState under, Region region) {}
    private enum View { LEVEL, DOWN, SATURN }

    private static int step = -1, ticks;
    private static final List<String> FAILURES = new ArrayList<>();
    private static volatile Places places;
    private static volatile Standing standing;
    private static int shotAt, meshedFor;
    private static BufferedImage shot;
    private static float daylight, open;
    private static int light;
    private static double[] sunAt, saturnAt;
    private static Vec3 saturnWay = Vec3.ZERO;
    private static double saturnRadius, saturnLit;
    private static double dayGround;
    private static int letGoAt, timedFrom, jumpedAt, apexAt;
    private static double timedY, timedSpeed, jumpFrom, highest;
    private static Vec3 home = Vec3.ZERO;
    private static volatile BlockPos sea;
    private static volatile Boat boat;
    private static volatile String boatSea = "";
    private static volatile int shoreMethane;
    private static int seenAt;
    private static int crossAt, arrivedAt, landedAt, swaps, respawns;
    private static boolean inSpace;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        boolean pack = CosmosClientSmoke.shaderPackRun();
        if (step < 0) {
            if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next(PLACES);
            CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            return false;
        }
        switch (step) {
            case PLACES -> choose(game);
            case DAY -> day(game, pack);
            case NIGHT -> night(game, pack);
            case HAZE_SATURN -> hazeSaturn(game);
            case ABOVE -> above(game, pack);
            case FALL -> fall(game);
            case JUMP -> jump(game);
            case SWIM -> swim(game, pack);
            case BOAT -> boat(game);
            case DUNES -> sight(game, places.dunes(), "titan-dunes.png", "a dune sea", SHORE);
            case SHORE -> shore(game);
            case UP -> up(game);
            case DOWN -> down(game);
            case HOME -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                    player.teleportTo(player.server.overworld(), 4200.5, 300, -1300.5, 0, 0);
                });
                if (ticks > 20 && CosmosClientSmoke.ready(Level.OVERWORLD)) {
                    say(FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES));
                    CosmosClientSmoke.require(FAILURES.isEmpty(), "Titan's world: " + String.join("; ", FAILURES));
                    step = -1; ticks = 0;
                    return true;
                }
                CosmosClientSmoke.require(ticks < 900, "The player never came back to Earth");
            }
            default -> throw new AssertionError("COSMOS_SMOKE: titan: no step " + step);
        }
        return false;
    }

    static boolean walks() { return step == FALL || step == JUMP || step == SWIM || step == BOAT; }

    private static void choose(Minecraft game) {
        if (ticks == 1) {
            places = null;
            double share = SpaceSkyRenderer.sunShare(TITAN, game.level.getGameTime());
            CosmosClientSmoke.server(player -> places = places(player.server.overworld().getGameTime(), share));
            return;
        }
        if (places == null) {
            CosmosClientSmoke.require(ticks < 600, "The places on Titan were never worked out");
            return;
        }
        next(DAY);
    }

    static Place place(double lat, double lon, double time) {
        Vec3 site = IcyMoonsGameTests.surfaceAt(TITAN, lat, lon);
        Vec3 eye = TITAN.spacePosition(new Vec3(site.x, TitanLandforms.SEA_LEVEL + 10, site.z), time);
        Vec3 up = TITAN.frameAt(site.x, site.z, time).up();
        CelestialBody saturn = CelestialBodies.SATURN;
        Vec3 toSaturn = saturn.center(time).subtract(eye).normalize();
        double sun = up.dot(CelestialBodies.moonWorldSurfaceSun(TITAN, site.x, site.z, time).subtract(eye).normalize());
        double lit = (1 - CelestialBodies.sunPosition(time).subtract(saturn.center(time)).normalize().dot(toSaturn)) / 2;
        return new Place(lat, lon, sun, up.dot(toSaturn), lit);
    }
    private static Region open(double lat, double lon) {
        Vec3 site = IcyMoonsGameTests.surfaceAt(TITAN, lat, lon);
        if (Math.abs(site.z) > 6 * TITAN.halfSize() * TITAN.surfaceScale() || Math.abs(site.x) > 29_000_000) return null;
        Region region = TitanGeography.at(site.x, site.z).region();
        if (region != Region.PLAINS && region != Region.DUNES && region != Region.PEBBLES && region != Region.XANADU) return null;
        for (int dx = -40; dx <= 40; dx += 40) for (int dz = -40; dz <= 40; dz += 40)
            if (TitanGeography.at(site.x + dx, site.z + dz).region() != region) return null;
        return region;
    }
    private static final double[][] SEAS = {{71, TitanLandforms.west(302)}, {79, TitanLandforms.west(248)}, {85, TitanLandforms.west(339)}, {-72, TitanLandforms.west(183)}};
    private static final String[] SEA_NAMES = {"Kraken Mare", "Ligeia Mare", "Punga Mare", "Ontario Lacus"};
    private static String seaName(Place p) {
        for (int k = 0; k < SEAS.length; k++) if (SEAS[k][0] == p.lat() && SEAS[k][1] == p.lon()) return SEA_NAMES[k];
        return "a sea";
    }
    private static BlockPos litSea() {
        Place lit = places == null ? null : places.shoreSea();
        return lit == null ? null : TitanGameTests.find(lit.lat(), lit.lon(), Region.SEA, 1.0);
    }
    private static Places places(double time, double sunShare) {
        Place day = null, night = null, side = null, dunes = null;
        for (double lat : new double[] {0, 10, -10, 20, -20, 30, -30, 40, -40}) for (double lon = -180; lon < 180; lon += 5) {
            Region region = open(lat, lon);
            if (region == null) continue;
            Place p = place(lat, lon, time);
            if (p.sun() >= 0.3 && (day == null || p.sun() > day.sun())) day = p;
            if (p.sun() <= -0.3 && (night == null || p.sun() < night.sun())) night = p;
            if (Math.abs(lat) <= 30 && p.saturn() >= 0.5 && (side == null || p.saturn() > side.saturn())) side = p;
            if (region == Region.DUNES && p.sun() >= 0.25 && (dunes == null || p.sun() > dunes.sun())) dunes = p;
        }
        Place shoreSea = null;
        for (double[] s : SEAS) {
            Place p = place(s[0], s[1], time);
            if (p.sun() >= 0.1 && (shoreSea == null || p.sun() > shoreSea.sun())) shoreSea = p;
        }
        say(String.format(Locale.ROOT, "titan at game time %.0f: %.0f%% of the Sun shows past Saturn", time, 100 * sunShare));
        if (sunShare < 0.999) {
            say("Titan is in Saturn's shadow now: no day anywhere on it, so its day views and sights are left out");
            day = null; dunes = null; shoreSea = null;
        }
        say("titan by day: " + (day == null ? "no place" : day.say()));
        say("titan by night: " + (night == null ? "no place" : night.say()));
        say("titan on Saturn's side: " + (side == null ? "no place" : side.say()));
        say("titan's dunes by day: " + (dunes == null ? "no place" : dunes.say()) + "; a sea by day: " + (shoreSea == null ? "none" : shoreSea.say()));
        Place home = day != null ? day : night != null ? night : place(0, 0, time);
        return new Places(day, night, side, dunes, shoreSea, home);
    }

    private static void stand(ServerPlayer player, Place place, View view, double lift, boolean flying) {
        ServerLevel level = player.server.getLevel(TITAN.surfaceDimension());
        Vec3 site = IcyMoonsGameTests.surfaceAt(TITAN, place.lat(), place.lon());
        int x = (int) Math.floor(site.x), z = (int) Math.floor(site.z), bestX = x, bestZ = z;
        double best = -1.0E9;
        for (int dx = -12; dx <= 12; dx += 2) for (int dz = -12; dz <= 12; dz += 2) {
            double height = TitanGeography.at(x + dx, z + dz).height();
            if (height > best) { best = height; bestX = x + dx; bestZ = z + dz; }
        }
        level.getChunk(bestX >> 4, bestZ >> 4);
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, bestX, bestZ);
        Vec3 feet = new Vec3(bestX + 0.5, ground, bestZ + 0.5);
        long time = level.getGameTime();
        var frame = TITAN.frameAt(feet.x, feet.z, time);
        Vec3 eye = TITAN.spacePosition(feet.add(0, player.getEyeHeight(), 0), time);
        Vec3 sun = frame.toSurface(CelestialBodies.moonWorldSurfaceSun(TITAN, feet.x, feet.z, time).subtract(eye).normalize());
        Vec3 saturn = frame.toSurface(CelestialBodies.SATURN.center(time).subtract(eye).normalize());
        Vec3 look = switch (view) {
            case LEVEL -> clearOf(sun, saturn, Math.toRadians(8));
            case DOWN -> clearOf(sun, saturn, Math.toRadians(-22));
            case SATURN -> saturn;
        };
        Vec3 at = feet.add(0, lift, 0);
        player.teleportTo(level, at.x, at.y, at.z, 0, 0);
        player.getAbilities().flying = flying;
        player.onUpdateAbilities();
        CosmosClientSmoke.look(player, at, at.add(look.scale(100)));
        BlockState under = level.getBlockState(new BlockPos(bestX, ground - 1, bestZ));
        Region region = TitanGeography.at(bestX, bestZ).region();
        say(String.format(Locale.ROOT, "titan: the player put at %d, %d, the ground there at Y %d (%s, %s)%s; the Sun %.0f degrees up there, Saturn %.0f", bestX, bestZ, ground,
                under.getBlock(), region, lift > 0 ? String.format(Locale.ROOT, ", %.0f blocks over it", lift) : "", Math.toDegrees(Math.asin(Math.clamp(sun.y, -1, 1))),
                Math.toDegrees(Math.asin(Math.clamp(saturn.y, -1, 1)))));
        standing = new Standing(feet, ground, under, region);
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

    private static boolean viewed(Minecraft game, Consumer<ServerPlayer> put, String file) {
        if (ticks == 1) {
            standing = null; shotAt = 0; meshedFor = 0; shot = null;
            CosmosClientSmoke.server(put);
            return false;
        }
        Standing s = standing;
        if (s == null) {
            CosmosClientSmoke.require(ticks < 1200, "The player was never put on Titan for " + file);
            return false;
        }
        if (shotAt == 0) {
            boolean there = CosmosClientSmoke.ready(TITAN.surfaceDimension()) && game.player.position().distanceTo(s.feet()) < 3 + Math.max(0, game.player.getY() - s.feet().y)
                    && game.levelRenderer.hasRenderedAllSections();
            meshedFor = there ? meshedFor + 1 : 0;
            if (ticks > 40 && meshedFor > 20 && (chunksRound(game, 4) || ticks > 500)) {
                shotAt = ticks;
                measure(game);
                CosmosClientSmoke.capture(file);
            }
            CosmosClientSmoke.require(ticks < 1500, "The view on Titan for " + file + " never loaded: the player at " + game.player.position() + " in "
                    + game.level.dimension().location() + ", wanted at " + s.feet());
            return false;
        }
        if (ticks < shotAt + 30 || CosmosClientSmoke.capturing()) return false;
        shot = JupiterSmoke.shot(game, file);
        CosmosClientSmoke.require(shot != null || ticks < shotAt + 300, "The shot " + file + " was never read");
        return shot != null;
    }
    private static boolean viewed(Minecraft game, Place place, View view, double lift, String file) {
        return viewed(game, player -> stand(player, place, view, lift, true), file);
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
        CelestialBody saturn = CelestialBodies.SATURN;
        Vec3 toSaturn = saturn.center(time).subtract(scene.observerPosition());
        saturnWay = scene.directionToLocal(toSaturn.normalize());
        saturnRadius = Math.asin(Math.min(1, saturn.halfSize() / toSaturn.length()));
        saturnLit = (1 - CelestialBodies.sunPosition(time).subtract(saturn.center(time)).normalize().dot(toSaturn.normalize())) / 2;
        sunAt = onScreen(game, scene.directionToLocal(scene.sunDirection()), Math.toRadians(1));
        saturnAt = onScreen(game, saturnWay, saturnRadius);
        daylight = TitanDimensionEffects.daylight(game.level, 0);
        open = TitanDimensionEffects.sunsDrawn;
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
    private static boolean titanic(BlockState state) {
        return state.is(TitanContent.ORGANIC_SAND.get()) || state.is(TitanContent.ICE_PEBBLES.get()) || state.is(TitanContent.THOLIN_MUD.get())
                || state.is(TitanContent.XANADU_ICE.get()) || state.is(CosmosContent.HARD_ICE.get());
    }
    private static double tone(BlockState state) {
        if (state.is(TitanContent.ORGANIC_SAND.get())) return 62;
        if (state.is(TitanContent.ICE_PEBBLES.get())) return 113;
        if (state.is(TitanContent.THOLIN_MUD.get())) return 33;
        if (state.is(TitanContent.XANADU_ICE.get())) return 192;
        return 143;
    }
    private static void stoodOnTitan(Minecraft game, String where) {
        Standing s = standing;
        if (!game.level.dimension().equals(TITAN.surfaceDimension())) fail(where + ": the player must be in Titan's own world: in " + game.level.dimension().location());
        if (!titanic(s.under())) fail(where + ": the player must stand on one of Titan's own blocks: " + s.under());
        if (Math.abs(game.player.getY() - s.ground()) > 0.5) fail(where + ": the player must stand on the ground (Y " + s.ground() + "): at Y " + game.player.getY());
    }

    private static void day(Minecraft game, boolean pack) {
        Place place = places.day();
        if (place == null) { next(NIGHT); return; }
        String file = "titan-day.png";
        if (!viewed(game, place, View.LEVEL, 0, file)) return;
        Standing s = standing;
        double[] sky = sky(shot);
        double ground = ground(shot), tone = tone(s.under());
        say(String.format(Locale.ROOT, "%s: by day at %.0f north, %.0f east, standing on %s (%s): daylight %.3f (noon in the haze %.2f), the sky drawn %.3f open, the lightmap's red for open ground %d;"
                        + " the sky away from the Sun %.0f, %.0f, %.0f of 255 (red, green, blue), the ground in view %.1f (%.0f%% of its block's own %.0f)", file, place.lat(), place.lon(),
                s.under().getBlock(), s.region(), daylight, NOON, open, light, sky[0], sky[1], sky[2], ground, 100 * ground / tone, tone));
        stoodOnTitan(game, file);
        if (daylight < 0.25 || daylight > NOON + 0.02) fail(file + ": by day in Titan's haze the daylight must be the haze's, dim: " + daylight + " (some " + NOON + " wanted)");
        if (open > 0.001) fail(file + ": in the haze nothing of space may be drawn (no Sun's disc, no stars, no Saturn): the sky drawn " + open + " open");
        if (light < 60) fail(file + ": by day open ground on Titan must be lit: lightmap red " + light);
        if (!pack) {
            if (Double.isNaN(sky[0])) say(file + ": no sky clear of the Sun in this view; its colour is not judged");
            else if (!(sky[0] > 50 && sky[0] > 1.2 * sky[1] && sky[1] > 1.3 * sky[2])) fail(file + ": by day Titan's sky must be its orange haze: " + sky[0] + ", " + sky[1] + ", " + sky[2]);
            if (ground < 0.15 * tone) fail(file + ": the ground in view on Titan must be lit by day: " + ground + " of 255, its block's own " + tone);
        }
        dayGround = ground / tone;
        next(NIGHT);
    }

    private static void night(Minecraft game, boolean pack) {
        Place place = places.night();
        if (place == null) { next(HAZE_SATURN); return; }
        String file = "titan-night.png";
        if (!viewed(game, place, View.LEVEL, 0, file)) return;
        Standing s = standing;
        double[] sky = sky(shot);
        double ground = ground(shot), tone = tone(s.under());
        say(String.format(Locale.ROOT, "%s: by night at %.0f north, %.0f east, standing on %s: daylight %.4f (the night's %.2f), the sky drawn %.3f open, the lightmap's red for open ground %d;"
                        + " the sky %.0f, %.0f, %.0f of 255, the ground in view %.1f (%.0f%% of its block's own %.0f; by day %.0f%%)", file, place.lat(), place.lon(), s.under().getBlock(),
                daylight, NIGHT_LIGHT, open, light, sky[0], sky[1], sky[2], ground, 100 * ground / tone, tone, 100 * dayGround));
        stoodOnTitan(game, file);
        if (Math.abs(daylight - NIGHT_LIGHT) > 0.01) fail(file + ": by night Titan's light must be the night's, " + NIGHT_LIGHT + ": " + daylight);
        if (open > 0.001) fail(file + ": in the haze no stars may show by night either: the sky drawn " + open + " open");
        if (light >= 110) fail(file + ": by night open ground on Titan must be dark: lightmap red " + light);
        if (!pack) {
            if (!Double.isNaN(sky[0]) && (sky[0] + sky[1] + sky[2]) / 3 > 20) fail(file + ": by night Titan's sky must be dark: " + sky[0] + ", " + sky[1] + ", " + sky[2]);
            if (ground > 0.5 * tone || dayGround > 0 && ground / tone > 0.6 * dayGround)
                fail(file + ": by night the ground in view on Titan must be dark: " + ground + " of 255, its block's own " + tone + " (by day " + 100 * dayGround + "% of it)");
        }
        next(HAZE_SATURN);
    }

    private static void hazeSaturn(Minecraft game) {
        Place place = places.saturnSide();
        if (place == null) { say("no place on Saturn's side with Saturn well up now: its views are left out"); next(FALL); return; }
        String file = "titan-haze-saturn.png";
        if (!viewed(game, place, View.SATURN, 0, file)) return;
        say(String.format(Locale.ROOT, "%s: looking up at Saturn through the haze (%.0f degrees up, %.0f%% of its face lit): daylight %.3f, the sky drawn %.3f open", file,
                Math.toDegrees(Math.asin(Math.clamp(saturnWay.y, -1, 1))), 100 * saturnLit, daylight, open));
        stoodOnTitan(game, file);
        if (open > 0.001) fail(file + ": from Titan's ground Saturn must not be drawn through the haze: the sky drawn " + open + " open");
        next(ABOVE);
    }

    private static void above(Minecraft game, boolean pack) {
        Place place = places.saturnSide();
        String file = "titan-above-haze.png";
        if (!viewed(game, player -> {
            stand(player, place, View.SATURN, 0, true);
            Standing s = standing;
            Vec3 at = new Vec3(s.feet().x, OVER_HAZE, s.feet().z);
            player.teleportTo(player.serverLevel(), at.x, at.y, at.z, 0, 0);
            long time = player.level().getGameTime();
            Vec3 eye = TITAN.spacePosition(at.add(0, player.getEyeHeight(), 0), time);
            Vec3 saturn = TITAN.frameAt(at.x, at.z, time).toSurface(CelestialBodies.SATURN.center(time).subtract(eye).normalize());
            CosmosClientSmoke.look(player, at, at.add(saturn.scale(100)));
            standing = new Standing(at, s.ground(), s.under(), s.region());
        }, file)) return;
        double most = saturnAt == null ? 0 : JupiterSmoke.most(shot, saturnAt, Math.max(4, saturnAt[2] * 1.1));
        boolean inView = saturnAt != null && saturnAt[0] > 0 && saturnAt[1] > 0 && saturnAt[0] < shot.getWidth() && saturnAt[1] < shot.getHeight();
        say(String.format(Locale.ROOT, "%s: at Y %.0f over the haze's top (Y %.0f): the sky drawn %.3f open, daylight %.3f; Saturn %.1f degrees up, %.1f degrees across, %.0f%% of its face lit; %s, its brightest %.1f of 255",
                file, game.player.getY(), TitanDimensionEffects.HAZE_TOP, open, daylight, Math.toDegrees(Math.asin(Math.clamp(saturnWay.y, -1, 1))), Math.toDegrees(2 * saturnRadius), 100 * saturnLit,
                saturnAt == null ? "behind the view" : String.format(Locale.ROOT, "at %.0f, %.0f of the view, %.0f px in radius", saturnAt[0], saturnAt[1], saturnAt[2]), most));
        if (open < 0.6) fail(file + ": over the haze the sky must open toward space: drawn " + open + " open");
        if (!inView) fail(file + ": looking at Saturn over the haze it must be in the view");
        else if (!pack && saturnLit >= 0.1 && most < 30) fail(file + ": over the haze something bright must be drawn where Saturn stands: " + most + " of 255");
        next(FALL);
    }

    private static void fall(Minecraft game) {
        var player = game.player;
        var dimension = TITAN.surfaceDimension();
        double pull = 0.08 * SpaceEnvironment.gravityFactor(dimension);
        if (ticks == 1) {
            standing = null; letGoAt = 0; timedFrom = 0;
            player.getAbilities().flying = false;
            Place place = places.home();
            CosmosClientSmoke.server(p -> stand(p, place, View.LEVEL, DROP, false));
            return;
        }
        Standing s = standing;
        if (s == null) {
            CosmosClientSmoke.require(ticks < 1200, "The player was never lifted over Titan's ground");
            return;
        }
        home = s.feet();
        if (letGoAt == 0) {
            player.setDeltaMovement(Vec3.ZERO);
            boolean there = CosmosClientSmoke.ready(dimension) && Math.abs(player.getX() - s.feet().x) < 1 && Math.abs(player.getZ() - s.feet().z) < 1
                    && player.getY() > s.feet().y + DROP - 4 && !player.getAbilities().flying && game.level.getChunkSource().hasChunk(player.getBlockX() >> 4, player.getBlockZ() >> 4);
            if (there) {
                letGoAt = ticks;
                say(String.format(Locale.ROOT, "titan: let go at rest %.1f blocks over the ground (Y %d), its pull %.6f blocks a tick each tick (%.4f of Earth's); the player's own gravity %.6f",
                        player.getY() - s.ground(), s.ground(), pull, pull / 0.08, player.getAttributeValue(Attributes.GRAVITY)));
            } else if (ticks > 900) {
                fail("titan: the player was never let go over the ground: at " + player.position() + ", flying " + player.getAbilities().flying);
                next(JUMP);
            }
            return;
        }
        if (timedFrom == 0) {
            if (ticks < letGoAt + 40) return;
            double down = -player.getDeltaMovement().y, free = 40 * pull, slowed = 49 * pull * (1 - Math.pow(0.98, 40));
            say(String.format(Locale.ROOT, "titan: 40 ticks after being let go the player falls at %.5f blocks a tick (under Minecraft's own air %.5f, free fall %.5f), %.2f blocks down",
                    down, slowed, free, s.feet().y + DROP - player.getY()));
            if (Math.abs(down / slowed - 1) > 0.15 || down > 0.9 * free) fail("titan: in its thick air a fall must go as Minecraft's own air has it, not freely: " + down + " blocks a tick, " + slowed + " wanted, free fall " + free);
            timedFrom = ticks;
            timedY = player.getY();
            timedSpeed = -player.getDeltaMovement().y;
            return;
        }
        if (player.onGround()) {
            double drop = timedY - player.getY();
            int took = ticks - timedFrom, slowed = fallTicks(drop, timedSpeed, pull, 0.98), free = fallTicks(drop, timedSpeed, pull, 1);
            say(String.format(Locale.ROOT, "titan: the last %.2f blocks of the fall, begun at %.5f blocks a tick, took %d ticks (under Minecraft's own air %d, free fall %d); the whole fall %d ticks",
                    drop, timedSpeed, took, slowed, free, ticks - letGoAt));
            if (Math.abs(took - slowed) > Math.max(5, 0.08 * slowed)) fail("titan: a fall must take as long as Minecraft's own air has it at Titan's pull: " + took + " ticks, " + slowed + " wanted (" + free + " in free fall)");
            next(JUMP);
        } else if (ticks > timedFrom + 3 * fallTicks(DROP, 0, pull, 0.98) + 200) {
            fail("titan: the player let fall never came down: at Y " + player.getY() + " (the ground at " + s.ground() + "), moving " + player.getDeltaMovement().y + " a tick");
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

    private static void jump(Minecraft game) {
        var player = game.player;
        double pull = 0.08 * SpaceEnvironment.gravityFactor(TITAN.surfaceDimension());
        if (ticks == 1) {
            jumpedAt = 0; apexAt = 0;
            if (player.getY() > home.y + 0.6) {
                Place place = places.home();
                CosmosClientSmoke.server(p -> stand(p, place, View.LEVEL, 0, false));
            }
            return;
        }
        double rise = 0;
        int climb = 0;
        for (double speed = 0.42F; speed > 0; climb++) { rise += speed; speed = (speed - pull) * 0.98; }
        if (jumpedAt == 0) {
            boolean stands = Math.abs(player.getY() - home.y) < 0.6 && Math.abs(player.getDeltaMovement().y) < 0.02 && !player.getAbilities().flying;
            if (ticks > 30 && stands) {
                if (!player.onGround()) fail("titan: standing still on the ground the player must be on the ground to Minecraft");
                jumpedAt = ticks;
                jumpFrom = highest = player.getY();
                player.jumpFromGround();
            } else if (ticks > 300) {
                fail("titan: the player never stood on the ground for the jump: at " + player.position() + ", moving " + player.getDeltaMovement().y + " a tick");
                endJump();
            }
            return;
        }
        highest = Math.max(highest, player.getY());
        if (apexAt == 0) {
            if (ticks > jumpedAt + 2 && player.getDeltaMovement().y <= 0) {
                apexAt = ticks;
                say(String.format(Locale.ROOT, "titan: a jump rose %.2f blocks in %d ticks (at its pull, slowed by its air: %.2f blocks in %d ticks; on Earth 1.25 blocks)", highest - jumpFrom,
                        apexAt - jumpedAt, rise, climb));
                if (Math.abs(highest - jumpFrom - rise) > 0.1 * rise) fail("titan: a jump must rise as high as Titan's pull and air have it: " + (highest - jumpFrom) + " blocks, " + rise + " wanted");
            } else if (ticks > jumpedAt + 3 * climb + 200) {
                fail("titan: a jump never topped out: " + (player.getY() - jumpFrom) + " blocks up");
                endJump();
            }
            return;
        }
        if (player.onGround()) {
            say(String.format(Locale.ROOT, "titan: the jump came down again %d ticks after its top, %d ticks in all", ticks - apexAt, ticks - jumpedAt));
            endJump();
        } else if (ticks > apexAt + 4 * climb + 200) {
            fail("titan: a jump never came down: " + (player.getY() - jumpFrom) + " blocks up, moving " + player.getDeltaMovement().y + " a tick");
            endJump();
        }
    }
    private static void endJump() {
        CosmosClientSmoke.server(player -> {
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
        next(SWIM);
    }

    private static BlockPos kraken() {
        return TitanGameTests.find(71, TitanLandforms.west(302), Region.SEA, 1.0);
    }

    private static void swim(Minecraft game, boolean pack) {
        String file = "titan-swim.png";
        if (ticks == 1) {
            standing = null; seenAt = 0; shot = null; shotAt = 0;
            game.player.getAbilities().flying = false;
            CosmosClientSmoke.server(player -> {
                BlockPos at = kraken();
                if (at == null) { fail("titan: Kraken Mare was never found"); standing = new Standing(Vec3.ZERO, 0, null, Region.SEA); return; }
                sea = at;
                ServerLevel level = player.server.getLevel(TITAN.surfaceDimension());
                level.getChunk(at.getX() >> 4, at.getZ() >> 4);
                Vec3 feet = new Vec3(at.getX() + 0.5, TitanLandforms.SEA_LEVEL - 6, at.getZ() + 0.5);
                player.teleportTo(level, feet.x, feet.y, feet.z, 0, 0);
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
                CosmosClientSmoke.look(player, feet, feet.add(100, 0, 30));
                int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR, at.getX(), at.getZ());
                boolean liquid = level.getFluidState(BlockPos.containing(feet)).is(TitanContent.METHANE.get());
                say(String.format(Locale.ROOT, "titan: in Kraken Mare at %d, %d, Y %.0f: its floor at Y %d, its top at Y %d; liquid methane there %s", at.getX(), at.getZ(), feet.y, floor,
                        TitanLandforms.SEA_LEVEL - 1, liquid ? "yes" : "NO"));
                if (!liquid) fail("titan: Kraken Mare must be liquid methane 6 blocks under its top");
                standing = new Standing(feet, floor, level.getBlockState(BlockPos.containing(feet)), Region.SEA);
            });
            return;
        }
        Standing s = standing;
        if (s == null) { CosmosClientSmoke.require(ticks < 1200, "The player was never put in Kraken Mare"); return; }
        if (s.under() == null) { next(BOAT); return; }
        if (seenAt == 0) {
            if (ticks > 60 && CosmosClientSmoke.ready(TITAN.surfaceDimension()) && game.player.position().distanceTo(s.feet()) < 12 && game.levelRenderer.hasRenderedAllSections()) {
                seenAt = ticks;
                var camera = game.gameRenderer.getMainCamera();
                boolean in = game.player.isInFluidType(TitanContent.METHANE_TYPE.get()), eyes = game.player.isEyeInFluidType(TitanContent.METHANE_TYPE.get());
                boolean murk = CosmosFog.inLiquid(camera, game.level);
                say(String.format(Locale.ROOT, "titan: in the player's own game at Y %.2f: in liquid methane %s, eyes in it %s, the camera under its top %s; swimming %s, in water to Minecraft %s",
                        game.player.getY(), in, eyes, murk, game.player.isSwimming(), game.player.isInWater()));
                if (!in || !eyes) fail("titan: in Kraken Mare the player must be in liquid methane in their own game, eyes and all: in " + in + ", eyes " + eyes);
                if (!murk) fail("titan: under the methane the camera must be taken as in a liquid, so the haze gives way to the methane's own murk");
                CosmosClientSmoke.capture(file);
            }
            CosmosClientSmoke.require(ticks < 1500, "The player never came into Kraken Mare in their own game: at " + game.player.position());
            return;
        }
        if (ticks < seenAt + 30 || CosmosClientSmoke.capturing()) return;
        shot = JupiterSmoke.shot(game, file);
        if (shot == null) { CosmosClientSmoke.require(ticks < seenAt + 300, "The shot " + file + " was never read"); return; }
        double[] middle = colour(shot, 0.25, 0.3, 0.75, 0.7);
        double mean = (middle[0] + middle[1] + middle[2]) / 3;
        say(String.format(Locale.ROOT, "%s: under the methane the view %.0f, %.0f, %.0f of 255 (red, green, blue), %.1f bright", file, middle[0], middle[1], middle[2], mean));
        if (!pack && !(mean < 70 && middle[0] >= middle[2] + 4)) fail(file + ": under Titan's methane the view must be its dark amber murk, not the haze: " + middle[0] + ", " + middle[1] + ", " + middle[2]);
        next(BOAT);
    }

    private static void boat(Minecraft game) {
        if (ticks == 1) {
            boat = null; seenAt = 0;
            CosmosClientSmoke.server(player -> {
                BlockPos lit = litSea();
                BlockPos at = lit != null ? lit : sea != null ? sea : kraken();
                boatSea = lit != null ? seaName(places.shoreSea()) + ", lit now," : "Kraken Mare";
                if (at == null) { fail("titan: no sea for the boat"); return; }
                ServerLevel level = player.server.getLevel(TITAN.surfaceDimension());
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
                Boat made = new Boat(level, at.getX() + 0.5, TitanLandforms.SEA_LEVEL + 0.2, at.getZ() + 0.5);
                level.addFreshEntity(made);
                player.teleportTo(level, at.getX() + 0.5, TitanLandforms.SEA_LEVEL + 1, at.getZ() + 0.5, 0, 0);
                player.startRiding(made, true);
                boat = made;
            });
            return;
        }
        Boat b = boat;
        if (b == null) {
            if (ticks > 600) { fail("titan: the boat was never put on the sea"); next(DUNES); }
            return;
        }
        if (seenAt == 0) {
            if (ticks > 20 && game.player.getVehicle() instanceof Boat) {
                seenAt = ticks;
                CosmosClientSmoke.server(player -> CosmosClientSmoke.look(player, player.getEyePosition(), player.getEyePosition().add(100, -4, 30)));
            }
            CosmosClientSmoke.require(ticks < 900, "The player was never in the boat in their own game");
            return;
        }
        if (ticks == seenAt + 60) {
            double y = b.getY();
            say(String.format(Locale.ROOT, "titan: a boat on %s at %.0f, %.0f with the player in it, after %d ticks: at Y %.2f (the methane's top Y %d), in a fluid %s; in the player's game in it %s",
                    boatSea, b.getX(), b.getZ(), b.tickCount, y, TitanLandforms.SEA_LEVEL, b.isInFluidType(), game.player.getVehicle() instanceof Boat));
            if (!(y > TitanLandforms.SEA_LEVEL - 1.2 && y < TitanLandforms.SEA_LEVEL + 0.8)) fail("titan: a boat must ride on Titan's seas: at Y " + y);
            CosmosClientSmoke.capture("titan-boat.png");
        }
        if (ticks > seenAt + 100 && !CosmosClientSmoke.capturing()) {
            CosmosClientSmoke.server(player -> {
                player.stopRiding();
                b.discard();
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
            });
            next(DUNES);
        }
    }

    private static void sight(Minecraft game, Place place, String file, String what, int then) {
        if (place == null) { say(what + ": not in daylight now; no picture"); next(then); return; }
        if (!viewed(game, place, View.LEVEL, 2, file)) return;
        say(String.format(Locale.ROOT, "%s: %s at %.0f north, %.0f east (%s): daylight %.3f", file, what, place.lat(), place.lon(), standing.region(), daylight));
        if (!titanic(standing.under())) fail(file + ": " + what + " must be Titan's own ground: " + standing.under());
        next(then);
    }

    private static void shore(Minecraft game) {
        Place sea = places.shoreSea();
        if (sea == null) { say("a sea's shore: none in daylight now; no picture"); next(UP); return; }
        String file = "titan-shore.png";
        if (!viewed(game, player -> {
            ServerLevel level = player.server.getLevel(TITAN.surfaceDimension());
            BlockPos wet = TitanGameTests.find(sea.lat(), sea.lon(), Region.SEA, 1.0);
            Vec3 middle = wet != null ? new Vec3(wet.getX() + 0.5, 0, wet.getZ() + 0.5) : IcyMoonsGameTests.surfaceAt(TITAN, sea.lat(), sea.lon());
            int out = 0;
            while (out < 4000) {
                var c = TitanGeography.at(middle.x + out, middle.z + out * 0.3);
                if (c.region() != Region.SEA && c.region() != Region.LAKE) break;
                out += 2;
            }
            Vec3 shoreAt = new Vec3(middle.x + out + 2, 0, middle.z + (out + 2) * 0.3);
            level.getChunk((int) Math.floor(shoreAt.x) >> 4, (int) Math.floor(shoreAt.z) >> 4);
            int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(shoreAt.x), (int) Math.floor(shoreAt.z));
            Vec3 at = new Vec3(Math.floor(shoreAt.x) + 0.5, ground + 2, Math.floor(shoreAt.z) + 0.5);
            Vec3 back = new Vec3(middle.x - at.x, 0, middle.z - at.z).normalize();
            int methane = 0;
            for (int d = 4; d < 60; d++) {
                BlockPos p = BlockPos.containing(at.x + back.x * d, TitanLandforms.SEA_LEVEL - 1, at.z + back.z * d);
                level.getChunk(p.getX() >> 4, p.getZ() >> 4);
                if (level.getFluidState(p).is(TitanContent.METHANE.get())) methane++;
            }
            shoreMethane = methane;
            player.teleportTo(level, at.x, at.y, at.z, 0, 0);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            CosmosClientSmoke.look(player, at, new Vec3(at.x + back.x * 60, TitanLandforms.SEA_LEVEL - 6, at.z + back.z * 60));
            say(String.format(Locale.ROOT, "titan: on the shore of %s at %.0f, %.0f (ground Y %d), %d blocks out from a column deep in it, looking back out over it: %d of 56 columns 4 to 60 blocks out liquid methane",
                    seaName(sea), at.x, at.z, ground, out, methane));
            standing = new Standing(at, ground, level.getBlockState(new BlockPos((int) Math.floor(at.x), ground - 1, (int) Math.floor(at.z))), TitanGeography.at(at.x, at.z).region());
        }, file)) return;
        say(String.format(Locale.ROOT, "%s: %s from its shore at %s (%s): daylight %.3f", file, seaName(sea), sea.say(), standing.region(), daylight));
        if (shoreMethane < 40) fail(file + ": from the shore the view must look out over " + seaName(sea) + ": only " + shoreMethane + " of 56 columns toward it are liquid methane");
        next(UP);
    }

    private static void up(Minecraft game) {
        var dimension = TITAN.surfaceDimension();
        int exit = TITAN.exitAltitude();
        Vec3 from = home;
        if (ticks == 1) {
            crossAt = 0; arrivedAt = 0; inSpace = false;
            CosmosClientSmoke.server(player -> {
                Vec3 at = new Vec3(from.x, exit - 30, from.z);
                if (!player.level().dimension().equals(dimension)) player.teleportTo(player.server.getLevel(dimension), at.x, at.y, at.z, 0, 0);
                else player.teleportTo(at.x, at.y, at.z);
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
                say(String.format(Locale.ROOT, "titan: 30 blocks under its edge of space (Y %d) after %d ticks, space %s in the player's game (%d worlds held); climbing past it", exit, ticks,
                        held ? "held ready" : "NOT held ready", HeldWorlds.heldCount()));
                CosmosClientSmoke.server(player -> CosmosClientSmoke.look(player, new Vec3(from.x, exit + 1, from.z), new Vec3(from.x + 200, exit - 60, from.z + 120)));
            }
            CosmosClientSmoke.require(ticks < 900, "The player never got under Titan's edge of space: at " + game.player.position() + " in " + game.level.dimension().location());
            return;
        }
        if (arrivedAt == 0) {
            if (CosmosClientSmoke.ready(CelestialBodies.SPACE)) arrivedAt = ticks;
            else if (ticks > crossAt + 600) {
                fail("titan: climbing past its edge of space the player must come out in space: still in " + game.level.dimension().location() + " at " + game.player.position());
                next(HOME);
            }
            return;
        }
        if (ticks == arrivedAt + 60) {
            long time = game.level.getGameTime();
            String slot = SpaceFrame.at(game.player.position()).id();
            double over = TITAN.distanceToSurface(CosmosClientSmoke.truly(game.player.position(), time), time);
            int swapped = HeldWorlds.switches - swaps, respawned = HeldWorlds.respawns - respawns;
            say(String.format(Locale.ROOT, "titan: up past its edge: in space after %d ticks, in the slot %s, %.1f blocks over Titan (where you leave it: %.1f); %d swap(s) into a world held ready, %d change(s) of world",
                    arrivedAt - crossAt, slot, over, TITAN.launchClearance(), swapped, respawned));
            inSpace = true;
            if (!slot.equals(TITAN.id())) fail("titan: out of its world the player must be in its own slot of space: " + slot);
            if (Math.abs(over - TITAN.launchClearance()) > 60) fail("titan: out of its world the player must be just over where they left it: " + over + " blocks over it, " + TITAN.launchClearance() + " wanted");
            if (PlanetShape.round() && !(swapped == 1 && respawned == 0)) fail("titan: with realistic planets the way up must be a swap into space held ready: " + swapped + " swaps, " + respawned + " changes of world");
            CosmosClientSmoke.capture("titan-space.png");
        }
        if (ticks > arrivedAt + 110 && !CosmosClientSmoke.capturing()) next(DOWN);
    }

    private static void down(Minecraft game) {
        if (!inSpace) { next(HOME); return; }
        int exit = TITAN.exitAltitude();
        Vec3 from = home;
        if (ticks == 1) {
            landedAt = 0;
            swaps = HeldWorlds.switches;
            respawns = HeldWorlds.respawns;
            boolean held = HeldWorlds.held(TITAN.surfaceDimension()) != null;
            say("titan: going down again, its world " + (held ? "held ready" : "NOT held ready") + " in the player's game");
            CosmosClientSmoke.server(player -> {
                long time = player.level().getGameTime();
                CosmosClientSmoke.lookTrue(player, TITAN.spacePosition(new Vec3(from.x, exit - 40, from.z), time), TITAN.spacePosition(new Vec3(from.x + 200, 64, from.z + 120), time));
            });
            return;
        }
        if (ticks > 20 && CosmosClientSmoke.ready(TITAN.surfaceDimension())) {
            if (landedAt == 0) landedAt = ticks;
            if (ticks < landedAt + 40) return;
            Vec3 at = game.player.position();
            double off = Math.hypot(at.x - from.x, at.z - from.z);
            int swapped = HeldWorlds.switches - swaps, respawned = HeldWorlds.respawns - respawns;
            say(String.format(Locale.ROOT, "titan: down again after %d ticks: at %.1f %.1f %.1f in its world, %.1f blocks from over where the player left; %d swap(s) into a world held ready, %d change(s) of world",
                    landedAt, at.x, at.y, at.z, off, swapped, respawned));
            if (at.y < exit - 80 || at.y > exit) fail("titan: the way down must arrive high over its ground, under its edge of space: Y " + at.y);
            if (off > 64) fail("titan: the way down must come down over the ground below: " + off + " blocks off");
            if (PlanetShape.round() && !(swapped == 1 && respawned == 0)) fail("titan: with realistic planets the way down must be a swap into its world held ready: " + swapped + " swaps, " + respawned + " changes of world");
            next(HOME);
        } else if (ticks > 900) {
            fail("titan: put inside its way in, the player must be taken down into its world: still in " + game.level.dimension().location() + " at " + game.player.position());
            next(HOME);
        }
    }

    private static double[] sky(BufferedImage image) {
        List<double[]> seen = new ArrayList<>();
        for (int k = 1; k <= 9; k++) {
            double x = image.getWidth() * k / 10.0, y = image.getHeight() * 0.07;
            if (sunAt != null && Math.hypot(x - sunAt[0], y - sunAt[1]) < image.getHeight() * 0.3) continue;
            seen.add(colour(image, x / image.getWidth() - 0.02, 0.04, x / image.getWidth() + 0.02, 0.1));
        }
        if (seen.isEmpty()) return new double[] {Double.NaN, Double.NaN, Double.NaN};
        seen.sort(Comparator.comparingDouble(c -> c[0] + c[1] + c[2]));
        return seen.get(seen.size() / 2);
    }
    private static double ground(BufferedImage image) {
        List<Double> seen = new ArrayList<>();
        for (int k = 2; k <= 8; k++) seen.add(JupiterSmoke.mean(image, new double[] {image.getWidth() * k / 10.0, image.getHeight() * 0.88}, 14));
        seen.sort(null);
        return seen.get(seen.size() / 2);
    }
    private static double[] colour(BufferedImage image, double left, double top, double right, double bottom) {
        double r = 0, g = 0, b = 0;
        int count = 0;
        for (int y = (int) (image.getHeight() * Math.max(0, top)); y < image.getHeight() * Math.min(1, bottom); y += 3)
            for (int x = (int) (image.getWidth() * Math.max(0, left)); x < image.getWidth() * Math.min(1, right); x += 3) {
                int rgb = image.getRGB(x, y);
                r += (rgb >> 16) & 255; g += (rgb >> 8) & 255; b += rgb & 255;
                count++;
            }
        return count == 0 ? new double[3] : new double[] {r / count, g / count, b / count};
    }

    private static void next(int to) {
        step = to; ticks = 0;
        System.out.println("COSMOS_SMOKE: titan step " + to);
    }
    private static void say(String what) { System.out.println("COSMOS_SMOKE: titan: " + what); }
    private static void fail(String what) {
        System.out.println("COSMOS_SMOKE: titan: FAILED: " + what);
        synchronized (FAILURES) { FAILURES.add(what); }
    }
    private TitanSmoke() {}
}
