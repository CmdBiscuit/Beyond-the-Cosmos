package com.beyondthecosmos.client.space;

import com.beyondthecosmos.space.CelestialBody;
import net.minecraft.client.Minecraft;

/** A gas giant's cloud tops drifting on its winds, seen from space. */
public final class GiantFlow {
    public static final double CYCLE = 10;
    private static final double MOST = 0.25;
    private static final double WRAP = 1024;
    private static double cycles, ahead;
    private static long lastNanos;
    private static int frames;

    static float cycles() {
        long now = System.nanoTime();
        if (lastNanos != 0 && !Minecraft.getInstance().isPaused())
            cycles = (cycles + Math.clamp((now - lastNanos) / 1.0e9, 0, MOST) / CYCLE) % WRAP;
        lastNanos = now;
        frames++;
        return (float) ((cycles + ahead / CYCLE) % WRAP);
    }

    static float pace(CelestialBody body, SpaceScene scene) {
        double height = body.distanceToSurface(scene.observerPosition(), scene.gameTime());
        return (float) Math.clamp(height / (2 * body.halfSize()), 0.001, 1);
    }

    public static void ahead(double seconds) { ahead = seconds; }
    public static int frames() { return frames; }

    private GiantFlow() {}
}
