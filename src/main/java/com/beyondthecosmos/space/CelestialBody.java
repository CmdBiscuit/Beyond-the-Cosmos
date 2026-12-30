package com.beyondthecosmos.space;

import com.beyondthecosmos.world.MercuryLandforms;
import com.beyondthecosmos.world.VenusLandforms;
import java.util.IdentityHashMap;
import java.util.Locale;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Cube worlds: the same faces and bounds drive rendering and physical entry zones. */
public record CelestialBody(String id, ResourceKey<Level> surfaceDimension, Vec3 referenceCenter,
                            double halfSize, double surfaceScale, long rotationPeriodTicks, long orbitPeriodTicks,
                            ResourceLocation texture) {
    public static final double SURFACE_DATUM = 64;
    public static final double ROUND_SIZE = 36 * CelestialBody.KSP_SCALE;
    public static final double KSP_SCALE = 6.2;
    public static final double OUTER_SIZE = 36;
    public static final double ROUND_MOON_ORBIT = 60 * CelestialBody.KSP_SCALE;
    private static final double MOST_LATITUDE = Math.toRadians(89.5);

    @Override public double halfSize() { return halfSize * ROUND_SIZE; }
    public double roundHalfSize() { return halfSize(); }
    public double roundSurfaceScale() { return surfaceScale(); }
    @Override public long rotationPeriodTicks() {
        return switch (id) {
            case "moon" -> CelestialBodies.moonMonth();
            case "mercury" -> CelestialBodies.mercurySiderealDay();
            case "titan", "rhea", "iapetus", "dione", "io", "europa", "ganymede", "callisto" -> CelestialBodies.moonOrbit(id).period();
            case "pantagruel" -> CelestialBodies.PANTAGRUEL_ORBIT.period();
            default -> rotationPeriodTicks;
        };
    }
    @Override public long orbitPeriodTicks() {
        if (id.equals("moon")) return CelestialBodies.moonMonth();
        MoonOrbit moon = CelestialBodies.moonOrbit(id);
        if (moon == null) moon = CelestialBodies.gargantuaOrbit(id);
        return moon != null ? moon.period() : orbitPeriodTicks;
    }
    @Override public double surfaceScale() { return surfaceScale / ROUND_SIZE; }
    public int exitAltitude() {
        return switch (id) {
            case "earth" -> CosmosConfig.EARTH_EXIT_Y.get();
            case "mars" -> CosmosConfig.MARS_EXIT_Y.get();
            case "venus" -> CosmosConfig.VENUS_EXIT_Y.get();
            case "mercury" -> CosmosConfig.MERCURY_EXIT_Y.get();
            case "jupiter" -> CosmosConfig.JUPITER_EXIT_Y.get();
            case "saturn" -> CosmosConfig.SATURN_EXIT_Y.get();
            default -> CosmosConfig.MOON_EXIT_Y.get();
        };
    }
    public double launchClearance() { return (exitAltitude() - SURFACE_DATUM) / surfaceScale(); }
    public double entryClearance() { return (exitAltitude() - 16 - SURFACE_DATUM) / surfaceScale(); }
    public double entryHalfSize() { return halfSize() + entryClearance(); }
    public double surfaceAltitude(double clearance) { return SURFACE_DATUM + clearance * surfaceScale(); }
    public ResourceLocation textureForFace(CubeFace face) {
        String path = texture.getPath();
        return ResourceLocation.fromNamespaceAndPath(texture.getNamespace(),
                path.substring(0, path.length() - 4) + "_" + face.name().toLowerCase(Locale.ROOT) + ".png");
    }
    private long surfaceStrip(double x) {
        return (long) Math.floor((x + halfSize * surfaceScale) / (2 * halfSize * surfaceScale));
    }

    public double groundScaleAt(double surfaceZ) {
        return PlanetShape.round() ? surfaceScale() * Math.cosh(surfaceZ / groundRadius()) : surfaceScale();
    }
    public double groundScaleAt(Vec3 spacePosition, double gameTime) {
        if (!PlanetShape.round()) return surfaceScale();
        Vec3 d = toBodyDirection(spacePosition.subtract(center(gameTime)), gameTime).normalize();
        return surfaceScale() / Math.cos(Math.min(Math.abs(Math.asin(Math.clamp(d.y, -1, 1))), MOST_LATITUDE));
    }
    private double groundRadius() { return halfSize * surfaceScale; }
    private double groundLongitudeOrigin() { return id.equals("earth") ? -Math.PI / 2 : 0; }
    public double mapLongitudeOffset() {
        return switch (id) {
            case "earth" -> 90;
            case "moon" -> 180;
            case "mars" -> 35;
            case "venus" -> VenusLandforms.LON_OFFSET;
            case "jupiter", "saturn", "ceres", "vesta", "pallas", "hygiea", "titan", "rhea", "iapetus", "dione",
                 "io", "europa", "ganymede", "callisto" -> 0;
            case "pantagruel", "panurge", "theleme" -> 0;
            default -> MercuryLandforms.LON_OFFSET;
        };
    }
    private static Vec3 roundDirection(double longitude, double latitude) {
        double c = Math.cos(latitude);
        return new Vec3(c * Math.cos(longitude), Math.sin(latitude), -c * Math.sin(longitude));
    }
    private static SurfaceFrame roundFrame(Vec3 direction) {
        double latitude = Math.asin(Math.clamp(direction.y, -1, 1)), longitude = Math.atan2(-direction.z, direction.x);
        double sinLat = Math.sin(latitude), cosLat = Math.cos(latitude), sinLon = Math.sin(longitude), cosLon = Math.cos(longitude);
        return new SurfaceFrame(new Vec3(-sinLon, 0, -cosLon), direction, new Vec3(sinLat * cosLon, -cosLat, -sinLat * sinLon));
    }
    private SurfaceFrame turned(SurfaceFrame frame, double gameTime) {
        return new SurfaceFrame(toSpaceDirection(frame.east, gameTime), toSpaceDirection(frame.up, gameTime),
                toSpaceDirection(frame.north, gameTime));
    }
    private static double asinh(double value) { return Math.log(value + Math.sqrt(value * value + 1)); }

    public Vec3 center(double gameTime) {
        var kept = REMEMBERED.get();
        if (kept == null) return centerNow(gameTime);
        Kept last = kept.get(this);
        if (last == null) kept.put(this, last = new Kept());
        else if (last.time == gameTime) return last.center;
        last.time = gameTime;
        return last.center = centerNow(gameTime);
    }
    private static final class Kept { double time = Double.NaN; Vec3 center; }
    private static final ThreadLocal<IdentityHashMap<CelestialBody, Kept>> REMEMBERED = new ThreadLocal<>();
    public static void remembering(Runnable work) {
        if (REMEMBERED.get() != null) { work.run(); return; }
        REMEMBERED.set(new IdentityHashMap<>());
        try { work.run(); } finally { REMEMBERED.remove(); }
    }
    private Vec3 centerNow(double gameTime) {
        if (id.equals("mars")) return MarsOrbit.center(gameTime);
        if (id.equals("venus")) return VenusOrbit.center(gameTime);
        if (id.equals("mercury")) return MercuryOrbit.center(gameTime);
        if (id.equals("jupiter")) return JupiterOrbit.center(gameTime);
        if (id.equals("saturn")) return SaturnOrbit.center(gameTime);
        BeltOrbit belt = CelestialBodies.beltOrbit(id);
        if (belt != null) return belt.center(gameTime);
        MoonOrbit moon = CelestialBodies.moonOrbit(id);
        if (moon != null) return moon.center(gameTime);
        MoonOrbit far = CelestialBodies.gargantuaOrbit(id);
        if (far != null) return far.center(gameTime);
        if (id.equals("wormhole")) return Gargantua.nearMouth(gameTime);
        if (id.equals("far_wormhole")) return Gargantua.farMouth(gameTime);
        int rock = Belt.rockOf(id);
        if (rock >= 0) return Belt.center(rock, gameTime);
        long period = orbitPeriodTicks();
        if (period == 0) return referenceCenter;
        double time = gameTime + CelestialBodies.moonShift();
        return orbitPlane(rotateY(orbitStart(), SpaceTime.phase(time, period)));
    }
    public Vec3 orbitalVelocity(double gameTime) {
        if (id.equals("mars")) return MarsOrbit.velocity(gameTime);
        if (id.equals("venus")) return VenusOrbit.velocity(gameTime);
        if (id.equals("mercury")) return MercuryOrbit.velocity(gameTime);
        if (id.equals("jupiter")) return JupiterOrbit.velocity(gameTime);
        if (id.equals("saturn")) return SaturnOrbit.velocity(gameTime);
        BeltOrbit belt = CelestialBodies.beltOrbit(id);
        if (belt != null) return belt.velocity(gameTime);
        MoonOrbit moon = CelestialBodies.moonOrbit(id);
        if (moon != null) return moon.velocity(gameTime);
        MoonOrbit far = CelestialBodies.gargantuaOrbit(id);
        if (far != null) return far.velocity(gameTime);
        if (id.equals("wormhole")) return Gargantua.nearMouthVelocity(gameTime);
        if (id.equals("far_wormhole")) return Gargantua.farMouthVelocity(gameTime);
        int rock = Belt.rockOf(id);
        if (rock >= 0) return Belt.velocity(rock, gameTime);
        long period = orbitPeriodTicks();
        if (period == 0) return Vec3.ZERO;
        double time = gameTime + CelestialBodies.moonShift();
        Vec3 position = rotateY(orbitStart(), SpaceTime.phase(time, period));
        double angularSpeed = 2 * Math.PI / period;
        return orbitPlane(new Vec3(angularSpeed * position.z, 0, -angularSpeed * position.x));
    }
    private Vec3 orbitStart() { return referenceCenter.scale(ROUND_MOON_ORBIT); }
    private Vec3 orbitPlane(Vec3 vector) {
        if (!id.equals("moon")) return vector;
        double angle = CelestialBodies.MOON_ORBIT_INCLINATION;
        return new Vec3(vector.x * Math.cos(angle) - vector.y * Math.sin(angle),
                vector.x * Math.sin(angle) + vector.y * Math.cos(angle), vector.z);
    }
    public double rotationRadians(double gameTime) {
        if (turnsWithDayClock()) return rotationAt(gameTime, CelestialBodies.dayTime(gameTime));
        MoonOrbit locked = CelestialBodies.moonOrbit(id);
        if (locked == null && id.equals("pantagruel")) locked = CelestialBodies.PANTAGRUEL_ORBIT;
        if (locked != null) return locked.facing(gameTime);
        double time = id.equals("moon") ? gameTime + CelestialBodies.moonShift() : gameTime;
        long period = rotationPeriodTicks();
        double turned = period == 0 ? 0 : SpaceTime.phase(time, period);
        return id.equals("mercury") ? turned - MercuryOrbit.aheadOfEven(time) : turned;
    }
    private boolean turnsWithDayClock() { return id.equals("earth") || id.equals("mars") || id.equals("venus"); }
    private double rotationAt(double gameTime, double dayTime) {
        Vec3 sun = tilt(CelestialBodies.sunPosition(gameTime).subtract(center(gameTime)), -axialTilt());
        return subsolarAzimuth(dayTime) - Math.atan2(sun.z, sun.x);
    }
    private double subsolarAzimuth(double dayTime) {
        return switch (id) {
            case "earth" -> Math.PI / 2 + CelestialBodies.daylightAngle(dayTime);
            case "mars" -> CelestialBodies.marsNoonAzimuth() + CelestialBodies.daylightAngle(dayTime);
            default -> -CelestialBodies.venusSubsolarAngle(dayTime);
        };
    }
    public double angularSpeed(double gameTime) {
        if (rotationPeriodTicks() == 0) return 0;
        if (turnsWithDayClock()) {
            double day = CelestialBodies.dayTime(gameTime);
            return CelestialBodies.dayRate() * wrapped(rotationAt(gameTime, day + 0.5) - rotationAt(gameTime, day - 0.5))
                    + wrapped(rotationAt(gameTime + 0.5, day) - rotationAt(gameTime - 0.5, day));
        }
        return wrapped(rotationRadians(gameTime + 0.5) - rotationRadians(gameTime - 0.5));
    }
    private static double wrapped(double angle) { return angle - 2 * Math.PI * Math.rint(angle / (2 * Math.PI)); }
    public double axialTilt() {
        return switch (id) {
            case "earth" -> EARTH_TILT;
            case "mars" -> -CelestialBodies.MARS_AXIAL_TILT;
            case "jupiter" -> JUPITER_TILT;
            case "saturn" -> SATURN_TILT;
            case "ceres" -> Math.toRadians(4);
            case "vesta" -> Math.toRadians(29);
            case "pallas" -> Math.toRadians(84);
            case "hygiea" -> Math.toRadians(60);
            case "titan", "rhea", "iapetus", "dione", "io", "europa", "ganymede", "callisto" -> CelestialBodies.moonOrbit(id).plane();
            default -> 0;
        };
    }
    public static final double EARTH_TILT = Math.toRadians(23.44);
    public static final double JUPITER_TILT = Math.toRadians(3.13);
    public static final double SATURN_TILT = -Math.toRadians(26.73);
    private static Vec3 tilt(Vec3 v, double angle) {
        if (angle == 0) return v;
        double cos = Math.cos(angle), sin = Math.sin(angle);
        return new Vec3(v.x, v.y * cos - v.z * sin, v.y * sin + v.z * cos);
    }
    private Vec3 orient(Vec3 v) { return id.equals("earth") && !PlanetShape.round() ? new Vec3(v.x, -v.z, v.y) : v; }
    private Vec3 unorient(Vec3 v) { return id.equals("earth") && !PlanetShape.round() ? new Vec3(v.x, v.z, -v.y) : v; }
    public Vec3 toSpaceDirection(Vec3 bodyDirection, double gameTime) {
        return tilt(rotateY(orient(bodyDirection), rotationRadians(gameTime)), axialTilt());
    }
    public Vec3 toBodyDirection(Vec3 spaceDirection, double gameTime) {
        return unorient(rotateY(tilt(spaceDirection, -axialTilt()), -rotationRadians(gameTime)));
    }
    public Vec3 spinAxis() { return tilt(new Vec3(0, 1, 0), axialTilt()); }
    private static Vec3 rotateY(Vec3 vector, double angle) {
        double cos = Math.cos(angle), sin = Math.sin(angle);
        return new Vec3(cos * vector.x + sin * vector.z, vector.y, -sin * vector.x + cos * vector.z);
    }
    public SurfaceFrame faceFrame(CubeFace face, double gameTime) {
        return turned(face.frame(), gameTime);
    }
    public SurfaceFrame frameAt(double surfaceX, double surfaceZ, double gameTime) {
        if (PlanetShape.round()) return turned(roundFrame(bodyDirectionAt(surfaceX, surfaceZ)), gameTime);
        return faceFrame(CubeFace.values()[(int) Math.floorMod(surfaceStrip(surfaceX), 6)], gameTime);
    }
    public SurfaceFrame frameOver(Vec3 spacePosition, double gameTime) {
        Vec3 relative = toBodyDirection(spacePosition.subtract(center(gameTime)), gameTime);
        if (PlanetShape.round()) return turned(roundFrame(relative.normalize()), gameTime);
        return faceFrame(CubeFace.facing(relative), gameTime);
    }
    public Vec3 upAt(Vec3 spacePosition, double gameTime) {
        if (PlanetShape.round()) return spacePosition.subtract(center(gameTime)).normalize();
        return faceFrame(CubeFace.facing(toBodyDirection(spacePosition.subtract(center(gameTime)), gameTime)), gameTime).up();
    }
    public Vec3 surfacePoint(double x, double z, double gameTime) {
        if (PlanetShape.round()) return center(gameTime).add(toSpaceDirection(bodyDirectionAt(x, z), gameTime).scale(halfSize()));
        var frame = frameAt(x, z, gameTime);
        double width = 2 * halfSize * surfaceScale;
        double faceX = (x - surfaceStrip(x) * width) / surfaceScale();
        double faceZ = halfSize() * (2 / Math.PI) * Math.atan(z / (halfSize * surfaceScale));
        return center(gameTime).add(frame.up.scale(halfSize())).add(frame.east.scale(faceX)).add(frame.north.scale(faceZ));
    }
    public Vec3 bodyDirectionAt(double x, double z) {
        if (PlanetShape.round()) {
            double latitude = -Math.atan(Math.sinh(z / groundRadius()));
            return roundDirection(x / groundRadius() + groundLongitudeOrigin(), Math.clamp(latitude, -MOST_LATITUDE, MOST_LATITUDE));
        }
        var frame = CubeFace.values()[(int) Math.floorMod(surfaceStrip(x), 6)].frame();
        double width = 2 * halfSize * surfaceScale;
        double faceX = (x - surfaceStrip(x) * width) / surfaceScale();
        double faceZ = halfSize() * (2 / Math.PI) * Math.atan(z / (halfSize * surfaceScale));
        return frame.up.scale(halfSize()).add(frame.east.scale(faceX)).add(frame.north.scale(faceZ)).normalize();
    }
    public Vec3 terrainDirectionAt(double x, double z) {
        Vec3 direction = bodyDirectionAt(x, z);
        return PlanetShape.round() && id.equals("mars") ? new Vec3(direction.x, direction.y, -direction.z) : direction;
    }
    public Vec3 launchPosition(double surfaceX, double surfaceZ, double gameTime) {
        return spacePosition(new Vec3(surfaceX, exitAltitude(), surfaceZ), gameTime);
    }
    public Vec3 spacePosition(Vec3 surfacePosition, double gameTime) {
        return surfacePoint(surfacePosition.x, surfacePosition.z, gameTime).add(
                frameAt(surfacePosition.x, surfacePosition.z, gameTime).up.scale((surfacePosition.y - SURFACE_DATUM) / surfaceScale()));
    }
    public Vec3 pointVelocity(Vec3 spacePosition, double gameTime) {
        Vec3 relative = tilt(spacePosition.subtract(center(gameTime)), -axialTilt());
        double angular = angularSpeed(gameTime);
        return orbitalVelocity(gameTime).add(tilt(new Vec3(angular * relative.z, 0, -angular * relative.x), axialTilt()));
    }
    public double carryWeight(Vec3 spacePosition, double gameTime) {
        double progress = Math.clamp((distanceToSurface(spacePosition, gameTime) - 2 * launchClearance()) / CARRY_FADE, 0, 1);
        return 1 - progress * progress * (3 - 2 * progress);
    }
    private static final double CARRY_FADE = 160;
    public double carryReach() { return 2 * launchClearance() + CARRY_FADE; }
    public Vec3 carryVelocity(Vec3 spacePosition, double gameTime) {
        double weight = carryWeight(spacePosition, gameTime);
        return weight <= 0 ? Vec3.ZERO : pointVelocity(spacePosition, gameTime).scale(weight);
    }
    public Vec3 motionToSpace(Vec3 motion, Vec3 position, SurfaceFrame frame, double time) {
        return motionToSpace(motion, position, frame, time, carryWeight(position, time));
    }
    public Vec3 motionToSpace(Vec3 motion, Vec3 position, SurfaceFrame frame, double time, double carried) {
        return frame.toSpace(surfaceToSpaceMotion(motion, position, time)).add(pointVelocity(position, time).scale(1 - carried));
    }
    /** A craft's speed out of this world, blocks a second: as many in space as in the world, and the ground's own motion. */
    public Vec3 craftToSpace(Vec3 velocity, Vec3 position, SurfaceFrame frame, double time) {
        return frame.toSpace(velocity).add(pointVelocity(position, time).scale(20));
    }
    public Vec3 motionToSurface(Vec3 motion, Vec3 position, SurfaceFrame frame, double time) {
        return motionToSurface(motion, position, frame, time, carryWeight(position, time));
    }
    public Vec3 motionToSurface(Vec3 motion, Vec3 position, SurfaceFrame frame, double time, double carried) {
        return spaceToSurfaceMotion(frame.toSurface(motion.subtract(pointVelocity(position, time).scale(1 - carried))), position, time);
    }
    public Vec3 surfaceToSpaceMotion(Vec3 local, Vec3 position, double time) {
        if (!PlanetShape.round()) return local.scale(1 / surfaceScale());
        double across = 1 / groundScaleAt(position, time), up = 1 / surfaceScale();
        return new Vec3(local.x * across, local.y * up, local.z * across);
    }
    public Vec3 spaceToSurfaceMotion(Vec3 local, Vec3 position, double time) {
        if (!PlanetShape.round()) return local.scale(surfaceScale());
        double across = groundScaleAt(position, time), up = surfaceScale();
        return new Vec3(local.x * across, local.y * up, local.z * across);
    }
    public Vec3 surfacePosition(Vec3 spacePosition, double anchorX, double y, double gameTime) {
        Vec3 relative = toBodyDirection(spacePosition.subtract(center(gameTime)), gameTime);
        if (PlanetShape.round()) {
            Vec3 d = relative.normalize();
            double latitude = Math.clamp(Math.asin(Math.clamp(d.y, -1, 1)), -MOST_LATITUDE, MOST_LATITUDE);
            double ground = groundRadius(), x = (Math.atan2(-d.z, d.x) - groundLongitudeOrigin()) * ground;
            double cycle = 2 * Math.PI * ground;
            x += Math.rint((anchorX - x) / cycle) * cycle;
            return new Vec3(x, y, -ground * asinh(Math.tan(latitude)));
        }
        CubeFace face = CubeFace.facing(relative);
        var frame = face.frame();
        double width = 2 * halfSize * surfaceScale, half = halfSize();
        double x = Math.clamp(relative.dot(frame.east), -half + 0.00001, half - 0.00001) * surfaceScale() + face.ordinal() * width;
        double cycle = width * 6;
        x += Math.rint((anchorX - x) / cycle) * cycle;
        double normalizedZ = Math.clamp(relative.dot(frame.north) / half, -0.999999999, 0.999999999);
        double z = Math.tan(normalizedZ * Math.PI / 2) * halfSize * surfaceScale;
        return new Vec3(x, y, z);
    }
    public Vec3 arrivalPosition(Vec3 spacePosition, double anchorX, double gameTime) {
        return surfacePosition(spacePosition, anchorX, Math.clamp(surfaceAltitude(distanceToSurface(spacePosition, gameTime)),
                exitAltitude() - 64, exitAltitude() - 16), gameTime);
    }
    public double distanceToSurface(Vec3 spacePosition, double gameTime) {
        if (PlanetShape.round()) return spacePosition.distanceTo(center(gameTime)) - halfSize();
        Vec3 p = toBodyDirection(spacePosition.subtract(center(gameTime)), gameTime);
        return Math.max(Math.abs(p.x), Math.max(Math.abs(p.y), Math.abs(p.z))) - halfSize();
    }
    public record SurfaceFrame(Vec3 east, Vec3 up, Vec3 north) {
        public SurfaceFrame interpolate(SurfaceFrame other, double amount) {
            if (amount <= 0) return this;
            if (amount >= 1) return other;
            Quaterniond a = rotation(), b = other.rotation();
            a.slerp(b, amount);
            return new SurfaceFrame(rotate(a, 1, 0, 0), rotate(a, 0, 1, 0), rotate(a, 0, 0, 1));
        }
        public Quaterniond rotation() {
            return new Quaterniond().setFromNormalized(new Matrix3d(
                    east.x, east.y, east.z, up.x, up.y, up.z, north.x, north.y, north.z));
        }
        private static Vec3 rotate(Quaterniond q, double x, double y, double z) {
            Vector3d v = q.transform(new Vector3d(x, y, z));
            return new Vec3(v.x, v.y, v.z);
        }
        public Vec3 toSpace(Vec3 local) {
            return east.scale(local.x).add(up.scale(local.y)).add(north.scale(local.z));
        }
        public Vec3 toSurface(Vec3 space) {
            return new Vec3(space.dot(east), space.dot(up), space.dot(north));
        }
    }
}
