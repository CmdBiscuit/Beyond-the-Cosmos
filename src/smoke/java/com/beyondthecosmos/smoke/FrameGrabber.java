package com.beyondthecosmos.smoke;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

final class FrameGrabber {
    private static ExecutorService writer;
    private static int width = 960;
    private static volatile boolean on;
    private static boolean listening;
    private static Path folder;
    private static long started, last;
    private static int frames, drawn;
    private static final StringBuilder TIMES = new StringBuilder();

    static void start(Minecraft game, String name) { start(game, name, 960); }
    static void start(Minecraft game, String name, int wide) {
        width = wide;
        folder = game.gameDirectory.toPath().resolve("clips").resolve(name);
        try {
            Files.createDirectories(folder);
            try (var old = Files.list(folder)) { for (Path file : old.toList()) Files.deleteIfExists(file); }
        } catch (IOException failed) {
            System.out.println("COSMOS_SMOKE: clip: could not ready " + folder + ": " + failed);
        }
        frames = 0;
        drawn = 0;
        last = 0;
        TIMES.setLength(0);
        writer = Executors.newFixedThreadPool(3, run -> {
            Thread thread = new Thread(run, "frame-grabber");
            thread.setDaemon(true);
            return thread;
        });
        started = System.nanoTime();
        if (!listening) {
            NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post event) -> frame());
            listening = true;
        }
        on = true;
    }

    static int stop() {
        on = false;
        String times = TIMES.toString();
        Path into = folder;
        writer.submit(() -> {
            try { Files.writeString(into.resolve("times.txt"), times); } catch (IOException failed) { System.out.println("COSMOS_SMOKE: clip: times not written: " + failed); }
        });
        writer.shutdown();
        try { writer.awaitTermination(60, TimeUnit.SECONDS); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
        double seconds = (System.nanoTime() - started) / 1.0e9;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: clip: %d frames in %s; the game drew %d in %.1f s (%.1f a second)", frames, into, drawn, seconds, drawn / Math.max(seconds, 1e-3)));
        return frames;
    }

    private static void frame() {
        if (!on) return;
        drawn++;
        long now = System.nanoTime();
        if (frames > 0 && now - last < 30_000_000L) return;
        last = now;
        var game = Minecraft.getInstance();
        NativeImage full = Screenshot.takeScreenshot(game.getMainRenderTarget());
        int index = frames++;
        TIMES.append(index).append(' ').append((now - started) / 1_000_000L).append(' ').append(drawn).append('\n');
        Path file = folder.resolve(String.format(Locale.ROOT, "frame-%05d.png", index));
        int wide = width;
        writer.submit(() -> {
            try {
                if (full.getWidth() <= wide) full.writeToFile(file);
                else try (NativeImage small = new NativeImage(wide, Math.max(1, full.getHeight() * wide / full.getWidth()), false)) {
                    full.resizeSubRectTo(0, 0, full.getWidth(), full.getHeight(), small);
                    small.writeToFile(file);
                }
            } catch (IOException failed) {
                System.out.println("COSMOS_SMOKE: clip: frame not written: " + failed);
            } finally {
                full.close();
            }
        });
    }

    private FrameGrabber() {}
}
