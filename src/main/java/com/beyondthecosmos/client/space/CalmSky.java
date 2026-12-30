package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.SpaceTime;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** A calm picture under fast on-rails warp. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class CalmSky {
    private static final double FROM = 0.2, FULL = 0.7;
    private static final double EASE = 0.33;
    public static final float ANGLE = (float) (Math.acos(0.125) / (2 * Math.PI));

    private static float amount;
    private static long last;
    private static boolean steady;

    public static float amount() { return amount; }
    public static float shown() { return 1 - amount; }
    public static float light(float now, float steadyValue) { return amount <= 0 ? now : now + (steadyValue - now) * amount; }

    public static boolean steadyAngle() {
        return steady || amount >= 0.5f && ShaderPacks.inUse();
    }
    public static boolean blending() { return amount > 0 && !steady; }
    public static <T> T steadily(Supplier<T> ask) {
        boolean was = steady;
        steady = true;
        try { return ask.get(); } finally { steady = was; }
    }

    private static double wanted() {
        var level = Minecraft.getInstance().level;
        if (level == null) return 0;
        var world = CelestialBodies.forSurface(level.dimension());
        if (world.isEmpty()) return 0;
        var body = world.get();
        long period = Math.abs(body.rotationPeriodTicks());
        boolean dayClock = body == CelestialBodies.EARTH || body == CelestialBodies.MARS || body == CelestialBodies.VENUS;
        if (dayClock) period = CelestialBodies.CLOCK_DAY;
        if (period == 0) return 0;
        double rate = dayClock ? CelestialBodies.dayRate() : SpaceTime.rate();
        double turns = rate * 20 / period, t = Math.clamp((turns - FROM) / (FULL - FROM), 0, 1);
        return t * t * (3 - 2 * t);
    }

    @SubscribeEvent static void frame(RenderFrameEvent.Pre event) {
        long now = System.nanoTime();
        double seconds = last == 0 ? 0 : Math.min(0.25, (now - last) / 1.0E9), wanted = wanted();
        last = now;
        amount += (float) ((wanted - amount) * (1 - Math.exp(-seconds / EASE)));
        if (Math.abs(wanted - amount) < 0.002) amount = (float) wanted;
    }

    private CalmSky() {}
}
