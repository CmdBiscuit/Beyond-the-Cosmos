package com.beyondthecosmos.client.space;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.SpaceEnvironment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import org.jetbrains.annotations.Nullable;

public final class SpaceSectionGrid {
    public static int distance(@Nullable ClientLevel level, int distance) {
        return level != null && level.dimension().equals(CelestialBodies.SPACE) ? Math.min(distance, SpaceEnvironment.SPACE_VIEW_DISTANCE) : distance;
    }

    public static int vertical(int gridDistance) {
        return Math.max(gridDistance, Minecraft.getInstance().options.getEffectiveRenderDistance());
    }

    private SpaceSectionGrid() {}
}
