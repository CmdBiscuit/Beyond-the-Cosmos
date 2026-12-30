package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.map.MapWorld;
import com.beyondthecosmos.client.map.OrbitMapScreen;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.SpaceSkyRenderer;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.DeepSpace;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceFrame;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class JupiterMoonsSmoke {
    private static int step, ticks;
    private static final List<String> FAILURES = new ArrayList<>();
    private static double[] globeAt;
    private static double apartAt;
    private static String slotAt = "";

    static boolean tick(Minecraft game) throws Exception {
        ticks++;
        CosmosClientSmoke.done();
        boolean pack = CosmosClientSmoke.shaderPackRun();
        var moons = CelestialBodies.JUPITER_MOONS;
        switch (step) {
            case 0 -> {
                if (ticks == 5) for (CelestialBody moon : moons) {
                    long lap = CelestialBodies.moonOrbit(moon.id()).period(), time = game.level.getGameTime();
                    int dark = 0, lit = 0, looks = 4000;
                    for (int k = 0; k < looks; k++) {
                        double share = SpaceSkyRenderer.sunShare(moon, time + lap * (double) k / looks);
                        if (share == 0) dark++;
                        if (share == 1) lit++;
                    }
                    double wide = 2 * Math.asin(CelestialBodies.JUPITER.halfSize() / CelestialBodies.moonOrbit(moon.id()).radius()) / (2 * Math.PI);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jmoons: %s is in Jupiter's shadow for %.2f%% of a lap (Jupiter is %.2f%% of a lap wide from it), in full sunlight for %.2f%%",
                            moon.id(), 100.0 * dark / looks, 100 * wide, 100.0 * lit / looks));
                    if (Math.abs((double) dark / looks - wide) > 0.25 * wide + 0.002) fail(moon.id() + " must get no light while Jupiter hides the Sun from it: " + 100.0 * dark / looks + "% of a lap, Jupiter " + 100 * wide + "% wide");
                    if (lit < 0.9 * looks) fail(moon.id() + " must be in full sunlight for the rest of its lap: " + 100.0 * lit / looks + "%");
                }
                if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next();
                CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            }
            case 1, 2, 3, 4 -> {
                CelestialBody moon = moons.get(step - 1);
                String file = "jmoon-" + moon.id() + ".png";
                if (ticks == 1) place(game, moon, 3.2, 12, 0.2);
                if (ticks == 40) { apartAt = apart(game, moon); slotAt = SpaceFrame.at(game.player.position()).id(); }
                if (ticks == 80) CosmosClientSmoke.capture(file);
                if (ticks > 80 && globeAt == null && !CosmosClientSmoke.capturing()) globeAt = JupiterSmoke.onScreen(game, moon.center(game.level.getGameTime()), moon.halfSize());
                if (ticks >= 110) {
                    BufferedImage image = JupiterSmoke.shot(game, file);
                    if (image != null && globeAt != null && !outside(image, globeAt, moon)) {
                        globeAt = null;
                        next();
                    } else if (image != null && globeAt != null) {
                        double[] colour = colour(image, globeAt, globeAt[2] * 0.45);
                        double rim = ring(image, globeAt, PlanetShape.round() ? 1.04 : 1.80), beyond = ring(image, globeAt, PlanetShape.round() ? 1.30 : 2.15);
                        double now = apart(game, moon), drift = Math.abs(now - apartAt);
                        String slot = SpaceFrame.at(game.player.position()).id();
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: %s: %s %.0f px in radius: its middle %.0f, %.0f, %.0f of 255 (red, green, blue); just past its edge %.1f, farther out %.1f; in the slot %s (%s forty ticks in), %.0f blocks from its middle then and %.0f now (it goes %.0f blocks a second)",
                                file, moon.id(), globeAt[2], colour[0], colour[1], colour[2], rim, beyond, slot, slotAt, apartAt, now,
                                moon.orbitalVelocity(game.level.getGameTime()).length() * 20));
                        if (!slot.equals(moon.id()) || !slotAt.equals(moon.id())) fail("a player beside " + moon.id() + " must be in its own slot of space: " + slot);
                        if (drift > 3) fail("beside " + moon.id() + " a player must stay where they are against it: " + drift + " blocks in seventy ticks");
                        if (!pack) {
                            double value = (colour[0] + colour[1] + colour[2]) / 3;
                            if (moon == CelestialBodies.IO) {
                                if (value < 70 || !(colour[0] > 1.25 * colour[2] && colour[1] > 1.12 * colour[2])) fail("Io must be lit and sulphur yellow: " + colour[0] + ", " + colour[1] + ", " + colour[2]);
                            } else if (moon == CelestialBodies.EUROPA) {
                                boolean ice = value >= 110 && colour[0] >= colour[2];
                                boolean rust = value >= 50 && colour[0] > 1.3 * colour[2] && colour[1] > 1.05 * colour[2];
                                if (!ice && !rust) fail("Europa must be lit: bright ice, a little warm, or its rust-brown ground: " + colour[0] + ", " + colour[1] + ", " + colour[2]);
                            } else if (moon == CelestialBodies.GANYMEDE) {
                                if (value < 45 || value > 190 || colour[0] < colour[2]) fail("Ganymede must be lit, grey-brown: " + colour[0] + ", " + colour[1] + ", " + colour[2]);
                            } else if (value < 14 || value > 120 || colour[0] < colour[2]) fail("Callisto must be lit and dark: " + colour[0] + ", " + colour[1] + ", " + colour[2]);
                            if (rim > 3) fail("nothing may show past " + moon.id() + "'s edge (it has no air to see): " + rim);
                            if (beyond > 3) fail("nothing may show past " + moon.id() + " (no halo): " + beyond);
                        }
                        globeAt = null;
                        next();
                    }
                }
                CosmosClientSmoke.require(ticks < 400, "The shot of " + moon.id() + " was never checked");
            }
            case 5, 6 -> {
                CelestialBody moon = step == 5 ? CelestialBodies.IO : CelestialBodies.CALLISTO;
                String file = "jmoon-" + moon.id() + "-night.png";
                if (ticks == 1) place(game, moon, 3.2, 180, 0);
                if (ticks == 80) CosmosClientSmoke.capture(file);
                if (ticks > 80 && globeAt == null && !CosmosClientSmoke.capturing()) globeAt = JupiterSmoke.onScreen(game, moon.center(game.level.getGameTime()), moon.halfSize());
                if (ticks >= 110) {
                    BufferedImage image = JupiterSmoke.shot(game, file);
                    if (image != null && globeAt != null && !outside(image, globeAt, moon)) {
                        globeAt = null;
                        next();
                    } else if (image != null && globeAt != null) {
                        double night = JupiterSmoke.mean(image, globeAt, globeAt[2] * 0.25);
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: %s: %s's night side %.2f of 255 in its middle", file, moon.id(), night));
                        if (!pack && night > 1.5) fail(moon.id() + "'s night side must be black: " + night);
                        globeAt = null;
                        next();
                    }
                }
                CosmosClientSmoke.require(ticks < 400, "The shot of " + moon.id() + "'s night side was never checked");
            }
            case 7 -> {
                var jupiter = CelestialBodies.JUPITER;
                var io = CelestialBodies.IO;
                if (ticks == 1) {
                    Vec3 drawn = JupiterSmoke.drawnSun(game);
                    CosmosClientSmoke.server(player -> {
                        long time = player.level().getGameTime();
                        Vec3 from = io.center(time), to = jupiter.center(time), sun = JupiterSmoke.sunFrom(drawn, from, time);
                        Vec3 out = to.subtract(from).normalize().scale(0.9).add(sun.scale(0.3)).add(0, 0.25, 0).normalize();
                        CosmosClientSmoke.lookTrue(player, from.add(out.scale(io.halfSize() * 2.6)), to);
                        player.getAbilities().flying = true;
                        player.onUpdateAbilities();
                    });
                }
                if (ticks == 80) CosmosClientSmoke.capture("jmoons-jupiter-from-io.png");
                if (ticks > 80 && globeAt == null && !CosmosClientSmoke.capturing()) globeAt = JupiterSmoke.onScreen(game, jupiter.center(game.level.getGameTime()), jupiter.halfSize());
                if (ticks >= 110) {
                    BufferedImage image = JupiterSmoke.shot(game, "jmoons-jupiter-from-io.png");
                    if (image != null && globeAt != null) {
                        double most = JupiterSmoke.most(image, globeAt, Math.max(4, globeAt[2]));
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: jmoons-jupiter-from-io.png: Jupiter %.1f px in radius at %.0f, %.0f: its brightest %.1f of 255", globeAt[2], globeAt[0], globeAt[1], most));
                        if (!pack && most < 30) fail("from Io Jupiter must be seen: " + most);
                        if (globeAt[2] < 60) fail("from Io Jupiter must stand wide in the sky: " + globeAt[2] + " px in radius");
                        globeAt = null;
                        next();
                    }
                }
                CosmosClientSmoke.require(ticks < 400, "The shot of Jupiter from Io was never checked");
            }
            case 8 -> {
                if (ticks == 1) game.setScreen(new OrbitMapScreen());
                if (ticks == 5) OrbitMapScreen.view(MapWorld.JUPITER, CelestialBodies.CALLISTO_ORBIT.farthest() * 4.2, 0.5, 1.25);
                if (ticks == 40) {
                    for (CelestialBody moon : moons) {
                        float[] at = OrbitMapScreen.worldShown(MapWorld.of(moon));
                        System.out.println("COSMOS_SMOKE: jmoons: on the map " + moon.id() + (at == null ? " is not shown" : String.format(Locale.ROOT, "'s mark is at %.0f, %.0f", at[0], at[1])));
                        if (at == null || at[0] < 0 || at[1] < 0 || at[0] > game.getWindow().getGuiScaledWidth() || at[1] > game.getWindow().getGuiScaledHeight())
                            fail(moon.id() + " must be marked on the map round Jupiter");
                    }
                    Screenshot.grab(game.gameDirectory, "jmoons-map.png", game.getMainRenderTarget(), message -> {});
                }
                if (ticks == 50) OrbitMapScreen.view(MapWorld.GANYMEDE, CelestialBodies.GANYMEDE.halfSize() * 7, 0.5, 0.5);
                if (ticks == 90) Screenshot.grab(game.gameDirectory, "jmoons-map-ganymede.png", game.getMainRenderTarget(), message -> {});
                if (ticks == 100) { game.setScreen(null); next(); }
            }
            case 9 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> player.teleportTo(player.server.overworld(), 4200.5, 300, -1300.5, 0, 0));
                if (ticks > 20 && CosmosClientSmoke.ready(Level.OVERWORLD)) {
                    System.out.println("COSMOS_SMOKE: jmoons: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
                    CosmosClientSmoke.require(FAILURES.isEmpty(), "Jupiter's moons: " + String.join("; ", FAILURES));
                    step = 0;
                    return true;
                }
                CosmosClientSmoke.require(ticks < 900, "The player never came back to Earth");
            }
            default -> throw new AssertionError("COSMOS_SMOKE: jmoons: no step " + step);
        }
        return false;
    }

    private static void place(Minecraft game, CelestialBody moon, double radii, double fromSun, double over) {
        Vec3 drawn = JupiterSmoke.drawnSun(game);
        CosmosClientSmoke.server(player -> {
            long time = player.level().getGameTime();
            Vec3 center = moon.center(time), sun = JupiterSmoke.sunFrom(drawn, center, time);
            Vec3 level = new Vec3(sun.x, 0, sun.z);
            if (level.lengthSqr() < 0.04) {
                Vec3 real = CelestialBodies.sunPosition(time).subtract(center);
                level = new Vec3(real.x, 0, real.z);
            }
            level = level.normalize();
            Vec3 side = new Vec3(0, 1, 0).cross(level);
            double turn = Math.toRadians(fromSun), up = Math.toRadians(30 * over);
            Vec3 flat = level.scale(Math.cos(turn)).add(side.scale(Math.sin(turn)));
            Vec3 from = flat.scale(Math.cos(up)).add(0, Math.sin(up), 0);
            Vec3 place = center.add(from.scale(moon.halfSize() * radii));
            if (DeepSpace.home(place, time) != moon) fail("a place " + radii + " of its size from " + moon.id() + " must be its slot's (it keeps " + DeepSpace.hold(moon, time) + " blocks; its reach " + Gravity.far(moon, time) + ")");
            CosmosClientSmoke.lookTrue(player, place, center);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
    }
    private static boolean outside(BufferedImage image, double[] at, CelestialBody moon) {
        if (Double.isFinite(at[0]) && Double.isFinite(at[1]) && at[2] < 10 * image.getHeight()) return true;
        fail(moon.id() + " must be seen from outside it: " + at[2] + " px in radius on the screen");
        return false;
    }
    private static double apart(Minecraft game, CelestialBody moon) {
        long time = game.level.getGameTime();
        return CosmosClientSmoke.truly(game.player.position(), time).distanceTo(moon.center(time));
    }
    private static double[] colour(BufferedImage image, double[] at, double radius) {
        double r = 0, g = 0, b = 0;
        int count = 0;
        for (int y = (int) (at[1] - radius); y <= at[1] + radius; y++) for (int x = (int) (at[0] - radius); x <= at[0] + radius; x++) {
            if (x < 0 || y < 0 || x >= image.getWidth() || y >= image.getHeight() || Math.hypot(x - at[0], y - at[1]) > radius) continue;
            int rgb = image.getRGB(x, y);
            r += (rgb >> 16) & 255; g += (rgb >> 8) & 255; b += rgb & 255;
            count++;
        }
        return count == 0 ? new double[3] : new double[] {r / count, g / count, b / count};
    }
    private static double ring(BufferedImage image, double[] at, double times) {
        double[] seen = new double[72];
        for (int k = 0; k < 72; k++) {
            double angle = k * Math.PI / 36;
            seen[k] = JupiterSmoke.mean(image, new double[] {at[0] + Math.cos(angle) * at[2] * times, at[1] + Math.sin(angle) * at[2] * times}, 1.5);
        }
        Arrays.sort(seen);
        return seen[54];
    }

    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: jmoons step " + step); }
    private static void fail(String what) {
        System.out.println("COSMOS_SMOKE: jmoons: FAILED: " + what);
        synchronized (FAILURES) { FAILURES.add(what); }
    }
    private JupiterMoonsSmoke() {}
}
