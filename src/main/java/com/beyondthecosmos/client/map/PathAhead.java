package com.beyondthecosmos.client.map;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.JupiterOrbit;
import com.beyondthecosmos.space.MarsOrbit;
import com.beyondthecosmos.space.Orbit;
import com.beyondthecosmos.space.SaturnOrbit;
import com.beyondthecosmos.space.SpaceTime;
import com.beyondthecosmos.space.StarSystem;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Where something in space goes from here with no engine, for the map. */
final class PathAhead {
    record Point(Vec3 at, Vec3 velocity, double clock, @Nullable CelestialBody body) {
        double time() { return SpaceTime.game(clock); }
    }
    enum Ending { GOING, GROUND, THROUGH, SUN, FAR }

    private final List<Point> points = new ArrayList<>();
    private Vec3 at, velocity;
    private double time;
    private final double end;
    private final double begun;
    private Ending ending = Ending.GOING;
    @Nullable private CelestialBody landed;
    private boolean done;

    PathAhead(Vec3 at, Vec3 velocity, double time) {
        double clock = SpaceTime.at(time);
        this.at = at; this.velocity = velocity; this.time = clock; this.begun = clock;
        this.system = StarSystem.of(at);
        this.end = clock + (system == StarSystem.GARGANTUA ? CelestialBodies.THELEME_ORBIT.period() / 2 : MarsOrbit.earthYear());
        this.mostStep = Math.max(MOST_STEP, (system == StarSystem.GARGANTUA ? CelestialBodies.PANURGE_ORBIT.period() : MarsOrbit.earthYear()) / 20.0 / 256);
        points.add(new Point(at, velocity, clock, Gravity.ruler(at, time).body()));
    }
    private final StarSystem system;

    boolean done() { return done; }
    String stretches() {
        var out = new StringBuilder();
        int from = 0;
        for (int i = 1; i <= points.size(); i++) {
            if (i < points.size() && points.get(i).body() == points.get(from).body()) continue;
            var body = points.get(from).body();
            if (out.length() > 0) out.append(", ");
            out.append(body == null ? system.starName() : body.id()).append(' ').append(i - from).append(" pts ")
                    .append(String.format(Locale.ROOT, "%.1f h", (points.get(i - 1).clock() - points.get(from).clock()) / 72_000));
            from = i;
        }
        return out.toString();
    }
    double begun() { return SpaceTime.game(begun); }
    List<Point> points() { return points; }
    Ending ending() { return ending; }
    @Nullable CelestialBody landed() { return landed; }

    void advance(int steps) {
        var level = Minecraft.getInstance().level;
        double game = level == null ? 0 : level.getGameTime(), clock = SpaceTime.at(game), day = CelestialBodies.dayTime(game);
        SpaceTime.bySpaceClock(() -> CelestialBodies.atDayTime(clock, day, () -> {
            CelestialBody.remembering(() -> { for (int i = 0; i < steps && !done; i++) step(); });
            return null;
        }));
    }

    void advanceBy(int steps, double dayAhead) {
        SpaceTime.bySpaceClock(() -> CelestialBodies.atDayTime(0, dayAhead, () -> {
            CelestialBody.remembering(() -> { for (int i = 0; i < steps && !done; i++) step(); });
            return null;
        }));
    }

    private static final double SHARE = 0.05;
    private static final double MOST_STEP = 120;
    private final double mostStep;

    private static final List<CelestialBody> SOLS = CelestialBodies.VISIBLE.stream().filter(StarSystem.SOL::has).toList(),
            NO_MOONS = SOLS.stream().filter(body -> !CelestialBodies.planetMoon(body) && body != CelestialBodies.WORMHOLE).toList(),
            WITH_SATURNS = SOLS.stream().filter(body -> !CelestialBodies.jupiterMoon(body)).toList(),
            WITH_JUPITERS = SOLS.stream().filter(body -> !CelestialBodies.saturnMoon(body) && body != CelestialBodies.WORMHOLE).toList();
    private static final double JUPITERS_SPAN = JupiterOrbit.JUPITER_ECCENTRICITY + Gravity.FAR * Gravity.JUPITER_HILL + 0.01,
            SATURNS_SPAN = SaturnOrbit.SATURN_ECCENTRICITY + Gravity.FAR * Gravity.SATURN_HILL + 0.01;
    private static final List<CelestialBody> GARGANTUAS = CelestialBodies.VISIBLE.stream()
            .filter(body -> body != CelestialBodies.GARGANTUA && StarSystem.GARGANTUA.has(body)).toList();
    private static List<CelestialBody> minded(Vec3 at, double time) {
        if (Gargantua.holds(at)) return GARGANTUAS;
        double fromSun = CelestialBodies.sunPosition(time).distanceTo(at);
        boolean jupiters = within(CelestialBodies.JUPITER, JupiterOrbit.jupiterRadius(), JUPITERS_SPAN, fromSun, at, time),
                saturns = within(CelestialBodies.SATURN, SaturnOrbit.saturnRadius(), SATURNS_SPAN, fromSun, at, time);
        return jupiters ? saturns ? SOLS : WITH_JUPITERS : saturns ? WITH_SATURNS : NO_MOONS;
    }
    private static boolean within(CelestialBody giant, double radius, double span, double fromSun, Vec3 at, double time) {
        if (Math.abs(fromSun - radius) > span * radius) return false;
        double far = Gravity.far(giant, time);
        return giant.center(time).distanceToSqr(at) < far * far;
    }

    @Nullable private Gravity.Ruler found;
    private Vec3 foundAt;
    private double foundTime;

    private void step() {
        var ruler = found != null && foundAt == at && foundTime == time ? found : Gravity.ruler(at, time);
        double r = Math.max(1, ruler.center().distanceTo(at));
        double seconds = SHARE * Math.sqrt(r * r * r / ruler.mu());
        double speed = velocity.length();
        if (speed > 1.0E-6) {
            seconds = Math.min(seconds, SHARE * system.star(time).distanceTo(at) / speed);
            for (var body : minded(at, time)) seconds = Math.min(seconds, SHARE * body.center(time).distanceTo(at) / speed);
        }
        Vec3 pull = Gravity.at(at, velocity, time);
        seconds = Math.min(seconds, SHARE * Math.max(speed, 1) / Math.max(pull.length(), 1.0E-9));
        if (ruler.body() != null && CelestialBodies.giant(ruler.body()) && r > ruler.near())
            seconds = Math.min(seconds, (ruler.far() - ruler.near()) / (48 * Math.max(velocity.subtract(ruler.velocity().scale(20)).length(), 1)));
        seconds = Math.clamp(seconds, 0.05, mostStep);
        CelestialBody ruling = ruler.body();
        boolean alone = ruler.alone(at);
        Vec3[] to = seconds > 0.05 ? stepped(seconds, pull, ruling, alone) : stepped(seconds, pull);
        if (to == null) {
            double within = 0, past = seconds;
            while (past - within > 0.05) {
                double middle = (within + past) / 2;
                if (stepped(middle, pull, ruling, alone) != null) within = middle; else past = middle;
            }
            seconds = Math.max(within, 0.05);
            to = stepped(seconds, pull);
        }
        at = to[0];
        velocity = to[1];
        time += 20 * seconds;
        var rulerThere = Gravity.ruler(at, time);
        found = rulerThere; foundAt = at; foundTime = time;
        CelestialBody rules = rulerThere.body();
        points.add(new Point(at, velocity, time, rules));
        for (var body : minded(at, time)) {
            if (CelestialBodies.wormhole(body)) {
                if (Gargantua.inMouth(body.center(time), at, 0)) { done = true; ending = Ending.THROUGH; landed = body; return; }
                continue;
            }
            if (body.center(time).distanceTo(at) < body.halfSize()) { done = true; ending = Ending.GROUND; landed = body; return; }
        }
        Vec3 sunward = system.star(time).subtract(at);
        double fromSun = sunward.length();
        Vec3 outward = rules == null ? sunward.scale(-1) : at.subtract(rules.center(time));
        double out = outward.length();
        boolean counted = true;
        if (rules != null) {
            double s = Math.clamp((out - rulerThere.near()) / (rulerThere.far() - rulerThere.near()), 0, 1);
            double well = -rulerThere.mu() / Math.max(1, out) + rulerThere.mu() / rulerThere.far() * s * s * (3 - 2 * s);
            counted = velocity.subtract(rulerThere.velocity().scale(20)).lengthSqr() / 2 + well < 0;
        }
        if (!counted) {
            ruledBy = rules;
            round = null;
            swept = 0;
        } else if (rules == ruledBy && round != null && out > 1) {
            Vec3 now = outward.scale(1 / out);
            swept += Math.acos(Math.clamp(now.dot(round), -1, 1));
            round = now;
        } else {
            ruledBy = rules;
            round = out > 1 ? outward.scale(1 / out) : null;
            swept = 0;
        }
        if (fromSun < system.starRadius()) { done = true; ending = Ending.SUN; }
        else if (fromSun > (system == StarSystem.GARGANTUA ? FARTHEST_GARGANTUA : FARTHEST)) { done = true; ending = Ending.FAR; }
        else if (time >= end || points.size() > 8_000 || swept > LAP) done = true;
    }
    private Vec3[] stepped(double seconds, Vec3 pull) {
        Vec3 a1 = pull;
        Vec3 p2 = at.add(velocity.scale(seconds / 2)), v2 = velocity.add(a1.scale(seconds / 2));
        Vec3 a2 = Gravity.at(p2, v2, time + 10 * seconds);
        Vec3 p3 = at.add(v2.scale(seconds / 2)), v3 = velocity.add(a2.scale(seconds / 2));
        Vec3 a3 = Gravity.at(p3, v3, time + 10 * seconds);
        Vec3 p4 = at.add(v3.scale(seconds)), v4 = velocity.add(a3.scale(seconds));
        Vec3 a4 = Gravity.at(p4, v4, time + 20 * seconds);
        return new Vec3[] {at.add(velocity.add(v2.scale(2)).add(v3.scale(2)).add(v4).scale(seconds / 6)),
                velocity.add(a1.add(a2.scale(2)).add(a3.scale(2)).add(a4).scale(seconds / 6))};
    }
    @Nullable private Vec3[] stepped(double seconds, Vec3 pull, @Nullable CelestialBody rules, boolean alone) {
        Vec3 a1 = pull;
        Vec3 p2 = at.add(velocity.scale(seconds / 2)), v2 = velocity.add(a1.scale(seconds / 2));
        Vec3 a2 = pullUnder(p2, v2, time + 10 * seconds, rules, alone);
        if (a2 == null) return null;
        Vec3 p3 = at.add(v2.scale(seconds / 2)), v3 = velocity.add(a2.scale(seconds / 2));
        Vec3 a3 = pullUnder(p3, v3, time + 10 * seconds, rules, alone);
        if (a3 == null) return null;
        Vec3 p4 = at.add(v3.scale(seconds)), v4 = velocity.add(a3.scale(seconds));
        Vec3 a4 = pullUnder(p4, v4, time + 20 * seconds, rules, alone);
        if (a4 == null) return null;
        Vec3 end = at.add(velocity.add(v2.scale(2)).add(v3.scale(2)).add(v4).scale(seconds / 6));
        var there = Gravity.ruler(end, time + 20 * seconds);
        if (there.body() != rules || there.alone(end) != alone) return null;
        return new Vec3[] {end, velocity.add(a1.add(a2.scale(2)).add(a3.scale(2)).add(a4).scale(seconds / 6))};
    }
    @Nullable private static Vec3 pullUnder(Vec3 place, Vec3 velocity, double time, @Nullable CelestialBody rules, boolean alone) {
        var ruler = Gravity.ruler(place, time);
        return ruler.body() != rules || ruler.alone(place) != alone ? null : ruler.pull(place, velocity, time);
    }
    private static final double FARTHEST = 1.05 * SaturnOrbit.saturnRadius()
            * (1 + SaturnOrbit.SATURN_ECCENTRICITY + Gravity.FAR * Gravity.SATURN_HILL);
    private static final double FARTHEST_GARGANTUA = 1.05 * (CelestialBodies.THELEME_ORBIT.farthest() + CelestialBodies.THELEME_ORBIT.reach(CelestialBodies.THELEME));
    private static final double LAP = 2 * Math.PI * 1.02;
    @Nullable private CelestialBody ruledBy;
    @Nullable private Vec3 round;
    private double swept;

    @Nullable Point at(double gameTime) {
        double when = SpaceTime.at(gameTime);
        if (points.isEmpty() || when < points.get(0).clock() || when > points.get(points.size() - 1).clock()) return null;
        int low = 0, high = points.size() - 1;
        while (high - low > 1) {
            int middle = (low + high) >>> 1;
            if (points.get(middle).clock() <= when) low = middle; else high = middle;
        }
        Point a = points.get(low), b = points.get(high);
        if (b.clock() == a.clock()) return new Point(a.at(), a.velocity(), when, a.body());
        double s = (when - a.clock()) / (b.clock() - a.clock()), span = (b.clock() - a.clock()) / 20;
        double s2 = s * s, s3 = s2 * s;
        Vec3 at = a.at().scale(2 * s3 - 3 * s2 + 1).add(a.velocity().scale(span * (s3 - 2 * s2 + s)))
                .add(b.at().scale(-2 * s3 + 3 * s2)).add(b.velocity().scale(span * (s3 - s2)));
        Vec3 velocity = a.at().scale((6 * s2 - 6 * s) / span).add(a.velocity().scale(3 * s2 - 4 * s + 1))
                .add(b.at().scale((-6 * s2 + 6 * s) / span)).add(b.velocity().scale(3 * s2 - 2 * s));
        return new Point(at, velocity, when, a.body());
    }

    record Summary(double leaving, @Nullable CelestialBody next, @Nullable Orbit nextOrbit, @Nullable CelestialBody passes,
                   double passHeight, double passTime) {}
    Summary summary() {
        if (points.isEmpty()) return new Summary(Double.NaN, null, null, null, Double.NaN, Double.NaN);
        var first = points.get(0).body();
        double leaving = Double.NaN;
        CelestialBody next = null;
        Orbit nextOrbit = null;
        int from = -1;
        for (int i = 1; i < points.size(); i++) {
            if (points.get(i).body() != first) {
                var point = points.get(i);
                leaving = point.time();
                next = point.body();
                var ruler = next == null ? Gravity.star(system, point.time()) : Gravity.of(next, point.time());
                nextOrbit = Orbit.of(ruler.mu(), point.at().subtract(ruler.center()), point.velocity().subtract(ruler.velocity().scale(20)));
                from = i;
                break;
            }
        }
        CelestialBody passes = null;
        double nearest = Double.POSITIVE_INFINITY, when = Double.NaN;
        if (from >= 0) {
            for (int i = from; i < points.size(); i++) {
                var point = points.get(i);
                if (point.body() == null) continue;
                double height = point.body().center(point.time()).distanceTo(point.at()) - point.body().halfSize();
                if (passes != null && passes != point.body()) continue;
                if (height < nearest) { nearest = height; when = point.time(); passes = point.body(); }
            }
        }
        return new Summary(leaving, next, nextOrbit, passes, nearest, when);
    }
}
