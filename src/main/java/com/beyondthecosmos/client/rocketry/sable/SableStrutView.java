package com.beyondthecosmos.client.rocketry.sable;

import com.beyondthecosmos.rocketry.LandingStrutBlockEntity;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.mixinterface.clip_overwrite.ClipContextExtension;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Vector3d;

/** What landing legs' look, screen and instruments need from Sable, in the game. */
public final class SableStrutView {
    @Nullable public static List<LandingStrutBlockEntity> legs(Level level, BlockPos pos) {
        if (!(SableCompanion.INSTANCE.getContainingClient(pos) instanceof ClientSubLevel craft)) return null;
        var bounds = craft.getPlot().getBoundingBox();
        List<LandingStrutBlockEntity> legs = new ArrayList<>();
        for (int cx = bounds.minX() >> 4; cx <= bounds.maxX() >> 4; cx++) for (int cz = bounds.minZ() >> 4; cz <= bounds.maxZ() >> 4; cz++) {
            var chunk = level.getChunkSource().getChunk(cx, cz, false);
            if (chunk == null) continue;
            for (BlockEntity entity : chunk.getBlockEntities().values()) {
                BlockPos at = entity.getBlockPos();
                if (entity instanceof LandingStrutBlockEntity leg && at.getX() >= bounds.minX() && at.getX() <= bounds.maxX() && at.getY() >= bounds.minY()
                        && at.getY() <= bounds.maxY() && at.getZ() >= bounds.minZ() && at.getZ() <= bounds.maxZ()) legs.add(leg);
            }
        }
        return legs;
    }

    public static double ground(Level level, LandingStrutBlockEntity leg, double most, float partialTick, double degrees) {
        ClientSubLevel craft = SableCompanion.INSTANCE.getContainingClient(leg.getBlockPos()) instanceof ClientSubLevel on ? on : null;
        var pose = craft == null ? null : craft.renderPose(partialTick);
        Vec3 way = leg.axis(degrees);
        Vector3d axisLocal = new Vector3d(way.x, way.y, way.z);
        Vector3d axis = pose == null ? new Vector3d(axisLocal) : new Quaterniond(pose.orientation()).transform(new Vector3d(axisLocal));
        Vec3 face = leg.root();
        Vec3[] across = leg.across();
        Vector3d u = new Vector3d(across[0].x, across[0].y, across[0].z), w = new Vector3d(across[1].x, across[1].y, across[1].z);
        double r = leg.size().pad * 0.7, best = most;
        double[][] offsets = {{0, 0}, {r, r}, {r, -r}, {-r, r}, {-r, -r}};
        for (double[] o : offsets) {
            Vector3d start = new Vector3d(face.x, face.y, face.z).fma(o[0], u).fma(o[1], w);
            double inside = craft == null ? -(leg.leavesOwnBlock(new Vec3(start.x, start.y, start.z), way) + 0.001) : 0.05;
            if (-inside >= best) continue;
            Vector3d fromLocal = new Vector3d(start).fma(-inside, axisLocal);
            Vector3d from = pose == null ? fromLocal : pose.transformPosition(new Vector3d(fromLocal));
            Vector3d to = new Vector3d(from).fma(best + inside, axis);
            ClipContext context = new ClipContext(new Vec3(from.x, from.y, from.z), new Vec3(to.x, to.y, to.z), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, CollisionContext.empty());
            if (craft != null) ((ClipContextExtension) (Object) context).sable$setIgnoredSubLevel(craft);
            BlockHitResult hit = level.clip(context);
            if (hit.getType() == HitResult.Type.MISS) continue;
            Vec3 spot = hit.getLocation();
            Vector3d at = new Vector3d(spot.x, spot.y, spot.z);
            Vector3d normal = new Vector3d(hit.getDirection().getStepX(), hit.getDirection().getStepY(), hit.getDirection().getStepZ());
            if (SableCompanion.INSTANCE.getContainingClient(spot.x, spot.z) instanceof ClientSubLevel other && other != craft) {
                var otherPose = other.renderPose(partialTick);
                at = otherPose.transformPosition(at);
                new Quaterniond(otherPose.orientation()).transform(normal);
            }
            if (-normal.dot(axis) < 0.2) continue;
            best = Math.min(best, Math.max(0, new Vector3d(at).sub(from).dot(axis) - inside));
        }
        return best;
    }

    private SableStrutView() {}
}
