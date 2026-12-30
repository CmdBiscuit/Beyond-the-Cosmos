package com.beyondthecosmos.client.rocketry;

import com.beyondthecosmos.client.rocketry.sable.SableStrutView;
import com.beyondthecosmos.rocketry.LandingStrutBlock;
import com.beyondthecosmos.rocketry.LandingStrutBlockEntity;
import com.beyondthecosmos.rocketry.SideLandingStrutBlock;
import com.beyondthecosmos.space.CelestialBodies;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.fml.ModList;

/** A landing leg's leg and foot. */
public final class LandingStrutRenderer implements BlockEntityRenderer<LandingStrutBlockEntity> {
    private static final ResourceLocation TUBE = CelestialBodies.id("block/landing_strut_leg"),
            PAD = CelestialBodies.id("block/landing_strut_pad"), SIDE = CelestialBodies.id("block/landing_strut_side");
    public static final float PAD_THICK = 2 / 16f, COLLAR = 1 / 16f, SLOT = 2 / 16f;
    private static final int[] TINTS = {0xD8DCE2, 0xF2F4F8, 0xFFFFFF};

    private static int drawn;
    public static int drawn() { return drawn; }

    public LandingStrutRenderer(BlockEntityRendererProvider.Context context) {}

    @Override public boolean shouldRenderOffScreen(LandingStrutBlockEntity leg) { return true; }
    @Override public int getViewDistance() { return 256; }
    @Override public AABB getRenderBoundingBox(LandingStrutBlockEntity leg) { return AABB.INFINITE; }

    @Override public void render(LandingStrutBlockEntity leg, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Level level = leg.getLevel();
        if (level == null || leg.isRemoved()) return;
        LandingStrutBlock.Size size = leg.size();
        double time = level.getGameTime() + (double) partialTick;
        double out = Math.max(0, leg.shownExtension(time)), angle = leg.shownAngle(time);
        double ground = out < 0.01 || angle >= LandingStrutBlockEntity.FLAT ? out : ground(level, leg, out + 0.02, partialTick, angle);
        float length = (float) Math.max(0, Math.min(out, ground));
        double travel = Math.max(0.05, Math.min(size.travel, out - 0.03));
        leg.shownLength = length;
        leg.shownLoad = ground < out ? (float) Math.min(1.2, (out - ground) / travel) : 0;
        leg.drawnAt = System.nanoTime();
        pose.pushPose();
        var buffer = buffers.getBuffer(Sheets.cutoutBlockSheet());
        if (leg.side()) {
            int hingeOut = SideLandingStrutBlock.hingeOut(size), hingeUp = SideLandingStrutBlock.hingeUp(size);
            pose.translate(0.5, 0.5, 0.5);
            pose.mulPose(Axis.YP.rotationDegrees(180 - leg.outward().toYRot()));
            pose.translate(-0.5, -0.5, -0.5);
            pose.translate(0.5, hingeUp / 16f, 1 - hingeOut / 16f);
            pose.mulPose(Axis.XP.rotationDegrees((float) (angle - 90)));
            pose.translate(-0.5, -0.5, 0);
            draw(buffer, pose.last(), size, length, light, SideLandingStrutBlock.tube(size) / 16f, (float) -LandingStrutBlockEntity.DOWN_ANGLE);
        } else {
            pose.translate(0.5, 0.5, 0.5);
            pose.mulPose(leg.facing().getRotation());
            pose.mulPose(Axis.XP.rotationDegrees(90));
            pose.translate(-0.5, -0.5, -0.5);
            draw(buffer, pose.last(), size, length, light, SLOT, 0);
        }
        pose.popPose();
        drawn++;
    }

    private static double ground(Level level, LandingStrutBlockEntity leg, double most, float partialTick, double angle) {
        if (ModList.get().isLoaded("sable")) return SableStrutView.ground(level, leg, most, partialTick, angle);
        Vec3 axis = leg.axis(angle), root = leg.root();
        double skip = leg.leavesOwnBlock(root, axis) + 0.001;
        if (skip >= most) return most;
        Vec3 from = root.add(axis.scale(skip));
        var hit = level.clip(new ClipContext(from, root.add(axis.scale(most)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
        return hit.getType() == HitResult.Type.MISS ? most : hit.getLocation().subtract(root).dot(axis);
    }

    static void draw(VertexConsumer out, PoseStack.Pose pose, LandingStrutBlock.Size size, float length, int light, float start, float padTilt) {
        var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
        TextureAtlasSprite tube = atlas.apply(TUBE), pad = atlas.apply(PAD), side = atlas.apply(SIDE);
        float tubeLength = Math.max(0, length - PAD_THICK);
        int n = size.sections;
        for (int k = 0; k < n; k++) {
            float half = (size.housing - 2 - k) / 16f;
            float near = k == 0 && tubeLength > 0 ? start : -tubeLength * k / n, far = -tubeLength * (k + 1) / n;
            if (near - far > 1.0E-4f) tube(out, pose, tube, half, far, near, TINTS[Math.min(k, TINTS.length - 1)], light);
            if (k < n - 1 && tubeLength > (k + 1) * COLLAR) {
                float collar = half + 0.5f / 16f;
                box(out, pose, side, collar, far, Math.min(near, far + COLLAR), 0, 7, 16, 10, 0xFFFFFF, light);
            }
        }
        float padFace = -length, padTop = -length + PAD_THICK;
        if (tubeLength > COLLAR) box(out, pose, side, (size.housing - 1 - n) / 16f + 1 / 16f, padTop, padTop + COLLAR, 0, 7, 16, 10, 0xFFFFFF, light);
        if (padTilt == 0) padBox(out, pose, pad, side, (float) size.pad, padFace, padTop, light);
        else {
            var tilted = new PoseStack();
            tilted.last().pose().set(pose.pose());
            tilted.last().normal().set(pose.normal());
            tilted.translate(0.5f, 0.5f, padFace);
            tilted.mulPose(Axis.XP.rotationDegrees(padTilt));
            tilted.translate(-0.5f, -0.5f, -padFace);
            padBox(out, tilted.last(), pad, side, (float) size.pad, padFace, padTop, light);
        }
    }

    private static void tube(VertexConsumer out, PoseStack.Pose pose, TextureAtlasSprite sprite, float half, float z0, float z1, int tint, int light) {
        float u0 = 0.5f - half, u1 = 0.5f + half;
        for (float from = z0; from < z1 - 1.0E-5f; from += 1) {
            float to = Math.min(z1, from + 1);
            float v1 = to - from;
            sides(out, pose, sprite, 0.5f - half, 0.5f - half, from, 0.5f + half, 0.5f + half, to, u0, 0, u1, v1, tint, light);
        }
    }
    private static void box(VertexConsumer out, PoseStack.Pose pose, TextureAtlasSprite sprite, float half, float z0, float z1,
                            float pu0, float pv0, float pu1, float pv1, int tint, int light) {
        float x0 = 0.5f - half, x1 = 0.5f + half;
        sides(out, pose, sprite, x0, x0, z0, x1, x1, z1, pu0 / 16, pv0 / 16, pu1 / 16, pv1 / 16, tint, light);
        end(out, pose, sprite, x0, x1, z0, false, pu0 / 16, pv0 / 16, pu1 / 16, pv1 / 16, tint, light);
        end(out, pose, sprite, x0, x1, z1, true, pu0 / 16, pv0 / 16, pu1 / 16, pv1 / 16, tint, light);
    }
    private static void padBox(VertexConsumer out, PoseStack.Pose pose, TextureAtlasSprite face, TextureAtlasSprite edge, float half, float z0, float z1, int light) {
        float x0 = 0.5f - half, x1 = 0.5f + half;
        sides(out, pose, edge, x0, x0, z0, x1, x1, z1, 0, 13 / 16f, 1, 1, 0xFFFFFF, light);
        end(out, pose, face, x0, x1, z0, false, 0, 0, 1, 1, 0xFFFFFF, light);
        end(out, pose, face, x0, x1, z1, true, 0, 0, 1, 1, 0xFFFFFF, light);
    }

    private static void sides(VertexConsumer out, PoseStack.Pose pose, TextureAtlasSprite s, float x0, float y0, float z0, float x1, float y1, float z1,
                              float u0, float v0, float u1, float v1, int tint, int light) {
        quad(out, pose, s, new float[][] {{x0, y1, z0}, {x0, y0, z0}, {x0, y0, z1}, {x0, y1, z1}}, -1, 0, 0, u0, v0, u1, v1, tint, light, 0.8f);
        quad(out, pose, s, new float[][] {{x1, y0, z0}, {x1, y1, z0}, {x1, y1, z1}, {x1, y0, z1}}, 1, 0, 0, u0, v0, u1, v1, tint, light, 0.8f);
        quad(out, pose, s, new float[][] {{x0, y0, z0}, {x1, y0, z0}, {x1, y0, z1}, {x0, y0, z1}}, 0, -1, 0, u0, v0, u1, v1, tint, light, 0.6f);
        quad(out, pose, s, new float[][] {{x1, y1, z0}, {x0, y1, z0}, {x0, y1, z1}, {x1, y1, z1}}, 0, 1, 0, u0, v0, u1, v1, tint, light, 1f);
    }
    private static void end(VertexConsumer out, PoseStack.Pose pose, TextureAtlasSprite s, float x0, float x1, float z, boolean back,
                            float u0, float v0, float u1, float v1, int tint, int light) {
        float[][] corners = back ? new float[][] {{x1, x0, z}, {x1, x1, z}, {x0, x1, z}, {x0, x0, z}}
                : new float[][] {{x0, x0, z}, {x0, x1, z}, {x1, x1, z}, {x1, x0, z}};
        quad(out, pose, s, corners, 0, 0, back ? 1 : -1, u0, v0, u1, v1, tint, light, 0.9f);
    }
    private static void quad(VertexConsumer out, PoseStack.Pose pose, TextureAtlasSprite s, float[][] c, float nx, float ny, float nz,
                             float u0, float v0, float u1, float v1, int tint, int light, float shade) {
        float su0 = s.getU0(), su1 = s.getU1(), sv0 = s.getV0(), sv1 = s.getV1();
        float[][] uv = {{u0, v0}, {u1, v0}, {u1, v1}, {u0, v1}};
        int r = Math.round((tint >> 16 & 0xFF) * shade), g = Math.round((tint >> 8 & 0xFF) * shade), b = Math.round((tint & 0xFF) * shade);
        for (int q = 0; q < 4; q++)
            out.addVertex(pose, c[q][0], c[q][1], c[q][2]).setColor(r, g, b, 255).setUv(su0 + (su1 - su0) * uv[q][0], sv0 + (sv1 - sv0) * uv[q][1])
                    .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, ny, nz);
    }
}
