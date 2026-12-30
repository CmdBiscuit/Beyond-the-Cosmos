package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.SpaceSunlight;
import com.beyondthecosmos.power.Sunlight;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceFrame;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

final class EclipseSmoke {
    private static int step = -1, ticks, mark, view, lookTicks;
    private static final List<String> FAILURES = new ArrayList<>();
    private static volatile String serverFailure;
    private static volatile double hides = -1, panels = -1;
    private static volatile String placeSaid = "";
    private static volatile double heldShift = Double.NaN;
    private static volatile long heldFrom;
    private static double shiftBefore;
    private static int fovBefore = -1;
    private static BlockPos cube;
    private static Vec3 sun;
    private static double[] probeAt;
    private static final Map<String, Double> SEEN = new LinkedHashMap<>();

    private record View(String name, Vec3 eye, Vec3 target, Vec3 probe) {}
    private static final List<View> VIEWS = new ArrayList<>();

    private static final String[] PLACES = {"open", "earth-edge", "mercury", "moon"};

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (serverFailure != null) { fail(serverFailure); serverFailure = null; }
        holdMoon(game);
        if (game.player == null || game.level == null) return false;
        if (step == -1) {
            if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next(PLACES[0]);
            CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            return false;
        }
        if (step < PLACES.length) {
            if (visit(game, PLACES[step])) next(step + 1 < PLACES.length ? PLACES[step + 1] : "done");
            return false;
        }
        return finish(game);
    }

    private static boolean visit(Minecraft game, String place) {
        if (ticks == 1) {
            mark = 0;
            hides = -1;
            panels = -1;
            CosmosClientSmoke.server(p -> goTo(p, place));
        }
        if (!arrived(1)) return false;
        int t = ticks - mark;
        if (t == 40) {
            var s = SpaceSunlight.sun();
            sun = new Vec3(s.x, s.y, s.z);
            Vec3 at = game.player.position();
            Vec3 across = sun.cross(Math.abs(sun.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
            cube = BlockPos.containing(at.add(across.scale(12))).offset(-1, -1, -1);
            BlockPos corner = cube;
            CosmosClientSmoke.server(p -> {
                for (BlockPos each : BlockPos.betweenClosed(corner, corner.offset(2, 2, 2))) p.serverLevel().setBlockAndUpdate(each, Blocks.WHITE_CONCRETE.defaultBlockState());
            });
            Vec3 eye = game.player.getEyePosition();
            VIEWS.clear();
            VIEWS.add(new View(place + "-sky", eye, eye.add(sun.scale(100)), null));
            VIEWS.add(face(place + "-lit", cube, nearest(sun)));
            view = 0;
            lookTicks = 0;
        }
        if (t > 60 && view < VIEWS.size() && (view == 0 || game.level.getChunkSource().hasChunk(cube.getX() >> 4, cube.getZ() >> 4) || t > 400)) {
            if (looks(game, place)) view = VIEWS.size();
        }
        if (t > 60 && view >= VIEWS.size()) {
            judge(game, place);
            return true;
        }
        CosmosClientSmoke.require(t < 1200, "eclipse: " + place + " never finished");
        return false;
    }

    private static void goTo(ServerPlayer p, String place) {
        double time = p.level().getGameTime();
        Vec3 sunAt = CelestialBodies.sunPosition(time);
        CelestialBody earth = CelestialBodies.EARTH;
        Vec3 middle = earth.center(time), toSun = sunAt.subtract(middle).normalize();
        Vec3 flat = new Vec3(toSun.x, 0, toSun.z).normalize(), across = flat.cross(new Vec3(0, 1, 0)).normalize();
        Vec3 spot;
        CelestialBody before = null;
        switch (place) {
            case "open" -> spot = new Vec3(middle.x, 100, middle.z).add(across.scale(20 * earth.halfSize()));
            case "earth-edge" -> {
                before = earth;
                Vec3 back = middle.subtract(flat.scale(2.2 * earth.halfSize()));
                double lo = 0, hi = 2 * earth.halfSize();
                for (int i = 0; i < 60; i++) {
                    double mid = (lo + hi) / 2;
                    Vec3 o = back.add(across.scale(mid));
                    if (apart(o, middle, sunAt) < wide(o, middle, earth.halfSize())) lo = mid; else hi = mid;
                }
                spot = back.add(across.scale(lo));
            }
            case "mercury" -> {
                before = CelestialBodies.MERCURY;
                Vec3 m = before.center(time), way = m.subtract(sunAt).normalize();
                spot = null;
                for (double out : new double[] {1.2, 1.3, 1.1, 1.4, 1.5}) {
                    Vec3 o = sunAt.add(way.scale(out * CelestialBodies.sunDistance()));
                    if (Math.abs(o.y) < 1900 && others(o, before, sunAt, time).isEmpty()) { spot = o; break; }
                }
                if (spot == null) {
                    spot = sunAt.add(way.scale(1.2 * CelestialBodies.sunDistance()));
                    serverFailure = "No place in line with Mercury and the Sun was clear of the other worlds (Y " + Math.round(spot.y) + ")";
                }
            }
            case "moon" -> {
                before = CelestialBodies.MOON;
                double shift = moonOnSunwardNode(time);
                shiftBefore = CelestialBodies.moonClockShift;
                CelestialBodies.moonClockShift = shift;
                heldFrom = (long) time;
                heldShift = shift;
                Vec3 m = before.center(time), way = m.subtract(sunAt).normalize();
                spot = m.add(way.scale(1_200_000));
            }
            default -> throw new IllegalArgumentException(place);
        }
        Vec3 o = spot;
        double sunWide = Math.asin(Math.min(1, CelestialBodies.sunHalfSize() / sunAt.distanceTo(o)));
        if (before != null) {
            double w = wide(o, before.center(time), before.halfSize());
            hides = w >= sunWide ? 1 : (w / sunWide) * (w / sunWide);
            placeSaid = String.format(Locale.ROOT, "%s before the Sun %.4f deg from its middle; it %.4f deg wide (half), the Sun %.4f: %s",
                    before.id(), Math.toDegrees(apart(o, before.center(time), sunAt)), Math.toDegrees(w), Math.toDegrees(sunWide),
                    w >= sunWide ? "wider than the Sun" : String.format(Locale.ROOT, "narrower, its disc %.4f of the Sun's", hides));
        } else {
            hides = 0;
            placeSaid = "no world before the Sun";
        }
        List<String> also = others(o, before, sunAt, time);
        say("%s: the true place %.0f, %.0f, %.0f, %.0f blocks from the Sun; %s%s", place, o.x, o.y, o.z, sunAt.distanceTo(o), placeSaid,
                also.isEmpty() ? "" : "; also before the Sun: " + String.join(", ", also));
        if (!also.isEmpty()) serverFailure = place + ": another world stands before the Sun from the place chosen: " + String.join(", ", also);
        CosmosClientSmoke.toSpace(p, o, 0, 0);
        p.setDeltaMovement(Vec3.ZERO);
        p.getAbilities().flying = true;
        p.onUpdateAbilities();
        p.getInventory().setItem(p.getInventory().selected, new ItemStack(Items.WHITE_CONCRETE));
    }

    private static double moonOnSunwardNode(double time) {
        long month = CelestialBodies.moonMonth();
        double best = Double.NaN, bestFacing = -2;
        int steps = 720;
        for (int i = 0; i < steps; i++) {
            double a = month * (double) i / steps, b = month * (double) (i + 1) / steps;
            double ya = moonHeight(time, a), yb = moonHeight(time, b);
            if (Math.signum(ya) == Math.signum(yb)) continue;
            for (int k = 0; k < 60; k++) {
                double mid = (a + b) / 2, ym = moonHeight(time, mid);
                if (Math.signum(ym) == Math.signum(ya)) { a = mid; ya = ym; } else b = mid;
            }
            double shift = (a + b) / 2;
            double facing = CelestialBodies.atMoonShift(shift, () -> {
                Vec3 e = CelestialBodies.EARTH.center(time);
                return CelestialBodies.MOON.center(time).subtract(e).normalize().dot(CelestialBodies.sunPosition(time).subtract(e).normalize());
            });
            if (facing > bestFacing) { bestFacing = facing; best = shift; }
        }
        double chosen = best;
        say("the Moon put where its orbit crosses the planets' plane toward the Sun: shift %.0f ticks (a month is %d), its way from Earth %.3f toward the Sun",
                chosen, month, bestFacing);
        return chosen;
    }
    private static double moonHeight(double time, double shift) {
        return CelestialBodies.atMoonShift(shift, () -> CelestialBodies.MOON.center(time).y - CelestialBodies.EARTH.center(time).y);
    }
    private static void holdMoon(Minecraft game) {
        if (Double.isNaN(heldShift) || game.level == null) return;
        CelestialBodies.moonClockShift = heldShift - (game.level.getGameTime() - heldFrom);
    }
    private static void letMoonGo() {
        heldShift = Double.NaN;
        CelestialBodies.moonClockShift = shiftBefore;
    }

    private static List<String> others(Vec3 from, CelestialBody but, Vec3 sunAt, double time) {
        double sunAway = sunAt.distanceTo(from), sunWide = Math.asin(Math.min(1, CelestialBodies.sunHalfSize() / sunAway));
        List<String> found = new ArrayList<>();
        for (CelestialBody body : CelestialBodies.ALL) {
            if (body == but) continue;
            Vec3 c = body.center(time);
            double away = c.distanceTo(from);
            if (away < 1.0E-6 || away >= sunAway) continue;
            double a = apart(from, c, sunAt), w = wide(from, c, body.halfSize());
            if (a < w + sunWide) found.add(String.format(Locale.ROOT, "%s (%.4f deg off the middle, %.4f wide)", body.id(), Math.toDegrees(a), Math.toDegrees(w)));
        }
        return found;
    }
    private static double apart(Vec3 from, Vec3 world, Vec3 sunAt) {
        Vec3 a = world.subtract(from).normalize(), b = sunAt.subtract(from).normalize();
        return Math.acos(Math.clamp(a.dot(b), -1, 1));
    }
    private static double wide(Vec3 from, Vec3 world, double radius) { return Math.asin(Math.min(1, radius / world.distanceTo(from))); }

    private static boolean looks(Minecraft game, String place) {
        if (view >= VIEWS.size()) return true;
        View v = VIEWS.get(view);
        int k = ++lookTicks;
        boolean sky = v.probe() == null;
        if (k == 1) {
            CosmosClientSmoke.server(p -> CosmosClientSmoke.look(p, v.eye().subtract(0, p.getEyeHeight(), 0), v.target().subtract(0, p.getEyeHeight(), 0)));
            if (sky) { fovBefore = game.options.fov().get(); game.options.fov().set(30); }
        }
        if (k == 20) CosmosClientSmoke.capture("eclipse-" + v.name() + ".png");
        if (k == 22) {
            probeAt = sky ? null : CosmosClientSmoke.screenPoint(v.probe());
            SEEN.put(v.name() + ":share", SpaceSunlight.sunShare());
            CosmosClientSmoke.server(p -> {
                double time = p.level().getGameTime();
                Vec3 eye = SpaceFrame.toTrue(p.getEyePosition(), time);
                double d = CelestialBodies.sunPosition(time).distanceTo(eye), reach = Math.pow(CelestialBodies.sunDistance() / d, 2);
                panels = Sunlight.at(p.serverLevel(), p.getEyePosition()).strength() / (Sunlight.ABOVE_AIR * reach);
            });
        }
        if (k == 34) {
            if (!sky) {
                BufferedImage image = shot(game, "eclipse-" + v.name() + ".png");
                double b = patch(image, probeAt);
                SEEN.put(v.name(), b);
                say("%s: the cube's face toward the Sun %.1f of 255", v.name(), b);
                if (b < 0) fail(v.name() + ": the shot was not taken or the face was off the screen");
            } else {
                game.options.fov().set(fovBefore);
            }
            view++;
            lookTicks = 0;
        }
        return view >= VIEWS.size();
    }

    private static void judge(Minecraft game, String place) {
        double shown = SEEN.getOrDefault(place + "-lit:share", SpaceSunlight.sunShare()), byPanels = panels, k = hides;
        double lit = SEEN.getOrDefault(place + "-lit", -1.0);
        say("%s: %.4f of the Sun shows in the light in space, %.4f by the panels' sum; the world before it may hide %.4f by its size; the cube's sunward face %.1f",
                place, shown, byPanels, k, lit);
        if (!(Math.abs(shown - byPanels) <= 0.01)) fail(place + ": the panels' light and the light in space must agree: " + byPanels + " against " + shown);
        switch (place) {
            case "open" -> { if (!(shown >= 0.99)) fail("In the open all of the Sun must show: " + shown); }
            case "earth-edge" -> { if (!(Math.abs(shown - 0.5) <= 0.06)) fail("With Earth's limb across the middle of the Sun half of it must show (a world wider than the Sun, as always): " + shown); }
            case "mercury" -> {
                if (!(shown >= 0.97 && shown >= 1 - k - 0.01)) fail("Mercury before the Sun must hide no more than its own share of the disc (" + k + "): " + shown + " of the Sun shows");
            }
            case "moon" -> {
                if (!(Math.abs(shown - (1 - k)) <= 0.03)) fail("The Moon before the Sun, narrower than it, must hide its own share of the disc (" + k + "): " + shown + " of the Sun shows");
                letMoonGo();
            }
            default -> {}
        }
        CosmosClientSmoke.require(true, "eclipse: " + place);
    }

    private static Direction nearest(Vec3 s) { return Direction.getNearest(s.x, s.y, s.z); }
    private static View face(String name, BlockPos corner, Direction face) {
        Vec3 c = Vec3.atLowerCornerOf(corner).add(1.5, 1.5, 1.5), n = Vec3.atLowerCornerOf(face.getNormal());
        Vec3 on = c.add(n.scale(1.5));
        Vec3 off = Math.abs(n.y) > 0.5 ? new Vec3(2.5, 0, 0.3) : new Vec3(0, 0.3, 0).add(n.cross(new Vec3(0, 1, 0)).normalize().scale(2.5));
        return new View(name, on.add(n.scale(4)).add(off), on, on);
    }

    private static boolean arrived(int from) {
        if (mark == 0 && ticks > from + 5 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) { mark = ticks; return false; }
        CosmosClientSmoke.require(mark > 0 || ticks < from + 900, "eclipse step " + step + ": the player never got to space");
        return mark > 0;
    }
    private static boolean finish(Minecraft game) {
        if (ticks == 1) {
            letMoonGo();
            CosmosClientSmoke.server(p -> p.server.getCommands().performPrefixedCommand(p.createCommandSourceStack().withPermission(2), "cosmos tp earth"));
        }
        if (ticks < 80) return false;
        System.out.println("COSMOS_SMOKE: eclipse: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
        CosmosClientSmoke.require(FAILURES.isEmpty(), "Eclipses: " + String.join("; ", FAILURES));
        return true;
    }
    private static void next(String what) {
        step++; ticks = 0; mark = 0;
        System.out.println("COSMOS_SMOKE: eclipse step " + step + ": " + what);
    }
    private static void say(String format, Object... values) { System.out.println("COSMOS_SMOKE: eclipse: " + String.format(Locale.ROOT, format, values)); }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: eclipse FAILURE: " + what);
    }
    private static BufferedImage shot(Minecraft game, String file) {
        Path path = game.gameDirectory.toPath().resolve("screenshots").resolve(file);
        if (!Files.exists(path)) return null;
        try { return ImageIO.read(path.toFile()); } catch (Exception partial) { return null; }
    }
    private static double patch(BufferedImage image, double[] at) {
        if (image == null || at == null) return -1;
        int cx = (int) at[0], cy = (int) at[1];
        if (cx < 4 || cy < 4 || cx >= image.getWidth() - 4 || cy >= image.getHeight() - 4) return -1;
        double sum = 0;
        for (int y = cy - 4; y <= cy + 4; y++)
            for (int x = cx - 4; x <= cx + 4; x++) {
                int rgb = image.getRGB(x, y);
                sum += (((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255)) / 3.0;
            }
        return sum / 81;
    }

    private EclipseSmoke() {}
}
