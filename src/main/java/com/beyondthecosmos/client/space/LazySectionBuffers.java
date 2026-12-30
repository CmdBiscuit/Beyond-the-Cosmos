package com.beyondthecosmos.client.space;

public final class LazySectionBuffers {
    public static final int NOT_MADE = -2;
    public static boolean making;
    public static long deferred, made;

    private LazySectionBuffers() {}
}
