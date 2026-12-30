package com.beyondthecosmos.spacecraft;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.joml.Quaterniond;

@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public record PathfinderInput(float forward, float turn, float vertical, float pitch, float roll, boolean boost, int epoch,
                              double qx, double qy, double qz, double qw, double vx, double vy, double vz,
                              int orbitBody, double ox, double oy, double oz) implements CustomPacketPayload {
    public static final Type<PathfinderInput> TYPE = new Type<>(CelestialBodies.id("pathfinder_input"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PathfinderInput> CODEC = StreamCodec.of(
            (buf, input) -> { buf.writeFloat(input.forward); buf.writeFloat(input.turn); buf.writeFloat(input.vertical);
                buf.writeFloat(input.pitch); buf.writeFloat(input.roll); buf.writeBoolean(input.boost); buf.writeInt(input.epoch);
                for (double value : new double[] {input.qx, input.qy, input.qz, input.qw, input.vx, input.vy, input.vz}) buf.writeDouble(value);
                buf.writeInt(input.orbitBody);
                for (double value : new double[] {input.ox, input.oy, input.oz}) buf.writeDouble(value); },
            buf -> new PathfinderInput(buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readBoolean(), buf.readInt(),
                    buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
                    buf.readInt(), buf.readDouble(), buf.readDouble(), buf.readDouble()));
    @Override public Type<PathfinderInput> type() { return TYPE; }

    public PathfinderInput(float forward, float turn, float vertical, float pitch, float roll, boolean boost, PathfinderEntity craft) {
        this(forward, turn, vertical, pitch, roll, boost, craft.epoch(), craft.attitude().x, craft.attitude().y, craft.attitude().z,
                craft.attitude().w, craft.getDeltaMovement().x, craft.getDeltaMovement().y, craft.getDeltaMovement().z,
                craft.orbit() == null ? -1 : CelestialBodies.ALL.indexOf(craft.orbit().body()),
                craft.orbit() == null ? 0 : craft.orbit().normal().x, craft.orbit() == null ? 0 : craft.orbit().normal().y,
                craft.orbit() == null ? 0 : craft.orbit().normal().z);
    }

    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("4").playToServer(TYPE, CODEC, (input, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player && player.getVehicle() instanceof PathfinderEntity craft
                    && craft.receiveInput(player, input.forward, input.turn, input.vertical, input.pitch, input.roll, input.boost)) {
                craft.acceptPilotState(player, input.epoch, new Quaterniond(input.qx, input.qy, input.qz, input.qw), new Vec3(input.vx, input.vy, input.vz),
                        input.orbitBody, new Vec3(input.ox, input.oy, input.oz));
            }
        }));
    }
}
