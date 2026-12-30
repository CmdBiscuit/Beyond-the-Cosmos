package com.beyondthecosmos.space;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;

/** Minecraft's saving of the chunks left behind, paced. */
public final class ChunkSavePace {
    public static final double BASE_MS = 5, MS_PER_OVER = 0.01;
    public static final int MINECRAFTS_LINE = 2000;
    private static final AtomicLong PASSES_HELD = new AtomicLong(), MOST_HELD = new AtomicLong();

    public static long budgetNanos(int over) {
        return (long) ((BASE_MS + MS_PER_OVER * Math.max(0, over)) * 1_000_000);
    }
    public static void held(int left) {
        PASSES_HELD.incrementAndGet();
        MOST_HELD.accumulateAndGet(left, Math::max);
    }
    public static String report() {
        return String.format(Locale.ROOT, "%d passes left saves for the next tick (at most %d)", PASSES_HELD.get(), MOST_HELD.get());
    }

    private ChunkSavePace() {}
}
