package com.beyondthecosmos.mixin;

import com.beyondthecosmos.world.MoonFluids;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Io's lava lakes and Europa's ocean. */
@Mixin(NoiseBasedChunkGenerator.class)
abstract class MoonFluidsMixin {
    @Inject(method = "createFluidPicker", at = @At("HEAD"), cancellable = true)
    private static void cosmos$moonFluids(NoiseGeneratorSettings settings, CallbackInfoReturnable<Aquifer.FluidPicker> callback) {
        Aquifer.FluidPicker picker = MoonFluids.picker(settings);
        if (picker != null) callback.setReturnValue(picker);
    }
}
