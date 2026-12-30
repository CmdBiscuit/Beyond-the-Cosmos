package com.beyondthecosmos.rocketry;

import com.beyondthecosmos.fuel.Fuel;
import com.beyondthecosmos.fuel.FuelSupply;
import com.beyondthecosmos.fuel.Propellant;
import com.beyondthecosmos.rocketry.sable.SableRocketry;
import com.beyondthecosmos.space.CelestialBodies;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Vector3d;
import org.joml.Vector3dc;
import org.joml.Vector3f;

/** A rocket control panel: its network id. */
public class ControlPanelBlockEntity extends BlockEntity {
    public static final int HOLD_STEADY = 0, HOLD_PROGRADE = 1, HOLD_RETROGRADE = 2, HOLD_NORMAL = 3, HOLD_ANTI_NORMAL = 4,
            HOLD_RADIAL_OUT = 5, HOLD_RADIAL_IN = 6, HOLD_MANEUVER = 7, HOLDS = 8;

    @Nullable private UUID network;
    private float throttle;
    private boolean ignition, rcs;
    private boolean sas = true;
    private int hold = HOLD_STEADY;
    private int thrusters, rcsBlocks;
    private int rcsAxes;
    @Nullable private UUID pilot;
    private final Vector3d maneuver = new Vector3d();
    private final Vector3f nose = new Vector3f(0, 1, 0);
    private float fullAcceleration = Float.NaN;
    @Nullable public Quaterniond heldAttitude;
    public long heldBlockedSince = -1;
    private long touchedAt = Long.MIN_VALUE;
    private static final int LANDING = 40;
    public boolean landing() { return level != null && touchedAt != Long.MIN_VALUE && level.getGameTime() - touchedAt <= LANDING; }
    @Nullable private Vector3d steering;
    private long steeringAt = Long.MIN_VALUE;
    public void steer(Vector3dc want, long now) {
        if (steering == null) steering = new Vector3d();
        steering.set(want);
        steeringAt = now;
    }
    @Nullable public Vector3dc steering(long now) { return steering != null && now - steeringAt <= 1 ? steering : null; }
    private int[] stages = new int[0];
    private int[] stageFuel = new int[0], gauges = new int[6];
    private int dryEngines;
    private boolean rcsDry;
    private int fuelMode;
    public static final int FUEL_OFF = 0, FUEL_NEEDED = 1, FUEL_ENDLESS = 2;

    public ControlPanelBlockEntity(BlockPos pos, BlockState state) { super(RocketryContent.CONTROL_PANEL_ENTITY.get(), pos, state); }

    @Nullable public UUID network() {
        if (network == null && level != null && !level.isClientSide) {
            network = UUID.randomUUID();
            RocketNetworks.add(this);
            changed();
        }
        return network;
    }
    public float throttle() { return throttle; }
    public boolean ignition() { return ignition; }
    public boolean rcs() { return rcs; }
    public boolean sas() { return sas; }
    public int hold() { return hold; }
    public int rcsAxes() { return rcsAxes; }
    public int thrusters() { return thrusters; }
    public int rcsBlocks() { return rcsBlocks; }
    public Vector3f nose() { return new Vector3f(nose); }
    @Nullable public Vector3d maneuver() { return maneuver.lengthSquared() > 0.5 ? new Vector3d(maneuver) : null; }
    public float fullAcceleration() { return fullAcceleration; }
    public int[] stages() { return stages.clone(); }
    public int[] stageFuel() { return stageFuel.clone(); }
    public int[] gauges() { return gauges.clone(); }
    public int dryEngines() { return dryEngines; }
    public boolean rcsDry() { return rcsDry; }
    public int fuelMode() { return fuelMode; }
    public void restage() {
        if (level == null || level.isClientSide) return;
        int[][] now = Coupling.instruments(this);
        if (Arrays.equals(now[0], stages) && Arrays.equals(now[1], stageFuel)) return;
        stages = now[0];
        stageFuel = now[1];
        changed();
    }

    public static int axis(int axes, int index) {
        int bits = axes >> 2 * index & 3;
        return bits == 1 ? 1 : bits == 2 ? -1 : 0;
    }
    public static int axes(int pitch, int yaw, int roll, int right, int up, int forward) {
        int[] values = {pitch, yaw, roll, right, up, forward};
        int axes = 0;
        for (int k = 0; k < 6; k++) axes |= (values[k] > 0 ? 1 : values[k] < 0 ? 2 : 0) << 2 * k;
        return axes;
    }
    public void setRcs(boolean on, int axes) {
        if (axes != rcsAxes && (axes & 0b111111) != 0) heldAttitude = null;
        rcsAxes = on ? axes : 0;
        if (on == rcs) return;
        rcs = on;
        heldAttitude = null;
        changed();
    }
    public void setHold(boolean sas, int hold, @Nullable Vector3d maneuver) {
        hold = Mth.clamp(hold, 0, HOLDS - 1);
        if (maneuver == null || !Double.isFinite(maneuver.lengthSquared()) || maneuver.lengthSquared() < 1.0E-6) this.maneuver.zero();
        else this.maneuver.set(maneuver).normalize();
        if (sas == this.sas && hold == this.hold) return;
        this.sas = sas;
        this.hold = hold;
        heldAttitude = null;
        changed();
    }
    @Nullable public UUID pilot() { return pilot; }
    public void setPilot(@Nullable UUID pilot) { this.pilot = pilot; pilotAway = 0; }
    int pilotAway;

    public void setControls(float throttle, boolean ignition) {
        throttle = Mth.clamp(throttle, 0, 1);
        if (throttle == this.throttle && ignition == this.ignition) return;
        this.throttle = throttle;
        this.ignition = ignition;
        changed();
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, ControlPanelBlockEntity panel) {
        panel.network();
        int count = RocketNetworks.thrustersWith(panel).size(), rcs = RocketNetworks.rcsWith(panel).size();
        boolean changed = false;
        if (count != panel.thrusters || rcs != panel.rcsBlocks) { panel.thrusters = count; panel.rcsBlocks = rcs; changed = true; }
        if ((level.getGameTime() + Math.floorMod(pos.asLong(), 10)) % 10 == 0) {
            changed |= panel.engines(level);
            int[][] plan = panel.pilot != null ? Coupling.instruments(panel) : new int[][] {panel.stages, panel.stageFuel};
            if (!Arrays.equals(plan[0], panel.stages)) { panel.stages = plan[0]; changed = true; }
            if (!Arrays.equals(plan[1], panel.stageFuel)) { panel.stageFuel = plan[1]; changed = true; }
            changed |= panel.fuel();
        }
        if (changed) panel.changed();
        if (panel.rcs && panel.sas && !level.dimension().equals(CelestialBodies.SPACE))
            for (var leg : LandingStruts.together(panel)) if (leg.grounded) { panel.touchedAt = level.getGameTime(); break; }
        RocketControl.check(level, panel);
    }
    private boolean engines(Level level) {
        Vector3f push = new Vector3f();
        double thrust = 0;
        for (var thruster : RocketNetworks.thrustersWith(this)) {
            var exhaust = thruster.exhaust();
            push.add(-exhaust.getStepX(), -exhaust.getStepY(), -exhaust.getStepZ());
            if (!thruster.feed().waiting()) thrust += thruster.maxThrust();
        }
        if (push.lengthSquared() < 1.0E-6f) push.set(0, 1, 0);
        else push.normalize();
        double mass = ModList.get().isLoaded("sable") ? SableRocketry.craftMass(this) : Double.NaN;
        float acceleration = thrust > 0 && mass > 0 ? (float) (thrust / mass) : Float.NaN;
        boolean changed = push.distanceSquared(nose) > 1.0E-6f;
        nose.set(push);
        if (Float.isNaN(acceleration) != Float.isNaN(fullAcceleration)
                || !Float.isNaN(acceleration) && Math.abs(acceleration - fullAcceleration) > 0.02f * Math.abs(fullAcceleration)) {
            fullAcceleration = acceleration;
            changed = true;
        }
        return changed;
    }

    private boolean fuel() {
        int mode = !Fuel.enabled() ? FUEL_OFF
                : Fuel.endless(Coupling.flying(this)) ? FUEL_ENDLESS : FUEL_NEEDED;
        long[] sums = new long[6];
        int dry = 0;
        boolean rcsOut = false, rcsSeen = false;
        Set<FuelSupply> liquid = Collections.newSetFromMap(new IdentityHashMap<>()),
                mono = Collections.newSetFromMap(new IdentityHashMap<>());
        var hydrogen = Propellant.HYDROGEN;
        var oxygen = Propellant.OXYGEN;
        var monopropellant = Propellant.MONOPROPELLANT;
        if (mode != FUEL_OFF) for (var flown : Coupling.flownBy(this)) {
            for (var rcs : RocketNetworks.rcsWith(flown)) {
                if (rcs.starved()) rcsOut = true;
                var found = rcs.feed().found();
                if (found == null) continue;
                rcsSeen = true;
                if (mono.add(found.supply())) { sums[4] += found.supply().amount(monopropellant); sums[5] += found.supply().capacity(monopropellant); }
            }
        }
        if (mode != FUEL_OFF) for (var flown : Coupling.flownBy(this)) {
            for (var engine : RocketNetworks.thrustersWith(flown)) {
                if (engine.feed().dry()) dry++;
                var found = engine.feed().found();
                if (found == null || engine.feed().waiting() || !liquid.add(found.supply())) continue;
                var supply = found.supply();
                sums[0] += supply.amount(hydrogen);
                sums[1] += supply.capacity(hydrogen);
                sums[2] += supply.amount(oxygen);
                sums[3] += supply.capacity(oxygen);
                if (!rcsSeen && mono.add(supply)) { sums[4] += supply.amount(monopropellant); sums[5] += supply.capacity(monopropellant); }
            }
        }
        int[] now = new int[6];
        for (int k = 0; k < 6; k++) now[k] = (int) Math.min(Integer.MAX_VALUE, sums[k]);
        boolean changed = mode != fuelMode || dry != dryEngines || rcsOut != rcsDry || !Arrays.equals(now, gauges);
        fuelMode = mode;
        dryEngines = dry;
        rcsDry = rcsOut;
        gauges = now;
        return changed;
    }

    private void changed() {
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
        tag.putFloat("throttle", throttle);
        tag.putBoolean("ignition", ignition);
        tag.putBoolean("rcs", rcs);
        tag.putBoolean("sasOff", !sas);
        tag.putInt("hold", hold);
        tag.putInt("thrusters", thrusters);
        tag.putInt("rcsBlocks", rcsBlocks);
        tag.putFloat("noseX", nose.x);
        tag.putFloat("noseY", nose.y);
        tag.putFloat("noseZ", nose.z);
        tag.putFloat("fullAcceleration", fullAcceleration);
        tag.putIntArray("stages", stages);
        tag.putIntArray("stageFuel", stageFuel);
        tag.putIntArray("gauges", gauges);
        tag.putInt("dryEngines", dryEngines);
        tag.putBoolean("rcsDry", rcsDry);
        tag.putInt("fuelMode", fuelMode);
    }
    @Override protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        network = tag.hasUUID("network") ? tag.getUUID("network") : null;
        throttle = tag.getFloat("throttle");
        ignition = tag.getBoolean("ignition");
        rcs = tag.getBoolean("rcs");
        sas = !tag.getBoolean("sasOff");
        hold = Mth.clamp(tag.getInt("hold"), 0, HOLDS - 1);
        thrusters = tag.getInt("thrusters");
        rcsBlocks = tag.getInt("rcsBlocks");
        if (tag.contains("noseX")) {
            nose.set(tag.getFloat("noseX"), tag.getFloat("noseY"), tag.getFloat("noseZ"));
            if (!Float.isFinite(nose.lengthSquared()) || nose.lengthSquared() < 1.0E-6f) nose.set(0, 1, 0);
            else nose.normalize();
        }
        fullAcceleration = tag.contains("fullAcceleration") ? tag.getFloat("fullAcceleration") : Float.NaN;
        stages = tag.getIntArray("stages");
        stageFuel = tag.getIntArray("stageFuel");
        int[] read = tag.getIntArray("gauges");
        gauges = read.length == 6 ? read : new int[6];
        dryEngines = tag.getInt("dryEngines");
        rcsDry = tag.getBoolean("rcsDry");
        fuelMode = tag.getInt("fuelMode");
    }
    @Override public CompoundTag getUpdateTag(HolderLookup.Provider registries) { return saveWithoutMetadata(registries); }
    @Override public Packet<ClientGamePacketListener> getUpdatePacket() { return ClientboundBlockEntityDataPacket.create(this); }
}
