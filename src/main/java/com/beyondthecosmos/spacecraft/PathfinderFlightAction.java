package com.beyondthecosmos.spacecraft;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** A one-shot, pilot-only request. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public record PathfinderFlightAction(int craftId, int epoch) implements CustomPacketPayload {
    public static final Type<PathfinderFlightAction> TYPE = new Type<>(CelestialBodies.id("pathfinder_flight_action"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PathfinderFlightAction> CODEC = StreamCodec.of(
            (buf, value) -> { buf.writeVarInt(value.craftId); buf.writeInt(value.epoch); },
            buf -> new PathfinderFlightAction(buf.readVarInt(), buf.readInt()));
    @Override public Type<PathfinderFlightAction> type() { return TYPE; }
    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (request, context) -> context.enqueueWork(() -> {
            var player = context.player();
            if (player.getVehicle() instanceof PathfinderEntity craft && craft.getId() == request.craftId
                    && craft.epoch() == request.epoch && craft.getControllingPassenger() == player)
                craft.autopilot().toggle(player);
        }));
    }
}
