package com.beyondthecosmos.space;

import com.beyondthecosmos.BeyondTheCosmos;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Full-resolution terrain tiles around a player's arrival point. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class TerrainPreviewServer {
    public static final int RADIUS_TILES = 2;
    private static final int MAX_PENDING = 8, SENDS_PER_CALL = 6, RESEND_TICKS = 1200;
    private record Request(CelestialBody body, ServerLevel level, int x, int z, List<ChunkPos> chunks, long created) {}
    private static final TicketType<ChunkPos> PREVIEW = TicketType.create("beyondthecosmos_preview", Comparator.comparingLong(ChunkPos::toLong), 400);
    private static final Map<UUID, Map<Long, Request>> PENDING = new HashMap<>();
    private static final Map<UUID, Map<Long, Long>> SENT = new HashMap<>();
    private record Wanted(String body, int x, int z, long time) {}
    private static final Map<UUID, Wanted> REQUESTED = new HashMap<>();

    public static void requested(ServerPlayer player, TerrainRequest request) {
        if (!player.level().dimension().equals(CelestialBodies.SPACE)) return;
        var body = CelestialBodies.ALL.stream().filter(b -> b.id().equals(request.body())).findFirst();
        if (body.isEmpty()) return;
        long now = player.level().getGameTime();
        Vec3 mapped = body.get().surfacePosition(SpaceFrame.toTrue(player.position(), now), SpaceTravel.data(player).getDouble(body.get().id() + "AnchorX"), 0, now);
        if (Math.abs(mapped.x - request.x()) > 8192 || Math.abs(mapped.z - request.z()) > 8192) return;
        REQUESTED.put(player.getUUID(), new Wanted(request.body(), request.x(), request.z(), now));
    }

    public static void prepare(ServerPlayer player, CelestialBody body) {
        if (CelestialBodies.giant(body)) return;
        long now = player.level().getGameTime();
        var pending = PENDING.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
        var sent = SENT.computeIfAbsent(player.getUUID(), id -> new HashMap<>());
        sent.values().removeIf(time -> now - time > RESEND_TICKS || time > now);
        pending.values().removeIf(request -> now - request.created > 600);

        int sends = 0;
        for (var iterator = pending.entrySet().iterator(); iterator.hasNext() && sends < SENDS_PER_CALL; ) {
            var entry = iterator.next();
            Request request = entry.getValue();
            if (!request.chunks.stream().allMatch(chunk -> request.level.getChunkSource().getChunkNow(chunk.x, chunk.z) != null)) continue;
            iterator.remove();
            PacketDistributor.sendToPlayer(player, TerrainPreview.sampleTile(request.body.id(), request.level, request.x, request.z));
            sent.put(entry.getKey(), now);
            sends++;
            BeyondTheCosmos.LOGGER.debug("Terrain tile {} {},{} sent to {}", request.body.id(), request.x, request.z, player.getScoreboardName());
        }

        ServerLevel level = player.getServer().getLevel(body.surfaceDimension());
        if (level == null) return;
        Vec3 mapped = body.surfacePosition(SpaceFrame.toTrue(player.position(), now), SpaceTravel.data(player).getDouble(body.id() + "AnchorX"), 0, now);
        Wanted wanted0 = REQUESTED.get(player.getUUID());
        if (wanted0 != null && wanted0.body.equals(body.id()) && now - wanted0.time >= 0 && now - wanted0.time < 60) mapped = new Vec3(wanted0.x, 0, wanted0.z);
        mapped = SpaceTravel.insideBorder(level, mapped);
        int centerX = TerrainPreview.tileOrigin(mapped.x), centerZ = TerrainPreview.tileOrigin(mapped.z);
        var wanted = new ArrayList<long[]>();
        for (int dz = -RADIUS_TILES; dz <= RADIUS_TILES; dz++) for (int dx = -RADIUS_TILES; dx <= RADIUS_TILES; dx++) {
            int x = centerX + dx * TerrainPreview.TILE, z = centerZ + dz * TerrainPreview.TILE;
            if (Math.abs(x) > 29_999_000 || Math.abs(z) > 29_999_000) continue;
            wanted.add(new long[] {x, z, (long) dx * dx + (long) dz * dz});
        }
        wanted.sort(Comparator.comparingLong(tile -> tile[2]));
        var source = level.getChunkSource();
        for (long[] tile : wanted) {
            if (pending.size() >= MAX_PENDING) break;
            int x = (int) tile[0], z = (int) tile[1];
            long key = key(body, x, z);
            if (pending.containsKey(key) || sent.containsKey(key)) continue;
            var chunks = new ArrayList<ChunkPos>();
            for (int cx = x >> 4; cx <= (x + TerrainPreview.TILE) >> 4; cx++) {
                for (int cz = z >> 4; cz <= (z + TerrainPreview.TILE) >> 4; cz++) {
                    var chunk = new ChunkPos(cx, cz);
                    source.addRegionTicket(PREVIEW, chunk, 0, chunk);
                    chunks.add(chunk);
                }
            }
            pending.put(key, new Request(body, level, x, z, chunks, now));
        }
    }
    private static long key(CelestialBody body, int x, int z) {
        return (((long) (x >> 6)) << 32) ^ ((z >> 6) & 0xffffffffL) ^ ((long) body.id().hashCode() << 58);
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { PENDING.clear(); SENT.clear(); REQUESTED.clear(); }
    private TerrainPreviewServer() {}
}
