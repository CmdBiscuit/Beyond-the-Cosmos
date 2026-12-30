package com.beyondthecosmos.space;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;

/** The crafts each player has ridden in space, the latest first. */
public final class CraftRides {
    static final int KEPT = 16;
    private static final String SAVE = "beyondthecosmos_craft_rides";

    public static final class State extends SavedData {
        final Map<UUID, List<UUID>> rides = new HashMap<>();
        static State load(CompoundTag tag, HolderLookup.Provider registries) {
            State state = new State();
            CompoundTag players = tag.getCompound("players");
            for (String key : players.getAllKeys()) {
                UUID player;
                try { player = UUID.fromString(key); } catch (IllegalArgumentException notOne) { continue; }
                List<UUID> crafts = new ArrayList<>();
                for (Tag craft : players.getList(key, Tag.TAG_INT_ARRAY)) {
                    try { crafts.add(NbtUtils.loadUUID(craft)); } catch (IllegalArgumentException notOne) { }
                }
                if (!crafts.isEmpty()) state.rides.put(player, crafts);
            }
            return state;
        }
        @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            CompoundTag players = new CompoundTag();
            rides.forEach((player, crafts) -> {
                ListTag list = new ListTag();
                for (UUID craft : crafts) list.add(NbtUtils.createUUID(craft));
                players.put(player.toString(), list);
            });
            tag.put("players", players);
            return tag;
        }
    }
    private static final SavedData.Factory<State> FACTORY = new SavedData.Factory<>(State::new, State::load, null);
    private static State state(MinecraftServer server) { return server.overworld().getDataStorage().computeIfAbsent(FACTORY, SAVE); }

    public static void rode(ServerPlayer player, UUID craft) {
        State state = state(player.server);
        List<UUID> crafts = state.rides.computeIfAbsent(player.getUUID(), who -> new ArrayList<>());
        if (!crafts.isEmpty() && crafts.get(0).equals(craft)) return;
        crafts.remove(craft);
        crafts.add(0, craft);
        while (crafts.size() > KEPT) crafts.remove(crafts.size() - 1);
        state.setDirty();
    }

    public static List<UUID> of(MinecraftServer server, UUID player) {
        List<UUID> crafts = state(server).rides.get(player);
        return crafts == null ? List.of() : List.copyOf(crafts);
    }

    private CraftRides() {}
}
