package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.OldLayout;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceShift;
import com.beyondthecosmos.space.SpaceTravel;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.mixinterface.entity.entity_sublevel_collision.EntityMovementExtension;
import dev.ryanhcode.sable.mixinterface.player_freezing.PlayerFreezeExtension;
import dev.ryanhcode.sable.network.packets.tcp.ClientboundFreezePlayerPacket;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaterniond;
import org.joml.Vector3d;

public final class CraftRescale {
    public static int crafts, respeeded;
    private record Pending(ServerSubLevel craft, List<Crew> crew) {}
    private static final List<Pending> PENDING = new ArrayList<>();
    private static final Map<UUID, Long> MOVING = new HashMap<>();
    public static boolean moving(ServerPlayer player) {
        Long until = MOVING.get(player.getUUID());
        return until != null && player.level().getGameTime() <= until;
    }

    public static void tick(MinecraftServer server) {
        for (var pending : List.copyOf(PENDING)) putOn(pending);
        PENDING.clear();
        if (!MOVING.isEmpty()) {
            long now = server.overworld().getGameTime();
            MOVING.values().removeIf(until -> until < now);
        }
        for (ServerLevel level : server.getAllLevels()) {
            var container = SubLevelContainer.getContainer(level);
            if (container == null) continue;
            boolean space = level.dimension().equals(CelestialBodies.SPACE);
            for (ServerSubLevel craft : List.copyOf(container.getAllSubLevels())) {
                if (craft.isRemoved()) continue;
                CompoundTag notes = notes(craft);
                int from = OldLayout.noted(notes);
                if (from >= OldLayout.NOW) continue;
                if (space && notes.contains(CraftAhead.VELOCITY) && !OldLayout.same(from)) moveOut(level, craft, notes, from);
                notes.putInt(OldLayout.NOTE, OldLayout.NOW);
            }
        }
        var space = server.getLevel(CelestialBodies.SPACE);
        if (space == null) return;
        for (ServerPlayer player : List.copyOf(space.players())) {
            CompoundTag data = SpaceTravel.data(player);
            if (OldLayout.noted(data) >= OldLayout.NOW || player.isSpectator() || OldLayout.inPlots(player)) continue;
            data.putInt(OldLayout.NOTE, OldLayout.NOW);
        }
    }

    public static boolean waiting(ServerSubLevel craft) {
        if (!craft.getLevel().dimension().equals(CelestialBodies.SPACE)) return false;
        CompoundTag notes = craft.getUserDataTag();
        if (notes == null || !notes.contains(CraftAhead.VELOCITY)) return false;
        int from = OldLayout.noted(notes);
        return from < OldLayout.NOW && !OldLayout.same(from);
    }

    private static void moveOut(ServerLevel level, ServerSubLevel craft, CompoundTag notes, int from) {
        var handle = RigidBodyHandle.of(craft);
        if (handle == null || !handle.isValid()) return;
        Vector3d now = handle.getLinearVelocity(new Vector3d());
        var saved = notes.getCompound(CraftAhead.VELOCITY);
        Vector3d velocity = new Vector3d(saved.getDouble("x"), saved.getDouble("y"), saved.getDouble("z"));
        var pose = craft.logicalPose();
        Vector3d at = new Vector3d(pose.position());
        double time = level.getGameTime();
        Vec3 local = new Vec3(at.x, at.y, at.z);
        var put = OldLayout.put(level.getServer(), SpaceFrame.at(local), local, new Vec3(velocity.x, velocity.y, velocity.z), time, from);
        if (put == null) return;
        Vec3 movedAt = put.at(), movedVelocity = put.velocity();
        var tag = new CompoundTag();
        tag.putDouble("x", movedVelocity.x);
        tag.putDouble("y", movedVelocity.y);
        tag.putDouble("z", movedVelocity.z);
        if (!put.placed()) {
            handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
            handle.addLinearAndAngularVelocity(new Vector3d(movedVelocity.x, movedVelocity.y, movedVelocity.z).sub(now), new Vector3d());
            notes.put(CraftAhead.VELOCITY, tag);
            for (var member : crew(level, craft)) SpaceTravel.data(member.player()).putInt(OldLayout.NOTE, OldLayout.NOW);
            respeeded++;
            BeyondTheCosmos.LOGGER.info("Craft {} in slot {}, moved out with the worlds from layout {} with its slot: {} b/s -> {} b/s", craft.getUniqueId(), put.slot().id(), from,
                    String.format(Locale.ROOT, "%.1f", velocity.length()), String.format(Locale.ROOT, "%.1f", movedVelocity.length()));
            return;
        }
        Vector3d shift = new Vector3d(movedAt.x, movedAt.y, movedAt.z).sub(at);
        List<Crew> crew = crew(level, craft);
        OldLayout.holdChunks(level, movedAt);
        handle.teleport(new Vector3d(at).add(shift), new Quaterniond(pose.orientation()));
        handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
        handle.addLinearAndAngularVelocity(new Vector3d(movedVelocity.x, movedVelocity.y, movedVelocity.z).sub(now), new Vector3d());
        notes.put(CraftAhead.VELOCITY, tag);
        SpaceShift.movedNow(craft.getUniqueId(), level.getGameTime());
        for (var member : crew) {
            var player = member.player();
            CraftTracking.leaving(player, level, true);
            CrewSetDown.forget(player);
            ((EntityMovementExtension) player).sable$setTrackingSubLevel(null);
            MOVING.put(player.getUUID(), level.getGameTime() + 60);
            SpaceTravel.data(player).putInt(OldLayout.NOTE, OldLayout.NOW);
            SpaceShift.movedNow(player.getUUID(), level.getGameTime());
        }
        if (!crew.isEmpty()) PENDING.add(new Pending(craft, crew));
        crafts++;
        BeyondTheCosmos.LOGGER.info("Moved craft {} out with the worlds round {} from layout {} ({} aboard): {} at {} b/s -> {} in slot {} at {} b/s there", craft.getUniqueId(),
                put.around(), from, crew.size(), fmt(new Vec3(at.x, at.y, at.z)), String.format(Locale.ROOT, "%.1f", velocity.length()),
                fmt(movedAt), put.slot().id(), String.format(Locale.ROOT, "%.1f", movedVelocity.length()));
    }

    private static void putOn(Pending pending) {
        var craft = pending.craft();
        if (craft.isRemoved()) return;
        var pose = craft.logicalPose();
        var handle = RigidBodyHandle.of(craft);
        var v = handle != null && handle.isValid() ? handle.getLinearVelocity(new Vector3d()) : new Vector3d();
        for (var member : pending.crew()) {
            var player = member.player();
            if (player.isRemoved() || player.level() != craft.getLevel()) continue;
            Vector3d there = CabinEyes.place(player, pose, member.spot());
            player.connection.teleport(there.x, there.y, there.z, player.getYRot(), player.getXRot());
            player.setDeltaMovement(new Vec3(v.x, v.y, v.z).scale(1 / 20.0));
            player.fallDistance = 0;
            CraftTracking.send(player, craft);
            freeze(player, craft, member.spot());
        }
    }
    private static void freeze(ServerPlayer player, ServerSubLevel craft, Vector3d spot) {
        ((PlayerFreezeExtension) player).sable$freezeTo(craft.getUniqueId(), spot);
        player.connection.send(new ClientboundCustomPayloadPacket(new ClientboundFreezePlayerPacket(craft.getUniqueId(), spot)));
    }

    private record Crew(ServerPlayer player, Vector3d spot) {}
    private static List<Crew> crew(ServerLevel level, ServerSubLevel craft) {
        List<Crew> crew = new ArrayList<>();
        var pose = craft.logicalPose();
        for (ServerPlayer player : level.players()) {
            if (!player.isAlive() || player.isSpectator()) continue;
            if (onACraft(level, player) != craft) continue;
            Vector3d held = CrewSetDown.spot(player, craft.getUniqueId());
            crew.add(new Crew(player, held != null ? held : CabinEyes.feet(player, pose)));
        }
        return crew;
    }
    private static ServerSubLevel onACraft(ServerLevel level, ServerPlayer player) {
        var container = SubLevelContainer.getContainer(level);
        if (container == null) return null;
        var kept = CrewSetDown.craft(player);
        if (kept != null && container.getSubLevel(kept) instanceof ServerSubLevel held && !held.isRemoved()) return held;
        if (SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player) instanceof ServerSubLevel standing && !standing.isRemoved()) return standing;
        var box = player.getBoundingBox();
        for (ServerSubLevel craft : container.getAllSubLevels())
            if (!craft.isRemoved() && craft.boundingBox().toMojang().inflate(1.5).intersects(box)) return craft;
        return null;
    }

    private static CompoundTag notes(ServerSubLevel craft) {
        var tag = craft.getUserDataTag();
        if (tag == null) {
            tag = new CompoundTag();
            craft.setUserDataTag(tag);
        }
        return tag;
    }
    private static String fmt(Vec3 v) { return String.format(Locale.ROOT, "(%.0f, %.0f, %.0f)", v.x, v.y, v.z); }

    private CraftRescale() {}
}
