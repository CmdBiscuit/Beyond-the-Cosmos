package com.beyondthecosmos.spacecraft;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import java.util.Arrays;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;

/** An orbit round one world: a steady assisted orbit. */
public record PathfinderOrbit(CelestialBody body, Vec3 normal) {
    public static final int SETTLE = 20;
    public static final double REACH = 2500;
    public static final double LOW_LAP = 4800;
    public static double reach(CelestialBody body) { return Math.max(REACH, PathfinderEntity.hyperStandoff(body) + 500); }
    public static double lowLap(CelestialBody body) {
        return Math.max(LOW_LAP * Math.sqrt(CelestialBody.ROUND_SIZE), (8 * body.halfSize() + 2 * Math.PI * lowest(body)) / (0.9 * PathfinderEntity.SPACE_TOP_SPEED));
    }
    private static final double SINK = 20;
    private static final double HEADROOM = 40;

    @Nullable public static PathfinderOrbit start(Vec3 position, double time) {
        CelestialBody nearest = null;
        double best = Double.MAX_VALUE;
        for (var body : CelestialBodies.ALL) {
            double distance = body.distanceToSurface(position, time);
            if (distance < best) { best = distance; nearest = body; }
        }
        if (nearest == null || best > reach(nearest) || nearest.carryWeight(position, time) > 0) return null;
        var orbit = new PathfinderOrbit(nearest, plane(nearest, position, time));
        if (!fits(nearest, orbit.normal, height(nearest, position, time), time, PathfinderEntity.spaceCeiling())) return null;
        return orbit.holds(position, time) ? orbit : null;
    }

    public static double lowest(CelestialBody body) { return body.carryReach(); }
    public static double lap(CelestialBody body, double height) {
        return lowLap(body) * Math.pow((body.halfSize() + height) / (body.halfSize() + lowest(body)), 1.5);
    }
    public static double speed(CelestialBody body, double height) {
        return (8 * body.halfSize() + 2 * Math.PI * height) / lap(body, height);
    }

    public static double height(CelestialBody body, Vec3 position, double time) {
        Vec3 p = body.toBodyDirection(position.subtract(body.center(time)), time);
        double h = body.halfSize(), x = Math.max(Math.abs(p.x) - h, 0), y = Math.max(Math.abs(p.y) - h, 0), z = Math.max(Math.abs(p.z) - h, 0);
        return Math.sqrt(x * x + y * y + z * z);
    }
    public static Vec3 up(CelestialBody body, Vec3 position, double time) {
        Vec3 p = body.toBodyDirection(position.subtract(body.center(time)), time);
        double h = body.halfSize();
        Vec3 out = new Vec3(Math.signum(p.x) * Math.max(Math.abs(p.x) - h, 0), Math.signum(p.y) * Math.max(Math.abs(p.y) - h, 0),
                Math.signum(p.z) * Math.max(Math.abs(p.z) - h, 0));
        return body.toSpaceDirection((out.lengthSqr() < 1.0E-12 ? p : out).normalize(), time);
    }
    public static double radius(CelestialBody body, Vec3 direction, double height, double time) {
        Vec3 b = body.toBodyDirection(direction, time);
        double[] parts = {Math.abs(b.x), Math.abs(b.y), Math.abs(b.z)};
        Arrays.sort(parts);
        double h = body.halfSize(), squares = 0, sum = 0, out = h + height;
        for (int past = 1; past <= 3; past++) {
            double part = parts[3 - past];
            squares += part * part;
            sum += part;
            out = (h * sum + Math.sqrt(Math.max(0, h * h * sum * sum - squares * (past * h * h - height * height)))) / squares;
            if (past == 3 || out * parts[2 - past] <= h) break;
        }
        return out;
    }
    private Vec3 shell(Vec3 from, double height, double time) {
        Vec3 direction = from.normalize();
        return direction.scale(radius(body, direction, height, time));
    }
    private Vec3 turn(Vec3 v, double angle) {
        double cos = Math.cos(angle), sin = Math.sin(angle);
        return v.scale(cos).add(normal.cross(v).scale(sin)).add(normal.scale(normal.dot(v) * (1 - cos)));
    }

    public Vec3 next(Vec3 position, double time) {
        Vec3 from = position.subtract(body.center(time));
        double height = height(body, position, time), speed = speed(body, height);
        double across = from.subtract(normal.scale(from.dot(normal))).length();
        double angle = speed / Math.max(across, 1);
        for (int i = 0; i < 2; i++) {
            double moved = shell(turn(from, angle), height, time).distanceTo(from);
            if (moved < 1.0E-9) break;
            angle *= speed / moved;
        }
        return body.center(time + 1).add(shell(turn(from, angle), height, time + 1));
    }
    public Vec3 motion(Vec3 position, double time) { return next(position, time).subtract(position); }
    public Quaterniond keepBelow(Vec3 position, Vec3 next, double time) {
        Vec3 before = up(body, position, time), after = up(body, next, time + 1);
        return new Quaterniond().rotationTo(before.x, before.y, before.z, after.x, after.y, after.z);
    }

    public boolean holds(Vec3 position, double time) {
        if (height(body, position, time) < lowest(body) - SINK || body.distanceToSurface(position, time) > reach(body) + 100) return false;
        return !atEdge(position, time);
    }
    public boolean atEdge(Vec3 position, double time) { return Math.abs(next(position, time).y) >= PathfinderEntity.spaceCeiling(); }

    public static Vec3 plane(CelestialBody body, Vec3 position, double time) {
        Vec3 out = position.subtract(body.center(time)).normalize();
        Vec3 spin = body.spinAxis().scale(body.rotationPeriodTicks() < 0 ? -1 : 1);
        Vec3 equator = spin.subtract(out.scale(spin.dot(out)));
        if (equator.lengthSqr() < 1.0E-8) equator = Math.abs(out.y) < 0.9 ? new Vec3(0, 1, 0).subtract(out.scale(out.y)) : out.cross(new Vec3(1, 0, 0));
        equator = equator.normalize();
        double height = height(body, position, time), limit = PathfinderEntity.spaceCeiling() - HEADROOM;
        if (fits(body, equator, height, time, limit)) return equator;
        Vec3 level = new Vec3(0, 1, 0).cross(out);
        if (level.lengthSqr() < 1.0E-8) return equator;
        if (level.dot(equator.cross(out)) < 0) level = level.scale(-1);
        Vec3 flattest = out.cross(level.normalize()).normalize();
        if (!fits(body, flattest, height, time, limit)) return flattest;
        double low = 0, high = 1;
        for (int i = 0; i < 14; i++) {
            double mid = (low + high) / 2;
            if (fits(body, blend(equator, flattest, mid), height, time, limit)) high = mid; else low = mid;
        }
        return blend(equator, flattest, high);
    }
    private static Vec3 blend(Vec3 a, Vec3 b, double amount) { return a.scale(1 - amount).add(b.scale(amount)).normalize(); }
    private static boolean fits(CelestialBody body, Vec3 normal, double height, double time, double limit) {
        double reach = Math.sqrt(3) * body.halfSize() + height;
        return Math.abs(body.center(time).y) + reach * Math.sqrt(Math.max(0, 1 - normal.y * normal.y)) <= limit;
    }
}
