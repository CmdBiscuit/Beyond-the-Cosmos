package com.beyondthecosmos.fuel;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rocketry.Coupling;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

/** Where an engine or an RCS block draws its propellant from. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class FuelSupply {
    public static final TagKey<Block> SOURCES = BlockTags.create(ResourceLocation.fromNamespaceAndPath(BeyondTheCosmos.MOD_ID, "propellant_sources"));
    public static final int KEPT_TICKS = 40;
    static final int MOST_TOUCHING = 1024;
    private static int epoch;

    private final Level level;
    private final List<RocketTankBlockEntity> tanks;
    private final List<BlockPos> others;

    private FuelSupply(Level level, List<RocketTankBlockEntity> tanks, List<BlockPos> others) {
        this.level = level;
        this.tanks = tanks;
        this.others = others;
    }

    public static void shake() { epoch++; }

    public boolean none() { return tanks.isEmpty() && others.isEmpty(); }

    public static FuelSupply among(Level level, Iterable<BlockPos> blocks) {
        List<RocketTankBlockEntity> tanks = new ArrayList<>();
        List<BlockPos> others = new ArrayList<>();
        Set<TankGroup> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (BlockPos at : blocks) {
            BlockState state = level.getBlockState(at);
            if (state.getBlock() instanceof RocketTankBlock) {
                if (level.getBlockEntity(at) instanceof RocketTankBlockEntity tank && seen.add(tank.group())) tanks.add(tank);
            } else if (state.is(SOURCES)) others.add(at.immutable());
        }
        return new FuelSupply(level, tanks, others);
    }
    public static FuelSupply touching(Level level, BlockPos start) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> open = new ArrayDeque<>();
        List<BlockPos> found = new ArrayList<>();
        seen.add(start.immutable());
        for (Direction side : Direction.values()) open.add(start.relative(side));
        while (!open.isEmpty() && found.size() < MOST_TOUCHING) {
            BlockPos at = open.poll();
            if (!seen.add(at) || !level.isLoaded(at)) continue;
            BlockState state = level.getBlockState(at);
            if (!(state.getBlock() instanceof RocketTankBlock) && !state.is(SOURCES)) continue;
            found.add(at);
            for (Direction side : Direction.values()) open.add(at.relative(side));
        }
        return among(level, found);
    }

    private interface Source {
        int amount();
        int capacity();
        int take(int most);
    }
    private List<Source> sources(Propellant propellant) {
        List<Source> sources = new ArrayList<>();
        Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
        for (var tank : tanks) {
            if (tank.isRemoved() || tank.getLevel() != level || tank.propellant() != propellant) continue;
            TankGroup group = tank.group();
            if (!seen.add(group)) continue;
            sources.add(new Source() {
                @Override public int amount() { return group.amount(); }
                @Override public int capacity() { return group.capacity(); }
                @Override public int take(int most) { return group.drain(most, true); }
            });
        }
        for (BlockPos at : others) {
            IFluidHandler handler = level.getCapability(Capabilities.FluidHandler.BLOCK, at, null);
            if (handler == null || !seen.add(handler)) continue;
            boolean holds = false;
            for (int k = 0; k < handler.getTanks() && !holds; k++) holds = Propellant.of(handler.getFluidInTank(k)) == propellant;
            if (!holds) continue;
            sources.add(new Source() {
                @Override public int amount() {
                    long sum = 0;
                    for (int k = 0; k < handler.getTanks(); k++) {
                        FluidStack in = handler.getFluidInTank(k);
                        if (Propellant.of(in) == propellant) sum += in.getAmount();
                    }
                    return (int) Math.min(Integer.MAX_VALUE, sum);
                }
                @Override public int capacity() {
                    long sum = 0;
                    for (int k = 0; k < handler.getTanks(); k++) if (Propellant.of(handler.getFluidInTank(k)) == propellant) sum += handler.getTankCapacity(k);
                    return (int) Math.min(Integer.MAX_VALUE, sum);
                }
                @Override public int take(int most) { return handler.drain(propellant.stack(most), IFluidHandler.FluidAction.EXECUTE).getAmount(); }
            });
        }
        return sources;
    }

    public int amount(Propellant propellant) {
        long sum = 0;
        for (Source source : sources(propellant)) sum += source.amount();
        return (int) Math.min(Integer.MAX_VALUE, sum);
    }
    public int capacity(Propellant propellant) {
        long sum = 0;
        for (Source source : sources(propellant)) sum += source.capacity();
        return (int) Math.min(Integer.MAX_VALUE, sum);
    }
    private static double rounding;
    private static final double GOLDEN = 0.6180339887498949;

    public int draw(Propellant propellant, int most) {
        if (most <= 0) return 0;
        List<Source> sources = sources(propellant);
        int[] held = new int[sources.size()];
        long total = 0;
        for (int k = 0; k < held.length; k++) total += held[k] = Math.max(0, sources.get(k).amount());
        if (total <= 0) return 0;
        int wanted = (int) Math.min(most, total), got = 0;
        rounding = (rounding + GOLDEN) % 1;
        long upTo = 0, cut = 0;
        for (int k = 0; k < held.length; k++) {
            upTo += held[k];
            long next = upTo == total ? wanted : (long) Math.floor(wanted * ((double) upTo / total) + rounding);
            int share = (int) Math.min(held[k], Math.max(0, next - cut));
            cut += share;
            if (share > 0) got += sources.get(k).take(share);
        }
        return got;
    }

    public record Found(Level level, boolean whole, @Nullable Set<BlockPos> own, FuelSupply supply, long at, int epoch) {
        boolean fresh(long now) { return epoch == FuelSupply.epoch && now >= at && now - at < KEPT_TICKS; }
    }
    private static final List<Found> FOUND = new ArrayList<>();

    public static Found find(BlockEntity part, boolean whole, @Nullable Found found) {
        Level level = part.getLevel();
        long now = level == null ? 0 : level.getGameTime();
        if (found != null && found.level() == level && found.fresh(now)) return found;
        if (level == null) return new Found(null, whole, null, new FuelSupply(null, List.of(), List.of()), now, epoch);
        BlockPos at = part.getBlockPos();
        FOUND.removeIf(old -> !old.fresh(now) && old.level() == level || old.level() != level && FOUND.size() > 64);
        for (Found old : FOUND)
            if (old.level() == level && old.whole() == whole && old.own() != null && old.own().contains(at) && old.fresh(now)) return old;
        Coupling.Reach reach = Coupling.reach(part, whole);
        if (reach == null) return new Found(level, whole, null, touching(level, at), now, epoch);
        Found made = new Found(level, whole, reach.own(), among(level, reach.all()), now, epoch);
        FOUND.add(made);
        return made;
    }

    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { FOUND.clear(); }
}
