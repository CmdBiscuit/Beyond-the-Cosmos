package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.CelestialBodies;
import dev.ryanhcode.sable.SableConfig;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** A craft in space is never taken away for how high or low it is. */
@Mixin(value = ServerSubLevel.class, remap = false)
abstract class SpaceCraftsHaveNoHeightLimitMixin {
    @Redirect(method = "tick", at = @At(value = "INVOKE", target = "Lnet/neoforged/neoforge/common/ModConfigSpec$DoubleValue;getAsDouble()D"),
            require = 0)
    private double cosmos$noHeightLimitInSpace(ModConfigSpec.DoubleValue setting) {
        if (((ServerSubLevel) (Object) this).getLevel().dimension().equals(CelestialBodies.SPACE)) {
            if (setting == SableConfig.SUB_LEVEL_REMOVE_MIN) return Double.NEGATIVE_INFINITY;
            if (setting == SableConfig.SUB_LEVEL_REMOVE_MAX) return Double.POSITIVE_INFINITY;
        }
        return setting.getAsDouble();
    }
}
