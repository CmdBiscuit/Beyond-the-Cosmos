package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.spacecraft.PathfinderGhost;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.TravelPose;
import com.beyondthecosmos.spacecraft.PathfinderEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.function.BooleanSupplier;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** A crossing into or out of space as the player's game sees it. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class CosmosTravelView {
    private static SpaceScene previousScene;
    private static Quaternionf previousRotation = new Quaternionf();
    private static ResourceKey<Level> source;
    private static long recordedAt;
    private static boolean crossing, restoreMouse;
    private static BooleanSupplier ready = () -> false;
    private static TravelPose predicted;
    private static long crossingAt, predictedAt, readySince;
    private static int firstFrame;
    private static float inputYaw, inputPitch;
    public static int liveFrames;
    public static int inputPreservedTransitions;
    public static int renderedCrossings;
    public static int seamlessCrossings;
    private static boolean crossingCounted;

    @SubscribeEvent public static void worldRendered(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || crossing || SpaceSunShadows.perspective()) return;
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null || game.screen != null) return;
        if (CelestialBodies.forSurface(game.level.dimension()).isPresent()
                || game.level.dimension().equals(CelestialBodies.SPACE)) {
            previousScene = scene(event.getCamera(), event.getPartialTick().getGameTimeDeltaPartialTick(false));
            previousRotation = new Quaternionf(event.getCamera().rotation());
            source = game.level.dimension();
            recordedAt = System.nanoTime();
            restoreMouse = game.mouseHandler.isMouseGrabbed();
        }
    }
    private static SpaceScene scene(Camera camera, float partialTick) {
        var level = Minecraft.getInstance().level;
        if (level.dimension().equals(Level.OVERWORLD)) {
            return SpaceScene.earthSky(level, camera, partialTick, 1 - EarthSkyRenderer.ascent(camera.getPosition().y));
        }
        return SpaceScene.from(level, camera, partialTick);
    }
    public static void prepare(TravelPose pose) {
        var player = Minecraft.getInstance().player;
        predicted = pose; predictedAt = System.nanoTime();
        if (player != null) { inputYaw = player.getYRot(); inputPitch = player.getXRot(); }
        CelestialBodies.ALL.stream().filter(b -> b.surfaceDimension().location().equals(pose.dimension())).findFirst()
                .ifPresent(body -> SurfaceTerrainBridge.anchorAt(body, pose.position()));
    }
    static void beginCrossing(BooleanSupplier received) {
        ready = received;
        readySince = 0;
        if (!crossing) crossingAt = System.nanoTime();
        firstFrame = liveFrames;
        crossingCounted = false;
        crossing = true;
    }
    @SubscribeEvent public static void screenOpening(ScreenEvent.Opening event) {
        if (event.getNewScreen() instanceof CosmosTransitionScreen) {
            var options = Minecraft.getInstance().options;
            if (options.keyJump.isDown() || options.keyUp.isDown()) inputPreservedTransitions++;
            event.setCanceled(true);
            endLoading(Minecraft.getInstance());
        }
    }
    private static void endLoading(Minecraft game) { if (game.screen instanceof ReceivingLevelScreen) game.setScreen(null); }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        if (!crossing) return;
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null) return;
        if (predicted != null && System.nanoTime() - predictedAt > 10_000_000_000L) predicted = null;
        boolean positioned = predicted == null || (game.level.dimension().location().equals(predicted.dimension())
                && game.player.position().distanceTo(predicted.position()) < 16);
        boolean received = ready.getAsBoolean();
        if (!received) readySince = 0;
        else if (readySince == 0) readySince = System.nanoTime();
        boolean settled = received && System.nanoTime() - readySince > 2_000_000_000L;
        if ((positioned || settled) && liveFrames > firstFrame && received) { crossing = false; predicted = null; }
        if (System.nanoTime() - crossingAt > 30_000_000_000L) { crossing = false; predicted = null; }
    }
    @SubscribeEvent public static void frame(RenderFrameEvent.Post event) {
        var game = Minecraft.getInstance();
        boolean crewArrived = PathfinderGhost.bridging()
                || (game.player != null && game.player.getVehicle() instanceof PathfinderEntity && game.level != null && !game.level.dimension().equals(source));
        if (!crossing || crewArrived || game.level == null || game.screen != null) return;
        if (source != null && game.level.dimension().equals(source)) return;
        crossing = false;
        predicted = null;
        if (!crossingCounted) { crossingCounted = true; renderedCrossings++; seamlessCrossings++; }
    }

    private static long arrivedAt;
    @Nullable private static ResourceKey<Level> arrivedIn;
    public static void placeArrival() {
        var game = Minecraft.getInstance();
        var player = game.player;
        if (player == null || game.level == null || predicted == null || !game.level.dimension().location().equals(predicted.dimension())
                || System.nanoTime() - predictedAt > 10_000_000_000L) return;
        Vec3 at = predicted.position();
        player.moveTo(at.x, at.y, at.z, predicted.yaw(), predicted.pitch());
        player.setOldPosAndRot();
        player.yHeadRot = player.yHeadRotO = player.yBodyRot = player.yBodyRotO = predicted.yaw();
        arrivedAt = System.nanoTime();
        arrivedIn = game.level.dimension();
    }
    public static void swappedInto(ResourceKey<Level> dimension) {
        crossing = false;
        predicted = null;
        arrivedAt = System.nanoTime();
        arrivedIn = dimension;
        renderedCrossings++;
        seamlessCrossings++;
        endLoading(Minecraft.getInstance());
        var options = Minecraft.getInstance().options;
        if (options.keyJump.isDown() || options.keyUp.isDown()) inputPreservedTransitions++;
    }
    static void shifted() {
        arrivedAt = System.nanoTime();
        arrivedIn = CelestialBodies.SPACE;
    }
    public static boolean flyingOnWithoutGround(Player player) {
        if (arrivedIn == null || !player.level().dimension().equals(arrivedIn) || System.nanoTime() - arrivedAt > 10_000_000_000L) return false;
        var body = CelestialBodies.forSurface(arrivedIn);
        return body.isPresent() ? player.getY() > body.get().exitAltitude() - 96 : arrivedIn.equals(CelestialBodies.SPACE);
    }
    static void arrived() { crossing = false; }
    public static boolean hasView() { return crossing; }
    public static float revealProgress() { return -1; }
    static boolean shouldRestoreMouse() { return restoreMouse; }

    static void draw(GuiGraphics gui, float unused) {
        var game = Minecraft.getInstance();
        if (!crossing || game.level == null) return;
        float partial = game.getTimer().getGameTimeDeltaPartialTick(false);
        LiveCamera camera = new LiveCamera();
        SpaceScene current;
        Quaternionf rotation;
        boolean positioned = predicted != null && game.level.dimension().location().equals(predicted.dimension())
                && game.player != null && game.player.position().distanceTo(predicted.position()) < 16;
        if (predicted != null && !positioned && game.player != null) {
            camera.setup(game.level, game.player, false, false, partial);
            double elapsed = Math.min(20, (System.nanoTime() - predictedAt) / 50_000_000.0);
            Vec3 feet = predicted.position().add(predicted.velocity().scale(elapsed));
            float yaw = predicted.yaw() + Mth.wrapDegrees(game.player.getYRot() - inputYaw);
            float pitch = Math.clamp(predicted.pitch() + game.player.getXRot() - inputPitch, -90, 90);
            double time = game.level.getGameTime() + (double) partial;
            Vec3 eye = feet.add(0, game.player.getEyeHeight(), 0);
            boolean toSpace = predicted.dimension().equals(CelestialBodies.SPACE.location());
            camera.pose(eye, yaw, pitch, toSpace ? SpaceFrameCamera.rollAt(eye, time, yaw, pitch) : 0);
            if (toSpace) {
                current = SpaceScene.spaceScene(camera, time);
            } else {
                var body = CelestialBodies.ALL.stream().filter(b -> b.surfaceDimension().location().equals(predicted.dimension())).findFirst().orElse(CelestialBodies.EARTH);
                current = new SpaceScene(body.spacePosition(eye,time), body, body.frameAt(eye.x,eye.z,time), time, 0, game.level.getDayTime(),
                        SpaceScene.sunFor(body, eye, time));
            }
            rotation = camera.rotation();
        } else if (game.player != null && !game.level.dimension().equals(source)) {
            camera.setup(game.level, game.player, false, false, partial);
            if (game.level.dimension().equals(CelestialBodies.SPACE)) camera.pose(camera.getPosition(), camera.getYRot(), camera.getXRot(),
                    SpaceFrameCamera.rollAt(camera.getPosition(), SpaceClock.drawn(game.level, partial), camera.getYRot(), camera.getXRot()));
            current = scene(camera, partial);
            rotation = camera.rotation();
        } else if (previousScene != null) {
            double time = previousScene.gameTime() + (System.nanoTime() - recordedAt) / 50_000_000.0;
            current = new SpaceScene(previousScene.observerPosition(), previousScene.surfaceBody(), previousScene.localFrame(), time, previousScene.haze(), game.level.getDayTime(),
                    previousScene.surfaceBody() != null ? previousScene.sunPosition() : CelestialBodies.sunPosition(time));
            rotation = previousRotation;
            if (game.player != null) {
                camera.setup(game.level, game.player, false, false, partial);
                rotation = camera.rotation();
            }
        } else {
            if (game.player == null) return;
            camera.setup(game.level, game.player, false, false, partial);
            current = scene(camera, partial);
            rotation = camera.rotation();
        }
        current = new SpaceScene(current.observerPosition(), null, current.localFrame(), current.gameTime(), current.haze(), current.dayTime(), current.sunPosition());
        gui.flush();
        Matrix4f savedProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix(); modelView.identity(); RenderSystem.applyModelViewMatrix();
        Matrix4f projection = game.gameRenderer.getProjectionMatrix(game.options.fov().get());
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.clearColor(0,0,0,1); RenderSystem.clear(16384 | 256, Minecraft.ON_OSX);
        try {
            SpaceSkyRenderer.renderScene(current, partial, new Matrix4f().rotation(new Quaternionf(rotation).conjugate()), camera, projection, () -> {});
            liveFrames++;
            if (!crossingCounted) { crossingCounted = true; renderedCrossings++; }
        } finally {
            modelView.popMatrix(); RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(savedProjection, VertexSorting.ORTHOGRAPHIC_Z);
        }
    }
    @SubscribeEvent public static void respawned(ClientPlayerNetworkEvent.Clone event) {
        if (event.getOldPlayer().isDeadOrDying()) { predicted = null; crossing = false; }
    }
    @SubscribeEvent public static void disconnected(ClientPlayerNetworkEvent.LoggingOut event) {
        previousScene = null; crossing = false; source = null; restoreMouse = false; predicted = null;
    }
    private static final class LiveCamera extends Camera {
        void pose(Vec3 position, float yaw, float pitch, float roll) { setPosition(position); setRotation(yaw,pitch,roll); }
    }
    private CosmosTravelView() {}
}
