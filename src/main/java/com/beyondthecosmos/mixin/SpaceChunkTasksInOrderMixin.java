package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.SpaceChunkWork;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ChunkTaskPriorityQueueSorter;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Unit;
import net.minecraft.util.thread.BlockableEventLoop;
import net.minecraft.util.thread.ProcessorHandle;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ChunkMap.class)
abstract class SpaceChunkTasksInOrderMixin {
    @Shadow @Final private ServerLevel level;
    @Shadow @Final private BlockableEventLoop<Runnable> mainThreadExecutor;
    @Unique private static final ProcessorHandle<Unit> COSMOS$DONE = ProcessorHandle.of("space chunk work done", done -> {});

    @WrapOperation(method = "<init>", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/level/ChunkTaskPriorityQueueSorter;getProcessor(Lnet/minecraft/util/thread/ProcessorHandle;Z)Lnet/minecraft/util/thread/ProcessorHandle;"))
    private ProcessorHandle<?> cosmos$spaceWorkInTurn(ChunkTaskPriorityQueueSorter sorter, ProcessorHandle<?> handle, boolean flush,
            Operation<ProcessorHandle<?>> original) {
        ProcessorHandle<?> sorted = original.call(sorter, handle, flush);
        if (!"main".equals(handle.name()) || !level.dimension().equals(CelestialBodies.SPACE)) return sorted;
        var work = new SpaceChunkWork(mainThreadExecutor);
        SpaceChunkWork.space = work;
        return ProcessorHandle.<ChunkTaskPriorityQueueSorter.Message<Runnable>>of("main, in turn", message -> {
            var access = (SorterMessageAccess) (Object) message;
            work.tell((Runnable) access.cosmos$task().apply(COSMOS$DONE), access.cosmos$level().getAsInt());
        });
    }
}
