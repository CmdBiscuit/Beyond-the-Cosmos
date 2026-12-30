package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.HeldWorlds;
import com.beyondthecosmos.client.space.PantagruelWaveRenderer;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.SpaceScene;
import com.beyondthecosmos.client.space.SpaceShiftClient;
import com.beyondthecosmos.client.space.ThroatRide;
import com.beyondthecosmos.client.space.WormholeSky;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CosmosCommand;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.Gargantua;
import com.beyondthecosmos.space.GargantuaHazards;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTime;
import com.beyondthecosmos.space.StarSystem;
import com.beyondthecosmos.space.WormholeTransit;
import com.beyondthecosmos.space.sable.CraftShift;
import com.beyondthecosmos.suit.Suit;
import com.beyondthecosmos.world.GargantuaLandforms;
import com.beyondthecosmos.world.PantagruelWaves;
import com.mojang.blaze3d.platform.NativeImage;
import dev.ryanhcode.sable.api.sublevel.ClientSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;

final class GargantuaSmoke {
    private static int step, ticks, waited, rideEnded;
    private static int pipelinesWaited;
    private static boolean decked;
    private static final List<String> FAILURES = new ArrayList<>();
    private static double[] holeAt;
    private static int ridesBefore;
    private static int transitsBefore;
    private static int shiftsBefore, traced;
    private static String lastWhy = "";
    private static Vec3 inFrom = new Vec3(1, 0, 0);
    private static volatile String told = "";
    private static final double RIDE_SHOT = 3;
    private static final double GROWN = CelestialBody.KSP_SCALE;
    private static final double DECK_OUT = 15_000;
    private static double deckOut(Vec3 side) { return CosmosCommand.mouthEdge(side) + DECK_OUT; }
    private static final double IN_AT = 1500;
    private static final float[] OUTLINE_YAWS = {90, 60};
    private static int outlineLook;
    private static int pairPhase;
    private static long pairFrames;
    private static NativeImage pairWithout, pairFlat;
    private static PantagruelWaveRenderer.Frame pairFlatFrame;
    private static boolean underChecked, closeChecked;
    private static boolean seaChecked;
    private static int movedAt;
    private static volatile double footX, footZ;

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        boolean pack = CosmosClientSmoke.shaderPackRun();
        long time = game.level.getGameTime();
        switch (step) {
            case 0 -> {
                if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) {
                    if (clipOnly()) step = 99;
                    if (rimOnly()) go(RIM);
                    else if (waveOnly()) go(11);
                    else next();
                }
                CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            }
            case 1 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    long now = player.level().getGameTime();
                    Vec3 mouth = CelestialBodies.FAR_WORMHOLE.center(now), out = mouth.subtract(Gargantua.ORIGIN).normalize();
                    CosmosClientSmoke.lookTrue(player, mouth.add(out.scale(120_000 * GROWN)).add(0, 2_000_000 * GROWN, 0), Gargantua.ORIGIN);
                    flying(player);
                });
                if (ticks == 100) CosmosClientSmoke.capture("gargantua-arrival.png");
                if (ticks > 100 && holeAt == null && !CosmosClientSmoke.capturing()) holeAt = JupiterSmoke.onScreen(game, Gargantua.ORIGIN, 2.598 * Gargantua.HORIZON);
                if (ticks >= 130 && holeAt != null) { if (looked(game, "gargantua-arrival.png", pack)) next(); }
                CosmosClientSmoke.require(ticks < 400, "The shot of Gargantua as one comes out of the wormhole was never checked");
            }
            case 2 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    Vec3 side = new Vec3(0.6, 0, -0.8), up = GargantuaHazards.DISK_UP;
                    side = side.subtract(up.scale(side.dot(up))).normalize();
                    Vec3 eye = Gargantua.ORIGIN.add(side.scale(8 * Gargantua.HORIZON * Math.cos(Math.toRadians(9)))).add(up.scale(8 * Gargantua.HORIZON * Math.sin(Math.toRadians(9))));
                    CosmosClientSmoke.lookTrue(player, eye, Gargantua.ORIGIN);
                    flying(player);
                });
                if (ticks == 90) CosmosClientSmoke.capture("gargantua-close.png");
                if (ticks > 90 && holeAt == null && !CosmosClientSmoke.capturing()) holeAt = JupiterSmoke.onScreen(game, Gargantua.ORIGIN, 2.598 * Gargantua.HORIZON);
                if (ticks >= 120 && holeAt != null) { if (looked(game, "gargantua-close.png", pack)) next(); }
                CosmosClientSmoke.require(ticks < 400, "The shot of Gargantua from close by was never checked");
            }
            case 3 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    long now = player.level().getGameTime();
                    var pantagruel = CelestialBodies.PANTAGRUEL;
                    Vec3 center = pantagruel.center(now), toHole = Gargantua.ORIGIN.subtract(center).normalize(), side = toHole.cross(new Vec3(0, 1, 0)).normalize();
                    CosmosClientSmoke.lookTrue(player, center.add(side.scale(3 * pantagruel.halfSize())).subtract(toHole.scale(2 * pantagruel.halfSize())), Gargantua.ORIGIN);
                    flying(player);
                });
                if (ticks == 90) CosmosClientSmoke.capture("gargantua-from-pantagruel.png");
                if (ticks >= 120 && !CosmosClientSmoke.capturing()) go(RIM);
            }
            case RIM -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    Vec3 up = GargantuaHazards.DISK_UP, side = new Vec3(1, 0, 0).cross(up).normalize();
                    double out = 16 * Gargantua.HORIZON;
                    CosmosClientSmoke.lookTrue(player, Gargantua.ORIGIN.add(side.scale(out * Math.cos(Math.toRadians(15)))).add(up.scale(out * Math.sin(Math.toRadians(15)))), Gargantua.ORIGIN);
                    flying(player);
                });
                if (ticks == 90) CosmosClientSmoke.capture("gargantua-rim.png");
                if (ticks > 90 && holeAt == null && !CosmosClientSmoke.capturing()) holeAt = JupiterSmoke.onScreen(game, Gargantua.ORIGIN, 2.598 * Gargantua.HORIZON);
                if (ticks >= 120 && holeAt != null) {
                    BufferedImage image = JupiterSmoke.shot(game, "gargantua-rim.png");
                    if (image != null) {
                        int pairs = rimPosts(image, holeAt);
                        if (!pack && pairs >= 2) fail("gargantua-rim.png: thin dark posts stand on the disk's rim: " + pairs + " mirrored pairs");
                        holeAt = null;
                        go(rimOnly() ? 15 : 4);
                    }
                }
                CosmosClientSmoke.require(ticks < 400, "The shot of Gargantua's rim was never checked");
            }
            case 4 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    long now = player.level().getGameTime();
                    Vec3 mouth = CelestialBodies.WORMHOLE.center(now), toHole = Gargantua.ORIGIN.subtract(CelestialBodies.FAR_WORMHOLE.center(now)).normalize();
                    CosmosClientSmoke.lookTrue(player, mouth.subtract(toHole.scale(250_000 * GROWN)), mouth);
                    flying(player);
                });
                if (ticks == 140) CosmosClientSmoke.capture("wormhole-near.png");
                if (ticks == 141) WormholeSky.dumpFaces(game.gameDirectory.toPath().resolve("screenshots"), "faces-near");
                if (ticks > 140 && holeAt == null && !CosmosClientSmoke.capturing()) holeAt = JupiterSmoke.onScreen(game, CelestialBodies.WORMHOLE.center(time), Gargantua.MOUTH_RADIUS);
                if (ticks >= 170 && holeAt != null) {
                    BufferedImage image = JupiterSmoke.shot(game, "wormhole-near.png");
                    if (image != null) {
                        double inside = brightest(image, holeAt, 0.8), ring = JupiterSmoke.mean(image, holeAt, holeAt[2] * 0.9);
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: wormhole-near.png: the mouth %.0f px in radius at %.0f, %.0f; inside it the brightest %.1f of 255, on the whole %.1f",
                                holeAt[2], holeAt[0], holeAt[1], inside, ring));
                        if (!pack && !(holeAt[2] > 20)) fail("from 8.3 of its radii the near mouth must be seen some tens of pixels wide: " + holeAt[2]);
                        if (!pack && !(inside > 90)) fail("in the near mouth the far side's sky must show, Gargantua's light bright in it: the brightest " + inside);
                        holeAt = null;
                        next();
                    }
                }
                CosmosClientSmoke.require(ticks < 500, "The shot of the near mouth was never checked");
            }
            case 5 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    long now = player.level().getGameTime();
                    Vec3 mouth = CelestialBodies.FAR_WORMHOLE.center(now), out = mouth.subtract(Gargantua.ORIGIN).normalize();
                    Vec3 side = out.cross(new Vec3(0, 1, 0)).normalize();
                    CosmosClientSmoke.lookTrue(player, mouth.add(side.scale(220_000 * GROWN)).add(out.scale(120_000 * GROWN)), mouth);
                    flying(player);
                });
                if (ticks == 140) CosmosClientSmoke.capture("wormhole-far.png");
                if (ticks == 141) WormholeSky.dumpFaces(game.gameDirectory.toPath().resolve("screenshots"), "faces-far");
                if (ticks >= 170 && !CosmosClientSmoke.capturing()) next();
            }
            case 6 -> {
                if (ticks == 1) {
                    decked = false;
                    pipelinesWaited = 0;
                    Vec3 toHole = Gargantua.ORIGIN.subtract(CelestialBodies.FAR_WORMHOLE.center(time));
                    inFrom = new Vec3(-toHole.x, 0, -toHole.z).normalize();
                }
                if (!decked && RescaleSmoke.deckRound(game, ticks, CelestialBodies.WORMHOLE, deckOut(inFrom), inFrom)) decked = true;
                if (decked && !HeldWorlds.pipelinesBuilt() && pipelinesWaited < 1200) pipelinesWaited++;
                else if (decked) {
                    System.out.println("COSMOS_SMOKE: gargantua: waited " + pipelinesWaited + " ticks on the deck for the held worlds' pipelines"
                            + (HeldWorlds.pipelinesBuilt() ? "" : " (still not all built)")
                            + (SableCrew.aboard(game.player) ? ", on the deck" : ", NOT on the deck"));
                    ridesBefore = ThroatRide.rides;
                    transitsBefore = WormholeTransit.transits;
                    shiftsBefore = SpaceShiftClient.shifts;
                    traced = 0;
                    lastWhy = "";
                    CosmosClientSmoke.server(player -> {
                        RescaleSmoke.push(player, inFrom.scale(-IN_AT));
                        told = String.format(Locale.ROOT, "sent in from %.0f blocks out (%s)", SpaceFrame.toTrue(player.position(), player.level().getGameTime())
                                .distanceTo(CelestialBodies.WORMHOLE.center(player.level().getGameTime())), SpaceFrame.at(player.position()).id());
                    });
                    next();
                }
            }
            case 7 -> {
                if (ticks == 5) System.out.println("COSMOS_SMOKE: gargantua: the craft " + told);
                watchDeck(game);
                if (ThroatRide.rides > ridesBefore && waited == 0) {
                    waited = ticks;
                    rideBegun("near");
                }
                if (waited > 0 && ticks == waited + (int) (20 * RIDE_SHOT)) CosmosClientSmoke.captureWithGui("throat-ride.png");
                if (waited > 0 && ticks > waited + 20 * ThroatRide.SECONDS + 20 && !ThroatRide.riding()) {
                    CosmosClientSmoke.server(player -> arrived(player, true));
                    waited = 0;
                    next();
                }
                CosmosClientSmoke.require(ticks < 1600, "The craft sent into the near mouth never went through: " + told);
            }
            case 8 -> {
                if (ticks == 10) CosmosClientSmoke.capture("through-gargantua.png");
                if (ticks > 10 && holeAt == null && !CosmosClientSmoke.capturing()) holeAt = JupiterSmoke.onScreen(game, Gargantua.ORIGIN, 2.598 * Gargantua.HORIZON);
                if (ticks >= 40 && holeAt != null) {
                    var target = game.getMainRenderTarget();
                    double offX = Math.abs(holeAt[0] - target.width / 2.0) / target.width, offY = Math.abs(holeAt[1] - target.height / 2.0) / target.height;
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: gargantua: after the ride Gargantua stands %.2f and %.2f of the screen from its middle", offX, offY));
                    if (!(offX < 0.15 && offY < 0.15)) fail("after the ride the camera must have been turned to face Gargantua: " + offX + ", " + offY);
                    if (looked(game, "through-gargantua.png", pack)) {
                        ridesBefore = ThroatRide.rides;
                        transitsBefore = WormholeTransit.transits;
                        shiftsBefore = SpaceShiftClient.shifts;
                        traced = 0;
                        lastWhy = "";
                        CosmosClientSmoke.server(player -> {
                            long now = player.level().getGameTime();
                            Vec3 at = SpaceFrame.toTrue(player.position(), now), mouth = CelestialBodies.FAR_WORMHOLE.center(now);
                            Vec3 going = CraftShift.velocity(player.serverLevel(), List.of(RescaleSmoke.craft()));
                            Vec3 wanted = mouth.subtract(at).normalize().scale(IN_AT);
                            RescaleSmoke.push(player, wanted.subtract(going));
                            told = String.format(Locale.ROOT, "sent back in from %.0f blocks out", at.distanceTo(mouth));
                        });
                        next();
                    }
                }
                CosmosClientSmoke.require(ticks < 400, "The shot after the ride was never checked");
            }
            case 9 -> {
                if (ticks == 5) System.out.println("COSMOS_SMOKE: gargantua: the craft " + told);
                watchDeck(game);
                if (ThroatRide.rides > ridesBefore && waited == 0) {
                    waited = ticks;
                    rideBegun("far");
                }
                if (waited > 0 && ticks > waited + 20 * ThroatRide.SECONDS + 20 && !ThroatRide.riding()) {
                    CosmosClientSmoke.server(player -> arrived(player, false));
                    waited = 0;
                    next();
                }
                CosmosClientSmoke.require(ticks < 2400, "The craft sent back into the far mouth never went through: " + told);
            }
            case 10 -> {
                if (ticks == 10) CosmosClientSmoke.capture("through-saturn.png");
                if (ticks >= 40 && !CosmosClientSmoke.capturing()) next();
            }
            case 11 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    clearDeck(player);
                    long now = player.level().getGameTime();
                    var pantagruel = CelestialBodies.PANTAGRUEL;
                    Vec3 toHole = Gargantua.ORIGIN.subtract(pantagruel.center(now)).normalize();
                    Vec3 under = pantagruel.surfacePosition(pantagruel.center(now).add(toHole.scale(pantagruel.halfSize() + 2_000)), 0, 100, now);
                    String command = String.format(Locale.ROOT, "cosmos tp pantagruel %.1f %.1f", under.x, under.z);
                    player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(2), command);
                    told = command;
                });
                if (ticks > 1 && CosmosClientSmoke.ready(CelestialBodies.PANTAGRUEL_DIMENSION) && waited == 0) waited = ticks;
                if (waited > 0 && ticks == waited + 100) {
                    double rate = SpaceTime.rate();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: gargantua: on Pantagruel (%s) at %s: the space clock runs %.2f times as fast as ever",
                            told, game.player.blockPosition().toShortString(), rate));
                    if (!(rate < 1.01)) fail("alone on Pantagruel the clock must run as anywhere (no slow time): the space clock runs " + rate + " times as fast");
                    lookAtGargantua(game);
                }
                if (waited > 0 && ticks == waited + 110) CosmosClientSmoke.captureWithGui("pantagruel-under-gargantua.png");
                if (waited > 0 && ticks >= waited + 140 && !CosmosClientSmoke.capturing()) { waited = 0; next(); }
                CosmosClientSmoke.require(ticks < 1200, "The player never came down on Pantagruel: " + told);
            }
            case 12 -> {
                if (ticks == 1) {
                    outlineLook = 0;
                    pairPhase = 0;
                    underChecked = false;
                    closeChecked = false;
                    seaChecked = false;
                    movedAt = 0;
                    ridesBefore = PantagruelWaves.caught;
                    CosmosClientSmoke.server(player -> {
                        long now = player.level().getGameTime();
                        var near = PantagruelWaves.nearest(player.getX(), player.getZ(), now);
                        int n = near.ahead() > 0 ? near.index() : near.index() + 1;
                        double crest = player.getX() - PantagruelWaves.aheadOf(n, player.getX(), now);
                        var level = player.serverLevel();
                        int sea = GargantuaLandforms.SEA_LEVEL;
                        int bx = Mth.floor(crest + 640), bz = Mth.floor(player.getZ());
                        var stone = Blocks.STONE.defaultBlockState();
                        var water = Blocks.WATER.defaultBlockState();
                        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                            level.setBlock(new BlockPos(bx + dx, sea - 2, bz + dz), stone, 3);
                            level.setBlock(new BlockPos(bx + dx, sea - 1, bz + dz), water, 3);
                            level.setBlock(new BlockPos(bx + dx, sea - 3, bz + 4 + dz), stone, 3);
                            level.setBlock(new BlockPos(bx + dx, sea - 2, bz + 4 + dz), water, 3);
                            level.setBlock(new BlockPos(bx + dx, sea - 1, bz + 4 + dz), water, 3);
                        }
                        footX = bx + 0.5;
                        footZ = bz + 0.5;
                        player.setGameMode(GameType.SURVIVAL);
                        player.setHealth(player.getMaxHealth());
                        player.teleportTo(level, footX, sea - 2, footZ + 4, Set.of(), 90, -10);
                        told = String.format(Locale.ROOT, "put %.0f blocks ahead of wave %d's crest, first on the deeper footing", footX - crest, n);
                    });
                }
                if (ticks == 5) System.out.println("COSMOS_SMOKE: gargantua: Pantagruel's wave: " + told);
                if (ticks >= 30 && !seaChecked && !CosmosClientSmoke.capturing()) {
                    if (pairPhase == 0) look(game, new Vec3(-1, 0, 0), -10);
                    var shots = shotsWithoutAndWith(game, true);
                    if (shots != null) {
                        try (var without = shots[0]; var flatShot = shots[1]; var with = shots[2]) {
                            checkFromTheSea(game, pairFlatFrame, without, flatShot, with, pack);
                        }
                        seaChecked = true;
                        movedAt = ticks;
                        CosmosClientSmoke.server(player -> player.teleportTo(player.serverLevel(), footX,
                                GargantuaLandforms.SEA_LEVEL - 1, footZ, Set.of(), 90, -10));
                    }
                }
                if (seaChecked && ticks >= movedAt + 3 && outlineLook < OUTLINE_YAWS.length) {
                    if (pairPhase == 0) look(game, new Vec3(Math.sin(Math.toRadians(-OUTLINE_YAWS[outlineLook])), 0, Math.cos(Math.toRadians(OUTLINE_YAWS[outlineLook]))), -10);
                    var shots = shotsWithoutAndWith(game, true);
                    if (shots != null) {
                        try (var without = shots[0]; var flatShot = shots[1]; var with = shots[2]) {
                            checkOutline(game, pairFlatFrame, without, flatShot, with,
                                    String.format(Locale.ROOT, "pantagruel-wave-outline-%.0f.png", OUTLINE_YAWS[outlineLook]), pack);
                        }
                        if (++outlineLook == OUTLINE_YAWS.length) look(game, new Vec3(-1, 0, 0), -10);
                    }
                }
                if (ticks == 170) CosmosClientSmoke.captureWithGui("pantagruel-wave-coming.png");
                if (ticks == 206 && waited == 0) look(game, new Vec3(-1, 0, 0), -32);
                if (ticks >= 208 && !closeChecked && waited == 0 && !CosmosClientSmoke.capturing()) {
                    var shots = shotsWithoutAndWith(game, true);
                    if (shots != null) {
                        try (var without = shots[0]; var flatShot = shots[1]; var with = shots[2]) {
                            checkOutline(game, pairFlatFrame, without, flatShot, with, "pantagruel-wave-close.png", pack);
                        }
                        closeChecked = true;
                    }
                }
                if (ticks == 228 && !closeChecked) fail("Pantagruel's wave close by: its shots were not taken before it came over the player");
                if (ticks == 228 && waited == 0) look(game, new Vec3(-1, 0, 0), -32);
                if (ticks == 230 && waited == 0) CosmosClientSmoke.capture("pantagruel-wave-face.png");
                if (PantagruelWaves.caught > ridesBefore && waited == 0) {
                    waited = ticks;
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: gargantua: caught by the wave %d ticks after being put in its way, health %.1f", ticks, game.player.getHealth()));
                }
                if (waited > 0 && ticks >= waited + 6 && !underChecked && !CosmosClientSmoke.capturing()) {
                    var shots = shotsWithoutAndWith(game, false);
                    if (shots != null) {
                        try (var without = shots[0]; var with = shots[1]) {
                            checkUnderwater(game, PantagruelWaveRenderer.lastFrame, without, with);
                        }
                        underChecked = true;
                    }
                }
                if (waited > 0 && ticks == waited + 30) CosmosClientSmoke.captureWithGui("pantagruel-wave-caught.png");
                if (waited > 0 && ticks == waited + 36) look(game, new Vec3(-1, 0, 0), -70);
                if (waited > 0 && ticks == waited + 38) CosmosClientSmoke.capture("pantagruel-wave-inside-up.png");
                if (waited > 0 && ticks == waited + 60) {
                    double y = game.player.getY();
                    float health = game.player.getHealth();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: gargantua: three seconds in the wave: %.0f blocks over the sea, health %.1f", y - PantagruelWaves.SEA, health));
                    if (!(y > PantagruelWaves.SEA + 15)) fail("a wave must carry what it catches up its face: " + (y - PantagruelWaves.SEA) + " blocks over the sea");
                    if (!(health < game.player.getMaxHealth() - 4)) fail("a wave must hurt whom it catches: health " + health);
                    CosmosClientSmoke.server(player -> {
                        player.setGameMode(GameType.CREATIVE);
                        player.setHealth(player.getMaxHealth());
                    });
                    waited = 0;
                    if (waveOnly()) go(15);
                    else next();
                }
                CosmosClientSmoke.require(ticks < 900, "The wave never came over the player: " + told);
            }
            case 13, 14 -> {
                var planet = step == 13 ? CelestialBodies.THELEME : CelestialBodies.PANURGE;
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    long now = player.level().getGameTime();
                    Vec3 toHole = Gargantua.ORIGIN.subtract(planet.center(now)).normalize();
                    Vec3 under = planet.surfacePosition(planet.center(now).add(toHole.scale(planet.halfSize() + 2_000)), 0, 100, now);
                    String command = String.format(Locale.ROOT, "cosmos tp %s %.1f %.1f", planet.id(), under.x, under.z);
                    player.server.getCommands().performPrefixedCommand(player.createCommandSourceStack().withPermission(2), command);
                    told = command;
                });
                if (ticks > 1 && CosmosClientSmoke.ready(planet.surfaceDimension()) && waited == 0) waited = ticks;
                if (waited > 0 && ticks == waited + 100) {
                    if (step == 13 && !Suit.breathable(planet.surfaceDimension())) fail("Thélème's air must be breathable");
                    if (step == 14 && Suit.breathable(planet.surfaceDimension())) fail("Panurge's air must not be breathable");
                    lookAtGargantua(game);
                    game.player.setXRot(Math.max(-35, game.player.getXRot()));
                }
                if (waited > 0 && ticks == waited + 110) CosmosClientSmoke.capture(planet.id() + "-ground.png");
                if (waited > 0 && ticks >= waited + 140 && !CosmosClientSmoke.capturing()) {
                    System.out.println("COSMOS_SMOKE: gargantua: on " + planet.id() + " (" + told + ") at " + game.player.blockPosition().toShortString());
                    waited = 0;
                    next();
                }
                CosmosClientSmoke.require(ticks < 1200, "The player never came down on " + planet.id() + ": " + told);
            }
            case 15 -> {
                System.out.println("COSMOS_SMOKE: gargantua: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
                CosmosClientSmoke.require(FAILURES.isEmpty(), "Gargantua: " + String.join("; ", FAILURES));
                return true;
            }
            case 100 -> {
                if (ticks == 1) {
                    Vec3 toHole = Gargantua.ORIGIN.subtract(CelestialBodies.FAR_WORMHOLE.center(time));
                    inFrom = new Vec3(-toHole.x, 0, -toHole.z).normalize();
                }
                if (RescaleSmoke.deckRound(game, ticks, CelestialBodies.WORMHOLE, deckOut(inFrom), inFrom)) next();
            }
            case 101 -> {
                if (ticks == 1) {
                    game.options.hideGui = true;
                    game.options.setCameraType(CameraType.FIRST_PERSON);
                }
                if (ticks <= 30) look(game, inFrom.scale(-1), 6);
                if (ticks == 30) {
                    FrameGrabber.start(game, PlanetShape.round() ? "throat-ride-round" : "throat-ride-cube", 1280);
                    ridesBefore = ThroatRide.rides;
                    transitsBefore = WormholeTransit.transits;
                    waited = 0;
                    rideEnded = 0;
                    CosmosClientSmoke.server(player -> RescaleSmoke.push(player, inFrom.scale(-IN_AT)));
                    next();
                }
            }
            case 102 -> {
                if (ThroatRide.rides > ridesBefore && waited == 0) {
                    waited = ticks;
                    rideBegun("near");
                }
                if (waited > 0 && rideEnded == 0 && !ThroatRide.riding()) rideEnded = ticks;
                if (rideEnded > 0 && ticks == rideEnded + 80) {
                    int frames = FrameGrabber.stop();
                    game.options.hideGui = false;
                    if (frames < 300) fail("the clip took too few frames: " + frames);
                    CosmosClientSmoke.server(player -> arrived(player, true));
                    next();
                }
                CosmosClientSmoke.require(ticks < 1600, "The craft sent into the near mouth never went through (the clip)");
            }
            case 103 -> {
                if (ticks < 10) return false;
                System.out.println("COSMOS_SMOKE: gargantua: the clip: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
                CosmosClientSmoke.require(FAILURES.isEmpty(), "Gargantua's clip: " + String.join("; ", FAILURES));
                return true;
            }
            default -> { return true; }
        }
        return false;
    }

    private static void arrived(ServerPlayer player, boolean byGargantua) {
        long now = player.level().getGameTime();
        var mouth = byGargantua ? CelestialBodies.FAR_WORMHOLE : CelestialBodies.WORMHOLE;
        Vec3 at = SpaceFrame.toTrue(player.position(), now), middle = mouth.center(now);
        Vec3 local = CraftShift.velocity(player.serverLevel(), List.of(RescaleSmoke.craft()));
        Vec3 going = SpaceFrame.at(player.position()).trueVelocity(local, now).subtract(mouth.orbitalVelocity(now).scale(20));
        double out = at.distanceTo(middle), speed = going.length(), away = going.dot(at.subtract(middle).normalize());
        boolean aboard = CraftShift.aboard(player) != null;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: gargantua: out of the %s mouth: %.0f blocks from its middle, in the %s's system (%s's square), going %.0f blocks a second against it (%.0f away from it), %s; %d transit(s) on the server",
                byGargantua ? "far" : "near", out, StarSystem.of(at).starName(), SpaceFrame.at(player.position()).id(), speed, away, aboard ? "on the deck" : "NOT on the deck", WormholeTransit.transits));
        if (StarSystem.of(at) != (byGargantua ? StarSystem.GARGANTUA : StarSystem.SOL)) fail("through the wormhole the player must be in " + (byGargantua ? "Gargantua's" : "the Solar") + " system");
        if (!(out > Gargantua.MOUTH_RADIUS && out < Gargantua.MOUTH_RADIUS + 90_000)) fail("through the wormhole the player must come out by the other mouth: " + out + " blocks from its middle");
        if (!(Math.abs(speed - IN_AT) < 0.1 * IN_AT && away > 0.9 * speed)) fail("through the wormhole the craft must go on away from the mouth as fast as it went in: " + speed + ", " + away + " of it away");
        if (!aboard) fail("through the wormhole the player must still be on the deck");
        if (SpaceFrame.at(player.position()) != SpaceFrame.of(mouth)) fail("by the " + (byGargantua ? "far" : "near") + " mouth the player must be in its square of space: " + SpaceFrame.at(player.position()).id());
    }

    private static void watchDeck(Minecraft game) {
        boolean shifted = SpaceShiftClient.shifts != shiftsBefore;
        if (shifted) traced++;
        String why = SableCrew.why;
        if ((shifted && traced <= 10) || !why.equals(lastWhy)) {
            trace(game, ticks);
            lastWhy = why;
        }
    }

    private static void trace(Minecraft game, int n) {
        var player = game.player;
        var id = RescaleSmoke.craft();
        Vec3 craftAt = null;
        if (id != null && SubLevelContainer.getContainer(game.level) instanceof ClientSubLevelContainer crafts
                && crafts.getSubLevel(id) instanceof ClientSubLevel craft) {
            var at = craft.logicalPose().position();
            craftAt = new Vec3(at.x(), at.y(), at.z());
        }
        boolean chunk = game.level.getChunkSource().hasChunk(player.getBlockX() >> 4, player.getBlockZ() >> 4);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: gargantua trace %d (game): player at %s going %s; craft %s (%s blocks off); deck: %s; held %s; chunk here %s; flying %s",
                n, short3(player.position()), short3(player.getDeltaMovement().scale(20)), craftAt == null ? "NOT in this game" : short3(craftAt),
                craftAt == null ? "-" : String.format(Locale.ROOT, "%.1f", craftAt.distanceTo(player.position())),
                SableCrew.why, SableCrew.heldCraft() != null, chunk, player.getAbilities().flying));
        CosmosClientSmoke.server(server -> {
            var space = server.serverLevel();
            Vec3 at = null;
            boolean tracking = false;
            if (id != null && SubLevelContainer.getContainer(space) != null
                    && SubLevelContainer.getContainer(space).getSubLevel(id) instanceof ServerSubLevel craft) {
                var pose = craft.logicalPose().position();
                at = new Vec3(pose.x(), pose.y(), pose.z());
                tracking = craft.getTrackingPlayers().contains(server.getUUID());
            }
            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: gargantua trace %d (server): player at %s; craft %s (%s blocks off), sent to the player %s; deck told %s; aboard %s; Sable has them on %s",
                    n, short3(server.position()), at == null ? "gone" : short3(at), at == null ? "-" : String.format(Locale.ROOT, "%.1f", at.distanceTo(server.position())),
                    tracking, DeckSpot.craft(server) != null, CraftShift.aboard(server) != null,
                    SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(server) != null));
        });
    }
    private static String short3(Vec3 v) { return String.format(Locale.ROOT, "(%.1f, %.1f, %.1f)", v.x, v.y, v.z); }

    private static boolean looked(Minecraft game, String file, boolean pack) {
        BufferedImage image = JupiterSmoke.shot(game, file);
        if (image == null) return false;
        double r = holeAt[2];
        double shadow = JupiterSmoke.mean(image, new double[] {holeAt[0], holeAt[1] - 0.55 * r}, 0.18 * r);
        double light = 0;
        for (int k = 0; k < 24; k++) {
            double a = 2 * Math.PI * k / 24;
            light = Math.max(light, JupiterSmoke.mean(image, new double[] {holeAt[0] + 1.25 * r * Math.cos(a), holeAt[1] + 1.25 * r * Math.sin(a)}, 0.06 * r));
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: %s: Gargantua's shadow %.0f px in radius at %.0f, %.0f: inside it %.1f of 255, the light round it at its brightest %.1f",
                file, r, holeAt[0], holeAt[1], shadow, light));
        if (!pack) {
            if (!(r > 15)) fail(file + ": Gargantua's shadow must be seen wide: " + r + " px");
            if (!(shadow < 30)) fail(file + ": Gargantua's shadow must be black: " + shadow);
            if (!(light > 120)) fail(file + ": the light round Gargantua's shadow must be bright: " + light);
        }
        holeAt = null;
        return true;
    }

    private static double brightest(BufferedImage image, double[] at, double share) {
        double best = 0, r = at[2] * share;
        for (int i = 0; i < 49; i++) {
            double x = at[0] + r * ((i % 7) / 3.0 - 1), y = at[1] + r * ((i / 7) / 3.0 - 1);
            if (Math.hypot(x - at[0], y - at[1]) > r) continue;
            best = Math.max(best, JupiterSmoke.mean(image, new double[] {x, y}, Math.max(1.5, r / 10)));
        }
        return best;
    }

    private static void clearDeck(ServerPlayer player) {
        var id = RescaleSmoke.craft();
        var space = player.server.getLevel(CelestialBodies.SPACE);
        var crafts = id == null || space == null ? null : SubLevelContainer.getContainer(space);
        if (crafts == null) return;
        for (var sub : crafts.getAllSubLevels()) {
            if (sub.isRemoved() || !sub.getUniqueId().equals(id) || !(sub instanceof ServerSubLevel craft)) continue;
            var bounds = craft.getPlot().getBoundingBox();
            if (bounds == null) continue;
            var pos = new BlockPos.MutableBlockPos();
            for (int x = bounds.minX(); x <= bounds.maxX(); x++) for (int y = bounds.minY(); y <= bounds.maxY(); y++) for (int z = bounds.minZ(); z <= bounds.maxZ(); z++)
                craft.getLevel().setBlock(pos.set(x, y, z).immutable(), Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            System.out.println("COSMOS_SMOKE: gargantua: the deck left in space taken away");
        }
    }

    private static void lookAtGargantua(Minecraft game) {
        var scene = SpaceScene.from(game.level, game.gameRenderer.getMainCamera(), 0);
        Vec3 way = scene.directionToLocal(scene.sunDirection());
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)), pitch = (float) -Math.toDegrees(Math.asin(Math.clamp(way.y, -1, 1)));
        game.player.setYRot(yaw);
        game.player.setXRot(pitch);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: gargantua: Gargantua stands %.1f degrees over the horizon here", -pitch));
    }

    static boolean walks() { return step >= 6 && step <= 10 || step == 12 || step >= 100 && step <= 102; }
    private static void rideBegun(String mouth) {
        boolean before = WormholeTransit.transits == transitsBefore;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: gargantua: into the %s mouth %d ticks after being sent in: the ride down the throat begun, %s",
                mouth, ticks, before ? "the move across still to come" : "the move across already made"));
        if (!before) fail("going into the " + mouth + " mouth, the ride down the throat must begin before the move across is made");
    }

    private static boolean clipOnly() { return System.getProperty("beyondthecosmos.smoke.only", "").startsWith("throatclip"); }
    private static boolean rimOnly() { return System.getProperty("beyondthecosmos.smoke.only", "").startsWith("gargantuarim"); }
    private static boolean waveOnly() { return System.getProperty("beyondthecosmos.smoke.only", "").startsWith("pantagruelwave"); }

    static int rimPosts(BufferedImage image, double[] hole) {
        int w = image.getWidth(), h = image.getHeight();
        double[] light = new double[w * h];
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int rgb = image.getRGB(x, y);
            light[y * w + x] = (((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255)) / 3.0;
        }
        int reach = Math.max(4, Math.round(w / 160f)), tall = Math.max(4, Math.round(h / 120f));
        List<int[]> runs = new ArrayList<>();
        for (int x = reach; x < w - reach; x++) {
            int start = -1;
            for (int y = 0; y <= h; y++) {
                boolean dark = false;
                if (y < h) {
                    double left = 0, right = 0, here = light[y * w + x];
                    for (int k = 1; k <= reach; k++) { left = Math.max(left, light[y * w + x - k]); right = Math.max(right, light[y * w + x + k]); }
                    double sides = Math.min(left, right);
                    dark = sides > 30 && here < 0.5 * sides && sides - here > 15;
                }
                if (dark && start < 0) start = y;
                if (!dark && start >= 0) { if (y - start >= tall) runs.add(new int[] {x, start, y - 1}); start = -1; }
            }
        }
        List<int[]> posts = new ArrayList<>();
        for (int[] run : runs) {
            int[] into = null;
            for (int[] post : posts) if (run[0] - post[1] <= 2 && run[0] >= post[0] - 2 && run[1] <= post[3] && run[2] >= post[2]) { into = post; break; }
            if (into == null) posts.add(new int[] {run[0], run[0], run[1], run[2]});
            else { into[0] = Math.min(into[0], run[0]); into[1] = Math.max(into[1], run[0]); into[2] = Math.min(into[2], run[1]); into[3] = Math.max(into[3], run[2]); }
        }
        List<int[]> narrow = new ArrayList<>();
        for (int[] post : posts) {
            int wide = post[1] - post[0] + 1, high = post[3] - post[2] + 1;
            if (wide > 2 * reach || high < 1.5 * wide) continue;
            if (Math.hypot((post[0] + post[1]) / 2.0 - hole[0], (post[2] + post[3]) / 2.0 - hole[1]) < 2.2 * hole[2]) continue;
            narrow.add(post);
        }
        int pairs = 0;
        double slackX = Math.max(4, w / 300.0), slackY = Math.max(4, h / 200.0);
        StringBuilder where = new StringBuilder();
        for (int[] one : narrow) {
            double middle = (one[0] + one[1]) / 2.0;
            if (middle >= hole[0]) continue;
            for (int[] other : narrow) {
                double mirrored = (other[0] + other[1]) / 2.0;
                if (mirrored <= hole[0] || Math.abs((middle + mirrored) / 2 - hole[0]) > slackX || Math.abs(one[2] - other[2]) > slackY || Math.abs(one[3] - other[3]) > slackY) continue;
                pairs++;
                if (where.length() < 400) where.append(String.format(Locale.ROOT, " (%d and %d, %d down, %d high)", one[0], other[0], one[2], one[3] - one[2] + 1));
                break;
            }
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: gargantua-rim.png: the hole's shadow %.0f px in radius at %.0f, %.0f; %d narrow dark posts on the disk, %d mirrored pairs%s",
                hole[2], hole[0], hole[1], narrow.size(), pairs, pairs > 0 ? ":" + where : ""));
        return pairs;
    }

    private static NativeImage[] shotsWithoutAndWith(Minecraft game, boolean flat) {
        switch (pairPhase) {
            case 0 -> {
                game.options.hideGui = true;
                PantagruelWaveRenderer.hidden = true;
                PantagruelWaveRenderer.sprayShown = false;
                pairFrames = CosmosClientSmoke.framesDrawn();
                pairPhase = 1;
            }
            case 1 -> {
                if (CosmosClientSmoke.framesDrawn() > pairFrames + 1) {
                    pairWithout = Screenshot.takeScreenshot(game.getMainRenderTarget());
                    PantagruelWaveRenderer.hidden = false;
                    PantagruelWaveRenderer.flat = flat;
                    pairFrames = CosmosClientSmoke.framesDrawn();
                    pairPhase = flat ? 2 : 3;
                }
            }
            case 2 -> {
                if (CosmosClientSmoke.framesDrawn() > pairFrames + 1) {
                    pairFlat = Screenshot.takeScreenshot(game.getMainRenderTarget());
                    pairFlatFrame = PantagruelWaveRenderer.lastFrame;
                    PantagruelWaveRenderer.flat = false;
                    pairFrames = CosmosClientSmoke.framesDrawn();
                    pairPhase = 3;
                }
            }
            default -> {
                if (CosmosClientSmoke.framesDrawn() > pairFrames + 1) {
                    var with = Screenshot.takeScreenshot(game.getMainRenderTarget());
                    var without = pairWithout;
                    var flatShot = pairFlat;
                    pairWithout = null;
                    pairFlat = null;
                    pairPhase = 0;
                    game.options.hideGui = false;
                    PantagruelWaveRenderer.sprayShown = true;
                    return flatShot != null ? new NativeImage[] {without, flatShot, with}
                            : new NativeImage[] {without, with};
                }
            }
        }
        return null;
    }

    private static void checkOutline(Minecraft game, PantagruelWaveRenderer.Frame frame, NativeImage without,
                                     NativeImage flat, NativeImage with, String name, boolean pack) {
        save(game, with, name);
        int w = flat.getWidth(), h = flat.getHeight();
        if (frame == null || frame.waves() == 0 || frame.within() || frame.width() != w || frame.height() != h || without.getWidth() != w || without.getHeight() != h) {
            fail("Pantagruel's wave in " + name + ": no frame of it drawn from the air to hold the shot to (" + frame + ")");
            return;
        }
        int[] rows = waveRows(frame);
        int expected = rows[0], bottom = rows[1];
        double ahead = PantagruelWaves.nearest(frame.eye().x, frame.eye().z, frame.time()).ahead();
        double eyeOver = frame.eye().y - (PantagruelWaves.SEA - 1.0 / 9);
        if (expected < 0) {
            fail(String.format(Locale.ROOT, "Pantagruel's wave in %s, %.0f blocks ahead of its crest: no ray down the middle of the screen meets it", name, ahead));
            return;
        }
        int column = w / 2;
        double[] diff = new double[h];
        boolean[] magenta = new boolean[h];
        for (int y = 0; y < h; y++) {
            double sum = 0;
            int hits = 0;
            for (int dx = -1; dx <= 1; dx++) {
                int p = flat.getPixelRGBA(column + dx, y);
                sum += Math.abs(brightness(p) - brightness(without.getPixelRGBA(column + dx, y)));
                int r = p & 255, g = (p >> 8) & 255, b = (p >> 16) & 255;
                if (r - g > 100 && b - g > 100) hits++;
            }
            diff[y] = sum / 3;
            magenta[y] = hits >= 2;
        }
        int band = Math.max(8, h / 20), gap = Math.max(4, h / 120);
        var groundSeen = new StringBuilder();
        boolean[] hidden = hiddenByGround(game, frame, expected, bottom, groundSeen);
        int hiddenRows = 0;
        for (boolean b : hidden) if (b) hiddenRows++;
        double above = median(diff, expected - gap - band, expected - gap);
        int belowRows = 0, belowMagenta = 0;
        for (int y = Math.max(0, expected + gap); y < Math.min(h, expected + gap + band); y++) {
            if (hidden[y]) continue;
            belowRows++;
            if (magenta[y]) belowMagenta++;
        }
        double below = belowRows == 0 ? 0 : 100.0 * belowMagenta / belowRows;
        int seen = -1;
        for (int y = Math.max(0, expected - 4 * band); y < h - 2; y++) if (magenta[y] && magenta[y + 1] && magenta[y + 2]) { seen = y; break; }
        int shown = 0, counted = 0, run = 0, longest = 0, longestFrom = -1, rowsDown = 0;
        for (int y = expected + gap; y <= bottom; y++) {
            rowsDown++;
            if (hidden[y]) { run = 0; continue; }
            counted++;
            if (magenta[y]) { shown++; run = 0; continue; }
            if (++run > longest) { longest = run; longestFrom = y - run + 1; }
        }
        double share = counted == 0 ? 1 : (double) shown / counted;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: gargantua: Pantagruel's wave, the eye %.0f blocks ahead of its crest and %.2f over the sea (at %.1f %.2f %.1f): down the middle of %s its rays meet its water from row %d of %d, the flat shot shows it from row %d; over that row it differs from the shot without it by %.1f, under it %.0f%% of %d rows are its; down to row %d (the last where it stands %.0f blocks over the sea) %.1f%% of the rows show it%s%s",
                ahead, eyeOver, frame.eye().x, frame.eye().y, frame.eye().z, name, expected, h, seen, above, below, belowRows, bottom, FULL, 100 * share,
                longest > 0 ? String.format(Locale.ROOT, ", the longest run not showing it %d rows from row %d", longest, longestFrom) : "",
                hiddenRows > 0 ? String.format(Locale.ROOT, "; %d rows hidden by ground (%s)", hiddenRows, groundSeen) : ""));
        if (rowsDown > 0 && counted < rowsDown / 2) fail(String.format(Locale.ROOT, "Pantagruel's wave in %s: ground hides %d of its %d rows from the test's spot (%s); the spot must look at the wave over open sea",
                name, rowsDown - counted, rowsDown, groundSeen));
        if (!pack && !(above < 8)) fail(String.format(Locale.ROOT, "Pantagruel's wave in %s must stand where its rays meet it: over its outline (row %d) the shot differs by %.1f from one without it", name, expected, above));
        if (!(below > 90)) fail(String.format(Locale.ROOT, "Pantagruel's wave in %s must stand where its rays meet it: under its outline (row %d) only %.0f%% of %d rows are its", name, expected, below, belowRows));
        if (!pack && !(longest <= Math.max(3, h / 150))) fail(String.format(Locale.ROOT, "Pantagruel's wave in %s must be drawn wherever its rays meet it: %d rows from row %d (above row %d, the last where it stands %.0f blocks over the sea) do not show it",
                name, longest, longestFrom, bottom, FULL));
    }
    private static void checkFromTheSea(Minecraft game, PantagruelWaveRenderer.Frame frame, NativeImage without,
                                        NativeImage flat, NativeImage with, boolean pack) {
        save(game, with, "pantagruel-wave-from-the-sea.png");
        int w = flat.getWidth(), h = flat.getHeight();
        if (frame == null || frame.within() || frame.width() != w || frame.height() != h || without.getWidth() != w || without.getHeight() != h) {
            fail("Pantagruel's wave from under the sea's surface: no frame of it drawn from outside its water to hold the shot to (" + frame + ")");
            return;
        }
        int[] rows = waveRows(frame);
        double ahead = PantagruelWaves.nearest(frame.eye().x, frame.eye().z, frame.time()).ahead();
        double eyeOver = frame.eye().y - (PantagruelWaves.SEA - 1.0 / 9);
        if (rows[0] < 0) {
            fail(String.format(Locale.ROOT, "Pantagruel's wave from under the sea's surface, %.0f blocks ahead of its crest: no ray down the middle of the screen meets it", ahead));
            return;
        }
        int column = w / 2, band = Math.max(8, h / 20), gap = Math.max(4, h / 120);
        double[] off = new double[h];
        for (int y = 0; y < h; y++) off[y] = colourOff(flat.getPixelRGBA(column, y), without.getPixelRGBA(column, y));
        double over = median(off, rows[0] - gap - band, rows[0] - gap);
        var groundSeen = new StringBuilder();
        boolean[] hidden = hiddenByGround(game, frame, rows[0] + gap, rows[1], groundSeen);
        int counted = 0, shown = 0, hiddenRows = 0;
        for (int y = rows[0] + gap; y <= rows[1] && y < h; y++) {
            if (hidden[y]) { hiddenRows++; continue; }
            counted++;
            if (off[y] > 30) shown++;
        }
        double share = counted == 0 ? 0 : 100.0 * shown / counted;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: gargantua: Pantagruel's wave from under the sea's surface, the eye %.0f blocks ahead of its crest and %.2f over the sea (at %.1f %.2f %.1f): down the middle its rays meet its water from row %d to row %d of %d (where it stands %.0f blocks over the sea); the flat shot changed from the shot without it in %.1f%% of %d rows under the first, by %.1f over it%s (pantagruel-wave-from-the-sea.png)",
                ahead, eyeOver, frame.eye().x, frame.eye().y, frame.eye().z, rows[0], rows[1], h, FULL, share, counted, over,
                hiddenRows > 0 ? String.format(Locale.ROOT, "; %d rows hidden by ground (%s)", hiddenRows, groundSeen) : ""));
        if (!(share >= 90)) fail(String.format(Locale.ROOT, "Pantagruel's wave seen from under the sea's surface must show through it wherever its rays meet it: only %.1f%% of %d rows from row %d", share, counted, rows[0] + gap));
        if (!pack && !(over < 30)) fail(String.format(Locale.ROOT, "Pantagruel's wave seen from under the sea's surface must stand where its rays meet it: over its outline (row %d) the flat shot is changed by %.1f", rows[0], over));
    }
    private static int colourOff(int p, int q) {
        return Math.abs((p & 255) - (q & 255)) + Math.abs(((p >> 8) & 255) - ((q >> 8) & 255)) + Math.abs(((p >> 16) & 255) - ((q >> 16) & 255));
    }
    private static final double FULL = 3;

    static int[] waveRows(PantagruelWaveRenderer.Frame frame) {
        int first = -1, last = -1;
        for (int row = 0; row < frame.height(); row++) {
            Vec3[] ray = rowRay(frame, row);
            double met = waveMet(frame, ray[0], ray[1])[0];
            if (met >= 0 && first < 0) first = row;
            if (met >= FULL) last = row;
        }
        return new int[] {first, last};
    }
    private static Vec3[] rowRay(PantagruelWaveRenderer.Frame frame, int row) {
        float x = (float) (2.0 * (frame.width() / 2 + 0.5) / frame.width() - 1);
        float y = (float) (1 - 2.0 * (row + 0.5) / frame.height());
        var near = frame.inverse().transform(new Vector4f(x, y, -1, 1));
        var far = frame.inverse().transform(new Vector4f(x, y, 1, 1));
        Vec3 origin = new Vec3(near.x / near.w, near.y / near.w, near.z / near.w);
        return new Vec3[] {origin, new Vec3(far.x / far.w, far.y / far.w, far.z / far.w).subtract(origin).normalize()};
    }
    private static boolean[] hiddenByGround(Minecraft game, PantagruelWaveRenderer.Frame frame, int from, int to, StringBuilder first) {
        boolean[] hidden = new boolean[frame.height()];
        for (int row = Math.max(0, from); row <= to && row < frame.height(); row++) {
            Vec3[] ray = rowRay(frame, row);
            double[] met = waveMet(frame, ray[0], ray[1]);
            if (met[0] < 0) continue;
            Vec3 start = frame.eye().add(ray[0]);
            var hit = game.level.clip(new ClipContext(start, start.add(ray[1].scale(met[1])),
                    ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, game.player));
            if (hit.getType() != HitResult.Type.BLOCK) continue;
            hidden[row] = true;
            if (first.isEmpty()) {
                var at = hit.getBlockPos();
                first.append(String.format(Locale.ROOT, "%s at %d %d %d, %.0f blocks off, first at row %d",
                        BuiltInRegistries.BLOCK.getKey(game.level.getBlockState(at).getBlock()),
                        at.getX(), at.getY(), at.getZ(), hit.getLocation().distanceTo(start), row));
            }
        }
        return hidden;
    }
    private static double[] waveMet(PantagruelWaveRenderer.Frame frame, Vec3 origin, Vec3 dir) {
        double seaTop = PantagruelWaves.SEA - 1.0 / 9 - frame.eye().y;
        var nearest = PantagruelWaves.nearest(frame.eye().x, frame.eye().z, frame.time());
        double met = -1, metAt = Double.MAX_VALUE;
        for (int k = -1; k <= 1; k++) {
            int n = nearest.index() + k;
            double eyeAhead = PantagruelWaves.aheadOf(n, frame.eye().x, frame.time());
            double tall = PantagruelWaves.heightAt(n, 0);
            double stride = 1;
            for (double t = 0.05; t < 7_500 && t < metAt; ) {
                Vec3 p = origin.add(dir.scale(t));
                if ((p.y < seaTop - 0.6 && dir.y <= 0) || (p.y > seaTop + tall + 1 && dir.y >= 0) || Math.hypot(p.x, p.z) > 4_500) break;
                double h = PantagruelWaves.heightAt(n, eyeAhead + p.x);
                double over = p.y - seaTop - h;
                if (over < 0 && h > 0.5 && p.y > seaTop - 0.6) { met = h; metAt = t; break; }
                double least = 0.0005 * t + 0.01;
                stride = Math.max(safeStep(n, eyeAhead + origin.x, dir, t, over, Math.max(2 * stride, least)), least);
                t += stride;
            }
        }
        return new double[] {met, met < 0 ? -1 : metAt};
    }
    private static double safeStep(int n, double a0, Vec3 dir, double t, double f, double want) {
        double a1 = a0 + dir.x * t, a2 = a1 + dir.x * want, side = f >= 0 ? 1 : -1;
        double closing = riseAlong(n, side * dir.x, Math.min(a1, a2), Math.max(a1, a2)) - side * dir.y;
        return closing <= 1e-9 ? want : Math.min(want, Math.abs(f) / closing);
    }
    private static double riseAlong(int n, double dx, double a1, double a2) {
        if (dx < 0) {
            if (a2 > 0) return dx * waveSlope(n, Math.clamp(PantagruelWaves.AHEAD / Math.sqrt(2), Math.max(a1, 0), a2));
            return Math.max(dx * waveSlope(n, a1), dx * waveSlope(n, a2));
        }
        if (a1 < 0) return dx * waveSlope(n, Math.clamp(-PantagruelWaves.BEHIND / Math.sqrt(2), a1, Math.min(a2, 0)));
        return Math.max(dx * waveSlope(n, a1), dx * waveSlope(n, a2));
    }
    private static double waveSlope(int n, double ahead) {
        double w = ahead > 0 ? PantagruelWaves.AHEAD : PantagruelWaves.BEHIND;
        return -2 * ahead / (w * w) * PantagruelWaves.heightAt(n, ahead);
    }

    private static void checkUnderwater(Minecraft game, PantagruelWaveRenderer.Frame frame, NativeImage without,
                                        NativeImage with) {
        save(game, with, "pantagruel-wave-under.png");
        int w = with.getWidth(), h = with.getHeight();
        double r = 0, g = 0, b = 0, changed = 0;
        int count = 0;
        for (int y = h / 16; y < h; y += Math.max(1, h / 8)) for (int x = w / 16; x < w; x += Math.max(1, w / 8)) {
            int p = with.getPixelRGBA(x, y), q = without.getPixelRGBA(x, y);
            r += p & 255;
            g += (p >> 8) & 255;
            b += (p >> 16) & 255;
            changed += Math.abs(brightness(p) - brightness(q));
            count++;
        }
        r /= count; g /= count; b /= count; changed /= count;
        boolean within = frame != null && frame.within();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: gargantua: in the wave's water (the eye %s at the last tick): the view %s, its mean colour %.0f %.0f %.0f, %.1f off the same moment without the wave (pantagruel-wave-under.png)",
                PantagruelWaveRenderer.underwater() ? "in it" : "NOT in it", within ? "drawn from inside it" : "NOT drawn from inside it", r, g, b, changed));
        if (!within) fail("caught by the wave, the view must be drawn from inside its water");
        if (!(g > 1.15 * r && b > 1.1 * r)) fail(String.format(Locale.ROOT, "inside the wave the view must be the water's teal: its mean colour %.0f %.0f %.0f", r, g, b));
        if (!(changed > 15)) fail(String.format(Locale.ROOT, "inside the wave the view must be under water: it differs by only %.1f from the same moment without the wave", changed));
        int[] columns = {w / 4, w / 2, 3 * w / 4};
        double[][] down = new double[columns.length][h];
        for (int c = 0; c < columns.length; c++) for (int y = 0; y < h; y++) {
            double sum = 0;
            for (int dx = -4; dx <= 4; dx++) sum += brightness(with.getPixelRGBA(columns[c] + dx, y));
            down[c][y] = sum / 9;
        }
        int lineRow = -1;
        double lineStep = 0;
        for (int y = h / 30; y + 2 < h - h / 30; y++) {
            double least = Double.MAX_VALUE;
            double first = down[0][y + 2] - down[0][y];
            boolean same = first != 0;
            for (int c = 0; c < columns.length; c++) {
                double step = down[c][y + 2] - down[c][y];
                if (Math.signum(step) != Math.signum(first)) same = false;
                least = Math.min(least, Math.abs(step));
            }
            if (same && least > lineStep) { lineStep = least; lineRow = y + 1; }
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: gargantua: in the wave's water: the sharpest step straight across the view %.1f levels in two rows, at row %d of %d",
                lineStep, lineRow, h));
        if (lineStep > 8) fail(String.format(Locale.ROOT, "inside the wave no hard line may run straight across the view: a step of %.1f levels at row %d of %d (pantagruel-wave-under.png)",
                lineStep, lineRow, h));
    }

    private static double brightness(int pixel) { return ((pixel & 255) + ((pixel >> 8) & 255) + ((pixel >> 16) & 255)) / 3.0; }
    private static double median(double[] values, int from, int to) {
        from = Math.max(0, from);
        to = Math.min(values.length, to);
        if (to <= from) return Double.NaN;
        double[] part = Arrays.copyOfRange(values, from, to);
        Arrays.sort(part);
        return part[part.length / 2];
    }
    private static void save(Minecraft game, NativeImage image, String file) {
        try {
            var path = game.gameDirectory.toPath().resolve("screenshots").resolve(file);
            Files.createDirectories(path.getParent());
            image.writeToFile(path);
            CosmosClientSmoke.CAPTURES.incrementAndGet();
            System.out.println("COSMOS_SMOKE: captured " + file);
        } catch (IOException failed) {
            fail("could not save " + file + ": " + failed);
        }
    }

    private static void go(int to) { step = to; ticks = 0; System.out.println("COSMOS_SMOKE: gargantua step " + step); }
    private static final int RIM = 20;

    private static void look(Minecraft game, Vec3 way, float down) {
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z));
        game.player.setYRot(yaw);
        game.player.yRotO = yaw;
        game.player.setYHeadRot(yaw);
        game.player.yHeadRotO = yaw;
        game.player.setXRot(down);
        game.player.xRotO = down;
    }

    private static void flying(ServerPlayer player) {
        player.getAbilities().flying = true;
        player.onUpdateAbilities();
    }
    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: gargantua step " + step); }
    private static void fail(String what) {
        System.out.println("COSMOS_SMOKE: gargantua FAILED: " + what);
        synchronized (FAILURES) { FAILURES.add(what); }
    }

    private GargantuaSmoke() {}
}
