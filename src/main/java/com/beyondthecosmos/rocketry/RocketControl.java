package com.beyondthecosmos.rocketry;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.rocketry.RocketControlClient;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.rocketry.sable.SableRocketry;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.DeckSpot;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.joml.Vector3d;

/** A rocket control panel's controls. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class RocketControl {
    public static final double REACH = 6;

    public record Claim(BlockPos panel, boolean taken) implements CustomPacketPayload {
        public static final Type<Claim> TYPE = new Type<>(CelestialBodies.id("rocket_controls"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Claim> CODEC = StreamCodec.composite(
                BlockPos.STREAM_CODEC, Claim::panel, ByteBufCodecs.BOOL, Claim::taken, Claim::new);
        @Override public Type<Claim> type() { return TYPE; }
    }
    public record Input(BlockPos panel, float throttle, boolean ignition, boolean rcs, int axes, boolean sas, int hold, float burnX,
                        float burnY, float burnZ, boolean release) implements CustomPacketPayload {
        public static final Type<Input> TYPE = new Type<>(CelestialBodies.id("rocket_input"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Input> CODEC = StreamCodec.of((buffer, input) -> {
            buffer.writeBlockPos(input.panel);
            buffer.writeFloat(input.throttle);
            buffer.writeBoolean(input.ignition);
            buffer.writeBoolean(input.rcs);
            buffer.writeVarInt(input.axes);
            buffer.writeBoolean(input.sas);
            buffer.writeVarInt(input.hold);
            buffer.writeFloat(input.burnX);
            buffer.writeFloat(input.burnY);
            buffer.writeFloat(input.burnZ);
            buffer.writeBoolean(input.release);
        }, buffer -> new Input(buffer.readBlockPos(), buffer.readFloat(), buffer.readBoolean(), buffer.readBoolean(), buffer.readVarInt(),
                buffer.readBoolean(), buffer.readVarInt(), buffer.readFloat(), buffer.readFloat(), buffer.readFloat(), buffer.readBoolean()));
        public Input(BlockPos panel, float throttle, boolean ignition, boolean release) {
            this(panel, throttle, ignition, false, 0, true, ControlPanelBlockEntity.HOLD_STEADY, 0, 0, 0, release);
        }
        @Override public Type<Input> type() { return TYPE; }
    }
    public record Chutes(BlockPos panel) implements CustomPacketPayload {
        public static final Type<Chutes> TYPE = new Type<>(CelestialBodies.id("rocket_chutes"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Chutes> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Chutes::panel, Chutes::new);
        @Override public Type<Chutes> type() { return TYPE; }
    }

    public record Stage(BlockPos panel) implements CustomPacketPayload {
        public static final Type<Stage> TYPE = new Type<>(CelestialBodies.id("rocket_stage"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Stage> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Stage::panel, Stage::new);
        @Override public Type<Stage> type() { return TYPE; }
    }

    public static void chutes(ServerPlayer player, BlockPos at) {
        if (!(player.level().getBlockEntity(at) instanceof ControlPanelBlockEntity panel) || !player.getUUID().equals(panel.pilot()) || !inReach(player, panel)) return;
        player.displayClientMessage(Parachutes.press(panel), true);
    }
    public static void stage(ServerPlayer player, BlockPos at) {
        if (!(player.level().getBlockEntity(at) instanceof ControlPanelBlockEntity panel) || !player.getUUID().equals(panel.pilot()) || !inReach(player, panel)
                || !panel.ignition()) return;
        player.displayClientMessage(Coupling.stage(panel), true);
        panel.restage();
    }

    public static void use(ServerPlayer player, ControlPanelBlockEntity panel) {
        if (player.getUUID().equals(panel.pilot())) {
            release(player, panel);
            return;
        }
        var other = panel.pilot() == null ? null : player.server.getPlayerList().getPlayer(panel.pilot());
        if (other != null && other != player) {
            player.displayClientMessage(Component.translatable("message.beyondthecosmos.control_busy", other.getDisplayName()), true);
            return;
        }
        if (!inReach(player, panel)) return;
        panel.setPilot(player.getUUID());
        tell(player, new Claim(panel.getBlockPos(), true));
        player.displayClientMessage(Component.translatable(panel.thrusters() == 0
                ? "message.beyondthecosmos.control_no_thrusters" : "message.beyondthecosmos.control_taken"), true);
    }

    static void release(ServerPlayer player, ControlPanelBlockEntity panel) {
        panel.setPilot(null);
        panel.setRcs(panel.rcs(), 0);
        tell(player, new Claim(panel.getBlockPos(), false));
    }
    private static void tell(ServerPlayer player, Claim claim) {
        if (player.connection.hasChannel(Claim.TYPE)) PacketDistributor.sendToPlayer(player, claim);
    }

    public static void input(ServerPlayer player, Input input) {
        if (!(player.level().getBlockEntity(input.panel()) instanceof ControlPanelBlockEntity panel) || !player.getUUID().equals(panel.pilot())) return;
        if (input.release()) release(player, panel);
        else {
            panel.setControls(input.throttle(), input.ignition());
            panel.setRcs(input.rcs(), input.axes());
            panel.setHold(input.sas(), input.hold(), new Vector3d(input.burnX(), input.burnY(), input.burnZ()));
        }
    }

    public static final Set<UUID> TEST_PILOTS = ConcurrentHashMap.newKeySet();

    public static final int AWAY_TICKS = 10;

    static void check(Level level, ControlPanelBlockEntity panel) {
        if (panel.pilot() == null || level.getServer() == null || TEST_PILOTS.contains(panel.pilot())) return;
        var player = level.getServer().getPlayerList().getPlayer(panel.pilot());
        boolean here = player != null && player.isAlive() && player.level() == level;
        if (here && inReach(player, panel)) {
            panel.pilotAway = 0;
            return;
        }
        if (here && ++panel.pilotAway < AWAY_TICKS) return;
        panel.setPilot(null);
        panel.setRcs(panel.rcs(), 0);
        if (player != null) tell(player, new Claim(panel.getBlockPos(), false));
    }

    public static boolean inReach(Player player, ControlPanelBlockEntity panel) {
        Vec3 at = panel.getBlockPos().getCenter(), eye = player.getEyePosition();
        if (!ModList.get().isLoaded("sable")) return eye.distanceToSqr(at) <= REACH * REACH;
        double distance = player instanceof ServerPlayer server ? SableRocketry.onDeck(server, panel) : -1;
        if (distance < 0) distance = SableRocketry.distanceSquared(player.level(), eye, at);
        return distance <= REACH * REACH;
    }

    @SubscribeEvent public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("2");
        registrar.playToClient(DeckSpot.Moved.TYPE, DeckSpot.Moved.CODEC, (moved, context) -> context.enqueueWork(() -> {
            if (ModList.get().isLoaded("sable")) SableCrew.moved(moved.from(), moved.to(), new Vec3(moved.dx(), moved.dy(), moved.dz()));
        }));
        registrar.playToClient(Claim.TYPE, Claim.CODEC, (claim, context) -> context.enqueueWork(() ->
                RocketControlClient.claimed(claim)));
        registrar.playToServer(Input.TYPE, Input.CODEC, (input, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) input(player, input);
        }));
        registrar.playToServer(Chutes.TYPE, Chutes.CODEC, (chutes, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) chutes(player, chutes.panel());
        }));
        registrar.playToServer(Stage.TYPE, Stage.CODEC, (stage, context) -> context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) stage(player, stage.panel());
        }));
    }
    private RocketControl() {}
}
