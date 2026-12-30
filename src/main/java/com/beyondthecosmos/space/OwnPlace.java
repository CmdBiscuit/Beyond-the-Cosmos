package com.beyondthecosmos.space;

import com.beyondthecosmos.mixin.OwnPlaceConnectionAccess;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** From a player's game, at the end of each of its ticks near a crossing. */
public record OwnPlace(ResourceKey<Level> dimension, double x, double y, double z, long tick) implements CustomPacketPayload {
    public static final Type<OwnPlace> TYPE = new Type<>(CelestialBodies.id("own_place"));
    public static final StreamCodec<RegistryFriendlyByteBuf, OwnPlace> CODEC = StreamCodec.composite(
            ResourceKey.streamCodec(Registries.DIMENSION), OwnPlace::dimension, ByteBufCodecs.DOUBLE, OwnPlace::x,
            ByteBufCodecs.DOUBLE, OwnPlace::y, ByteBufCodecs.DOUBLE, OwnPlace::z, ByteBufCodecs.VAR_LONG, OwnPlace::tick, OwnPlace::new);
    @Override public Type<OwnPlace> type() { return TYPE; }

    public record Told(ResourceKey<Level> dimension, Vec3 place, long tick, int at, int teleport, Vec3 copy, boolean near) {}
    private static final Map<UUID, Told> TOLD = new HashMap<>();
    private record Seen(ResourceKey<Level> dimension, Vec3 copy, int changed, long time) {}
    private static final Map<UUID, Seen> SEEN = new HashMap<>();

    public static void watch(ServerPlayer player) {
        Seen seen = SEEN.get(player.getUUID());
        var dimension = player.level().dimension();
        if (seen == null || !seen.dimension.equals(dimension) || !seen.copy.equals(player.position()))
            SEEN.put(player.getUUID(), new Seen(dimension, player.position(), player.server.getTickCount(), player.level().getGameTime()));
    }
    public static void put(ServerPlayer player, long tick) {
        SEEN.put(player.getUUID(), new Seen(player.level().dimension(), player.position(), player.server.getTickCount(), tick));
    }
    public static long copyTick(ServerPlayer player) {
        Seen seen = SEEN.get(player.getUUID());
        return seen != null && seen.dimension.equals(player.level().dimension()) && seen.copy.equals(player.position()) ? seen.time : player.level().getGameTime();
    }
    private static final int STANDS = 40;
    private static final double MOST_APART = 256;
    private static final long MOST_TICKS_APART = 450;
    private static final int CLOCK_SLACK = 10;

    public static void told(ServerPlayer player, OwnPlace place) {
        if (!(player.connection instanceof OwnPlaceConnectionAccess connection) || connection.cosmos$awaitingPositionFromClient() != null
                || !place.dimension.equals(player.level().dimension())) return;
        Vec3 at = new Vec3(place.x, place.y, place.z), copy = player.position();
        Told last = TOLD.get(player.getUUID());
        boolean near = believed(place.dimension, copy, copyTick(player), at, place.tick, player.level().getGameTime());
        if (!near && !(last != null && last.near && last.dimension.equals(place.dimension) && last.copy.equals(copy)
                && believed(place.dimension, last.place, last.tick, at, place.tick, player.level().getGameTime()))) {
            refused++;
            return;
        }
        TOLD.put(player.getUUID(), new Told(place.dimension, at, place.tick,
                player.server.getTickCount(), connection.cosmos$awaitingTeleport(), copy, near));
        taken++;
    }
    /** Whether a player last at {@code from} can be at {@code place} by then, carried along by a world or not. */
    static boolean believed(ResourceKey<Level> dimension, Vec3 from, long fromTick, Vec3 place, long tick, long clock) {
        if (!Double.isFinite(place.x) || !Double.isFinite(place.y) || !Double.isFinite(place.z)) return false;
        if (tick < clock - MOST_TICKS_APART || tick > clock + MOST_TICKS_APART) return false;
        if (place.distanceToSqr(from) <= MOST_APART * MOST_APART) return true;
        if (!dimension.equals(CelestialBodies.SPACE)) return false;
        Vec3 carry = SpaceFrame.carryAt(from, fromTick);
        double ticks = Math.clamp(tick - fromTick, -2 * MOST_TICKS_APART, 2 * MOST_TICKS_APART);
        return place.distanceTo(from.add(carry.scale(ticks))) <= MOST_APART + CLOCK_SLACK * carry.length();
    }

    @Nullable public static Told of(ServerPlayer player) {
        Told told = TOLD.get(player.getUUID());
        if (told == null || !(player.connection instanceof OwnPlaceConnectionAccess connection)) return null;
        if (!told.dimension.equals(player.level().dimension()) || connection.cosmos$awaitingPositionFromClient() != null
                || connection.cosmos$awaitingTeleport() != told.teleport) return null;
        if (player.position().equals(told.copy)) return told;
        Seen seen = SEEN.get(player.getUUID());
        if (told.place.distanceToSqr(player.position()) > MOST_APART * MOST_APART
                || seen != null && seen.changed - told.at > STANDS
                || Math.abs(told.tick - player.level().getGameTime()) > MOST_TICKS_APART) return null;
        return told;
    }

    public static int taken, refused;
    public static String why(ServerPlayer player) {
        Told told = TOLD.get(player.getUUID());
        if (told == null) return "none told";
        if (!(player.connection instanceof OwnPlaceConnectionAccess connection)) return "no connection of the game's";
        Seen seen = SEEN.get(player.getUUID());
        return String.format(Locale.ROOT, "told %d ticks ago in %s for tick %d (the clock %d), %.1f blocks from the server's copy, which %s; %d moves of the server's then, %d now%s",
                player.server.getTickCount() - told.at, told.dimension.location().getPath(), told.tick, player.level().getGameTime(),
                Math.sqrt(told.place.distanceToSqr(player.position())), player.position().equals(told.copy) ? "has not moved since that word"
                        : "last moved " + (seen == null ? 0 : seen.changed - told.at) + " ticks after that word", told.teleport,
                connection.cosmos$awaitingTeleport(), connection.cosmos$awaitingPositionFromClient() != null ? ", one not yet taken up" : "");
    }

    public static void forget(UUID player) { TOLD.remove(player); SEEN.remove(player); }
    public static void forgetAll() { TOLD.clear(); SEEN.clear(); }
}
