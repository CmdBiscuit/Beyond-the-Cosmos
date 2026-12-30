package com.beyondthecosmos.space;

import java.util.ArrayDeque;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.world.phys.Vec3;

/** A path through true space by the space clock. */
public final class Rail {
    public record Knot(double time, Vec3 place, Vec3 velocity) {}
    public static final int STEPS = 400;
    private static final double SHORTEST = 1, LONGEST = 200_000;
    private static final int KEPT = 64;

    private final ArrayDeque<Knot> knots = new ArrayDeque<>();
    private final double dayAhead;
    private Knot last;
    private Conic conic;
    private Knot looked;
    public static volatile boolean conics = true;
    private double answeredFor = Double.NaN;
    private Knot answered;
    private static final int MOST_KNOTS = 20_000;
    private double low = Double.POSITIVE_INFINITY;
    private CelestialBody lowWorld;
    private long steps;

    public Rail(double time, Vec3 place, Vec3 velocity, double dayAhead) {
        this.dayAhead = dayAhead;
        last = new Knot(time, place, velocity);
        knots.add(last);
    }
    public double dayAhead() { return dayAhead; }
    public synchronized long steps() { return steps; }

    public static double round(Vec3 place, double spaceTime) {
        return bySpaceClock(spaceTime, 0, () -> {
            var ruler = Gravity.ruler(place, spaceTime);
            double distance = Math.max(1, ruler.center().distanceTo(place));
            return 20 * 2 * Math.PI * Math.sqrt(distance * distance * distance / ruler.mu());
        });
    }

    private static <T> T bySpaceClock(double spaceTime, double dayAhead, Supplier<T> work) {
        return SpaceTime.bySpaceClock(() -> CelestialBodies.atDayTime(spaceTime, CelestialBodies.dayAlong(dayAhead, spaceTime), work));
    }
    private Vec3 pull(Vec3 place, Vec3 velocity, double time) {
        return bySpaceClock(time, dayAhead, () -> Gravity.at(place, velocity, time));
    }
    private Vec3 pullUnder(Vec3 place, Vec3 velocity, double time, CelestialBody rules, boolean alone) {
        return bySpaceClock(time, dayAhead, () -> {
            var ruler = Gravity.ruler(place, time);
            return ruler.body() != rules || ruler.alone(place) != alone ? null : ruler.pull(place, velocity, time);
        });
    }

    private void step() {
        Knot from = last;
        double h = Math.clamp(round(from.place, from.time) / STEPS, SHORTEST, LONGEST);
        var ruler = rulerAt(from.place, from.time);
        CelestialBody rules = ruler.body();
        boolean alone = ruler.alone(from.place);
        CelestialBody planet = CelestialBodies.planetMoon(rules) ? CelestialBodies.parent(rules) : rules;
        var passed = passed(planet, from.place);
        if (!passed.isEmpty() && h > SHORTEST) h = Math.max(SHORTEST, Math.min(h, clearOf(from, passed)));
        Knot to = h > SHORTEST ? stepped(from, h, rules, alone) : stepped(from, h);
        if (to == null) {
            double within = 0, past = h;
            while (past - within > SHORTEST) {
                double middle = (within + past) / 2;
                if (stepped(from, middle, rules, alone) != null) within = middle; else past = middle;
            }
            h = Math.max(within, SHORTEST);
            to = stepped(from, h);
        }
        last = to;
        knots.add(last);
        steps++;
        if (low == Double.POSITIVE_INFINITY)
            for (int i = 1; i <= 4 && low == Double.POSITIVE_INFINITY; i++) {
                double time = from.time + h * i / 4;
                CelestialBody world = lowWorld(between(from, last, time), time);
                if (world != null) { low = time; lowWorld = world; }
            }
    }
    private static List<CelestialBody> passed(CelestialBody planet, Vec3 place) {
        if (planet == CelestialBodies.SATURN) return SATURN_PASSED;
        if (planet == CelestialBodies.JUPITER) return CelestialBodies.JUPITER_MOONS;
        if (Gargantua.holds(place)) return GARGANTUA_PASSED;
        return List.of();
    }
    private static final List<CelestialBody> SATURN_PASSED = Stream.concat(CelestialBodies.SATURN_MOONS.stream(),
            Stream.of(CelestialBodies.WORMHOLE)).toList();
    private static final List<CelestialBody> GARGANTUA_PASSED = Stream.concat(CelestialBodies.GARGANTUA_PLANETS.stream(),
            Stream.of(CelestialBodies.FAR_WORMHOLE)).toList();
    public static final double MOUTH_CATCH = 2 * Gargantua.MOUTH_RADIUS;
    public static final double GARGANTUA_CATCH = 1.5 * Gargantua.HORIZON;
    private double clearOf(Knot from, List<CelestialBody> passed) {
        return bySpaceClock(from.time, dayAhead, () -> {
            double most = LONGEST;
            for (var moon : passed) {
                double apart = moon.center(from.time).distanceTo(from.place);
                double speed = Math.max(1, from.velocity.subtract(moon.orbitalVelocity(from.time).scale(20)).length());
                most = Math.min(most, 20 * 0.05 * apart / speed);
            }
            return most;
        });
    }
    private Gravity.Ruler rulerAt(Vec3 place, double time) {
        return bySpaceClock(time, dayAhead, () -> Gravity.ruler(place, time));
    }
    private Knot stepped(Knot from, double h) {
        double dt = h / 20;
        Vec3 p = from.place, v = from.velocity;
        Vec3 a1 = pull(p, v, from.time);
        Vec3 p2 = p.add(v.scale(dt / 2)), v2 = v.add(a1.scale(dt / 2));
        Vec3 a2 = pull(p2, v2, from.time + h / 2);
        Vec3 p3 = p.add(v2.scale(dt / 2)), v3 = v.add(a2.scale(dt / 2));
        Vec3 a3 = pull(p3, v3, from.time + h / 2);
        Vec3 p4 = p.add(v3.scale(dt)), v4 = v.add(a3.scale(dt));
        Vec3 a4 = pull(p4, v4, from.time + h);
        Vec3 place = p.add(v.add(v2.scale(2)).add(v3.scale(2)).add(v4).scale(dt / 6));
        Vec3 velocity = v.add(a1.add(a2.scale(2)).add(a3.scale(2)).add(a4).scale(dt / 6));
        return new Knot(from.time + h, place, velocity);
    }
    private Knot stepped(Knot from, double h, CelestialBody rules, boolean alone) {
        double dt = h / 20;
        Vec3 p = from.place, v = from.velocity;
        Vec3 a1 = pullUnder(p, v, from.time, rules, alone);
        if (a1 == null) return null;
        Vec3 p2 = p.add(v.scale(dt / 2)), v2 = v.add(a1.scale(dt / 2));
        Vec3 a2 = pullUnder(p2, v2, from.time + h / 2, rules, alone);
        if (a2 == null) return null;
        Vec3 p3 = p.add(v2.scale(dt / 2)), v3 = v.add(a2.scale(dt / 2));
        Vec3 a3 = pullUnder(p3, v3, from.time + h / 2, rules, alone);
        if (a3 == null) return null;
        Vec3 p4 = p.add(v3.scale(dt)), v4 = v.add(a3.scale(dt));
        Vec3 a4 = pullUnder(p4, v4, from.time + h, rules, alone);
        if (a4 == null) return null;
        Vec3 place = p.add(v.add(v2.scale(2)).add(v3.scale(2)).add(v4).scale(dt / 6));
        Vec3 velocity = v.add(a1.add(a2.scale(2)).add(a3.scale(2)).add(a4).scale(dt / 6));
        var there = rulerAt(place, from.time + h);
        return there.body() != rules || there.alone(place) != alone ? null : new Knot(from.time + h, place, velocity);
    }
    private CelestialBody lowWorld(Vec3 place, double time) {
        return bySpaceClock(time, dayAhead, () -> {
            StarSystem system = StarSystem.of(place);
            for (var world : CelestialBodies.VISIBLE) {
                if (!system.has(world)) continue;
                Vec3 center = world.center(time);
                if (CelestialBodies.wormhole(world)) { if (Gargantua.inMouth(center, place, MOUTH_CATCH - Gargantua.MOUTH_RADIUS)) return world; continue; }
                if (world == CelestialBodies.GARGANTUA) {
                    if (center.distanceToSqr(place) <= GARGANTUA_CATCH * GARGANTUA_CATCH || GargantuaHazards.inDisk(place) > 0) return world;
                    continue;
                }
                if (center.distanceToSqr(place) > 16 * world.halfSize() * world.halfSize()) continue;
                if (world.distanceToSurface(place, time) <= world.entryClearance()) return world;
                if (Atmosphere.inAir(world, place, time)) return world;
            }
            return null;
        });
    }

    private static Vec3 between(Knot from, Knot to, double time) {
        double h = to.time - from.time, u = (time - from.time) / h, s = h / 20;
        double u2 = u * u, u3 = u2 * u;
        return from.place.scale(2 * u3 - 3 * u2 + 1).add(from.velocity.scale((u3 - 2 * u2 + u) * s))
                .add(to.place.scale(-2 * u3 + 3 * u2)).add(to.velocity.scale((u3 - u2) * s));
    }
    private static Vec3 speedBetween(Knot from, Knot to, double time) {
        double h = to.time - from.time, u = (time - from.time) / h, s = h / 20;
        double u2 = u * u;
        return from.place.scale((6 * u2 - 6 * u) / s).add(from.velocity.scale(3 * u2 - 4 * u + 1))
                .add(to.place.scale((-6 * u2 + 6 * u) / s)).add(to.velocity.scale(3 * u2 - 2 * u));
    }

    public synchronized void ahead(double time) { ahead(time, Integer.MAX_VALUE); }
    public synchronized void ahead(double time, int most) {
        look();
        boolean looking = most != Integer.MAX_VALUE;
        while (conic == null && last.time < time && most-- > 0 && !(looking && knots.size() >= MOST_KNOTS)) {
            step();
            look();
        }
    }
    private void look() {
        if (conic != null || looked == last || !conics) return;
        looked = last;
        conic = Conic.of(last, dayAhead);
    }
    public synchronized double worked() {
        look();
        return conic != null ? Double.POSITIVE_INFINITY : last.time;
    }
    public synchronized boolean ellipse() { look(); return conic != null; }
    private Knot onEllipse(double time) {
        ahead(time);
        if (conic == null || time < conic.since && knots.size() > 1) return null;
        if (time != answeredFor) { answered = conic.at(time, dayAhead); answeredFor = time; }
        return answered;
    }
    private Knot[] round(double time) {
        ahead(time);
        if (knots.size() == 1) step();
        if (knots.size() > 2 * MOST_KNOTS) forget(time - 4_000);
        Knot before = null;
        for (var it = knots.descendingIterator(); it.hasNext(); ) {
            Knot knot = it.next();
            if (knot.time <= time && before != null) return new Knot[] {knot, before};
            before = knot;
        }
        var first = knots.iterator();
        return new Knot[] {first.next(), first.next()};
    }
    public synchronized Vec3 place(double time) {
        Knot on = onEllipse(time);
        if (on != null) return on.place;
        Knot[] round = round(time);
        return between(round[0], round[1], time);
    }
    public synchronized Vec3 velocity(double time) {
        Knot on = onEllipse(time);
        if (on != null) return on.velocity;
        Knot[] round = round(time);
        return speedBetween(round[0], round[1], time);
    }
    public synchronized Vec3 acceleration(double time) {
        Knot on = onEllipse(time);
        if (on != null) return pull(on.place, on.velocity, time);
        Knot[] round = round(time);
        return pull(between(round[0], round[1], time), speedBetween(round[0], round[1], time), time);
    }
    public synchronized Knot knot(double time) {
        if (onEllipse(time) != null) return last;
        return round(time)[0];
    }
    public synchronized Knot first() { return knots.getFirst(); }
    public synchronized void forget(double time) {
        if (conic != null && time > conic.since + 40) {
            if (knots.size() > 1) { knots.clear(); knots.add(last); }
            return;
        }
        while (knots.size() > KEPT) {
            var first = knots.iterator();
            first.next();
            if (first.next().time >= time) break;
            knots.removeFirst();
        }
    }

    public synchronized double low() { return low; }
    public synchronized CelestialBody lowWorld() { return lowWorld; }

    private static final class Conic {
        final CelestialBody body;
        final double since;
        final Vec3 r0, w0;
        final double mu, a, n, distance0, sigma0;

        private Conic(CelestialBody body, double since, Vec3 r0, Vec3 w0, double mu, double a) {
            this.body = body;
            this.since = since;
            this.r0 = r0;
            this.w0 = w0;
            this.mu = mu;
            this.a = a;
            n = Math.sqrt(mu / (a * a * a));
            distance0 = r0.length();
            sigma0 = r0.dot(w0) / Math.sqrt(mu);
        }

        static Conic of(Knot from, double dayAhead) {
            return bySpaceClock(from.time, dayAhead, () -> {
                var ruler = Gravity.ruler(from.place, from.time);
                CelestialBody body = ruler.body();
                if (body == null) return null;
                Vec3 r = from.place.subtract(ruler.center()), w = from.velocity.subtract(ruler.velocity().scale(20));
                double mu = ruler.mu(), distance = r.length(), energy = w.lengthSqr() / 2 - mu / Math.max(1, distance);
                if (energy >= 0) return null;
                double a = -mu / (2 * energy), e = Math.sqrt(Math.max(0, 1 - r.cross(w).lengthSqr() / (mu * a)));
                double highest = a * (1 + e), lowest = a * (1 - e);
                if (highest > 0.95 * ruler.near()) return null;
                if (body == CelestialBodies.EARTH) {
                    double moon = CelestialBodies.MOON.center(from.time).distanceTo(ruler.center()), reach = 1.1 * Gravity.moonReach(from.time);
                    if (highest > moon - reach && lowest < moon + reach) return null;
                }
                for (var moon : CelestialBodies.moonsOf(body)) {
                    MoonOrbit orbit = CelestialBodies.moonOrbit(moon.id());
                    if (orbit == null) continue;
                    double reach = 1.1 * orbit.reach(moon);
                    if (highest > orbit.nearest() - reach && lowest < orbit.farthest() + reach) return null;
                }
                if (body == CelestialBodies.SATURN && highest > Gargantua.NEAR_MOUTH_OUT - 2 * MOUTH_CATCH && lowest < Gargantua.NEAR_MOUTH_OUT + 2 * MOUTH_CATCH) return null;
                double over = body.entryClearance();
                for (var kind : Atmosphere.KINDS) if (kind.body() == body) over = Math.max(over, Atmosphere.top(kind));
                double floor = PlanetShape.round() ? body.halfSize() + over : Math.sqrt(3) * (body.halfSize() + Math.max(over, body.carryReach()));
                if (lowest < floor + 16) return null;
                return new Conic(body, from.time, r, w, mu, a);
            });
        }

        Knot at(double time, double dayAhead) {
            double turn = n * (time - since) / 20, m = turn - 2 * Math.PI * Math.floor(turn / (2 * Math.PI));
            double c1 = 1 - distance0 / a, c2 = sigma0 / Math.sqrt(a);
            double low = 0, high = 2 * Math.PI, e = m;
            for (int i = 0; i < 60; i++) {
                double sin = Math.sin(e), cos = Math.cos(e), f = e - c1 * sin + c2 * (1 - cos) - m;
                if (Math.abs(f) < 1.0E-14) break;
                if (f > 0) high = e; else low = e;
                double next = e - f / (1 - c1 * cos + c2 * sin);
                e = next > low && next < high ? next : (low + high) / 2;
            }
            double sin = Math.sin(e), cos = Math.cos(e), seconds = m / n;
            double distance = a * (1 - c1 * cos + c2 * sin);
            double f = 1 - a / distance0 * (1 - cos), g = seconds - (e - sin) / n;
            double fDot = -Math.sqrt(mu * a) / (distance * distance0) * sin, gDot = 1 - a / distance * (1 - cos);
            Vec3 r = r0.scale(f).add(w0.scale(g)), w = r0.scale(fDot).add(w0.scale(gDot));
            return bySpaceClock(time, dayAhead, () -> new Knot(time, body.center(time).add(r), body.orbitalVelocity(time).scale(20).add(w)));
        }
    }
}
