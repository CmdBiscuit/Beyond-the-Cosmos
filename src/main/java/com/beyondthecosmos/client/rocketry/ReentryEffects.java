package com.beyondthecosmos.client.rocketry;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.compat.ShaderPackOverlay;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.client.space.SpaceCarry;
import com.beyondthecosmos.client.space.SpaceSunShadows;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.space.AeroShape;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap;
import java.io.IOException;
import java.nio.FloatBuffer;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4d;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;

/** What coming in fast through a world's air looks like. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class ReentryEffects {
    private static ShaderInstance plasmaShader, compositeShader;
    private static TextureTarget glowTarget;
    private static float fogStart, fogEnd = 1;
    private static float[] fogColour = {0, 0, 0, 0};

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class Shaders {
        @SubscribeEvent public static void register(RegisterShadersEvent event) throws IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("reentry_plasma"), DefaultVertexFormat.POSITION),
                    loaded -> plasmaShader = loaded);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("reentry_composite"), DefaultVertexFormat.POSITION_TEX),
                    loaded -> compositeShader = loaded);
        }
        private Shaders() {}
    }

    public record Body(UUID id, Matrix4d toWorld, Vector3d velocity, Vector3d middle, Supplier<List<AeroShape.Box>> boxes, String stamp) {}
    public interface Source { void each(ClientLevel level, float partial, Consumer<Body> out); }
    public static volatile Source crafts = (level, partial, out) -> {};

    private static final int TEXTURE = 128;
    private static final int MOST_SPARKS = 500;
    private static final ResourceLocation SPARK = ResourceLocation.fromNamespaceAndPath(BeyondTheCosmos.MOD_ID, "textures/effect/glow.png");

    private static final class Spark {
        float x, y, z, vx, vy, vz, age, life, size;
    }
    private static final class Look {
        Body body;
        float plasma, vapor;
        double heat, mach, density;
        @Nullable Atmosphere.Kind kind;
        @Nullable List<AeroShape.Box> boxes;
        @Nullable List<AeroShape.Box> near;
        Vector3d origin = new Vector3d();
        String stamp = "";
        long boxesAt = Long.MIN_VALUE;
        int burnedSeen = -1;
        @Nullable AeroShape.Shape shape;
        long shapeAt = Long.MIN_VALUE;
        int texture = -1;
        float outlineU0, outlineW0, outlineU1, outlineW1, frontMost, backMost, size;
        float[] edges = new float[0];
        final List<Spark> sparks = new ArrayList<>();
        float sparkDebt;
        long seen;
        Vector3d flow = new Vector3d(0, -1, 0);
    }
    private static final Map<UUID, Look> LOOKS = new HashMap<>();
    private static long frame;
    private static long lastNanos;
    private static TextureTarget solidDepth;
    private static boolean depthCopied;
    private static FloatBuffer pixels;
    private static int drawnLast;
    private static float strongestLast;
    public static int drawn() { return drawnLast; }
    public static boolean drawGlow = true;
    public static float strongest() { return strongestLast; }
    public static boolean glowShown() { return CosmosClientConfig.get(CosmosClientConfig.REENTRY_GLOW); }
    public static int[] glowSize(int width, int height) {
        double share = CosmosClientConfig.get(CosmosClientConfig.REENTRY_GLOW_RESOLUTION);
        return new int[] {Math.max(1, (int) (width * share)), Math.max(1, (int) (height * share))};
    }

    @SubscribeEvent public static void stage(RenderLevelStageEvent event) {
        var stage = event.getStage();
        if (SpaceSunShadows.perspective()) return;
        var game = Minecraft.getInstance();
        if (game.level == null || ShaderPacks.renderingShadows()) return;
        boolean pack = ShaderPacks.inUse();
        if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) {
            depthCopied = false;
            update(game, event.getPartialTick().getGameTimeDeltaPartialTick(false));
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_SOLID_BLOCKS && !pack) {
            if (anyShown()) copyDepth(game);
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            fogStart = RenderSystem.getShaderFogStart();
            fogEnd = RenderSystem.getShaderFogEnd();
            fogColour = RenderSystem.getShaderFogColor().clone();
        } else if (stage == RenderLevelStageEvent.Stage.AFTER_LEVEL && anyShown()) {
            withCamera(event, () -> {
                if (pack || !depthCopied) copyDepth(game);
                draw(game, event);
            });
        }
    }

    private static void withCamera(RenderLevelStageEvent event, Runnable drawing) {
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        var sorting = RenderSystem.getVertexSorting();
        float start = RenderSystem.getShaderFogStart(), end = RenderSystem.getShaderFogEnd();
        float[] colour = RenderSystem.getShaderFogColor().clone();
        var modelView = RenderSystem.getModelViewStack();
        RenderSystem.setProjectionMatrix(event.getProjectionMatrix(), VertexSorting.DISTANCE_TO_ORIGIN);
        modelView.pushMatrix();
        modelView.set(event.getModelViewMatrix());
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setShaderFogStart(fogStart);
        RenderSystem.setShaderFogEnd(fogEnd);
        RenderSystem.setShaderFogColor(fogColour[0], fogColour[1], fogColour[2], fogColour[3]);
        try {
            drawing.run();
        } finally {
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(projection, sorting);
            RenderSystem.setShaderFogStart(start);
            RenderSystem.setShaderFogEnd(end);
            RenderSystem.setShaderFogColor(colour[0], colour[1], colour[2], colour[3]);
        }
    }

    private static boolean anyShown() {
        for (Look look : LOOKS.values()) if (look.seen == frame && (look.plasma > 0.01f || look.vapor > 0.01f || !look.sparks.isEmpty())) return true;
        return false;
    }

    private static void update(Minecraft game, float partial) {
        frame++;
        long nanos = System.nanoTime();
        float seconds = lastNanos == 0 ? 0 : Math.min(0.1f, (nanos - lastNanos) / 1.0E9f);
        lastNanos = nanos;
        ClientLevel level = game.level;
        Vec3 camera = game.gameRenderer.getMainCamera().getPosition();
        double time = level.getGameTime() + (double) partial;
        List<Body> bodies = new ArrayList<>();
        if (Atmosphere.airy(level.dimension())) {
            crafts.each(level, partial, bodies::add);
            Body player = playerBody(game, partial);
            if (player != null) bodies.add(player);
        }
        for (Body body : bodies) {
            Vector3d at = body.toWorld().transformPosition(new Vector3d(body.middle()));
            if (at.distanceSquared(camera.x, camera.y, camera.z) > 1500.0 * 1500.0) continue;
            Look look = LOOKS.computeIfAbsent(body.id(), id -> new Look());
            look.body = body;
            look.seen = frame;
            var going = body.velocity();
            var air = Atmosphere.acting(level.dimension(), new Vec3(at.x, at.y, at.z), new Vec3(going.x, going.y, going.z), time);
            if (air != null && air.density() <= 0) air = null;
            double heat = 0, mach = 0, density = 0;
            Vector3d against = new Vector3d(body.velocity());
            if (air != null) {
                against.sub(air.wind().x, air.wind().y, air.wind().z);
                double speed = against.length();
                heat = Atmosphere.heat(air, speed);
                mach = speed / air.sound();
                density = air.ground() ? 2 * PlumeAir.pressure(level, at.y) : air.density() / Atmosphere.referenceDensity();
                look.kind = air.kind();
                if (speed > 1) {
                    Matrix4d back = new Matrix4d(body.toWorld()).invert();
                    Vector3d flow = back.transformDirection(new Vector3d(against).negate().normalize());
                    if (flow.lengthSquared() > 1.0E-9) look.flow = flow.normalize();
                }
            }
            look.heat = heat;
            look.mach = mach;
            look.density = density;
            float plasma = (float) (smooth(3, 50, heat) + 0.6 * smooth(50, 250, heat));
            float vapor = (float) (smooth(0.9, 1.2, mach) * (1 - 0.6 * smooth(1.6, 3.5, mach)) * smooth(0.25, 2.5, density) * (1 - smooth(4, 30, heat)));
            look.plasma = ease(look.plasma, plasma, seconds, 2.5f, 1.0f);
            look.vapor = ease(look.vapor, vapor, seconds, 3f, 1.5f);
            if (look.plasma > 0.01f || look.vapor > 0.01f) shape(look, level);
            sparks(look, seconds);
        }
        LOOKS.values().removeIf(look -> {
            if (look.seen == frame) return false;
            if (look.texture >= 0) GlStateManager._deleteTexture(look.texture);
            return true;
        });
    }

    @Nullable private static Body playerBody(Minecraft game, float partial) {
        var player = game.player;
        if (player == null || !game.level.dimension().equals(CelestialBodies.SPACE) || player.isPassenger() || SpaceCarry.flies(player)
                || player.isSpectator()) return null;
        if (ModList.get().isLoaded("sable") && SableCrew.aboard(player)) return null;
        Vec3 at = player.getPosition(partial);
        Vector3d velocity = new Vector3d(player.getX() - player.xo, player.getY() - player.yo, player.getZ() - player.zo).mul(20);
        var box = player.getBoundingBox();
        double w = (box.maxX - box.minX) / 2, h = box.maxY - box.minY;
        List<AeroShape.Box> boxes = List.of(new AeroShape.Box(0, -w, 0, -w, w, h, w));
        return new Body(player.getUUID(), new Matrix4d().translation(at.x, at.y, at.z), velocity, new Vector3d(0, h / 2, 0), () -> boxes, "player");
    }

    private static void shape(Look look, ClientLevel level) {
        Body body = look.body;
        long now = level.getGameTime();
        if (look.boxes == null || !look.stamp.equals(body.stamp()) || now - look.boxesAt > 40 || now < look.boxesAt
                || look.burnedSeen != ReentryHeat.burnedShown) {
            look.boxes = body.boxes().get();
            look.stamp = body.stamp();
            look.boxesAt = now;
            look.burnedSeen = ReentryHeat.burnedShown;
            look.shape = null;
            Vector3d o = new Vector3d(body.middle());
            look.origin = o;
            List<AeroShape.Box> near = new ArrayList<>(look.boxes.size());
            for (AeroShape.Box box : look.boxes)
                near.add(new AeroShape.Box(box.block(), box.minX() - o.x, box.minY() - o.y, box.minZ() - o.z, box.maxX() - o.x, box.maxY() - o.y, box.maxZ() - o.z));
            look.near = near;
        }
        if (look.near == null || look.near.isEmpty()) return;
        if (look.shape != null && (look.shape.flow.dot(look.flow) > Math.cos(Math.toRadians(1.5)) || now - look.shapeAt < 2 && now >= look.shapeAt)) return;
        var shape = AeroShape.of(look.near, look.flow, 96, true);
        if (shape == null) return;
        look.shape = shape;
        look.shapeAt = now;
        paint(look, shape);
    }

    private static void paint(Look look, AeroShape.Shape shape) {
        int size = TEXTURE, mx = Math.max(0, (size - shape.width) / 2), my = Math.max(0, (size - shape.height) / 2);
        float[] cover = new float[size * size], front = new float[size * size], back = new float[size * size];
        boolean[] known = new boolean[size * size];
        ArrayDeque<Integer> reach = new ArrayDeque<>();
        List<Float> edges = new ArrayList<>();
        for (int j = 0; j < shape.height && j + my < size; j++) for (int i = 0; i < shape.width && i + mx < size; i++) {
            int c = i + j * shape.width;
            if (Float.isNaN(shape.front[c])) continue;
            int t = (i + mx) + (j + my) * size;
            cover[t] = 1;
            front[t] = shape.front[c];
            back[t] = shape.back[c];
            known[t] = true;
            reach.add(t);
            boolean edge = i == 0 || j == 0 || i == shape.width - 1 || j == shape.height - 1
                    || Float.isNaN(shape.front[c - 1]) || Float.isNaN(shape.front[c + 1])
                    || Float.isNaN(shape.front[c - shape.width]) || Float.isNaN(shape.front[c + shape.width]);
            if (edge || (i + j) % 5 == 0) {
                double u = shape.u0 + (i + 0.5) * shape.cell, w = shape.w0 + (j + 0.5) * shape.cell, along = shape.front[c] - 0.05;
                edges.add((float) (u * shape.u.x + w * shape.w.x + along * shape.flow.x));
                edges.add((float) (u * shape.u.y + w * shape.w.y + along * shape.flow.y));
                edges.add((float) (u * shape.u.z + w * shape.w.z + along * shape.flow.z));
                edges.add(edge ? 1f : 0f);
            }
        }
        while (!reach.isEmpty()) {
            int t = reach.poll(), x = t % size, y = t / size;
            for (int k = 0; k < 4; k++) {
                int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), ny = y + (k == 2 ? 1 : k == 3 ? -1 : 0);
                if (nx < 0 || ny < 0 || nx >= size || ny >= size) continue;
                int n = nx + ny * size;
                if (known[n]) continue;
                known[n] = true;
                front[n] = front[t];
                back[n] = back[t];
                reach.add(n);
            }
        }
        if (pixels == null) pixels = MemoryUtil.memAllocFloat(size * size * 4);
        pixels.clear();
        for (int t = 0; t < size * size; t++) {
            pixels.put(cover[t]);
            pixels.put(front[t]);
            pixels.put(back[t]);
            pixels.put(1);
        }
        pixels.flip();
        if (look.texture < 0) look.texture = GlStateManager._genTexture();
        RenderSystem.bindTexture(look.texture);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, size, size, 0, GL11.GL_RGBA, GL11.GL_FLOAT, pixels);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 7);
        GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        RenderSystem.bindTexture(0);
        look.outlineU0 = (float) (shape.u0 - mx * shape.cell);
        look.outlineW0 = (float) (shape.w0 - my * shape.cell);
        look.outlineU1 = (float) (look.outlineU0 + size * shape.cell);
        look.outlineW1 = (float) (look.outlineW0 + size * shape.cell);
        look.frontMost = shape.frontMost;
        look.backMost = shape.backMost;
        look.size = (float) (Math.max(shape.width, shape.height) * shape.cell);
        look.edges = new float[edges.size()];
        for (int k = 0; k < edges.size(); k++) look.edges[k] = edges.get(k);
    }

    private static void sparks(Look look, float seconds) {
        var random = Minecraft.getInstance().level.random;
        for (var it = look.sparks.iterator(); it.hasNext(); ) {
            Spark spark = it.next();
            spark.age += seconds;
            if (spark.age >= spark.life) { it.remove(); continue; }
            spark.x += spark.vx * seconds;
            spark.y += spark.vy * seconds;
            spark.z += spark.vz * seconds;
        }
        if (look.plasma < 0.15f || look.edges.length == 0) return;
        look.sparkDebt += seconds * (look.plasma - 0.1f) * (14 + 3 * look.size * look.size);
        Vector3d flow = look.flow;
        while (look.sparkDebt >= 1 && look.sparks.size() < MOST_SPARKS) {
            look.sparkDebt--;
            int k = random.nextInt(look.edges.length / 4) * 4;
            if (look.edges[k + 3] < 0.5f && random.nextFloat() < 0.6f) k = random.nextInt(look.edges.length / 4) * 4;
            Spark spark = new Spark();
            spark.x = look.edges[k];
            spark.y = look.edges[k + 1];
            spark.z = look.edges[k + 2];
            float speed = 14 + 30 * random.nextFloat() * Math.min(1.5f, look.plasma);
            spark.vx = (float) (flow.x * speed + random.nextGaussian() * 2.5);
            spark.vy = (float) (flow.y * speed + random.nextGaussian() * 2.5);
            spark.vz = (float) (flow.z * speed + random.nextGaussian() * 2.5);
            spark.life = 0.25f + 0.8f * random.nextFloat();
            spark.size = 0.05f + 0.07f * random.nextFloat() * look.plasma;
            look.sparks.add(spark);
        }
        if (look.sparkDebt > 4) look.sparkDebt = 4;
    }

    private static void copyDepth(Minecraft game) {
        var main = game.getMainRenderTarget();
        if (solidDepth == null) solidDepth = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        else if (solidDepth.width != main.width || solidDepth.height != main.height) solidDepth.resize(main.width, main.height, Minecraft.ON_OSX);
        solidDepth.copyDepthFrom(main);
        main.bindWrite(false);
        depthCopied = true;
    }

    private static void draw(Minecraft game, RenderLevelStageEvent event) {
        int count = 0;
        float strongest = 0;
        Vec3 camera = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float time = (float) ((game.level.getGameTime() % 200_000 + partial) / 20.0);
        var main = game.getMainRenderTarget();
        boolean glowing = false, glowOn = drawGlow && glowShown();
        for (Look look : LOOKS.values()) {
            if (!glowOn || look.seen != frame || !(look.plasma > 0.01f || look.vapor > 0.01f) || look.shape == null || look.texture < 0
                    || plasmaShader == null || compositeShader == null || !depthCopied) continue;
            if (!glowing) {
                glowing = true;
                int[] size = glowSize(main.width, main.height);
                int width = size[0], height = size[1];
                if (glowTarget == null) {
                    glowTarget = new TextureTarget(width, height, false, Minecraft.ON_OSX);
                    glowTarget.setFilterMode(GL11.GL_LINEAR);
                } else if (glowTarget.width != width || glowTarget.height != height) {
                    glowTarget.resize(width, height, Minecraft.ON_OSX);
                    glowTarget.setFilterMode(GL11.GL_LINEAR);
                }
                glowTarget.setClearColor(0, 0, 0, 0);
                glowTarget.clear(Minecraft.ON_OSX);
                glowTarget.bindWrite(true);
            }
            plasma(look, new Matrix4d().translation(-camera.x, -camera.y, -camera.z).mul(look.body.toWorld()).translate(look.origin), time, game,
                    glowTarget.width, glowTarget.height);
            count++;
            strongest = Math.max(strongest, look.plasma);
        }
        if (glowing) {
            main.bindWrite(true);
            composite();
        }
        for (Look look : LOOKS.values()) {
            if (look.seen != frame) continue;
            Matrix4d toCamera = new Matrix4d().translation(-camera.x, -camera.y, -camera.z).mul(look.body.toWorld());
            hotFaces(look, toCamera, game.level);
            if (!look.sparks.isEmpty()) sparks(look, new Matrix4d(toCamera).translate(look.origin));
        }
        drawnLast = count;
        strongestLast = strongest;
    }

    private static void composite() {
        RenderSystem.setShader(() -> compositeShader);
        compositeShader.setSampler("PlasmaSampler", glowTarget.getColorTextureId());
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.addVertex(-1, -1, 0).setUv(0, 0);
        buffer.addVertex(1, -1, 0).setUv(1, 0);
        buffer.addVertex(1, 1, 0).setUv(1, 1);
        buffer.addVertex(-1, 1, 0).setUv(0, 1);
        var mesh = buffer.build();
        if (mesh == null) return;
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void plasma(Look look, Matrix4d toCamera, float time, Minecraft game, int width, int height) {
        var shape = look.shape;
        float standoff = (float) (0.15 + 0.16 * Math.sqrt(Math.max(look.size, 0.5)) * (0.5 + look.plasma));
        float trail = look.size * (1.4f + 3.6f * Math.min(1.6f, look.plasma)) + 2;
        Matrix4d toFlow = new Matrix4d(
                shape.u.x, shape.w.x, shape.flow.x, 0,
                shape.u.y, shape.w.y, shape.flow.y, 0,
                shape.u.z, shape.w.z, shape.flow.z, 0,
                0, 0, 0, 1);
        Matrix4d flowToCamera = new Matrix4d(toCamera).mul(new Matrix4d(toFlow).transpose());
        Matrix4d cameraToFlow = new Matrix4d(flowToCamera).invert();
        float t0 = look.frontMost - 4 * standoff - 0.5f, t1 = look.backMost + 3 * trail;
        float[] min = {look.outlineU0, look.outlineW0, t0}, max = {look.outlineU1, look.outlineW1, t1};

        RenderSystem.setShader(() -> plasmaShader);
        var inverse = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix()).invert();
        plasmaShader.safeGetUniform("InvViewProj").set(inverse);
        plasmaShader.safeGetUniform("TargetSize").set((float) width, (float) height);
        plasmaShader.safeGetUniform("WorldToFlow").set(new Matrix4f(cameraToFlow));
        plasmaShader.safeGetUniform("BoxMin").set(min[0], min[1], min[2]);
        plasmaShader.safeGetUniform("BoxMax").set(max[0], max[1], max[2]);
        plasmaShader.safeGetUniform("Outline").set(look.outlineU0, look.outlineW0, look.outlineU1, look.outlineW1);
        plasmaShader.safeGetUniform("Depths").set(0f, 1f);
        plasmaShader.safeGetUniform("Shape").set((float) shape.cell, Math.max(look.size, 0.6f), standoff, trail);
        float daylight = Mth.clamp((game.level.getSkyDarken(1) - 0.2f) / 0.8f, 0, 1);
        plasmaShader.safeGetUniform("Glow").set(Math.min(1.6f, look.plasma), look.vapor, daylight, time);
        float[] tint = tint(look.kind);
        plasmaShader.safeGetUniform("Tint").set(tint[0], tint[1], tint[2]);
        plasmaShader.safeGetUniform("Seed").set((look.body.id().hashCode() & 1023) * 0.173f);
        float[] fog = RenderSystem.getShaderFogColor();
        plasmaShader.safeGetUniform("FogColor").set(fog[0], fog[1], fog[2], fog[3]);
        plasmaShader.safeGetUniform("FogStart").set(RenderSystem.getShaderFogStart());
        plasmaShader.safeGetUniform("FogEnd").set(RenderSystem.getShaderFogEnd());
        plasmaShader.setSampler("DepthSampler", solidDepth.getDepthTextureId());
        plasmaShader.setSampler("Silhouette", look.texture);

        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        box(buffer, flowToCamera, min, max);
        var mesh = buffer.build();
        if (mesh == null) return;
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.enableCull();
        GL11.glCullFace(GL11.GL_FRONT);
        BufferUploader.drawWithShader(mesh);
        GL11.glCullFace(GL11.GL_BACK);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void box(BufferBuilder buffer, Matrix4d to, float[] min, float[] max) {
        int[][] faces = {
                {1, 0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 1}, {0, 0, 0, 0, 0, 1, 0, 1, 1, 0, 1, 0},
                {0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0}, {0, 0, 0, 1, 0, 0, 1, 0, 1, 0, 0, 1},
                {0, 0, 1, 1, 0, 1, 1, 1, 1, 0, 1, 1}, {0, 0, 0, 0, 1, 0, 1, 1, 0, 1, 0, 0}};
        Vector3d corner = new Vector3d();
        for (int[] face : faces) for (int v = 0; v < 4; v++) {
            corner.set(face[3 * v] == 0 ? min[0] : max[0], face[3 * v + 1] == 0 ? min[1] : max[1], face[3 * v + 2] == 0 ? min[2] : max[2]);
            to.transformPosition(corner);
            buffer.addVertex((float) corner.x, (float) corner.y, (float) corner.z);
        }
    }

    private static float[] tint(@Nullable Atmosphere.Kind kind) {
        if (kind == Atmosphere.MARS) return new float[] {1.0f, 0.55f, 0.45f};
        if (kind == Atmosphere.VENUS) return new float[] {1.0f, 0.78f, 0.38f};
        return new float[] {0.92f, 0.42f, 1.0f};
    }

    private static void hotFaces(Look look, Matrix4d toCamera, ClientLevel level) {
        Long2FloatOpenHashMap hot = ReentryHeat.hot(look.body.id());
        if (hot == null || hot.isEmpty()) return;
        BufferBuilder buffer = null;
        var pos = new BlockPos.MutableBlockPos();
        var next = new BlockPos.MutableBlockPos();
        Vector3d corner = new Vector3d();
        for (var entry : hot.long2FloatEntrySet()) {
            float kelvin = entry.getFloatValue();
            if (kelvin < 700) continue;
            pos.set(entry.getLongKey());
            if (level.getBlockState(pos).isAir()) continue;
            float[] colour = blackbody(kelvin);
            float flicker = 0.88f + 0.12f * Mth.sin((float) (frame * 0.21 + (entry.getLongKey() & 255) * 1.7));
            for (Direction side : Direction.values()) {
                next.setWithOffset(pos, side);
                var there = level.getBlockState(next);
                if (!there.isAir() && there.isSolidRender(level, next)) continue;
                if (buffer == null) buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                face(buffer, toCamera, pos, side, colour, colour[3] * flicker, corner);
            }
        }
        if (buffer == null) return;
        var mesh = buffer.build();
        if (mesh == null) return;
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL11.GL_LEQUAL);
        RenderSystem.disableCull();
        RenderSystem.polygonOffset(-1, -12);
        RenderSystem.enablePolygonOffset();
        BufferUploader.drawWithShader(mesh);
        RenderSystem.disablePolygonOffset();
        RenderSystem.polygonOffset(0, 0);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void face(BufferBuilder buffer, Matrix4d to, BlockPos pos, Direction side, float[] colour, float alpha, Vector3d corner) {
        int axis = side.getAxis().ordinal(), a = (axis + 1) % 3, b = (axis + 2) % 3;
        double[] base = {pos.getX(), pos.getY(), pos.getZ()};
        double plane = base[axis] + (side.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 1.002 : -0.002);
        int[][] order = {{0, 0}, {1, 0}, {1, 1}, {0, 1}};
        double[] q = new double[3];
        for (int[] at : order) {
            q[axis] = plane;
            q[a] = base[a] + at[0];
            q[b] = base[b] + at[1];
            corner.set(q[0], q[1], q[2]);
            to.transformPosition(corner);
            buffer.addVertex((float) corner.x, (float) corner.y, (float) corner.z).setColor(colour[0], colour[1], colour[2], alpha);
        }
    }

    static float[] blackbody(float kelvin) {
        float t = Mth.clamp((kelvin - 700) / 2000f, 0, 1);
        float r = 1, g = Mth.clamp(t * 1.6f - 0.1f, 0.05f, 1) * (0.55f + 0.45f * t), b = Mth.clamp(t * 1.8f - 0.9f, 0.02f, 1);
        float strength = Mth.clamp((kelvin - 700) / 900f, 0, 1) * 0.85f + 0.15f * Mth.clamp((kelvin - 1600) / 1000f, 0, 1);
        return new float[] {r, g, b, strength};
    }

    private static void sparks(Look look, Matrix4d toCamera) {
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        Vector3d head = new Vector3d(), tail = new Vector3d(), way = new Vector3d(), side = new Vector3d();
        int drawn = 0;
        for (Spark spark : look.sparks) {
            float share = spark.age / spark.life;
            head.set(spark.x, spark.y, spark.z);
            toCamera.transformPosition(head);
            way.set(spark.vx, spark.vy, spark.vz);
            toCamera.transformDirection(way);
            double speed = way.length();
            if (speed < 1.0E-6) continue;
            way.div(speed);
            double length = Math.min(2.5, 0.25 + speed * 0.025);
            tail.set(head).sub(way.x * length, way.y * length, way.z * length);
            way.cross(head, side);
            if (side.lengthSquared() < 1.0E-12) continue;
            side.normalize().mul(spark.size * (1 - 0.5 * share));
            float[] colour = blackbody(2600 - 1900 * share);
            float alpha = (1 - share) * (1 - share) * 0.95f;
            buffer.addVertex((float) (head.x + side.x), (float) (head.y + side.y), (float) (head.z + side.z)).setUv(1, 0).setColor(colour[0], colour[1], colour[2], alpha);
            buffer.addVertex((float) (head.x - side.x), (float) (head.y - side.y), (float) (head.z - side.z)).setUv(0, 0).setColor(colour[0], colour[1], colour[2], alpha);
            buffer.addVertex((float) (tail.x - side.x), (float) (tail.y - side.y), (float) (tail.z - side.z)).setUv(0, 1).setColor(colour[0], colour[1], colour[2], 0);
            buffer.addVertex((float) (tail.x + side.x), (float) (tail.y + side.y), (float) (tail.z + side.z)).setUv(1, 1).setColor(colour[0], colour[1], colour[2], 0);
            drawn++;
        }
        var mesh = buffer.build();
        if (mesh == null || drawn == 0) return;
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, SPARK);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        RenderSystem.depthMask(false);
        RenderSystem.enableDepthTest();
        RenderSystem.disableCull();
        BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    public static float plasma(UUID body) { Look look = LOOKS.get(body); return look == null ? 0 : look.plasma; }
    public static float vapor(UUID body) { Look look = LOOKS.get(body); return look == null ? 0 : look.vapor; }
    public static double heat(UUID body) { Look look = LOOKS.get(body); return look == null ? 0 : look.heat; }
    public static double mach(UUID body) { Look look = LOOKS.get(body); return look == null ? 0 : look.mach; }
    public static int sparks(UUID body) { Look look = LOOKS.get(body); return look == null ? 0 : look.sparks.size(); }

    private static float ease(float now, float target, float seconds, float up, float down) {
        float rate = target > now ? up : down;
        return now + (target - now) * Math.min(1, rate * seconds);
    }
    private static double smooth(double from, double to, double x) {
        double s = Math.clamp((x - from) / (to - from), 0, 1);
        return s * s * (3 - 2 * s);
    }

    private ReentryEffects() {}
}
