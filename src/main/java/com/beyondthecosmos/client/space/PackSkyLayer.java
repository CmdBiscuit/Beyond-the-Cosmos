package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.GiantWorld;
import com.beyondthecosmos.space.JupiterWorld;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.Locale;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.joml.Matrix4f;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class PackSkyLayer {
    public static final ResourceLocation SKY = CelestialBodies.id("shader_pack/sky"), DATA = CelestialBodies.id("shader_pack/data");
    private static TextureTarget layer;
    private static DynamicTexture data, empty;
    private static boolean registered, edition, layered;
    private static long frame, lastRead = Long.MIN_VALUE / 2;
    private static int reads, drawn;
    private static SpaceSunlight.Shine shine = SpaceSunlight.Shine.NONE;

    public static boolean edition() { return edition; }
    public static boolean layered() { return layered; }
    public static int layersDrawn() { return drawn; }
    public static int packReads() { return reads; }
    public static SpaceSunlight.Shine shine() { return shine; }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void beforeFrame(RenderFrameEvent.Pre event) {
        frame++;
        layered = false;
        if (!ShaderPacks.available()) return;
        if (!registered) register();
        edition = ShaderPacks.inUse() && (ShaderPacks.packName().toLowerCase(Locale.ROOT).contains("beyond the cosmos") || frame - lastRead <= 3);
    }

    private static void register() {
        registered = true;
        var textures = Minecraft.getInstance().getTextureManager();
        empty = new DynamicTexture(new NativeImage(1, 1, true));
        data = new DynamicTexture(new NativeImage(4, 3, true));
        data.setFilter(false, false);
        textures.register(SKY, new Shared());
        textures.register(DATA, data);
    }

    static void bindLayer() {
        if (layer != null) layer.bindWrite(true);
    }

    public static void beforeLevel(Camera camera, Matrix4f view, Matrix4f projection, DeltaTracker delta) {
        var game = Minecraft.getInstance();
        ClientLevel level = game.level;
        layered = edition && level != null;
        if (!layered) return;
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        updateData(level, camera, partialTick);
        var main = game.getMainRenderTarget();
        if (layer == null) layer = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
        else if (layer.width != main.width || layer.height != main.height) layer.resize(main.width, main.height, Minecraft.ON_OSX);
        layer.setClearColor(0, 0, 0, 0);
        layer.clear(Minecraft.ON_OSX);
        layer.bindWrite(true);
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting oldSorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        FogRenderer.setupNoFog();
        SkyBlend.layer = true;
        try {
            if (PackSky.skyShows(camera)) PackSky.drawSky(level, camera, view, projection, partialTick, true);
            drawn++;
        } finally {
            SkyBlend.layer = false;
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            main.bindWrite(true);
        }
    }

    private static void updateData(ClientLevel level, Camera camera, float partialTick) {
        Vec3 eye = camera.getPosition();
        var world = level.dimension();
        boolean earth = world.equals(Level.OVERWORLD), mars = world.equals(CelestialBodies.MARS_DIMENSION), venus = world.equals(CelestialBodies.VENUS_DIMENSION);
        boolean jupiter = GiantWorld.is(world);
        float cover = earth ? AuroraRenderer.packCloudCover(level, eye.x, eye.z, partialTick) : 1;
        float storm = mars ? MarsDimensionEffects.storm(level, partialTick) : venus ? VenusDimensionEffects.inDeck(eye.y)
                : jupiter ? (float) JupiterWorld.inCloud(eye.y) : 0;
        float moonLight = world.equals(CelestialBodies.MOON_DIMENSION) ? MoonDimensionEffects.daylight(level, partialTick)
                : CelestialBodies.airlessMoonOf(world) != null ? IcyMoonDimensionEffects.daylight(level, partialTick) : 1;
        float[] dust = mars ? MarsDimensionEffects.dust(level, partialTick) : venus ? VenusDimensionEffects.skyColour(level, partialTick, eye.y)
                : jupiter ? JupiterDimensionEffects.skyColour(level, partialTick, eye.y) : new float[3];
        float marsDay = mars ? MarsDimensionEffects.daylight(level, partialTick) : venus ? VenusDimensionEffects.daylight(level, partialTick)
                : jupiter ? JupiterDimensionEffects.daylight(level, partialTick) : 1;
        float dusk = mars ? MarsDimensionEffects.twilight(level, partialTick) : venus ? VenusDimensionEffects.twilight(level, partialTick)
                : jupiter ? JupiterDimensionEffects.twilight(level, partialTick) : 0;
        float earthAurora = earth ? AuroraRenderer.earthAurora(level, eye.x, eye.z, partialTick) : 0;
        float marsAurora = mars ? AuroraRenderer.marsAurora(level, partialTick) : venus ? VenusDimensionEffects.clearSky(eye.y)
                : jupiter ? JupiterDimensionEffects.sunshine(eye.y) : 0;
        shine = world.equals(CelestialBodies.SPACE)
                ? SpaceSunlight.planetshine(PackSky.withSun(SpaceScene.from(level, camera, partialTick), PackSky.packSun(level, partialTick)))
                : SpaceSunlight.Shine.NONE;
        NativeImage pixels = data.getPixels();
        if (pixels == null) return;
        for (int row = 0; row < 2; row++) {
            pixels.setPixelRGBA(0, row, rgba(cover, storm, moonLight, 1));
            pixels.setPixelRGBA(1, row, rgba(dust[0], dust[1], dust[2], marsDay));
            pixels.setPixelRGBA(2, row, rgba(dusk, earthAurora, marsAurora, 1));
            pixels.setPixelRGBA(3, row, rgba(0.2f, 0.4f, 0.6f, 1));
        }
        Vec3 way = shine.way();
        pixels.setPixelRGBA(0, 2, rgba((float) (0.5 + 0.5 * way.x), (float) (0.5 + 0.5 * way.y), (float) (0.5 + 0.5 * way.z), 1));
        pixels.setPixelRGBA(1, 2, rgba(shine.colour().x, shine.colour().y, shine.colour().z, (float) Math.sqrt(Math.clamp(shine.level(), 0, 1))));
        pixels.setPixelRGBA(2, 2, rgba(0, 0, 0, 1));
        pixels.setPixelRGBA(3, 2, rgba(0.6f, 0.4f, 0.2f, 1));
        data.upload();
    }
    private static int rgba(float red, float green, float blue, float alpha) {
        return channel(alpha) << 24 | channel(blue) << 16 | channel(green) << 8 | channel(red);
    }
    private static int channel(float value) { return Math.round(Math.clamp(value, 0, 1) * 255); }

    private static final class Shared extends AbstractTexture {
        @Override public int getId() {
            reads++;
            lastRead = frame;
            return layer != null ? layer.getColorTextureId() : empty.getId();
        }
        @Override public void load(ResourceManager manager) {}
        @Override public void releaseId() {}
    }

    private PackSkyLayer() {}
}
