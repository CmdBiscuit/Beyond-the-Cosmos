package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceTime;
import com.beyondthecosmos.world.IcyMoonGeography;
import com.beyondthecosmos.world.IcyMoonLandforms;
import com.beyondthecosmos.world.IcyMoonLandforms.Line;
import com.beyondthecosmos.world.IcyMoonLandforms.Moon;
import com.beyondthecosmos.world.IcyMoonLandforms.Region;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

final class IcySightsSmoke {
    private enum Kind { CLIFF, CLIFF_TOP, CLIFF_AIR, RIM, RIM_AIR, RIDGE_FAR, RIDGE_ALONG, PEAK, TONES, TONES_AIR, SATURN }
    private record Sight(CelestialBody moon, String name, Kind kind) {}
    private record Spot(double lat, double lon, double lat2, double lon2, double size) {}
    private record Pose(Vec3 eye, Vec3 target, String said) {}

    private static final List<Sight> SIGHTS = List.of(
            new Sight(CelestialBodies.DIONE, "cliffs", Kind.CLIFF),
            new Sight(CelestialBodies.DIONE, "cliffs-top", Kind.CLIFF_TOP),
            new Sight(CelestialBodies.DIONE, "cliffs-air", Kind.CLIFF_AIR),
            new Sight(CelestialBodies.DIONE, "saturn", Kind.SATURN),
            new Sight(CelestialBodies.RHEA, "inktomi-rim", Kind.RIM),
            new Sight(CelestialBodies.RHEA, "inktomi-air", Kind.RIM_AIR),
            new Sight(CelestialBodies.RHEA, "cliffs", Kind.CLIFF),
            new Sight(CelestialBodies.RHEA, "saturn", Kind.SATURN),
            new Sight(CelestialBodies.IAPETUS, "ridge", Kind.RIDGE_FAR),
            new Sight(CelestialBodies.IAPETUS, "ridge-crest", Kind.RIDGE_ALONG),
            new Sight(CelestialBodies.IAPETUS, "peak", Kind.PEAK),
            new Sight(CelestialBodies.IAPETUS, "tones", Kind.TONES),
            new Sight(CelestialBodies.IAPETUS, "tones-air", Kind.TONES_AIR),
            new Sight(CelestialBodies.IAPETUS, "saturn", Kind.SATURN));
    private static final int VIEW = 16;

    private static int at = -1, ticks, shotAt, meshedFor, taken;
    private static volatile Pose pose;
    private static volatile Vec3 feet;
    private static volatile boolean posed;
    private static final List<String> LEFT_OUT = new ArrayList<>();

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (at < 0) {
            if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) {
                game.options.renderDistance().set(VIEW);
                game.options.broadcastOptions();
                game.smartCull = false;
                at = 0; ticks = 0;
            }
            CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            return false;
        }
        if (at >= SIGHTS.size()) return home(game);
        Sight sight = SIGHTS.get(at);
        String file = "sight-" + sight.moon().id() + "-" + sight.name() + ".png";
        if (ticks == 1) {
            pose = null; feet = null; posed = false; shotAt = 0; meshedFor = 0;
            CosmosClientSmoke.server(player -> {
                double time = player.server.overworld().getGameTime(), on = best(sight, time);
                if (on > 0) {
                    SpaceTime.set(player.server, SpaceTime.saved(player.server) + on);
                    say(String.format(Locale.ROOT, "sight-%s-%s: the space clock moved on %.0f ticks (now %.0f ahead of the game's)", sight.moon().id(), sight.name(), on,
                            SpaceTime.saved(player.server)));
                }
                Pose found = pose(sight, time);
                if (found != null) feet = put(player, sight.moon(), found);
                pose = found;
                posed = true;
            });
            return false;
        }
        if (!posed) {
            CosmosClientSmoke.require(ticks < 2400, "The view for " + file + " was never worked out");
            return false;
        }
        if (pose == null) {
            LEFT_OUT.add(file);
            next();
            return false;
        }
        if (shotAt == 0) {
            boolean there = CosmosClientSmoke.ready(sight.moon().surfaceDimension()) && game.player.position().distanceTo(feet) < 3 && chunksRound(game, 6)
                    && game.levelRenderer.hasRenderedAllSections();
            meshedFor = there ? meshedFor + 1 : 0;
            boolean all = there && chunksRound(game, VIEW - 3);
            if (ticks > 60 && (meshedFor > 30 && all || meshedFor > 160) || ticks > 3000) {
                if (!all) say(file + ": taken after " + ticks + " ticks, nothing new drawn for " + meshedFor + " (not every chunk within " + (VIEW - 3) + " of the player is in)");
                shotAt = ticks;
                say(file + ": " + pose.said());
                CosmosClientSmoke.capture(file);
            }
            return false;
        }
        if (ticks < shotAt + 30 || CosmosClientSmoke.capturing()) return false;
        taken++;
        next();
        return false;
    }

    private static void next() { at++; ticks = 0; }

    private static boolean home(Minecraft game) {
        if (ticks == 1) {
            game.options.renderDistance().set(10);
            game.options.broadcastOptions();
            game.smartCull = true;
            CosmosClientSmoke.server(player -> {
                SpaceTime.set(player.server, 0);
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.teleportTo(player.server.overworld(), 4200.5, 300, -1300.5, 0, 0);
            });
        }
        if (ticks > 20 && CosmosClientSmoke.ready(Level.OVERWORLD)) {
            say(taken + " picture(s) taken" + (LEFT_OUT.isEmpty() ? "" : "; left out now (in the dark, or no such place in this shape): " + String.join(", ", LEFT_OUT)));
            CosmosClientSmoke.require(taken > 0, "No sight of Saturn's icy moons could be taken at this game time");
            at = -1; ticks = 0; taken = 0;
            LEFT_OUT.clear();
            return true;
        }
        CosmosClientSmoke.require(ticks < 900, "The player never came back to Earth");
        return false;
    }

    private static boolean chunksRound(Minecraft game, int radius) {
        int cx = game.player.getBlockX() >> 4, cz = game.player.getBlockZ() >> 4;
        for (int dx = -radius; dx <= radius; dx++) for (int dz = -radius; dz <= radius; dz++)
            if (dx * dx + dz * dz <= radius * radius && !game.level.getChunkSource().hasChunk(cx + dx, cz + dz)) return false;
        return true;
    }

    private static Vec3 put(ServerPlayer player, CelestialBody moon, Pose view) {
        ServerLevel level = player.server.getLevel(moon.surfaceDimension());
        double eyes = player.getEyeHeight();
        Vec3 stands = view.eye().subtract(0, eyes, 0);
        int x = (int) Math.floor(stands.x), z = (int) Math.floor(stands.z);
        level.getChunk(x >> 4, z >> 4);
        int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        if (stands.y < ground + 2) stands = new Vec3(stands.x, ground + 2, stands.z);
        if (!player.level().dimension().equals(moon.surfaceDimension())) player.teleportTo(level, stands.x, stands.y, stands.z, 0, 0);
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
        CosmosClientSmoke.look(player, stands, stands.add(view.target().subtract(view.eye())));
        return stands;
    }

    private static Pose pose(Sight sight, double time) {
        CelestialBody moon = sight.moon();
        Moon forms = IcyMoonGeography.moon(moon);
        if (sight.kind() == Kind.SATURN) return saturn(sight, forms, time);
        List<Spot> spots = spots(sight, forms);
        List<Spot> lit = new ArrayList<>();
        for (Spot spot : spots) if (up(moon, spot, time) >= 0.26) lit.add(spot);
        lit.sort((a, b) -> Double.compare(up(moon, b, time), up(moon, a, time)));
        for (Spot spot : lit) {
            Pose found = switch (sight.kind()) {
                case CLIFF, CLIFF_TOP, CLIFF_AIR -> cliff(sight, forms, spot);
                case RIM, RIM_AIR -> rim(sight, forms, spot);
                case RIDGE_FAR, RIDGE_ALONG -> ridge(sight, forms, spot);
                case PEAK -> peak(sight, forms, spot);
                case TONES, TONES_AIR -> tones(sight, forms, spot);
                default -> null;
            };
            if (found != null) {
                return new Pose(found.eye(), found.target(), String.format(Locale.ROOT, "%s at %.1f north, %.1f east, the Sun %.0f degrees up; %s", moon.id(), spot.lat(), spot.lon(),
                        Math.toDegrees(Math.asin(Math.clamp(up(moon, spot, time), -1, 1))), found.said()));
            }
        }
        long lap = CelestialBodies.moonOrbit(moon.id()).period();
        String when = "at no time found in one lap";
        for (int k = 1; k <= 48; k++) {
            double then = time + k * lap / 48.0, best = -1;
            for (Spot spot : spots) best = Math.max(best, up(moon, spot, then));
            if (best >= 0.5) { when = String.format(Locale.ROOT, "%.0f ticks on (game time %.0f) the Sun is %.0f degrees up over one of them", k * lap / 48.0, then, Math.toDegrees(Math.asin(Math.min(1, best)))); break; }
        }
        say(String.format(Locale.ROOT, "sight-%s-%s: left out at game time %.0f: %d of its %d places have the Sun well up, none of those gives the view; %s (a lap is %d ticks)", moon.id(), sight.name(), time,
                lit.size(), spots.size(), when, lap));
        return null;
    }
    private static double best(Sight sight, double time) {
        CelestialBody moon = sight.moon();
        if (sight.kind() == Kind.SATURN && !PlanetShape.round()) return 0;
        List<Spot> spots = sight.kind() == Kind.SATURN ? List.of() : spots(sight, IcyMoonGeography.moon(moon));
        long lap = CelestialBodies.moonOrbit(moon.id()).period();
        double most = -1.0E9, on = 0;
        for (int k = 0; k < 48; k++) {
            double then = time + k * lap / 48.0, score = -1.0E9;
            if (sight.kind() == Kind.SATURN) {
                var place = saturnPlace(moon, then);
                if (place != null) score = saturnScore(place);
            } else for (Spot spot : spots) score = Math.max(score, up(moon, spot, then));
            if (score > most + 1.0E-9) { most = score; on = k * lap / 48.0; }
        }
        return on;
    }
    private static double up(CelestialBody moon, Spot spot, double time) {
        var place = IcyMoonsSmoke.place(moon, spot.lat(), spot.lon(), time);
        return place.clear() ? place.sun() : -1;
    }

    private static List<Spot> spots(Sight sight, Moon forms) {
        List<Spot> spots = new ArrayList<>();
        switch (sight.kind()) {
            case CLIFF, CLIFF_TOP, CLIFF_AIR -> {
                for (Line line : forms.lines) {
                    if (line.relief() >= 1) continue;
                    for (double share : new double[] {0.5, 0.3, 0.7, 0.4, 0.6}) {
                        double[] here = along(line, share), on = along(line, share + 0.04);
                        spots.add(new Spot(here[0], here[1], on[0], on[1], line.relief()));
                    }
                }
            }
            case RIM, RIM_AIR -> spots.add(new Spot(-14.1, IcyMoonLandforms.west(112.1), 0, 0, 1.8));
            case RIDGE_FAR, RIDGE_ALONG -> {
                for (double west : new double[] {88, 75, 100, 60, 115, 140, 160, 180})
                    spots.add(new Spot(0, IcyMoonLandforms.west(west), 0, IcyMoonLandforms.west(west + 1), 0));
            }
            case PEAK -> { for (double[] peak : forms.peaks()) spots.add(new Spot(peak[0], peak[1], 0, 0, peak[2])); }
            case TONES, TONES_AIR -> {
                for (double west : new double[] {90, 60, 120, 30, 150, 75, 105}) for (int way : new int[] {1, -1}) {
                    double edge = darkEdge(sight.moon(), forms, IcyMoonLandforms.west(west), way);
                    if (!Double.isNaN(edge)) spots.add(new Spot(edge, IcyMoonLandforms.west(west), way, 0, 0));
                }
            }
            default -> { }
        }
        return spots;
    }
    private static double[] along(Line line, double share) {
        double turn = IcyMoonLandforms.wrap(line.lon2() - line.lon1());
        return new double[] {line.lat1() + (line.lat2() - line.lat1()) * share, IcyMoonLandforms.wrap(line.lon1() + turn * share)};
    }

    private static Vec3 site(CelestialBody moon, double lat, double lon) {
        Vec3 s = IcyMoonsGameTests.surfaceAt(moon, lat, lon);
        return new Vec3(s.x, 0, s.z);
    }
    private static double high(Moon forms, Vec3 place) { return IcyMoonGeography.at(forms, place.x, place.z).height(); }
    private static Vec3 over(Moon forms, Vec3 place, double lift) {
        double top = -1.0E9;
        for (int dx = -3; dx <= 3; dx += 3) for (int dz = -3; dz <= 3; dz += 3) top = Math.max(top, high(forms, place.add(dx, 0, dz)));
        return new Vec3(place.x, top + lift, place.z);
    }
    private static Vec3 onGround(Moon forms, Vec3 place, double lift) { return new Vec3(place.x, high(forms, place) + lift, place.z); }
    private static Vec3 level(Vec3 way) {
        Vec3 flat = new Vec3(way.x, 0, way.z);
        return flat.lengthSqr() < 1.0E-12 ? new Vec3(1, 0, 0) : flat.normalize();
    }
    private static boolean near(Vec3 a, Vec3 b, double blocks) { return Double.isFinite(a.x) && Double.isFinite(a.z) && a.distanceTo(b) < blocks; }

    private static double[] edge(Moon forms, Vec3 through, Vec3 way) {
        double most = 0, where = 0;
        for (double t = -340; t <= 340; t += 2) {
            double drop = high(forms, through.add(way.scale(t))) - high(forms, through.add(way.scale(t + 8)));
            if (Math.abs(drop) > Math.abs(most)) { most = drop; where = t + 4; }
        }
        return new double[] {where, most};
    }

    private static Pose cliff(Sight sight, Moon forms, Spot spot) {
        CelestialBody moon = sight.moon();
        Vec3 here = site(moon, spot.lat(), spot.lon()), on = site(moon, spot.lat2(), spot.lon2());
        if (!near(on, here, 4000)) return null;
        Vec3 run = level(on.subtract(here)), across = new Vec3(-run.z, 0, run.x);
        double need = spot.size() * IcyMoonLandforms.CLIFF_BLOCKS * 0.6;
        double[] first = edge(forms, here, across), second = edge(forms, here.add(run.scale(90)), across);
        if (Math.abs(first[1]) < need || Math.abs(second[1]) < need || first[1] * second[1] < 0) return null;
        Vec3 edge = here.add(across.scale(first[0])), further = here.add(run.scale(90)).add(across.scale(second[0]));
        Vec3 face = level(further.subtract(edge)), low = new Vec3(-face.z, 0, face.x);
        if (low.dot(across) * first[1] < 0) low = low.scale(-1);
        double top = high(forms, edge.subtract(low.scale(6))), foot = high(forms, edge.add(low.scale(8)));
        String said = String.format(Locale.ROOT, "the cliff's edge at %.0f, %.0f: its top at Y %.0f, its foot at Y %.0f (%.0f blocks of face)", edge.x, edge.z, top, foot, top - foot);
        return switch (sight.kind()) {
            case CLIFF -> new Pose(over(forms, edge.add(low.scale(42)).subtract(face.scale(70)), 8), ground(further.add(face.scale(40)), top - 0.3 * (top - foot)), said);
            case CLIFF_TOP -> new Pose(over(forms, edge.subtract(low.scale(5)), 7), ground(further.add(face.scale(50)).add(low.scale(22)), foot), said);
            default -> new Pose(ground(edge.add(low.scale(150)).subtract(face.scale(120)), top + 95), ground(further, top), said);
        };
    }
    private static Vec3 ground(Vec3 place, double y) { return new Vec3(place.x, y, place.z); }

    private static Pose rim(Sight sight, Moon forms, Spot spot) {
        CelestialBody moon = sight.moon();
        Vec3 middle = site(moon, spot.lat(), spot.lon());
        double floor = high(forms, middle), best = -1.0E9;
        Vec3 crest = null;
        for (int k = 0; k < 12; k++) for (double r = 0.8; r <= 1.2; r += 0.02) {
            double[] to = offset(spot.lat(), spot.lon(), spot.size() * r, k * 30);
            Vec3 place = site(moon, to[0], to[1]);
            if (!near(place, middle, 4000)) continue;
            double height = high(forms, place);
            if (height > best) { best = height; crest = place; }
        }
        if (crest == null) return null;
        Vec3 out = level(crest.subtract(middle));
        String said = String.format(Locale.ROOT, "the rim's crest at %.0f, %.0f, Y %.0f; the crater's middle %.0f blocks off at Y %.0f", crest.x, crest.z, best, crest.distanceTo(middle), floor);
        if (sight.kind() == Kind.RIM) return new Pose(over(forms, crest, 9), ground(middle, floor), said);
        return new Pose(ground(crest.add(out.scale(40)), best + 110), ground(middle, floor), said);
    }
    private static double[] offset(double lat, double lon, double arc, double bearing) {
        double a = Math.toRadians(lat), d = Math.toRadians(arc), b = Math.toRadians(bearing);
        double lat2 = Math.asin(Math.sin(a) * Math.cos(d) + Math.cos(a) * Math.sin(d) * Math.cos(b));
        double lon2 = Math.toRadians(lon) + Math.atan2(Math.sin(b) * Math.sin(d) * Math.cos(a), Math.cos(d) - Math.sin(a) * Math.sin(lat2));
        return new double[] {Math.toDegrees(lat2), IcyMoonLandforms.wrap(Math.toDegrees(lon2))};
    }

    private static Pose ridge(Sight sight, Moon forms, Spot spot) {
        CelestialBody moon = sight.moon();
        Vec3 crest = crest(moon, forms, spot.lon()), further = crest(moon, forms, spot.lon2());
        if (crest == null || further == null || !near(further, crest, 2000)) return null;
        double top = high(forms, crest);
        if (top < IcyMoonLandforms.DATUM + 45) return null;
        Vec3 run = level(further.subtract(crest)), north = level(site(moon, 1, spot.lon()).subtract(site(moon, 0, spot.lon())));
        Vec3 side = new Vec3(-run.z, 0, run.x);
        if (side.dot(north) < 0) side = side.scale(-1);
        Vec3 from = crest.add(side.scale(170)).subtract(run.scale(40));
        String said = String.format(Locale.ROOT, "the ridge's crest at %.0f, %.0f, Y %.0f; the plain 170 blocks north of it at Y %.0f", crest.x, crest.z, top, high(forms, from));
        if (sight.kind() == Kind.RIDGE_FAR) return new Pose(over(forms, from, 12), onGround(forms, crest.add(run.scale(90)), -14), said);
        return new Pose(over(forms, crest, 26), onGround(forms, crest.add(run.scale(110)), -4), said);
    }
    private static Vec3 crest(CelestialBody moon, Moon forms, double lon) {
        Vec3 best = null;
        double most = -1.0E9;
        for (double lat = -1.2; lat <= 1.2; lat += 0.02) {
            Vec3 place = site(moon, lat, lon);
            if (!Double.isFinite(place.x) || !Double.isFinite(place.z)) continue;
            double height = high(forms, place);
            if (height > most) { most = height; best = place; }
        }
        return best;
    }

    private static Pose peak(Sight sight, Moon forms, Spot spot) {
        CelestialBody moon = sight.moon();
        Vec3 middle = site(moon, spot.lat(), spot.lon());
        if (!Double.isFinite(middle.x) || !Double.isFinite(middle.z)) return null;
        Vec3 from = null;
        double lowest = 1.0E9;
        for (int k = 0; k < 8; k++) {
            Vec3 place = middle.add(Math.cos(k * Math.PI / 4) * 200, 0, Math.sin(k * Math.PI / 4) * 200);
            double height = high(forms, place);
            if (height < lowest) { lowest = height; from = place; }
        }
        double top = high(forms, middle);
        if (top - lowest < 40) return null;
        return new Pose(over(forms, from, 14), ground(middle, top - 18),
                String.format(Locale.ROOT, "the peak's top at %.0f, %.0f, Y %.0f, seen from Y %.0f, 200 blocks off", middle.x, middle.z, top, lowest + 14));
    }

    private static Pose tones(Sight sight, Moon forms, Spot spot) {
        CelestialBody moon = sight.moon();
        int way = (int) spot.lat2();
        double edgeLat = spot.lat();
        Vec3 edge = site(moon, edgeLat, spot.lon()), on = site(moon, edgeLat + way * 0.3, spot.lon());
        if (!near(on, edge, 2000)) return null;
        Vec3 out = level(on.subtract(edge)), side = new Vec3(-out.z, 0, out.x);
        Region beyond = IcyMoonGeography.at(forms, edge.x + out.x * 100, edge.z + out.z * 100).region();
        if (beyond == Region.DARK_GROUND || beyond == Region.RIDGE) return null;
        String said = String.format(Locale.ROOT, "the edge of the dark ground at %.2f north: %.0f, %.0f, Y %.0f", edgeLat, edge.x, edge.z, high(forms, edge));
        if (sight.kind() == Kind.TONES) return new Pose(over(forms, edge.subtract(out.scale(40)).subtract(side.scale(30)), 16), onGround(forms, edge.add(out.scale(110)).add(side.scale(50)), 0), said);
        return new Pose(onGround(forms, edge.subtract(out.scale(130)), 120), onGround(forms, edge.add(out.scale(60)), 0), said);
    }

    private static double darkEdge(CelestialBody moon, Moon forms, double lon, int way) {
        boolean dark = false;
        for (double lat = way * 8; Math.abs(lat) <= 80; lat += way * 0.05) {
            Vec3 place = site(moon, lat, lon);
            if (!Double.isFinite(place.x) || !Double.isFinite(place.z)) return Double.NaN;
            Region region = IcyMoonGeography.at(forms, place.x, place.z).region();
            if (region == Region.DARK_GROUND) dark = true;
            else if (dark && (region == Region.CRATERED_PLAINS || region == Region.DUSKY_PLAINS)) return lat;
            else if (region != Region.RIDGE && region != Region.FRESH_ICE) dark = false;
        }
        return Double.NaN;
    }

    private static Pose saturn(Sight sight, Moon forms, double time) {
        CelestialBody moon = sight.moon();
        if (!PlanetShape.round()) {
            say("sight-" + moon.id() + "-saturn: left out with cube worlds (Saturn stands straight overhead on the face kept to it and under the horizon elsewhere: icy-" + moon.id() + "-day-saturn.png shows it)");
            return null;
        }
        IcyMoonsSmoke.Place best = saturnPlace(moon, time);
        if (best == null) {
            say("sight-" + moon.id() + "-saturn: left out at game time " + (long) time + ": nowhere now is the Sun up with Saturn 12 to 40 degrees over the horizon");
            return null;
        }
        Vec3 here = site(moon, best.lat(), best.lon()), top = here;
        double highest = -1.0E9;
        for (int dx = -12; dx <= 12; dx += 2) for (int dz = -12; dz <= 12; dz += 2) {
            double height = high(forms, here.add(dx, 0, dz));
            if (height > highest) { highest = height; top = here.add(dx, 0, dz); }
        }
        Vec3 eye = over(forms, top, 4);
        Vec3 from = moon.spacePosition(eye, time);
        Vec3 toSaturn = moon.frameAt(eye.x, eye.z, time).toSurface(CelestialBodies.SATURN.center(time).subtract(from).normalize());
        double height = Math.asin(Math.clamp(toSaturn.y, -1, 1)), pitch = Math.max(Math.toRadians(4), height - Math.toRadians(13));
        Vec3 round = level(toSaturn);
        Vec3 look = new Vec3(round.x * Math.cos(pitch), Math.sin(pitch), round.z * Math.cos(pitch));
        return new Pose(eye, eye.add(look.scale(100)), String.format(Locale.ROOT, "%s at %.0f north, %.0f east: Saturn %.0f degrees up, %.0f%% of its face lit, the Sun %.0f degrees up; looking %.0f degrees up",
                moon.id(), best.lat(), best.lon(), Math.toDegrees(height), 100 * best.lit(), Math.toDegrees(Math.asin(Math.clamp(best.sun(), -1, 1))), Math.toDegrees(pitch)));
    }

    private static IcyMoonsSmoke.Place saturnPlace(CelestialBody moon, double time) {
        IcyMoonsSmoke.Place best = null;
        double most = -1.0E9;
        for (double lat = -30; lat <= 30; lat += 15) for (double lon = -180; lon < 180; lon += 5) {
            var place = IcyMoonsSmoke.place(moon, lat, lon, time);
            double height = Math.toDegrees(Math.asin(Math.clamp(place.saturn(), -1, 1)));
            if (!place.clear() || place.sun() < 0.2 || height < 12 || height > 40) continue;
            double score = saturnScore(place);
            if (score > most) { most = score; best = place; }
        }
        return best;
    }
    private static double saturnScore(IcyMoonsSmoke.Place place) {
        return place.lit() - Math.abs(Math.toDegrees(Math.asin(Math.clamp(place.saturn(), -1, 1))) - 24) / 60;
    }

    private static void say(String what) { System.out.println("COSMOS_SMOKE: icy sights: " + what); }
    private IcySightsSmoke() {}
}
