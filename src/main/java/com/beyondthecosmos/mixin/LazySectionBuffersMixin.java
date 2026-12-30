package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.space.LazySectionBuffers;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.stream.Collector;
import java.util.stream.Stream;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** A chunk section's five vertex buffers are made without their graphics objects. */
@Mixin(SectionRenderDispatcher.RenderSection.class)
abstract class LazySectionBuffersMixin {
    @WrapOperation(method="<init>",at=@At(value="INVOKE",target="Ljava/util/stream/Stream;collect(Ljava/util/stream/Collector;)Ljava/lang/Object;"),require=0)
    private Object cosmos$buffersLater(Stream<?> layers, Collector<?, ?, ?> collector, Operation<Object> collect) {
        LazySectionBuffers.making = true;
        try {
            return collect.call(layers, collector);
        } finally {
            LazySectionBuffers.making = false;
        }
    }
}
