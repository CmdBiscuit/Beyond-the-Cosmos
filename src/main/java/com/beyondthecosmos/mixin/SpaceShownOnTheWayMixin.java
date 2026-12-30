package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.CelestialBodies;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.LevelLoadStatusManager;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.SectionPos;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelLoadStatusManager.class)
abstract class SpaceShownOnTheWayMixin {
    @Unique private static final int RUNNING = 3;
    @Shadow @Final private LocalPlayer player;
    @Shadow @Final private ClientLevel level;
    @Unique private long cosmos$section;
    @Unique private int cosmos$wentOn = -1;

    @ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/LevelRenderer;isSectionCompiled(Lnet/minecraft/core/BlockPos;)Z"), require = 0)
    private boolean cosmos$onTheWay(boolean built) {
        if (built || !level.dimension().equals(CelestialBodies.SPACE)) return built;
        long section = SectionPos.asLong(player.blockPosition());
        cosmos$wentOn = cosmos$wentOn >= 0 && section != cosmos$section ? cosmos$wentOn + 1 : 0;
        cosmos$section = section;
        return cosmos$wentOn >= RUNNING;
    }
}