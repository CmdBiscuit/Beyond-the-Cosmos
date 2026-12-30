package com.beyondthecosmos.client.map;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix4f;

final class MapDraw {
    static float pixel() { return (float) (1 / Minecraft.getInstance().getWindow().getGuiScale()); }

    private static void begin() {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
    }
    private static void end(BufferBuilder buffer) {
        var mesh = buffer.build();
        if (mesh != null) BufferUploader.drawWithShader(mesh);
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }
    private static void segment(BufferBuilder buffer, Matrix4f m, float x0, float y0, float x1, float y1, float width, int argb) {
        float dx = x1 - x0, dy = y1 - y0, length = (float) Math.sqrt(dx * dx + dy * dy);
        if (length < 1.0E-4f) return;
        float nx = -dy / length * width / 2, ny = dx / length * width / 2;
        buffer.addVertex(m, x0 + nx, y0 + ny, 0).setColor(argb);
        buffer.addVertex(m, x0 - nx, y0 - ny, 0).setColor(argb);
        buffer.addVertex(m, x1 - nx, y1 - ny, 0).setColor(argb);
        buffer.addVertex(m, x1 + nx, y1 + ny, 0).setColor(argb);
    }

    static void line(GuiGraphics gui, float x0, float y0, float x1, float y1, float width, int argb) {
        begin();
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        segment(buffer, gui.pose().last().pose(), x0, y0, x1, y1, width, argb);
        end(buffer);
    }
    static void path(GuiGraphics gui, float[] xy, int count, boolean closed, float width, int argb) {
        if (count < 2) return;
        begin();
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        var m = gui.pose().last().pose();
        for (int i = 0; i + 1 < count; i++) segment(buffer, m, xy[2 * i], xy[2 * i + 1], xy[2 * i + 2], xy[2 * i + 3], width, argb);
        if (closed) segment(buffer, m, xy[2 * count - 2], xy[2 * count - 1], xy[0], xy[1], width, argb);
        end(buffer);
    }
    static void segments(GuiGraphics gui, float[] xyxy, int count, float width, int argb) {
        if (count == 0) return;
        begin();
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        var m = gui.pose().last().pose();
        for (int i = 0; i < count; i++) segment(buffer, m, xyxy[4 * i], xyxy[4 * i + 1], xyxy[4 * i + 2], xyxy[4 * i + 3], width, argb);
        end(buffer);
    }
    static void ring(GuiGraphics gui, float cx, float cy, float radius, float width, int argb) {
        int count = Math.clamp((int) (radius * 1.5f), 24, 256);
        float[] xy = new float[2 * count];
        for (int i = 0; i < count; i++) {
            double a = i * 2 * Math.PI / count;
            xy[2 * i] = cx + radius * (float) Math.cos(a);
            xy[2 * i + 1] = cy + radius * (float) Math.sin(a);
        }
        path(gui, xy, count, true, width, argb);
    }
    static void glow(GuiGraphics gui, float cx, float cy, float radius, int argb) {
        begin();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        var m = gui.pose().last().pose();
        int rings = 6, sides = 40, rgb = argb & 0xFFFFFF;
        float alpha = (argb >>> 24) / 255f;
        for (int ring = 0; ring < rings; ring++) {
            float r0 = radius * ring / rings, r1 = radius * (ring + 1) / rings;
            int a0 = Math.round(255 * alpha * (1 - (float) ring / rings) * (1 - (float) ring / rings));
            int a1 = Math.round(255 * alpha * (1 - (float) (ring + 1) / rings) * (1 - (float) (ring + 1) / rings));
            for (int side = 0; side < sides; side++) {
                double s0 = side * 2 * Math.PI / sides, s1 = (side + 1) * 2 * Math.PI / sides;
                float c0 = (float) Math.cos(s0), n0 = (float) Math.sin(s0), c1 = (float) Math.cos(s1), n1 = (float) Math.sin(s1);
                buffer.addVertex(m, cx + r0 * c0, cy + r0 * n0, 0).setColor(a0 << 24 | rgb);
                buffer.addVertex(m, cx + r1 * c0, cy + r1 * n0, 0).setColor(a1 << 24 | rgb);
                buffer.addVertex(m, cx + r1 * c1, cy + r1 * n1, 0).setColor(a1 << 24 | rgb);
                buffer.addVertex(m, cx + r0 * c0, cy + r0 * n0, 0).setColor(a0 << 24 | rgb);
                buffer.addVertex(m, cx + r1 * c1, cy + r1 * n1, 0).setColor(a1 << 24 | rgb);
                buffer.addVertex(m, cx + r0 * c1, cy + r0 * n1, 0).setColor(a0 << 24 | rgb);
            }
        }
        end(buffer);
    }
    static void disc(GuiGraphics gui, float cx, float cy, float radius, int argb) {
        int sides = Math.clamp((int) (radius / pixel()), 12, 64);
        begin();
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        var m = gui.pose().last().pose();
        for (int side = 0; side < sides; side++) {
            double a0 = side * 2 * Math.PI / sides, a1 = (side + 1) * 2 * Math.PI / sides;
            buffer.addVertex(m, cx, cy, 0).setColor(argb);
            buffer.addVertex(m, cx + radius * (float) Math.cos(a0), cy + radius * (float) Math.sin(a0), 0).setColor(argb);
            buffer.addVertex(m, cx + radius * (float) Math.cos(a1), cy + radius * (float) Math.sin(a1), 0).setColor(argb);
        }
        end(buffer);
    }
    static void triangle(GuiGraphics gui, float x0, float y0, float x1, float y1, float x2, float y2, int argb) {
        begin();
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        var m = gui.pose().last().pose();
        buffer.addVertex(m, x0, y0, 0).setColor(argb);
        buffer.addVertex(m, x1, y1, 0).setColor(argb);
        buffer.addVertex(m, x2, y2, 0).setColor(argb);
        end(buffer);
    }
    static void dots(GuiGraphics gui, float[] xys, int[] argb) {
        begin();
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        var m = gui.pose().last().pose();
        for (int i = 0; i < argb.length; i++) {
            float x = xys[3 * i], y = xys[3 * i + 1], size = xys[3 * i + 2];
            buffer.addVertex(m, x, y, 0).setColor(argb[i]);
            buffer.addVertex(m, x, y + size, 0).setColor(argb[i]);
            buffer.addVertex(m, x + size, y + size, 0).setColor(argb[i]);
            buffer.addVertex(m, x + size, y, 0).setColor(argb[i]);
        }
        end(buffer);
    }
    static void rect(GuiGraphics gui, float x0, float y0, float x1, float y1, int argb) {
        begin();
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        var m = gui.pose().last().pose();
        buffer.addVertex(m, x0, y0, 0).setColor(argb);
        buffer.addVertex(m, x0, y1, 0).setColor(argb);
        buffer.addVertex(m, x1, y1, 0).setColor(argb);
        buffer.addVertex(m, x1, y0, 0).setColor(argb);
        end(buffer);
    }
    static void square(GuiGraphics gui, ResourceLocation texture, float x0, float y0, float x1, float y1,
                       float[] light, float alpha) {
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        var buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        var m = gui.pose().last().pose();
        buffer.addVertex(m, x0, y0, 0).setUv(0, 0).setColor(light[0], light[0], light[0], alpha);
        buffer.addVertex(m, x0, y1, 0).setUv(0, 1).setColor(light[1], light[1], light[1], alpha);
        buffer.addVertex(m, x1, y1, 0).setUv(1, 1).setColor(light[2], light[2], light[2], alpha);
        buffer.addVertex(m, x1, y0, 0).setUv(1, 0).setColor(light[3], light[3], light[3], alpha);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
    }
    private MapDraw() {}
}
