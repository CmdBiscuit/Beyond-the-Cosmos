package com.beyondthecosmos.rocketry;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rocketry.sable.SableRocketry;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.jetbrains.annotations.Nullable;

/** Which control panel flies which thrusters and RCS blocks, on the server, per world. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class RocketNetworks {
    private static final Map<ResourceKey<Level>, Map<UUID, ControlPanelBlockEntity>> PANELS = new HashMap<>();
    private static final Map<ResourceKey<Level>, Map<UUID, Set<ThrusterBlockEntity>>> THRUSTERS = new HashMap<>();
    private static final Map<ResourceKey<Level>, Map<UUID, Set<RcsThrusterBlockEntity>>> RCS = new HashMap<>();

    static void add(ControlPanelBlockEntity panel) {
        UUID network = panel.network();
        if (network != null && panel.getLevel() != null) PANELS.computeIfAbsent(panel.getLevel().dimension(), d -> new HashMap<>()).put(network, panel);
    }
    public static void arrived(ControlPanelBlockEntity panel) { add(panel); }
    static void remove(ControlPanelBlockEntity panel) {
        var panels = panel.getLevel() == null ? null : PANELS.get(panel.getLevel().dimension());
        if (panels != null) panels.values().remove(panel);
    }
    static void add(ThrusterBlockEntity thruster) {
        if (thruster.network() != null && thruster.getLevel() != null)
            THRUSTERS.computeIfAbsent(thruster.getLevel().dimension(), d -> new HashMap<>())
                    .computeIfAbsent(thruster.network(), n -> Collections.newSetFromMap(new IdentityHashMap<>())).add(thruster);
    }
    static void remove(ThrusterBlockEntity thruster) { forget(THRUSTERS, thruster); }
    static void add(RcsThrusterBlockEntity rcs) {
        if (rcs.network() != null && rcs.getLevel() != null)
            RCS.computeIfAbsent(rcs.getLevel().dimension(), d -> new HashMap<>())
                    .computeIfAbsent(rcs.network(), n -> Collections.newSetFromMap(new IdentityHashMap<>())).add(rcs);
    }
    static void remove(RcsThrusterBlockEntity rcs) { forget(RCS, rcs); }
    private static <T extends BlockEntity> void forget(Map<ResourceKey<Level>, Map<UUID, Set<T>>> parts, T part) {
        var networks = part.getLevel() == null ? null : parts.get(part.getLevel().dimension());
        if (networks == null) return;
        for (var it = networks.values().iterator(); it.hasNext(); ) {
            var paired = it.next();
            paired.remove(part);
            if (paired.isEmpty()) it.remove();
        }
    }

    @Nullable public static ControlPanelBlockEntity panel(Level level, @Nullable UUID network) {
        var panels = network == null ? null : PANELS.get(level.dimension());
        var panel = panels == null ? null : panels.get(network);
        if (panel != null && gone(panel)) {
            panels.remove(network, panel);
            return null;
        }
        return panel;
    }
    private static Boolean sable;
    private static boolean gone(BlockEntity entity) {
        if (entity.isRemoved()) return true;
        if (sable == null) sable = ModList.get().isLoaded("sable");
        return sable && SableRocketry.leftBehind(entity);
    }
    public static List<ControlPanelBlockEntity> panels(Level level) {
        var panels = PANELS.get(level.dimension());
        if (panels == null || panels.isEmpty()) return List.of();
        panels.values().removeIf(RocketNetworks::gone);
        return new ArrayList<>(panels.values());
    }
    public static float throttle(Level level, @Nullable UUID network) {
        var panel = panel(level, network);
        return panel != null && panel.ignition() ? panel.throttle() : 0;
    }
    public static float throttle(BlockEntity part, @Nullable UUID network) {
        var panel = part.getLevel() == null ? null : panel(part.getLevel(), network);
        if (panel == null || !Coupling.together(part, panel)) return 0;
        panel = Coupling.flying(panel);
        return panel.ignition() ? panel.throttle() : 0;
    }
    public static boolean apart(BlockEntity part, @Nullable UUID network) {
        var panel = part.getLevel() == null ? null : panel(part.getLevel(), network);
        return panel != null && !Coupling.together(part, panel);
    }
    public static int thrusters(Level level, @Nullable UUID network) { return thrustersOn(level, network).size(); }
    public static Set<ThrusterBlockEntity> thrustersOn(Level level, @Nullable UUID network) { return on(THRUSTERS, level, network); }
    public static List<ThrusterBlockEntity> thrustersWith(ControlPanelBlockEntity panel) {
        if (panel.getLevel() == null) return List.of();
        List<ThrusterBlockEntity> with = new ArrayList<>();
        for (var thruster : thrustersOn(panel.getLevel(), panel.network())) if (Coupling.together(thruster, panel)) with.add(thruster);
        return with;
    }
    public static int rcs(Level level, @Nullable UUID network) { return rcsOn(level, network).size(); }
    public static Set<RcsThrusterBlockEntity> rcsOn(Level level, @Nullable UUID network) { return on(RCS, level, network); }
    public static List<RcsThrusterBlockEntity> rcsWith(ControlPanelBlockEntity panel) {
        if (panel.getLevel() == null) return List.of();
        List<RcsThrusterBlockEntity> with = new ArrayList<>();
        for (var rcs : rcsOn(panel.getLevel(), panel.network())) if (Coupling.together(rcs, panel)) with.add(rcs);
        return with;
    }
    private static <T extends BlockEntity> Set<T> on(Map<ResourceKey<Level>, Map<UUID, Set<T>>> parts, Level level, @Nullable UUID network) {
        var networks = network == null ? null : parts.get(level.dimension());
        var paired = networks == null ? null : networks.get(network);
        if (paired == null) return Set.of();
        paired.removeIf(RocketNetworks::gone);
        return Collections.unmodifiableSet(paired);
    }

    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { PANELS.clear(); THRUSTERS.clear(); RCS.clear(); }
    private RocketNetworks() {}
}
