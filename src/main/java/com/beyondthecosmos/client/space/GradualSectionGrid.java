package com.beyondthecosmos.client.space;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.world.level.Level;

/** Minecraft's grid of chunk sections for a world held ready. */
final class GradualSectionGrid extends ViewArea {
    final LevelRenderer renderer;
    final int distance;
    private final SectionRenderDispatcher dispatcher;
    private int next;

    GradualSectionGrid(SectionRenderDispatcher dispatcher, Level level, int distance, LevelRenderer renderer) {
        super(dispatcher, level, distance, renderer);
        this.renderer = renderer;
        this.distance = distance;
        this.dispatcher = dispatcher;
    }

    @Override protected void createSections(SectionRenderDispatcher dispatcher) {
        sections = new SectionRenderDispatcher.RenderSection[sectionGridSizeX * sectionGridSizeY * sectionGridSizeZ];
    }

    boolean fill(int count, double x, double z) {
        int wide = sectionGridSizeX * 16, deep = sectionGridSizeZ * 16;
        int westmost = (int) Math.ceil(x) - 8 - wide / 2, northmost = (int) Math.ceil(z) - 8 - deep / 2;
        for (int made = 0; made < count && next < sections.length; made++, next++) {
            int gridX = next % sectionGridSizeX, gridY = next / sectionGridSizeX % sectionGridSizeY, gridZ = next / (sectionGridSizeX * sectionGridSizeY);
            sections[next] = dispatcher.new RenderSection(next, westmost + Math.floorMod(gridX * 16 - westmost, wide),
                    level.getMinBuildHeight() + gridY * 16, northmost + Math.floorMod(gridZ * 16 - northmost, deep));
        }
        return full();
    }

    boolean full() { return next >= sections.length; }
    Level level() { return level; }
}
