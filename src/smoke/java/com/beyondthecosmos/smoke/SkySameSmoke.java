package com.beyondthecosmos.smoke;

import com.beyondthecosmos.client.space.GargantuaSky;
import com.beyondthecosmos.client.space.RoundPlanets;
import com.beyondthecosmos.client.space.SkyCull;
import com.beyondthecosmos.client.space.SpaceSkyRenderer;
import com.beyondthecosmos.client.space.SurfaceTerrainBridge;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceTravel;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexSorting;
import java.io.IOException;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.opengl.GL11;

final class SkySameSmoke {
    private record Place(String name, ResourceKey<Level> world, double y, long dayTime) {}
    private static final double GROUND = Double.NaN;
    private static final Place[] PLACES = {
            new Place("ground-dawn", Level.OVERWORLD, GROUND, 23_300),
            new Place("ground-noon", Level.OVERWORLD, GROUND, 6_000),
            new Place("ground-sunset", Level.OVERWORLD, GROUND, 12_579),
            new Place("ground-midnight", Level.OVERWORLD, GROUND, 18_000),
            new Place("peaks", Level.OVERWORLD, 237, 12_579),
            new Place("high", Level.OVERWORLD, 700, 6_000),
            new Place("edge", Level.OVERWORLD, 1_400, 6_000),
            new Place("space", null, GROUND, 6_000),
            new Place("moon", CelestialBodies.MOON_DIMENSION, GROUND, 18_000),
            new Place("mars", CelestialBodies.MARS_DIMENSION, GROUND, 6_000)};
    private static final String[] WAYS = {"usual", "whole", "again"};
    private static final double[][] ROUND = {{1, 0, 0, 0, 1, 0}, {-1, 0, 0, 0, 1, 0}, {0, 1, 0, 0, 0, -1}, {0, -1, 0, 0, 0, 1}, {0, 0, 1, 0, 1, 0}, {0, 0, -1, 0, 1, 0}};
    private static final String[] ROUND_TAGS = {"px", "nx", "py", "ny", "pz", "nz"};
    private static final int WARM_UP = 150, TIMED = 60;
    private static final double DISK_HELD = 100, FLOW_HELD = 3.25;
    private static final Field DISK_SECONDS, DISK_NANOS, FLOW_CYCLES, FLOW_NANOS, PAUSE;
    static {
        try {
            DISK_SECONDS = GargantuaSky.class.getDeclaredField("seconds");
            DISK_NANOS = GargantuaSky.class.getDeclaredField("lastNanos");
            Class<?> flow = Class.forName("com.beyondthecosmos.client.space.GiantFlow");
            FLOW_CYCLES = flow.getDeclaredField("cycles");
            FLOW_NANOS = flow.getDeclaredField("lastNanos");
            PAUSE = Minecraft.class.getDeclaredField("pause");
            for (Field field : new Field[] {DISK_SECONDS, DISK_NANOS, FLOW_CYCLES, FLOW_NANOS, PAUSE}) field.setAccessible(true);
        } catch (ReflectiveOperationException missing) {
            throw new IllegalStateException(missing);
        }
    }
    private static int step, ticks, readyFor, place;
    private static boolean outInSpace;
    private static long differing;
    private static final List<String> SUMMARY = new ArrayList<>();

    static boolean tick(Minecraft game) {
        ticks++;
        CosmosClientSmoke.done();
        switch (step) {
            case 0 -> {
                if (game.player == null || game.level == null || game.screen != null) { ticks = 0; return false; }
                boolean maps = !PlanetShape.round() || RoundPlanets.mapsLoaded() == RoundPlanets.mapCount();
                CosmosClientSmoke.require(ticks < 4800, "skysame: the realistic planets' maps never all loaded: " + RoundPlanets.mapsLoaded());
                if (ticks > 40 && maps) {
                    game.options.renderDistance().set(12);
                    game.options.fov().set(110);
                    game.options.bobView().set(true);
                    CosmosClientSmoke.server(player -> {
                        var rules = player.server.getGameRules();
                        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, player.server);
                        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, player.server);
                        player.serverLevel().setWeatherParameters(6000, 0, false, false);
                    });
                    System.out.println("COSMOS_SMOKE: skysame: planets " + (PlanetShape.round() ? "round" : "cube") + ", the window "
                            + game.getWindow().getWidth() + " x " + game.getWindow().getHeight());
                    next();
                }
            }
            case 1 -> {
                if (place >= PLACES.length) { next(); return false; }
                visit(game, PLACES[place]);
            }
            case 2 -> {
                for (String line : SUMMARY) System.out.println("COSMOS_SMOKE: skysame summary: " + line);
                System.out.println("COSMOS_SMOKE: skysame: " + differing + " pixels differ in all (must be 0)");
                CosmosClientSmoke.require(differing == 0, "skysame: the sky drawn the usual way must be the same to the pixel as with nothing left out (" + differing + " pixels differ)");
                return true;
            }
            default -> { return true; }
        }
        return false;
    }

    private static void launchFromEdge() {
        CosmosClientSmoke.server(player -> {
            if (!player.level().dimension().equals(Level.OVERWORLD)) return;
            player.teleportTo(player.getX(), CelestialBodies.EARTH.exitAltitude() + 1, player.getZ());
            SpaceTravel.launch(player, CelestialBodies.EARTH);
        });
    }

    private static void visit(Minecraft game, Place p) {
        if (ticks == 1) {
            readyFor = 0;
            outInSpace = false;
            CosmosClientSmoke.server(player -> {
                player.server.overworld().setDayTime(p.dayTime);
                if (p.world == null) return;
                ServerLevel level = player.server.getLevel(p.world);
                double x = p.world == Level.OVERWORLD ? player.server.overworld().getSharedSpawnPos().getX() + 0.5 : 0.5;
                double z = p.world == Level.OVERWORLD ? player.server.overworld().getSharedSpawnPos().getZ() + 0.5 : 0.5;
                level.getChunk((int) Math.floor(x) >> 4, (int) Math.floor(z) >> 4);
                double y = Double.isNaN(p.y) ? level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z)) + 1 : p.y;
                player.teleportTo(level, x, y, z, 0, 10);
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
            });
            if (p.world == null) launchFromEdge();
            System.out.println("COSMOS_SMOKE: skysame " + p.name + ": going there");
            return;
        }
        if (p.world == null) {
            boolean inSpace = CosmosClientSmoke.ready(CelestialBodies.SPACE);
            if (inSpace && !outInSpace) {
                outInSpace = true;
                readyFor = 0;
                CosmosClientSmoke.server(player -> {
                    if (!player.level().dimension().equals(CelestialBodies.SPACE)) return;
                    Vec3 center = CelestialBodies.EARTH.center(player.level().getGameTime());
                    CosmosClientSmoke.look(player, center.add(new Vec3(0.6, 0.5, 0.62).normalize().scale(CelestialBodies.EARTH.halfSize() * 2.6)), center);
                    player.getAbilities().flying = true;
                    player.onUpdateAbilities();
                });
            }
            if (!inSpace && ticks % 300 == 0 && game.level != null && game.level.dimension().equals(Level.OVERWORLD)) {
                outInSpace = false;
                launchFromEdge();
            }
        }
        boolean there = p.world == null ? outInSpace && CosmosClientSmoke.ready(CelestialBodies.SPACE)
                : CosmosClientSmoke.ready(p.world) && (Double.isNaN(p.y) || Math.abs(game.player.getY() - p.y) < 2);
        there = there && (p.world == null || game.levelRenderer.hasRenderedAllSections());
        readyFor = there ? readyFor + 1 : 0;
        if (!there && ticks % 400 == 0) System.out.println("COSMOS_SMOKE: skysame " + p.name + ": not there yet: in "
                + (game.level == null ? "no world" : game.level.dimension().location()) + ", screen " + game.screen
                + (game.player == null ? "" : String.format(Locale.ROOT, ", Y %.1f", game.player.getY())) + ", " + game.levelRenderer.getSectionStatistics());
        CosmosClientSmoke.require(ticks < 6000, "skysame " + p.name + ": never got there");
        if (readyFor < 200) return;
        var camera = game.gameRenderer.getMainCamera();
        float partial = game.getTimer().getGameTimeDeltaPartialTick(false);
        System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: skysame %s: in %s at %.1f %.1f %.1f, day time %d, stand-in tiles %d",
                p.name, game.level.dimension().location(), game.player.getX(), game.player.getY(), game.player.getZ(), game.level.getDayTime(),
                SurfaceTerrainBridge.tileCount(CelestialBodies.EARTH)));
        int width = game.getWindow().getWidth(), height = game.getWindow().getHeight();
        Matrix4f turn = new Matrix4f().rotation(camera.rotation().conjugate(new Quaternionf()));
        Matrix4f projection = game.gameRenderer.getProjectionMatrix(game.options.fov().get());
        Matrix4f quarter = new Matrix4f().setPerspective((float) (Math.PI / 2), 1, 0.05f, 1000);
        int views = 0;
        long placeDiffering = 0, drawn = 0, leftOut = 0;
        Runnable[] draws = new Runnable[7];
        Matrix4f[] lenses = new Matrix4f[7];
        int[] widths = new int[7], heights = new int[7];
        String[] tags = new String[7];
        for (int v = 0; v < 7; v++) {
            Matrix4f look = v == 0 ? turn : new Matrix4f().setLookAt(0, 0, 0, (float) ROUND[v - 1][0], (float) ROUND[v - 1][1], (float) ROUND[v - 1][2],
                    (float) ROUND[v - 1][3], (float) ROUND[v - 1][4], (float) ROUND[v - 1][5]);
            Matrix4f lens = v == 0 ? projection : quarter;
            lenses[v] = lens;
            widths[v] = v == 0 ? width : 1024;
            heights[v] = v == 0 ? height : 1024;
            tags[v] = v == 0 ? "view" : ROUND_TAGS[v - 1];
            draws[v] = () -> game.level.effects().renderSky(game.level, (int) game.level.getGameTime(), partial, look, camera, lens, false, () -> {});
        }
        for (int v = 0; v < 7; v++) {
            NativeImage[] pictures = new NativeImage[WAYS.length];
            for (int w = 0; w < WAYS.length; w++) {
                long drawnBefore = SkyCull.quadsDrawn, leftBefore = SkyCull.quadsLeftOut;
                pictures[w] = picture(widths[v], heights[v], lenses[v], draws[v], WAYS[w]);
                if (w == 0) { drawn += SkyCull.quadsDrawn - drawnBefore; leftOut += SkyCull.quadsLeftOut - leftBefore; }
            }
            int[] first = pictures[0].getPixelsRGBA();
            for (int w = 1; w < WAYS.length; w++) {
                int[] other = pictures[w].getPixelsRGBA();
                int differ = 0;
                for (int i = 0; i < first.length; i++) if (first[i] != other[i]) differ++;
                if (differ > 0) {
                    placeDiffering += differ;
                    var dir = game.gameDirectory.toPath().resolve("screenshots");
                    try {
                        Files.createDirectories(dir);
                        pictures[0].writeToFile(dir.resolve("skysame-" + p.name + "-" + tags[v] + "-usual.png"));
                        pictures[w].writeToFile(dir.resolve("skysame-" + p.name + "-" + tags[v] + "-" + WAYS[w] + ".png"));
                    } catch (IOException failed) {
                        System.out.println("COSMOS_SMOKE: skysame: could not write the differing pictures: " + failed);
                    }
                    System.out.println(String.format(Locale.ROOT, "COSMOS_SMOKE: skysame %s %s: %s differs from usual in %d of %d pixels",
                            p.name, tags[v], WAYS[w], differ, first.length));
                }
            }
            if (v == 0) {
                try {
                    Files.createDirectories(game.gameDirectory.toPath().resolve("screenshots"));
                    pictures[0].writeToFile(game.gameDirectory.toPath().resolve("screenshots").resolve("skysame-" + p.name + "-view.png"));
                } catch (IOException failed) {
                    System.out.println("COSMOS_SMOKE: skysame: could not write the view: " + failed);
                }
            }
            for (NativeImage picture : pictures) if (picture != null) picture.close();
            views++;
        }
        differing += placeDiffering;
        String times = time(draws, lenses, widths, heights);
        String line = String.format(Locale.ROOT, "%s: %d views, %d pixels differ; quads drawn the usual way %d, left out %d; %s",
                p.name, views, placeDiffering, drawn, leftOut, times);
        System.out.println("COSMOS_SMOKE: skysame " + line);
        SUMMARY.add(line);
        place++;
        ticks = 0;
    }

    private static String time(Runnable[] draws, Matrix4f[] lenses, int[] widths, int[] heights) {
        StringBuilder out = new StringBuilder("on the processor, median ms a draw");
        for (int group = 0; group < 2; group++) {
            int from = group == 0 ? 0 : 1, to = group == 0 ? 1 : 7;
            double[] usual = new double[TIMED * (to - from)], whole = new double[TIMED * (to - from)];
            int n = 0;
            for (int v = from; v < to; v++) {
                var target = new TextureTarget(widths[v], heights[v], true, Minecraft.ON_OSX);
                try {
                    for (int k = 0; k < WARM_UP + TIMED; k++) {
                        double a = drawTimed(target, lenses[v], draws[v], "usual");
                        double b = drawTimed(target, lenses[v], draws[v], "whole");
                        if (k >= WARM_UP) { usual[n] = a; whole[n] = b; n++; }
                    }
                } finally {
                    target.destroyBuffers();
                }
            }
            Arrays.sort(usual, 0, n);
            Arrays.sort(whole, 0, n);
            out.append(String.format(Locale.ROOT, group == 0 ? "; the view: usual %.3f, nothing left out %.3f"
                    : "; six ways round: usual %.3f, nothing left out %.3f", usual[n / 2], whole[n / 2]));
        }
        return out.toString();
    }

    private static double drawTimed(TextureTarget target, Matrix4f lens, Runnable draw, String way) {
        GL11.glFinish();
        long start = System.nanoTime();
        drawInto(target, lens, draw, way);
        return (System.nanoTime() - start) / 1e6;
    }

    private static NativeImage picture(int w, int h, Matrix4f lens, Runnable draw, String way) {
        var target = new TextureTarget(w, h, true, Minecraft.ON_OSX);
        drawInto(target, lens, draw, way);
        var image = new NativeImage(w, h, false);
        RenderSystem.bindTexture(target.getColorTextureId());
        image.downloadTexture(0, false);
        image.flipY();
        target.destroyBuffers();
        return image;
    }

    private static void drawInto(TextureTarget target, Matrix4f lens, Runnable draw, String way) {
        var game = Minecraft.getInstance();
        target.setClearColor(0, 0, 0, 1);
        target.clear(Minecraft.ON_OSX);
        target.bindWrite(true);
        Matrix4f oldProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting oldSorting = RenderSystem.getVertexSorting();
        RenderSystem.setProjectionMatrix(lens, VertexSorting.DISTANCE_TO_ORIGIN);
        var modelView = RenderSystem.getModelViewStack();
        modelView.pushMatrix();
        modelView.identity();
        RenderSystem.applyModelViewMatrix();
        boolean paused = game.isPaused();
        try {
            long now = System.nanoTime();
            DISK_SECONDS.setDouble(null, DISK_HELD);
            DISK_NANOS.setLong(null, now);
            FLOW_CYCLES.setDouble(null, FLOW_HELD);
            FLOW_NANOS.setLong(null, now);
            PAUSE.setBoolean(game, true);
            SpaceSkyRenderer.leaveNothingOut = way.equals("whole");
            draw.run();
        } catch (IllegalAccessException failed) {
            throw new IllegalStateException(failed);
        } finally {
            try {
                SpaceSkyRenderer.leaveNothingOut = false;
                PAUSE.setBoolean(game, paused);
            } catch (IllegalAccessException failed) {
                throw new IllegalStateException(failed);
            }
            modelView.popMatrix();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(oldProjection, oldSorting);
            RenderSystem.setShaderColor(1, 1, 1, 1);
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
            RenderSystem.enableDepthTest();
            game.getMainRenderTarget().bindWrite(true);
        }
    }

    private static void next() { step++; ticks = 0; System.out.println("COSMOS_SMOKE: skysame step " + step); }

    private SkySameSmoke() {}
}
