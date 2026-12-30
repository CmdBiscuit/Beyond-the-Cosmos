package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

public final class SpaceTravel {
    public static final String DATA_KEY = "BeyondTheCosmosTravel";

    public static CompoundTag data(Entity entity) {
        CompoundTag parent = entity.getPersistentData();
        if (!parent.contains(DATA_KEY)) parent.put(DATA_KEY, new CompoundTag());
        return parent.getCompound(DATA_KEY);
    }

    public static boolean coolingDown(Entity entity) {
        var tag = data(entity);
        if (!tag.contains("lastTransition")) return false;
        long elapsed = entity.level().getGameTime() - tag.getLong("lastTransition");
        return elapsed >= 0 && elapsed < CosmosConfig.TRANSITION_COOLDOWN.get();
    }

    public static Vec3 insideBorder(ServerLevel level, Vec3 position) {
        var border = level.getWorldBorder();
        return new Vec3(Mth.clamp(position.x, border.getMinX() + 16, border.getMaxX() - 16),
                position.y, Mth.clamp(position.z, border.getMinZ() + 16, border.getMaxZ() - 16));
    }

    public static void prewarm(ServerLevel level, Vec3 position) {
        BlockPos target = BlockPos.containing(insideBorder(level, position));
        level.getChunkSource().addRegionTicket(TicketType.PORTAL, new ChunkPos(target), 2, target);
    }

    private static final TicketType<ChunkPos> ARRIVAL = TicketType.create("beyondthecosmos_arrival", Comparator.comparingLong(ChunkPos::toLong), 60);
    public static void prewarmArrival(ServerLevel level, Vec3 position) { prewarmArrival(level, position, 2); }
    public static void prewarmArrival(ServerLevel level, Vec3 position, int radius) {
        var chunk = new ChunkPos(BlockPos.containing(insideBorder(level, position)));
        level.getChunkSource().addRegionTicket(ARRIVAL, chunk, radius, chunk);
    }

    @Nullable
    public static Entity launch(Entity entity, CelestialBody body) { return launch(entity, body, entity.position(), entity.level().getGameTime()); }
    @Nullable
    public static Entity launch(Entity entity, CelestialBody body, Vec3 origin, double gameTime) {
        ServerLevel source = (ServerLevel) entity.level();
        ServerLevel space = source.getServer().getLevel(CelestialBodies.SPACE);
        if (space == null || entity.isPassenger() || entity.isVehicle()) return null;
        var frame = body.frameAt(origin.x, origin.z, gameTime);
        Vec3 position = body.spacePosition(origin, gameTime);
        var slot = SpaceFrame.of(body);
        double carried = body.carryWeight(position, gameTime);
        Vec3 motion = body.motionToSpace(entity.getDeltaMovement(), position, frame, gameTime, carried);
        Vec3 look = frame.toSpace(entity.getLookAngle());
        Entity result = transfer(entity, space, slot.toLocal(position, gameTime), motion.subtract(slot.velocity(gameTime).scale(1 - carried)), look, frame.up(),
                (long) Math.floor(gameTime));
        if (result != null) {
            data(result).putDouble(body.id() + "AnchorX", origin.x);
            data(result).putDouble(body.id() + "AnchorZ", origin.z);
            if (result instanceof ServerPlayer player) OwnPlace.put(player, (long) Math.floor(gameTime));
        }
        return result;
    }

    @Nullable
    public static Entity land(Entity entity, CelestialBody body) {
        long time = entity.level().getGameTime();
        return land(entity, body, SpaceFrame.toTrue(entity.position(), time), time);
    }
    @Nullable
    public static Entity land(Entity entity, CelestialBody body, Vec3 place, double gameTime) {
        ServerLevel source = (ServerLevel) entity.level();
        ServerLevel surface = source.getServer().getLevel(body.surfaceDimension());
        if (surface == null || entity.isPassenger() || entity.isVehicle()) return null;
        Vec3 position = insideBorder(surface, body.arrivalPosition(place, data(entity).getDouble(body.id() + "AnchorX"), gameTime));
        var frame = body.frameAt(position.x, position.z, gameTime);
        double carried = body.carryWeight(place, gameTime);
        Vec3 moving = entity.getDeltaMovement().add(SpaceFrame.at(entity.position()).velocity(gameTime).scale(1 - carried));
        Vec3 motion = body.motionToSurface(moving, place, frame, gameTime, carried);
        Vec3 look = frame.toSurface(entity.getLookAngle());
        return transfer(entity, surface, position, motion, look, new Vec3(0, 1, 0), TravelPose.NO_TICK);
    }

    @Nullable
    private static Entity transfer(Entity entity, ServerLevel target, Vec3 position, Vec3 motion, Vec3 look, Vec3 up, long tick) {
        prewarm(target, position);
        float yaw = (float) Math.toDegrees(Math.atan2(-look.x, look.z));
        float pitch = (float) -Math.toDegrees(Math.asin(Math.clamp(look.normalize().y, -1, 1)));
        if (entity instanceof ServerPlayer player) PacketDistributor.sendToPlayer(player,
                new TravelPose(target.dimension().location(), position, motion, yaw, pitch, up, tick));
        Entity result;
        if (entity instanceof ServerPlayer player && SeamlessWorlds.holds(player, target))
            result = SeamlessWorlds.cross(player, target, position, yaw, pitch, true) ? player : null;
        else result = entity.changeDimension(new DimensionTransition(target, position, motion, yaw, pitch,
                DimensionTransition.PLACE_PORTAL_TICKET));
        if (result == null) return null;
        result.setYRot(yaw);
        result.setXRot(pitch);
        result.setYHeadRot(yaw);
        result.setYBodyRot(yaw);
        result.setDeltaMovement(motion);
        result.fallDistance = 0;
        data(result).putLong("lastTransition", target.getGameTime());
        if (result instanceof ServerPlayer player) {
            player.connection.send(new ClientboundSetEntityMotionPacket(player));
            SpaceEnvironment.update(player);
        }
        BeyondTheCosmos.LOGGER.debug("Space travel: {} -> {}", entity.getUUID(), target.dimension().location());
        return result;
    }

    private SpaceTravel() {}
}
