package com.beyondthecosmos.client.rocketry;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.SpaceFrame;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.joml.Vector3f;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class NavBall {
    private static ShaderInstance shader;

    @SubscribeEvent public static void register(RegisterShadersEvent event) throws IOException {
        event.registerShader(new ShaderInstance(event.getResourceProvider(), CelestialBodies.id("navball"), DefaultVertexFormat.POSITION_TEX),
                loaded -> shader = loaded);
    }

    public enum Mark {
        STEADY(0xFFE8DCC4, ".........", "...XXX...", "..X...X..", ".X.....X.", "XXXXXXXXX", ".X.....X.", "..X...X..", "...XXX...", "........."),
        PROGRADE(0xFFE6E040, "....X....", "....X....", "...XXX...", "..X...X..", "XXX.X.XXX", "..X...X..", "...XXX...", ".........", "........."),
        RETROGRADE(0xFFE6E040, ".........", ".........", "...XXX...", "..XX.XX..", "..X.X.X..", "..XX.XX..", "...XXX...", ".X.....X.", "X.......X"),
        NORMAL(0xFFD46CF2, ".........", "....X....", "...X.X...", "...X.X...", "..X.X.X..", "..X...X..", ".X.....X.", ".XXXXXXX.", "........."),
        ANTI_NORMAL(0xFFD46CF2, ".........", ".XXXXXXX.", ".X.....X.", "..X...X..", "..X.X.X..", "...X.X...", "...X.X...", "....X....", "........."),
        RADIAL_OUT(0xFF4CDAF2, "X.......X", ".X.....X.", "...XXX...", "..X...X..", "..X.X.X..", "..X...X..", "...XXX...", ".X.....X.", "X.......X"),
        RADIAL_IN(0xFF4CDAF2, "..XXXXX..", ".X.....X.", "X.X...X.X", "X.......X", "X...X...X", "X.......X", "X.X...X.X", ".X.....X.", "..XXXXX.."),
        MANEUVER(0xFF3C8EFF, "....X....", "...X.X...", "..X...X..", ".X..X..X.", "X..XXX..X", ".X..X..X.", "..X...X..", "...X.X...", "....X...."),
        TARGET(0xFFF050C8, "..XXXXX..", ".X.....X.", "X.......X", "X...X...X", "X..XXX..X", "X...X...X", "X.......X", ".X.....X.", "..XXXXX.."),
        ANTI_TARGET(0xFFF050C8, "..XXXXX..", ".X.....X.", "X.X...X.X", "X..X.X..X", "X...X...X", "X..X.X..X", "X.X...X.X", ".X.....X.", "..XXXXX..");
        public final int colour;
        private final String[] rows;
        Mark(int colour, String... rows) { this.colour = colour; this.rows = rows; }
    }

    public static void mark(GuiGraphics gui, Mark mark, int x, int y, int colour, boolean shadow) {
        gui.drawManaged(() -> {
            if (shadow) for (int row = 0; row < 9; row++) for (int col = 0; col < 9; col++)
                if (mark.rows[row].charAt(col) == 'X') gui.fill(x + col + 1, y + row + 1, x + col + 2, y + row + 2, 0xB0000000);
            for (int row = 0; row < 9; row++) for (int col = 0; col < 9; col++)
                if (mark.rows[row].charAt(col) == 'X') gui.fill(x + col, y + row, x + col + 1, y + row + 1, colour);
        });
    }

    public record Sky(Vector3d up, Vector3d north, @Nullable Vector3d prograde, @Nullable Vector3d normal, @Nullable Vector3d radial, double speed) {}
    private static final double SLOWEST_WAY = 0.5;

    static Sky sky(Level level, Vec3 local, Vec3 velocity, double time) {
        Vector3d up = new Vector3d(0, 1, 0), north = new Vector3d(0, 0, -1), way = new Vector3d(velocity.x, velocity.y, velocity.z);
        boolean space = level.dimension().equals(CelestialBodies.SPACE);
        if (space) {
            var slot = SpaceFrame.at(local);
            Vec3 at = slot.toTrue(local, time), moving = slot.trueVelocity(velocity, time);
            way.set(moving.x, moving.y, moving.z);
            var ruler = Gravity.ruler(at, time);
            way.sub(ruler.velocity().x * 20, ruler.velocity().y * 20, ruler.velocity().z * 20);
            up.set(at.x - ruler.center().x, at.y - ruler.center().y, at.z - ruler.center().z);
            if (up.lengthSquared() < 1.0E-9) up.set(0, 1, 0);
            up.normalize();
            Vec3 pole = ruler.body() != null ? ruler.body().toSpaceDirection(new Vec3(0, 1, 0), time) : new Vec3(0, 1, 0);
            north.set(pole.x, pole.y, pole.z).fma(-north.dot(up), up);
            if (north.lengthSquared() < 1.0E-9) north.set(up.y == 0 && up.x == 0 ? 1 : 0, 0, up.y == 0 && up.x == 0 ? 0 : -1).fma(-north.dot(up), up);
            north.normalize();
        }
        double speed = way.length();
        Vector3d radial = space ? null : new Vector3d(up);
        if (speed < SLOWEST_WAY) return new Sky(up, north, null, null, radial, speed);
        Vector3d prograde = new Vector3d(way).div(speed), normal = new Vector3d(up).cross(prograde);
        if (normal.length() < 1.0E-6) return new Sky(up, north, prograde, null, radial, speed);
        normal.normalize();
        return new Sky(up, north, prograde, normal, radial != null ? radial : new Vector3d(prograde).cross(normal), speed);
    }

    static void draw(GuiGraphics gui, int cx, int cy, int radius, ControlPanelBlockEntity panel, @Nullable Quaternionf turn, Sky sky,
                     @Nullable NavTargets.Burn burn) {
        draw(gui, cx, cy, radius, panel, turn, sky, burn, null);
    }
    static void draw(GuiGraphics gui, int cx, int cy, int radius, ControlPanelBlockEntity panel, @Nullable Quaternionf turn, Sky sky,
                     @Nullable NavTargets.Burn burn, @Nullable Vec3 target) {
        if (turn == null) turn = new Quaternionf();
        var facing = panel.getBlockState().getValue(ControlPanelBlock.FACING).getOpposite();
        Vector3f forward = new Vector3f(facing.getStepX(), 0, facing.getStepZ()), pilotRight = new Vector3f(forward).cross(0, 1, 0);
        Vector3f nose = panel.nose(), top = new Vector3f(pilotRight).cross(nose);
        if (top.lengthSquared() < 1.0E-6f) top.set(0, 1, 0);
        top.normalize();
        Vector3f right = new Vector3f(nose).cross(top);
        Vector3d noseW = world(turn, nose), topW = world(turn, top), rightW = world(turn, right);
        if (shader != null) {
            Vector3d east = new Vector3d(sky.north()).cross(sky.up()), south = new Vector3d(sky.north()).negate();
            shader.safeGetUniform("BallRight").set((float) rightW.dot(east), (float) rightW.dot(sky.up()), (float) rightW.dot(south));
            shader.safeGetUniform("BallTop").set((float) topW.dot(east), (float) topW.dot(sky.up()), (float) topW.dot(south));
            shader.safeGetUniform("BallNose").set((float) noseW.dot(east), (float) noseW.dot(sky.up()), (float) noseW.dot(south));
            RenderSystem.setShader(() -> shader);
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            var matrix = gui.pose().last().pose();
            var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
            buffer.addVertex(matrix, cx - radius, cy - radius, 0).setUv(-1, 1);
            buffer.addVertex(matrix, cx - radius, cy + radius, 0).setUv(-1, -1);
            buffer.addVertex(matrix, cx + radius, cy + radius, 0).setUv(1, -1);
            buffer.addVertex(matrix, cx + radius, cy - radius, 0).setUv(1, 1);
            BufferUploader.drawWithShader(buffer.buildOrThrow());
        } else gui.fill(cx - radius, cy - radius, cx + radius, cy + radius, 0xFF20406A);
        if (sky.prograde() != null) {
            at(gui, cx, cy, radius, Mark.PROGRADE, sky.prograde(), noseW, topW, rightW, 1);
            at(gui, cx, cy, radius, Mark.RETROGRADE, sky.prograde(), noseW, topW, rightW, -1);
        }
        if (sky.normal() != null) {
            at(gui, cx, cy, radius, Mark.NORMAL, sky.normal(), noseW, topW, rightW, 1);
            at(gui, cx, cy, radius, Mark.ANTI_NORMAL, sky.normal(), noseW, topW, rightW, -1);
        }
        if (sky.radial() != null) {
            at(gui, cx, cy, radius, Mark.RADIAL_OUT, sky.radial(), noseW, topW, rightW, 1);
            at(gui, cx, cy, radius, Mark.RADIAL_IN, sky.radial(), noseW, topW, rightW, -1);
        }
        if (burn != null && burn.deltaV().lengthSqr() > 1.0E-4) {
            Vec3 way = burn.deltaV().normalize();
            at(gui, cx, cy, radius, Mark.MANEUVER, new Vector3d(way.x, way.y, way.z), noseW, topW, rightW, 1);
        }
        if (target != null) {
            at(gui, cx, cy, radius, Mark.TARGET, new Vector3d(target.x, target.y, target.z), noseW, topW, rightW, 1);
            at(gui, cx, cy, radius, Mark.ANTI_TARGET, new Vector3d(target.x, target.y, target.z), noseW, topW, rightW, -1);
        }
    }
    private static void at(GuiGraphics gui, int cx, int cy, int radius, Mark mark, Vector3d way, Vector3d nose, Vector3d top, Vector3d right, int sign) {
        double z = sign * way.dot(nose);
        if (z <= 0.02) return;
        int x = cx + (int) Math.round(sign * way.dot(right) * radius), y = cy - (int) Math.round(sign * way.dot(top) * radius);
        mark(gui, mark, x - 4, y - 4, mark.colour, true);
    }
    private static Vector3d world(Quaternionf turn, Vector3f own) {
        Vector3f turned = turn.transform(new Vector3f(own));
        return new Vector3d(turned.x, turned.y, turned.z);
    }

    private NavBall() {}
}
