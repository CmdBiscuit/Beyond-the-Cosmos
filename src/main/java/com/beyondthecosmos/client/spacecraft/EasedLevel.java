package com.beyondthecosmos.client.spacecraft;

import net.minecraft.util.Mth;

final class EasedLevel {
    private final int release;
    private final float rise;
    private float before, now, from;
    private int falling;

    EasedLevel(int release, float rise) { this.release = release; this.rise = rise; }

    void tick(float target) {
        before = now;
        if (target >= now) { now += (target - now) * rise; from = now; falling = 0; }
        else now = Math.max(target, from * (1 - smooth(++falling / (float) release)));
    }
    float at(float partialTick) { return Mth.lerp(partialTick, before, now); }
    void reset() { before = now = from = 0; falling = 0; }

    static float smooth(float x) {
        x = Mth.clamp(x, 0, 1);
        return x * x * (3 - 2 * x);
    }
}
