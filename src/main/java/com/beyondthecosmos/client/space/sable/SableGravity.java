package com.beyondthecosmos.client.space.sable;

import com.beyondthecosmos.gravity.GravityFalls;
import com.beyondthecosmos.gravity.GravityField;
import com.beyondthecosmos.gravity.sable.GravityShips;
import dev.ryanhcode.sable.companion.math.Pose3dc;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;

public final class SableGravity {
    private static final double GRAVITY = 0.08, DRAG = 0.98, STEP = 0.6;
    private static final double CLIMB_HOLD = 0.15, CLIMB = 0.2;
    private static final double FASTEST = 8;
    private static final int FRESH = 10;

    private record Known(GravityField.Pulls pulls, int at) {}
    private static final Map<UUID, Known> KNOWN = new HashMap<>();
    private static int clock;

    static GravityField.Pulls pulls(Level level, ClientSubLevel craft) {
        Known known = KNOWN.get(craft.getUniqueId());
        if (known == null || clock - known.at >= FRESH || clock < known.at) {
            int[] bounds = GravityShips.bounds(craft);
            known = new Known(bounds == null ? GravityField.NONE : GravityField.among(level, bounds), clock);
            KNOWN.put(craft.getUniqueId(), known);
            if (KNOWN.size() > 32) KNOWN.values().removeIf(old -> clock - old.at > 400);
        }
        return known.pulls;
    }
    static void tick() { clock++; }
    public static void forget() { KNOWN.clear(); }

    @Nullable static Direction pullAt(Level level, ClientSubLevel craft, Vec3 point) {
        GravityField.Field field = pulls(level, craft).at(BlockPos.containing(point).asLong());
        return field == null ? null : field.up();
    }
    static Vec3 middle(LocalPlayer player, Vec3 spot, Direction face) {
        return spot.add(normal(face).scale(player.getDimensions(player.getPose()).height() / 2));
    }

    private static Vec3 motion = Vec3.ZERO;
    private static boolean grounded;
    private static double fallen;
    private static int noJumpDelay;
    private static boolean pulled;
    @Nullable private static UUID pulledOn;
    @Nullable private static Vec3 leftWith;
    private static int leftTick = Integer.MIN_VALUE / 2;
    public static int landings;
    public static double lastFall;

    public static boolean pulled() { return pulled; }
    public static boolean grounded() { return pulled && grounded; }
    public static Vec3 motion() { return motion; }
    @Nullable public static Vec3 leftWith(LocalPlayer player) { return leftTick == player.tickCount ? leftWith : null; }

    static void start(UUID craft, Vec3 past) {
        motion = past;
        grounded = false;
        fallen = 0;
        pulled = false;
        pulledOn = craft;
    }
    static void reset() {
        motion = Vec3.ZERO;
        grounded = false;
        fallen = 0;
        pulled = false;
        pulledOn = null;
    }
    static void left(LocalPlayer player, @Nullable Vec3 goes) {
        if (goes != null) {
            leftWith = goes;
            leftTick = player.tickCount;
        }
        pulled = false;
        motion = Vec3.ZERO;
        fallen = 0;
    }

    record Moved(Vec3 spot, Direction face, boolean grounded) {}

    static Moved step(LocalPlayer player, UUID craft, Pose3dc pose, Vec3 spot, Direction face, Direction up) {
        Level level = player.level();
        if (!pulled || !craft.equals(pulledOn)) {
            if (!craft.equals(pulledOn)) motion = Vec3.ZERO;
            fallen = 0;
            noJumpDelay = 0;
        }
        pulled = true;
        pulledOn = craft;
        if (motion.lengthSqr() > FASTEST * FASTEST) motion = motion.normalize().scale(FASTEST);
        Pose stance = player.isShiftKeyDown() ? Pose.CROUCHING : Pose.STANDING;
        double w = player.getDimensions(Pose.STANDING).width() / 2;
        if (face != up) {
            double h = player.getDimensions(player.getPose() == Pose.CROUCHING ? Pose.CROUCHING : Pose.STANDING).height();
            Vec3 middle = spot.add(normal(face).scale(h / 2));
            spot = middle.subtract(normal(up).scale(h / 2));
            face = up;
            grounded = false;
            for (int nudge = 0; nudge < 32 && blocked(level, body(spot, face, w, h)); nudge++) spot = spot.add(normal(face).scale(1.0 / 16));
        }
        Vec3 n = normal(face);
        if (stance == Pose.STANDING && blocked(level, body(spot, face, w, player.getDimensions(Pose.STANDING).height()))
                && !blocked(level, body(spot, face, w, player.getDimensions(Pose.CROUCHING).height()))) stance = Pose.CROUCHING;
        if (player.getPose() != stance) player.setPose(stance);
        double h = player.getDimensions(stance).height();
        AABB box = body(spot, face, w, h);

        var input = player.input;
        boolean jumping = input.jumping, sneaking = player.isShiftKeyDown(), sprinting = player.isSprinting();
        boolean climbing = climbable(level, spot, face);
        if (noJumpDelay > 0) noJumpDelay--;
        double v = motion.dot(n);
        Vec3 flat = motion.subtract(n.scale(v));
        Vec3 ahead = DeckHeading.ahead(player, pose, face);
        if (jumping) {
            if (grounded && noJumpDelay == 0) {
                v = Math.max(jumpPower(player, level, spot, face), v);
                if (sprinting) flat = flat.add(ahead.scale(0.2));
                noJumpDelay = 10;
                jumps++;
            }
        } else noJumpDelay = 0;
        double floorGrip = friction(level, player, spot, face);
        double speed = grounded ? player.getAttributeValue(Attributes.MOVEMENT_SPEED) * (0.21600002 / (floorGrip * floorGrip * floorGrip)) : sprinting ? 0.025999999 : 0.02;
        double forward = input.forwardImpulse * 0.98, left = input.leftImpulse * 0.98;
        double keys = forward * forward + left * left;
        if (keys > 1.0E-7) {
            double scale = speed / Math.max(1, Math.sqrt(keys));
            Vec3 side = n.cross(ahead);
            flat = flat.add(ahead.scale(forward * scale)).add(side.scale(left * scale));
        }
        if (climbing) {
            flat = clampAlong(flat, CLIMB_HOLD);
            v = Math.max(v, -CLIMB_HOLD);
            if (v < 0 && sneaking) v = 0;
            fallen = 0;
        }
        Vec3 want = flat.add(n.scale(v));
        List<VoxelShape> shapes = shapes(level, box.expandTowards(want).inflate(STEP + 1));
        if (sneaking && grounded && v <= 0) want = backOff(box, want, n, shapes);
        Vec3 moved = move(box, want, n, face.getAxis(), shapes, grounded);
        double wantUp = want.dot(n), movedUp = moved.dot(n);
        boolean hitBelow = wantUp < 0 && movedUp > wantUp + 1.0E-7, hitAbove = wantUp > 0 && movedUp < wantUp - 1.0E-7;
        Vec3 wantFlat = want.subtract(n.scale(wantUp)), movedFlat = moved.subtract(n.scale(movedUp));
        boolean againstWall = wantFlat.distanceToSqr(movedFlat) > 1.0E-10;
        spot = spot.add(moved);
        grounded = hitBelow;
        if (grounded) {
            if (fallen > 0) landed(player, fallen);
            fallen = 0;
        } else if (movedUp < 0 && !climbing) fallen -= movedUp;
        if (grounded) footsteps(player, level, spot, face, movedFlat.length());
        double after = hitBelow || hitAbove ? 0 : wantUp;
        Vec3 flatAfter = keepUnblocked(wantFlat, movedFlat, face.getAxis());
        if (climbing && (againstWall || jumping)) after = CLIMB;
        after = (after - GRAVITY) * DRAG;
        double grip = grounded ? floorGrip * 0.91 : 0.91;
        motion = flatAfter.scale(grip).add(n.scale(after));
        return new Moved(spot, face, grounded);
    }
    private static double walked, nextStep = 1;
    public static int jumps, footsteps;
    private static void footsteps(LocalPlayer player, Level level, Vec3 spot, Direction face, double flat) {
        if (flat < 1.0E-4 || player.isShiftKeyDown()) return;
        walked += flat * 0.6;
        if (walked <= nextStep) return;
        nextStep = walked + 1;
        BlockPos under = BlockPos.containing(spot.subtract(normal(face).scale(0.2)));
        BlockState floor = level.getBlockState(under);
        if (floor.isAir()) return;
        var sound = floor.getSoundType(level, under, player);
        player.playSound(sound.getStepSound(), sound.getVolume() * 0.15f, sound.getPitch());
        footsteps++;
    }

    static Vec3 place(LocalPlayer player, Pose3dc pose, Vec3 spot, Direction face) {
        double eye = player.getEyeHeight();
        return pose.transformPosition(spot.add(normal(face).scale(eye))).subtract(0, eye, 0);
    }

    private static void landed(LocalPlayer player, double fell) {
        lastFall = fell;
        landings++;
        if (fell > 1 && Minecraft.getInstance().getConnection() != null)
            PacketDistributor.sendToServer(new GravityFalls.Fell((float) fell));
    }

    private static double jumpPower(LocalPlayer player, Level level, Vec3 spot, Direction face) {
        BlockPos under = BlockPos.containing(spot.subtract(normal(face).scale(0.5)));
        BlockPos in = BlockPos.containing(spot.add(normal(face).scale(0.01)));
        double factor = level.getBlockState(in).getBlock().getJumpFactor();
        if (factor == 1) factor = level.getBlockState(under).getBlock().getJumpFactor();
        double power = player.getAttributeValue(Attributes.JUMP_STRENGTH) * factor;
        var boost = player.getEffect(MobEffects.JUMP);
        return boost == null ? power : power + 0.1 * (boost.getAmplifier() + 1);
    }
    private static double friction(Level level, LocalPlayer player, Vec3 spot, Direction face) {
        BlockPos under = BlockPos.containing(spot.subtract(normal(face).scale(0.5)));
        return level.getBlockState(under).getFriction(level, under, player);
    }
    private static boolean climbable(Level level, Vec3 spot, Direction face) {
        BlockState in = level.getBlockState(BlockPos.containing(spot.add(normal(face).scale(0.01))));
        return in.is(BlockTags.CLIMBABLE);
    }

    static AABB body(Vec3 spot, Direction face, double w, double h) {
        double x0 = spot.x - w, x1 = spot.x + w, y0 = spot.y - w, y1 = spot.y + w, z0 = spot.z - w, z1 = spot.z + w;
        switch (face) {
            case UP -> { y0 = spot.y; y1 = spot.y + h; }
            case DOWN -> { y0 = spot.y - h; y1 = spot.y; }
            case EAST -> { x0 = spot.x; x1 = spot.x + h; }
            case WEST -> { x0 = spot.x - h; x1 = spot.x; }
            case SOUTH -> { z0 = spot.z; z1 = spot.z + h; }
            case NORTH -> { z0 = spot.z - h; z1 = spot.z; }
        }
        return new AABB(x0, y0, z0, x1, y1, z1);
    }
    private static List<VoxelShape> shapes(Level level, AABB around) {
        List<VoxelShape> shapes = new ArrayList<>();
        var at = new BlockPos.MutableBlockPos();
        int x0 = (int) Math.floor(around.minX), x1 = (int) Math.floor(around.maxX), y0 = (int) Math.floor(around.minY), y1 = (int) Math.floor(around.maxY);
        int z0 = (int) Math.floor(around.minZ), z1 = (int) Math.floor(around.maxZ);
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) {
            at.set(x, y, z);
            BlockState state = level.getBlockState(at);
            if (state.isAir()) continue;
            VoxelShape shape = state.getCollisionShape(level, at);
            if (!shape.isEmpty()) shapes.add(shape.move(x, y, z));
        }
        return shapes;
    }
    private static boolean blocked(Level level, AABB box) { return !free(box.deflate(1.0E-4), shapes(level, box.inflate(0.1))); }
    private static boolean free(AABB box, List<VoxelShape> shapes) {
        VoxelShape it = Shapes.create(box);
        for (VoxelShape shape : shapes) if (Shapes.joinIsNotEmpty(shape, it, BooleanOp.AND)) return false;
        return true;
    }
    private static Vec3 sweep(AABB box, Vec3 want, List<VoxelShape> shapes, Direction.Axis first) {
        double[] m = {want.x, want.y, want.z};
        Direction.Axis[] rest = others(first);
        if (Math.abs(m[rest[0].ordinal()]) < Math.abs(m[rest[1].ordinal()])) rest = new Direction.Axis[] {rest[1], rest[0]};
        for (Direction.Axis axis : new Direction.Axis[] {first, rest[0], rest[1]}) {
            double go = m[axis.ordinal()];
            if (go == 0) continue;
            go = Shapes.collide(axis, box, shapes, go);
            m[axis.ordinal()] = go;
            box = box.move(axis == Direction.Axis.X ? go : 0, axis == Direction.Axis.Y ? go : 0, axis == Direction.Axis.Z ? go : 0);
        }
        return new Vec3(m[0], m[1], m[2]);
    }
    private static Vec3 move(AABB box, Vec3 want, Vec3 n, Direction.Axis axis, List<VoxelShape> shapes, boolean onGround) {
        Vec3 moved = sweep(box, want, shapes, axis);
        double wantUp = want.dot(n), movedUp = moved.dot(n);
        Vec3 wantFlat = want.subtract(n.scale(wantUp)), movedFlat = moved.subtract(n.scale(movedUp));
        boolean stopped = wantFlat.distanceToSqr(movedFlat) > 1.0E-10;
        boolean landing = wantUp < 0 && movedUp > wantUp + 1.0E-7;
        if (!stopped || !(onGround || landing)) return moved;
        Vec3 stepped = sweep(box, wantFlat.add(n.scale(STEP)), shapes, axis);
        Vec3 rise = sweep(box.expandTowards(wantFlat), n.scale(STEP), shapes, axis);
        if (rise.dot(n) < STEP) {
            Vec3 along = sweep(box.move(rise), wantFlat, shapes, axis).add(rise);
            if (flatSqr(along, n) > flatSqr(stepped, n)) stepped = along;
        }
        if (flatSqr(stepped, n) <= flatSqr(moved, n)) return moved;
        return stepped.add(sweep(box.move(stepped), n.scale(-stepped.dot(n) + wantUp), shapes, axis));
    }
    private static double flatSqr(Vec3 v, Vec3 n) { return v.subtract(n.scale(v.dot(n))).lengthSqr(); }
    private static Vec3 backOff(AABB box, Vec3 want, Vec3 n, List<VoxelShape> shapes) {
        double up = want.dot(n);
        Vec3 flat = want.subtract(n.scale(up));
        Direction.Axis[] axes = others(axisOf(n));
        double a = component(flat, axes[0]), b = component(flat, axes[1]);
        double da = Math.signum(a) * 0.05, db = Math.signum(b) * 0.05;
        while (a != 0 && canFall(box, n, axes, a, 0, shapes)) { if (Math.abs(a) <= 0.05) { a = 0; break; } a -= da; }
        while (b != 0 && canFall(box, n, axes, 0, b, shapes)) { if (Math.abs(b) <= 0.05) { b = 0; break; } b -= db; }
        while (a != 0 && b != 0 && canFall(box, n, axes, a, b, shapes)) {
            if (Math.abs(a) <= 0.05) a = 0; else a -= da;
            if (Math.abs(b) <= 0.05) b = 0; else b -= db;
        }
        return along(axes[0], a).add(along(axes[1], b)).add(n.scale(up));
    }
    private static boolean canFall(AABB box, Vec3 n, Direction.Axis[] axes, double a, double b, List<VoxelShape> shapes) {
        return free(box.move(along(axes[0], a).add(along(axes[1], b))).move(n.scale(-STEP)).deflate(1.0E-7), shapes);
    }
    private static Vec3 keepUnblocked(Vec3 want, Vec3 moved, Direction.Axis up) {
        Direction.Axis[] axes = others(up);
        Vec3 kept = Vec3.ZERO;
        for (Direction.Axis axis : axes) {
            double w = component(want, axis), m = component(moved, axis);
            if (Math.abs(w - m) < 1.0E-7) kept = kept.add(along(axis, w));
        }
        return kept;
    }
    private static Vec3 clampAlong(Vec3 flat, double most) {
        return new Vec3(Math.clamp(flat.x, -most, most), Math.clamp(flat.y, -most, most), Math.clamp(flat.z, -most, most));
    }

    private static Direction.Axis[] others(Direction.Axis axis) {
        return switch (axis) {
            case X -> new Direction.Axis[] {Direction.Axis.Z, Direction.Axis.Y};
            case Y -> new Direction.Axis[] {Direction.Axis.X, Direction.Axis.Z};
            case Z -> new Direction.Axis[] {Direction.Axis.X, Direction.Axis.Y};
        };
    }
    private static Direction.Axis axisOf(Vec3 n) { return Math.abs(n.x) > 0.5 ? Direction.Axis.X : Math.abs(n.y) > 0.5 ? Direction.Axis.Y : Direction.Axis.Z; }
    private static double component(Vec3 v, Direction.Axis axis) { return axis == Direction.Axis.X ? v.x : axis == Direction.Axis.Y ? v.y : v.z; }
    private static Vec3 along(Direction.Axis axis, double amount) {
        return new Vec3(axis == Direction.Axis.X ? amount : 0, axis == Direction.Axis.Y ? amount : 0, axis == Direction.Axis.Z ? amount : 0);
    }
    static Vec3 normal(Direction face) { return Vec3.atLowerCornerOf(face.getNormal()); }
    private SableGravity() {}
}
