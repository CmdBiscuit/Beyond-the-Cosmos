package com.beyondthecosmos.fuel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** A whole propellant tank: tank blocks of one kind joined into a box 1x1. */
public final class TankGroup {
    public static final int MOST_WIDE = 3, MOST_HIGH = 32;
    static final int MOST_REFORMED = 4096;
    private static final Comparator<BlockPos> BOTTOM_UP = Comparator.<BlockPos>comparingInt(at -> at.getY()).thenComparingInt(at -> at.getX()).thenComparingInt(at -> at.getZ());

    private final Level level;
    private final List<RocketTankBlockEntity> members;
    private final int[] layers;
    private boolean stale;

    private TankGroup(Level level, List<RocketTankBlockEntity> members) {
        this.level = level;
        this.members = members;
        List<Integer> starts = new ArrayList<>();
        for (int i = 0; i < members.size(); i++)
            if (i == 0 || members.get(i).getBlockPos().getY() != members.get(i - 1).getBlockPos().getY()) starts.add(i);
        starts.add(members.size());
        layers = starts.stream().mapToInt(Integer::intValue).toArray();
    }

    boolean stale() { return stale; }
    void stale(boolean stale) { this.stale = stale; }

    public List<RocketTankBlockEntity> members() { return members; }
    public int amount() {
        int sum = 0;
        for (var member : members) sum += member.amount();
        return sum;
    }
    public int capacity() { return members.size() * RocketTankBlockEntity.CAPACITY; }
    public Propellant propellant() { return members.isEmpty() ? Propellant.HYDROGEN : members.getFirst().propellant(); }
    public String shape() {
        if (members.isEmpty()) return "0";
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (var member : members) {
            BlockPos at = member.getBlockPos();
            minX = Math.min(minX, at.getX()); maxX = Math.max(maxX, at.getX());
            minY = Math.min(minY, at.getY()); maxY = Math.max(maxY, at.getY());
            minZ = Math.min(minZ, at.getZ()); maxZ = Math.max(maxZ, at.getZ());
        }
        return String.format(Locale.ROOT, "%d×%d×%d", maxX - minX + 1, maxZ - minZ + 1, maxY - minY + 1);
    }

    public int fill(int most, boolean execute) {
        int held = amount(), put = Math.max(0, Math.min(most, capacity() - held));
        if (execute && put > 0) settle(held + put);
        return put;
    }
    public int drain(int most, boolean execute) {
        int held = amount(), taken = Math.max(0, Math.min(most, held));
        if (execute && taken > 0) settle(held - taken);
        return taken;
    }
    void settle(int total) {
        spread(total);
        if (level != null && !level.isClientSide) for (var member : members) show(member, level.getBlockState(member.getBlockPos()));
    }
    private void spread(int total) {
        int left = Math.clamp(total, 0, capacity());
        for (int layer = 0; layer + 1 < layers.length; layer++) {
            int from = layers[layer], to = layers[layer + 1], count = to - from;
            int here = Math.min(left, count * RocketTankBlockEntity.CAPACITY), each = here / count, over = here % count;
            for (int i = from; i < to; i++) members.get(i).amount(each + (i - from < over ? 1 : 0));
            left -= here;
        }
    }
    private void show(RocketTankBlockEntity member, BlockState joined) {
        Level at = member.getLevel();
        if (member.isRemoved() || at == null || !(joined.getBlock() instanceof RocketTankBlock)) return;
        BlockState state = joined.setValue(RocketTankBlock.FILL, RocketTankBlock.fillOf(member.amount()));
        if (state != at.getBlockState(member.getBlockPos())) at.setBlock(member.getBlockPos(), state, Block.UPDATE_CLIENTS);
    }

    static TankGroup of(RocketTankBlockEntity start) {
        Level level = start.getLevel();
        List<RocketTankBlockEntity> found = new ArrayList<>();
        if (level != null) {
            Block block = start.getBlockState().getBlock();
            Set<BlockPos> seen = new HashSet<>();
            ArrayDeque<BlockPos> open = new ArrayDeque<>();
            open.add(start.getBlockPos());
            seen.add(start.getBlockPos());
            while (!open.isEmpty() && found.size() < MOST_WIDE * MOST_WIDE * MOST_HIGH) {
                BlockPos at = open.poll();
                BlockState state = level.getBlockState(at);
                if (!state.is(block) || !(level.getBlockEntity(at) instanceof RocketTankBlockEntity member)) continue;
                found.add(member);
                for (Direction side : Direction.values()) {
                    if (!state.getValue(RocketTankBlock.JOINED.get(side))) continue;
                    BlockPos next = at.relative(side);
                    if (!seen.add(next) || !level.isLoaded(next)) continue;
                    BlockState there = level.getBlockState(next);
                    if (there.is(block) && there.getValue(RocketTankBlock.JOINED.get(side.getOpposite()))) open.add(next);
                }
            }
        }
        if (found.isEmpty()) found.add(start);
        found.sort(Comparator.comparing(RocketTankBlockEntity::getBlockPos, BOTTOM_UP));
        TankGroup group = new TankGroup(level, found);
        for (var member : found) member.group = group;
        return group;
    }

    static void reform(Level level, BlockPos changed, RocketTankBlock block) {
        Set<BlockPos> blocks = new HashSet<>();
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        open.add(changed.immutable());
        for (Direction side : Direction.values()) open.add(changed.relative(side));
        while (!open.isEmpty() && blocks.size() < MOST_REFORMED) {
            BlockPos at = open.poll();
            if (blocks.contains(at) || !level.isLoaded(at) || !level.getBlockState(at).is(block)) continue;
            blocks.add(at);
            for (Direction side : Direction.values()) {
                BlockPos next = at.relative(side);
                if (!blocks.contains(next)) open.add(next);
            }
        }
        if (blocks.isEmpty()) return;
        List<BlockPos> order = new ArrayList<>(blocks);
        order.sort(BOTTOM_UP);
        Set<BlockPos> taken = new HashSet<>();
        for (BlockPos corner : order) {
            if (taken.contains(corner)) continue;
            int wide = 1;
            for (int w = MOST_WIDE; w > 1; w--) if (free(blocks, taken, corner, w)) { wide = w; break; }
            int high = 1;
            while (high < MOST_HIGH && free(blocks, taken, corner.above(high), wide)) high++;
            List<BlockPos> box = new ArrayList<>(wide * wide * high);
            for (int y = 0; y < high; y++) for (int x = 0; x < wide; x++) for (int z = 0; z < wide; z++) box.add(corner.offset(x, y, z));
            taken.addAll(box);
            join(level, box);
        }
    }
    private static boolean free(Set<BlockPos> blocks, Set<BlockPos> taken, BlockPos corner, int wide) {
        for (int x = 0; x < wide; x++) for (int z = 0; z < wide; z++) {
            BlockPos at = corner.offset(x, 0, z);
            if (!blocks.contains(at) || taken.contains(at)) return false;
        }
        return true;
    }
    private static void join(Level level, List<BlockPos> box) {
        Set<BlockPos> inside = new HashSet<>(box);
        List<RocketTankBlockEntity> members = new ArrayList<>(box.size());
        for (BlockPos at : box) if (level.getBlockEntity(at) instanceof RocketTankBlockEntity member) members.add(member);
        if (members.isEmpty()) return;
        TankGroup group = new TankGroup(level, members);
        int total = 0;
        for (var member : members) {
            total += member.amount();
            if (member.group != null && member.group != group) member.group.stale(true);
            member.group = group;
        }
        group.spread(total);
        for (var member : members) {
            BlockState state = level.getBlockState(member.getBlockPos());
            for (Direction side : Direction.values())
                state = state.setValue(RocketTankBlock.JOINED.get(side), inside.contains(member.getBlockPos().relative(side)));
            group.show(member, state);
        }
    }
}
