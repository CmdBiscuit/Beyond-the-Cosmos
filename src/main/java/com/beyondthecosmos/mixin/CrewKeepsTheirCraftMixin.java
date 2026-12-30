package com.beyondthecosmos.mixin;

import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.sable.CraftTracking;
import com.beyondthecosmos.space.sable.CrewSetDown;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import dev.ryanhcode.sable.sublevel.system.SubLevelTrackingSystem;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.joml.Vector3dc;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SubLevelTrackingSystem.class, remap = false)
abstract class CrewKeepsTheirCraftMixin {
    @Inject(method = "shouldLoad", at = @At("HEAD"), cancellable = true, require = 0)
    private void cosmos$crewKeepsIt(Player player, Vector3dc position, CallbackInfoReturnable<Boolean> callback) {
        var aboard = SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player);
        if (aboard != null && aboard.logicalPose().position().distanceSquared(position) < 1.0E-6) {
            callback.setReturnValue(true);
            return;
        }
        if (!(player instanceof ServerPlayer server)) return;
        if (cosmos$at(server, DeckSpot.craft(server), position)
                || cosmos$at(server, CrewSetDown.craft(server), position)
                || CraftTracking.keptAfterMove(server, position)) callback.setReturnValue(true);
    }
    @Unique
    private static boolean cosmos$at(ServerPlayer player, UUID craft, Vector3dc position) {
        var crafts = craft == null ? null : SubLevelContainer.getContainer(player.serverLevel());
        var there = crafts == null ? null : crafts.getSubLevel(craft);
        return there != null && there.logicalPose().position().distanceSquared(position) < 1.0E-6;
    }

    @Inject(method = "onSubLevelRemoved", at = @At("HEAD"), require = 0)
    private void cosmos$sayIfJustMoved(SubLevel craft, SubLevelRemovalReason why,
            CallbackInfo callback) {
        CraftTracking.removed(craft, why);
    }
}
