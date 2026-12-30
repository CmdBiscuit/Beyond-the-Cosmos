package com.beyondthecosmos.client.map;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.client.space.PackSky;
import com.beyondthecosmos.client.space.PackSkyLayer;
import com.beyondthecosmos.client.space.SpaceNavigationHud;
import com.beyondthecosmos.client.space.SpaceScene;
import com.beyondthecosmos.client.space.SpaceSunShadows;
import com.beyondthecosmos.space.CelestialBodies;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** The pointer to the world picked on the solar system map. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class WorldPointer {
    @Nullable private static MapWorld target;
    private static final Matrix4f VIEW = new Matrix4f(), PROJECTION = new Matrix4f();
    private static boolean viewKnown;

    @Nullable public static MapWorld target() { return target; }
    public static void point(@Nullable MapWorld world) { target = world; }

    @SubscribeEvent static void worldDrawn(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || SpaceSunShadows.perspective()) return;
        VIEW.set(event.getModelViewMatrix());
        PROJECTION.set(event.getProjectionMatrix());
        viewKnown = true;
    }
    @SubscribeEvent static void leftGame(ClientPlayerNetworkEvent.LoggingOut event) { target = null; viewKnown = false; }

    @Nullable public static SpaceScene scene(ClientLevel level, Camera camera, float partialTick) {
        var dimension = level.dimension();
        SpaceScene scene;
        if (dimension.equals(Level.OVERWORLD)) scene = SpaceScene.earthSky(level, camera, partialTick, 0);
        else if (dimension.equals(CelestialBodies.SPACE) || CelestialBodies.forSurface(dimension).isPresent()) scene = SpaceScene.from(level, camera, partialTick);
        else return null;
        if (!packSun(level)) return scene;
        Vec3 local = PackSky.packSun(level.getTimeOfDay(partialTick));
        var frame = scene.localFrame();
        Vec3 sun = scene.observerPosition().add((frame == null ? local : frame.toSpace(local)).scale(scene.sunPosition().distanceTo(scene.observerPosition())));
        return new SpaceScene(scene.observerPosition(), scene.surfaceBody(), frame, scene.gameTime(), scene.haze(), scene.dayTime(), sun);
    }
    public static boolean packSun(ClientLevel level) {
        return PackSky.active(level) || ShaderPacks.inUse()
                && PackSkyLayer.edition() && CelestialBodies.isCosmos(level.dimension());
    }
    @Nullable public static Vec3 skyDirection(SpaceScene scene, MapWorld world) {
        if (world.body() != null && world.body() == scene.surfaceBody()) return null;
        Vec3 at = world == MapWorld.SUN ? scene.sunPosition() : world.spacePosition(scene.gameTime());
        return scene.directionToLocal(at.subtract(scene.observerPosition())).normalize();
    }

    public record Marker(MapWorld world, Vec3 direction, double distance, boolean inView, float x, float y,
                         float arrowX, float arrowY, float arrowAngle, boolean belowHorizon) {}
    @Nullable private static Marker last;
    @Nullable public static Marker lastMarker() { return last; }

    public static void render(GuiGraphics gui, DeltaTracker delta) {
        last = null;
        var game = Minecraft.getInstance();
        if (target == null || game.level == null || game.player == null || game.options.hideGui || game.screen != null || !viewKnown) return;
        float partialTick = delta.getGameTimeDeltaPartialTick(false);
        var scene = scene(game.level, game.gameRenderer.getMainCamera(), partialTick);
        if (scene == null) return;
        Vec3 direction = skyDirection(scene, target);
        if (direction == null) return;
        int width = gui.guiWidth(), height = gui.guiHeight();
        double distance = target.distanceFrom(scene.observerPosition(), scene.gameTime());
        boolean below = scene.surfaceBody() != null && direction.y < 0;
        var eye = new Vector4f((float) direction.x, (float) direction.y, (float) direction.z, 0);
        VIEW.transform(eye);
        var clip = new Vector4f(eye.x * 100, eye.y * 100, eye.z * 100, 1);
        PROJECTION.transform(clip);
        boolean ahead = eye.z < 0 && clip.w > 1.0E-4f;
        float x = ahead ? (clip.x / clip.w + 1) / 2 * width : -1, y = ahead ? (1 - clip.y / clip.w) / 2 * height : -1;
        boolean inView = ahead && x >= 0 && x <= width && y >= 0 && y <= height;
        int colour = target.colour(), alpha = below ? 0xA0 : 0xFF;
        Component label = Component.translatable(below ? "hud.beyondthecosmos.pointer_below" : "hud.beyondthecosmos.pointer",
                target.displayName().copy().withColor(colour), MapWorld.km(distance));
        var font = game.font;
        if (inView) {
            double angular = Math.atan(target.halfSize() * 1.7 / Math.max(1, distance + target.halfSize()));
            float radius = (float) Math.clamp(Math.tan(angular) * PROJECTION.m00() * width / 2 + 3, 6, Math.min(width, height) * 0.3);
            brackets(gui, x, y, radius, (alpha << 24) | colour);
            int labelY = Math.round(y + radius + 4);
            if (labelY + 10 > height - 30) labelY = Math.round(y - radius - 13);
            labelBox(gui, font, label, Math.round(x), labelY, alpha);
            last = new Marker(target, direction, distance, true, x, y, x, y, 0, below);
            return;
        }
        float dx, dy;
        if (ahead) { dx = x - width / 2f; dy = y - height / 2f; }
        else { dx = eye.x; dy = -eye.y; if (dx * dx + dy * dy < 1.0E-6f) dy = 1; }
        float length = (float) Math.sqrt(dx * dx + dy * dy);
        dx /= length; dy /= length;
        float left = 22, right = width - 22, top = 22, bottom = height - 62, cx = width / 2f, cy = height / 2f;
        float reach = Math.min(dx > 0 ? (right - cx) / dx : dx < 0 ? (left - cx) / dx : Float.MAX_VALUE,
                dy > 0 ? (bottom - cy) / dy : dy < 0 ? (top - cy) / dy : Float.MAX_VALUE);
        float ax = cx + dx * reach, ay = cy + dy * reach;
        int panelRight = SpaceNavigationHud.panelRight(), panelBottom = SpaceNavigationHud.panelBottom();
        if (ax < panelRight + 14 && ay < panelBottom + 14) {
            if (ay <= top + 0.5f) ax = panelRight + 14; else ay = panelBottom + 14;
        }
        int argb = (alpha << 24) | colour;
        float tipX = ax + dx * 7, tipY = ay + dy * 7, baseX = ax - dx * 3, baseY = ay - dy * 3, nx = -dy * 6, ny = dx * 6;
        MapDraw.triangle(gui, tipX + dx * 1.5f, tipY + dy * 1.5f, baseX + nx * 1.35f - dx * 1.2f, baseY + ny * 1.35f - dy * 1.2f,
                baseX - nx * 1.35f - dx * 1.2f, baseY - ny * 1.35f - dy * 1.2f, 0xB0000000);
        MapDraw.triangle(gui, tipX, tipY, baseX + nx, baseY + ny, baseX - nx, baseY - ny, argb);
        int textWidth = font.width(label);
        float labelX = ax - dx * (14 + textWidth / 2f), labelY = ay - dy * 16 - 4;
        labelX = Math.clamp(labelX, 4 + textWidth / 2f, width - 4 - textWidth / 2f);
        labelY = Math.clamp(labelY, 4, height - 40);
        labelBox(gui, font, label, Math.round(labelX), Math.round(labelY), alpha);
        last = new Marker(target, direction, distance, false, ahead ? x : -1, ahead ? y : -1, ax, ay, (float) Math.atan2(dy, dx), below);
    }
    private static void brackets(GuiGraphics gui, float x, float y, float radius, int argb) {
        float p = MapDraw.pixel(), arm = Math.max(3, radius * 0.45f);
        for (int corner = 0; corner < 4; corner++) {
            float sx = corner % 2 == 0 ? -1 : 1, sy = corner < 2 ? -1 : 1;
            float cornerX = x + sx * radius, cornerY = y + sy * radius;
            for (int pass = 0; pass < 2; pass++) {
                float w = pass == 0 ? 4 * p : 2 * p;
                int c = pass == 0 ? 0x90000000 : argb;
                MapDraw.line(gui, cornerX, cornerY, cornerX - sx * arm, cornerY, w, c);
                MapDraw.line(gui, cornerX, cornerY, cornerX, cornerY - sy * arm, w, c);
            }
        }
    }
    private static void labelBox(GuiGraphics gui, Font font, Component label, int x, int y, int alpha) {
        int textWidth = font.width(label);
        gui.fill(x - textWidth / 2 - 3, y - 2, x + textWidth / 2 + 3, y + 10, 0x99101A28);
        gui.drawString(font, label, x - textWidth / 2, y, (alpha << 24) | 0xE3ECF4);
    }
    private WorldPointer() {}
}
