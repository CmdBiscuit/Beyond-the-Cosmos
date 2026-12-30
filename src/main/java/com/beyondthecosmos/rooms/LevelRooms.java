package com.beyondthecosmos.rooms;

import com.beyondthecosmos.suit.Suit;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** One world's rooms: its Oxygen Supplies that are loaded. */
final class LevelRooms {
    final Map<BlockPos, OxygenSupplyBlockEntity> units = new HashMap<>();
    Long2ObjectOpenHashMap<Room> cells = new Long2ObjectOpenHashMap<>();
    List<Room> rooms = new ArrayList<>();
    boolean anyCraft;
    boolean occupied;
    private boolean changed = true;
    private long lastPass = Long.MIN_VALUE;
    int passes;

    void seen(OxygenSupplyBlockEntity unit) {
        if (units.put(unit.getBlockPos(), unit) != unit) changed = true;
    }
    boolean empty() { return units.isEmpty() && rooms.isEmpty(); }

    void tick(ServerLevel level) {
        long now = level.getGameTime();
        if (units.values().removeIf(unit -> unit.isRemoved() || unit.getLevel() != level || now - unit.seen > 2)) changed = true;
        if (changed || now - lastPass >= (occupied ? 5 : 20) || now < lastPass) pass(level, now);
        occupied = false;
        boolean free = Suit.breathable(level.dimension());
        for (var each = rooms.iterator(); each.hasNext();) {
            Room room = each.next();
            if (room.draining) {
                room.pressure -= 1f / Rooms.drainTicks(room.size());
                room.drained++;
                Leaks.tick(level, room);
                if (room.pressure <= 0) { forget(room); each.remove(); }
            } else if (free) room.pressure = 1;
            else if (room.taps.isEmpty()) {
                if (room.pressure <= 0.001f) { forget(room); each.remove(); }
            } else if (room.pressure < 1) fill(room);
        }
        for (var unit : units.values()) unit.clearRooms();
        for (Room room : rooms) for (Room.Tap tap : room.taps) {
            var unit = units.get(tap.pos());
            if (unit != null) unit.touches(room, tap.face());
        }
        for (var unit : units.values()) unit.show(level);
    }

    void pass(ServerLevel level, long now) {
        changed = false;
        lastPass = now;
        passes++;
        var before = cells;
        var roomsBefore = rooms;
        var next = new Long2ObjectOpenHashMap<Room>(Math.max(16, before.size()));
        var nextRooms = new ArrayList<Room>();
        var outside = new LongOpenHashSet();
        boolean free = Suit.breathable(level.dimension());
        var at = new BlockPos.MutableBlockPos();
        for (var unit : units.values()) {
            BlockPos pos = unit.getBlockPos();
            UUID craft = Rooms.craftAt(level, pos);
            int[] bounds = craft == null ? null : Rooms.craftBounds(level, pos);
            for (Direction way : Direction.values()) {
                at.setWithOffset(pos, way);
                long key = at.asLong();
                if (next.containsKey(key) || outside.contains(key) || level.isOutsideBuildHeight(at)) continue;
                if (bounds != null ? Flood.beyond(bounds, at) : !level.isLoaded(at)) continue;
                BlockState there = level.getBlockState(at);
                if (Airtight.closes(there, way.getOpposite()) || there.getBlock() instanceof OxygenSupplyBlock) continue;
                Flood flood = Flood.from(level, at.immutable(), bounds, 0);
                if (flood.unknown()) {
                    Room kept = before.get(key);
                    if (kept != null && !nextRooms.contains(kept)) add(kept, next, nextRooms);
                    continue;
                }
                if (flood.open()) { outside.addAll(flood.cells()); continue; }
                Room room = new Room(flood.cells(), flood.taps(), craft, 0, false);
                room.pressure = free ? 1 : carried(before, room);
                add(room, next, nextRooms);
            }
        }
        if (!free) for (Room was : roomsBefore) {
            if (was.pressure <= 0 || nextRooms.contains(was)) continue;
            var left = new LongArrayList();
            for (LongIterator each = was.cells.iterator(); each.hasNext();) {
                long cell = each.nextLong();
                if (!next.containsKey(cell)) left.add(cell);
            }
            if (left.isEmpty()) continue;
            var going = new LongOpenHashSet();
            boolean opened = was.draining;
            boolean away = false;
            if (!was.taps.isEmpty()) {
                away = true;
                for (Room.Tap tap : was.taps) away &= !units.containsKey(tap.pos());
            }
            int[] bounds = null;
            for (int i = 0; i < left.size(); i++) {
                long cell = left.getLong(i);
                if (next.containsKey(cell)) continue;
                if (opened || outside.contains(cell)) { going.add(cell); continue; }
                at.set(cell);
                if (level.isOutsideBuildHeight(at)) { going.add(cell); continue; }
                if (was.craft != null) {
                    if (bounds == null) bounds = Rooms.craftBounds(level, at);
                    if (bounds == null) { away = true; continue; }
                    if (Flood.beyond(bounds, at)) { going.add(cell); continue; }
                } else if (!level.isLoaded(at)) { away = true; continue; }
                if (Airtight.solid(level.getBlockState(at))) continue;
                Flood flood = Flood.from(level, at.immutable(), bounds, was.size());
                if (flood.open() || flood.unknown()) {
                    outside.addAll(flood.cells());
                    opened = true;
                    going.add(cell);
                    continue;
                }
                Room pocket = new Room(flood.cells(), flood.taps(), was.craft, 0, false);
                pocket.pressure = carried(before, pocket);
                add(pocket, next, nextRooms);
            }
            if (going.isEmpty() || away) continue;
            Room leak = new Room(going, was.taps, was.craft, was.pressure, true);
            leak.drained = was.drained;
            leak.breach = was.breach;
            leak.breachWay = was.breachWay;
            if (!was.draining) Leaks.begun(level, leak);
            add(leak, next, nextRooms);
        }
        cells = next;
        rooms = nextRooms;
        anyCraft = false;
        for (Room room : rooms) anyCraft |= room.craft != null;
    }

    private static void add(Room room, Long2ObjectOpenHashMap<Room> cells, List<Room> rooms) {
        rooms.add(room);
        for (LongIterator each = room.cells.iterator(); each.hasNext();) cells.put(each.nextLong(), room);
    }
    private void forget(Room room) {
        for (LongIterator each = room.cells.iterator(); each.hasNext();) {
            long cell = each.nextLong();
            if (cells.get(cell) == room) cells.remove(cell);
        }
    }

    private float carried(Long2ObjectOpenHashMap<Room> before, Room room) {
        double sum = 0;
        int known = 0;
        for (LongIterator each = room.cells.iterator(); each.hasNext();) {
            Room was = before.get(each.nextLong());
            if (was != null) { sum += was.pressure; known++; }
        }
        if (known > 0) return (float) (sum / room.size());
        float kept = 0;
        for (Room.Tap tap : room.taps) {
            var unit = units.get(tap.pos());
            if (unit != null) kept = Math.max(kept, unit.kept(tap.face()));
        }
        return kept;
    }

    private void fill(Room room) {
        double whole = (double) room.size() * Rooms.CELL_OXYGEN;
        float lacking = 1 - room.pressure, step = Math.min(lacking, 1f / Rooms.fillTicks(room.size()));
        int want = Math.max(1, (int) Math.round(step * whole));
        int got = take(room, want);
        if (got <= 0) return;
        room.pressure = got >= want && step >= lacking ? 1 : (float) Math.min(1, room.pressure + got / whole);
    }

    int take(Room room, int want) {
        int got = 0;
        for (Room.Tap tap : room.taps) {
            if (got >= want) break;
            var unit = units.get(tap.pos());
            if (unit != null) got += unit.take(want - got);
        }
        return got;
    }

    @Nullable Room at(long cell) { return cells.get(cell); }
}
