package com.beyondthecosmos.space;

/** How much of the Sun's disc shows past one world standing before it. */
public final class SunDisc {
    public static double shown(double apart, double wide, double sunWide) {
        if (wide >= sunWide) {
            double t = Math.clamp((apart - (wide - sunWide)) / (2 * sunWide), 0, 1);
            return t * t * (3 - 2 * t);
        }
        if (!(wide > 0)) return 1;
        double t = Math.clamp((apart - (sunWide - wide)) / (2 * wide), 0, 1), ratio = wide / sunWide;
        return 1 - ratio * ratio * (1 - t * t * (3 - 2 * t));
    }

    private SunDisc() {}
}
