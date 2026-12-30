package com.beyondthecosmos.client.rocketry;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.map.MapWorld;
import com.beyondthecosmos.client.map.WorldPointer;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.StarSystem;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.jetbrains.annotations.Nullable;

/** The navigation target: a world picked on M's map. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class NavTarget {
    @Nullable private static CelestialBody target;

    public static void set(@Nullable CelestialBody body) {
        target = body;
        WorldPointer.point(body == null ? null : MapWorld.of(body));
    }
    public static boolean is(CelestialBody body) { return target == body; }
    @Nullable public static CelestialBody get() { return target; }

    public record Seen(CelestialBody body, Vec3 direction, double distance, double closing, Vec3 relative) {}
    @Nullable public static Seen from(Vec3 at, Vec3 velocity, double time) {
        CelestialBody body = target;
        if (body == null) return null;
        Vec3 center = body.center(time);
        if (StarSystem.of(center) != StarSystem.of(at)) return null;
        Vec3 offset = center.subtract(at);
        double length = offset.length();
        if (length < 1) return null;
        Vec3 direction = offset.scale(1 / length);
        Vec3 relative = velocity.subtract(body.orbitalVelocity(time).scale(20));
        return new Seen(body, direction, Math.max(0, length - body.halfSize()), relative.dot(direction), relative);
    }

    @SubscribeEvent static void leftGame(ClientPlayerNetworkEvent.LoggingOut event) { target = null; }

    private NavTarget() {}
}
