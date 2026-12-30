package com.beyondthecosmos.gravity;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.DeckSpot;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Falls in a Gravity Generator's pull hurt as on Earth. */
public final class GravityFalls {
    public record Fell(float distance) implements CustomPacketPayload {
        public static final Type<Fell> TYPE = new Type<>(CelestialBodies.id("gravity_fell"));
        public static final StreamCodec<ByteBuf, Fell> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, Fell::distance, Fell::new);
        @Override public Type<Fell> type() { return TYPE; }
    }
    private static final float MOST = 256;

    private static LivingEntity landing;
    public static boolean landing(LivingEntity entity) { return landing != null && landing == entity; }
    public static volatile int falls;
    public static volatile float lastHurt;

    public static void fell(ServerPlayer player, float distance) {
        if (!(distance > 0) || !Float.isFinite(distance) || !CosmosConfig.get(CosmosConfig.GRAVITY_FALLS_HURT)) return;
        if (!player.level().dimension().equals(CelestialBodies.SPACE) || DeckSpot.craft(player) == null) return;
        float health = player.getHealth();
        landing = player;
        try {
            player.causeFallDamage(Math.min(distance, MOST), 1.0f, player.damageSources().fall());
        } finally {
            landing = null;
        }
        falls++;
        lastHurt = health - player.getHealth();
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            var registrar = event.registrar("1");
            registrar.playToServer(Fell.TYPE, Fell.CODEC, (fell, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) fell(player, fell.distance());
            }));
        }
        private Network() {}
    }

    private GravityFalls() {}
}
