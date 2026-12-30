package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.PlanetShapeScreen;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.client.space.AuroraRenderer;
import com.beyondthecosmos.client.space.HeldWorlds;
import com.beyondthecosmos.client.space.PackSky;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.SpaceClock;
import com.beyondthecosmos.client.space.SpaceScene;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.EarthLocalDay;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.world.MarsGeography;
import com.beyondthecosmos.world.MoonGeography;
import com.beyondthecosmos.world.MoonLandforms;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** Realistic planets. */
public final class RealisticSmoke {
    private static int step, ticks, view, choiceTicks, waitedForSpace;
    private static int swapsBefore, respawnsBefore;
    private static String pendingCheck;
    private static Vec3 moonSpot;

    private record Globe(String name, CelestialBody body, double radii, double fromSun, boolean far) {
        Globe(String name, CelestialBody body, double radii, double fromSun) { this(name, body, radii, fromSun, false); }
    }
    private static final List<Globe> GLOBES = List.of(new Globe("earth", CelestialBodies.EARTH, 2.6, 35),
            new Globe("earth-close", CelestialBodies.EARTH, 1.25, 50), new Globe("moon", CelestialBodies.MOON, 2.8, 30),
            new Globe("mars", CelestialBodies.MARS, 2.8, 30), new Globe("venus", CelestialBodies.VENUS, 2.8, 40),
            new Globe("mercury", CelestialBodies.MERCURY, 2.8, 30), new Globe("earth-crescent", CelestialBodies.EARTH, 2.6, 140),
            new Globe("earth-far", CelestialBodies.EARTH, 3.5, 50, true), new Globe("mars-far", CelestialBodies.MARS, 8, 35, true),
            new Globe("venus-far", CelestialBodies.VENUS, 5, 70, true));
    private static double[] farGlobe;

    static void choose(Minecraft game) {
        if (!(game.screen instanceof PlanetShapeScreen screen)) return;
        if (!screen.settled()) return;
        choiceTicks++;
        if (choiceTicks == 30) Screenshot.grab(game.gameDirectory, "realistic-00-choice.png", game.getMainRenderTarget(), message -> {});
        if (choiceTicks < 50) return;
        String realistic = Component.translatable("screen.beyondthecosmos.planets.choose_round").getString();
        for (var child : screen.children()) {
            if (child instanceof Button button && button.getMessage().getString().equals(realistic)) {
                System.out.println("COSMOS_SMOKE: chose realistic planets on the choice screen");
                button.onPress();
                return;
            }
        }
        throw new AssertionError("COSMOS_SMOKE: the choice screen has no Realistic planets button");
    }

    static boolean tick(Minecraft game) throws Exception {
        ticks++;
        CosmosClientSmoke.done();
        switch (step) {
            case 0 -> {
                if (ticks == 1) {
                    CosmosClientSmoke.require(choiceTicks >= 50, "A fresh world must have asked for its planets");
                    CosmosClientSmoke.require(PlanetShape.round(), "The world must have the round planets in the player's game");
                    CosmosClientSmoke.server(player -> CosmosClientSmoke.require(PlanetShape.round() && !PlanetShape.pending(),
                            "The world must have the round planets on the server, chosen"));
                }
                if (ticks % 100 == 0) System.out.println("COSMOS_SMOKE: realistic: " + RoundPlanets.mapsLoaded() + " of " + RoundPlanets.mapCount()
                        + " maps in, " + HeldWorlds.heldCount() + " worlds held ready");
                if (ticks > 20 && RoundPlanets.mapsLoaded() == RoundPlanets.mapCount() && HeldWorlds.heldCount() == heldAwayFromSaturn()) {
                    System.out.println("COSMOS_SMOKE: realistic: all maps in and " + HeldWorlds.heldCount() + " worlds held ready after " + ticks + " ticks");
                    next();
                }
                CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded (" + RoundPlanets.mapsLoaded()
                        + "), or not every world was held ready (" + HeldWorlds.heldCount() + " of " + heldAwayFromSaturn() + ")");
            }
            case 1 -> {
                if (ticks == 1) {
                    double atSpawn = AuroraRenderer.magneticLatitude(0.5, 0.5),
                            quarter = AuroraRenderer.magneticLatitude(77_200, 0.5);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: realistic: Earth's magnetic latitude %.1f at spawn, %.1f a quarter of the way round", atSpawn, quarter));
                    CosmosClientSmoke.require(atSpawn > 85 && quarter < 10, "Round Earth's auroras must stand over spawn as on the cube: " + atSpawn + ", " + quarter);
                    CosmosClientSmoke.server(player -> mapping(player.level().getGameTime()));
                }
                if (ticks > 5) next();
            }
            case 2 -> {
                Globe globe = GLOBES.get(view);
                if (ticks == 1 && !CosmosClientSmoke.ready(CelestialBodies.SPACE)) CosmosClientSmoke.server(player -> {
                    if (player.level().dimension().equals(CelestialBodies.SPACE)) return;
                    player.teleportTo(player.getX(), CelestialBodies.EARTH.exitAltitude() + 1, player.getZ());
                    SpaceTravel.launch(player, CelestialBodies.EARTH);
                });
                if (ticks < 20 || ticks == 20 && !CosmosClientSmoke.ready(CelestialBodies.SPACE)) {
                    if (ticks == 20) ticks = 19;
                    CosmosClientSmoke.require(++waitedForSpace < 1200, "The globe shots never got into space");
                    break;
                }
                if (ticks == 21) {
                    Vec3 drawn = drawnSun(game);
                    CosmosClientSmoke.server(player -> {
                        long time = player.level().getGameTime();
                        Vec3 center = globe.body.center(time), sun = sunFrom(drawn, center, time), side = across(sun);
                        double turn = Math.toRadians(globe.fromSun);
                        Vec3 from = sun.scale(Math.cos(turn)).add(side.scale(Math.sin(turn))).add(0, 0.25, 0).normalize();
                        CosmosClientSmoke.look(player, center.add(from.scale(globe.body.halfSize() * globe.radii)), center);
                        player.getAbilities().flying = true;
                        player.onUpdateAbilities();
                    });
                }
                if (ticks == 80) CosmosClientSmoke.capture("realistic-" + globe.name + ".png");
                if (ticks > 80 && globe.far && farGlobe == null && !CosmosClientSmoke.capturing()) farGlobe = onScreen(game, globe.body);
                if (ticks == 95) pendingCheck = "realistic-" + globe.name + ".png";
                if (ticks >= 110 && pendingCheck != null && checkGlobe(game, pendingCheck, globe)) pendingCheck = null;
                if (ticks >= 110 && pendingCheck == null) {
                    farGlobe = null;
                    if (++view < GLOBES.size()) { ticks = 0; break; }
                    next();
                }
                CosmosClientSmoke.require(ticks < 400, "The " + globe.name + " shot was never checked");
            }
            case 3 -> {
                if (ticks == 1) {
                    Vec3 drawn = drawnSun(game);
                    CosmosClientSmoke.server(player -> {
                        long time = player.level().getGameTime();
                        Vec3 center = CelestialBodies.EARTH.center(time), sun = sunFrom(drawn, center, time);
                        Vec3 at = center.add(sun.scale(CelestialBodies.EARTH.halfSize() * 3)).add(across(sun).scale(4000));
                        CosmosClientSmoke.look(player, at, at.add(sun.scale(1000)));
                    });
                }
                if (ticks == 50) CosmosClientSmoke.capture("realistic-sun.png");
                if (ticks > 70) next();
            }
            case 4 -> {
                if (ticks == 1) {
                    Vec3 drawn = drawnSun(game);
                    CosmosClientSmoke.server(player -> {
                        long time = player.level().getGameTime();
                        var earth = CelestialBodies.EARTH;
                        Vec3 center = earth.center(time), sun = sunFrom(drawn, center, time);
                        Vec3 up = sun.add(across(sun).scale(0.35)).normalize();
                        Vec3 at = center.add(up.scale(earth.halfSize() + earth.launchClearance() + 30));
                        CosmosClientSmoke.look(player, at, at.add(across(up).scale(1000)).subtract(up.scale(140)));
                    });
                }
                if (ticks == 60) CosmosClientSmoke.capture("realistic-earth-horizon.png");
                if (ticks == 70) CosmosClientSmoke.server(player -> {
                    long time = player.level().getGameTime();
                    var earth = CelestialBodies.EARTH;
                    Vec3 up = player.position().subtract(earth.center(time)).normalize(), at = player.position().add(up.scale(6));
                    CosmosClientSmoke.look(player, at, at.subtract(up.scale(400)).add(across(up).scale(300)));
                });
                if (ticks == 120) CosmosClientSmoke.capture("realistic-earth-below.png");
                if (ticks == 150) {
                    Vec3 drawn = drawnSun(game);
                    CosmosClientSmoke.server(player -> {
                        long time = player.level().getGameTime();
                        var earth = CelestialBodies.EARTH;
                        Vec3 center = earth.center(time), sun = sunFrom(drawn, center, time);
                        Vec3 up = sun.add(across(sun).scale(0.6)).normalize();
                        double height = 120_000, dip = Math.acos(earth.halfSize() / (earth.halfSize() + height));
                        Vec3 at = center.add(up.scale(earth.halfSize() + height));
                        CosmosClientSmoke.look(player, at, at.add(across(up).scale(1000)).subtract(up.scale(1000 * Math.tan(dip + Math.toRadians(10)))));
                    });
                }
                if (ticks == 230) CosmosClientSmoke.capture("realistic-earth-limb-orbit.png");
                if (ticks > 250) next();
            }
            case 5 -> {
                var earth = CelestialBodies.EARTH;
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    var overworld = player.server.overworld();
                    player.teleportTo(overworld, 2000.5, earth.exitAltitude() - 30, -1500.5, 0, 30);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                });
                if (ticks == 40) CosmosClientSmoke.server(player -> CosmosClientSmoke.look(player, player.position(),
                        player.position().add(400, -260, 150)));
                if (ticks == 100) CosmosClientSmoke.capture("realistic-earth-up-high.png");
                if (ticks == 120) {
                    swapsBefore = HeldWorlds.switches;
                    respawnsBefore = HeldWorlds.respawns;
                    CosmosClientSmoke.server(player -> CosmosClientSmoke.look(player, new Vec3(2000.5, earth.exitAltitude() + 1, -1500.5),
                            new Vec3(2200, earth.exitAltitude() - 60, -1400)));
                }
                if (ticks > 120 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) {
                    int swaps = HeldWorlds.switches - swapsBefore, respawns = HeldWorlds.respawns - respawnsBefore;
                    System.out.println("COSMOS_SMOKE: realistic: climbed out of Earth's air: " + swaps + " swap(s), " + respawns + " change(s) of world");
                    CosmosClientSmoke.require(swaps == 1 && respawns == 0, "The climb out of Earth must swap into space held ready (" + swaps + " swaps, " + respawns + " respawns)");
                    next();
                }
                CosmosClientSmoke.require(ticks < 900, "The climb out of Earth never reached space");
            }
            case 6 -> {
                if (ticks == 5) CosmosClientSmoke.server(player -> {
                    long time = player.level().getGameTime();
                    var earth = CelestialBodies.EARTH;
                    Vec3 up = player.position().subtract(earth.center(time)).normalize(), at = player.position().add(up.scale(6));
                    Vec3 along = up.cross(new Vec3(0, 1, 0)).normalize();
                    CosmosClientSmoke.look(player, at, at.add(along.scale(1000)).subtract(up.scale(150)));
                });
                if (ticks == 45) CosmosClientSmoke.capture("realistic-earth-climbed.png");
                if (ticks == 50) {
                    System.out.println("COSMOS_SMOKE: realistic: in space, " + HeldWorlds.heldCount() + " worlds held ready");
                    CosmosClientSmoke.require(HeldWorlds.heldCount() == heldAwayFromSaturn() && HeldWorlds.held(Level.OVERWORLD) != null,
                            "In space every world must be held ready, Earth included (all but the giants' moons' worlds, " + heldAwayFromSaturn() + "): " + HeldWorlds.heldCount());
                    for (CelestialBody moon : CelestialBodies.MOON_WORLDS)
                        CosmosClientSmoke.require(HeldWorlds.held(moon.surfaceDimension()) == null, "Away from its planet the world of " + moon.id() + " must not be held");
                }
                if (ticks > 60) next();
            }
            case 7 -> {
                var moon = CelestialBodies.MOON;
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    long time = player.level().getGameTime();
                    Vec3 spot = moon.surfacePosition(moon.center(time).add(moon.toSpaceDirection(new Vec3(-0.9, 0.2, 0.3).normalize(), time)
                            .scale(moon.halfSize())), 0, 64, time);
                    moonSpot = spot;
                    SpaceTravel.data(player).putDouble("moonAnchorX", spot.x);
                    Vec3 hover = moon.spacePosition(new Vec3(spot.x, moon.surfaceAltitude(moon.entryClearance() + 7), spot.z), time);
                    CosmosClientSmoke.look(player, hover, moon.spacePosition(new Vec3(spot.x + 200, 64, spot.z + 120), time));
                });
                if (ticks == 200) {
                    swapsBefore = HeldWorlds.switches;
                    respawnsBefore = HeldWorlds.respawns;
                    CosmosClientSmoke.server(player -> {
                        long time = player.level().getGameTime();
                        Vec3 across = moon.spacePosition(new Vec3(moonSpot.x, moon.exitAltitude() - 40, moonSpot.z), time);
                        CosmosClientSmoke.look(player, across, moon.spacePosition(new Vec3(moonSpot.x + 200, 64, moonSpot.z + 120), time));
                    });
                }
                if (ticks > 200 && CosmosClientSmoke.ready(CelestialBodies.MOON_DIMENSION)) {
                    int swaps = HeldWorlds.switches - swapsBefore, respawns = HeldWorlds.respawns - respawnsBefore;
                    var at = game.player.position();
                    double off = Math.hypot(at.x - moonSpot.x, at.z - moonSpot.z);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: realistic: came down onto the Moon at %.1f %.1f %.1f, %.1f blocks from the spot below, %d swap(s), %d change(s) of world",
                            at.x, at.y, at.z, off, swaps, respawns));
                    CosmosClientSmoke.require(swaps == 1 && respawns == 0, "The descent onto the Moon must swap into the Moon held ready (" + swaps + " swaps, " + respawns + " respawns)");
                    CosmosClientSmoke.require(off < 64, "The descent must come down over the spot below (" + off + " blocks off)");
                    CosmosClientSmoke.require(at.y > CelestialBodies.MOON.exitAltitude() - 80, "The descent must arrive high over the Moon's ground: Y " + at.y);
                    next();
                }
                CosmosClientSmoke.require(ticks < 1400, "The descent onto the Moon never arrived");
            }
            case 8 -> {
                if (ticks == 40) CosmosClientSmoke.capture("realistic-moon-arrived.png");
                if (ticks == 50) CosmosClientSmoke.server(player -> {
                    long time = player.level().getGameTime();
                    var moon = CelestialBodies.MOON;
                    Vec3 earth = CelestialBodies.EARTH.center(time), eye = moon.spacePosition(player.getEyePosition(), time);
                    Vec3 local = moon.frameAt(player.getX(), player.getZ(), time).toSurface(earth.subtract(eye).normalize());
                    CosmosClientSmoke.look(player, player.position(), player.position().add(local.scale(100)));
                });
                if (ticks == 100) CosmosClientSmoke.capture("realistic-moon-sky-earth.png");
                if (ticks > 120) next();
            }
            case 9 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    var overworld = player.server.overworld();
                    player.teleportTo(overworld, 0.5, 120, 0.5, 0, -89);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                });
                if (ticks == 100) CosmosClientSmoke.server(player -> CosmosClientSmoke.look(player, player.position(), player.position().add(0.01, 100, 0.3)));
                if (ticks == 140) CosmosClientSmoke.capture("realistic-earth-sky-noon.png");
                if (ticks == 150) CosmosClientSmoke.server(player -> {
                    long time = player.level().getGameTime();
                    var earth = CelestialBodies.EARTH;
                    Vec3 eye = earth.spacePosition(player.getEyePosition(), time);
                    Vec3 local = earth.frameAt(player.getX(), player.getZ(), time).toSurface(CelestialBodies.MOON.center(time).subtract(eye).normalize());
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: realistic: the Moon stands %.1f degrees up in Earth's sky at spawn",
                            Math.toDegrees(Math.asin(local.y))));
                    CosmosClientSmoke.look(player, player.position(), player.position().add(local.scale(100)));
                });
                if (ticks == 190) CosmosClientSmoke.capture("realistic-earth-sky-moon.png");
                if (ticks > 210) next();
            }
            case 10 -> {
                var earth = CelestialBodies.EARTH;
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    player.teleportTo(player.server.overworld(), FAR_X, 300, FAR_Z, 0, 0);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                });
                if (ticks == 80) {
                    double time = SpaceClock.drawn(game.level, 0);
                    Vec3 first = null;
                    double most = 0;
                    for (double y = 100; y <= earth.exitAltitude(); y += 10) {
                        Vec3 eye = new Vec3(FAR_X, y, FAR_Z);
                        Vec3 sun = SpaceScene.nearSpace(earth, eye, CelestialBodies.earthSurfaceSun(eye.x, eye.z, time), time)
                                .subtract(earth.spacePosition(eye, time)).normalize();
                        if (first == null) first = sun;
                        most = Math.max(most, Math.toDegrees(Math.acos(Math.clamp(sun.dot(first), -1, 1))));
                    }
                    Vec3 camera = game.gameRenderer.getMainCamera().getPosition();
                    double height = EarthLocalDay.sunHeight(camera.x, camera.y, camera.z, time);
                    double direct = earth.frameAt(camera.x, camera.z, time).up()
                            .dot(CelestialBodies.sunPosition(time).subtract(earth.spacePosition(camera, time)).normalize());
                    CosmosClientSmoke.require(Math.abs(direct - height) < 1.0E-6, "The shared Sun's height must be the sky's own: " + height + " against " + direct);
                    float local = game.level.getTimeOfDay(0), clock = game.level.dimensionType().timeOfDay(game.level.getDayTime());
                    double localHeight = Math.cos(local * 2 * Math.PI), clockHeight = Math.cos(clock * 2 * Math.PI);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: realistic: Earth's sky at %.0f %.0f: the Sun turned %.3f degrees from the ground to the edge;"
                                    + " it stands %.1f degrees up there; the sky's time of day %.3f (its Sun %.1f up), the day clock's %.3f (its Sun %.1f up)",
                            FAR_X, FAR_Z, most, Math.toDegrees(Math.asin(height)), local, Math.toDegrees(Math.asin(Math.clamp(localHeight, -1, 1))),
                            clock, Math.toDegrees(Math.asin(Math.clamp(clockHeight, -1, 1)))));
                    CosmosClientSmoke.require(most < 0.5, "Far from spawn Earth's Sun must not turn on the way up: " + most + " degrees");
                    double reach = ShaderPacks.inUse()
                            ? Math.max(0.05, Math.cos(Math.toRadians(ShaderPacks.sunPathRotation()))) : 1;
                    double expected = Math.clamp(height / reach, -1, 1);
                    CosmosClientSmoke.require(Math.abs(localHeight - expected) < 0.02, "Far from spawn the sky must be drawn by the real Sun's time of day: "
                            + localHeight + " against " + expected);
                    CosmosClientSmoke.require(Math.abs(clockHeight - height) > 0.1, "The test's spot must be one where the day clock's Sun stands elsewhere: "
                            + clockHeight + " against " + height);
                    Vec3 local3 = earth.frameAt(FAR_X, FAR_Z, time).toSurface(CelestialBodies.sunPosition(time).subtract(earth.spacePosition(camera, time)).normalize());
                    Vec3 flat = new Vec3(local3.x, 0, local3.z).normalize();
                    CosmosClientSmoke.server(player -> CosmosClientSmoke.look(player, player.position(), player.position().add(flat.scale(100)).add(0, 25, 0)));
                }
                if (ticks == 100) {
                    Vec3 camera = game.gameRenderer.getMainCamera().getPosition();
                    double sky = EarthLocalDay.sunHeight(camera.x, camera.y, camera.z,
                            SpaceClock.drawn(game.level, 0));
                    CosmosClientSmoke.server(player -> {
                        var overworld = player.serverLevel();
                        double x = player.getX(), y = player.getEyeY(), z = player.getZ();
                        double height = EarthLocalDay.sunHeight(x, y, z, overworld.getGameTime());
                        int dark = EarthLocalDay.skyDarken(overworld, x, y, z);
                        boolean day = EarthLocalDay.isDay(overworld, x, y, z);
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: realistic: the server's Sun over the player %.1f degrees up (their sky's %.1f):"
                                        + " sky darkness %d, %s; by the day clock %d, %s", Math.toDegrees(Math.asin(height)), Math.toDegrees(Math.asin(sky)), dark,
                                day ? "day" : "night", overworld.getSkyDarken(), overworld.isDay() ? "day" : "night"));
                        CosmosClientSmoke.require(Math.abs(height - sky) < 0.02, "The server's Sun over the player must be the one their sky shows: " + height + " against " + sky);
                        if (Math.abs(height) > 0.15) CosmosClientSmoke.require(day == height > 0,
                                "The server's day over the player must be their sky's: " + (day ? "day" : "night") + " with the Sun's height " + height);
                    });
                }
                if (ticks == 120) CosmosClientSmoke.capture("realistic-earth-sky-far.png");
                if (ticks > 140) { step = 0; return true; }
            }
            default -> throw new AssertionError("COSMOS_SMOKE: realistic: no step " + step);
        }
        return false;
    }

    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: realistic step " + step); }

    private static int heldAwayFromSaturn() { return CelestialBodies.ALL.size() - CelestialBodies.MOON_WORLDS.size() - CelestialBodies.GARGANTUA_PLANETS.size(); }

    private static final double FAR_X = 110200.5, FAR_Z = -8400.5;

    private static Vec3 drawnSun(Minecraft game) {
        return CosmosClientSmoke.shaderPackRun() && game.level != null
                ? PackSky.packSun(game.level.getTimeOfDay(0)).normalize() : null;
    }
    private static Vec3 sunFrom(Vec3 drawn, Vec3 center, long time) {
        return drawn != null ? drawn : CelestialBodies.sunPosition(time).subtract(center).normalize();
    }
    private static Vec3 across(Vec3 direction) {
        Vec3 side = direction.cross(new Vec3(0, 1, 0));
        return side.lengthSqr() < 0.01 ? direction.cross(new Vec3(1, 0, 0)).normalize() : side.normalize();
    }

    private static void mapping(long time) {
        double worst = 0, worstFrame = 0, worstHeight = 0;
        for (var body : CelestialBodies.ALL) {
            double radius = body.halfSize() * body.surfaceScale();
            for (int i = 0; i < 200; i++) {
                double x = (i * 7919.0 % 1000 - 500) / 500 * 9 * radius, z = (i * 104729.0 % 1000 - 500) / 500 * 4 * radius;
                Vec3 ground = new Vec3(x, body.exitAltitude(), z);
                Vec3 space = body.spacePosition(ground, time);
                Vec3 back = body.surfacePosition(space, x, ground.y, time);
                worst = Math.max(worst, Math.hypot(back.x - x, back.z - z) / body.groundScaleAt(z));
                var frame = body.frameAt(x, z, time);
                worstFrame = Math.max(worstFrame, Math.max(Math.abs(frame.east().dot(frame.up())), Math.max(Math.abs(frame.up().dot(frame.north())),
                        Math.abs(frame.east().cross(frame.up()).subtract(frame.north()).length()))));
                worstHeight = Math.max(worstHeight, Math.abs(body.distanceToSurface(space, time) - body.launchClearance()));
            }
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: realistic mapping: worst round trip %.6f space blocks, frame %.2e, crossing height %.6f",
                worst, worstFrame, worstHeight));
        CosmosClientSmoke.require(worst < 1.0E-3, "The round mapping must come back where it started: " + worst);
        CosmosClientSmoke.require(worstFrame < 1.0E-6, "Each round frame must be square and right-handed: " + worstFrame);
        CosmosClientSmoke.require(worstHeight < 1.0E-3, "A round world's crossing must lie its launch clearance out: " + worstHeight);
        Vec3 olympus = groundAt(CelestialBodies.MARS, -133.8, 18.7, time), imbrium = groundAt(CelestialBodies.MOON, -15.6, 32.8, time);
        var mars = MarsGeography.at(olympus.x, olympus.z);
        var moon = MoonGeography.at(imbrium.x, imbrium.z);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: realistic: Olympus Mons on round Mars at %.0f %.0f: Y %.0f %s; Mare Imbrium on the round Moon at %.0f %.0f: %s",
                olympus.x, olympus.z, mars.height(), mars.region(), imbrium.x, imbrium.z, moon.region()));
        CosmosClientSmoke.require(mars.region() == MarsGeography.Region.VOLCANIC && mars.height() > 200,
                "Olympus Mons must stand where round Mars's photograph has it: " + mars);
        CosmosClientSmoke.require(moon.region() == MoonLandforms.Region.MARIA || moon.region() == MoonLandforms.Region.RAYED_MARIA,
                "Mare Imbrium must lie where the round Moon's photograph has it: " + moon);
    }
    private static Vec3 groundAt(CelestialBody body, double longitude, double latitude, long time) {
        double own = Math.toRadians(longitude - body.mapLongitudeOffset()), lat = Math.toRadians(latitude);
        Vec3 direction = new Vec3(Math.cos(lat) * Math.cos(own), Math.sin(lat), -Math.cos(lat) * Math.sin(own));
        return body.surfacePosition(body.center(time).add(body.toSpaceDirection(direction, time).scale(body.halfSize())), 0, 64, time);
    }

    private static boolean checkGlobe(Minecraft game, String file, Globe globe) throws Exception {
        Path path = game.gameDirectory.toPath().resolve("screenshots").resolve(file);
        if (!Files.exists(path)) return false;
        BufferedImage image;
        try { image = ImageIO.read(path.toFile()); } catch (Exception partial) { return false; }
        if (image == null) return false;
        if (globe.far) {
            CosmosClientSmoke.require(farGlobe != null, "Where the globe in " + file + " stood was never read");
            checkFar(file, image, farGlobe);
            return true;
        }
        boolean lit = globe.fromSun < 100;
        int w = image.getWidth(), h = image.getHeight();
        double middle = 0, frame = 0;
        int middleCount = 0, frameCount = 0;
        for (int y = 0; y < h; y += 4) for (int x = 0; x < w; x += 4) {
            int rgb = image.getRGB(x, y);
            double value = (((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255)) / 3.0;
            frame += value; frameCount++;
            if (Math.abs(x - w / 2) < w / 10 && Math.abs(y - h / 2) < h / 10) { middle += value; middleCount++; }
        }
        middle /= middleCount; frame /= frameCount;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: realistic %s: middle %.1f, whole frame %.1f", file, middle, frame));
        if (lit) CosmosClientSmoke.require(middle > 25, "The globe in " + file + " must be drawn and lit in the middle: " + middle);
        else CosmosClientSmoke.require(frame > 1.5, "Some of the crescent in " + file + " must show: " + frame);
        return true;
    }

    private static double[] onScreen(Minecraft game, CelestialBody body) {
        var camera = game.gameRenderer.getMainCamera();
        long time = game.level.getGameTime();
        Vec3 offset = body.center(time).subtract(CosmosClientSmoke.truly(camera.getPosition(), time));
        var view = new Vector3f((float) offset.x, (float) offset.y, (float) offset.z).rotate(new Quaternionf(camera.rotation()).conjugate());
        double fov = HyperdriveSmoke.shownFov();
        var clip = game.gameRenderer.getProjectionMatrix(fov).transform(new Vector4f(view, 1));
        var target = game.getMainRenderTarget();
        double seen = Math.asin(Math.min(1, body.halfSize() / offset.length()));
        return new double[]{(clip.x / clip.w + 1) / 2 * target.width, (1 - clip.y / clip.w) / 2 * target.height,
                target.height / 2.0 * Math.tan(seen) / Math.tan(Math.toRadians(fov) / 2)};
    }

    private static void checkFar(String file, BufferedImage image, double[] globe) {
        double x0 = globe[0], y0 = globe[1], radius = globe[2];
        double[] ringSum = new double[16], diskSum = new double[16];
        int[] ringCount = new int[16], diskCount = new int[16];
        int w = image.getWidth(), h = image.getHeight();
        for (int y = Math.max(0, (int) (y0 - 2.2 * radius)); y < Math.min(h, y0 + 2.2 * radius); y++)
            for (int x = Math.max(0, (int) (x0 - 2.2 * radius)); x < Math.min(w, x0 + 2.2 * radius); x++) {
                double out = Math.hypot(x - x0, y - y0) / radius;
                int sector = (int) ((Math.atan2(y - y0, x - x0) + Math.PI) / (2 * Math.PI) * 16) % 16;
                int rgb = image.getRGB(x, y);
                double value = (((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255)) / 3.0;
                if (out >= 1.3 && out <= 2.2) { ringSum[sector] += value; ringCount[sector]++; }
                else if (out <= 0.85) { diskSum[sector] += value; diskCount[sector]++; }
            }
        double[] ring = brightestFirst(ringSum, ringCount), disk = brightestFirst(diskSum, diskCount);
        CosmosClientSmoke.require(ring.length >= 3 && disk.length >= 1, "The globe in " + file + " must stand in the frame: at "
                + Math.round(x0) + ", " + Math.round(y0) + " of " + w + " x " + h);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: realistic %s: globe at %.0f, %.0f, %.0f px in radius; lit side %.1f;"
                + " past its air (1.3 to 2.2 radii) the brightest sectors %.1f, %.1f, %.1f", file, x0, y0, radius, disk[0], ring[0], ring[1], ring[2]));
        CosmosClientSmoke.require(disk[0] > 25, "The globe in " + file + " must be drawn and lit: " + disk[0]);
        if (!CosmosClientSmoke.shaderPackRun())
            CosmosClientSmoke.require(ring[2] < 6, "No glow may show past the air round the globe in " + file + ": " + ring[2]);
    }
    private static double[] brightestFirst(double[] sum, int[] count) {
        return IntStream.range(0, sum.length).filter(i -> count[i] > 0).mapToObj(i -> sum[i] / count[i])
                .sorted(Comparator.reverseOrder()).mapToDouble(Double::doubleValue).toArray();
    }

    private RealisticSmoke() {}
}
