package com.beyondthecosmos.rocketry;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.rocketry.sable.SableLandingStruts;
import com.beyondthecosmos.rocketry.sable.SableRocketry;
import com.beyondthecosmos.space.CelestialBodies;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Landing legs: which are loaded on the server. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID)
public final class LandingStruts {
    public static final double REACH = 8;

    public record Settings(BlockPos at, boolean panel, float stiffness, float damping, float ride, boolean all, int deploy) implements CustomPacketPayload {
        public static final Type<Settings> TYPE = new Type<>(CelestialBodies.id("landing_strut_settings"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Settings> CODEC = StreamCodec.of((buffer, s) -> {
            buffer.writeBlockPos(s.at);
            buffer.writeBoolean(s.panel);
            buffer.writeFloat(s.stiffness);
            buffer.writeFloat(s.damping);
            buffer.writeFloat(s.ride);
            buffer.writeBoolean(s.all);
            buffer.writeVarInt(s.deploy);
        }, buffer -> new Settings(buffer.readBlockPos(), buffer.readBoolean(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readBoolean(), buffer.readVarInt()));
        @Override public Type<Settings> type() { return TYPE; }
    }
    public record Gear(BlockPos panel) implements CustomPacketPayload {
        public static final Type<Gear> TYPE = new Type<>(CelestialBodies.id("landing_gear"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Gear> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Gear::panel, Gear::new);
        @Override public Type<Gear> type() { return TYPE; }
    }

    public static void gear(ServerPlayer player, BlockPos at) {
        if (!(player.level().getBlockEntity(at) instanceof ControlPanelBlockEntity panel) || !player.getUUID().equals(panel.pilot())
                || !RocketControl.inReach(player, panel)) return;
        player.displayClientMessage(press(panel), true);
    }
    public static Component press(ControlPanelBlockEntity panel) {
        List<LandingStrutBlockEntity> legs = together(panel);
        if (legs.isEmpty()) return Component.translatable("message.beyondthecosmos.gear_none");
        boolean down = false;
        for (var leg : legs) down |= !leg.deployed();
        for (var leg : legs) leg.setDeployed(down);
        return Component.translatable(down ? "message.beyondthecosmos.gear_down" : "message.beyondthecosmos.gear_up", legs.size());
    }

    public static void settings(ServerPlayer player, Settings s) {
        BlockEntity at = player.level().getBlockEntity(s.at());
        List<LandingStrutBlockEntity> legs;
        if (s.panel()) {
            if (!(at instanceof ControlPanelBlockEntity panel) || !player.getUUID().equals(panel.pilot()) || !RocketControl.inReach(player, panel)) return;
            legs = together(panel);
        } else {
            if (!(at instanceof LandingStrutBlockEntity leg) || !inReach(player, leg)) return;
            legs = s.all() ? together(leg) : List.of(leg);
            if (legs.isEmpty()) legs = List.of(leg);
        }
        for (var leg : legs) {
            leg.settings(s.stiffness(), s.damping(), s.ride());
            if (s.deploy() == 1) leg.setDeployed(true);
            else if (s.deploy() == 2) leg.setDeployed(false);
        }
        if (s.panel() || s.all()) player.displayClientMessage(Component.translatable("message.beyondthecosmos.legs_set", legs.size()), true);
    }

    public static boolean inReach(Player player, BlockEntity entity) {
        Vec3 at = entity.getBlockPos().getCenter(), eye = player.getEyePosition();
        if (!sable()) return eye.distanceToSqr(at) <= REACH * REACH;
        double distance = player instanceof ServerPlayer server ? SableRocketry.onDeck(server, entity) : -1;
        if (distance < 0) distance = SableRocketry.distanceSquared(player.level(), eye, at);
        return distance <= REACH * REACH;
    }

    public static List<LandingStrutBlockEntity> together(BlockEntity entity) {
        return sable() ? SableLandingStruts.together(entity) : List.of();
    }

    private static final Map<ResourceKey<Level>, Set<LandingStrutBlockEntity>> LOADED = new HashMap<>();
    static void add(LandingStrutBlockEntity leg) {
        if (leg.getLevel() != null) LOADED.computeIfAbsent(leg.getLevel().dimension(), d -> Collections.newSetFromMap(new IdentityHashMap<>())).add(leg);
    }
    static void remove(LandingStrutBlockEntity leg) {
        var legs = leg.getLevel() == null ? null : LOADED.get(leg.getLevel().dimension());
        if (legs != null) legs.remove(leg);
    }
    public static List<LandingStrutBlockEntity> loaded(Level level) {
        var legs = LOADED.get(level.dimension());
        if (legs == null || legs.isEmpty()) return List.of();
        legs.removeIf(leg -> leg.isRemoved() || leg.getLevel() != level || sable() && SableRocketry.leftBehind(leg));
        return new ArrayList<>(legs);
    }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) {
        LOADED.clear();
        WITHOUT.clear();
    }

    private record Loaded(ResourceKey<Level> world, long chunk) {}
    private static final ConcurrentLinkedQueue<Loaded> WITHOUT = new ConcurrentLinkedQueue<>();
    private static boolean leg(BlockState state) { return state.getBlock() instanceof LandingStrutBlock; }

    @SubscribeEvent public static void chunkLoaded(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getChunk() instanceof LevelChunk chunk)) return;
        for (var section : chunk.getSections())
            if (!section.hasOnlyAir() && section.maybeHas(LandingStruts::leg)) {
                WITHOUT.add(new Loaded(level.dimension(), chunk.getPos().toLong()));
                return;
            }
    }
    @SubscribeEvent public static void tick(ServerTickEvent.Post event) {
        for (int k = 0; k < 64; k++) {
            Loaded next = WITHOUT.poll();
            if (next == null) return;
            ServerLevel level = event.getServer().getLevel(next.world());
            ChunkPos at = new ChunkPos(next.chunk());
            LevelChunk chunk = level == null ? null : level.getChunkSource().getChunkNow(at.x, at.z);
            if (chunk != null) giveEntities(level, chunk);
        }
    }
    private static void giveEntities(ServerLevel level, LevelChunk chunk) {
        var sections = chunk.getSections();
        var pos = new BlockPos.MutableBlockPos();
        for (int s = 0; s < sections.length; s++) {
            var section = sections[s];
            if (section.hasOnlyAir() || !section.maybeHas(LandingStruts::leg)) continue;
            int baseY = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(s));
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                BlockState state = section.getBlockState(x, y, z);
                if (!leg(state)) continue;
                pos.set(chunk.getPos().getMinBlockX() + x, baseY + y, chunk.getPos().getMinBlockZ() + z);
                if (chunk.getBlockEntities().containsKey(pos)) continue;
                BlockPos fixed = pos.immutable();
                if (level.getBlockEntity(fixed) instanceof LandingStrutBlockEntity made) {
                    add(made);
                    made.setChanged();
                    level.sendBlockUpdated(fixed, state, state, Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    private static Boolean sable;
    public static boolean sable() {
        if (sable == null) sable = ModList.get().isLoaded("sable");
        return sable;
    }

    @EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
    public static final class Network {
        @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
            var registrar = event.registrar("1");
            registrar.playToServer(Settings.TYPE, Settings.CODEC, (s, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) settings(player, s);
            }));
            registrar.playToServer(Gear.TYPE, Gear.CODEC, (gear, context) -> context.enqueueWork(() -> {
                if (context.player() instanceof ServerPlayer player) gear(player, gear.panel());
            }));
        }
        private Network() {}
    }

    private LandingStruts() {}
}
