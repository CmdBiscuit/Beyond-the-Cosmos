package com.beyondthecosmos.spacecraft;

import com.beyondthecosmos.BeyondTheCosmos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;

/** Remember real sends only for currently seated crew and currently watched chunks. */
@EventBusSubscriber(modid=BeyondTheCosmos.MOD_ID)
public final class PathfinderChunkTracking {
    @SubscribeEvent public static void sent(ChunkWatchEvent.Sent event) {
        if (event.getPlayer().getVehicle() instanceof PathfinderEntity craft && craft.level()==event.getLevel())
            craft.markFlightChunk(event.getPlayer(),event.getPos(),true);
    }
    @SubscribeEvent public static void forgotten(ChunkWatchEvent.UnWatch event) {
        if (event.getPlayer().getVehicle() instanceof PathfinderEntity craft && craft.level()==event.getLevel())
            craft.markFlightChunk(event.getPlayer(),event.getPos(),false);
    }
    private PathfinderChunkTracking() {}
}
