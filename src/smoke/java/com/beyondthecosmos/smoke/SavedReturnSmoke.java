package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.rocketry.RocketControlClient;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.fuel.Fuel;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.RocketControl;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.TimeWarp;
import com.beyondthecosmos.space.sable.CabinEyes;
import com.beyondthecosmos.space.sable.CraftCrash;
import com.beyondthecosmos.space.sable.CraftCrossing;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.joml.Vector3d;

final class SavedReturnSmoke {
    private static final int AFTER = 300;
    private static final boolean LAND = Boolean.getBoolean("beyondthecosmos.smoke.land");
    private static int stillFor, downAt;
    private static double wasY;
    private static int step, ticks, crossedAt, off, mostOff, warpedAt;
    private static double farthest;
    private static BlockPos panelAt;
    private static volatile UUID craft;
    private static volatile double height = Double.NaN;
    private static volatile boolean watching, dumped;
    private static boolean dropped, armed;
    private static PrintWriter trace;
    private static long began;
    private static final boolean LAUNCH = "savedlaunch".equals(System.getProperty("beyondthecosmos.smoke.only"));
    private static final int TURN = Integer.getInteger("beyondthecosmos.smoke.turn", 84);
    private static Vector3d stood, spot;

    static void open(Minecraft game) {
        game.options.renderDistance().set(12);
        game.options.simulationDistance().set(14);
        String name = System.getProperty("beyondthecosmos.smoke.world", "");
        Path saves = game.getLevelSource().getBaseDir(), master = saves.resolve(name);
        CosmosClientSmoke.require(!name.isBlank() && Files.isDirectory(master), "savedreturn: no world " + name + " in " + saves);
        String folder = "savedreturn-run";
        try {
            Path to = saves.resolve(folder);
            if (Files.exists(to)) try (var all = Files.walk(to)) {
                for (Path each : all.sorted(Comparator.reverseOrder()).toList()) Files.delete(each);
            }
            try (var all = Files.walk(master)) {
                for (Path each : all.toList()) {
                    if (each.getFileName().toString().equals("session.lock")) continue;
                    Path there = to.resolve(master.relativize(each).toString());
                    if (Files.isDirectory(each)) Files.createDirectories(there); else Files.copy(each, there);
                }
            }
            trace = new PrintWriter(Files.newBufferedWriter(game.gameDirectory.toPath().resolve("savedreturn-trace.txt")), true);
        } catch (IOException e) { throw new AssertionError("COSMOS_SMOKE: savedreturn: the world could not be copied", e); }
        began = System.nanoTime();
        Fuel.forced = true;
        CraftCrash.inTests = true;
        NeoForge.EVENT_BUS.addListener(SavedReturnSmoke::serverTicked);
        game.createWorldOpenFlows().openWorld(folder, () -> game.setScreen(new TitleScreen()));
    }

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (game.level == null || game.player == null) {
            CosmosClientSmoke.require(ticks < 2400, "savedreturn: the world never opened");
            return false;
        }
        var at = RocketControlClient.panel();
        if (at != null) panelAt = at;
        switch (step) {
            case 0 -> {
                if (game.screen != null) { ticks = 0; return false; }
                if (ticks > 60 && ticks % 20 == 0 && at == null) CosmosClientSmoke.server(SavedReturnSmoke::takeControls);
                CosmosClientSmoke.require(ticks < 600, "savedreturn: never got to the ship's controls");
                if (at != null) next("at the controls, " + (long) height + " up");
                if (at != null && LAUNCH) { step = 3; watching = true; }
            }
            case 1 -> {
                RocketControlClient.RCS_TOGGLE.setDown(ticks >= 4 && ticks < 6 && !RocketControlClient.rcs());
                RocketControlClient.HOLD_KEYS.get(ControlPanelBlockEntity.HOLD_RETROGRADE).setDown(ticks >= 10 && ticks < 12);
                if (ticks == 200) warp(50);
                if (ticks > 200 && height < 255_000) {
                    warp(1);
                    next("warped down to " + (long) height);
                }
                CosmosClientSmoke.require(ticks < 6000, "savedreturn: never came down: " + height);
            }
            case 2 -> {
                boolean near = height < 140_000;
                if (near && warpedAt == 0) warpedAt = ticks;
                int since = near ? ticks - warpedAt : -1;
                game.options.keyJump.setDown(since >= 2 && since < 4 && !RocketControlClient.ignition() || since >= 20 && since < 22);
                if (since == 24 && !dropped) { dropped = true; say("the engine dropped at " + (long) height); }
                RocketControlClient.CHUTES.setDown(since >= 60 && since < 62);
                if (since == 64 && !armed) { armed = true; say("the parachute armed at " + (long) height); }
                if (height < 80_000) watching = true;
                if (watching) client(game);
                boolean across = game.level.dimension().equals(Level.OVERWORLD);
                if (across && crossedAt == 0) {
                    crossedAt = ticks;
                    say("across; the controls " + (at != null ? "kept" : "lost"));
                }
                CosmosClientSmoke.require(crossedAt > 0 || ticks < 12_000, "savedreturn: never crossed: " + height);
                if (LAND && crossedAt > 0 && !game.player.isDeadOrDying()) {
                    double y = game.player.getY();
                    stillFor = Math.abs(y - wasY) < 0.02 ? stillFor + 1 : 0;
                    wasY = y;
                    if ((ticks - crossedAt) % 200 == 0) say(String.format(Locale.ROOT, "%d s after the edge: at Y %.0f, health %.1f, off their spot %d ticks at the most", (ticks - crossedAt) / 20, y, game.player.getHealth(), mostOff));
                    if (downAt == 0 && ticks > crossedAt + AFTER && stillFor > 40) {
                        downAt = ticks;
                        say(String.format(Locale.ROOT, "down at Y %.1f, the controls %s", y, at != null ? "kept" : "lost"));
                        CosmosClientSmoke.require(at != null, "savedreturn PROBLEM: the controls lost by the landing");
                    }
                    if (downAt == 0) { CosmosClientSmoke.require(ticks < crossedAt + 6000, "savedreturn: never came down"); return false; }
                    RocketControlClient.LEAVE.setDown(ticks >= downAt + 20 && ticks < downAt + 23);
                    if (ticks < downAt + 120) return false;
                    CosmosClientSmoke.require(at == null, "savedreturn PROBLEM: still at the controls");
                    watching = false;
                    say(String.format(Locale.ROOT, "off the controls: at Y %.1f, %.1f blocks off the ship; off their spot %d ticks in a row at the most on the way, health %.1f", y, farthest, mostOff, game.player.getHealth()));
                    CosmosClientSmoke.require(mostOff < 20, "savedreturn PROBLEM: the pilot was out of the ship: " + mostOff + " ticks, " + farthest + " blocks");
                    return true;
                }
                if (crossedAt > 0 && (ticks > crossedAt + AFTER || game.player.isDeadOrDying())) {
                    watching = false;
                    say(String.format(Locale.ROOT, "off their spot %d ticks in a row at the most, %.1f blocks; the controls %s; health %.1f", mostOff, farthest,
                            at != null ? "kept" : "lost", game.player.getHealth()));
                    CosmosClientSmoke.require(mostOff < 20 && at != null && !game.player.isDeadOrDying(),
                            "savedreturn PROBLEM: the pilot was out of the ship: " + mostOff + " ticks, " + farthest + " blocks");
                    return true;
                }
            }
            case 3 -> {
                client(game);
                if (stood == null && spot != null) { stood = spot; say(String.format(Locale.ROOT, "stands at %.2f %.2f %.2f", stood.x, stood.y, stood.z)); }
                RocketControlClient.THROTTLE_FULL.setDown(ticks >= 10 && ticks < 13);
                RocketControlClient.THROTTLE_CUT.setDown(ticks >= 53 && ticks < 56);
                RocketControlClient.HOLD_KEYS.get(ControlPanelBlockEntity.HOLD_RETROGRADE).setDown(ticks >= TURN && ticks < TURN + 3);
                boolean across = game.level.dimension().equals(CelestialBodies.SPACE);
                if (across && crossedAt == 0) {
                    crossedAt = ticks;
                    say("across; the crew's spot " + CraftCrossing.spotRead);
                }
                CosmosClientSmoke.require(crossedAt > 0 || ticks < 1200, "savedreturn: never left the Moon");
                if (crossedAt > 0 && ticks > crossedAt + 100) {
                    watching = false;
                    double away = spot.distance(stood);
                    say(String.format(Locale.ROOT, "now at %.2f %.2f %.2f, %.2f from where they stood; the controls %s", spot.x, spot.y, spot.z, away, at != null ? "kept" : "lost"));
                    CosmosClientSmoke.require(away <= 1.5 && at != null, "savedreturn PROBLEM: the pilot left the cabin: " + away + " blocks");
                    return true;
                }
            }
            default -> { return true; }
        }
        return false;
    }

    private static void next(String why) { step++; ticks = 0; say(why); }
    private static void say(String text) {
        System.out.println("COSMOS_SMOKE: savedreturn: " + text);
        line("---- " + text);
    }
    private static synchronized void line(String text) { trace.println(String.format(Locale.ROOT, "%9.1f ", (System.nanoTime() - began) / 1e6) + text); }

    private static void warp(int pace) {
        CosmosClientSmoke.server(player -> {
            int index = 0;
            for (int k = 0; k <= TimeWarp.MOST_RAILS; k++) if (TimeWarp.rails(k) <= pace) index = k;
            TimeWarp.ask(player, 1, pace <= 1 ? 0 : index);
        });
    }

    private static void takeControls(ServerPlayer player) {
        for (var panel : RocketNetworks.panels(player.level())) {
            if (player.getUUID().equals(panel.pilot()) || !RocketControl.inReach(player, panel)) continue;
            RocketControl.use(player, panel);
            var on = SableCompanion.INSTANCE.getContaining(panel);
            if (on != null) craft = on.getUniqueId();
            return;
        }
    }

    private static String brief(UUID id) { return id == null ? "-" : id.equals(craft) ? "ship" : id.toString().substring(0, 8); }
    private static double lean(Pose3dc pose) { return Math.toDegrees(Math.acos(Math.clamp(pose.orientation().transform(new Vector3d(0, 1, 0)).y, -1, 1))); }

    private static void client(Minecraft game) {
        var player = game.player;
        var crafts = SubLevelContainer.getContainer(game.level);
        String ship = "the ship not in the game";
        double from = Double.NaN;
        if (crafts != null && craft != null && crafts.getSubLevel(craft) instanceof ClientSubLevel sub) {
            var pose = sub.logicalPose();
            Vector3d feet = CabinEyes.feet(player, pose);
            spot = feet;
            var a = sub.lastPose().position();
            var b = pose.position();
            var blocks = sub.getPlot().getBoundingBox();
            from = blocks == null ? Double.NaN : Math.sqrt(blocks.toAABB().distanceToSqr(new Vec3(feet.x, feet.y, feet.z)));
            ship = String.format(Locale.ROOT, "feet in its blocks %.2f %.2f %.2f, %.1f outside, ship drawn on %.2f %.2f %.2f to %.1f %.1f %.1f, leaning %.0f",
                    feet.x, feet.y, feet.z, from, b.x() - a.x(), b.y() - a.y(), b.z() - a.z(), b.x(), b.y(), b.z(), lean(pose));
        }
        var on = SableCompanion.INSTANCE.getTrackingSubLevel(player);
        Vec3 at = player.position(), motion = player.getDeltaMovement();
        line(String.format(Locale.ROOT, "C %s: at %.1f %.1f %.1f going %.2f %.2f %.2f, %s, %s, Sable on %s, frozen %s, deck %s (%s), controls %s, %s",
                game.level.dimension().location().getPath(), at.x, at.y, at.z, motion.x, motion.y, motion.z, player.getPose(), player.onGround() ? "on ground" : "in the air",
                brief(on == null ? null : on.getUniqueId()), brief(((PlayerFreezeExtension) player).sable$getFrozenToSubLevel()), brief(SableCrew.heldCraft()), SableCrew.why,
                RocketControlClient.panel() != null, ship));
        if (crossedAt == 0 || ticks <= crossedAt + 3) return;
        boolean aboard = from <= 1.5;
        off = aboard ? 0 : off + 1;
        if (!aboard && !Double.isNaN(from)) farthest = Math.max(farthest, from);
        mostOff = Math.max(mostOff, off);
    }

    private static void serverTicked(ServerTickEvent.Post event) {
        var players = event.getServer().getPlayerList().getPlayers();
        if (players.isEmpty()) return;
        var player = players.getFirst();
        var level = player.serverLevel();
        ServerSubLevel ship = null;
        ServerSubLevel elsewhere = null;
        String others = "";
        for (var each : event.getServer().getAllLevels()) {
            var crafts = SubLevelContainer.getContainer(each);
            if (crafts == null) continue;
            for (var any : crafts.getAllSubLevels()) {
                if (!(any instanceof ServerSubLevel sub) || sub.isRemoved()) continue;
                if (sub.getUniqueId().equals(craft)) { if (each == level) ship = sub; else elsewhere = sub; continue; }
                if (!watching) continue;
                var p = sub.logicalPose().position();
                others += String.format(Locale.ROOT, "; craft %s in %s %.0f from the player", brief(sub.getUniqueId()), each.dimension().location().getPath(),
                        player.position().distanceTo(new Vec3(p.x(), p.y(), p.z())));
            }
        }
        if (level.dimension().equals(CelestialBodies.SPACE)) {
            double time = level.getGameTime();
            height = CelestialBodies.EARTH.distanceToSurface(SpaceFrame.toTrue(player.position(), time), time);
        }
        if (!watching) return;
        if (!dumped && ship != null) { dumped = true; dump(ship); }
        String how = elsewhere != null ? "the ship in another world" : "NO SHIP";
        if (ship != null) {
            var pose = ship.logicalPose();
            Vector3d feet = CabinEyes.feet(player, pose);
            var p = pose.position();
            how = String.format(Locale.ROOT, "feet in its blocks %.2f %.2f %.2f, ship at %.1f %.1f %.1f going %.1f %.1f %.1f turning %.1f %.1f %.1f, leaning %.0f", feet.x, feet.y, feet.z,
                    p.x(), p.y(), p.z(), ship.latestLinearVelocity.x, ship.latestLinearVelocity.y, ship.latestLinearVelocity.z,
                    ship.latestAngularVelocity.x, ship.latestAngularVelocity.y, ship.latestAngularVelocity.z, lean(pose));
        }
        var on = SableCompanion.INSTANCE.getTrackingSubLevel(player);
        Vec3 at = player.position();
        line(String.format(Locale.ROOT, "S %d %s: height %.0f, at %.1f %.1f %.1f, %s, Sable on %s, frozen %s, deck told %s, fall %.1f, health %.1f, %s%s", event.getServer().getTickCount(),
                level.dimension().location().getPath(), height, at.x, at.y, at.z, player.getPose(), brief(on == null ? null : on.getUniqueId()),
                brief(((PlayerFreezeExtension) player).sable$getFrozenToSubLevel()), DeckSpot.lastTold(player), player.fallDistance, player.getHealth(), how, others));
    }

    private static void dump(ServerSubLevel ship) {
        var box = ship.getPlot().getBoundingBox();
        var level = ship.getLevel();
        for (int y = box.minY(); y <= box.maxY(); y++) for (int z = box.minZ(); z <= box.maxZ(); z++) {
            StringBuilder row = new StringBuilder("SHIP y " + y + " z " + z + ":");
            for (int x = box.minX(); x <= box.maxX(); x++) {
                var state = level.getBlockState(new BlockPos(x, y, z));
                row.append(' ').append(state.isAir() ? "." : BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath());
            }
            line(row + "   (x from " + box.minX() + ")");
        }
    }

    private SavedReturnSmoke() {}
}
