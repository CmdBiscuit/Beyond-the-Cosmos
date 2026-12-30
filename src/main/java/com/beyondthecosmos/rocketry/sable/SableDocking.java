package com.beyondthecosmos.rocketry.sable;

import com.beyondthecosmos.rocketry.Coupling;
import com.beyondthecosmos.rocketry.DockingPortBlockEntity;
import com.beyondthecosmos.space.sable.CraftTruePlace;
import dev.ryanhcode.sable.api.physics.constraint.FixedConstraintConfiguration;
import dev.ryanhcode.sable.api.physics.handle.RigidBodyHandle;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.companion.SableCompanion;
import dev.ryanhcode.sable.companion.math.Pose3d;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/** Docking on Sable's side. */
public final class SableDocking {
    public static final double REACH = 0.6;
    public static final double OFF_CENTRE = 0.5;
    public static final double LINED_UP = Math.cos(Math.toRadians(15));
    public static final double SLOWEST = 2.5;
    public static final double PARTING = 0.5;
    public static final int REST = 40;
    public static final double APART = 1.5;
    public static final int LOST_TICKS = 100;

    public static DockingPortBlockEntity port(BlockPos pos, BlockState state) { return new SableDockingPortBlockEntity(pos, state); }

    @Nullable static ServerSubLevel craftOf(DockingPortBlockEntity port) {
        return SableCompanion.INSTANCE.getContaining(port) instanceof ServerSubLevel craft && !craft.isRemoved() ? craft : null;
    }

    public static void tick(DockingPortBlockEntity port) {
        if (!(port.getLevel() instanceof ServerLevel level) || !(port instanceof SableDockingPortBlockEntity self)) return;
        if (port.docked()) {
            hold(level, self);
            return;
        }
        self.dropJoint();
        if (port.partedFrom() != null) {
            var parted = Coupling.port(level, port.partedFrom());
            if (parted == null || face(parted).distance(face(port)) > APART) port.apart();
        }
        if (port.resting <= 0) seek(level, port);
    }

    private static void hold(ServerLevel level, SableDockingPortBlockEntity self) {
        var partner = Coupling.port(level, self.partner());
        if (partner == null) {
            self.dropJoint();
            if (++self.lost > LOST_TICKS) self.setPartner(null);
            return;
        }
        if (!self.id().equals(partner.partner())) {
            self.dropJoint();
            self.setPartner(null);
            return;
        }
        self.lost = 0;
        if (self.id().compareTo(partner.id()) > 0) {
            self.dropJoint();
            return;
        }
        ServerSubLevel a = craftOf(self), b = craftOf(partner);
        if (a == b) {
            self.dropJoint();
            return;
        }
        if (self.holds(a, b, partner)) return;
        self.dropJoint();
        join(level, self, a, partner, b);
    }

    private static void join(ServerLevel level, SableDockingPortBlockEntity first, @Nullable ServerSubLevel a, DockingPortBlockEntity second, @Nullable ServerSubLevel b) {
        if (a == null && b == null) return;
        Quaterniondc qa = a == null ? new Quaterniond() : a.logicalPose().orientation();
        Quaterniondc qb = b == null ? new Quaterniond() : b.logicalPose().orientation();
        Vector3d out = qa.transform(way(first.facing()));
        Vector3d into = qb.transform(way(second.facing())).negate();
        Quaterniond turn = new Quaterniond();
        Vector3d axis = new Vector3d(out).cross(into);
        if (axis.lengthSquared() > 1.0E-18) turn.rotateAxis(-Math.acos(Mth.clamp(out.dot(into), -1, 1)), axis.normalize());
        Quaterniond orientation = new Quaterniond(turn).mul(qb).premul(new Quaterniond(qa).conjugate());
        var config = new FixedConstraintConfiguration(local(first), local(second), orientation);
        var container = SubLevelContainer.getContainer(level);
        if (container == null) return;
        var joint = container.physicsSystem().getPipeline().addConstraint(a, b, config);
        if (joint == null) return;
        joint.setContactsEnabled(false);
        first.held(joint, a, b, second, local(first), local(second), orientation);
        if (a != null) wake(a);
        if (b != null) wake(b);
    }

    private static void seek(ServerLevel level, DockingPortBlockEntity port) {
        ServerSubLevel a = craftOf(port);
        Vector3d faceA = face(port), wayA = worldWay(port);
        double near = Math.max(REACH, comingInFrom(faceA));
        for (var other : Coupling.ports(level)) {
            if (other == port || other.docked() || other.resting > 0 || port.id().compareTo(other.id()) > 0) continue;
            if (other.id().equals(port.partedFrom()) || port.id().equals(other.partedFrom())) continue;
            ServerSubLevel b = craftOf(other);
            if (a == b) continue;
            Vector3d gap = face(other).sub(faceA);
            double apart = gap.length();
            if (apart > near) continue;
            if (-wayA.dot(worldWay(other)) < LINED_UP) continue;
            double along = gap.dot(wayA);
            if (new Vector3d(gap).fma(-along, wayA).length() > OFF_CENTRE) continue;
            Vector3d closing = velocityAt(b, face(other)).sub(velocityAt(a, faceA));
            if (closing.length() > SLOWEST) continue;
            if (apart > REACH) {
                keepApartFarOut(level, port, other);
                continue;
            }
            dock(level, port, other);
            return;
        }
    }

    static double comingInFrom(Vector3dc at) {
        double x = Math.ulp((float) at.x()), y = Math.ulp((float) at.y()), z = Math.ulp((float) at.z());
        double touch = 2 * Math.sqrt(x * x + y * y + z * z) + SLOWEST / 20;
        return touch > REACH ? touch : 0;
    }
    private static void keepApartFarOut(ServerLevel level, DockingPortBlockEntity first, DockingPortBlockEntity second) {
        ServerSubLevel a = craftOf(first), b = craftOf(second);
        if (a == null || b == null || a == b || comingInFrom(face(first)) <= 0) return;
        SableCoupling.keepApartTillClear(level, a, b);
    }

    static void dock(ServerLevel level, DockingPortBlockEntity a, DockingPortBlockEntity b) {
        snap(a, b);
        a.setPartner(b.id());
        b.setPartner(a.id());
        a.resting = b.resting = 0;
        Vector3d at = face(a);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 1.0f, 0.7f);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 0.8f, 0.6f);
        var holder = a.id().compareTo(b.id()) <= 0 ? a : b;
        if (holder instanceof SableDockingPortBlockEntity self) hold(level, self);
    }

    public static void undock(DockingPortBlockEntity port) {
        if (!(port.getLevel() instanceof ServerLevel level)) return;
        var partner = Coupling.port(level, port.partner());
        if (port instanceof SableDockingPortBlockEntity self) self.dropJoint();
        port.setPartner(null);
        port.resting = REST;
        Vector3d at = face(port);
        level.playSound(null, at.x, at.y, at.z, SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.9f, 0.8f);
        level.sendParticles(ParticleTypes.POOF, at.x, at.y, at.z, 6, 0.2, 0.2, 0.2, 0.02);
        if (partner == null || !port.id().equals(partner.partner())) return;
        if (partner instanceof SableDockingPortBlockEntity other) other.dropJoint();
        partner.setPartner(null);
        partner.resting = REST;
        keepApartFarOut(level, port, partner);
        push(port, partner);
    }

    private static void snap(DockingPortBlockEntity a, DockingPortBlockEntity b) {
        ServerSubLevel ca = craftOf(a), cb = craftOf(b);
        if (ca == null && cb == null) return;
        Set<ServerSubLevel> ga = ca == null ? Set.of() : group(ca), gb = cb == null ? Set.of() : group(cb);
        if (ca != null && gb.contains(ca)) return;
        double ma = ca == null ? Double.POSITIVE_INFINITY : mass(ga), mb = cb == null ? Double.POSITIVE_INFINITY : mass(gb);
        boolean moveB = ca == null || cb != null && !(ma < mb);
        DockingPortBlockEntity still = moveB ? a : b, mover = moveB ? b : a;
        Quaterniond turn = new Quaterniond().rotationTo(worldWay(mover).negate(), worldWay(still));
        Vector3d from = face(mover), to = face(still);
        for (ServerSubLevel craft : moveB ? gb : ga) {
            RigidBodyHandle handle = RigidBodyHandle.of(craft);
            if (handle == null || !handle.isValid()) continue;
            var pose = craft.logicalPose();
            Vector3d position = turn.transform(new Vector3d(pose.position()).sub(from)).add(to);
            handle.teleport(position, new Quaterniond(turn).mul(pose.orientation()).normalize());
            CraftTruePlace.retake(craft);
        }
    }

    private static void push(DockingPortBlockEntity first, DockingPortBlockEntity second) {
        ServerSubLevel a = craftOf(first), b = craftOf(second);
        Set<ServerSubLevel> ga = a == null ? Set.of() : group(a), gb = b == null ? Set.of() : group(b);
        if (a != null && gb.contains(a)) return;
        double ma = a == null ? Double.POSITIVE_INFINITY : mass(ga), mb = b == null ? Double.POSITIVE_INFINITY : mass(gb);
        double share = a == null ? mb : b == null ? ma : ma * mb / (ma + mb);
        if (!(share > 0) || Double.isInfinite(share)) return;
        Vector3d impulse = worldWay(first).mul(PARTING * share);
        if (b != null) kick(gb, b, local(second), impulse, mb);
        if (a != null) kick(ga, a, local(first), new Vector3d(impulse).negate(), ma);
    }
    private static void kick(Set<ServerSubLevel> side, ServerSubLevel craft, Vector3d at, Vector3d impulse, double mass) {
        Vector3d speed = new Vector3d(impulse).div(mass), spin = new Vector3d();
        var data = craft.getMassTracker();
        if (side.size() == 1 && data != null && !data.isInvalid()) {
            Quaterniondc frame = craft.logicalPose().orientation();
            Vector3d turn = new Vector3d(at).sub(data.getCenterOfMass()).cross(frame.transformInverse(new Vector3d(impulse)));
            data.getInverseInertiaTensor().transform(turn, spin);
            if (Double.isFinite(spin.x) && Double.isFinite(spin.y) && Double.isFinite(spin.z)) frame.transform(spin);
            else spin.zero();
        }
        for (var each : side) {
            RigidBodyHandle handle = RigidBodyHandle.of(each);
            if (handle != null && handle.isValid()) handle.addLinearAndAngularVelocity(speed, each == craft ? spin : new Vector3d());
        }
    }
    private static void wake(ServerSubLevel craft) {
        RigidBodyHandle handle = RigidBodyHandle.of(craft);
        if (handle != null && handle.isValid()) handle.applyLinearAndAngularImpulse(new Vector3d(), new Vector3d(), true);
    }

    static final double KEEP_PLACE = 0.005, KEEP_TURN = 0.0005;
    public static long keptTogether;

    record Link(@Nullable ServerSubLevel a, @Nullable ServerSubLevel b, Vector3dc ringA, Vector3dc ringB, Quaterniondc turn) {}

    public static void keepTogether(ServerLevel level) {
        Map<ServerSubLevel, List<Link>> links = new IdentityHashMap<>();
        List<Link> toWorld = new ArrayList<>();
        for (var port : Coupling.ports(level)) {
            if (!(port instanceof SableDockingPortBlockEntity self) || !port.docked()) continue;
            Link link = self.link(level);
            if (link == null || link.a() == link.b()) continue;
            if (link.a() != null) links.computeIfAbsent(link.a(), k -> new ArrayList<>()).add(link);
            if (link.b() != null) links.computeIfAbsent(link.b(), k -> new ArrayList<>()).add(link);
            if (link.a() == null || link.b() == null) toWorld.add(link);
        }
        if (links.isEmpty()) return;
        Set<ServerSubLevel> placed = Collections.newSetFromMap(new IdentityHashMap<>());
        ArrayDeque<ServerSubLevel> next = new ArrayDeque<>();
        for (Link link : toWorld) {
            ServerSubLevel craft = link.a() != null ? link.a() : link.b();
            if (!placed.add(craft)) continue;
            put(link, craft);
            next.add(craft);
        }
        spread(next, placed, links);
        var heaviestFirst = new ArrayList<>(links.keySet());
        heaviestFirst.sort(Comparator.comparingDouble((ServerSubLevel craft) -> {
            double mass = mass(craft);
            return Double.isFinite(mass) ? -mass : 0;
        }).thenComparing(ServerSubLevel::getUniqueId));
        for (var craft : heaviestFirst) {
            if (!placed.add(craft)) continue;
            next.add(craft);
            spread(next, placed, links);
        }
    }
    private static void spread(ArrayDeque<ServerSubLevel> next, Set<ServerSubLevel> placed, Map<ServerSubLevel, List<Link>> links) {
        while (!next.isEmpty()) {
            ServerSubLevel from = next.poll();
            for (Link link : links.getOrDefault(from, List.of())) {
                ServerSubLevel other = link.a() == from ? link.b() : link.a();
                if (other == null || !placed.add(other)) continue;
                put(link, other);
                next.add(other);
            }
        }
    }
    private static void put(Link link, ServerSubLevel craft) {
        boolean second = link.b() == craft;
        ServerSubLevel other = second ? link.a() : link.b();
        Vector3dc ringOther = second ? link.ringA() : link.ringB(), ringMine = second ? link.ringB() : link.ringA();
        Vector3d ring = other == null ? new Vector3d(ringOther) : other.logicalPose().transformPosition(new Vector3d(ringOther));
        Quaterniond want = other == null ? new Quaterniond() : new Quaterniond(other.logicalPose().orientation());
        if (second) want.mul(link.turn());
        else want.mul(new Quaterniond(link.turn()).conjugate());
        want.normalize();
        var pose = craft.logicalPose();
        double off = pose.transformPosition(new Vector3d(ringMine)).distance(ring);
        Quaterniond now = new Quaterniond(pose.orientation()).normalize();
        double turned = 2 * Math.acos(Math.min(1, Math.abs(now.x * want.x + now.y * want.y + now.z * want.z + now.w * want.w)));
        if (!(off > KEEP_PLACE || turned > KEEP_TURN)) return;
        RigidBodyHandle handle = RigidBodyHandle.of(craft);
        if (handle == null || !handle.isValid()) return;
        var turnedPose = new Pose3d(pose);
        turnedPose.orientation().set(want);
        turnedPose.position().zero();
        Vector3d position = ring.sub(turnedPose.transformPosition(new Vector3d(ringMine)));
        handle.teleport(position, want);
        CraftTruePlace.retake(craft);
        keptTogether++;
    }

    private static Vector3d way(Direction direction) { return new Vector3d(direction.getStepX(), direction.getStepY(), direction.getStepZ()); }
    static Vector3d local(DockingPortBlockEntity port) {
        BlockPos pos = port.getBlockPos();
        Direction facing = port.facing();
        return new Vector3d(pos.getX() + 0.5 + 0.5 * facing.getStepX(), pos.getY() + 0.5 + 0.5 * facing.getStepY(), pos.getZ() + 0.5 + 0.5 * facing.getStepZ());
    }
    public static Vector3d face(DockingPortBlockEntity port) {
        ServerSubLevel craft = craftOf(port);
        Vector3d at = local(port);
        return craft == null ? at : craft.logicalPose().transformPosition(at);
    }
    public static Vector3d worldWay(DockingPortBlockEntity port) {
        ServerSubLevel craft = craftOf(port);
        Vector3d way = way(port.facing());
        return craft == null ? way : craft.logicalPose().orientation().transform(way);
    }
    private static Vector3d velocityAt(@Nullable ServerSubLevel craft, Vector3d at) {
        if (craft == null) return new Vector3d();
        RigidBodyHandle handle = RigidBodyHandle.of(craft);
        var mass = craft.getMassTracker();
        if (handle == null || !handle.isValid() || mass == null || mass.isInvalid()) return new Vector3d();
        Vector3d centre = craft.logicalPose().transformPosition(new Vector3d(mass.getCenterOfMass()));
        Vector3d spin = handle.getAngularVelocity(new Vector3d());
        return handle.getLinearVelocity(new Vector3d()).add(spin.cross(new Vector3d(at).sub(centre)));
    }
    private static double mass(ServerSubLevel craft) {
        var mass = craft.getMassTracker();
        return mass == null || mass.isInvalid() ? Double.NaN : mass.getMass();
    }
    private static double mass(Set<ServerSubLevel> crafts) {
        double sum = 0;
        for (var craft : crafts) sum += mass(craft);
        return sum;
    }

    private record Groups(long tick, Map<ServerSubLevel, Set<ServerSubLevel>> of) {}
    private static final Map<ResourceKey<Level>, Groups> GROUPS = new HashMap<>();

    public static boolean docked(ServerSubLevel a, ServerSubLevel b) { return a == b || group(a).contains(b); }
    public static Set<ServerSubLevel> group(ServerSubLevel craft) {
        ServerLevel level = craft.getLevel();
        long now = level.getGameTime();
        Groups groups = GROUPS.get(level.dimension());
        if (groups == null || groups.tick() != now) {
            groups = new Groups(now, groups(level));
            GROUPS.put(level.dimension(), groups);
        }
        Set<ServerSubLevel> group = groups.of().get(craft);
        return group == null ? Set.of(craft) : group;
    }
    private static Map<ServerSubLevel, Set<ServerSubLevel>> groups(ServerLevel level) {
        Map<ServerSubLevel, Set<ServerSubLevel>> of = new IdentityHashMap<>();
        for (var port : Coupling.ports(level)) {
            if (!port.docked()) continue;
            var partner = Coupling.port(level, port.partner());
            if (partner == null || !port.id().equals(partner.partner())) continue;
            ServerSubLevel a = craftOf(port), b = craftOf(partner);
            if (a == null || b == null || a == b) continue;
            Set<ServerSubLevel> ga = of.computeIfAbsent(a, k -> new HashSet<>(Set.of(k))), gb = of.computeIfAbsent(b, k -> new HashSet<>(Set.of(k)));
            if (ga == gb) continue;
            ga.addAll(gb);
            for (var craft : gb) of.put(craft, ga);
        }
        return of;
    }
    public static void regroup(Level level) { GROUPS.remove(level.dimension()); }
    public static boolean holdsJoint(DockingPortBlockEntity port) { return port instanceof SableDockingPortBlockEntity self && self.holdsJoint(); }
    public static void stopped() { GROUPS.clear(); }

    private SableDocking() {}
}
