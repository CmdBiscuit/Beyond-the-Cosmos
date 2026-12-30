package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.SpaceCarry;
import com.beyondthecosmos.client.space.ThroatRide;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CosmosCommand;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.WormholeTransit;
import com.beyondthecosmos.world.PantagruelWaves;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector4f;

final class CosmosCommandSmoke {
    private record Trip(String command, ResourceKey<Level> dimension, CelestialBody body, boolean view, double x, double z, int dive, double seconds) {
        static Trip tp(CelestialBody body) { return new Trip("cosmos tp " + body.id(), body.surfaceDimension(), body, false, Double.NaN, Double.NaN, 0, 0); }
        static Trip view(CelestialBody body) { return new Trip("cosmos view " + body.id(), CelestialBodies.SPACE, body, true, Double.NaN, Double.NaN, 0, 0); }
        static Trip at(String command, ResourceKey<Level> dimension, CelestialBody body, boolean view, double x, double z) { return new Trip(command, dimension, body, view, x, z, 0, 0); }
        static Trip fallingTp(CelestialBody body) { return new Trip("cosmos tp " + body.id(), body.surfaceDimension(), body, false, Double.NaN, Double.NaN, -1, 0); }
        static Trip dive(boolean near, double seconds, boolean said) {
            String command = "cosmos wormhole" + (said ? String.format(Locale.ROOT, " %s %.0f", near ? "near" : "far", seconds) : "");
            return new Trip(command, CelestialBodies.SPACE, near ? CelestialBodies.WORMHOLE : CelestialBodies.FAR_WORMHOLE, false, Double.NaN, Double.NaN, near ? 1 : 2, seconds);
        }
        String name() { return command.substring(7).replace(' ', '-').replace(".", "_") + (dive < 0 ? "-falling" : ""); }
    }
    private static final List<Trip> TRIPS = List.of(
            Trip.tp(CelestialBodies.MOON), Trip.tp(CelestialBodies.MARS), Trip.tp(CelestialBodies.VENUS), Trip.tp(CelestialBodies.MERCURY),
            Trip.tp(CelestialBodies.JUPITER),
            Trip.tp(CelestialBodies.RHEA), Trip.tp(CelestialBodies.DIONE), Trip.tp(CelestialBodies.IAPETUS),
            Trip.tp(CelestialBodies.IO), Trip.tp(CelestialBodies.EUROPA), Trip.tp(CelestialBodies.GANYMEDE), Trip.tp(CelestialBodies.CALLISTO), Trip.tp(CelestialBodies.TITAN),
            Trip.tp(CelestialBodies.PANTAGRUEL), Trip.tp(CelestialBodies.PANURGE), Trip.tp(CelestialBodies.THELEME),
            Trip.tp(CelestialBodies.EARTH),
            Trip.dive(true, CosmosCommand.DIVE_SECONDS, false), Trip.dive(false, 3, true), Trip.dive(true, 0, true),
            Trip.fallingTp(CelestialBodies.MOON),
            Trip.at("cosmos tp space", CelestialBodies.SPACE, CelestialBodies.EARTH, true, Double.NaN, Double.NaN),
            Trip.view(CelestialBodies.MOON), Trip.view(CelestialBodies.MARS), Trip.view(CelestialBodies.VENUS), Trip.view(CelestialBodies.MERCURY),
            Trip.view(CelestialBodies.JUPITER), Trip.view(CelestialBodies.EARTH),
            Trip.at("cosmos tp mars 2000.5 -3000.5", CelestialBodies.MARS_DIMENSION, CelestialBodies.MARS, false, 2000.5, -3000.5),
            Trip.at("cosmos tp earth 4200.5 -1300.5", Level.OVERWORLD, CelestialBodies.EARTH, false, 4200.5, -1300.5));

    private static int step = -1, ticks, phase, ranAt;
    private static volatile boolean ran;
    private static volatile double placeX = Double.NaN, placeZ = Double.NaN;
    private static volatile double[] facts;
    private static double[] seenAt;
    private static final List<String> FAILURES = new ArrayList<>();

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        if (step < 0) {
            if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next();
            CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            return false;
        }
        if (step >= TRIPS.size()) return finish();
        Trip trip = TRIPS.get(step);
        if (ticks == 1) {
            ran = false;
            facts = null;
            seenAt = null;
            if (trip.dive() > 0) {
                coursesBefore = SpaceCarry.courses;
                ridesBefore = ThroatRide.rides;
                transitsBefore = WormholeTransit.transits;
                tookUpAt = rideAt = outAt = 0;
            }
            CosmosClientSmoke.server(player -> {
                String command = trip.command();
                placeX = trip.x();
                placeZ = trip.z();
                if (trip.body() == CelestialBodies.PANTAGRUEL) {
                    double travelled = PantagruelWaves.SPEED * player.serverLevel().getGameTime() / 20.0, spacing = PantagruelWaves.SPACING;
                    double crest = travelled - Math.rint(travelled / spacing) * spacing;
                    placeX = Math.floor(crest - spacing / 2) + 0.5;
                    placeZ = 0.5;
                    command += String.format(Locale.ROOT, " %.1f %.1f", placeX, placeZ);
                }
                player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(2), command);
                ran = true;
            });
            return false;
        }
        if (trip.dive() > 0) return dive(game, trip);
        if (phase == 0) {
            if (ran && ranAt == 0) ranAt = ticks;
            if (ranAt > 0 && ticks > ranAt + 10 && CosmosClientSmoke.ready(trip.dimension())) { phase = 1; ticks = 100; }
            CosmosClientSmoke.require(ticks < 900, "/" + trip.command() + ": the player never got to " + trip.dimension().location() + " (in "
                    + (game.level == null ? "no world" : game.level.dimension().location()) + ")");
            return false;
        }
        if (ticks == 160) CosmosClientSmoke.server(player -> {
            long time = player.level().getGameTime();
            var level = player.serverLevel();
            boolean noGround = trip.view() || trip.body() == CelestialBodies.JUPITER;
            double ground = noGround ? Double.NaN : level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, player.getBlockX(), player.getBlockZ());
            double floor = noGround ? Double.NaN : level.getHeight(Heightmap.Types.OCEAN_FLOOR, player.getBlockX(), player.getBlockZ());
            double far = level.dimension().equals(CelestialBodies.SPACE) ? SpaceFrame.toTrue(player.position(), time).distanceTo(trip.body().center(time)) : Double.NaN;
            facts = new double[] {player.getX(), player.getY(), player.getZ(), ground, far, player.getAbilities().flying ? 1 : 0, floor};
        });
        if (ticks == 165) CosmosClientSmoke.capture("cosmos-" + trip.name() + ".png");
        if (ticks > 165 && seenAt == null && !CosmosClientSmoke.capturing() && trip.view())
            seenAt = onScreen(game, trip.body().center(game.level.getGameTime()), trip.body().halfSize());
        if (ticks >= 185 && facts != null) {
            BufferedImage image = shot(game, "cosmos-" + trip.name() + ".png");
            if (image != null) { check(game, trip, image); next(); return false; }
        }
        CosmosClientSmoke.require(ticks < 500, "/" + trip.command() + " was never checked");
        return false;
    }

    private static void check(Minecraft game, Trip trip, BufferedImage image) {
        double[] f = facts;
        String what = "/" + trip.command();
        if (!game.level.dimension().equals(trip.dimension())) { fail(what + " must leave the player in " + trip.dimension().location() + ": in " + game.level.dimension().location()); return; }
        if (trip.view()) {
            double radii = f[4] / trip.body().halfSize();
            double offX = seenAt == null ? Double.NaN : (seenAt[0] - image.getWidth() / 2.0) / image.getWidth(), offY = seenAt == null ? Double.NaN : (seenAt[1] - image.getHeight() / 2.0) / image.getHeight();
            double lit = seenAt == null ? 0 : mean(image, new double[] {image.getWidth() / 2.0, image.getHeight() / 2.0}, Math.max(4, seenAt[2] * 0.3));
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: cosmoscmd: %s: in space %.3f of %s's half width from its middle (%.0f blocks), it %.0f px in radius, its middle %.3f, %.3f of the view off the view's middle, %.1f bright there (of 255); hovering %s",
                    what, radii, trip.body().id(), f[4], seenAt == null ? Double.NaN : seenAt[2], offX, offY, lit, f[5] > 0 ? "yes" : "no"));
            if (!(Math.abs(radii - CosmosCommand.RADII) < 0.05)) fail(what + " must put the player " + CosmosCommand.RADII + " half widths from the world's middle: " + radii);
            if (!(Math.abs(offX) < 0.04 && Math.abs(offY) < 0.04)) fail(what + " must leave the world in the middle of the view: " + offX + ", " + offY + " of the view off");
            if (lit < 25) fail(what + " must look at the world's sunlit side: " + lit + " bright in the middle of the view");
            if (f[5] == 0) fail(what + " must leave a player who may fly hovering");
            return;
        }
        boolean jupiter = trip.body() == CelestialBodies.JUPITER;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: cosmoscmd: %s: in %s at %.1f %.1f %.1f, the ground there at Y %.0f; hovering %s",
                what, game.level.dimension().location(), f[0], f[1], f[2], f[3], f[5] > 0 ? "yes" : "no"));
        if (jupiter) {
            if (Math.abs(f[1] - CosmosCommand.JUPITER_HEIGHT) > 8) fail(what + " must leave the player hovering at Y " + CosmosCommand.JUPITER_HEIGHT + ": at " + f[1]);
            if (f[5] == 0) fail(what + " must leave a player who may fly hovering");
        } else if (!(f[1] >= Math.min(f[3], f[6]) - 0.01 && f[1] <= f[3] + 1.5))
            fail(what + " must stand the player on the ground (Y " + f[3] + (f[6] < f[3] ? ", under water to Y " + f[6] : "") + "): at Y " + f[1]);
        double x = placeX, z = placeZ;
        if (!Double.isNaN(x)) {
            if (Math.abs(f[0] - x) > 1 || Math.abs(f[2] - z) > 1) fail(what + " must put the player at " + x + ", " + z + ": at " + f[0] + ", " + f[2]);
        } else if (trip.body() == CelestialBodies.EARTH) {
            var spawn = game.getSingleplayerServer().overworld().getSharedSpawnPos();
            if (Math.abs(f[0] - spawn.getX() - 0.5) > 1 || Math.abs(f[2] - spawn.getZ() - 0.5) > 1) fail(what + " must put the player at the world's spawn (" + spawn.toShortString() + "): at " + f[0] + ", " + f[2]);
        } else if (Math.abs(f[0] - 0.5) > 1 || Math.abs(f[2] - 0.5) > 1) fail(what + " must put the player at 0, 0: at " + f[0] + ", " + f[2]);
    }

    private static int coursesBefore, ridesBefore, transitsBefore, tookUpAt, rideAt, outAt;
    private static boolean diving, shotIn;
    static boolean walks() { return diving; }

    private static boolean dive(Minecraft game, Trip trip) {
        boolean near = trip.dive() == 1;
        String what = "/" + trip.command();
        CelestialBody mouth = trip.body();
        long time = game.level == null ? 0 : game.level.getGameTime();
        var target = game.getMainRenderTarget();
        switch (phase) {
            case 0 -> {
                if (game.level != null && game.level.dimension().equals(CelestialBodies.SPACE) && SpaceCarry.courses > coursesBefore) {
                    tookUpAt = ticks;
                    shotIn = false;
                    course(game, trip, near);
                    phase = 1;
                }
                CosmosClientSmoke.require(ticks < 900, what + ": the player was never put on its course in space (in "
                        + (game.level == null ? "no world" : game.level.dimension().location()) + ")");
            }
            case 1 -> {
                int half = tookUpAt + (int) (trip.seconds() * 10);
                boolean shoot = trip.seconds() >= 4;
                if (shoot && ticks == half) CosmosClientSmoke.capture("cosmos-" + trip.name() + "-in.png");
                if (shoot && ticks > half && !shotIn && !CosmosClientSmoke.capturing()) {
                    shotIn = true;
                    double[] at = onScreen(game, mouth.center(time), Gargantua.MOUTH_RADIUS);
                    double offX = (at[0] - target.width / 2.0) / target.width, offY = (at[1] - target.height / 2.0) / target.height;
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: cosmoscmd: %s: half way in, the mouth %.0f px in radius, its middle %.3f, %.3f of the view off the view's middle",
                            what, at[2], offX, offY));
                    if (!(Math.abs(offX) < 0.04 && Math.abs(offY) < 0.04)) fail(what + " must leave the mouth in the middle of the view on the way in: " + offX + ", " + offY + " of the view off");
                }
                if (ThroatRide.rides > ridesBefore) {
                    rideAt = ticks;
                    double took = (rideAt - tookUpAt) / 20.0;
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: cosmoscmd: %s: down the throat %.2f s after the course was taken up (%.0f s wanted)", what, took, trip.seconds()));
                    if (!(took > trip.seconds() - 0.5 && took < trip.seconds() + 3)) fail(what + " must take the player into the mouth " + trip.seconds() + " s on: " + took + " s");
                    phase = 2;
                }
                CosmosClientSmoke.require(ticks < tookUpAt + 20 * (trip.seconds() + 20), what + ": the player never went into the mouth, "
                        + Math.round(CosmosClientSmoke.truly(game.player.position(), time).distanceTo(mouth.center(time))) + " blocks from its middle");
            }
            case 2 -> {
                if (ticks > rideAt + 20 * ThroatRide.SECONDS + 20 && !ThroatRide.riding()) {
                    out(game, trip, near);
                    CosmosClientSmoke.capture("cosmos-" + trip.name() + "-out.png");
                    outAt = ticks;
                    seenAt = null;
                    phase = 3;
                }
                CosmosClientSmoke.require(ticks < rideAt + 20 * 45, what + ": the ride down the throat was never over");
            }
            case 3 -> {
                Vec3 facing = near ? Gargantua.ORIGIN : CelestialBodies.SATURN.center(time);
                double radius = near ? 2.598 * Gargantua.HORIZON : CelestialBodies.SATURN.halfSize();
                if (ticks > outAt && seenAt == null && !CosmosClientSmoke.capturing()) seenAt = onScreen(game, facing, radius);
                if (seenAt != null && ticks > outAt + 20) {
                    BufferedImage image = shot(game, "cosmos-" + trip.name() + "-out.png");
                    if (image != null) {
                        double offX = (seenAt[0] - target.width / 2.0) / target.width, offY = (seenAt[1] - target.height / 2.0) / target.height;
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: cosmoscmd: %s: out, %s %.0f px in radius, its middle %.3f, %.3f of the view off the view's middle",
                                what, near ? "Gargantua" : "Saturn", seenAt[2], offX, offY));
                        if (!(Math.abs(offX) < 0.15 && Math.abs(offY) < 0.15)) fail(what + ": out of the wormhole the camera must have been turned to face " + (near ? "Gargantua" : "Saturn") + ": " + offX + ", " + offY + " of the view off");
                        next();
                    }
                }
                CosmosClientSmoke.require(ticks < outAt + 400, what + ": the shot out of the wormhole was never checked");
            }
            default -> { }
        }
        return false;
    }
    private static void course(Minecraft game, Trip trip, boolean near) {
        var player = game.player;
        long time = game.level.getGameTime();
        String what = "/" + trip.command();
        CelestialBody mouth = trip.body();
        Vec3 at = CosmosClientSmoke.truly(player.position(), time), from = CosmosCommand.diveFrom(near, trip.seconds(), time), way = CosmosCommand.diveWay(near, time);
        Vec3 against = SpaceFrame.trueMotion(SpaceCarry.drift(), player.position(), time).subtract(mouth.orbitalVelocity(time));
        double along = at.subtract(from).dot(way), aside = at.subtract(from).subtract(way.scale(along)).length();
        double speed = against.length() * 20, aim = against.normalize().dot(way), look = player.getLookAngle().dot(way);
        double out = at.distanceTo(mouth.center(time)) - CosmosCommand.mouthEdge(way);
        boolean flying = player.getAbilities().flying;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: cosmoscmd: %s: on course in space (square %s), %.0f blocks out from the mouth's edge, %.1f along the way in from where it was to put them and %.1f aside; going %.1f blocks a second against the mouth, %.6f of it for its middle; looking %.5f along the way in; %s",
                what, SpaceFrame.at(player.position()).id(), out, along, aside, speed, aim, look, flying ? "FLYING" : "falling free"));
        if (!(along > -5 && along < 5 * CosmosCommand.DIVE / 20 && aside < 5)) fail(what + " must put the player on the way in, " + trip.seconds() + " s out from the mouth's edge: " + along + " along, " + aside + " aside");
        if (!(Math.abs(speed - CosmosCommand.DIVE) < 0.01 * CosmosCommand.DIVE)) fail(what + " must send the player in at " + CosmosCommand.DIVE + " blocks a second: " + speed);
        if (!(aim > 0.9999)) fail(what + " must send the player straight for the mouth's middle: " + aim);
        if (!(look > 0.999)) fail(what + " must leave the player looking at the mouth: " + look);
        if (flying) fail(what + " must leave the player falling free, not flying");
    }
    private static void out(Minecraft game, Trip trip, boolean near) {
        var player = game.player;
        long time = game.level.getGameTime();
        String what = "/" + trip.command();
        CelestialBody other = near ? CelestialBodies.FAR_WORMHOLE : CelestialBodies.WORMHOLE;
        Vec3 at = CosmosClientSmoke.truly(player.position(), time), way = CosmosCommand.diveWay(near, time);
        Vec3 against = SpaceFrame.trueMotion(SpaceCarry.drift(), player.position(), time).subtract(other.orbitalVelocity(time));
        double far = at.distanceTo(other.center(time)), past = at.subtract(other.center(time)).dot(way);
        double speed = against.length() * 20, aim = against.normalize().dot(way);
        int through = WormholeTransit.transits - transitsBefore;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: cosmoscmd: %s: through %d time(s) (the last %s, %d player(s), %d craft(s)); out by %s %.0f blocks from its middle, %.0f past it along the way in (square %s); going %.1f blocks a second against it, %.6f of it the way in",
                what, through, WormholeTransit.lastIntoNear ? "in by Saturn" : "in by Gargantua", WormholeTransit.lastPlayers, WormholeTransit.lastCrafts,
                near ? "Gargantua" : "Saturn", far, past, SpaceFrame.at(player.position()).id(), speed, aim));
        if (through != 1) fail(what + ": the player must have gone through the wormhole once: " + through + " time(s)");
        else {
            if (WormholeTransit.lastIntoNear != near) fail(what + ": the player went in at the wrong mouth");
            if (WormholeTransit.lastPlayers != 1 || WormholeTransit.lastCrafts != 0) fail(what + ": the player must have gone through alone: " + WormholeTransit.lastPlayers + " player(s), " + WormholeTransit.lastCrafts + " craft(s)");
        }
        if (!(far < 2 * Gargantua.MOUTH_RADIUS + 30 * CosmosCommand.DIVE && past > 0)) fail(what + ": after the ride the player must be just out of the other mouth, on its far side: " + far + " blocks from its middle, " + past + " past it");
        if (!(Math.abs(speed - CosmosCommand.DIVE) < 0.1 * CosmosCommand.DIVE && aim > 0.99)) fail(what + ": out of the other mouth the player must go on as they went in: " + speed + " blocks a second, " + aim + " of it the way in");
    }

    private static boolean finish() {
        System.out.println("COSMOS_SMOKE: cosmoscmd: " + TRIPS.size() + " commands run; " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
        CosmosClientSmoke.require(FAILURES.isEmpty(), "The /cosmos test command: " + String.join("; ", FAILURES));
        return true;
    }
    private static void next() {
        step++; ticks = 0; phase = 0; ranAt = 0;
        diving = step >= 0 && step < TRIPS.size() && TRIPS.get(step).dive() != 0;
        System.out.println("COSMOS_SMOKE: cosmoscmd step " + step + (step < TRIPS.size() ? ": /" + TRIPS.get(step).command() : ""));
    }
    private static void fail(String what) {
        FAILURES.add(what);
        System.out.println("COSMOS_SMOKE: cosmoscmd FAILURE: " + what);
    }

    private static BufferedImage shot(Minecraft game, String file) {
        Path path = game.gameDirectory.toPath().resolve("screenshots").resolve(file);
        if (!Files.exists(path)) return null;
        try { return ImageIO.read(path.toFile()); } catch (Exception partial) { return null; }
    }
    private static double mean(BufferedImage image, double[] at, double radius) {
        double sum = 0;
        int count = 0;
        for (int y = (int) (at[1] - radius); y <= at[1] + radius; y++) for (int x = (int) (at[0] - radius); x <= at[0] + radius; x++) {
            if (x < 0 || y < 0 || x >= image.getWidth() || y >= image.getHeight() || Math.hypot(x - at[0], y - at[1]) > radius) continue;
            int rgb = image.getRGB(x, y);
            sum += (((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255)) / 3.0;
            count++;
        }
        return count == 0 ? 0 : sum / count;
    }
    private static double[] onScreen(Minecraft game, Vec3 place, double radius) {
        var camera = game.gameRenderer.getMainCamera();
        long time = game.level.getGameTime();
        Vec3 offset = place.subtract(CosmosClientSmoke.truly(camera.getPosition(), time));
        var view = new Vector3f((float) offset.x, (float) offset.y, (float) offset.z).normalize().rotate(new Quaternionf(camera.rotation()).conjugate());
        double fov = HyperdriveSmoke.shownFov();
        var clip = game.gameRenderer.getProjectionMatrix(fov).transform(new Vector4f(view, 1));
        var target = game.getMainRenderTarget();
        double seen = Math.asin(Math.min(1, radius / offset.length()));
        return new double[] {(clip.x / clip.w + 1) / 2 * target.width, (1 - clip.y / clip.w) / 2 * target.height,
                target.height / 2.0 * Math.tan(seen) / Math.tan(Math.toRadians(fov) / 2)};
    }

    private CosmosCommandSmoke() {}
}
