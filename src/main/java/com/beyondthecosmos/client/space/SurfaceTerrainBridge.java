package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.compat.ShaderPacks;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.TerrainPreview;
import com.beyondthecosmos.space.TerrainRequest;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

/** The surface's real blocks. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class SurfaceTerrainBridge {
    private record Tile(TerrainPreview data, VertexBuffer mesh, long sampledAt, int missing, TextureAtlasSprite atlas) {}
    private record Material(TextureAtlasSprite top, boolean topTinted, TextureAtlasSprite side, boolean sideTinted,
                            TextureAtlasSprite filler, boolean leaves) {}
    private static final Map<String, Map<Long, Tile>> TILES = new HashMap<>();
    private static final Map<String, Vec3> ANCHORS = new HashMap<>();
    private static final int SAMPLES_PER_TICK = 2, ARRIVAL_SAMPLES_PER_TICK = 8, MAX_TILES = 120, MAX_SIDE_BLOCKS = 6;
    private static int driftTicks;
    public static int renderedFrames;
    public static boolean testNoSampling, testNoDrawing;
    public static int sampledTiles;
    public static int builtMeshes, keptMeshes;
    public static final Matrix4f surfaceProjection = new Matrix4f();
    public static float surfaceShrink;
    public static boolean testHide;

    public static boolean hasTerrain(CelestialBody body) { return !tiles(body).isEmpty(); }
    public static int tileCount(CelestialBody body) { return tiles(body).size(); }
    public static Vec3 surfaceAnchor(CelestialBody body) { return ANCHORS.getOrDefault(body.id(), Vec3.ZERO); }
    public static int columnsNear(CelestialBody body, double radius) {
        Vec3 anchor = surfaceAnchor(body);
        int columns = 0;
        for (Tile tile : tiles(body).values()) {
            var data = tile.data;
            for (int z = 0; z < TerrainPreview.TILE; z++) for (int x = 0; x < TerrainPreview.TILE; x++) {
                double dx = data.x() + x + 0.5 - anchor.x, dz = data.z() + z + 0.5 - anchor.z;
                if (dx * dx + dz * dz <= radius * radius && data.states()[x + z * data.width()] != 0) columns++;
            }
        }
        return columns;
    }
    private static Map<Long, Tile> tiles(CelestialBody body) { return TILES.computeIfAbsent(body.id(), id -> new HashMap<>()); }
    private static long key(int x, int z) { return (((long) (x >> 6)) << 32) ^ ((z >> 6) & 0xffffffffL); }

    static double lowest(CelestialBody body) {
        if (CelestialBodies.giant(body)) return Double.MAX_VALUE;
        if (body == CelestialBodies.VENUS) return body.exitAltitude() - 192;
        int reach = Minecraft.getInstance().options.getEffectiveRenderDistance() * 16;
        return Math.min(body.exitAltitude() - 192, CelestialBody.SURFACE_DATUM + reach - 32);
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null) return;
        long time = game.level.getGameTime();
        var surface = CelestialBodies.forSurface(game.level.dimension());
        if (surface.isPresent()) {
            var body = surface.get();
            if (game.player.getY() < lowest(body) || testNoSampling) return;
            ANCHORS.put(body.id(), new Vec3(game.player.getX(), 0, game.player.getZ()));
            sampleLoaded(game, body, time);
            evict(body);
        } else if (game.level.dimension().equals(CelestialBodies.SPACE)) {
            Vec3 place = SpaceFrame.toTrue(game.player.position(), time);
            for (var body : CelestialBodies.ALL) {
                Vec3 anchor = ANCHORS.get(body.id());
                if (anchor == null || body.distanceToSurface(place, time) > 180) continue;
                Vec3 mapped = body.surfacePosition(place, anchor.x, 0, time);
                if (Math.hypot(mapped.x - anchor.x, mapped.z - anchor.z) > 96) {
                    if (++driftTicks > 10) { ANCHORS.put(body.id(), new Vec3(mapped.x, 0, mapped.z)); driftTicks = 0; }
                } else driftTicks = 0;
                if (time % 10 == 0) PacketDistributor.sendToServer(
                        new TerrainRequest(body.id(), (int) Math.floor(mapped.x), (int) Math.floor(mapped.z)));
                evict(body);
            }
        }
    }

    private static void sampleLoaded(Minecraft game, CelestialBody body, long time) {
        int radius = Math.min(game.options.getEffectiveRenderDistance(), 16) * 16;
        double px = game.player.getX(), pz = game.player.getZ();
        var candidates = new ArrayList<int[]>();
        for (int x = TerrainPreview.tileOrigin(px - radius); x <= px + radius; x += TerrainPreview.TILE) {
            for (int z = TerrainPreview.tileOrigin(pz - radius); z <= pz + radius; z += TerrainPreview.TILE) {
                double dx = x + 32 - px, dz = z + 32 - pz;
                if (dx * dx + dz * dz > (radius + 46.0) * (radius + 46.0)) continue;
                Tile tile = tiles(body).get(key(x, z));
                long age = tile == null ? Long.MAX_VALUE : time - tile.sampledAt;
                boolean stale = tile == null || age < 0 || age > 400 || (tile.missing > 0 && age > 20);
                if (stale) candidates.add(new int[] {x, z, (int) (dx * dx + dz * dz)});
            }
        }
        candidates.sort(Comparator.comparingInt(candidate -> candidate[2]));
        int samples = AheadChunks.justArrived() ? ARRIVAL_SAMPLES_PER_TICK : SAMPLES_PER_TICK;
        for (int i = 0; i < Math.min(samples, candidates.size()); i++) {
            int x0 = candidates.get(i)[0], z0 = candidates.get(i)[1];
            if (tiles(body).containsKey(key(x0, z0)) || anyChunkLoaded(game, x0, z0)) store(TerrainPreview.sampleTile(body.id(), game.level, x0, z0), time);
            sampledTiles++;
        }
    }
    private static boolean anyChunkLoaded(Minecraft game, int x0, int z0) {
        var chunks = game.level.getChunkSource();
        for (int cz = z0 >> 4; cz <= (z0 + TerrainPreview.TILE) >> 4; cz++)
            for (int cx = x0 >> 4; cx <= (x0 + TerrainPreview.TILE) >> 4; cx++)
                if (chunks.getChunkNow(cx, cz) != null) return true;
        return false;
    }

    public static void receive(TerrainPreview data) {
        var game = Minecraft.getInstance();
        if (game.level == null) return;
        var body = CelestialBodies.ALL.stream().filter(b -> b.id().equals(data.body())).findFirst();
        if (body.isEmpty() || data.step() != 1 || data.width() != TerrainPreview.TILE + 1) return;
        ANCHORS.putIfAbsent(data.body(), new Vec3(data.x() + 32, 0, data.z() + 32));
        store(data, game.level.getGameTime());
    }

    private static void store(TerrainPreview data, long time) {
        var tiles = TILES.computeIfAbsent(data.body(), id -> new HashMap<>());
        long key = key(data.x(), data.z());
        Tile old = tiles.get(key);
        if (old != null) {
            int[] heights = data.heights(), states = data.states(), colors = data.colors();
            int[] oldHeights = old.data.heights(), oldStates = old.data.states(), oldColors = old.data.colors();
            for (int i = 0; i < states.length; i++) if (states[i] == 0 && oldStates[i] != 0) {
                heights[i] = oldHeights[i]; states[i] = oldStates[i]; colors[i] = oldColors[i];
            }
        }
        int missing = 0;
        for (int z = 0; z < TerrainPreview.TILE; z++) for (int x = 0; x < TerrainPreview.TILE; x++)
            if (data.states()[x + z * data.width()] == 0) missing++;
        if (missing == TerrainPreview.TILE * TerrainPreview.TILE) return;
        TextureAtlasSprite atlas = sprite(Minecraft.getInstance(), "block/white_concrete");
        if (old != null && old.atlas == atlas && Arrays.equals(old.data.heights(), data.heights())
                && Arrays.equals(old.data.states(), data.states()) && Arrays.equals(old.data.colors(), data.colors())) {
            tiles.put(key, new Tile(old.data, old.mesh, time, missing, old.atlas));
            keptMeshes++;
            return;
        }
        VertexBuffer mesh = build(data);
        if (mesh == null) return;
        builtMeshes++;
        Tile previous = tiles.put(key, new Tile(data, mesh, time, missing, atlas));
        if (previous != null) previous.mesh.close();
    }

    private static void evict(CelestialBody body) {
        Vec3 anchor = ANCHORS.get(body.id());
        if (anchor == null) return;
        var tiles = tiles(body);
        if (tiles.size() <= MAX_TILES) return;
        var order = new ArrayList<>(tiles.entrySet());
        order.sort(Comparator.comparingDouble(entry -> -Math.hypot(entry.getValue().data.x() + 32 - anchor.x, entry.getValue().data.z() + 32 - anchor.z)));
        for (int i = 0; i < order.size() && tiles.size() > MAX_TILES; i++) {
            tiles.remove(order.get(i).getKey()).mesh.close();
        }
    }

    @Nullable
    private static VertexBuffer build(TerrainPreview data) {
        MeshData mesh = mesh(data);
        if (mesh == null) return null;
        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        buffer.bind(); buffer.upload(mesh); VertexBuffer.unbind();
        return buffer;
    }

    @Nullable
    private static MeshData mesh(TerrainPreview data) {
        var game = Minecraft.getInstance();
        var builder = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        var materials = new Int2ObjectOpenHashMap<Material>();
        var random = RandomSource.create(4321);
        int width = data.width();
        int[] states = data.states(), colors = data.colors(), heights = data.heights();
        TextureAtlasSprite backing = sprite(game, "block/white_concrete");
        for (int z = 0; z < TerrainPreview.TILE; z++) for (int x = 0; x < TerrainPreview.TILE; x++) {
            int index = x + z * width;
            int stateId = states[index];
            if (stateId == 0) continue;
            Material material = materials.computeIfAbsent(stateId, id -> material(game, Block.BLOCK_STATE_REGISTRY.byId(id), random));
            int color = colors[index];
            float y = heights[index];
            quad(builder, material.top, material.topTinted ? color : 0xFFFFFF, 1, x, y, z, x, y, z + 1, x + 1, y, z + 1, x + 1, y, z);
            if (material.leaves) quad(builder, backing, darken(color, 0.55f), 1,
                    x, y - 0.06f, z, x, y - 0.06f, z + 1, x + 1, y - 0.06f, z + 1, x + 1, y - 0.06f, z);
            sides(builder, states, heights, colors, materials, random, index, index + 1, x + 1, z, true);
            sides(builder, states, heights, colors, materials, random, index, index + width, x, z + 1, false);
        }
        return builder.build();
    }

    private static void sides(BufferBuilder builder, int[] states, int[] heights, int[] colors, Int2ObjectOpenHashMap<Material> materials,
                              RandomSource random, int a, int b, int lineX, int lineZ, boolean alongZ) {
        if (states[a] == 0 || states[b] == 0) return;
        int ha = heights[a], hb = heights[b];
        if (ha == hb) return;
        int tall = ha > hb ? a : b;
        int high = Math.max(ha, hb), low = Math.min(ha, hb);
        var game = Minecraft.getInstance();
        Material material = materials.computeIfAbsent(states[tall], id -> material(game, Block.BLOCK_STATE_REGISTRY.byId(id), random));
        int color = colors[tall];
        float shade = alongZ ? 0.6f : 0.8f;
        if (material.leaves) low = Math.max(low, high - 3);
        int blocks = 0;
        for (int top = high; top > low; top--, blocks++) {
            int bottom = blocks >= MAX_SIDE_BLOCKS - 1 ? low : top - 1;
            TextureAtlasSprite sprite = blocks == 0 ? material.side : material.filler;
            boolean tinted = blocks == 0 ? material.sideTinted : material.filler == material.side && material.sideTinted;
            int tint = tinted ? color : 0xFFFFFF;
            if (alongZ) wall(builder, sprite, tint, shade, lineX, top, lineZ, lineX, top, lineZ + 1, lineX, bottom, lineZ + 1, lineX, bottom, lineZ);
            else wall(builder, sprite, tint, shade, lineX, top, lineZ, lineX + 1, top, lineZ, lineX + 1, bottom, lineZ, lineX, bottom, lineZ);
            top = bottom + 1;
            if (bottom == low) break;
        }
    }

    private static void quad(BufferBuilder buffer, TextureAtlasSprite sprite, int color, float shade, float x0, float y0, float z0,
                             float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3) {
        float u0 = sprite.getU0(), u1 = sprite.getU1(), v0 = sprite.getV0(), v1 = sprite.getV1();
        int r = (int) (((color >> 16) & 255) * shade), g = (int) (((color >> 8) & 255) * shade), b = (int) ((color & 255) * shade);
        buffer.addVertex(x0, y0, z0).setUv(u0, v0).setColor(r, g, b, 255);
        buffer.addVertex(x1, y1, z1).setUv(u0, v1).setColor(r, g, b, 255);
        buffer.addVertex(x2, y2, z2).setUv(u1, v1).setColor(r, g, b, 255);
        buffer.addVertex(x3, y3, z3).setUv(u1, v0).setColor(r, g, b, 255);
    }

    private static void wall(BufferBuilder buffer, TextureAtlasSprite sprite, int color, float shade, float x0, float y0, float z0,
                             float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3) {
        float u0 = sprite.getU0(), u1 = sprite.getU1(), v0 = sprite.getV0(), v1 = sprite.getV1();
        int r = (int) (((color >> 16) & 255) * shade), g = (int) (((color >> 8) & 255) * shade), b = (int) ((color & 255) * shade);
        buffer.addVertex(x0, y0, z0).setUv(u0, v0).setColor(r, g, b, 255);
        buffer.addVertex(x1, y1, z1).setUv(u1, v0).setColor(r, g, b, 255);
        buffer.addVertex(x2, y2, z2).setUv(u1, v1).setColor(r, g, b, 255);
        buffer.addVertex(x3, y3, z3).setUv(u0, v1).setColor(r, g, b, 255);
    }

    private static Material material(Minecraft game, BlockState state, RandomSource random) {
        if (state.getFluidState().is(FluidTags.WATER)) {
            var water = sprite(game, "block/water_still");
            return new Material(water, true, water, true, water, false);
        }
        if (state.is(Blocks.LAVA)) {
            var lava = sprite(game, "block/lava_still");
            return new Material(lava, false, lava, false, lava, false);
        }
        var model = game.getBlockRenderer().getBlockModel(state);
        var top = model.getQuads(state, Direction.UP, random);
        var side = model.getQuads(state, Direction.NORTH, random);
        TextureAtlasSprite topSprite = top.isEmpty() ? model.getParticleIcon() : top.getFirst().getSprite();
        boolean topTinted = !top.isEmpty() && top.getFirst().isTinted();
        TextureAtlasSprite sideSprite = side.isEmpty() ? topSprite : side.getFirst().getSprite();
        boolean sideTinted = side.isEmpty() ? topTinted : side.getFirst().isTinted();
        boolean soil = state.is(Blocks.GRASS_BLOCK) || state.is(Blocks.PODZOL) || state.is(Blocks.MYCELIUM) || state.is(Blocks.DIRT_PATH);
        return new Material(topSprite, topTinted, sideSprite, sideTinted, soil ? sprite(game, "block/dirt") : sideSprite,
                state.is(BlockTags.LEAVES));
    }
    private static TextureAtlasSprite sprite(Minecraft game, String path) {
        return game.getTextureAtlas(InventoryMenu.BLOCK_ATLAS).apply(ResourceLocation.withDefaultNamespace(path));
    }
    private static int darken(int color, float amount) {
        return ((int) (((color >> 16) & 255) * amount) << 16) | ((int) (((color >> 8) & 255) * amount) << 8) | (int) ((color & 255) * amount);
    }
    static float daylight(CelestialBody body) {
        var level = Minecraft.getInstance().level;
        if (level != null && body == CelestialBodies.MOON && level.dimension().equals(CelestialBodies.MOON_DIMENSION))
            return MoonDimensionEffects.daylight(level, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        if (level != null && body == CelestialBodies.MARS && level.dimension().equals(CelestialBodies.MARS_DIMENSION))
            return MarsDimensionEffects.daylight(level, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        if (level != null && body == CelestialBodies.VENUS && level.dimension().equals(CelestialBodies.VENUS_DIMENSION))
            return VenusDimensionEffects.daylight(level, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        if (level != null && body == CelestialBodies.MERCURY && level.dimension().equals(CelestialBodies.MERCURY_DIMENSION))
            return MercuryDimensionEffects.daylight(level, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        if (level != null && CelestialBodies.airlessMoonWorld(body) && level.dimension().equals(body.surfaceDimension()))
            return IcyMoonDimensionEffects.daylight(level, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        if (level != null && CelestialBodies.giant(body) && level.dimension().equals(body.surfaceDimension()))
            return JupiterDimensionEffects.daylight(level, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
        if (level == null || body != CelestialBodies.EARTH) return 1;
        double fraction = Mth.frac(CelestialBodies.exactDayTime(level) / 24000.0 - 0.25);
        double angle = (fraction * 2 + (0.5 - Math.cos(fraction * Math.PI) / 2)) / 3;
        return (float) (0.2 + 0.8 * Math.clamp(Math.cos(angle * 2 * Math.PI) * 2 + 0.5, 0, 1));
    }
    static float[] daylightColour(CelestialBody body) {
        float light = daylight(body);
        var level = Minecraft.getInstance().level;
        if (level != null && body == CelestialBodies.MARS && level.dimension().equals(CelestialBodies.MARS_DIMENSION)) {
            float[] tint = MarsDimensionEffects.openGroundTint(level, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false));
            return new float[] {light * tint[0], light * tint[1], light * tint[2]};
        }
        if (level != null && CelestialBodies.giant(body) && level.dimension().equals(body.surfaceDimension()))
            light *= JupiterDimensionEffects.farSeaLight();
        return new float[] {light, light, light};
    }

    private static final ArrayList<Tile> DRAWN = new ArrayList<>();
    private static Matrix4f[] modelPool = new Matrix4f[0];
    private static Matrix4f[] models(int count) {
        if (modelPool.length < count) {
            var grown = Arrays.copyOf(modelPool, Math.max(count, modelPool.length * 2));
            for (int i = modelPool.length; i < grown.length; i++) grown[i] = new Matrix4f();
            modelPool = grown;
        }
        return modelPool;
    }

    static void render(CelestialBody body, SpaceScene scene, Matrix4f view, Matrix4f projection, @Nullable Vec3 surfaceEye) {
        var tiles = TILES.get(body.id());
        if (tiles == null || tiles.isEmpty() || testNoDrawing) return;
        Matrix4f[] models;
        float[] light;
        var list = DRAWN;
        list.clear();
        list.addAll(tiles.values());
        if (surfaceEye != null) {
            if (surfaceEye.y < lowest(body) || testHide) return;
            float k = 0.1f;
            models = models(list.size());
            for (int i = 0; i < list.size(); i++) {
                var data = list.get(i).data;
                models[i].identity().translation((float) ((data.x() - surfaceEye.x) * k), (float) (-surfaceEye.y * k),
                        (float) ((data.z() - surfaceEye.z) * k)).scale(k);
            }
            light = daylightColour(body);
            projection = SkyShrink.projection(projection, k);
            surfaceProjection.set(projection);
            surfaceShrink = k;
        } else {
            double distance = body.distanceToSurface(scene.observerPosition(), scene.gameTime());
            if (distance > 180 || distance < -16) return;
            Vec3 anchor = ANCHORS.get(body.id());
            if (anchor == null) return;
            var frame = body.frameAt(anchor.x, anchor.z, scene.gameTime());
            Vec3 anchorSpace = body.surfacePoint(anchor.x, anchor.z, scene.gameTime());
            double skyScale = 100 / Math.max(1, body.center(scene.gameTime()).distanceTo(scene.observerPosition()));
            double scale = skyScale / body.surfaceScale(), across = skyScale / body.groundScaleAt(anchor.z);
            Vec3 e = scene.directionToLocal(frame.east()).scale(across), u = scene.directionToLocal(frame.up()).scale(scale),
                    n = scene.directionToLocal(frame.north()).scale(across);
            Vec3 base = scene.directionToLocal(anchorSpace.subtract(scene.observerPosition())).scale(skyScale);
            models = models(list.size());
            for (int i = 0; i < list.size(); i++) {
                var data = list.get(i).data;
                Vec3 origin = base.add(e.scale(data.x() - anchor.x)).add(u.scale(-CelestialBody.SURFACE_DATUM)).add(n.scale(data.z() - anchor.z));
                models[i].set((float) e.x, (float) e.y, (float) e.z, 0, (float) u.x, (float) u.y, (float) u.z, 0,
                        (float) n.x, (float) n.y, (float) n.z, 0, (float) origin.x, (float) origin.y, (float) origin.z, 1);
            }
            Vec3 normal = PlanetLight.normal(anchorSpace.subtract(body.center(scene.gameTime())));
            Vec3 toCamera = base.normalize().scale(-1), toSun = scene.sunFrom(body);
            light = PlanetLight.ground(body, PlanetLight.sun(normal, toSun), scene.directionToLocal(normal).dot(toCamera),
                    scene.directionToLocal(toSun).dot(toCamera), PlanetLight.exposure(body, scene));
            projection = SkyShrink.projection(projection, (float) skyScale);
        }
        RenderSystem.enableDepthTest(); RenderSystem.depthMask(true); RenderSystem.enableCull(); RenderSystem.disableBlend();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(light[0], light[1], light[2], 1);
        RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);
        var clipped = surfaceEye != null ? StandInClip.forSurface(body, surfaceEye, view, surfaceShrink) : null;
        ShaderInstance covered = clipped == null && surfaceEye != null ? StandInCover.prepare(surfaceEye, view, surfaceShrink) : null;
        ShaderInstance using = clipped != null ? clipped : covered;
        RenderSystem.setShader(using != null ? () -> using : GameRenderer::getPositionTexColorShader);
        var shader = RenderSystem.getShader();
        if (shader == null || ShaderPacks.inUse()) {
            for (int i = 0; i < list.size(); i++) {
                var mesh = list.get(i).mesh;
                mesh.bind();
                mesh.drawWithShader(new Matrix4f(view).mul(models[i]), projection, shader);
            }
        } else {
            Matrix4f modelView = new Matrix4f();
            for (int i = 0; i < list.size(); i++) {
                var mesh = list.get(i).mesh;
                mesh.bind();
                modelView.set(view).mul(models[i]);
                if (i == 0) {
                    shader.setDefaultUniforms(VertexFormat.Mode.QUADS, modelView, projection, Minecraft.getInstance().getWindow());
                    shader.apply();
                } else if (shader.MODEL_VIEW_MATRIX != null) {
                    shader.MODEL_VIEW_MATRIX.set(modelView);
                    shader.MODEL_VIEW_MATRIX.upload();
                }
                mesh.draw();
            }
            shader.clear();
        }
        VertexBuffer.unbind();
        list.clear();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        RenderSystem.clear(256, Minecraft.ON_OSX);
        RenderSystem.depthMask(false); RenderSystem.disableDepthTest(); RenderSystem.enableCull();
        renderedFrames++;
    }

    static void anchorAt(CelestialBody body, Vec3 surfacePosition) {
        ANCHORS.put(body.id(), new Vec3(surfacePosition.x, 0, surfacePosition.z));
    }

    @SubscribeEvent public static void disconnected(ClientPlayerNetworkEvent.LoggingOut event) {
        TILES.values().forEach(tiles -> tiles.values().forEach(tile -> tile.mesh.close()));
        TILES.clear();
        DRAWN.clear();
        ANCHORS.clear();
    }
    private SurfaceTerrainBridge() {}
}
