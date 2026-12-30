package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.EarthLocalDay;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;

/** On round Earth the light a place gets from the sky. */
@Mixin(ServerLevel.class)
abstract class LocalDayServerLevelMixin {
    public int getMaxLocalRawBrightness(BlockPos pos) {
        ServerLevel level = (ServerLevel) (Object) this;
        return level.getMaxLocalRawBrightness(pos, EarthLocalDay.skyDarken(level, pos));
    }
}
