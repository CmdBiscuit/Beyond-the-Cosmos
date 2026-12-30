package com.beyondthecosmos.space;

import java.util.List;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.common.NeoForgeMod;

/** Players flown by another mod without Minecraft's own flight. */
public final class OtherFlight {
    private static final List<ResourceLocation> KNOWN = List.of(ResourceLocation.fromNamespaceAndPath("createlanterns", "ring_flight"));

    public static boolean flies(Player player) { return player.getAbilities().flying || flown(player); }

    public static boolean flown(Player player) {
        if (player.isPassenger() || player.isSpectator()) return false;
        var flight = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        if (flight == null) return false;
        for (var known : KNOWN) if (flight.hasModifier(known)) return true;
        return false;
    }

    private OtherFlight() {}
}