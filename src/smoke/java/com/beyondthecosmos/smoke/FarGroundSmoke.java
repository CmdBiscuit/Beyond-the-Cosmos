package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.FarGround;
import com.beyondthecosmos.client.space.IoPlumes;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.SpaceClock;
import com.beyondthecosmos.client.space.SpaceScene;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.world.JupiterMoonLandforms;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

final class FarGroundSmoke {
    private static final List<CelestialBody> WORLDS = List.of(CelestialBodies.IO, CelestialBodies.EUROPA, CelestialBodies.GANYMEDE, CelestialBodies.CALLISTO,
            CelestialBodies.RHEA, CelestialBodies.DIONE, CelestialBodies.IAPETUS, CelestialBodies.MOON, CelestialBodies.MERCURY);
    private static final int FIND = 0, DEEP = 1, UNDER = 2, NIGHT = 3, PELE = 4, NEXT = 5, HOME = 6;
    private static final double EYE = 1.62;
    private static final double[] ACROSS = {-0.10, -0.05, 0, 0.05, 0.10};
    private static final int SITES_A_TICK = 100, KEPT = 10;
    private static final double BAND = Math.toRadians(2.5), QUICK = Math.toRadians(1.0);
    private static final double LOADED_PAST = 40;
    private static final boolean LEFT_OFF = Boolean.getBoolean("beyondthecosmos.smoke.farground.off");

    record View(String name, Vec3 feet, Vec3 look, double[] near, double[] horizon, double score, String said) {}
    record Sky(Vec3 sun, @Nullable Vec3 planet, double radius, double lit) {
        boolean clear(double azimuth, double up, double margin) {
            Vec3 way = way(azimuth, up);
            if (Math.acos(Math.clamp(way.dot(sun), -1, 1)) < Math.toRadians(8) + margin) return false;
            return planet == null || Math.acos(Math.clamp(way.dot(planet), -1, 1)) >= 1.8 * radius + Math.toRadians(1.5) + margin;
        }
        boolean clearOfSun(double azimuth, double up, double margin) {
            return Math.acos(Math.clamp(way(azimuth, up).dot(sun), -1, 1)) >= Math.toRadians(8) + margin;
        }
    }
    private record Candidate(Vec3 site, double score) {}

    private static int step = -1, ticks, at;
    private static final List<String> FAILURES = new ArrayList<>();
    private static View deep, under, night, pele, taken;
    private static boolean nightDone;
    private static int underChecked, deepChecked;
    private static final Set<String> DEEP_ON = new LinkedHashSet<>();
    private static List<Vec3> sites = List.of();
    private static int scan, detail, edge;
    private static double findTime;
    private static final List<Candidate> DAY = new ArrayList<>(), DARK = new ArrayList<>(), BELOW = new ArrayList<>();
    private static int phase, readyFor, shotAt, askedAt = -1;
    private static long hiddenAt;
    private static BufferedImage off, on;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (step < 0) {
            if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next(FIND);
            CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            return false;
        }
        CelestialBody world = WORLDS.get(at);
        switch (step) {
            case FIND -> { if (find(game, world)) next(after(FIND)); }
            case DEEP -> { if (shoot(game, world, deep)) { checkDeep(game, world, taken, false); next(after(DEEP)); } }
            case UNDER -> { if (shoot(game, world, under)) { checkUnder(game, world, taken); next(after(UNDER)); } }
            case NIGHT -> { if (shoot(game, world, night)) { checkDeep(game, world, taken, true); nightDone = true; next(after(NIGHT)); } }
            case PELE -> { if (shoot(game, world, pele)) { checkPele(game, world, taken); next(after(PELE)); } }
            case NEXT -> {
                IoPlumes.shown = true;
                if (++at < WORLDS.size()) next(FIND);
                else { at = WORLDS.size() - 1; next(HOME); }
            }
            case HOME -> {
                if (ticks == 1) {
                    FarGround.enabled = true;
                    IoPlumes.shown = true;
                    CosmosClientSmoke.server(player -> {
                        player.getAbilities().flying = true;
                        player.onUpdateAbilities();
                        player.teleportTo(player.server.overworld(), 4200.5, 300, -1300.5, 0, 0);
                    });
                }
                if (ticks > 20 && CosmosClientSmoke.ready(Level.OVERWORLD)) {
                    say(deepChecked + " views across a hollow (" + String.join(", ", DEEP_ON) + "), " + underChecked + " planets under the horizon and "
                            + (nightDone ? "a" : "no") + " view by night checked; " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
                    if (deepChecked < 6) fail("a view across a hollow must be found and pass on six worlds at least: " + deepChecked);
                    if (!DEEP_ON.contains(CelestialBodies.IO.id())) fail("a view across a hollow must be found and pass on Io (where the band was found)");
                    if (underChecked < 2) fail("a planet under the horizon must be seen hidden on two moons at least: " + underChecked);
                    if (!nightDone) fail("a view by night must be looked at on one world at least");
                    CosmosClientSmoke.require(FAILURES.isEmpty(), "The far ground: " + String.join("; ", FAILURES));
                    step = -1; ticks = 0; at = 0;
                    return true;
                }
                CosmosClientSmoke.require(ticks < 900, "The player never came back to Earth");
            }
            default -> throw new AssertionError("COSMOS_SMOKE: far ground: no step " + step);
        }
        return false;
    }

    private static int after(int done) {
        if (done < DEEP && deep != null) return DEEP;
        if (done < UNDER && under != null) return UNDER;
        if (done < NIGHT && night != null && !nightDone) return NIGHT;
        if (done < PELE && pele != null) return PELE;
        return NEXT;
    }

    private static boolean find(Minecraft game, CelestialBody world) {
        if (ticks == 1) {
            sites = sites(world);
            scan = 0;
            detail = 0;
            DAY.clear(); DARK.clear(); BELOW.clear();
            deep = under = night = pele = null;
            findTime = SpaceClock.drawn(game.level, 0);
            edge = game.options.getEffectiveRenderDistance() * 16;
            return false;
        }
        if (scan < sites.size()) {
            for (int n = 0; n < SITES_A_TICK && scan < sites.size(); n++) glance(world, sites.get(scan++));
            return false;
        }
        int all = DAY.size() + DARK.size() + BELOW.size();
        if (detail < all) {
            int k = detail++;
            if (k < DAY.size()) deep = better(deep, closely(world, DAY.get(k).site(), false));
            else if ((k -= DAY.size()) < DARK.size()) night = better(night, closely(world, DARK.get(k).site(), true));
            else under = better(under, closelyUnder(world, BELOW.get(k - DARK.size()).site()));
            return false;
        }
        if (world == CelestialBodies.IO) pele = pele(world);
        say(world.id() + ": " + sites.size() + " places looked at (" + DAY.size() + " by day, " + DARK.size() + " by night, " + BELOW.size()
                + " with the planet low kept to look at closely)");
        say(world.id() + " across a hollow by day: " + (deep == null ? "no place found" : deep.said()));
        if (CelestialBodies.parent(world) != null) say(world.id() + " with " + CelestialBodies.parent(world).id() + " under the horizon: " + (under == null ? "no place found" : under.said()));
        if (!nightDone) say(world.id() + " across a hollow by night: " + (night == null ? "no place found" : night.said()));
        if (pele != null) say(world.id() + ": " + pele.said());
        return true;
    }

    private static List<Vec3> sites(CelestialBody world) {
        List<Vec3> found = new ArrayList<>();
        for (double lat = -52; lat <= 52; lat += 4) for (double lon = -180; lon < 180; lon += 4) found.add(IcyMoonsGameTests.surfaceAt(world, lat, lon));
        if (world == CelestialBodies.IO) {
            for (int k = 0; k < JupiterMoonLandforms.IO_NAMES.length; k++) {
                double[] v = JupiterMoonLandforms.volcano(k);
                for (int b = 0; b < 6; b++) {
                    double bearing = b * Math.PI / 3, out = 1.12 * v[2];
                    found.add(IcyMoonsGameTests.surfaceAt(world, v[0] + out * Math.cos(bearing), v[1] + out * Math.sin(bearing) / Math.max(0.2, Math.cos(Math.toRadians(v[0])))));
                }
            }
        }
        found.removeIf(site -> Math.abs(site.z) > 3 * world.halfSize() * world.surfaceScale());
        return found;
    }

    private static void glance(CelestialBody world, Vec3 site) {
        double sun = sunUp(world, site.x, site.z, findTime);
        boolean day = sun >= Math.sin(Math.toRadians(20)), dark = !nightDone && sun <= Math.sin(Math.toRadians(-10));
        Vec3 eye = new Vec3(site.x, FarGround.top(world, site.x, site.z) + EYE, site.z);
        if (day || dark) {
            double best = 0;
            for (int k = 0; k < 8; k++) {
                double[] band = quickBand(world, eye, k * Math.PI / 4);
                best = Math.max(best, band[1] - band[0]);
            }
            if (best >= QUICK) keep(day ? DAY : DARK, new Candidate(site, best));
        }
        if (CelestialBodies.parent(world) != null) {
            Sky sky = sky(world, eye, findTime);
            double up = Math.asin(Math.clamp(sky.planet().y, -1, 1));
            if (up < Math.toRadians(-25) || up > Math.toRadians(4)) return;
            double[] band = quickBand(world, eye, Math.atan2(sky.planet().z, sky.planet().x));
            double low = Math.max(up - sky.radius(), band[0] + Math.toRadians(0.5)), high = Math.min(up + sky.radius(), band[1] - Math.toRadians(0.8));
            if (high - low < Math.toRadians(0.8)) return;
            double lit = litInBand(world, eye, findTime, sky, low, high, 3);
            if (lit >= 0.35) keep(BELOW, new Candidate(site, (high - low) * lit));
        }
    }
    private static void keep(List<Candidate> kept, Candidate candidate) {
        int k = 0;
        while (k < kept.size() && kept.get(k).score() >= candidate.score()) k++;
        if (k >= KEPT) return;
        kept.add(k, candidate);
        if (kept.size() > KEPT) kept.removeLast();
    }

    @Nullable
    private static View closely(CelestialBody world, Vec3 site, boolean dark) {
        Vec3 feet = highest(world, site.x, site.z), eye = feet.add(0, EYE, 0);
        Sky sky = sky(world, eye, findTime);
        View best = null;
        double bestBand = BAND;
        for (int k = 0; k < 24; k++) {
            double azimuth = k * Math.PI / 12;
            double[] middle = profile(world, eye, azimuth);
            double band = middle[1] - middle[0];
            if (band <= bestBand || !sky.clear(azimuth, (middle[0] + middle[1]) / 2, Math.toRadians(12))) continue;
            bestBand = band;
            best = view(world, feet, azimuth, Double.NaN, band, dark ? "night" : "deep", "");
        }
        return best;
    }

    @Nullable
    private static View closelyUnder(CelestialBody world, Vec3 site) {
        Vec3 feet = highest(world, site.x, site.z), eye = feet.add(0, EYE, 0);
        Sky sky = sky(world, eye, findTime);
        double up = Math.asin(Math.clamp(sky.planet().y, -1, 1)), azimuth = Math.atan2(sky.planet().z, sky.planet().x), r = sky.radius();
        if (up < Math.toRadians(-25) || up > Math.toRadians(4) || !sky.clearOfSun(azimuth, up, r)) return null;
        double[] middle = profile(world, eye, azimuth);
        double low = Math.max(up - r, middle[0] + Math.toRadians(0.5)), high = Math.min(up + r, middle[1] - Math.toRadians(0.8));
        if (high - low < Math.toRadians(0.8)) return null;
        double lit = litInBand(world, eye, findTime, sky, low, high, 6);
        if (lit < 0.35) return null;
        return view(world, feet, azimuth, up, (high - low) * lit, "under", String.format(Locale.ROOT,
                "; %s's middle %.1f degrees up, %.1f degrees in radius, %.0f%% of its face lit, %.0f%% of its disc in the band lit",
                CelestialBodies.parent(world).id(), Math.toDegrees(up), Math.toDegrees(r), 100 * sky.lit(), 100 * lit));
    }
    @Nullable
    private static View better(@Nullable View a, @Nullable View b) { return a == null ? b : b == null || a.score() >= b.score() ? a : b; }

    private static View pele(CelestialBody world) {
        double[] v = JupiterMoonLandforms.volcano(0);
        Vec3 middle = IcyMoonsGameTests.surfaceAt(world, v[0], v[1]);
        double radius = v[2] * JupiterMoonLandforms.blocksPerDegree(JupiterMoonLandforms.IO);
        View best = null;
        for (int k = 0; k < 8; k++) {
            double bearing = k * Math.PI / 4;
            Vec3 crest = null;
            for (double out = 0.9 * radius; out <= 1.4 * radius; out += 4) {
                double x = middle.x + Math.cos(bearing) * out, z = middle.z + Math.sin(bearing) * out, h = FarGround.top(world, x, z);
                if (crest == null || h > crest.y) crest = new Vec3(Math.floor(x) + 0.5, h, Math.floor(z) + 0.5);
            }
            double azimuth = bearing + Math.PI;
            double[] across = profile(world, crest.add(0, EYE, 0), azimuth);
            View view = view(world, crest, azimuth, Double.NaN, across[1] - across[0], "pele", ", across Pele's caldera, with Io's plumes");
            best = better(best, view);
        }
        return best;
    }

    private static View view(CelestialBody world, Vec3 feet, double azimuth, double up, double score, String name, String more) {
        Vec3 eye = feet.add(0, EYE, 0);
        double[] near = new double[ACROSS.length], horizon = new double[ACROSS.length];
        for (int k = 0; k < ACROSS.length; k++) {
            double[] p = profile(world, eye, azimuth + ACROSS[k]);
            near[k] = p[0];
            horizon[k] = p[1];
        }
        double pitch = Double.isNaN(up) ? (near[2] + horizon[2]) / 2 : up;
        String said = String.format(Locale.ROOT, "%s from %.0f, %.0f, %.0f, looking %.0f degrees round and %.1f up: the loaded ground's top %.1f degrees up, the horizon %.1f%s",
                name, feet.x, feet.y, feet.z, Math.toDegrees(azimuth), Math.toDegrees(pitch), Math.toDegrees(near[2]), Math.toDegrees(horizon[2]), more);
        return new View(name, feet, way(azimuth, pitch), near, horizon, score, said);
    }

    private static double[] quickBand(CelestialBody world, Vec3 eye, double azimuth) {
        double ux = Math.cos(azimuth), uz = Math.sin(azimuth), near = -Math.PI / 2, far = -Math.PI / 2, last = eye.y, reach = FarGround.reach(world);
        for (double d : new double[] {2, 5, edge * 0.5, edge * 0.75, edge, edge + LOADED_PAST}) near = Math.max(near, Math.atan2(FarGround.top(world, eye.x + ux * d, eye.z + uz * d) - eye.y, d));
        for (double f : new double[] {1.3, 1.6, 2, 3, 5, 8, 13}) {
            double d = edge * f;
            if (d > reach) break;
            last = FarGround.top(world, eye.x + ux * d, eye.z + uz * d);
            far = Math.max(far, Math.atan2(last - FarGround.drop(world, d) - eye.y, d));
        }
        if (!PlanetShape.round()) far = Math.max(far, Math.atan2(last - eye.y, 1.0E6));
        return new double[] {near, far};
    }

    private static double[] profile(CelestialBody world, Vec3 eye, double azimuth) {
        double ux = Math.cos(azimuth), uz = Math.sin(azimuth), near = -Math.PI / 2, far = -Math.PI / 2, last = eye.y;
        for (double d = 1; d <= edge + LOADED_PAST; d += d < 12 ? 1 : 3) near = Math.max(near, Math.atan2(FarGround.top(world, eye.x + ux * d, eye.z + uz * d) - eye.y, d));
        for (double d = edge + LOADED_PAST, reach = FarGround.reach(world); d <= reach; d += Math.max(8, d / 30)) {
            last = FarGround.top(world, eye.x + ux * d, eye.z + uz * d);
            far = Math.max(far, Math.atan2(last - FarGround.drop(world, d) - eye.y, d));
        }
        if (!PlanetShape.round()) far = Math.max(far, Math.atan2(last - eye.y, 1.0E6));
        return new double[] {near, far};
    }

    private static Vec3 highest(CelestialBody world, double x, double z) {
        double bestX = Math.floor(x) + 0.5, bestZ = Math.floor(z) + 0.5, top = -1.0E9;
        for (int dx = -8; dx <= 8; dx++) for (int dz = -8; dz <= 8; dz++) {
            double h = FarGround.top(world, Math.floor(x) + dx, Math.floor(z) + dz);
            if (h > top) { top = h; bestX = Math.floor(x) + dx + 0.5; bestZ = Math.floor(z) + dz + 0.5; }
        }
        return new Vec3(bestX, top, bestZ);
    }

    private static double sunUp(CelestialBody world, double x, double z, double time) {
        Vec3 eye = world.spacePosition(new Vec3(x, FarGround.top(world, x, z) + EYE, z), time);
        Vec3 sun = SpaceScene.sunFor(world, new Vec3(x, 0, z), time);
        return world.frameAt(x, z, time).up().dot(sun.subtract(eye).normalize());
    }

    private static Sky sky(CelestialBody world, Vec3 eye, double time) {
        var frame = world.frameAt(eye.x, eye.z, time);
        Vec3 inSpace = world.spacePosition(eye, time);
        Vec3 sun = frame.toSurface(SpaceScene.sunFor(world, eye, time).subtract(inSpace).normalize());
        CelestialBody planet = CelestialBodies.parent(world);
        if (planet == null) return new Sky(sun, null, 0, 0);
        Vec3 toPlanet = planet.center(time).subtract(inSpace);
        double lit = (1 - CelestialBodies.sunPosition(time).subtract(planet.center(time)).normalize().dot(toPlanet.normalize())) / 2;
        return new Sky(sun, frame.toSurface(toPlanet.normalize()), Math.asin(Math.min(1, planet.halfSize() / toPlanet.length())), lit);
    }

    private static double litInBand(CelestialBody world, Vec3 eye, double time, Sky sky, double low, double high, int n) {
        CelestialBody planet = CelestialBodies.parent(world);
        var frame = world.frameAt(eye.x, eye.z, time);
        Vec3 from = world.spacePosition(eye, time), centre = planet.center(time), sun = CelestialBodies.sunPosition(time);
        double radius = planet.halfSize(), r = sky.radius();
        Vec3 v = sky.planet(), w = new Vec3(0, 1, 0).subtract(v.scale(v.y)).normalize(), u = w.cross(v);
        Vec3 oc = from.subtract(centre);
        int lit = 0, all = 0;
        for (int i = -n; i <= n; i++) for (int j = -n; j <= n; j++) {
            double a = (double) i / n * r, b = (double) j / n * r;
            if (a * a + b * b > r * r) continue;
            Vec3 local = v.add(u.scale(a)).add(w.scale(b)).normalize();
            double up = Math.asin(Math.clamp(local.y, -1, 1));
            if (up < low || up > high) continue;
            Vec3 way = frame.toSpace(local).normalize();
            double half = way.dot(oc), meet = half * half - (oc.lengthSqr() - radius * radius);
            if (meet < 0) continue;
            Vec3 hit = from.add(way.scale(-half - Math.sqrt(meet)));
            all++;
            if (hit.subtract(centre).normalize().dot(sun.subtract(hit).normalize()) > 0.05) lit++;
        }
        return all == 0 ? 0 : (double) lit / all;
    }
    private static Vec3 way(double azimuth, double up) {
        return new Vec3(Math.cos(azimuth) * Math.cos(up), Math.sin(up), Math.sin(azimuth) * Math.cos(up));
    }

    private static boolean shoot(Minecraft game, CelestialBody world, View view) {
        if (ticks == 1) {
            phase = 0; readyFor = 0; shotAt = 0; askedAt = -1; off = null; on = null; taken = null;
            FarGround.enabled = true;
            IoPlumes.shown = "pele".equals(view.name());
            CosmosClientSmoke.server(player -> {
                ServerLevel level = player.server.getLevel(world.surfaceDimension());
                level.getChunk((int) Math.floor(view.feet().x) >> 4, (int) Math.floor(view.feet().z) >> 4);
                Vec3 feet = new Vec3(view.feet().x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(view.feet().x), (int) Math.floor(view.feet().z)), view.feet().z);
                player.teleportTo(level, feet.x, feet.y, feet.z, 0, 0);
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                CosmosClientSmoke.look(player, feet, feet.add(view.look().scale(100)));
            });
            return false;
        }
        String file = "fg-" + world.id() + "-" + view.name();
        switch (phase) {
            case 0 -> {
                Vec3 at = game.player == null ? Vec3.ZERO : game.player.position();
                boolean there = CosmosClientSmoke.ready(world.surfaceDimension()) && Math.hypot(at.x - view.feet().x, at.z - view.feet().z) < 3
                        && Math.abs(at.y - view.feet().y) < 12 && chunksRound(game, game.options.getEffectiveRenderDistance() - 1)
                        && game.levelRenderer.hasRenderedAllSections() && FarGround.settled(game.player.getEyePosition());
                readyFor = there ? readyFor + 1 : 0;
                if (readyFor > 40 && ticks > 120) {
                    double azimuth = Math.atan2(view.look().z, view.look().x);
                    boolean planet = "under".equals(view.name());
                    taken = view(world, at, azimuth, planet ? Math.asin(Math.clamp(view.look().y, -1, 1)) : Double.NaN, view.score(), view.name(), "");
                    say(file + String.format(Locale.ROOT, ": the feet at Y %.0f (by the geography %.0f); ", at.y, view.feet().y) + FarGround.colours());
                    FarGround.enabled = false;
                    hide(game);
                    phase = 1;
                    shotAt = ticks;
                }
                CosmosClientSmoke.require(ticks < 3600, "The view " + file + " never got ready: in " + game.level.dimension().location() + " at " + at
                        + ", wanted at " + view.feet() + "; chunks round " + chunksRound(game, game.options.getEffectiveRenderDistance() - 1)
                        + ", rings made " + FarGround.ringsReady() + " of " + FarGround.rings());
            }
            case 1 -> {
                askWhenDrawn(file + "-off.png");
                if (askedAt >= 0 && ticks > askedAt + 30 && !CosmosClientSmoke.capturing()) {
                    off = JupiterSmoke.shot(game, file + "-off.png");
                    if (off != null) {
                        FarGround.enabled = !LEFT_OFF;
                        hide(game);
                        phase = 2;
                        shotAt = ticks;
                    }
                }
                CosmosClientSmoke.require(ticks < shotAt + 400, "The shot " + file + "-off.png was never read");
            }
            case 2 -> {
                askWhenDrawn(file + "-on.png");
                if (askedAt >= 0 && ticks > askedAt + 30 && !CosmosClientSmoke.capturing()) {
                    on = JupiterSmoke.shot(game, file + "-on.png");
                    if (on != null) {
                        FarGround.enabled = true;
                        return true;
                    }
                }
                CosmosClientSmoke.require(ticks < shotAt + 400, "The shot " + file + "-on.png was never read");
            }
            default -> throw new AssertionError("COSMOS_SMOKE: far ground: no phase " + phase);
        }
        return false;
    }

    private static void hide(Minecraft game) {
        game.options.hideGui = true;
        hiddenAt = CosmosClientSmoke.framesDrawn();
        askedAt = -1;
    }
    private static void askWhenDrawn(String file) {
        if (askedAt < 0 && ticks >= shotAt + 4 && CosmosClientSmoke.framesDrawn() > hiddenAt + 2) {
            CosmosClientSmoke.captureWithGui(file);
            askedAt = ticks;
        }
    }

    private static void checkDeep(Minecraft game, CelestialBody world, View view, boolean dark) {
        boolean pack = CosmosClientSmoke.shaderPackRun();
        double[] band = band(game, world, view);
        String where = "fg-" + world.id() + "-" + view.name();
        if (band == null) { fail(where + ": too little of the band or of the loaded ground on the screen to judge"); return; }
        double bandOff = band[0], bandOn = band[1], darkest = band[2], change = band[3], loaded = band[4];
        say(String.format(Locale.ROOT, "%s: the band past the loaded chunks %.1f of 255 with the far ground off, %.1f with it on (its darkest spot %.1f; changed by %.1f); the loaded ground below it %.1f (%.0f and %.0f spots; its foot taken up to %.2f degrees over the line worked out, its top down by up to %.2f)",
                where, bandOff, bandOn, darkest, change, loaded, band[5], band[6], band[7], band[8]));
        int before = FAILURES.size();
        if (bandOff > (pack ? Math.max(12, 0.5 * loaded) : 12))
            fail(where + ": with the far ground off the band must be space's black (else the view is not past the loaded chunks): " + bandOff + (pack ? " against " + loaded : ""));
        if (dark) {
            if (bandOn > Math.max(14, 2.5 * loaded + 4)) fail(where + ": by night the far ground must be as dark as the loaded ground: " + bandOn + " against " + loaded);
            return;
        }
        double share = pack ? 0.15 : 0.3;
        if (bandOn < Math.max(10, share * loaded)) fail(where + ": the band past the loaded chunks must be ground, lit as the loaded ground is: " + bandOn + " against " + loaded);
        if (!pack && bandOn > 3 * loaded + 10) fail(where + ": the far ground must not be brighter than the loaded ground by far: " + bandOn + " against " + loaded);
        if (darkest < 3) fail(where + ": no part of the band may be black: its darkest spot " + darkest);
        if (change < 8) fail(where + ": the far ground must change the band: by " + change);
        if (FAILURES.size() == before) {
            deepChecked++;
            DEEP_ON.add(world.id());
        }
    }

    private static void checkPele(Minecraft game, CelestialBody world, View view) {
        double[] band = band(game, world, view);
        String where = "fg-" + world.id() + "-pele";
        if (band == null) { say(where + ": too little of the band on the screen to measure"); return; }
        say(String.format(Locale.ROOT, "%s (Io's plumes over it): the band past the loaded chunks %.1f of 255 with the far ground off, %.1f with it on (changed by %.1f); the loaded ground below it %.1f",
                where, band[0], band[1], band[3], band[4]));
        if (band[3] < 5) fail(where + ": the far ground must change the band across Pele's caldera: by " + band[3]);
    }

    @Nullable
    private static double[] band(Minecraft game, CelestialBody world, View view) {
        Sky sky = sky(world, view.feet().add(0, EYE, 0), SpaceClock.drawn(game.level, 0));
        double azimuth = Math.atan2(view.look().z, view.look().x);
        double margin = Math.toRadians(0.5), sumOff = 0, sumOn = 0, change = 0, darkest = 255, near = 0, stepped = 0, trimmed = 0;
        int count = 0, nearCount = 0;
        for (int k = 0; k < ACROSS.length; k++)
            for (double up = view.near()[k] - Math.toRadians(6); up <= view.near()[k] - Math.toRadians(2); up += Math.toRadians(0.5)) {
                double[] spot = onScreen(game, azimuth + ACROSS[k], up);
                if (spot == null || outside(on, spot)) continue;
                near += JupiterSmoke.mean(on, spot, 1.5);
                nearCount++;
            }
        if (nearCount < 4) return null;
        double ground = near / nearCount, groundAt = CosmosClientSmoke.shaderPackRun() ? Math.max(24, 0.5 * ground) : 24;
        for (int k = 0; k < ACROSS.length; k++) {
            double from = view.near()[k] + margin;
            while (from < view.near()[k] + Math.toRadians(3.5)) {
                double[] spot = onScreen(game, azimuth + ACROSS[k], from);
                if (spot == null || outside(off, spot) || JupiterSmoke.mean(off, spot, 1.5) <= groundAt) break;
                from += Math.toRadians(0.25);
            }
            stepped = Math.max(stepped, from - view.near()[k] - margin);
            double to = view.horizon()[k] - margin;
            while (to > view.horizon()[k] - Math.toRadians(3.5)) {
                double[] spot = onScreen(game, azimuth + ACROSS[k], to);
                if (spot == null || outside(on, spot) || JupiterSmoke.mean(on, spot, 1.5) > 3) break;
                to -= Math.toRadians(0.25);
            }
            trimmed = Math.max(trimmed, view.horizon()[k] - margin - to);
            for (double up = from; up <= to; up += Math.toRadians(0.25)) {
                double[] spot = onScreen(game, azimuth + ACROSS[k], up);
                if (spot == null || outside(on, spot) || !sky.clear(azimuth + ACROSS[k], up, 0)) continue;
                double a = JupiterSmoke.mean(off, spot, 1.5), b = JupiterSmoke.mean(on, spot, 1.5);
                sumOff += a; sumOn += b; change += Math.abs(b - a); darkest = Math.min(darkest, b);
                count++;
            }
        }
        if (count < 10) return null;
        return new double[] {sumOff / count, sumOn / count, darkest, change / count, ground, count, nearCount, Math.toDegrees(stepped), Math.toDegrees(trimmed)};
    }

    private static void checkUnder(Minecraft game, CelestialBody world, View view) {
        Vec3 eye = view.feet().add(0, EYE, 0);
        Sky sky = sky(world, eye, SpaceClock.drawn(game.level, 0));
        double azimuth = Math.atan2(sky.planet().z, sky.planet().x), middle = Math.asin(Math.clamp(sky.planet().y, -1, 1)), r = sky.radius();
        double side = CelestialBodies.parent(world) == CelestialBodies.SATURN ? 2.6 : 1.6;
        Map<Long, double[]> bands = new HashMap<>();
        List<double[]> disc = new ArrayList<>();
        double besideOff = 0, besideOn = 0;
        int besideCount = 0;
        for (double up = middle - 0.85 * r; up <= middle + 0.85 * r; up += Math.toRadians(0.2)) {
            double half = Math.sqrt(Math.max(0, 0.85 * 0.85 * r * r - (up - middle) * (up - middle)));
            for (double across = -half; across <= half; across += Math.toRadians(0.3)) {
                double round = azimuth + across / Math.max(0.2, Math.cos(up));
                if (!inBand(world, eye, bands, round, up)) continue;
                double[] spot = onScreen(game, round, up);
                if (spot == null || outside(on, spot)) continue;
                disc.add(new double[] {JupiterSmoke.mean(off, spot, 1.5), JupiterSmoke.mean(on, spot, 1.5), apart(off, on, spot, 1.5)});
            }
            for (double beside : new double[] {-side * r, side * r}) {
                double round = azimuth + beside / Math.max(0.2, Math.cos(up));
                if (!inBand(world, eye, bands, round, up)) continue;
                double[] spot = onScreen(game, round, up);
                if (spot == null || outside(on, spot)) continue;
                besideOff += JupiterSmoke.mean(off, spot, 2.5);
                besideOn += JupiterSmoke.mean(on, spot, 2.5);
                besideCount++;
            }
        }
        String where = "fg-" + world.id() + "-under";
        if (besideCount < 2) { fail(where + ": too little of the band beside the planet on the screen to judge (" + besideCount + " spots)"); return; }
        besideOff /= besideCount;
        besideOn /= besideCount;
        double shown = Math.max(20, besideOff + 15), inOff = 0, inOn = 0, change = 0;
        int count = 0;
        for (double[] spot : disc) {
            if (spot[0] < shown) continue;
            inOff += spot[0]; inOn += spot[1]; change += spot[2];
            count++;
        }
        say(String.format(Locale.ROOT, "%s: of %d spots of %s's disc in the band, %d showed it with the far ground off (%.1f of 255 there, beside it %.1f); with it on %.1f there, beside it %.1f, changed by %.1f",
                where, disc.size(), CelestialBodies.parent(world).id(), count, count == 0 ? 0 : inOff / count, besideOff, count == 0 ? 0 : inOn / count, besideOn, count == 0 ? 0 : change / count));
        if (count < 6) { say(where + ": with the far ground off too little of the planet showed in the band to test its hiding (" + count + " spots): not counted"); return; }
        int before = FAILURES.size();
        inOn /= count;
        change /= count;
        if (Math.abs(inOn - besideOn) > Math.max(14, 0.45 * besideOn)) fail(where + ": with the far ground on, under the horizon must be ground like that beside it, not the planet: " + inOn + " beside " + besideOn);
        if (change < 10) fail(where + ": the far ground must hide the planet under the horizon: its colour changed by " + change);
        if (FAILURES.size() == before) underChecked++;
    }
    private static double apart(BufferedImage one, BufferedImage other, double[] at, double radius) {
        double[] a = colour(one, at, radius), b = colour(other, at, radius);
        return (Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]) + Math.abs(a[2] - b[2])) / 3;
    }
    private static double[] colour(BufferedImage image, double[] at, double radius) {
        double red = 0, green = 0, blue = 0;
        int count = 0;
        for (int y = (int) (at[1] - radius); y <= at[1] + radius; y++) for (int x = (int) (at[0] - radius); x <= at[0] + radius; x++) {
            if (x < 0 || y < 0 || x >= image.getWidth() || y >= image.getHeight() || Math.hypot(x - at[0], y - at[1]) > radius) continue;
            int rgb = image.getRGB(x, y);
            red += rgb >> 16 & 255; green += rgb >> 8 & 255; blue += rgb & 255;
            count++;
        }
        return count == 0 ? new double[3] : new double[] {red / count, green / count, blue / count};
    }
    private static boolean chunksRound(Minecraft game, int radius) {
        int cx = game.player.getBlockX() >> 4, cz = game.player.getBlockZ() >> 4;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++)
            if (dx * dx + dz * dz <= radius * radius && !game.level.getChunkSource().hasChunk(cx + dx, cz + dz)) return false;
        return true;
    }
    private static boolean inBand(CelestialBody world, Vec3 eye, Map<Long, double[]> bands, double azimuth, double up) {
        long key = Math.round(Math.toDegrees(azimuth) * 4);
        double[] band = bands.computeIfAbsent(key, k -> profile(world, eye, Math.toRadians(k / 4.0)));
        return up >= band[0] + Math.toRadians(0.5) && up <= band[1] - Math.toRadians(0.8);
    }

    private static double[] onScreen(Minecraft game, double azimuth, double up) {
        Vec3 way = way(azimuth, up);
        var camera = game.gameRenderer.getMainCamera();
        var view = new Vector3f((float) way.x, (float) way.y, (float) way.z).rotate(new Quaternionf(camera.rotation()).conjugate());
        var clip = game.gameRenderer.getProjectionMatrix(HyperdriveSmoke.shownFov()).transform(new Vector4f(view, 1));
        if (clip.w <= 1.0E-4) return null;
        var target = game.getMainRenderTarget();
        return new double[] {(clip.x / clip.w + 1) / 2 * target.width, (1 - clip.y / clip.w) / 2 * target.height};
    }
    private static boolean outside(BufferedImage image, double[] spot) {
        return spot[0] < 3 || spot[1] < 3 || spot[0] > image.getWidth() - 4 || spot[1] > image.getHeight() - 4;
    }

    private static void next(int to) {
        step = to;
        ticks = 0;
        System.out.println("COSMOS_SMOKE: far ground: step " + to + " on " + WORLDS.get(at).id());
    }
    private static void say(String line) { System.out.println("COSMOS_SMOKE: far ground: " + line); }
    private static void fail(String message) {
        FAILURES.add(message);
        System.out.println("COSMOS_SMOKE: far ground FAILURE: " + message);
    }

    private FarGroundSmoke() {}
}
