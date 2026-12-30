package com.beyondthecosmos.client.rocketry;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.rocketry.sable.SableChuteView;
import com.beyondthecosmos.client.rocketry.sable.SableCraftView;
import com.beyondthecosmos.rocketry.ParachuteBlock;
import com.beyondthecosmos.rocketry.ParachuteBlock.Kind;
import com.beyondthecosmos.rocketry.ParachuteBlockEntity;
import com.beyondthecosmos.rocketry.Parachutes;
import com.beyondthecosmos.space.Atmosphere;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** An open parachute's canopy and lines. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class ParachuteRenderer implements BlockEntityRenderer<ParachuteBlockEntity> {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(BeyondTheCosmos.MOD_ID, "textures/entity/parachute.png");
    private static final RenderType TYPE = RenderType.entityCutout(TEXTURE);
    private static final int ORANGE = 0xE8641E, WHITE = 0xF2EEE4, CORD = 0xD8D0BC;
    private static final float VENT = (float) Math.toRadians(8), SKIRT = (float) Math.toRadians(76);
    private static final int RINGS = 6, COLUMNS = 3;
    private static final float DETACHED_FOR = 2.6f;

    private static int drawn;
    public static int drawn() { return drawn; }
    private static int lastLight;
    public static int lastLight() { return lastLight; }

    public ParachuteRenderer(BlockEntityRendererProvider.Context context) {}

    @Override public boolean shouldRenderOffScreen(ParachuteBlockEntity chute) { return true; }
    @Override public int getViewDistance() { return 512; }
    @Override public AABB getRenderBoundingBox(ParachuteBlockEntity chute) { return AABB.INFINITE; }

    @Override public void render(ParachuteBlockEntity chute, float partialTick, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var level = chute.getLevel();
        if (!(level instanceof ClientLevel world) || chute.isRemoved() || chute.stage() != ParachuteBlock.Stage.OPEN) {
            if (chute.stage() != ParachuteBlock.Stage.OPEN) chute.seenOpenAt = -1;
            return;
        }
        Kind kind = chute.kind();
        double time = level.getGameTime() + (double) partialTick;
        long from = chute.openedAt();
        if (from < 0 || from > level.getGameTime() + 2) {
            if (chute.seenOpenAt < 0) chute.seenOpenAt = level.getGameTime();
            from = chute.seenOpenAt;
        }
        float opening = (float) Mth.clamp((time - from) / kind.openTicks, 0, 1);
        boolean sable = ModList.get().isLoaded("sable");
        BlockPos pos = chute.getBlockPos();
        Vec3 mouthLocal = chute.mouth();
        Vec3 mouth = sable ? SableChuteView.world(level, mouthLocal) : mouthLocal;
        Vec3 velocity = sable ? SableChuteView.velocity(world, pos) : null;
        Quaternionf turn = sable ? SableCraftView.orientation(pos, partialTick) : null;
        var air = Atmosphere.at(level.dimension(), mouth, time);
        Vec3 against = (velocity == null ? Vec3.ZERO : velocity).subtract(air == null ? Vec3.ZERO : air.wind());
        double speed = air == null ? 0 : against.length();
        long now = System.nanoTime();
        float dt = chute.drawnAt == 0 ? 0.05f : Mth.clamp((now - chute.drawnAt) / 1.0e9f, 0, 0.1f);
        chute.drawnAt = now;
        float limpWanted = speed < 1 ? 1 : speed > 3 ? 0 : (float) (3 - speed) / 2;
        chute.limp += (limpWanted - chute.limp) * (1 - (float) Math.exp(-dt / 0.8f));
        long seed = pos.asLong() * 0x9E3779B97F4A7C15L;
        float phase = (seed >>> 40) / (float) (1 << 24) * 6.28f;
        Vector3f drape = new Vector3f(0.6f * Mth.cos(phase), -1, 0.6f * Mth.sin(phase)).normalize();
        Vector3f wanted = speed > 0.5 ? new Vector3f((float) -against.x, (float) -against.y, (float) -against.z).normalize() : new Vector3f(chute.shownAxis);
        if (!chute.axisShown) {
            var out = chute.facing();
            Vector3f mouthWay = new Vector3f(out.getStepX(), out.getStepY(), out.getStepZ());
            if (turn != null) turn.transform(mouthWay);
            chute.shownAxis.set(speed > 0.5 ? wanted : mouthWay);
            chute.axisShown = true;
        }
        wanted.lerp(drape, chute.limp).normalize();
        chute.shownAxis.lerp(wanted, 1 - (float) Math.exp(-dt / 0.25f)).normalize();
        Vector3f axis = new Vector3f(chute.shownAxis);
        if (turn != null) new Quaternionf(turn).conjugate().transform(axis);
        float sway = (1 - chute.limp) * (float) Math.toRadians(3.5) * Mth.sin((float) time * 0.07f + phase);
        Vector3f across = perpendicular(axis);
        axis.rotateAxis(sway, across.x, across.y, across.z);
        Vec3 middle = sable ? SableChuteView.middle(pos) : null;
        if (middle != null) {
            Vector3f lean = new Vector3f((float) (mouthLocal.x - middle.x), (float) (mouthLocal.y - middle.y), (float) (mouthLocal.z - middle.z));
            lean.sub(new Vector3f(axis).mul(lean.dot(axis)));
            if (lean.lengthSquared() > 0.09f) axis.add(lean.normalize().mul(0.32f * (1 - chute.limp))).normalize();
        }
        float share = (float) Parachutes.dragShare(opening);
        float radius = kind.radius * Math.max(0.12f, (float) Math.sqrt(share));
        float lines = kind.lines * Math.min(1, opening / 0.12f) * (1 - 0.45f * chute.limp);
        radius *= (1 + 0.025f * (1 - chute.limp) * Mth.sin((float) time * 0.33f + phase * 2)) * (1 - 0.5f * chute.limp);
        float crown = (0.5f * radius + (kind.radius - radius) * 1.05f) * (1 - 0.88f * chute.limp);
        Vec3 canopyAt = mouth.add(chute.shownAxis.x * (lines + crown), chute.shownAxis.y * (lines + crown), chute.shownAxis.z * (lines + crown));
        int canopyLight = light(world, mouth, canopyAt);
        chute.drawnMouth = mouth;
        chute.drawnRadius = radius;
        chute.drawnLines = lines;
        pose.pushPose();
        pose.translate(mouthLocal.x - pos.getX(), mouthLocal.y - pos.getY(), mouthLocal.z - pos.getZ());
        draw(buffers.getBuffer(TYPE), pose.last(), axis, kind, radius, lines, crown, canopyLight, 1, chute.limp);
        pose.popPose();
        lastLight = canopyLight;
        drawn++;
    }

    private static int light(ClientLevel level, Vec3 mouth, Vec3 middle) {
        int there = LevelRenderer.getLightColor(level, BlockPos.containing(middle)), here = LevelRenderer.getLightColor(level, BlockPos.containing(mouth));
        return LightTexture.pack(Math.max(LightTexture.block(there), LightTexture.block(here)), Math.max(LightTexture.sky(there), LightTexture.sky(here)));
    }

    static void draw(VertexConsumer out, PoseStack.Pose pose, Vector3f axis, Kind kind, float radius, float lines, float crown, int light, float whole, float crumple) {
        Vector3f u = perpendicular(axis), w = new Vector3f(axis).cross(u).normalize();
        int gores = kind.gores;
        float sinSkirt = Mth.sin(SKIRT), cosSkirt = Mth.cos(SKIRT);
        float[] ringRadius = new float[RINGS + 1], ringHeight = new float[RINGS + 1], normalOut = new float[RINGS + 1], normalUp = new float[RINGS + 1];
        float a = radius / sinSkirt, b = crown / (1 - cosSkirt);
        for (int j = 0; j <= RINGS; j++) {
            float phi = VENT + (SKIRT - VENT) * j / RINGS;
            ringRadius[j] = a * Mth.sin(phi);
            ringHeight[j] = b * (Mth.cos(phi) - cosSkirt);
            float nr = b * Mth.sin(phi), nh = a * Mth.cos(phi), length = Mth.sqrt(nr * nr + nh * nh);
            normalOut[j] = nr / length;
            normalUp[j] = nh / length;
        }
        Vector3f radial = new Vector3f(), p = new Vector3f(), n = new Vector3f();
        float[][] corner = new float[4][8];
        for (int k = 0; k < gores; k++) {
            if (whole < 1 && ((k * 7 + 3) % gores) >= whole * gores) continue;
            for (int c = 0; c < COLUMNS; c++) for (int j = 0; j < RINGS; j++) {
                int colour = colour(kind, k, j);
                for (int q = 0; q < 4; q++) {
                    int cc = c + (q == 1 || q == 2 ? 1 : 0), jj = j + (q >= 2 ? 1 : 0);
                    float s = cc / (float) COLUMNS, theta = (k + s) / gores * Mth.TWO_PI;
                    float bulge = 1 + 0.06f * Mth.sin(Mth.PI * s) * (jj == RINGS ? -0.5f : 1);
                    float jag = crumple <= 0 ? 0 : crumple * scatter(((k * COLUMNS + cc) % (gores * COLUMNS)) * 31 + jj * 7);
                    radial.set(u).mul(Mth.cos(theta)).add(w.x * Mth.sin(theta), w.y * Mth.sin(theta), w.z * Mth.sin(theta));
                    float r = ringRadius[jj] * bulge * (1 - 0.35f * jag), h = lines + ringHeight[jj] - 0.25f * radius * jag;
                    p.set(axis).mul(h).add(radial.x * r, radial.y * r, radial.z * r);
                    n.set(radial).mul(normalOut[jj]).add(axis.x * normalUp[jj], axis.y * normalUp[jj], axis.z * normalUp[jj]).normalize();
                    corner[q][0] = p.x; corner[q][1] = p.y; corner[q][2] = p.z;
                    corner[q][3] = n.x; corner[q][4] = n.y; corner[q][5] = n.z;
                    corner[q][6] = 0.5f * s;
                    corner[q][7] = jj / (float) RINGS;
                }
                quad(out, pose, corner, new int[] {3, 2, 1, 0}, colour, 1, light);
                quad(out, pose, corner, new int[] {0, 1, 2, 3}, colour, 0.9f, light);
            }
        }
        Vector3f meet = new Vector3f(axis).mul(Math.min(0.6f, lines * 0.2f));
        for (int k = 0; k < gores; k++) {
            if (whole < 1 && ((k * 7 + 3) % gores) >= whole * gores) continue;
            float theta = k / (float) gores * Mth.TWO_PI;
            float jag = crumple <= 0 ? 0 : crumple * scatter(((k * COLUMNS) % (gores * COLUMNS)) * 31 + RINGS * 7);
            float r = ringRadius[RINGS] * (1 - 0.35f * jag);
            radial.set(u).mul(Mth.cos(theta)).add(w.x * Mth.sin(theta), w.y * Mth.sin(theta), w.z * Mth.sin(theta));
            p.set(axis).mul(lines - 0.25f * radius * jag).add(radial.x * r, radial.y * r, radial.z * r);
            cord(out, pose, meet, p, 0.035f, light);
        }
        cord(out, pose, new Vector3f(), meet, 0.06f, light);
    }

    private static void quad(VertexConsumer out, PoseStack.Pose pose, float[][] corner, int[] order, int colour, float shade, int light) {
        int r = Math.round((colour >> 16 & 0xFF) * shade), g = Math.round((colour >> 8 & 0xFF) * shade), b = Math.round((colour & 0xFF) * shade);
        for (int q : order) {
            float[] v = corner[q];
            out.addVertex(pose, v[0], v[1], v[2]).setColor(r, g, b, 255).setUv(v[6], v[7]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                    .setNormal(pose, v[3], v[4], v[5]);
        }
    }
    private static void cord(VertexConsumer out, PoseStack.Pose pose, Vector3f from, Vector3f to, float width, int light) {
        Vector3f along = new Vector3f(to).sub(from);
        float length = along.length();
        if (length < 1.0E-4f) return;
        along.div(length);
        Vector3f side = perpendicular(along).mul(width), other = new Vector3f(along).cross(side).normalize().mul(width);
        float repeat = Math.max(1, length / 2);
        for (Vector3f s : new Vector3f[] {side, other}) {
            float[][] corner = {
                    {from.x - s.x, from.y - s.y, from.z - s.z}, {from.x + s.x, from.y + s.y, from.z + s.z},
                    {to.x + s.x, to.y + s.y, to.z + s.z}, {to.x - s.x, to.y - s.y, to.z - s.z}};
            float[][] uv = {{0.5f, 0}, {1, 0}, {1, repeat}, {0.5f, repeat}};
            Vector3f n = new Vector3f(along).cross(s).normalize();
            for (int pass = 0; pass < 2; pass++) for (int k = 0; k < 4; k++) {
                int q = pass == 0 ? k : 3 - k;
                float sign = pass == 0 ? 1 : -1;
                out.addVertex(pose, corner[q][0], corner[q][1], corner[q][2]).setColor(CORD >> 16 & 0xFF, CORD >> 8 & 0xFF, CORD & 0xFF, 255)
                        .setUv(uv[q][0], uv[q][1]).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, n.x * sign, n.y * sign, n.z * sign);
            }
        }
    }
    private static int colour(Kind kind, int gore, int ring) {
        if (kind.main()) return (gore & 1) == 0 ? ORANGE : WHITE;
        return ring <= 1 || ring == 4 || ring == 5 ? ORANGE : WHITE;
    }
    private static float scatter(int n) {
        int h = n * 374761393 + 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
    }
    private static Vector3f perpendicular(Vector3f axis) {
        Vector3f other = Math.abs(axis.y) < 0.9f ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0);
        return other.cross(axis).normalize();
    }

    private record Detached(Vec3 mouth, Vector3f axis, float radius, float lines, Kind kind, boolean torn, long since) {}
    private static final List<Detached> DETACHED = new ArrayList<>();

    public static void detach(ParachuteBlockEntity chute, boolean torn) {
        if (chute.drawnMouth == null || System.nanoTime() - chute.drawnAt > 500_000_000L || DETACHED.size() > 64) return;
        Vector3f axis = new Vector3f(chute.shownAxis);
        DETACHED.add(new Detached(chute.drawnMouth, axis, chute.drawnRadius, chute.drawnLines, chute.kind(), torn, System.nanoTime()));
        var level = Minecraft.getInstance().level;
        if (!torn || level == null) return;
        var random = level.random;
        Vec3 canopy = chute.drawnMouth.add(axis.x * chute.drawnLines, axis.y * chute.drawnLines, axis.z * chute.drawnLines);
        int bits = chute.kind() == Kind.LARGE_MAIN ? 110 : chute.kind().main() ? 70 : 24;
        for (int k = 0; k < bits; k++) {
            double r = chute.drawnRadius * random.nextDouble(), a = random.nextDouble() * Math.PI * 2;
            Vector3f u = perpendicular(axis), w = new Vector3f(axis).cross(u);
            Vec3 at = canopy.add(u.x * r * Math.cos(a) + w.x * r * Math.sin(a), u.y * r * Math.cos(a) + w.y * r * Math.sin(a), u.z * r * Math.cos(a) + w.z * r * Math.sin(a));
            var cloth = (k & 1) == 0 ? Blocks.ORANGE_WOOL.defaultBlockState() : Blocks.WHITE_WOOL.defaultBlockState();
            level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, cloth), at.x, at.y, at.z,
                    random.nextGaussian() * 0.3, random.nextGaussian() * 0.3, random.nextGaussian() * 0.3);
        }
    }

    @SubscribeEvent public static void stage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || DETACHED.isEmpty()) return;
        var game = Minecraft.getInstance();
        if (game.level == null) { DETACHED.clear(); return; }
        long now = System.nanoTime();
        DETACHED.removeIf(gone -> (now - gone.since()) / 1.0e9f > DETACHED_FOR);
        Vec3 camera = event.getCamera().getPosition();
        var buffers = game.renderBuffers().bufferSource();
        var pose = new PoseStack();
        for (Detached gone : DETACHED) {
            float t = (now - gone.since()) / 1.0e9f, share = t / DETACHED_FOR;
            Vec3 mouth = gone.mouth().add(gone.axis().x * 3 * t, gone.axis().y * 3 * t - 1.5 * t, gone.axis().z * 3 * t);
            float radius = gone.radius() * (1 - share) * (gone.torn() ? 0.8f : 1), crown = 0.5f * gone.radius() * (1 - share);
            if (radius < 0.05f) continue;
            int light = light(game.level, mouth, mouth.add(gone.axis().x * gone.lines(), gone.axis().y * gone.lines(), gone.axis().z * gone.lines()));
            pose.pushPose();
            pose.translate(mouth.x - camera.x, mouth.y - camera.y, mouth.z - camera.z);
            Vector3f axis = new Vector3f(gone.axis()).rotateAxis(share * 1.2f, 1, 0, 0).normalize();
            draw(buffers.getBuffer(TYPE), pose.last(), axis, gone.kind(), radius, gone.lines() * (1 - 0.4f * share), crown, light, gone.torn() ? 0.45f : 1,
                    Math.min(1, share * 1.5f + (gone.torn() ? 0.4f : 0)));
            pose.popPose();
        }
        buffers.endBatch(TYPE);
    }
}
