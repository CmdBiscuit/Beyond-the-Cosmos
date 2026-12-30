package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.SpaceShift;
import dev.ryanhcode.sable.SableConfig;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFinalizeSubLevelPacket;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundStartTrackingSubLevelPacket;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundStopTrackingSubLevelPacket;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.plot.SubLevelPlayerChunkSender;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.sublevel.system.SubLevelTrackingSystem;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/** What each player's game knows of the crafts in a world. */
public final class CraftTracking {
    public static void leaving(ServerPlayer player, ServerLevel level, boolean tell) {
        var crafts = SubLevelContainer.getContainer(level);
        if (crafts == null) return;
        var id = player.getGameProfile().getId();
        for (ServerSubLevel craft : crafts.getAllSubLevels())
            if (craft.getTrackingPlayers().remove(id) && tell)
                player.connection.send(new ClientboundCustomPayloadPacket(new ClientboundStopTrackingSubLevelPacket(place(craft, crafts))));
    }

    public static void send(ServerPlayer player, ServerSubLevel craft) {
        var crafts = SubLevelContainer.getContainer(craft.getLevel());
        if (crafts == null || craft.getTrackingPlayers().contains(player.getGameProfile().getId())) return;
        long place = place(craft, crafts);
        var plot = craft.getPlot();
        List<Packet<? super ClientGamePacketListener>> packets = new ArrayList<>();
        packets.add(new ClientboundCustomPayloadPacket(new ClientboundStartTrackingSubLevelPacket(place, craft.getUniqueId(),
                before(craft), new Pose3d(craft.logicalPose()), plot.getBoundingBox(), craft.getName(),
                crafts.trackingSystem().getInterpolationTick() - 1)));
        for (var chunk : plot.getLoadedChunks()) SubLevelPlayerChunkSender.sendChunk(packets::add, plot.getLightEngine(), chunk.getChunk());
        packets.add(new ClientboundCustomPayloadPacket(new ClientboundFinalizeSubLevelPacket(place)));
        player.connection.send(new ClientboundBundlePacket(packets));
        craft.getTrackingPlayers().add(player.getGameProfile().getId());
        arrivals(crafts.trackingSystem()).remove(craft);
    }

    private static Pose3d before(ServerSubLevel craft) {
        Pose3d before = new Pose3d(craft.lastPose());
        if (!before.position().equals(craft.logicalPose().position())) return before;
        var handle = RigidBodyHandle.of(craft);
        if (handle == null || !handle.isValid()) return before;
        before.position().fma(-1 / 20.0, handle.getLinearVelocity(new Vector3d()));
        Vector3d spin = handle.getAngularVelocity(new Vector3d());
        double turned = spin.length() / 20;
        if (turned > 1.0E-9) before.orientation().premul(new Quaterniond().fromAxisAngleRad(spin.x, spin.y, spin.z, -turned)).normalize();
        return before;
    }

    public static boolean keptAfterMove(ServerPlayer player, Vector3dc at) {
        var with = SpaceShift.movedWith(player);
        if (with == null) return false;
        double range = SableConfig.SUB_LEVEL_TRACKING_RANGE.getAsDouble();
        double apart = Math.sqrt(at.distanceSquared(player.getX(), player.getY(), player.getZ()));
        if (apart < range) return false;
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        if (crafts == null) return false;
        for (UUID id : with.crafts()) {
            if (!(crafts.getSubLevel(id) instanceof ServerSubLevel craft) || craft.isRemoved() || craft.logicalPose().position().distanceSquared(at) >= 1.0E-6) continue;
            keptAfterMove++;
            if (!Integer.valueOf(with.tick()).equals(SAID.put(player.getUUID(), with.tick())))
                BeyondTheCosmos.LOGGER.info("Space shift: craft {} kept in {}'s game {} ticks after a move, {} blocks from them as the server has them: their game last told of a deck {}; Sable carrying them by {}",
                        id, player.getName().getString(), player.server.getTickCount() - with.tick(), Math.round(apart), DeckSpot.lastTold(player),
                        SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player) instanceof ServerSubLevel by ? by.getUniqueId() : "none");
            return true;
        }
        return false;
    }
    public static int keptAfterMove;
    private static final Map<UUID, Integer> SAID = new HashMap<>();

    public static void removed(SubLevel craft, SubLevelRemovalReason why) {
        if (!(craft instanceof ServerSubLevel server)) return;
        for (var each : server.getLevel().players()) {
            if (!(each instanceof ServerPlayer player)) continue;
            var with = SpaceShift.movedWith(player);
            if (with != null && with.crafts().contains(craft.getUniqueId())) {
                String still = "";
                if (why == SubLevelRemovalReason.UNLOADED && server.getLevel() instanceof ServerLevel level) {
                    var box = craft.boundingBox();
                    List<String> idle = new ArrayList<>();
                    for (int x = Mth.floor(box.minX() - 1) >> 4; x <= Mth.floor(box.maxX() + 1) >> 4; x++)
                        for (int z = Mth.floor(box.minZ() - 1) >> 4; z <= Mth.floor(box.maxZ() + 1) >> 4; z++)
                            if (!level.shouldTickBlocksAt(ChunkPos.asLong(x, z))) idle.add(x + ", " + z);
                    still = String.format(Locale.ROOT, "; its bounds %.1f to %.1f, %.1f to %.1f; chunks under them not ticking now: %s",
                            box.minX(), box.maxX(), box.minZ(), box.maxZ(), idle.isEmpty() ? "none" : String.join("; ", idle));
                }
                BeyondTheCosmos.LOGGER.info("Space shift: craft {}, moved with {} {} ticks ago, removed from its world ({}){}",
                        craft.getUniqueId(), player.getName().getString(), player.server.getTickCount() - with.tick(), why, still);
                return;
            }
        }
    }

    private static long place(ServerSubLevel craft, SubLevelContainer crafts) {
        ChunkPos plot = craft.getPlot().plotPos;
        var origin = crafts.getOrigin();
        return ChunkPos.asLong(plot.x - origin.x, plot.z - origin.y);
    }

    private static Field arrivals;
    @SuppressWarnings("unchecked")
    private static List<Object> arrivals(SubLevelTrackingSystem tracking) {
        try {
            if (arrivals == null) {
                arrivals = SubLevelTrackingSystem.class.getDeclaredField("additionQueue");
                arrivals.setAccessible(true);
            }
            return (List<Object>) arrivals.get(tracking);
        } catch (ReflectiveOperationException | RuntimeException e) {
            BeyondTheCosmos.LOGGER.debug("Could not reach Sable's new crafts", e);
            return new ArrayList<>();
        }
    }

    private CraftTracking() {}
}
