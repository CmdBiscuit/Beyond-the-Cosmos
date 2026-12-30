package com.beyondthecosmos.client.space;

import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.EarthLocalDay;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Round Earth's time of day in the player's game: the real Sun's, over where they are. */
public final class EarthLocalTime {
    public static float of(ClientLevel level, float partialTick, float clock) {
        if (!EarthLocalDay.applies(level)) return clock;
        var game = Minecraft.getInstance();
        if (game.level != level) return clock;
        long tick = level.getGameTime();
        if (tick == cachedTick && partialTick == cachedPartial && level == cachedLevel) return cachedAngle;
        var camera = game.gameRenderer.getMainCamera();
        Vec3 eye = camera.isInitialized() ? camera.getPosition() : game.player != null ? game.player.getEyePosition(partialTick) : null;
        if (eye == null) return clock;
        double reach = ShaderPacks.inUse()
                ? Math.max(0.05, Math.cos(Math.toRadians(ShaderPacks.sunPathRotation()))) : 1;
        cachedTick = tick;
        cachedPartial = partialTick;
        cachedLevel = level;
        cachedAngle = (float) EarthLocalDay.timeOfDay(eye.x, eye.y, eye.z, SpaceClock.drawn(level, partialTick), reach);
        return cachedAngle;
    }
    private static long cachedTick = Long.MIN_VALUE;
    private static float cachedPartial = Float.NaN, cachedAngle;
    @Nullable private static ClientLevel cachedLevel;

    private EarthLocalTime() {}
}
