package com.beyondthecosmos.client.spacecraft;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Quaternionf;

/** The Lyra: baked, tiled faces, opaque hull first and the canopy glass last. */
public final class PathfinderRenderer extends EntityRenderer<PathfinderEntity> {
    private static final ResourceLocation MODEL = id("models/entity/lyra_scout.json");
    private static final ResourceLocation HULL = id("textures/entity/lyra/hull_pearl.png");
    private final List<Batch> batches = new ArrayList<>();
    private record Face(float[] normal, float[][] vertices) {}
    private record Batch(RenderType type, boolean emissive, boolean glass, String group, List<Face> faces) {}
    private record Joint(float x, float y, float z, float openDegrees, float travel) {}
    private final Map<String, Joint> joints = new HashMap<>();

    public PathfinderRenderer(EntityRendererProvider.Context context) {
        super(context);
        shadowRadius = 3.2f;
        try (var reader = Minecraft.getInstance().getResourceManager().openAsReader(MODEL)) {
            var root = JsonParser.parseReader(reader).getAsJsonObject();
            for (var entry : root.getAsJsonArray("groups")) {
                var group = entry.getAsJsonObject();
                var pivot = group.getAsJsonArray("pivot");
                joints.put(group.get("name").getAsString(), new Joint(pivot.get(0).getAsFloat(), pivot.get(1).getAsFloat(), pivot.get(2).getAsFloat(),
                        group.has("open_degrees") ? group.get("open_degrees").getAsFloat() : 0, group.has("travel") ? group.get("travel").getAsFloat() : 0));
            }
            for (var entry : root.getAsJsonArray("batches")) {
                var batch = entry.getAsJsonObject();
                var texture = id("textures/entity/lyra/" + batch.get("material").getAsString() + ".png");
                boolean glass = batch.get("translucent").getAsBoolean();
                var faces = new ArrayList<Face>();
                for (var faceEntry : batch.getAsJsonArray("quads")) {
                    var face = faceEntry.getAsJsonObject();
                    float[] normal = new float[3];
                    for (int i = 0; i < 3; i++) normal[i] = face.getAsJsonArray("normal").get(i).getAsFloat();
                    float[][] vertices = new float[4][5];
                    for (int i = 0; i < 4; i++) for (int j = 0; j < 5; j++)
                        vertices[i][j] = face.getAsJsonArray("vertices").get(i).getAsJsonArray().get(j).getAsFloat();
                    faces.add(new Face(normal, vertices));
                }
                batches.add(new Batch(glass ? RenderType.entityTranslucent(texture) : RenderType.entityCutout(texture),
                        batch.get("emissive").getAsBoolean(), glass, batch.get("group").getAsString(), List.copyOf(faces)));
            }
        } catch (IOException | RuntimeException exception) {
            throw new IllegalStateException("Cannot load the Lyra's baked geometry", exception);
        }
        current = this;
    }
    @Nullable static PathfinderRenderer current;

    @Override public void render(PathfinderEntity craft, float yaw, float partialTick, PoseStack pose,
                                 MultiBufferSource buffers, int light) {
        if (!craft.inAtmosphere()) light = LightTexture.pack(LightTexture.block(light), 15);
        renderModel(craft.renderAttitude(partialTick), pose, buffers, light, craft.canopyOpen(partialTick), craft.gearUp(partialTick));
        super.render(craft, yaw, partialTick, pose, buffers, light);
    }

    void renderModel(Quaterniond attitude, PoseStack pose, MultiBufferSource buffers, int light) {
        renderModel(attitude, pose, buffers, light, 0, 1);
    }

    void renderModel(Quaterniond attitude, PoseStack pose, MultiBufferSource buffers, int light, float canopy, float gear) {
        pose.pushPose();
        pose.mulPose(new Quaternionf((float) attitude.x, (float) attitude.y, (float) attitude.z, (float) attitude.w));
        for (var batch : batches) {
            int batchLight = batch.emissive() ? LightTexture.FULL_BRIGHT : light;
            pose.pushPose();
            moveJoint(pose, batch.group(), canopy, gear);
            if (batch.glass() && !ShaderPacks.renderingShadows()) PathfinderGlass.defer(pose, batch.type(), (later, laterBuffers) -> draw(batch, later, laterBuffers, batchLight));
            else draw(batch, pose, buffers, batchLight);
            pose.popPose();
        }
        pose.popPose();
    }

    private void moveJoint(PoseStack pose, String group, float canopy, float gear) {
        Joint joint = joints.get(group);
        if (joint == null) return;
        if (joint.openDegrees() != 0) {
            float open = ease(canopy);
            if (open <= 0) return;
            pose.translate(joint.x(), joint.y(), joint.z());
            pose.mulPose(Axis.XP.rotationDegrees(joint.openDegrees() * open));
            pose.translate(-joint.x(), -joint.y(), -joint.z());
        } else {
            float share = group.startsWith("Nose") ? gear / 0.75f : (gear - 0.25f) / 0.75f;
            float up = ease(Math.clamp(share, 0, 1));
            if (up > 0) pose.translate(0, joint.travel() * up, 0);
        }
    }
    private static float ease(float t) { return t * t * (3 - 2 * t); }
    void endBatches(MultiBufferSource.BufferSource buffers) { for (var batch : batches) if (!batch.glass()) buffers.endBatch(batch.type()); }

    private static void draw(Batch batch, PoseStack pose, MultiBufferSource buffers, int light) {
        var vertices = buffers.getBuffer(batch.type());
        for (var face : batch.faces()) for (var vertex : face.vertices()) {
            vertices.addVertex(pose.last(), vertex[0], vertex[1], vertex[2])
                    .setColor(255, 255, 255, 255).setUv(vertex[3], vertex[4])
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                    .setNormal(pose.last(), face.normal()[0], face.normal()[1], face.normal()[2]);
        }
    }

    @Override public ResourceLocation getTextureLocation(PathfinderEntity craft) { return HULL; }
    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(BeyondTheCosmos.MOD_ID, path); }
}
