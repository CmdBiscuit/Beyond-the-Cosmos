package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.suit.SuitFlight;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.SpaceFrame;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.jetbrains.annotations.Nullable;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class SpaceFrameCamera {
    private static final double FOLLOW_SECONDS = 0.15;
    @Nullable private static LocalPlayer tracked;
    @Nullable private static CelestialBody.SurfaceFrame shown;
    private static double localYaw, localPitch;
    private static float lastYaw, lastPitch;
    private static Vec3 lastPosition = Vec3.ZERO;
    private static long lastNanos;

    @Nullable public static CelestialBody.SurfaceFrame frameAt(Vec3 position, double time) {
        Vec3 place = SpaceFrame.toTrue(position, time);
        for (var body : CelestialBodies.ALL) {
            double weight = body.carryWeight(place, time);
            if (weight <= 0) continue;
            return SPACE_AXES.interpolate(body.frameOver(place, time), weight);
        }
        return null;
    }
    private static final CelestialBody.SurfaceFrame SPACE_AXES = new CelestialBody.SurfaceFrame(new Vec3(1, 0, 0), new Vec3(0, 1, 0), new Vec3(0, 0, 1));

    public static boolean active() { return shown != null; }
    public static Vec3 top(LocalPlayer player) {
        if (shown == null || tracked != player) return player.getUpVector(1);
        double yaw = Math.toRadians(localYaw), pitch = Math.toRadians(localPitch);
        return shown.toSpace(new Vec3(-Math.sin(yaw) * Math.sin(pitch), Math.cos(pitch), Math.cos(yaw) * Math.sin(pitch)));
    }
    static void shifted(Vec3 by) { lastPosition = lastPosition.add(by); }

    @SubscribeEvent(priority = EventPriority.HIGH) public static void angles(ViewportEvent.ComputeCameraAngles event) {
        var game = Minecraft.getInstance();
        var player = game.player;
        if (SuitFlight.rules()) {
            tracked = null; shown = null;
            return;
        }
        CelestialBody.SurfaceFrame frame = player == null || game.level == null || !game.level.dimension().equals(CelestialBodies.SPACE)
                || player.isPassenger() ? null : frameAt(player.getEyePosition((float) event.getPartialTick()), SpaceClock.drawn(game.level, (float) event.getPartialTick()));
        if (frame == null) {
            tracked = null; shown = null;
            return;
        }
        long now = System.nanoTime();
        Vec3 position = player.position();
        boolean fresh = tracked != player || shown == null || position.distanceToSqr(lastPosition) > 16;
        if (fresh) {
            shown = frame;
            Vec3 look = frame.toSurface(player.getViewVector(1));
            localPitch = -Math.toDegrees(Math.asin(Mth.clamp(look.y, -1, 1)));
            localYaw = Math.toDegrees(Math.atan2(-look.x, look.z));
        } else {
            localYaw += Mth.wrapDegrees(player.getYRot() - lastYaw);
            localPitch = Mth.clamp(localPitch + player.getXRot() - lastPitch, -90, 90);
            double dot = shown.up().dot(frame.up()) + shown.east().dot(frame.east()) + shown.north().dot(frame.north());
            double seconds = Math.min(0.25, (now - lastNanos) / 1e9);
            shown = dot > 2.999 ? frame : shown.interpolate(frame, 1 - Math.exp(-seconds / FOLLOW_SECONDS));
        }
        tracked = player;
        lastNanos = now;
        lastPosition = position;
        double yaw = Math.toRadians(localYaw), pitch = Math.toRadians(localPitch);
        Vec3 forward = shown.toSpace(new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch)));
        Vec3 up = top(player);
        float worldPitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(forward.y, -1, 1)));
        float worldYaw = Math.abs(forward.y) > 0.9999 ? player.getYRot() : (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));
        worldYaw = player.getYRot() + Mth.wrapDegrees(worldYaw - player.getYRot());
        player.setYRot(worldYaw); player.yRotO = worldYaw; player.setYHeadRot(worldYaw); player.yHeadRotO = worldYaw;
        player.setXRot(worldPitch); player.xRotO = worldPitch;
        lastYaw = worldYaw; lastPitch = worldPitch;
        event.setYaw(worldYaw); event.setPitch(worldPitch); event.setRoll(roll(worldYaw, worldPitch, up));
    }

    public static float rollAt(Vec3 eye, double time, float yaw, float pitch) {
        var frame = frameAt(eye, time);
        if (frame == null) return 0;
        Vec3 look = frame.toSurface(Vec3.directionFromRotation(pitch, yaw));
        double localPitch = -Math.asin(Mth.clamp(look.y, -1, 1)), localYaw = Math.atan2(-look.x, look.z);
        Vec3 up = frame.toSpace(new Vec3(-Math.sin(localYaw) * Math.sin(localPitch), Math.cos(localPitch), Math.cos(localYaw) * Math.sin(localPitch)));
        return roll(yaw, pitch, up);
    }
    public static float roll(float yaw, float pitch, Vec3 up) {
        Vec3 forward = Vec3.directionFromRotation(pitch, yaw);
        Vec3 right = forward.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0E-8) return 0;
        right = right.normalize();
        Vec3 vertical = right.cross(forward).normalize();
        return (float) Math.toDegrees(Math.atan2(up.dot(right), up.dot(vertical)));
    }

    private SpaceFrameCamera() {}
}
