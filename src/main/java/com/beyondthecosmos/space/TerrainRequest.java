package com.beyondthecosmos.space;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The surface point a client sees below it in space, computed with its own clock. */
public record TerrainRequest(String body, int x, int z) implements CustomPacketPayload {
    public static final Type<TerrainRequest> TYPE = new Type<>(CelestialBodies.id("terrain_request"));
    public static final StreamCodec<RegistryFriendlyByteBuf, TerrainRequest> CODEC = StreamCodec.of(
            (buf, request) -> { buf.writeUtf(request.body, 16); buf.writeInt(request.x); buf.writeInt(request.z); },
            buf -> new TerrainRequest(buf.readUtf(16), buf.readInt(), buf.readInt()));
    @Override public Type<TerrainRequest> type() { return TYPE; }
}
