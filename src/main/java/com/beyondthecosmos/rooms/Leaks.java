package com.beyondthecosmos.rooms;

import com.beyondthecosmos.rooms.sable.SableRooms;
import it.unimi.dsi.fastutil.longs.LongIterator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/** A room opened to the outside, seen and heard. */
final class Leaks {
    private static final boolean SABLE = ModList.get().isLoaded("sable");
    static int begun;

    static void begun(ServerLevel level, Room room) {
        begun++;
        var at = new BlockPos.MutableBlockPos();
        var next = new BlockPos.MutableBlockPos();
        int[] bounds = null;
        search:
        for (LongIterator each = room.cells.iterator(); each.hasNext();) {
            at.set(each.nextLong());
            if (room.craft != null && bounds == null && (bounds = Rooms.craftBounds(level, at)) == null) return;
            if (level.isOutsideBuildHeight(at) || (bounds != null ? Flood.beyond(bounds, at) : !level.isLoaded(at))) continue;
            var here = level.getBlockState(at);
            for (Direction way : Direction.values()) {
                next.setWithOffset(at, way);
                if (room.cells.contains(next.asLong()) || Airtight.closes(here, way)) continue;
                if (!level.isOutsideBuildHeight(next) && (bounds != null ? !Flood.beyond(bounds, next) : level.isLoaded(next))) {
                    var there = level.getBlockState(next);
                    if (Airtight.closes(there, way.getOpposite()) || there.getBlock() instanceof OxygenSupplyBlock) continue;
                }
                room.breach = next.immutable();
                room.breachWay = way;
                break search;
            }
        }
        Vec3[] seen = seen(level, room);
        if (seen != null) level.playSound(null, seen[0].x, seen[0].y, seen[0].z, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 1.2f, 0.5f);
    }

    static void tick(ServerLevel level, Room room) {
        if (room.pressure <= 0.03f || room.drained % 2 != 0) return;
        Vec3[] seen = seen(level, room);
        if (seen == null) return;
        Vec3 at = seen[0], way = seen[1];
        int puffs = room.pressure > 0.5f ? 3 : room.pressure > 0.2f ? 2 : 1;
        var random = level.getRandom();
        for (int puff = 0; puff < puffs; puff++) {
            double speed = 0.12 + 0.3 * room.pressure * random.nextDouble();
            level.sendParticles(ParticleTypes.CLOUD, at.x + (random.nextDouble() - 0.5) * 0.5, at.y + (random.nextDouble() - 0.5) * 0.5, at.z + (random.nextDouble() - 0.5) * 0.5,
                    0, way.x + (random.nextDouble() - 0.5) * 0.5, way.y + (random.nextDouble() - 0.5) * 0.5, way.z + (random.nextDouble() - 0.5) * 0.5, speed);
        }
    }

    private static Vec3[] seen(ServerLevel level, Room room) {
        if (room.breach == null || room.breachWay == null) return null;
        Vec3 at = Vec3.atCenterOf(room.breach).subtract(Vec3.atLowerCornerOf(room.breachWay.getNormal()).scale(0.45));
        Vec3 way = Vec3.atLowerCornerOf(room.breachWay.getNormal());
        if (room.craft == null) return new Vec3[] {at, way};
        return SABLE ? SableRooms.inWorld(level, room.craft, at, way) : null;
    }

    private Leaks() {}
}
