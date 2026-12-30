package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.sable.CraftAhead;
import com.beyondthecosmos.space.sable.CraftCrossing;
import com.beyondthecosmos.space.sable.CraftRescale;
import com.beyondthecosmos.space.sable.CraftTracking;
import com.beyondthecosmos.space.sable.CrewSetDown;
import com.beyondthecosmos.space.sable.LoginSpots;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;

/** Create Aeronautics crafts crossing between a world and space with everyone aboard. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class Crafts {
    private static Boolean sable, crossing;

    private static boolean sable() {
        if (sable == null) sable = ModList.get().isLoaded("sable");
        return sable;
    }

    public static boolean cross() {
        if (crossing == null) crossing = sable() && ModList.get().isLoaded("dimensional_sable");
        return crossing && CosmosConfig.CRAFTS_CROSS.get();
    }

    public static boolean aboard(ServerPlayer player) {
        return cross() && CraftCrossing.aboard(player);
    }
    public static boolean near(ServerPlayer player) {
        return sable() && CraftCrossing.aboard(player);
    }

    static boolean canHold(ServerPlayer player, UUID craft, Vector3d spot) { return sable() && CraftCrossing.canHold(player, craft, spot); }

    public static boolean held(ServerPlayer player) { return sable() && LoginSpots.held(player); }
    static void holdTaken(ServerPlayer player, int asking) { if (sable()) CrewSetDown.taken(player, asking); }

    public static void leaving(ServerPlayer player, ServerLevel level, boolean tell) {
        if (sable()) CraftTracking.leaving(player, level, tell);
    }

    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        if (sable() && !PlanetShape.pending()) CraftRescale.tick(event.getServer());
        if (cross() && !PlanetShape.pending()) CraftCrossing.tick(event.getServer());
        if (sable()) CraftAhead.tick(event.getServer());
    }

    @SubscribeEvent public static void stopped(ServerStoppedEvent event) {
        if (sable()) CraftAhead.stopped();
    }

    private Crafts() {}
}
