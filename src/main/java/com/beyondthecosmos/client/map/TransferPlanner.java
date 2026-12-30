package com.beyondthecosmos.client.map;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.rocketry.NavTarget;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.Belt;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.Orbit;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceTime;
import com.beyondthecosmos.space.StarSystem;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Plans the way to another world for the player: KSP's maneuver tool. */
public final class TransferPlanner {
    public enum Stage { IDLE, WORKING, DONE, FAILED }
    public enum Kind { EJECT, DIRECT, CORRECT }
    public record Result(String target, Kind kind, double leaveIn, double burn, double flight, double capture, double closest, double wanted, int tried,
                         List<String> through) {}

    private static volatile Stage stage = Stage.IDLE;
    @Nullable private static volatile Component status;
    private static volatile long statusUntil;
    @Nullable private static volatile Result last;

    public static Stage stage() { return stage; }
    @Nullable public static Result last() { return last; }
    @Nullable static Component status() { return status != null && (stage == Stage.WORKING || System.nanoTime() < statusUntil) ? status : null; }
    private static void say(Stage now, Component what) {
        stage = now;
        status = what;
        statusUntil = System.nanoTime() + 20_000_000_000L;
        BeyondTheCosmos.LOGGER.info("Transfer planner: {}", what.getString());
    }

    private static final double LEAD = 120;
    private static final double HOUR = 1;
    private static final double WAIT = 10;

    private record Found(Kind kind, double time, double prograde, double normal, double radial, @Nullable Vec3 burnFrom, double lap, PathAhead path,
                         double when, Vec3 at, Vec3 velocity, double closest, double wanted, int tried) {}

    public static void plan(CelestialBody target) {
        var game = Minecraft.getInstance();
        if (game.level == null || stage == Stage.WORKING) return;
        Component name = calledName(target);
        if (target == CelestialBodies.GARGANTUA) { say(Stage.FAILED, Component.translatable("map.beyondthecosmos.plan.into_gargantua")); return; }
        if (SpaceTime.rate() > 1) { say(Stage.FAILED, Component.translatable("map.beyondthecosmos.plan.warp")); return; }
        double now = ManeuverNodes.now();
        var state = OrbitMapScreen.state(now);
        if (state == null) { say(Stage.FAILED, Component.translatable("map.beyondthecosmos.plan.no_orbit")); return; }
        if (StarSystem.of(state.at()) != StarSystem.of(target.center(state.then()))) {
            say(Stage.FAILED, Component.translatable("map.beyondthecosmos.plan.other_system", name));
            return;
        }
        var ruler = Gravity.ruler(state.at(), state.then());
        Orbit orbit = Orbit.of(ruler.mu(), state.at().subtract(ruler.center()), state.velocity().subtract(ruler.velocity().scale(20)));
        CelestialBody around = ruler.body();
        boolean settled = orbit.closed() && ruler.alone(ruler.center().add(orbit.at(Math.PI))) && orbit.lowest() > ruler.radius();
        Kind kind;
        if (around == target) {
            if (settled && orbit.highest() <= 2 * wanted(target)) { say(Stage.FAILED, Component.translatable("map.beyondthecosmos.plan.already", name)); return; }
            kind = Kind.CORRECT;
        } else if (target == CelestialBodies.MOON && around != CelestialBodies.EARTH) { say(Stage.FAILED, Component.translatable("map.beyondthecosmos.plan.moon_from_earth")); return; }
        else if (CelestialBodies.planetMoon(target) && around != CelestialBodies.parent(target)) {
            say(Stage.FAILED, Component.translatable("map.beyondthecosmos.plan.moon_from_parent", name, MapWorld.of(CelestialBodies.parent(target)).calledName()));
            return;
        } else if (around != null && CelestialBodies.planetMoon(around) && target != CelestialBodies.parent(around)) {
            say(Stage.FAILED, Component.translatable("map.beyondthecosmos.plan.from_moon", MapWorld.of(around).calledName(), MapWorld.of(CelestialBodies.parent(around)).calledName()));
            return;
        }
        else if (around == null) kind = null;
        else if (!settled) {
            if (bound(ruler, state.at(), state.velocity())) { say(Stage.FAILED, Component.translatable("map.beyondthecosmos.plan.no_orbit")); return; }
            kind = Kind.CORRECT;
        } else kind = homeOf(target) == around ? Kind.DIRECT : Kind.EJECT;
        var lead = ManeuverNodes.actualAt(now + 20 * LEAD);
        if (lead == null) { say(Stage.FAILED, Component.translatable("map.beyondthecosmos.plan.no_orbit")); return; }
        double dayAhead = CelestialBodies.dayAhead(now);
        var search = new Search(target, kind, state.at(), state.velocity(), SpaceTime.at(state.then()), SpaceTime.at(now), lead, dayAhead);
        PlanetShape shape = PlanetShape.current();
        say(Stage.WORKING, Component.translatable("map.beyondthecosmos.plan.working", name));
        var worker = new Thread(() -> {
            Found found = null;
            try {
                found = PlanetShape.as(shape, () -> SpaceTime.bySpaceClock(() -> CelestialBodies.atDayTime(0, dayAhead, search::solve)));
            } catch (Throwable failed) {
                BeyondTheCosmos.LOGGER.warn("The way to {} could not be planned", target.id(), failed);
            }
            Found result = found;
            boolean wide = search.wide;
            game.execute(() -> apply(target, around, result, name, wide));
        }, "Beyond the Cosmos transfer planner");
        worker.setDaemon(true);
        worker.start();
    }

    @Nullable public static double[] tried(CelestialBody target, Vec3 at, Vec3 velocity) {
        double now = ManeuverNodes.now(), dayAhead = CelestialBodies.dayAhead(now);
        var ruler = Gravity.ruler(at, now);
        Orbit orbit = Orbit.of(ruler.mu(), at.subtract(ruler.center()), velocity.subtract(ruler.velocity().scale(20)));
        if (ruler.body() == null || homeOf(target) != ruler.body() || !orbit.closed() || !ruler.alone(ruler.center().add(orbit.at(Math.PI))) || orbit.lowest() <= ruler.radius()) return null;
        var after = Gravity.of(ruler.body(), now + 20 * LEAD);
        Orbit then = orbit.after(LEAD);
        var lead = new ManeuverNodes.Point(after.center().add(then.at(then.anomaly())), after.velocity().scale(20).add(then.velocityAt(then.anomaly())));
        var search = new Search(target, Kind.DIRECT, at, velocity, SpaceTime.at(now), SpaceTime.at(now), lead, dayAhead);
        Found found = SpaceTime.bySpaceClock(() -> CelestialBodies.atDayTime(0, dayAhead, search::solve));
        if (found == null) return new double[0];
        double burn = Math.sqrt(found.prograde() * found.prograde() + found.normal() * found.normal() + found.radial() * found.radial());
        return new double[] {found.kind().ordinal(), burn, SpaceTime.game(found.time()) - now, found.closest(), found.wanted()};
    }

    @Nullable private static CelestialBody homeOf(CelestialBody target) {
        return target == CelestialBodies.WORMHOLE ? CelestialBodies.SATURN : CelestialBodies.parent(target);
    }
    public static final double MOUTH_PASS = 0.5 * Gargantua.MOUTH_RADIUS;

    private static boolean bound(Gravity.Ruler ruler, Vec3 at, Vec3 velocity) {
        double out = Math.max(1, at.distanceTo(ruler.center())), speed2 = velocity.subtract(ruler.velocity().scale(20)).lengthSqr();
        if (ruler.body() == null) return speed2 / 2 - ruler.mu() / out < 0;
        double s = Math.clamp((out - ruler.near()) / (ruler.far() - ruler.near()), 0, 1);
        return speed2 / 2 - ruler.mu() / out + ruler.mu() / ruler.far() * s * s * (3 - 2 * s) < 0;
    }

    private static void apply(CelestialBody target, @Nullable CelestialBody around, @Nullable Found found, Component name, boolean wide) {
        var game = Minecraft.getInstance();
        if (game.level == null) { stage = Stage.IDLE; return; }
        if (found == null) {
            say(Stage.FAILED, wide && around != null ? Component.translatable("map.beyondthecosmos.plan.leaving", MapWorld.of(around).calledName())
                    : Component.translatable("map.beyondthecosmos.plan.none", name));
            return;
        }
        double now = ManeuverNodes.now(), time = SpaceTime.game(found.time()), when = SpaceTime.game(found.when());
        double burn = Math.sqrt(found.prograde() * found.prograde() + found.normal() * found.normal() + found.radial() * found.radial());
        var there = Gravity.of(target, when);
        boolean goesThrough = CelestialBodies.wormhole(target);
        boolean stays = !goesThrough && found.closest() <= there.near();
        ManeuverNodes.clear();
        ManeuverNodes.Node first = null;
        boolean onCourse = goesThrough ? found.closest() <= MOUTH_PASS * 1.03 : stays;
        if (found.kind() != Kind.CORRECT || burn >= 0.05 || !onCourse) {
            first = ManeuverNodes.place(time);
            ManeuverNodes.set(first, found.prograde(), found.normal(), found.radial());
            first.viaPath = true;
            first.path = found.path();
            first.burnFrom = found.burnFrom();
            first.window = found.time();
            first.lap = found.lap();
        }
        double speed = found.velocity().subtract(there.velocity().scale(20)).length(), round = Math.sqrt(there.mu() / Math.max(1, found.closest()));
        if (stays) {
            var second = ManeuverNodes.placePlanned(when, new ManeuverNodes.Point(found.at(), found.velocity()));
            int rock = Belt.rockOf(target.id());
            if (rock >= 0) {
                Vec3 match = there.velocity().scale(20).subtract(found.velocity());
                ManeuverNodes.set(second, match.dot(second.alongWay()), match.dot(second.up()), match.dot(second.out()));
            } else ManeuverNodes.set(second, round - speed, 0, 0);
            ManeuverNodes.selected = first != null ? first : second;
        } else if (first != null) ManeuverNodes.selected = first;
        if (goesThrough) NavTarget.set(target);
        var through = new ArrayList<String>();
        for (var point : found.path().points()) {
            if (point.clock() > found.when()) break;
            var body = point.body();
            if (body != null && body != around && !body.id().equals(target.id()) && !through.contains(body.id())) through.add(body.id());
        }
        last = new Result(target.id(), found.kind(), first == null ? Double.NaN : time - now, first == null ? 0 : burn, when - (first == null ? now : time),
                stays ? speed - round : Double.NaN, found.closest(), found.wanted(), found.tried(), List.copyOf(through));
        String flight = OrbitMapScreen.clock((when - (first == null ? now : time)) / 20), capture = String.format(Locale.ROOT, "%,.0f", speed - round);
        String in = OrbitMapScreen.clock((time - now) / 20), size = String.format(Locale.ROOT, burn < 20 ? "%,.1f" : "%,.0f", burn);
        Component from = around == null ? MapWorld.star(StarSystem.of(target.center(when))).calledName()
                : MapWorld.of(around == CelestialBodies.MOON && target != CelestialBodies.EARTH ? CelestialBodies.EARTH : around).calledName();
        Component said;
        if (goesThrough) {
            if (!onCourse) said = Component.translatable("map.beyondthecosmos.plan.near_through", name, size, in, OrbitMapScreen.blocks(found.closest()), flight);
            else if (first == null) said = Component.translatable("map.beyondthecosmos.plan.on_through", name, flight);
            else said = Component.translatable(found.kind() == Kind.CORRECT ? "map.beyondthecosmos.plan.done_through_trim" : "map.beyondthecosmos.plan.done_through", name, size, in, flight);
        }
        else if (!stays) said = Component.translatable("map.beyondthecosmos.plan.done_near", name, size, in, OrbitMapScreen.blocks(found.closest() - target.halfSize()), flight, from);
        else if (first == null) said = Component.translatable("map.beyondthecosmos.plan.done_capture", name, flight, capture);
        else if (found.kind() == Kind.CORRECT) said = Component.translatable("map.beyondthecosmos.plan.done_trim", name, size, in, flight, capture);
        else said = Component.translatable(found.kind() == Kind.EJECT ? "map.beyondthecosmos.plan.done_leave" : "map.beyondthecosmos.plan.done", name, size, in, flight, capture, from);
        say(Stage.DONE, said);
        BeyondTheCosmos.LOGGER.info("Transfer planned to {}: {}", target.id(), last);
    }

    public static double wanted(CelestialBody target) {
        if (target.id().startsWith(Belt.ID)) return target.halfSize() + ROCK_PASS;
        if (CelestialBodies.wormhole(target)) return MOUTH_PASS;
        double over = target.entryClearance();
        for (var kind : Atmosphere.KINDS) if (kind.body() == target) over = Math.max(over, Atmosphere.top(kind));
        return target.halfSize() * (PlanetShape.round() ? 1 + 1 / 12.0 : 1.9) + Math.max(0, over);
    }

    public static final double ROCK_PASS = 1_500;
    static Component calledName(CelestialBody target) {
        int rock = Belt.rockOf(target.id());
        return rock >= 0 ? Component.literal(Belt.designation(rock)) : MapWorld.of(target).calledName();
    }

    @Nullable static Vec3[] lambert(double mu, Vec3 from, Vec3 to, double seconds, Vec3 axis) {
        double r1 = from.length(), r2 = to.length();
        if (r1 < 1 || r2 < 1 || seconds <= 0) return null;
        double turn = Math.acos(Math.clamp(from.dot(to) / (r1 * r2), -1, 1));
        if (from.cross(to).dot(axis) < 0) turn = 2 * Math.PI - turn;
        double a = Math.sin(turn) * Math.sqrt(r1 * r2 / (1 - Math.cos(turn)));
        if (!(Math.abs(a) > 1.0E-6 * Math.sqrt(r1 * r2))) return null;
        double wanted = Math.sqrt(mu) * seconds;
        double low = -400, high = 4 * Math.PI * Math.PI - 1.0E-6;
        if (Double.isNaN(lambertTime(low, r1, r2, a)) && a > 0) {
            double from0 = low, to0 = 0;
            for (int i = 0; i < 60; i++) {
                double middle = (from0 + to0) / 2;
                if (Double.isNaN(lambertTime(middle, r1, r2, a))) from0 = middle; else to0 = middle;
            }
            low = to0;
        }
        double atLow = lambertTime(low, r1, r2, a), atHigh = lambertTime(high, r1, r2, a);
        if (Double.isNaN(atLow) || Double.isNaN(atHigh) || atLow > wanted || atHigh < wanted) return null;
        for (int i = 0; i < 60; i++) {
            double middle = (low + high) / 2, at = lambertTime(middle, r1, r2, a);
            if (Double.isNaN(at) || at < wanted) low = middle; else high = middle;
        }
        double z = (low + high) / 2, y = r1 + r2 + a * (z * stumpffS(z) - 1) / Math.sqrt(stumpffC(z));
        if (!(y > 0)) return null;
        double f = 1 - y / r1, g = a * Math.sqrt(y / mu), gDot = 1 - y / r2;
        if (!(Math.abs(g) > 1.0E-9)) return null;
        return new Vec3[] {to.subtract(from.scale(f)).scale(1 / g), to.scale(gDot).subtract(from).scale(1 / g)};
    }
    private static double lambertTime(double z, double r1, double r2, double a) {
        double c = stumpffC(z), s = stumpffS(z), y = r1 + r2 + a * (z * s - 1) / Math.sqrt(c);
        if (!(y > 0)) return Double.NaN;
        return Math.pow(y / c, 1.5) * s + a * Math.sqrt(y);
    }
    private static double stumpffC(double z) {
        if (z > 1.0E-6) return (1 - Math.cos(Math.sqrt(z))) / z;
        if (z < -1.0E-6) return (Math.cosh(Math.sqrt(-z)) - 1) / -z;
        return 0.5 - z / 24;
    }
    private static double stumpffS(double z) {
        if (z > 1.0E-6) { double root = Math.sqrt(z); return (root - Math.sin(root)) / (root * root * root); }
        if (z < -1.0E-6) { double root = Math.sqrt(-z); return (Math.sinh(root) - root) / (root * root * root); }
        return 1 / 6.0 - z / 120;
    }

    private static final class Search {
        private final CelestialBody target;
        @Nullable private final Kind asked;
        private final Vec3 at, velocity;
        private final double then, now, dayAhead, wanted;
        private final ManeuverNodes.Point lead;
        @Nullable private CelestialBody around;
        private Orbit orbit;
        private int tried;
        volatile boolean wide;

        Search(CelestialBody target, @Nullable Kind asked, Vec3 at, Vec3 velocity, double then, double now, ManeuverNodes.Point lead, double dayAhead) {
            this.target = target; this.asked = asked; this.at = at; this.velocity = velocity; this.then = then; this.now = now; this.lead = lead; this.dayAhead = dayAhead;
            wanted = wanted(target);
            system = StarSystem.of(at);
            through = CelestialBodies.wormhole(target);
        }
        private final StarSystem system;
        private final boolean through;

        private Gravity.Ruler ruler(double time) { return around == null ? Gravity.star(system, time) : Gravity.of(around, time); }
        private Orbit orbitAt(double time) { return orbit.after((time - then) / 20); }
        private Vec3 fromSun(CelestialBody body, double time) { return body.center(time).subtract(system.star(time)); }
        private Vec3 roundSun(CelestialBody body, double time) { return Gravity.of(body, time).velocity().subtract(Gravity.star(system, time).velocity()).scale(20); }
        private double starClear() {
            return system == StarSystem.GARGANTUA ? 1.1 * Gargantua.DISK_OUTER * Gargantua.HORIZON : 2 * CelestialBodies.sunHalfSize();
        }

        private record Flight(PathAhead path, double closest, double when, Vec3 at, Vec3 velocity) {}
        private double miss(Flight flight) { return miss(flight.closest()); }
        private boolean good(@Nullable Found found) {
            if (found != null && through) return found.closest() <= wanted * 1.03;
            return found != null && found.closest() <= Gravity.near(target, found.when()) && found.closest() >= target.halfSize() * 1.01;
        }

        @Nullable Found solve() {
            var ruler = Gravity.ruler(at, then);
            around = ruler.body();
            orbit = Orbit.of(ruler.mu(), at.subtract(ruler.center()), velocity.subtract(ruler.velocity().scale(20)));
            Flight coasting = fly(lead.at(), lead.velocity(), now + 20 * LEAD, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
            boolean far = asked == Kind.CORRECT && around != target && coasting.closest() > 3 * nearEnough(coasting.when());
            if (far && !tilted(target) && !through) return wide(coasting);
            boolean passing = asked == Kind.CORRECT || asked != Kind.EJECT && coasting.closest() < 1.5 * nearEnough(coasting.when());
            Found found = passing ? correct(coasting) : null;
            if (far && (found == null || burned(found) > WIDE_TRIM)) return wide(coasting);
            if (found != null && around == null && asked == null && burned(found) > BIG) {
                Found afresh = cruise(true);
                if (afresh != null) {
                    BeyondTheCosmos.LOGGER.info("Transfer to {}: the trim costs {} blocks a second with its capture; the way afresh from here {} (passing {} blocks from its middle)", target.id(),
                            Math.round(cost(found)), Math.round(cost(afresh)), Math.round(afresh.closest()));
                    found = better(found, new Found(Kind.CORRECT, afresh.time(), afresh.prograde(), afresh.normal(), afresh.radial(), null, 0, afresh.path(),
                            afresh.when(), afresh.at(), afresh.velocity(), afresh.closest(), wanted, tried));
                }
            }
            if (!good(found) && asked != Kind.CORRECT) {
                boolean moon = around != null && CelestialBodies.parent(around) != null;
                Found planned = asked == Kind.EJECT ? timed(Kind.EJECT, moon ? fromMoon() : eject()) : around == null ? cruise(false) : directly(direct());
                if (asked == Kind.EJECT && !moon && (planned == null || planned.closest() > 1.5 * Gravity.far(target, planned.when()))) {
                    Found other = timed(Kind.EJECT, halfEllipse());
                    if (other != null && (planned == null || good(other) || miss(other.closest()) < miss(planned.closest()))) planned = other;
                }
                if (asked == Kind.DIRECT && !passing && !good(planned)) {
                    Found trimmed = correct(coasting);
                    if (good(trimmed) && burned(trimmed) <= mostDirect()) planned = trimmed;
                } else if (asked == Kind.DIRECT && !passing && burned(planned) > cheapDirect(direct())) {
                    Found trimmed = correct(coasting);
                    if (good(trimmed) && burned(trimmed) < burned(planned)) planned = trimmed;
                }
                if (planned != null && (found == null || good(planned) || miss(planned.closest()) < miss(found.closest()))) found = planned;
            }
            if (found == null) return null;
            BeyondTheCosmos.LOGGER.info("Transfer to {} ({}): burn {} / {} / {} blocks a second {} ticks on, passing {} blocks from its middle ({} wanted) {} ticks later, {} flights tried; by {}",
                    target.id(), found.kind(), String.format(Locale.ROOT, "%.3f", found.prograde()), String.format(Locale.ROOT, "%.3f", found.normal()),
                    String.format(Locale.ROOT, "%.3f", found.radial()), Math.round(found.time() - now), Math.round(found.closest()), Math.round(wanted),
                    Math.round(found.when() - found.time()), tried, found.path().stretches());
            if (found.closest() > reach(found) || !through && found.closest() < target.halfSize() * 1.01) return null;
            return found;
        }
        private double reach(Found found) { return 1.5 * nearEnough(found.when()); }
        @Nullable private Found wide(Flight coasting) {
            BeyondTheCosmos.LOGGER.info("Transfer to {}: on the way out of {}'s pull the craft passes {} blocks from its middle: planned afresh once out", target.id(),
                    around == null ? "the Sun" : around.id(), Math.round(coasting.closest()));
            wide = true;
            return null;
        }
        private static final double WIDE_TRIM = 20;
        private double nearEnough(double time) {
            double far = Gravity.far(target, time);
            if (!tilted(target)) return far;
            double outOfPlane = Math.abs(target.center(time).y - CelestialBodies.sunPosition(time).y);
            return Math.max(far, outOfPlane + (2 * wanted + 100_000) / 1.5);
        }
        private double miss(double closest) { return (through ? Math.max(0, closest - wanted) : Math.abs(closest - wanted)) / wanted; }

        private Flight fly(Vec3 place, Vec3 velocity, double time, double flight, double most) {
            tried++;
            var path = new PathAhead(place, velocity, time);
            double closest = Double.MAX_VALUE;
            int nearest = 0, seen = 0;
            while (true) {
                path.advanceBy(24, dayAhead);
                var points = path.points();
                for (; seen < points.size(); seen++) {
                    var point = points.get(seen);
                    double apart = point.at().distanceTo(target.center(point.time()));
                    if (apart < closest) { closest = apart; nearest = seen; }
                }
                var end = points.get(points.size() - 1);
                double gone = end.time() - time;
                boolean leaving = seen - nearest > 40 && end.at().distanceTo(target.center(end.time())) > 2 * closest && gone > 0.4 * flight;
                if (path.done() || leaving || gone > most) break;
            }
            var points = path.points();
            if (path.ending() == PathAhead.Ending.THROUGH && path.landed() == target && !points.isEmpty()) {
                var in = points.get(points.size() - 1);
                Vec3 middle = target.center(in.time()), against = in.velocity().subtract(target.orbitalVelocity(in.time()).scale(20));
                double speed2 = against.lengthSqr();
                if (speed2 > 1.0E-6) {
                    Vec3 off = in.at().subtract(middle);
                    double seconds = -off.dot(against) / speed2;
                    return new Flight(path, off.add(against.scale(seconds)).length(), in.time() + 20 * seconds, in.at().add(in.velocity().scale(seconds)), in.velocity());
                }
            }
            if (path.ending() == PathAhead.Ending.GROUND && path.landed() == target && points.size() > 1) {
                var above = points.get(points.size() - 2);
                var ruler = Gravity.of(target, above.time());
                Orbit down = Orbit.of(ruler.mu(), above.at().subtract(ruler.center()), above.velocity().subtract(ruler.velocity().scale(20)));
                double seconds = down.timeToLowest();
                if (Double.isFinite(seconds) && seconds < 86_400) {
                    var then = Gravity.of(target, above.time() + 20 * seconds);
                    return new Flight(path, down.lowest(), above.time() + 20 * seconds, then.center().add(down.at(0)), then.velocity().scale(20).add(down.velocityAt(0)));
                }
            }
            double from = points.get(Math.max(0, nearest - 1)).time(), to = points.get(Math.min(points.size() - 1, nearest + 1)).time();
            for (int i = 0; i < 60 && to - from > 0.5; i++) {
                double a = from + (to - from) / 3, b = to - (to - from) / 3;
                if (apart(path, a) < apart(path, b)) to = b; else from = a;
            }
            var there = path.at((from + to) / 2);
            if (there == null) there = points.get(nearest);
            return new Flight(path, there.at().distanceTo(target.center(there.time())), there.time(), there.at(), there.velocity());
        }
        private double apart(PathAhead path, double time) {
            var there = path.at(time);
            return there == null ? Double.MAX_VALUE : there.at().distanceTo(target.center(time));
        }

        private interface Trial { Flight fly(double[] x); }
        private record Best(double[] x, Flight flight) {}
        private Best search(double[] start, double[] steps, Trial trial, ToDoubleFunction<double[]> extra) {
            Best best = null;
            double first = Double.NaN;
            double[] from = start, by = steps;
            for (int go = 0; go < 4; go++) {
                Best found = simplex(from, by, trial, extra);
                if (go == 0) first = firstPass;
                if (best == null || miss(found.flight()) < miss(best.flight())) best = found;
                if (miss(best.flight()) < 0.03) break;
                from = best.x();
                by = along(new double[by.length], by, 0.3);
            }
            BeyondTheCosmos.LOGGER.info("Transfer to {}: searched from a pass {} blocks from its middle to one {} from it ({} wanted), {} flights so far", target.id(),
                    Math.round(first), Math.round(best.flight().closest()), Math.round(wanted), tried);
            return best;
        }
        private Vec3 turn(Flight flight) {
            return flight.at().subtract(target.center(flight.when())).cross(flight.velocity().subtract(target.orbitalVelocity(flight.when()).scale(20)));
        }
        private double pass(Flight flight, Vec3 axis) { return turn(flight).dot(axis) < 0 ? -flight.closest() : flight.closest(); }
        private Best lined(Best start, double[] line, double step, Trial trial) {
            Vec3 axis = turn(start.flight());
            Best best = start;
            double before = 0, offBefore = start.flight().closest() - wanted, at = step;
            double low = Double.NaN, offLow = 0, high = Double.NaN, offHigh = 0;
            for (int i = 0; i < 24 && Double.isFinite(at) && at != before; i++) {
                double[] x = start.x().clone();
                for (int k = 0; k < x.length; k++) x[k] += at * line[k];
                Flight flown = trial.fly(x);
                double off = pass(flown, axis) - wanted;
                if (miss(flown) < miss(best.flight())) best = new Best(x, flown);
                if (miss(flown) < 0.03) break;
                if (!Double.isNaN(low)) {
                    if (Math.signum(off) == Math.signum(offLow)) { low = at; offLow = off; } else { high = at; offHigh = off; }
                } else if (Math.signum(off) != Math.signum(offBefore)) { low = before; offLow = offBefore; high = at; offHigh = off; }
                double next = off == offBefore ? Double.NaN : at - off * (at - before) / (off - offBefore);
                if (!Double.isNaN(low)) {
                    if (!(next > Math.min(low, high) && next < Math.max(low, high))) next = low - offLow * (high - low) / (offHigh - offLow);
                    if (!(next > Math.min(low, high) && next < Math.max(low, high)) || i % 4 == 3) next = (low + high) / 2;
                } else if (Double.isNaN(next) || Math.abs(next - at) > 4 * Math.abs(at - before)) {
                    double way = Double.isNaN(next) ? Math.signum(at - before) : Math.signum(next - at);
                    next = at + way * 4 * Math.abs(at - before);
                }
                before = at; offBefore = off;
                at = next;
            }
            return best;
        }

        private double firstPass;
        private Best simplex(double[] start, double[] steps, Trial trial, ToDoubleFunction<double[]> extra) {
            int n = start.length;
            double[][] x = new double[n + 1][];
            Flight[] flights = new Flight[n + 1];
            double[] cost = new double[n + 1];
            for (int i = 0; i <= n; i++) {
                x[i] = start.clone();
                if (i > 0) x[i][i - 1] += steps[i - 1];
                double over = extra.applyAsDouble(x[i]);
                flights[i] = i > 0 && over >= WALL ? null : trial.fly(x[i]);
                cost[i] = flights[i] == null ? over : miss(flights[i]) + over;
            }
            firstPass = flights[0].closest();
            int most = tried + 150;
            for (int round = 0; round < 120 && tried < most; round++) {
                int best = 0, worst = 0;
                for (int i = 1; i <= n; i++) { if (cost[i] < cost[best]) best = i; if (cost[i] > cost[worst]) worst = i; }
                int second = best;
                for (int i = 0; i <= n; i++) if (i != worst && cost[i] > cost[second]) second = i;
                if (miss(flights[best]) < 0.03) break;
                double[] middle = new double[n];
                for (int i = 0; i <= n; i++) if (i != worst) for (int k = 0; k < n; k++) middle[k] += x[i][k] / n;
                double[] mirrored = along(middle, x[worst], -1);
                double over = extra.applyAsDouble(mirrored);
                Flight flown = over >= WALL ? null : trial.fly(mirrored);
                double value = flown == null ? over : miss(flown) + over;
                if (value < cost[best]) {
                    double[] farther = along(middle, x[worst], -2);
                    double overBeyond = extra.applyAsDouble(farther);
                    Flight beyond = overBeyond >= WALL ? null : trial.fly(farther);
                    double valueBeyond = beyond == null ? overBeyond : miss(beyond) + overBeyond;
                    if (valueBeyond < value) { x[worst] = farther; flights[worst] = beyond; cost[worst] = valueBeyond; }
                    else { x[worst] = mirrored; flights[worst] = flown; cost[worst] = value; }
                } else if (value < cost[second]) { x[worst] = mirrored; flights[worst] = flown; cost[worst] = value; }
                else {
                    double[] nearer = along(middle, x[worst], 0.5);
                    double overWithin = extra.applyAsDouble(nearer);
                    Flight within = overWithin >= WALL ? null : trial.fly(nearer);
                    double valueWithin = within == null ? overWithin : miss(within) + overWithin;
                    if (valueWithin < cost[worst]) { x[worst] = nearer; flights[worst] = within; cost[worst] = valueWithin; }
                    else for (int i = 0; i <= n; i++) if (i != best) {
                        x[i] = along(x[best], x[i], 0.5);
                        double overHere = extra.applyAsDouble(x[i]);
                        flights[i] = overHere >= WALL ? null : trial.fly(x[i]);
                        cost[i] = flights[i] == null ? overHere : miss(flights[i]) + overHere;
                    }
                }
            }
            int best = -1;
            for (int i = 0; i <= n; i++) if (cost[i] < WALL && (best < 0 || miss(flights[i]) < miss(flights[best]))) best = i;
            if (best < 0) { best = 0; for (int i = 1; i <= n; i++) if (cost[i] < cost[best]) best = i; }
            return new Best(x[best], flights[best]);
        }
        private static double[] along(double[] from, double[] to, double share) {
            double[] out = new double[from.length];
            for (int k = 0; k < out.length; k++) out[k] = from[k] + share * (to[k] - from[k]);
            return out;
        }

        @Nullable private Found timed(Kind kind, @Nullable double[] guess) { return timed(kind, guess, Double.POSITIVE_INFINITY); }
        @Nullable private Found directly(@Nullable double[] guess) {
            if (guess == null) return null;
            Found cheap = timed(Kind.DIRECT, guess, cheapDirect(guess));
            if (good(cheap)) return cheap;
            Found dear = timed(Kind.DIRECT, guess, Math.max(mostDirect(), cheapDirect(guess)));
            return dear != null && (cheap == null || good(dear) || miss(dear.closest()) < miss(cheap.closest())) ? dear : cheap;
        }
        private double cheapDirect(@Nullable double[] guess) {
            return guess == null ? 0 : 1.25 * Math.abs(guess[1]) + 0.1 * Math.sqrt(2 * orbit.mu() / orbitAt(guess[0]).at(orbitAt(guess[0]).anomaly()).length());
        }
        private double mostDirect() { return 0.5 * Math.sqrt(2 * orbit.mu() / orbit.lowest()); }
        @Nullable private Found timed(Kind kind, @Nullable double[] guess, double dearest) {
            if (guess == null) return null;
            double time = guess[0], flight = guess[2], lap = orbit.period();
            double[] steps = kind == Kind.EJECT ? new double[] {0.006 * lap, Math.max(0.3, 0.02 * guess[1])} : new double[] {0.02 * lap, Math.max(0.3, 0.002 * Math.abs(guess[1]))};
            Trial trial = x -> {
                double when = time + 20 * x[0];
                Orbit there = orbitAt(when);
                var ruler = ruler(when);
                Vec3 against = there.velocityAt(there.anomaly()), from = there.at(there.anomaly());
                return fly(ruler.center().add(from), ruler.velocity().scale(20).add(against).add(against.normalize().scale(burn(kind, x[1], from, against))), when, flight, 1.5 * flight);
            };
            Best best = null;
            if (kind == Kind.DIRECT && (CelestialBodies.planetMoon(target) || target == CelestialBodies.WORMHOLE)) {
                double[] first = {0, guess[1]};
                Best start = new Best(first, trial.fly(first));
                best = miss(start.flight()) < 0.03 ? start : lined(start, new double[] {0, 1}, 0.1, trial);
                BeyondTheCosmos.LOGGER.info("Transfer to {}: by the burn's size alone from half an ellipse's ({} blocks a second): from a pass {} blocks from its middle to one {} from it ({} wanted) with {}, {} flights so far",
                        target.id(), String.format(Locale.ROOT, "%.2f", guess[1]), Math.round(start.flight().closest()), Math.round(best.flight().closest()), Math.round(wanted),
                        String.format(Locale.ROOT, "%.2f", best.x()[1]), tried);
                if (Math.abs(best.x()[1]) > dearest) best = null;
            }
            if (best == null || miss(best.flight()) >= 0.03) {
                double weighed = kind == Kind.EJECT ? burnAt(time, guess[1]) : Double.NaN;
                boolean kept = weighed > 0 && Double.isFinite(weighed);
                if (kept) BeyondTheCosmos.LOGGER.info("Transfer to {}: the burn weighed {} blocks a second; searched up to {}", target.id(),
                        String.format(Locale.ROOT, "%.1f", weighed), String.format(Locale.ROOT, "%.1f", DEAREST * weighed));
                Best searched = search(new double[] {0, guess[1]}, steps, trial, kind == Kind.DIRECT ? x -> Math.abs(x[1]) > dearest || time + 20 * x[0] < now ? WALL * (1 + Math.abs(x[1])) : 0 : !kept ? x -> 0 : x -> {
                    double over = burnAt(time + 20 * x[0], x[1]) / weighed - DEAREST;
                    return over > 0 ? WALL * (1 + over) : 0;
                });
                if (best == null || miss(searched.flight()) < miss(best.flight())) best = searched;
            }
            if (Math.abs(best.x()[1]) > dearest) return null;
            double leave = time + 20 * best.x()[0];
            Orbit there = orbitAt(leave);
            Vec3 from = there.at(there.anomaly());
            var found = best.flight();
            return new Found(kind, leave, burn(kind, best.x()[1], from, there.velocityAt(there.anomaly())), 0, 0, from.normalize(), 20 * lap, found.path(),
                    found.when(), found.at(), found.velocity(), found.closest(), wanted, tried);
        }
        private static boolean tilted(CelestialBody target) {
            return CelestialBodies.inBelt(target) || Belt.rockOf(target.id()) >= 0;
        }
        private double burn(Kind kind, double measure, Vec3 from, Vec3 against) {
            if (kind != Kind.EJECT) return measure;
            double excess = Math.max(0.01, measure);
            return Math.sqrt(excess * excess + 2 * orbit.mu() / from.length()) - against.length();
        }
        private double burnAt(double when, double excess) {
            Orbit there = orbitAt(when);
            return burn(Kind.EJECT, excess, there.at(there.anomaly()), there.velocityAt(there.anomaly()));
        }
        private static final double DEAREST = 1.05;
        private static final double WALL = 1.0E12;

        @Nullable private double[] direct() {
            double mu = orbit.mu(), lap = 20 * orbit.period();
            double out = target.center(now).subtract(ruler(now).center()).length(), lapTarget = 20 * 2 * Math.PI * Math.sqrt(out * out * out / mu);
            double step = Math.min(lap, lapTarget) / 400, most = 6 * Math.max(lap, lapTarget), window = Double.NaN, before = Double.NaN;
            for (double t = now + 20 * LEAD; t < now + most; t += step) {
                double off = offDirect(t, mu);
                if (!Double.isNaN(before) && Math.signum(off) != Math.signum(before) && Math.abs(off - before) < 1) {
                    double low = t - step, high = t, atLow = before;
                    for (int i = 0; i < 40; i++) {
                        double middle = (low + high) / 2, atMiddle = offDirect(middle, mu);
                        if (Math.signum(atMiddle) == Math.signum(atLow)) { low = middle; atLow = atMiddle; } else high = middle;
                    }
                    window = (low + high) / 2;
                    break;
                }
                before = off;
            }
            if (Double.isNaN(window)) return null;
            double flight = flightDirect(window, mu);
            Orbit there = orbitAt(window);
            double near = there.at(there.anomaly()).length(), far = target.center(window + flight).subtract(ruler(window + flight).center()).length();
            double burn = Math.sqrt(mu * (2 / near - 2 / (near + far))) - there.velocityAt(there.anomaly()).length();
            return new double[] {window, burn, flight};
        }
        private double flightDirect(double time, double mu) {
            Orbit there = orbitAt(time);
            double near = there.at(there.anomaly()).length(), flight = 0;
            for (int k = 0; k < 3; k++) {
                double a = (near + target.center(time + flight).subtract(ruler(time + flight).center()).length()) / 2;
                flight = 20 * Math.PI * Math.sqrt(a * a * a / mu);
            }
            return flight;
        }
        private double offDirect(double time, double mu) {
            double flight = flightDirect(time, mu);
            Vec3 across = target.center(time + flight).subtract(ruler(time + flight).center()).scale(-1);
            Orbit there = orbitAt(time);
            Vec3 craft = there.at(there.anomaly());
            return Math.atan2(orbit.normal().dot(craft.cross(across)), craft.dot(across));
        }

        private record Leaving(double time, double flight, Vec3 velocity) {}
        private interface Going { Vec3[] at(double time); }
        private interface Burned { double of(double time, Vec3 excess); }
        @Nullable private Leaving leaving(Going from, double span, Burned first, double wait) {
            double sunMu = system.mu(), targetMu = Gravity.mu(target);
            Vec3[] start = from.at(now);
            double out = (start[0].length() + fromSun(target, now).length()) / 2, half = 20 * Math.PI * Math.sqrt(out * out * out / sunMu);
            int leavings = span > 0 ? 96 : 0, flights = 64;
            Leaving best = null;
            double least = Double.MAX_VALUE;
            for (int i = 0; i <= leavings; i++) {
                double time = now + 20 * LEAD + (leavings == 0 ? 0 : span * i / leavings);
                Vec3[] here = from.at(time);
                Vec3 axis = here[0].cross(here[1]).normalize();
                for (int k = 0; k < flights; k++) {
                    double share = (double) k / (flights - 1), flight = half * (0.05 + 1.45 * share * share);
                    Vec3 there = fromSun(target, time + flight);
                    boolean behind = here[0].cross(there).dot(axis) < 0 && here[0].dot(there) > 0;
                    for (int go = 0; go < (behind ? 2 : 1); go++) {
                        Vec3[] way = lambert(sunMu, here[0], there, flight / 20, go == 0 ? axis : axis.scale(-1));
                        if (way == null) continue;
                        if (way[0].dot(here[0]) < 0 && Orbit.of(sunMu, here[0], way[0]).lowest() < starClear()) continue;
                        double arriving = way[1].subtract(roundSun(target, time + flight)).length();
                        double capture = Math.sqrt(arriving * arriving + 2 * targetMu / wanted) - Math.sqrt(targetMu / wanted);
                        double weighed = first.of(time, way[0].subtract(here[1])) + capture + HOUR * (wait * (time - now) + flight) / 72_000;
                        if (weighed < least) { least = weighed; best = new Leaving(time, flight, way[0]); }
                    }
                }
            }
            return best;
        }

        @Nullable private double[] eject() {
            double mu = orbit.mu(), low = orbit.semiMajorAxis(), speed = Math.sqrt(mu / low);
            double yearHere = yearOf(around), yearThere = yearOf(target);
            double again = target == CelestialBodies.FAR_WORMHOLE ? yearHere : 1 / Math.abs(1 / yearHere - 1 / yearThere);
            Leaving best = leaving(time -> new Vec3[] {fromSun(around, time), roundSun(around, time)}, Math.min(again, 6 * Math.max(yearHere, yearThere)),
                    (time, excess) -> leaves(excess, mu, low, speed), WAIT);
            if (best == null) return null;
            Vec3 way = best.velocity().subtract(roundSun(around, best.time()));
            double excess = way.length(), leave = placeToLeave(best.time(), way);
            if (Double.isNaN(leave)) return null;
            BeyondTheCosmos.LOGGER.info("Transfer to {}: leaving weighed: {} ticks on, {} ticks of flight, {} blocks a second past {}'s pull", target.id(),
                    Math.round(best.time() - now), Math.round(best.flight()), String.format(Locale.ROOT, "%.1f", excess), around.id());
            return new double[] {leave, excess, best.flight()};
        }
        private double leaves(Vec3 excess, double mu, double low, double speed) {
            double across = excess.dot(orbit.normal());
            return Math.sqrt(excess.lengthSqr() - across * across + 2 * mu / low) - speed + Math.abs(across);
        }
        private double placeToLeave(double time, Vec3 way) {
            double mu = orbit.mu(), excess = way.length();
            Vec3 inPlane = way.subtract(orbit.normal().scale(way.dot(orbit.normal())));
            if (inPlane.lengthSqr() < 1.0E-9) return Double.NaN;
            inPlane = inPlane.normalize();
            double anomaly = orbitAt(time).anomaly();
            for (int k = 0; k < 3; k++) {
                double from = orbit.at(anomaly).length(), turn = Math.acos(-1 / (1 + from * excess * excess / mu));
                Vec3 place = inPlane.scale(Math.cos(turn)).subtract(orbit.normal().cross(inPlane).scale(Math.sin(turn)));
                anomaly = Math.atan2(place.dot(orbit.sideways()), place.dot(orbit.periapsis()));
            }
            return time + 20 * orbitAt(time).timeTo(anomaly);
        }

        private Vec3 fromEarth(double time) { return around.center(time).subtract(CelestialBodies.parent(around).center(time)); }
        private Vec3 roundEarth(double time) {
            return around.orbitalVelocity(time).subtract(CelestialBodies.parent(around).orbitalVelocity(time)).scale(20);
        }
        @Nullable private double[] fromMoon() {
            var earth = CelestialBodies.parent(around);
            double mu = orbit.mu(), low = orbit.semiMajorAxis(), speed = Math.sqrt(mu / low), earthMu = Gravity.mu(earth);
            double out = fromEarth(now).length(), time = now + 20 * LEAD, flight;
            Vec3 pastEarth = null;
            if (target == earth) {
                double a = (out + wanted) / 2;
                flight = 20 * Math.PI * Math.sqrt(a * a * a / earthMu);
            } else {
                double month = 20 * 2 * Math.PI * Math.sqrt(out * out * out / earthMu);
                Leaving best = leaving(at -> new Vec3[] {fromSun(earth, at), roundSun(earth, at)}, month, (at, excess) -> {
                    Vec3 past = pastMoon(at, excess, earthMu);
                    return past == null ? Double.POSITIVE_INFINITY : leaves(past, mu, low, speed);
                }, 1);
                if (best == null) return null;
                time = best.time();
                flight = best.flight();
                pastEarth = best.velocity().subtract(roundSun(earth, time));
                BeyondTheCosmos.LOGGER.info("Transfer to {}: leaving weighed: {} ticks on, {} ticks of flight, {} blocks a second past Earth's pull", target.id(),
                        Math.round(time - now), Math.round(flight), String.format(Locale.ROOT, "%.1f", pastEarth.length()));
            }
            double leave = time;
            Vec3 past = null;
            for (int k = 0; k < 2; k++) {
                past = pastEarth == null ? down(leave, earthMu) : pastMoon(leave, pastEarth, earthMu);
                if (past == null) return null;
                leave = placeToLeave(time, past);
                if (Double.isNaN(leave)) return null;
            }
            BeyondTheCosmos.LOGGER.info("Transfer to {}: out of {}'s pull {} ticks on, {} blocks a second past it", target.id(), around.id(),
                    Math.round(leave - now), String.format(Locale.ROOT, "%.1f", past.length()));
            return new double[] {leave, past.length(), flight};
        }
        private Vec3 down(double time, double earthMu) {
            Vec3 from = fromEarth(time), going = roundEarth(time);
            double out = from.length();
            Vec3 round = going.subtract(from.scale(going.dot(from) / (out * out))).normalize();
            return round.scale(Math.sqrt(earthMu * (2 / out - 2 / (out + wanted)))).subtract(going);
        }
        @Nullable private Vec3 pastMoon(double time, Vec3 pastEarth, double earthMu) {
            Vec3 from = fromEarth(time);
            double fast = pastEarth.length(), out = from.length();
            if (fast < 1.0E-6) return null;
            Vec3 way = pastEarth.scale(1 / fast), straight = from.scale(1 / out);
            double sum = Math.sqrt(earthMu / (out * Math.max(1.0E-6, 1 + straight.dot(way))) + fast * fast / 4);
            Vec3 need = way.scale(sum + fast / 2).add(straight.scale(sum - fast / 2));
            if (need.dot(from) < 0 && Orbit.of(earthMu, from, need).lowest() < wanted(CelestialBodies.parent(around))) return null;
            return need.subtract(roundEarth(time));
        }
        @Nullable private double[] halfEllipse() {
            double sunMu = system.mu(), mu = orbit.mu();
            double step = Math.min(yearOf(around), yearOf(target)) / 400, most = 6 * Math.max(yearOf(around), yearOf(target));
            double window = Double.NaN, before = Double.NaN;
            for (double t = now + 20 * LEAD; t < now + most; t += step) {
                double off = offWindow(t, sunMu);
                if (!Double.isNaN(before) && Math.signum(off) != Math.signum(before) && Math.abs(off - before) < 1) {
                    double low = t - step, high = t, atLow = before;
                    for (int i = 0; i < 40; i++) {
                        double middle = (low + high) / 2, atMiddle = offWindow(middle, sunMu);
                        if (Math.signum(atMiddle) == Math.signum(atLow)) { low = middle; atLow = atMiddle; } else high = middle;
                    }
                    window = (low + high) / 2;
                    break;
                }
                before = off;
            }
            if (Double.isNaN(window)) return null;
            double flight = flightRoundSun(window, sunMu);
            double near = fromSun(around, window).length(), far = fromSun(target, window + flight).length();
            Vec3 planet = roundSun(around, window);
            double leaves = Math.sqrt(sunMu * (2 / near - 2 / (near + far))) - planet.length(), excess = Math.abs(leaves);
            Vec3 way = planet.normalize().scale(Math.signum(leaves));
            Vec3 inPlane = way.subtract(orbit.normal().scale(way.dot(orbit.normal())));
            if (inPlane.lengthSqr() < 1.0E-9) return null;
            inPlane = inPlane.normalize();
            double anomaly = orbitAt(window).anomaly();
            for (int k = 0; k < 3; k++) {
                double from = orbit.at(anomaly).length(), turn = Math.acos(-1 / (1 + from * excess * excess / mu));
                Vec3 place = inPlane.scale(Math.cos(turn)).subtract(orbit.normal().cross(inPlane).scale(Math.sin(turn)));
                anomaly = Math.atan2(place.dot(orbit.sideways()), place.dot(orbit.periapsis()));
            }
            return new double[] {window + 20 * orbitAt(window).timeTo(anomaly), excess, flight};
        }
        private double flightRoundSun(double time, double sunMu) {
            double flight = 0;
            for (int k = 0; k < 3; k++) {
                double a = (fromSun(around, time).length() + fromSun(target, time + flight).length()) / 2;
                flight = 20 * Math.PI * Math.sqrt(a * a * a / sunMu);
            }
            return flight;
        }
        private double offWindow(double time, double sunMu) {
            double flight = flightRoundSun(time, sunMu);
            Vec3 planet = fromSun(around, time), there = fromSun(target, time + flight);
            double off = Math.atan2(there.z, there.x) - Math.atan2(-planet.z, -planet.x);
            return off - 2 * Math.PI * Math.rint(off / (2 * Math.PI));
        }
        private double yearOf(CelestialBody body) {
            double out = fromSun(body, now).length();
            return 20 * 2 * Math.PI * Math.sqrt(out * out * out / system.mu());
        }

        @Nullable private Found cruise(boolean soon) {
            double lap = orbit.closed() ? 20 * orbit.period() : 0, yearThere = target == CelestialBodies.FAR_WORMHOLE ? Double.POSITIVE_INFINITY : yearOf(target);
            double span = soon || lap <= 0 ? 0 : Math.min(Math.abs(1 / lap - 1 / yearThere) < 1.0E-12 ? lap : 1 / Math.abs(1 / lap - 1 / yearThere), 3 * Math.max(lap, yearThere));
            Leaving best = leaving(time -> { Orbit there = orbitAt(time); return new Vec3[] {there.at(there.anomaly()), there.velocityAt(there.anomaly())}; },
                    span, (at, excess) -> excess.length(), 1);
            if (best == null) return null;
            double time = best.time();
            Orbit there = orbitAt(time);
            var sun = Gravity.star(system, time);
            Vec3 from = there.at(there.anomaly()), against = there.velocityAt(there.anomaly());
            Vec3 place = sun.center().add(from), going = sun.velocity().scale(20).add(against);
            Vec3 along = against.normalize(), up = from.cross(against).normalize(), out = along.cross(up), burn = best.velocity().subtract(against);
            double[] start = {burn.dot(along), burn.dot(up), burn.dot(out)};
            double step = Math.max(0.3, 0.02 * burn.length());
            BeyondTheCosmos.LOGGER.info("Transfer to {}: leaving weighed: {} ticks on, {} ticks of flight, a burn of {} blocks a second", target.id(),
                    Math.round(time - now), Math.round(best.flight()), String.format(Locale.ROOT, "%.1f", burn.length()));
            Best found = search(start, new double[] {step, step, step},
                    x -> fly(place, going.add(along.scale(x[0])).add(up.scale(x[1])).add(out.scale(x[2])), time, best.flight(), 1.5 * best.flight()), x -> 0);
            var flight = found.flight();
            return new Found(Kind.DIRECT, time, found.x()[0], found.x()[1], found.x()[2], null, 0, flight.path(), flight.when(), flight.at(), flight.velocity(), flight.closest(), wanted, tried);
        }

        private Found correct(Flight coasting) {
            double time = now + 20 * LEAD;
            if (miss(coasting) < 0.03)
                return new Found(Kind.CORRECT, time, 0, 0, 0, null, 0, coasting.path(), coasting.when(), coasting.at(), coasting.velocity(), coasting.closest(), wanted, tried);
            var ruler = Gravity.ruler(lead.at(), time);
            Vec3 from = lead.at().subtract(ruler.center()), against = lead.velocity().subtract(ruler.velocity().scale(20));
            Vec3 along = against.normalize(), up = from.cross(against).normalize(), out = along.cross(up);
            double step = Math.max(0.3, 0.004 * against.length()), flight = coasting.when() - time;
            boolean flat = tilted(target) && around != null && around != target;
            Trial trial = x -> fly(lead.at(), lead.velocity().add(along.scale(x[0])).add(up.scale(flat ? 0 : x[1])).add(out.scale(x[2])), time, flight, Double.POSITIVE_INFINITY);
            Vec3 axis = turn(coasting);
            double[] slope = new double[3];
            double most = 0.5 * Math.max(Math.abs(wanted - coasting.closest()), 0.03 * wanted);
            for (int k = 0; k < 3; k++) {
                double by = step, moved = 0;
                for (int go = 0; go < 5; go++) {
                    double[] x = new double[3];
                    x[k] = by;
                    moved = pass(trial.fly(x), axis) - coasting.closest();
                    if (Math.abs(moved) <= most) break;
                    by /= 10;
                }
                slope[k] = moved / by;
            }
            double steep = Math.sqrt(slope[0] * slope[0] + slope[1] * slope[1] + slope[2] * slope[2]);
            Found found = null;
            if (steep > 1.0E-9 && Math.abs(wanted - coasting.closest()) / steep < 2000) {
                for (int k = 0; k < 3; k++) slope[k] /= steep;
                found = better(found, trim(lined(new Best(new double[3], coasting), slope, (wanted - coasting.closest()) / steep, trial), time));
                BeyondTheCosmos.LOGGER.info("Transfer to {}: trimmed along the steepest way from a pass {} blocks from its middle to one {} from it ({} wanted) with {} blocks a second, {} flights so far",
                        target.id(), Math.round(coasting.closest()), Math.round(found.closest()), Math.round(wanted), String.format(Locale.ROOT, "%.1f", burned(found)), tried);
            }
            boolean enough = found != null && (flat ? found.closest() <= 1.5 * nearEnough(found.when()) : miss(found.closest()) < 0.03);
            if (!enough || burned(found) > BIG)
                found = better(found, trim(search(new double[3], new double[] {step, flat ? 0 : step, step}, trial, x -> Math.sqrt(x[0] * x[0] + x[1] * x[1] + x[2] * x[2]) / 20), time));
            return found;
        }
        private Found trim(Best best, double time) {
            var found = best.flight();
            return new Found(Kind.CORRECT, time, best.x()[0], best.x()[1], best.x()[2], null, 0, found.path(), found.when(), found.at(), found.velocity(), found.closest(), wanted, tried);
        }

        private static final double BIG = 5;
        private static double burned(Found found) {
            return Math.sqrt(found.prograde() * found.prograde() + found.normal() * found.normal() + found.radial() * found.radial());
        }
        private double cost(Found found) {
            if (through) return burned(found);
            double speed = found.velocity().subtract(target.orbitalVelocity(found.when()).scale(20)).length();
            return burned(found) + Math.max(0, speed - Math.sqrt(Gravity.mu(target) / Math.max(1, found.closest())));
        }
        @Nullable private Found better(@Nullable Found one, @Nullable Found other) {
            if (one == null || other == null) return one == null ? other : one;
            boolean first = miss(one.closest()) < 0.03, second = miss(other.closest()) < 0.03;
            if (first && second) return cost(one) <= cost(other) ? one : other;
            if (first != second) return first ? one : other;
            return miss(one.closest()) <= miss(other.closest()) ? one : other;
        }
    }

    private TransferPlanner() {}
}
