package com.beyondthecosmos.space.sable;

import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Sable's server carries a player it tracks by a craft along with that craft each tick. */
public final class StaleCraftTracking {
    static final double REACH = 1_024;
    public static int letGo;

    public static void register() {
        NeoForge.EVENT_BUS.addListener(StaleCraftTracking::changedWorld);
        NeoForge.EVENT_BUS.addListener(StaleCraftTracking::beforeTick);
        NeoForge.EVENT_BUS.addListener(StaleCraftTracking::beforeMove);
    }

    private static void changedWorld(PlayerEvent.PlayerChangedDimensionEvent event) { if (event.getEntity() instanceof ServerPlayer player) check(player); }
    private static void beforeTick(EntityTickEvent.Pre event) { if (event.getEntity() instanceof ServerPlayer player) check(player); }
    private static void beforeMove(PlayerTickEvent.Pre event) { if (event.getEntity() instanceof ServerPlayer player) check(player); }

    public static void check(ServerPlayer player) {
        var tracking = (EntityMovementExtension) player;
        SubLevel craft = tracking.sable$getTrackingSubLevel();
        if (craft == null || !craft.isRemoved() && craft.getLevel() == player.level() && apart(craft.boundingBox(), player.position()) <= REACH) return;
        tracking.sable$setTrackingSubLevel(null);
        letGo++;
    }

    static double apart(BoundingBox3dc box, Vec3 at) {
        double dx = Math.max(0, Math.max(box.minX() - at.x, at.x - box.maxX()));
        double dy = Math.max(0, Math.max(box.minY() - at.y, at.y - box.maxY()));
        double dz = Math.max(0, Math.max(box.minZ() - at.z, at.z - box.maxZ()));
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private StaleCraftTracking() {}
}
