package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.neoforge.event.ForgeSablePrePhysicsTickEvent;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Vector3d;

/** Crafts in space are held to a top speed. */
public final class CraftTopSpeed {
    public static void register() { NeoForge.EVENT_BUS.addListener(CraftTopSpeed::step); }

    private static void step(ForgeSablePrePhysicsTickEvent event) {
        var system = event.getPhysicsSystem();
        var level = system.getLevel();
        if (!level.dimension().equals(CelestialBodies.SPACE)) return;
        var crafts = SubLevelContainer.getContainer(level);
        if (crafts == null) return;
        double top = CosmosConfig.CRAFT_TOP_SPEED.get();
        for (ServerSubLevel craft : crafts.getAllSubLevels()) {
            if (craft.isRemoved()) continue;
            var handle = system.getPhysicsHandle(craft);
            if (handle == null || !handle.isValid()) continue;
            Vector3d velocity = handle.getLinearVelocity(new Vector3d());
            double speed = velocity.length();
            if (speed > top) handle.addLinearAndAngularVelocity(velocity.mul(top / speed - 1), new Vector3d());
        }
    }

    private CraftTopSpeed() {}
}
