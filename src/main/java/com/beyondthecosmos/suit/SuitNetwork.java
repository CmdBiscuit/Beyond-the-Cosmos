package com.beyondthecosmos.suit;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.OtherFlight;
import com.beyondthecosmos.space.PoseKept;
import io.netty.buffer.ByteBuf;
import java.util.function.Consumer;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** What a suit's wearer's game tells the server. */
public final class SuitNetwork {
    public record Used(int ticks) implements CustomPacketPayload {
        public static final Type<Used> TYPE = new Type<>(CelestialBodies.id("suit_used"));
        public static final StreamCodec<ByteBuf, Used> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Used::ticks, Used::new);
        @Override public Type<Used> type() { return TYPE; }
    }

    public record Pose(float x, float y, float z, float w, int flags) implements CustomPacketPayload {
        public static final Type<Pose> TYPE = new Type<>(CelestialBodies.id("suit_pose"));
        public static final StreamCodec<ByteBuf, Pose> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, Pose::x, ByteBufCodecs.FLOAT, Pose::y,
                ByteBufCodecs.FLOAT, Pose::z, ByteBufCodecs.FLOAT, Pose::w, ByteBufCodecs.VAR_INT, Pose::flags, Pose::new);
        public Pose(float x, float y, float z, float w, boolean free, boolean floating, boolean packOn, int pushing, int jets) {
            this(x, y, z, w, (pushing & 127) | (free ? 256 : 0) | (packOn ? 512 : 0) | (floating ? 1024 : 0) | (jets & 63) << 11);
        }
        public Pose onDeck(float pitch) {
            return new Pose(x, y, z, w, flags & ~(DECK | 255 << 18) | DECK | (Math.clamp(Math.round(pitch), -90, 90) + 90) << 18);
        }
        private static final int DECK = 1 << 17;
        public boolean deck() { return (flags & DECK) != 0; }
        public int pitch() { return (flags >> 18 & 255) - 90; }
        public int jets() { return flags >> 11 & 63; }
        public boolean free() { return (flags & 256) != 0; }
        public boolean floating() { return (flags & 1024) != 0; }
        public boolean packOn() { return (flags & 512) != 0; }
        public int pushing() { return flags & 127; }
        @Override public Type<Pose> type() { return TYPE; }
    }

    public record PoseOf(int player, Pose pose) implements CustomPacketPayload {
        public static final Type<PoseOf> TYPE = new Type<>(CelestialBodies.id("suit_pose_of"));
        public static final StreamCodec<ByteBuf, PoseOf> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, PoseOf::player, Pose.CODEC, PoseOf::pose, PoseOf::new);
        @Override public Type<PoseOf> type() { return TYPE; }
    }

    public static Consumer<PoseOf> clientHandler = pose -> {};

    private static void told(ServerPlayer player, Pose pose) {
        Oxygen.packTold(player, pose.packOn());
        if (pose.floating() && player.isAlive() && !OtherFlight.flies(player) && !player.isPassenger() && player.level().dimension().equals(CelestialBodies.SPACE)) {
            if (player.getPose() != net.minecraft.world.entity.Pose.STANDING) player.setPose(net.minecraft.world.entity.Pose.STANDING);
            ((PoseKept) player).cosmos$keepPose(25);
        }
        if (!Float.isFinite(pose.x() + pose.y() + pose.z() + pose.w())) return;
        PacketDistributor.sendToPlayersTrackingEntity(player, new PoseOf(player.getId(), pose));
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            var registrar = event.registrar("1");
            registrar.playToServer(Used.TYPE, Used.CODEC, (used, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) Oxygen.used(player, used.ticks());
            }));
            registrar.playToServer(Pose.TYPE, Pose.CODEC, (pose, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) told(player, pose);
            }));
            registrar.playToClient(PoseOf.TYPE, PoseOf.CODEC, (pose, context) -> context.enqueueWork(() -> clientHandler.accept(pose)));
        }
        private Network() {}
    }

    private SuitNetwork() {}
}
