package com.beyondthecosmos.power;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.capabilities.BlockCapabilityCache;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** One grid: nodes that touch and the machines touching them. */
public final class Grid {
    static final long INBOX_MOST = 100_000;
    final List<PowerNode> nodes = new ArrayList<>();
    final List<PanelBlockEntity> panels = new ArrayList<>();
    final List<BatteryBlockEntity> batteries = new ArrayList<>();
    private final List<BlockCapabilityCache<IEnergyStorage, Direction>> machines = new ArrayList<>();
    long inbox;
    private long made, used, charged, drawn;
    private final long[][] last = new long[4][20];
    private int slot;

    void add(PowerNode node) {
        nodes.add(node);
        if (node instanceof PanelBlockEntity panel) panels.add(panel);
        if (node instanceof BatteryBlockEntity battery) batteries.add(battery);
    }
    void findMachines(ServerLevel level, Set<Long> allNodes) {
        Set<Long> seen = new HashSet<>();
        for (PowerNode node : nodes) {
            BlockPos at = node.getBlockPos();
            for (Direction side : Direction.values()) {
                BlockPos next = at.relative(side);
                long key = next.asLong();
                if (allNodes.contains(key) || !seen.add(key) || !level.isLoaded(next) || level.getBlockState(next).isAir()) continue;
                machines.add(BlockCapabilityCache.create(Capabilities.EnergyStorage.BLOCK, level, next, side.getOpposite()));
            }
        }
    }

    void tick(ServerLevel level) {
        long fromOutside = inbox;
        inbox = 0;
        long light = 0;
        for (PanelBlockEntity panel : panels) light += panel.produce(level);
        List<IEnergyStorage> takers = new ArrayList<>(), givers = new ArrayList<>(), stores = new ArrayList<>();
        Set<IEnergyStorage> met = Collections.newSetFromMap(new IdentityHashMap<>());
        for (BatteryBlockEntity battery : batteries) { stores.add(battery.cell()); met.add(battery.cell()); }
        for (var cache : machines) {
            IEnergyStorage machine = cache.getCapability();
            if (machine == null || !met.add(machine)) continue;
            boolean in = machine.canReceive(), out = machine.canExtract();
            if (in && out) stores.add(machine);
            else if (in) takers.add(machine);
            else if (out) givers.add(machine);
        }
        long[] asks = new long[takers.size()];
        long asked = 0;
        for (int i = 0; i < asks.length; i++) asked += asks[i] = Math.max(0, takers.get(i).receiveEnergy(Integer.MAX_VALUE, true));
        long cameIn = fromOutside + light;
        long[] givable = new long[givers.size()];
        long canGive = 0;
        for (int i = 0; i < givable.length; i++) canGive += givable[i] = Math.max(0, givers.get(i).extractEnergy(Integer.MAX_VALUE, true));
        long[] held = new long[stores.size()];
        long canDraw = 0;
        for (int i = 0; i < held.length; i++) canDraw += held[i] = Math.max(0, stores.get(i).extractEnergy(Integer.MAX_VALUE, true));
        long given = share(takers, asks, asked, Math.min(asked, cameIn + canGive + canDraw), true, null);
        long need = given;
        long fromIn = Math.min(need, cameIn);
        need -= fromIn;
        long[] tookFrom = new long[givers.size()];
        long fromGivers = need > 0 ? share(givers, givable, canGive, Math.min(need, canGive), false, tookFrom) : 0;
        need -= fromGivers;
        long fromStores = need > 0 ? share(stores, held, canDraw, Math.min(need, canDraw), false, null) : 0;
        long outsideLeft = Math.max(0, fromOutside - fromIn), lightLeft = cameIn - fromIn - outsideLeft;
        long spare = outsideLeft + lightLeft, chargedNow = 0, giversCharged = 0;
        if (fromStores == 0 && !stores.isEmpty()) {
            long[] room = new long[stores.size()];
            long rooms = 0;
            for (int i = 0; i < room.length; i++) rooms += room[i] = Math.max(0, stores.get(i).receiveEnergy(Integer.MAX_VALUE, true));
            if (spare > 0) chargedNow = share(stores, room, rooms, Math.min(spare, rooms), true, null);
            long roomLeft = rooms - chargedNow, giversLeft = canGive - fromGivers;
            if (roomLeft > 0 && giversLeft > 0) {
                long[] left = new long[givers.size()];
                for (int i = 0; i < left.length; i++) left[i] = Math.max(0, givable[i] - tookFrom[i]);
                long got = share(givers, left, giversLeft, Math.min(roomLeft, giversLeft), false, null);
                for (int i = 0; i < room.length; i++) room[i] = Math.max(0, stores.get(i).receiveEnergy(Integer.MAX_VALUE, true));
                giversCharged = share(stores, room, roomLeft, got, true, null);
                fromGivers += got;
            }
        }
        inbox = Math.min(INBOX_MOST, Math.max(0, outsideLeft - chargedNow));
        chargedNow += giversCharged;
        made = light + fromOutside + fromGivers;
        used = given;
        charged = chargedNow;
        drawn = fromStores;
        last[0][slot] = made;
        last[1][slot] = used;
        last[2][slot] = charged;
        last[3][slot] = drawn;
        slot = (slot + 1) % 20;
    }

    private static long share(List<IEnergyStorage> to, long[] weights, long sum, long total, boolean in, long[] each) {
        if (total <= 0 || sum <= 0) return 0;
        long moved = 0;
        long[] done = each != null ? each : new long[to.size()];
        for (int i = 0; i < to.size(); i++) {
            long part = total >= sum ? weights[i] : weights[i] * total / sum;
            if (part <= 0) continue;
            done[i] = move(to.get(i), part, in);
            moved += done[i];
        }
        for (int i = 0; i < to.size() && moved < total; i++) {
            long more = Math.min(total - moved, weights[i] - done[i]);
            if (more <= 0) continue;
            long extra = move(to.get(i), more, in);
            done[i] += extra;
            moved += extra;
        }
        return moved;
    }
    private static long move(IEnergyStorage storage, long amount, boolean in) {
        int most = (int) Math.min(Integer.MAX_VALUE, amount);
        return in ? storage.receiveEnergy(most, false) : storage.extractEnergy(most, false);
    }

    long accept(long most, boolean simulate) {
        long taken = Math.clamp(INBOX_MOST - inbox, 0, Math.max(0, most));
        if (!simulate) inbox += taken;
        return taken;
    }
    long give(long most, boolean simulate) {
        long given = 0;
        for (BatteryBlockEntity battery : batteries) {
            if (given >= most) break;
            given += battery.cell().extractEnergy((int) Math.min(Integer.MAX_VALUE, most - given), simulate);
        }
        return given;
    }

    public long stored() { long all = 0; for (BatteryBlockEntity battery : batteries) all += battery.cell().getEnergyStored(); return all; }
    public long capacity() { long all = 0; for (BatteryBlockEntity battery : batteries) all += battery.cell().getMaxEnergyStored(); return all; }
    public double madeEach() { return average(0); }
    public double usedEach() { return average(1); }
    public double chargedEach() { return average(2); }
    public double drawnEach() { return average(3); }
    private double average(int which) { long sum = 0; for (long each : last[which]) sum += each; return sum / 20.0; }
    public long madeNow() { return made; }
    public long usedNow() { return used; }
    public int nodeCount() { return nodes.size(); }
    public int panelCount() { return panels.size(); }
    public int batteryCount() { return batteries.size(); }
    public int machineCount() {
        Set<IEnergyStorage> met = Collections.newSetFromMap(new IdentityHashMap<>());
        for (BatteryBlockEntity battery : batteries) met.add(battery.cell());
        int found = 0;
        for (var cache : machines) {
            IEnergyStorage machine = cache.getCapability();
            if (machine != null && met.add(machine)) found++;
        }
        return found;
    }
}
