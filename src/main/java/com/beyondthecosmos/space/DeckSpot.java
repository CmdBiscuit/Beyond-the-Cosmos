package com.beyondthecosmos.space;

import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

/** From a player's game: in space. */
public record DeckSpot(UUID craft, double x, double y, double z) implements CustomPacketPayload {
    public static final UUID NONE = new UUID(0, 0);
    public static final Type<DeckSpot> TYPE = new Type<>(CelestialBodies.id("deck_spot"));
    public static final StreamCodec<ByteBuf, DeckSpot> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, DeckSpot::craft,
            ByteBufCodecs.DOUBLE, DeckSpot::x, ByteBufCodecs.DOUBLE, DeckSpot::y, ByteBufCodecs.DOUBLE, DeckSpot::z, DeckSpot::new);
    @Override public Type<DeckSpot> type() { return TYPE; }

    private record Told(UUID craft, Vector3d spot, int tick) {}
    private static final Map<UUID, Told> TOLD = new HashMap<>();
    private static final int STANDS = 30;

    /** From the network: kept only if the player can be there. */
    public static void heard(ServerPlayer player, DeckSpot spot) {
        if (spot.craft.equals(NONE) || Double.isFinite(spot.x) && Double.isFinite(spot.y) && Double.isFinite(spot.z)
                && Crafts.canHold(player, spot.craft, new Vector3d(spot.x, spot.y, spot.z))) told(player, spot);
        else refused++;
    }
    public static int refused;
    public static void told(ServerPlayer player, DeckSpot spot) {
        if (spot.craft.equals(NONE)) TOLD.remove(player.getUUID());
        else TOLD.put(player.getUUID(), new Told(spot.craft, new Vector3d(spot.x, spot.y, spot.z), player.server.getTickCount()));
    }
    @Nullable public static UUID craft(ServerPlayer player) {
        Told told = TOLD.get(player.getUUID());
        int now = player.server.getTickCount();
        return told == null || now - told.tick > STANDS || slipped(player.getUUID(), now) ? null : told.craft;
    }
    @Nullable public static Vector3d spot(ServerPlayer player, UUID craft) {
        Told told = TOLD.get(player.getUUID());
        int now = player.server.getTickCount();
        return told == null || !told.craft.equals(craft) || now - told.tick > STANDS || slipped(player.getUUID(), now) ? null : new Vector3d(told.spot);
    }
    @Nullable public static DeckSpot last(ServerPlayer player) {
        Told told = TOLD.get(player.getUUID());
        return told == null ? null : new DeckSpot(told.craft, told.spot.x, told.spot.y, told.spot.z);
    }
    public static void forget(UUID player) {
        TOLD.remove(player);
        SLIPPED.remove(player);
    }
    static void forgetAll() {
        TOLD.clear();
        SLIPPED.clear();
    }
    public static Map<UUID, Vector3d> on(UUID craft, int now) {
        Map<UUID, Vector3d> held = new HashMap<>();
        for (var told : TOLD.entrySet())
            if (told.getValue().craft.equals(craft) && now - told.getValue().tick <= STANDS && !slipped(told.getKey(), now))
                held.put(told.getKey(), new Vector3d(told.getValue().spot));
        return held;
    }
    public static String lastTold(ServerPlayer player) {
        Told told = TOLD.get(player.getUUID());
        int now = player.server.getTickCount();
        return told == null ? "nothing" : told.craft + ", " + (now - told.tick) + " ticks ago" + (slipped(player.getUUID(), now) ? " (taken as unsaid by the test)" : "");
    }

    public static volatile int slipAfterMove;
    private static final Map<UUID, Integer> SLIPPED = new HashMap<>();
    public static void slip(UUID player, int till) { SLIPPED.put(player, till); }
    private static boolean slipped(UUID player, int now) {
        if (SLIPPED.isEmpty()) return false;
        Integer till = SLIPPED.get(player);
        if (till == null) return false;
        if (now <= till) return true;
        SLIPPED.remove(player);
        return false;
    }

    public record Moved(UUID from, UUID to, double dx, double dy, double dz) implements CustomPacketPayload {
        public static final Type<Moved> TYPE = new Type<>(CelestialBodies.id("deck_moved"));
        public static final StreamCodec<ByteBuf, Moved> CODEC = StreamCodec.composite(UUIDUtil.STREAM_CODEC, Moved::from, UUIDUtil.STREAM_CODEC, Moved::to,
                ByteBufCodecs.DOUBLE, Moved::dx, ByteBufCodecs.DOUBLE, Moved::dy, ByteBufCodecs.DOUBLE, Moved::dz, Moved::new);
        @Override public Type<Moved> type() { return TYPE; }
    }
    public static void moved(MinecraftServer server, UUID player, UUID from, UUID to, Vector3d by) {
        Told told = TOLD.get(player);
        if (told == null || !told.craft.equals(from)) return;
        TOLD.put(player, new Told(to, new Vector3d(told.spot).add(by), told.tick));
        ServerPlayer online = server.getPlayerList().getPlayer(player);
        if (online != null && !(online instanceof FakePlayer) && online.connection.hasChannel(Moved.TYPE))
            PacketDistributor.sendToPlayer(online, new Moved(from, to, by.x, by.y, by.z));
    }
}
