package com.beyondthecosmos.space;

/** Jupiter's own world, under its cloud tops. */
public final class JupiterWorld {
    public static final double[] DECK_TOPS = {200, -420, -1040}, DECK_BASES = {72, -548, -1168};
    public static final double CRUSH_FROM = -600;
    public static final double NOTHING_BELOW = -2000;
    public static final double SCALE_HEIGHT = 480;
    private static final double THINS_FROM = 600;

    public static double pressure(double y) {
        double edge = CelestialBodies.JUPITER.exitAltitude();
        if (y >= edge) return 0;
        if (y > THINS_FROM) return bars(THINS_FROM) * (edge - y) / (edge - THINS_FROM);
        return bars(y);
    }
    private static double bars(double y) { return Math.exp((CelestialBody.SURFACE_DATUM - y) / SCALE_HEIGHT); }

    public static double celsius(double y) {
        return Math.max(110, 165 * Math.pow(Math.max(pressure(y), 1.0E-6), 0.3)) - 273.15;
    }

    public static double lightAt(double y) {
        double[] under = {1, 0.6, 0.33, 0.12};
        double light = under[0];
        for (int k = 0; k < 3; k++) {
            if (y >= DECK_TOPS[k]) return light;
            double through = smooth((DECK_TOPS[k] - y) / (DECK_TOPS[k] - DECK_BASES[k]));
            light = under[k] + (under[k + 1] - under[k]) * through;
            if (y > DECK_BASES[k]) return light;
        }
        return light * (1 - smooth((DECK_BASES[2] - y) / (DECK_BASES[2] + 1800)));
    }

    public static double inDeck(int k, double y) {
        return smooth((y - DECK_BASES[k]) / 20) * (1 - smooth((y - DECK_TOPS[k] + 20) / 20));
    }
    public static double inCloud(double y) {
        return Math.max(inDeck(0, y), Math.max(inDeck(1, y), inDeck(2, y)));
    }

    private static double smooth(double t) { t = Math.clamp(t, 0, 1); return t * t * (3 - 2 * t); }
    private JupiterWorld() {}
}
