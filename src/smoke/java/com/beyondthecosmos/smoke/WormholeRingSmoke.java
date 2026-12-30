package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.PlanetShape;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

final class WormholeRingSmoke {
    private static int step, ticks, view;
    private static final List<String> FAILURES = new ArrayList<>();

    private record View(String name, double out, double apart, String look, boolean lineCheck) {}
    private static final double FAR_OFF = 250_000 * CelestialBody.KSP_SCALE;
    private static final List<View> VIEWS = List.of(
            new View("ring-102-saturn", 1.02, 90, "saturn", true),
            new View("ring-110-saturn", 1.10, 90, "saturn", true),
            new View("ring-130-saturn", 1.30, 90, "saturn", true),
            new View("ring-150-saturn", 1.50, 90, "saturn", true),
            new View("ring-110-away", 1.10, 90, "away", false),
            new View("ring-110-mouth", 1.10, 90, "mouth", false),
            new View("ring-300-saturn25", 3.0, 25, "saturn", false),
            new View("far-mouth", FAR_OFF / Gargantua.MOUTH_RADIUS, 0, "far", false));

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        switch (step) {
            case 0 -> {
                if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next();
                CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            }
            case 1 -> {
                if (view >= VIEWS.size()) { next(); return false; }
                View v = VIEWS.get(view);
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    long now = player.level().getGameTime();
                    Vec3 mouth = CelestialBodies.WORMHOLE.center(now), saturn = CelestialBodies.SATURN.center(now);
                    Vec3 eye, target;
                    if (v.look().equals("far")) {
                        Vec3 toHole = Gargantua.ORIGIN.subtract(CelestialBodies.FAR_WORMHOLE.center(now)).normalize();
                        eye = mouth.subtract(toHole.scale(FAR_OFF));
                        target = mouth;
                    } else {
                        Vec3 s0 = saturn.subtract(mouth).normalize(), left = new Vec3(0, 1, 0).cross(s0).normalize();
                        double a = Math.toRadians(v.apart());
                        Vec3 out = s0.scale(Math.cos(a)).add(left.scale(Math.sin(a))).scale(-1);
                        double scale = PlanetShape.round() ? 1 : 1 / Math.max(Math.abs(out.x), Math.max(Math.abs(out.y), Math.abs(out.z)));
                        eye = mouth.add(out.scale(v.out() * scale * Gargantua.MOUTH_RADIUS));
                        target = switch (v.look()) {
                            case "away" -> eye.add(out.scale(1_000_000));
                            case "mouth" -> mouth;
                            default -> saturn;
                        };
                    }
                    CosmosClientSmoke.lookTrue(player, eye, target);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                });
                if (ticks == 100) CosmosClientSmoke.capture(v.name() + ".png");
                if (ticks >= 130 && !CosmosClientSmoke.capturing()) {
                    BufferedImage image = JupiterSmoke.shot(game, v.name() + ".png");
                    if (image != null) {
                        judge(game, image, v);
                        view++;
                        ticks = 0;
                    }
                }
                CosmosClientSmoke.require(ticks < 600, "The shot " + v.name() + ".png was never checked");
            }
            case 2 -> {
                System.out.println("COSMOS_SMOKE: wormholering: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
                CosmosClientSmoke.require(FAILURES.isEmpty(), "The wormhole's ring: " + String.join("; ", FAILURES));
                return true;
            }
            default -> { return true; }
        }
        return false;
    }

    private static void judge(Minecraft game, BufferedImage image, View v) {
        long time = game.level.getGameTime();
        Vec3 eye = CosmosClientSmoke.truly(game.gameRenderer.getMainCamera().getPosition(), time);
        Vec3 mouth = CelestialBodies.WORMHOLE.center(time), saturn = CelestialBodies.SATURN.center(time);
        double out = eye.distanceTo(mouth) / Gargantua.MOUTH_RADIUS;
        double[] spread = JupiterSmoke.spread(image);
        double[] at = JupiterSmoke.onScreen(game, saturn, CelestialBodies.SATURN.halfSize());
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: wormholering %s: %.3f radii from the mouth's middle; the shot's mean %.1f (patches %.1f to %.1f); Saturn %.0f px in radius at %.0f, %.0f, within it %.1f",
                v.name(), out, spread[0], spread[1], spread[2], at[2], at[0], at[1], JupiterSmoke.mean(image, at, at[2] * 0.7)));
        if (v.look().equals("mouth")) {
            double inside = JupiterSmoke.most(image, new double[] {image.getWidth() / 2.0, image.getHeight() / 2.0}, Math.min(image.getWidth(), image.getHeight()) * 0.3);
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: wormholering %s: in the mouth the brightest %.1f", v.name(), inside));
            if (!CosmosClientSmoke.shaderPackRun() && !(inside > 60)) fail(v.name() + ": in the mouth the far side's sky must show, Gargantua's light in it: the brightest " + inside);
        }
        if (!v.lineCheck()) return;
        Vec3 toMouth = mouth.subtract(eye).normalize(), s = saturn.subtract(eye).normalize();
        Vec3 n = s.subtract(toMouth.scale(s.dot(toMouth))).normalize(), w = toMouth.cross(n).normalize();
        double[] p1 = JupiterSmoke.onScreen(game, eye.add(n.scale(Math.cos(0.05)).add(w.scale(-Math.sin(0.05))).scale(1.0E6)), 0);
        double[] p2 = JupiterSmoke.onScreen(game, eye.add(n.scale(Math.cos(0.05)).add(w.scale(Math.sin(0.05))).scale(1.0E6)), 0);
        double[] p3 = JupiterSmoke.onScreen(game, eye.add(n.add(toMouth.scale(0.2)).normalize().scale(1.0E6)), 0);
        double ux = p2[0] - p1[0], uy = p2[1] - p1[1], ul = Math.hypot(ux, uy);
        ux /= ul; uy /= ul;
        double vx = -uy, vy = ux;
        if ((p3[0] - p1[0]) * vx + (p3[1] - p1[1]) * vy < 0) { vx = -vx; vy = -vy; }
        double dist = (at[0] - p1[0]) * vx + (at[1] - p1[1]) * vy;
        if (!(Math.abs(dist) < 0.9 * at[2])) {
            fail(v.name() + ": the line must cross Saturn (" + dist + " px from its middle, " + at[2] + " in radius)");
            return;
        }
        double half = Math.sqrt(at[2] * at[2] - dist * dist), fx = at[0] - vx * dist, fy = at[1] - vy * dist;
        double across = 0, beside = 0, toward = 0, away = 0;
        int count = 0;
        for (int k = 0; k <= 24; k++) {
            double t = (k / 12.0 - 1) * 0.8 * half, qx = fx + ux * t, qy = fy + uy * t;
            across += Math.abs(lum(image, qx, qy, vx, vy, 4) - lum(image, qx, qy, vx, vy, -4));
            beside += (Math.abs(lum(image, qx, qy, vx, vy, 20) - lum(image, qx, qy, vx, vy, 28))
                    + Math.abs(lum(image, qx, qy, vx, vy, -20) - lum(image, qx, qy, vx, vy, -28))) / 2;
            toward += lum(image, qx, qy, vx, vy, 40);
            away += lum(image, qx, qy, vx, vy, -40);
            count++;
        }
        across /= count; beside /= count; toward /= count; away /= count;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: wormholering %s: across the line (%.0f px from Saturn's middle, along %.2f, %.2f) the step in brightness %.1f, beside it %.1f; 40 px toward the mouth %.1f, away from it %.1f",
                v.name(), dist, ux, uy, across, beside, toward, away));
        if (!CosmosClientSmoke.shaderPackRun() && !(across <= 2.5 * beside + 6))
            fail(v.name() + ": no line must cut Saturn where the plane square to the way to the mouth runs through the eye: a step of " + across + " across it, " + beside + " beside it");
    }

    private static double lum(BufferedImage image, double x, double y, double vx, double vy, double k) {
        return JupiterSmoke.mean(image, new double[] {x + vx * k, y + vy * k}, 1.5);
    }

    static boolean walks() { return false; }

    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: wormholering step " + step); }
    private static void fail(String what) {
        System.out.println("COSMOS_SMOKE: wormholering FAILED: " + what);
        synchronized (FAILURES) { FAILURES.add(what); }
    }

    private WormholeRingSmoke() {}
}
