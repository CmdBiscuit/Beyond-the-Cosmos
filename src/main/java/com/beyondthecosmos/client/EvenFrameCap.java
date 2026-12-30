package com.beyondthecosmos.client;

import com.beyondthecosmos.BeyondTheCosmos;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.system.JNI;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.Platform;
import org.lwjgl.system.SharedLibrary;
import org.lwjgl.system.windows.Kernel32;

/** The even frame cap: on Windows. */
public final class EvenFrameCap {
    private static final int WAKES = 128, LEARN_EVERY = 16;
    private static final long MIN_EARLY = 200_000L, MAX_EARLY = 1_500_000L;
    private static final long SHORTEST_SLEEP = 100_000L;
    private static final long LATE = 500_000L;

    private static long released;
    private static long shownAt;
    private static long early = 700_000L;
    private static final long[] wakes = new long[WAKES], sorted = new long[WAKES];
    private static int wakeCount, wakeNext, sinceLearnt;
    private static boolean evenWhenUnfocused;
    private static long swapLetGo, heldTo;
    private static long swapCalledAt;
    private static boolean held;
    private static volatile Watcher watcher;
    private static long paced, overdue, lateLets, sleptNanos, spunNanos, heldSwaps;

    public static void beforeSwap() {
        swapCalledAt = System.nanoTime();
        held = false;
        if (!holdsSwap()) return;
        int fps = Minecraft.getInstance().getWindow().getFramerateLimit();
        if (fps >= 260 || !applies(fps) || !Timer.ready()) {
            swapLetGo = 0;
            return;
        }
        GL11C.glFlush();
        long now = System.nanoTime();
        paced++;
        long due = swapLetGo + 1_000_000_000L / fps;
        if (swapLetGo == 0 || now >= due) {
            if (swapLetGo != 0) overdue++;
        } else {
            now = waitUntil(due, now);
        }
        swapLetGo = now;
        held = true;
        heldTo = now;
        swapCalledAt = now;
        heldSwaps++;
    }

    public static long heldSwapDue() {
        if (swapLetGo == 0 || !holdsSwap()) return 0;
        int fps = Minecraft.getInstance().getWindow().getFramerateLimit();
        if (fps >= 260 || !applies(fps) || !Timer.ready()) return 0;
        return swapLetGo + 1_000_000_000L / fps;
    }

    public static boolean limit(int fps) {
        long now = System.nanoTime();
        shownAt = now;
        if (held) {
            held = false;
            released = 0;
            tell(heldTo, now);
            return true;
        }
        if (!applies(fps) || !Timer.ready()) {
            released = 0;
            return false;
        }
        paced++;
        long due = released + 1_000_000_000L / fps;
        if (released == 0 || now >= due) {
            if (released != 0) overdue++;
            released = now;
            tell(now, now);
            return true;
        }
        now = waitUntil(due, now);
        released = now;
        GLFW.glfwPollEvents();
        tell(now, now);
        return true;
    }

    private static long waitUntil(long due, long now) {
        long wakeAt = due - early;
        if (wakeAt - now >= SHORTEST_SLEEP && Timer.sleep(wakeAt - now)) {
            long woke = System.nanoTime();
            learn(woke - wakeAt);
            sleptNanos += woke - now;
            now = woke;
        }
        long spunFrom = now;
        while (now < due) {
            Thread.onSpinWait();
            now = System.nanoTime();
        }
        spunNanos += now - spunFrom;
        if (now - due > LATE) lateLets++;
        return now;
    }

    private static boolean applies(int fps) {
        Minecraft game = Minecraft.getInstance();
        if (game.level == null || CosmosClientConfig.get(CosmosClientConfig.EVEN_FRAME_CAP) == CosmosClientConfig.EvenFrames.OFF) return false;
        var window = game.getWindow();
        if (fps != window.getFramerateLimit() || game.options.enableVsync().get()) return false;
        if (!game.isWindowActive() && !evenWhenUnfocused) return false;
        return GLFW.glfwGetWindowAttrib(window.getWindow(), GLFW.GLFW_ICONIFIED) == GLFW.GLFW_FALSE;
    }

    private static void learn(long late) {
        wakes[wakeNext] = late;
        wakeNext = (wakeNext + 1) % WAKES;
        if (wakeCount < WAKES) wakeCount++;
        if (++sinceLearnt < LEARN_EVERY || wakeCount < 32) return;
        sinceLearnt = 0;
        System.arraycopy(wakes, 0, sorted, 0, wakeCount);
        Arrays.sort(sorted, 0, wakeCount);
        early = Math.max(MIN_EARLY, Math.min(MAX_EARLY, sorted[(int) Math.ceil(0.97 * (wakeCount - 1))] + 100_000L));
    }

    private static void tell(long pacedAt, long startAt) {
        Watcher w = watcher;
        if (w != null) w.frame(swapCalledAt, shownAt, pacedAt, startAt, true);
    }

    public static void ownWaitDone() {
        Watcher w = watcher;
        if (w != null) {
            long now = System.nanoTime();
            w.frame(swapCalledAt, shownAt, now, now, false);
        }
    }

    public static boolean switchedOn() {
        return CosmosClientConfig.get(CosmosClientConfig.EVEN_FRAME_CAP) != CosmosClientConfig.EvenFrames.OFF && Timer.ready();
    }

    public static boolean holdsSwap() {
        return CosmosClientConfig.get(CosmosClientConfig.EVEN_FRAME_CAP) == CosmosClientConfig.EvenFrames.SMOOTHEST;
    }

    public interface Watcher {
        void frame(long calledAt, long shownAt, long pacedAt, long startAt, boolean even);
    }

    public static void watch(Watcher w) {
        watcher = w;
    }

    public static void evenWhenUnfocused(boolean even) {
        evenWhenUnfocused = even;
    }

    public record Stats(long paced, long heldSwaps, long overdue, long lateLets, long sleptNanos, long spunNanos, long early, long wakeMedian, long wake97) {}

    public static Stats stats() {
        long median = -1, p97 = -1;
        if (wakeCount > 0) {
            long[] last = Arrays.copyOf(wakes, wakeCount);
            Arrays.sort(last);
            median = last[(wakeCount - 1) / 2];
            p97 = last[(int) Math.ceil(0.97 * (wakeCount - 1))];
        }
        return new Stats(paced, heldSwaps, overdue, lateLets, sleptNanos, spunNanos, early, median, p97);
    }

    private static final class Timer {
        private static final int HIGH_RESOLUTION = 0x2, ALL_ACCESS = 0x1F0003, WAIT_TIMEOUT = 0x102;
        private static boolean tried, ready;
        private static long set, waitFor, handle, dueTime;

        static boolean ready() {
            if (!tried) {
                tried = true;
                ready = make();
            }
            return ready;
        }

        private static boolean make() {
            if (Platform.get() != Platform.WINDOWS) {
                BeyondTheCosmos.LOGGER.info("Even frame cap: not on Windows, so Minecraft's own frame cap is kept");
                return false;
            }
            try {
                SharedLibrary kernel32 = Kernel32.getLibrary();
                long create = kernel32.getFunctionAddress("CreateWaitableTimerExW");
                set = kernel32.getFunctionAddress("SetWaitableTimer");
                waitFor = kernel32.getFunctionAddress("WaitForSingleObject");
                if (create == 0 || set == 0 || waitFor == 0) throw new IllegalStateException("kernel32 has no waitable timers");
                handle = JNI.invokePPP(0L, 0L, HIGH_RESOLUTION, ALL_ACCESS, create);
                if (handle == 0) throw new IllegalStateException("no high-resolution timer (Windows before 10 version 1803?)");
                dueTime = MemoryUtil.nmemAlloc(8);
                if (dueTime == 0) throw new IllegalStateException("no memory for the timer's time");
                BeyondTheCosmos.LOGGER.info("Even frame cap: Windows' high-resolution timer is ready");
                return true;
            } catch (Throwable failed) {
                BeyondTheCosmos.LOGGER.warn("Even frame cap: {}; Minecraft's own frame cap is kept", failed.toString());
                return false;
            }
        }

        static boolean sleep(long nanos) {
            MemoryUtil.memPutLong(dueTime, -Math.max(1, nanos / 100));
            if (JNI.invokePPPPI(handle, dueTime, 0, 0L, 0L, 0, set) == 0) return failed("SetWaitableTimer");
            int result = JNI.invokePI(handle, (int) (nanos / 1_000_000L) + 50, waitFor);
            if (result != 0 && result != WAIT_TIMEOUT) return failed("WaitForSingleObject");
            return true;
        }

        private static boolean failed(String call) {
            ready = false;
            BeyondTheCosmos.LOGGER.warn("Even frame cap: {} failed; Minecraft's own frame cap is kept from now on", call);
            return false;
        }
    }

    private EvenFrameCap() {}
}
