package com.beyondthecosmos.mixin;

import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** What Sable keeps of a craft in the player's game for drawing it this tick. */
@Mixin(value = ClientSubLevel.class, remap = false)
public interface ShiftedCraftAccess {
    @Accessor("renderPose") Pose3d cosmos$renderPose();
    @Accessor("lastBoundsCenter") Vector3d cosmos$lastBoundsCenter();
}
