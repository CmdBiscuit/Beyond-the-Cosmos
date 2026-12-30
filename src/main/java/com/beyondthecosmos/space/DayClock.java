package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import net.minecraft.world.level.GameRules;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Keeps the server's reading of the shared day clock up to date. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class DayClock {
    @SubscribeEvent
    public static void starting(ServerStartingEvent event) {
        event.getServer().overworld().setDayTimePerTick(CelestialBodies.DAY_PER_TICK);
    }

    @SubscribeEvent
    public static void tick(ServerTickEvent.Pre event) {
        var overworld = event.getServer().overworld();
        boolean running = overworld.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT);
        double per = CelestialBodies.dayPerTick(overworld);
        CelestialBodies.serverDayClock(overworld.getGameTime() + 1, CelestialBodies.exactDayTime(overworld) + (running ? per : 0),
                running ? per * SpaceTime.rate() : 0);
    }
    private DayClock() {}
}
