package com.beyondthecosmos.smoke;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.map.OrbitMapScreen;
import com.beyondthecosmos.client.rocketry.ReentryEffects;
import com.beyondthecosmos.client.rocketry.RocketControlClient;
import com.beyondthecosmos.client.rocketry.RocketHud;
import com.beyondthecosmos.client.rocketry.ThrusterPlumeRenderer;
import com.beyondthecosmos.client.rocketry.sable.SableCraftView;
import com.beyondthecosmos.fuel.EngineFeed;
import com.beyondthecosmos.fuel.Fuel;
import com.beyondthecosmos.rocketry.ControlPanelBlock;
import com.beyondthecosmos.rocketry.ControlPanelBlockEntity;
import com.beyondthecosmos.rocketry.RocketControl;
import com.beyondthecosmos.rocketry.RocketNetworks;
import com.beyondthecosmos.rocketry.ThrusterBlockEntity;
import com.beyondthecosmos.rocketry.sable.SableCoupling;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.BlockHeat;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.sable.CabinEyes;
import com.beyondthecosmos.space.sable.CraftAero;
import com.beyondthecosmos.space.sable.CraftCrash;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.io.IOException;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;
import org.joml.Vector3f;

final class SaturnVFlightSmoke {
    static final String MASTER = "saturn-v-fly-master";
    static final boolean ORBIT = "saturnvorbit".equals(System.getProperty("beyondthecosmos.smoke.only"));
    private static final String NAME = ORBIT ? "saturnvorbit" : "saturnvfly";
    private static final double LOWEST = Double.parseDouble(System.getProperty("beyondthecosmos.smoke.lowest", "108000")), FREE = 1.0E-5,
            AIM = Double.parseDouble(System.getProperty("beyondthecosmos.smoke.aim", "115000")), LIFT = 0.05, MOST_LIFT = 45, CLIMB_ANGLE = 25, MOST_CLIMB = 75, CLIMB_GAIN = 4, TOP_BURN = 15;
    private static final boolean LEVEL = Boolean.getBoolean("beyondthecosmos.smoke.level");
    private static final boolean BURN_THROUGH = Boolean.getBoolean("beyondthecosmos.smoke.burnThrough");
    private static final String POWER = System.getProperty("beyondthecosmos.smoke.power", "3.0"),
            FUEL_USE = System.getProperty("beyondthecosmos.smoke.fuelUse", "0.35");
    private static final double TILT = Double.parseDouble(System.getProperty("beyondthecosmos.smoke.tilt", "70"));
    private static final int FLIGHT = Integer.getInteger("beyondthecosmos.smoke.flight", ORBIT ? 18_000 : 3600);
    private static final Vec3 WHITE_ROOM = new Vec3(-71643.5, 183, -28036.5);
    private static final String[] DROPS = {"the S-IC", "the S-II", "the S-IVB (the service module's decouplers)", "the escape tower"};

    private static int step, ticks, boardedAt, spaceHeld, drops, sinceDrop, outFor, offRun, longestOff, offTicks, stillRun, longestStill,
            stillRuns, endedFor, flownTicks;
    private static final long[] DROPPED_AT = new long[4], DROP_GAP = new long[4];
    private static boolean standing, lit;
    private static Vec3 lastPanel;
    private static int part, partAt, orbitedAt = -1;
    private static boolean everInSpace;
    private static final String[] ORBIT_PARTS = {"Earth's world", "space's air", "the burn along the horizon", "in orbit"};
    private static final int IN_ORBIT = 3;
    private static final Map<KeyMapping, Integer> TAPPED = new HashMap<>();
    private static final List<String> FAILURES = new ArrayList<>();
    private static final List<String> EVENTS = Collections.synchronizedList(new ArrayList<>());

    private static volatile UUID network, rocket, boardedCraft;
    private static volatile BlockPos panelAt;
    private static volatile boolean busy, boarded, measuring;
    private static volatile String serverFailure, rocketWorld = "", craftWorld = "";
    private static volatile int burning, waiting, dry, craftsNow, swaps;
    private static volatile double rocketY = Double.NaN, speed, upward, tilt, heading, playerGap, farthest;
    private static volatile double tiltRate;
    private static volatile int tiltTick = -1;
    private static volatile long ignitionNanos;
    private static volatile double mass = Double.NaN, full = Double.NaN, height = Double.NaN, highest = Double.NaN, lowest = Double.NaN,
            toHighest = Double.NaN, density = Double.NaN, orbitSpeed = Double.NaN, climb = Double.NaN,
            earthTurning = Double.NaN, earthSpeed, earthUp;
    private static volatile int fuelLeft = -1;
    private static volatile double hottestNow, hottest, hottestWhere, hottestLimit;
    private static volatile String hottestBlock = "none";
    private static volatile int burnedAtStart;
    private static volatile double elevation = Double.NaN, elevationWant, offAim = Double.NaN, pitchAngle, rollAngle, pitchRate, rollRate;
    private static volatile long longestGap, gapsOver100, gapsOver250, gapsOver1000, longestTick, gcPauses, recentGap, recentFrame;
    private static volatile int made, gone, crashesAtStart, brokenAtStart;
    private static long longestFrame, framesOver250, lastFrame;
    private static int darkest = 15, litLooks, orbitLooks, shotStep, shotAt;
    private static double darkestAt = Double.NaN, hudHighest = Double.NaN, mapHighest = Double.NaN, crossingHighest = Double.NaN;
    private static String hudOrbit = "none";
    private static volatile int spaceLooks, climbLooks;
    private static volatile double climbFlux, climbHottest, climbPeak = Double.NaN, climbLast = Double.NaN;
    private static int climbSeen;
    private static double climbGlowHeat, climbGlow, climbMist;

    static boolean walking() { return standing; }

    static void open(Minecraft game) {
        game.options.renderDistance().set(12);
        game.options.simulationDistance().set(14);
        Path saves = game.getLevelSource().getBaseDir(), master = saves.resolve(MASTER);
        CosmosClientSmoke.require(Files.isDirectory(master), NAME + ": no " + MASTER + " in " + saves);
        String folder = "saturn-v-fly-" + System.currentTimeMillis();
        try {
            long[] sum = copy(master, saves.resolve(folder));
            say("the world copied to %s: %d files, %.1f MB", folder, sum[0], sum[1] / 1.0E6);
            if (ORBIT) {
                Path settings = saves.resolve(folder).resolve("serverconfig").resolve("beyondthecosmos-server.toml");
                Files.writeString(settings, setting(setting(Files.readString(settings), "thrusterPower", POWER), "fuelUse", FUEL_USE));
                say("its settings for orbit: thruster power %s, fuel use %s", POWER, FUEL_USE);
            }
        } catch (IOException failed) {
            CosmosClientSmoke.require(false, NAME + ": the world could not be copied or set: " + failed);
        }
        game.createWorldOpenFlows().openWorld(folder, () -> game.setScreen(new TitleScreen()));
    }

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (serverFailure != null) CosmosClientSmoke.require(false, serverFailure);
        switch (step) {
            case 0 -> {
                if (game.screen != null || game.level == null || game.player == null) { ticks = 0; break; }
                if (ticks == 40) {
                    Fuel.forced = true;
                    CraftCrash.inTests = true;
                    standing = true;
                    onServer(SaturnVFlightSmoke::toWhiteRoom);
                }
                if (ticks >= 80 && network == null && ticks % 20 == 0) onServer(SaturnVFlightSmoke::findRocket);
                if (network != null && !boarded && ticks % 20 == 0) onServer(SaturnVFlightSmoke::board);
                if (boardedAt == 0 && boarded) boardedAt = ticks;
                if (boardedAt > 0 && ticks == boardedAt + 20) onServer(SaturnVFlightSmoke::takeControls);
                if (boardedAt > 0 && ticks > boardedAt + 20 && RocketControlClient.panel() != null) next("at the controls");
                CosmosClientSmoke.require(ticks < 2000, NAME + ": never got to the rocket's controls ("
                        + (network == null ? "no rocket found" : boarded ? "boarded" : "not boarded") + ")");
            }
            case 1 -> {
                RocketControlClient.RCS_TOGGLE.setDown(ticks >= 4 && ticks < 6 && !RocketControlClient.rcs());
                RocketControlClient.THROTTLE_FULL.setDown(ticks >= 10 && ticks < 12);
                game.options.keyJump.setDown(ticks >= 20 && ticks < 22);
                if (ticks >= 24 && ticks % 4 == 0) onServer(SaturnVFlightSmoke::poll);
                if (ticks > 30 && burning >= 20) {
                    say("lit: the throttle %.2f, %d engines burning, %d waiting; RCS %s, SAS %s; the rocket at y %.1f", RocketControlClient.throttle(), burning, waiting,
                            RocketControlClient.rcs() ? "on" : "off", RocketControlClient.sas() ? "on" : "off", rocketY);
                    begin();
                    next("liftoff");
                }
                CosmosClientSmoke.require(ticks < 400, NAME + ": Space never lit the S-IC: " + burning + " burning");
            }
            case 2 -> {
                if (ticks % 4 == 0) onServer(SaturnVFlightSmoke::poll);
                if (ORBIT) toOrbit(); else steer();
                stage(game);
                watch(game);
                if (ORBIT) pictures(game);
                if (ticks % 40 == 0) line();
                boolean over = ticks >= FLIGHT;
                if (offRun >= 100 && playerGap > 30) {
                    EVENTS.add(at() + String.format(Locale.ROOT, "the player has been off the rocket 5 seconds, %.0f blocks from its panel: the flight ends", playerGap));
                    over = true;
                }
                if (!ORBIT && rocketWorld.equals("space") && ++endedFor >= 100) over = true;
                if (ORBIT && orbitEnded()) over = true;
                if (drops == DROPS.length && sinceDrop >= 100) over = true;
                if (over) {
                    flownTicks = ticks;
                    turnKeysUp();
                    for (var key : TAPPED.keySet()) key.setDown(false);
                    TAPPED.clear();
                    game.options.keyJump.setDown(false);
                    measuring = false;
                    OnFrame.on = false;
                    next("the flight over");
                }
            }
            case 3 -> {
                if (ticks == 5) {
                    judge();
                    RocketControlClient.THROTTLE_CUT.setDown(true);
                }
                if (ticks == 7) RocketControlClient.THROTTLE_CUT.setDown(false);
                if (ticks > 10) {
                    Fuel.forced = null;
                    CraftCrash.inTests = false;
                    standing = false;
                    if (Sampler.thread != null) { Sampler.thread.interrupt(); Sampler.thread = null; }
                    CosmosClientSmoke.require(FAILURES.isEmpty(), "The Saturn V " + (ORBIT ? "flown to orbit: " : "flown by hand: ") + String.join("; ", FAILURES));
                    return true;
                }
            }
            default -> { return true; }
        }
        return false;
    }

    private static void steer() {
        double y = rocketY, want;
        if (Double.isNaN(y) || y < 300) want = 0;
        else if (y < 1650) want = TILT * 50 / 70 * (y - 300) / 1350;
        else if (y < 1930) want = TILT * (50 + 20 * (y - 1650) / 280) / 70;
        else want = TILT;
        boolean pressing = spaceHeld == 0 && !Double.isNaN(y);
        double rate = tiltRate, ahead = tilt + rate * 1.5;
        boolean over = pressing && (ahead < want - 2 && rate < 8 || rate < -15);
        boolean back = pressing && !over && (ahead > want + 4 && rate > -8 || rate > 15);
        RocketControlClient.PITCH_DOWN.setDown(over);
        RocketControlClient.PITCH_UP.setDown(back);
    }

    private static void toOrbit() {
        for (var it = TAPPED.entrySet().iterator(); it.hasNext(); ) {
            var held = it.next();
            held.getKey().setDown(held.getValue() > 0);
            if (held.getValue() <= 0) it.remove();
            else held.setValue(held.getValue() - 1);
        }
        boolean space = rocketWorld.equals("space");
        if (space) everInSpace = true;
        switch (part) {
            case 0 -> {
                if (ticks == 2) tap(RocketControlClient.HOLD_KEYS.get(ControlPanelBlockEntity.HOLD_STEADY));
                if (space && !Double.isNaN(height)) {
                    crossingHighest = highest;
                    part(1, String.format(Locale.ROOT, "crossed into space %.0f up: %.0f b/s in Earth's world (%+.0f up), %.0f in space (%+.0f up; Earth's turning %.0f); the orbit %.0f by %.0f: %s; in Earth's world its highest point was last %.0f on the instruments (%s), %.0f on the map",
                            height, earthSpeed, earthUp, orbitSpeed, climb, earthTurning, highest, lowest, "the throttle kept full", hudHighest, hudOrbit, mapHighest));
                }
            }
            case 1 -> {
                steer(pitchAngle, pitchRate, RocketControlClient.PITCH_UP, RocketControlClient.PITCH_DOWN);
                steer(rollAngle, rollRate, RocketControlClient.ROLL_RIGHT, RocketControlClient.ROLL_LEFT);
                boolean high = highest >= AIM;
                if (!BURN_THROUGH && high && RocketControlClient.throttle() > 0.05f && !TAPPED.containsKey(RocketControlClient.THROTTLE_CUT)) tap(RocketControlClient.THROTTLE_CUT);
                if (density <= FREE && (BURN_THROUGH || high && toHighest < TOP_BURN) || climb < 0)
                    part(2, String.format(Locale.ROOT, "out of the air (%.1e) %.0f up, %+.0f b/s up: the nose over onto the horizon to the east; the orbit %.0f by %.0f",
                            density, height, climb, highest, lowest));
            }
            case 2 -> {
                steer(pitchAngle, pitchRate, RocketControlClient.PITCH_UP, RocketControlClient.PITCH_DOWN);
                steer(rollAngle, rollRate, RocketControlClient.ROLL_RIGHT, RocketControlClient.ROLL_LEFT);
                if (RocketControlClient.throttle() < 0.05f && (offAim < 20 || ticks - partAt > 1200) && !TAPPED.containsKey(RocketControlClient.THROTTLE_FULL)) {
                    tap(RocketControlClient.THROTTLE_FULL);
                    String what = String.format(Locale.ROOT, "Z, the nose %.0f degrees off its aim, %.1f over the horizon (%.1f wanted), %.0f s after leaving the air: %.0f up, %+.0f b/s up",
                            offAim, elevation, elevationWant, (ticks - partAt) / 20.0, height, climb);
                    EVENTS.add(at() + what);
                    say("%s%s", at(), what);
                }
                if (lowest >= LOWEST) {
                    turnKeysUp();
                    tap(RocketControlClient.THROTTLE_CUT);
                    orbitedAt = ticks;
                    part(IN_ORBIT, String.format(Locale.ROOT, "IN ORBIT: %.0f by %.0f over the ground, %.0f b/s: X; %.1f%% of the stage's propellant left",
                            highest, lowest, orbitSpeed, fuelLeft / 10.0));
                }
            }
            default -> { }
        }
    }

    private static void steer(double angle, double rate, KeyMapping plus, KeyMapping minus) {
        double want = Math.abs(angle) < Math.toRadians(0.5) ? 0 : Math.signum(angle) * Math.min(0.08, 0.25 * Math.abs(angle));
        double off = want - rate;
        plus.setDown(off > 0.004);
        minus.setDown(off < -0.004);
    }

    private static void turnKeysUp() {
        RocketControlClient.PITCH_UP.setDown(false);
        RocketControlClient.PITCH_DOWN.setDown(false);
        RocketControlClient.ROLL_RIGHT.setDown(false);
        RocketControlClient.ROLL_LEFT.setDown(false);
    }

    private static void tap(KeyMapping key) { TAPPED.put(key, 2); }

    private static void part(int to, String what) {
        EVENTS.add(at() + ORBIT_PARTS[to] + ": " + what);
        say("%s%s", at(), what);
        part = to;
        partAt = ticks;
    }

    private static boolean orbitEnded() {
        if (part == IN_ORBIT) return ticks - orbitedAt >= 100;
        if (BURN_THROUGH && part >= 2) {
            EVENTS.add(at() + "out of the air with the throttle full all the way: the flight over (burnThrough)");
            return true;
        }
        if (everInSpace && rocketWorld.equals("overworld")) {
            EVENTS.add(at() + "fallen back into Earth's world short of orbit");
            return true;
        }
        if (drops >= 2 && lit && outFor >= 40) {
            EVENTS.add(at() + "the S-IVB out of propellant short of orbit: " + orbitFigures());
            return true;
        }
        return false;
    }

    private static String orbitFigures() {
        String left = fuelLeft < 0 ? "none" : String.format(Locale.ROOT, "%.1f%%", fuelLeft / 10.0);
        String heat = String.format(Locale.ROOT, "the hottest block %.0f K (the most %.0f K at %.0f: %s, gives way at %.0f K); %d burned away", hottestNow, hottest, hottestWhere,
                hottestBlock, hottestLimit, CraftAero.burned - burnedAtStart);
        if (Double.isNaN(height)) return String.format(Locale.ROOT, "mass %.0f, %.2f b/s2 at full push, %s of the stage's propellant left; %s", mass, full, left, heat);
        return String.format(Locale.ROOT, "%.0f up, %.0f b/s (%+.0f up), the orbit %.0f by %.0f, %.0f s to its top; the nose %.1f degrees over the horizon (%.1f wanted), %.1f off its aim, turning %+.3f %+.3f rad/s; air %.1e; mass %.0f, %.2f b/s2 at full push, %s of the stage's propellant left; %s",
                height, orbitSpeed, climb, highest, lowest, toHighest, elevation, elevationWant, offAim, pitchRate, rollRate, density, mass, full, left, heat);
    }

    private static void stage(Minecraft game) {
        if (spaceHeld > 0) {
            game.options.keyJump.setDown(true);
            if (--spaceHeld == 0) game.options.keyJump.setDown(false);
            return;
        }
        sinceDrop++;
        if (burning > 0) { lit = true; outFor = 0; }
        else if (lit && (!ORBIT || RocketControlClient.throttle() > 0.05f)) outFor++;
        boolean drop = drops < (ORBIT ? 2 : 3) && lit && outFor >= 20 && sinceDrop > 60 || !ORBIT && drops == 3 && sinceDrop == 200;
        if (!drop) return;
        EVENTS.add(at() + String.format(Locale.ROOT, "Space: %s dropped (%d burning, %d dry; the rocket at y %.0f, %.0f b/s, %.0f degrees over)", DROPS[drops], burning, dry,
                rocketY, speed, tilt));
        DROPPED_AT[drops] = System.nanoTime();
        drops++;
        spaceHeld = 2;
        lit = false;
        outFor = 0;
        sinceDrop = 0;
    }

    private static void watch(Minecraft game) {
        var on = SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(game.player);
        boolean aboard = on != null && rocket != null && on.getUniqueId().equals(rocket);
        if (!aboard) {
            offTicks++;
            if (offRun++ == 0) {
                String which = "nothing";
                if (on != null) {
                    Vec3 feet = CabinEyes.feet(game.player, on.logicalPose(), game.player.position());
                    BlockPos in = BlockPos.containing(feet), under = BlockPos.containing(feet.x, feet.y - 0.05, feet.z);
                    which = String.format(Locale.ROOT, "another craft, %s: their feet at %.2f %.2f %.2f in its blocks, in %s, on %s", on.getUniqueId().toString().substring(0, 8),
                            feet.x, feet.y, feet.z, game.level.getBlockState(in).getBlock().getName().getString(), game.level.getBlockState(under).getBlock().getName().getString());
                }
                EVENTS.add(at() + String.format(Locale.ROOT, "the player's game has them off the rocket (on %s), %.1f blocks from its panel on the server", which, playerGap));
            }
            longestOff = Math.max(longestOff, offRun);
        } else {
            if (offRun > 0) EVENTS.add(at() + "back aboard after " + offRun + " ticks");
            offRun = 0;
        }
        UUID drawnId = rocket;
        if (drawnId != null && game.level.dimension().equals(Level.OVERWORLD)) {
            if (SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer crafts
                    && crafts.getSubLevel(drawnId) instanceof ClientSubLevel drawn) {
                double middle = drawn.boundingBox().center(new Vector3d()).y;
                if (middle >= game.level.getMaxBuildHeight() + 1) {
                    litLooks++;
                    int light = drawn.getLatestSkyLightScale();
                    if (light < darkest) {
                        darkest = light;
                        darkestAt = middle;
                    }
                }
            }
            if (rocketY > 1000) {
                double[] readings = RocketHud.readings();
                double[] shown = OrbitMapScreen.orbitShown();
                hudHighest = readings[5];
                hudOrbit = RocketHud.orbitShown();
                mapHighest = shown == null ? Double.NaN : shown[2];
                orbitLooks++;
            }
        }
        UUID climbing = rocket;
        if (climbing != null && rocketWorld.equals("space") && game.level.dimension().equals(CelestialBodies.SPACE) && density > 0 && climb > 0) {
            climbSeen++;
            climbGlowHeat = Math.max(climbGlowHeat, ReentryEffects.heat(climbing));
            climbGlow = Math.max(climbGlow, ReentryEffects.plasma(climbing));
            climbMist = Math.max(climbMist, ReentryEffects.vapor(climbing));
        }
        BlockPos panel = panelAt;
        Vec3 here = panel == null ? null : SableCraftView.position(game.level, panel);
        if (here != null && game.player.position().distanceTo(here) > 2_000) here = null;
        if (here != null && lastPanel != null && speed > 20) {
            boolean still = here.distanceTo(lastPanel) < speed / 20 * 0.1;
            if (still) {
                if (++stillRun == 3) stillRuns++;
                if (stillRun == 10) EVENTS.add(at() + "the rocket has stood still 10 ticks in the player's game");
                longestStill = Math.max(longestStill, stillRun);
            } else {
                if (stillRun >= 10) EVENTS.add(at() + "the rocket moves again in the player's game after " + stillRun + " ticks");
                stillRun = 0;
            }
        }
        lastPanel = here;
    }

    private static void pictures(Minecraft game) {
        if (!rocketWorld.equals("overworld") || Double.isNaN(rocketY) || !game.level.dimension().equals(Level.OVERWORLD)) {
            inside(game);
            return;
        }
        switch (shotStep) {
            case 0 -> {
                if (rocketY >= 3000 && outside(game)) {
                    shotStep++;
                    shotAt = ticks;
                }
            }
            case 1 -> {
                if (!outside(game)) {
                    inside(game);
                    shotStep = 0;
                } else if (ticks - shotAt >= 10) {
                    shoot(game, NAME + "-1-lit.png");
                    inside(game);
                    shotStep++;
                    shotAt = ticks;
                }
            }
            case 2 -> {
                if (ticks - shotAt >= 10) {
                    shoot(game, NAME + "-2-instruments.png");
                    shotStep++;
                }
            }
            case 3 -> {
                if (rocketY >= 3600) {
                    game.setScreen(new OrbitMapScreen());
                    shotStep++;
                    shotAt = ticks;
                }
            }
            case 4 -> {
                if (ticks - shotAt == 1) OrbitMapScreen.view(null, 6.0E5, 0.5, 0.9);
                if (ticks - shotAt >= 20) {
                    double[] shown = OrbitMapScreen.orbitShown();
                    say("%sthe map open in Earth's world: the orbit %s", at(), shown == null ? "NOT shown"
                            : String.format(Locale.ROOT, "%.0f up, %.0f by %.0f", shown[0], shown[2], shown[1]));
                    shoot(game, NAME + "-3-map.png");
                    shotStep++;
                    shotAt = ticks;
                }
            }
            case 5 -> {
                if (ticks - shotAt >= 5) {
                    game.setScreen(null);
                    shotStep++;
                }
            }
            default -> { }
        }
    }
    private static void shoot(Minecraft game, String file) {
        Screenshot.grab(game.gameDirectory, file, game.getMainRenderTarget(), message -> {});
        say("%sshot %s", at(), file);
    }
    private static ArmorStand outside;
    private static Vec3 outsideBefore;
    private static boolean outside(Minecraft game) {
        UUID id = rocket;
        if (id == null || !(SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer crafts)
                || !(crafts.getSubLevel(id) instanceof ClientSubLevel drawn)) return false;
        var box = drawn.boundingBox();
        var c = box.center(new Vector3d());
        double size = Math.max(box.maxY() - box.minY(), Math.max(box.maxX() - box.minX(), box.maxZ() - box.minZ()));
        Vec3 middle = new Vec3(c.x, c.y, c.z);
        Vec3 from = middle.add(new Vec3(-1, 0, 0.35).normalize().scale(1.25 * size + 40)).add(0, 0.3 * size, 0);
        if (outside == null || outside.level() != game.level) {
            outside = new ArmorStand(EntityType.ARMOR_STAND, game.level);
            outside.setInvisible(true);
            outside.setNoGravity(true);
            outsideBefore = null;
        }
        Vec3 before = outsideBefore == null ? from : outsideBefore;
        Vec3 d = middle.subtract(from).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(d.y, -1, 1)));
        double eye = outside.getEyeHeight();
        outside.moveTo(from.x, from.y - eye, from.z, yaw, pitch);
        outside.xo = outside.xOld = before.x;
        outside.yo = outside.yOld = before.y - eye;
        outside.zo = outside.zOld = before.z;
        outside.yRotO = yaw;
        outside.xRotO = pitch;
        outside.setYHeadRot(yaw);
        outsideBefore = from;
        game.options.hideGui = true;
        game.setCameraEntity(outside);
        return true;
    }
    private static void inside(Minecraft game) {
        if (outside == null) return;
        if (game.getCameraEntity() == outside) game.setCameraEntity(game.player);
        game.options.hideGui = false;
        outside = null;
        outsideBefore = null;
    }

    private static void line() {
        say("t %5.1f s: %s y %.0f, %.0f b/s (%+.0f up), %.0f degrees over heading %.0f; %d burning, %d waiting, %d dry; %d crafts; the server's longest gap %d ms, the longest frame %d ms; the player %s (%.1f from the panel)%s",
                ticks / 20.0, rocketWorld, rocketY, speed, upward, tilt, heading, burning, waiting, dry, craftsNow, recentGap / 1_000_000, recentFrame / 1_000_000,
                offRun > 0 ? "OFF the rocket" : "aboard", playerGap, ORBIT ? String.format(Locale.ROOT, "; [%s, throttle %.2f] %s", ORBIT_PARTS[part], RocketControlClient.throttle(), orbitFigures()) : "");
        recentGap = 0;
        recentFrame = 0;
    }

    private static void judge() {
        String top;
        synchronized (Sampler.ALL) {
            List<Map.Entry<String, Integer>> sorted = new ArrayList<>(Sampler.ALL.entrySet());
            sorted.sort((a, b) -> b.getValue() - a.getValue());
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < Math.min(10, sorted.size()); i++) text.append("\n    ").append(sorted.get(i).getValue()).append(" x ").append(sorted.get(i).getKey());
            top = text.length() == 0 ? " none" : text.toString();
        }
        String figures = String.format(Locale.ROOT, "%.1f s flown, %d of 4 drops; the server's longest gap %d ms, over 100 ms %d, over 250 ms %d, over a second %d, longest tick %d ms, GC pauses in gaps %d ms; crafts made %d, gone %d; crashes %d (%d blocks broken); the player off the rocket %d ticks (longest run %d); the rocket still in the player's game %d runs of 3+ ticks, longest %d; frames over 250 ms %d, longest %d ms",
                flownTicks / 20.0, drops, longestGap / 1_000_000, gapsOver100, gapsOver250, gapsOver1000, longestTick / 1_000_000, gcPauses, made, gone,
                CraftCrash.crashes - crashesAtStart, CraftCrash.broken - brokenAtStart, offTicks, longestOff, stillRuns, longestStill, framesOver250, longestFrame / 1_000_000);
        say("the flight: %s", figures);
        List<String> hitches = new ArrayList<>();
        for (int i = 0; i < drops; i++) hitches.add(DROPS[i] + " " + DROP_GAP[i] / 1_000_000 + " ms");
        say("the server's longest gap in the 3 seconds after each drop: %s", hitches.isEmpty() ? "no drops" : String.join(", ", hitches));
        say("the rocket's craft: boarded %s, at the end %s, made anew under its pilot %d times", boardedCraft == null ? "none" : boardedCraft.toString().substring(0, 8),
                rocket == null ? "none" : rocket.toString().substring(0, 8), swaps);
        List<String> events;
        synchronized (EVENTS) { events = new ArrayList<>(EVENTS); }
        for (String event : events) say("  %s", event);
        say("what the server's thread was doing while over 100 ms late (10 ms samples, most first):%s", top);
        if (gapsOver1000 > 0) FAILURES.add("the server stalled over a second " + gapsOver1000 + " times (longest " + longestGap / 1_000_000 + " ms)");
        if (swaps > 0) FAILURES.add("the rocket's craft was made anew under its pilot " + swaps + (swaps == 1 ? " time" : " times") + " (Sable's split; SplitsCountEveryBlockMixin)");
        if (farthest > 30) FAILURES.add(String.format(Locale.ROOT, "the player fell off the rocket (up to %.0f blocks from its panel; %d ticks off it in a row in their game)", farthest, longestOff));
        if (longestStill >= 10) FAILURES.add("the rocket stood still in the player's game " + longestStill + " ticks in a row");
        int dropsWanted = BURN_THROUGH && ORBIT ? 1 : 2;
        if (drops < dropsWanted) FAILURES.add("only " + drops + " stages dropped");
        say("the rocket over Earth's world's top in the player's game: looked at %d ticks, its sky light at the darkest %d of 15%s; engines taken away asked for a plume %d times (none drawn)",
                litLooks, darkest, Double.isNaN(darkestAt) ? "" : String.format(Locale.ROOT, " (its middle at y %.0f)", darkestAt), ThrusterPlumeRenderer.ghosts);
        if (darkest < 15) FAILURES.add(String.format(Locale.ROOT, "the rocket was drawn dark over Earth's world's top: its sky light %d of 15 with its middle at y %.0f (CraftsLitAboveTheWorldMixin)", darkest, darkestAt));
        say("climbing in space through the air over Earth's world: %d looks on the server (of %d in space), %d in the player's game; the most heat taken %.2f K/s, the hottest block %.0f K (0: none heated); in the player's game the glow's heat at most %.2f K/s, its glow %.3f, mist %.3f; the orbit's highest point at most %.0f, %.0f at the last look",
                climbLooks, spaceLooks, climbSeen, climbFlux, climbHottest, climbGlowHeat, climbGlow, climbMist, climbPeak, climbLast);
        if (spaceLooks > 0 && (climbLooks == 0 || climbSeen == 0))
            FAILURES.add("the rocket was never seen climbing through the air over Earth's world in space (" + climbLooks + " looks on the server, " + climbSeen + " in the player's game)");
        if (climbFlux > 0.01 || climbHottest > Atmosphere.AMBIENT + 1)
            FAILURES.add(String.format(Locale.ROOT, "the rocket heated climbing out of Earth's world through the air over it in space (%.2f K/s at most, its hottest block %.0f K): none of that air must act on it (Atmosphere.felt)", climbFlux, climbHottest));
        if (climbGlowHeat > 3 || climbGlow > 0.02 || climbMist > 0.02)
            FAILURES.add(String.format(Locale.ROOT, "the rocket glowed climbing out of Earth's world in the player's game (its heat %.2f K/s, glow %.3f, mist %.3f): none of the air over it must act on it (Atmosphere.felt)", climbGlowHeat, climbGlow, climbMist));
        if (ORBIT && Double.isFinite(climbPeak) && Double.isFinite(climbLast) && climbPeak - climbLast > 0.01 * climbPeak)
            FAILURES.add(String.format(Locale.ROOT, "the rocket was slowed climbing out of Earth's world: its orbit's highest point fell from %.0f to %.0f in the air over it (Atmosphere.felt)", climbPeak, climbLast));
        if (ORBIT) {
            if (litLooks == 0) FAILURES.add("the rocket was never seen over Earth's world's top in the player's game");
            say("its orbit's highest point in Earth's world: %d looks; last on the instruments %.0f (%s), on the map %.0f; in space after the crossing %.0f",
                    orbitLooks, hudHighest, hudOrbit, mapHighest, crossingHighest);
            boolean near = Math.abs(hudHighest - crossingHighest) < 0.15 * crossingHighest && Math.abs(mapHighest - crossingHighest) < 0.15 * crossingHighest;
            if (!near) FAILURES.add(String.format(Locale.ROOT, "the orbit's highest point in Earth's world (the instruments %.0f, the map %.0f) is not the one in space after the crossing (%.0f)",
                    hudHighest, mapHighest, crossingHighest));
            if (shotStep < 6) FAILURES.add("the pictures on the way up were not all taken (" + shotStep + " of 6 steps)");
            say("the flight to orbit: %s (%s): %s", part == IN_ORBIT ? "IN ORBIT" : BURN_THROUGH ? "OUT OF THE AIR, THE THROTTLE FULL (burnThrough)" : "NO ORBIT", ORBIT_PARTS[part], orbitFigures());
            if (BURN_THROUGH && part < 2) FAILURES.add("never out of the air with the throttle full (the flight ended in " + ORBIT_PARTS[part] + ": " + orbitFigures() + ")");
            if (!BURN_THROUGH && part < IN_ORBIT) FAILURES.add("no orbit (the flight ended in " + ORBIT_PARTS[part] + ": " + orbitFigures() + ")");
            int burnedAway = CraftAero.burned - burnedAtStart;
            if (burnedAway > 0) FAILURES.add(burnedAway + " blocks burned away (the hottest got to " + Math.round(hottest) + " K: " + hottestBlock + ")");
        }
    }

    private static String at() {
        long start = ignitionNanos;
        return String.format(Locale.ROOT, "t %6.2f s: ", start == 0 ? 0 : (System.nanoTime() - start) / 1.0E9);
    }

    private static void next(String what) {
        say("%s", what);
        step++;
        ticks = 0;
    }

    private static void say(String format, Object... values) { System.out.println("COSMOS_SMOKE: " + NAME + ": " + String.format(Locale.ROOT, format, values)); }

    private static long[] copy(Path from, Path to) throws IOException {
        long[] sum = {0, 0};
        try (Stream<Path> all = Files.walk(from)) {
            for (Path each : (Iterable<Path>) all::iterator) {
                Path there = to.resolve(from.relativize(each).toString());
                if (Files.isDirectory(each)) { Files.createDirectories(there); continue; }
                if (each.getFileName().toString().equals("session.lock")) continue;
                Files.createDirectories(there.getParent());
                Files.copy(each, there, StandardCopyOption.REPLACE_EXISTING);
                sum[0]++;
                sum[1] += Files.size(each);
            }
        }
        return sum;
    }

    private static String setting(String file, String key, String value) {
        CosmosClientSmoke.require(value.matches("\\d+(\\.\\d+)?"), NAME + ": " + key + " " + value + " is not a number");
        Pattern line = Pattern.compile("(?m)^([ \\t]*)" + key + "[ \\t]*=[^\\r\\n]*");
        long lines = line.matcher(file).results().count();
        CosmosClientSmoke.require(lines == 1, NAME + ": " + key + " is on " + lines + " lines of the world's settings, not one");
        return line.matcher(file).replaceFirst("$1" + key + " = " + value);
    }

    private static void onServer(Consumer<ServerPlayer> work) {
        if (busy) return;
        busy = true;
        CosmosClientSmoke.server(player -> {
            try {
                work.accept(player);
            } catch (Throwable failed) {
                failed.printStackTrace();
                serverFailure = failed.toString();
            } finally {
                busy = false;
            }
        });
    }

    private static void toWhiteRoom(ServerPlayer player) {
        ServerLevel earth = player.server.getLevel(Level.OVERWORLD);
        player.teleportTo(earth, WHITE_ROOM.x, WHITE_ROOM.y, WHITE_ROOM.z, Set.of(), 180, 0);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        say("the player sent to the white room (game mode %s); the day time %d, the day clock %s; fuel use %.2f, thruster power %.2f, RCS power %.2f",
                player.gameMode.getGameModeForPlayer().getName(), earth.getDayTime() % 24000,
                earth.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT) ? "running" : "stopped",
                Fuel.use(), CosmosConfig.get(CosmosConfig.THRUSTER_POWER),
                CosmosConfig.get(CosmosConfig.RCS_POWER));
        double power = CosmosConfig.get(CosmosConfig.THRUSTER_POWER);
        if (ORBIT && (Math.abs(Fuel.use() - Double.parseDouble(FUEL_USE)) > 1.0E-9 || Math.abs(power - Double.parseDouble(POWER)) > 1.0E-9))
            serverFailure = String.format(Locale.ROOT, "%s: the world's settings for orbit did not take: fuel use %s, thruster power %s (%s and %s written)",
                    NAME, Fuel.use(), power, FUEL_USE, POWER);
    }

    private static void findRocket(ServerPlayer player) {
        ControlPanelBlockEntity best = null;
        int most = 0;
        for (var panel : RocketNetworks.panels(player.serverLevel())) {
            int engines = RocketNetworks.thrustersWith(panel).size();
            if (engines > most) {
                most = engines;
                best = panel;
            }
        }
        if (best == null || most < 20) return;
        network = best.network();
        panelAt = best.getBlockPos();
        say("the rocket found: its panel at %s, %d engines paired", panelAt.toShortString(), most);
    }

    @Nullable private static ServerSubLevel panelCraft(ServerLevel level, Vec3[] where) {
        var panel = RocketNetworks.panel(level, network);
        if (panel == null) return null;
        panelAt = panel.getBlockPos();
        if (!(SableCompanion.INSTANCE.getContaining(panel) instanceof ServerSubLevel craft) || craft.isRemoved()) return null;
        where[0] = craft.logicalPose().transformPosition(Vec3.atCenterOf(panelAt));
        return craft;
    }

    private static void board(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        Vec3[] where = new Vec3[1];
        var craft = panelCraft(level, where);
        if (craft == null) return;
        rocket = boardedCraft = craft.getUniqueId();
        craftWorld = level.dimension().location().getPath();
        Vec3 feet = craft.logicalPose().transformPosition(new Vec3(panelAt.getX() + 0.5, panelAt.getY(), panelAt.getZ() - 0.5));
        Vec3 d = where[0].subtract(feet.add(0, player.getEyeHeight(), 0)).normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.asin(d.y));
        player.connection.teleport(feet.x, feet.y, feet.z, yaw, pitch);
        player.setDeltaMovement(Vec3.ZERO);
        player.getAbilities().flying = false;
        player.onUpdateAbilities();
        var spot = craft.logicalPose().transformPositionInverse(new Vector3d(feet.x, feet.y, feet.z));
        ((PlayerFreezeExtension) player).sable$freezeTo(rocket, spot);
        player.connection.send(new ClientboundCustomPayloadPacket(
                new ClientboundFreezePlayerPacket(rocket, spot)));
        say("boarded the rocket (craft %s, mass %.0f) at %s", rocket, craft.getMassTracker().getMass(), feet);
        boarded = true;
    }

    private static void takeControls(ServerPlayer player) {
        var panel = RocketNetworks.panel(player.level(), network);
        if (panel == null) { serverFailure = "The rocket's control panel was lost"; return; }
        panelAt = panel.getBlockPos();
        if (!player.getUUID().equals(panel.pilot())) RocketControl.use(player, panel);
        say("the controls %s", player.getUUID().equals(panel.pilot()) ? "taken" : "NOT taken (out of reach?)");
    }

    private static void poll(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        int lit = 0, held = 0, out = 0;
        var panel = RocketNetworks.panel(level, network);
        for (var thruster : panel == null ? List.<ThrusterBlockEntity>of() : RocketNetworks.thrustersWith(panel)) {
            if (thruster.power() > 0.05f) lit++;
            var feed = thruster.feed();
            if (feed.waiting()) held++;
            if (feed.dry()) out++;
        }
        burning = lit;
        waiting = held;
        dry = out;
        Vec3[] where = new Vec3[1];
        var craft = panelCraft(level, where);
        if (craft == null) {
            rocketWorld = panel == null ? "lost" : "not a craft";
            return;
        }
        String world = level.dimension().location().getPath();
        UUID was = rocket;
        if (was != null && !was.equals(craft.getUniqueId())) {
            if (world.equals(craftWorld)) {
                swaps++;
                EVENTS.add(at() + "the rocket's craft made anew under its pilot: " + was.toString().substring(0, 8) + " gone, the panel now on " + describe(craft, player.position()));
            } else EVENTS.add(at() + "the rocket crossed from " + craftWorld + " to " + world + ": now " + describe(craft, player.position()));
        }
        craftWorld = world;
        rocket = craft.getUniqueId();
        rocketY = where[0].y;
        rocketWorld = world;
        Vector3d up = craft.logicalPose().orientation().transform(new Vector3d(0, 1, 0), new Vector3d());
        double tiltWas = tilt;
        tilt = Math.toDegrees(Math.acos(Math.clamp(up.y, -1, 1)));
        int now = player.server.getTickCount();
        if (tiltTick >= 0 && now > tiltTick) tiltRate = (tilt - tiltWas) * 20.0 / (now - tiltTick);
        tiltTick = now;
        heading = (Math.toDegrees(Math.atan2(up.x, -up.z)) + 360) % 360;
        var handle = RigidBodyHandle.of(craft);
        if (handle != null && handle.isValid()) {
            Vector3d v = handle.getLinearVelocity(new Vector3d());
            speed = v.length();
            upward = v.y;
        }
        if (panel != null) {
            if (world.equals("overworld")) { earthSpeed = speed; earthUp = upward; }
            measureOrbit(level, panel, craft, handle);
            if (world.equals("space")) spaceLooks++;
            if (world.equals("space") && density > 0 && climb > 0) {
                climbLooks++;
                climbFlux = Math.max(climbFlux, CraftAero.flux(craft.getUniqueId()));
                climbHottest = Math.max(climbHottest, hottestNow);
                climbPeak = Double.isNaN(climbPeak) ? highest : Math.max(climbPeak, highest);
                climbLast = highest;
            }
        }
        playerGap = player.position().distanceTo(where[0]);
        if (measuring) farthest = Math.max(farthest, playerGap);
    }

    private static void measureOrbit(ServerLevel level, ControlPanelBlockEntity panel, ServerSubLevel craft, @Nullable RigidBodyHandle handle) {
        var tracker = craft.getMassTracker();
        if (tracker == null || tracker.isInvalid()) return;
        double m = tracker.getMass(), most = 0, flow = 0;
        for (ThrusterBlockEntity engine : RocketNetworks.thrustersWith(panel)) {
            if (SableCompanion.INSTANCE.getContaining(engine) != craft || engine.feed().waiting() || engine.feed().dry()) continue;
            most += engine.maxThrust();
            flow += engine.maxThrust() / EngineFeed.exhaustSpeed(engine.getBlockState().getBlock()) * Fuel.use();
        }
        mass = m;
        full = m > 0 ? most / m : Double.NaN;
        double exhaust = flow > 0 ? most / flow : Double.NaN;
        int[] gauge = panel.gauges();
        fuelLeft = gauge.length == 6 && gauge[1] + gauge[3] > 0 ? (int) Math.round(1000.0 * (gauge[0] + gauge[2]) / (gauge[1] + gauge[3])) : -1;
        double hot = 0;
        long hotAt = 0;
        for (var each : CraftAero.temperatures(craft.getUniqueId()).entrySet())
            if (each.getValue() > hot) { hot = each.getValue(); hotAt = each.getKey(); }
        hottestNow = hot;
        if (hot > hottest) {
            hottest = hot;
            hottestWhere = level.dimension().equals(CelestialBodies.SPACE) ? height : craft.logicalPose().position().y();
            var state = level.getBlockState(BlockPos.of(hotAt));
            hottestBlock = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString();
            hottestLimit = BlockHeat.limit(state);
        }
        if (!level.dimension().equals(CelestialBodies.SPACE) || handle == null || !handle.isValid()) {
            height = highest = lowest = toHighest = density = orbitSpeed = climb = elevation = offAim = Double.NaN;
            elevationWant = pitchAngle = rollAngle = pitchRate = rollRate = 0;
            return;
        }
        double time = level.getGameTime();
        Vector3d centre = craft.logicalPose().transformPosition(new Vector3d(tracker.getCenterOfMass()));
        Vec3 local = new Vec3(centre.x, centre.y, centre.z);
        var slot = SpaceFrame.at(local);
        Vector3d v = handle.getLinearVelocity(new Vector3d());
        Vec3 at = slot.toTrue(local, time), truly = slot.trueVelocity(new Vec3(v.x, v.y, v.z), time);
        var ruler = Gravity.ruler(at, time);
        Vec3 r = at.subtract(ruler.center()), u = truly.subtract(ruler.velocity().scale(20));
        double mu = ruler.mu(), rr = r.length(), h = CelestialBodies.EARTH.distanceToSurface(at, time), ground = rr - h;
        double vr = u.dot(r) / rr, hm = r.cross(u).length(), energy = u.lengthSqr() / 2 - mu / rr;
        double e = Math.sqrt(Math.max(0, 1 + 2 * energy * hm * hm / (mu * mu))), a = -mu / (2 * energy);
        double top = energy < 0 ? a * (1 + e) : Double.POSITIVE_INFINITY, to = Double.NaN;
        if (energy < 0 && e > 1.0E-6) {
            double n = Math.sqrt(mu / (a * a * a)), big = Math.acos(Mth.clamp((1 - rr / a) / e, -1, 1));
            if (vr < 0) big = 2 * Math.PI - big;
            to = (Math.PI - (big - e * Math.sin(big))) / n;
            if (to < 0) to += 2 * Math.PI / n;
        }
        height = h;
        highest = Double.isFinite(top) ? top - ground : Double.POSITIVE_INFINITY;
        lowest = hm * hm / mu / (1 + e) - ground;
        toHighest = to;
        density = Atmosphere.spaceDensity(Atmosphere.EARTH, h);
        orbitSpeed = u.length();
        climb = vr;
        earthTurning = CelestialBodies.EARTH.pointVelocity(at, time).subtract(ruler.velocity()).scale(20).length();
        var orientation = craft.logicalPose().orientation();
        Vector3f noseOwn = panel.nose();
        Vector3d nose = orientation.transform(new Vector3d(noseOwn.x, noseOwn.y, noseOwn.z)).normalize();
        var facing = panel.getBlockState().getValue(ControlPanelBlock.FACING).getOpposite();
        Vector3d forwardOwn = new Vector3d(facing.getStepX(), 0, facing.getStepZ());
        Vector3d right = orientation.transform(new Vector3d(forwardOwn).cross(0, 1, 0)), forward = orientation.transform(new Vector3d(forwardOwn));
        Vector3d up = new Vector3d(r.x, r.y, r.z).div(rr);
        Vec3 pole = ruler.body() != null ? ruler.body().toSpaceDirection(new Vec3(0, 1, 0), time) : new Vec3(0, 1, 0);
        Vector3d north = new Vector3d(pole.x, pole.y, pole.z);
        north.fma(-north.dot(up), up).normalize();
        Vector3d east = new Vector3d(north).cross(up);
        elevation = Math.toDegrees(Math.asin(Mth.clamp(nose.dot(up), -1, 1)));
        double across = Math.sqrt(Math.max(0, u.lengthSqr() - vr * vr)), pull = Math.max(0, mu / (rr * rr) - across * across / rr);
        double lift = h < AIM ? LIFT * (Math.sqrt(2 * pull * (AIM - h)) - vr) : pull + LIFT * (-(h - AIM) / 20 - vr);
        elevationWant = part < 2 ? climbAngle(pull) : full > 0 && !LEVEL ? Math.toDegrees(Math.asin(Mth.clamp(lift / full, 0, Math.sin(Math.toRadians(MOST_LIFT))))) : 0;
        double wanted = Math.toRadians(elevationWant);
        Vector3d aim = new Vector3d(east).mul(Math.cos(wanted)).fma(Math.sin(wanted), up);
        Vector3d turn = new Vector3d(nose).cross(aim);
        double sin = turn.length(), cos = nose.dot(aim), angle = Math.atan2(sin, cos);
        offAim = Math.toDegrees(angle);
        if (sin > 1.0E-9) turn.mul(angle / sin);
        else turn.zero();
        Vector3d spin = handle.getAngularVelocity(new Vector3d());
        pitchAngle = turn.dot(right);
        rollAngle = turn.dot(forward);
        pitchRate = spin.dot(right);
        rollRate = spin.dot(forward);
    }

    private static double climbAngle(double pull) {
        return full > 0 ? Math.clamp(Math.toDegrees(Math.asin(Math.min((pull + CLIMB_GAIN) / full, 1))), CLIMB_ANGLE, MOST_CLIMB) : CLIMB_ANGLE;
    }

    private static void begin() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.execute(() -> {
            longestGap = gapsOver100 = gapsOver250 = gapsOver1000 = longestTick = gcPauses = recentGap = 0;
            made = gone = 0;
            crashesAtStart = CraftCrash.crashes;
            brokenAtStart = CraftCrash.broken;
            burnedAtStart = CraftAero.burned;
            OnServer.known = OnServer.crafts(server);
            OnServer.lastPost = 0;
            ignitionNanos = System.nanoTime();
            measuring = true;
            Sampler.start(server);
        });
        OnFrame.on = true;
    }

    private static String describe(ServerSubLevel craft, @Nullable Vec3 from) {
        try {
            return described(craft, from);
        } catch (RuntimeException unreadable) {
            return craft.getUniqueId().toString().substring(0, 8) + " (" + unreadable + ")";
        }
    }
    private static String described(ServerSubLevel craft, @Nullable Vec3 from) {
        var box = craft.boundingBox();
        var at = craft.logicalPose().position();
        return String.format(Locale.ROOT, "%s in %s (mass %.0f, %.0f x %.0f x %.0f, at %.0f %.0f %.0f%s)", craft.getUniqueId().toString().substring(0, 8),
                craft.getLevel().dimension().location().getPath(), craft.getMassTracker().getMass(), box.maxX() - box.minX(), box.maxY() - box.minY(), box.maxZ() - box.minZ(),
                at.x(), at.y(), at.z(), from == null ? "" : String.format(Locale.ROOT, ", %.0f blocks from the player", from.distanceTo(new Vec3(at.x(), at.y(), at.z()))));
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
    static final class OnServer {
        private static long tickStart, gcBefore;
        static volatile long lastPost;
        static Map<UUID, ServerSubLevel> known = new HashMap<>();
        private static int crashesSeen, brokenSeen;
        private record Part(Vector3d start, int madeAt, boolean wasKept) {
            Part(Vector3d start, int madeAt) { this(start, madeAt, true); }
        }
        private static final Map<UUID, Part> PARTS = new HashMap<>();

        @SubscribeEvent static void pre(ServerTickEvent.Pre event) { tickStart = System.nanoTime(); }

        @SubscribeEvent static void post(ServerTickEvent.Post event) {
            long now = System.nanoTime(), gc = gcMillis();
            if (!measuring) { lastPost = now; gcBefore = gc; return; }
            MinecraftServer server = event.getServer();
            long gap = lastPost == 0 ? 0 : now - lastPost, tick = now - tickStart, gcInGap = gc - gcBefore;
            longestGap = Math.max(longestGap, gap);
            recentGap = Math.max(recentGap, gap);
            longestTick = Math.max(longestTick, tick);
            if (gap > 100_000_000L) gapsOver100++;
            if (gap > 1_000_000_000L) gapsOver1000++;
            for (int i = 0; i < DROPPED_AT.length; i++)
                if (DROPPED_AT[i] != 0 && now > DROPPED_AT[i] && now - gap < DROPPED_AT[i] + 3_000_000_000L) DROP_GAP[i] = Math.max(DROP_GAP[i], gap);
            if (gap > 250_000_000L) {
                gapsOver250++;
                gcPauses += gcInGap;
                EVENTS.add(at() + String.format(Locale.ROOT, "the server stalled %d ms (this tick %d ms, garbage collection %d ms in the gap); its thread:%s", gap / 1_000_000,
                        tick / 1_000_000, gcInGap, Sampler.between(lastPost, now)));
            }
            var player = server.getPlayerList().getPlayers().isEmpty() ? null : server.getPlayerList().getPlayers().getFirst();
            Vec3 from = player == null ? null : player.position();
            Map<UUID, ServerSubLevel> current = crafts(server);
            craftsNow = current.size();
            for (var each : current.entrySet()) if (!known.containsKey(each.getKey())) {
                made++;
                EVENTS.add(at() + "craft made or loaded: " + describe(each.getValue(), from));
            }
            for (var each : known.entrySet()) if (!current.containsKey(each.getKey())) {
                gone++;
                EVENTS.add(at() + "craft gone (put away or removed): " + describe(each.getValue(), from));
            }
            UUID rocketId = rocket;
            ServerSubLevel rocketCraft = rocketId == null ? null : current.get(rocketId);
            if (rocketCraft != null) {
                for (var each : current.entrySet())
                    if (!known.containsKey(each.getKey()) && !each.getKey().equals(rocketId) && each.getValue().getLevel() == rocketCraft.getLevel())
                        PARTS.put(each.getKey(), new Part(new Vector3d(rocketCraft.logicalPose().transformPositionInverse(new Vector3d(each.getValue().logicalPose().position()))),
                                server.getTickCount()));
                PARTS.entrySet().removeIf(entry -> {
                    ServerSubLevel piece = current.get(entry.getKey());
                    int age = server.getTickCount() - entry.getValue().madeAt();
                    if (piece == null || piece.getLevel() != rocketCraft.getLevel() || age > 80) return true;
                    boolean kept = SableCoupling.keptApart(rocketCraft, piece);
                    if (age % 4 != 0 && kept == entry.getValue().wasKept()) return false;
                    var pose = rocketCraft.logicalPose();
                    Vector3d local = pose.transformPositionInverse(new Vector3d(piece.logicalPose().position()));
                    Vector3d moved = local.sub(entry.getValue().start(), new Vector3d());
                    double along = moved.y, side = Math.hypot(moved.x, moved.z);
                    var mine = RigidBodyHandle.of(rocketCraft);
                    var theirs = RigidBodyHandle.of(piece);
                    double closing = Double.NaN, mySpeed = Double.NaN, theirSpeed = Double.NaN;
                    if (mine != null && mine.isValid() && theirs != null && theirs.isValid()) {
                        Vector3d a = mine.getLinearVelocity(new Vector3d()), b = theirs.getLinearVelocity(new Vector3d());
                        mySpeed = a.length();
                        theirSpeed = b.length();
                        closing = pose.orientation().transformInverse(b.sub(a, new Vector3d())).y;
                    }
                    var tracked = player == null ? null : SableCompanion.INSTANCE.getTrackingSubLevel(player);
                    EVENTS.add(at() + String.format(Locale.ROOT, "parting %s (mass %.0f) +%d ticks: %+.2f along the rocket's axis from where it came away (%.2f aside), "
                                    + "%+.2f b/s along it; kept from bumping: %s; the rocket %.1f b/s (mass %.0f), the piece %.1f b/s; the server has the player on %s",
                            entry.getKey().toString().substring(0, 8), piece.getMassTracker().getMass(), age, along, side, closing, kept ? "yes" : "no", mySpeed,
                            rocketCraft.getMassTracker().getMass(), theirSpeed,
                            tracked == null ? "nothing" : tracked.getUniqueId().equals(rocketId) ? "the rocket" : tracked.getUniqueId().toString().substring(0, 8)));
                    entry.setValue(new Part(entry.getValue().start(), entry.getValue().madeAt(), kept));
                    return false;
                });
            }
            known = current;
            if (CraftCrash.crashes != crashesSeen || CraftCrash.broken != brokenSeen) {
                if (CraftCrash.crashes != crashesSeen)
                    EVENTS.add(at() + String.format(Locale.ROOT, "a crash at %.0f b/s, %d blocks broken (%d crashes, %d blocks since ignition)", CraftCrash.lastSpeed, CraftCrash.lastBroken,
                            CraftCrash.crashes - crashesAtStart, CraftCrash.broken - brokenAtStart));
                crashesSeen = CraftCrash.crashes;
                brokenSeen = CraftCrash.broken;
            }
            gcBefore = gc;
            lastPost = now;
        }

        static Map<UUID, ServerSubLevel> crafts(MinecraftServer server) {
            Map<UUID, ServerSubLevel> all = new HashMap<>();
            for (ServerLevel level : server.getAllLevels()) {
                var container = SubLevelContainer.getContainer(level);
                if (container == null) continue;
                for (var sub : container.getAllSubLevels()) if (sub instanceof ServerSubLevel craft && !craft.isRemoved()) all.put(craft.getUniqueId(), craft);
            }
            return all;
        }

        private static long gcMillis() {
            long total = 0;
            for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans())
                if (!bean.getName().contains("Concurrent")) total += Math.max(0, bean.getCollectionTime());
            return total;
        }
    }

    static final class Sampler {
        static Thread thread;
        static final Map<String, Integer> ALL = new HashMap<>();
        private record Sample(long at, String signature) {}
        private static final List<Sample> RECENT = new ArrayList<>();

        static void start(MinecraftServer server) {
            if (thread != null) return;
            Thread serverThread = server.getRunningThread();
            thread = new Thread(() -> {
                while (!Thread.currentThread().isInterrupted()) {
                    try { Thread.sleep(10); } catch (InterruptedException e) { return; }
                    long last = OnServer.lastPost, now = System.nanoTime();
                    if (!measuring || last == 0 || now - last < 100_000_000L) continue;
                    String signature = signature(serverThread.getStackTrace());
                    synchronized (ALL) {
                        ALL.merge(signature, 1, Integer::sum);
                        RECENT.add(new Sample(now, signature));
                        RECENT.removeIf(sample -> now - sample.at() > 20_000_000_000L);
                    }
                }
            }, "Saturn V flight stall sampler");
            thread.setDaemon(true);
            thread.start();
        }

        static String between(long from, long to) {
            Map<String, Integer> counts = new HashMap<>();
            synchronized (ALL) {
                for (Sample sample : RECENT) if (sample.at() >= from && sample.at() <= to) counts.merge(sample.signature(), 1, Integer::sum);
            }
            if (counts.isEmpty()) return " (no samples)";
            List<Map.Entry<String, Integer>> sorted = new ArrayList<>(counts.entrySet());
            sorted.sort((a, b) -> b.getValue() - a.getValue());
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < Math.min(3, sorted.size()); i++) text.append("\n      ").append(sorted.get(i).getValue()).append(" x ").append(sorted.get(i).getKey());
            return text.toString();
        }

        private static String signature(StackTraceElement[] stack) {
            if (stack.length == 0) return "(no stack)";
            StringBuilder text = new StringBuilder(shortName(stack[0]));
            int shown = 0;
            for (StackTraceElement frame : stack) {
                String name = frame.getClassName();
                if (!(name.startsWith("net.minecraft") || name.startsWith("dev.") || name.startsWith("com.beyondthecosmos") || name.startsWith("com.simibubi")
                        || name.startsWith("net.neoforged"))) continue;
                text.append(shown == 0 ? " | " : " < ").append(shortName(frame));
                if (++shown == 16) break;
            }
            return text.toString();
        }

        private static String shortName(StackTraceElement frame) {
            String name = frame.getClassName();
            return name.substring(name.lastIndexOf('.') + 1) + "." + frame.getMethodName() + ":" + frame.getLineNumber();
        }
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
    static final class OnFrame {
        static volatile boolean on;

        @SubscribeEvent static void frame(RenderFrameEvent.Pre event) {
            if (!on) { lastFrame = 0; return; }
            long now = System.nanoTime();
            if (lastFrame != 0) {
                long gap = now - lastFrame;
                longestFrame = Math.max(longestFrame, gap);
                recentFrame = Math.max(recentFrame, gap);
                if (gap > 250_000_000L) {
                    framesOver250++;
                    EVENTS.add(at() + "a frame took " + gap / 1_000_000 + " ms in the player's game");
                }
            }
            lastFrame = now;
        }
    }

    private SaturnVFlightSmoke() {}
}
