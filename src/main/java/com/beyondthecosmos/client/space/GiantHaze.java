package com.beyondthecosmos.client.space;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.GiantWorld;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/** Sinking into a gas giant from space: its haze closes over the view. */
public final class GiantHaze {
    private static final float[] JUPITER = {0.80f, 0.69f, 0.54f}, SATURN = {0.84f, 0.74f, 0.50f};
    private static final double DARK = 1500;
    static float covered;
    public static float covered() { return covered; }

    static void draw(SpaceScene scene, Matrix4f view) {
        covered = 0;
        for (var giant : GiantWorld.GIANTS) draw(giant, scene, view);
    }
    private static void draw(CelestialBody body, SpaceScene scene, Matrix4f view) {
        float[] cloud = body == CelestialBodies.SATURN ? SATURN : JUPITER;
        float RED = cloud[0], GREEN = cloud[1], BLUE = cloud[2];
        double time = scene.gameTime();
        double above = body.distanceToSurface(scene.observerPosition(), time), edge = body.launchClearance();
        if (above >= edge) return;
        double share = Math.clamp(1 - above / edge, 0, 1);
        float cover = (float) (share * share * (3 - 2 * share));
        Vec3 up = body.upAt(scene.observerPosition(), time);
        double sun = up.dot(scene.sunFrom(body));
        double day = Math.clamp((sun + 0.06) / 0.32, 0, 1);
        day = day * day * (3 - 2 * day);
        double deep = Math.clamp(1 + above / DARK, 0, 1);
        float light = (float) (day * deep * deep);
        float warm = (float) Math.exp(-(sun - 0.02) * (sun - 0.02) / 0.012) * 0.35f;
        covered = cover;
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        SkyBlend.over();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float r = Math.min(1, RED * light * (1 + 0.4f * warm)), g = GREEN * light * (1 - 0.15f * warm), b = BLUE * light * (1 - 0.45f * warm);
        RoundPlanets.cover(new Vec3(0, 0, 1), 1, point -> buffer.addVertex(view, (float) point.x, (float) point.y, (float) point.z).setColor(r, g, b, cover));
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
    }

    private GiantHaze() {}
}
