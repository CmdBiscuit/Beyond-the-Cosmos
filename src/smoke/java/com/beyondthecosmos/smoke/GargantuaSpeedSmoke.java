package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.GargantuaSky;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.GargantuaHazards;
import com.beyondthecosmos.space.PlanetShape;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;

final class GargantuaSpeedSmoke {
    private static int step, ticks;
    static final double HELD = 100;
    private static boolean listening;
    private static final List<String> SUMMARY = new ArrayList<>();
    private static final Field SHADER, SECONDS, LAST_NANOS;
    private static final Field DISK_PICTURE_USED;
    static {
        try {
            SHADER = GargantuaSky.class.getDeclaredField("shader");
            SECONDS = GargantuaSky.class.getDeclaredField("seconds");
            LAST_NANOS = GargantuaSky.class.getDeclaredField("lastNanos");
            SHADER.setAccessible(true);
            SECONDS.setAccessible(true);
            LAST_NANOS.setAccessible(true);
        } catch (ReflectiveOperationException missing) {
            throw new IllegalStateException(missing);
        }
        Field used = null;
        try {
            used = GargantuaSky.class.getDeclaredField("diskPictureUsed");
            used.setAccessible(true);
        } catch (ReflectiveOperationException none) {
        }
        DISK_PICTURE_USED = used;
    }
    private static Object heldShader;

    private record Place(String name, Function<ServerPlayer, Vec3[]> where) {}
    private static final double GROWN = CelestialBody.KSP_SCALE;
    private static final List<Place> PLACES = List.of(
            new Place("arrival", player -> {
                long now = player.level().getGameTime();
                Vec3 mouth = CelestialBodies.FAR_WORMHOLE.center(now), out = mouth.subtract(Gargantua.ORIGIN).normalize();
                return new Vec3[] {mouth.add(out.scale(120_000 * GROWN)).add(0, 2_000_000 * GROWN, 0), Gargantua.ORIGIN};
            }),
            new Place("arrival-away", player -> {
                long now = player.level().getGameTime();
                Vec3 mouth = CelestialBodies.FAR_WORMHOLE.center(now), out = mouth.subtract(Gargantua.ORIGIN).normalize();
                Vec3 eye = mouth.add(out.scale(120_000 * GROWN)).add(0, 2_000_000 * GROWN, 0);
                return new Vec3[] {eye, eye.add(eye.subtract(Gargantua.ORIGIN))};
            }),
            new Place("disk-edge-12", player -> new Vec3[] {around(12, 9), Gargantua.ORIGIN}),
            new Place("close-8", player -> new Vec3[] {around(8, 9), Gargantua.ORIGIN}),
            new Place("edge-on-8", player -> new Vec3[] {around(8, 1.5), Gargantua.ORIGIN}),
            new Place("closer-5", player -> new Vec3[] {around(5, 15), Gargantua.ORIGIN}),
            new Place("close-8-away", player -> {
                Vec3 eye = around(8, 9);
                return new Vec3[] {eye, eye.add(eye.subtract(Gargantua.ORIGIN))};
            }),
            new Place("far-150", player -> new Vec3[] {around(150, 10), Gargantua.ORIGIN}),
            new Place("near-mouth", player -> {
                long now = player.level().getGameTime();
                Vec3 mouth = CelestialBodies.WORMHOLE.center(now), toHole = Gargantua.ORIGIN.subtract(CelestialBodies.FAR_WORMHOLE.center(now)).normalize();
                return new Vec3[] {mouth.subtract(toHole.scale(250_000 * GROWN)), mouth};
            }));

    private static Vec3 around(double radii, double over) {
        Vec3 up = GargantuaHazards.DISK_UP, side = new Vec3(0.6, 0, -0.8);
        side = side.subtract(up.scale(side.dot(up))).normalize();
        double a = Math.toRadians(over);
        return Gargantua.ORIGIN.add(side.scale(Math.cos(a)).add(up.scale(Math.sin(a))).scale(radii * Gargantua.HORIZON));
    }

    private static Phase phase;
    private static final class Phase {
        final String name;
        final long[] cpu = new long[8192], gpuTotal = new long[8192], gpuFaces = new long[8192], gpuSky = new long[8192], gpuRest = new long[8192];
        int frames, gpuFrames, skyless;
        long lastPost, started;
        Phase(String name) { this.name = name; started = System.nanoTime(); }
    }
    private static final int RING = 8;
    private static final int[][] QUERIES = new int[RING][4];
    private static final boolean[] ISSUED = new boolean[RING], SKY = new boolean[RING];
    private static final Phase[] OWNER = new Phase[RING];
    private static int frame;
    private static boolean open;
    private static int lateResults;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (!listening) {
            listening = true;
            for (int[] marks : QUERIES) for (int i = 0; i < 4; i++) marks[i] = GL15.glGenQueries();
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, RenderFrameEvent.Pre.class, GargantuaSpeedSmoke::frameStart);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, RenderFrameEvent.Pre.class, GargantuaSpeedSmoke::facesDrawn);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, RenderLevelStageEvent.class, GargantuaSpeedSmoke::stage);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, RenderFrameEvent.Post.class, GargantuaSpeedSmoke::frameEnd);
            game.options.enableVsync().set(false);
            game.getWindow().updateVsync(false);
            game.options.framerateLimit().set(260);
            game.getWindow().setFramerateLimit(260);
            game.options.renderDistance().set(12);
            game.options.guiScale().set(0);
            game.resizeDisplay();
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: gargantuaspeed: no VSync, no frame cap, 12 chunks, the window %d x %d (%s)",
                    game.getWindow().getWidth(), game.getWindow().getHeight(), PlanetShape.round() ? "round planets" : "cube worlds"));
        }
        if (step == 0) {
            if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next();
            CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            return false;
        }
        if (step > PLACES.size()) {
            restoreShader();
            usePicture(true);
            game.options.enableVsync().set(true);
            game.getWindow().updateVsync(true);
            game.options.framerateLimit().set(60);
            game.getWindow().setFramerateLimit(60);
            game.options.renderDistance().set(10);
            game.options.guiScale().set(3);
            game.resizeDisplay();
            System.out.println("COSMOS_SMOKE: gargantuaspeed summary (frame ms with Gargantua / without; the card's ms for the sky with / without):");
            for (String line : SUMMARY) System.out.println("COSMOS_SMOKE: gargantuaspeed   " + line);
            if (lateResults > 0) System.out.println("COSMOS_SMOKE: gargantuaspeed: " + lateResults + " frames' card times came back late (left out)");
            return true;
        }
        Place place = PLACES.get(step - 1);
        if (ticks == 1) {
            phase = null;
            restoreShader();
            usePicture(true);
            CosmosClientSmoke.server(player -> {
                Vec3[] at = place.where().apply(player);
                CosmosClientSmoke.lookTrue(player, at[0], at[1]);
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
            });
        }
        if (ticks == 1) part = Part.SHOT;
        if (ticks == 80) CosmosClientSmoke.capture("speed-" + place.name() + ".png");
        if (ticks > 80 && !CosmosClientSmoke.capturing()) {
            switch (part) {
                case SHOT -> {
                    withPhase = phase = new Phase(place.name() + " with");
                    part = Part.WITH;
                }
                case WITH -> {
                    if (seconds(phase) < 3) break;
                    phase = null;
                    settleFrames = 10;
                    if (DISK_PICTURE_USED != null) {
                        usePicture(false);
                        part = Part.COMPUTED_SHOT;
                    } else {
                        takeShader();
                        part = Part.SETTLE;
                    }
                }
                case COMPUTED_SHOT -> {
                    if (settleFrames > 0) break;
                    CosmosClientSmoke.capture("speed-" + place.name() + "-computed.png");
                    part = Part.COMPUTED_START;
                }
                case COMPUTED_START -> {
                    computedPhase = phase = new Phase(place.name() + " computed");
                    part = Part.COMPUTED;
                }
                case COMPUTED -> {
                    if (seconds(phase) < 2) break;
                    phase = null;
                    usePicture(true);
                    takeShader();
                    settleFrames = 10;
                    part = Part.SETTLE;
                }
                case SETTLE -> {
                    if (settleFrames > 0) break;
                    phase = new Phase(place.name() + " without");
                    part = Part.WITHOUT;
                }
                case WITHOUT -> {
                    if (seconds(phase) < 2) break;
                    Phase without = phase;
                    phase = null;
                    restoreShader();
                    report(game, place.name(), withPhase, computedPhase, without);
                    withPhase = computedPhase = null;
                    next();
                }
            }
        }
        CosmosClientSmoke.require(ticks < 1200, "gargantuaspeed " + place.name() + " never ended");
        return false;
    }
    private enum Part { SHOT, WITH, COMPUTED_SHOT, COMPUTED_START, COMPUTED, SETTLE, WITHOUT }
    private static Part part = Part.SHOT;
    private static Phase withPhase, computedPhase;
    private static int settleFrames;

    private static void usePicture(boolean used) {
        if (DISK_PICTURE_USED == null) return;
        try {
            DISK_PICTURE_USED.setBoolean(null, used);
        } catch (IllegalAccessException failed) {
            throw new IllegalStateException(failed);
        }
    }

    private static double seconds(Phase p) { return (System.nanoTime() - p.started) / 1e9; }

    private static void takeShader() {
        try {
            if (heldShader == null) heldShader = SHADER.get(null);
            SHADER.set(null, null);
        } catch (IllegalAccessException failed) {
            throw new IllegalStateException(failed);
        }
    }
    private static void restoreShader() {
        if (heldShader == null) return;
        try {
            SHADER.set(null, heldShader);
        } catch (IllegalAccessException failed) {
            throw new IllegalStateException(failed);
        }
        heldShader = null;
    }

    private static void report(Minecraft game, String name, Phase with, @Nullable Phase computed, Phase without) {
        System.out.println("COSMOS_SMOKE: gargantuaspeed " + name + " with Gargantua: " + describe(with));
        if (computed != null) System.out.println("COSMOS_SMOKE: gargantuaspeed " + name + " with the disk worked out where drawn: " + describe(computed));
        System.out.println("COSMOS_SMOKE: gargantuaspeed " + name + " without it: " + describe(without));
        double cpuWith = median(with.cpu, with.frames), cpuWithout = median(without.cpu, without.frames);
        double skyWith = median(with.gpuSky, with.gpuFrames), skyWithout = median(without.gpuSky, without.gpuFrames);
        double facesWith = median(with.gpuFaces, with.gpuFrames);
        SUMMARY.add(String.format(Locale.ROOT, "%-13s frame %6.2f / %6.2f ms (%4.0f / %4.0f fps); card: sky %6.2f / %6.2f ms, far-side pictures %5.2f ms, whole frame %6.2f ms%s",
                name, cpuWith, cpuWithout, 1000 / Math.max(cpuWith, 1e-3), 1000 / Math.max(cpuWithout, 1e-3), skyWith, skyWithout, facesWith,
                median(with.gpuTotal, with.gpuFrames),
                computed == null ? "" : String.format(Locale.ROOT, " (disk worked out where drawn: whole frame %6.2f ms, %4.0f fps)",
                        median(computed.gpuTotal, computed.gpuFrames), 1000 / Math.max(median(computed.cpu, computed.frames), 1e-3))));
        CosmosClientSmoke.require(with.gpuFrames > 20, "gargantuaspeed " + name + ": the card's times never came back (" + with.gpuFrames + " frames)");
    }
    private static String describe(Phase p) {
        return String.format(Locale.ROOT, "%d frames in %.1f s; frame time median %.2f ms, 90%% %.2f ms; card (%d frames): whole %.2f ms, far-side pictures %.2f, to the sky's end %.2f, the rest %.2f (medians)%s",
                p.frames, seconds(p), median(p.cpu, p.frames), percentile(p.cpu, p.frames, 0.9), p.gpuFrames,
                median(p.gpuTotal, p.gpuFrames), median(p.gpuFaces, p.gpuFrames), median(p.gpuSky, p.gpuFrames), median(p.gpuRest, p.gpuFrames),
                p.skyless > 0 ? ", " + p.skyless + " frames without a sky stage" : "");
    }
    private static double median(long[] values, int count) { return percentile(values, count, 0.5); }
    private static double percentile(long[] values, int count, double at) {
        if (count <= 0) return Double.NaN;
        long[] sorted = Arrays.copyOf(values, count);
        Arrays.sort(sorted);
        return sorted[Math.min(count - 1, (int) (count * at))] / 1e6;
    }

    private static void frameStart(RenderFrameEvent.Pre event) {
        if (step >= 1 && step <= PLACES.size()) {
            try {
                SECONDS.setDouble(null, HELD);
                LAST_NANOS.setLong(null, System.nanoTime());
            } catch (IllegalAccessException failed) {
                throw new IllegalStateException(failed);
            }
        }
        if (settleFrames > 0) settleFrames--;
        int slot = frame % RING;
        collect(slot);
        open = phase != null && Minecraft.getInstance().level != null;
        if (!open) return;
        OWNER[slot] = phase;
        SKY[slot] = false;
        GL33.glQueryCounter(QUERIES[slot][0], GL33.GL_TIMESTAMP);
    }
    private static void facesDrawn(RenderFrameEvent.Pre event) {
        if (open) GL33.glQueryCounter(QUERIES[frame % RING][1], GL33.GL_TIMESTAMP);
    }
    private static void stage(RenderLevelStageEvent event) {
        int slot = frame % RING;
        if (!open || SKY[slot] || event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        GL33.glQueryCounter(QUERIES[slot][2], GL33.GL_TIMESTAMP);
        SKY[slot] = true;
    }
    private static void frameEnd(RenderFrameEvent.Post event) {
        long now = System.nanoTime();
        Phase p = phase;
        if (p != null) {
            if (p.lastPost != 0 && p.frames < p.cpu.length) p.cpu[p.frames++] = now - p.lastPost;
            p.lastPost = now;
        }
        if (!open) { frame++; return; }
        int slot = frame % RING;
        GL33.glQueryCounter(QUERIES[slot][3], GL33.GL_TIMESTAMP);
        ISSUED[slot] = true;
        open = false;
        frame++;
    }
    private static void collect(int slot) {
        if (!ISSUED[slot]) return;
        ISSUED[slot] = false;
        Phase p = OWNER[slot];
        OWNER[slot] = null;
        if (p == null) return;
        for (int i = 0; i < 4; i++) {
            if (i == 2 && !SKY[slot]) continue;
            if (GL15.glGetQueryObjecti(QUERIES[slot][i], GL15.GL_QUERY_RESULT_AVAILABLE) == 0) { lateResults++; return; }
        }
        long t0 = GL33.glGetQueryObjecti64(QUERIES[slot][0], GL15.GL_QUERY_RESULT), t1 = GL33.glGetQueryObjecti64(QUERIES[slot][1], GL15.GL_QUERY_RESULT),
                t3 = GL33.glGetQueryObjecti64(QUERIES[slot][3], GL15.GL_QUERY_RESULT);
        long t2 = SKY[slot] ? GL33.glGetQueryObjecti64(QUERIES[slot][2], GL15.GL_QUERY_RESULT) : t1;
        if (!SKY[slot]) p.skyless++;
        int n = p.gpuFrames;
        if (n >= p.gpuTotal.length) return;
        p.gpuTotal[n] = t3 - t0;
        p.gpuFaces[n] = t1 - t0;
        p.gpuSky[n] = t2 - t1;
        p.gpuRest[n] = t3 - t2;
        p.gpuFrames++;
    }

    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: gargantuaspeed step " + step); }

    private GargantuaSpeedSmoke() {}
}
