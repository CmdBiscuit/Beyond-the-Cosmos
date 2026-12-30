package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/** Development aid: with -Dbeyondthecosmos.fpsprobe=true. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class FrameRateProbe {
    private static final boolean ON = Boolean.getBoolean("beyondthecosmos.fpsprobe");
    private static final long[] TIMES = new long[4096];
    private static int count;
    private static long last, windowStart;
    private static String world = "";

    @SubscribeEvent
    public static void frame(RenderFrameEvent.Pre event) {
        if (!ON) return;
        var game = Minecraft.getInstance();
        String now = game.level == null ? "" : game.level.dimension().location().toString();
        long time = System.nanoTime();
        if (!now.equals(world) || game.level == null || game.screen != null) {
            world = now; count = 0; last = time; windowStart = time;
            return;
        }
        if (count < TIMES.length) TIMES[count++] = time - last;
        last = time;
        if (time - windowStart < 2_000_000_000L || count < 10) return;
        long[] sorted = Arrays.copyOf(TIMES, count);
        Arrays.sort(sorted);
        double seconds = (time - windowStart) / 1e9;
        System.out.printf("FPS_PROBE: %s %.1f fps, median %.2f ms, 1%% slowest %.2f ms, %dx%d%n", world, count / seconds,
                sorted[count / 2] / 1e6, sorted[Math.min(count - 1, (int) (count * 0.99))] / 1e6,
                game.getWindow().getWidth(), game.getWindow().getHeight());
        count = 0;
        windowStart = time;
    }

    private FrameRateProbe() {}
}
