package com.beyondthecosmos.suit;

/** How a player floats in space. */
public final class FloatPose {
    public static final float ARM_FORWARD = -0.70f, ARM_OUT = 0.38f, LEG_FORWARD = -0.40f, LEG_OUT = 0.12f;
    public static final float HOVER_ARM_FORWARD = -0.12f, HOVER_ARM_OUT = 0.36f, HOVER_LEG_FORWARD = 0.06f, HOVER_LEG_OUT = 0.07f;
    public static final double EASE_PER_SECOND = 7;

    private static double wave(double seconds, double period, double phase) { return Math.sin(2 * Math.PI * seconds / period + phase); }
    private static double phase(int seed, int wave) {
        long mixed = (seed * 0x9E3779B97F4A7C15L) ^ (wave * 0xC2B2AE3D27D4EB4FL);
        mixed ^= mixed >>> 31;
        return (mixed & 0xFFFF) / 65536.0 * 2 * Math.PI;
    }

    public static float[] limbs(double seconds, int seed, int pushing, boolean floating) {
        float armX = floating ? ARM_FORWARD : HOVER_ARM_FORWARD, armZ = floating ? ARM_OUT : HOVER_ARM_OUT;
        float legX = floating ? LEG_FORWARD : HOVER_LEG_FORWARD, legZ = floating ? LEG_OUT : HOVER_LEG_OUT, lag = 0;
        if ((pushing & 1) != 0) { armX += 0.65f; legX += 0.55f; }
        if ((pushing & 2) != 0) { armX -= 0.45f; legX -= 0.42f; }
        if ((pushing & 16) != 0) { armX += 0.35f; armZ -= 0.10f; legX += 0.30f; legZ -= 0.05f; }
        if ((pushing & 32) != 0) { armX -= 0.55f; armZ += 0.15f; legX -= 0.30f; legZ += 0.10f; }
        if ((pushing & 4) != 0) lag += 0.24f;
        if ((pushing & 8) != 0) lag -= 0.24f;
        if ((pushing & 64) != 0) { armX += 0.10f; armZ += 0.55f; legZ += 0.10f; }
        double drift = floating ? (pushing == 0 ? 1 : 0.5) : 0.35, t = seconds;
        float[] aim = new float[8];
        aim[0] = armX + (float) (drift * (0.16 * wave(t, 5.3, phase(seed, 0)) + 0.07 * wave(t, 3.1, phase(seed, 1))));
        aim[1] = armZ + lag + (float) (drift * (0.10 * wave(t, 6.7, phase(seed, 2)) + 0.04 * wave(t, 2.9, phase(seed, 3))));
        aim[2] = armX + (float) (drift * (0.16 * wave(t, 5.9, phase(seed, 4)) + 0.07 * wave(t, 3.4, phase(seed, 5))));
        aim[3] = -armZ + lag - (float) (drift * (0.10 * wave(t, 6.1, phase(seed, 6)) + 0.04 * wave(t, 3.7, phase(seed, 7))));
        aim[4] = legX + (float) (drift * (0.10 * wave(t, 6.3, phase(seed, 8)) + 0.05 * wave(t, 4.1, phase(seed, 9))));
        aim[5] = legZ + lag + (float) (drift * 0.05 * wave(t, 7.1, phase(seed, 10)));
        aim[6] = legX + (float) (drift * (0.10 * wave(t, 5.7, phase(seed, 11)) + 0.05 * wave(t, 3.9, phase(seed, 12))));
        aim[7] = -legZ + lag - (float) (drift * 0.05 * wave(t, 6.9, phase(seed, 13)));
        return aim;
    }

    public static double[] body(double seconds, int seed) {
        return new double[] {
                0.055 * wave(seconds, 8.3, phase(seed, 20)) + 0.02 * wave(seconds, 4.7, phase(seed, 21)),
                0.035 * wave(seconds, 9.1, phase(seed, 22)),
                0.045 * wave(seconds, 7.4, phase(seed, 23)) + 0.015 * wave(seconds, 3.9, phase(seed, 24)),
                0.05 * wave(seconds, 5.6, phase(seed, 25))};
    }

    public static final class Eased {
        public float hold;
        public final float[] limbs = new float[8];
        private boolean started;
        public void step(double seconds, boolean held, float[] aim) {
            float ease = (float) (1 - Math.exp(-seconds * EASE_PER_SECOND));
            if (!started) {
                System.arraycopy(aim, 0, limbs, 0, 8);
                started = true;
            }
            hold += ((held ? 1 : 0) - hold) * ease;
            for (int i = 0; i < 8; i++) limbs[i] += (aim[i] - limbs[i]) * ease;
        }
    }

    private FloatPose() {}
}
