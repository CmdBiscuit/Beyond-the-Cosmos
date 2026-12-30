package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.mixin.PlotChunkBoundsAccess;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.plot.LevelPlot;
import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import org.jetbrains.annotations.Nullable;

/** The boxes round a craft's blocks. */
public final class PlotBounds {
    private PlotBounds() {}

    private static int depth;
    @Nullable private static Thread mover;
    private static final Set<PlotChunkHolder> LATER = Collections.newSetFromMap(new IdentityHashMap<>());
    public static volatile long putOff, workedOut;

    public static boolean begin(ServerLevel level) {
        var server = level.getServer();
        if (server == null || !server.isSameThread()) return false;
        if (depth++ == 0) mover = Thread.currentThread();
        return true;
    }

    public static boolean later(PlotChunkHolder chunk) {
        if (depth == 0 || Thread.currentThread() != mover) return false;
        LATER.add(chunk);
        putOff++;
        return true;
    }

    public static void end() {
        if (depth == 0 || --depth > 0) return;
        mover = null;
        if (LATER.isEmpty()) return;
        List<PlotChunkHolder> chunks = new ArrayList<>(LATER);
        LATER.clear();
        Set<LevelPlot> plots = Collections.newSetFromMap(new IdentityHashMap<>());
        for (PlotChunkHolder chunk : chunks) {
            ((PlotChunkBoundsAccess) chunk).cosmos$buildBoundingBox();
            workedOut++;
            var blocks = chunk.getChunk();
            var container = blocks == null ? null : SubLevelContainer.getContainer(blocks.getLevel());
            var plot = container == null ? null : container.getPlot(blocks.getPos());
            if (plot != null) plots.add(plot);
        }
        for (LevelPlot plot : plots) plot.updateBoundingBox();
    }
}
