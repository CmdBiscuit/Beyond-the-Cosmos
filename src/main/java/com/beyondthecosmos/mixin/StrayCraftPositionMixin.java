package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.space.sable.SableShift;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.network.client.SubLevelSnapshotInterpolator;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.joml.Vector3d;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SubLevelSnapshotInterpolator.class, remap = false)
abstract class StrayCraftPositionMixin {
    @Unique private static final double FAR = 200;
    @Shadow @Final public ObjectArrayList<SubLevelSnapshotInterpolator.Snapshot> buffer;
    @Unique private SubLevelSnapshotInterpolator.Snapshot cosmos$doubtful;

    @Inject(method = "receiveSnapshot", at = @At("HEAD"), cancellable = true, require = 0)
    private void cosmos$dropStray(int gameTick, Pose3dc data, CallbackInfo callback, @Local(argsOnly = true) LocalRef<Pose3dc> place) {
        synchronized (buffer) {
            data = SableShift.late((SubLevelSnapshotInterpolator) (Object) this, gameTick, data);
            place.set(data);
            if (buffer.isEmpty()) return;
            var newest = buffer.getLast();
            if (gameTick < newest.gameTick()) {
                callback.cancel();
                return;
            }
            Vector3d pace = buffer.size() < 2 ? new Vector3d() : pace(buffer.get(buffer.size() - 2), newest);
            data = SableShift.early((SubLevelSnapshotInterpolator) (Object) this, gameTick, data, newest, pace);
            place.set(data);
            if (near(gameTick, data, newest, pace)) {
                cosmos$doubtful = null;
                return;
            }
            var doubtful = cosmos$doubtful;
            if (doubtful != null && gameTick > doubtful.gameTick() && (near(gameTick, data, doubtful, pace)
                    || near(gameTick, data, doubtful, pace(newest, doubtful)) || near(gameTick, data, doubtful, new Vector3d()))) {
                buffer.add(doubtful);
                cosmos$doubtful = null;
                return;
            }
            cosmos$doubtful = new SubLevelSnapshotInterpolator.Snapshot(gameTick, data);
            callback.cancel();
        }
    }

    @Unique
    private static Vector3d pace(SubLevelSnapshotInterpolator.Snapshot from, SubLevelSnapshotInterpolator.Snapshot to) {
        int ticks = to.gameTick() - from.gameTick();
        return ticks <= 0 ? new Vector3d() : new Vector3d(to.pose().position()).sub(from.pose().position()).div(ticks);
    }

    @Unique
    private static boolean near(int gameTick, Pose3dc pose, SubLevelSnapshotInterpolator.Snapshot than, Vector3d pace) {
        int ticks = Math.max(1, gameTick - than.gameTick());
        return pose.position().distance(new Vector3d(pace).mul(ticks).add(than.pose().position())) <= FAR * ticks;
    }
}
