package com.beyondthecosmos.rocketry;

import com.beyondthecosmos.rocketry.LandingStrutBlock.Size;
import com.beyondthecosmos.rocketry.sable.SableRocketry;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3d;

/** A landing leg's state beyond its block. */
public class LandingStrutBlockEntity extends BlockEntity {
    public static final float STIFFNESS = 1, DAMPING = 0.4f, RIDE = 1;
    public static final float MIN_STIFFNESS = 0.25f, MAX_STIFFNESS = 3, MIN_RIDE = 0.25f;
    public static final double LEAST = 0.05;
    public static final double DOWN_ANGLE = 25, UP_ANGLE = 176, FLAT = 90;
    public static final double SWING_SECONDS = 1.5;

    private float stiffness = STIFFNESS, damping = DAMPING, ride = RIDE;
    private boolean deployed = true;
    double extension = -1;
    double angle = -1;
    boolean stalled;
    private long movedAt;
    private double movedFrom, swungFrom = -1;
    public boolean broken;
    boolean dirty;

    @Nullable public Vector3d anchor;
    @Nullable public UUID anchorCraft;
    @Nullable public Vector3d anchorOnCraft;
    public double force, load;
    public boolean grounded, bottomed;

    public float shownLength = -1, shownLoad;
    public long drawnAt;

    public LandingStrutBlockEntity(BlockPos pos, BlockState state) { super(RocketryContent.LANDING_STRUT_ENTITY.get(), pos, state); }

    public Size size() { return getBlockState().getBlock() instanceof LandingStrutBlock strut ? strut.size() : Size.MEDIUM; }
    public Direction facing() { return getBlockState().hasProperty(LandingStrutBlock.FACING) ? getBlockState().getValue(LandingStrutBlock.FACING) : Direction.DOWN; }
    public boolean side() { return getBlockState().getBlock() instanceof LandingStrutBlock strut && strut.folds(); }
    public Direction outward() {
        Direction f = facing();
        return f.getAxis().isHorizontal() ? f : Direction.NORTH;
    }
    public float stiffness() { return stiffness; }
    public float damping() { return damping; }
    public float ride() { return ride; }
    public boolean deployed() { return deployed; }
    public boolean stalled() { return stalled; }
    public double extension() { return extension; }
    public double target() { return deployed || side() ? ride * size().reach : 0; }
    public double angle() { return !side() ? 0 : angle < 0 ? targetAngle() : angle; }
    public double targetAngle() { return !side() ? 0 : deployed ? DOWN_ANGLE : UP_ANGLE; }
    public static double swingSpeed() { return (UP_ANGLE - DOWN_ANGLE) / SWING_SECONDS; }
    public double spring() { return size().spring() * stiffness; }
    public double dampingRatio() { return 0.05 + 1.15 * damping; }
    public double travel() { return Math.min(size().travel, Math.max(0, extension - 0.03)); }
    public Vec3 footFace() {
        Direction f = facing();
        return Vec3.atCenterOf(worldPosition).add(f.getStepX() * 0.5, f.getStepY() * 0.5, f.getStepZ() * 0.5);
    }
    public Vec3 root() {
        if (!side()) return footFace();
        Direction out = outward();
        Size size = size();
        double o = SideLandingStrutBlock.hingeOut(size) / 16.0 - 0.5;
        return Vec3.atCenterOf(worldPosition).add(out.getStepX() * o, SideLandingStrutBlock.hingeUp(size) / 16.0 - 0.5, out.getStepZ() * o);
    }
    public Vec3 axis(double degrees) {
        if (!side()) {
            Direction f = facing();
            return new Vec3(f.getStepX(), f.getStepY(), f.getStepZ());
        }
        Direction out = outward();
        double a = Math.toRadians(degrees);
        return new Vec3(out.getStepX() * Math.sin(a), -Math.cos(a), out.getStepZ() * Math.sin(a));
    }
    public Vec3 axis() { return axis(angle()); }
    public Vec3[] across() {
        if (side()) {
            Direction out = outward();
            return new Vec3[] {new Vec3(out.getStepZ(), 0, -out.getStepX()), new Vec3(out.getStepX(), 0, out.getStepZ())};
        }
        Direction.Axis a = facing().getAxis();
        return new Vec3[] {a == Direction.Axis.X ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0), a == Direction.Axis.Z ? new Vec3(0, 1, 0) : new Vec3(0, 0, 1)};
    }
    public double leavesOwnBlock(Vec3 from, Vec3 way) {
        double x = from.x - worldPosition.getX(), y = from.y - worldPosition.getY(), z = from.z - worldPosition.getZ();
        if (x < 0 || x > 1 || y < 0 || y > 1 || z < 0 || z > 1) return 0;
        double t = Math.min(exit(x, way.x), Math.min(exit(y, way.y), exit(z, way.z)));
        return t == Double.MAX_VALUE ? 0 : t;
    }
    private static double exit(double p, double d) { return d > 1.0E-9 ? (1 - p) / d : d < -1.0E-9 ? -p / d : Double.MAX_VALUE; }

    public double shownExtension(double time) {
        if (movedFrom < 0) return target();
        if (stalled) return movedFrom;
        double step = size().speed() * Math.max(0, time - movedAt) / 20;
        double to = target();
        return movedFrom < to ? Math.min(to, movedFrom + step) : Math.max(to, movedFrom - step);
    }
    public double shownAngle(double time) {
        if (!side()) return 0;
        double to = targetAngle();
        if (swungFrom < 0) return to;
        if (stalled) return swungFrom;
        double step = swingSpeed() * Math.max(0, time - movedAt) / 20;
        return swungFrom < to ? Math.min(to, swungFrom + step) : Math.max(to, swungFrom - step);
    }
    public boolean movingAt(double time) {
        if (stalled) return false;
        return Math.abs(shownExtension(time) - target()) > 0.01 || side() && Math.abs(shownAngle(time) - targetAngle()) > 0.5;
    }
    public double shownDown(double time) {
        if (side()) return Mth.clamp((UP_ANGLE - shownAngle(time)) / (UP_ANGLE - DOWN_ANGLE), 0, 1);
        return Mth.clamp(shownExtension(time) / Math.max(0.01, size().reach), 0, 1);
    }

    public void settings(float stiffness, float damping, float ride) {
        this.stiffness = Mth.clamp(stiffness, MIN_STIFFNESS, MAX_STIFFNESS);
        this.damping = Mth.clamp(damping, 0, 1);
        float before = this.ride;
        this.ride = Mth.clamp(ride, MIN_RIDE, 1);
        if (before != this.ride) {
            stalled = false;
            moving();
        }
        changed();
    }
    public void setDeployed(boolean deployed) {
        if (this.deployed == deployed) return;
        this.deployed = deployed;
        stalled = false;
        moving();
        changed();
        if (level != null && !level.isClientSide) {
            float pitch = size() == Size.SMALL ? 1.5f : size() == Size.MEDIUM ? 1.2f : 0.9f;
            if (side()) level.playSound(null, worldPosition, deployed ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.5f, pitch * 0.8f);
            level.playSound(null, worldPosition, deployed ? SoundEvents.PISTON_EXTEND : SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 0.35f, pitch);
        }
    }
    void moving() {
        movedFrom = extension;
        swungFrom = angle;
        movedAt = level == null ? 0 : level.getGameTime();
        dirty = true;
    }
    public void firstAngle() {
        if (side() && angle < 0) angle = targetAngle();
    }
    public void firstSet(double ground) {
        firstAngle();
        extension = Mth.clamp(ground, 0, target());
        stalled = false;
        moving();
    }
    public void stall(boolean stalled) {
        if (this.stalled == stalled) return;
        this.stalled = stalled;
        moving();
    }
    public void extendTo(double extension) { this.extension = extension; }
    public void swingTo(double angle) { this.angle = angle; }

    public static void serverTick(Level level, BlockPos pos, BlockState state, LandingStrutBlockEntity leg) {
        boolean sable = LandingStruts.sable();
        if (sable && SableRocketry.leftBehind(leg)) return;
        if (!sable || !SableRocketry.onCraft(leg)) leg.moveAlone(level);
        if (leg.dirty) {
            leg.dirty = false;
            leg.changed();
        }
    }
    private void moveAlone(Level level) {
        double to = target(), reach = size().reach;
        if (extension < 0) {
            firstAngle();
            firstSet(angle() >= FLAT ? to : ground(level, reach + 0.5));
            return;
        }
        firstAngle();
        if (side() && angle != targetAngle()) {
            double toAngle = targetAngle(), swing = swingSpeed() / 20;
            if (angle < toAngle) {
                angle = Math.min(toAngle, angle + swing);
                if (stalled) stall(false);
            } else {
                double next = Math.max(toAngle, angle - swing);
                if (next < FLAT && ground(level, extension + 0.01, next) < extension) {
                    if (!stalled) stall(true);
                } else {
                    if (stalled) stall(false);
                    angle = next;
                }
            }
            return;
        }
        if (extension == to) return;
        double step = size().speed() / 20;
        if (extension > to) {
            extension = Math.max(to, extension - step);
            return;
        }
        double ground = angle() >= FLAT ? reach + 0.5 : ground(level, reach + 0.5);
        double next = Math.min(to, extension + step);
        if (next >= ground) {
            extension = Math.max(extension, ground);
            if (extension < to && !stalled) stall(true);
            return;
        }
        if (stalled) stall(false);
        extension = next;
    }

    double ground(Level level, double most) { return ground(level, most, angle()); }
    double ground(Level level, double most, double degrees) {
        Vec3 axis = axis(degrees), root = root();
        Vec3[] across = across();
        double r = size().pad * 0.7, nearest = most;
        double[][] offsets = {{0, 0}, {r, r}, {r, -r}, {-r, r}, {-r, -r}};
        for (double[] o : offsets) {
            Vec3 at = root.add(across[0].scale(o[0])).add(across[1].scale(o[1]));
            double skip = leavesOwnBlock(at, axis) + 0.001;
            if (skip >= nearest) continue;
            Vec3 from = at.add(axis.scale(skip));
            var hit = level.clip(new ClipContext(from, at.add(axis.scale(nearest)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, CollisionContext.empty()));
            if (hit.getType() != HitResult.Type.MISS) nearest = Math.min(nearest, hit.getLocation().subtract(at).dot(axis));
        }
        return nearest;
    }

    void changed() {
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) LandingStruts.add(this);
    }
    @Override public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (level != null && !level.isClientSide) LandingStruts.remove(this);
    }
    @Override public void setRemoved() {
        super.setRemoved();
        if (level != null && !level.isClientSide) LandingStruts.remove(this);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putFloat("stiffness", stiffness);
        tag.putFloat("damping", damping);
        tag.putFloat("ride", ride);
        tag.putBoolean("deployed", deployed);
        tag.putDouble("extension", extension);
        tag.putBoolean("stalled", stalled);
        tag.putLong("movedAt", movedAt);
        tag.putDouble("movedFrom", movedFrom);
        if (side()) {
            tag.putDouble("angle", angle);
            tag.putDouble("swungFrom", swungFrom);
        }
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        stiffness = tag.contains("stiffness") ? Mth.clamp(tag.getFloat("stiffness"), MIN_STIFFNESS, MAX_STIFFNESS) : STIFFNESS;
        damping = tag.contains("damping") ? Mth.clamp(tag.getFloat("damping"), 0, 1) : DAMPING;
        ride = tag.contains("ride") ? Mth.clamp(tag.getFloat("ride"), MIN_RIDE, 1) : RIDE;
        deployed = !tag.contains("deployed") || tag.getBoolean("deployed");
        extension = tag.contains("extension") ? tag.getDouble("extension") : -1;
        stalled = tag.getBoolean("stalled");
        movedAt = tag.getLong("movedAt");
        movedFrom = tag.contains("movedFrom") ? tag.getDouble("movedFrom") : -1;
        angle = tag.contains("angle") ? tag.getDouble("angle") : -1;
        swungFrom = tag.contains("swungFrom") ? tag.getDouble("swungFrom") : -1;
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
