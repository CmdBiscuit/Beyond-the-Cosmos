package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPackOverlay;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.world.CosmosContent;
import com.beyondthecosmos.world.JupiterMoonGeography;
import com.beyondthecosmos.world.JupiterMoonLandforms;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/** Io's eruption plumes, over its own world. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class IoPlumes {
    private static ShaderInstance shader;
    public static void setShader(ShaderInstance loaded) { shader = loaded; }

    public record Plume(String name, double x, double z, double height, double reach, int kind, float seed, double caldera) {
        public float strength(double seconds) { return (float) (0.8 + 0.2 * Math.sin(seconds / (170 + 23 * (seed % 5)) + seed)); }
    }
    private static List<Plume> plumes;
    private static Boolean plumesRound;
    private static final double PLAINS = JupiterMoonLandforms.DATUM - 6;
    public static List<Plume> plumes() {
        boolean round = PlanetShape.round();
        if (plumes == null || plumesRound == null || plumesRound != round) {
            List<Plume> made = new ArrayList<>();
            double perDegree = JupiterMoonLandforms.blocksPerDegree(JupiterMoonLandforms.IO);
            for (int k : JupiterMoonLandforms.IO_PLUMES) {
                double[] v = JupiterMoonLandforms.volcano(k);
                Vec3 vent = JupiterMoonGeography.groundOf(JupiterMoonLandforms.IO, v[0], v[1]);
                double reach = v[4] * perDegree;
                boolean gas = v[3] == 1;
                double height = gas ? Math.min(900, reach / 3) : reach * 0.75;
                made.add(new Plume(JupiterMoonLandforms.IO_NAMES[k], vent.x, vent.z, height, reach, gas ? 0 : 1, (float) (k * 7.31 % 97), v[2] * perDegree));
            }
            plumes = List.copyOf(made);
            plumesRound = round;
        }
        return plumes;
    }
    static double ventHeight(Plume plume) {
        var column = JupiterMoonGeography.at(JupiterMoonLandforms.IO, plume.x, plume.z);
        return Double.isNaN(column.lava()) ? column.height() : column.lava();
    }

    private static int drawn;
    public static int drawn() { return drawn; }
    public static volatile boolean shown = true;

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        boolean pack = ShaderPacks.inUse();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            if (!pack) draw(event);
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && pack) {
            ShaderPackOverlay.draw(event, () -> draw(event));
        }
    }

    private static void draw(RenderLevelStageEvent event) {
        var game = Minecraft.getInstance();
        drawn = 0;
        if (shader == null || !shown || game.level == null || !game.level.dimension().equals(CelestialBodies.IO_DIMENSION)) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double seconds = (game.level.getGameTime() + (double) partial) / 20.0;
        Vec3 eye = event.getCamera().getPosition();
        var scene = SpaceScene.from(game.level, event.getCamera(), partial);
        Vec3 sun = scene.directionToLocal(scene.sunDirection());
        float light = IcyMoonDimensionEffects.sunlit(game.level, partial);
        float night = Math.max(0.03f, IcyMoonDimensionEffects.daylight(game.level, partial) - light) * 1.4f;
        double shell = game.gameRenderer.getDepthFar() * 0.6;
        var inverse = new Matrix4f(RenderSystem.getProjectionMatrix()).mul(RenderSystem.getModelViewMatrix()).invert();
        double radius = PlanetShape.round() ? CelestialBodies.IO.halfSize() * CelestialBodies.IO.surfaceScale() : 0;
        double edge = game.options.getEffectiveRenderDistance() * 16.0;
        var under = JupiterMoonGeography.at(JupiterMoonLandforms.IO, eye.x, eye.z);
        double ground = Math.min(PLAINS, Double.isNaN(under.lava()) ? under.height() : under.lava());
        boolean set = false;
        for (Plume plume : plumes()) {
            double ventY = ventHeight(plume);
            Vec3 base = new Vec3(plume.x - eye.x, ventY - eye.y, plume.z - eye.z);
            double reach = plume.reach * 1.12, away = Math.hypot(base.x, base.z);
            if (away - reach > 14_000) continue;
            double lowest = base.y - 4 - FarGround.drop(CelestialBodies.IO, away + reach), highest = base.y + plume.height * 1.15;
            double farthest = Math.hypot(away + reach, Math.max(Math.abs(lowest), Math.abs(highest)));
            double scale = Math.min(1, shell / farthest);
            if (!set) {
                set = true;
                RenderSystem.enableBlend();
                RenderSystem.defaultBlendFunc();
                RenderSystem.depthMask(false);
                RenderSystem.setShader(() -> shader);
                shader.safeGetUniform("Time").set((float) (seconds % 100_000));
                shader.safeGetUniform("SunDir").set((float) sun.x, (float) sun.y, (float) sun.z);
                shader.safeGetUniform("Light").set(light);
                shader.safeGetUniform("Night").set(night);
                shader.safeGetUniform("InvViewProj").set(inverse);
                shader.setSampler("DepthSampler", SceneDepth.copy(game));
                shader.safeGetUniform("TargetSize").set((float) game.getMainRenderTarget().width, (float) game.getMainRenderTarget().height);
                shader.safeGetUniform("Curve").set((float) (radius > 0 ? 0.5 / radius : 0), (float) edge, (float) FarGround.CATCH_UP);
            }
            double top = away < plume.caldera * 1.6 ? Math.min(ground, ventY) : ground;
            shader.safeGetUniform("Horizon").set((float) Math.min(top - eye.y, -1.0));
            Vec3 min = new Vec3(base.x - reach, lowest, base.z - reach).scale(scale), max = new Vec3(base.x + reach, highest, base.z + reach).scale(scale);
            Vec3 drawnBase = base.scale(scale);
            shader.safeGetUniform("BoxMin").set((float) min.x, (float) min.y, (float) min.z);
            shader.safeGetUniform("BoxMax").set((float) max.x, (float) max.y, (float) max.z);
            shader.safeGetUniform("Base").set((float) drawnBase.x, (float) drawnBase.y, (float) drawnBase.z);
            shader.safeGetUniform("Shape").set((float) plume.height, (float) plume.reach, plume.strength(seconds));
            shader.safeGetUniform("Kind").set((float) plume.kind);
            shader.safeGetUniform("Scale").set((float) scale);
            shader.safeGetUniform("Seed").set(plume.seed);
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
            drawn++;
        }
        if (set) {
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(true);
            RenderSystem.disableBlend();
        }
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

    public static Plume over(double x, double y, double z, double[] share) {
        for (Plume plume : plumes()) {
            double out = Math.hypot(x - plume.x, z - plume.z) / plume.reach;
            if (out < 1.02 && y < ventHeight(plume) + plume.height) { if (share != null) share[0] = out; return plume; }
        }
        return null;
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null || game.isPaused() || !game.level.dimension().equals(CelestialBodies.IO_DIMENSION)) return;
        Vec3 at = game.player.position();
        double[] share = new double[1];
        Plume plume = over(at.x, at.y, at.z, share);
        if (plume == null) return;
        var random = game.level.getRandom();
        var falling = new BlockParticleOption(ParticleTypes.FALLING_DUST,
                (plume.kind == 0 && share[0] > 0.8 ? CosmosContent.RED_SULPHUR : CosmosContent.SULPHUR_FROST).get().defaultBlockState());
        int count = share[0] > 0.85 ? 6 : 2;
        for (int i = 0; i < count; i++)
            game.level.addParticle(falling, at.x + (random.nextDouble() - 0.5) * 32, at.y + 8 + random.nextDouble() * 14, at.z + (random.nextDouble() - 0.5) * 32, 0, 0, 0);
    }

    private IoPlumes() {}
}
