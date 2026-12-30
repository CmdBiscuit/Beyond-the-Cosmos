package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.mixin.OwnPlaceConnectionAccess;
import com.beyondthecosmos.space.HoldTaken;
import com.beyondthecosmos.space.SpaceShift;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

public final class CrewSetDown {
    public static int setDown, again;
    private static final int AT_MOST = 160;

    private static final int ELSEWHERE = 5;

    private static final class Kept {
        final UUID craft;
        final Vector3d spot;
        final int asking;
        boolean taken;
        int left = AT_MOST, elsewhere;
        int given;
        @Nullable Vec3 place;

        Kept(UUID craft, Vector3d spot, int asking, OwnPlaceConnectionAccess connection) {
            this.craft = craft;
            this.spot = spot;
            this.asking = asking;
            given = connection.cosmos$awaitingTeleport();
            place = connection.cosmos$awaitingPositionFromClient();
        }
    }
    private static final Map<UUID, Kept> KEPT = new HashMap<>();
    private static int askings;

    public static void register() {
        NeoForge.EVENT_BUS.addListener(CrewSetDown::beforeTick);
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedInEvent event) -> KEPT.remove(event.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> KEPT.clear());
    }

    private static void beforeTick(EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var hold = (PlayerFreezeExtension) player;
        UUID craft = hold.sable$getFrozenToSubLevel();
        Kept kept = KEPT.get(player.getUUID());
        if (craft == null && kept == null) return;
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        if (craft != null) {
            KEPT.remove(player.getUUID());
            if (crafts == null || crafts.getSubLevel(craft) == null) return;
            keep(player, craft, new Vector3d(hold.sable$getFrozenToSubLevelAnchor()));
            setDown++;
        } else {
            if (crafts == null || crafts.getSubLevel(kept.craft) == null || !stays(player, kept)) {
                KEPT.remove(player.getUUID());
                return;
            }
            hold.sable$freezeTo(kept.craft, kept.spot);
            again++;
        }
        var spot = hold.sable$getFrozenToSubLevelAnchor();
        hold.sable$teleport();
        if (CabinEyes.applies(player.level()))
            player.setPos(CabinEyes.place(player, crafts.getSubLevel(craft != null ? craft : kept.craft).lastPose(), new Vec3(spot.x(), spot.y(), spot.z())));
        hold.sable$freezeTo(null, null);
    }

    private static void keep(ServerPlayer player, UUID craft, Vector3d spot) {
        if (player instanceof FakePlayer || !(player.connection instanceof OwnPlaceConnectionAccess connection) || !player.connection.hasChannel(HoldTaken.TYPE)) return;
        Kept kept = new Kept(craft, spot, ++askings, connection);
        KEPT.put(player.getUUID(), kept);
        PacketDistributor.sendToPlayer(player, new HoldTaken(kept.asking));
    }
    private static boolean stays(ServerPlayer player, Kept kept) {
        if (player.isPassenger() || !player.isAlive() || player.isSpectator() || !(player.connection instanceof OwnPlaceConnectionAccess connection)) return false;
        if (connection.cosmos$awaitingTeleport() != kept.given) {
            Vec3 place = connection.cosmos$awaitingPositionFromClient();
            var with = SpaceShift.movedWith(player);
            if ((place == null || !place.equals(kept.place)) && (with == null || !with.crafts().contains(kept.craft))) return false;
            kept.given = connection.cosmos$awaitingTeleport();
            kept.place = place;
        }
        return !kept.taken || --kept.left > 0;
    }

    public static void taken(ServerPlayer player, int asking) {
        Kept kept = KEPT.get(player.getUUID());
        if (kept != null && kept.asking == asking) kept.taken = true;
    }
    public static void told(ServerPlayer player) {
        Kept kept = KEPT.get(player.getUUID());
        if (kept == null) return;
        var on = ((EntityMovementExtension) player).sable$getTrackingSubLevel();
        if (on != null && on.getUniqueId().equals(kept.craft) || kept.taken && ++kept.elsewhere >= ELSEWHERE) KEPT.remove(player.getUUID());
    }
    static void forget(ServerPlayer player) { KEPT.remove(player.getUUID()); }

    @Nullable public static UUID craft(ServerPlayer player) {
        UUID craft = ((PlayerFreezeExtension) player).sable$getFrozenToSubLevel();
        if (craft != null) return craft;
        Kept kept = player.isPassenger() ? null : KEPT.get(player.getUUID());
        return kept == null ? null : kept.craft;
    }
    @Nullable public static Vector3d spot(ServerPlayer player, UUID craft) {
        if (!craft.equals(craft(player))) return null;
        var anchor = ((PlayerFreezeExtension) player).sable$getFrozenToSubLevelAnchor();
        Kept kept = KEPT.get(player.getUUID());
        return anchor != null ? new Vector3d(anchor) : kept == null ? null : new Vector3d(kept.spot);
    }

    private CrewSetDown() {}
}
