package com.beyondthecosmos.space.sable;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.DeckSpot;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.MarsOrbit;
import com.beyondthecosmos.space.Orbit;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceShift;
import com.beyondthecosmos.space.StarSystem;
import dev.ryanhcode.sable.SableConfig;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.ticket.SubLevelLoadingTicketType;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.math.BoundingBox3d;
import dev.ryanhcode.sable.companion.math.BoundingBox3dc;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.util.Unit;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4d;
import org.joml.Vector3d;

/** The chunks a moving craft with crew aboard is about to fly over. */
public final class CraftAhead {
    private static final double AHEAD = 2, SPACE_AHEAD = 0.5;
    private static final double SLOW = 8;
    private static final int LAPSE = 40, SPACE_LAPSE = 10;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("beyondthecosmos_craft_ahead", Comparator.comparingLong(ChunkPos::toLong), LAPSE),
            SPACE_TICKET = TicketType.create("beyondthecosmos_craft_ahead_space", Comparator.comparingLong(ChunkPos::toLong), SPACE_LAPSE);

    public static void tick(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            boolean space = level.dimension().equals(CelestialBodies.SPACE);
            if (!space && level.players().isEmpty()) continue;
            var crafts = SubLevelContainer.getContainer(level);
            if (crafts == null) continue;
            for (ServerSubLevel craft : crafts.getAllSubLevels()) {
                if (craft.isRemoved()) continue;
                var handle = RigidBodyHandle.of(craft);
                if (handle == null || !handle.isValid()) continue;
                Vector3d velocity = handle.getLinearVelocity(new Vector3d());
                if (space) velocity = keepSpeed(craft, handle, velocity);
                double speed = velocity.length();
                boolean orbiting = space && orbiting(level, craft, velocity);
                if (space) keepLoaded(crafts, craft, orbiting);
                if (speed >= SLOW && crewed(level, craft, speed) || orbiting) holdAhead(level, craft, velocity, speed);
            }
        }
        SEEN.keySet().removeIf(ServerSubLevel::isRemoved);
        KEPT.keySet().removeIf(ServerSubLevel::isRemoved);
    }

    private static final SubLevelLoadingTicketType<Unit> IN_ORBIT =
            SubLevelLoadingTicketType.create(CelestialBodies.id("in_orbit"), Unit.CODEC);
    public static void register() {}
    private static final Map<ServerSubLevel, Boolean> KEPT = new IdentityHashMap<>();
    public static int keptLoaded() {
        int kept = 0;
        for (boolean each : KEPT.values()) if (each) kept++;
        return kept;
    }
    private static void keepLoaded(ServerSubLevelContainer crafts, ServerSubLevel craft, boolean orbiting) {
        Boolean was = KEPT.put(craft, orbiting);
        if (was != null && was == orbiting) return;
        if (orbiting) crafts.addForceLoadTicket(craft, IN_ORBIT, Unit.INSTANCE);
        else crafts.removeForceLoadTicket(craft, IN_ORBIT, Unit.INSTANCE);
    }
    public static void stopped() { KEPT.clear(); SEEN.clear(); }
    static void letGo(ServerSubLevel craft) {
        if (KEPT.remove(craft) == null) return;
        if (SubLevelContainer.getContainer(craft.getLevel()) instanceof ServerSubLevelContainer crafts)
            crafts.removeForceLoadTicket(craft, IN_ORBIT, Unit.INSTANCE);
    }

    private static boolean orbiting(ServerLevel level, ServerSubLevel craft, Vector3d velocity) {
        if (CraftGravity.exempt(craft)) return false;
        var at = craft.logicalPose().position();
        double time = level.getGameTime();
        var local = new Vec3(at.x(), at.y(), at.z());
        var slot = SpaceFrame.at(local);
        var place = slot.toTrue(local, time);
        var moving = slot.trueVelocity(new Vec3(velocity.x, velocity.y, velocity.z), time);
        var ruler = Gravity.ruler(place, time);
        if (ruler.body() != null && Orbit.of(ruler.mu(), place.subtract(ruler.center()),
                moving.subtract(ruler.velocity().scale(20))).closed()) return true;
        var sun = Gravity.starAt(place, time);
        var round = Orbit.of(sun.mu(), place.subtract(sun.center()), moving.subtract(sun.velocity().scale(20)));
        double most = sun.system() == StarSystem.GARGANTUA ? 2 * CelestialBodies.THELEME_ORBIT.farthest()
                : 4 * MarsOrbit.earthRadius();
        return round.closed() && round.highest() < most;
    }

    private static final Map<ServerSubLevel, Boolean> SEEN = new IdentityHashMap<>();
    static final String VELOCITY = BeyondTheCosmos.MOD_ID + ":velocity";
    private static Vector3d keepSpeed(ServerSubLevel craft, RigidBodyHandle handle, Vector3d velocity) {
        var notes = craft.getUserDataTag();
        if (notes == null) {
            notes = new CompoundTag();
            craft.setUserDataTag(notes);
        }
        if (SEEN.put(craft, Boolean.TRUE) == null && notes.contains(VELOCITY)) {
            var saved = notes.getCompound(VELOCITY);
            var was = new Vector3d(saved.getDouble("x"), saved.getDouble("y"), saved.getDouble("z"));
            double retained = SableConfig.VELOCITY_RETAINED_ON_LOAD.getAsDouble();
            if (retained < 1 && was.length() > 1 && new Vector3d(was).mul(retained).distance(velocity) < 0.02 * was.length()) {
                handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
                Vector3d rest = new Vector3d(was).mul(1 - retained);
                handle.addLinearAndAngularVelocity(rest, new Vector3d());
                velocity = new Vector3d(velocity).add(rest);
            }
        }
        var tag = new CompoundTag();
        tag.putDouble("x", velocity.x);
        tag.putDouble("y", velocity.y);
        tag.putDouble("z", velocity.z);
        notes.put(VELOCITY, tag);
        return velocity;
    }

    private static boolean crewed(ServerLevel level, ServerSubLevel craft, double speed) {
        var near = craft.boundingBox().toMojang().inflate(16 + speed * 0.5);
        for (var player : level.players()) {
            if (player.isSpectator()) continue;
            var moved = SpaceShift.movedWith(player);
            if (SableCompanion.INSTANCE.getTrackingOrVehicleSubLevel(player) == craft || near.contains(player.position())
                    || craft.getUniqueId().equals(DeckSpot.craft(player))
                    || moved != null && moved.crafts().contains(craft.getUniqueId()))
                return true;
        }
        return false;
    }

    private static void holdAhead(ServerLevel level, ServerSubLevel craft, Vector3d velocity, double speed) {
        boolean space = level.dimension().equals(CelestialBodies.SPACE);
        var chunks = level.getChunkSource();
        for (long chunk : under(craft, velocity, speed, 0, 0, 0, space ? SPACE_AHEAD : AHEAD)) {
            var pos = new ChunkPos(chunk);
            chunks.addRegionTicket(space ? SPACE_TICKET : TICKET, pos, 2, pos);
        }
    }
    static LongOpenHashSet under(ServerSubLevel craft, Vector3d velocity, double speed, double offsetX, double offsetZ, double from, double to) {
        return under(craft, velocity, speed, offsetX, offsetZ, from, to, 0, 0);
    }
    static LongOpenHashSet under(ServerSubLevel craft, Vector3d velocity, double speed, double offsetX, double offsetZ, double from, double to, double pullX, double pullZ) {
        return under(craft.boundingBox(), velocity, speed, offsetX, offsetZ, from, to, pullX, pullZ);
    }
    static LongOpenHashSet under(BoundingBox3dc box, Vector3d velocity, double speed, double offsetX, double offsetZ,
            double from, double to, double pullX, double pullZ) {
        int steps = Math.max(1, (int) Math.ceil(speed * (to - from) / 8));
        LongOpenHashSet under = new LongOpenHashSet();
        for (int i = 0; i <= steps; i++) {
            double t = from + (to - from) * i / steps, dx = velocity.x * t + pullX * t * t / 2 + offsetX, dz = velocity.z * t + pullZ * t * t / 2 + offsetZ;
            for (int x = Mth.floor(box.minX() + dx) >> 4; x <= Mth.floor(box.maxX() + dx) >> 4; x++)
                for (int z = Mth.floor(box.minZ() + dz) >> 4; z <= Mth.floor(box.maxZ() + dz) >> 4; z++)
                    under.add(ChunkPos.asLong(x, z));
        }
        return under;
    }
    static BoundingBox3d boundsNow(ServerSubLevel craft) {
        var box = new BoundingBox3d();
        var plot = craft.getPlot() == null ? null : craft.getPlot().getBoundingBox();
        if (plot == null) return box.set(craft.boundingBox());
        box.set(plot.minX(), plot.minY(), plot.minZ(), plot.maxX() + 1.0, plot.maxY() + 1.0, plot.maxZ() + 1.0);
        return box.transform(craft.logicalPose(), new Matrix4d(), box);
    }

    private CraftAhead() {}
}
