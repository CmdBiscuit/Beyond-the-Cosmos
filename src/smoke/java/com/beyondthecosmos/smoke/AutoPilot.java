package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import java.util.stream.StreamSupport;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/** Development aid: with -Dbeyondthecosmos.autopilot=true. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class AutoPilot {
    private static int inWorld, inSpace;
    private static Entity lastVehicle;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!Boolean.getBoolean("beyondthecosmos.autopilot")) return;
        var game = Minecraft.getInstance();
        if (game.player == null || game.level == null) { inWorld = 0; return; }
        if (game.isPaused()) return;
        inWorld++;
        if (inWorld == 5 && game.getSingleplayerServer() != null) System.out.println("AUTOPILOT levels " + game.getSingleplayerServer().levelKeys());
        boolean space = game.level.dimension().equals(CelestialBodies.SPACE);
        if (space) inSpace++;
        game.options.keyJump.setDown(!space && inWorld > 100 && inSpace == 0);
        boolean cruise = space && inSpace > 40 && inSpace < 640;
        game.options.keyUp.setDown(cruise);
        game.options.keySprint.setDown(cruise);
        var riding = game.player.getVehicle();
        if (riding != null) lastVehicle = riding;
        else if (lastVehicle != null) {
            var serverPlayer = game.getSingleplayerServer() == null ? null : game.getSingleplayerServer().getPlayerList().getPlayer(game.player.getUUID());
            var serverVehicle = serverPlayer == null ? null : serverPlayer.getVehicle();
            System.out.println("AUTOPILOT lost vehicle " + lastVehicle.getId() + " removal=" + lastVehicle.getRemovalReason() + " at " + lastVehicle.position()
                    + " player " + game.player.position() + " server vehicle " + (serverVehicle == null ? "-" : serverVehicle.position()
                    + " tracked by server for player: " + (serverPlayer != null && serverPlayer.getChunkTrackingView().contains(serverVehicle.chunkPosition().x, serverVehicle.chunkPosition().z))
                    + " server player " + serverPlayer.position() + " view " + serverPlayer.getChunkTrackingView())
                    + " client has chunk " + game.level.hasChunk(lastVehicle.chunkPosition().x, lastVehicle.chunkPosition().z));
            lastVehicle = null;
        }
        if (inWorld % 20 == 0 || (space && inSpace <= 60 && inSpace % 4 == 0)) {
            var vehicle = game.player.getVehicle();
            var server = game.getSingleplayerServer();
            var serverPlayer = server == null ? null : server.getPlayerList().getPlayer(game.player.getUUID());
            var serverVehicle = serverPlayer == null ? null : serverPlayer.getVehicle();
            System.out.println("AUTOPILOT t=" + inWorld + " space=" + inSpace + " dim=" + game.level.dimension().location().getPath()
                    + " player=" + game.player.position()
                    + " vehicle=" + (vehicle == null ? "-" : vehicle.getId() + " " + vehicle.position() + " removed=" + vehicle.isRemoved()
                    + " hasMe=" + vehicle.hasPassenger(game.player) + " speed " + String.format("%.3f", vehicle.getDeltaMovement().length()))
                    + " serverVehicle=" + (serverVehicle == null ? "-" : serverVehicle.getId() + " " + serverVehicle.position())
                    + " refused=" + PathfinderEntity.refusedMoves
                    + (space && vehicle != null ? " clearance=" + String.format("%.3f", CelestialBodies.EARTH.distanceToSurface(vehicle.position(), game.level.getGameTime())) : "")
                    + " crafts=" + StreamSupport.stream(game.level.entitiesForRendering().spliterator(), false)
                            .filter(e -> e instanceof PathfinderEntity).map(e -> e.getId() + "@" + e.blockPosition().toShortString()).toList());
        }
        if (space && inSpace % 40 == 0 && inSpace <= 680)
            Screenshot.grab(game.gameDirectory, "autopilot-" + inSpace + ".png", game.getMainRenderTarget(), message -> {});
    }
    private AutoPilot() {}
}
