package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.map.BeltTracking;
import com.beyondthecosmos.space.RockSlots;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;

/** The belt in the player's game. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class BeltClient {
    @SubscribeEvent public static void left(ClientPlayerNetworkEvent.LoggingOut event) {
        RockSlots.left();
        BeltSky.forget();
        BeltTracking.forget();
    }
    private BeltClient() {}
}
