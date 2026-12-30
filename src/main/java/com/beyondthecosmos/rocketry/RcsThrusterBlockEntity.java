package com.beyondthecosmos.rocketry;

import com.beyondthecosmos.fuel.Fuel;
import com.beyondthecosmos.fuel.RcsFeed;
import com.beyondthecosmos.rocketry.sable.SableRocketry;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.Gravity;
import com.beyondthecosmos.space.SpaceFrame;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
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
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3dc;
import org.joml.Matrix4dc;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/** An RCS block's state: the control panel it is paired with. */
public class RcsThrusterBlockEntity extends BlockEntity implements RocketPart {
    public static final double NOZZLE_THRUST = 12;
    public static final double TITANIUM_NOZZLE_THRUST = 2 * NOZZLE_THRUST;
    public double nozzleThrust() {
        return (getBlockState().getBlock() instanceof RcsThrusterBlock rcs ? rcs.nozzleThrust() : NOZZLE_THRUST)
                * CosmosConfig.get(CosmosConfig.RCS_POWER);
    }
    public static final double TURN_RAMP = 0.6;
    public static final double MOST_SPIN = Math.PI;
    public static final double MOST_TURN = 0.6;
    public static double mostTurn() { return MOST_TURN * CosmosConfig.get(CosmosConfig.SAS_TURN_SPEED); }
    private static final double AIM_RATE = 1.0;
    private static final double BRAKING = 0.5;
    private static final double FULL_AT = 0.25;
    private static final double STEADY = 0.01;
    private static final double SETTLED = 0.05;
    private static final double THERE = 0.006;
    private static final long BLOCKED_TICKS = 40;
    private static final double SLOWEST_WAY = 0.5;
    private static final double SLOW_WAY = 8, UPRIGHT = Math.cos(Math.toRadians(45));
    private static final double TURN_LINED_UP = 0.3, SLIDE_LINED_UP = 0.5;
    private static final double MOUTH_BACK = 0.1875, MOUTH_OUT = 0.375;

    @Nullable private UUID network;
    private boolean on;
    private final int[] turning = new int[3];
    private final Vector3d slide = new Vector3d();
    private final Vector3d[] pilotFrame = {new Vector3d(1, 0, 0), new Vector3d(0, 1, 0), new Vector3d(0, 0, 1)};
    @Nullable private ControlPanelBlockEntity panel;
    private List<RcsThrusterBlockEntity> mates = List.of();
    private final float[] firing = new float[4], sent = new float[4];
    private final float[] shown = new float[4], shownBefore = new float[4];
    private final RcsFeed feed = new RcsFeed();
    private boolean starved;

    public RcsThrusterBlockEntity(BlockPos pos, BlockState state) { super(RocketryContent.RCS_ENTITY.get(), pos, state); }

    public static RcsThrusterBlockEntity create(BlockPos pos, BlockState state) {
        return ModList.get().isLoaded("sable") ? SableRocketry.rcs(pos, state) : new RcsThrusterBlockEntity(pos, state);
    }

    @Nullable @Override public UUID network() { return network; }
    @Override public void pair(@Nullable UUID panel) {
        if (level != null && !level.isClientSide) RocketNetworks.remove(this);
        network = panel;
        if (level != null && !level.isClientSide) RocketNetworks.add(this);
        changed();
    }

    public Direction facing() { return getBlockState().getValue(RcsThrusterBlock.FACING); }
    public Direction nozzle(int index) {
        Direction facing = facing();
        int k = 0;
        for (Direction direction : Direction.values()) {
            if (direction.getAxis() == facing.getAxis()) continue;
            if (k++ == index) return direction;
        }
        throw new IllegalArgumentException("No nozzle " + index);
    }
    public Vector3d mouth(int index) {
        Direction facing = facing(), out = nozzle(index);
        return new Vector3d(worldPosition.getX() + 0.5 - MOUTH_BACK * facing.getStepX() + MOUTH_OUT * out.getStepX(),
                worldPosition.getY() + 0.5 - MOUTH_BACK * facing.getStepY() + MOUTH_OUT * out.getStepY(),
                worldPosition.getZ() + 0.5 - MOUTH_BACK * facing.getStepZ() + MOUTH_OUT * out.getStepZ());
    }
    public float firing(int index) { return firing[index]; }
    public float shownFiring(int index, float partialTick) { return Mth.lerp(partialTick, shownBefore[index], shown[index]); }
    public boolean on() { return on; }
    public RcsFeed feed() { return feed; }
    public boolean starved() { return starved; }
    @Nullable public ControlPanelBlockEntity flownBy() { return panel; }

    public record Craft(Vector3dc centre, @Nullable Matrix3dc inverseInertia, Vector3dc spin, @Nullable Quaterniondc orientation,
                        @Nullable Vector3dc position, @Nullable Vector3dc velocity,
                        @Nullable Function<RcsThrusterBlockEntity, Matrix4dc> frames) {
        public Craft(Vector3dc centre, @Nullable Matrix3dc inverseInertia, Vector3dc spin, @Nullable Quaterniondc orientation,
                     @Nullable Vector3dc position, @Nullable Vector3dc velocity) {
            this(centre, inverseInertia, spin, orientation, position, velocity, null);
        }
        Vector3d mouth(RcsThrusterBlockEntity block, int index) {
            Vector3d mouth = block.mouth(index);
            return frames == null ? mouth : frames.apply(block).transformPosition(mouth);
        }
        Vector3d push(RcsThrusterBlockEntity block, int index) {
            Direction out = block.nozzle(index);
            Vector3d push = new Vector3d(-out.getStepX(), -out.getStepY(), -out.getStepZ());
            return frames == null ? push : frames.apply(block).transformDirection(push).normalize();
        }
    }

    private List<Gimbal.Engine> engines = List.of();
    protected void engines(List<Gimbal.Engine> firing) { engines = firing; }

    public void allocate(Craft craft) {
        if (!on) {
            Arrays.fill(firing, 0);
            return;
        }
        Vector3dc spin = craft.spin();
        boolean keys = turning[0] != 0 || turning[1] != 0 || turning[2] != 0;
        Vector3d aim = holdTurn(craft, keys);
        Vector3d want = new Vector3d();
        boolean asked = false;
        for (int k = 0; k < 3; k++) {
            Vector3d axis = pilotFrame[k];
            double along = spin.dot(axis), w = 0;
            if (turning[k] != 0) {
                double sign = turning[k], strength = strength(craft, new Vector3d(axis).mul(sign));
                double push = strength > 1.0E-9 ? TURN_RAMP / strength : 1;
                w = sign * Mth.clamp(Math.min(push, (MOST_SPIN - sign * along) / FULL_AT), -1, 1);
                asked = true;
            } else if (aim != null) {
                w = Mth.clamp((aim.dot(axis) - along) / FULL_AT, -1, 1);
                if (aim.lengthSquared() > 0) asked = true;
            }
            want.fma(w, axis);
        }
        if (!asked && spin.length() < STEADY) want.zero();
        if (want.length() > 1) want.normalize();
        var flown = this.panel;
        if (flown != null && level != null && craft.frames() == null) flown.steer(want, level.getGameTime());
        if (starved) {
            Arrays.fill(firing, 0);
            return;
        }
        double wanted = want.length(), sliding = Math.min(1, slide.length());
        for (int k = 0; k < 4; k++) {
            Vector3d push = craft.push(this, k);
            double power = 0;
            if (wanted > 1e-3) {
                Vector3d turn = turnOf(this, k, craft);
                double length = turn.length();
                if (length > 1e-9) {
                    double lined = turn.dot(want) / (length * wanted);
                    if (lined > TURN_LINED_UP) power += lined * wanted;
                }
            }
            if (sliding > 1e-3) {
                double lined = push.dot(slide) / slide.length();
                if (lined > SLIDE_LINED_UP) power += lined * sliding;
            }
            firing[k] = (float) Math.min(1, power);
        }
    }

    private static Vector3d turnOf(RcsThrusterBlockEntity block, int index, Craft craft) {
        Vector3d push = craft.push(block, index).mul(block.nozzleThrust());
        Vector3d twist = craft.mouth(block, index).sub(craft.centre()).cross(push);
        return craft.inverseInertia() != null ? craft.inverseInertia().transform(twist, new Vector3d()) : twist;
    }
    private double strength(Craft craft, Vector3dc axis) {
        double sum = 0;
        if (!starved)
            for (var block : mates.isEmpty() ? List.of(this) : mates)
                for (int k = 0; k < 4; k++) {
                    Vector3d turn = turnOf(block, k, craft);
                    double length = turn.length();
                    if (length < 1e-9) continue;
                    double lined = turn.dot(axis) / length;
                    if (lined > TURN_LINED_UP) sum += lined * lined * length;
                }
        if (craft.inverseInertia() != null) sum += Gimbal.strength(engines, craft.centre(), craft.inverseInertia(), axis);
        return sum;
    }

    @Nullable private Vector3d holdTurn(Craft craft, boolean keys) {
        var panel = this.panel;
        if (panel == null || !panel.sas()) return null;
        Vector3d none = new Vector3d();
        Quaterniondc q = craft.orientation();
        if (keys || q == null) {
            panel.heldAttitude = null;
            return none;
        }
        Vector3d aim = aim(panel, craft);
        Vector3d axis;
        double angle;
        if (aim == null) {
            if (panel.heldAttitude == null) {
                if (craft.spin().length() < SETTLED) panel.heldAttitude = new Quaterniond(q);
                return none;
            }
            Quaterniond error = new Quaterniond(panel.heldAttitude).mul(new Quaterniond(q).invert());
            if (error.w < 0) error.set(-error.x, -error.y, -error.z, -error.w);
            double half = Math.sqrt(error.x * error.x + error.y * error.y + error.z * error.z);
            if (half < 1e-12) return none;
            angle = 2 * Math.atan2(half, error.w);
            axis = new Vector3d(error.x / half, error.y / half, error.z / half);
            if (level != null && angle > 2 * THERE && craft.spin().length() < STEADY * 2) {
                long now = level.getGameTime();
                if (panel.heldBlockedSince < 0) panel.heldBlockedSince = now;
                else if (now - panel.heldBlockedSince > BLOCKED_TICKS) {
                    panel.heldAttitude = new Quaterniond(q);
                    panel.heldBlockedSince = -1;
                    return none;
                }
            } else panel.heldBlockedSince = -1;
        } else {
            panel.heldAttitude = null;
            Vector3d nose = q.transform(new Vector3d(panel.nose()));
            axis = new Vector3d(nose).cross(aim);
            double sin = axis.length(), cos = nose.dot(aim);
            angle = Math.atan2(sin, cos);
            if (sin < 1e-9) {
                if (cos > 0) return none;
                axis = q.transform(new Vector3d(pilotFrame[0]));
            } else axis.div(sin);
        }
        if (angle < THERE) return none;
        Vector3d own = q.transformInverse(new Vector3d(axis));
        double speed = Math.min(mostTurn(), AIM_RATE * angle);
        double strength = strength(craft, own);
        if (strength > 1.0E-9) speed = Math.min(speed, Math.sqrt(2 * BRAKING * strength * angle));
        return own.mul(speed);
    }

    @Nullable private Vector3d aim(ControlPanelBlockEntity panel, Craft craft) {
        if (craft.position() == null || craft.velocity() == null || level == null) {
            return panel.hold() == ControlPanelBlockEntity.HOLD_MANEUVER ? panel.maneuver() : null;
        }
        int hold = panel.hold();
        if (panel.landing() && hold != ControlPanelBlockEntity.HOLD_RADIAL_OUT && hold != ControlPanelBlockEntity.HOLD_MANEUVER) return null;
        return aim(level, hold, panel.maneuver(), craft.position(), craft.velocity());
    }
    @Nullable public static Vector3d aim(Level level, int hold, @Nullable Vector3dc maneuver, Vector3dc position, Vector3dc velocity) {
        if (hold == ControlPanelBlockEntity.HOLD_STEADY) return null;
        if (hold == ControlPanelBlockEntity.HOLD_MANEUVER) return maneuver == null ? null : new Vector3d(maneuver);
        Vector3d way = new Vector3d(velocity), out = new Vector3d(0, 1, 0);
        boolean space = level.dimension().equals(CelestialBodies.SPACE);
        if (!space && hold == ControlPanelBlockEntity.HOLD_RADIAL_OUT) return out;
        if (!space && hold == ControlPanelBlockEntity.HOLD_RADIAL_IN) return out.negate();
        if (space) {
            double time = level.getGameTime();
            var local = new Vec3(position.x(), position.y(), position.z());
            var slot = SpaceFrame.at(local);
            var at = slot.toTrue(local, time);
            var truly = slot.trueVelocity(new Vec3(velocity.x(), velocity.y(), velocity.z()), time);
            way.set(truly.x, truly.y, truly.z);
            var ruler = Gravity.ruler(at, time);
            way.sub(ruler.velocity().x * 20, ruler.velocity().y * 20, ruler.velocity().z * 20);
            out.set(at.x - ruler.center().x, at.y - ruler.center().y, at.z - ruler.center().z);
        }
        double speed = way.length();
        if (speed < SLOWEST_WAY) return null;
        Vector3d prograde = way.div(speed);
        if (hold == ControlPanelBlockEntity.HOLD_PROGRADE || hold == ControlPanelBlockEntity.HOLD_RETROGRADE) {
            Vector3d aim = hold == ControlPanelBlockEntity.HOLD_PROGRADE ? prograde : prograde.negate();
            return !space && speed < SLOW_WAY && aim.y < UPRIGHT ? null : aim;
        }
        Vector3d normal = new Vector3d(out).cross(prograde);
        if (normal.length() < 1.0E-6 * out.length()) return null;
        normal.normalize();
        if (hold == ControlPanelBlockEntity.HOLD_NORMAL) return normal;
        if (hold == ControlPanelBlockEntity.HOLD_ANTI_NORMAL) return normal.negate();
        Vector3d radial = new Vector3d(prograde).cross(normal);
        return hold == ControlPanelBlockEntity.HOLD_RADIAL_IN ? radial.negate() : radial;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, RcsThrusterBlockEntity rcs) {
        var panel = RocketNetworks.panel(level, rcs.network);
        if (panel != null && !Coupling.together(rcs, panel)) panel = null;
        if (panel != null) panel = Coupling.flying(panel);
        rcs.panel = panel;
        rcs.on = panel != null && panel.rcs();
        Arrays.fill(rcs.turning, 0);
        rcs.slide.zero();
        if (rcs.on) {
            Direction facing = panel.getBlockState().getValue(ControlPanelBlock.FACING).getOpposite();
            Vector3d forward = new Vector3d(facing.getStepX(), 0, facing.getStepZ()), up = new Vector3d(0, 1, 0);
            Vector3d right = new Vector3d(forward).cross(up);
            rcs.pilotFrame[0].set(right);
            rcs.pilotFrame[1].set(up);
            rcs.pilotFrame[2].set(forward);
            int axes = panel.rcsAxes();
            for (int k = 0; k < 3; k++) rcs.turning[k] = ControlPanelBlockEntity.axis(axes, k);
            rcs.slide.fma(ControlPanelBlockEntity.axis(axes, 3), right).fma(ControlPanelBlockEntity.axis(axes, 4), up)
                    .fma(ControlPanelBlockEntity.axis(axes, 5), forward);
            List<RcsThrusterBlockEntity> mates = new ArrayList<>();
            for (var flown : Coupling.flownBy(panel)) mates.addAll(RocketNetworks.rcsWith(flown));
            rcs.mates = List.copyOf(mates);
        } else Arrays.fill(rcs.firing, 0);
        float fired = rcs.firing[0] + rcs.firing[1] + rcs.firing[2] + rcs.firing[3];
        boolean endless = rcs.on && Fuel.creativeEndless() && Fuel.endless(panel);
        rcs.starved = rcs.feed.burn(level, rcs, rcs.on, fired, endless);
        if (rcs.starved) Arrays.fill(rcs.firing, 0);
        float most = 0;
        boolean resend = false;
        for (int k = 0; k < 4; k++) {
            most = Math.max(most, rcs.firing[k]);
            if (Math.abs(rcs.firing[k] - rcs.sent[k]) > 0.1f || (rcs.firing[k] == 0) != (rcs.sent[k] == 0)) resend = true;
        }
        if (resend) rcs.changed();
        if (most > 0.15f && level.getGameTime() % 5 == Math.floorMod(pos.asLong(), 5))
            level.playSound(null, pos, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.05f + 0.1f * most, 1.7f + 0.2f * level.random.nextFloat());
    }

    public static void clientTick(Level level, BlockPos pos, BlockState state, RcsThrusterBlockEntity rcs) {
        for (int k = 0; k < 4; k++) {
            rcs.shownBefore[k] = rcs.shown[k];
            rcs.shown[k] += (rcs.firing[k] - rcs.shown[k]) * (rcs.firing[k] > rcs.shown[k] ? 0.7f : 0.45f);
            if (rcs.shown[k] < 0.01f) rcs.shown[k] = 0;
        }
    }

    private void changed() {
        System.arraycopy(firing, 0, sent, 0, 4);
        setChanged();
        if (level != null && !level.isClientSide) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    @Override public void onLoad() {
        super.onLoad();
        if (level != null && !level.isClientSide) RocketNetworks.add(this);
    }
    @Override public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if (level != null && !level.isClientSide) RocketNetworks.remove(this);
    }
    @Override public void setRemoved() {
        super.setRemoved();
        if (level != null && !level.isClientSide) RocketNetworks.remove(this);
    }

    @Override protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (network != null) tag.putUUID("network", network);
        byte[] levels = new byte[4];
        for (int k = 0; k < 4; k++) levels[k] = (byte) Math.round(firing[k] * 100);
        tag.putByteArray("firing", levels);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        network = tag.hasUUID("network") ? tag.getUUID("network") : null;
        byte[] levels = tag.getByteArray("firing");
        for (int k = 0; k < 4; k++) firing[k] = k < levels.length ? Mth.clamp(levels[k] / 100f, 0, 1) : 0;
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
