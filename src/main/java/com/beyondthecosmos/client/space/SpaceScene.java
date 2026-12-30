package com.beyondthecosmos.client.space;

import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.GiantWorld;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.StarSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** Immutable per-frame inputs. */
public record SpaceScene(Vec3 observerPosition, @Nullable CelestialBody surfaceBody,
                         @Nullable CelestialBody.SurfaceFrame localFrame, double gameTime, double haze,
                         double dayTime, Vec3 sunPosition) {
    public SpaceScene(Vec3 observerPosition, @Nullable CelestialBody surfaceBody,
                      @Nullable CelestialBody.SurfaceFrame localFrame, double gameTime, double haze, double dayTime) {
        this(observerPosition, surfaceBody, localFrame, gameTime, haze, dayTime,
                StarSystem.of(observerPosition).star(gameTime));
    }
    public StarSystem system() { return StarSystem.of(observerPosition); }
    public SpaceScene(Vec3 observerPosition, @Nullable CelestialBody surfaceBody,
                      @Nullable CelestialBody.SurfaceFrame localFrame, double gameTime, double haze) {
        this(observerPosition, surfaceBody, localFrame, gameTime, haze, gameTime);
    }
    public SpaceScene(Vec3 observerPosition, @Nullable CelestialBody surfaceBody,
                      @Nullable CelestialBody.SurfaceFrame localFrame, double gameTime) {
        this(observerPosition, surfaceBody, localFrame, gameTime, 0);
    }
    public static SpaceScene from(ClientLevel level, Camera camera, float partialTick) {
        double gameTime = SpaceClock.drawn(level, partialTick);
        if (level.dimension().equals(CelestialBodies.MOON_DIMENSION)) {
            Vec3 local = camera.getPosition();
            var frame = CelestialBodies.MOON.frameAt(local.x, local.z, gameTime);
            Vec3 observer = CelestialBodies.MOON.spacePosition(local, gameTime);
            return new SpaceScene(observer, CelestialBodies.MOON, frame, gameTime, 0, level.getDayTime(),
                    nearSpace(CelestialBodies.MOON, local, sunFor(CelestialBodies.MOON, local, gameTime), gameTime));
        }
        if (level.dimension().equals(CelestialBodies.MARS_DIMENSION)) {
            Vec3 local = camera.getPosition();
            var frame = CelestialBodies.MARS.frameAt(local.x, local.z, gameTime);
            Vec3 observer = CelestialBodies.MARS.spacePosition(local, gameTime);
            double haze = 0.5 * (1 - Math.clamp((local.y - 160) / (CelestialBodies.MARS.exitAltitude() - 160), 0, 1));
            return new SpaceScene(observer, CelestialBodies.MARS, frame, gameTime, haze, level.getDayTime(),
                    nearSpace(CelestialBodies.MARS, local, sunFor(CelestialBodies.MARS, local, gameTime), gameTime));
        }
        if (level.dimension().equals(CelestialBodies.VENUS_DIMENSION)) {
            Vec3 local = camera.getPosition();
            var frame = CelestialBodies.VENUS.frameAt(local.x, local.z, gameTime);
            Vec3 observer = CelestialBodies.VENUS.spacePosition(local, gameTime);
            double haze = 1 - VenusDimensionEffects.clearSky(local.y);
            return new SpaceScene(observer, CelestialBodies.VENUS, frame, gameTime, haze, level.getDayTime(),
                    nearSpace(CelestialBodies.VENUS, local, sunFor(CelestialBodies.VENUS, local, gameTime), gameTime));
        }
        if (level.dimension().equals(CelestialBodies.MERCURY_DIMENSION)) {
            Vec3 local = camera.getPosition();
            var frame = CelestialBodies.MERCURY.frameAt(local.x, local.z, gameTime);
            Vec3 observer = CelestialBodies.MERCURY.spacePosition(local, gameTime);
            return new SpaceScene(observer, CelestialBodies.MERCURY, frame, gameTime, 0, level.getDayTime(),
                    nearSpace(CelestialBodies.MERCURY, local, sunFor(CelestialBodies.MERCURY, local, gameTime), gameTime));
        }
        if (level.dimension().equals(CelestialBodies.TITAN_DIMENSION)) {
            Vec3 local = camera.getPosition();
            var frame = CelestialBodies.TITAN.frameAt(local.x, local.z, gameTime);
            Vec3 observer = CelestialBodies.TITAN.spacePosition(local, gameTime);
            double haze = 1 - TitanDimensionEffects.clearSky(local.y);
            return new SpaceScene(observer, CelestialBodies.TITAN, frame, gameTime, haze, level.getDayTime(),
                    nearSpace(CelestialBodies.TITAN, local, sunFor(CelestialBodies.TITAN, local, gameTime), gameTime));
        }
        CelestialBody gargantuas = GargantuaWorldEffects.planetOf(level.dimension());
        if (gargantuas != null) {
            Vec3 local = camera.getPosition();
            var frame = gargantuas.frameAt(local.x, local.z, gameTime);
            Vec3 observer = gargantuas.spacePosition(local, gameTime);
            double haze = GargantuaWorldEffects.haze(gargantuas, local.y);
            return new SpaceScene(observer, gargantuas, frame, gameTime, haze, level.getDayTime(),
                    nearSpace(gargantuas, local, sunFor(gargantuas, local, gameTime), gameTime));
        }
        CelestialBody icyMoon = CelestialBodies.airlessMoonOf(level.dimension());
        if (icyMoon != null) {
            Vec3 local = camera.getPosition();
            var frame = icyMoon.frameAt(local.x, local.z, gameTime);
            Vec3 observer = icyMoon.spacePosition(local, gameTime);
            return new SpaceScene(observer, icyMoon, frame, gameTime, 0, level.getDayTime(),
                    nearSpace(icyMoon, local, sunFor(icyMoon, local, gameTime), gameTime));
        }
        CelestialBody giant = GiantWorld.of(level.dimension());
        if (giant != null) {
            GiantLook.use(level);
            Vec3 local = camera.getPosition();
            var frame = giant.frameAt(local.x, local.z, gameTime);
            Vec3 observer = giant.spacePosition(local, gameTime);
            double haze = 1 - JupiterDimensionEffects.clearSky(local.y);
            return new SpaceScene(observer, giant, frame, gameTime, haze, level.getDayTime(),
                    nearSpace(giant, local, sunFor(giant, local, gameTime), gameTime));
        }
        return spaceScene(camera, gameTime, level.getDayTime());
    }
    public static SpaceScene spaceScene(Camera camera, double gameTime) {
        return spaceScene(camera, gameTime, camera.getEntity() == null
                ? gameTime : camera.getEntity().level().getDayTime());
    }
    public static SpaceScene spaceScene(Camera camera, double gameTime, double dayTime) {
        Vec3 observer = SpaceFrame.toTrue(camera.getPosition(), gameTime);
        if (camera.getEntity() != null) {
            double eye = camera.getEntity().getEyeHeight();
            Vec3 stands = cabinUp(camera);
            Vec3 feet = observer.subtract(stands.scale(eye));
            for (var body : CelestialBodies.ALL) {
                double distance = body.distanceToSurface(feet, gameTime);
                double whole = body.launchClearance() + 32;
                if (distance > whole + 96) continue;
                Vec3 up = body.upAt(feet, gameTime);
                double weight = 1 - Math.clamp((distance - whole) / 96, 0, 1);
                observer = observer.add(up.scale(eye / body.surfaceScale()).subtract(stands.scale(eye)).scale(weight));
                break;
            }
        }
        return new SpaceScene(observer, null, null, gameTime, 0, dayTime);
    }
    private static final boolean SABLE = ModList.get().isLoaded("sable");
    private static Vec3 cabinUp(Camera camera) {
        Vec3 up = SABLE && camera.getEntity() instanceof LocalPlayer player
                ? SableCrew.cabinUp(player) : null;
        return up == null ? new Vec3(0, 1, 0) : up;
    }
    public static Vec3 nearSpace(CelestialBody body, Vec3 eye, Vec3 surfaceSun, double gameTime) {
        double share = ShaderPacks.inUse() ? 0 : ExitView.share(body, eye.y);
        Vec3 star = StarSystem.of(body.center(gameTime)).star(gameTime);
        return share <= 0 ? surfaceSun : turnedToward(body.spacePosition(eye, gameTime), surfaceSun, star, share);
    }
    private static Vec3 turnedToward(Vec3 observer, Vec3 from, Vec3 to, double share) {
        Vec3 a = from.subtract(observer), b = to.subtract(observer);
        double distance = a.length() + (b.length() - a.length()) * share;
        Vec3 direction = a.normalize().scale(1 - share).add(b.normalize().scale(share));
        if (direction.lengthSqr() < 1.0E-12) direction = b;
        return observer.add(direction.normalize().scale(distance));
    }
    public static SpaceScene earthSky(ClientLevel level, Camera camera, float partialTick, double haze) {
        double gameTime = SpaceClock.drawn(level, partialTick);
        Vec3 eye = camera.getPosition();
        var physical = CelestialBodies.EARTH.frameAt(eye.x, eye.z, gameTime);
        Vec3 observer = CelestialBodies.EARTH.spacePosition(eye, gameTime);
        return new SpaceScene(observer, CelestialBodies.EARTH, physical, gameTime, haze, level.getDayTime(),
                nearSpace(CelestialBodies.EARTH, eye, CelestialBodies.earthSurfaceSun(eye.x, eye.z, gameTime), gameTime));
    }
    public static Vec3 sunFor(@Nullable CelestialBody body, Vec3 surface, double gameTime) {
        if (body == CelestialBodies.EARTH) return CelestialBodies.earthSurfaceSun(surface.x, surface.z, gameTime);
        if (body == CelestialBodies.MOON) return CelestialBodies.moonSurfaceSun(surface.x, surface.z, gameTime);
        if (body == CelestialBodies.VENUS) return CelestialBodies.venusSurfaceSun(surface.x, surface.z, gameTime);
        if (body == CelestialBodies.MERCURY) return CelestialBodies.mercurySurfaceSun(surface.x, surface.z, gameTime);
        if (CelestialBodies.giant(body)) return CelestialBodies.giantSurfaceSun(body, surface.x, surface.z, gameTime);
        if (CelestialBodies.moonWorld(body)) return CelestialBodies.moonWorldSurfaceSun(body, surface.x, surface.z, gameTime);
        if (CelestialBodies.gargantuaPlanet(body)) return CelestialBodies.gargantuaPlanetSurfaceSun(body, surface.x, surface.z, gameTime);
        return body == CelestialBodies.MARS ? CelestialBodies.marsSurfaceSun(surface.x, surface.z, gameTime)
                : CelestialBodies.sunPosition(gameTime);
    }
    public Vec3 sunDirection() { return sunPosition.subtract(observerPosition).normalize(); }
    public Vec3 sunFrom(CelestialBody body) {
        Vec3 star = StarSystem.of(body.center(gameTime)).star(gameTime);
        Vec3 own = (body == CelestialBodies.MERCURY ? CelestialBodies.mercurySunPosition(gameTime) : star)
                .subtract(body.center(gameTime)).normalize();
        Vec3 real = (surfaceBody == CelestialBodies.MERCURY ? CelestialBodies.mercurySunPosition(gameTime) : system().star(gameTime))
                .subtract(observerPosition).normalize(), shown = sunDirection();
        if (real.dot(shown) > 1 - 1.0E-12) return own;
        var turned = new Quaterniond().rotationTo(real.x, real.y, real.z, shown.x, shown.y, shown.z)
                .transform(new Vector3d(own.x, own.y, own.z));
        return new Vec3(turned.x, turned.y, turned.z);
    }
    public Vec3 directionToLocal(Vec3 spaceDirection) {
        return localFrame == null ? spaceDirection : localFrame.toSurface(spaceDirection);
    }
    public double transmittance(Vec3 localDirection) {
        return transmittance(localDirection.x, localDirection.y, localDirection.z);
    }
    public double transmittance(double x, double y, double z) {
        if (haze <= 0) return 1;
        double length = Math.sqrt(x * x + y * y + z * z);
        double up = length < 1.0E-4 ? 0 : y / length;
        double clear = Math.clamp((up + 0.10) / 0.30, 0, 1);
        return 1 - haze * (1 - clear * clear * (3 - 2 * clear));
    }
}
