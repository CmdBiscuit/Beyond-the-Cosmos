package com.beyondthecosmos.mixin;

import com.beyondthecosmos.client.space.sable.CabinView;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Aboard a craft that has just crossed the edge of space. */
@Mixin(Camera.class)
public abstract class CabinViewMixin {
    @Unique private static final boolean COSMOS$SABLE = ModList.get().isLoaded("sable");
    @Shadow private Vec3 position;
    @Shadow protected abstract void setPosition(double x, double y, double z);

    @Inject(method = "setup", at = @At("TAIL"))
    private void cosmos$goOnInTheCabin(BlockGetter level, Entity entity, boolean detached, boolean mirrored, float partial, CallbackInfo info) {
        if (!COSMOS$SABLE || detached || !(entity instanceof LocalPlayer player) || (Object) this != Minecraft.getInstance().gameRenderer.getMainCamera()) return;
        Vec3 to = CabinView.place(player, position, partial);
        if (to != null) setPosition(to.x, to.y, to.z);
    }
}
