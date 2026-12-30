package com.beyondthecosmos.world;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.space.MarsDustDevils;
import com.beyondthecosmos.space.CelestialBodies;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** /dustdevil [distance [seconds]] | clear. */
public final class MarsDustDevilCommand {
    public static final int LIFE = 1200;

    public record Raise(double x, double z, int life, float radius, float height) implements CustomPacketPayload {
        public static final Type<Raise> TYPE = new Type<>(CelestialBodies.id("mars_dust_devil"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Raise> CODEC = StreamCodec.of(
                (buf, raise) -> { buf.writeDouble(raise.x); buf.writeDouble(raise.z); buf.writeVarInt(raise.life); buf.writeFloat(raise.radius); buf.writeFloat(raise.height); },
                buf -> new Raise(buf.readDouble(), buf.readDouble(), buf.readVarInt(), buf.readFloat(), buf.readFloat()));
        @Override public Type<Raise> type() { return TYPE; }
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            event.registrar("1").playToClient(Raise.TYPE, Raise.CODEC, (raise, context) -> context.enqueueWork(() ->
                    MarsDustDevils.raise(raise.x(), raise.z(), raise.life(), raise.radius(), raise.height())));
        }
        private Network() {}
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
    public static final class Events {
        @SubscribeEvent public static void commands(RegisterCommandsEvent event) {
            event.getDispatcher().register(Commands.literal("dustdevil").requires(source -> source.hasPermission(2))
                    .executes(context -> raise(context.getSource(), 20, LIFE / 20))
                    .then(Commands.argument("distance", IntegerArgumentType.integer(5, 300))
                            .executes(context -> raise(context.getSource(), IntegerArgumentType.getInteger(context, "distance"), LIFE / 20))
                            .then(Commands.argument("seconds", IntegerArgumentType.integer(10, 3600))
                                    .executes(context -> raise(context.getSource(), IntegerArgumentType.getInteger(context, "distance"),
                                            IntegerArgumentType.getInteger(context, "seconds")))))
                    .then(Commands.literal("clear").executes(context -> {
                        send(context.getSource(), new Raise(0, 0, 0, 0, 0));
                        context.getSource().sendSuccess(() -> Component.translatable("commands.beyondthecosmos.dustdevil.cleared"), true);
                        return 1;
                    })));
        }
        private Events() {}
    }

    private static int raise(CommandSourceStack source, int distance, int seconds) {
        if (!source.getLevel().dimension().equals(CelestialBodies.MARS_DIMENSION)) {
            source.sendFailure(Component.translatable("commands.beyondthecosmos.dustdevil.not_mars"));
            return 0;
        }
        Vec3 look = Vec3.directionFromRotation(0, source.getRotation().y);
        Vec3 at = source.getPosition().add(look.scale(distance));
        var random = source.getLevel().random;
        send(source, new Raise(at.x, at.z, seconds * 20, 2.6f + random.nextFloat() * 1.4f, 50 + random.nextFloat() * 30));
        source.sendSuccess(() -> Component.translatable("commands.beyondthecosmos.dustdevil.raised", distance, seconds), true);
        return 1;
    }
    private static void send(CommandSourceStack source, Raise raise) {
        for (ServerPlayer player : source.getServer().getPlayerList().getPlayers())
            if (player.level().dimension().equals(CelestialBodies.MARS_DIMENSION)) PacketDistributor.sendToPlayer(player, raise);
    }
    private MarsDustDevilCommand() {}
}
