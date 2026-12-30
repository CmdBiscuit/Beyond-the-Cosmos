package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.client.map.MapWorld;
import com.beyondthecosmos.client.map.OrbitMapScreen;
import com.beyondthecosmos.client.space.GiantFlow;
import com.beyondthecosmos.client.space.GiantLook;
import com.beyondthecosmos.client.space.JupiterClouds;
import com.beyondthecosmos.client.space.JupiterLightning;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.SaturnRings;
import com.beyondthecosmos.client.space.SpaceCarry;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.Crush;
import com.beyondthecosmos.space.DeepSpace;
import com.beyondthecosmos.space.GiantWorld;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.JupiterWorld;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SaturnOrbit;
import com.beyondthecosmos.space.SpaceFrame;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

final class SaturnSmoke {
    private static int step, ticks, view;
    private static final List<String> FAILURES = new ArrayList<>();
    private static double[] globeAt;
    private static double[][][] marks;
    private static int flowFrames;
    private static int[] decksBefore = new int[3];
    private static volatile Vec3 cloudSpot, risingSpot, sinkingSpot;
    private static volatile double sunOverRings;
    private static double risingBy, sinkingBy;
    private static boolean ringsSeen;
    private static double ringMillis;
    private static int ringFrames;
    private static String shadowSearch = "";

    private static final double B_RING = 1.75, DIVISION = 1.99, A_RING = 2.13, C_RING = 1.42, INSIDE = 1.12, BEYOND = 2.62;

    static boolean tick(Minecraft game) throws Exception {
        ticks++;
        CosmosClientSmoke.done();
        var saturn = CelestialBodies.SATURN;
        boolean pack = CosmosClientSmoke.shaderPackRun();
        switch (step) {
            case 0 -> {
                if (ticks == 1) JupiterLightning.quiet(true);
                if (ticks > 20 && (!PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount())) next();
                CosmosClientSmoke.require(ticks < 3600, "The realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
            }
            case 1 -> {
                if (ticks == 1) CosmosClientSmoke.server(SaturnSmoke::sums);
                if (ticks > 5) next();
            }
            case 2 -> {
                if (ticks == 1) place(game, saturn, 7, 50, 1);
                if (ticks == 80) CosmosClientSmoke.capture("saturn-lit.png");
                if (ticks > 80 && marks == null && !CosmosClientSmoke.capturing()) {
                    marks = ringMarks(game, saturn);
                    globeAt = JupiterSmoke.onScreen(game, saturn.center(game.level.getGameTime()), saturn.halfSize());
                    ringsSeen = SaturnRings.drawn();
                }
                if (ticks >= 110) {
                    BufferedImage image = JupiterSmoke.shot(game, "saturn-lit.png");
                    if (image != null && marks != null) {
                        double disc = JupiterSmoke.mean(image, globeAt, globeAt[2] * 0.3);
                        double b = best(image, marks[0]), division = dim(image, marks[1]), a = best(image, marks[2]), c = best(image, marks[3]);
                        double inside = worst(image, marks[4]), beyond = worst(image, marks[5]), shadowed = worst(image, marks[6]), corner = broad(image, marks[7]);
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: saturn-lit.png: Saturn %.0f px in radius, its disc %.1f of 255; its rings %s: the B ring %.1f, the Cassini Division %.1f, the A ring %.1f, the C ring %.1f; inside them %.1f, beyond them %.1f, in the planet's shadow %.1f; a square ring's corner %.1f (%d, %d, %d, %d, %d, %d, %d, %d places looked at)",
                                globeAt[2], disc, ringsSeen ? "drawn" : "not drawn", b, division, a, c, inside, beyond, shadowed, corner,
                                marks[0].length, marks[1].length, marks[2].length, marks[3].length, marks[4].length, marks[5].length, marks[6].length, marks[7].length));
                        if (!pack) {
                            if (!ringsSeen) fail("Saturn's rings must be drawn from its sunlit side");
                            if (disc < 60) fail("Saturn must be drawn and lit from its sunlit side: " + disc);
                            if (b < 70) fail("from their sunlit side Saturn's B ring must be bright: " + b);
                            if (a < 45) fail("from their sunlit side Saturn's A ring must be bright: " + a);
                            if (!(division < 0.75 * b)) fail("the Cassini Division must be darker than the B ring: " + division + " against " + b);
                            if (!(c < 0.8 * b)) fail("the thin C ring must be dimmer than the B ring from the sunlit side: " + c + " against " + b);
                            if (inside > 8 || beyond > 8) fail("nothing may show inside Saturn's rings or beyond them: " + inside + ", " + beyond);
                            if (marks[6].length > 0 && shadowed > 8) fail("Saturn's shadow must fall black across its rings: " + shadowed);
                            if (marks[6].length == 0) fail("no place of the rings in Saturn's shadow was in view");
                            if (!PlanetShape.round() && corner < 45) fail("round a cube Saturn the rings are square: their corner must be lit: " + corner);
                            if (PlanetShape.round() && corner > 8) fail("round a round Saturn the rings are round: nothing where a square's corner would be: " + corner);
                        }
                        marks = null;
                        globeAt = null;
                        next();
                    }
                }
                CosmosClientSmoke.require(ticks < 400, "The shot of Saturn's sunlit side was never checked");
            }
            case 3 -> {
                if (ticks == 1) place(game, saturn, 5, 8, -0.35);
                if (ticks == 80) CosmosClientSmoke.capture("saturn-shadow.png");
                if (ticks > 80 && marks == null && !CosmosClientSmoke.capturing()) marks = shadowMarks(game, saturn);
                if (ticks >= 110) {
                    BufferedImage image = JupiterSmoke.shot(game, "saturn-shadow.png");
                    if (image != null && marks != null) {
                        if (marks[0].length == 0 || marks[1].length == 0) fail("no place under the rings' shadow and clear of it was found on Saturn's sunlit face (" + shadowSearch + ")");
                        else {
                            double under = JupiterSmoke.mean(image, marks[0][0], 3), clear = JupiterSmoke.mean(image, marks[1][0], 3);
                            System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: saturn-shadow.png: under the B ring's shadow %.1f of 255 (the rings let %.2f of the Sun through there), clear of the rings' shadow %.1f (%.2f)",
                                    under, marks[0][0][2], clear, marks[1][0][2]));
                            if (!pack && !(under < 0.6 * clear)) fail("the rings' shadow must lie dark on Saturn: " + under + " under it, " + clear + " clear of it");
                            if (!pack && clear < 60) fail("clear of the rings' shadow Saturn's sunlit face must be bright: " + clear);
                        }
                        marks = null;
                        next();
                    }
                }
                CosmosClientSmoke.require(ticks < 400, "The shot of the rings' shadow was never checked");
            }
            case 4 -> {
                if (ticks == 1) place(game, saturn, 7, 40, -1);
                if (ticks == 80) CosmosClientSmoke.capture("saturn-unlit.png");
                if (ticks > 80 && marks == null && !CosmosClientSmoke.capturing()) marks = ringMarks(game, saturn);
                if (ticks >= 110) {
                    BufferedImage image = JupiterSmoke.shot(game, "saturn-unlit.png");
                    if (image != null && marks != null) {
                        double b = best(image, marks[0]), c = best(image, marks[3]), division = best(image, marks[1]), beyond = worst(image, marks[5]);
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: saturn-unlit.png: from the side the Sun does not light: the B ring %.1f of 255, the C ring %.1f, the Cassini Division %.1f, beyond the rings %.1f", b, c, division, beyond));
                        if (!pack) {
                            if (!(c > 1.3 * b)) fail("from their unlit side the thin C ring must be brighter than the thick B ring: " + c + " against " + b);
                            if (c < 12) fail("from their unlit side light must come through the C ring: " + c);
                            if (beyond > 8) fail("nothing may show beyond Saturn's rings: " + beyond);
                        }
                        marks = null;
                        next();
                    }
                }
                CosmosClientSmoke.require(ticks < 400, "The shot of the rings' unlit side was never checked");
            }
            case 5 -> {
                if (ticks == 1) place(game, saturn, 5, 180, 0);
                if (ticks == 80) CosmosClientSmoke.capture("saturn-night.png");
                if (ticks > 80 && globeAt == null && !CosmosClientSmoke.capturing()) globeAt = JupiterSmoke.onScreen(game, saturn.center(game.level.getGameTime()), saturn.halfSize());
                if (ticks >= 110) {
                    BufferedImage image = JupiterSmoke.shot(game, "saturn-night.png");
                    if (image != null && globeAt != null) {
                        double night = JupiterSmoke.mean(image, globeAt, globeAt[2] * 0.25);
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: saturn-night.png: Saturn's night side %.2f of 255 in its middle", night));
                        if (!pack && night > 1.5) fail("Saturn's night side must be black: " + night);
                        globeAt = null;
                        next();
                    }
                }
                CosmosClientSmoke.require(ticks < 400, "The shot of Saturn's night side was never checked");
            }
            case 6 -> {
                if (ticks == 1) place(game, saturn, 3, 25, 0.5);
                if (ticks == 60) { flowFrames = GiantFlow.frames(); CosmosClientSmoke.capture("saturn-flow-a.png"); }
                if (ticks == 67) CosmosClientSmoke.capture("saturn-flow-b.png");
                if (ticks == 72 && !CosmosClientSmoke.capturing()) {
                    globeAt = JupiterSmoke.onScreen(game, saturn.center(game.level.getGameTime()), saturn.halfSize());
                    GiantFlow.ahead(GiantFlow.CYCLE / 4);
                }
                if (ticks == 76) CosmosClientSmoke.capture("saturn-flow-c.png");
                if (ticks >= 100) {
                    BufferedImage a = JupiterSmoke.shot(game, "saturn-flow-a.png"), b = JupiterSmoke.shot(game, "saturn-flow-b.png"), c = JupiterSmoke.shot(game, "saturn-flow-c.png");
                    if (a != null && b != null && c != null && globeAt != null) {
                        GiantFlow.ahead(0);
                        double still = JupiterSmoke.differ(a, b, globeAt, 0.5 * globeAt[2]), moved = JupiterSmoke.differ(b, c, globeAt, 0.5 * globeAt[2]);
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: saturn: its clouds drift: seven ticks apart the middle of its disc (%.0f px in radius) differs by %.3f of 255 a pixel; with the clouds' clock a quarter of a cycle on, by %.3f; %d draws of drifting clouds meanwhile",
                                globeAt[2], still, moved, GiantFlow.frames() - flowFrames));
                        if (GiantFlow.frames() - flowFrames < 20) fail("Saturn's clouds must be drawn drifting: " + (GiantFlow.frames() - flowFrames) + " draws");
                        if (!pack && !(moved > 0.12 && moved > 1.6 * still)) fail("Saturn's clouds must move with their clock: " + still + " still, " + moved + " moved on");
                        globeAt = null;
                        next();
                    }
                }
                CosmosClientSmoke.require(ticks < 400, "The shots of Saturn's drifting clouds were never checked");
            }
            case 7 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    long time = player.level().getGameTime();
                    var earth = CelestialBodies.EARTH;
                    Vec3 to = saturn.center(time).subtract(earth.center(time)).normalize();
                    Vec3 at = earth.center(time).add(to.scale(earth.halfSize() * 3)).add(JupiterSmoke.across(to).scale(earth.halfSize()));
                    CosmosClientSmoke.lookTrue(player, at, saturn.center(time));
                });
                if (ticks == 80) CosmosClientSmoke.capture("saturn-from-earth.png");
                if (ticks > 80 && globeAt == null && !CosmosClientSmoke.capturing()) globeAt = JupiterSmoke.onScreen(game, saturn.center(game.level.getGameTime()), saturn.halfSize());
                if (ticks >= 110) {
                    BufferedImage image = JupiterSmoke.shot(game, "saturn-from-earth.png");
                    if (image != null && globeAt != null) {
                        long time = game.level.getGameTime();
                        double apart = saturn.center(time).distanceTo(CelestialBodies.EARTH.center(time));
                        double seen = JupiterSmoke.most(image, globeAt, Math.max(4, globeAt[2] * 2.5));
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: saturn-from-earth.png: %.1f million blocks off, %.2f degrees across, %.1f px in radius, its brightest patch %.1f of 255",
                                apart / 1.0E6, Math.toDegrees(2 * Math.asin(saturn.halfSize() / apart)), globeAt[2], seen));
                        if (!pack && seen < 25) fail("from Earth Saturn must show as a light: " + seen);
                        globeAt = null;
                        next();
                    }
                }
                CosmosClientSmoke.require(ticks < 400, "The shot from Earth was never checked");
            }
            case 8, 9, 18, 19 -> {
                boolean inside = step == 9, under = step == 18, shadow = step == 19;
                String file = inside ? "saturn-ring-inside.png" : under ? "saturn-ring-under.png" : shadow ? "saturn-ring-shadow.png" : "saturn-ring-close.png";
                String census = file.replace(".png", "-census.png");
                if (ticks == 1) {
                    Vec3 drawn = JupiterSmoke.drawnSun(game);
                    CosmosClientSmoke.server(player -> {
                        long time = player.level().getGameTime();
                        Vec3 center = saturn.center(time), axis = saturn.spinAxis(), sun = JupiterSmoke.sunFrom(drawn, center, time);
                        Vec3 out = ringWay(saturn, shadow ? sun.scale(-1) : sun, time);
                        double lit = Math.signum(sun.dot(axis)) == 0 ? 1 : Math.signum(sun.dot(axis));
                        double over = inside ? 20 : shadow ? 60 : 150 + SaturnRings.LAYER / 2;
                        if (under) over = -over;
                        Vec3 at = center.add(out.scale(B_RING * saturn.halfSize())).add(axis.scale(lit * over));
                        Vec3 along = axis.cross(out).normalize();
                        double down = inside ? 0 : shadow ? 120 : 260;
                        if (under) down = -down;
                        Vec3 toward = at.add(along.scale(1000)).add(out.scale(300)).subtract(axis.scale(lit * down));
                        CosmosClientSmoke.lookTrue(player, at, toward);
                        player.getAbilities().flying = true;
                        player.onUpdateAbilities();
                    });
                }
                if (ticks == 80) CosmosClientSmoke.capture(file);
                if (ticks == 84) ringsSeen = SaturnRings.chunksDrawn();
                if (ticks == 90) SaturnRings.time(true);
                if (ticks == 130) {
                    ringMillis = SaturnRings.gpuMillis();
                    ringFrames = SaturnRings.gpuFrames();
                    SaturnRings.time(false);
                    if (!pack) {
                        SaturnRings.census(true);
                        CosmosClientSmoke.capture(census);
                    }
                }
                if (ticks > 136 && !CosmosClientSmoke.capturing()) SaturnRings.census(false);
                if (ticks >= 160 && !CosmosClientSmoke.capturing()) {
                    BufferedImage image = JupiterSmoke.shot(game, file);
                    BufferedImage figures = pack ? null : JupiterSmoke.shot(game, census);
                    if (image != null && (pack || figures != null)) {
                        double[] light = JupiterSmoke.spread(image);
                        double rough = roughness(image);
                        long time = game.level.getGameTime();
                        Vec3 eye = CosmosClientSmoke.truly(game.gameRenderer.getMainCamera().getPosition(), time);
                        Vec3 own = saturn.toBodyDirection(eye.subtract(saturn.center(time)), time);
                        var target = game.getMainRenderTarget();
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: %s: %.0f blocks over the rings' plane, %.3f radii out; chunks of ice %s; brightness %.1f on the whole, from %.1f to %.1f; neighbouring patches differ by %.1f; the rings took %.3f ms a frame on the graphics card (%d frames timed, %d by %d, %d fps)",
                                file, own.y, SaturnRings.out(own.x / saturn.halfSize(), own.z / saturn.halfSize()), ringsSeen ? "drawn" : "not drawn", light[0], light[1], light[2], rough,
                                ringMillis, ringFrames, target.width, target.height, game.getFps()));
                        if (!pack) {
                            if (!ringsSeen) fail(file + ": close to Saturn's rings their chunks of ice must be drawn");
                            if (shadow) {
                                double low = 0;
                                for (int j = 0; j < 3; j++) for (int i = 0; i < 8; i++)
                                    low = Math.max(low, JupiterSmoke.mean(image, new double[] {(i + 0.5) * image.getWidth() / 8, image.getHeight() * (0.72 + 0.1 * j)}, 20));
                                System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: %s: down into the layer in Saturn's shadow the brightest patch is %.2f of 255", file, low));
                                if (low > 6) fail(file + ": in Saturn's shadow its rings' ice must be black: " + low);
                            } else if (!under) {
                                if (light[2] < 40) fail(file + ": sunlit ice must show close to the rings: " + light[2]);
                                if (rough < (inside ? 1.5 : 6)) fail(file + ": close by the rings must be chunks, light and shade side by side, not a flat sheet: " + rough);
                            } else if (light[2] < 8) fail(file + ": from the side the Sun does not light, the ice must still show (its lit edges, the dust): " + light[2]);
                            checkCensus(figures, census, inside, under, shadow);
                            if (!(ringFrames > 5 && ringMillis < 8)) fail(file + ": the rings must be timed, and draw in well under a frame: " + ringMillis + " ms over " + ringFrames + " frames");
                        }
                        if (step == 9) step = 17;
                        next();
                    }
                }
                CosmosClientSmoke.require(ticks < 400, "The shot " + file + " was never checked");
            }
            case 20, 21 -> {
                boolean below = step == 21;
                double reach = SaturnRings.CHUNKS_REACH + SaturnRings.LAYER;
                double[] heights = {1.04 * reach, 0.96 * reach, 0.8 * reach, 0.6 * reach};
                int at = ticks / 60, phase = ticks % 60;
                if (at < heights.length) {
                    String file = "saturn-ring-" + (below ? "under" : "over") + "-" + at + ".png";
                    if (phase == 1) {
                        double height = heights[at] * (below ? -1 : 1);
                        Vec3 drawn = JupiterSmoke.drawnSun(game);
                        CosmosClientSmoke.server(player -> {
                            long time = player.level().getGameTime();
                            Vec3 center = saturn.center(time), axis = saturn.spinAxis(), sun = JupiterSmoke.sunFrom(drawn, center, time);
                            Vec3 out = ringWay(saturn, sun, time);
                            double lit = Math.signum(sun.dot(axis)) == 0 ? 1 : Math.signum(sun.dot(axis));
                            Vec3 place = center.add(out.scale(B_RING * saturn.halfSize())).add(axis.scale(lit * height));
                            Vec3 along = axis.cross(out).normalize();
                            CosmosClientSmoke.lookTrue(player, place, place.add(along.scale(1000)).subtract(axis.scale(lit * Math.signum(height) * 840)));
                            player.getAbilities().flying = true;
                            player.onUpdateAbilities();
                        });
                    }
                    if (phase == 50) CosmosClientSmoke.capture(file);
                } else if (!CosmosClientSmoke.capturing() && ticks > heights.length * 60 + 10) {
                    double[] means = new double[heights.length];
                    boolean all = true;
                    for (int i = 0; i < heights.length; i++) {
                        BufferedImage image = JupiterSmoke.shot(game, "saturn-ring-" + (below ? "under" : "over") + "-" + i + ".png");
                        if (image == null) { all = false; break; }
                        means[i] = JupiterSmoke.spread(image)[0];
                    }
                    if (all) {
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: saturn: %s the rings from %.0f to %.0f blocks off their plane (the chunks drawn from %.0f in), the picture's mean brightness %.2f, %.2f, %.2f, %.2f",
                                below ? "under" : "over", heights[0], heights[heights.length - 1], reach, means[0], means[1], means[2], means[3]));
                        if (!pack) {
                            double across = Math.abs(means[1] - means[0]) / Math.max(means[0], 1);
                            if (across > 0.04) fail("where the rings' chunks come in (" + (below ? "under" : "over") + " the rings) the picture must not change at once: " + means[0] + " to " + means[1]);
                            for (int i = 2; i < means.length; i++) {
                                double change = Math.abs(means[i] - means[i - 1]) / Math.max(means[i - 1], 1);
                                if (change > 0.35) fail("coming down to the rings (" + (below ? "under" : "over") + ") the picture must change gently: " + means[i - 1] + " to " + means[i]);
                            }
                        }
                        if (step == 21) step = 9;
                        next();
                    }
                }
                CosmosClientSmoke.require(ticks < 600, "The shots across where the rings' chunks come in were never checked");
            }
            case 10, 11 -> {
                boolean between = step == 11;
                String file = between ? "saturn-world-between.png" : "saturn-world-over.png";
                double height = between ? -150 : 600;
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    long time = player.level().getGameTime();
                    if (cloudSpot == null) {
                        Vec3 center = saturn.center(time), sun = CelestialBodies.sunPosition(time).subtract(center).normalize();
                        cloudSpot = saturn.surfacePosition(center.add(sun.scale(saturn.halfSize())), 0, 0, time);
                    }
                    var world = player.server.getLevel(CelestialBodies.SATURN_DIMENSION);
                    CosmosClientSmoke.require(world != null, "Saturn must have a world of its own");
                    player.teleportTo(world, cloudSpot.x, height, cloudSpot.z, 0, between ? 0 : 12);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                });
                if (ticks == 70) decksBefore = new int[] {JupiterClouds.drawn(0), JupiterClouds.drawn(1), JupiterClouds.drawn(2)};
                if (ticks == 100 && CosmosClientSmoke.ready(CelestialBodies.SATURN_DIMENSION)) CosmosClientSmoke.capture(file);
                if (ticks == 125) {
                    CosmosClientSmoke.require(CosmosClientSmoke.ready(CelestialBodies.SATURN_DIMENSION), "The player never came into Saturn's world");
                    BufferedImage image = JupiterSmoke.shot(game, file);
                    CosmosClientSmoke.require(image != null, "The shot " + file + " was never written");
                    double[] light = JupiterSmoke.spread(image);
                    double y = game.player.getY(), deep = Crush.depth(game.level.dimension(), game.player.position(), game.level.getGameTime());
                    int[] drawn = {JupiterClouds.drawn(0) - decksBefore[0], JupiterClouds.drawn(1) - decksBefore[1], JupiterClouds.drawn(2) - decksBefore[2]};
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: %s: at Y %.0f (%.1f bar, %.0f C, %.0f deep in its crushing air), brightness %.1f on the whole, from %.1f to %.1f; decks drawn in 55 ticks: %d, %d, %d frames; the look is %s; the shader pack is %s",
                            file, y, GiantWorld.pressure(saturn, y), GiantWorld.celsius(saturn, y), deep, light[0], light[1], light[2], drawn[0], drawn[1], drawn[2],
                            GiantLook.saturn() ? "Saturn's" : "Jupiter's", ShaderPacks.inUse() ? "drawing" : "off"));
                    if (Math.abs(y - height) > 40) fail("put at Y " + height + " in Saturn's world, the player is at " + y + ": there is nothing to fall onto, and flying they stay");
                    if (!GiantLook.saturn()) fail("Saturn's world must be drawn with Saturn's look");
                    if (Math.abs(deep - (JupiterWorld.CRUSH_FROM - y)) > 1.0E-6) fail("how deep in Saturn's crushing air: " + deep + " at Y " + y);
                    if (CosmosClientSmoke.editionRun() && !ShaderPacks.inUse()) fail("a Beyond the Cosmos shader pack must draw Saturn's world itself, not be switched off there");
                    if (JupiterClouds.active()) {
                        if (drawn[0] < 20) fail(file + ": Saturn's top deck of cloud must be drawn from Y " + height + ": " + drawn[0] + " frames");
                        if (between && drawn[1] < 20) fail(file + ": Saturn's second deck of cloud must be drawn from between the two: " + drawn[1] + " frames");
                        if (!pack && !between && light[0] < 90) fail(file + ": over Saturn's top deck by day its sea of cloud is sunlit and bright: " + light[0]);
                        if (!pack && between && (light[0] < 25 || light[0] > 235)) fail(file + ": between Saturn's decks by day the view is 25 to 235 bright: " + light[0]);
                    }
                    next();
                }
                CosmosClientSmoke.require(ticks < 400, "The view " + file + " in Saturn's world was never checked");
            }
            case 12 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    long time = player.level().getGameTime();
                    Vec3 center = saturn.center(time), axis = saturn.spinAxis(), sun = CelestialBodies.sunPosition(time).subtract(center).normalize();
                    double latitude = Math.asin(sun.dot(axis)), there = latitude + Math.toRadians(latitude > Math.toRadians(40) ? -30 : 30);
                    if (!PlanetShape.round()) there = Math.toRadians(latitude >= 0 ? 14 : -14);
                    Vec3 level = sun.subtract(axis.scale(sun.dot(axis))).normalize();
                    Vec3 way = level.scale(Math.cos(there)).add(axis.scale(Math.sin(there)));
                    Vec3 spot = saturn.surfacePosition(center.add(way.scale(saturn.halfSize())), 0, 0, time);
                    player.teleportTo(player.server.getLevel(CelestialBodies.SATURN_DIMENSION), spot.x, 900, spot.z, 0, 0);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                });
                if (ticks == 60 && CosmosClientSmoke.ready(CelestialBodies.SATURN_DIMENSION)) CosmosClientSmoke.server(player -> {
                    long time = player.level().getGameTime();
                    Vec3 eye = saturn.spacePosition(player.getEyePosition(), time), center = saturn.center(time), axis = saturn.spinAxis();
                    Vec3 flat = eye.subtract(center);
                    flat = flat.subtract(axis.scale(flat.dot(axis))).normalize();
                    if (!PlanetShape.round()) flat = ringWay(saturn, flat, time);
                    Vec3 ring = center.add(flat.scale(B_RING * saturn.halfSize()));
                    Vec3 local = saturn.frameAt(player.getX(), player.getZ(), time).toSurface(ring.subtract(eye).normalize());
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: saturn: from its own world at %.0f %.0f the B ring stands %.1f degrees up", player.getX(), player.getZ(), Math.toDegrees(Math.asin(local.y))));
                    CosmosClientSmoke.look(player, player.position(), player.position().add(local.scale(100)));
                });
                if (ticks == 110) CosmosClientSmoke.capture("saturn-world-rings.png");
                if (ticks == 114) ringsSeen = SaturnRings.drawn();
                if (ticks >= 135) {
                    BufferedImage image = JupiterSmoke.shot(game, "saturn-world-rings.png");
                    if (image != null) {
                        double middle = JupiterSmoke.most(image, new double[] {image.getWidth() / 2.0, image.getHeight() / 2.0}, 12);
                        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: saturn-world-rings.png: its rings %s in its own sky; where the B ring stands the picture is %.1f of 255", ringsSeen ? "drawn" : "not drawn", middle));
                        if (!pack && !ringsSeen) fail("Saturn's rings must be drawn in the sky of its own world, over the top deck");
                        next();
                    }
                }
                CosmosClientSmoke.require(ticks < 400, "The shot of the rings from Saturn's world was never checked");
            }
            case 13, 14 -> {
                boolean rising = step == 13;
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    spots(player.level().getGameTime());
                    Vec3 spot = rising ? risingSpot : sinkingSpot;
                    player.teleportTo(player.server.getLevel(CelestialBodies.SATURN_DIMENSION), spot.x, saturn.exitAltitude() + 2, spot.z, 0, 0);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                });
                if (ticks == 100) {
                    boolean out = game.level.dimension().equals(CelestialBodies.SPACE);
                    long tick = out ? SpaceCarry.placeTick(game.level) : 0;
                    double over = out ? saturn.distanceToSurface(CosmosClientSmoke.truly(game.player.position(), tick), tick) : Double.NaN;
                    double due = saturn.launchClearance() + 2 / saturn.surfaceScale();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: saturn: put over its edge of space where its cloud tops %s (%.1f blocks a tick), the player is in %s, %.1f blocks over its cloud tops (%.1f due)",
                            rising ? "rise" : "sink away", rising ? risingBy : sinkingBy, game.level.dimension().location(), over, due));
                    if (!out) fail("above its edge of space in Saturn's world the player must cross into space and stay (where its cloud tops " + (rising ? "rise" : "sink away") + "): in " + game.level.dimension().location());
                    else if (Math.abs(over - due) > 3) fail("out of Saturn's world a player comes into space as high over its cloud tops as its edge: " + over + ", " + due + " due");
                    next();
                }
            }
            case 15 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> {
                    long time = player.level().getGameTime();
                    Vec3 here = SpaceFrame.toTrue(player.position(), time), center = saturn.center(time);
                    Vec3 up = saturn.upAt(here, time);
                    double over = saturn.distanceToSurface(here, time);
                    Vec3 under = here.subtract(up.scale(over - (saturn.entryClearance() - 100)));
                    CosmosClientSmoke.toSpace(player, under, player.getYRot(), 0);
                });
                if (ticks == 100) {
                    double y = game.player.getY();
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: saturn: put 100 blocks under where space gives way to it, the player is in %s at Y %.0f", game.level.dimension().location(), y));
                    if (!game.level.dimension().equals(CelestialBodies.SATURN_DIMENSION)) fail("under Saturn's edge of space the player must cross into its world: in " + game.level.dimension().location());
                    else if (y < saturn.exitAltitude() - 400 || y > saturn.exitAltitude()) fail("into Saturn's world a player comes just under its edge of space: Y " + y);
                    next();
                }
            }
            case 16 -> {
                if (ticks == 1) game.setScreen(new OrbitMapScreen());
                if (ticks == 5) OrbitMapScreen.view(MapWorld.SUN, SaturnOrbit.saturnRadius() * 2.6, 0.5, 1.25);
                if (ticks == 40) {
                    float[] at = OrbitMapScreen.worldShown(MapWorld.SATURN);
                    System.out.println("COSMOS_SMOKE: saturn: on the map " + (at == null ? "it is not shown" : String.format(Locale.ROOT, "its mark is at %.0f, %.0f", at[0], at[1])));
                    if (at == null || at[0] < 0 || at[1] < 0 || at[0] > game.getWindow().getGuiScaledWidth() || at[1] > game.getWindow().getGuiScaledHeight())
                        fail("Saturn must be marked on the map with its whole orbit in view");
                    Screenshot.grab(game.gameDirectory, "saturn-map.png", game.getMainRenderTarget(), message -> {});
                }
                if (ticks == 50) OrbitMapScreen.view(MapWorld.SATURN, saturn.halfSize() * 7, 0.5, 0.5);
                if (ticks == 90) Screenshot.grab(game.gameDirectory, "saturn-map-close.png", game.getMainRenderTarget(), message -> {});
                if (ticks == 100) { game.setScreen(null); next(); }
            }
            case 17 -> {
                if (ticks == 1) CosmosClientSmoke.server(player -> player.teleportTo(player.server.overworld(), 4200.5, 300, -1300.5, 0, 0));
                if (ticks > 20 && CosmosClientSmoke.ready(Level.OVERWORLD)) {
                    JupiterLightning.quiet(false);
                    System.out.println("COSMOS_SMOKE: saturn: " + (FAILURES.isEmpty() ? "all held" : FAILURES.size() + " failure(s): " + String.join("; ", FAILURES)));
                    CosmosClientSmoke.require(FAILURES.isEmpty(), "Saturn: " + String.join("; ", FAILURES));
                    step = 0;
                    return true;
                }
                CosmosClientSmoke.require(ticks < 900, "The player never came back to Earth");
            }
            default -> throw new AssertionError("COSMOS_SMOKE: saturn: no step " + step);
        }
        return false;
    }

    private static void place(Minecraft game, CelestialBody saturn, double radii, double fromSun, double over) {
        Vec3 drawn = JupiterSmoke.drawnSun(game);
        CosmosClientSmoke.server(player -> {
            long time = player.level().getGameTime();
            Vec3 center = saturn.center(time), axis = saturn.spinAxis(), sun = JupiterSmoke.sunFrom(drawn, center, time);
            double high = sun.dot(axis), lit = high >= 0 ? 1 : -1;
            Vec3 level = sun.subtract(axis.scale(high)).normalize(), side = axis.cross(level);
            double turn = Math.toRadians(fromSun), up = Math.toRadians(30 * over) * lit;
            Vec3 flat = level.scale(Math.cos(turn)).add(side.scale(Math.sin(turn)));
            Vec3 from = flat.scale(Math.cos(up)).add(axis.scale(Math.sin(up)));
            CosmosClientSmoke.lookTrue(player, center.add(from.scale(saturn.halfSize() * radii)), center);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
        });
    }

    private static Vec3 ringWay(CelestialBody saturn, Vec3 toward, long time) {
        Vec3 axis = saturn.spinAxis();
        if (PlanetShape.round()) return toward.subtract(axis.scale(toward.dot(axis))).normalize();
        Vec3 own = saturn.toBodyDirection(toward, time);
        Vec3 face = Math.abs(own.x) >= Math.abs(own.z) ? new Vec3(Math.signum(own.x), 0, 0) : new Vec3(0, 0, Math.signum(own.z));
        return saturn.toSpaceDirection(face, time).normalize();
    }

    private static double[][][] ringMarks(Minecraft game, CelestialBody saturn) {
        long time = game.level.getGameTime();
        Vec3 center = saturn.center(time), eye = CosmosClientSmoke.truly(game.gameRenderer.getMainCamera().getPosition(), time);
        Vec3 from = saturn.toBodyDirection(eye.subtract(center), time);
        Vec3 drawn = JupiterSmoke.drawnSun(game);
        Vec3 toSun = saturn.toBodyDirection(JupiterSmoke.sunFrom(drawn, center, time), time);
        double[] outs = {B_RING, DIVISION, A_RING, C_RING, INSIDE, BEYOND};
        List<List<double[]>> found = new ArrayList<>();
        for (int i = 0; i < 8; i++) found.add(new ArrayList<>());
        var target = game.getMainRenderTarget();
        double size = saturn.halfSize();
        for (int k = 0; k < 6; k++) for (int n = 0; n < 240; n++) {
            Vec3 own = ringPlace(outs[k], n / 240.0).scale(size);
            if (JupiterSmoke.againstPlanet(from, own, size * 13 / 12)) continue;
            double[] at = JupiterSmoke.onScreen(game, center.add(saturn.toSpaceDirection(own, time)), 0);
            if (at[0] < 8 || at[1] < 8 || at[0] > target.width - 8 || at[1] > target.height - 8) continue;
            boolean shadowed = JupiterSmoke.againstPlanet(own, own.add(toSun.scale(size * 40)), size);
            if (shadowed) { if ((k == 0 || k == 2) && deepInShadow(own, toSun, size)) found.get(6).add(at); }
            else if (!JupiterSmoke.againstPlanet(own, own.add(toSun.scale(size * 40)), size * 1.06)) found.get(k).add(at);
        }
        for (int n = 0; n < 4; n++) {
            Vec3 own = new Vec3(n % 2 == 0 ? B_RING : -B_RING, 0, n / 2 == 0 ? B_RING : -B_RING).scale(size);
            if (JupiterSmoke.againstPlanet(from, own, size * 13 / 12) || JupiterSmoke.againstPlanet(own, own.add(toSun.scale(size * 40)), size * 1.06)) continue;
            double[] at = JupiterSmoke.onScreen(game, center.add(saturn.toSpaceDirection(own, time)), 0);
            if (at[0] < 8 || at[1] < 8 || at[0] > target.width - 8 || at[1] > target.height - 8) continue;
            found.get(7).add(at);
        }
        double[][][] all = new double[8][][];
        for (int i = 0; i < 8; i++) all[i] = found.get(i).toArray(new double[0][]);
        return all;
    }
    private static Vec3 ringPlace(double out, double round) {
        if (PlanetShape.round()) return new Vec3(Math.cos(round * 2 * Math.PI), 0, Math.sin(round * 2 * Math.PI)).scale(out);
        int edge = (int) (round * 4) % 4;
        double along = ((round * 4) % 1 * 2 - 1) * 0.8;
        return new Vec3(edge == 0 ? 1 : edge == 1 ? -1 : along, 0, edge == 2 ? 1 : edge == 3 ? -1 : along).scale(out);
    }
    private static boolean deepInShadow(Vec3 own, Vec3 toSun, double size) {
        return JupiterSmoke.againstPlanet(own, own.add(toSun.scale(size * 40)), size * 0.9);
    }

    private static double[][][] shadowMarks(Minecraft game, CelestialBody saturn) {
        long time = game.level.getGameTime();
        Vec3 center = saturn.center(time), eye = CosmosClientSmoke.truly(game.gameRenderer.getMainCamera().getPosition(), time);
        Vec3 from = saturn.toBodyDirection(eye.subtract(center), time);
        Vec3 toSun = saturn.toBodyDirection(JupiterSmoke.sunFrom(JupiterSmoke.drawnSun(game), center, time), time);
        double size = saturn.halfSize();
        Vec3 under = null, clear = null;
        double underThrough = 1, clearThrough = 0, nearest = Double.MAX_VALUE;
        int all, seen, lit = 0;
        List<Vec3> places = new ArrayList<>();
        Vec3 toward = from.normalize(), aside = JupiterSmoke.across(toward), upward = toward.cross(aside);
        for (int i = -24; i <= 24; i++) for (int j = -24; j <= 24; j++) {
            double a = i / 24.0 * 0.76, b = j / 24.0 * 0.76;
            if (a * a + b * b > 0.58) continue;
            Vec3 way = toward.scale(Math.sqrt(1 - a * a - b * b)).add(aside.scale(a)).add(upward.scale(b));
            places.add(skin(way).scale(size));
        }
        all = places.size();
        places.removeIf(place -> SaturnRings.shadow(place, from.subtract(place).normalize(), size) < 0.999
                || SaturnRings.shadow(place.add(JupiterSmoke.across(place).scale(0.04 * size)), from.subtract(place).normalize(), size) < 0.999
                || SaturnRings.shadow(place.subtract(JupiterSmoke.across(place).scale(0.04 * size)), from.subtract(place).normalize(), size) < 0.999);
        seen = places.size();
        double least = 1;
        for (Vec3 place : places) {
            if (place.normalize().dot(toSun) < 0.45) continue;
            lit++;
            double through = SaturnRings.shadow(place, toSun, size);
            least = Math.min(least, through);
            if (through < underThrough && through < 0.2) { under = place; underThrough = through; }
        }
        shadowSearch = String.format(Locale.ROOT, "%d places of its face looked at, %d with no ring before them, %d of those well lit, the rings letting %.3f of the Sun through at the least; the Sun %.1f degrees over the rings, the camera %.1f",
                all, seen, lit, least, Math.toDegrees(Math.asin(toSun.y)), Math.toDegrees(Math.asin(from.normalize().y)));
        if (under != null) for (Vec3 place : places) {
            if (place.normalize().dot(toSun) < 0.45 || SaturnRings.shadow(place, toSun, size) < 0.999) continue;
            boolean margin = true;
            for (int k = 0; k < 8 && margin; k++) {
                Vec3 by = place.add(new Vec3(Math.cos(k * Math.PI / 4), Math.sin(k * Math.PI / 4), Math.cos(k * 2.1)).scale(0.05 * size));
                margin = SaturnRings.shadow(by, toSun, size) > 0.999;
            }
            if (!margin) continue;
            double away = place.distanceTo(under);
            if (away < nearest) { nearest = away; clear = place; clearThrough = 1; }
        }
        double[][] one = under == null ? new double[0][] : new double[][] {withShare(JupiterSmoke.onScreen(game, center.add(saturn.toSpaceDirection(under, time)), 0), underThrough)};
        double[][] other = clear == null ? new double[0][] : new double[][] {withShare(JupiterSmoke.onScreen(game, center.add(saturn.toSpaceDirection(clear, time)), 0), clearThrough)};
        return new double[][][] {one, other};
    }
    private static double[] withShare(double[] at, double share) { return new double[] {at[0], at[1], share}; }
    private static Vec3 skin(Vec3 way) {
        if (PlanetShape.round()) return way.normalize();
        return way.scale(1 / Math.max(Math.abs(way.x), Math.max(Math.abs(way.y), Math.abs(way.z))));
    }

    private static double best(BufferedImage image, double[][] places) {
        double[] values = new double[places.length];
        for (int i = 0; i < places.length; i++) values[i] = JupiterSmoke.most(image, places[i], 2);
        Arrays.sort(values);
        return values.length == 0 ? 0 : values[values.length * 3 / 4];
    }
    private static double broad(BufferedImage image, double[][] places) {
        double[] values = new double[places.length];
        for (int i = 0; i < places.length; i++) {
            int x0 = (int) Math.round(places[i][0]), y0 = (int) Math.round(places[i][1]), count = 0;
            double[] seen = new double[49];
            for (int y = y0 - 3; y <= y0 + 3; y++) for (int x = x0 - 3; x <= x0 + 3; x++) {
                if (x < 0 || y < 0 || x >= image.getWidth() || y >= image.getHeight()) continue;
                int rgb = image.getRGB(x, y);
                seen[count++] = (((rgb >> 16) & 255) + ((rgb >> 8) & 255) + (rgb & 255)) / 3.0;
            }
            Arrays.sort(seen, 0, count);
            values[i] = count == 0 ? 0 : seen[count / 2];
        }
        Arrays.sort(values);
        return values.length == 0 ? 0 : values[values.length * 3 / 4];
    }
    private static double dim(BufferedImage image, double[][] places) {
        double[] values = new double[places.length];
        for (int i = 0; i < places.length; i++) values[i] = JupiterSmoke.mean(image, places[i], 1.0);
        Arrays.sort(values);
        return values.length == 0 ? 0 : values[values.length / 4];
    }
    private static double worst(BufferedImage image, double[][] places) {
        double[] values = new double[places.length];
        for (int i = 0; i < places.length; i++) values[i] = JupiterSmoke.mean(image, places[i], 1.5);
        Arrays.sort(values);
        return values.length == 0 ? 0 : values[Math.max(0, values.length * 19 / 20 - 1)];
    }
    private static void checkCensus(BufferedImage image, String file, boolean inside, boolean under, boolean shadow) {
        int all = 0, chunk = 0, smallest = 256, largest = 0;
        int[] kinds = new int[4], made = new int[4], shapes = new int[4];
        BitSet radii = new BitSet();
        for (int y = 0; y < image.getHeight(); y += 2) for (int x = 0; x < image.getWidth(); x += 2) {
            int rgb = image.getRGB(x, y), r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
            all++;
            if (r < 40) continue;
            int kind = r / 50 - 1, of = Math.round((r - 50 * (kind + 1)) / 10f), shape = Math.round((b - 25) / 50f);
            if (kind < 0 || kind > 3 || of < 0 || of > 3 || shape < 0 || shape > 3 || Math.abs(b - (50 * shape + 25)) > 3 || g == 0) continue;
            chunk++;
            kinds[kind]++;
            made[of]++;
            shapes[shape]++;
            radii.set(g / 8);
            smallest = Math.min(smallest, g);
            largest = Math.max(largest, g);
        }
        int madeSeen = 0, shapesSeen = 0;
        for (int i = 0; i < 4; i++) {
            if (made[i] > chunk / 200) madeSeen++;
            if (shapes[i] > chunk / 200) shapesSeen++;
        }
        double share = all == 0 ? 0 : (double) chunk / all;
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: %s: chunks over %.1f%% of the view: stones %d, boulders %d, moonlets %d, big boulders %d; made of %d kinds (%d, %d, %d, %d); %d shapes (%d, %d, %d, %d); radii from %.2f to %.2f blocks, %d whole-block sizes",
                file, 100 * share, kinds[0], kinds[1], kinds[2], kinds[3], madeSeen, made[0], made[1], made[2], made[3], shapesSeen, shapes[0], shapes[1], shapes[2], shapes[3],
                smallest / 8.0, largest / 8.0, radii.cardinality()));
        if (share < 0.02) fail(file + ": the chunks of ice must fill some of the view: " + share);
        if (kinds[1] == 0) fail(file + ": boulders of ice must be in view");
        if (inside && kinds[0] == 0) fail(file + ": from within the layer, stones must be near by");
        if (madeSeen < 3) fail(file + ": the ice must be of several kinds, not one: " + madeSeen);
        if (shapesSeen < 2) fail(file + ": the chunks must be of several shapes, not one: " + shapesSeen);
        if (!(largest >= 3 * smallest && radii.cardinality() >= 3)) fail(file + ": the chunks must be of many sizes, small and big: " + smallest / 8.0 + " to " + largest / 8.0 + " blocks, " + radii.cardinality() + " sizes");
    }

    private static double roughness(BufferedImage image) {
        double sum = 0;
        int count = 0;
        for (int y = 40; y + 12 < image.getHeight() - 40; y += 24) for (int x = 40; x + 24 < image.getWidth() - 40; x += 24) {
            double here = JupiterSmoke.mean(image, new double[] {x + 6, y + 6}, 6), next = JupiterSmoke.mean(image, new double[] {x + 18, y + 6}, 6);
            sum += Math.abs(here - next);
            count++;
        }
        return count == 0 ? 0 : sum / count;
    }

    private static double rising(double x, double z, long time) {
        var saturn = CelestialBodies.SATURN;
        Vec3 up = saturn.frameAt(x, z, time).up();
        return saturn.surfacePoint(x, z, time + 1).subtract(saturn.center(time + 1)).subtract(saturn.surfacePoint(x, z, time).subtract(saturn.center(time))).dot(up);
    }
    private static void spots(long time) {
        var saturn = CelestialBodies.SATURN;
        double half = saturn.halfSize() * saturn.surfaceScale(), middle = Math.rint(cloudSpot.x / (2 * half)) * 2 * half, out = Math.tan(0.95 * Math.PI / 2) * half;
        risingSpot = sinkingSpot = cloudSpot;
        risingBy = sinkingBy = rising(cloudSpot.x, cloudSpot.z, time);
        if (PlanetShape.round()) return;
        for (Vec3 spot : List.of(new Vec3(middle, 0, out), new Vec3(middle, 0, -out), new Vec3(middle + 0.95 * half, 0, 0), new Vec3(middle - 0.95 * half, 0, 0))) {
            double by = rising(spot.x, spot.z, time);
            if (by > risingBy + 0.01) { risingSpot = spot; risingBy = by; }
            if (by < sinkingBy - 0.01) { sinkingSpot = spot; sinkingBy = by; }
        }
    }

    private static void sums(ServerPlayer player) {
        long time = player.level().getGameTime();
        var saturn = CelestialBodies.SATURN;
        var earth = CelestialBodies.EARTH;
        Vec3 center = saturn.center(time), sun = CelestialBodies.sunPosition(time);
        double au = CelestialBodies.sunDistance(), fromSun = center.distanceTo(sun) / au, hours = SaturnOrbit.saturnYear() / 72_000.0;
        Vec3 going = saturn.center(time + 10).subtract(CelestialBodies.sunPosition(time + 10)).subtract(saturn.center(time - 10).subtract(CelestialBodies.sunPosition(time - 10)));
        double speed = going.length();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: saturn: %.3f of Earth's distance from the Sun (%.1f million blocks), going %.1f blocks a second round it, its year %.0f hours; %.1f million blocks from Earth",
                fromSun, fromSun * au / 1.0E6, speed, hours, center.distanceTo(earth.center(time)) / 1.0E6));
        need(fromSun > 9.03 && fromSun < 10.13, "Saturn stands 9.04 to 10.12 of Earth's distance from the Sun: " + fromSun);
        double longer = Math.sqrt(CelestialBody.KSP_SCALE);
        need(hours > 6300 * longer && hours < 6900 * longer, "Saturn's year is some " + Math.round(6600 * longer) + " hours: " + hours);
        need(speed > 41 * longer && speed < 51 * longer, "Saturn goes round the Sun at some " + Math.round(46 * longer) + " blocks a second: " + speed);
        double size = saturn.halfSize() / earth.halfSize(), strength = Gravity.mu(saturn) / Gravity.mu(earth);
        double cut = CelestialBody.KSP_SCALE;
        double low = Math.sqrt(Gravity.mu(saturn) / saturn.halfSize()), leave = low * Math.sqrt(2), top = CosmosConfig.CRAFT_TOP_SPEED.get();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: saturn: %.2f Earths wide (%.0f blocks from its middle to its cloud tops), %.1f Earths strong; round its cloud tops at %.0f blocks a second (a lap %.1f min), leaving them at %.0f (crafts go %.0f at the most)",
                size, saturn.halfSize(), strength, low, 2 * Math.PI * saturn.halfSize() / low / 60, leave, top));
        need(Math.abs(size - 9.45) < 0.01, "Saturn is 9.45 Earths wide: " + size);
        need(Math.abs(strength * cut - 95) < 1.5, "Saturn is its real 95 Earths strong with its own world's pull, 6.2 times less in space ("
                + String.format(Locale.ROOT, "%.1f", strength) + " of Earth there): " + strength * cut);
        need(leave < 0.95 * top, "Leaving Saturn's cloud tops must be slower than the top speed of a craft in space: " + leave + " against " + top);
        double far = Gravity.far(saturn, time), near = Gravity.near(saturn, time), titan = 20.27 * saturn.halfSize();
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: saturn: its pull reaches %.1f million blocks, alone within %.1f; Titan's orbit would be %.1f million out",
                far / 1.0E6, near / 1.0E6, titan / 1.0E6));
        need(near > titan + 2_000_000, "Saturn must pull alone well past where Titan would go round it: " + near + " against " + titan);
        var close = Gravity.ruler(center.add(2 * saturn.halfSize(), 0, 0), time);
        var edge = Gravity.ruler(center.add(0.95 * far, 0, 0), time);
        var out = Gravity.ruler(center.add(1.05 * far, 0, 0), time);
        need(close.body() == saturn && edge.body() == saturn && out.body() != saturn, "Saturn rules within its reach and not past it: " + close.name() + ", " + edge.name() + ", " + out.name());
        var slot = SpaceFrame.of(saturn);
        Vec3 by = center.add(11_800_000, 0, 0), beyond = center.add(12_000_000, 0, 0);
        Vec3 local = slot.toLocal(by, time);
        need(slot == SpaceFrame.SATURN && SpaceFrame.at(local) == SpaceFrame.SATURN && slot.toTrue(local, time).distanceTo(by) < 0.01,
                "A place by Saturn is in Saturn's slot of space, and comes back from it the same");
        need(DeepSpace.home(by, time) == saturn && DeepSpace.home(beyond, time) == null, "Saturn's slot keeps what is within 11.9 million blocks of its middle: "
                + DeepSpace.home(by, time) + ", " + DeepSpace.home(beyond, time));
        for (var other : SpaceFrame.PLANETS) if (other != slot)
            need(Math.abs(other.middle().x - slot.middle().x) >= other.reach() + slot.reach() || Math.abs(other.middle().z - slot.middle().z) >= other.reach() + slot.reach(),
                    "Saturn's square of space's dimension must not meet " + other.id() + "'s");
        double airTop = Atmosphere.top(Atmosphere.SATURN);
        Vec3 up = saturn.spinAxis();
        boolean in = Atmosphere.inAir(saturn, center.add(up.scale(saturn.halfSize() + 0.5 * airTop)), time), over = Atmosphere.inAir(saturn, center.add(up.scale(saturn.halfSize() + 1.1 * airTop)), time);
        double deep = Crush.depth(CelestialBodies.SPACE, slot.toLocal(center.add(up.scale(saturn.halfSize() - 500)), time), time);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: saturn: its air reaches %.0f blocks over its cloud tops; 500 blocks under them reads %.1f deep; its world's air is %.1f bar at its second deck and %.0f at its third",
                airTop, deep, GiantWorld.pressure(saturn, -484), GiantWorld.pressure(saturn, -1104)));
        need(in && !over, "Saturn's air reaches its top and no farther");
        need(Math.abs(deep - 500) < 1, "500 blocks under Saturn's cloud tops must read 500 deep: " + deep);
        Vec3 axis = saturn.spinAxis();
        sunOverRings = Math.toDegrees(Math.asin(sun.subtract(center).normalize().dot(axis)));
        double edgeOn = Double.NaN, before = sunOverRings;
        for (int i = 1; i <= 4000 && Double.isNaN(edgeOn); i++) {
            double then = time + SaturnOrbit.saturnYear() * (double) i / 4000;
            double high = Math.toDegrees(Math.asin(CelestialBodies.sunPosition(then).subtract(saturn.center(then)).normalize().dot(axis)));
            if (high * before <= 0) edgeOn = (then - time) / 72_000;
            before = high;
        }
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: saturn: the Sun stands %.1f degrees over its rings' plane (their north face lit if above nothing); they next stand edge on to it in %.0f hours of play; game time %d",
                sunOverRings, edgeOn, time));
        need(Math.abs(Math.toDegrees(Math.acos(axis.y)) - 26.73) < 0.01, "Saturn's axis is tipped 26.73 degrees");
        if (time < 2_000_000) need(sunOverRings > 20, "in a new world Saturn's rings stand wide open to the Sun, their north face lit: " + sunOverRings);
    }
    private static void need(boolean held, String what) {
        if (!held) fail(what);
        else CosmosClientSmoke.require(true, what);
    }

    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: saturn step " + step); }
    private static void fail(String what) {
        System.out.println("COSMOS_SMOKE: saturn FAILED: " + what);
        synchronized (FAILURES) { FAILURES.add(what); }
    }

    private SaturnSmoke() {}
}
