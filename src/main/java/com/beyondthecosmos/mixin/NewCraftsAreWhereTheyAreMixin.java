package com.beyondthecosmos.mixin;

import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.companion.math.BoundingBox3i;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A craft is where it is from the moment it is made. */
@Mixin(value = SubLevel.class, remap = false)
abstract class NewCraftsAreWhereTheyAreMixin {
    @Unique private boolean cosmos$placed;

    @Inject(method = "boundingBox", at = @At("HEAD"), require = 0)
    private void cosmos$whereItIs(CallbackInfoReturnable<BoundingBox3dc> callback) {
        if (cosmos$placed) return;
        SubLevel craft = (SubLevel) (Object) this;
        if (!(craft instanceof ServerSubLevel)) return;
        var blocks = craft.getPlot().getBoundingBox();
        if (blocks == null || blocks == BoundingBox3i.EMPTY || blocks.volume() <= 0) return;
        craft.updateBoundingBox();
        craft.forceUpdateGlobalBounds();
    }

    @Inject(method = "tick", at = @At("HEAD"), require = 0)
    private void cosmos$ticked(CallbackInfo callback) {
        cosmos$placed = true;
    }
}
