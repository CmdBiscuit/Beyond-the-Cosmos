package com.beyondthecosmos.space;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** The asteroid belt's rocks. */
public final class Belt {
    public static final int COUNT = 64_000;
    public static final double SMALLEST = 10, BIGGEST = 2_000;
    public static final double INNER = 2.06, OUTER = 3.30;
    public enum Kind {
        CARBON,
        STONE,
        METAL
    }

    private static final double[] RADIUS = new double[COUNT], ECCENTRICITY = new double[COUNT], TILT = new double[COUNT],
            NODE = new double[COUNT], PERIHELION = new double[COUNT], START = new double[COUNT];
    private static final long[] PERIOD = new long[COUNT];
    private static final float[] SIZE = new float[COUNT];
    private static final byte[] KIND = new byte[COUNT];
    private static final long[] SEED = new long[COUNT];
    private static volatile boolean made;

    private static void make() {
        if (made) return;
        synchronized (Belt.class) {
            if (made) return;
            var random = new SplittableRandom(0x0BE17L);
            double au = BeltOrbit.au();
            for (int i = 0; i < COUNT; i++) {
                double a = semiMajor(random);
                double e = Math.min(0.3, 0.09 * Math.sqrt(-2 * Math.log(1 - random.nextDouble())));
                e = Math.min(e, 1 - 1.8 / a);
                double tilt = Math.min(Math.toRadians(30), Math.toRadians(7) * Math.sqrt(-2 * Math.log(1 - random.nextDouble())));
                RADIUS[i] = a * au;
                ECCENTRICITY[i] = Math.max(0, e);
                TILT[i] = BeltOrbit.flattened(tilt);
                NODE[i] = random.nextDouble() * 2 * Math.PI;
                PERIHELION[i] = random.nextDouble() * 2 * Math.PI;
                START[i] = random.nextDouble() * 2 * Math.PI;
                PERIOD[i] = Gravity.periodTicks(RADIUS[i], Gravity.sunMu());
                double u = random.nextDouble(), ratio = SMALLEST / BIGGEST;
                SIZE[i] = (float) (SMALLEST / Math.sqrt(1 - u * (1 - ratio * ratio)));
                double outward = (a - INNER) / (OUTER - INNER);
                double kind = random.nextDouble();
                KIND[i] = (byte) (kind < 1 / 12.0 ? Kind.METAL.ordinal() : kind < 1 / 12.0 + 0.35 + 0.55 * outward ? Kind.CARBON.ordinal() : Kind.STONE.ordinal());
                SEED[i] = random.nextLong();
            }
            made = true;
        }
    }
    private static double semiMajor(SplittableRandom random) {
        while (true) {
            double a = INNER + random.nextDouble() * (OUTER - INNER);
            double weight = a < 2.5 ? 1.0 : a < 2.82 ? 0.95 : a < 2.95 ? 0.45 : 0.6;
            for (double gap : new double[] {2.502, 2.825, 2.958, 3.278}) weight *= 1 - Math.exp(-Math.pow((a - gap) / 0.012, 2));
            weight *= Math.min(1, (a - INNER) / 0.06) * Math.min(1, (OUTER - a) / 0.05);
            if (random.nextDouble() < weight) return a;
        }
    }

    public static double size(int rock) { make(); return SIZE[rock]; }
    public static Kind kind(int rock) { make(); return Kind.values()[KIND[rock]]; }
    public static long seed(int rock) { make(); return SEED[rock]; }
    public static BeltOrbit orbit(int rock) {
        make();
        return new BeltOrbit(RADIUS[rock], ECCENTRICITY[rock], TILT[rock], NODE[rock], PERIHELION[rock], START[rock]);
    }
    public static String designation(int rock) {
        String half = "ABCDEFGHJKLMNOPQRSTUVWXY", order = "ABCDEFGHJKLMNOPQRSTUVWXYZ";
        int year = 1995 + Math.floorMod(rock * 7, 32), cycle = rock / (half.length() * order.length());
        return String.format(Locale.ROOT, "%d %c%c%s", year, half.charAt(rock % half.length()), order.charAt((rock / half.length()) % order.length()),
                cycle == 0 ? "" : Integer.toString(cycle));
    }

    public static Vec3 center(int rock, double time) {
        Vec3 visited = RockSlots.pathPlace(rock, time);
        return visited != null ? visited : kepler(rock, time);
    }
    public static Vec3 velocity(int rock, double time) { return center(rock, time + 0.5).subtract(center(rock, time - 0.5)); }
    public static Vec3 kepler(int rock, double time) {
        make();
        double[] at = new double[3];
        fromSun(rock, time, at);
        Vec3 sun = CelestialBodies.sunPosition(time);
        return new Vec3(at[0] + sun.x, at[1] + sun.y, at[2] + sun.z);
    }
    private static void fromSun(int i, double time, double[] at) {
        double e = ECCENTRICITY[i];
        double mean = SpaceTime.phase(time, PERIOD[i]) + START[i] - PERIHELION[i], eccentric = mean + e * Math.sin(mean);
        for (int k = 0; k < 6; k++) {
            double step = (eccentric - e * Math.sin(eccentric) - mean) / (1 - e * Math.cos(eccentric));
            eccentric -= step;
            if (Math.abs(step) < 1.0E-12) break;
        }
        double distance = RADIUS[i] * (1 - e * Math.cos(eccentric));
        double anomaly = 2 * Math.atan2(Math.sqrt(1 + e) * Math.sin(eccentric / 2), Math.sqrt(1 - e) * Math.cos(eccentric / 2));
        double along = anomaly + PERIHELION[i] - NODE[i];
        double cosNode = Math.cos(NODE[i]), sinNode = Math.sin(NODE[i]), cosAlong = Math.cos(along), sinAlong = Math.sin(along), cosTilt = Math.cos(TILT[i]);
        at[0] = distance * (cosNode * cosAlong - sinNode * sinAlong * cosTilt);
        at[1] = distance * sinAlong * Math.sin(TILT[i]);
        at[2] = distance * (sinNode * cosAlong + cosNode * sinAlong * cosTilt);
    }

    public static final String ID = "rock-";
    private static final Map<Integer, CelestialBody> BODIES = new ConcurrentHashMap<>();
    private static final Map<String, Integer> NUMBERS = new ConcurrentHashMap<>();
    public static CelestialBody body(int rock) {
        return BODIES.computeIfAbsent(rock, index -> {
            NUMBERS.put(ID + index, index);
            return new CelestialBody(ID + index, CelestialBodies.SPACE, Vec3.ZERO, size(index) / 2 / CelestialBody.ROUND_SIZE, CelestialBody.ROUND_SIZE, 0, 0,
                    CelestialBodies.id("textures/environment/moon.png"));
        });
    }
    public static int rockOf(String id) {
        if (!id.startsWith(ID)) return -1;
        Integer known = NUMBERS.get(id);
        if (known != null) return known;
        try { return Integer.parseInt(id.substring(ID.length())); } catch (NumberFormatException e) { return -1; }
    }

    public record Near(int rock, Vec3 at, double distance) {}
    public static List<Near> near(Vec3 place, double time, double reach, int most) {
        make();
        Vec3 sun = CelestialBodies.sunPosition(time);
        double px = place.x - sun.x, py = place.y - sun.y, pz = place.z - sun.z, fromSun = Math.sqrt(px * px + py * py + pz * pz);
        List<Near> found = new ArrayList<>();
        double[] at = new double[3];
        for (int i = 0; i < COUNT; i++) {
            double a = RADIUS[i], e = ECCENTRICITY[i];
            if (fromSun < a * (1 - e) - reach || fromSun > a * (1 + e) + reach) continue;
            if (Math.abs(py) > a * (1 + e) * Math.sin(TILT[i]) + reach) continue;
            Vec3 visited = RockSlots.pathPlace(i, time);
            double x, y, z;
            if (visited != null) { x = visited.x - sun.x; y = visited.y - sun.y; z = visited.z - sun.z; }
            else { fromSun(i, time, at); x = at[0]; y = at[1]; z = at[2]; }
            double dx = x - px, dy = y - py, dz = z - pz, d2 = dx * dx + dy * dy + dz * dz;
            if (d2 > reach * reach) continue;
            found.add(new Near(i, new Vec3(x + sun.x, y + sun.y, z + sun.z), Math.sqrt(d2)));
        }
        found.sort((p, q) -> Double.compare(p.distance(), q.distance()));
        return found.size() > most ? new ArrayList<>(found.subList(0, most)) : found;
    }
    @Nullable public static Near nearest(Vec3 place, double time, double reach) {
        var found = near(place, time, reach, 1);
        return found.isEmpty() ? null : found.get(0);
    }
    public static boolean within(Vec3 place, double time, double margin) {
        double fromSun = place.distanceTo(CelestialBodies.sunPosition(time)), au = BeltOrbit.au();
        return fromSun > 1.8 * au - margin && fromSun < OUTER * 1.3 * au + margin;
    }

    public static float[] sample(double time, int every) {
        make();
        int n = COUNT / every;
        float[] points = new float[4 * n];
        double[] at = new double[3];
        for (int k = 0; k < n; k++) {
            int i = k * every;
            fromSun(i, time, at);
            points[4 * k] = (float) at[0];
            points[4 * k + 1] = (float) at[1];
            points[4 * k + 2] = (float) at[2];
            points[4 * k + 3] = SIZE[i];
        }
        return points;
    }

    private Belt() {}
}
