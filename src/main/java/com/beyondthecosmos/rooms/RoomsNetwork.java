package com.beyondthecosmos.rooms;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** What the server tells a player's game of the room they stand in. */
public final class RoomsNetwork {
    public record Air(byte state, boolean breathable) implements CustomPacketPayload {
        public static final Type<Air> TYPE = new Type<>(CelestialBodies.id("room_air"));
        public static final StreamCodec<ByteBuf, Air> CODEC = StreamCodec.composite(ByteBufCodecs.BYTE, Air::state, ByteBufCodecs.BOOL, Air::breathable, Air::new);
        @Override public Type<Air> type() { return TYPE; }
    }

    public record Head(boolean onCraft, long cell) implements CustomPacketPayload {
        public static final Type<Head> TYPE = new Type<>(CelestialBodies.id("room_head"));
        public static final StreamCodec<ByteBuf, Head> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, Head::onCraft, ByteBufCodecs.VAR_LONG, Head::cell, Head::new);
        @Override public Type<Head> type() { return TYPE; }
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            var registrar = event.registrar("1");
            registrar.playToClient(Air.TYPE, Air.CODEC, (air, context) -> context.enqueueWork(() -> {
                Rooms.clientState = air.state();
                Rooms.clientBreathable = air.breathable();
            }));
            registrar.playToServer(Head.TYPE, Head.CODEC, (head, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) Rooms.told(player, head.onCraft(), head.cell());
            }));
        }
        private Network() {}
    }

    private RoomsNetwork() {}
}
