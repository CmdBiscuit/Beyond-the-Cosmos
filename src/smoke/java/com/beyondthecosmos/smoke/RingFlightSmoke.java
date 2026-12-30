package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.SpaceCarry;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.SpaceFrame;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.common.NeoForgeMod;

/** Flying in space in survival by another mod's flight. */
final class RingFlightSmoke {
    private static final ResourceLocation MARK = ResourceLocation.fromNamespaceAndPath("createlanterns", "ring_flight");
    private static final String MOD = "io.github.vidarrcrib.createlanterns.";
    private static int step, ticks, settled;
    private static Vec3 from, look;
    private static double height;
    private static volatile String serverFailure;

    private static boolean real() { return ModList.get().isLoaded("createlanterns"); }

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        CosmosClientSmoke.require(serverFailure == null, "On the server: " + serverFailure);
        var player = game.player;
        if (player == null || game.level == null) return false;
        var options = game.options;
        boolean space = CosmosClientSmoke.ready(CelestialBodies.SPACE), earth = CosmosClientSmoke.ready(Level.OVERWORLD);
        if (ticks % 20 == 0 && step < 11) CosmosClientSmoke.server(RingFlightSmoke::keepUp);
        switch (step) {
            case 0 -> {
                if (ticks == 1) {
                    say(real() ? "with Create: Lanterns" : "without Create: Lanterns: its mark stands in for it");
                    CosmosClientSmoke.server(p -> {
                        var spawn = p.server.overworld().getSharedSpawnPos();
                        p.setGameMode(GameType.SURVIVAL);
                        p.teleportTo(p.server.overworld(), spawn.getX() + 0.5, CelestialBodies.EARTH.exitAltitude() - 40, spawn.getZ() + 0.5, Set.of(), 0, 0);
                        wear(p);
                        fly(p, true);
                    });
                }
                if (earth && ticks > 10 && marked(player)) go(1);
                CosmosClientSmoke.require(ticks < 200, "The ring's flight never reached the player's own game");
            }
            case 1 -> {
                options.keyJump.setDown(true);
                if (!real() && earth) player.setDeltaMovement(0, 1, 0);
                if (space) { options.keyJump.setDown(false); go(2); }
                CosmosClientSmoke.require(ticks < 600, "The ring never flew them up out of Earth: at Y " + player.getY());
            }
            case 2 -> {
                if (ticks == 40) mark(game);
                if (ticks == 100) {
                    Vec3 went = went(game);
                    say(String.format(Locale.ROOT, "hovering 3 s: %.2f blocks over the ground, %.2f up or down, health %.1f", went.length(), height(game) - height, player.getHealth()));
                    CosmosClientSmoke.require(space && marked(player) && !player.getAbilities().flying, "Still in space, still flying by the ring and not by Minecraft's own flight");
                    CosmosClientSmoke.require(went.length() < 2, "Hovering by the ring over Earth they must stay where they are, not go " + fmt(went));
                    CosmosClientSmoke.require(player.getHealth() >= 20, "Hovering in space must not hurt");
                    go(3);
                }
            }
            case 3 -> climb(game, space, 4);
            case 4 -> along(game, options.keyUp, 1, "W", 5);
            case 5 -> along(game, options.keyDown, -1, "S", 6);
            case 6 -> {
                tap(game, false);
                if (ticks == 40) { CosmosClientSmoke.require(!marked(player), "A double tap of jump must let go of the ring's flight"); mark(game); }
                if (ticks == 100) {
                    say(String.format(Locale.ROOT, "let go of: %.2f blocks lower after 3 s", height - height(game)));
                    CosmosClientSmoke.require(SpaceCarry.falling() && height(game) < height - 5, "Without the ring they must fall toward Earth");
                    go(7);
                }
            }
            case 7 -> {
                tap(game, true);
                if (ticks == 40) { CosmosClientSmoke.require(marked(player), "A double tap of jump must take the ring's flight up again"); }
                if (ticks == 90) mark(game);
                if (ticks == 130) {
                    say(String.format(Locale.ROOT, "taken up again: %.2f blocks over the ground in 2 s", went(game).length()));
                    CosmosClientSmoke.require(went(game).length() < 2, "Taken up again the ring must stop their fall: went " + fmt(went(game)));
                    go(8);
                }
            }
            case 8 -> {
                options.keyShift.setDown(true);
                if (earth) {
                    options.keyShift.setDown(false);
                    say("back down into Earth after " + ticks + " ticks, at Y " + (int) player.getY());
                    go(9);
                }
                CosmosClientSmoke.require(ticks < 900, "The ring never brought them back down into Earth: " + String.format(Locale.ROOT, "%.1f", height(game)) + " blocks up");
            }
            case 9 -> {
                if (ticks == 20) {
                    CosmosClientSmoke.require(earth && marked(player), "Back in Earth's world the ring must still fly them");
                    CosmosClientSmoke.server(p -> {
                        p.teleportTo(p.server.getLevel(CelestialBodies.SPACE), 7000.5, 1000.01, -Math.max(60_000, 1.7 * CelestialBodies.EARTH.halfSize()) - 0.5, Set.of(), 180, 0);
                        p.setDeltaMovement(Vec3.ZERO);
                    });
                }
                if (ticks > 30 && space && settled == 0) settled = ticks;
                if (settled > 0 && ticks == settled + 60) from = player.position();
                if (settled > 0 && ticks == settled + 160) {
                    say(String.format(Locale.ROOT, "far out, hovering 5 s: %.2f blocks", player.position().distanceTo(from)));
                    CosmosClientSmoke.require(player.position().distanceTo(from) < 2, "Far out the ring must keep them where they are");
                    from = player.position();
                    options.keyUp.setDown(true);
                }
                if (settled > 0 && ticks == settled + 220) {
                    options.keyUp.setDown(false);
                    Vec3 went = player.position().subtract(from);
                    say(String.format(Locale.ROOT, "far out, W for 3 s: %s, %.1f blocks", fmt(went), went.length()));
                    CosmosClientSmoke.require(went.length() > 60 && went.normalize().dot(player.getLookAngle()) > 0.95, "Far out W must fly them the way they look");
                    go(10);
                }
                CosmosClientSmoke.require(ticks < 900, "Never got far out over Earth");
            }
            case 10 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> {
                    fly(p, false);
                    p.getAbilities().mayfly = true;
                    p.getAbilities().flying = true;
                    p.onUpdateAbilities();
                });
                if (ticks == 40) { from = player.position(); options.keyUp.setDown(true); }
                if (ticks == 100) {
                    options.keyUp.setDown(false);
                    double went = player.position().distanceTo(from);
                    say(String.format(Locale.ROOT, "flying in survival by Minecraft's own flight, W for 3 s: %.1f blocks, flying speed %.3f", went, player.getAbilities().getFlyingSpeed()));
                    CosmosClientSmoke.require(!player.isCreative() && !marked(player) && player.getAbilities().flying && went > 60, "A survival player who may fly must fly in space as fast as in creative: " + went + " blocks in 3 s");
                    go(11);
                }
            }
            case 11 -> {
                if (ticks == 1) CosmosClientSmoke.server(p -> {
                    p.getAbilities().mayfly = p.getAbilities().flying = false;
                    p.onUpdateAbilities();
                });
                if (ticks == 20) {
                    CosmosClientSmoke.require(Math.abs(player.getAbilities().getFlyingSpeed() - 0.05f) < 1.0E-4, "The flying speed they had must come back: " + player.getAbilities().getFlyingSpeed());
                    CosmosClientSmoke.server(p -> p.setGameMode(GameType.CREATIVE));
                }
                return ticks > 40;
            }
        }
        return false;
    }

    private static void climb(Minecraft game, boolean space, int next) {
        if (ticks == 1) mark(game);
        game.options.keyJump.setDown(ticks < 40);
        if (ticks == 60) {
            say(String.format(Locale.ROOT, "jump held 2 s: %.2f blocks up", height(game) - height));
            CosmosClientSmoke.require(space && height(game) - height > 10, "Jump must take them up: " + (height(game) - height) + " blocks");
            go(next);
        }
    }
    private static void along(Minecraft game, KeyMapping key, int way, String name, int next) {
        if (ticks == 1) mark(game);
        key.setDown(ticks < 40);
        if (ticks == 60) {
            Vec3 went = went(game), up = CelestialBodies.EARTH.toBodyDirection(SpaceCarry.upAt(game.player.position(), time(game)), time(game));
            Vec3 ahead = look.subtract(up.scale(look.dot(up))).normalize().scale(way);
            double off = went.length() < 0.01 ? 180 : Math.toDegrees(Math.acos(Math.clamp(went.normalize().dot(ahead), -1, 1)));
            say(String.format(Locale.ROOT, "%s held 2 s: %.2f blocks over the ground, %.1f degrees off the way it should be", name, went.length(), off));
            CosmosClientSmoke.require(went.length() > 20 && off < 5, name + " must fly them over the ground: " + went.length() + " blocks, " + off + " degrees off");
            go(next);
        }
    }
    private static void tap(Minecraft game, boolean on) {
        if (real()) game.options.keyJump.setDown(ticks == 2 || ticks == 3 || ticks == 6 || ticks == 7);
        else if (ticks == 2) CosmosClientSmoke.server(p -> fly(p, on));
    }
    private static void go(int to) { step = to; ticks = 0; settled = 0; }

    private static double time(Minecraft game) { return SpaceCarry.placeTick(game.level); }
    private static Vec3 place(Minecraft game) { return SpaceFrame.toTrue(game.player.position(), time(game)); }
    private static Vec3 ground(Minecraft game) { return CelestialBodies.EARTH.toBodyDirection(place(game).subtract(CelestialBodies.EARTH.center(time(game))), time(game)); }
    private static double height(Minecraft game) { return CelestialBodies.EARTH.distanceToSurface(place(game), time(game)); }
    private static void mark(Minecraft game) {
        from = ground(game);
        height = height(game);
        look = CelestialBodies.EARTH.toBodyDirection(game.player.getLookAngle(), time(game));
    }
    private static Vec3 went(Minecraft game) { return ground(game).subtract(from); }

    private static boolean marked(Player player) {
        var flight = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        return flight != null && flight.hasModifier(MARK);
    }
    private static Object state(ServerPlayer player) throws ReflectiveOperationException {
        return Class.forName(MOD + "ring.RingService").getMethod("worn", ServerPlayer.class).invoke(null, player);
    }
    private static void wear(ServerPlayer player) {
        if (!real()) return;
        try {
            var ring = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("createlanterns", "power_ring"));
            Object result = Class.forName(MOD + "ring.RingService").getMethod("bestow", ServerPlayer.class, ItemStack.class)
                    .invoke(null, player, new ItemStack(ring));
            if (state(player) == null) serverFailure = "The ring did not go on: " + result;
            keepUp(player);
        } catch (ReflectiveOperationException e) { serverFailure = "The ring: " + e + " " + e.getCause(); }
    }
    private static void keepUp(ServerPlayer player) {
        if (!real()) return;
        try {
            Object state = state(player);
            if (state != null) state.getClass().getMethod("setEnergy", float.class).invoke(state, state.getClass().getMethod("capacity").invoke(state));
        } catch (ReflectiveOperationException e) { serverFailure = "The ring's charge: " + e + " " + e.getCause(); }
    }
    private static void fly(ServerPlayer player, boolean on) {
        if (real()) {
            try {
                Object state = state(player);
                if ((boolean) state.getClass().getMethod("flying").invoke(state) != on)
                    Class.forName(MOD + "ring.RingFlight").getMethod("toggle", ServerPlayer.class).invoke(null, player);
            } catch (ReflectiveOperationException e) { serverFailure = "The ring's flight: " + e + " " + e.getCause(); }
            return;
        }
        var flight = player.getAttribute(NeoForgeMod.CREATIVE_FLIGHT);
        if (on) flight.addOrUpdateTransientModifier(new AttributeModifier(MARK, 1, AttributeModifier.Operation.ADD_VALUE));
        if (on) { player.getAbilities().flying = false; player.onUpdateAbilities(); }
        if (!on) flight.removeModifier(MARK);
    }
    private static String fmt(Vec3 v) { return String.format(Locale.ROOT, "%.2f %.2f %.2f", v.x, v.y, v.z); }
    private static void say(String what) { System.out.println("COSMOS_SMOKE: ringflight: " + what); }

    private RingFlightSmoke() {}
}
