package com.beyondthecosmos.client;

public final class FineMotionClock {
    public enum Way { WHOLE_MS, FRAME_START, SHOWN }

    private static volatile Way testWay;
    private static long lastStart = Long.MIN_VALUE, lastMotion = Long.MIN_VALUE, lastStep;
    private static Way lastWay = Way.WHOLE_MS;
    private static boolean lastShown;
    private static long dropped;

    public static Way way() {
        Way w = testWay;
        if (w != null) return w;
        return CosmosClientConfig.get(CosmosClientConfig.FINE_MOTION_CLOCK) ? Way.SHOWN : Way.WHOLE_MS;
    }

    public static boolean on() {
        return way() != Way.WHOLE_MS;
    }

    public static long motionTime(long now) {
        Way w = way();
        long candidate = now;
        boolean shown = false;
        if (w == Way.SHOWN) {
            long due = EvenFrameCap.heldSwapDue();
            long ahead = due == 0 ? 0 : due - System.nanoTime();
            if (ahead > 0) {
                candidate = now + ahead;
                shown = true;
            }
        }
        long motion = candidate;
        if (lastMotion != Long.MIN_VALUE && now > lastStart) {
            long real = now - lastStart;
            motion = Math.clamp(candidate, lastMotion + real / 2, lastMotion + real + real / 2);
        }
        if (lastMotion != Long.MIN_VALUE && motion < lastMotion) motion = lastMotion;
        lastStep = lastMotion == Long.MIN_VALUE ? 0 : motion - lastMotion;
        lastStart = now;
        lastMotion = motion;
        lastWay = w;
        lastShown = shown;
        return motion;
    }

    public static void wholeMilliseconds(long now, long step, boolean advanced) {
        if (!advanced) return;
        lastStep = step;
        lastStart = now;
        lastMotion = now;
        lastWay = Way.WHOLE_MS;
        lastShown = false;
    }

    public static void dropped(int ticks) {
        if (ticks > 10) dropped += ticks - 10;
    }

    public static void test(Way w) {
        testWay = w;
    }

    public static long lastStep() { return lastStep; }

    public static long lastStart() { return lastStart; }

    public static Way lastWay() { return lastWay; }
    public static boolean lastShown() { return lastShown; }

    public static long lastLead() { return lastWay == Way.WHOLE_MS ? 0 : lastMotion - lastStart; }

    public static long droppedTicks() { return dropped; }

    private FineMotionClock() {}
}
