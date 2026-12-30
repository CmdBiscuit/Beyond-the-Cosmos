package com.beyondthecosmos.rooms;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;

/** A closed room: the blocks of space air can pass between with no way out. */
public final class Room {
    public record Tap(BlockPos pos, Direction face) {}

    final LongOpenHashSet cells;
    final List<Tap> taps;
    @Nullable final UUID craft;
    float pressure;
    boolean draining;
    @Nullable BlockPos breach;
    @Nullable Direction breachWay;
    int drained;

    Room(LongOpenHashSet cells, List<Tap> taps, @Nullable UUID craft, float pressure, boolean draining) {
        this.cells = cells;
        this.taps = taps;
        this.craft = craft;
        this.pressure = pressure;
        this.draining = draining;
    }

    public int size() { return cells.size(); }
    public float pressure() { return pressure; }
    public boolean draining() { return draining; }
    public boolean breathable() { return pressure >= Rooms.BREATHABLE; }
    @Nullable public UUID craft() { return craft; }
    public List<Tap> taps() { return taps; }
    public int supplies() { return (int) taps.stream().map(Tap::pos).distinct().count(); }
    public boolean holds(BlockPos cell) { return cells.contains(cell.asLong()); }
    public double oxygen() { return (double) pressure * cells.size() * Rooms.CELL_OXYGEN; }
}
