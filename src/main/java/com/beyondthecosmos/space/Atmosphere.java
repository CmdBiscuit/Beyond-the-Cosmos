package com.beyondthecosmos.space;

import java.util.List;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** The air of the worlds that have it. */
public final class Atmosphere {
    public static final double EARTH_COLUMN = 0.8;
    public static final double SCALE_HEIGHTS = 8;
    private static final double TOP_FADE = 0.2;
    public static final double GROUND_SCALE_HEIGHT = 700;
    public static final double CP = 1.8;
    public static final double HEAT = 300;
    public static final double AMBIENT = 290;

    public record Kind(CelestialBody body, double topShare, double column, double sound, boolean overClouds, double heat) {
        public Kind(CelestialBody body, double topShare, double column, double sound, boolean overClouds) { this(body, topShare, column, sound, overClouds, 1); }
    }
    public static final Kind EARTH = new Kind(CelestialBodies.EARTH, 0.108, 1, 100, false);
    public static final Kind MARS = new Kind(CelestialBodies.MARS, 0.09, 1 / 50.0, 70, false);
    public static final Kind VENUS = new Kind(CelestialBodies.VENUS, 0.05, 8, 120, true);
    public static final Kind JUPITER = new Kind(CelestialBodies.JUPITER, 0.02, 4, 290, false, 0.6);
    public static final Kind SATURN = new Kind(CelestialBodies.SATURN, 0.02, 4, 260, false, 0.36);
    public static final Kind TITAN = new Kind(CelestialBodies.TITAN, 0.1, 10, 57, false);
    public static final Kind PANTAGRUEL = new Kind(CelestialBodies.PANTAGRUEL, 0.1, 1, 100, false),
            PANURGE = new Kind(CelestialBodies.PANURGE, 0.08, 0.44, 85, false),
            THELEME = new Kind(CelestialBodies.THELEME, 0.1, 0.89, 95, false);
    public static final List<Kind> KINDS = List.of(EARTH, MARS, VENUS, JUPITER, SATURN, TITAN, PANTAGRUEL, PANURGE, THELEME);

    public record Air(Kind kind, double density, Vec3 wind, boolean ground) {
        public CelestialBody body() { return kind.body(); }
        public double sound() { return kind.sound(); }
        public Air thinned(double share) { return share >= 1 ? this : new Air(kind, density * Math.max(0, share), wind, ground); }
    }

    @Nullable public static Air at(ResourceKey<Level> world, Vec3 at, double time) {
        if (world.equals(CelestialBodies.SPACE)) {
            var slot = SpaceFrame.at(at);
            Vec3 place = slot.toTrue(at, time);
            for (Kind kind : KINDS) {
                var body = kind.body();
                double height = body.distanceToSurface(place, time);
                double density = spaceDensity(kind, height);
                if (density > 0) return new Air(kind, density, slot.localVelocity(body.pointVelocity(place, time).scale(20), time), false);
            }
            return null;
        }
        for (Kind kind : KINDS)
            if (kind.body().surfaceDimension().equals(world)) return new Air(kind, groundDensity(kind, at.y), Vec3.ZERO, true);
        return null;
    }
    public static boolean inAir(CelestialBody body, Vec3 place, double time) {
        for (Kind kind : KINDS) if (kind.body() == body) return spaceDensity(kind, body.distanceToSurface(place, time)) > 0;
        return false;
    }
    @Nullable public static Air acting(ResourceKey<Level> world, Vec3 at, Vec3 velocity, double time) {
        Air air = at(world, at, time);
        if (air == null || air.ground()) return air;
        var slot = SpaceFrame.at(at);
        return air.thinned(felt(air.kind(), slot.toTrue(at, time), slot.trueVelocity(velocity, time), time));
    }
    public static double felt(Kind kind, Vec3 place, Vec3 velocity, double time) {
        var body = kind.body();
        Vec3 out = place.subtract(body.center(time));
        Vec3 going = velocity.subtract(body.orbitalVelocity(time).scale(20));
        Vec3 against = velocity.subtract(body.pointVelocity(place, time).scale(20));
        double distance = out.length(), speed = going.length(), airSpeed = against.length(), mu = Gravity.mu(body);
        if (!(distance > 0) || !(speed > 0) || !(airSpeed > 0) || !(mu > 0)) return 1;
        double climbing = smooth(0, 0.08, out.dot(against) / (distance * airSpeed));
        if (climbing <= 0) return 1;
        double scale = body.surfaceScale(), edgeHeight = edge(kind, scale), depth = top(kind) - edgeHeight;
        if (!(depth > 0)) return 1;
        double turn = out.cross(going).lengthSqr(), energy = speed * speed / 2 - mu / distance;
        double e = Math.sqrt(Math.max(0, 1 + 2 * energy * turn / (mu * mu)));
        double edgeRadius = body.halfSize() + edgeHeight;
        double fromBelow = smooth(edgeRadius, edgeRadius - 0.05 * depth, turn / mu / (1 + e));
        return 1 - climbing * fromBelow;
    }
    private static double smooth(double from, double to, double x) {
        double t = Math.clamp((x - from) / (to - from), 0, 1);
        return t * t * (3 - 2 * t);
    }
    public static boolean airy(ResourceKey<Level> world) {
        if (world.equals(CelestialBodies.SPACE)) return true;
        for (Kind kind : KINDS) if (kind.body().surfaceDimension().equals(world)) return true;
        return false;
    }

    public static double spaceDensity(Kind kind, double height) {
        var body = kind.body();
        double half = body.halfSize(), scale = body.surfaceScale();
        double top = top(kind, half, scale), edge = edge(kind, scale);
        if (height >= top) return 0;
        double scaleHeight = scaleHeight(kind, half, scale);
        double density = edgeDensity(kind, half, scale) * Math.exp(-(Math.max(height, edge - 2 * scaleHeight) - edge) / scaleHeight);
        double fadeFrom = top - TOP_FADE * (top - edge);
        if (height > fadeFrom) {
            double s = (height - fadeFrom) / (top - fadeFrom);
            density *= 1 - s * s * (3 - 2 * s);
        }
        return density;
    }
    public static double groundDensity(Kind kind, double y) {
        var body = kind.body();
        double half = body.roundHalfSize(), scale = body.roundSurfaceScale();
        return edgeDensity(kind, half, scale) * Math.exp((body.exitAltitude() - Math.max(y, -64)) / groundScaleHeight(kind));
    }
    public static double groundScaleHeight(Kind kind) {
        return GROUND_SCALE_HEIGHT * Math.max(1, kind.body().exitAltitude() - CelestialBody.SURFACE_DATUM) / (setExit(kind) - CelestialBody.SURFACE_DATUM);
    }
    public static int setExit(Kind kind) { return kind.body() == CelestialBodies.EARTH ? 1500 : 1024; }
    public static double top(Kind kind) { return top(kind, kind.body().halfSize(), kind.body().surfaceScale()); }
    private static double top(Kind kind, double half, double scale) {
        return topAt(kind, half, scale, kind.body().exitAltitude());
    }
    public static double topAt(Kind kind, double half, double scale, double exit) {
        return Math.max(base(kind, scale) + kind.topShare() * half, 1.5 * (exit - CelestialBody.SURFACE_DATUM) / scale + 16);
    }
    @Nullable public static Kind kindOf(CelestialBody body) {
        for (Kind kind : KINDS) if (kind.body() == body) return kind;
        return null;
    }
    private static double base(Kind kind, double scale) {
        return kind.overClouds() ? (CelestialBodies.VENUS_CLOUD_TOPS - CelestialBody.SURFACE_DATUM) / scale : 0;
    }
    private static double edge(Kind kind, double scale) { return (kind.body().exitAltitude() - CelestialBody.SURFACE_DATUM) / scale; }
    private static double scaleHeight(Kind kind, double half, double scale) {
        return Math.max(1, (top(kind, half, scale) - edge(kind, scale)) / SCALE_HEIGHTS);
    }
    public static final double AIR_SET_FOR = 12;
    private static double edgeDensity(Kind kind, double half, double scale) {
        return setEdgeDensity(kind);
    }
    private static double setEdgeDensity(Kind kind) {
        var body = kind.body();
        double grownBy = CelestialBody.ROUND_SIZE / CelestialBody.OUTER_SIZE;
        double half = body.roundHalfSize() / grownBy, scale = body.roundSurfaceScale() * grownBy;
        double edge = (setExit(kind) - CelestialBody.SURFACE_DATUM) / scale, top = topAt(kind, half, scale, setExit(kind));
        return EARTH_COLUMN * kind.column() * Math.max(1, CelestialBody.OUTER_SIZE / AIR_SET_FOR) / Math.max(1, (top - edge) / SCALE_HEIGHTS);
    }

    public static final double PLAYER = 0.08, LOOSE = 0.1;
    public static Vec3 dragged(ResourceKey<Level> world, Vec3 at, Vec3 motion, double time, double areal) {
        Air air = acting(world, at, motion.scale(20), time);
        if (air == null || air.ground() || air.density() <= 0) return motion;
        Vec3 against = motion.scale(20).subtract(air.wind());
        double speed = against.length(), mach = machShare(speed, air.sound());
        if (speed < 1 || mach <= 0) return motion;
        double slower = Math.min(0.9 * speed, CP * 0.5 * air.density() * speed * speed * mach / areal / 20);
        return against.scale(1 - slower / speed).add(air.wind()).scale(1 / 20.0);
    }

    public static double machShare(double speed, double sound) {
        double mach = speed / sound;
        if (mach <= 0.6) return 0;
        if (mach >= 1.3) return 1;
        double s = (mach - 0.6) / 0.7;
        return s * s * (3 - 2 * s);
    }

    public static double heat(Air air, double speed) {
        return HEAT * air.kind().heat() * Math.sqrt(air.density() / referenceDensity()) * Math.pow(speed / referenceSpeed(), 3) * heatShare(speed, air.sound());
    }
    public static double heatShare(double speed, double sound) {
        double mach = speed / sound;
        if (mach <= 1) return 0;
        if (mach >= 1.3) return 1;
        double s = (mach - 1) / 0.3;
        return s * s * (3 - 2 * s);
    }
    public static double referenceDensity() {
        var body = EARTH.body();
        return edgeDensity(EARTH, body.halfSize(), body.surfaceScale());
    }
    public static double referenceSpeed() {
        var body = EARTH.body();
        double r = body.halfSize() + top(EARTH);
        double circular = Math.sqrt(Gravity.mu(body) / r);
        double turning = 2 * Math.PI / (CelestialBodies.EARTH_ROTATION_TICKS / 20.0) * r;
        return Math.max(0.5 * circular, circular - turning);
    }

    private Atmosphere() {}
}
