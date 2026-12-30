package com.beyondthecosmos.client.space;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CubeFace;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;

/** A cube gas giant's faces with their painted clouds drifting on its winds. */
final class GiantCube {
    private static ShaderInstance shader;
    static void setShader(ShaderInstance loaded) { shader = loaded; }
    private static int overlay, light;
    private static final ResourceLocation RING_STRIP = CelestialBodies.id("textures/environment/saturn_ring.png");

    static boolean ready() { return shader != null; }

    static void begin(CelestialBody body, SpaceScene scene) {
        overlay = RenderSystem.getShaderTexture(1);
        light = RenderSystem.getShaderTexture(2);
        var textures = Minecraft.getInstance().getTextureManager();
        for (var face : CubeFace.values()) {
            var texture = body.textureForFace(face);
            RenderSystem.setShaderTexture(face.ordinal(), texture);
            textures.getTexture(texture).setFilter(false, false);
        }
        shader.safeGetUniform("Flow").set(GiantFlow.cycles(), GiantFlow.pace(body, scene));
        boolean saturn = body == CelestialBodies.SATURN;
        shader.safeGetUniform("Planet").set(saturn ? 1f : 0f);
        var toSun = body.toBodyDirection(scene.sunFrom(body), scene.gameTime());
        shader.safeGetUniform("SunOwn").set((float) toSun.x, (float) toSun.y, (float) toSun.z);
        boolean ringed = saturn && body != scene.surfaceBody();
        shader.safeGetUniform("Rings").set((float) SaturnRings.CUBE_FROM, (float) SaturnRings.CUBE_SPAN, ringed ? 1f : 0f);
        if (ringed) {
            RenderSystem.setShaderTexture(6, RING_STRIP);
            textures.getTexture(RING_STRIP).setFilter(false, false);
        }
        shader.safeGetUniform("Lightning").set(saturn || JupiterLightning.quiet() || body == scene.surfaceBody() ? 0f : JupiterLightning.flashes());
        RenderSystem.setShader(() -> shader);
    }

    static void face(CubeFace face) {
        var frame = face.frame();
        shader.safeGetUniform("FaceEast").set((float) frame.east().x, (float) frame.east().y, (float) frame.east().z);
        shader.safeGetUniform("FaceUp").set((float) frame.up().x, (float) frame.up().y, (float) frame.up().z);
        shader.safeGetUniform("FaceNorth").set((float) frame.north().x, (float) frame.north().y, (float) frame.north().z);
    }

    static void end() {
        RenderSystem.setShaderTexture(1, overlay);
        RenderSystem.setShaderTexture(2, light);
    }

    private GiantCube() {}
}
