package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.world.MercuryLandforms;
import com.beyondthecosmos.world.MoonLandforms;
import com.beyondthecosmos.world.VenusLandforms;
import java.util.List;
import java.util.Optional;
import java.util.function.LongConsumer;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Vector3d;

public final class CelestialBodies {
    public static final ResourceKey<Level> SPACE = dimension("space");
    public static final ResourceKey<Level> MOON_DIMENSION = dimension("moon");
    public static final ResourceKey<Level> MARS_DIMENSION = dimension("mars");
    public static final ResourceKey<Level> VENUS_DIMENSION = dimension("venus");
    public static final ResourceKey<Level> MERCURY_DIMENSION = dimension("mercury");
    public static final ResourceKey<Level> JUPITER_DIMENSION = dimension("jupiter");
    public static final double MARS_GRAVITY = 0.38;
    public static final double VENUS_GRAVITY = 0.9;
    public static final double MERCURY_GRAVITY = 0.38;
    public static final long CLOCK_DAY = 24_000;
    public static final long DAY_TICKS = 60_000;
    public static final float DAY_PER_TICK = (float) CLOCK_DAY / DAY_TICKS;
    public static final double DAY_RATE = (double) CLOCK_DAY / DAY_TICKS;
    public static final long EARTH_ROTATION_TICKS = DAY_TICKS;
    public static final double SIZE_SCALE = 2.8;
    public static final double DISTANCE_SCALE = 2;
    public static final double ROUND_DISTANCE = 60 * CelestialBody.KSP_SCALE;
    public static double apart() { return ROUND_DISTANCE; }
    public static final double SPACE_REACH = 8_000;
    public static double spaceReach() { return 2 * SPACE_REACH * CelestialBody.ROUND_SIZE / 3; }
    public static final double MOON_ORBIT_RADIUS = 12_000 * DISTANCE_SCALE;
    public static double moonOrbitRadius() { return MOON_ORBIT_RADIUS * CelestialBody.ROUND_MOON_ORBIT; }
    public static long moonMonth() { return Gravity.periodTicks(moonOrbitRadius(), Gravity.mu(EARTH)); }
    public static long moonDay() { return Math.round(1 / (1.0 / moonMonth() + 1.0 / MarsOrbit.earthYear())); }
    public static final double MOON_ORBIT_INCLINATION = Math.toRadians(5.14);
    public static final CelestialBody EARTH = new CelestialBody("earth", Level.OVERWORLD,
            Vec3.ZERO, 960 * SIZE_SCALE, 51.2 / SIZE_SCALE, EARTH_ROTATION_TICKS, 0, id("textures/environment/earth.png"));
    public static final CelestialBody MOON = new CelestialBody("moon", MOON_DIMENSION, new Vec3(MOON_ORBIT_RADIUS, 0, 0),
            MoonLandforms.HALF_SIZE * SIZE_SCALE, MoonLandforms.SURFACE_SCALE / SIZE_SCALE,
            1, 1, id("textures/environment/moon.png"));
    public static final double MOON_NEAR_SIDE_X = 3 * 2 * MoonLandforms.HALF_SIZE * MoonLandforms.SURFACE_SCALE;
    public static final double MARS_GROUND_HALF_SIZE = 511, MARS_GROUND_SCALE = 51.2;
    public static final CelestialBody MARS = new CelestialBody("mars", MARS_DIMENSION,
            Vec3.ZERO, MARS_GROUND_HALF_SIZE * SIZE_SCALE, MARS_GROUND_SCALE / SIZE_SCALE, Math.round(24_660 / DAY_RATE), 0, id("textures/environment/mars.png"));
    public static final long VENUS_SOLAR_DAY = 48_000;
    public static final CelestialBody VENUS = new CelestialBody("venus", VENUS_DIMENSION, Vec3.ZERO,
            VenusLandforms.HALF_SIZE * SIZE_SCALE, VenusLandforms.SURFACE_SCALE / SIZE_SCALE,
            -Math.round(VENUS_SOLAR_DAY / DAY_RATE), 0, id("textures/environment/venus.png"));
    public static final double VENUS_CLOUD_BASE = 330, VENUS_CLOUD_TOPS = 458;
    public static final long MERCURY_SOLAR_DAY = 72_000;
    public static long mercurySiderealDay() { return Math.round(1 / (1.0 / MERCURY_SOLAR_DAY - 1.0 / MercuryOrbit.mercuryYear())); }
    public static final CelestialBody MERCURY = new CelestialBody("mercury", MERCURY_DIMENSION, Vec3.ZERO,
            MercuryLandforms.HALF_SIZE * SIZE_SCALE, MercuryLandforms.SURFACE_SCALE / SIZE_SCALE,
            MERCURY_SOLAR_DAY, 0, id("textures/environment/mercury.png"));
    public static final double JUPITER_SIZE = 11.2;
    public static final double JUPITER_GRAVITY = 0.8;
    public static double giantSpaceGravity(CelestialBody giant) { return (giant == SATURN ? SATURN_GRAVITY : JUPITER_GRAVITY) / CelestialBody.KSP_SCALE; }
    public static final long JUPITER_DAY = Math.round(144_000 * CelestialBody.KSP_SCALE);
    public static final CelestialBody JUPITER = new CelestialBody("jupiter", JUPITER_DIMENSION, Vec3.ZERO,
            960 * SIZE_SCALE * JUPITER_SIZE, CelestialBody.OUTER_SIZE, JUPITER_DAY, 0, id("textures/environment/jupiter.png"));
    public static final double SATURN_SIZE = 9.45;
    public static final double SATURN_GRAVITY = 1.065;
    public static final long SATURN_DAY = Math.round(154_600 * CelestialBody.KSP_SCALE);
    public static final ResourceKey<Level> SATURN_DIMENSION = dimension("saturn");
    public static final CelestialBody SATURN = new CelestialBody("saturn", SATURN_DIMENSION, Vec3.ZERO,
            960 * SIZE_SCALE * SATURN_SIZE, CelestialBody.OUTER_SIZE, SATURN_DAY, 0, id("textures/environment/saturn.png"));
    public static boolean giant(CelestialBody body) { return body == JUPITER || body == SATURN; }
    public static final ResourceKey<Level> CERES_DIMENSION = dimension("ceres"), VESTA_DIMENSION = dimension("vesta"),
            PALLAS_DIMENSION = dimension("pallas"), HYGIEA_DIMENSION = dimension("hygiea");
    private static double beltRadius(double km) { return km / 6371 * 960 * SIZE_SCALE * CelestialBody.ROUND_SIZE; }
    public static final long CERES_DAY = spun(72_800), VESTA_DAY = spun(44_800), PALLAS_DAY = spun(65_700), HYGIEA_DAY = spun(-115_800);
    private static long spun(long day) { return Math.round(day * Math.sqrt(CelestialBody.KSP_SCALE)); }
    private static final double BELT_GROUND = 25.6 / SIZE_SCALE;
    public static final CelestialBody CERES = new CelestialBody("ceres", CERES_DIMENSION, Vec3.ZERO,
            beltRadius(469.7) / CelestialBody.ROUND_SIZE, BELT_GROUND, CERES_DAY, 0, id("textures/environment/ceres.png"));
    public static final CelestialBody VESTA = new CelestialBody("vesta", VESTA_DIMENSION, Vec3.ZERO,
            beltRadius(262.7) / CelestialBody.ROUND_SIZE, BELT_GROUND, VESTA_DAY, 0, id("textures/environment/vesta.png"));
    public static final CelestialBody PALLAS = new CelestialBody("pallas", PALLAS_DIMENSION, Vec3.ZERO,
            beltRadius(256.0) / CelestialBody.ROUND_SIZE, BELT_GROUND, PALLAS_DAY, 0, id("textures/environment/pallas.png"));
    public static final CelestialBody HYGIEA = new CelestialBody("hygiea", HYGIEA_DIMENSION, Vec3.ZERO,
            beltRadius(216.5) / CelestialBody.ROUND_SIZE, BELT_GROUND, HYGIEA_DAY, 0, id("textures/environment/hygiea.png"));
    public static final List<CelestialBody> BELT_WORLDS = List.of(CERES, VESTA, PALLAS, HYGIEA);
    public static boolean inBelt(CelestialBody body) { return BELT_WORLDS.contains(body); }
    public static final BeltOrbit CERES_ORBIT = BeltOrbit.real(2.7675, 0.0785, 10.59, 80.27, 153.91, 100),
            VESTA_ORBIT = BeltOrbit.real(2.3615, 0.0894, 7.14, 103.80, 255.46, -60),
            PALLAS_ORBIT = BeltOrbit.real(2.7724, 0.2302, 34.84, 172.92, 123.79, 200),
            HYGIEA_ORBIT = BeltOrbit.real(3.1415, 0.1146, 3.83, 283.18, 235.57, 20);
    @Nullable
    public static BeltOrbit beltOrbit(String id) {
        return switch (id) {
            case "ceres" -> CERES_ORBIT;
            case "vesta" -> VESTA_ORBIT;
            case "pallas" -> PALLAS_ORBIT;
            case "hygiea" -> HYGIEA_ORBIT;
            default -> null;
        };
    }
    public static double beltGravity(CelestialBody body) {
        return switch (body.id()) {
            case "ceres" -> 0.0285;
            case "vesta" -> 0.0255;
            case "pallas" -> 0.0214;
            default -> 0.0127;
        };
    }
    public static final ResourceKey<Level> TITAN_DIMENSION = dimension("titan"), RHEA_DIMENSION = dimension("rhea"),
            IAPETUS_DIMENSION = dimension("iapetus"), DIONE_DIMENSION = dimension("dione");
    public static final CelestialBody TITAN = new CelestialBody("titan", TITAN_DIMENSION, Vec3.ZERO,
            beltRadius(2574.7) / CelestialBody.ROUND_SIZE, BELT_GROUND, 1, 1, id("textures/environment/titan.png"));
    public static final CelestialBody RHEA = new CelestialBody("rhea", RHEA_DIMENSION, Vec3.ZERO,
            beltRadius(763.8) / CelestialBody.ROUND_SIZE, BELT_GROUND, 1, 1, id("textures/environment/rhea.png"));
    public static final CelestialBody IAPETUS = new CelestialBody("iapetus", IAPETUS_DIMENSION, Vec3.ZERO,
            beltRadius(734.5) / CelestialBody.ROUND_SIZE, BELT_GROUND, 1, 1, id("textures/environment/iapetus.png"));
    public static final CelestialBody DIONE = new CelestialBody("dione", DIONE_DIMENSION, Vec3.ZERO,
            beltRadius(561.4) / CelestialBody.ROUND_SIZE, BELT_GROUND, 1, 1, id("textures/environment/dione.png"));
    public static final List<CelestialBody> SATURN_MOONS = List.of(DIONE, RHEA, TITAN, IAPETUS);
    public static boolean saturnMoon(@Nullable CelestialBody body) { return body != null && SATURN_MOONS.contains(body); }
    public static final List<CelestialBody> ICY_MOON_WORLDS = List.of(RHEA, DIONE, IAPETUS);
    public static boolean icyMoonWorld(@Nullable CelestialBody body) { return body != null && ICY_MOON_WORLDS.contains(body); }
    @Nullable
    public static CelestialBody icyMoonOf(ResourceKey<Level> dimension) {
        for (CelestialBody moon : ICY_MOON_WORLDS) if (moon.surfaceDimension().equals(dimension)) return moon;
        return null;
    }
    private static final double SATURN_KM = 60_268;
    public static final MoonOrbit DIONE_ORBIT = MoonOrbit.round(SATURN, 377_396 / SATURN_KM, 0.0022, 40, 300),
            RHEA_ORBIT = MoonOrbit.round(SATURN, 527_108 / SATURN_KM, 0.0013, 200, 170),
            TITAN_ORBIT = MoonOrbit.round(SATURN, 1_221_870 / SATURN_KM, 0.0288, 110, 50),
            IAPETUS_ORBIT = MoonOrbit.round(SATURN, 23.6, 0.0286, 290, 250);
    public static final double IAPETUS_RADII_THEN = 22.64;
    public static final ResourceKey<Level> IO_DIMENSION = dimension("io"), EUROPA_DIMENSION = dimension("europa"),
            GANYMEDE_DIMENSION = dimension("ganymede"), CALLISTO_DIMENSION = dimension("callisto");
    public static final CelestialBody IO = new CelestialBody("io", IO_DIMENSION, Vec3.ZERO,
            beltRadius(1821.6) / CelestialBody.ROUND_SIZE, BELT_GROUND, 1, 1, id("textures/environment/io.png"));
    public static final CelestialBody EUROPA = new CelestialBody("europa", EUROPA_DIMENSION, Vec3.ZERO,
            beltRadius(1560.8) / CelestialBody.ROUND_SIZE, BELT_GROUND, 1, 1, id("textures/environment/europa.png"));
    public static final CelestialBody GANYMEDE = new CelestialBody("ganymede", GANYMEDE_DIMENSION, Vec3.ZERO,
            beltRadius(2634.1) / CelestialBody.ROUND_SIZE, BELT_GROUND, 1, 1, id("textures/environment/ganymede.png"));
    public static final CelestialBody CALLISTO = new CelestialBody("callisto", CALLISTO_DIMENSION, Vec3.ZERO,
            beltRadius(2410.3) / CelestialBody.ROUND_SIZE, BELT_GROUND, 1, 1, id("textures/environment/callisto.png"));
    public static final List<CelestialBody> JUPITER_MOONS = List.of(IO, EUROPA, GANYMEDE, CALLISTO);
    public static boolean jupiterMoon(@Nullable CelestialBody body) { return body != null && JUPITER_MOONS.contains(body); }
    public static final List<CelestialBody> JUPITER_MOON_WORLDS = List.of(IO, EUROPA, GANYMEDE, CALLISTO);
    public static boolean jupiterMoonWorld(@Nullable CelestialBody body) { return body != null && JUPITER_MOON_WORLDS.contains(body); }
    public static final List<CelestialBody> AIRLESS_MOON_WORLDS = List.of(RHEA, DIONE, IAPETUS, IO, EUROPA, GANYMEDE, CALLISTO);
    public static boolean airlessMoonWorld(@Nullable CelestialBody body) { return body != null && AIRLESS_MOON_WORLDS.contains(body); }
    public static final List<CelestialBody> MOON_WORLDS = List.of(RHEA, DIONE, IAPETUS, IO, EUROPA, GANYMEDE, CALLISTO, TITAN);
    public static boolean moonWorld(@Nullable CelestialBody body) { return body != null && MOON_WORLDS.contains(body); }
    @Nullable
    public static CelestialBody airlessMoonOf(ResourceKey<Level> dimension) {
        for (CelestialBody moon : AIRLESS_MOON_WORLDS) if (moon.surfaceDimension().equals(dimension)) return moon;
        return null;
    }
    @Nullable
    public static CelestialBody jupiterMoonOf(ResourceKey<Level> dimension) {
        for (CelestialBody moon : JUPITER_MOON_WORLDS) if (moon.surfaceDimension().equals(dimension)) return moon;
        return null;
    }
    public static final List<CelestialBody> PLANET_MOONS = List.of(DIONE, RHEA, TITAN, IAPETUS, IO, EUROPA, GANYMEDE, CALLISTO);
    public static boolean planetMoon(@Nullable CelestialBody body) { return saturnMoon(body) || jupiterMoon(body); }
    private static final double JUPITER_KM = 71_492;
    public static final double CALLISTO_BROUGHT_IN = 0.7;
    public static final MoonOrbit IO_ORBIT = MoonOrbit.round(JUPITER, 421_700 / JUPITER_KM, 0.0041, 80, 230),
            EUROPA_ORBIT = MoonOrbit.round(JUPITER, 671_034 / JUPITER_KM, 0.0094, 250, 150),
            GANYMEDE_ORBIT = MoonOrbit.round(JUPITER, 1_070_412 / JUPITER_KM, 0.0013, 170, 20),
            CALLISTO_ORBIT = MoonOrbit.round(JUPITER, CALLISTO_BROUGHT_IN * 1_882_709 / JUPITER_KM, 0.0074, 320, 300);
    public static final ResourceKey<Level> GARGANTUA_DIMENSION = dimension("gargantua");
    public static final CelestialBody GARGANTUA = new CelestialBody("gargantua", GARGANTUA_DIMENSION, Gargantua.ORIGIN,
            Gargantua.HORIZON / CelestialBody.ROUND_SIZE, BELT_GROUND, 0, 0, id("textures/environment/gargantua.png"));
    public static final ResourceKey<Level> PANTAGRUEL_DIMENSION = dimension("pantagruel"), PANURGE_DIMENSION = dimension("panurge"),
            THELEME_DIMENSION = dimension("theleme");
    public static final long PANURGE_DAY = spun(144_000), THELEME_DAY = spun(48_000);
    public static final CelestialBody PANTAGRUEL = new CelestialBody("pantagruel", PANTAGRUEL_DIMENSION, Vec3.ZERO,
            beltRadius(6371.0) / CelestialBody.ROUND_SIZE, BELT_GROUND, 1, 1, id("textures/environment/pantagruel.png"));
    public static final CelestialBody PANURGE = new CelestialBody("panurge", PANURGE_DIMENSION, Vec3.ZERO,
            beltRadius(5415.0) / CelestialBody.ROUND_SIZE, BELT_GROUND, PANURGE_DAY, 1, id("textures/environment/panurge.png"));
    public static final CelestialBody THELEME = new CelestialBody("theleme", THELEME_DIMENSION, Vec3.ZERO,
            beltRadius(6052.0) / CelestialBody.ROUND_SIZE, BELT_GROUND, THELEME_DAY, 1, id("textures/environment/theleme.png"));
    public static final List<CelestialBody> GARGANTUA_PLANETS = List.of(PANTAGRUEL, PANURGE, THELEME);
    public static boolean gargantuaPlanet(@Nullable CelestialBody body) { return body != null && GARGANTUA_PLANETS.contains(body); }
    public static final MoonOrbit PANTAGRUEL_ORBIT = MoonOrbit.round(GARGANTUA, 15, 0.002, 30, 200),
            PANURGE_ORBIT = MoonOrbit.round(GARGANTUA, 50, 0.03, 120, 80),
            THELEME_ORBIT = MoonOrbit.round(GARGANTUA, 150, 0.02, 250, 320);
    @Nullable
    public static MoonOrbit gargantuaOrbit(String id) {
        return switch (id) {
            case "pantagruel" -> PANTAGRUEL_ORBIT;
            case "panurge" -> PANURGE_ORBIT;
            case "theleme" -> THELEME_ORBIT;
            default -> null;
        };
    }
    public static double gargantuaPlanetGravity(CelestialBody body) {
        return switch (body.id()) {
            case "pantagruel" -> 1.3;
            case "panurge" -> 0.8;
            default -> 0.9;
        };
    }
    public static final ResourceKey<Level> WORMHOLE_DIMENSION = dimension("wormhole"), FAR_WORMHOLE_DIMENSION = dimension("far_wormhole");
    public static final CelestialBody WORMHOLE = new CelestialBody("wormhole", WORMHOLE_DIMENSION, Vec3.ZERO,
            Gargantua.MOUTH_RADIUS / CelestialBody.ROUND_SIZE, BELT_GROUND, 0, 0, id("textures/environment/wormhole.png"));
    public static final CelestialBody FAR_WORMHOLE = new CelestialBody("far_wormhole", FAR_WORMHOLE_DIMENSION, Gargantua.ORIGIN.add(0, 0, Gargantua.FAR_MOUTH_OUT),
            Gargantua.MOUTH_RADIUS / CelestialBody.ROUND_SIZE, BELT_GROUND, 0, 0, id("textures/environment/wormhole.png"));
    public static boolean wormhole(@Nullable CelestialBody body) { return body == WORMHOLE || body == FAR_WORMHOLE; }
    public static boolean inGargantuasSystem(@Nullable CelestialBody body) {
        return body == GARGANTUA || body == FAR_WORMHOLE || gargantuaPlanet(body);
    }
    public static double sizeFactor(CelestialBody body) { return CelestialBody.ROUND_SIZE; }
    public static boolean grewLast(@Nullable CelestialBody body) {
        return giant(body) || planetMoon(body) || inGargantuasSystem(body) || wormhole(body);
    }

    @Nullable
    public static MoonOrbit moonOrbit(String id) {
        return switch (id) {
            case "titan" -> TITAN_ORBIT;
            case "rhea" -> RHEA_ORBIT;
            case "iapetus" -> IAPETUS_ORBIT;
            case "dione" -> DIONE_ORBIT;
            case "io" -> IO_ORBIT;
            case "europa" -> EUROPA_ORBIT;
            case "ganymede" -> GANYMEDE_ORBIT;
            case "callisto" -> CALLISTO_ORBIT;
            default -> null;
        };
    }
    public static double moonGravity(CelestialBody body) {
        return switch (body.id()) {
            case "titan" -> 0.1378;
            case "rhea" -> 0.0269;
            case "iapetus" -> 0.0227;
            case "io" -> 0.1831;
            case "europa" -> 0.1340;
            case "ganymede" -> 0.1456;
            case "callisto" -> 0.1259;
            default -> 0.0236;
        };
    }
    @Nullable
    public static CelestialBody parent(@Nullable CelestialBody body) {
        return body == null ? null : body == MOON ? EARTH : saturnMoon(body) ? SATURN : jupiterMoon(body) ? JUPITER : null;
    }
    public static List<CelestialBody> moonsOf(@Nullable CelestialBody body) {
        return body == SATURN ? SATURN_MOONS : body == JUPITER ? JUPITER_MOONS : body == EARTH ? List.of(MOON) : List.of();
    }
    public static final List<CelestialBody> NO_WORLD_YET = List.of(CERES, VESTA, PALLAS, HYGIEA);
    public static boolean noWorldYet(@Nullable CelestialBody body) { return body != null && NO_WORLD_YET.contains(body); }
    public static final List<CelestialBody> VISIBLE = List.of(EARTH, MOON, MARS, VENUS, MERCURY, JUPITER, CERES, VESTA, PALLAS, HYGIEA, SATURN,
            DIONE, RHEA, TITAN, IAPETUS, IO, EUROPA, GANYMEDE, CALLISTO, WORMHOLE, GARGANTUA, PANTAGRUEL, PANURGE, THELEME, FAR_WORMHOLE);
    public static final List<CelestialBody> ALL = List.of(EARTH, MOON, MARS, VENUS, MERCURY, JUPITER, SATURN, RHEA, DIONE, IAPETUS,
            IO, EUROPA, GANYMEDE, CALLISTO, TITAN, PANTAGRUEL, PANURGE, THELEME);
    public static double sunDistance() { return MarsOrbit.earthRadius(); }
    public static double sunHalfSize() { return sunDistance() * 0.026; }

    public static double daylightAngle(double dayTime) {
        double phase = (dayTime % 24_000) / 24_000.0 - 0.25;
        phase -= Math.floor(phase);
        return (2 * phase + (1 - Math.cos(phase * Math.PI)) / 2) / 3 * (2 * Math.PI);
    }

    public static Vec3 sunPosition(double gameTime) {
        long length = MarsOrbit.earthYear();
        double year = SpaceTime.phase(gameTime, length);
        return new Vec3(-MarsOrbit.earthRadius() * Math.cos(year), 0, -MarsOrbit.earthRadius() * Math.sin(year));
    }

    private record DayReading(double gameTime, double dayTime, double rate) {
        double at(double time) { return dayTime + rate * (time - gameTime); }
    }
    private static volatile DayReading serverDay = new DayReading(0, 0, DAY_RATE), clientDay = new DayReading(0, 0, DAY_RATE);
    private static volatile Thread clientThread;
    private static final ThreadLocal<DayReading> DAY_OVERRIDE = new ThreadLocal<>();
    private static DayReading reading() {
        DayReading override = DAY_OVERRIDE.get();
        return override != null ? override : Thread.currentThread() == clientThread ? clientDay : serverDay;
    }
    public static double dayTime(double gameTime) { return reading().at(gameTime); }
    public static double dayRate() { return reading().rate(); }
    public static void serverDayClock(long gameTime, double dayTime, double rate) { serverDay = new DayReading(gameTime, dayTime, rate); }
    public static void serverDayClock(long gameTime, double dayTime, boolean running) { serverDayClock(gameTime, dayTime, running ? DAY_RATE : 0); }
    public static void clientDayClock(long gameTime, double dayTime, double rate) {
        clientDay = new DayReading(gameTime, dayTime, rate);
        clientThread = Thread.currentThread();
    }
    public static <T> T atDayTime(double gameTime, double dayTime, Supplier<T> work) {
        DayReading before = DAY_OVERRIDE.get();
        DAY_OVERRIDE.set(new DayReading(gameTime, dayTime, DAY_RATE));
        try { return work.get(); } finally { if (before == null) DAY_OVERRIDE.remove(); else DAY_OVERRIDE.set(before); }
    }
    public static double exactDayTime(Level level) { return level.getDayTime() + level.getDayTimeFraction(); }
    public static double dayPerTick(Level level) {
        float per = level.getDayTimePerTick();
        return per < 0 ? 1 : per;
    }
    public static void moveDayOn(Level level, double ticks, LongConsumer set) {
        setExactDay(level, exactDayTime(level) + ticks, set);
    }
    public static void setExactDay(Level level, double day, LongConsumer set) {
        long whole = (long) Math.floor(day);
        set.accept(whole);
        level.setDayTimeFraction((float) (day - whole));
    }
    public static double dayAhead(double gameTime) { return dayTime(gameTime) - DAY_RATE * SpaceTime.at(gameTime); }
    public static double dayAlong(double dayAhead, double spaceTime) { return dayAhead + DAY_RATE * spaceTime; }

    public static volatile double moonClockShift;
    private static final ThreadLocal<Double> MOON_SHIFT_OVERRIDE = new ThreadLocal<>();
    public static double moonShift() {
        Double override = MOON_SHIFT_OVERRIDE.get();
        return override != null ? override : moonClockShift;
    }
    public static <T> T atMoonShift(double shift, Supplier<T> work) {
        Double before = MOON_SHIFT_OVERRIDE.get();
        MOON_SHIFT_OVERRIDE.set(shift);
        try { return work.get(); } finally { if (before == null) MOON_SHIFT_OVERRIDE.remove(); else MOON_SHIFT_OVERRIDE.set(before); }
    }
    public static Vec3 moonSurfaceSun(double surfaceX, double surfaceZ, double gameTime) {
        Vec3 sun = sunPosition(gameTime);
        return turnedOntoFace(MOON, sun, sun.distanceTo(MOON.center(gameTime)), surfaceX, surfaceZ, gameTime);
    }

    public static Vec3 earthSurfaceSun(double surfaceX, double surfaceZ, double gameTime) {
        if (PlanetShape.round()) return sunPosition(gameTime);
        Vec3 center = EARTH.center(gameTime), sun = sunPosition(gameTime);
        var spawn = EARTH.faceFrame(CubeFace.TOP, gameTime);
        Vec3 local = spawn.toSurface(sun.subtract(center).normalize());
        return center.add(EARTH.frameAt(surfaceX, surfaceZ, gameTime).toSpace(local).scale(sun.distanceTo(center)));
    }

    public static final double MARS_AXIAL_TILT = Math.toRadians(25.2);
    static final double MARS_NOON_AZIMUTH = Math.toRadians(0 - 35);
    static double marsNoonAzimuth() { return PlanetShape.round() ? -MARS_NOON_AZIMUTH : MARS_NOON_AZIMUTH; }

    public static double marsSunDistance(double gameTime) { return sunDistance() * MarsOrbit.sunDistanceRatio(gameTime); }

    public static Vec3 marsSurfaceSun(double surfaceX, double surfaceZ, double gameTime, double dayTime) {
        return atDayTime(gameTime, dayTime, () -> marsSurfaceSun(surfaceX, surfaceZ, gameTime));
    }
    public static Vec3 marsSurfaceSun(double surfaceX, double surfaceZ, double gameTime) {
        return turnedOntoFace(MARS, sunPosition(gameTime), marsSunDistance(gameTime), surfaceX, surfaceZ, gameTime);
    }
    private static Vec3 turnedOntoFace(CelestialBody body, Vec3 sunPosition, double distance, double surfaceX, double surfaceZ, double gameTime) {
        Vec3 center = body.center(gameTime);
        Vec3 sun = sunPosition.subtract(center).normalize();
        Vec3 round = body.toSpaceDirection(body.bodyDirectionAt(surfaceX, surfaceZ), gameTime);
        Vec3 face = body.frameAt(surfaceX, surfaceZ, gameTime).up();
        var turn = new Quaterniond().rotationTo(round.x, round.y, round.z, face.x, face.y, face.z);
        var turned = turn.transform(new Vector3d(sun.x, sun.y, sun.z));
        return center.add(new Vec3(turned.x, turned.y, turned.z).scale(distance));
    }

    private static final double VENUS_NOON_LONGITUDE = 0;
    static double venusSubsolarAngle(double dayTime) {
        double hour = Math.floorMod((long) Math.floor(dayTime) - 6000, VENUS_SOLAR_DAY) + (dayTime - Math.floor(dayTime));
        return Math.toRadians(VENUS_NOON_LONGITUDE - VenusLandforms.LON_OFFSET) + hour / VENUS_SOLAR_DAY * 2 * Math.PI;
    }
    public static double venusSunDistance(double gameTime) { return sunDistance() * VenusOrbit.sunDistanceRatio(gameTime); }
    public static Vec3 venusSurfaceSun(double surfaceX, double surfaceZ, double gameTime, double dayTime) {
        return atDayTime(gameTime, dayTime, () -> venusSurfaceSun(surfaceX, surfaceZ, gameTime));
    }
    public static Vec3 venusSurfaceSun(double surfaceX, double surfaceZ, double gameTime) {
        return turnedOntoFace(VENUS, sunPosition(gameTime), venusSunDistance(gameTime), surfaceX, surfaceZ, gameTime);
    }

    public static Vec3 mercurySunPosition(double gameTime) {
        double subsolar = Math.toRadians(MercuryOrbit.subsolarLongitude(gameTime) - MercuryLandforms.LON_OFFSET);
        Vec3 body = new Vec3(Math.cos(subsolar), 0, -Math.sin(subsolar));
        return MERCURY.center(gameTime).add(MERCURY.toSpaceDirection(body, gameTime).scale(mercurySunDistance(gameTime)));
    }
    public static double mercurySunDistance(double gameTime) { return sunDistance() * MercuryOrbit.surfaceSunDistanceRatio(gameTime); }
    public static Vec3 mercurySurfaceSun(double surfaceX, double surfaceZ, double gameTime) {
        return turnedOntoFace(MERCURY, mercurySunPosition(gameTime), mercurySunDistance(gameTime), surfaceX, surfaceZ, gameTime);
    }

    public static double jupiterSunDistance(double gameTime) { return sunDistance() * JupiterOrbit.sunDistanceRatio(gameTime); }
    public static Vec3 jupiterSurfaceSun(double surfaceX, double surfaceZ, double gameTime) {
        return turnedOntoFace(JUPITER, sunPosition(gameTime), jupiterSunDistance(gameTime), surfaceX, surfaceZ, gameTime);
    }

    public static double saturnSunDistance(double gameTime) { return sunDistance() * SaturnOrbit.sunDistanceRatio(gameTime); }
    public static Vec3 saturnSurfaceSun(double surfaceX, double surfaceZ, double gameTime) {
        return turnedOntoFace(SATURN, sunPosition(gameTime), saturnSunDistance(gameTime), surfaceX, surfaceZ, gameTime);
    }
    public static Vec3 giantSurfaceSun(CelestialBody giant, double surfaceX, double surfaceZ, double gameTime) {
        return giant == SATURN ? saturnSurfaceSun(surfaceX, surfaceZ, gameTime) : jupiterSurfaceSun(surfaceX, surfaceZ, gameTime);
    }
    public static Vec3 saturnMoonSurfaceSun(CelestialBody moon, double surfaceX, double surfaceZ, double gameTime) {
        return turnedOntoFace(moon, sunPosition(gameTime), saturnSunDistance(gameTime), surfaceX, surfaceZ, gameTime);
    }
    public static Vec3 moonWorldSurfaceSun(CelestialBody moon, double surfaceX, double surfaceZ, double gameTime) {
        double away = parent(moon) == JUPITER ? jupiterSunDistance(gameTime) : saturnSunDistance(gameTime);
        return turnedOntoFace(moon, sunPosition(gameTime), away, surfaceX, surfaceZ, gameTime);
    }

    public static Vec3 gargantuaPlanetSurfaceSun(CelestialBody planet, double surfaceX, double surfaceZ, double gameTime) {
        return turnedOntoFace(planet, Gargantua.ORIGIN, planet.center(gameTime).distanceTo(Gargantua.ORIGIN), surfaceX, surfaceZ, gameTime);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(BeyondTheCosmos.MOD_ID, path);
    }
    private static ResourceKey<Level> dimension(String path) {
        return ResourceKey.create(Registries.DIMENSION, id(path));
    }
    public static Optional<CelestialBody> forSurface(ResourceKey<Level> dimension) {
        return ALL.stream().filter(body -> body.surfaceDimension().equals(dimension)).findFirst();
    }
    public static boolean isCosmos(ResourceKey<Level> dimension) {
        return dimension.equals(SPACE) || dimension.equals(MOON_DIMENSION) || dimension.equals(MERCURY_DIMENSION) || airlessMoonOf(dimension) != null;
    }
    public static double atmosphereProgress(double earthY) {
        double end = CosmosConfig.EARTH_EXIT_Y.get();
        return Math.clamp((earthY - 256) / (end - 256), 0, 1);
    }
    private CelestialBodies() {}
}
