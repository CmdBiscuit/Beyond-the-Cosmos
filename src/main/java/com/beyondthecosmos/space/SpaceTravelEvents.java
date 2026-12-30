package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class SpaceTravelEvents {
    @SubscribeEvent
    public static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !player.isAlive()) return;
        OwnPlace.watch(player);
        if (player.getVehicle() instanceof PathfinderEntity ship) ship.tickForCrew(player);
        if (!CosmosConfig.AUTOMATIC_TRAVEL.get() || SpaceTravel.coolingDown(player)) return;
        if (PlanetShape.pending()) {
            if (player.tickCount % 100 == 0 && player.getY() > 256) player.displayClientMessage(Component.translatable("message.beyondthecosmos.planets_waiting"), true);
            return;
        }
        var dimension = player.level().dimension();
        long gameTime = player.level().getGameTime();
        var own = OwnPlace.of(player);
        Vec3 at = own != null ? own.place() : player.position();
        double time = own != null ? own.tick() : dimension.equals(CelestialBodies.SPACE) ? OwnPlace.copyTick(player) : gameTime;
        var surface = CelestialBodies.forSurface(dimension);
        if (surface.isPresent()) {
            var body = surface.get();
            if (at.y >= body.exitAltitude() - 128 && player.tickCount % 10 == 0) {
                var space = player.getServer().getLevel(CelestialBodies.SPACE);
                Vec3 above = SpaceFrame.of(body).toLocal(body.launchPosition(at.x, at.z, time), time);
                if (space != null) { SpaceTravel.prewarm(space, above); ArrivalPreload.ahead(player, space, above); }
            }
            if (at.y >= body.exitAltitude()) {
                if (Crafts.aboard(player) || mounted(player)) return;
                crossed(player, own != null, gameTime - time, body.spacePosition(player.position(), gameTime).distanceTo(body.spacePosition(at, time)) * body.surfaceScale(), 0);
                SpaceTravel.launch(player, body, at, time);
            }
        } else if (dimension.equals(CelestialBodies.SPACE)) {
            boolean crew = player.getVehicle() instanceof PathfinderEntity;
            boolean arriving = !crew || ((PathfinderEntity) player.getVehicle()).landingSoon();
            boolean carried = crew || player.tickCount % 10 == 0 && Crafts.aboard(player);
            Vec3 place = SpaceFrame.toTrue(at, time), serverPlace = SpaceFrame.toTrue(player.position(), gameTime);
            for (var body : CelestialBodies.ALL) {
                double distance = body.distanceToSurface(place, time) + body.halfSize();
                if (arriving && distance < body.entryHalfSize() + 180 && player.tickCount % 10 == 0) TerrainPreviewServer.prepare(player, body);
                if (!carried && distance < body.entryHalfSize() + 180 && player.tickCount % 10 == 0) {
                    var target = player.getServer().getLevel(body.surfaceDimension());
                    Vec3 below = body.surfacePosition(place, SpaceTravel.data(player).getDouble(body.id() + "AnchorX"),
                            body.exitAltitude() - 16, time);
                    if (target != null && settled(player, body, below)) {
                        SpaceTravel.prewarm(target, below);
                        ArrivalPreload.ahead(player, target, below, distance < body.entryHalfSize() + 128 ? ArrivalPreload.MAX_RADIUS : 4);
                    }
                }
                if (distance <= body.entryHalfSize()) {
                    if (Crafts.aboard(player) || mounted(player)) return;
                    double anchor = SpaceTravel.data(player).getDouble(body.id() + "AnchorX");
                    Vec3 theirs = body.arrivalPosition(place, anchor, time), servers = body.arrivalPosition(serverPlace, anchor, gameTime);
                    crossed(player, own != null, gameTime - time, Math.hypot(servers.x - theirs.x, servers.z - theirs.z),
                            (body.distanceToSurface(serverPlace, gameTime) - body.distanceToSurface(place, time)) * body.surfaceScale());
                    SpaceTravel.land(player, body, place, time);
                    return;
                }
            }
        }
    }

    public static boolean lastByOwnPlace;
    public static long lastTicksApart;
    public static double lastServerApart, lastServerHigher;
    public static String lastWord = "";
    private static void crossed(ServerPlayer player, boolean own, double ticksApart, double apart, double higher) {
        lastWord = OwnPlace.why(player);
        lastByOwnPlace = own;
        lastTicksApart = Math.round(ticksApart);
        lastServerApart = apart;
        lastServerHigher = higher;
    }

    private static final Map<String, Vec3> BELOW = new HashMap<>();
    private static boolean settled(ServerPlayer player, CelestialBody body, Vec3 below) {
        Vec3 last = BELOW.put(player.getStringUUID() + body.id(), below);
        return last != null && Math.hypot(below.x - last.x, below.z - last.z) < 256;
    }

    private static boolean mounted(ServerPlayer player) {
        if (!player.isPassenger() && !player.isVehicle()) return false;
        if (player.getVehicle() instanceof PathfinderEntity) return true;
        if (player.tickCount % 100 == 0) player.displayClientMessage(Component.translatable("message.beyondthecosmos.vehicle_pending"), true);
        return true;
    }
    private SpaceTravelEvents() {}
}
