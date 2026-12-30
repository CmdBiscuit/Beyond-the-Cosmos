package com.beyondthecosmos.space.sable;

import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4d;
import org.joml.Vector3d;

/** A craft coming down fast meets the ground instead of going through it. */
public final class CraftContact {
    private static final double FAST = 0.4;
    private static final double INTO = 0.05;

    public static void register() { NeoForge.EVENT_BUS.addListener(CraftContact::step); }

    private static void step(ForgeSablePrePhysicsTickEvent event) {
        var system = event.getPhysicsSystem();
        var level = system.getLevel();
        var crafts = SubLevelContainer.getContainer(level);
        if (crafts == null) return;
        double time = event.getTimeStep();
        for (ServerSubLevel craft : crafts.getAllSubLevels()) {
            if (craft.isRemoved()) continue;
            var handle = system.getPhysicsHandle(craft);
            if (handle == null || !handle.isValid()) continue;
            double fall = handle.getLinearVelocity(new Vector3d()).y, down = fall * time;
            if (down > -FAST) continue;
            AABB bounds = bounds(craft);
            if (bounds == null || clearOfBlocks(level, bounds.minY + down, bounds.maxY)) continue;
            if (level.getBlockCollisions(null, new AABB(bounds.minX, bounds.minY - 0.1, bounds.minZ, bounds.maxX, bounds.minY + 0.1, bounds.maxZ)).iterator().hasNext()) {
                handle.addLinearAndAngularVelocity(new Vector3d(0, -fall, 0), new Vector3d());
                continue;
            }
            List<VoxelShape> under = new ArrayList<>();
            for (VoxelShape shape : level.getBlockCollisions(null, bounds.expandTowards(0, down, 0))) under.add(shape);
            if (under.isEmpty()) continue;
            double free = Shapes.collide(Direction.Axis.Y, bounds, under, down);
            if (free - down > 1.0E-4) handle.addLinearAndAngularVelocity(new Vector3d(0, (free - INTO - down) / time, 0), new Vector3d());
        }
    }

    static boolean clearOfBlocks(Level level, double lowest, double highest) {
        return lowest >= level.getMaxBuildHeight() + 1 || highest <= level.getMinBuildHeight() - 1;
    }

    @Nullable
    private static AABB bounds(ServerSubLevel craft) {
        var blocks = craft.getPlot().getBoundingBox();
        if (blocks == null) return null;
        var bounds = new BoundingBox3d();
        bounds.set(blocks.minX(), blocks.minY(), blocks.minZ(), blocks.maxX() + 1.0, blocks.maxY() + 1.0, blocks.maxZ() + 1.0);
        bounds.transform(craft.logicalPose(), new Matrix4d(), bounds);
        return bounds.toMojang().deflate(0.02);
    }

    private CraftContact() {}
}
