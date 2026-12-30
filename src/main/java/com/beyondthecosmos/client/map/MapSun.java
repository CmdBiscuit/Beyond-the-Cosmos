package com.beyondthecosmos.client.map;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CubeFace;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** The Sun on the map with the sky Sun's own moving plasma. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
final class MapSun {
    private static ShaderInstance shader;

    static boolean ready() { return shader != null; }

    @SubscribeEvent static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("map_sun"),
                DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> shader = loaded);
    }

    static boolean draw(Matrix4f view, double x, double y, double z, double half, double gameTime) {
        if (shader == null) return false;
        var centre = new Vector4f((float) x, (float) y, (float) z, 1);
        view.transform(centre);
        shader.safeGetUniform("SolarTime").set((float) ((gameTime % 1_728_000) / 20.0));
        shader.safeGetUniform("SunCenter").set(centre.x, centre.y, centre.z);
        shader.safeGetUniform("SunHalfSize").set((float) half);
        shader.safeGetUniform("SunFrame").set(new Matrix3f(view).transpose());
        RenderSystem.setShader(() -> shader);
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (var face : CubeFace.values()) {
            var frame = face.frame();
            for (int corner = 0; corner < 4; corner++) {
                double u = corner < 2 ? -1 : 1, v = corner == 1 || corner == 2 ? 1 : -1;
                var out = frame.up().add(frame.east().scale(u)).add(frame.north().scale(v));
                buffer.addVertex(view, (float) (x + out.x * half), (float) (y + out.y * half), (float) (z + out.z * half))
                        .setUv((float) (u + 1) / 2, (float) (1 - v) / 2).setColor(1f, 1f, 1f, 1f);
            }
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        return true;
    }
    private MapSun() {}
}
