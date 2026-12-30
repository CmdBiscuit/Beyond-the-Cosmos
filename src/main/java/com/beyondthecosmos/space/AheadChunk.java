package com.beyondthecosmos.space;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

/** One chunk of the world across a crossing. */
public record AheadChunk(ResourceKey<Level> dimension, ChunkPos center, ClientboundLevelChunkWithLightPacket chunk) implements CustomPacketPayload {
    public static final Type<AheadChunk> TYPE = new Type<>(CelestialBodies.id("ahead_chunk"));
    public static final StreamCodec<RegistryFriendlyByteBuf, AheadChunk> CODEC = StreamCodec.composite(
            ResourceKey.streamCodec(Registries.DIMENSION), AheadChunk::dimension,
            ByteBufCodecs.VAR_LONG.map(ChunkPos::new, ChunkPos::toLong), AheadChunk::center,
            ClientboundLevelChunkWithLightPacket.STREAM_CODEC, AheadChunk::chunk,
            AheadChunk::new);
    @Override public Type<AheadChunk> type() { return TYPE; }
}
