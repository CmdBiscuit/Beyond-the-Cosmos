package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.io.IOException;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix3f;
import org.joml.Vector3f;

/** Animated photosphere in cube-local coordinates, continuous across the six faces. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class SolarSurface {
    private static ShaderInstance shader;

    @SubscribeEvent
    public static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("sun_surface"),
                DefaultVertexFormat.POSITION_TEX_COLOR), loaded -> shader = loaded);
        event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("earth_clouds"),
                DefaultVertexFormat.POSITION_TEX_COLOR), EarthClouds::setShader);
        event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("atmosphere"),
                DefaultVertexFormat.POSITION_COLOR), CelestialGlow::setAtmosphereShader);
        event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("dust_devil"),
                DefaultVertexFormat.POSITION_COLOR), MarsDustDevils::setShader);
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("pantagruel_wave"),
                    DefaultVertexFormat.POSITION), PantagruelWaveRenderer::setShader);
        } catch (IOException | RuntimeException failed) {
            BeyondTheCosmos.LOGGER.error("The shader of Pantagruel's waves (pantagruel_wave) did not load: no waves drawn", failed);
            PantagruelWaveRenderer.setShader(null);
        }
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("io_plume"),
                    DefaultVertexFormat.POSITION_COLOR), IoPlumes::setShader);
        } catch (IOException | RuntimeException failed) {
            BeyondTheCosmos.LOGGER.error("The shader of Io's eruption plumes (io_plume) did not load: no plumes drawn", failed);
            IoPlumes.setShader(null);
        }
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("far_ground"),
                    DefaultVertexFormat.POSITION_TEX_COLOR), FarGround::setShader);
        } catch (IOException | RuntimeException failed) {
            BeyondTheCosmos.LOGGER.error("The shader of the ground past the loaded chunks (far_ground) did not load: none drawn", failed);
            FarGround.setShader(null);
        }
        event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("clouds_fade"),
                DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL), AuroraRenderer::setCloudsShader);
        event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("mars_sky_tint"),
                DefaultVertexFormat.POSITION), PackSky::setMarsTintShader);
        event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("venus_clouds"),
                DefaultVertexFormat.POSITION_COLOR), VenusClouds::setShader);
        event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("venus_volumetric"),
                DefaultVertexFormat.POSITION), VenusVolumetricClouds::setShader);
        event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("round_planet"),
                DefaultVertexFormat.POSITION), RoundPlanets::setShader);
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("voxel_planet"),
                    DefaultVertexFormat.POSITION), VoxelPlanets::setShader);
        } catch (IOException | RuntimeException failed) {
            BeyondTheCosmos.LOGGER.error("The shader of the worlds built of blocks (voxel_planet) did not load: their photographs instead", failed);
            VoxelPlanets.setShader(null);
        }
        event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("planet_ring"),
                DefaultVertexFormat.POSITION), GiantRing::setShader);
        event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("giant_cube"),
                DefaultVertexFormat.POSITION_TEX_COLOR), GiantCube::setShader);
        event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("ice_rings"),
                DefaultVertexFormat.POSITION), SaturnRings::setShader);
        event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("ice_rings_cube"),
                DefaultVertexFormat.POSITION), SaturnRings::setCubeShader);
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("ice_rings_find"),
                    DefaultVertexFormat.POSITION), SaturnRings::setFindShader);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("ice_rings_find_cube"),
                    DefaultVertexFormat.POSITION), SaturnRings::setFindCubeShader);
        } catch (IOException | RuntimeException failed) {
            BeyondTheCosmos.LOGGER.error("The find passes of Saturn's rings (ice_rings_find) did not load: no chunks of ice close by", failed);
            SaturnRings.setFindShader(null);
            SaturnRings.setFindCubeShader(null);
        }
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("black_hole"),
                    DefaultVertexFormat.POSITION), GargantuaSky::setShader);
        } catch (IOException | RuntimeException failed) {
            BeyondTheCosmos.LOGGER.error("Gargantua's shader (black_hole) did not load: the hole is not drawn", failed);
            GargantuaSky.setShader(null);
        }
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("black_hole_disk"),
                    DefaultVertexFormat.POSITION), GargantuaSky::setDiskShader);
        } catch (IOException | RuntimeException failed) {
            BeyondTheCosmos.LOGGER.error("The shader of Gargantua's disk picture (black_hole_disk) did not load: the disk is worked out as it is drawn", failed);
            GargantuaSky.setDiskShader(null);
        }
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("wormhole"),
                    DefaultVertexFormat.POSITION), WormholeSky::setShader);
        } catch (IOException | RuntimeException failed) {
            BeyondTheCosmos.LOGGER.error("The wormhole's shader did not load: its mouths are not drawn", failed);
            WormholeSky.setShader(null);
        }
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("throat"),
                    DefaultVertexFormat.POSITION), ThroatRide::setShader);
        } catch (IOException | RuntimeException failed) {
            BeyondTheCosmos.LOGGER.error("The wormhole's throat shader did not load: going through is a plain flash", failed);
            ThroatRide.setShader(null);
        }
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("gargantua_fall"),
                    DefaultVertexFormat.POSITION), GargantuaFallView::setShader);
        } catch (IOException | RuntimeException failed) {
            BeyondTheCosmos.LOGGER.error("The shader of the fall into Gargantua (gargantua_fall) did not load: the ride ends in a plain flash", failed);
            GargantuaFallView.setShader(null);
        }
    }

    static boolean bind(SpaceScene scene, Vec3 center, float halfSize) {
        if (shader == null) return false;
        shader.safeGetUniform("SolarTime").set((float) ((scene.gameTime() % 1_728_000) / 20.0));
        shader.safeGetUniform("SunCenter").set((float) center.x, (float) center.y, (float) center.z);
        shader.safeGetUniform("SunHalfSize").set(halfSize);
        var frame = new Matrix3f();
        if (scene.localFrame() != null) {
            frame.setColumn(0, vector(scene.localFrame().toSpace(new Vec3(1, 0, 0))));
            frame.setColumn(1, vector(scene.localFrame().toSpace(new Vec3(0, 1, 0))));
            frame.setColumn(2, vector(scene.localFrame().toSpace(new Vec3(0, 0, 1))));
        }
        shader.safeGetUniform("SunFrame").set(frame);
        RenderSystem.setShader(() -> shader);
        return true;
    }

    private static Vector3f vector(Vec3 value) { return new Vector3f((float) value.x, (float) value.y, (float) value.z); }
    private SolarSurface() {}
}
