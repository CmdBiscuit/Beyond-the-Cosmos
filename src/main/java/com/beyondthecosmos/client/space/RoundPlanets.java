package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.EXTTextureFilterAnisotropic;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

/** Realistic planets, chosen for a world. */
public final class RoundPlanets {
    private static ShaderInstance shader;
    static void setShader(ShaderInstance loaded) { shader = loaded; }

    private enum Map {
        EARTH("earth.jpg", 0.20f, 0.30f, 0.45f), EARTH_CLOUDS("earth_clouds.jpg", 0, 0, 0),
        MOON("moon.jpg", 0.55f, 0.55f, 0.53f), MARS("mars.jpg", 0.72f, 0.42f, 0.25f), VENUS("venus.jpg", 0.88f, 0.80f, 0.60f),
        MERCURY("mercury.jpg", 0.52f, 0.50f, 0.48f), JUPITER("jupiter.jpg", 0.78f, 0.68f, 0.56f), SUN("sun.jpg", 1.0f, 0.78f, 0.36f),
        CERES("ceres.jpg", 0.42f, 0.41f, 0.40f), VESTA("vesta.jpg", 0.70f, 0.66f, 0.60f),
        PALLAS("pallas.jpg", 0.50f, 0.51f, 0.52f), HYGIEA("hygiea.jpg", 0.36f, 0.35f, 0.33f),
        SATURN("saturn.jpg", 0.86f, 0.76f, 0.56f), SATURN_RING("saturn_ring.png", 0, 0, 0),
        // Saturn's four moons: Rhea, Dione and Iapetus from NASA's Cassini mosaics (public domain), Titan's haze painted
        // (tools/SaturnMoonsTexturePainter.java).
        TITAN("titan.jpg", 0.85f, 0.65f, 0.34f), RHEA("rhea.jpg", 0.78f, 0.78f, 0.76f),
        IAPETUS("iapetus.jpg", 0.55f, 0.52f, 0.47f), DIONE("dione.jpg", 0.76f, 0.76f, 0.77f),
        IO("io.jpg", 0.85f, 0.75f, 0.36f), EUROPA("europa.jpg", 0.82f, 0.78f, 0.70f),
        GANYMEDE("ganymede.jpg", 0.58f, 0.54f, 0.48f), CALLISTO("callisto.jpg", 0.40f, 0.36f, 0.31f),
        PANTAGRUEL("pantagruel.jpg", 0.47f, 0.60f, 0.59f), PANURGE("panurge.jpg", 0.86f, 0.89f, 0.92f), THELEME("theleme.jpg", 0.70f, 0.47f, 0.32f);
        final String file;
        final float red, green, blue;
        volatile int texture;
        Map(String file, float red, float green, float blue) { this.file = file; this.red = red; this.green = green; this.blue = blue; }
        @Nullable CelestialBody body() {
            return switch (this) {
                case EARTH -> CelestialBodies.EARTH;
                case MOON -> CelestialBodies.MOON;
                case MARS -> CelestialBodies.MARS;
                case MERCURY -> CelestialBodies.MERCURY;
                case CERES -> CelestialBodies.CERES;
                case VESTA -> CelestialBodies.VESTA;
                case PALLAS -> CelestialBodies.PALLAS;
                case HYGIEA -> CelestialBodies.HYGIEA;
                case RHEA -> CelestialBodies.RHEA;
                case DIONE -> CelestialBodies.DIONE;
                case IAPETUS -> CelestialBodies.IAPETUS;
                case IO -> CelestialBodies.IO;
                case EUROPA -> CelestialBodies.EUROPA;
                case GANYMEDE -> CelestialBodies.GANYMEDE;
                case CALLISTO -> CelestialBodies.CALLISTO;
                case PANTAGRUEL -> CelestialBodies.PANTAGRUEL;
                case PANURGE -> CelestialBodies.PANURGE;
                case THELEME -> CelestialBodies.THELEME;
                default -> null;
            };
        }
    }
    private static boolean loading, earthAhead;
    private static CompletableFuture<Void> work = CompletableFuture.completedFuture(null);
    private static void then(Runnable next) {
        work = work.handleAsync((nothing, failed) -> {
            if (failed != null) BeyondTheCosmos.LOGGER.warn("The realistic planets' maps", failed);
            next.run();
            return null;
        }, run -> {
            var thread = new Thread(run, "Beyond the Cosmos planet maps");
            thread.setDaemon(true);
            thread.start();
        });
    }

    public static void load() {
        if (loading) return;
        loading = true;
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        then(() -> {
            long start = System.nanoTime();
            for (Map map : Map.values()) read(resources, map);
            BeyondTheCosmos.LOGGER.info("Realistic planets' maps loaded in {} ms", (System.nanoTime() - start) / 1_000_000);
        });
    }
    public static void loadEarth() {
        if (loading || earthAhead) return;
        earthAhead = true;
        ResourceManager resources = Minecraft.getInstance().getResourceManager();
        then(() -> {
            long start = System.nanoTime();
            read(resources, Map.EARTH);
            read(resources, Map.EARTH_CLOUDS);
            BeyondTheCosmos.LOGGER.info("Earth's maps loaded for the choice of planets in {} ms", (System.nanoTime() - start) / 1_000_000);
        });
    }
    public static void letEarthGo() {
        if (loading || !earthAhead) return;
        earthAhead = false;
        then(() -> onRenderThread(() -> {
            if (loading || earthAhead) return;
            for (Map map : new Map[] {Map.EARTH, Map.EARTH_CLOUDS}) {
                if (map.texture != 0) GlStateManager._deleteTexture(map.texture);
                map.texture = 0;
            }
            VoxelPlanets.letGo(CelestialBodies.EARTH);
        }));
    }
    static boolean earthIn() { return Map.EARTH.texture != 0 && Map.EARTH_CLOUDS.texture != 0; }

    private static void read(ResourceManager resources, Map map) {
        if (map.texture != 0) return;
        Decoded image;
        try {
            image = decode(resources, map);
        } catch (IOException | RuntimeException failed) {
            BeyondTheCosmos.LOGGER.warn("Could not read the realistic planets' map {}", map.file, failed);
            return;
        }
        CelestialBody blocks = map.body();
        if (blocks != null && VoxelPlanets.builds(blocks)) {
            try {
                VoxelPlanets.build(blocks, image.pixels(), image.width(), image.height());
            } catch (RuntimeException failed) {
                BeyondTheCosmos.LOGGER.warn("Could not lay out {}'s blocks", blocks.id(), failed);
            }
        }
        onRenderThread(() -> {
            try { map.texture = upload(image); } finally { image.free(); }
        });
    }
    private static void onRenderThread(Runnable job) {
        var done = new CompletableFuture<Void>();
        RenderSystem.recordRenderCall(() -> {
            try { job.run(); } finally { done.complete(null); }
        });
        done.join();
    }
    public static int mapsLoaded() {
        int count = 0;
        for (Map map : Map.values()) if (map.texture != 0) count++;
        return count;
    }
    public static int mapCount() { return Map.values().length; }
    static int ringStrip() { return Map.SATURN_RING.texture; }

    private record Decoded(ByteBuffer pixels, int width, int height, int channels) {
        void free() { STBImage.stbi_image_free(pixels); }
    }
    private static Decoded decode(ResourceManager resources, Map map) throws IOException {
        var location = CelestialBodies.id("textures/environment/realistic/" + map.file);
        byte[] bytes;
        try (var in = resources.getResourceOrThrow(location).open()) { bytes = in.readAllBytes(); }
        ByteBuffer data = MemoryUtil.memAlloc(bytes.length);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            data.put(bytes).flip();
            IntBuffer width = stack.mallocInt(1), height = stack.mallocInt(1), channels = stack.mallocInt(1);
            ByteBuffer pixels = STBImage.stbi_load_from_memory(data, width, height, channels, 4);
            if (pixels == null) throw new IOException(map.file + ": " + STBImage.stbi_failure_reason());
            return new Decoded(pixels, width.get(0), height.get(0), 4);
        } finally {
            MemoryUtil.memFree(data);
        }
    }
    private static int upload(Decoded image) {
        int id = GlStateManager._genTexture();
        GlStateManager._bindTexture(id);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, image.width, image.height, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE,
                image.pixels);
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GlStateManager._texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        if (GL.getCapabilities().GL_EXT_texture_filter_anisotropic) GL11.glTexParameterf(GL11.GL_TEXTURE_2D,
                EXTTextureFilterAnisotropic.GL_TEXTURE_MAX_ANISOTROPY_EXT,
                Math.min(16, GL11.glGetFloat(EXTTextureFilterAnisotropic.GL_MAX_TEXTURE_MAX_ANISOTROPY_EXT)));
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        return id;
    }

    private static final double CLOUD_ALTITUDE = 1.003;
    private static final double EARTH_CLOUD_LAP = 480_000, VENUS_CLOUD_LAP = -96_000;
    private static final double SUN_TURN = 144_000;

    static void planet(CelestialBody body, SpaceScene scene, Matrix4f view, float alpha, @Nullable float[] underfoot, double exposure) {
        if (shader == null) return;
        boolean venus = body == CelestialBodies.VENUS, jupiter = body == CelestialBodies.JUPITER, saturn = body == CelestialBodies.SATURN;
        double radius = body.halfSize() * (venus ? VenusClouds.altitude(body) : 1);
        Map map = body == CelestialBodies.EARTH ? Map.EARTH : body == CelestialBodies.MOON ? Map.MOON : body == CelestialBodies.MARS ? Map.MARS
                : venus ? Map.VENUS : jupiter ? Map.JUPITER : saturn ? Map.SATURN : body == CelestialBodies.CERES ? Map.CERES : body == CelestialBodies.VESTA ? Map.VESTA
                : body == CelestialBodies.PALLAS ? Map.PALLAS : body == CelestialBodies.HYGIEA ? Map.HYGIEA
                : body == CelestialBodies.TITAN ? Map.TITAN : body == CelestialBodies.RHEA ? Map.RHEA : body == CelestialBodies.IAPETUS ? Map.IAPETUS
                : body == CelestialBodies.DIONE ? Map.DIONE : body == CelestialBodies.IO ? Map.IO : body == CelestialBodies.EUROPA ? Map.EUROPA
                : body == CelestialBodies.GANYMEDE ? Map.GANYMEDE : body == CelestialBodies.CALLISTO ? Map.CALLISTO
                : body == CelestialBodies.PANTAGRUEL ? Map.PANTAGRUEL : body == CelestialBodies.PANURGE ? Map.PANURGE
                : body == CelestialBodies.THELEME ? Map.THELEME : Map.MERCURY;
        if (VoxelPlanets.shown(body) && VoxelPlanets.draw(body, scene, view, alpha, underfoot, exposure, map.texture, map.red, map.green, map.blue)) return;
        if (!sphere(scene, view, body, body.center(scene.gameTime()).subtract(scene.observerPosition()), radius, scene.sunFrom(body))) return;
        map(map);
        shader.safeGetUniform("LonOffset").set((float) Math.toRadians(body.mapLongitudeOffset()));
        shader.safeGetUniform("LightModel").set(PlanetLight.deepCloud(body) ? 2f : PlanetLight.airless(body) ? 1f : 0f);
        shader.safeGetUniform("Giant").set(jupiter ? 1f : saturn ? 2f : 0f);
        if (jupiter || saturn) shader.safeGetUniform("Flow").set(GiantFlow.cycles(), GiantFlow.pace(body, scene));
        boolean ringed = saturn && underfoot == null && Map.SATURN_RING.texture != 0;
        shader.safeGetUniform("Rings").set((float) SaturnRings.ROUND_FROM, (float) SaturnRings.ROUND_SPAN, ringed ? 1f : 0f);
        if (ringed) RenderSystem.setShaderTexture(3, Map.SATURN_RING.texture);
        shader.safeGetUniform("Lightning").set(jupiter && !JupiterLightning.quiet() ? JupiterLightning.flashes() : 0f);
        shader.safeGetUniform("Exposure").set((float) (photoExposure(exposure) * PlanetLight.sunShare(body, scene.sunFrom(body), scene.gameTime())));
        twilight(body);
        shader.safeGetUniform("FlatLight").set(underfoot == null ? 1 : underfoot[0], underfoot == null ? 1 : underfoot[1],
                underfoot == null ? 1 : underfoot[2], underfoot == null ? 0f : 1f);
        shader.safeGetUniform("Layer").set(venus ? 2f : 0f);
        boolean earth = body == CelestialBodies.EARTH;
        shader.safeGetUniform("CloudShadows").set(earth && underfoot == null ? 0.42f * EarthClouds.shownAt(
                body.distanceToSurface(scene.observerPosition(), scene.gameTime()) - body.launchClearance()) : 0f);
        shader.safeGetUniform("CloudSpin").set(venus ? spin(scene.gameTime(), VENUS_CLOUD_LAP) : spin(scene.gameTime(), EARTH_CLOUD_LAP));
        shader.safeGetUniform("SpinOffset").set(0f);
        if (earth) RenderSystem.setShaderTexture(2, Map.EARTH_CLOUDS.texture);
        draw(alpha, false);
    }

    static void earthClouds(CelestialBody body, SpaceScene scene, Matrix4f view, float alpha) {
        if (shader == null || Map.EARTH_CLOUDS.texture == 0) return;
        boolean blocks = VoxelPlanets.shown(body);
        double altitude = blocks ? Math.max(CLOUD_ALTITUDE, 1 + VoxelPlanets.topOver(body, scene) + 0.0006) : CLOUD_ALTITUDE;
        if (!sphere(scene, view, body, body.center(scene.gameTime()).subtract(scene.observerPosition()), body.halfSize() * altitude,
                scene.sunFrom(body))) return;
        shader.safeGetUniform("CloudBlocks").set(blocks ? (float) VoxelPlanets.BLOCKS : 0f);
        map(Map.EARTH_CLOUDS);
        shader.safeGetUniform("LonOffset").set((float) Math.toRadians(body.mapLongitudeOffset()));
        shader.safeGetUniform("LightModel").set(0f);
        shader.safeGetUniform("Giant").set(0f);
        shader.safeGetUniform("Rings").set(1f, 1f, 0f);
        shader.safeGetUniform("Exposure").set((float) photoExposure(PlanetLight.exposure(body, scene)));
        twilight(body);
        shader.safeGetUniform("FlatLight").set(1f, 1f, 1f, 0f);
        shader.safeGetUniform("Layer").set(1f);
        shader.safeGetUniform("CloudShadows").set(0f);
        shader.safeGetUniform("CloudSpin").set(spin(scene.gameTime(), EARTH_CLOUD_LAP));
        draw(alpha, false);
    }

    static void sun(SpaceScene scene, Matrix4f view, float alpha, float red, float green, float blue) {
        if (shader == null) return;
        Vec3 offset = scene.sunPosition().subtract(scene.observerPosition());
        if (!sphere(scene, view, null, offset, CelestialBodies.sunHalfSize(), new Vec3(0, 1, 0))) return;
        map(Map.SUN);
        shader.safeGetUniform("SunTime").set((float) ((scene.gameTime() % 1_728_000) / 20.0));
        shader.safeGetUniform("LonOffset").set(0f);
        shader.safeGetUniform("LightModel").set(3f);
        shader.safeGetUniform("Giant").set(0f);
        shader.safeGetUniform("Rings").set(1f, 1f, 0f);
        shader.safeGetUniform("Layer").set(0f);
        shader.safeGetUniform("CloudShadows").set(0f);
        shader.safeGetUniform("SpinOffset").set(spin(scene.gameTime(), SUN_TURN));
        RenderSystem.setShaderColor(red, green, blue, alpha);
        draw(alpha, true);
    }

    static double photoExposure(double exposure) { return 1 + (exposure - 1) * 0.1; }

    private static float spin(double gameTime, double lap) {
        return (float) (gameTime % Math.abs(lap) / lap * 2 * Math.PI);
    }
    private static void twilight(CelestialBody body) { twilight(shader, body); }
    static void twilight(ShaderInstance target, CelestialBody body) {
        boolean airless = PlanetLight.airless(body);
        target.safeGetUniform("Twilight").set(airless ? 0f : (float) PlanetLight.twilightStrength(body),
                (float) PlanetLight.twilightReach(body), airless ? 0f : 0.35f);
    }
    private static void map(Map map) {
        shader.safeGetUniform("BaseColor").set(map.red, map.green, map.blue);
        shader.safeGetUniform("Loaded").set(map.texture != 0 ? 1f : 0f);
        RenderSystem.setShaderTexture(0, map.texture);
    }

    private static boolean sphere(SpaceScene scene, Matrix4f view, @Nullable CelestialBody body, Vec3 offset, double radius, Vec3 toSun) {
        return sphere(shader, scene, view, body, offset, radius, toSun, false);
    }
    static boolean sphere(ShaderInstance target, SpaceScene scene, Matrix4f view, @Nullable CelestialBody body, Vec3 offset, double radius,
                          Vec3 toSun, boolean fromWithin) {
        double distance = offset.length();
        if (distance <= radius * 1.000001 && !fromWithin) return false;
        double scale = 100 / distance;
        Vec3 center = scene.directionToLocal(offset).scale(scale);
        var turn = new Matrix3f(view);
        var viewCenter = turn.transform(new Vector3f((float) center.x, (float) center.y, (float) center.z));
        double time = scene.gameTime();
        var frame = new Matrix3f();
        for (int axis = 0; axis < 3; axis++) {
            Vec3 local = new Vec3(axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0);
            Vec3 space = scene.localFrame() == null ? local : scene.localFrame().toSpace(local);
            Vec3 own = body == null ? space : body.toBodyDirection(space, time);
            frame.setColumn(axis, new Vector3f((float) own.x, (float) own.y, (float) own.z));
        }
        frame.mul(new Matrix3f(view).invert());
        Vec3 sun = scene.directionToLocal(toSun);
        var viewSun = turn.transform(new Vector3f((float) sun.x, (float) sun.y, (float) sun.z)).normalize();
        target.safeGetUniform("SphereCenter").set(viewCenter.x, viewCenter.y, viewCenter.z);
        target.safeGetUniform("SphereC").set((float) ((distance - radius) * (distance + radius) * scale * scale));
        target.safeGetUniform("BodyFrame").set(frame);
        target.safeGetUniform("SunDir").set(viewSun.x, viewSun.y, viewSun.z);
        proxyCenter = center;
        proxyRadius = radius * scale;
        proxyView = view;
        return true;
    }
    private static Vec3 proxyCenter = Vec3.ZERO;
    private static double proxyRadius;
    private static Matrix4f proxyView = new Matrix4f();

    private static void draw(float alpha, boolean sunColour) { draw(shader, alpha, sunColour); }
    static void draw(ShaderInstance target, float alpha, boolean sunColour) {
        if (!sunColour) RenderSystem.setShaderColor(1, 1, 1, alpha);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        SkyBlend.over();
        RenderSystem.setShader(() -> target);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        cover(proxyCenter, proxyRadius, point -> buffer.addVertex(proxyView, (float) point.x, (float) point.y, (float) point.z));
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
    }

    static void cover(Vec3 center, double radius, Consumer<Vec3> corner) {
        double distance = center.length(), sine = Math.min(1, radius / distance);
        if (sine < 0.94) {
            Vec3 normal = center.scale(1 / distance);
            Vec3 right = normal.cross(new Vec3(0, 1, 0));
            right = right.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : right.normalize();
            Vec3 up = right.cross(normal).normalize();
            double half = 50 * Math.tan(Math.asin(Math.min(0.999, sine * 1.02 + 0.002)));
            Vec3 middle = normal.scale(50), r = right.scale(half), u = up.scale(half);
            corner.accept(middle.subtract(r).subtract(u));
            corner.accept(middle.add(r).subtract(u));
            corner.accept(middle.add(r).add(u));
            corner.accept(middle.subtract(r).add(u));
            return;
        }
        around(corner);
    }

    static void around(Consumer<Vec3> corner) {
        double s = 50;
        double[][] faces = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        for (double[] f : faces) {
            Vec3 n = new Vec3(f[0], f[1], f[2]);
            Vec3 a = Math.abs(n.y) > 0.5 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
            Vec3 b = n.cross(a);
            Vec3 c = n.scale(s), ea = a.scale(s), eb = b.scale(s);
            corner.accept(c.subtract(ea).subtract(eb));
            corner.accept(c.add(ea).subtract(eb));
            corner.accept(c.add(ea).add(eb));
            corner.accept(c.subtract(ea).add(eb));
        }
    }

    private RoundPlanets() {}
}
