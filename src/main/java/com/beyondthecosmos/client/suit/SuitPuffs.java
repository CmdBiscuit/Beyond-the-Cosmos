package com.beyondthecosmos.client.suit;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.client.rocketry.RcsPuffRenderer;
import com.beyondthecosmos.suit.Suit;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** The space suit pack's puffs, like the RCS block's, while pushing only. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class SuitPuffs {
    private static final float SIZE = 0.4f;
    private static final float BRIGHT = 2;

    private record Nozzle(float x, float y, float z, float dx, float dy, float dz) {
        Nozzle {
            float length = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            dx /= length; dy /= length; dz /= length;
        }
    }
    private static final Nozzle[][] JETS = {
            {new Nozzle(-3, 1.5f, 5.25f, 0, 0, 1), new Nozzle(3, 1.5f, 5.25f, 0, 0, 1), new Nozzle(-4.5f, 9.5f, 4.75f, 0, 0, 1), new Nozzle(4.5f, 9.5f, 4.75f, 0, 0, 1)},
            {new Nozzle(-4, 0.8f, 3, -0.45f, -0.2f, -1), new Nozzle(4, 0.8f, 3, 0.45f, -0.2f, -1), new Nozzle(-5, 9.5f, 2.75f, -0.2f, 0, -1), new Nozzle(5, 9.5f, 2.75f, 0.2f, 0, -1)},
            {new Nozzle(-4, 1.5f, 3.75f, -1, 0, 0), new Nozzle(-5.5f, 9.5f, 3.75f, -1, 0, 0)},
            {new Nozzle(4, 1.5f, 3.75f, 1, 0, 0), new Nozzle(5.5f, 9.5f, 3.75f, 1, 0, 0)},
            {new Nozzle(-4.5f, 11, 3.75f, 0, 1, 0), new Nozzle(4.5f, 11, 3.75f, 0, 1, 0)},
            {new Nozzle(-3.5f, 0.5f, 4.75f, -0.4f, -1, 0.35f), new Nozzle(3.5f, 0.5f, 4.75f, 0.4f, -1, 0.35f)}};

    private static final Map<Integer, float[]> SHOWN = new HashMap<>();
    private static int queued;
    public static int queued() { return queued; }

    @SubscribeEvent static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        var level = game.level;
        if (level == null) { SHOWN.clear(); return; }
        if (game.isPaused()) return;
        for (AbstractClientPlayer player : level.players()) {
            int jets = Suit.pack(player) ? SuitPoses.jets(player) : 0;
            float[] shown = SHOWN.get(player.getId());
            if (shown == null) {
                if (jets == 0) continue;
                SHOWN.put(player.getId(), shown = new float[12]);
            }
            float most = 0;
            boolean any = jets != 0;
            for (int k = 0; k < 6; k++) {
                shown[6 + k] = shown[k];
                float want = (jets >> k & 1) != 0 ? 1 : 0;
                shown[k] += (want - shown[k]) * (want > shown[k] ? 0.7f : 0.45f);
                if (shown[k] < 0.01f) shown[k] = 0;
                most = Math.max(most, shown[k]);
                any |= shown[k] > 0 || shown[6 + k] > 0;
            }
            if (!any) { SHOWN.remove(player.getId()); continue; }
            if (most > 0.15f && (level.getGameTime() + player.getId()) % 5 == 0)
                level.playLocalSound(player.getX(), player.getY() + 1.1, player.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS,
                        0.035f + 0.06f * most, 1.85f + 0.2f * level.random.nextFloat(), false);
        }
        SHOWN.keySet().removeIf(id -> level.getEntity(id) == null);
    }

    static void draw(AbstractClientPlayer player, PoseStack pose, ModelPart body, float partialTick) {
        float[] shown = SHOWN.get(player.getId());
        if (shown == null || !SuitPoses.drawingWorld() || ShaderPacks.renderingShadows() || player.isInvisible() || !Suit.pack(player)) return;
        float time = (player.level().getGameTime() % 24000 + partialTick) / 20f;
        int n = 0;
        pose.pushPose();
        body.translateAndRotate(pose);
        for (int k = 0; k < 6; k++) {
            float power = Mth.lerp(partialTick, shown[6 + k], shown[k]);
            if (power < 0.05f) continue;
            for (Nozzle nozzle : JETS[k]) {
                pose.pushPose();
                pose.translate(nozzle.x() / 16f, nozzle.y() / 16f, nozzle.z() / 16f);
                pose.mulPose(new Quaternionf().rotationTo(0, 1, 0, nozzle.dx(), nozzle.dy(), nozzle.dz()));
                RcsPuffRenderer.queue(new Matrix4f(pose.last().pose()), power, SIZE, BRIGHT, time + (n++) * 7.3f + player.getId() * 1.7f, partialTick);
                queued++;
                pose.popPose();
            }
        }
        pose.popPose();
    }

    private static final class Layer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        Layer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) { super(parent); }
        @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                                     float partialTick, float age, float headYaw, float headPitch) {
            draw(player, pose, getParentModel().body, partialTick);
        }
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
    static final class Layers {
        @SubscribeEvent static void add(EntityRenderersEvent.AddLayers event) {
            for (PlayerSkin.Model skin : event.getSkins())
                if (event.getSkin(skin) instanceof PlayerRenderer renderer) renderer.addLayer(new Layer(renderer));
        }
        private Layers() {}
    }

    @SubscribeEvent static void left(ClientPlayerNetworkEvent.LoggingOut event) { SHOWN.clear(); }

    private SuitPuffs() {}
}
