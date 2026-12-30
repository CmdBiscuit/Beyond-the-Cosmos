package com.beyondthecosmos.flywheelmixin;

import com.beyondthecosmos.client.compat.FlywheelSpaceSun;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** As Flywheel reads one of its shaders' sources. */
@Pseudo
@Mixin(targets = "dev.engine_room.flywheel.backend.glsl.ShaderSources$SourceFinder", remap = false)
abstract class FlywheelShaderSourceMixin {
    @ModifyArg(method = "readResource", at = @At(value = "INVOKE", target = "Ldev/engine_room/flywheel/backend/glsl/SourceFile;parse(Ljava/util/function/Function;Lnet/minecraft/resources/ResourceLocation;Ljava/lang/String;)Ldev/engine_room/flywheel/backend/glsl/LoadResult;", remap = false),
            index = 2, require = 0, remap = false)
    private String cosmos$spaceSunlight(Function<?, ?> find, ResourceLocation name, String source) {
        return FlywheelSpaceSun.patch(name, source);
    }
}
