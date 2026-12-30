package com.beyondthecosmos.space;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** To a player's game, which says it straight back. */
public record HoldTaken(int asking) implements CustomPacketPayload {
    public static final Type<HoldTaken> TYPE = new Type<>(CelestialBodies.id("hold_taken"));
    public static final StreamCodec<ByteBuf, HoldTaken> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, HoldTaken::asking, HoldTaken::new);
    @Override public Type<HoldTaken> type() { return TYPE; }
}
