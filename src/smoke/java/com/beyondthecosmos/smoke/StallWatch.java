package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/** Development aid: with -Dbeyondthecosmos.stallwatch=true. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class StallWatch {
    @SubscribeEvent public static void started(ServerStartedEvent event) {
        if (!Boolean.getBoolean("beyondthecosmos.stallwatch")) return;
        MinecraftServer server = event.getServer();
        Thread thread = server.getRunningThread();
        var watch = new Thread(() -> {
            int lastTick = -1; long since = System.currentTimeMillis();
            while (server.isRunning()) {
                try { Thread.sleep(250); } catch (InterruptedException e) { return; }
                int tick = server.getTickCount();
                long now = System.currentTimeMillis();
                if (tick != lastTick || server.isPaused()) { lastTick = tick; since = now; continue; }
                if (now - since < 700) continue;
                var out = new StringBuilder("STALLWATCH " + (now - since) + " ms at tick " + tick + "\n");
                for (var frame : thread.getStackTrace()) out.append("    at ").append(frame).append('\n');
                System.out.println(out);
            }
        }, "BeyondTheCosmos stall watch");
        watch.setDaemon(true);
        watch.start();
    }
    private StallWatch() {}
}
