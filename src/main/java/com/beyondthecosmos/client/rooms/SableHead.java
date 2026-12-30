package com.beyondthecosmos.client.rooms;

import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.client.space.sable.SableEva;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import java.util.UUID;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

public final class SableHead {
    public static final long NONE = Long.MIN_VALUE;

    public static long cell(LocalPlayer player) {
        Vec3 eye = player.getEyePosition();
        if (SableCompanion.INSTANCE.getContaining(player.level(), eye) != null) return BlockPos.containing(eye).asLong();
        if (!(SubLevelContainer.getContainer(player.level()) instanceof ClientSubLevelContainer crafts)) return NONE;
        UUID id = SableCrew.heldCraft();
        Vec3 feet = id == null ? null : SableCrew.heldSpot();
        Vec3 up = feet == null ? new Vec3(0, 1, 0) : SableCrew.heldUp();
        if (feet == null) {
            id = SableEva.keptBy(player);
            feet = id == null ? null : SableEva.keptSpot(player);
        }
        if (id != null && feet != null && crafts.getSubLevel(id) instanceof ClientSubLevel held && !held.isRemoved())
            return BlockPos.containing(feet.add(up.scale(player.getEyeHeight()))).asLong();
        var on = SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player);
        if (on != null && crafts.getSubLevel(on.getUniqueId()) instanceof ClientSubLevel craft && !craft.isRemoved()
                && craft.boundingBox().toMojang().inflate(1).contains(eye))
            return BlockPos.containing(craft.logicalPose().transformPositionInverse(eye)).asLong();
        for (ClientSubLevel craft : crafts.getAllSubLevels())
            if (!craft.isRemoved() && craft.boundingBox().toMojang().inflate(0.5).contains(eye))
                return BlockPos.containing(craft.logicalPose().transformPositionInverse(eye)).asLong();
        return NONE;
    }

    private SableHead() {}
}
