package com.beyondthecosmos.client;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.PlanetShapeChoice;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** This game's side of the choice of planets. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class PlanetShapeClient {
    private static boolean ask;

    static void received(PlanetShapeChoice.Sync sync) {
        ask = sync.ask();
        if (PlanetShape.byKey(sync.shape()) == PlanetShape.ROUND) RoundPlanets.load();
        else if (ask) RoundPlanets.loadEarth();
        else RoundPlanets.letEarthGo();
        if (!sync.pending() && Minecraft.getInstance().screen instanceof PlanetShapeScreen) Minecraft.getInstance().setScreen(null);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (ask && game.screen == null && game.level != null && game.player != null) {
            ask = false;
            game.setScreen(new PlanetShapeScreen());
        }
    }

    @SubscribeEvent public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        ask = false;
        PlanetShape.resetClient();
        RoundPlanets.letEarthGo();
    }

    private PlanetShapeClient() {}
}
