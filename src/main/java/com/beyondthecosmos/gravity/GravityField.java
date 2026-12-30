package com.beyondthecosmos.gravity;

import com.beyondthecosmos.gravity.sable.GravityShips;
import com.beyondthecosmos.rooms.Airtight;
import com.beyondthecosmos.space.CosmosConfig;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;

/** Where a Gravity Generator pulls. */
public final class GravityField {
    public static final int ROOM_MOST = 4096;
    private static final Direction[] WAYS = Direction.values();

    public static int reach() { return Math.max(1, CosmosConfig.get(CosmosConfig.GRAVITY_REACH)); }

    public record Field(BlockPos generator, Direction up, LongOpenHashSet cells, boolean room) {
        double distanceSqr(long cell) {
            double dx = BlockPos.getX(cell) - generator.getX(), dy = BlockPos.getY(cell) - generator.getY(), dz = BlockPos.getZ(cell) - generator.getZ();
            return dx * dx + dy * dy + dz * dz;
        }
    }

    public static Field of(BlockGetter level, BlockPos pos, Direction facing, @Nullable int[] bounds, int reach) {
        BlockPos start = pos.relative(facing);
        var cells = new LongOpenHashSet();
        if (Airtight.solid(level.getBlockState(start)) || level.isOutsideBuildHeight(start)) return new Field(pos.immutable(), facing, cells, true);
        if (bounds != null && flood(level, start, cells, bounds, null, facing, 0)) return new Field(pos.immutable(), facing, cells, true);
        cells.clear();
        flood(level, start, cells, null, pos, facing, reach);
        return new Field(pos.immutable(), facing, cells, false);
    }
    private static boolean flood(BlockGetter level, BlockPos start, LongOpenHashSet cells, @Nullable int[] bounds, @Nullable BlockPos from, Direction facing, int reach) {
        var queue = new LongArrayFIFOQueue();
        cells.add(start.asLong());
        queue.enqueue(start.asLong());
        var at = new BlockPos.MutableBlockPos();
        var next = new BlockPos.MutableBlockPos();
        double farthest = reach + 1.0E-6;
        while (!queue.isEmpty()) {
            at.set(queue.dequeueLong());
            BlockState here = level.getBlockState(at);
            for (Direction way : WAYS) {
                if (Airtight.closes(here, way)) continue;
                next.setWithOffset(at, way);
                if (level.isOutsideBuildHeight(next)) {
                    if (bounds != null) return false;
                    continue;
                }
                if (bounds != null && beyond(bounds, next)) return false;
                if (from != null && !within(from, facing, next, farthest)) continue;
                if (cells.contains(next.asLong())) continue;
                BlockState there = level.getBlockState(next);
                if (Airtight.closes(there, way.getOpposite())) continue;
                cells.add(next.asLong());
                if (bounds != null && cells.size() > ROOM_MOST) return false;
                queue.enqueue(next.asLong());
            }
        }
        return true;
    }
    private static boolean beyond(int[] bounds, BlockPos at) {
        return at.getX() < bounds[0] || at.getX() > bounds[3] || at.getY() < bounds[1] || at.getY() > bounds[4] || at.getZ() < bounds[2] || at.getZ() > bounds[5];
    }
    private static boolean within(BlockPos generator, Direction facing, BlockPos cell, double reach) {
        int dx = cell.getX() - generator.getX(), dy = cell.getY() - generator.getY(), dz = cell.getZ() - generator.getZ();
        if (dx * facing.getStepX() + dy * facing.getStepY() + dz * facing.getStepZ() < 0) return false;
        return dx * dx + dy * dy + dz * dz <= reach * reach;
    }

    public static final class Pulls {
        private final Long2ObjectOpenHashMap<Field> byCell = new Long2ObjectOpenHashMap<>();
        private final List<Field> fields;
        public Pulls(Collection<Field> fields) {
            this.fields = List.copyOf(fields);
            for (Field field : this.fields) for (long cell : field.cells()) {
                Field had = byCell.get(cell);
                if (had == null || field.distanceSqr(cell) < had.distanceSqr(cell)) byCell.put(cell, field);
            }
        }
        @Nullable public Field at(long cell) { return byCell.get(cell); }
        @Nullable public Field at(BlockPos cell) { return byCell.get(cell.asLong()); }
        public List<Field> fields() { return fields; }
        public int size() { return byCell.size(); }
        public boolean isEmpty() { return byCell.isEmpty(); }
    }
    public static final Pulls NONE = new Pulls(List.of());

    public static Pulls among(Level level, int[] bounds) {
        List<Field> fields = new ArrayList<>();
        int reach = reach();
        for (int cx = bounds[0] >> 4; cx <= bounds[3] >> 4; cx++) for (int cz = bounds[2] >> 4; cz <= bounds[5] >> 4; cz++) {
            if (!(level.getChunkSource().getChunk(cx, cz, false) instanceof LevelChunk chunk)) continue;
            for (BlockEntity entity : chunk.getBlockEntities().values()) {
                if (!(entity instanceof GravityGeneratorBlockEntity) || beyond(bounds, entity.getBlockPos())) continue;
                BlockState state = entity.getBlockState();
                if (!(state.getBlock() instanceof GravityGeneratorBlock) || !state.getValue(GravityGeneratorBlock.LIT)) continue;
                fields.add(of(level, entity.getBlockPos(), state.getValue(GravityGeneratorBlock.FACING), bounds, reach));
            }
        }
        fields.sort((a, b) -> Long.compare(a.generator().asLong(), b.generator().asLong()));
        return new Pulls(fields);
    }

    private static Boolean sable;
    static boolean sable() {
        if (sable == null) sable = ModList.get().isLoaded("sable");
        return sable;
    }
    public static boolean onShip(Level level, BlockPos pos) { return sable() && GravityShips.bounds(level, pos) != null; }
    @Nullable public static int[] shipBounds(Level level, BlockPos pos) { return sable() ? GravityShips.bounds(level, pos) : null; }

    private GravityField() {}
}
