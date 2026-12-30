package com.beyondthecosmos.fuel;

import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CosmosConfig;
import org.jetbrains.annotations.Nullable;

/** Whether rockets need fuel, and how fast they burn it. */
public final class Fuel {
    private static final boolean TEST_GAME = Boolean.getBoolean("beyondthecosmos.smoke") || Boolean.getBoolean("beyondthecosmos.serverSmoke")
            || System.getProperty("neoforge.enabledGameTestNamespaces") != null;
    @Nullable public static volatile Boolean forced;
    public static final double STRETCH = Math.sqrt(CelestialBody.KSP_SCALE);

    public static boolean enabled() {
        Boolean test = forced;
        return test != null ? test : !TEST_GAME && CosmosConfig.get(CosmosConfig.FUEL_NEEDED);
    }
    public static double use() { return CosmosConfig.get(CosmosConfig.FUEL_USE); }
    public static boolean creativeEndless() { return CosmosConfig.get(CosmosConfig.CREATIVE_INFINITE_FUEL); }
    public static boolean endless(@Nullable ControlPanelBlockEntity panel) {
        if (panel == null || !creativeEndless() || panel.pilot() == null || panel.getLevel() == null || panel.getLevel().getServer() == null) return false;
        var player = panel.getLevel().getServer().getPlayerList().getPlayer(panel.pilot());
        return player != null && player.isCreative();
    }

    private Fuel() {}
}
