package com.beyondthecosmos.spacecraft;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.gameevent.GameEvent;

/** Places the full-size visual model on a clear surface. */
public final class PathfinderItem extends Item {
    public PathfinderItem(Properties properties) { super(properties); }

    @Override public InteractionResult useOn(UseOnContext context) {
        var level = context.getLevel();
        var player = context.getPlayer();
        if (player == null || context.getClickedFace() != Direction.UP) return InteractionResult.FAIL;
        var craft = SpacecraftContent.PATHFINDER.get().create(level);
        if (craft == null) return InteractionResult.FAIL;
        var hit = context.getClickLocation();
        float yaw = Math.round(player.getYRot() / 90f) * 90f;
        craft.moveTo(hit.x, hit.y, hit.z, yaw, 0);
        var bounds = craft.getBoundingBox();
        if (bounds.maxY > level.getMaxBuildHeight() || bounds.minY < level.getMinBuildHeight()
                || !level.getWorldBorder().isWithinBounds(bounds)
                || !level.noCollision(craft, bounds.deflate(0.001))
                || !level.getEntitiesOfClass(PathfinderEntity.class, bounds).isEmpty()) {
            if (!level.isClientSide) player.displayClientMessage(
                    Component.translatable("message.beyondthecosmos.pathfinder_space"), true);
            return InteractionResult.FAIL;
        }
        if (!level.isClientSide) {
            if (!level.addFreshEntity(craft)) return InteractionResult.FAIL;
            context.getItemInHand().consume(1, player);
            level.gameEvent(player, GameEvent.ENTITY_PLACE, hit);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
