package com.beyondthecosmos.client.space;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.GiantWorld;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** Which gas giant's own world the player's game is drawing. */
public final class GiantLook {
    private static CelestialBody body = CelestialBodies.JUPITER;
    private static boolean saturn;

    static void use(@Nullable Level level) {
        if (level == null) return;
        CelestialBody giant = GiantWorld.of(level.dimension());
        if (giant == null || giant == body) return;
        body = giant;
        saturn = giant == CelestialBodies.SATURN;
        JupiterDimensionEffects.look(saturn);
    }
    public static CelestialBody body() { return body; }
    public static boolean saturn() { return saturn; }
    static int storms() { return saturn ? 1 : 0; }
    static double wind() { return saturn ? -14 : -8; }

    private GiantLook() {}
}
