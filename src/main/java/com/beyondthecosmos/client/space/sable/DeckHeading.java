package com.beyondthecosmos.client.space.sable;

import com.beyondthecosmos.client.space.SpaceFrameCamera;
import com.beyondthecosmos.client.suit.SuitFlight;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;

/** The way W takes a player standing on a craft, along the face of it they stand on. */
final class DeckHeading {
    private static final double STRAIGHT = 0.003;

    static Vec3 ahead(LocalPlayer player, Pose3dc pose, Direction face) {
        if (SuitFlight.uprightTo(face)) {
            double yaw = Math.toRadians(SuitFlight.deckYaw());
            return SableCrew.fromFace(new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)), face);
        }
        Vec3 n = SableGravity.normal(face), look = pose.transformNormalInverse(player.getLookAngle());
        double down = -look.dot(n);
        Vec3 along = look.add(n.scale(down));
        if (along.lengthSqr() < STRAIGHT) {
            Vec3 top = pose.transformNormalInverse(SuitFlight.rules() ? SuitFlight.above() : SpaceFrameCamera.top(player));
            along = top.subtract(n.scale(top.dot(n))).scale(down < 0 ? -1 : 1);
        }
        return along.normalize();
    }

    private DeckHeading() {}
}