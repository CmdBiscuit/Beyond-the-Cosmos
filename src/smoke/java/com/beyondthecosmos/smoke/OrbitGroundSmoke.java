package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.map.MapWorld;
import com.beyondthecosmos.client.map.OrbitMapScreen;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CraftRides;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.MapCrafts;
import com.beyondthecosmos.space.OldLayout;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.sable.CraftTracking;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.storage.SubLevelRemovalReason;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.lwjgl.glfw.GLFW;

final class OrbitGroundSmoke {
    private static int step = -1, ticks, inSpaceSince, aboardFor, phase;
    private static long deadline;
    private static volatile UUID kestrel, relay, probe;
    private static BlockPos deckA, deckB, deckC;
    private static Vector3d spot;
    private static double kestrelRadius, kestrelSpeed, relayLowest, relayHighest, probeRadius;
    private static final String KESTREL = "Kestrel", RELAY = "Relay", PROBE = "Lunar Probe";
    private static final double TILT = 35;
    private static volatile boolean ran;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        var earth = CelestialBodies.EARTH;
        var moon = CelestialBodies.MOON;
        switch (step) {
            case -1 -> {
                if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next();
                CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded");
            }
            case 0 -> {
                if (ticks == 1) {
                    double size = earth.halfSize();
                    kestrelRadius = Math.max(PlanetShape.round() ? size * 1.2 + 2000 : size * Math.sqrt(3) + 1500, earth.entryHalfSize() + 3000);
                    kestrelSpeed = Math.sqrt(Gravity.mu(earth) / kestrelRadius);
                    relayLowest = kestrelRadius * 1.15;
                    relayHighest = Math.min(kestrelRadius * 1.9, CelestialBodies.moonOrbitRadius() * 0.45);
                    probeRadius = Math.max(moon.entryHalfSize() + 3000, PlanetShape.round() ? 0 : Math.sqrt(2) * (moon.halfSize() + moon.carryReach()) + 1000);
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: orbitground: Earth %.0f across its middle to the ground (entry %.0f); the Kestrel round it at %.0f (%.1f blocks a second), the Relay from %.0f to %.0f tilted %.0f degrees; the Lunar Probe round the Moon (%.0f, entry %.0f) at %.0f; the Moon %.0f from Earth",
                            size, earth.entryHalfSize(), kestrelRadius, kestrelSpeed, relayLowest, relayHighest, TILT, moon.halfSize(), moon.entryHalfSize(), probeRadius, CelestialBodies.moonOrbitRadius()));
                    CosmosClientSmoke.require(relayHighest > relayLowest * 1.2, "The Relay's orbit must be an ellipse well inside where Earth pulls alone: " + relayLowest + " to " + relayHighest);
                    inSpaceSince = 0;
                    aboardFor = 0;
                    CosmosClientSmoke.server(OrbitGroundSmoke::goToBuild);
                }
                if (inSpaceSince == 0 && ticks > 1 && CosmosClientSmoke.ready(CelestialBodies.SPACE)) inSpaceSince = ticks;
                CosmosClientSmoke.require(ticks < 600, "The player never got out to space");
                if (inSpaceSince == 0) return false;
                if (ticks == inSpaceSince + 40) CosmosClientSmoke.server(OrbitGroundSmoke::build);
                if (ticks == inSpaceSince + 50) CosmosClientSmoke.server(OrbitGroundSmoke::found);
                if (ticks == inSpaceSince + 52) CosmosClientSmoke.server(OrbitGroundSmoke::sendOthers);
                if (ticks == inSpaceSince + 54) CosmosClientSmoke.server(OrbitGroundSmoke::moveOut);
                if (ticks == inSpaceSince + 60) CosmosClientSmoke.server(OrbitGroundSmoke::board);
                if (ticks > inSpaceSince + 64 && kestrel != null && SableCrew.aboard(game.player)) aboardFor++;
                else aboardFor = 0;
                if (aboardFor > 20 && ((PlayerFreezeExtension) game.player).sable$getFrozenToSubLevel() == null) next();
                CosmosClientSmoke.require(ticks < inSpaceSince + 400, "The Kestrel never became a craft in orbit with the player on it");
            }
            case 1 -> {
                if (ticks == 1) game.setScreen(new OrbitMapScreen());
                if (ticks == 2) OrbitMapScreen.view(MapWorld.EARTH, relayHighest * 3.2, 0.5, 0.9);
                if (ticks == 40) {
                    CosmosClientSmoke.require(game.screen instanceof OrbitMapScreen, "The map must be open");
                    var own = told(kestrel);
                    CosmosClientSmoke.require(own != null && own.aboard() && own.yours(), "In space the map must know the Kestrel is the player's, with them aboard: " + own);
                    notTheirs(relay, "the Relay");
                    notTheirs(probe, "the Lunar Probe");
                    double[] shown = OrbitMapScreen.orbitShown();
                    double height = kestrelRadius - earth.halfSize();
                    CosmosClientSmoke.require(shown != null && near(shown[1], height) && near(shown[2], height),
                            "Aboard, the map must show the player's orbit round: " + text(shown) + " against " + height);
                    CosmosClientSmoke.require(OrbitMapScreen.leftOrbitShown() == null, "Aboard their craft, none of theirs is left in space");
                    int others = OrbitMapScreen.othersShown();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: orbitground: aboard in space: own orbit %s; %d other crafts' orbits drawn; %d crafts told; panel: %s",
                            text(shown), others, MapCrafts.latest().crafts().size(), OrbitMapScreen.panelShown()));
                    CosmosClientSmoke.require(others >= 1, "In space the map must draw other crafts' orbits too (the Relay's): " + others);
                }
                if (ticks == 45) shoot(game, "orbitground-1-space.png");
                if (ticks == 50) click(game, OrbitMapScreen.craftMarkShown(relay), false, "the Relay's mark");
                if (ticks == 60) {
                    CosmosClientSmoke.require(relay.equals(OrbitMapScreen.followedCraft()), "A click on the Relay's mark must follow it: " + OrbitMapScreen.followedCraft());
                    checkRelay("in space");
                }
                if (ticks == 65) shoot(game, "orbitground-2-space-relay.png");
                if (ticks == 70) { game.setScreen(null); next(); }
            }
            case 2 -> {
                if (arrive(game, "cosmos tp earth", Level.OVERWORLD)) return false;
                if (ticks == 101) game.setScreen(new OrbitMapScreen());
                if (ticks == 102) OrbitMapScreen.view(MapWorld.EARTH, relayHighest * 3.2, 0.5, 0.9);
                if (ticks == 140) {
                    CosmosClientSmoke.require(game.level.dimension().equals(Level.OVERWORLD), "The player must be on Earth");
                    checkLeft("from Earth's ground", earth);
                    CosmosClientSmoke.require(OrbitMapScreen.orbitShown() == null, "On the ground the player has no orbit of their own");
                    var panel = OrbitMapScreen.panelShown();
                    CosmosClientSmoke.require(panel.contains("Your craft: " + KESTREL) && panel.contains("Orbiting Earth"),
                            "From Earth's ground the panel must name the player's craft and its orbit: " + panel);
                    int others = OrbitMapScreen.othersShown();
                    System.out.println("COSMOS_SMOKE: orbitground: from Earth's ground " + others + " other crafts' orbits drawn; panel: " + panel);
                    CosmosClientSmoke.require(others >= 1, "From the ground the map must draw other crafts' orbits too (the Relay's): " + others);
                }
                if (ticks == 145) shoot(game, "orbitground-3-earth-ground.png");
                if (ticks == 150) click(game, OrbitMapScreen.craftLineShown(relay), true, "the Relay's orbit line");
                if (ticks == 160) {
                    CosmosClientSmoke.require(relay.equals(OrbitMapScreen.followedCraft()), "A click on the Relay's orbit line must follow it: " + OrbitMapScreen.followedCraft());
                    checkRelay("from Earth's ground");
                }
                if (ticks == 165) shoot(game, "orbitground-4-earth-relay.png");
                if (ticks == 170) OrbitMapScreen.view(null, relayHighest * 3.2, 0.5, 0.9);
                if (ticks == 172) game.screen.keyPressed(GLFW.GLFW_KEY_TAB, 0, 0);
                if (ticks == 180) {
                    var panel = OrbitMapScreen.panelShown();
                    System.out.println("COSMOS_SMOKE: orbitground: Tab from the player follows " + OrbitMapScreen.followedCraft() + " (the Kestrel is " + kestrel + "); panel: " + panel);
                    CosmosClientSmoke.require(kestrel.equals(OrbitMapScreen.followedCraft()), "Tab from the player must go to their own craft first");
                    CosmosClientSmoke.require(!panel.isEmpty() && panel.get(0).equals("Your craft: " + KESTREL) && panel.contains("Orbiting Earth"),
                            "Following their craft the panel must name it and its orbit: " + panel);
                    double[] followed = OrbitMapScreen.followedOrbitShown(), left = OrbitMapScreen.leftOrbitShown();
                    CosmosClientSmoke.require(followed != null && left != null && followed[1] == left[1], "Followed, their craft's orbit is the one told in the panel");
                }
                if (ticks == 185) OrbitMapScreen.view(MapWorld.MOON, probeRadius * 4, 0.7, 0.8);
                if (ticks == 210) {
                    int others = OrbitMapScreen.othersShown();
                    System.out.println("COSMOS_SMOKE: orbitground: from Earth's ground, round the Moon " + others + " other crafts' orbits drawn");
                    CosmosClientSmoke.require(others >= 1, "From Earth's ground the Lunar Probe's orbit round the Moon must be drawn: " + others);
                }
                if (ticks == 215) shoot(game, "orbitground-5-earth-ground-moon.png");
                if (ticks == 220) { game.setScreen(null); next(); }
            }
            case 3 -> {
                var moonWorld = moon.surfaceDimension();
                if (arrive(game, "cosmos tp moon", moonWorld)) return false;
                if (ticks == 101) game.setScreen(new OrbitMapScreen());
                if (ticks == 102) OrbitMapScreen.view(MapWorld.MOON, probeRadius * 4, 0.7, 0.8);
                if (ticks == 140) {
                    CosmosClientSmoke.require(game.level.dimension().equals(moonWorld), "The player must be on the Moon");
                    checkLeft("from the Moon's ground", earth);
                    CosmosClientSmoke.require(OrbitMapScreen.orbitShown() == null, "On the Moon's ground the player has no orbit of their own");
                    int others = OrbitMapScreen.othersShown();
                    var panel = OrbitMapScreen.panelShown();
                    System.out.println("COSMOS_SMOKE: orbitground: from the Moon's ground " + others + " other crafts' orbits drawn; panel: " + panel);
                    CosmosClientSmoke.require(others >= 1, "From the Moon's ground the Lunar Probe's orbit must be drawn: " + others);
                    CosmosClientSmoke.require(panel.contains("Your craft: " + KESTREL) && panel.contains("Orbiting Earth"),
                            "From the Moon's ground the panel must name the player's craft round Earth: " + panel);
                }
                if (ticks == 145) shoot(game, "orbitground-6-moon-ground.png");
                if (ticks == 150) OrbitMapScreen.view(MapWorld.EARTH, CelestialBodies.moonOrbitRadius() * 1.6, 0.5, 0.75);
                if (ticks == 175) shoot(game, "orbitground-7-moon-ground-wide.png");
                if (ticks == 180) { game.setScreen(null); next(); }
            }
            case 4 -> {
                long now = System.nanoTime();
                if (ticks == 20) {
                    MapCrafts.received(new MapCrafts.Crafts(0, List.of()));
                    game.level.disconnect();
                    game.disconnect(new TitleScreen());
                    phase = 1;
                    deadline = now + 120_000_000_000L;
                    return false;
                }
                if (phase == 1 && ticks > 40 && game.screen instanceof TitleScreen && game.getOverlay() == null) {
                    game.createWorldOpenFlows().openWorld(CosmosClientSmoke.world(), () -> game.setScreen(new TitleScreen()));
                    phase = 2;
                    return false;
                }
                if (phase == 2 && CosmosClientSmoke.ready(moon.surfaceDimension())) { phase = 3; ticks = 200; }
                CosmosClientSmoke.require(phase == 0 || phase == 3 || now < deadline, "The world never opened again");
                if (phase == 3 && ticks == 260) game.setScreen(new OrbitMapScreen());
                if (phase == 3 && ticks == 261) OrbitMapScreen.view(MapWorld.EARTH, relayHighest * 3.2, 0.5, 0.9);
                if (phase == 3 && ticks == 300) {
                    checkLeft("after the world was opened again", earth);
                    shoot(game, "orbitground-8-reopened.png");
                }
                if (phase == 3 && ticks == 305) { game.setScreen(null); phase = 0; next(); }
            }
            case 5 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> CraftRides.rode(player, relay));
                if (ticks == 5) game.setScreen(new OrbitMapScreen());
                if (ticks == 6) OrbitMapScreen.view(MapWorld.EARTH, relayHighest * 3.2, 0.5, 0.9);
                if (ticks == 40) {
                    var theirs = told(relay);
                    CosmosClientSmoke.require(theirs != null && theirs.yours(), "Ridden last, the Relay must be theirs: " + theirs);
                    notTheirs(kestrel, "the Kestrel (ridden before the Relay)");
                    double[] left = OrbitMapScreen.leftOrbitShown();
                    double low = relayLowest - CelestialBodies.EARTH.halfSize();
                    System.out.println("COSMOS_SMOKE: orbitground: the Relay theirs: its orbit drawn " + text(left));
                    CosmosClientSmoke.require(left != null && near(left[1], low), "Theirs, the Relay's orbit must be drawn as theirs: " + text(left) + " against lowest " + low);
                    ran = false;
                    CosmosClientSmoke.server(player -> { remove(player, relay); ran = true; });
                }
                if (ticks == 80) {
                    CosmosClientSmoke.require(ran && told(relay) == null, "The Relay must be gone from space");
                    var theirs = told(kestrel);
                    CosmosClientSmoke.require(theirs != null && theirs.yours(), "With the Relay gone, the Kestrel (the latest ridden still in space) must be theirs again: " + theirs);
                    notTheirs(probe, "the Lunar Probe (never ridden)");
                    checkLeft("with the Relay gone", earth);
                    shoot(game, "orbitground-9-relay-gone.png");
                }
                if (ticks == 85) {
                    game.setScreen(null);
                    CosmosClientSmoke.server(player -> { remove(player, kestrel); remove(player, probe); });
                }
                if (ticks == 100) {
                    step = -1; ticks = 0; phase = 0;
                    System.out.println("COSMOS_SMOKE: orbitground: all held");
                    return true;
                }
            }
            default -> throw new AssertionError("COSMOS_SMOKE: orbitground: no step " + step);
        }
        return false;
    }
    private static void next() { step++; ticks = 0; phase = 0; System.out.println("COSMOS_SMOKE: orbitground step " + step); }
    static boolean onDeck() { return step <= 1; }

    private static boolean arrive(Minecraft game, String command, ResourceKey<Level> world) {
        if (ticks == 1) {
            phase = 0;
            ran = false;
            CosmosClientSmoke.server(player -> {
                player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(2), command);
                ran = true;
            });
            return true;
        }
        if (phase == 0) {
            if (ran && ticks > 10 && CosmosClientSmoke.ready(world)) { phase = 1; ticks = 40; }
            CosmosClientSmoke.require(ticks < 900, "/" + command + ": the player never got to " + world.location());
            return true;
        }
        return ticks <= 100;
    }

    @Nullable private static MapCrafts.Craft told(UUID id) {
        for (var craft : MapCrafts.latest().crafts()) if (craft.id().equals(id)) return craft;
        return null;
    }
    private static void notTheirs(UUID id, String what) {
        var craft = told(id);
        CosmosClientSmoke.require(craft != null && !craft.yours() && !craft.aboard(), "The map must have " + what + " as not the player's: " + craft);
    }
    private static void checkLeft(String when, CelestialBody earth) {
        var theirs = told(kestrel);
        CosmosClientSmoke.require(theirs != null && theirs.yours() && !theirs.aboard(), "The map must know the Kestrel is still the player's (" + when + "): " + theirs);
        notTheirs(probe, "the Lunar Probe");
        double[] left = OrbitMapScreen.leftOrbitShown();
        double height = kestrelRadius - earth.halfSize();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: orbitground: %s their craft's orbit drawn %s (set %.0f over the ground)", when, text(left), height));
        CosmosClientSmoke.require(left != null && left[4] == 1 && near(left[1], height) && near(left[2], height),
                "The map must draw their craft's orbit round Earth (" + when + "): " + text(left) + " against " + height);
    }
    private static void checkRelay(String when) {
        double size = CelestialBodies.EARTH.halfSize();
        double[] followed = OrbitMapScreen.followedOrbitShown();
        var panel = OrbitMapScreen.panelShown();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: orbitground: %s the Relay followed: its orbit %s (set %.0f to %.0f over the ground); panel: %s",
                when, text(followed), relayLowest - size, relayHighest - size, panel));
        CosmosClientSmoke.require(followed != null && followed[4] == 1 && near(followed[1], relayLowest - size) && near(followed[2], relayHighest - size),
                "Followed, the Relay's orbit must be drawn as set (" + when + "): " + text(followed));
        CosmosClientSmoke.require(!panel.isEmpty() && panel.get(0).equals(RELAY) && panel.contains("Orbiting Earth") && panel.stream().anyMatch(line -> line.startsWith("Ap "))
                && panel.stream().anyMatch(line -> line.startsWith("Pe ")), "Followed, the panel must tell the Relay's orbit (" + when + "): " + panel);
    }
    private static boolean near(double drawn, double set) { return Math.abs(drawn - set) < 0.03 * Math.abs(set); }
    private static String text(@Nullable double[] shown) {
        return shown == null ? "none" : String.format(Locale.ROOT, "height %.0f, lowest %.0f, highest %.0f, a lap %.0f s, round %s",
                shown[0], shown[1], shown[2], shown[3], shown.length > 4 ? (shown[4] == 1 ? "Earth" : shown[4] == 2 ? "the Moon" : "another") : "?");
    }
    private static void click(Minecraft game, @Nullable float[] at, boolean release, String what) {
        CosmosClientSmoke.require(at != null, "The map must show " + what);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: orbitground: a click on %s at %.0f, %.0f", what, at[0], at[1]));
        game.screen.mouseClicked(at[0], at[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
        if (release) game.screen.mouseReleased(at[0], at[1], GLFW.GLFW_MOUSE_BUTTON_LEFT);
    }
    private static void shoot(Minecraft game, String file) {
        Screenshot.grab(game.gameDirectory, file, game.getMainRenderTarget(), message -> {});
        System.out.println("COSMOS_SMOKE: orbitground shot " + file);
    }

    private static void goToBuild(ServerPlayer player) {
        ServerLevel space = player.server.getLevel(CelestialBodies.SPACE);
        Vec3 build = SpaceFrame.EARTH.toLocal(CelestialBodies.EARTH.center(space.getGameTime()).add(3000.5, 1000.01, -kestrelRadius - 3000 + 0.5), space.getGameTime());
        player.teleportTo(space, build.x, build.y, build.z, Set.of(), 0, 60);
        player.setDeltaMovement(Vec3.ZERO);
    }
    private static void build(ServerPlayer player) {
        var level = player.serverLevel();
        deckA = BlockPos.containing(player.position()).below();
        deckB = deckA.offset(16, 0, 0);
        deckC = deckA.offset(32, 0, 0);
        var source = player.server.createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput();
        for (BlockPos deck : List.of(deckA, deckB, deckC)) {
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) level.setBlockAndUpdate(deck.offset(dx, 0, dz), Blocks.OAK_PLANKS.defaultBlockState());
            player.server.getCommands().performPrefixedCommand(source, String.format(Locale.ROOT, "sable assemble area %d %d %d %d %d %d",
                    deck.getX() - 2, deck.getY(), deck.getZ() - 2, deck.getX() + 2, deck.getY(), deck.getZ() + 2));
        }
    }
    @Nullable private static ServerSubLevel near(ServerPlayer player, BlockPos deck) {
        var crafts = SubLevelContainer.getContainer(player.serverLevel());
        ServerSubLevel found = null;
        if (crafts != null) for (var any : crafts.getAllSubLevels())
            if (any instanceof ServerSubLevel one && !one.isRemoved() && one.logicalPose().position().distance(deck.getX() + 0.5, deck.getY() + 0.5, deck.getZ() + 0.5) < 4) found = one;
        return found;
    }
    private static void found(ServerPlayer player) {
        var a = near(player, deckA);
        var b = near(player, deckB);
        var c = near(player, deckC);
        CosmosClientSmoke.require(a != null && b != null && c != null, "The three decks must have become crafts in space");
        a.setName(KESTREL);
        b.setName(RELAY);
        c.setName(PROBE);
        kestrel = a.getUniqueId();
        relay = b.getUniqueId();
        probe = c.getUniqueId();
        spot = a.logicalPose().transformPositionInverse(new Vector3d(deckA.getX() + 0.5, deckA.getY() + 1.0, deckA.getZ() + 0.5));
        System.out.println("COSMOS_SMOKE: orbitground: crafts " + KESTREL + " " + kestrel + ", " + RELAY + " " + relay + ", " + PROBE + " " + probe);
    }
    @Nullable private static ServerSubLevel craft(ServerPlayer player, UUID id) {
        var space = player.server.getLevel(CelestialBodies.SPACE);
        var crafts = space == null ? null : SubLevelContainer.getContainer(space);
        return crafts != null && id != null && crafts.getSubLevel(id) instanceof ServerSubLevel found && !found.isRemoved() ? found : null;
    }
    private static void sendOthers(ServerPlayer player) {
        var space = player.serverLevel();
        long time = space.getGameTime();
        var earth = CelestialBodies.EARTH;
        var moon = CelestialBodies.MOON;
        double a = (relayLowest + relayHighest) / 2, fast = Math.sqrt(Gravity.mu(earth) * (2 / relayLowest - 1 / a));
        double tilt = Math.toRadians(TILT);
        place(player, relay, earth.center(time).add(0, 0, relayLowest),
                earth.orbitalVelocity(time).scale(20).add(new Vec3(-Math.cos(tilt), Math.sin(tilt), 0).scale(fast)), time);
        double round = Math.sqrt(Gravity.mu(moon) / probeRadius);
        place(player, probe, moon.center(time).add(probeRadius, 0, 0), moon.orbitalVelocity(time).scale(20).add(0, 0, round), time);
    }
    private static void place(ServerPlayer player, UUID id, Vec3 at, Vec3 velocity, long time) {
        var sub = craft(player, id);
        CosmosClientSmoke.require(sub != null, "The craft must be in space to be sent off");
        var slot = SpaceFrame.forTrue(at, time);
        Vec3 local = slot.toLocal(at, time), v = slot.localVelocity(velocity, time);
        OldLayout.holdChunks(player.serverLevel(), local);
        var handle = RigidBodyHandle.of(sub);
        handle.teleport(new Vector3d(local.x, local.y, local.z), sub.logicalPose().orientation());
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(handle.getLinearVelocity(new Vector3d()).negate().add(v.x, v.y, v.z), handle.getAngularVelocity(new Vector3d()).negate());
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: orbitground: %s sent to %.0f, %.0f, %.0f in slot %s, going %.1f blocks a second there",
                sub.getName(), local.x, local.y, local.z, slot.id(), v.length()));
    }
    private static void moveOut(ServerPlayer player) {
        var level = player.serverLevel();
        var sub = craft(player, kestrel);
        CosmosClientSmoke.require(sub != null, "The Kestrel must be in space");
        long time = level.getGameTime();
        var earth = CelestialBodies.EARTH;
        Vec3 above = earth.center(time).add(0, 0, -kestrelRadius);
        var pose = sub.logicalPose();
        CraftTracking.leaving(player, level, true);
        ((EntityMovementExtension) player).sable$setTrackingSubLevel(null);
        Vec3 up = above.subtract(earth.center(time)).normalize();
        var turn = new Quaterniond().rotationTo(0, 1, 0, up.x, up.y, up.z).mul(pose.orientation());
        var moved = new Pose3d(pose);
        moved.orientation().set(turn);
        Vector3d at = moved.transformPosition(new Vector3d(spot));
        Vec3 there = SpaceFrame.EARTH.toLocal(above, time);
        moved.position().add(there.x - at.x, there.y - at.y, there.z - at.z);
        at = moved.transformPosition(new Vector3d(spot));
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        player.connection.teleport(at.x + up.x * 0.05, at.y + up.y * 0.05, at.z + up.z * 0.05, 0, 60);
        player.setDeltaMovement(Vec3.ZERO);
        var handle = RigidBodyHandle.of(sub);
        handle.teleport(new Vector3d(moved.position()), turn);
        Vec3 v = SpaceFrame.EARTH.localVelocity(earth.orbitalVelocity(time).scale(20).add(kestrelSpeed, 0, 0), time);
        handle.addLinearAndAngularVelocity(handle.getLinearVelocity(new Vector3d()).negate().add(v.x, v.y, v.z), handle.getAngularVelocity(new Vector3d()).negate());
    }
    private static void board(ServerPlayer player) {
        var sub = craft(player, kestrel);
        CosmosClientSmoke.require(sub != null, "The Kestrel must be in orbit");
        CraftTracking.send(player, sub);
        ((PlayerFreezeExtension) player).sable$freezeTo(kestrel, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(kestrel, spot)));
    }
    private static void remove(ServerPlayer player, UUID id) {
        var sub = craft(player, id);
        if (sub == null) return;
        SubLevelContainer.getContainer(sub.getLevel()).removeSubLevel(sub, SubLevelRemovalReason.REMOVED);
    }

    private OrbitGroundSmoke() {}
}
