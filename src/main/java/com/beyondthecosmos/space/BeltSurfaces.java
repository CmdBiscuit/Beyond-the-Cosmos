package com.beyondthecosmos.space;

import net.minecraft.world.phys.Vec3;

/** The asteroid belt's four worlds have no world of their own to cross into yet. */
public final class BeltSurfaces {
    public static final double OVER = 2;

    public static Vec3 held(Vec3 local, Vec3 motion, double time) {
        var slot = SpaceFrame.at(local);
        Vec3 place = slot.toTrue(local, time);
        for (CelestialBody world : CelestialBodies.NO_WORLD_YET) {
            double above = world.distanceToSurface(place, time);
            if (above > OVER + 400) continue;
            Vec3 up = up(world, place, time);
            Vec3 against = slot.trueMotion(motion, time).subtract(world.orbitalVelocity(time));
            double down = -against.dot(up), room = Math.max(0, above - OVER);
            if (down > room) motion = motion.add(up.scale(down - room));
        }
        return motion;
    }
    public static Vec3 up(CelestialBody world, Vec3 place, double time) {
        Vec3 out = place.subtract(world.center(time));
        if (PlanetShape.round()) return out.normalize();
        Vec3 own = world.toBodyDirection(out, time);
        double x = Math.abs(own.x), y = Math.abs(own.y), z = Math.abs(own.z);
        Vec3 face = x >= y && x >= z ? new Vec3(Math.signum(own.x), 0, 0) : y >= z ? new Vec3(0, Math.signum(own.y), 0) : new Vec3(0, 0, Math.signum(own.z));
        return world.toSpaceDirection(face, time).normalize();
    }
    private BeltSurfaces() {}
}
