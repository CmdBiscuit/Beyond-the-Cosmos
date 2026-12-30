package com.beyondthecosmos.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** The world an entity is in. */
@Mixin(Entity.class)
public interface HeldWorldEntityAccess {
    @Invoker("setLevel") void cosmos$setLevel(Level level);
}
