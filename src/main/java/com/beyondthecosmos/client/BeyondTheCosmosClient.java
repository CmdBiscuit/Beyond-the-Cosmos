package com.beyondthecosmos.client;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.map.SolarSystemMap;
import com.beyondthecosmos.client.map.WorldPointer;
import com.beyondthecosmos.client.power.TrackingPanelRenderer;
import com.beyondthecosmos.client.rocketry.ControlPanelRenderer;
import com.beyondthecosmos.client.rocketry.LandingStrutRenderer;
import com.beyondthecosmos.client.rocketry.LandingStrutScreen;
import com.beyondthecosmos.client.rocketry.ParachuteRenderer;
import com.beyondthecosmos.client.rocketry.RcsPuffRenderer;
import com.beyondthecosmos.client.rocketry.ReentryEffects;
import com.beyondthecosmos.client.rocketry.RocketControlClient;
import com.beyondthecosmos.client.rocketry.RocketHud;
import com.beyondthecosmos.client.rocketry.ThrusterPlumeRenderer;
import com.beyondthecosmos.client.rocketry.sable.ReentryCrafts;
import com.beyondthecosmos.client.space.CosmosDimensionEffects;
import com.beyondthecosmos.client.space.CosmosTransitionScreen;
import com.beyondthecosmos.client.space.EarthSkyEffects;
import com.beyondthecosmos.client.space.GargantuaWorldEffects;
import com.beyondthecosmos.client.space.HeldWorlds;
import com.beyondthecosmos.client.space.IcyMoonDimensionEffects;
import com.beyondthecosmos.client.space.JupiterDimensionEffects;
import com.beyondthecosmos.client.space.MarsDimensionEffects;
import com.beyondthecosmos.client.space.MercuryDimensionEffects;
import com.beyondthecosmos.client.space.MoonDimensionEffects;
import com.beyondthecosmos.client.space.PantagruelWaveRenderer;
import com.beyondthecosmos.client.space.SpaceNavigationHud;
import com.beyondthecosmos.client.space.SpaceSunShadows;
import com.beyondthecosmos.client.space.TitanDimensionEffects;
import com.beyondthecosmos.client.space.VenusDimensionEffects;
import com.beyondthecosmos.client.spacecraft.PathfinderControls;
import com.beyondthecosmos.client.spacecraft.PathfinderRenderer;
import com.beyondthecosmos.client.suit.SuitFlight;
import com.beyondthecosmos.client.suit.SuitHud;
import com.beyondthecosmos.client.suit.SuitPoses;
import com.beyondthecosmos.client.workbench.WorkbenchScreen;
import com.beyondthecosmos.power.PowerContent;
import com.beyondthecosmos.rocketry.LandingStrutBlock;
import com.beyondthecosmos.rocketry.ParachuteBlockEntity;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.PlanetShapeChoice;
import com.beyondthecosmos.space.TimeWarp;
import com.beyondthecosmos.spacecraft.SpacecraftContent;
import com.beyondthecosmos.suit.SuitNetwork;
import com.beyondthecosmos.workbench.WorkbenchBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.neoforged.neoforge.client.event.RegisterDimensionTransitionScreenEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** Client-only initialization; renderers and screens belong on this side. */
@Mod(value = BeyondTheCosmos.MOD_ID, dist = Dist.CLIENT)
public final class BeyondTheCosmosClient {
    public BeyondTheCosmosClient(IEventBus modEventBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class,
                ConfigurationScreen::new);
        modEventBus.addListener(this::clientSetup);
        modEventBus.addListener(this::entityRenderers);
        modEventBus.addListener(this::dimensionEffects);
        modEventBus.addListener(this::transitionScreens);
        modEventBus.addListener(this::guiLayers);
        modEventBus.addListener(this::keyMappings);
        modEventBus.addListener(this::additionalModels);
        modEventBus.addListener((RegisterClientReloadListenersEvent event) ->
                event.registerReloadListener(HeldWorlds.RELOAD));
        PlanetShapeChoice.clientHandler = PlanetShapeClient::received;
        TimeWarp.clientHandler = TimeWarpClient::received;
        SuitNetwork.clientHandler = SuitPoses::received;
        WorkbenchBlock.opener = pos -> Minecraft.getInstance()
                .setScreen(new WorkbenchScreen(pos));
        LandingStrutBlock.opener = pos -> Minecraft.getInstance()
                .setScreen(new LandingStrutScreen(pos, false));
    }

    private void entityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(SpacecraftContent.PATHFINDER.get(),
                PathfinderRenderer::new);
        event.registerBlockEntityRenderer(RocketryContent.CONTROL_PANEL_ENTITY.get(),
                ControlPanelRenderer::new);
        event.registerBlockEntityRenderer(RocketryContent.THRUSTER_ENTITY.get(),
                ThrusterPlumeRenderer::new);
        event.registerBlockEntityRenderer(RocketryContent.RCS_ENTITY.get(),
                RcsPuffRenderer::new);
        event.registerBlockEntityRenderer(RocketryContent.PARACHUTE_ENTITY.get(),
                ParachuteRenderer::new);
        event.registerBlockEntityRenderer(RocketryContent.LANDING_STRUT_ENTITY.get(),
                LandingStrutRenderer::new);
        event.registerBlockEntityRenderer(PowerContent.TRACKING_PANEL_ENTITY.get(),
                TrackingPanelRenderer::new);
    }

    private void additionalModels(ModelEvent.RegisterAdditional event) {
        event.register(ControlPanelRenderer.LEVER);
        event.register(ControlPanelRenderer.NEEDLE);
        event.register(TrackingPanelRenderer.HINGE);
        event.register(TrackingPanelRenderer.PLATE);
    }

    private void keyMappings(RegisterKeyMappingsEvent event) {
        for (var key : PathfinderControls.ALL) event.register(key);
        event.register(SolarSystemMap.KEY);
        for (var key : RocketControlClient.KEYS) event.register(key);
        for (var key : TimeWarpClient.KEYS) event.register(key);
        for (var key : SuitFlight.KEYS) event.register(key);
    }

    private void clientSetup(FMLClientSetupEvent event) {
        if (ModList.get().isLoaded("sable"))
            ReentryEffects.crafts = ReentryCrafts::each;
        ParachuteBlockEntity.detached = ParachuteRenderer::detach;
        if (ModList.get().isLoaded("veil")) SpaceSunShadows.register();
        BeyondTheCosmos.LOGGER.info("Beyond the Cosmos client initialized.");
    }

    private void dimensionEffects(RegisterDimensionSpecialEffectsEvent event) {
        event.register(CelestialBodies.id("space"), new CosmosDimensionEffects());
        event.register(CelestialBodies.id("moon"), new MoonDimensionEffects());
        event.register(CelestialBodies.id("mars"), new MarsDimensionEffects());
        event.register(CelestialBodies.id("venus"), new VenusDimensionEffects());
        event.register(CelestialBodies.id("mercury"), new MercuryDimensionEffects());
        event.register(CelestialBodies.id("jupiter"), new JupiterDimensionEffects());
        event.register(CelestialBodies.id("saturn"), new JupiterDimensionEffects());
        for (var moon : CelestialBodies.AIRLESS_MOON_WORLDS)
            event.register(CelestialBodies.id(moon.id()), new IcyMoonDimensionEffects(moon));
        event.register(CelestialBodies.id("titan"), new TitanDimensionEffects());
        for (var planet : CelestialBodies.GARGANTUA_PLANETS)
            event.register(CelestialBodies.id(planet.id()), new GargantuaWorldEffects(planet));
        event.register(BuiltinDimensionTypes.OVERWORLD_EFFECTS, new EarthSkyEffects());
    }

    private void transitionScreens(RegisterDimensionTransitionScreenEvent event) {
        event.registerIncomingEffect(CelestialBodies.SPACE, CosmosTransitionScreen::new);
        event.registerOutgoingEffect(CelestialBodies.SPACE, CosmosTransitionScreen::new);
    }

    private void guiLayers(RegisterGuiLayersEvent event) {
        event.registerBelowAll(CelestialBodies.id("wave_underwater"), PantagruelWaveRenderer::overlay);
        event.registerAboveAll(CelestialBodies.id("navigation"), SpaceNavigationHud::render);
        event.registerAboveAll(CelestialBodies.id("time_warp"), TimeWarpClient::render);
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, CelestialBodies.id("world_pointer"),
                WorldPointer::render);
        event.registerAbove(VanillaGuiLayers.HOTBAR, CelestialBodies.id("rocket_controls"),
                RocketHud::render);
        event.registerAbove(VanillaGuiLayers.HOTBAR, CelestialBodies.id("space_suit"),
                SuitHud::render);
    }
}
