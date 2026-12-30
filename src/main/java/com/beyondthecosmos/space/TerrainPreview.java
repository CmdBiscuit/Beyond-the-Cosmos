package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.AheadChunks;
import com.beyondthecosmos.client.space.CosmosTravelView;
import com.beyondthecosmos.client.space.SpaceCarry;
import com.beyondthecosmos.client.space.SurfaceTerrainBridge;
import com.beyondthecosmos.client.spacecraft.PathfinderGhost;
import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Terrain geometry samples, never framebuffer images. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public record TerrainPreview(String body, int x, int z, int width, int step,
                             int[] heights, int[] states, int[] colors) implements CustomPacketPayload {
    public static final int TILE = 64;
    public static final Type<TerrainPreview> TYPE = new Type<>(CelestialBodies.id("terrain_preview"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TerrainPreview> CODEC = StreamCodec.of(
            (buf, data) -> {
                buf.writeUtf(data.body, 16); buf.writeInt(data.x); buf.writeInt(data.z);
                buf.writeVarInt(data.width); buf.writeVarInt(data.step);
                buf.writeVarIntArray(data.heights); buf.writeVarIntArray(data.states); buf.writeVarIntArray(data.colors);
            }, buf -> new TerrainPreview(buf.readUtf(16), buf.readInt(), buf.readInt(), buf.readVarInt(), buf.readVarInt(),
                    buf.readVarIntArray(4225), buf.readVarIntArray(4225), buf.readVarIntArray(4225)));
    public TerrainPreview {
        if (width < 2 || width > 65 || step < 1 || step > 16 || heights.length != width * width
                || states.length != heights.length || colors.length != heights.length) {
            throw new IllegalArgumentException("Invalid terrain preview bounds");
        }
    }
    @Override public Type<TerrainPreview> type() { return TYPE; }

    public static int tileOrigin(double coordinate) { return Math.floorDiv((int) Math.floor(coordinate), TILE) * TILE; }

    public static TerrainPreview sampleTile(String body, Level level, int x0, int z0) {
        int width = TILE + 1;
        int[] heights = new int[width * width], states = new int[heights.length], colors = new int[heights.length];
        var pos = new BlockPos.MutableBlockPos();
        for (int dz = 0; dz < width; dz++) for (int dx = 0; dx < width; dx++) {
            int x = x0 + dx, z = z0 + dz, index = dx + dz * width;
            var chunk = level.getChunkSource().getChunkNow(x >> 4, z >> 4);
            if (chunk == null) continue;
            int top = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
            if (top < level.getMinBuildHeight()) continue;
            BlockState state = chunk.getBlockState(pos.set(x, top, z));
            if (state.isAir()) continue;
            heights[index] = top + 1;
            states[index] = Block.BLOCK_STATE_REGISTRY.getId(state);
            var biome = chunk.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(top), QuartPos.fromBlock(z));
            colors[index] = tint(state, biome.value(), x, z);
        }
        return new TerrainPreview(body, x0, z0, width, 1, heights, states, colors);
    }

    public static int tint(BlockState state, Biome biome, int x, int z) {
        if (state.getFluidState().is(FluidTags.WATER)) return biome.getWaterColor();
        if (state.is(Blocks.SPRUCE_LEAVES)) return FoliageColor.getEvergreenColor();
        if (state.is(Blocks.BIRCH_LEAVES)) return FoliageColor.getBirchColor();
        if (state.is(Blocks.MANGROVE_LEAVES)) return FoliageColor.getMangroveColor();
        if (state.is(BlockTags.LEAVES) || state.is(Blocks.VINE)) return biome.getFoliageColor();
        return biome.getGrassColor(x, z);
    }

    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (data, context) -> context.enqueueWork(() ->
                SurfaceTerrainBridge.receive(data)));
        event.registrar("1").playToServer(TerrainRequest.TYPE, TerrainRequest.CODEC, (request, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) TerrainPreviewServer.requested(player, request);
        }));
        event.registrar("2").playToClient(TravelPose.TYPE, TravelPose.CODEC, (data, context) -> context.enqueueWork(() -> {
            CosmosTravelView.prepare(data);
            PathfinderGhost.expect(data);
            AheadChunks.expect(data);
            SpaceCarry.expect(data);
        }));
        event.registrar("1").playToClient(AheadChunk.TYPE, AheadChunk.CODEC, (data, context) -> context.enqueueWork(() ->
                AheadChunks.receive(data)));
    }
}
