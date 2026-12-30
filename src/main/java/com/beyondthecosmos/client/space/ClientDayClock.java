package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.SpaceTime;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Keeps this client's reading of the shared day clock up to date from its own level. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class ClientDayClock {
    private static long lastGame = Long.MIN_VALUE;
    private static double lastDay;
    private static boolean running = true;

    @SubscribeEvent
    public static void tick(ClientTickEvent.Pre event) {
        var level = Minecraft.getInstance().level;
        if (level == null) { lastGame = Long.MIN_VALUE; return; }
        long game = level.getGameTime();
        double per = CelestialBodies.dayPerTick(level);
        long extra = SpaceTime.clientDayExtra();
        if (extra > 0) {
            CelestialBodies.moveDayOn(level, extra * per, level::setDayTime);
            double day = CelestialBodies.exactDayTime(level);
            running = true;
            lastGame = game; lastDay = day;
            CelestialBodies.clientDayClock(game + 1, day + per, per * (1.0 + extra));
            return;
        }
        double day = CelestialBodies.exactDayTime(level);
        if (game == lastGame + 1) {
            if (Math.abs(day - lastDay - per) < 1.0E-3) running = true;
            else if (day == lastDay) running = false;
        }
        lastGame = game; lastDay = day;
        CelestialBodies.clientDayClock(game, day, running ? per : 0);
    }
    private ClientDayClock() {}
}
