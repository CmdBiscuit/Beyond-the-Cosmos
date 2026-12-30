package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.compat.ShaderPackMars;
import com.beyondthecosmos.client.space.CalmSky;
import com.beyondthecosmos.client.space.EarthLocalTime;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Mars's sky as a shader pack sees it, and round Earth's sky by its own local time. */
@Mixin(ClientLevel.class)
abstract class ShaderPackMarsSkyMixin {
    public float getTimeOfDay(float partialTick) {
        if (CalmSky.steadyAngle()) return CalmSky.ANGLE;
        ClientLevel level = (ClientLevel) (Object) this;
        float mars = ShaderPackMars.timeOfDay(level, partialTick);
        if (!Float.isNaN(mars)) return mars;
        return EarthLocalTime.of(level, partialTick, level.dimensionType().timeOfDay(level.dayTime()));
    }

    @Inject(method="getSkyColor",at=@At("RETURN"),cancellable=true,require=0)
    private void cosmos$stormSky(Vec3 position, float partialTick, CallbackInfoReturnable<Vec3> result) {
        ClientLevel level = (ClientLevel) (Object) this;
        Vec3 storm = ShaderPackMars.stormSky(level, partialTick, result.getReturnValue());
        if (storm != null) result.setReturnValue(storm);
        if (CalmSky.blending()) {
            Vec3 now = result.getReturnValue(), calm = CalmSky.steadily(() -> level.getSkyColor(position, partialTick));
            result.setReturnValue(now.lerp(calm, CalmSky.amount()));
        }
    }

    @Inject(method="getCloudColor",at=@At("RETURN"),cancellable=true,require=0)
    private void cosmos$calmClouds(float partialTick, CallbackInfoReturnable<Vec3> result) {
        if (!CalmSky.blending()) return;
        ClientLevel level = (ClientLevel) (Object) this;
        Vec3 calm = CalmSky.steadily(() -> level.getCloudColor(partialTick));
        result.setReturnValue(result.getReturnValue().lerp(calm, CalmSky.amount()));
    }

    @Inject(method="getSkyDarken(F)F",at=@At("RETURN"),cancellable=true,require=0)
    private void cosmos$calmLight(float partialTick, CallbackInfoReturnable<Float> result) {
        if (!CalmSky.blending()) return;
        ClientLevel level = (ClientLevel) (Object) this;
        float calm = CalmSky.steadily(() -> level.getSkyDarken(partialTick));
        result.setReturnValue(CalmSky.light(result.getReturnValue(), calm));
    }

    @Inject(method="getStarBrightness",at=@At("RETURN"),cancellable=true,require=0)
    private void cosmos$calmStars(float partialTick, CallbackInfoReturnable<Float> result) {
        if (CalmSky.blending()) result.setReturnValue(result.getReturnValue() * CalmSky.shown());
    }
}
