package com.beyondthecosmos.space;

import net.minecraft.world.phys.Vec3;

public enum CubeFace {
    TOP(new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1)),
    EAST(new Vec3(0, -1, 0), new Vec3(1, 0, 0), new Vec3(0, 0, 1)),
    BOTTOM(new Vec3(-1, 0, 0), new Vec3(0, -1, 0), new Vec3(0, 0, 1)),
    WEST(new Vec3(0, 1, 0), new Vec3(-1, 0, 0), new Vec3(0, 0, 1)),
    SOUTH(new Vec3(1, 0, 0), new Vec3(0, 0, 1), new Vec3(0, -1, 0)),
    NORTH(new Vec3(1, 0, 0), new Vec3(0, 0, -1), new Vec3(0, 1, 0));

    private final CelestialBody.SurfaceFrame frame;
    CubeFace(Vec3 east, Vec3 up, Vec3 north) { frame = new CelestialBody.SurfaceFrame(east, up, north); }
    public CelestialBody.SurfaceFrame frame() { return frame; }
    public static CubeFace facing(Vec3 position) {
        double x = Math.abs(position.x), y = Math.abs(position.y), z = Math.abs(position.z);
        if (y >= x && y >= z) return position.y >= 0 ? TOP : BOTTOM;
        if (x >= z) return position.x >= 0 ? EAST : WEST;
        return position.z >= 0 ? SOUTH : NORTH;
    }
}
