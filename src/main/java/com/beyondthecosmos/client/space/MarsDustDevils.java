package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.compat.ShaderPackOverlay;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.OtherFlight;
import com.beyondthecosmos.world.MarsGeography;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class MarsDustDevils {
    private static final int CELL = 384;
    private static final long WINDOW = 1200;
    private static final double CHANCE = 0.16;
    private static final long RAMP = 100;
    public static final long MIN_LIFE = 400, MAX_LIFE = 3600;

    public record Devil(double x0, double z0, double vx, double vz, long start, long end, float radius, float height, int seed) {
        public double x(double time) { return x0 + vx * (time - start); }
        public double z(double time) { return z0 + vz * (time - start); }
        public float strength(double time) {
            if (time <= start || time >= end) return 0;
            double t = Math.clamp(Math.min(time - start, end - time) / RAMP, 0, 1);
            return (float) (t * t * (3 - 2 * t));
        }
    }

    private static ShaderInstance shader;
    public static void setShader(ShaderInstance loaded) { shader = loaded; }
    private static final List<Devil> FORCED = new ArrayList<>();

    public static void force(double x, double z, long now, long life, float radius, float height) {
        FORCED.add(new Devil(x, z, 0.03, 0.02, now, now + life, radius, height, (int) (x * 31 + z)));
    }
    public static void clearForced() { FORCED.clear(); }
    public static void raise(double x, double z, int life, float radius, float height) {
        var level = Minecraft.getInstance().level;
        if (life <= 0) { FORCED.clear(); return; }
        if (level != null) force(x, z, level.getGameTime(), life, radius, height);
    }

    public static List<Devil> around(double x, double z, double time, double range) {
        List<Devil> devils = new ArrayList<>();
        int cx = (int) Math.floorDiv((long) Math.floor(x), CELL), cz = (int) Math.floorDiv((long) Math.floor(z), CELL);
        long window = (long) Math.floor(time / WINDOW);
        int reach = CosmosConfig.get(CosmosConfig.DUST_DEVILS) ? (int) Math.ceil(range / CELL) + 1 : -1;
        for (int dx = -reach; dx <= reach; dx++) for (int dz = -reach; dz <= reach; dz++) for (long w = window - 3; w <= window; w++) {
            int gx = cx + dx, gz = cz + dz;
            if (hash(gx, gz, w, 1) > CHANCE) continue;
            long start = w * WINDOW + (long) (hash(gx, gz, w, 2) * WINDOW);
            long end = start + MIN_LIFE + (long) (Math.pow(hash(gx, gz, w, 3), 1.6) * (MAX_LIFE - MIN_LIFE));
            if (time <= start || time >= end) continue;
            double angle = hash(gx, gz, w, 4) * Math.PI * 2, speed = 0.03 + hash(gx, gz, w, 5) * 0.06;
            var devil = new Devil(gx * (double) CELL + hash(gx, gz, w, 6) * CELL, gz * (double) CELL + hash(gx, gz, w, 7) * CELL,
                    Math.cos(angle) * speed, Math.sin(angle) * speed, start, end,
                    (float) (1.6 + hash(gx, gz, w, 8) * 2.6), (float) (28 + hash(gx, gz, w, 9) * 62), (int) (hash(gx, gz, w, 10) * 1.0E6));
            double px = devil.x(time) - x, pz = devil.z(time) - z;
            if (px * px + pz * pz > range * range) continue;
            if (MarsGeography.at(devil.x(time), devil.z(time)).region() == MarsGeography.Region.POLAR) continue;
            devils.add(devil);
        }
        for (var devil : FORCED) if (devil.strength(time) > 0) devils.add(devil);
        return devils;
    }

    private static float weather(ClientLevel level, float partial) {
        float day = Math.clamp((MarsDimensionEffects.daylight(level, partial) - 0.3f) / 0.4f, 0, 1);
        return day * Math.clamp(1 - MarsDimensionEffects.storm(level, partial) * 2, 0, 1);
    }

    private static Vec3 lastEye = Vec3.ZERO;
    private static List<Devil> cached;
    private static long cachedTick = Long.MIN_VALUE;
    private static int cachedForced;
    public static Vec3 lastEye() { return lastEye; }
    private static int visible;
    public static int visible() { return visible; }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        boolean pack = ShaderPacks.inUse();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            if (pack) ShaderPackOverlay.rememberFog();
            else draw(event);
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && pack) {
            ShaderPackOverlay.draw(event, () -> draw(event));
        }
    }

    private static void draw(RenderLevelStageEvent event) {
        var game = Minecraft.getInstance();
        visible = 0;
        if (shader == null || game.level == null || !game.level.dimension().equals(CelestialBodies.MARS_DIMENSION)) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float weather = weather(game.level, partial);
        if (weather <= 0.01f && FORCED.isEmpty()) return;
        double time = game.level.getGameTime() + (double) partial;
        Vec3 eye = event.getCamera().getPosition();
        float fogEnd = RenderSystem.getShaderFogEnd();
        float[] dust = MarsDimensionEffects.dust(game.level, partial);
        var scene = SpaceScene.from(game.level, event.getCamera(), partial);
        Vec3 sun = scene.directionToLocal(scene.sunDirection());
        float light = MarsDimensionEffects.daylight(game.level, partial);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(() -> shader);
        shader.safeGetUniform("Time").set((float) (time / 20.0 % 10_000));
        shader.safeGetUniform("DustColor").set(Math.min(1, 0.84f * light + 0.1f), Math.min(1, 0.6f * light + 0.07f), Math.min(1, 0.4f * light + 0.05f));
        shader.safeGetUniform("SunDir").set((float) sun.x, (float) sun.y, (float) sun.z);
        shader.safeGetUniform("Light").set(light);
        var inverse = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix()).invert();
        shader.safeGetUniform("InvViewProj").set(inverse);
        var eyeAt = new Matrix4f(inverse).transform(new Vector4f(0, 0, 1, 0));
        lastEye = Math.abs(eyeAt.w) > 1.0E-9 ? new Vec3(eyeAt.x / eyeAt.w, eyeAt.y / eyeAt.w, eyeAt.z / eyeAt.w) : Vec3.ZERO;
        long tick = game.level.getGameTime();
        if (tick != cachedTick || cached == null || FORCED.size() != cachedForced) {
            cached = around(eye.x, eye.z, time, Math.max(48, fogEnd + 40));
            cachedTick = tick; cachedForced = FORCED.size();
        }
        boolean copied = false;
        for (var devil : cached) {
            float strength = devil.strength(time) * (FORCED.contains(devil) ? 1 : weather);
            if (strength < 0.01f) continue;
            if (!copied) {
                copied = true;
                shader.setSampler("DepthSampler", SceneDepth.copy(game));
                shader.safeGetUniform("TargetSize").set((float) game.getMainRenderTarget().width, (float) game.getMainRenderTarget().height);
            }
            double x = devil.x(time), z = devil.z(time);
            double ground = groundAt(game.level, x, z);
            float r = devil.radius(), h = devil.height();
            float[] lean = lean(devil);
            double side = r * 6.5, topX = lean[0] * h, topZ = lean[1] * h;
            var min = new Vec3(x + Math.min(0, topX) - side - eye.x, ground - 0.06 * h - 1 - eye.y, z + Math.min(0, topZ) - side - eye.z);
            var max = new Vec3(x + Math.max(0, topX) + side - eye.x, ground + h + 1 - eye.y, z + Math.max(0, topZ) + side - eye.z);
            shader.safeGetUniform("BoxMin").set((float) min.x, (float) min.y, (float) min.z);
            shader.safeGetUniform("BoxMax").set((float) max.x, (float) max.y, (float) max.z);
            shader.safeGetUniform("Base").set((float) (x - eye.x), (float) (ground - eye.y), (float) (z - eye.z));
            shader.safeGetUniform("Shape").set(r, h, strength);
            shader.safeGetUniform("Lean").set(lean[0], lean[1]);
            shader.safeGetUniform("Seed").set(seed(devil));
            var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
            box(buffer, min, max);
            var mesh = buffer.build();
            if (mesh != null) {
                RenderSystem.enableCull();
                GL11.glCullFace(GL11.GL_FRONT);
                RenderSystem.disableDepthTest();
                BufferUploader.drawWithShader(mesh);
                GL11.glCullFace(GL11.GL_BACK);
            }
            visible++;
        }
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }

    static float[] lean(Devil devil) {
        double speed = Math.hypot(devil.vx(), devil.vz());
        if (speed < 1.0E-6) return new float[] {0, 0};
        double slope = Math.min(0.12, speed * 1.5) / speed;
        return new float[] {(float) (devil.vx() * slope), (float) (devil.vz() * slope)};
    }
    static float seed(Devil devil) { return Math.floorMod(devil.seed(), 997) * 0.37f; }
    static Vec3 axis(Devil devil, double time, double up) {
        double seconds = time / 20.0 % 10_000, hc = Math.clamp(up / devil.height(), 0, 1), sway = devil.radius() * (0.3 + 1.4 * hc * hc);
        float[] lean = lean(devil);
        float seed = seed(devil);
        return new Vec3(devil.x(time) + lean[0] * Math.max(0, up) + sway * Math.sin(hc * 3.1 - seconds * 0.8 + seed), 0,
                devil.z(time) + lean[1] * Math.max(0, up) + sway * Math.cos(hc * 2.3 - seconds * 0.6 + seed * 1.3));
    }
    static double radius(Devil devil, double share) {
        double hc = Math.clamp(share, 0, 1);
        return devil.radius() * (0.7 + hc + hc * hc * Math.sqrt(hc));
    }

    private static double groundAt(ClientLevel level, double x, double z) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        if (level.getChunkSource().hasChunk(bx >> 4, bz >> 4))
            return level.getHeight(Heightmap.Types.MOTION_BLOCKING, bx, bz);
        return MarsGeography.at(x, z).height() + 1;
    }

    private static void box(BufferBuilder b, Vec3 n, Vec3 p) {
        float x0 = (float) n.x, y0 = (float) n.y, z0 = (float) n.z, x1 = (float) p.x, y1 = (float) p.y, z1 = (float) p.z;
        quad(b, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1);
        quad(b, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0);
        quad(b, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1);
        quad(b, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0);
        quad(b, x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0);
        quad(b, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1);
    }
    private static void quad(BufferBuilder b, float... v) {
        for (int i = 0; i < 12; i += 3) b.addVertex(v[i], v[i + 1], v[i + 2]).setColor(1f, 1f, 1f, 1f);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null || !game.level.dimension().equals(CelestialBodies.MARS_DIMENSION)) {
            FORCED.clear();
            nearness = 0;
            return;
        }
        if (game.isPaused()) return;
        long now = game.level.getGameTime();
        FORCED.removeIf(devil -> now >= devil.end());
        var player = game.player;
        if (!player.isAlive()) { nearness = 0; return; }
        float weather = weather(game.level, 0);
        var random = game.level.random;
        Vec3 eye = game.gameRenderer.getMainCamera().getPosition();
        float near = 0;
        for (var devil : around(player.getX(), player.getZ(), now, 64)) {
            float strength = devil.strength(now) * (FORCED.contains(devil) ? 1 : weather);
            if (strength < 0.05f) continue;
            double x = devil.x(now), z = devil.z(now), ground = groundAt(game.level, x, z);
            double dx = eye.x - x, dz = eye.z - z, d = Math.sqrt(dx * dx + dz * dz);
            double reach = devil.radius() * 2.8;
            float here = (float) (Math.clamp(1 - (d - reach) / (reach * 1.5), 0, 1)
                    * (eye.y < ground + devil.height() ? 1 : 0) * strength);
            near = Math.max(near, here);
            if (now % 14 == 0) game.level.playLocalSound(x, ground + 2, z, SoundEvents.WEATHER_RAIN, SoundSource.WEATHER,
                    (float) (0.9 * strength + 0.6 * here), 0.55f + (devil.seed() % 10) * 0.01f, false);
            if (d < reach * 6 && game.options.particles().get().getId() < 2) {
                for (int i = 0; i < Math.round(6 * strength); i++) {
                    double share = Math.pow(random.nextDouble(), 1.4) * 0.75, up = share * devil.height();
                    double radius = radius(devil, share) * 0.62 * (0.75 + random.nextDouble() * 0.5);
                    double angle = random.nextDouble() * Math.PI * 2;
                    Vec3 axis = axis(devil, now, up);
                    MarsDustStormEffects.addWhirled(axis.x + Math.cos(angle) * radius, ground + up, axis.z + Math.sin(angle) * radius,
                            axis.x, axis.z, (0.45 + random.nextDouble() * 0.35) / Math.max(1.5, radius), 0.04 + random.nextDouble() * 0.08,
                            strength * 0.55f, random);
                }
            }
            double pd = Math.hypot(player.getX() - x, player.getZ() - z);
            if (pd < reach && player.getY() < ground + devil.height() && !player.isPassenger() && !OtherFlight.flies(player)) {
                double push = 0.09 * strength * (1 - pd / reach);
                double px = player.getX() - x, pz = player.getZ() - z, inv = 1 / Math.max(pd, 0.3);
                player.setDeltaMovement(player.getDeltaMovement().add(-pz * inv * push + px * inv * push * 0.3,
                        player.onGround() && random.nextFloat() < 0.08f ? 0.12 * strength : 0, px * inv * push + pz * inv * push * 0.3));
            }
        }
        nearness = near;
    }

    private static float nearness;
    public static float nearness() { return nearness; }

    public static float buffet(float nearness) {
        float setting = CosmosClientConfig.get(CosmosClientConfig.CAMERA_SHAKE).floatValue();
        return setting <= 0 ? 0 : nearness * nearness * 1.6f * setting;
    }
    @SubscribeEvent
    public static void shake(ViewportEvent.ComputeCameraAngles event) {
        float amount = buffet(nearness);
        if (nearness < 0.02f || amount <= 0) return;
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null || game.isPaused() || !game.player.isAlive()
                || !game.level.dimension().equals(CelestialBodies.MARS_DIMENSION)) return;
        double t = (game.level.getGameTime() + event.getPartialTick()) * 1.7;
        event.setYaw(event.getYaw() + (float) (Math.sin(t * 1.9) * Math.sin(t * 0.7)) * amount);
        event.setPitch(event.getPitch() + (float) (Math.sin(t * 2.3 + 1) * Math.cos(t * 0.9)) * amount * 0.8f);
        event.setRoll(event.getRoll() + (float) Math.sin(t * 1.3 + 2) * amount * 0.9f);
    }

    private static double hash(int x, int z, long w, int salt) {
        long h = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ w * 0x165667B19E3779F9L ^ salt * 0x27D4EB2F165667C5L;
        h ^= h >>> 31; h *= 0x7FB5D329728EA185L; h ^= h >>> 27; h *= 0x81DADEF4BC2DD44DL; h ^= h >>> 33;
        return (h >>> 11) / (double) (1L << 53);
    }
    private MarsDustDevils() {}
}
