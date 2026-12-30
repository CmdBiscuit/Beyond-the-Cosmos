package com.beyondthecosmos.smoke;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.OwnPlace;
import com.beyondthecosmos.space.SpaceFrame;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** A game that tells the server a false place crosses nowhere. */
final class FalsePlaceSmoke {
    private static int step, ticks, settled;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        var player = game.player;
        if (player == null || game.level == null) return false;
        boolean space = CosmosClientSmoke.ready(CelestialBodies.SPACE), earth = CosmosClientSmoke.ready(Level.OVERWORLD);
        long tick = game.level.getGameTime() + 1;
        switch (step) {
            case 0 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> {
                    var spawn = p.server.overworld().getSharedSpawnPos();
                    p.setGameMode(GameType.CREATIVE);
                    p.teleportTo(p.server.overworld(), spawn.getX() + 0.5, 200, spawn.getZ() + 0.5, Set.of(), 0, 0);
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                });
                if (earth && ticks > 60) go(1);
                CosmosClientSmoke.require(ticks < 600, "Never got to Earth");
            }
            case 1 -> {
                if (ticks <= 20) tell(Level.OVERWORLD, new Vec3(player.getX(), CelestialBodies.EARTH.exitAltitude() + 100, player.getZ()), tick);
                if (ticks > 20 && ticks <= 40) tell(Level.OVERWORLD, new Vec3(Double.NaN, Double.POSITIVE_INFINITY, Double.NaN), tick);
                CosmosClientSmoke.require(!space, "A false place over Earth's edge took them into space from Y " + (int) player.getY());
                if (ticks == 80) { say("false places over Earth's edge: still in Earth's world"); go(2); }
            }
            case 2 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> {
                    p.teleportTo(p.server.getLevel(CelestialBodies.SPACE), 7000.5, 1000.01, -Math.max(60_000, 1.7 * CelestialBodies.EARTH.halfSize()) - 0.5, Set.of(), 180, 0);
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                });
                if (space && settled++ > 60) go(3);
                CosmosClientSmoke.require(ticks < 900, "Never got far out over Earth");
            }
            case 3 -> {
                if (ticks <= 20) tell(CelestialBodies.SPACE, SpaceFrame.of(CelestialBodies.EARTH).toLocal(CelestialBodies.EARTH.center(tick), tick), tick);
                if (ticks > 20 && ticks <= 40) tell(CelestialBodies.SPACE, player.position(), Long.MAX_VALUE);
                CosmosClientSmoke.require(!earth, "A false place inside Earth took them down from far out in space");
                if (ticks == 80) { say("false places inside Earth: still in space");
                    CosmosClientSmoke.require(OwnPlace.refused >= 80, "Only " + OwnPlace.refused + " of the false places were refused");
                    return true; }
            }
        }
        return false;
    }

    private static void tell(ResourceKey<Level> world, Vec3 place, long tick) {
        PacketDistributor.sendToServer(new OwnPlace(world, place.x, place.y, place.z, tick));
    }
    private static void go(int to) { step = to; ticks = 0; settled = 0; }
    private static void say(String what) { System.out.println("COSMOS_SMOKE: falseplace: " + what); }

    private FalsePlaceSmoke() {}
}