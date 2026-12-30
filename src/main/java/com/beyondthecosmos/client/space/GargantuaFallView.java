package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.client.rocketry.ReentryFeel;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.GargantuaFall;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceFrame;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/** Falling into Gargantua as the faller sees it, and as others near see them. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class GargantuaFallView {
    private static ShaderInstance shader;
    static void setShader(@Nullable ShaderInstance loaded) { shader = loaded; }

    public static final double READOUT_WITHIN = 6, RUMBLE_WITHIN = 2;
    static final double TURNED = 1.4, STRETCH_FROM = 4.5, FLASH_RISE = 0.45, FLASH_FADE = 1.2;
    public static final double GHOST_SECONDS = 15;
    private static final double BODY = 1.8, G = 11.0;

    private static double near = Double.POSITIVE_INFINITY;
    private static boolean rideOn, rideTold;
    private static int rideId;
    private static double rideClock, rideSeconds = GargantuaFall.RIDE_SECONDS;
    private static long rideNanos;
    private static boolean rideCreative, boomed;
    private static Vec3 outward = new Vec3(0, 1, 0);
    private static float fromYaw, fromPitch;
    public static volatile int rides, ghostsSeen;

    public static void rideBegun(int id, int ticks, boolean creative, Vec3 crossed) {
        var game = Minecraft.getInstance();
        rideOn = true;
        rideTold = false;
        rideId = id;
        rideClock = 0;
        rideNanos = System.nanoTime();
        rideSeconds = ticks / 20.0;
        rideCreative = creative;
        Vec3 out = crossed.subtract(Gargantua.ORIGIN);
        outward = out.lengthSqr() > 1 ? out.normalize() : new Vec3(0, 1, 0);
        boomed = false;
        if (game.player != null) { fromYaw = game.player.getYRot(); fromPitch = game.player.getXRot(); }
        rides++;
        BeyondTheCosmos.LOGGER.info("Gargantua: past its horizon, {} s to its middle{}", String.format(Locale.ROOT, "%.0f", rideSeconds),
                creative ? " (creative: out by the far mouth then)" : "");
    }

    public static void froze(UUID id, String name, Vec3 place, float yaw) {
        var game = Minecraft.getInstance();
        PlayerSkin skin = null;
        if (game.getConnection() != null) {
            PlayerInfo info = game.getConnection().getPlayerInfo(id);
            if (info != null) skin = info.getSkin();
        }
        if (skin == null) skin = game.getSkinManager().getInsecureSkin(new GameProfile(id, name));
        GHOSTS.add(new Ghost(id, place, yaw, game.level == null ? 0 : game.level.getGameTime(), skin));
        ghostsSeen++;
    }

    private static double clock() {
        var game = Minecraft.getInstance();
        return game.level == null ? 0 : game.level.getGameTime() + game.getTimer().getGameTimeDeltaPartialTick(false);
    }
    public static double seconds() {
        if (!rideOn) return 0;
        long now = System.nanoTime();
        if (!Minecraft.getInstance().isPaused()) rideClock += Math.clamp((now - rideNanos) / 1.0e9, 0, 1);
        rideNanos = now;
        return rideClock;
    }
    public static boolean riding() { return rideOn && seconds() < rideSeconds + FLASH_FADE; }
    public static boolean insideRide() { return rideOn && seconds() < rideSeconds; }
    public static double rideSeconds() { return rideSeconds; }
    public static double near() { return near; }

    public static double dilation() { return near > 1.000001 ? 1 / Math.sqrt(1 - 1 / near) : Double.POSITIVE_INFINITY; }
    public static double timeRate() {
        if (insideRide()) return Math.min(400, 30 * Math.exp(seconds() * 0.35));
        if (!(near < READOUT_WITHIN)) return 1;
        double d = dilation();
        return Double.isFinite(d) ? Math.min(30, d) : 30;
    }
    public static double blueshift() {
        if (riding()) return Math.min(1, 0.85 + 0.15 * seconds() / rideSeconds);
        if (!(near < READOUT_WITHIN)) return 0;
        double d = dilation();
        return Double.isFinite(d) ? 1 - Math.exp(-(d - 1) / 2.5) : 1;
    }
    public static double stretch() {
        if (!insideRide()) return 0;
        double k = Math.clamp((seconds() - STRETCH_FROM) / (rideSeconds - STRETCH_FROM), 0, 1);
        return k * k;
    }
    public static double flash() {
        if (!riding()) return 0;
        double t = seconds();
        if (t < rideSeconds - FLASH_RISE) return 0;
        if (t < rideSeconds) return (t - (rideSeconds - FLASH_RISE)) / FLASH_RISE;
        return Math.max(0, 1 - (t - rideSeconds) / FLASH_FADE);
    }
    public static double rideEye() {
        double t = Math.clamp(seconds() / (rideSeconds * 0.8), 0, 1);
        return 1.000005 + 0.06 * Math.pow(1 - t, 4);
    }
    public static double hovering() {
        if (!insideRide()) return 0;
        double k = Math.clamp(seconds() / 1.2, 0, 1);
        return k * k * (3 - 2 * k);
    }
    public static double windowAngle() {
        if (!insideRide()) return -1;
        double r = rideEye();
        return Math.asin(Math.min(1, 1.5 * Math.sqrt(3) / r * Math.sqrt(Math.max(0, 1 - 1 / r))));
    }
    public static Vec3 eye(Vec3 eye) {
        if (!insideRide() || eye.lengthSqr() > 1.44) return eye;
        return outward.scale(rideEye());
    }
    public static double tidal() {
        double atHorizon = 2 * Gargantua.MU * BODY / Math.pow(Gargantua.HORIZON, 3) / G;
        if (insideRide()) {
            double k = Math.pow(Math.clamp(seconds() / rideSeconds, 0, 1), 2.2);
            return Math.pow(10, Mth.lerp(k, Math.log10(atHorizon), 6));
        }
        double r = near * Gargantua.HORIZON;
        return 2 * Gargantua.MU * BODY / (r * r * r) / G;
    }
    public static boolean readoutShown() {
        var game = Minecraft.getInstance();
        return game.level != null && game.player != null && !game.options.hideGui
                && (insideRide() || near < READOUT_WITHIN && game.level.dimension().equals(CelestialBodies.SPACE));
    }

    @Nullable private static Rumble rumble;
    @SubscribeEvent static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (game.player == null || game.level == null) {
            near = Double.POSITIVE_INFINITY;
            if (rumble != null) { rumble.end(); rumble = null; }
            return;
        }
        if (game.level.dimension().equals(CelestialBodies.SPACE)) {
            Vec3 place = SpaceFrame.toTrue(game.player.position(), game.level.getGameTime());
            near = Gargantua.holds(place) ? place.distanceTo(Gargantua.ORIGIN) / Gargantua.HORIZON : Double.POSITIVE_INFINITY;
        } else near = Double.POSITIVE_INFINITY;
        if (rideOn && !rideTold && seconds() >= rideSeconds) {
            rideTold = true;
            PacketDistributor.sendToServer(new GargantuaFall.RideOver(rideId));
        }
        if (rideOn && !riding()) rideOn = false;
        float volume = 0, pitch = 0.5f;
        if (insideRide()) {
            double k = seconds() / rideSeconds;
            volume = (float) (0.8 + 0.2 * k);
            pitch = (float) (0.75 + 1.25 * k * k);
        } else if (near < RUMBLE_WITHIN && !game.isPaused()) {
            double k = Math.clamp((RUMBLE_WITHIN - near) / (RUMBLE_WITHIN - 1), 0, 1);
            volume = (float) (0.15 + 0.55 * k);
            pitch = (float) (0.5 + 0.25 * k);
        }
        if (volume > 0.02f) {
            if (rumble == null || rumble.isStopped()) {
                rumble = new Rumble(SoundEvents.AMBIENT_UNDERWATER_LOOP);
                game.getSoundManager().play(rumble);
            }
            rumble.wantedVolume = volume;
            rumble.wantedPitch = pitch;
        } else if (rumble != null) rumble.wantedVolume = 0;
        if (insideRide() && !boomed && seconds() > rideSeconds - 0.15) {
            boomed = true;
            game.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_SONIC_BOOM, 0.5f, 1.0f));
        }
    }
    public static boolean rumbling() { return rumble != null && !rumble.isStopped() && rumble.wantedVolume > 0.02f; }
    public static boolean rumbleSounding() { return rumble != null && Minecraft.getInstance().getSoundManager().isActive(rumble); }
    public static Vec3 outward() { return outward; }
    private static final class Rumble extends AbstractTickableSoundInstance {
        float wantedVolume, wantedPitch = 0.5f;
        Rumble(SoundEvent sound) {
            super(sound, SoundSource.AMBIENT, RandomSource.create());
            looping = true;
            delay = 0;
            volume = 0.01f;
            pitch = 0.5f;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
        }
        @Override public void tick() {
            volume = Mth.clamp(volume + (wantedVolume - volume) * 0.15f, 0, 1);
            pitch = Mth.clamp(pitch + (wantedPitch - pitch) * 0.15f, 0.5f, 2);
            if (wantedVolume < 0.02f && volume < 0.02f) stop();
        }
        void end() { stop(); }
    }

    @SubscribeEvent static void beforeFrame(RenderFrameEvent.Pre event) {
        if (!insideRide()) return;
        var game = Minecraft.getInstance();
        if (game.player == null || game.level == null || !game.level.dimension().equals(CelestialBodies.SPACE)) return;
        float yaw = (float) Math.toDegrees(Math.atan2(-outward.x, outward.z)), pitch = (float) Math.toDegrees(-Math.asin(Math.clamp(outward.y, -1, 1)));
        double k = Math.clamp(seconds() / TURNED, 0, 1);
        k = k * k * (3 - 2 * k);
        float y = fromYaw + (float) (Mth.wrapDegrees(yaw - fromYaw) * k), x = Mth.lerp((float) k, fromPitch, pitch);
        game.player.setYRot(y);
        game.player.setXRot(x);
        game.player.yRotO = y;
        game.player.xRotO = x;
        game.player.setYHeadRot(y);
        game.player.yHeadRotO = y;
    }
    @SubscribeEvent static void shake(ViewportEvent.ComputeCameraAngles event) {
        float amount = (float) stretch() * 2.5f;
        float degrees = ReentryFeel.degrees(amount);
        if (amount < 0.01f || degrees <= 0) return;
        double t = clock();
        event.setYaw(event.getYaw() + degrees * wobble(t, 0.7));
        event.setPitch(event.getPitch() + degrees * wobble(t, 1.9));
        event.setRoll(event.getRoll() + 1.6f * degrees * wobble(t, 3.3));
    }
    private static float wobble(double t, double seed) {
        return (float) (0.5 * Math.sin(t * 2.7 + seed) + 0.3 * Math.sin(t * 4.9 + seed * 2.3) + 0.2 * Math.sin(t * 8.3 + seed * 5.1));
    }
    @SubscribeEvent static void hand(RenderHandEvent event) { if (insideRide()) event.setCanceled(true); }

    @Nullable private static TextureTarget source, result, sky;
    @Nullable private static Matrix4f projection;
    private static long skyDrawn = -1;
    private static double overlayBlue() { return ShaderPacks.inUse() ? 0 : blueshift(); }
    private static boolean overlaid() { return overlayBlue() >= 0.005 || riding(); }
    @SubscribeEvent static void afterLevel(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) drawGhosts(event);
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        projection = new Matrix4f(event.getProjectionMatrix());
        var game = Minecraft.getInstance();
        if (shader == null || game.level == null || !overlaid() || ShaderPacks.inUse()) return;
        var main = game.getMainRenderTarget();
        sky = sized(sky, main);
        pass(1, main.getColorTextureId(), main.getDepthTextureId(), sky);
        RenderSystem.disableBlend();
        skyDrawn = game.level.getGameTime();
    }
    @SubscribeEvent static void overWorld(RenderGuiEvent.Pre event) {
        var game = Minecraft.getInstance();
        if (game.level == null) return;
        double blue = overlayBlue(), flash = flash();
        if (!overlaid()) return;
        int width = game.getWindow().getGuiScaledWidth(), height = game.getWindow().getGuiScaledHeight();
        if (shader == null || projection == null) {
            int alpha = (int) (255 * flash);
            if (alpha > 2) event.getGuiGraphics().fill(0, 0, width, height, (alpha << 24) | 0xFFFFFF);
            return;
        }
        var main = game.getMainRenderTarget();
        source = sized(source, main);
        result = sized(result, main);
        boolean masked = sky != null && skyDrawn >= game.level.getGameTime() - 1;
        blit(main.frameBufferId, source.frameBufferId, main);
        shader.safeGetUniform("Blue").set((float) blue);
        shader.safeGetUniform("UseDepth").set(masked ? 1f : 0f);
        var turn = new Quaternionf(game.gameRenderer.getMainCamera().rotation()).conjugate();
        Vec3 axis = GargantuaSky.AXIS_Y, up = axis.subtract(outward.scale(axis.dot(outward)));
        up = up.lengthSqr() < 1.0E-6 ? new Vec3(1, 0, 0) : up.normalize();
        var middle = new Vector3f((float) outward.x, (float) outward.y, (float) outward.z).rotate(turn);
        var across = new Vector3f((float) up.x, (float) up.y, (float) up.z).rotate(turn);
        shader.safeGetUniform("Middle").set(middle.x, middle.y, middle.z);
        shader.safeGetUniform("SquareUp").set(across.x, across.y, across.z);
        shader.safeGetUniform("Ring").set((float) hovering());
        shader.safeGetUniform("Window").set((float) windowAngle());
        shader.safeGetUniform("Stretch").set((float) stretch());
        shader.safeGetUniform("Flash").set((float) flash);
        shader.safeGetUniform("Cube").set(PlanetShape.round() ? 0f : 1f);
        shader.safeGetUniform("Time").set((float) (clock() / 20.0 % 1000));
        pass(0, source.getColorTextureId(), masked ? sky.getColorTextureId() : source.getColorTextureId(), result);
        blit(result.frameBufferId, main.frameBufferId, main);
        main.bindWrite(true);
    }
    private static void pass(float mode, int first, int second, TextureTarget into) {
        var game = Minecraft.getInstance();
        into.bindWrite(true);
        float tanX = 1 / projection.m00(), tanY = 1 / projection.m11();
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting oldSorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        int was0 = RenderSystem.getShaderTexture(0), was1 = RenderSystem.getShaderTexture(1);
        try {
            shader.safeGetUniform("Mode").set(mode);
            RenderSystem.setShaderTexture(0, first);
            RenderSystem.setShaderTexture(1, second);
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableBlend();
            RenderSystem.disableCull();
            RenderSystem.setShader(() -> shader);
            BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
            float x = tanX * 50, y = tanY * 50;
            buffer.addVertex(-x, -y, -50);
            buffer.addVertex(x, -y, -50);
            buffer.addVertex(x, y, -50);
            buffer.addVertex(-x, y, -50);
            BufferUploader.drawWithShader(buffer.buildOrThrow());
        } finally {
            RenderSystem.setShaderTexture(0, was0);
            RenderSystem.setShaderTexture(1, was1);
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            RenderSystem.enableCull();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
        }
        game.getMainRenderTarget().bindWrite(true);
    }
    private static TextureTarget sized(@Nullable TextureTarget target, RenderTarget main) {
        if (target == null) return new TextureTarget(main.width, main.height, false, Minecraft.ON_OSX);
        if (target.width != main.width || target.height != main.height) target.resize(main.width, main.height, Minecraft.ON_OSX);
        return target;
    }
    private static void blit(int from, int to, RenderTarget size) {
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, from);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, to);
        GlStateManager._glBlitFrameBuffer(0, 0, size.width, size.height, 0, 0, size.width, size.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
    }

    @SubscribeEvent static void readout(RenderGuiEvent.Post event) {
        if (!readoutShown()) return;
        var game = Minecraft.getInstance();
        var graphics = event.getGuiGraphics();
        List<Component> lines = new ArrayList<>();
        double tides = tidal();
        if (insideRide()) {
            lines.add(Component.translatable("hud.beyondthecosmos.gargantua.readout.inside", String.format(Locale.ROOT, "%.1f", Math.max(0, rideSeconds - seconds()))));
            lines.add(Component.translatable("hud.beyondthecosmos.gargantua.readout.outside"));
        } else {
            lines.add(Component.translatable("hud.beyondthecosmos.gargantua.readout.horizon", String.format(Locale.ROOT, "%,.0f", Math.max(0, (near - 1) * Gargantua.HORIZON))));
            double d = dilation();
            lines.add(Component.translatable("hud.beyondthecosmos.gargantua.readout.dilation", d < 100 ? String.format(Locale.ROOT, "%.2f", d) : String.format(Locale.ROOT, "%,.0f", d)));
        }
        lines.add(Component.translatable("hud.beyondthecosmos.gargantua.readout.tidal", gees(tides)));
        int width = game.getWindow().getGuiScaledWidth();
        int y = 6;
        double heat = Math.clamp(Math.log10(Math.max(tides, 1e-12)) / 4, 0, 1);
        for (int i = 0; i < lines.size(); i++) {
            Component line = lines.get(i);
            int w = game.font.width(line);
            int color = i == lines.size() - 1 ? lerpColor(0xD6E8FF, 0xFF5A3C, heat) : 0xD6E8FF;
            graphics.fill(width / 2 - w / 2 - 3, y - 2, width / 2 + w / 2 + 3, y + 9, 0x66000000);
            graphics.drawString(game.font, line, width / 2 - w / 2, y, color, true);
            y += 11;
        }
    }
    static String gees(double g) {
        if (g < 0.01) return String.format(Locale.ROOT, "%.1e", g);
        if (g < 100) return String.format(Locale.ROOT, "%.2f", g);
        return String.format(Locale.ROOT, "%,.0f", g);
    }
    private static int lerpColor(int a, int b, double k) {
        int r = (int) Mth.lerp(k, (a >> 16) & 255, (b >> 16) & 255), g = (int) Mth.lerp(k, (a >> 8) & 255, (b >> 8) & 255), bl = (int) Mth.lerp(k, a & 255, b & 255);
        return (r << 16) | (g << 8) | bl;
    }

    private record Ghost(UUID id, Vec3 place, float yaw, long began, PlayerSkin skin) {}
    private static final List<Ghost> GHOSTS = new ArrayList<>();
    @Nullable private static PlayerModel<LivingEntity> wide, slim;
    public static int ghosts() { return GHOSTS.size(); }
    @Nullable public static Vec3 lastGhost() { return GHOSTS.isEmpty() ? null : GHOSTS.get(GHOSTS.size() - 1).place(); }

    private static void drawGhosts(RenderLevelStageEvent event) {
        var game = Minecraft.getInstance();
        if (GHOSTS.isEmpty()) return;
        if (game.level == null || !game.level.dimension().equals(CelestialBodies.SPACE)) { GHOSTS.clear(); return; }
        double now = clock();
        GHOSTS.removeIf(ghost -> (now - ghost.began()) / 20.0 > GHOST_SECONDS);
        if (wide == null) {
            wide = new PlayerModel<>(game.getEntityModels().bakeLayer(ModelLayers.PLAYER), false);
            slim = new PlayerModel<>(game.getEntityModels().bakeLayer(ModelLayers.PLAYER_SLIM), true);
        }
        Vec3 camera = event.getCamera().getPosition();
        var buffers = game.renderBuffers().bufferSource();
        Set<ResourceLocation> used = new HashSet<>();
        var pose = new PoseStack();
        boolean pack = ShaderPacks.inUse();
        for (Ghost ghost : GHOSTS) {
            double age = (now - ghost.began()) / 20.0;
            float fade = (float) (Math.exp(-age / 6) * (1 - smooth(GHOST_SECONDS - 3, GHOST_SECONDS, age)));
            int alpha = (int) (255 * fade);
            if (alpha < 3) continue;
            float redden = (float) smooth(0, 6, age);
            int color, glow = 0;
            if (pack) {
                color = 0xFF000000 | (alpha << 16) | ((int) (alpha * (1 - 0.8 * redden)) << 8) | (int) (alpha * (1 - 0.85 * redden));
            } else {
                int skinAlpha = (int) (alpha * (1 - 0.7 * redden)), glowAlpha = (int) (alpha * 0.85 * redden);
                color = (skinAlpha << 24) | 0xFFFFFF;
                if (glowAlpha > 2) glow = (glowAlpha << 24) | (255 << 16) | (45 << 8) | 30;
            }
            Vec3 toHole = Gargantua.ORIGIN.subtract(ghost.place()).normalize();
            Vec3 truly = ghost.place().add(toHole.scale(3 * (1 - Math.exp(-age / 2))));
            Vec3 local = SpaceFrame.toLocal(truly, camera, game.level.getGameTime());
            if (local.distanceToSqr(camera) > 512 * 512) continue;
            ResourceLocation skin = ghost.skin().texture();
            used.add(skin);
            PlayerModel<LivingEntity> model = ghost.skin().model() == PlayerSkin.Model.SLIM ? slim : wide;
            pose.pushPose();
            pose.translate(local.x - camera.x, local.y - camera.y, local.z - camera.z);
            pose.mulPose(Axis.YP.rotationDegrees(180 - ghost.yaw()));
            pose.scale(-1, -1, 1);
            pose.translate(0, -1.501, 0);
            model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(skin)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, color);
            if (glow != 0) model.renderToBuffer(pose, buffers.getBuffer(RenderType.entityTranslucent(WHITE)), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glow);
            pose.popPose();
        }
        for (ResourceLocation skin : used) buffers.endBatch(RenderType.entityTranslucent(skin));
        buffers.endBatch(RenderType.entityTranslucent(WHITE));
    }
    private static final ResourceLocation WHITE = CelestialBodies.id("textures/misc/white.png");
    private static double smooth(double from, double to, double x) {
        double k = Math.clamp((x - from) / (to - from), 0, 1);
        return k * k * (3 - 2 * k);
    }

    @SubscribeEvent static void leftGame(ClientPlayerNetworkEvent.LoggingOut event) {
        rideOn = false;
        GHOSTS.clear();
        near = Double.POSITIVE_INFINITY;
        if (rumble != null) { rumble.end(); rumble = null; }
    }

    private GargantuaFallView() {}
}
