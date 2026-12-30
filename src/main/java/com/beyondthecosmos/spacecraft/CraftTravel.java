package com.beyondthecosmos.spacecraft;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.SeamlessWorlds;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTravel;
import com.beyondthecosmos.space.TravelPose;
import java.util.ArrayList;
import java.util.UUID;
import java.util.function.UnaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3d;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;

public final class CraftTravel {
    @Nullable
    public static PathfinderEntity launch(PathfinderEntity craft, CelestialBody body) {
        ServerLevel source = (ServerLevel) craft.level();
        ServerLevel space = source.getServer().getLevel(CelestialBodies.SPACE);
        if (space == null) return null;
        long time = source.getGameTime();
        Vec3 origin = craft.position();
        var frame = body.frameAt(origin.x, origin.z, time);
        Vec3 position = body.spacePosition(origin, time);
        double carried = body.carryWeight(position, time);
        Vec3 motion = body.motionToSpace(craft.getDeltaMovement(), position, frame, time, carried);
        Quaterniond attitude = toSpace(frame).mul(craft.attitude());
        var slot = SpaceFrame.of(body);
        var result = transfer(craft, space, slot.toLocal(position, time), motion.subtract(slot.velocity(time).scale(1 - carried)), attitude, frame::toSpace, frame.up());
        if (result != null) anchor(result, body, origin);
        return result;
    }

    @Nullable
    public static PathfinderEntity land(PathfinderEntity craft, CelestialBody body) {
        ServerLevel source = (ServerLevel) craft.level();
        ServerLevel surface = source.getServer().getLevel(body.surfaceDimension());
        if (surface == null) return null;
        long time = source.getGameTime();
        Vec3 place = SpaceFrame.toTrue(craft.position(), time);
        Vec3 moving = craft.getDeltaMovement().add(SpaceFrame.at(craft.position()).velocity(time)
                .scale(1 - body.carryWeight(place, time)));
        Vec3 position = SpaceTravel.insideBorder(surface, body.surfacePosition(place,
                SpaceTravel.data(craft).getDouble(body.id() + "AnchorX"), Math.clamp(
                        body.surfaceAltitude(body.distanceToSurface(place, time)),
                        body.exitAltitude() - 64, body.exitAltitude() - 16), time));
        var frame = body.frameAt(position.x, position.z, time);
        Vec3 motion = body.motionToSurface(moving, place, frame, time);
        Quaterniond attitude = toSpace(frame).conjugate().mul(craft.attitude());
        return transfer(craft, surface, position, motion, attitude, frame::toSurface, new Vec3(0, 1, 0));
    }

    public static Quaterniond toSpace(CelestialBody.SurfaceFrame frame) {
        Vec3 e = frame.east(), u = frame.up(), n = frame.north();
        return new Quaterniond().setFromNormalized(new Matrix3d(e.x, e.y, e.z, u.x, u.y, u.z, n.x, n.y, n.z)).normalize();
    }

    private static void anchor(Entity craft, CelestialBody body, Vec3 origin) {
        SpaceTravel.data(craft).putDouble(body.id() + "AnchorX", origin.x);
        SpaceTravel.data(craft).putDouble(body.id() + "AnchorZ", origin.z);
        for (Entity rider : craft.getPassengers()) {
            SpaceTravel.data(rider).putDouble(body.id() + "AnchorX", origin.x);
            SpaceTravel.data(rider).putDouble(body.id() + "AnchorZ", origin.z);
        }
    }

    @Nullable
    private static PathfinderEntity transfer(PathfinderEntity craft, ServerLevel target, Vec3 position, Vec3 motion,
                                             Quaterniond attitude, UnaryOperator<Vec3> convert, Vec3 up) {
        SpaceTravel.prewarm(target, position);
        if (!target.isPositionEntityTicking(BlockPos.containing(position))) return null;
        float yaw = PathfinderEntity.heading(attitude, craft.getYRot());
        var riders = new ArrayList<>(craft.getPassengers());
        var seamless = new ArrayList<Crossing>();
        for (Entity rider : riders) {
            if (!(rider instanceof ServerPlayer player)) continue;
            Vec3 look = convert.apply(player.getLookAngle()).normalize();
            float lookYaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
            float lookPitch = (float) -Math.toDegrees(Math.asin(Math.clamp(look.y, -1, 1)));
            Vec3 seat = PathfinderEntity.seat(craft.seatOf(player)).add(0, player.getEyeHeight() - player.getVehicleAttachmentPoint(craft).y, 0);
            Vector3d eye = attitude.transform(new Vector3d(seat.x, seat.y, seat.z));
            Vec3 feet = position.add(eye.x, eye.y - player.getEyeHeight(), eye.z);
            PacketDistributor.sendToPlayer(player, new TravelPose(target.dimension().location(), feet, motion, lookYaw, lookPitch, up,
                    position, new Quaternionf(attitude)));
            if (SeamlessWorlds.holds(player, target)) seamless.add(new Crossing(player, feet, lookYaw, lookPitch));
        }
        UUID pilot = craft.pilotId();
        for (var iterator = seamless.iterator(); iterator.hasNext(); ) {
            var crossing = iterator.next();
            crossing.player.removeVehicle();
            if (crossing.player.isPassenger()) { iterator.remove(); continue; }
            if (!SeamlessWorlds.cross(crossing.player, target, crossing.feet, crossing.yaw, crossing.pitch)) {
                crossing.player.startRiding(craft, true);
                iterator.remove();
            }
        }
        Entity moved = craft.changeDimension(new DimensionTransition(target, position, motion, yaw, 0,
                DimensionTransition.PLACE_PORTAL_TICKET));
        if (!(moved instanceof PathfinderEntity result)) return null;
        for (var crossing : seamless) crossing.player.startRiding(result, true);
        result.setAttitude(attitude);
        result.setDeltaMovement(motion);
        result.restorePilot(pilot);
        result.autopilot().transferredFrom(craft.autopilot());
        long now = target.getGameTime();
        SpaceTravel.data(result).putLong("lastTransition", now);
        for (Entity rider : result.getPassengers()) {
            SpaceTravel.data(rider).putLong("lastTransition", now);
            rider.fallDistance = 0;
            result.positionRider(rider);
            if (rider instanceof ServerPlayer player) SpaceEnvironment.update(player);
        }
        if (result.getPassengers().size() != riders.size()) BeyondTheCosmos.LOGGER.warn(
                "Pathfinder {} arrived with {} of {} riders", result.getUUID(), result.getPassengers().size(), riders.size());
        BeyondTheCosmos.LOGGER.debug("Pathfinder travel: {} -> {} ({} of {} riders with no change of world)", result.getUUID(),
                target.dimension().location(), seamless.size(), riders.size());
        return result;
    }
    private record Crossing(ServerPlayer player, Vec3 feet, float yaw, float pitch) {}
    private CraftTravel() {}
}
