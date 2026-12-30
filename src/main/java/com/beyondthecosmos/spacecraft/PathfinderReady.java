package com.beyondthecosmos.spacecraft;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import java.util.function.BiPredicate;
import net.minecraft.core.SectionPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Server to pilot, every tick. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public record PathfinderReady(int craft, int centerX, int centerZ, long low, long high) implements CustomPacketPayload {
    public static final int RADIUS = 5, WIDTH = 2 * RADIUS + 1;
    public static final long MAX_AGE_NANOS = 500_000_000L;
    public static final Type<PathfinderReady> TYPE = new Type<>(CelestialBodies.id("pathfinder_ready"));
    public static final StreamCodec<RegistryFriendlyByteBuf, PathfinderReady> CODEC = StreamCodec.of(
            (buf, ready) -> { buf.writeVarInt(ready.craft); buf.writeInt(ready.centerX); buf.writeInt(ready.centerZ); buf.writeLong(ready.low); buf.writeLong(ready.high); },
            buf -> new PathfinderReady(buf.readVarInt(), buf.readInt(), buf.readInt(), buf.readLong(), buf.readLong()));
    @Override public Type<PathfinderReady> type() { return TYPE; }

    static int bit(int dx, int dz) { return (dx + RADIUS) + (dz + RADIUS) * WIDTH; }
    public boolean allows(int chunkX, int chunkZ) {
        int dx = chunkX - centerX, dz = chunkZ - centerZ;
        if (Math.abs(dx) > RADIUS || Math.abs(dz) > RADIUS) return false;
        int bit = bit(dx, dz);
        return ((bit < 64 ? low >>> bit : high >>> (bit - 64)) & 1) != 0;
    }

    public boolean allowsHull(AABB bounds, BiPredicate<Integer, Integer> received) {
        var footprint = bounds.deflate(1.0E-5);
        for (int x = SectionPos.blockToSectionCoord(footprint.minX);
             x <= SectionPos.blockToSectionCoord(footprint.maxX); x++) {
            for (int z = SectionPos.blockToSectionCoord(footprint.minZ);
                 z <= SectionPos.blockToSectionCoord(footprint.maxZ); z++) {
                if (!allows(x, z) || !received.test(x, z)) return false;
            }
        }
        return true;
    }

    public boolean allowsMove(int originX, int originZ, AABB bounds,
                              BiPredicate<Integer, Integer> received) {
        if (!allows(originX, originZ)) return false;
        var footprint = bounds.deflate(1.0E-5);
        for (int x=SectionPos.blockToSectionCoord(footprint.minX);
             x<=SectionPos.blockToSectionCoord(footprint.maxX);x++)
            for (int z=SectionPos.blockToSectionCoord(footprint.minZ);
                 z<=SectionPos.blockToSectionCoord(footprint.maxZ);z++)
                if (!received.test(x,z)) return false;
        return true;
    }

    public static boolean isFresh(long receivedAt, long now) {
        long age = now - receivedAt;
        return age >= 0 && age < MAX_AGE_NANOS;
    }

    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("2").playToClient(TYPE, CODEC, (ready, context) -> context.enqueueWork(() -> {
            if (context.player().level().getEntity(ready.craft) instanceof PathfinderEntity craft) craft.acceptReadyMap(ready);
        }));
    }
}
