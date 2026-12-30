package com.beyondthecosmos.rooms;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** Finding a room: from one block of space. */
record Flood(LongOpenHashSet cells, List<Room.Tap> taps, boolean open, boolean unknown) {
    private static final Direction[] WAYS = Direction.values();

    static boolean beyond(int[] bounds, BlockPos at) {
        return at.getX() < bounds[0] || at.getX() > bounds[3] || at.getY() < bounds[1] || at.getY() > bounds[4] || at.getZ() < bounds[2] || at.getZ() > bounds[5];
    }

    static Flood from(ServerLevel level, BlockPos start, @Nullable int[] bounds, int least) {
        var cells = new LongOpenHashSet();
        var queue = new LongArrayFIFOQueue();
        var taps = new ArrayList<Room.Tap>();
        int supplies = 0;
        boolean open = false, unknown = false;
        cells.add(start.asLong());
        queue.enqueue(start.asLong());
        var at = new BlockPos.MutableBlockPos();
        var next = new BlockPos.MutableBlockPos();
        search:
        while (!queue.isEmpty()) {
            at.set(queue.dequeueLong());
            BlockState here = level.getBlockState(at);
            for (Direction way : WAYS) {
                if (Airtight.closes(here, way)) continue;
                next.setWithOffset(at, way);
                if (bounds != null && beyond(bounds, next) || level.isOutsideBuildHeight(next)) {
                    open = true;
                    continue;
                }
                if (bounds == null && !level.isLoaded(next)) { unknown = true; continue; }
                BlockState there = level.getBlockState(next);
                if (there.getBlock() instanceof OxygenSupplyBlock) {
                    BlockPos supply = next.immutable();
                    Direction face = way.getOpposite();
                    boolean met = false, counted = false;
                    for (Room.Tap tap : taps) {
                        counted |= tap.pos().equals(supply);
                        met |= tap.pos().equals(supply) && tap.face() == face;
                    }
                    if (!met) taps.add(new Room.Tap(supply, face));
                    if (!counted) supplies++;
                    continue;
                }
                if (Airtight.closes(there, way.getOpposite())) continue;
                if (cells.add(next.asLong())) {
                    if (cells.size() > Math.max(least, Rooms.CELLS_PER_SUPPLY * Rooms.MOST_SUPPLIES)) { open = true; break search; }
                    queue.enqueue(next.asLong());
                }
            }
        }
        if (cells.size() > Math.max(least, Rooms.CELLS_PER_SUPPLY * Math.clamp(supplies, 1, Rooms.MOST_SUPPLIES))) open = true;
        return new Flood(cells, taps, open, unknown && !open);
    }
}
