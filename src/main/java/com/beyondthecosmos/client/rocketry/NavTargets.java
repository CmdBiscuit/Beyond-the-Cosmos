package com.beyondthecosmos.client.rocketry;

import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Where the map and the rocket's instruments meet. */
public final class NavTargets {
    private NavTargets() {}

    public record Burn(Vec3 deltaV, double secondsToNode) {}

    public static volatile Supplier<Burn> maneuver = () -> null;
    public static volatile DoubleSupplier fullThrottleAcceleration = () -> Double.NaN;

    @Nullable public static Burn maneuver() { return maneuver.get(); }
}
