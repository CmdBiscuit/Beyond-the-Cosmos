package com.beyondthecosmos.space;

import java.util.List;
import java.util.function.DoubleFunction;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

public final class Gravity {
    public static double surfaceGravity(CelestialBody body) {
        if (body.id().startsWith(Belt.ID)) return 1.0E-6;
        return switch (body.id()) {
            case "earth" -> 11.0;
            case "moon" -> 1.82;
            case "mars" -> 4.17;
            case "venus" -> 9.94;
            case "jupiter", "saturn" -> 11.0 * CelestialBodies.giantSpaceGravity(body);
            case "ceres", "vesta", "pallas", "hygiea" -> 11.0 * CelestialBodies.beltGravity(body);
            case "titan", "rhea", "iapetus", "dione" -> 11.0 * CelestialBodies.moonGravity(body);
            case "io", "europa", "ganymede", "callisto" -> 11.0 * CelestialBodies.moonGravity(body);
            case "gargantua" -> Gargantua.MU / (Gargantua.HORIZON * Gargantua.HORIZON);
            case "pantagruel", "panurge", "theleme" -> 11.0 * CelestialBodies.gargantuaPlanetGravity(body);
            case "wormhole", "far_wormhole" -> 1.0E-6;
            default -> 4.15;
        };
    }
    public static double mu(CelestialBody body) {
        double size = body.halfSize();
        return surfaceGravity(body) * size * size;
    }
    public static final double SUN_STRENGTH = 3.5;
    public static double sunMu() { return SUN_STRENGTH * mu(CelestialBodies.EARTH); }

    public static long periodTicks(double a, double mu) { return Math.round(20 * 2 * Math.PI * Math.sqrt(a * a * a / mu)); }

    public static final List<CelestialBody> PLANETS = List.of(CelestialBodies.EARTH, CelestialBodies.VENUS, CelestialBodies.MARS, CelestialBodies.MERCURY,
            CelestialBodies.JUPITER, CelestialBodies.CERES, CelestialBodies.VESTA, CelestialBodies.PALLAS, CelestialBodies.HYGIEA,
            CelestialBodies.SATURN);
    public static final double SATURN_HILL = 0.2035;
    public static final double JUPITER_HILL = 0.534;
    public static final double NEAR = 0.65, FAR = 0.9;
    public static double hill(CelestialBody planet) {
        if (planet == CelestialBodies.JUPITER) return JUPITER_HILL * JupiterOrbit.jupiterRadius();
        if (planet == CelestialBodies.SATURN) return SATURN_HILL * SaturnOrbit.saturnRadius();
        BeltOrbit belt = CelestialBodies.beltOrbit(planet.id());
        if (belt != null) return belt.radius() * Math.cbrt(mu(planet) / (3 * sunMu()));
        double fromSun = switch (planet.id()) {
            case "mars" -> MarsOrbit.marsRadius();
            case "venus" -> VenusOrbit.venusRadius();
            case "mercury" -> MercuryOrbit.mercuryRadius();
            default -> MarsOrbit.earthRadius();
        };
        return fromSun * Math.cbrt(mu(planet) / (3 * sunMu()));
    }
    public static double near(CelestialBody body, double time) { return far(body, time) * NEAR / FAR; }
    public static double far(CelestialBody body, double time) {
        if (body.id().startsWith(Belt.ID)) return ROCK_REACH;
        if (body == CelestialBodies.MOON) return moonReach(time);
        if (CelestialBodies.wormhole(body)) return MOUTH_REACH;
        if (body == CelestialBodies.GARGANTUA) return Gargantua.REGION;
        MoonOrbit moon = CelestialBodies.moonOrbit(body.id());
        if (moon == null) moon = CelestialBodies.gargantuaOrbit(body.id());
        return moon != null ? moon.reach(body) : FAR * hill(body);
    }
    public static final double ROCK_REACH = 40_000;
    public static final double MOUTH_REACH = 600_000 * CelestialBody.KSP_SCALE;

    public record Ruler(@Nullable CelestialBody body, Vec3 center, Vec3 velocity, Vec3 acceleration, double mu, double near, double far,
                        StarSystem system) {
        public double radius() { return body == null ? system.starRadius() : body.halfSize(); }
        public Vec3 pull(Vec3 at, Vec3 velocity, double time) {
            Vec3 toward = center.subtract(at);
            double distance = toward.length();
            if (distance < 1) return acceleration;
            Vec3 direction = toward.scale(1 / distance);
            if (body == null) {
                double radius = system.starRadius();
                double strength = distance < radius ? mu * distance / (radius * radius * radius) : mu / (distance * distance);
                return direction.scale(strength).add(acceleration);
            }
            double reach = distance;
            if (!PlanetShape.round()) {
                double weight = body.carryWeight(at, time);
                if (weight > 0) {
                    Vec3 local = body.toBodyDirection(at.subtract(center), time);
                    double x = Math.abs(local.x), y = Math.abs(local.y), z = Math.abs(local.z);
                    Vec3 face = x >= y && x >= z ? new Vec3(Math.signum(local.x), 0, 0) : y >= z ? new Vec3(0, Math.signum(local.y), 0) : new Vec3(0, 0, Math.signum(local.z));
                    Vec3 down = body.toSpaceDirection(face, time).normalize().scale(-1);
                    direction = direction.scale(1 - weight).add(down.scale(weight)).normalize();
                    reach = weight * (body.distanceToSurface(at, time) + body.halfSize()) + (1 - weight) * distance;
                }
            }
            Vec3 own = direction.scale(mu / (reach * reach));
            if (distance <= near) return own.add(acceleration);
            double s = Math.min(1, (distance - near) / (far - near)), kept = 1 - 0.9 * s * s * (3 - 2 * s);
            Vec3 pull = own.scale(kept).add(acceleration);
            double rest = (1 - kept) * mu / (distance * distance) + mu / far * 6 * s * (1 - s) / (far - near);
            double well = -mu / distance + mu / far * s * s * (3 - 2 * s);
            Vec3 against = velocity.subtract(this.velocity.scale(20));
            double speed2 = against.lengthSqr();
            if (speed2 < 1.0E-6 || speed2 / 2 + well < 0) return pull.add(direction.scale(rest));
            double outward = -against.dot(toward) / distance;
            return pull.subtract(against.scale(rest * outward / speed2));
        }
        public String name() { return body == null ? system.starName() : body.id(); }
        public boolean alone(Vec3 at) { return body == null || center.distanceTo(at) <= near; }
    }

    public static Ruler ruler(Vec3 at, double time) {
        if (Gargantua.holds(at)) {
            for (var planet : CelestialBodies.GARGANTUA_PLANETS) {
                double far = far(planet, time);
                if (planet.center(time).distanceToSqr(at) < far * far) return of(planet, time);
            }
            return star(StarSystem.GARGANTUA, time);
        }
        var moon = CelestialBodies.MOON;
        if (moon.center(time).distanceTo(at) < moonReach(time)) return of(moon, time);
        CelestialBody belt = inBeltWorldsReach(at, time);
        if (belt != null) return of(belt, time);
        CelestialBody moon2 = inSaturnMoonsReach(at, time);
        if (moon2 == null) moon2 = inJupiterMoonsReach(at, time);
        if (moon2 != null) return of(moon2, time);
        CelestialBody best = null;
        double strongest = 0;
        for (var body : PLANETS) {
            if (CelestialBodies.inBelt(body)) continue;
            double far = far(body, time), distance2 = body.center(time).distanceToSqr(at);
            if (distance2 >= far * far) continue;
            double pull = mu(body) / Math.max(1, distance2);
            if (pull > strongest) { strongest = pull; best = body; }
        }
        return best == null ? sun(time) : of(best, time);
    }
    @Nullable public static CelestialBody inBeltWorldsReach(Vec3 at, double time) {
        double fromSun = -1;
        for (var belt : CelestialBodies.BELT_WORLDS) {
            double far = far(belt, time);
            BeltOrbit orbit = CelestialBodies.beltOrbit(belt.id());
            if (fromSun < 0) fromSun = at.distanceTo(CelestialBodies.sunPosition(time));
            if (fromSun < orbit.nearest() - far || fromSun > orbit.farthest() + far) continue;
            if (belt.center(time).distanceToSqr(at) < far * far) return belt;
        }
        return null;
    }
    @Nullable public static CelestialBody inSaturnMoonsReach(Vec3 at, double time) {
        if (!bySaturnsOrbit(at, time, MoonsOut.SATURN)) return null;
        Vec3 from = at.subtract(CelestialBodies.SATURN.center(time));
        double out2 = from.lengthSqr();
        if (out2 > MoonsOut.SATURN * MoonsOut.SATURN) return null;
        double out = Math.sqrt(out2);
        for (var moon : CelestialBodies.SATURN_MOONS) {
            MoonOrbit orbit = CelestialBodies.moonOrbit(moon.id());
            double far = orbit.reach(moon);
            if (out < orbit.nearest() - far || out > orbit.farthest() + far) continue;
            if (orbit.fromParent(time).distanceToSqr(from) < far * far) return moon;
        }
        return null;
    }
    private static final class MoonsOut {
        static final double SATURN = out(CelestialBodies.SATURN_MOONS), JUPITER = out(CelestialBodies.JUPITER_MOONS);
        private static double out(List<CelestialBody> moons) {
            double most = 0;
            for (var moon : moons) {
                MoonOrbit orbit = CelestialBodies.moonOrbit(moon.id());
                most = Math.max(most, orbit.farthest() + orbit.reach(moon));
            }
            return 1.01 * most;
        }
    }
    @Nullable public static CelestialBody inJupiterMoonsReach(Vec3 at, double time) {
        if (!byJupitersOrbit(at, time, MoonsOut.JUPITER)) return null;
        Vec3 from = at.subtract(CelestialBodies.JUPITER.center(time));
        double out2 = from.lengthSqr();
        if (out2 > MoonsOut.JUPITER * MoonsOut.JUPITER) return null;
        double out = Math.sqrt(out2);
        for (var moon : CelestialBodies.JUPITER_MOONS) {
            MoonOrbit orbit = CelestialBodies.moonOrbit(moon.id());
            double far = orbit.reach(moon);
            if (out < orbit.nearest() - far || out > orbit.farthest() + far) continue;
            if (orbit.fromParent(time).distanceToSqr(from) < far * far) return moon;
        }
        return null;
    }
    @Nullable public static CelestialBody inPlanetMoonsReach(Vec3 at, double time) {
        CelestialBody moon = inSaturnMoonsReach(at, time);
        return moon != null ? moon : inJupiterMoonsReach(at, time);
    }
    public static boolean bySaturnsOrbit(Vec3 at, double time, double margin) {
        double fromSun = at.distanceToSqr(CelestialBodies.sunPosition(time)), mean = SaturnOrbit.saturnRadius();
        double least = Math.max(0, mean * (1 - SaturnOrbit.SATURN_ECCENTRICITY) - margin), most = mean * (1 + SaturnOrbit.SATURN_ECCENTRICITY) + margin;
        return fromSun > least * least && fromSun < most * most;
    }
    public static boolean byJupitersOrbit(Vec3 at, double time, double margin) {
        double fromSun = at.distanceToSqr(CelestialBodies.sunPosition(time)), mean = JupiterOrbit.jupiterRadius();
        double least = Math.max(0, mean * (1 - JupiterOrbit.JUPITER_ECCENTRICITY) - margin), most = mean * (1 + JupiterOrbit.JUPITER_ECCENTRICITY) + margin;
        return fromSun > least * least && fromSun < most * most;
    }
    public static double moonReach(double time) {
        var moon = CelestialBodies.MOON;
        return moon.center(time).distanceTo(CelestialBodies.EARTH.center(time)) * Math.pow(mu(moon) / mu(CelestialBodies.EARTH), 0.4);
    }

    public static Ruler of(CelestialBody body, double time) {
        StarSystem system = CelestialBodies.inGargantuasSystem(body) ? StarSystem.GARGANTUA : StarSystem.SOL;
        return new Ruler(body, body.center(time), body.orbitalVelocity(time), acceleration(body::center, time), mu(body),
                near(body, time), far(body, time), system);
    }
    public static Ruler sun(double time) {
        return new Ruler(null, CelestialBodies.sunPosition(time), CelestialBodies.sunPosition(time + 0.5).subtract(CelestialBodies.sunPosition(time - 0.5)),
                acceleration(CelestialBodies::sunPosition, time), sunMu(), Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, StarSystem.SOL);
    }
    public static Ruler star(StarSystem system, double time) {
        if (system == StarSystem.SOL) return sun(time);
        return new Ruler(null, Gargantua.ORIGIN, Vec3.ZERO, Vec3.ZERO, Gargantua.MU, Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY, system);
    }
    public static Ruler starAt(Vec3 at, double time) { return star(StarSystem.of(at), time); }
    public static Ruler again(Ruler ruler, double time) { return ruler.body() == null ? star(ruler.system(), time) : of(ruler.body(), time); }

    public static Vec3 at(Vec3 at, Vec3 velocity, double time) { return ruler(at, time).pull(at, velocity, time); }

    public static Vec3 acceleration(CelestialBody body, double time) { return acceleration(body::center, time); }
    private static Vec3 acceleration(DoubleFunction<Vec3> center, double time) {
        Vec3 before = center.apply(time - 20), now = center.apply(time), after = center.apply(time + 20);
        return after.subtract(now.scale(2)).add(before);
    }

    private Gravity() {}
}
