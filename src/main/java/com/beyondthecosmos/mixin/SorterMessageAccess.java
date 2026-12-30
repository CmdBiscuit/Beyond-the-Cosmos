package com.beyondthecosmos.mixin;

import java.util.function.Function;
import java.util.function.IntSupplier;
import net.minecraft.server.level.ChunkTaskPriorityQueueSorter;
import net.minecraft.util.Unit;
import net.minecraft.util.thread.ProcessorHandle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The work a message to Minecraft's chunk task sorter carries, and its chunk's level. */
@Mixin(ChunkTaskPriorityQueueSorter.Message.class)
public interface SorterMessageAccess {
    @Accessor("task")
    Function<ProcessorHandle<Unit>, ?> cosmos$task();

    @Accessor("level")
    IntSupplier cosmos$level();
}
