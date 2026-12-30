package com.beyondthecosmos.client.spacecraft;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;

/** Riding a Pathfinder: the view turns. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class PathfinderCamera {
    private static UUID craftId;
    private static LocalPlayer tracked;
    private static Level trackedLevel;
    private static double localYaw, localPitch;
    private static float lastYaw, lastPitch;
    private static final Set<LivingEntity> TILTED = Collections.newSetFromMap(new IdentityHashMap<>());

    private static Vec3[] basis(Quaterniond ship) {
        return new Vec3[] {vec(ship.transform(new Vector3d(-1, 0, 0))), vec(ship.transform(new Vector3d(0, 1, 0))), vec(ship.transform(new Vector3d(0, 0, -1)))};
    }
    private static Vec3 vec(Vector3d v) { return new Vec3(v.x, v.y, v.z); }
    private static Vec3 inBasis(Vec3[] b, double x, double y, double z) { return b[0].scale(x).add(b[1].scale(y)).add(b[2].scale(z)); }

    @SubscribeEvent public static void angles(ViewportEvent.ComputeCameraAngles event) {
        var player = Minecraft.getInstance().player;
        if (player == null || !(player.getVehicle() instanceof PathfinderEntity craft)) {
            if (!PathfinderGhost.bridging()) craftId = null;
            tracked = null;
            trackedLevel = null;
            return;
        }
        Vec3[] cockpit = basis(craft.renderAttitude((float) event.getPartialTick()));
        if (!craft.getUUID().equals(craftId)) {
            Vec3 look = player.getViewVector(1);
            double x = look.dot(cockpit[0]), y = look.dot(cockpit[1]), z = look.dot(cockpit[2]);
            localPitch = -Math.toDegrees(Math.asin(Math.clamp(y, -1, 1)));
            localYaw = Math.toDegrees(Math.atan2(-x, z));
            craftId = craft.getUUID();
        } else if (tracked == player && trackedLevel == player.level()) {
            localYaw += Mth.wrapDegrees(player.getYRot() - lastYaw);
            localPitch = Math.clamp(localPitch + player.getXRot() - lastPitch, -90, 90);
        }
        tracked = player;
        trackedLevel = player.level();
        double yawR = Math.toRadians(localYaw), pitchR = Math.toRadians(localPitch);
        Vec3 forward = inBasis(cockpit, -Math.sin(yawR) * Math.cos(pitchR), -Math.sin(pitchR), Math.cos(yawR) * Math.cos(pitchR));
        Vec3 up = inBasis(cockpit, -Math.sin(yawR) * Math.sin(pitchR), Math.cos(pitchR), Math.cos(yawR) * Math.sin(pitchR));
        float pitch = (float) -Math.toDegrees(Math.asin(Math.clamp(forward.y, -1, 1)));
        float yaw = Math.abs(forward.y) > 0.9999 ? player.getYRot() : (float) Math.toDegrees(Math.atan2(-forward.x, forward.z));
        yaw = lastYawNear(player.getYRot(), yaw);
        float roll = roll(yaw, pitch, up);
        player.setYRot(yaw); player.yRotO = yaw; player.setYHeadRot(yaw); player.yHeadRotO = yaw;
        player.setXRot(pitch); player.xRotO = pitch;
        lastYaw = yaw; lastPitch = pitch;
        event.setYaw(yaw); event.setPitch(pitch); event.setRoll(roll);
    }

    private static final EasedLevel TURBO = new EasedLevel(20, 0.5f);

    @SubscribeEvent public static void fov(ViewportEvent.ComputeFov event) {
        float partialTick = (float) event.getPartialTick();
        double scale = (1 + 0.18 * TURBO.at(partialTick)) * HyperdriveEffects.fovScale(partialTick);
        if (scale != 1) event.setFOV(event.getFOV() * scale);
    }
    private static final float THIRD_PERSON_DISTANCE = 10;
    @SubscribeEvent public static void thirdPerson(CalculateDetachedCameraDistanceEvent event) {
        if (event.getCamera().getEntity() != null && event.getCamera().getEntity().getVehicle() instanceof PathfinderEntity)
            event.setDistance(Math.max(event.getDistance(), THIRD_PERSON_DISTANCE));
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (game.player == null) { TURBO.reset(); return; }
        if (!game.isPaused()) TURBO.tick(game.player.getVehicle() instanceof PathfinderEntity craft ? craft.turboLevel() : 0);
    }

    private static float lastYawNear(float previous, float yaw) { return previous + Mth.wrapDegrees(yaw - previous); }

    static float roll(float yaw, float pitch, Vec3 up) {
        Vec3 forward = Vec3.directionFromRotation(pitch, yaw);
        Vec3 right = forward.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() < 1.0E-8) return 0;
        right = right.normalize();
        Vec3 vertical = right.cross(forward).normalize();
        return (float) Math.toDegrees(Math.atan2(up.dot(right), up.dot(vertical)));
    }

    @SubscribeEvent public static void tiltRider(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity rider = event.getEntity();
        if (!(rider.getVehicle() instanceof PathfinderEntity craft)) return;
        Quaterniond ship = craft.renderAttitude(event.getPartialTick());
        Quaterniond level = PathfinderEntity.level(PathfinderEntity.heading(ship, craft.getYRot()));
        Quaterniond tilt = new Quaterniond(ship).mul(new Quaterniond(level).conjugate());
        if (Math.abs(tilt.w) > 0.99996) return;
        float eye = rider.getEyeHeight();
        var pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(0, eye, 0);
        pose.mulPose(new Quaternionf(tilt.x, tilt.y, tilt.z, tilt.w));
        pose.translate(0, -eye, 0);
        TILTED.add(rider);
    }
    @SubscribeEvent public static void untiltRider(RenderLivingEvent.Post<?, ?> event) {
        if (TILTED.remove(event.getEntity())) event.getPoseStack().popPose();
    }
    private PathfinderCamera() {}
}
