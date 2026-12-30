package com.beyondthecosmos.rocketry.sable;

import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.Coupling;
import com.beyondthecosmos.rocketry.Gimbal;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.math.JOMLConversion;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.Direction;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/** Engines that steer on a Sable craft. */
final class SableGimbal {
    private record Seen(ServerSubLevel craft, long tick, List<Gimbal.Engine> engines) {}
    private static final Map<ControlPanelBlockEntity, Seen> SEEN = new WeakHashMap<>();

    static List<Gimbal.Engine> firing(ServerSubLevel craft, @Nullable ControlPanelBlockEntity panel) {
        if (panel == null || panel.getLevel() == null) return List.of();
        long now = panel.getLevel().getGameTime();
        Seen seen = SEEN.get(panel);
        if (seen != null && seen.craft() == craft && seen.tick() == now) return seen.engines();
        List<Gimbal.Engine> engines = new ArrayList<>();
        for (ThrusterBlockEntity engine : RocketNetworks.thrustersWith(panel)) {
            double thrust = engine.thrust();
            if (!(thrust > 0) || !Gimbal.leans(engine) || SableCompanion.INSTANCE.getContaining(engine) != craft) continue;
            Direction exhaust = engine.exhaust();
            engines.add(new Gimbal.Engine(JOMLConversion.atCenterOf(engine.getBlockPos()), new Vector3d(-exhaust.getStepX(), -exhaust.getStepY(), -exhaust.getStepZ()), thrust));
        }
        List<Gimbal.Engine> kept = List.copyOf(engines);
        SEEN.put(panel, new Seen(craft, now, kept));
        return kept;
    }

    @Nullable static Vector3dc steering(ThrusterBlockEntity engine, ServerSubLevel craft) {
        var level = engine.getLevel();
        if (level == null || engine.network() == null || !Gimbal.leans(engine)) return null;
        var panel = RocketNetworks.panel(level, engine.network());
        if (panel == null) return null;
        panel = Coupling.flying(panel);
        if (SableCompanion.INSTANCE.getContaining(panel) != craft) return null;
        return panel.steering(level.getGameTime());
    }

    private SableGimbal() {}
}
