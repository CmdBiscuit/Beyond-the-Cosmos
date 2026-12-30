package com.beyondthecosmos.mixin;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Minecraft's renderer of worlds. */
@Mixin(Minecraft.class)
public interface HeldWorldMinecraftAccess {
    @Mutable @Accessor("levelRenderer") void cosmos$setLevelRenderer(LevelRenderer renderer);
}
