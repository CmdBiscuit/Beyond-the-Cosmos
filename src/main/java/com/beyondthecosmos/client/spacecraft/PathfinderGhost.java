package com.beyondthecosmos.client.spacecraft;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.TravelPose;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;

/** Seamless world crossing for a crew. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class PathfinderGhost {
    @Nullable private static TravelPose pose;
    private static long receivedAt;
    private static int ticks;

    public static void expect(TravelPose travel) {
        if (travel.craftPosition() == null || travel.craftAttitude() == null) { pose = null; return; }
        pose = travel; receivedAt = System.nanoTime(); ticks = 0;
    }

    public static boolean bridging() {
        var game = Minecraft.getInstance();
        if (pose == null || game.level == null || game.player == null) return false;
        if (System.nanoTime() - receivedAt > 5_000_000_000L) { pose = null; return false; }
        if (game.player.getVehicle() instanceof PathfinderEntity) return false;
        return game.level.dimension().location().equals(pose.dimension());
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (pose == null || game.player == null || game.level == null) return;
        if (game.player.getVehicle() instanceof PathfinderEntity && game.level.dimension().location().equals(pose.dimension())) { pose = null; return; }
        if (!bridging()) return;
        double elapsed = ++ticks;
        if (ticks == 1) { game.player.setYRot(pose.yaw()); game.player.setXRot(pose.pitch()); }
        game.player.setPos(pose.position().add(pose.velocity().scale(elapsed)));
        game.player.setDeltaMovement(pose.velocity());
        game.player.fallDistance = 0;
    }

    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || !bridging()) return;
        var renderer = PathfinderRenderer.current;
        if (renderer == null) return;
        var game = Minecraft.getInstance();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var at = pose.craftPosition().add(pose.velocity().scale(ticks + partial)).subtract(event.getCamera().getPosition());
        var q = pose.craftAttitude();
        var stack = new PoseStack();
        stack.translate(at.x, at.y, at.z);
        var buffers = game.renderBuffers().bufferSource();
        renderer.renderModel(new Quaterniond(q.x, q.y, q.z, q.w), stack, buffers, LightTexture.pack(0, 15));
        renderer.endBatches(buffers);
    }

    private PathfinderGhost() {}
}
