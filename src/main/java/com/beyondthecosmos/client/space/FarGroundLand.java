package com.beyondthecosmos.client.space;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.world.IcyMoonGeography;
import com.beyondthecosmos.world.JupiterMoonGeography;
import com.beyondthecosmos.world.MercuryGeography;
import com.beyondthecosmos.world.MoonGeography;
import org.jetbrains.annotations.Nullable;

/** The ground of a world with no air. */
final class FarGroundLand {
    static final int LAVA = 63;
    private static final double CELL = 4;
    private static double lerp(double t, double a, double b) { return a + (b - a) * t; }

    interface Sampler {
        void sample(double x, double z, double[] out);
    }

    static boolean has(@Nullable CelestialBody body) { return of(body) != null; }

    @Nullable
    static Sampler of(@Nullable CelestialBody body) {
        if (body == null) return null;
        if (body == CelestialBodies.MOON) return (x, z, out) -> {
            var column = MoonGeography.at(x, z);
            out[0] = Math.ceil(column.height());
            out[1] = column.region().ordinal();
        };
        if (body == CelestialBodies.MERCURY) return (x, z, out) -> {
            double cx = Math.floor(x / CELL) * CELL, cz = Math.floor(z / CELL) * CELL, fx = (Math.floor(x) - cx) / CELL, fz = (Math.floor(z) - cz) / CELL;
            double height = MercuryGeography.at(cx, cz).height();
            if (fx > 0 || fz > 0) {
                double east = MercuryGeography.at(cx + CELL, cz).height(), south = MercuryGeography.at(cx, cz + CELL).height();
                double both = MercuryGeography.at(cx + CELL, cz + CELL).height();
                height = lerp(fz, lerp(fx, height, east), lerp(fx, south, both));
            }
            out[0] = Math.ceil(height);
            out[1] = MercuryGeography.at(x, z).region().ordinal();
        };
        var icy = IcyMoonGeography.moon(body);
        if (icy != null) return (x, z, out) -> {
            var column = IcyMoonGeography.at(icy, x, z);
            out[0] = Math.ceil(column.height());
            out[1] = column.region().ordinal();
        };
        var jupiter = JupiterMoonGeography.moon(body);
        if (jupiter != null) return (x, z, out) -> {
            var column = JupiterMoonGeography.at(jupiter, x, z);
            if (!Double.isNaN(column.lava())) {
                out[0] = Math.floor(column.lava());
                out[1] = LAVA;
            } else {
                out[0] = Math.ceil(column.height());
                out[1] = column.region().ordinal();
            }
        };
        return null;
    }

    private FarGroundLand() {}
}
