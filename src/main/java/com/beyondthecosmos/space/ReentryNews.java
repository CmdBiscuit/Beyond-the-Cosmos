package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.rocketry.ReentryHeat;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** What the server tells players' games about crafts coming in hot. */
public final class ReentryNews {
    public record Heat(UUID craft, long[] blocks, char[] kelvin) implements CustomPacketPayload {
        public static final Type<Heat> TYPE = new Type<>(CelestialBodies.id("reentry_heat"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Heat> CODEC = StreamCodec.of((buf, heat) -> {
            UUIDUtil.STREAM_CODEC.encode(buf, heat.craft);
            buf.writeVarInt(heat.blocks.length);
            for (int i = 0; i < heat.blocks.length; i++) {
                buf.writeLong(heat.blocks[i]);
                buf.writeChar(heat.kelvin[i]);
            }
        }, buf -> {
            UUID craft = UUIDUtil.STREAM_CODEC.decode(buf);
            int count = Math.min(buf.readVarInt(), 4096);
            long[] blocks = new long[count];
            char[] kelvin = new char[count];
            for (int i = 0; i < count; i++) {
                blocks[i] = buf.readLong();
                kelvin[i] = buf.readChar();
            }
            return new Heat(craft, blocks, kelvin);
        });
        @Override public Type<Heat> type() { return TYPE; }
    }

    public record Burned(double x, double y, double z, int state, float vx, float vy, float vz) implements CustomPacketPayload {
        public static final Type<Burned> TYPE = new Type<>(CelestialBodies.id("reentry_burned"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Burned> CODEC = StreamCodec.of((buf, burned) -> {
            buf.writeDouble(burned.x); buf.writeDouble(burned.y); buf.writeDouble(burned.z);
            buf.writeVarInt(burned.state);
            buf.writeFloat(burned.vx); buf.writeFloat(burned.vy); buf.writeFloat(burned.vz);
        }, buf -> new Burned(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readFloat()));
        @Override public Type<Burned> type() { return TYPE; }
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            var registrar = event.registrar("1");
            registrar.playToClient(Heat.TYPE, Heat.CODEC, (heat, context) -> context.enqueueWork(() ->
                    ReentryHeat.received(heat)));
            registrar.playToClient(Burned.TYPE, Burned.CODEC, (burned, context) -> context.enqueueWork(() ->
                    ReentryHeat.burned(burned)));
        }
        private Network() {}
    }

    private ReentryNews() {}
}
