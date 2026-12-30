package com.beyondthecosmos.client.space;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.MarsOrbit;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceTime;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/** Earth as the game draws it from space, in a window of a screen. */
public final class PlanetShowcase {
    public record Moment(double gameTime, double dayTime) {}
    public static @Nullable Moment held;

    public static final double FIELD = 30;
    private static final double ROUND_OUT = 4.8, CUBE_OUT = 6.5, CUBE_UNDER = 0.12;
    private static final double FROM_SUN = Math.toRadians(45);
    private static final double SEASON = 0.695;
    public static final double TURN = 45;
    private static final double FIRST = 0.915;

    public static Moment after(double seconds) {
        return held != null ? held : new Moment(Math.floor(SEASON * MarsOrbit.earthYear()) + seconds * 20, clockAt(FIRST + seconds / TURN));
    }
    private static double clockAt(double laps) {
        double whole = Math.floor(laps), angle = (laps - whole) * 2 * Math.PI, low = 0, high = 1;
        for (int i = 0; i < 40; i++) {
            double middle = (low + high) / 2;
            if (CelestialBodies.daylightAngle((middle + 0.25) * 24_000) < angle) low = middle;
            else high = middle;
        }
        return (whole + low + 0.25) * 24_000;
    }
    public static boolean ready() { return RoundPlanets.earthIn(); }

    public record View(Vec3 eye, Vec3 target) {}
    public static View view(PlanetShape shape, Moment moment) {
        return in(shape, moment, () -> {
            var earth = CelestialBodies.EARTH;
            boolean round = shape == PlanetShape.ROUND;
            Vec3 centre = earth.center(moment.gameTime);
            Vec3 toSun = CelestialBodies.sunPosition(moment.gameTime).subtract(centre).normalize();
            Vec3 from = toSun.yRot((float) FROM_SUN);
            return new View(centre.add(from.scale(earth.halfSize() * (round ? ROUND_OUT : CUBE_OUT))),
                    round ? centre : centre.subtract(0, earth.halfSize() * CUBE_UNDER, 0));
        });
    }
    private static <T> T in(PlanetShape shape, Moment moment, Supplier<T> work) {
        return PlanetShape.as(shape, () -> SpaceTime.bySpaceClock(() -> CelestialBodies.atDayTime(moment.gameTime, moment.dayTime, work)));
    }

    public static void draw(GuiGraphics gui, PlanetShape shape, int x, int y, int width, int height, Moment moment, float shown) {
        gui.fill(x, y, x + width, y + height, 0xFF000000);
        gui.flush();
        if (width <= 0 || height <= 0 || shown <= 0) return;
        int allX = GlStateManager.Viewport.x(), allY = GlStateManager.Viewport.y();
        int allWidth = GlStateManager.Viewport.width(), allHeight = GlStateManager.Viewport.height();
        double scale = Minecraft.getInstance().getWindow().getGuiScale();
        int left = (int) Math.round(x * scale), right = (int) Math.round((x + width) * scale);
        int top = (int) Math.round(y * scale), bottom = (int) Math.round((y + height) * scale);
        Matrix4f projection = new Matrix4f().setPerspective((float) Math.toRadians(FIELD), (right - left) / (float) (bottom - top), 0.05f, 1000f);
        Matrix4f projectionBefore = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting sortingBefore = RenderSystem.getVertexSorting();
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setProjectionMatrix(projection, VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.viewport(allX + left, allY + allHeight - bottom, right - left, bottom - top);
        try {
            View from = view(shape, moment);
            Vec3 way = from.target.subtract(from.eye).normalize();
            Matrix4f view = new Matrix4f().setLookAlong((float) way.x, (float) way.y, (float) way.z, 0, 1, 0);
            in(shape, moment, () -> {
                SpaceSkyRenderer.renderAlone(CelestialBodies.EARTH, new SpaceScene(from.eye, null, null, moment.gameTime, 0, moment.dayTime), view, projection);
                return null;
            });
        } finally {
            RenderSystem.viewport(allX, allY, allWidth, allHeight);
            RenderSystem.setProjectionMatrix(projectionBefore, sortingBefore);
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
        if (shown < 1) gui.fill(x, y, x + width, y + height, Math.round((1 - shown) * 255) << 24);
    }

    private PlanetShowcase() {}
}
