package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.map.MapWorld;
import com.beyondthecosmos.client.map.SolarSystemMap;
import com.beyondthecosmos.client.map.SolarSystemMapScreen;
import com.beyondthecosmos.client.map.WorldPointer;
import com.beyondthecosmos.client.space.PackSky;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.mojang.blaze3d.platform.NativeImage;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;

/** The solar system map and its pointer. */
final class SolarMapSmoke {
    private static int step, ticks, phase, mark;
    private static float[] mapBefore, sunBefore;
    private static double[] anglesBefore, sunPatch;
    @Nullable private static CloudStatus cloudsBefore;
    private static Vec3 expected;
    private static float yaw, pitch;
    private static final MapWorld[] CLICK_ORDER = MapWorld.values();
    private record Visit(String name, ResourceKey<Level> dimension, MapWorld target, boolean bright) {}
    private static final List<Visit> VISITS = List.of(
            new Visit("moon", CelestialBodies.MOON_DIMENSION, MapWorld.EARTH, true),
            new Visit("space", CelestialBodies.SPACE, MapWorld.MARS, true),
            new Visit("mars", CelestialBodies.MARS_DIMENSION, MapWorld.EARTH, false),
            new Visit("venus", CelestialBodies.VENUS_DIMENSION, MapWorld.EARTH, false),
            new Visit("mercury", CelestialBodies.MERCURY_DIMENSION, MapWorld.EARTH, false),
            new Visit("nether", Level.NETHER, MapWorld.EARTH, false));
    private static int visit;
    private static long dayBefore = -1;

    static boolean tick(Minecraft game) throws Exception {
        ticks++;
        CosmosClientSmoke.done();
        switch (step) {
            case 0 -> {
                if (ticks == 1) {
                    SolarSystemMapScreen.resetView();
                    WorldPointer.point(null);
                    if (cloudsBefore == null) cloudsBefore = game.options.cloudStatus().get();
                    game.options.cloudStatus().set(CloudStatus.OFF);
                    CosmosClientSmoke.server(player -> {
                        var earth = player.getServer().overworld();
                        if (dayBefore < 0) dayBefore = earth.getDayTime();
                        earth.setDayTime(18_000);
                        earth.setWeatherParameters(12_000, 0, false, false);
                        double time = earth.getGameTime() + 40;
                        CelestialBodies.moonClockShift = moonShift(time, false);
                        player.stopRiding();
                        earth.getChunk(4200 >> 4, -1300 >> 4);
                        int ground = earth.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 4200, -1300);
                        player.teleportTo(earth, 4200.5, ground + 30, -1300.5, 0, 0);
                        player.getAbilities().flying = true; player.onUpdateAbilities();
                        CosmosClientSmoke.look(player, new Vec3(4200.5, ground + 30, -1300.5), new Vec3(4200.5, ground + 30, -1200.5));
                    });
                }
                if (ticks > 60 && CosmosClientSmoke.ready(Level.OVERWORLD)) next();
                CosmosClientSmoke.require(ticks < 1200, "The map test never reached Earth");
            }
            case 1 -> {
                if (ticks == 1) game.setScreen(new SolarSystemMapScreen());
                if (ticks > 1 && game.screen instanceof SolarSystemMapScreen) next();
                CosmosClientSmoke.require(ticks < 60, "M must open the solar system map on Earth");
            }
            case 2 -> {
                var screen = (SolarSystemMapScreen) game.screen;
                if (ticks == 6) {
                    for (var world : MapWorld.values()) {
                        float[] at = screen.drawnAt(world);
                        CosmosClientSmoke.require(at != null && at[0] > 0 && at[0] < screen.width && at[1] > 0 && at[1] < screen.height,
                                "The map must show " + world.id() + " on screen as it opens");
                    }
                    float[] you = screen.playerAt(), home = screen.drawnAt(MapWorld.EARTH);
                    CosmosClientSmoke.require(you != null && gap(you, home) < 4, "On Earth the map must show you at Earth: " + Arrays.toString(you));
                    shot(game, "200-map-3d.png");
                }
                if (ticks == 8) {
                    mapBefore = screen.drawnAt(MapWorld.MARS);
                    sunBefore = screen.drawnAt(MapWorld.SUN);
                    anglesBefore = SolarSystemMapScreen.viewAngles();
                    screen.drag(0, sunBefore[0] + 30, sunBefore[1] + 40, 60, -20);
                }
                if (ticks == 12) {
                    double[] angles = SolarSystemMapScreen.viewAngles();
                    float[] mars = screen.drawnAt(MapWorld.MARS), sun = screen.drawnAt(MapWorld.SUN);
                    CosmosClientSmoke.require(Math.abs(angles[0] - anglesBefore[0] - 0.72) < 0.01 && Math.abs(angles[1] - anglesBefore[1] + 0.24) < 0.01,
                            "Dragging across the map must turn the view: " + Arrays.toString(anglesBefore) + " to " + Arrays.toString(angles));
                    CosmosClientSmoke.require(gap(mars, mapBefore) > 8 && gap(sun, sunBefore) < 1.5,
                            "Turning the view must swing the worlds round the Sun it looks at: Mars moved " + gap(mars, mapBefore) + ", the Sun " + gap(sun, sunBefore));
                    shot(game, "200b-map-3d-turned.png");
                }
                if (ticks == 14) SolarSystemMapScreen.topView(MapWorld.SUN, 1);
                if (ticks == 20) {
                    float[] sun = screen.drawnAt(MapWorld.SUN);
                    double time = game.level.getGameTime();
                    for (var world : List.of(MapWorld.MERCURY, MapWorld.VENUS, MapWorld.EARTH, MapWorld.MARS)) checkBearing(world, sun, screen.drawnAt(world), time, "readable");
                    double mercury = gap(sun, screen.drawnAt(MapWorld.MERCURY)), earth = gap(sun, screen.drawnAt(MapWorld.EARTH)),
                            mars = gap(sun, screen.drawnAt(MapWorld.MARS));
                    double earthRing = SolarSystemMapScreen.ringRadius(2) / SolarSystemMapScreen.ringRadius(0),
                            marsRing = SolarSystemMapScreen.ringRadius(3) / SolarSystemMapScreen.ringRadius(0);
                    CosmosClientSmoke.require(Math.abs(earth / mercury / earthRing - 1) < 0.01 && Math.abs(mars / mercury / marsRing - 1) < 0.01,
                            "The readable map's rings must be evenly spaced: " + mercury + ", " + earth + ", " + mars);
                    CosmosClientSmoke.require(mercury > 2.5 * screen.drawnAt(MapWorld.SUN)[2], "Mercury must stand well clear of the Sun: " + mercury);
                    System.out.println("COSMOS_SMOKE: map (readable, from above): Mercury " + String.format("%.1f", mercury) + ", Earth " + String.format("%.1f", earth)
                            + ", Mars " + String.format("%.1f", mars) + " GUI pixels from the Sun");
                    shot(game, "200c-map-from-above.png");
                }
                if (ticks == 22) SolarSystemMapScreen.resetView();
                if (ticks > 26) next();
            }
            case 3 -> {
                var screen = (SolarSystemMapScreen) game.screen;
                var world = CLICK_ORDER[phase];
                if (ticks == 1) {
                    float[] at = screen.drawnAt(world);
                    screen.click(at[0], at[1]);
                    CosmosClientSmoke.require(SolarSystemMapScreen.selected() == world, "Clicking " + world.id() + " on the map must pick it, not " + SolarSystemMapScreen.selected());
                }
                if (ticks == 5) {
                    var text = screen.panelText();
                    System.out.println("COSMOS_SMOKE: map info for " + world.id() + ": " + text);
                    CosmosClientSmoke.require(!text.isEmpty() && text.getFirst().equals(world.displayName().getString()), "The info panel must name " + world.id() + ": " + text);
                    for (String fact : facts(world))
                        CosmosClientSmoke.require(text.stream().anyMatch(line -> line.startsWith(fact)), "The info for " + world.id() + " must say \"" + fact + "\": " + text);
                    CosmosClientSmoke.require(text.stream().anyMatch(line -> line.startsWith("Landing: ")), "The info for " + world.id() + " must say whether you can land: " + text);
                    if (world != MapWorld.SUN)
                        CosmosClientSmoke.require(text.stream().anyMatch(line -> line.startsWith("Landmarks: ")), "The info for " + world.id() + " must list landmarks: " + text);
                }
                if (ticks == 7) shot(game, "20" + (phase + 1) + "-map-info-" + world.id() + ".png");
                if (world == MapWorld.SUN && (ticks == 9 || ticks == 49)) {
                    float[] at = screen.drawnAt(MapWorld.SUN);
                    try (NativeImage image = Screenshot.takeScreenshot(game.getMainRenderTarget())) {
                        double scale = game.getWindow().getGuiScale();
                        int cx = (int) Math.round(at[0] * scale), cy = (int) Math.round(at[1] * scale), r = (int) Math.max(2, at[2] * 0.6 * scale);
                        double[] sample = new double[(2 * r + 1) * (2 * r + 1)];
                        double red = 0;
                        for (int y = -r, i = 0; y <= r; y++)
                            for (int x = -r; x <= r; x++, i++) {
                                int c = image.getPixelRGBA(cx + x, cy + y);
                                sample[i] = 0.2126 * (c & 0xFF) + 0.7152 * ((c >> 8) & 0xFF) + 0.0722 * ((c >> 16) & 0xFF);
                                red += (c & 0xFF);
                            }
                        red /= sample.length;
                        if (ticks == 9) {
                            CosmosClientSmoke.require(SolarSystemMapScreen.sunPlasma(), "The map's Sun must have the sky's plasma shader");
                            CosmosClientSmoke.require(red > 200, "The map's Sun must glow: red " + red);
                            sunPatch = sample;
                        } else {
                            double change = 0;
                            for (int i = 0; i < sample.length; i++) change += Math.abs(sample[i] - sunPatch[i]);
                            change /= sample.length;
                            System.out.println("COSMOS_SMOKE: the map's Sun: red " + Math.round(red) + ", its plasma changed by " + String.format("%.1f", change) + " in 2 s");
                            CosmosClientSmoke.require(change > 1.0, "The map's Sun's plasma must move: changed by " + change);
                        }
                    }
                }
                if (ticks > (world == MapWorld.SUN ? 50 : 8)) {
                    if (++phase == CLICK_ORDER.length) { phase = 0; next(); } else ticks = 0;
                }
            }
            case 4 -> {
                var screen = (SolarSystemMapScreen) game.screen;
                if (ticks == 1) { screen.showTrueScale(true); CosmosClientSmoke.require(SolarSystemMapScreen.trueScale(), "The view button must switch to true scale"); }
                if (ticks == 5) shot(game, "207-map-true-scale-3d.png");
                if (ticks == 7) SolarSystemMapScreen.topView(MapWorld.SUN, 1);
                if (ticks == 12) {
                    double time = game.level.getGameTime();
                    float[] sun = screen.drawnAt(MapWorld.SUN), earth = screen.drawnAt(MapWorld.EARTH), mars = screen.drawnAt(MapWorld.MARS);
                    for (var world : List.of(MapWorld.MERCURY, MapWorld.VENUS, MapWorld.EARTH, MapWorld.MARS)) checkBearing(world, sun, screen.drawnAt(world), time, "true-scale");
                    double ratio = gap(sun, mars) / gap(sun, earth), real = flat(MapWorld.MARS.fromSun(time)) / flat(MapWorld.EARTH.fromSun(time));
                    CosmosClientSmoke.require(Math.abs(ratio / real - 1) < 0.01, "In true scale Mars must be " + real + " times as far from the Sun as Earth, not " + ratio);
                    shot(game, "207b-map-true-scale-from-above.png");
                }
                if (ticks == 14) SolarSystemMapScreen.topView(MapWorld.EARTH, 0.06);
                if (ticks == 60) {
                    double time = game.level.getGameTime();
                    float[] sun = screen.drawnAt(MapWorld.SUN), earth = screen.drawnAt(MapWorld.EARTH), moon = screen.drawnAt(MapWorld.MOON);
                    double perBlock = gap(sun, earth) / flat(MapWorld.EARTH.fromSun(time));
                    Vec3 fromEarth = MapWorld.MOON.spacePosition(time).subtract(MapWorld.EARTH.spacePosition(time));
                    double camera = SolarSystemMapScreen.viewAngles()[2];
                    double shown = gap(earth, moon) / perBlock, real = flat(fromEarth) * camera / (camera - fromEarth.y);
                    CosmosClientSmoke.require(Math.abs(shown / real - 1) < 0.01, "In true scale the Moon must be drawn " + real + " blocks from Earth, not " + shown);
                    CosmosClientSmoke.require(earth[0] > 0 && earth[0] < screen.width && earth[1] > 0 && earth[1] < screen.height, "The view must have flown to Earth");
                    System.out.println("COSMOS_SMOKE: map (true scale, at Earth): the Moon drawn " + Math.round(shown) + " blocks from Earth (" + Math.round(real) + " really)");
                    shot(game, "208-map-true-scale-earth-from-above.png");
                }
                if (ticks == 62) SolarSystemMapScreen.resetView();
                if (ticks == 64) screen.showTrueScale(true);
                if (ticks == 68) {
                    float[] earth = screen.drawnAt(MapWorld.EARTH);
                    screen.click(earth[0], earth[1]);
                    screen.click(earth[0], earth[1]);
                    CosmosClientSmoke.require(SolarSystemMapScreen.selected() == MapWorld.EARTH, "Clicking Earth in true scale must pick it");
                }
                if (ticks == 120) {
                    double[] angles = SolarSystemMapScreen.viewAngles();
                    float[] earth = screen.drawnAt(MapWorld.EARTH);
                    CosmosClientSmoke.require(angles[2] < 60_000 && earth != null && earth[2] > 4,
                            "A double click must fly the view in to Earth: " + Arrays.toString(angles) + ", Earth drawn " + Arrays.toString(earth));
                    shot(game, "208b-map-earth-close-3d.png");
                }
                if (ticks > 122) next();
            }
            case 5 -> {
                var screen = game.screen instanceof SolarSystemMapScreen map ? map : null;
                if (ticks == 1) {
                    float[] at = screen.drawnAt(MapWorld.MOON);
                    screen.click(at[0], at[1]);
                    CosmosClientSmoke.require(SolarSystemMapScreen.selected() == MapWorld.MOON, "Clicking the Moon must pick it");
                    screen.pointButton().onPress();
                    CosmosClientSmoke.require(WorldPointer.target() == MapWorld.MOON, "\"Point to the Moon\" must set the pointer");
                    screen.showTrueScale(false);
                }
                if (ticks == 6) shot(game, "209-map-pointing-moon.png");
                if (ticks == 8) screen.keyPressed(SolarSystemMap.KEY.getKey().getValue(), 0, 0);
                if (ticks > 8 && game.screen == null) next();
                CosmosClientSmoke.require(ticks < 40, "M must close the map again");
            }
            case 6 -> {
                if (pointer(game, "earth", MapWorld.MOON, true, "210-pointer-earth-moon")) next();
            }
            case 7 -> {
                if (pointer(game, "earth", MapWorld.MARS, false, "212-pointer-earth-mars")) next();
            }
            case 8 -> {
                var place = VISITS.get(visit);
                if (ticks == 1) {
                    phase = 0;
                    WorldPointer.point(place.target());
                    CosmosClientSmoke.server(player -> goTo(player, place));
                }
                if (phase == 0 && ticks > 40 && CosmosClientSmoke.ready(place.dimension())) { phase = 1; mark = ticks; KeyMappingClick.press(); }
                if (phase == 1 && game.screen instanceof SolarSystemMapScreen) { phase = 2; mark = ticks; }
                if (phase == 1) CosmosClientSmoke.require(ticks - mark < 60, "M must open the solar system map in " + place.name());
                if (phase == 2 && ticks == mark + 6) {
                    var screen = (SolarSystemMapScreen) game.screen;
                    float[] you = screen.playerAt();
                    var on = CelestialBodies.forSurface(place.dimension()).map(MapWorld::of).orElse(null);
                    if (place.dimension().equals(Level.NETHER)) {
                        CosmosClientSmoke.require(you == null, "In the Nether the map must not show you in the solar system");
                    } else {
                        MapWorld near = on != null ? on : MapWorld.MARS;
                        float[] at = screen.drawnAt(near);
                        CosmosClientSmoke.require(you != null && gap(you, at) < (on != null ? 4 : 14),
                                "In " + place.name() + " the map must show you at " + near.id() + ": " + Arrays.toString(you) + " against " + Arrays.toString(at));
                    }
                    shot(game, "2" + (14 + 2 * visit) + "-map-from-" + place.name() + ".png");
                }
                if (phase == 2 && ticks == mark + 8) { ((SolarSystemMapScreen) game.screen).keyPressed(SolarSystemMap.KEY.getKey().getValue(), 0, 0); phase = 3; }
                if (phase == 3 && game.screen == null) { phase = 0; next(); }
                CosmosClientSmoke.require(ticks < 1200, "The map test never got through " + place.name());
            }
            case 9 -> {
                var place = VISITS.get(visit);
                boolean finished;
                if (place.dimension().equals(Level.NETHER)) {
                    if (ticks == 10) CosmosClientSmoke.require(WorldPointer.lastMarker() == null, "There is no pointer in the Nether");
                    finished = ticks > 12;
                } else if (phase == 0) {
                    finished = pointer(game, place.name(), place.target(), place.bright(), "2" + (15 + 2 * visit) + "-pointer-" + place.name() + "-" + place.target().id());
                    if (finished && place.dimension().equals(CelestialBodies.SPACE)) { phase = 1; ticks = 0; finished = false; }
                } else {
                    finished = pointer(game, "space", MapWorld.SUN, true, "228-pointer-space-sun");
                }
                if (finished) {
                    phase = 0;
                    if (++visit < VISITS.size()) { step = 8; ticks = 0; } else next();
                }
            }
            case 10 -> {
                if (ticks == 1) {
                    WorldPointer.point(null);
                    SolarSystemMapScreen.resetView();
                    if (cloudsBefore != null) { game.options.cloudStatus().set(cloudsBefore); cloudsBefore = null; }
                    if (SolarSystemMapScreen.trueScale()) throw new AssertionError("COSMOS_SMOKE: the map must be back in its readable view");
                    CosmosClientSmoke.server(player -> {
                        CelestialBodies.moonClockShift = 0;
                        var earth = player.getServer().overworld();
                        if (dayBefore >= 0) { earth.setDayTime(dayBefore); dayBefore = -1; }
                        player.stopRiding();
                        earth.getChunk(4200 >> 4, -1300 >> 4);
                        int ground = earth.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, 4200, -1300);
                        player.teleportTo(earth, 4200.5, ground + 20, -1300.5, 0, 0);
                    });
                }
                if (ticks > 80 && CosmosClientSmoke.ready(Level.OVERWORLD)) {
                    System.out.println("COSMOS_SMOKE: solar system map: done");
                    step = 0; ticks = 0; visit = 0; phase = 0;
                    return true;
                }
                CosmosClientSmoke.require(ticks < 1200, "Never got back to Earth after the map test");
            }
        }
        return false;
    }
    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: map step " + step); }

    private static boolean pointer(Minecraft game, String where, MapWorld world, boolean bright, String shot) throws Exception {
        if (ticks == 1) {
            WorldPointer.point(world);
            var camera = game.gameRenderer.getMainCamera();
            double time = game.level.getGameTime() + game.getTimer().getGameTimeDeltaPartialTick(false);
            expected = world == MapWorld.SUN && WorldPointer.packSun(game.level)
                    ? PackSky.packSun(game.level.getTimeOfDay(game.getTimer().getGameTimeDeltaPartialTick(false))).normalize()
                    : skyDirection(game.level.dimension(), camera.getPosition(), world, time);
            var scene = WorldPointer.scene(game.level, camera, game.getTimer().getGameTimeDeltaPartialTick(false));
            Vec3 pointed = WorldPointer.skyDirection(scene, world);
            CosmosClientSmoke.require(pointed != null && Math.toDegrees(Math.acos(Math.clamp(pointed.dot(expected), -1, 1))) < 0.05,
                    "From " + where + " the pointer must lead to " + world.id() + " where its sky shows it: " + pointed + " against " + expected);
            yaw = (float) Math.toDegrees(Math.atan2(-expected.x, expected.z));
            pitch = (float) -Math.toDegrees(Math.asin(Math.clamp(expected.y, -1, 1)));
            Vec3 direction = expected;
            CosmosClientSmoke.server(player -> CosmosClientSmoke.look(player, player.position(), player.position().add(direction)));
        }
        if (ticks == 12) {
            var marker = WorldPointer.lastMarker();
            int width = game.getWindow().getGuiScaledWidth(), height = game.getWindow().getGuiScaledHeight();
            CosmosClientSmoke.require(marker != null && marker.world() == world && marker.inView()
                            && Math.abs(marker.x() - width / 2f) < 3 && Math.abs(marker.y() - height / 2f) < 3,
                    "From " + where + ", looking where the pointer leads, " + world.id() + "'s brackets must be in the middle of the screen: " + marker);
            System.out.println("COSMOS_SMOKE: pointer from " + where + " to " + world.id() + ": " + MapWorld.km(marker.distance()) + " km"
                    + (marker.belowHorizon() ? ", below the horizon" : "") + "; brackets at " + Math.round(marker.x()) + ", " + Math.round(marker.y()));
            if (bright) { game.options.hideGui = true; mark = (int) CosmosClientSmoke.framesDrawn(); }
        }
        if (ticks >= 16 && ticks < 19 && bright && game.options.hideGui && CosmosClientSmoke.framesDrawn() < mark + 2) ticks--;
        if (ticks == 16 && bright) {
            try (NativeImage image = Screenshot.takeScreenshot(game.getMainRenderTarget())) {
                int cx = image.getWidth() / 2, cy = image.getHeight() / 2, off = image.getHeight() / 4;
                double middle = patch(image, cx, cy, 3);
                double around = (patch(image, cx + off, cy, 3) + patch(image, cx - off, cy, 3) + patch(image, cx, cy + off, 3) + patch(image, cx, cy - off, 3)) / 4;
                System.out.println("COSMOS_SMOKE: " + world.id() + " from " + where + " where the pointer leads: brightness " + String.format("%.1f", middle)
                        + " in the middle, " + String.format("%.1f", around) + " round it");
                CosmosClientSmoke.require(middle > 35 && middle > 2 * around + 10, "From " + where + ", " + world.id() + " must fill the middle of the view where the pointer leads: "
                        + middle + " against " + around);
            }
            game.options.hideGui = false;
        }
        if (ticks == 20) CosmosClientSmoke.captureWithGui(shot + ".png");
        if (ticks == 24) {
            Vec3 across = expected.cross(new Vec3(0, 1, 0));
            if (across.lengthSqr() < 0.01) across = expected.cross(new Vec3(1, 0, 0));
            Vec3 look = across.normalize();
            CosmosClientSmoke.server(player -> CosmosClientSmoke.look(player, player.position(), player.position().add(look)));
        }
        if (ticks == 36) {
            var marker = WorldPointer.lastMarker();
            int width = game.getWindow().getGuiScaledWidth(), height = game.getWindow().getGuiScaledHeight();
            CosmosClientSmoke.require(marker != null && !marker.inView(), "From " + where + ", looking away from " + world.id() + ", it must be out of view: " + marker);
            var rotation = game.gameRenderer.getMainCamera().rotation();
            var left = new Vector3f(-1, 0, 0).rotate(rotation);
            var up = new Vector3f(0, 1, 0).rotate(rotation);
            Vec3 to = marker.direction();
            double right = -(to.x * left.x + to.y * left.y + to.z * left.z), above = to.x * up.x + to.y * up.y + to.z * up.z;
            double wanted = Math.atan2(-above, right), shown = marker.arrowAngle();
            double off = Math.toDegrees(Math.abs(Math.atan2(Math.sin(shown - wanted), Math.cos(shown - wanted))));
            boolean edge = marker.arrowX() < 30 || marker.arrowX() > width - 30 || marker.arrowY() < 30 || marker.arrowY() > height - 70;
            System.out.println("COSMOS_SMOKE: pointer from " + where + " to " + world.id() + " out of view: arrow at " + Math.round(marker.arrowX()) + ", "
                    + Math.round(marker.arrowY()) + ", " + String.format("%.1f", off) + " degrees from the way to turn");
            CosmosClientSmoke.require(edge && off < 10, "From " + where + ", the arrow must stand at the edge the way to turn to " + world.id() + ": "
                    + off + " degrees off, " + marker);
        }
        if (ticks == 38) CosmosClientSmoke.captureWithGui(shot + "-arrow.png");
        return ticks > 42 && !CosmosClientSmoke.capturing();
    }

    private static Vec3 skyDirection(ResourceKey<Level> dimension, Vec3 camera, MapWorld world, double time) {
        Vec3 target = world.spacePosition(time);
        if (dimension.equals(CelestialBodies.SPACE)) return target.subtract(camera).normalize();
        CelestialBody body = dimension.equals(Level.OVERWORLD) ? CelestialBodies.EARTH : CelestialBodies.forSurface(dimension).orElseThrow();
        Vec3 observer = body.spacePosition(camera, time);
        return body.frameAt(camera.x, camera.z, time).toSurface(target.subtract(observer)).normalize();
    }
    private static void goTo(ServerPlayer player, Visit place) {
        var server = player.getServer();
        var level = server.getLevel(place.dimension());
        double time = server.overworld().getGameTime() + 40;
        player.stopRiding();
        Vec3 at;
        if (place.dimension().equals(CelestialBodies.SPACE)) {
            Vec3 mars = CelestialBodies.MARS.center(time), sun = CelestialBodies.sunPosition(time).subtract(mars).normalize();
            at = mars.add(sun.scale(6_500));
            at = new Vec3(at.x, Math.clamp(at.y, -1900, 1900), at.z);
        } else if (place.dimension().equals(Level.NETHER)) {
            at = new Vec3(8.5, 100, 8.5);
        } else {
            if (place.dimension().equals(CelestialBodies.MOON_DIMENSION)) CelestialBodies.moonClockShift = moonShift(time, true);
            int x = place.dimension().equals(CelestialBodies.MOON_DIMENSION) ? (int) CelestialBodies.MOON_NEAR_SIDE_X : 600, z = 0;
            level.getChunk(x >> 4, z >> 4);
            int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
            at = new Vec3(x + 0.5, Math.min(ground + 30, level.getMaxBuildHeight() - 4), z + 0.5);
        }
        player.teleportTo(level, at.x, at.y, at.z, 0, 0);
        player.getAbilities().flying = true; player.onUpdateAbilities();
        CosmosClientSmoke.look(player, at, at.add(0, 0, 1));
    }
    private static double moonShift(double time, boolean newMoon) {
        Vec3 sun = CelestialBodies.sunPosition(time).normalize().scale(newMoon ? 1 : -1);
        double best = 0, bestDot = -2;
        for (int i = 0; i < 720; i++) {
            double shift = CelestialBodies.moonMonth() * i / 720.0;
            Vec3 moon = CelestialBodies.atMoonShift(shift, () -> CelestialBodies.MOON.center(time)).normalize();
            double dot = moon.dot(sun);
            if (dot > bestDot) { bestDot = dot; best = shift; }
        }
        return best;
    }
    private static String[] facts(MapWorld world) {
        return switch (world) {
            case SUN -> new String[] {"Landing: No"};
            case MERCURY -> new String[] {"Gravity: 0.38 g", "Day: 1 h", "Year: 88 days"};
            case VENUS -> new String[] {"Gravity: 0.90 g", "Day: 40 min", "Year: 225 days"};
            case EARTH -> new String[] {"From you: here", "Gravity: 1 g", "Day: 20 min", "Year: 365 days"};
            case MOON -> new String[] {"Gravity: 1/6 g", "Day: 2 h", "Orbit: Round Earth in 6 days, " + MapWorld.km(CelestialBodies.MOON_ORBIT_RADIUS) + " km out", "From Earth: "};
            case MARS -> new String[] {"Gravity: 0.38 g", "Day: 20 min", "Year: 687 days"};
            case JUPITER -> new String[] {"Gravity: 0.80 g", "Day: 2 h"};
            case SATURN -> new String[] {"Gravity: 1.06 g", "Day: 2 h 9 min"};
            case CERES, VESTA, PALLAS, HYGIEA -> new String[] {};
            case DIONE, RHEA, TITAN, IAPETUS -> new String[] {};
            case IO, EUROPA, GANYMEDE, CALLISTO -> new String[] {};
            case WORMHOLE, GARGANTUA, PANTAGRUEL, PANURGE, THELEME, FAR_WORMHOLE -> new String[] {};
        };
    }
    private static void checkBearing(MapWorld world, float[] sun, float[] at, double time, String view) {
        Vec3 real = world.fromSun(time);
        double drawn = Math.atan2(at[1] - sun[1], at[0] - sun[0]), truth = Math.atan2(real.z, real.x);
        double off = Math.toDegrees(Math.abs(Math.atan2(Math.sin(drawn - truth), Math.cos(drawn - truth))));
        CosmosClientSmoke.require(off < 1, "The " + view + " map must show " + world.id() + " at its true bearing from the Sun: " + off + " degrees off");
    }
    private static double gap(float[] a, float[] b) { return Math.hypot(a[0] - b[0], a[1] - b[1]); }
    private static double flat(Vec3 v) { return Math.hypot(v.x, v.z); }
    private static double patch(NativeImage image, int cx, int cy, int radius) {
        double sum = 0;
        int count = 0;
        for (int y = cy - radius; y <= cy + radius; y++)
            for (int x = cx - radius; x <= cx + radius; x++) {
                int c = image.getPixelRGBA(x, y);
                sum += 0.2126 * (c & 0xFF) + 0.7152 * ((c >> 8) & 0xFF) + 0.0722 * ((c >> 16) & 0xFF);
                count++;
            }
        return sum / count;
    }
    private static void shot(Minecraft game, String file) throws Exception {
        try (NativeImage image = Screenshot.takeScreenshot(game.getMainRenderTarget())) {
            var folder = game.gameDirectory.toPath().resolve("screenshots");
            Files.createDirectories(folder);
            image.writeToFile(folder.resolve(file));
        }
        CosmosClientSmoke.CAPTURES.incrementAndGet();
        System.out.println("COSMOS_SMOKE: captured " + file);
    }
    private static final class KeyMappingClick {
        static void press() { KeyMapping.click(SolarSystemMap.KEY.getKey()); }
    }
    private SolarMapSmoke() {}
}
