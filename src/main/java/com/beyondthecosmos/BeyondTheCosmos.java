package com.beyondthecosmos;

import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.fuel.FuelContent;
import com.beyondthecosmos.gravity.GravityContent;
import com.beyondthecosmos.ores.OresContent;
import com.beyondthecosmos.power.PowerContent;
import com.beyondthecosmos.rocketry.RocketryContent;
import com.beyondthecosmos.rocketry.sable.SableCoupling;
import com.beyondthecosmos.rocketry.sable.SableLandingStruts;
import com.beyondthecosmos.rocketry.sable.SableParachutes;
import com.beyondthecosmos.rooms.RoomsContent;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.sable.CraftAero;
import com.beyondthecosmos.space.sable.CraftAhead;
import com.beyondthecosmos.space.sable.CraftContact;
import com.beyondthecosmos.space.sable.CraftCrash;
import com.beyondthecosmos.space.sable.CraftCrush;
import com.beyondthecosmos.space.sable.CraftFalls;
import com.beyondthecosmos.space.sable.CraftGargantua;
import com.beyondthecosmos.space.sable.CraftGravity;
import com.beyondthecosmos.space.sable.CraftSurfaces;
import com.beyondthecosmos.space.sable.CraftTopSpeed;
import com.beyondthecosmos.space.sable.CraftTruePlace;
import com.beyondthecosmos.space.sable.CraftWaves;
import com.beyondthecosmos.space.sable.CrewSetDown;
import com.beyondthecosmos.space.sable.MapCraftLister;
import com.beyondthecosmos.space.sable.StaleCraftTracking;
import com.beyondthecosmos.spacecraft.SpacecraftContent;
import com.beyondthecosmos.suit.SuitContent;
import com.beyondthecosmos.workbench.WorkbenchContent;
import com.beyondthecosmos.world.CosmosContent;
import com.beyondthecosmos.world.GargantuaWorlds;
import com.beyondthecosmos.world.TitanContent;
import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import org.slf4j.Logger;

/** Entry point for code shared by the Minecraft client and dedicated server. */
@Mod(BeyondTheCosmos.MOD_ID)
public final class BeyondTheCosmos {
    public static final String MOD_ID = "beyondthecosmos";
    public static final Logger LOGGER = LogUtils.getLogger();

    public BeyondTheCosmos(IEventBus modEventBus, ModContainer container) {
        SpacecraftContent.register(modEventBus);
        CosmosContent.register(modEventBus);
        TitanContent.register(modEventBus);
        GargantuaWorlds.register(modEventBus);
        RocketryContent.register(modEventBus);
        FuelContent.register(modEventBus);
        SuitContent.register(modEventBus);
        OresContent.register(modEventBus);
        RoomsContent.register(modEventBus);
        PowerContent.register(modEventBus);
        GravityContent.register(modEventBus);
        WorkbenchContent.register(modEventBus);
        container.registerConfig(ModConfig.Type.STARTUP, Shelf.SPEC);
        container.registerConfig(ModConfig.Type.SERVER, CosmosConfig.SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, CosmosClientConfig.SPEC);
        modEventBus.addListener(this::commonSetup);
        if (ModList.get().isLoaded("sable")) {
            CraftContact.register();
            CraftTopSpeed.register();
            CraftGravity.register();
            CraftAero.register();
            CraftCrush.register();
            CraftGargantua.register();
            CraftWaves.register();
            CraftCrash.register();
            CraftSurfaces.register();
            SableParachutes.register();
            SableLandingStruts.register();
            SableCoupling.register();
            CraftTruePlace.register();
            MapCraftLister.register();
            CraftAhead.register();
            StaleCraftTracking.register();
            CrewSetDown.register();
            CraftFalls.register();
        }
    }

    private void commonSetup(FMLCommonSetupEvent event) {
        LOGGER.info("Beyond the Cosmos initialized. The journey begins.");
    }
}
