package com.beyondthecosmos.mixin;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.ChunkSavePace;
import java.util.Queue;
import java.util.function.BooleanSupplier;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Two fixes to Minecraft's unloading of chunks, which saves each chunk as it unloads. */
@Mixin(ChunkMap.class)
abstract class ChunkUnloadLivelockMixin {
    @Shadow @Final private Queue<Runnable> unloadQueue;
    @Shadow @Final private ServerLevel level;
    @Unique private int cosmos$unloadsLeft;
    @Unique private boolean cosmos$counting, cosmos$toldWait, cosmos$forcing;
    @Unique private BooleanSupplier cosmos$hasTime;
    @Unique private long cosmos$forcedSince, cosmos$forcedBudget;

    @Inject(method = "processUnloads", at = @At(value = "INVOKE", target = "Ljava/util/Queue;size()I"), require = 0)
    private void cosmos$countQueuedUnloads(BooleanSupplier hasMoreTime, CallbackInfo info) {
        cosmos$unloadsLeft = unloadQueue.size();
        cosmos$counting = true;
        cosmos$hasTime = hasMoreTime;
        cosmos$forcing = false;
        cosmos$forcedBudget = ChunkSavePace.budgetNanos(cosmos$unloadsLeft - ChunkSavePace.MINECRAFTS_LINE);
    }

    @Redirect(method = "processUnloads", at = @At(value = "INVOKE", target = "Ljava/util/Queue;poll()Ljava/lang/Object;"), require = 0)
    private Object cosmos$onlyQueuedUnloads(Queue<Runnable> queue) {
        if (!cosmos$counting) return queue.poll();
        if (cosmos$unloadsLeft-- > 0) {
            if (cosmos$hasTime == null || cosmos$hasTime.getAsBoolean()) return queue.poll();
            long now = System.nanoTime();
            if (!cosmos$forcing) {
                cosmos$forcing = true;
                cosmos$forcedSince = now;
            }
            if (now - cosmos$forcedSince < cosmos$forcedBudget) return queue.poll();
            cosmos$counting = false;
            ChunkSavePace.held(unloadQueue.size() - ChunkSavePace.MINECRAFTS_LINE);
            return null;
        }
        cosmos$counting = false;
        if (!queue.isEmpty() && !cosmos$toldWait && !level.getServer().isRunning()) {
            cosmos$toldWait = true;
            BeyondTheCosmos.LOGGER.info("Saving {}: a chunk waits for the chunk generating beside it before it is saved",
                    level.dimension().location());
        }
        return null;
    }
}
