package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.EarthLocalDay;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.PhantomSpawner;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Phantoms come out by the players' own night on round Earth. */
@Mixin(PhantomSpawner.class)
abstract class LocalDayPhantomsMixin {
    @WrapOperation(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/server/level/ServerLevel;getSkyDarken()I"))
    private int cosmos$darkestOverPlayers(ServerLevel level, Operation<Integer> skyDarken) {
        if (!EarthLocalDay.applies(level)) return skyDarken.call(level);
        int darkest = 0;
        for (ServerPlayer player : level.players()) {
            if (!player.isSpectator()) darkest = Math.max(darkest, EarthLocalDay.skyDarken(level, player.blockPosition()));
        }
        return darkest;
    }
}
