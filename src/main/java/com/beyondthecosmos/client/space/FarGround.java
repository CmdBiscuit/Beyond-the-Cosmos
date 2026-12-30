package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.PlanetShape;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.lang.reflect.Field;
import java.util.Locale;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.util.ObfuscationReflectionHelper;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/** The ground beyond the loaded chunks on a world with no air, out to its true horizon. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class FarGround {
    static final int CELLS = 48;
    private static final int MOST_RINGS = 9;
    private static final double CUBE_REACH = 12_000, SKIRT = 1_000_000;
    private static final double LOWEST = -64, HIGHEST = 320;
    private static final float SINK = 2;
    static final double CATCH_UP = 64;

    public static volatile boolean enabled = true;
    public static boolean on() { return enabled && CosmosClientConfig.get(CosmosClientConfig.FAR_GROUND); }
    private static ShaderInstance shader;
    static void setShader(@Nullable ShaderInstance loaded) { shader = loaded; }

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(work -> {
        Thread thread = new Thread(work, "Beyond the Cosmos far ground");
        thread.setDaemon(true);
        thread.setPriority(Thread.MIN_PRIORITY + 1);
        return thread;
    });
    private static final ConcurrentLinkedQueue<Built> MADE = new ConcurrentLinkedQueue<>();

    private static final class Ring {
        double x, z;
        int spacing;
        @Nullable VertexBuffer mesh;
        @Nullable VertexBuffer skirt;
        void close() {
            if (mesh != null) mesh.close();
            if (skirt != null) skirt.close();
            mesh = skirt = null;
        }
    }
    private record Job(int generation, int index, int spacing, long x, long z, double hole, double reach, boolean last, boolean round,
                       FarGroundLand.Sampler land, CelestialBody body, PlanetShape shape, @Nullable FarGroundColours.Faces faces) {}
    private record Built(Job job, @Nullable MeshData mesh, @Nullable ByteBufferBuilder memory, @Nullable MeshData skirt,
                         @Nullable ByteBufferBuilder skirtMemory) {
        void free() {
            if (mesh != null) mesh.close();
            if (skirt != null) skirt.close();
            if (memory != null) memory.close();
            if (skirtMemory != null) skirtMemory.close();
        }
    }

    private static ClientLevel level;
    private static CelestialBody body;
    private static FarGroundLand.Sampler land;
    private static FarGroundColours.Faces faces;
    private static PlanetShape shape;
    private static boolean round;
    private static int generation, finest, ringCount;
    private static double inner, reach;
    private static final Ring[] RINGS = new Ring[MOST_RINGS];
    private static boolean busy;
    private static float shown;
    private static int framesDrawn, ringsMade;

    public static int framesDrawn() { return framesDrawn; }
    public static int ringsMade() { return ringsMade; }
    public static int rings() { return ringCount; }
    public static int ringsReady() {
        int ready = 0;
        for (int k = 0; k < ringCount; k++) if (RINGS[k] != null) ready++;
        return ready;
    }
    public static double reach(CelestialBody world) {
        return reach(world, Minecraft.getInstance().options.getEffectiveRenderDistance(), PlanetShape.round());
    }
    public static boolean settled(Vec3 eye) {
        if (ringCount == 0) return false;
        for (int k = 0; k < ringCount; k++) {
            Ring ring = RINGS[k];
            if (ring == null || Math.max(Math.abs(eye.x - ring.x), Math.abs(eye.z - ring.z)) > 2.0 * ring.spacing) return false;
        }
        return !busy;
    }
    public static float shownIn(Level in) { return in == level ? shown : 0; }
    public static boolean has(@Nullable CelestialBody world) { return FarGroundLand.has(world); }
    public static String colours() { return body == null ? "no world" : FarGroundColours.describe(body); }
    public static double top(CelestialBody world, double x, double z) {
        var sampler = FarGroundLand.of(world);
        if (sampler == null) return Double.NaN;
        double[] out = new double[2];
        sampler.sample(x, z, out);
        return out[0];
    }
    public static double drop(CelestialBody world, double distance) {
        if (!PlanetShape.round()) return 0;
        double edge = Minecraft.getInstance().options.getEffectiveRenderDistance() * 16.0;
        double t = Math.clamp((distance - edge) / CATCH_UP, 0, 1), eased = t * t * (3 - 2 * t);
        return Math.max(0, (distance * distance - edge * edge * (1 - eased)) / (2 * world.halfSize() * world.surfaceScale()));
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        take();
        ClientLevel here = game.level;
        CelestialBody standing = here == null || game.player == null ? null : CelestialBodies.forSurface(here.dimension()).orElse(null);
        FarGroundLand.Sampler sampler = FarGroundLand.of(standing);
        if (sampler == null) {
            if (level != null) forget();
            return;
        }
        int distance = game.options.getEffectiveRenderDistance();
        PlanetShape now = PlanetShape.current();
        double hole = 0.7 * distance * 16;
        int cell = Math.max(2, Integer.highestOneBit((int) Math.max(1, hole / 32))) * CosmosClientConfig.get(CosmosClientConfig.FAR_GROUND_DETAIL).coarser;
        if (here != level || standing != body || now != shape || cell != finest || hole != inner) {
            forget();
            level = here;
            body = standing;
            land = sampler;
            shape = now;
            round = now == PlanetShape.ROUND;
            finest = cell;
            inner = hole;
            reach = reach(standing, distance, round);
            ringCount = 1;
            while (ringCount < MOST_RINGS && (double) CELLS * (finest << (ringCount - 1)) < reach) ringCount++;
            FarGroundColours.enter(game, standing);
            faces = FarGroundColours.faces(game, standing);
        }
        if (on()) FarGroundColours.learn(game, body, land);
        schedule(game.player.getEyePosition());
    }

    private static double reach(CelestialBody world, int distance, boolean round) {
        if (!round) return CUBE_REACH;
        double radius = world.halfSize() * world.surfaceScale();
        double top = Math.min(world.exitAltitude() - 60, CelestialBody.SURFACE_DATUM + distance * 16 + 32) + 40;
        double far = Math.sqrt(2 * radius * (top - LOWEST)) + Math.sqrt(2 * radius * (HIGHEST - LOWEST));
        return Math.clamp(far, 1024, 16_384);
    }

    private static void schedule(Vec3 eye) {
        if (busy) return;
        int next = -1;
        for (int k = 0; k < ringCount && next < 0; k++) if (RINGS[k] == null) next = k;
        for (int k = 0; k < ringCount && next < 0; k++) {
            Ring ring = RINGS[k];
            if (Math.max(Math.abs(eye.x - ring.x), Math.abs(eye.z - ring.z)) > 2.0 * ring.spacing) next = k;
        }
        if (next < 0) return;
        int spacing = finest << next;
        long step = 2L * spacing;
        long x = Math.round(eye.x / step) * step, z = Math.round(eye.z / step) * step;
        double hole = next == 0 ? -1 : (CELLS / 2 - 3) * (double) spacing;
        Job job = new Job(generation, next, spacing, x, z, hole, reach, next == ringCount - 1, round, land, body, shape, faces);
        busy = true;
        WORKER.execute(() -> {
            Built built;
            try {
                built = make(job);
            } catch (Throwable failed) {
                BeyondTheCosmos.LOGGER.error("The far ground's ring {} of {} could not be made", job.index(), job.body().id(), failed);
                built = new Built(job, null, null, null, null);
            }
            MADE.add(built);
        });
    }

    private static void take() {
        Built built;
        while ((built = MADE.poll()) != null) {
            busy = false;
            try {
                if (built.job().generation() != generation) continue;
                Ring ring = RINGS[built.job().index()];
                if (ring == null) RINGS[built.job().index()] = ring = new Ring();
                ring.close();
                ring.x = built.job().x();
                ring.z = built.job().z();
                ring.spacing = built.job().spacing();
                if (built.mesh() != null) {
                    ring.mesh = new VertexBuffer(VertexBuffer.Usage.STATIC);
                    ring.mesh.bind();
                    ring.mesh.upload(built.mesh());
                }
                if (built.skirt() != null) {
                    ring.skirt = new VertexBuffer(VertexBuffer.Usage.STATIC);
                    ring.skirt.bind();
                    ring.skirt.upload(built.skirt());
                }
                VertexBuffer.unbind();
                ringsMade++;
            } finally {
                built.free();
            }
        }
    }

    private static void forget() {
        generation++;
        for (int k = 0; k < RINGS.length; k++) {
            if (RINGS[k] != null) RINGS[k].close();
            RINGS[k] = null;
        }
        level = null;
        body = null;
        land = null;
        ringCount = 0;
    }

    @SubscribeEvent
    public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        forget();
        FarGroundColours.clear();
    }

    @SubscribeEvent
    public static void frame(RenderFrameEvent.Pre event) { shown = 0; }

    private static Built make(Job job) {
        return PlanetShape.as(job.shape(), () -> {
            FarGroundColours.regions(job.body(), job.shape(), job.land(), job.faces());
            int n = CELLS, w = 2 * n + 1, s = job.spacing();
            boolean[] cell = new boolean[2 * n * 2 * n];
            boolean[] needed = new boolean[w * w];
            int cells = 0;
            double cut = job.round() ? 1.1 * job.reach() : Double.MAX_VALUE;
            for (int j = 0; j < 2 * n; j++) for (int i = 0; i < 2 * n; i++) {
                double x0 = (i - n) * (double) s, x1 = x0 + s, z0 = (j - n) * (double) s, z1 = z0 + s;
                boolean in;
                if (job.index() == 0) {
                    double far = Math.hypot(Math.max(Math.abs(x0), Math.abs(x1)), Math.max(Math.abs(z0), Math.abs(z1)));
                    in = far > job.hole();
                } else {
                    in = !(x0 >= -job.hole() && x1 <= job.hole() && z0 >= -job.hole() && z1 <= job.hole());
                }
                if (Math.hypot(gap(x0, x1), gap(z0, z1)) > cut) in = false;
                if (!in) continue;
                cell[i + j * 2 * n] = true;
                cells++;
                for (int dj = 0; dj <= 1; dj++) for (int di = 0; di <= 1; di++) needed[(i + di) + (j + dj) * w] = true;
            }
            float[] top = new float[w * w];
            byte[] slot = new byte[w * w];
            int[] paint = new int[w * w];
            double[] out = new double[2];
            for (int j = 0; j < w; j++) for (int i = 0; i < w; i++) {
                int at = i + j * w;
                if (!needed[at]) continue;
                double x = job.x() + (i - n) * (double) s, z = job.z() + (j - n) * (double) s;
                job.land().sample(x, z, out);
                top[at] = (float) out[0];
                slot[at] = (byte) out[1];
                paint[at] = FarGroundColours.painted(job.faces(), job.body(), x, z);
            }
            MeshData mesh = null;
            ByteBufferBuilder memory = null;
            if (cells > 0) {
                memory = new ByteBufferBuilder(cells * 4 * DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize());
                var builder = new BufferBuilder(memory, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                for (int j = 0; j < 2 * n; j++) for (int i = 0; i < 2 * n; i++) {
                    if (!cell[i + j * 2 * n]) continue;
                    corner(builder, top, slot, paint, needed, w, n, s, i, j);
                    corner(builder, top, slot, paint, needed, w, n, s, i, j + 1);
                    corner(builder, top, slot, paint, needed, w, n, s, i + 1, j + 1);
                    corner(builder, top, slot, paint, needed, w, n, s, i + 1, j);
                }
                mesh = builder.build();
            }
            MeshData skirt = null;
            ByteBufferBuilder skirtMemory = null;
            if (job.last() && !job.round()) {
                double sum = 0, r = 0, g = 0, b = 0;
                int count = 0;
                int[] slots = new int[FarGroundColours.SLOTS];
                for (int k = 0; k < w; k++) for (int[] at : new int[][] {{k, 0}, {k, w - 1}, {0, k}, {w - 1, k}}) {
                    int index = at[0] + at[1] * w;
                    if (!needed[index]) continue;
                    sum += top[index];
                    r += paint[index] >> 16 & 255;
                    g += paint[index] >> 8 & 255;
                    b += paint[index] & 255;
                    slots[Math.floorMod(slot[index], FarGroundColours.SLOTS)]++;
                    count++;
                }
                if (count > 0) {
                    int most = 0;
                    for (int k = 1; k < slots.length; k++) if (slots[k] > slots[most]) most = k;
                    float y = (float) (sum / count), half = (n - 1) * (float) s, far = (float) SKIRT;
                    int colour = (int) (r / count) << 16 | (int) (g / count) << 8 | (int) (b / count);
                    skirtMemory = new ByteBufferBuilder(16 * DefaultVertexFormat.POSITION_TEX_COLOR.getVertexSize());
                    var builder = new BufferBuilder(skirtMemory, VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
                    float[][] sides = {{-far, -far, -half, -half, half, -half, far, -far}, {far, -far, half, -half, half, half, far, far},
                            {far, far, half, half, -half, half, -far, far}, {-far, far, -half, half, -half, -half, -far, -far}};
                    for (float[] side : sides) for (int k = 0; k < 4; k++) vertex(builder, side[2 * k], y, side[2 * k + 1], most, colour, 1);
                    skirt = builder.build();
                }
            }
            return new Built(job, mesh, memory, skirt, skirtMemory);
        });
    }

    private static double gap(double a, double b) { return a > 0 ? a : b < 0 ? -b : 0; }

    private static void corner(BufferBuilder builder, float[] top, byte[] slot, int[] paint, boolean[] needed, int w, int n, int s,
                               int i, int j) {
        int at = i + j * w;
        float here = top[at];
        float east = i + 1 < w && needed[at + 1] ? top[at + 1] : here, west = i > 0 && needed[at - 1] ? top[at - 1] : here;
        float south = j + 1 < w && needed[at + w] ? top[at + w] : here, north = j > 0 && needed[at - w] ? top[at - w] : here;
        double dx = (east - west) / (2.0 * s), dz = (south - north) / (2.0 * s), length = Math.sqrt(1 + dx * dx + dz * dz);
        double nx = dx / length, ny = 1 / length, nz = dz / length;
        float shade = (float) (ny * ny + 0.6 * nx * nx + 0.8 * nz * nz);
        vertex(builder, (i - n) * (float) s, here, (j - n) * (float) s, slot[at], paint[at], shade);
    }
    private static void vertex(BufferBuilder builder, float x, float y, float z, int slot, int paint, float shade) {
        builder.addVertex(x, y, z).setUv(Math.floorMod(slot, FarGroundColours.SLOTS), 0)
                .setColor(paint >> 16 & 255, paint >> 8 & 255, paint & 255, Math.round(255 * Math.clamp(shade, 0, 1)));
    }

    static void render(CelestialBody standing, Camera camera, Matrix4f view, Matrix4f projection, float fade) {
        if (!on() || shader == null || standing != body || level == null || fade <= 0.004f) return;
        var game = Minecraft.getInstance();
        if (game.level != level || !PackSky.skyShows(camera)) return;
        Vec3 eye = camera.getPosition();
        double farthest = 0;
        boolean any = false;
        for (int k = 0; k < ringCount; k++) {
            Ring ring = RINGS[k];
            if (ring == null || ring.mesh == null) continue;
            any = true;
            double half = (double) CELLS * ring.spacing;
            double across = Math.hypot(Math.abs(ring.x - eye.x) + half, Math.abs(ring.z - eye.z) + half);
            if (round) across = Math.min(across, 1.1 * reach + 2.0 * ring.spacing);
            farthest = Math.max(farthest, Math.hypot(across, drop(body, across) + HIGHEST - LOWEST + Math.abs(eye.y)));
        }
        if (!any) return;
        float far = game.gameRenderer.getDepthFar();
        float scale = (float) (0.85 * far / farthest);
        float rim = game.options.getEffectiveRenderDistance() * 16;
        boolean pack = ShaderPacks.inUse();
        int kind = pack ? packKind() : -1;
        float[] ground = pack ? packLight(level) : light(0, 15), gain = FarGroundColours.gain(body);
        int lavaColour = pack ? 0 : FarGroundColours.lava(game);
        float[] lava = pack ? PACK_LAVA[kind] : new float[] {(lavaColour >> 16 & 255) / 255f, (lavaColour >> 8 & 255) / 255f, (lavaColour & 255) / 255f};
        float[] lavaLight = pack ? new float[] {1, 1, 1} : light(15, 15);
        RenderSystem.setShaderTexture(0, FarGroundColours.table(body));
        RenderSystem.setShader(() -> shader);
        shader.safeGetUniform("Curve").set(round ? (float) (1 / (2 * body.halfSize() * body.surfaceScale())) : 0f, rim, (float) CATCH_UP);
        shader.safeGetUniform("Sink").set(SINK, rim - 16, rim + 8);
        shader.safeGetUniform("Gain").set(gain[0], gain[1], gain[2]);
        shader.safeGetUniform("GroundLight").set(ground[0], ground[1], ground[2]);
        shader.safeGetUniform("LavaLight").set(lavaLight[0], lavaLight[1], lavaLight[2]);
        shader.safeGetUniform("Lava").set(lava[0], lava[1], lava[2]);
        shader.safeGetUniform("Fade").set(fade);
        shader.safeGetUniform("Unboost").set(kind > 0 ? 1f : 0f);
        boolean blend = fade < 0.999f;
        if (blend) {
            RenderSystem.enableBlend();
            SkyBlend.over();
        } else RenderSystem.disableBlend();
        RenderSystem.enableCull();
        try {
            Ring last = RINGS[ringCount - 1];
            if (last != null && last.skirt != null) {
                RenderSystem.disableDepthTest();
                RenderSystem.depthMask(false);
                float skirtScale = (float) (0.85 * far / (SKIRT * 1.5));
                shader.safeGetUniform("Scale").set(skirtScale);
                origin(last, eye);
                last.skirt.bind();
                last.skirt.drawWithShader(view, SkyShrink.projection(projection, skirtScale), shader);
            }
            shader.safeGetUniform("Scale").set(scale);
            projection = SkyShrink.projection(projection, scale);
            RenderSystem.depthMask(true);
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            if (blend) {
                RenderSystem.colorMask(false, false, false, false);
                RenderSystem.depthMask(true);
                rings(eye, view, projection);
                RenderSystem.colorMask(true, true, true, true);
                RenderSystem.depthMask(false);
                rings(eye, view, projection);
            } else {
                RenderSystem.depthMask(true);
                rings(eye, view, projection);
            }
            VertexBuffer.unbind();
            RenderSystem.depthMask(true);
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, Minecraft.ON_OSX);
        } finally {
            RenderSystem.colorMask(true, true, true, true);
            RenderSystem.depthMask(false);
            RenderSystem.disableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
        }
        shown = fade;
        framesDrawn++;
    }

    private static void rings(Vec3 eye, Matrix4f view, Matrix4f projection) {
        for (int k = 0; k < ringCount; k++) {
            Ring ring = RINGS[k];
            if (ring == null || ring.mesh == null) continue;
            origin(ring, eye);
            ring.mesh.bind();
            ring.mesh.drawWithShader(view, projection, shader);
        }
    }
    private static void origin(Ring ring, Vec3 eye) {
        shader.safeGetUniform("Origin").set((float) (ring.x - eye.x), (float) -eye.y, (float) (ring.z - eye.z));
    }

    private static Field lightPixels;
    private static boolean noLightPixels;
    private static float[] light(int block, int sky) {
        if (!noLightPixels) {
            try {
                if (lightPixels == null) lightPixels = ObfuscationReflectionHelper.findField(LightTexture.class, "lightPixels");
                NativeImage pixels = (NativeImage) lightPixels.get(Minecraft.getInstance().gameRenderer.lightTexture());
                int p = pixels.getPixelRGBA(block, sky);
                return new float[] {(p & 255) / 255f, (p >> 8 & 255) / 255f, (p >> 16 & 255) / 255f};
            } catch (ReflectiveOperationException | RuntimeException failed) {
                noLightPixels = true;
                BeyondTheCosmos.LOGGER.warn("The far ground could not read the lightmap; it is lit by the world's daylight instead: {}", failed.toString());
            }
        }
        return block > 0 ? new float[] {1, 1, 1} : SurfaceTerrainBridge.daylightColour(body);
    }

    private static float[] packLight(ClientLevel world) {
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        float darken = world.getSkyDarken(1.0F);
        float sky = LightTexture.getBrightness(world.dimensionType(), 15) * (darken * 0.95F + 0.05F);
        Vector3f colours = new Vector3f(darken, darken, 1).lerp(new Vector3f(1, 1, 1), 0.35F).mul(sky)
                .lerp(new Vector3f(0.75F, 0.75F, 0.75F), 0.04F);
        world.effects().adjustLightmapColors(world, partial, darken, 1.5F, sky, 0, 15, colours);
        return new float[] {Math.clamp(colours.x, 0f, 1f), Math.clamp(colours.y, 0f, 1f), Math.clamp(colours.z, 0f, 1f)};
    }

    private static final float[][] PACK_LAVA = {
            {235 / 255f, 173 / 255f, 54 / 255f}, {1f, 226 / 255f, 93 / 255f}, {252 / 255f, 208 / 255f, 89 / 255f}};

    private static int packKind() {
        String name = ShaderPacks.packName().toLowerCase(Locale.ROOT);
        return name.contains("bsl") ? 1 : name.contains("reimagined") ? 2 : 0;
    }

    private FarGround() {}
}
