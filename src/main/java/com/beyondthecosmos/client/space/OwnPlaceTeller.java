package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.client.spacecraft.PathfinderControls;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.OwnPlace;
import com.beyondthecosmos.space.SpaceFrame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class OwnPlaceTeller {
    private static final double NEAR = 200, NEAR_EDGE = 128;

    @SubscribeEvent(priority = EventPriority.LOWEST) public static void tell(ClientTickEvent.Post event) { tell(); }

    static void tell() {
        var game = Minecraft.getInstance();
        var player = game.player;
        ClientLevel level = game.level;
        if (player == null || level == null || game.getConnection() == null || player.isPassenger()) return;
        long tick = SpaceCarry.placeTick(level);
        Vec3 place = player.position();
        if (!near(level, place, tick) || PathfinderControls.ridingAlong() || aboardCraft(player)) return;
        PacketDistributor.sendToServer(new OwnPlace(level.dimension(), place.x, place.y, place.z, tick));
        told++;
    }
    public static int told;

    private static boolean near(ClientLevel level, Vec3 place, long tick) {
        var dimension = level.dimension();
        if (dimension.equals(CelestialBodies.SPACE)) {
            Vec3 truly = SpaceFrame.toTrue(place, tick);
            for (var body : CelestialBodies.ALL) if (body.distanceToSurface(truly, tick) - body.entryClearance() < NEAR) return true;
            return false;
        }
        var body = CelestialBodies.forSurface(dimension);
        return body.isPresent() && place.y >= body.get().exitAltitude() - NEAR_EDGE;
    }

    private static Boolean sable;
    private static boolean aboardCraft(Player player) {
        if (sable == null) sable = ModList.get().isLoaded("sable");
        return sable && SableCrew.aboard(player);
    }

    private OwnPlaceTeller() {}
}
