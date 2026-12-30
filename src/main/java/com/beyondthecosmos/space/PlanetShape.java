package com.beyondthecosmos.space;

import java.util.Locale;
import java.util.function.Supplier;

/** Which planets a world has, chosen when it is first played with the mod. */
public enum PlanetShape {
    CUBE, ROUND;

    private static volatile PlanetShape server = CUBE, client = CUBE;
    private static volatile Thread clientThread;
    private static volatile boolean pending;

    public static PlanetShape current() {
        PlanetShape as = AS.get();
        return as != null ? as : Thread.currentThread() == clientThread ? client : server;
    }
    private static final ThreadLocal<PlanetShape> AS = new ThreadLocal<>();
    public static <T> T as(PlanetShape shape, Supplier<T> work) {
        PlanetShape before = AS.get();
        AS.set(shape);
        try { return work.get(); } finally { if (before == null) AS.remove(); else AS.set(before); }
    }
    public static boolean round() { return current() == ROUND; }
    public static boolean pending() { return pending; }

    public static void setServer(PlanetShape shape, boolean waiting) {
        server = shape;
        pending = waiting;
    }
    public static void setClient(PlanetShape shape) {
        client = shape;
        clientThread = Thread.currentThread();
    }
    public static void resetClient() { client = CUBE; }

    public String key() { return name().toLowerCase(Locale.ROOT); }
    public static PlanetShape byKey(String key) { return "round".equals(key) ? ROUND : CUBE; }
}
