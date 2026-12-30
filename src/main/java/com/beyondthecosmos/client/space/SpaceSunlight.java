package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.CosmosClientConfig;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.StarSystem;
import com.beyondthecosmos.space.SunDisc;
import com.mojang.blaze3d.shaders.Uniform;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Light in space without a shader pack. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class SpaceSunlight {
    private static boolean drawing, wasOn, hand, sunKnown;
    private static final Matrix4f VIEW_ROT = new Matrix4f();
    private static final Vector3f SUN = new Vector3f(0, 1, 0), SUN_COLOR = new Vector3f(),
            SHINE = new Vector3f(0, -1, 0), SHINE_COLOR = new Vector3f();
    private static final Vector3f SUNLIGHT = new Vector3f(1.0f, 0.98f, 0.95f);
    private static double sunShare = 1, shineLevel;
    private static String shineFrom = "";
    private static int frame;

    public static boolean on() {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && level.dimension().equals(CelestialBodies.SPACE) && setting() && !ShaderPacks.inUse();
    }

    private static boolean setting() {
        try {
            return CosmosClientConfig.SPACE_SUNLIGHT.get();
        } catch (IllegalStateException notLoaded) {
            return true;
        }
    }

    public static boolean flatShade(Object level) {
        return level == Minecraft.getInstance().level && wasOn;
    }

    public static boolean drawing() { return drawing && !SpaceSunShadows.perspective(); }

    public static Vector3f sun() { return new Vector3f(SUN); }
    public static double sunShare() { return sunShare; }
    public static double shineLevel() { return shineLevel; }
    public static String shineFrom() { return shineFrom; }

    @SubscribeEvent static void tick(ClientTickEvent.Post event) {
        boolean on = on();
        if (!on) drawing = false;
        if (on != wasOn) {
            wasOn = on;
            var renderer = Minecraft.getInstance().levelRenderer;
            if (Minecraft.getInstance().level != null) renderer.allChanged();
        }
    }

    @SubscribeEvent static void stage(RenderLevelStageEvent event) {
        if (SpaceSunShadows.perspective()) return;
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) hand = true;
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY) return;
        hand = false;
        drawing = wasOn && on();
        if (!drawing) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        VIEW_ROT.set(event.getModelViewMatrix());
        VIEW_ROT.setTranslation(0, 0, 0);
        SpaceScene scene = SpaceScene.spaceScene(event.getCamera(), SpaceClock.drawn(mc.level, partial));
        light(scene);
        sunKnown = true;
        frame++;
        SpaceSunShadows.frame(event.getCamera().getPosition());
    }

    public static void beforeWorld(DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 by = movedBy;
        movedBy = Vec3.ZERO;
        if (!wasOn || !sunKnown || mc.level == null || mc.player == null || mc.gameMode == null || !on() || SpaceSunShadows.LATE) {
            if (!wasOn) { sunKnown = false; SpaceSunShadows.forget(); }
            return;
        }
        SpaceSunShadows.drawBeforeFrame(mc.gameRenderer.getMainCamera().getPosition().add(by), SUN, delta);
    }
    private static Vec3 movedBy = Vec3.ZERO;
    static void shifted(Vec3 by) { movedBy = movedBy.add(by); }

    @SubscribeEvent static void gui(RenderGuiEvent.Pre event) { drawing = false; }

    private static void light(SpaceScene scene) {
        Vec3 eye = scene.observerPosition(), sunAt = scene.sunPosition(), toSun = scene.sunDirection();
        double time = scene.gameTime(), sunAway = sunAt.distanceTo(eye);
        double lightSize = scene.system() == StarSystem.GARGANTUA
                ? Gargantua.DISK_OUTER * Gargantua.HORIZON : CelestialBodies.sunHalfSize();
        double sunWide = Math.asin(Math.min(1, lightSize / sunAway));
        double share = 1;
        for (CelestialBody body : CelestialBodies.ALL) {
            Vec3 way = body.center(time).subtract(eye);
            double away = way.length(), radius = body.halfSize();
            if (away < 1.0E-6 || away >= sunAway) continue;
            double apart = Math.acos(Math.clamp(way.scale(1 / away).dot(toSun), -1, 1));
            double wide = Math.asin(Math.min(1, radius / away));
            share = Math.min(share, SunDisc.shown(apart, wide, sunWide));
        }
        sunShare = share;
        SUN.set((float) toSun.x, (float) toSun.y, (float) toSun.z);
        SUN_COLOR.set(SUNLIGHT).mul((float) share);
        Shine shine = planetshine(scene);
        shineLevel = shine.level();
        shineFrom = shine.from();
        SHINE.set((float) shine.way().x, (float) shine.way().y, (float) shine.way().z);
        SHINE_COLOR.set(shine.colour()).mul((float) shine.level());
    }

    public record Shine(String from, Vec3 way, double level, Vector3f colour) {
        public static final Shine NONE = new Shine("", new Vec3(0, -1, 0), 0, new Vector3f());
    }

    static final double SHINE_FAINT = 0.002, SHINE_FULL = 0.008;

    public static Shine planetshine(SpaceScene scene) {
        Vec3 eye = scene.observerPosition();
        double time = scene.gameTime(), best = 0;
        CelestialBody bright = null;
        Vec3 brightWay = null;
        for (CelestialBody body : CelestialBodies.ALL) {
            Vec3 way = body.center(time).subtract(eye);
            double away = way.length(), radius = body.halfSize();
            if (away < 1.0E-6) continue;
            Vec3 toBody = way.scale(1 / away), bodyToSun = scene.sunFrom(body);
            double phase = Math.acos(Math.clamp(-toBody.dot(bodyToSun), -1, 1));
            double lambert = (Math.sin(phase) + (Math.PI - phase) * Math.cos(phase)) / Math.PI;
            double size = Math.min(1, (radius / away) * (radius / away));
            double level = albedo(body) * size * lambert * PlanetLight.sunShare(body, bodyToSun, time);
            if (level > best) {
                best = level;
                bright = body;
                brightWay = toBody;
            }
        }
        double fade = Math.clamp((best - SHINE_FAINT) / (SHINE_FULL - SHINE_FAINT), 0, 1), seen = best * fade * fade * (3 - 2 * fade);
        if (bright == null || seen < 1.0E-4) return Shine.NONE;
        return new Shine(bright.id(), brightWay, seen, tint(bright));
    }

    static double albedo(CelestialBody body) {
        return switch (body.id()) {
            case "earth" -> 0.37;
            case "moon" -> 0.12;
            case "mars" -> 0.17;
            case "venus" -> 0.69;
            case "mercury" -> 0.14;
            case "jupiter" -> 0.54;
            case "saturn" -> 0.50;
            case "titan" -> 0.22;
            case "rhea" -> 0.95;
            case "dione" -> 1.0;
            case "iapetus" -> 0.30;
            case "io" -> 0.63;
            case "europa" -> 0.67;
            case "ganymede" -> 0.43;
            case "callisto" -> 0.22;
            case "pantagruel" -> 0.30;
            case "panurge" -> 0.75;
            case "theleme" -> 0.16;
            default -> 0.10;
        };
    }

    static Vector3f tint(CelestialBody body) {
        return switch (body.id()) {
            case "earth" -> new Vector3f(0.75f, 0.85f, 1.0f);
            case "mars" -> new Vector3f(1.0f, 0.72f, 0.52f);
            case "venus" -> new Vector3f(1.0f, 0.95f, 0.82f);
            case "jupiter" -> new Vector3f(1.0f, 0.92f, 0.80f);
            case "saturn" -> new Vector3f(1.0f, 0.93f, 0.78f);
            case "titan" -> new Vector3f(1.0f, 0.75f, 0.45f);
            case "io" -> new Vector3f(1.0f, 0.95f, 0.70f);
            case "pantagruel" -> new Vector3f(0.70f, 0.88f, 0.90f);
            case "panurge" -> new Vector3f(0.92f, 0.95f, 1.0f);
            case "theleme" -> new Vector3f(1.0f, 0.78f, 0.58f);
            default -> new Vector3f(0.97f, 0.96f, 0.94f);
        };
    }

    public static void apply(ShaderInstance shader) {
        Uniform space = shader.getUniform("BtcSpace");
        if (space == null) return;
        boolean lit = drawing && !SpaceSunShadows.perspective();
        boolean shadows = lit && SpaceSunShadows.ready();
        space.set(lit ? 1f : 0f, shadows ? (hand ? 2f : 1f) : 0f, SpaceSunShadows.texelBlocks(), SpaceSunShadows.depthBias());
        shader.setSampler("BtcShadow", shadows ? SpaceSunShadows.texture() : missing());
        if (!lit) return;
        set(shader, "BtcViewRot", VIEW_ROT);
        set(shader, "BtcSun", SUN);
        set(shader, "BtcSunColor", SUN_COLOR);
        set(shader, "BtcShine", SHINE);
        set(shader, "BtcShineColor", SHINE_COLOR);
        if (shadows) set(shader, "BtcShadowMat", SpaceSunShadows.matrix());
    }

    private static void set(ShaderInstance shader, String name, Vector3f value) {
        Uniform u = shader.getUniform(name);
        if (u != null) u.set(value);
    }

    private static void set(ShaderInstance shader, String name, Matrix4f value) {
        Uniform u = shader.getUniform(name);
        if (u != null) u.set(value);
    }

    public static boolean litNow() { return drawing && !SpaceSunShadows.perspective(); }
    public static Matrix4f viewRot() { return VIEW_ROT; }
    public static Vector3f sunWay() { return SUN; }
    public static Vector3f sunColor() { return SUN_COLOR; }
    public static Vector3f shineWay() { return SHINE; }
    public static Vector3f shineColor() { return SHINE_COLOR; }
    public static int shadowTexture() { return SpaceSunShadows.ready() ? SpaceSunShadows.texture() : -1; }
    public static Matrix4f shadowMatrix() { return SpaceSunShadows.matrix(); }
    public static float[] spaceValues(boolean lit, boolean shadows) {
        return new float[]{lit ? 1f : 0f, shadows ? 1f : 0f, SpaceSunShadows.texelBlocks(), SpaceSunShadows.depthBias()};
    }
    public static int frame() { return frame; }

    private static int missingId = -1;
    public static int missing() {
        if (missingId < 0) missingId = Minecraft.getInstance().getTextureManager().getTexture(MissingTextureAtlasSprite.getLocation()).getId();
        return missingId;
    }

    private SpaceSunlight() {}
}
