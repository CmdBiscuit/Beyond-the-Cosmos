package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.GargantuaSky;
import com.beyondthecosmos.client.space.JupiterLightning;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.SpaceSkyRenderer;
import com.beyondthecosmos.client.space.SpaceSunShadows;
import com.beyondthecosmos.client.space.WormholeSky;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.GargantuaHazards;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.StarSystem;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.io.IOException;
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
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;

final class WormholeSpeedSmoke {
    private static int step, ticks;
    private static boolean listening;
    private static final List<String> SUMMARY = new ArrayList<>();
    private static final double DISK_HELD = 100, FLOW_HELD = 3.25;
    private static final Field DISK_SECONDS, DISK_NANOS, FLOW_CYCLES, FLOW_NANOS;
    static {
        try {
            DISK_SECONDS = GargantuaSky.class.getDeclaredField("seconds");
            DISK_NANOS = GargantuaSky.class.getDeclaredField("lastNanos");
            Class<?> flow = Class.forName("com.beyondthecosmos.client.space.GiantFlow");
            FLOW_CYCLES = flow.getDeclaredField("cycles");
            FLOW_NANOS = flow.getDeclaredField("lastNanos");
            for (Field field : new Field[] {DISK_SECONDS, DISK_NANOS, FLOW_CYCLES, FLOW_NANOS}) field.setAccessible(true);
        } catch (ReflectiveOperationException missing) {
            throw new IllegalStateException(missing);
        }
    }

    private record Place(String name, Function<ServerPlayer, Vec3[]> where) {}
    private static final double GROWN = CelestialBody.KSP_SCALE;
    private static final List<Place> PLACES = List.of(
            new Place("near-mouth", player -> {
                long now = player.level().getGameTime();
                Vec3 mouth = CelestialBodies.WORMHOLE.center(now), toHole = Gargantua.ORIGIN.subtract(CelestialBodies.FAR_WORMHOLE.center(now)).normalize();
                return new Vec3[] {mouth.subtract(toHole.scale(250_000 * GROWN)), mouth};
            }),
            new Place("near-mouth-away", player -> {
                long now = player.level().getGameTime();
                Vec3 mouth = CelestialBodies.WORMHOLE.center(now), toHole = Gargantua.ORIGIN.subtract(CelestialBodies.FAR_WORMHOLE.center(now)).normalize();
                Vec3 eye = mouth.subtract(toHole.scale(250_000 * GROWN));
                return new Vec3[] {eye, eye.add(eye.subtract(mouth))};
            }),
            new Place("saturn", player -> {
                long now = player.level().getGameTime();
                Vec3 saturn = CelestialBodies.SATURN.center(now), toMouth = CelestialBodies.WORMHOLE.center(now).subtract(saturn).normalize();
                Vec3 eye = saturn.add(toMouth.scale(4 * CelestialBodies.SATURN.halfSize())).add(0, CelestialBodies.SATURN.halfSize(), 0);
                return new Vec3[] {eye, saturn};
            }),
            new Place("earth", player -> {
                long now = player.level().getGameTime();
                Vec3 earth = CelestialBodies.EARTH.center(now), out = new Vec3(0.8, 0.35, 0.5).normalize();
                return new Vec3[] {earth.add(out.scale(2.5 * CelestialBodies.EARTH.halfSize())), earth};
            }),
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
            new Place("at-mouth", player -> {
                long now = player.level().getGameTime();
                Vec3 mouth = CelestialBodies.FAR_WORMHOLE.center(now), out = mouth.subtract(Gargantua.ORIGIN).normalize();
                return new Vec3[] {mouth.add(out.scale(2 * Gargantua.MOUTH_RADIUS)), mouth};
            }),
            new Place("far-150", player -> {
                Vec3 up = GargantuaHazards.DISK_UP, side = new Vec3(0.6, 0, -0.8);
                side = side.subtract(up.scale(side.dot(up))).normalize();
                double a = Math.toRadians(10);
                return new Vec3[] {Gargantua.ORIGIN.add(side.scale(Math.cos(a)).add(up.scale(Math.sin(a))).scale(150 * Gargantua.HORIZON)), Gargantua.ORIGIN};
            }));

    private static final int MARKS = 5;
    private static Phase phase;
    private static final class Phase {
        final String name;
        final long[] frame = new long[8192];
        final long[][] cpu = new long[MARKS - 1][8192], gpu = new long[MARKS - 1][8192];
        final long[] gpuWhole = new long[8192];
        int frames, cpuFrames, gpuFrames, partial;
        long lastPost, started;
        Phase(String name) { this.name = name; started = System.nanoTime(); }
    }
    private static final int RING = 8;
    private static final int[][] QUERIES = new int[RING][MARKS];
    private static final long[][] CPU = new long[RING][MARKS];
    private static final boolean[][] MARKED = new boolean[RING][MARKS];
    private static final boolean[] ISSUED = new boolean[RING];
    private static final Phase[] OWNER = new Phase[RING];
    private static int frame;
    private static boolean open;
    private static int lateResults;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (!listening) {
            listening = true;
            for (int[] marks : QUERIES) for (int i = 0; i < MARKS; i++) marks[i] = GL15.glGenQueries();
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, RenderFrameEvent.Pre.class, WormholeSpeedSmoke::frameStart);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, RenderFrameEvent.Pre.class, event -> mark(1));
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, RenderLevelStageEvent.class, WormholeSpeedSmoke::stage);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, RenderFrameEvent.Post.class, WormholeSpeedSmoke::frameEnd);
            game.options.enableVsync().set(false);
            game.getWindow().updateVsync(false);
            game.options.framerateLimit().set(260);
            game.getWindow().setFramerateLimit(260);
            game.options.renderDistance().set(12);
            game.options.guiScale().set(0);
            game.resizeDisplay();
            JupiterLightning.quiet(true);
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: wormholespeed: no VSync, no frame cap, 12 chunks, the window %d x %d (%s)",
                    game.getWindow().getWidth(), game.getWindow().getHeight(), PlanetShape.round() ? "round planets" : "cube worlds"));
        }
        if (step == 0) {
            if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next();
            CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            return false;
        }
        if (step > PLACES.size()) {
            game.options.enableVsync().set(true);
            game.getWindow().updateVsync(true);
            game.options.framerateLimit().set(60);
            game.getWindow().setFramerateLimit(60);
            game.options.renderDistance().set(10);
            game.options.guiScale().set(3);
            game.resizeDisplay();
            JupiterLightning.quiet(false);
            System.out.println("COSMOS_SMOKE: wormholespeed summary (medians; cpu = the processor's ms, card = the graphics card's):");
            for (String line : SUMMARY) System.out.println("COSMOS_SMOKE: wormholespeed   " + line);
            if (lateResults > 0) System.out.println("COSMOS_SMOKE: wormholespeed: " + lateResults + " frames' card times came back late (left out)");
            return true;
        }
        Place place = PLACES.get(step - 1);
        if (ticks == 1) {
            phase = null;
            CosmosClientSmoke.server(player -> {
                Vec3[] at = place.where().apply(player);
                CosmosClientSmoke.lookTrue(player, at[0], at[1]);
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
            });
        }
        if (ticks == 80) CosmosClientSmoke.capture("wspeed-" + place.name() + ".png");
        if (ticks == 86 && !CosmosClientSmoke.capturing())
            WormholeSky.dumpFaces(game.gameDirectory.toPath().resolve("screenshots"), "wspeed-" + place.name() + "-face");
        if (ticks == 88) sameTick(game, place.name());
        if (ticks == 90) phase = new Phase(place.name());
        if (ticks > 90 && phase != null && seconds(phase) >= 3) {
            Phase done = phase;
            phase = null;
            report(place.name(), done);
            next();
        }
        CosmosClientSmoke.require(ticks < 1200, "wormholespeed " + place.name() + " never ended");
        return false;
    }

    private static double seconds(Phase p) { return (System.nanoTime() - p.started) / 1e9; }

    private static void report(String name, Phase p) {
        String line = String.format(Locale.ROOT,
                "%-15s frame %6.2f ms (%4.0f fps, 90%% %6.2f) | cpu: pictures %6.2f, to the sky's end %6.2f, world %5.2f, after %5.2f | card: pictures %6.2f, to the sky's end %6.2f, world %5.2f, after %5.2f, whole %6.2f",
                name, median(p.frame, p.frames), 1000 / Math.max(median(p.frame, p.frames), 1e-3), percentile(p.frame, p.frames, 0.9),
                median(p.cpu[0], p.cpuFrames), median(p.cpu[1], p.cpuFrames), median(p.cpu[2], p.cpuFrames), median(p.cpu[3], p.cpuFrames),
                median(p.gpu[0], p.gpuFrames), median(p.gpu[1], p.gpuFrames), median(p.gpu[2], p.gpuFrames), median(p.gpu[3], p.gpuFrames),
                median(p.gpuWhole, p.gpuFrames));
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: wormholespeed %s: %d frames in %.1f s, %d timed on the card%s", name, p.frames, seconds(p), p.gpuFrames,
                p.partial > 0 ? ", " + p.partial + " frames without every mark" : ""));
        System.out.println("COSMOS_SMOKE: wormholespeed " + line);
        SUMMARY.add(line);
        CosmosClientSmoke.require(p.gpuFrames > 20, "wormholespeed " + name + ": the card's times never came back (" + p.gpuFrames + " frames)");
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
                long now = System.nanoTime();
                DISK_SECONDS.setDouble(null, DISK_HELD);
                DISK_NANOS.setLong(null, now);
                FLOW_CYCLES.setDouble(null, FLOW_HELD);
                FLOW_NANOS.setLong(null, now);
            } catch (IllegalAccessException failed) {
                throw new IllegalStateException(failed);
            }
        }
        int slot = frame % RING;
        collect(slot);
        open = phase != null && Minecraft.getInstance().level != null;
        if (!open) return;
        OWNER[slot] = phase;
        Arrays.fill(MARKED[slot], false);
        mark(0);
    }
    private static void mark(int i) {
        if (!open) return;
        int slot = frame % RING;
        if (MARKED[slot][i]) return;
        GL33.glQueryCounter(QUERIES[slot][i], GL33.GL_TIMESTAMP);
        CPU[slot][i] = System.nanoTime();
        MARKED[slot][i] = true;
    }
    private static void stage(RenderLevelStageEvent event) {
        if (!open || SpaceSunShadows.perspective()) return;
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) mark(2);
        else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) mark(3);
    }
    private static void frameEnd(RenderFrameEvent.Post event) {
        long now = System.nanoTime();
        Phase p = phase;
        if (p != null) {
            if (p.lastPost != 0 && p.frames < p.frame.length) p.frame[p.frames++] = now - p.lastPost;
            p.lastPost = now;
        }
        if (!open) { frame++; return; }
        mark(4);
        ISSUED[frame % RING] = true;
        open = false;
        frame++;
    }
    private static void collect(int slot) {
        if (!ISSUED[slot]) return;
        ISSUED[slot] = false;
        Phase p = OWNER[slot];
        OWNER[slot] = null;
        if (p == null) return;
        for (int i = 0; i < MARKS; i++) if (!MARKED[slot][i]) { p.partial++; return; }
        for (int i = 0; i < MARKS; i++) {
            if (GL15.glGetQueryObjecti(QUERIES[slot][i], GL15.GL_QUERY_RESULT_AVAILABLE) == 0) { lateResults++; return; }
        }
        long[] t = new long[MARKS];
        for (int i = 0; i < MARKS; i++) t[i] = GL33.glGetQueryObjecti64(QUERIES[slot][i], GL15.GL_QUERY_RESULT);
        if (p.cpuFrames < p.frame.length) {
            for (int i = 0; i < MARKS - 1; i++) p.cpu[i][p.cpuFrames] = CPU[slot][i + 1] - CPU[slot][i];
            p.cpuFrames++;
        }
        int n = p.gpuFrames;
        if (n >= p.gpuWhole.length) return;
        for (int i = 0; i < MARKS - 1; i++) p.gpu[i][n] = t[i + 1] - t[i];
        p.gpuWhole[n] = t[MARKS - 1] - t[0];
        p.gpuFrames++;
    }

    private static final Field NOTHING_LEFT_OUT = optional(SpaceSkyRenderer.class, "leaveNothingOut"),
            FACES_DRAWN = optional(SpaceSkyRenderer.class, "facesDrawn"), FACES_LEFT_OUT = optional(SpaceSkyRenderer.class, "facesLeftOut"),
            WORLDS_LEFT_OUT = optional(SpaceSkyRenderer.class, "worldsLeftOut");
    private static final Field PAUSE;
    static {
        try {
            PAUSE = Minecraft.class.getDeclaredField("pause");
            PAUSE.setAccessible(true);
        } catch (ReflectiveOperationException missing) {
            throw new IllegalStateException(missing);
        }
    }
    private static boolean toldNoCheck;
    private static Field optional(Class<?> type, String name) {
        try {
            return type.getField(name);
        } catch (NoSuchFieldException missing) {
            return null;
        }
    }
    private static final double[][] ROUND = {{1, 0, 0, 0, 1, 0}, {-1, 0, 0, 0, 1, 0}, {0, 1, 0, 0, 0, -1}, {0, -1, 0, 0, 0, 1}, {0, 0, 1, 0, 1, 0}, {0, 0, -1, 0, 1, 0}};
    private static final String[] ROUND_TAGS = {"px", "nx", "py", "ny", "pz", "nz"};

    private static void sameTick(Minecraft game, String place) {
        if (NOTHING_LEFT_OUT == null) {
            if (!toldNoCheck) System.out.println("COSMOS_SMOKE: wormholespeed: this build's sky leaves nothing out (no SpaceSkyRenderer.leaveNothingOut): no same-tick check");
            toldNoCheck = true;
            return;
        }
        var camera = game.gameRenderer.getMainCamera();
        float partial = game.getTimer().getGameTimeDeltaPartialTick(false);
        double time = game.level.getGameTime() + (double) partial;
        int width = game.getWindow().getWidth(), height = game.getWindow().getHeight();
        Matrix4f turn = new Matrix4f().rotation(camera.rotation().conjugate(new Quaternionf()));
        Matrix4f projection = game.gameRenderer.getProjectionMatrix(game.options.fov().get());
        Matrix4f quarter = new Matrix4f().setPerspective((float) (Math.PI / 2), 1, 0.05f, 1000);
        Vec3 eye = SpaceFrame.toTrue(camera.getPosition(), time);
        Vec3 farMouth = (StarSystem.of(eye) == StarSystem.GARGANTUA
                ? CelestialBodies.WORMHOLE : CelestialBodies.FAR_WORMHOLE).center(time);
        int views = 0, differing = 0;
        long drawn = 0, leftOut = 0, worlds = 0;
        for (int v = 0; v < 13; v++) {
            String tag;
            Runnable draw;
            Matrix4f lens;
            int w, h;
            if (v == 0) {
                tag = "view";
                lens = projection;
                w = width;
                h = height;
                draw = () -> SpaceSkyRenderer.render(game.level, partial, turn, camera, projection, () -> {});
            } else {
                double[] way = ROUND[(v - 1) % 6];
                Vec3 from = v <= 6 ? eye : farMouth;
                Matrix4f look = new Matrix4f().setLookAt(0, 0, 0, (float) way[0], (float) way[1], (float) way[2], (float) way[3], (float) way[4], (float) way[5]);
                tag = (v <= 6 ? "eye-" : "far-") + ROUND_TAGS[(v - 1) % 6];
                lens = quarter;
                w = h = 1024;
                draw = () -> SpaceSkyRenderer.renderFrom(from, time, partial, look, quarter);
            }
            long[] before = counts();
            NativeImage usual = picture(w, h, lens, draw, false);
            long[] after = counts();
            NativeImage whole = picture(w, h, lens, draw, true);
            drawn += after[0] - before[0];
            leftOut += after[1] - before[1];
            worlds += after[2] - before[2];
            int[] a = usual.getPixelsRGBA(), b = whole.getPixelsRGBA();
            int differ = 0;
            for (int i = 0; i < a.length; i++) if (a[i] != b[i]) differ++;
            views++;
            if (differ > 0) {
                differing += differ;
                var dir = game.gameDirectory.toPath().resolve("screenshots");
                try {
                    usual.writeToFile(dir.resolve("wspeed-" + place + "-same-" + tag + "-usual.png"));
                    whole.writeToFile(dir.resolve("wspeed-" + place + "-same-" + tag + "-whole.png"));
                } catch (IOException failed) {
                    System.out.println("COSMOS_SMOKE: wormholespeed: could not write the differing pictures: " + failed);
                }
                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: wormholespeed %s same tick %s: %d of %d pixels differ", place, tag, differ, a.length));
            }
            usual.close();
            whole.close();
        }
        System.out.println(String.format(Locale.ROOT,
                "COSMOS_SMOKE: wormholespeed %s same tick: %d views, %d pixels differ (must be 0); drawn the usual way: %d faces drawn, %d left out, %d worlds left out whole",
                place, views, differing, drawn, leftOut, worlds));
        CosmosClientSmoke.require(differing == 0, "wormholespeed " + place + ": the sky drawn the usual way must be the same to the pixel as with nothing left out (" + differing + " pixels differ)");
    }
    private static long[] counts() {
        try {
            return new long[] {FACES_DRAWN.getLong(null), FACES_LEFT_OUT.getLong(null), WORLDS_LEFT_OUT.getLong(null)};
        } catch (IllegalAccessException failed) {
            throw new IllegalStateException(failed);
        }
    }
    private static NativeImage picture(int w, int h, Matrix4f lens, Runnable draw, boolean nothingLeftOut) {
        var game = Minecraft.getInstance();
        var target = new TextureTarget(w, h, false, Minecraft.ON_OSX);
        target.setClearColor(0, 0, 0, 1);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting oldSorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(lens, VertexSorting.DISTANCE_TO_ORIGIN);
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        boolean paused = game.isPaused();
        try {
            DISK_SECONDS.setDouble(null, DISK_HELD);
            FLOW_CYCLES.setDouble(null, FLOW_HELD);
            PAUSE.setBoolean(game, true);
            NOTHING_LEFT_OUT.setBoolean(null, nothingLeftOut);
            draw.run();
        } catch (IllegalAccessException failed) {
            throw new IllegalStateException(failed);
        } finally {
            try {
                NOTHING_LEFT_OUT.setBoolean(null, false);
                PAUSE.setBoolean(game, paused);
            } catch (IllegalAccessException failed) {
                throw new IllegalStateException(failed);
            }
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            game.getMainRenderTarget().bindWrite(true);
        }
        var image = new NativeImage(w, h, false);
        RenderSystem.bindTexture(target.getColorTextureId());
        image.downloadTexture(0, false);
        image.flipY();
        target.destroyBuffers();
        return image;
    }

    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: wormholespeed step " + step); }

    private WormholeSpeedSmoke() {}
}
