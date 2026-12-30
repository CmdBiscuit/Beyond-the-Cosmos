package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPackOverlay;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** What a Mars dust storm looks and sounds like around the player. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class MarsDustStormEffects {
    private static final int MOST_SPECKS = 560;
    private static final float TRAIL = 0.5f;

    private static final class Speck {
        double x, y, z, vx, vy, vz;
        float size, shade;
        int age, life;
        boolean whirled;
        double axisX, axisZ, spin;
        float strength = 1;
    }
    private static final List<Speck> SPECKS = new ArrayList<>();

    public static void addWhirled(double x, double y, double z, double axisX, double axisZ, double spin, double rise, float strength, RandomSource random) {
        var speck = new Speck();
        speck.x = x; speck.y = y; speck.z = z;
        speck.whirled = true; speck.axisX = axisX; speck.axisZ = axisZ; speck.spin = spin; speck.vy = rise;
        speck.strength = strength;
        speck.size = 0.012f + random.nextFloat() * 0.01f;
        speck.shade = 0.5f + random.nextFloat() * 0.35f;
        speck.life = 20 + random.nextInt(25);
        SPECKS.add(speck);
    }

    public static Vec3 wind(double time) {
        double angle = 0.9 + Math.sin(time / 2400.0) * 0.8;
        return new Vec3(Math.cos(angle), 0, Math.sin(angle));
    }
    public static int specks() { return SPECKS.size(); }
    private static double gust(double time) {
        return 0.75 + 0.25 * Math.sin(time / 37.0) * Math.sin(time / 11.0);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (game.isPaused()) return;
        if (game.level == null || game.player == null || !game.level.dimension().equals(CelestialBodies.MARS_DIMENSION)) { SPECKS.clear(); return; }
        float storm = MarsDimensionEffects.storm(game.level, 0);
        long time = game.level.getGameTime();
        Vec3 eye = game.gameRenderer.getMainCamera().getPosition(), wind = wind(time);
        double gust = gust(time);
        var random = game.level.random;
        for (var it = SPECKS.iterator(); it.hasNext(); ) {
            var speck = it.next();
            if (speck.whirled) {
                double rx = speck.x - speck.axisX, rz = speck.z - speck.axisZ, c = Math.cos(speck.spin), s = Math.sin(speck.spin);
                double nx = rx * c - rz * s, nz = rx * s + rz * c;
                speck.vx = nx - rx; speck.vz = nz - rz;
                speck.x = speck.axisX + nx; speck.z = speck.axisZ + nz; speck.y += speck.vy;
            } else { speck.x += speck.vx * gust; speck.y += speck.vy; speck.z += speck.vz * gust; }
            double dx = speck.x - eye.x, dz = speck.z - eye.z;
            if (++speck.age >= speck.life || dx * dx + dz * dz > 40 * 40) it.remove();
        }
        int wanted = Math.round(storm * MOST_SPECKS * (game.options.particles().get().getId() == 0 ? 1 : 0.5f));
        long blown = SPECKS.stream().filter(speck -> !speck.whirled).count();
        for (int i = 0; i < 60 && blown < wanted; i++, blown++) SPECKS.add(spawn(random, eye, wind));
        if (storm > 0.02f && time % 12 == 0)
            game.level.playLocalSound(eye.x, eye.y, eye.z, SoundEvents.WEATHER_RAIN, SoundSource.WEATHER,
                    0.12f + 0.3f * storm * (float) gust, 0.45f + random.nextFloat() * 0.1f, false);
    }

    private static Speck spawn(RandomSource random, Vec3 eye, Vec3 wind) {
        var speck = new Speck();
        speck.x = eye.x + (random.nextDouble() - 0.5) * 36 - wind.x * 10;
        speck.z = eye.z + (random.nextDouble() - 0.5) * 36 - wind.z * 10;
        speck.y = eye.y + (random.nextDouble() - 0.4) * 12;
        double speed = 0.9 + random.nextDouble() * 0.9;
        speck.vx = wind.x * speed + (random.nextDouble() - 0.5) * 0.15;
        speck.vz = wind.z * speed + (random.nextDouble() - 0.5) * 0.15;
        speck.vy = (random.nextDouble() - 0.5) * 0.08;
        speck.size = 0.025f + random.nextFloat() * 0.035f;
        speck.shade = random.nextFloat() < 0.7f ? 1.3f + random.nextFloat() * 0.4f : 0.5f + random.nextFloat() * 0.25f;
        speck.life = 25 + random.nextInt(30);
        return speck;
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (SPECKS.isEmpty()) return;
        boolean pack = ShaderPacks.inUse();
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER && !pack) draw(event);
        else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && pack)
            ShaderPackOverlay.draw(event, () -> draw(event));
    }

    private static void draw(RenderLevelStageEvent event) {
        var game = Minecraft.getInstance();
        if (game.level == null) return;
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        float storm = MarsDimensionEffects.storm(game.level, partial);
        float[] dust = MarsDimensionEffects.dust(game.level, partial);
        Vec3 eye = event.getCamera().getPosition();
        double gust = gust(game.level.getGameTime() + (double) partial);
        float fogEnd = Math.max(8, RenderSystem.getShaderFogEnd());

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (var speck : SPECKS) {
            double blow = speck.whirled ? 1 : gust;
            double vx = speck.vx * blow, vy = speck.vy, vz = speck.vz * blow;
            double x = speck.x + vx * partial - eye.x, y = speck.y + vy * partial - eye.y, z = speck.z + vz * partial - eye.z;
            double distance = Math.sqrt(x * x + y * y + z * z);
            if (distance < 1.5) continue;
            float alpha = (float) (Math.min(1, Math.min(speck.age + partial, speck.life - speck.age - partial) / 5.0)
                    * Math.clamp((distance - 1.5) / 2.5, 0, 1)
                    * (1 - Math.clamp((distance - fogEnd * 0.3) / (fogEnd * 0.6), 0, 1))) * (speck.whirled ? speck.strength : storm) * 0.65f;
            if (alpha < 0.01f) continue;
            Vec3 tail = new Vec3(x - vx * TRAIL, y - vy * TRAIL, z - vz * TRAIL);
            Vec3 along = new Vec3(vx, vy, vz), side = along.cross(new Vec3(x, y, z));
            if (side.lengthSqr() < 1.0E-9) continue;
            side = side.normalize().scale(speck.size);
            float r = Math.min(1, dust[0] * speck.shade * 1.1f), g = Math.min(1, dust[1] * speck.shade * 1.05f), b = Math.min(1, dust[2] * speck.shade);
            buffer.addVertex((float) (x - side.x), (float) (y - side.y), (float) (z - side.z)).setColor(r, g, b, alpha);
            buffer.addVertex((float) (x + side.x), (float) (y + side.y), (float) (z + side.z)).setColor(r, g, b, alpha);
            buffer.addVertex((float) (tail.x + side.x), (float) (tail.y + side.y), (float) (tail.z + side.z)).setColor(r, g, b, 0);
            buffer.addVertex((float) (tail.x - side.x), (float) (tail.y - side.y), (float) (tail.z - side.z)).setColor(r, g, b, 0);
        }
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
    }
    private MarsDustStormEffects() {}
}
