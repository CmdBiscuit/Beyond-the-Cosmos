package com.beyondthecosmos.space.sable;

import dev.ryanhcode.sable.companion.SableCompanion;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.joml.Vector3d;

/** What counts as a fall for a player on a craft. */
public final class CraftFalls {
    private record On(UUID craft, Vector3d spot) {}
    private static final Map<UUID, On> LAST = new HashMap<>();

    public static void register() {
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> LAST.remove(event.getEntity().getUUID()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent event) -> LAST.clear());
    }

    public static double own(ServerPlayer player, double up) {
        var craft = SableCompanion.INSTANCE.getTrackingSubLevel(player);
        On now = craft == null ? null : new On(craft.getUniqueId(), craft.logicalPose().transformPositionInverse(new Vector3d(player.getX(), player.getY(), player.getZ())));
        On before = now == null ? LAST.remove(player.getUUID()) : LAST.put(player.getUUID(), now);
        if (now == null && before == null) return up;
        if (now == null || before == null || !now.craft.equals(before.craft)) return 0;
        return craft.logicalPose().transformNormal(new Vector3d(now.spot).sub(before.spot)).y;
    }

    private CraftFalls() {}
}
