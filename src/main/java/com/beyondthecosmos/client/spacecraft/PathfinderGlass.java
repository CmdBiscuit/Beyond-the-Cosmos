package com.beyondthecosmos.client.spacecraft;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
final class PathfinderGlass {
    interface Draw { void draw(PoseStack pose, MultiBufferSource buffers); }
    private record Pending(Matrix4f pose, Matrix3f normal, Draw draw) {}
    private static final List<Pending> PENDING = new ArrayList<>();
    private static final List<RenderType> TYPES = new ArrayList<>();

    static void defer(PoseStack pose, RenderType type, Draw draw) {
        PENDING.add(new Pending(new Matrix4f(pose.last().pose()), new Matrix3f(pose.last().normal()), draw));
        if (!TYPES.contains(type)) TYPES.add(type);
    }

    @SubscribeEvent static void render(RenderLevelStageEvent event) {
        if (ShaderPacks.renderingShadows()) return;
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) { PENDING.clear(); return; }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || PENDING.isEmpty()) return;
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        for (var pending : PENDING) {
            var pose = new PoseStack();
            pose.last().pose().set(pending.pose());
            pose.last().normal().set(pending.normal());
            pending.draw().draw(pose, buffers);
        }
        PENDING.clear();
        for (var type : TYPES) buffers.endBatch(type);
    }

    private PathfinderGlass() {}
}
