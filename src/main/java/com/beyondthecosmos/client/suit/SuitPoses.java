package com.beyondthecosmos.client.suit;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.suit.FloatPose;
import com.beyondthecosmos.suit.Suit;
import com.beyondthecosmos.suit.SuitNetwork;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Quaternionf;

/** Players drawn as they float. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class SuitPoses {
    private static final class Told {
        final Quaterniond from = new Quaterniond(), to = new Quaterniond();
        long at;
        int pushing, jets;
        boolean free, floating, deck;
        float pitch;
    }
    private static final Map<Integer, Told> OTHERS = new HashMap<>();
    private record Kept(boolean head, float headYaw, float headYawO, float pitch, float pitchO) {}
    private static final Map<LivingEntity, Kept> TURNED = new IdentityHashMap<>();
    private static boolean drawingWorld;
    static void drawingWorld(boolean now) { drawingWorld = now; }
    static boolean drawingWorld() { return drawingWorld; }
    @SubscribeEvent static void gui(RenderGuiEvent.Pre event) { drawingWorld = false; }

    public static void received(SuitNetwork.PoseOf news) {
        var pose = news.pose();
        Told told = OTHERS.computeIfAbsent(news.player(), id -> new Told());
        told.free = pose.free();
        told.floating = pose.floating();
        told.pushing = pose.pushing();
        told.jets = pose.jets();
        told.deck = pose.deck();
        told.pitch = pose.pitch();
        if (!pose.free()) { told.at = 0; return; }
        Quaterniond now = new Quaterniond(pose.x(), pose.y(), pose.z(), pose.w()).normalize();
        if (told.at == 0) told.from.set(now); else told.from.set(turn(told));
        told.to.set(now);
        told.at = System.nanoTime();
    }
    private static Quaterniond turn(Told told) {
        double share = Math.clamp((System.nanoTime() - told.at) / 1.0E8, 0, 1);
        return new Quaterniond(told.from).slerp(told.to, share);
    }

    @Nullable private static Quaterniond turnOf(LivingEntity entity) {
        var game = Minecraft.getInstance();
        if (entity == game.player) return !SuitFlight.rules() ? null : new Quaterniond(SuitFlight.mode() == SuitFlight.Mode.DECK ? SuitFlight.body() : SuitFlight.shown());
        Told told = OTHERS.get(entity.getId());
        return told == null || !told.free ? null : turn(told);
    }
    private static float deckPitch(LivingEntity entity) {
        if (entity == Minecraft.getInstance().player) return SuitFlight.mode() == SuitFlight.Mode.DECK ? (float) SuitFlight.deckPitch() : Float.NaN;
        Told told = OTHERS.get(entity.getId());
        return told != null && told.free && told.deck ? told.pitch : Float.NaN;
    }
    private static boolean floating(LivingEntity entity) {
        if (entity == Minecraft.getInstance().player) return SuitFlight.weightless();
        Told told = OTHERS.get(entity.getId());
        return told != null && told.floating;
    }

    private static final class Limbs {
        final FloatPose.Eased eased = new FloatPose.Eased();
        long drawn;
    }
    private static final Map<Integer, Limbs> LIMBS = new HashMap<>();
    public static float ownHold() {
        var player = Minecraft.getInstance().player;
        Limbs limbs = player == null ? null : LIMBS.get(player.getId());
        return limbs == null ? 0 : limbs.eased.hold;
    }
    public static float[] ownLimbs() {
        var player = Minecraft.getInstance().player;
        Limbs limbs = player == null ? null : LIMBS.get(player.getId());
        return limbs == null ? new float[8] : limbs.eased.limbs.clone();
    }
    private static float hold(LivingEntity entity) {
        Limbs limbs = LIMBS.get(entity.getId());
        return limbs == null ? 0 : limbs.eased.hold;
    }

    public static void pose(HumanoidModel<?> model, LivingEntity entity, float age) {
        if (!drawingWorld || age == 0 || !(entity instanceof AbstractClientPlayer) || entity.isPassenger()) return;
        boolean floating = floating(entity), pack = Suit.pack(entity);
        int pushing = pack ? pushing(entity) : 0;
        boolean hovering = !floating && pack && pushing != 0 && !entity.onGround() && !entity.level().dimension().equals(CelestialBodies.SPACE);
        boolean held = floating || hovering;
        Limbs limbs = LIMBS.get(entity.getId());
        if (limbs == null) {
            if (!held) return;
            LIMBS.put(entity.getId(), limbs = new Limbs());
        }
        long now = System.nanoTime();
        double seconds = limbs.drawn == 0 ? 0.05 : Math.min(0.1, (now - limbs.drawn) / 1.0E9);
        limbs.drawn = now;
        limbs.eased.step(seconds, held, FloatPose.limbs(age / 20.0, entity.getId(), pushing, floating || !hovering));
        if (!held && limbs.eased.hold < 0.004f) { LIMBS.remove(entity.getId()); return; }
        float hold = limbs.eased.hold;
        float[] at = limbs.eased.limbs;
        limb(model.rightArm, hold, at[0], at[1]);
        limb(model.leftArm, hold, at[2], at[3]);
        limb(model.rightLeg, hold, at[4], at[5]);
        limb(model.leftLeg, hold, at[6], at[7]);
    }
    private static void limb(ModelPart part, float hold, float x, float z) {
        part.xRot = Mth.lerp(hold, part.xRot, x);
        part.yRot = Mth.lerp(hold, part.yRot, 0);
        part.zRot = Mth.lerp(hold, part.zRot, z);
    }
    public static int pushing(LivingEntity entity) {
        if (entity == Minecraft.getInstance().player) return SuitFlight.pushing();
        Told told = OTHERS.get(entity.getId());
        return told == null ? 0 : told.pushing;
    }
    public static int jets(LivingEntity entity) {
        if (entity == Minecraft.getInstance().player) return SuitFlight.jets();
        Told told = OTHERS.get(entity.getId());
        return told == null ? 0 : told.jets;
    }

    @SubscribeEvent static void before(RenderLivingEvent.Pre<?, ?> event) {
        LivingEntity entity = event.getEntity();
        if (!drawingWorld || !(entity instanceof AbstractClientPlayer) || entity.isPassenger()) return;
        Quaterniond turn = turnOf(entity);
        float hold = hold(entity);
        if (turn == null && hold < 0.004f) return;
        float partial = event.getPartialTick();
        float heading = Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot);
        Quaterniond upright = new Quaterniond().rotationY(Math.PI - Math.toRadians(heading));
        var pose = event.getPoseStack();
        pose.pushPose();
        if (turn != null) {
            Quaterniond by = new Quaterniond(turn).mul(new Quaterniond(upright).conjugate());
            float eye = entity.getEyeHeight();
            pose.translate(0, eye, 0);
            pose.mulPose(new Quaternionf((float) by.x, (float) by.y, (float) by.z, (float) by.w));
            pose.translate(0, -eye, 0);
        }
        if (hold >= 0.004f) {
            double[] sway = FloatPose.body((entity.tickCount + partial) / 20.0, entity.getId());
            Quaterniond body = new Quaterniond().rotateY(sway[1] * hold).rotateX(sway[0] * hold).rotateZ(sway[2] * hold);
            Quaterniond inWorld = new Quaterniond(upright).mul(body).mul(new Quaterniond(upright).conjugate());
            double middle = entity.getBbHeight() / 2;
            pose.translate(0, middle + sway[3] * hold, 0);
            pose.mulPose(new Quaternionf((float) inWorld.x, (float) inWorld.y, (float) inWorld.z, (float) inWorld.w));
            pose.translate(0, -middle, 0);
        }
        if (floating(entity)) {
            entity.walkAnimation.update(0, 1);
            entity.walkAnimation.update(0, 1);
        }
        TURNED.put(entity, new Kept(turn != null, entity.yHeadRot, entity.yHeadRotO, entity.getXRot(), entity.xRotO));
        if (turn != null) {
            float pitch = deckPitch(entity);
            entity.yHeadRot = entity.yBodyRot;
            entity.yHeadRotO = entity.yBodyRotO;
            entity.setXRot(Float.isNaN(pitch) ? 0 : pitch);
            entity.xRotO = Float.isNaN(pitch) ? 0 : pitch;
        }
    }
    @SubscribeEvent static void after(RenderLivingEvent.Post<?, ?> event) {
        Kept kept = TURNED.remove(event.getEntity());
        if (kept == null) return;
        LivingEntity entity = event.getEntity();
        if (kept.head()) {
            entity.yHeadRot = kept.headYaw();
            entity.yHeadRotO = kept.headYawO();
            entity.setXRot(kept.pitch());
            entity.xRotO = kept.pitchO();
        }
        event.getPoseStack().popPose();
    }

    @SubscribeEvent static void arm(RenderArmEvent event) {
        var player = event.getPlayer();
        if (!Suit.pack(player)) return;
        var sleeve = SpaceSuitModel.sleeve(event.getArm());
        if (sleeve == null || !(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) return;
        var model = renderer.getModel();
        model.attackTime = 0;
        model.crouching = false;
        model.swimAmount = 0;
        model.setupAnim(player, 0, 0, 0, 0, 0);
        var arm = event.getArm() == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        arm.xRot = 0;
        sleeve.copyFrom(arm);
        sleeve.render(event.getPoseStack(), event.getMultiBufferSource().getBuffer(RenderType.armorCutoutNoCull(SpaceSuitModel.TEXTURE)),
                event.getPackedLight(), OverlayTexture.NO_OVERLAY);
    }

    @SubscribeEvent static void left(ClientPlayerNetworkEvent.LoggingOut event) { OTHERS.clear(); TURNED.clear(); LIMBS.clear(); }

    private SuitPoses() {}
}
