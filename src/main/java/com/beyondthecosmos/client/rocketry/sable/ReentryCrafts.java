package com.beyondthecosmos.client.rocketry.sable;

import com.beyondthecosmos.client.rocketry.ReentryEffects;
import com.beyondthecosmos.space.AeroShape;
import com.beyondthecosmos.space.CraftClock;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientLevel;
import org.joml.Matrix4d;
import org.joml.Vector3d;

/** The crafts of the player's world as ReentryEffects takes them. */
public final class ReentryCrafts {
    public static void each(ClientLevel level, float partial, Consumer<ReentryEffects.Body> out) {
        var container = SubLevelContainer.getContainer(level);
        if (container == null) return;
        var state = container.getInterpolation();
        double ticks = Double.NaN;
        if (state != null) {
            var world = level.dimension();
            ticks = CraftClock.gameTime(world, state.mostRecentInterpolationTick) - CraftClock.gameTime(world, state.lastInterpolationTick);
        }
        for (ClientSubLevel craft : container.getAllSubLevels()) {
            if (craft.isRemoved()) continue;
            var pose = craft.renderPose(partial);
            Matrix4d toWorld = pose.bakeIntoMatrix(new Matrix4d());
            var from = craft.lastPose().position();
            var to = craft.logicalPose().position();
            double over = Double.isFinite(ticks) && ticks >= 0.25 ? ticks / 20 : 0.05;
            Vector3d velocity = new Vector3d(to).sub(from).div(over);
            var bounds = craft.getPlot().getBoundingBox();
            Vector3d middle = new Vector3d((bounds.minX() + bounds.maxX() + 1) / 2.0, (bounds.minY() + bounds.maxY() + 1) / 2.0, (bounds.minZ() + bounds.maxZ() + 1) / 2.0);
            String stamp = bounds.minX() + "," + bounds.minY() + "," + bounds.minZ() + "," + bounds.maxX() + "," + bounds.maxY() + "," + bounds.maxZ();
            out.accept(new ReentryEffects.Body(craft.getUniqueId(), toWorld, velocity, middle,
                    () -> AeroShape.boxes(level, bounds.minX(), bounds.minY(), bounds.minZ(), bounds.maxX(), bounds.maxY(), bounds.maxZ()), stamp));
        }
    }
    private ReentryCrafts() {}
}
