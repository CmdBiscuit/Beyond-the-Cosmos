package com.beyondthecosmos.space;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Where something is and how it goes in true space. */
public record TrueMotion(Vec3 at, Vec3 velocity) {
    @Nullable public static TrueMotion of(ResourceKey<Level> world, Vec3 at, Vec3 velocity, double time) {
        if (world.equals(CelestialBodies.SPACE)) {
            var slot = SpaceFrame.at(at);
            return new TrueMotion(slot.toTrue(at, time), slot.trueVelocity(velocity, time));
        }
        var found = CelestialBodies.forSurface(world);
        if (found.isEmpty()) return null;
        var body = found.get();
        Vec3 place = body.spacePosition(at, time);
        var frame = body.frameAt(at.x, at.z, time);
        return new TrueMotion(place, body.motionToSpace(velocity.scale(1 / 20.0), place, frame, time, 0).scale(20));
    }

    public Around around(double time) {
        var ruler = Gravity.ruler(at, time);
        Vec3 from = at.subtract(ruler.center()), going = velocity.subtract(ruler.velocity().scale(20));
        double energy = going.lengthSqr() / 2 - ruler.mu() / Math.max(1.0E-9, from.length());
        return new Around(ruler, Orbit.of(ruler.mu(), from, going), energy);
    }
    public record Around(Gravity.Ruler ruler, Orbit orbit, double energy) {
        public double highest() {
            if (!(energy < 0)) return Double.POSITIVE_INFINITY;
            double half = -orbit.mu() / (2 * energy);
            return half * (1 + Math.min(1, orbit.eccentricity())) - ruler.radius();
        }
        public double lowest() { return orbit.lowest() - ruler.radius(); }
    }
}
