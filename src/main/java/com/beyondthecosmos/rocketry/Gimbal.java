package com.beyondthecosmos.rocketry;

import java.util.List;
import org.joml.Matrix3dc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/** Engines that steer: as KSP's do. */
public final class Gimbal {
    public static final double MOST = Math.toRadians(5);

    public record Engine(Vector3dc at, Vector3dc way, double thrust) {}

    public static boolean leans(ThrusterBlockEntity engine) { return !(engine.getBlockState().getBlock() instanceof SolidBoosterBlock); }

    public static double strength(List<Engine> engines, Vector3dc centre, Matrix3dc inverseInertia, Vector3dc axis) {
        if (engines.isEmpty()) return 0;
        Vector3d through = inverseInertia.transform(new Vector3d(axis));
        double sum = 0;
        for (Engine engine : engines) sum += engine.thrust() * Math.sin(MOST) * across(through, engine.at(), engine.way(), centre).length();
        return sum;
    }

    public static Vector3d lean(Vector3dc at, Vector3dc way, Vector3dc centre, Matrix3dc inverseInertia, Vector3dc want) {
        double wanted = want.length();
        if (wanted < 1.0E-3) return new Vector3d(way);
        Vector3d side = across(inverseInertia.transform(new Vector3d(want).div(wanted)), at, way, centre);
        double length = side.length();
        if (length < 1.0E-12) return new Vector3d(way);
        double angle = MOST * Math.min(1, wanted);
        return new Vector3d(way).mul(Math.cos(angle)).fma(Math.sin(angle) / length, side);
    }

    private static Vector3d across(Vector3dc through, Vector3dc at, Vector3dc way, Vector3dc centre) {
        Vector3d best = new Vector3d(through).cross(new Vector3d(at).sub(centre));
        return best.fma(-best.dot(way), way);
    }

    private Gimbal() {}
}
