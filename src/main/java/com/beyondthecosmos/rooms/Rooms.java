package com.beyondthecosmos.rooms;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.ores.OresContent;
import com.beyondthecosmos.ores.OxygenCandleItem;
import com.beyondthecosmos.rooms.sable.SableRooms;
import com.beyondthecosmos.suit.Suit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

/** Sealed rooms. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class Rooms {
    public static final int CELL_OXYGEN = 600;
    public static final int CELLS_PER_SUPPLY = 800, MOST_SUPPLIES = 4;
    public static final int STORE_FULL = 16 * Suit.OXYGEN_FULL;
    public static final int STORE_FILL = STORE_FULL / 240;
    public static final int TANK_FILL = 20 * Suit.OXYGEN_FULL / Suit.FILL_TICKS;
    public static final int CANDLE = OxygenCandleItem.TICKS, FROZEN_OXYGEN = Suit.OXYGEN_FULL;
    public static int worth(ItemStack stack) {
        if (stack.is(OresContent.OXYGEN_CANDLE.get())) return CANDLE;
        if (stack.is(OresContent.FROZEN_OXYGEN.get())) return FROZEN_OXYGEN;
        return 0;
    }
    public static final float BREATHABLE = 0.5f;
    public static final byte NONE = 0, AIR = 1, LEAK = 2, THIN = 3;
    private static final int GRACE = 10;
    private static final int TOLD_STANDS = 40;
    private static final boolean SABLE = ModList.get().isLoaded("sable");

    private static final Map<ResourceKey<Level>, LevelRooms> LEVELS = new HashMap<>();

    static int fillTicks(int cells) { return 20 * Math.clamp(2 + cells / 50, 2, 10); }
    static int drainTicks(int cells) { return 20 * Math.clamp(4 + cells / 25, 4, 20); }

    static void seen(ServerLevel level, OxygenSupplyBlockEntity unit) {
        LEVELS.computeIfAbsent(level.dimension(), key -> new LevelRooms()).seen(unit);
    }

    @SubscribeEvent static void levelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        LevelRooms rooms = LEVELS.get(level.dimension());
        if (rooms == null) return;
        rooms.tick(level);
        if (rooms.empty()) LEVELS.remove(level.dimension());
    }

    @Nullable static UUID craftAt(ServerLevel level, BlockPos pos) { return SABLE ? SableRooms.craft(level, pos) : null; }
    @Nullable static int[] craftBounds(ServerLevel level, BlockPos pos) { return SABLE ? SableRooms.bounds(level, pos) : null; }

    private record Air(byte state, boolean breathable, int last, @Nullable Room room) {}
    private static final Map<UUID, Air> AIRS = new HashMap<>();
    private record Told(boolean onCraft, long cell, int tick) {}
    private static final Map<UUID, Told> TOLD = new HashMap<>();
    public static volatile byte clientState;
    public static volatile boolean clientBreathable;

    static void told(ServerPlayer player, boolean onCraft, long cell) {
        TOLD.put(player.getUUID(), new Told(onCraft, cell, player.server.getTickCount()));
    }

    @Nullable public static Room roomOf(Player player) {
        if (!(player.level() instanceof ServerLevel level)) return null;
        LevelRooms rooms = LEVELS.get(level.dimension());
        if (rooms == null || rooms.cells.isEmpty()) return null;
        Vec3 eye = player.getEyePosition();
        Room room = rooms.at(BlockPos.asLong(Mth.floor(eye.x), Mth.floor(eye.y), Mth.floor(eye.z)));
        if (room != null) return room;
        if (!SABLE || !rooms.anyCraft) return null;
        Told told = TOLD.get(player.getUUID());
        if (told != null && level.getServer().getTickCount() - told.tick <= TOLD_STANDS) {
            room = told.onCraft ? rooms.at(told.cell) : null;
            return room != null && room.craft != null ? room : null;
        }
        List<UUID> looked = new ArrayList<>(2);
        for (Room each : rooms.rooms) {
            if (each.craft == null || looked.contains(each.craft)) continue;
            looked.add(each.craft);
            long cell = SableRooms.cell(level, each.craft, eye);
            room = cell == Long.MIN_VALUE ? null : rooms.at(cell);
            if (room != null && room.craft != null) return room;
        }
        return null;
    }

    public static boolean air(Player player) {
        if (player.level().isClientSide) return player.isLocalPlayer() && clientBreathable;
        Air air = AIRS.get(player.getUUID());
        if (air != null) return air.breathable;
        Room room = roomOf(player);
        return room != null && room.breathable();
    }
    @Nullable public static Room breathed(Player player) {
        Air air = AIRS.get(player.getUUID());
        Room room = air != null ? air.room : roomOf(player);
        return room != null && (air != null ? air.breathable : room.breathable()) ? room : null;
    }

    public static void breathe(ServerLevel level, Room room, int ticks) {
        LevelRooms rooms = LEVELS.get(level.dimension());
        int got = rooms == null ? 0 : rooms.take(room, ticks);
        if (got < ticks) room.pressure = (float) Math.max(0, room.pressure - (ticks - got) / ((double) room.size() * CELL_OXYGEN));
    }
    public static int draw(ServerLevel level, Room room, int want) {
        LevelRooms rooms = LEVELS.get(level.dimension());
        return rooms == null || room.draining ? 0 : rooms.take(room, want);
    }

    @SubscribeEvent static void serverTick(ServerTickEvent.Post event) {
        var server = event.getServer();
        int tick = server.getTickCount();
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            Room room = roomOf(player);
            Air before = AIRS.get(player.getUUID());
            if (room != null) {
                LevelRooms rooms = LEVELS.get(player.level().dimension());
                if (rooms != null) rooms.occupied = true;
            } else if (before != null && before.breathable && tick - before.last <= GRACE && tick >= before.last) continue;
            byte state = room == null ? NONE : room.draining ? LEAK : room.breathable() ? AIR : THIN;
            boolean breathable = room != null && room.breathable();
            AIRS.put(player.getUUID(), new Air(state, breathable, breathable ? tick : before == null ? Integer.MIN_VALUE / 2 : before.last, room));
            if (before == null || before.state != state || before.breathable != breathable)
                PacketDistributor.sendToPlayer(player, new RoomsNetwork.Air(state, breathable));
            if (state == LEAK && (before == null || before.state != LEAK || tick % 15 == 0))
                player.playNotifySound(SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.25f + 0.6f * room.pressure, 0.55f);
        }
    }
    @SubscribeEvent static void left(PlayerEvent.PlayerLoggedOutEvent event) {
        AIRS.remove(event.getEntity().getUUID());
        TOLD.remove(event.getEntity().getUUID());
    }
    @SubscribeEvent static void stopped(ServerStoppedEvent event) {
        LEVELS.clear();
        AIRS.clear();
        TOLD.clear();
    }

    public static List<Room> all(ServerLevel level) {
        LevelRooms rooms = LEVELS.get(level.dimension());
        return rooms == null ? List.of() : List.copyOf(rooms.rooms);
    }
    @Nullable public static Room at(ServerLevel level, BlockPos cell) {
        LevelRooms rooms = LEVELS.get(level.dimension());
        return rooms == null ? null : rooms.at(cell.asLong());
    }
    public static void findNow(ServerLevel level) {
        LevelRooms rooms = LEVELS.get(level.dimension());
        if (rooms != null) rooms.pass(level, level.getGameTime());
    }

    public static String clock(int ticks) {
        int seconds = ticks / 20;
        return seconds / 3600 + ":" + (seconds / 60 % 60 < 10 ? "0" : "") + seconds / 60 % 60 + ":" + (seconds % 60 < 10 ? "0" : "") + seconds % 60;
    }

    private Rooms() {}
}
