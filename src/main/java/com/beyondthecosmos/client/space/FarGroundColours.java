package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CubeFace;
import com.beyondthecosmos.space.PlanetShape;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** The far ground's colours, slot by slot, a slot for each region of a world's ground. */
final class FarGroundColours {
    static final int SLOTS = 64;
    private static final int LOOKS = 4;
    private static final int TRUSTED = 12;

    private static final class Seen {
        final double[][] block = new double[SLOTS][3];
        final int[] count = new int[SLOTS];
    }
    private static final Map<String, Seen> SEEN = new HashMap<>();
    private static final Map<String, double[][]> REGIONS = new ConcurrentHashMap<>();
    private static final float[] ONE = {1, 1, 1};
    record Faces(int[][] pixels, int size) {}
    private static final Map<String, Faces> FACES = new HashMap<>();
    private static final Map<BlockState, Integer> BLOCKS = new HashMap<>();
    private static DynamicTexture table;
    private static String tableOf;
    private static boolean changed = true;
    private static int lava = -1;

    static void enter(Minecraft game, CelestialBody body) {
        faces(game, body);
        if (!body.id().equals(tableOf)) { tableOf = body.id(); changed = true; }
    }

    @Nullable
    static Faces faces(Minecraft game, CelestialBody body) {
        if (FACES.containsKey(body.id())) return FACES.get(body.id());
        Faces faces = null;
        try {
            int[][] pixels = new int[6][];
            int size = 0;
            for (CubeFace face : CubeFace.values()) {
                var resource = game.getResourceManager().getResource(body.textureForFace(face));
                if (resource.isEmpty()) throw new IllegalStateException("no " + body.textureForFace(face));
                try (var stream = resource.get().open(); NativeImage image = NativeImage.read(stream)) {
                    if (size == 0) size = image.getWidth();
                    if (image.getWidth() != size || image.getHeight() != size) throw new IllegalStateException(body.textureForFace(face) + " is not " + size + " square");
                    int[] facePixels = new int[size * size];
                    for (int y = 0; y < size; y++) for (int x = 0; x < size; x++) {
                        int p = image.getPixelRGBA(x, y);
                        facePixels[x + y * size] = (p & 255) << 16 | (p >> 8 & 255) << 8 | (p >> 16 & 255);
                    }
                    pixels[face.ordinal()] = facePixels;
                }
            }
            faces = new Faces(pixels, size);
        } catch (Exception failed) {
            BeyondTheCosmos.LOGGER.warn("The far ground of {} has no painted map to fall back on: {}", body.id(), failed.toString());
        }
        FACES.put(body.id(), faces);
        return faces;
    }

    static int painted(@Nullable Faces faces, CelestialBody body, double x, double z) {
        if (faces == null) return 0x808080;
        Vec3 d = body.bodyDirectionAt(x, z);
        CubeFace face = CubeFace.facing(d);
        var frame = face.frame();
        double up = d.dot(frame.up());
        if (up <= 1.0E-9) return 0x808080;
        double u = d.dot(frame.east()) / up, v = d.dot(frame.north()) / up;
        int size = faces.size();
        int px = Mth.clamp((int) ((u + 1) / 2 * size), 0, size - 1), py = Mth.clamp((int) ((1 - v) / 2 * size), 0, size - 1);
        return faces.pixels()[face.ordinal()][px + py * size];
    }

    static void learn(Minecraft game, CelestialBody body, FarGroundLand.Sampler land) {
        var level = game.level;
        var player = game.player;
        if (level == null || player == null) return;
        int radius = game.options.getEffectiveRenderDistance() * 16 - 24;
        if (radius < 16) return;
        Seen seen = SEEN.computeIfAbsent(body.id(), id -> new Seen());
        var random = ThreadLocalRandom.current();
        var pos = new BlockPos.MutableBlockPos();
        double[] out = new double[2];
        for (int look = 0; look < LOOKS; look++) {
            double angle = random.nextDouble() * 2 * Math.PI, away = Math.sqrt(random.nextDouble()) * radius;
            int x = Mth.floor(player.getX() + Math.cos(angle) * away), z = Mth.floor(player.getZ() + Math.sin(angle) * away);
            var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null) continue;
            int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
            if (top < level.getMinBuildHeight()) continue;
            BlockState state = chunk.getBlockState(pos.set(x, top, z));
            if (state.isAir() || !state.getFluidState().isEmpty()) continue;
            land.sample(x, z, out);
            int slot = (int) out[1];
            if (slot < 0 || slot >= SLOTS || slot == FarGroundLand.LAVA || Math.abs(top + 1 - out[0]) > 1.5) continue;
            int colour = block(game, state);
            for (int c = 0; c < 3; c++) seen.block[slot][c] += channel(colour, c);
            seen.count[slot]++;
            if (seen.count[slot] == TRUSTED || seen.count[slot] % 64 == 0) changed = true;
        }
    }

    static int table(CelestialBody body) {
        if (table == null) {
            table = new DynamicTexture(SLOTS, 1, true);
            changed = true;
        }
        if (!body.id().equals(tableOf)) { tableOf = body.id(); changed = true; }
        if (changed) {
            changed = false;
            Seen seen = SEEN.get(body.id());
            NativeImage pixels = table.getPixels();
            for (int slot = 0; slot < SLOTS; slot++) {
                boolean known = seen != null && seen.count[slot] >= TRUSTED;
                int r = 0, g = 0, b = 0;
                if (known) {
                    r = (int) Math.round(seen.block[slot][0] / seen.count[slot]);
                    g = (int) Math.round(seen.block[slot][1] / seen.count[slot]);
                    b = (int) Math.round(seen.block[slot][2] / seen.count[slot]);
                }
                pixels.setPixelRGBA(slot, 0, (known ? 0xFF000000 : 0) | b << 16 | g << 8 | r);
            }
            table.upload();
        }
        return table.getId();
    }

    static float[] gain(CelestialBody body) {
        Seen seen = SEEN.get(body.id());
        double[][] regions = REGIONS.get(regionsKey(body, PlanetShape.current()));
        if (seen == null || regions == null) return ONE;
        double blocks = 0, map = 0;
        for (int slot = 0; slot < SLOTS; slot++) {
            double n = seen.count[slot], m = regions[slot][3];
            if (n < TRUSTED || m < 8) continue;
            blocks += n * luminance(seen.block[slot][0] / n, seen.block[slot][1] / n, seen.block[slot][2] / n);
            map += n * luminance(regions[slot][0] / m, regions[slot][1] / m, regions[slot][2] / m);
        }
        if (map <= 0) return ONE;
        float gain = (float) Math.clamp(blocks / map, 0.5, 1.5);
        return new float[] {gain, gain, gain};
    }
    private static double luminance(double r, double g, double b) { return 0.2126 * r + 0.7152 * g + 0.0722 * b; }
    private static String regionsKey(CelestialBody body, PlanetShape shape) { return body.id() + "/" + shape; }

    static void regions(CelestialBody body, PlanetShape shape, FarGroundLand.Sampler land, @Nullable Faces faces) {
        String key = regionsKey(body, shape);
        if (faces == null || REGIONS.containsKey(key)) return;
        double[][] sums = new double[SLOTS][4];
        double[] out = new double[2];
        var random = new Random(4242);
        for (int k = 0; k < 6000; k++) {
            double up = random.nextDouble() * 2 - 1, round = random.nextDouble() * 2 * Math.PI, across = Math.sqrt(1 - up * up);
            Vec3 d = new Vec3(across * Math.cos(round), up, across * Math.sin(round));
            double toFace = body.halfSize() / Math.max(Math.abs(d.x), Math.max(Math.abs(d.y), Math.abs(d.z)));
            Vec3 ground = body.surfacePosition(body.center(0).add(body.toSpaceDirection(d.scale(toFace), 0)), 0, 0, 0);
            land.sample(ground.x, ground.z, out);
            int slot = (int) out[1];
            if (slot < 0 || slot >= SLOTS || slot == FarGroundLand.LAVA) continue;
            int paint = painted(faces, body, ground.x, ground.z);
            for (int c = 0; c < 3; c++) sums[slot][c] += channel(paint, c);
            sums[slot][3]++;
        }
        REGIONS.put(key, sums);
    }

    static String describe(CelestialBody body) {
        Seen seen = SEEN.get(body.id());
        float[] gain = gain(body);
        StringBuilder text = new StringBuilder(String.format(Locale.ROOT, "gain %.2f; regions trusted:", gain[0]));
        if (seen != null) for (int slot = 0; slot < SLOTS; slot++) {
            int n = seen.count[slot];
            if (n < TRUSTED) continue;
            text.append(String.format(Locale.ROOT, " %d: %d (%.0f, %.0f, %.0f)", slot, n, seen.block[slot][0] / n, seen.block[slot][1] / n, seen.block[slot][2] / n));
        }
        return text.toString();
    }

    static int lava(Minecraft game) {
        if (lava < 0) lava = block(game, Blocks.LAVA.defaultBlockState());
        return lava;
    }

    static int block(Minecraft game, BlockState state) {
        Integer known = BLOCKS.get(state);
        if (known != null) return known;
        double r = 0, g = 0, b = 0, weight = 0;
        var model = game.getBlockRenderer().getBlockModel(state);
        for (int variant = 0; variant < 4; variant++) {
            var quads = model.getQuads(state, Direction.UP, RandomSource.create(4321L + variant));
            TextureAtlasSprite sprite = quads.isEmpty() ? model.getParticleIcon() : quads.getFirst().getSprite();
            NativeImage image = sprite.contents().getOriginalImage();
            for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) {
                int p = image.getPixelRGBA(x, y);
                double a = (p >>> 24) / 255.0;
                if (a < 0.1) continue;
                r += a * Math.pow((p & 255) / 255.0, 2.2);
                g += a * Math.pow((p >> 8 & 255) / 255.0, 2.2);
                b += a * Math.pow((p >> 16 & 255) / 255.0, 2.2);
                weight += a;
            }
        }
        int colour = weight <= 0 ? 0x808080 : encode(r / weight) << 16 | encode(g / weight) << 8 | encode(b / weight);
        BLOCKS.put(state, colour);
        return colour;
    }
    private static int encode(double linear) { return Mth.clamp((int) Math.round(255 * Math.pow(linear, 1 / 2.2)), 0, 255); }
    private static double channel(int rgb, int c) { return rgb >> (16 - 8 * c) & 255; }

    static void clear() {
        SEEN.clear();
        FACES.clear();
        BLOCKS.clear();
        tableOf = null;
        changed = true;
    }

    private FarGroundColours() {}
}
