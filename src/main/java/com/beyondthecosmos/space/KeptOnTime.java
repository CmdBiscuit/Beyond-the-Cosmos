package com.beyondthecosmos.space;

import java.util.function.DoubleUnaryOperator;
import net.minecraft.world.phys.Vec3;

/** When a burn that leaves an orbit is made, kept on time. */
public final class KeptOnTime {
    public static final double STILL = 60;

    public static DoubleUnaryOperator passages(Orbit orbit, double then, Vec3 place) {
        Vec3 from = place.subtract(orbit.normal().scale(place.dot(orbit.normal())));
        if (from.lengthSqr() < 1.0E-9) return near -> Double.NaN;
        double anomaly = Math.atan2(from.dot(orbit.sideways()), from.dot(orbit.periapsis()));
        double lap = 20 * orbit.period();
        return near -> {
            double wait = 20 * orbit.after((near - then) / 20).timeTo(anomaly);
            return near + (wait > lap / 2 ? wait - lap : wait);
        };
    }

    public static double moment(double now, double node, double window, double lap, DoubleUnaryOperator passages) {
        if (node - now < 20 * STILL || !(lap > 0)) return Double.NaN;
        double time = passages.applyAsDouble(node - now > lap ? window : node);
        if (!Double.isFinite(time)) return Double.NaN;
        if (time < now) time += lap * Math.ceil((now - time) / lap);
        if (Math.abs(time - node) < 10) return Double.NaN;
        return time;
    }

    private KeptOnTime() {}
}
