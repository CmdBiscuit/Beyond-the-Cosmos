package com.beyondthecosmos.power;

import com.beyondthecosmos.BeyondTheCosmos;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;

/** Every world's grids: the nodes loaded in it. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class PowerGrids {
    private static final Map<ResourceKey<Level>, World> WORLDS = new HashMap<>();

    private static final class World {
        final Map<Long, PowerNode> nodes = new HashMap<>();
        final Map<Long, Grid> of = new HashMap<>();
        final List<Grid> grids = new ArrayList<>();
        boolean dirty, ticking;
    }

    static void joined(ServerLevel level, PowerNode node) {
        World world = WORLDS.computeIfAbsent(level.dimension(), key -> new World());
        world.nodes.put(node.getBlockPos().asLong(), node);
        world.dirty = true;
    }
    static void left(ServerLevel level, PowerNode node) {
        World world = WORLDS.get(level.dimension());
        if (world == null) return;
        long at = node.getBlockPos().asLong();
        if (world.nodes.get(at) == node) {
            world.nodes.remove(at);
            world.dirty = true;
        }
    }
    public static void changed(Level level) {
        if (!(level instanceof ServerLevel server)) return;
        World world = WORLDS.get(server.dimension());
        if (world != null) world.dirty = true;
    }

    @Nullable public static Grid of(ServerLevel level, BlockPos at) {
        World world = WORLDS.get(level.dimension());
        if (world == null) return null;
        if (world.dirty && !world.ticking) rebuild(level, world);
        return world.of.get(at.asLong());
    }
    public static List<Grid> all(ServerLevel level) {
        World world = WORLDS.get(level.dimension());
        if (world == null) return List.of();
        if (world.dirty && !world.ticking) rebuild(level, world);
        return List.copyOf(world.grids);
    }

    @SubscribeEvent static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        World world = WORLDS.get(level.dimension());
        if (world == null) return;
        if (world.dirty) rebuild(level, world);
        world.ticking = true;
        try {
            for (Grid grid : world.grids) grid.tick(level);
        } finally { world.ticking = false; }
        if (world.nodes.isEmpty()) WORLDS.remove(level.dimension());
    }
    @SubscribeEvent static void stopped(ServerStoppedEvent event) { WORLDS.clear(); }

    private static void rebuild(ServerLevel level, World world) {
        world.dirty = false;
        Map<Long, Long> waiting = new HashMap<>();
        for (Grid old : world.grids) if (old.inbox > 0 && !old.nodes.isEmpty()) waiting.merge(old.nodes.get(0).getBlockPos().asLong(), old.inbox, Long::sum);
        world.nodes.values().removeIf(PowerNode::isRemoved);
        world.of.clear();
        world.grids.clear();
        for (var entry : world.nodes.entrySet()) {
            if (world.of.containsKey(entry.getKey())) continue;
            Grid grid = new Grid();
            ArrayDeque<Long> todo = new ArrayDeque<>();
            todo.add(entry.getKey());
            world.of.put(entry.getKey(), grid);
            while (!todo.isEmpty()) {
                long at = todo.poll();
                grid.add(world.nodes.get(at));
                for (Direction side : Direction.values()) {
                    long next = BlockPos.offset(at, side);
                    if (world.nodes.containsKey(next) && !world.of.containsKey(next)) {
                        world.of.put(next, grid);
                        todo.add(next);
                    }
                }
            }
            grid.findMachines(level, world.nodes.keySet());
            world.grids.add(grid);
        }
        for (var wait : waiting.entrySet()) {
            Grid grid = world.of.get(wait.getKey());
            if (grid != null) grid.inbox = Math.min(Grid.INBOX_MOST, grid.inbox + wait.getValue());
        }
    }

    private PowerGrids() {}
}
