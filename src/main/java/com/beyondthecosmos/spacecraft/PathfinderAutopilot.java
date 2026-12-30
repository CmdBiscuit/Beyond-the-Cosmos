package com.beyondthecosmos.spacecraft;

import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.CubeFace;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTravel;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;

public final class PathfinderAutopilot {
    public enum Phase { OFF, PREPARE, LAUNCH, ORBIT, APPROACH, SEARCH, CLEAR, ALIGN, DESCEND, TOUCHDOWN }
    public static final double MAX_APPROACH = 6_000;
    private static final List<BlockPos> OFFSETS = offsets();
    private final PathfinderEntity craft;
    private CompoundTag cachedTag;
    private Plan cached;
    private long lastRequest = Long.MIN_VALUE, stageStarted;
    private int searchIndex, searchPasses, obstructionTicks;
    private Vec3 searchOrigin;
    private BlockPos site;
    private double cruiseY;

    public record Plan(Phase phase, @Nullable CelestialBody body, Vec3 point, float heading) {}
    public PathfinderAutopilot(PathfinderEntity craft) { this.craft = craft; }
    public Plan plan() {
        CompoundTag tag = craft.flightPlanData();
        if (tag != cachedTag) {
            cachedTag = tag;
            int phase = tag.getInt("Phase");
            Phase kind = phase >= 0 && phase < Phase.values().length ? Phase.values()[phase] : Phase.OFF;
            CelestialBody body = CelestialBodies.ALL.stream().filter(b -> b.id().equals(tag.getString("Body"))).findFirst().orElse(null);
            cached = new Plan(kind, body, new Vec3(tag.getDouble("X"), tag.getDouble("Y"), tag.getDouble("Z")), tag.getFloat("Heading"));
        }
        return cached;
    }
    public boolean active() { return plan().phase() != Phase.OFF; }
    public void changed() {
        cachedTag = null;
        if (craft.level().isClientSide && !active()) craft.setDeltaMovement(Vec3.ZERO);
    }
    private void publish(Phase phase, CelestialBody body, Vec3 point, float heading) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Phase", phase.ordinal()); tag.putString("Body", body.id());
        tag.putDouble("X", point.x); tag.putDouble("Y", point.y); tag.putDouble("Z", point.z); tag.putFloat("Heading", heading);
        craft.publishFlightPlan(tag);
        stageStarted = craft.level().getGameTime(); obstructionTicks = 0;
    }
    private void say(String key) {
        if (craft.getControllingPassenger() instanceof Player pilot)
            pilot.displayClientMessage(Component.translatable("message.beyondthecosmos.autoflight_" + key), true);
    }

    public boolean toggle(Player sender) {
        if (craft.level().isClientSide || sender != craft.getControllingPassenger()) return false;
        long now = craft.level().getGameTime();
        if (active()) { lastRequest = now; cancel("cancelled"); return true; }
        if (lastRequest != Long.MIN_VALUE && now - lastRequest < 5) return false;
        lastRequest = now;
        var surface = CelestialBodies.forSurface(craft.level().dimension());
        if (surface.isPresent()) {
            CelestialBody body = surface.get();
            if (!canLevel()) { say("no_room"); return false; }
            float heading = PathfinderEntity.heading(craft.attitude(), craft.getYRot());
            if (PathfinderLandingSite.nearGround(craft)) {
                if (!CosmosConfig.AUTOMATIC_TRAVEL.get()) { say("travel_disabled"); return false; }
                if (!PathfinderLandingSite.clearVertical(craft, 12)) { say("obstructed"); return false; }
                publish(Phase.PREPARE, body, craft.position(), heading); say("takeoff");
            } else {
                startSearch(body, heading); say("landing");
            }
        } else if (craft.level().dimension().equals(CelestialBodies.SPACE)) {
            if (!CosmosConfig.AUTOMATIC_TRAVEL.get()) { say("travel_disabled"); return false; }
            CelestialBody target = craft.hyperdriveAim();
            Vec3 place = SpaceFrame.toTrue(craft.position(), now);
            if (target == null) {
                target = CelestialBodies.ALL.stream().min(Comparator.comparingDouble(b -> b.distanceToSurface(place, now))).orElse(null);
                if (target == null || target.distanceToSurface(place, now) > 1_200) { say("aim"); return false; }
            }
            if (target.distanceToSurface(place, now) > MAX_APPROACH) { say("too_far"); return false; }
            Vec3 local = target.toBodyDirection(place.subtract(target.center(now)), now);
            CubeFace face = CubeFace.facing(local);
            var frame = face.frame(); double margin = target.halfSize() * 0.9;
            Vec3 aim = frame.up().scale(target.halfSize() + target.entryClearance() - 0.08)
                    .add(frame.east().scale(Math.clamp(local.dot(frame.east()), -margin, margin)))
                    .add(frame.north().scale(Math.clamp(local.dot(frame.north()), -margin, margin)));
            Quaterniond attitude = CraftTravel.toSpace(target.faceFrame(face, now)).conjugate().mul(craft.attitude());
            publish(Phase.APPROACH, target, aim, PathfinderEntity.heading(attitude, 0)); say("landing");
        } else { say("unsupported"); return false; }
        craft.resetAutomaticThrust();
        return true;
    }

    public void cancel(String reason) {
        if (!active()) return;
        say(reason); craft.publishFlightPlan(new CompoundTag()); craft.setDeltaMovement(Vec3.ZERO);
        craft.setAttitude(new Quaterniond(craft.attitude()));
        site = null; searchOrigin = null;
    }
    private void finish(String message) { cancel(message); }
    private boolean canLevel() {
        double radius = Math.hypot(PathfinderEntity.WIDTH, PathfinderEntity.LENGTH) / 2;
        var upright = new AABB(craft.getX() - radius, craft.getY() + .02, craft.getZ() - radius,
                craft.getX() + radius, craft.getY() + PathfinderEntity.HEIGHT, craft.getZ() + radius);
        return !craft.level().getBlockCollisions(craft, upright.minmax(craft.getBoundingBox().deflate(.02))).iterator().hasNext();
    }
    private void startSearch(CelestialBody body, float heading) {
        searchOrigin = craft.position(); searchIndex = searchPasses = 0; site = null;
        publish(Phase.SEARCH, body, searchOrigin, heading);
    }

    public void tick() {
        if (!(craft.level() instanceof ServerLevel level) || !active()) return;
        if (craft.getControllingPassenger() == null) { cancel("cancelled"); return; }
        Plan p = plan();
        if (p.body() == null) { cancel("unsupported"); return; }
        long age = level.getGameTime() - stageStarted;
        if (age > 1_800) { cancel("timeout"); return; }
        boolean space = level.dimension().equals(CelestialBodies.SPACE);
        if ((p.phase() == Phase.APPROACH || p.phase() == Phase.ORBIT) != space) { cancel("cancelled"); return; }
        if (!space && (craft.horizontalCollision || craft.verticalCollision && p.phase() != Phase.TOUCHDOWN
                && p.phase() != Phase.PREPARE) && age > 30) {
            if (++obstructionTicks > 35) { cancel("obstructed"); return; }
        } else obstructionTicks = 0;
        switch (p.phase()) {
            case PREPARE -> {
                if (age >= 30 && craft.up().y > .995) {
                    if (!PathfinderLandingSite.clearVertical(craft, 12)) { cancel("obstructed"); return; }
                    publish(Phase.LAUNCH, p.body(), new Vec3(p.point().x, p.body().exitAltitude() + 2, p.point().z), p.heading());
                }
            }
            case ORBIT -> {
                if (craft.position().distanceTo(target(level.getGameTime())) < .6 && age > 15) finish("orbit");
            }
            case SEARCH -> search(level, p, age);
            case CLEAR -> {
                if (Math.abs(craft.getY() - p.point().y) < .35 && craft.up().y > .998)
                    publish(Phase.ALIGN, p.body(), new Vec3(site.getX() + .5, cruiseY, site.getZ() + .5), p.heading());
            }
            case ALIGN -> {
                if (craft.position().distanceTo(p.point()) < .35)
                    publish(Phase.DESCEND, p.body(), new Vec3(site.getX() + .5, site.getY() + 12, site.getZ() + .5), p.heading());
            }
            case DESCEND -> {
                if (craft.getY() <= p.point().y + .35)
                    publish(Phase.TOUCHDOWN, p.body(), new Vec3(site.getX() + .5, site.getY() - .03, site.getZ() + .5), p.heading());
            }
            case TOUCHDOWN -> {
                if ((craft.onGround() || level.getBlockCollisions(craft, craft.getBoundingBox().move(0, -.05, 0)).iterator().hasNext())
                        && Math.abs(craft.getY() - site.getY()) < .05
                        && Math.hypot(craft.getX() - p.point().x, craft.getZ() - p.point().z) < .3) finish("landed");
            }
            default -> {}
        }
    }
    private void search(ServerLevel level, Plan p, long age) {
        if (searchOrigin == null) searchOrigin = craft.position();
        if (age % 20 == 0) SpaceTravel.prewarmArrival(level, searchOrigin, 3);
        for (int budget = 0; budget < 8 && searchIndex < OFFSETS.size(); budget++, searchIndex++) {
            BlockPos offset = OFFSETS.get(searchIndex);
            int x = (int) Math.floor(searchOrigin.x) + offset.getX(), z = (int) Math.floor(searchOrigin.z) + offset.getZ();
            var found = PathfinderLandingSite.probe(level, craft, x, z);
            if (found == null) continue;
            double high = Math.max(craft.getY(), found.getY() + 18);
            int samples = (int) Math.ceil(Math.hypot(x + .5 - craft.getX(), z + .5 - craft.getZ()));
            boolean ready = true;
            for (int step = 0; step <= samples; step++) {
                double t = samples == 0 ? 0 : step / (double) samples;
                int sx = (int) Math.floor(craft.getX() + (x + .5 - craft.getX()) * t);
                int sz = (int) Math.floor(craft.getZ() + (z + .5 - craft.getZ()) * t);
                if (!PathfinderLandingSite.loaded(level, sx, sz)) { ready = false; break; }
                for (int dx : new int[]{-3, 0, 3}) for (int dz : new int[]{-3, 0, 3})
                    high = Math.max(high, level.getHeight(HeightmapHolder.TYPE, sx + dx, sz + dz) + 7);
            }
            if (!ready || high >= p.body().exitAltitude() - 3 || !PathfinderLandingSite.clearVertical(craft, high - craft.getY())) continue;
            site = found; cruiseY = high;
            publish(Phase.CLEAR, p.body(), new Vec3(craft.getX(), high, craft.getZ()), p.heading());
            return;
        }
        if (searchIndex == OFFSETS.size()) {
            searchIndex = 0;
            if (++searchPasses >= 5 && age > 120) cancel("no_site");
        }
    }
    private static final class HeightmapHolder {
        private static final Heightmap.Types TYPE = Heightmap.Types.MOTION_BLOCKING;
    }

    public void transferredFrom(PathfinderAutopilot previous) {
        Plan p = previous.plan();
        if (!previous.active() || p.body() == null || craft.getControllingPassenger() == null) return;
        long time = craft.level().getGameTime();
        if (p.phase() == Phase.LAUNCH && craft.level().dimension().equals(CelestialBodies.SPACE)) {
            Vec3 local = p.body().toBodyDirection(SpaceFrame.toTrue(craft.position(), time).subtract(p.body().center(time)), time);
            CubeFace face = CubeFace.facing(local);
            Vec3 park = local.add(face.frame().up().scale(p.body().halfSize() + p.body().launchClearance() + 32 - local.dot(face.frame().up())));
            publish(Phase.ORBIT, p.body(), park, p.heading());
        } else if (p.phase() == Phase.APPROACH && craft.level().dimension().equals(p.body().surfaceDimension())) {
            startSearch(p.body(), p.heading());
        }
    }

    private Vec3 target(double time) {
        Plan p = plan();
        return p.phase() == Phase.APPROACH || p.phase() == Phase.ORBIT
                ? SpaceFrame.toLocal(p.body().center(time).add(p.body().toSpaceDirection(p.point(), time)), craft.position(), time)
                : p.point();
    }
    public void steer(Quaterniond attitude) {
        Plan p = plan();
        Quaterniond desired = PathfinderEntity.level(p.heading());
        if (p.phase() == Phase.APPROACH || p.phase() == Phase.ORBIT) {
            CubeFace face = CubeFace.facing(p.point());
            desired = CraftTravel.toSpace(p.body().faceFrame(face, craft.level().getGameTime())).mul(desired);
        }
        double dot = Math.abs(attitude.dot(desired));
        double angle = 2 * Math.acos(Math.clamp(dot, -1, 1));
        attitude.slerp(desired, angle < .00001 ? 1 : Math.min(1, Math.toRadians(3) / angle)).normalize();
    }
    public Vec3 velocity(Vec3 current) {
        Plan p = plan(); double time = craft.level().getGameTime();
        Vec3 goal = target(time), error = goal.subtract(craft.position());
        double cap = switch (p.phase()) {
            case PREPARE, SEARCH -> .4;
            case LAUNCH -> 4;
            case APPROACH, ORBIT -> 8;
            case TOUCHDOWN -> .38;
            case DESCEND -> 2.5;
            default -> 2;
        };
        if (p.phase() == Phase.PREPARE || p.phase() == Phase.SEARCH) cap = .15;
        Vec3 desired = error.scale(p.phase() == Phase.TOUCHDOWN ? .12 : .15);
        if (desired.length() > cap) desired = desired.normalize().scale(cap);
        if (p.phase() != Phase.APPROACH && p.phase() != Phase.ORBIT && craft.up().y < .98) desired = Vec3.ZERO;
        if (p.phase() == Phase.APPROACH || p.phase() == Phase.ORBIT)
            desired = desired.add(target(time + 1).subtract(goal)).subtract(craft.automaticCarry());
        Vec3 change = desired.subtract(current);
        double acceleration = p.phase() == Phase.TOUCHDOWN ? .08 : .2;
        return current.add(change.length() > acceleration ? change.normalize().scale(acceleration) : change);
    }
    private static List<BlockPos> offsets() {
        List<BlockPos> positions = new ArrayList<>();
        for (int x = -32; x <= 32; x += 4) for (int z = -32; z <= 32; z += 4) positions.add(new BlockPos(x, 0, z));
        positions.sort(Comparator.comparingInt(p -> p.getX() * p.getX() + p.getZ() * p.getZ()));
        return List.copyOf(positions);
    }
}
