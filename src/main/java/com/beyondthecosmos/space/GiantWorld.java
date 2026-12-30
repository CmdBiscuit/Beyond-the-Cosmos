package com.beyondthecosmos.space;

import java.util.List;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** The gas giants' own worlds, under their cloud tops: Jupiter's and Saturn's. */
public final class GiantWorld {
    public static final List<CelestialBody> GIANTS = List.of(CelestialBodies.JUPITER, CelestialBodies.SATURN);

    @Nullable public static CelestialBody of(ResourceKey<Level> dimension) {
        if (dimension.equals(CelestialBodies.JUPITER_DIMENSION)) return CelestialBodies.JUPITER;
        if (dimension.equals(CelestialBodies.SATURN_DIMENSION)) return CelestialBodies.SATURN;
        return null;
    }
    public static boolean is(ResourceKey<Level> dimension) { return of(dimension) != null; }

    public static double gravity(CelestialBody giant) {
        return giant == CelestialBodies.SATURN ? CelestialBodies.SATURN_GRAVITY : CelestialBodies.JUPITER_GRAVITY;
    }

    public static final double SATURN_SCALE_HEIGHT = 400;
    public static double pressure(CelestialBody giant, double y) {
        if (giant != CelestialBodies.SATURN) return JupiterWorld.pressure(y);
        double edge = giant.exitAltitude(), thins = 600;
        if (y >= edge) return 0;
        if (y > thins) return saturnBars(thins) * (edge - y) / (edge - thins);
        return saturnBars(y);
    }
    private static double saturnBars(double y) { return Math.exp((CelestialBody.SURFACE_DATUM - y) / SATURN_SCALE_HEIGHT); }

    public static double celsius(CelestialBody giant, double y) {
        if (giant != CelestialBodies.SATURN) return JupiterWorld.celsius(y);
        return Math.max(82, 134 * Math.pow(Math.max(pressure(giant, y), 1.0E-6), 0.3)) - 273.15;
    }

    private GiantWorld() {}
}
