package com.beyondthecosmos.space;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Round Earth's own local day. */
public final class EarthLocalDay {
    private static final double LATER = 20;

    public static boolean applies(Level level) {
        return level.dimension().equals(Level.OVERWORLD) && PlanetShape.round();
    }

    public static double sunHeight(double x, double y, double z, double gameTime) {
        var earth = CelestialBodies.EARTH;
        Sun sun = sun(gameTime);
        Vec3 up = earth.bodyDirectionAt(x, z);
        double cosine = up.x * sun.x + up.y * sun.y + up.z * sun.z;
        double r = earth.halfSize() + (y - CelestialBody.SURFACE_DATUM) / earth.surfaceScale(), d = sun.distance;
        return (d * cosine - r) / Math.sqrt(d * d - 2 * d * r * cosine + r * r);
    }

    public static double timeOfDay(double x, double y, double z, double gameTime, double reach) {
        double now = sunHeight(x, y, z, gameTime), later = sunHeight(x, y, z, gameTime + LATER);
        double down = Math.acos(Math.clamp(now / reach, -1, 1)) / (2 * Math.PI);
        return later > now ? 1 - down : down;
    }

    public static int skyDarken(Level level, double x, double y, double z) {
        if (!applies(level)) return level.getSkyDarken();
        double rain = 1.0 - (double) (level.getRainLevel(1.0F) * 5.0F) / 16.0;
        double thunder = 1.0 - (double) (level.getThunderLevel(1.0F) * 5.0F) / 16.0;
        double light = 0.5 + 2.0 * Math.clamp(columnHeight(x, z, level.getGameTime()), -0.25, 0.25);
        return (int) ((1.0 - light * rain * thunder) * 11.0);
    }

    static double columnHeight(double x, double z, double gameTime) {
        int chunkX = (int) Math.floor(x) >> 4, chunkZ = (int) Math.floor(z) >> 4;
        long key = (long) chunkX << 32 | chunkZ & 0xFFFFFFFFL;
        Sun sun = sun(gameTime);
        Columns kept = COLUMNS.get();
        long mixed = key * 0x9E3779B97F4A7C15L;
        int slot = (int) (mixed >>> 56) & (Columns.SIZE - 1);
        if (kept.suns[slot] == sun && kept.keys[slot] == key) return kept.heights[slot];
        double height = sunHeight((chunkX << 4) + 8, CelestialBody.SURFACE_DATUM, (chunkZ << 4) + 8, gameTime);
        kept.suns[slot] = sun;
        kept.keys[slot] = key;
        kept.heights[slot] = height;
        return height;
    }
    private static final class Columns {
        static final int SIZE = 256;
        final long[] keys = new long[SIZE];
        final double[] heights = new double[SIZE];
        final Sun[] suns = new Sun[SIZE];
    }
    private static final ThreadLocal<Columns> COLUMNS = ThreadLocal.withInitial(Columns::new);
    public static int skyDarken(Level level, BlockPos pos) { return skyDarken(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5); }

    public static boolean isDay(Level level, double x, double y, double z) {
        if (!applies(level)) return level.isDay();
        return !level.dimensionType().hasFixedTime() && skyDarken(level, x, y, z) < 4;
    }
    public static boolean isDay(Level level, BlockPos pos) { return isDay(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5); }
    public static boolean isNight(Level level, BlockPos pos) {
        if (!applies(level)) return level.isNight();
        return !level.dimensionType().hasFixedTime() && !isDay(level, pos);
    }

    public static float timeOfDay(Level level, double x, double y, double z) {
        if (!applies(level)) return level.getTimeOfDay(1.0F);
        return (float) timeOfDay(x, y, z, level.getGameTime(), 1);
    }
    public static float sunAngle(Level level, BlockPos pos) {
        return timeOfDay(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) * (float) (Math.PI * 2);
    }

    public static long localDayTime(Level level, BlockPos pos) {
        long clock = level.getDayTime();
        if (!applies(level)) return clock;
        double angle = timeOfDay(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, level.getGameTime(), 1);
        double low = 0, high = 1;
        for (int i = 0; i < 30; i++) {
            double mid = (low + high) / 2;
            if ((mid * 2 + (0.5 - Math.cos(mid * Math.PI) / 2)) / 3 < angle) low = mid; else high = mid;
        }
        long ticks = Math.floorMod(Math.round((low + 0.25) * 24_000), 24_000);
        return clock - Math.floorMod(clock, 24_000) + ticks;
    }

    public static long wakeTime(Level level, List<Vec3> sleepers, long dayTime, long fallback) {
        double gameTime = level.getGameTime();
        double morning = Math.cos(2 * Math.PI * level.dimensionType().timeOfDay(0));
        long latest = Long.MIN_VALUE;
        for (Vec3 at : sleepers) {
            long sunrise = sunrise(at, gameTime, dayTime, morning);
            latest = Math.max(latest, sunrise < 0 ? fallback : sunrise);
        }
        return latest > dayTime ? latest : fallback;
    }
    static long sunrise(Vec3 at, double gameTime, long dayTime, double height) {
        final long step = 100;
        double before = heightAt(at, gameTime, dayTime);
        for (long time = dayTime + step; time <= dayTime + 24_000 + step; time += step) {
            double after = heightAt(at, gameTime, time);
            if (before < height && after >= height) {
                long low = time - step, high = time;
                while (high - low > 1) {
                    long mid = (low + high) / 2;
                    if (heightAt(at, gameTime, mid) >= height) high = mid; else low = mid;
                }
                return high;
            }
            before = after;
        }
        return -1;
    }
    public static double heightAt(Vec3 at, double gameTime, double dayTime) {
        return CelestialBodies.atDayTime(gameTime, dayTime, () -> sunHeight(at.x, at.y, at.z, gameTime));
    }

    private record Sun(double gameTime, double dayTime, boolean round, double distance, double x, double y, double z) {}
    private static final ThreadLocal<Sun[]> KEPT = ThreadLocal.withInitial(() -> new Sun[2]);
    private static Sun sun(double gameTime) {
        double dayTime = CelestialBodies.dayTime(gameTime);
        boolean round = PlanetShape.round();
        Sun[] kept = KEPT.get();
        for (Sun sun : kept) if (sun != null && sun.gameTime == gameTime && sun.dayTime == dayTime && sun.round == round) return sun;
        var earth = CelestialBodies.EARTH;
        Vec3 toSun = CelestialBodies.sunPosition(gameTime).subtract(earth.center(gameTime));
        double distance = toSun.length();
        Vec3 own = earth.toBodyDirection(toSun.scale(1 / distance), gameTime);
        Sun sun = new Sun(gameTime, dayTime, round, distance, own.x, own.y, own.z);
        kept[1] = kept[0];
        kept[0] = sun;
        return sun;
    }

    private EarthLocalDay() {}
}
