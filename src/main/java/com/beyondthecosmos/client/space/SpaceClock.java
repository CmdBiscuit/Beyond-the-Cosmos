package com.beyondthecosmos.client.space;

import com.beyondthecosmos.client.space.sable.SableCrew;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.fml.ModList;

/** The game time space is drawn at in the player's game. */
public final class SpaceClock {
    private static Boolean sable;

    public static double drawn(ClientLevel level, float partial) {
        double clock = level.getGameTime() + (double) partial;
        var player = Minecraft.getInstance().player;
        if (player == null || player.level() != level || !sable()) return clock;
        double craft = SableCrew.drawnTick(player, partial);
        return Double.isFinite(craft) && Math.abs(clock - craft) < 40 ? craft : clock;
    }

    private static boolean sable() {
        if (sable == null) sable = ModList.get().isLoaded("sable");
        return sable;
    }

    private SpaceClock() {}
}
