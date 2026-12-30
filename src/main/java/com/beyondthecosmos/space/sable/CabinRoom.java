package com.beyondthecosmos.space.sable;

import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.mixinhelpers.CanFallAtleastHelper;
import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Whether one aboard a craft has room for a pose in it. */
public final class CabinRoom {
    private static final double FLOOR = 0.1;

    @Nullable public static Boolean fits(Player player, AABB box) {
        if (!(SableCompanion.INSTANCE.getTrackingSubLevel(player) instanceof SubLevel craft) || craft.isRemoved()) return null;
        Vec3 spot = craft.logicalPose().transformPositionInverse(player.position());
        Vec3 carried = craft.lastPose().transformPosition(spot).subtract(player.position());
        AABB off = new AABB(box.minX, box.minY + FLOOR, box.minZ, box.maxX, box.maxY, box.maxZ);
        return CanFallAtleastHelper.canFallAtleastWithSubLevels(player.level(), off.move(carried)) == null
                || CanFallAtleastHelper.canFallAtleastWithSubLevels(player.level(), off) == null;
    }

    private CabinRoom() {}
}