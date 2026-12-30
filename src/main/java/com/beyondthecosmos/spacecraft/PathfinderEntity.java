package com.beyondthecosmos.spacecraft;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.space.ArrivalPreload;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.CelestialBody;
import com.beyondthecosmos.space.CosmosConfig;
import com.beyondthecosmos.space.PlanetShape;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.SpaceTravel;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaterniond;
import org.joml.Quaternionf;
import org.joml.Vector3d;
import org.slf4j.helpers.MessageFormatter;

/** The Pathfinder shuttle: two seats. */
public final class PathfinderEntity extends Entity {
    public static final double WIDTH = 7.375, HEIGHT = 3.875, LENGTH = 7.25;
    public static final Vec3 PILOT_SEAT = new Vec3(-0.5625, 1.75, -0.03125);
    public static final Vec3 SECOND_SEAT = new Vec3(0.5625, 1.75, -0.03125);
    public static final Vec3 BOARDING = new Vec3(-1.84375, PathfinderHull.WING, 0.3125);
    private static final Vec3[] EXITS = {BOARDING, new Vec3(1.84375, PathfinderHull.WING, 0.3125), new Vec3(-2.5, 0, -1.75),
            new Vec3(0.8125, 2.125, 2.375)};

    private static final double THRUST = 0.04, CLIMB = 0.05, BOOST = 2.2, DRAG = 0.94, SPACE_DRAG = 0.975, PARKED_DRAG = 0.8;
    private static final double YAW_ACCEL = 0.6, PITCH_ACCEL = 0.45, ROLL_ACCEL = 0.75, ANGULAR_DAMPING = 0.85;
    private static final double ASSIST_DAMPING = 0.7;

    private static final EntityDataAccessor<Optional<UUID>> PILOT = SynchedEntityData.defineId(PathfinderEntity.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Quaternionf> ATTITUDE = SynchedEntityData.defineId(PathfinderEntity.class, EntityDataSerializers.QUATERNION);
    private static final EntityDataAccessor<Float> TURBO = SynchedEntityData.defineId(PathfinderEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> EPOCH = SynchedEntityData.defineId(PathfinderEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> HYPER = SynchedEntityData.defineId(PathfinderEntity.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> HYPER_TARGET = SynchedEntityData.defineId(PathfinderEntity.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<CompoundTag> ORBIT = SynchedEntityData.defineId(PathfinderEntity.class, EntityDataSerializers.COMPOUND_TAG);

    public static final int HYPER_COUNTDOWN = 100, HYPER_COOLDOWN = 200, HYPER_FLASH = 20, HYPER_WAIT = 200;
    public static final double HYPER_MIN_DISTANCE = 3000, HYPER_STANDOFF = 2000;
    public static double hyperStandoff(CelestialBody target) {
        return Math.max(HYPER_STANDOFF, target.carryReach() + HYPER_STANDOFF / 2);
    }
    public static double hyperMinDistance(CelestialBody target) {
        return hyperStandoff(target) + HYPER_MIN_DISTANCE - HYPER_STANDOFF;
    }
    private static final double HYPER_AIM = Math.toRadians(8);

    public static final double TURBO_MIN_CLEARANCE = 300;
    public static final int TURBO_COUNTDOWN = 60;
    public static final double SPACE_TOP_SPEED = 10, TURBO_TOP_SPEED = 16;
    static double spaceCeiling() { return CelestialBodies.spaceReach(); }
    private static final double ENTRY_SURFACE_SPEED = 6;
    private static final TicketType<ChunkPos> FLIGHT_TICKET =
            TicketType.create("beyondthecosmos_flight", Comparator.comparingLong(ChunkPos::toLong), 40);
    private static final double TURBO_THRUST = 12.0, TURBO_SPOOL = 1 / 30.0, TURBO_RELEASE = 1 / 10.0;

    private static final EntityDataAccessor<CompoundTag> FLIGHT_PLAN = SynchedEntityData.defineId(PathfinderEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private final PathfinderAutopilot flightComputer = new PathfinderAutopilot(this);
    public PathfinderAutopilot autopilot() { return flightComputer; }
    CompoundTag flightPlanData() { return entityData.get(FLIGHT_PLAN); }
    void publishFlightPlan(CompoundTag plan) { entityData.set(FLIGHT_PLAN, plan); }
    Vec3 automaticCarry() { return inAtmosphere() ? Vec3.ZERO : carry(); }
    void resetAutomaticThrust() {
        inputForward = inputTurn = inputVertical = inputPitch = inputRoll = 0; inputBoost = false;
        turbo = 0; turboCharge = 0; entityData.set(TURBO, 0f);
    }

    private float inputForward, inputTurn, inputVertical, inputPitch, inputRoll;
    private double yawRate, pitchRate, rollRate;
    private int turboCharge;
    private boolean approachBound;
    private double turbo;
    private boolean inputBoost;
    private Quaterniond attitude, attitudeO;
    private Quaterniond attitudeTarget;
    private int attitudeSteps;
    private float appliedYaw;
    private int lerpSteps;
    private double lerpX, lerpY, lerpZ;

    public PathfinderEntity(EntityType<? extends PathfinderEntity> type, Level level) {
        super(type, level);
        setNoGravity(true);
    }

    @Override public boolean isAlwaysTicking() { return !inAtmosphere(); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(PILOT, Optional.empty());
        builder.define(ATTITUDE, new Quaternionf());
        builder.define(TURBO, 0f);
        builder.define(EPOCH, 0);
        builder.define(HYPER, 0f);
        builder.define(HYPER_TARGET, -1);
        builder.define(FLIGHT_PLAN, new CompoundTag());
        builder.define(ORBIT, new CompoundTag());
    }

    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        setNoGravity(true);
        entityData.set(PILOT, tag.hasUUID("Pilot") ? Optional.of(tag.getUUID("Pilot")) : Optional.empty());
        if (tag.contains("Attitude", Tag.TAG_LIST)) {
            ListTag list = tag.getList("Attitude", Tag.TAG_DOUBLE);
            if (list.size() == 4) setAttitude(new Quaterniond(list.getDouble(0), list.getDouble(1), list.getDouble(2), list.getDouble(3)));
        }
    }
    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        entityData.get(PILOT).ifPresent(id -> tag.putUUID("Pilot", id));
        Quaterniond q = attitude();
        ListTag list = new ListTag();
        for (double value : new double[] {q.x, q.y, q.z, q.w}) list.add(DoubleTag.valueOf(value));
        tag.put("Attitude", list);
    }

    public static Quaterniond level(float yaw) { return new Quaterniond().rotationY(Math.toRadians(180 - yaw)); }

    public Quaterniond attitude() {
        if (attitude == null) {
            attitude = level(getYRot());
            attitudeO = new Quaterniond(attitude);
            appliedYaw = getYRot();
        } else if (!level().isClientSide && !(getControllingPassenger() instanceof ServerPlayer)
                && Math.abs(Mth.wrapDegrees(getYRot() - appliedYaw)) > 1.0E-4) {
            double turn = Math.toRadians(-Mth.wrapDegrees(getYRot() - appliedYaw));
            attitude.premul(new Quaterniond().rotationY(turn));
            attitudeO.set(attitude);
            appliedYaw = getYRot();
            entityData.set(ATTITUDE, new Quaternionf(attitude));
        }
        return attitude;
    }

    public void setAttitude(Quaterniond rotation) {
        attitude = new Quaterniond(rotation).normalize();
        attitudeO = new Quaterniond(attitude);
        attitudeTarget = null;
        float yaw = continuous(heading(attitude, getYRot()));
        setYRot(yaw); yRotO = yaw; appliedYaw = yaw;
        entityData.set(ATTITUDE, new Quaternionf(attitude));
        setBoundingBox(makeBoundingBox());
        hold();
    }

    private void hold() {
        if (level().isClientSide) return;
        setOrbit(null);
        handsOff = 0;
        entityData.set(EPOCH, random.nextInt());
        placedAt = position();
        placedTime = level().getGameTime();
    }
    @Nullable private Vec3 placedAt;
    private long placedTime, pilotMovedTime = Long.MIN_VALUE;
    public int epoch() { return entityData.get(EPOCH); }

    @Override public void lerpMotion(double x, double y, double z) {
        if (!isControlledByLocalInstance()) super.lerpMotion(x, y, z);
    }

    public Quaterniond renderAttitude(float partialTick) {
        Quaterniond now = attitude();
        return new Quaterniond(attitudeO == null ? now : attitudeO).slerp(now, partialTick);
    }

    public static float heading(Quaterniond rotation, float fallback) {
        Vector3d nose = rotation.transform(new Vector3d(0, 0, -1));
        if (nose.x * nose.x + nose.z * nose.z < 1.0E-6) return fallback;
        return (float) Math.toDegrees(Math.atan2(-nose.x, nose.z));
    }

    private float continuous(float heading) { return getYRot() + Mth.wrapDegrees(heading - getYRot()); }

    public Vec3 nose() { return direction(0, 0, -1); }
    public Vec3 up() { return direction(0, 1, 0); }
    private Vec3 direction(double x, double y, double z) {
        Vector3d v = attitude().transform(new Vector3d(x, y, z));
        return new Vec3(v.x, v.y, v.z);
    }

    public Vec3 rotate(Vec3 local) {
        Vector3d v = attitude().transform(new Vector3d(local.x, local.y, local.z));
        return new Vec3(v.x, v.y, v.z);
    }
    public Vec3 modelToWorld(Vec3 point) { return rotate(point).add(position()); }
    public Vec3 worldToModel(Vec3 world) {
        Vec3 offset = world.subtract(position());
        Vector3d v = attitude().transformInverse(new Vector3d(offset.x, offset.y, offset.z));
        return new Vec3(v.x, v.y, v.z);
    }
    public Vec3 previousModelToWorld(Vec3 point) {
        attitude();
        Vector3d v = attitudeO.transform(new Vector3d(point.x, point.y, point.z));
        return new Vec3(v.x + xo, v.y + yo, v.z + zo);
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (key.equals(FLIGHT_PLAN) && flightComputer != null) flightComputer.changed();
        if (key.equals(EPOCH) && level().isClientSide && attitude != null) {
            Quaternionf synced = entityData.get(ATTITUDE);
            attitude = new Quaterniond(synced.x, synced.y, synced.z, synced.w).normalize();
            attitudeO = new Quaterniond(attitude);
            attitudeTarget = null;
            orbit = null;
            handsOff = 0;
        }
        if ((key.equals(HYPER) || key.equals(HYPER_TARGET)) && level().isClientSide && isControlledByLocalInstance() && entityData.get(HYPER) > 1.9f) {
            var target = hyperdriveTarget();
            if (target != null) setDeltaMovement(target.orbitalVelocity(level().getGameTime()));
        }
        if (key.equals(ATTITUDE) && level().isClientSide && !isControlledByLocalInstance()) {
            Quaternionf synced = entityData.get(ATTITUDE);
            Quaterniond target = new Quaterniond(synced.x, synced.y, synced.z, synced.w);
            if (target.lengthSquared() < 0.5) return;
            if (attitude == null) { attitude = new Quaterniond(target); attitudeO = new Quaterniond(target); }
            attitudeTarget = target;
            attitudeSteps = 3;
        }
    }

    public int seatOf(Entity passenger) {
        return entityData.get(PILOT).map(passenger.getUUID()::equals).orElse(false) ? 0 : 1;
    }

    @Override protected void addPassenger(Entity passenger) {
        super.addPassenger(passenger);
        if (!level().isClientSide && passenger instanceof Player && entityData.get(PILOT).isEmpty()) {
            entityData.set(PILOT, Optional.of(passenger.getUUID()));
        }
    }
    void restorePilot(@Nullable UUID id) {
        if (id != null && getPassengers().stream().anyMatch(p -> p.getUUID().equals(id) && p instanceof Player)) entityData.set(PILOT, Optional.of(id));
    }
    @Nullable UUID pilotId() { return entityData.get(PILOT).orElse(null); }

    @Override public InteractionResult interact(Player player, InteractionHand hand) {
        if (player.isSecondaryUseActive() || player.getVehicle() == this) return InteractionResult.PASS;
        if (!canAddPassenger(player)) return InteractionResult.PASS;
        if (!level().isClientSide) return player.startRiding(this) ? InteractionResult.CONSUME : InteractionResult.PASS;
        return InteractionResult.SUCCESS;
    }

    @Override protected boolean canAddPassenger(Entity passenger) {
        if (getPassengers().size() >= 2) return false;
        return passenger instanceof Player || getPassengers().stream().noneMatch(p -> seatOf(p) == 1);
    }

    @Override @Nullable public LivingEntity getControllingPassenger() {
        for (Entity passenger : getPassengers()) if (passenger instanceof Player pilot && seatOf(pilot) == 0) return pilot;
        return null;
    }

    public static Vec3 seat(int index) { return index == 0 ? PILOT_SEAT : SECOND_SEAT; }

    @Override protected Vec3 getPassengerAttachmentPoint(Entity passenger, EntityDimensions dimensions, float scale) {
        return rotate(seat(seatOf(passenger)));
    }

    @Override protected void positionRider(Entity passenger, MoveFunction move) {
        if (!hasPassenger(passenger)) return;
        double seated = passenger.getVehicleAttachmentPoint(this).y, eye = passenger.getEyeHeight();
        Vec3 eyeAt = modelToWorld(seat(seatOf(passenger)).add(0, eye - seated, 0));
        boolean placed = level().isClientSide && passenger.position().distanceToSqr(eyeAt.x, eyeAt.y - eye, eyeAt.z) > 64 * 64;
        move.accept(passenger, eyeAt.x, eyeAt.y - eye, eyeAt.z);
        if (placed) passenger.setOldPosAndRot();
    }

    @Override public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
        for (Vec3 exit : EXITS) {
            Vec3 place = modelToWorld(exit);
            AABB box = passenger.getDimensions(Pose.STANDING).makeBoundingBox(place);
            boolean clear = level().noCollision(passenger, box), hull = PathfinderHull.blocks(this, place, box.getXsize() / 2, box.getYsize());
            diagnostic("Pathfinder dismount ({}): exit {} -> {} clear={} hull={}", level().isClientSide ? "client" : "server", exit, place, clear, hull);
            if (clear && !hull) return place;
        }
        return super.getDismountLocationForPassenger(passenger);
    }

    public boolean receiveInput(Player sender, float forward, float turn, float vertical, float pitch, float roll, boolean boost) {
        if (sender != getControllingPassenger()) return false;
        inputForward = clamp(forward); inputTurn = clamp(turn); inputVertical = clamp(vertical);
        inputPitch = clamp(pitch); inputRoll = clamp(roll); inputBoost = boost;
        if (!level().isClientSide && flightComputer.active() && (inputForward != 0 || inputTurn != 0
                || inputVertical != 0 || inputPitch != 0 || inputRoll != 0 || inputBoost)) flightComputer.cancel("cancelled");
        return true;
    }
    public boolean receiveInput(Player sender, float forward, float turn, float vertical, boolean boost) {
        return receiveInput(sender, forward, turn, vertical, 0, 0, boost);
    }
    private static double spin(double rate, float input, double acceleration) {
        return settle((rate + input * acceleration) * (input != 0 ? ANGULAR_DAMPING : ASSIST_DAMPING));
    }
    private static double settle(double rate) { return Math.abs(rate) < 1.0E-3 ? 0 : rate; }
    private static float clamp(float value) { return Float.isFinite(value) ? Math.clamp(value, -1, 1) : 0; }

    @Override protected void removePassenger(Entity passenger) {
        super.removePassenger(passenger);
        if (!level().isClientSide) flightSent.remove(passenger.getUUID());
        if (!level().isClientSide && seatOf(passenger) == 0) { entityData.set(PILOT, Optional.empty()); setOrbit(null); }
        if (getControllingPassenger() == null) { inputForward = inputTurn = inputVertical = inputPitch = inputRoll = 0; inputBoost = false; }
        if (level().isClientSide && !isControlledByLocalInstance()) orbit = null;
        if (level().isClientSide) { lerpSteps = 0; lerpX = getX(); lerpY = getY(); lerpZ = getZ(); }
        else if (passenger instanceof Player && level() instanceof ServerLevel server)
            server.getChunkSource().broadcast(this, new ClientboundTeleportEntityPacket(this));
    }

    public double speedScale() {
        if (!level().dimension().equals(CelestialBodies.SPACE)) return 1;
        double ratio = SpaceEnvironment.flightSpeedAt(truePlace(level().getGameTime()), level().getGameTime(), 0.05f) / 0.05;
        return ratio * Math.max(1, ratio);
    }

    public boolean inAtmosphere() { return !level().dimension().equals(CelestialBodies.SPACE); }

    private long lastCrewTick=Long.MIN_VALUE;
    private final Quaterniond flightRotationStep=new Quaterniond();

    public void tickForCrew(ServerPlayer rider) {
        if (rider!=getControllingPassenger() || !(level() instanceof ServerLevel server) || isRemoved()) return;
        recoverIfHidden(rider);
        if (!inAtmosphere() && lastCrewTick!=server.getGameTime()) {
            setOldPosAndRot();
            tickCount++;
            tick();
        }
    }

    @Override public void tick() {
        if (level() instanceof ServerLevel server && getControllingPassenger() instanceof ServerPlayer) {
            if (lastCrewTick==server.getGameTime()) return;
            lastCrewTick=server.getGameTime();
        }
        attitude();
        attitudeO.set(attitude);
        super.tick();
        if (pendingTeleport != null && level() instanceof ServerLevel server) {
            Vec3 destination = pendingTeleport;
            if (tickCount % 10 == 0) SpaceTravel.prewarm(server, destination);
            if (server.isPositionEntityTicking(BlockPos.containing(destination))) {
                pendingTeleport = null;
                teleportTo(destination.x, destination.y, destination.z);
            }
        }
        flightComputer.tick();
        if (isControlledByLocalInstance()) {
            lerpSteps = 0;
            attitudeTarget = null;
            fly();
        } else if (level().isClientSide) {
            if (lerpSteps > 0) {
                lerpPositionAndRotationStep(lerpSteps, lerpX, lerpY, lerpZ, getYRot(), getXRot());
                lerpSteps--;
            }
            if (attitudeTarget != null && attitudeSteps > 0) {
                attitude.slerp(attitudeTarget, 1.0 / attitudeSteps).normalize();
                if (--attitudeSteps == 0) attitude.set(attitudeTarget);
                setYRot(continuous(heading(attitude, getYRot())));
            }
        }
        if (level() instanceof ServerLevel server) {
            if (getControllingPassenger() instanceof ServerPlayer && !inAtmosphere()
                    && server.getGameTime() - pilotMovedTime > 1) {
                Vec3 carry = frameMotion();
                if (carry.lengthSqr() > 0) setPos(position().add(carry));
            }
            if (!inAtmosphere() && getControllingPassenger() instanceof ServerPlayer)
                prepareFlightCorridor(server);
            if (!inAtmosphere() && getPassengers().stream().noneMatch(rider -> rider instanceof ServerPlayer)) keepPathLoaded(server);
            for (Entity rider : getPassengers()) {
                positionRider(rider);
                if (rider instanceof ServerPlayer player) server.getChunkSource().move(player);
            }
            if (!inAtmosphere()) queueFlightChunks(server);
            if (getControllingPassenger() instanceof ServerPlayer pilot) sendReadyMap(server, pilot);
            updateHyperdrive(server);
            travel();
        }
        if (level().isClientSide) animateParts();
        setBoundingBox(makeBoundingBox());
    }

    private float canopyOpen, canopyOpenO, gearUp, gearUpO;
    private boolean partsSettled, gearWanted;
    private static final float CANOPY_RATE = 1 / 30f, GEAR_RATE = 1 / 40f;
    private static final double GEAR_DOWN_HEIGHT = 10, GEAR_UP_HEIGHT = 12;

    private void animateParts() {
        canopyOpenO = canopyOpen; gearUpO = gearUp;
        AABB box = getBoundingBox();
        AABB under = new AABB(getX() - 2, box.minY, getZ() - 2, getX() + 2, box.minY + 0.05, getZ() + 2);
        boolean resting = level().getBlockCollisions(this, under.move(0, -0.1, 0)).iterator().hasNext();
        if (gearWanted) gearWanted = !level().getBlockCollisions(this, under.expandTowards(0, -GEAR_DOWN_HEIGHT, 0)).iterator().hasNext();
        else gearWanted = !level().getBlockCollisions(this, under.expandTowards(0, -GEAR_UP_HEIGHT, 0)).iterator().hasNext();
        if (resting) gearWanted = false;
        boolean crewed = getPassengers().stream().anyMatch(rider -> rider instanceof Player);
        float canopyTarget = resting && !crewed ? 1 : 0, gearTarget = gearWanted ? 1 : 0;
        if (!partsSettled) {
            canopyOpen = canopyOpenO = canopyTarget; gearUp = gearUpO = gearTarget;
            partsSettled = true;
            return;
        }
        canopyOpen = approach(canopyOpen, canopyTarget, CANOPY_RATE);
        gearUp = approach(gearUp, gearTarget, GEAR_RATE);
    }
    private static float approach(float value, float target, float rate) {
        return value < target ? Math.min(target, value + rate) : Math.max(target, value - rate);
    }
    public float canopyOpen(float partialTick) { return canopyOpenO + (canopyOpen - canopyOpenO) * partialTick; }
    public float gearUp(float partialTick) { return gearUpO + (gearUp - gearUpO) * partialTick; }

    private void prepareFlightCorridor(ServerLevel server) {
        Vec3 motion = getDeltaMovement().add(orbit == null ? Vec3.ZERO : orbitMotion(server.getGameTime()));
        Vec3 thrust = nose().scale(inputForward).add(up().scale(inputVertical));
        if (thrust.lengthSqr() > 1.0E-6) {
            double anticipated = Math.max(motion.length(), speedLimit(speedScale()) * SPACE_DRAG);
            if (inputBoost && inputForward>0 && nearest().clear())
                anticipated=Math.max(anticipated,TURBO_TOP_SPEED*SPACE_DRAG);
            Vec3 direction = motion.lengthSqr() > 4 ? motion.normalize() : thrust.normalize();
            motion = direction.scale(anticipated);
        }
        long now = server.getGameTime();
        Vec3 curvePosition=position(),curveVelocity=motion;
        Quaterniond curveAttitude=new Quaterniond(attitude());
        double force=THRUST*(inputBoost?BOOST:1)*speedScale();
        double lift=CLIMB*(inputBoost?BOOST:1)*speedScale();
        boolean fast=inputBoost && inputForward>0 && nearest().clear();
        double limit=fast?TURBO_TOP_SPEED:Math.max(motion.length()/SPACE_DRAG,speedLimit(speedScale()));
        for (int ahead = 0; ahead <= 12; ahead++) {
            if ((ahead&1)==0) {
                warmFlightChunk(server,position().add(motion.scale(ahead)),now);
                warmFlightChunk(server,curvePosition,now);
            }
            curveAttitude.mul(flightRotationStep).normalize();
            Vector3d forward=curveAttitude.transform(new Vector3d(0,0,-1));
            Vector3d vertical=curveAttitude.transform(new Vector3d(0,1,0));
            curveVelocity=curveVelocity.add(forward.x*(force*inputForward+(fast?TURBO_THRUST:0)),
                    forward.y*(force*inputForward+(fast?TURBO_THRUST:0)),forward.z*(force*inputForward+(fast?TURBO_THRUST:0)))
                    .add(vertical.x*lift*inputVertical,vertical.y*lift*inputVertical,vertical.z*lift*inputVertical);
            if (curveVelocity.length()>limit) curveVelocity=curveVelocity.normalize().scale(limit);
            curveVelocity=curveVelocity.scale(SPACE_DRAG);
            curvePosition=curvePosition.add(curveVelocity);
        }
        corridor.entrySet().removeIf(entry -> now - entry.getValue() > 40);
    }

    private void warmFlightChunk(ServerLevel server,Vec3 position,long now) {
        var chunk=new ChunkPos(BlockPos.containing(position));
        Long refreshed=corridor.get(chunk.toLong());
        if (refreshed==null || now-refreshed>=10) {
            server.getChunkSource().addRegionTicket(FLIGHT_TICKET,chunk,1,chunk);
            corridor.put(chunk.toLong(),now);
        }
    }

    private void queueFlightChunks(ServerLevel server) {
        for (Entity rider:getPassengers()) {
            if (!(rider instanceof ServerPlayer player)) continue;
            var sent=flightSent.computeIfAbsent(player.getUUID(),id->new HashSet<>());
            sent.removeIf(key->!player.getChunkTrackingView().contains(ChunkPos.getX(key),ChunkPos.getZ(key)));
            int cx=player.getBlockX()>>4,cz=player.getBlockZ()>>4;
            for (int dz=-5;dz<=5;dz++) for (int dx=-5;dx<=5;dx++) {
                int x=cx+dx,z=cz+dz;
                long key=ChunkPos.asLong(x,z);
                if (!player.getChunkTrackingView().contains(x,z) || sent.contains(key) || player.connection.chunkSender.isPending(key)) continue;
                var chunk=server.getChunkSource().getChunkNow(x,z);
                if (chunk==null || !chunk.isLightCorrect()) continue;
                player.connection.chunkSender.markChunkPendingToSend(chunk);
                EventHooks.fireChunkWatch(player,chunk,server);
            }
        }
    }

    private void fly() {
        double scale = speedScale();
        boolean piloted = getControllingPassenger() != null;
        boolean automatic = flightComputer.active();
        boolean space = !inAtmosphere();
        boolean charging = false;
        float climb = 0;
        if (piloted && !automatic) {
            var aim = space && inputVertical > 0 && hyperState() >= 0 ? hyperdriveAim() : null;
            if (hyperState() > 1) hyperHeld = true;
            if (inputVertical <= 0) hyperHeld = false;
            charging = aim != null && hyperdriveInRange(aim);
            climb = charging || (hyperHeld && inputVertical > 0) ? 0 : inputVertical;
        }
        Vec3 velocity = getDeltaMovement();
        if (space) velocity = updateOrbit(piloted && !automatic && inputForward == 0 && climb == 0 && turbo == 0, velocity);
        else if (orbit != null) setOrbit(null);
        long orbitTime = level().getGameTime();
        Vec3 orbitNextTrue = orbit == null ? null : orbit.next(truePlace(orbitTime), orbitTime);
        Vec3 orbitNext = orbitNextTrue == null ? null : SpaceFrame.toLocal(orbitNextTrue, position(), orbitTime + 1);
        if (orbitNext != null) {
            Quaterniond turn = orbit.keepBelow(truePlace(orbitTime), orbitNextTrue, orbitTime);
            if (!charging) attitude.premul(turn);
            Vector3d turned = turn.transform(new Vector3d(velocity.x, velocity.y, velocity.z));
            velocity = new Vec3(turned.x, turned.y, turned.z);
        }
        if (automatic) {
            yawRate = pitchRate = rollRate = 0;
            flightComputer.steer(attitude);
        } else {
            yawRate = spin(yawRate, piloted ? inputTurn : 0, YAW_ACCEL);
            pitchRate = spin(pitchRate, piloted ? inputPitch : 0, PITCH_ACCEL);
            rollRate = spin(rollRate, piloted ? inputRoll : 0, ROLL_ACCEL);
            if (yawRate != 0) attitude.rotateY(Math.toRadians(yawRate));
            if (pitchRate != 0) attitude.rotateX(Math.toRadians(pitchRate));
            if (rollRate != 0) attitude.rotateZ(Math.toRadians(-rollRate));
        }
        attitude.normalize();
        float yaw = continuous(heading(attitude, getYRot()));
        setYRot(yaw); appliedYaw = yaw;
        if (!attitude.equals(attitudeO, 1.0E-7)) entityData.set(ATTITUDE, new Quaternionf(attitude));

        if (space && !automatic) updateTurbo(piloted);
        if (automatic) velocity = flightComputer.velocity(velocity);
        else if (piloted) {
            double boost = inputBoost ? BOOST : 1;
            velocity = velocity.add(nose().scale(inputForward * THRUST * boost * scale))
                    .add(up().scale(climb * CLIMB * boost * scale));
            if (turbo > 0) velocity = velocity.add(nose().scale(TURBO_THRUST * turbo));
        }
        if (space) {
            double limit = speedLimit(scale);
            double speed = velocity.length();
            boolean driven = turbo > 0 || (piloted && (inputForward != 0 || inputVertical != 0));
            if (speed > limit) velocity = velocity.scale(approachBound || driven ? limit / speed : Math.max(limit / speed, 0.85));
        }
        if (!automatic) velocity = velocity.scale(!piloted ? PARKED_DRAG : inAtmosphere() ? DRAG : SPACE_DRAG);
        if (velocity.lengthSqr() < 1.0E-12) velocity = Vec3.ZERO;
        setBoundingBox(makeBoundingBox());
        Vec3 step = !space ? velocity : velocity.add(orbitNext != null ? orbitNext.subtract(position()) : carry());
        if (space) {
            double y = getY() + step.y;
            if ((y < -spaceCeiling() && step.y < 0) || (y > spaceCeiling() && step.y > 0)) {
                step = new Vec3(step.x, Math.clamp(y, -spaceCeiling(), spaceCeiling()) - getY(), step.z);
                velocity = new Vec3(velocity.x, 0, velocity.z);
            }
        }
        double streamedFraction = 1;
        if (step.lengthSqr() > 1.0E-12) {
            for (int halving = 0; halving < 6 && !canEnter(position().add(step)); halving++) {
                step = step.scale(0.5);
                streamedFraction *= 0.5;
            }
            if (!canEnter(position().add(step))) { step = Vec3.ZERO; streamedFraction = 0; }
        } else step = Vec3.ZERO;
        if (level().isClientSide && streamedFraction < 1) {
            clientStreamLimitedTicks++;
            if (streamedFraction == 0) clientStreamStoppedTicks++;
        }
        if (streamedFraction < 1) velocity = velocity.scale(streamedFraction);
        if (step == Vec3.ZERO) {
            setDeltaMovement(velocity);
            return;
        }
        if (space) {
            setPos(position().add(step));
        } else {
            move(MoverType.SELF, step);
            if (horizontalCollision) velocity = new Vec3(0, velocity.y, 0);
            if (verticalCollision) velocity = new Vec3(velocity.x, 0, velocity.z);
        }
        setDeltaMovement(velocity);
    }

    private void keepPathLoaded(ServerLevel server) {
        Vec3 velocity = getDeltaMovement();
        double speed = velocity.length();
        for (int ahead : new int[] {0}) {
            var chunk = new ChunkPos(BlockPos.containing(position().add(velocity.scale(ahead))));
            server.getChunkSource().addRegionTicket(FLIGHT_TICKET, chunk, 2, chunk);
        }
    }

    private boolean ready(ServerLevel server, BlockPos target) {
        if (getPassengers().stream().noneMatch(rider -> rider instanceof ServerPlayer)) return true;
        int x = SectionPos.blockToSectionCoord(target.getX()), z = SectionPos.blockToSectionCoord(target.getZ());
        if (inAtmosphere()) {
            if (!server.isPositionEntityTicking(target)) return false;
        } else if (server.getChunkSource().getChunkNow(x,z)==null) return false;
        if (!inAtmosphere()) return true;
        for (Entity rider : getPassengers()) {
            if (rider instanceof ServerPlayer player) {
                long key=ChunkPos.asLong(x,z);
                if (!player.getChunkTrackingView().contains(x,z) || player.connection.chunkSender.isPending(key)) return false;
            }
        }
        return true;
    }

    private void prepareArrival(ServerLevel level, CelestialBody body, double distance, long time) {
        double gap = distance - body.entryClearance();
        Vec3 here = truePlace(time), moving = SpaceFrame.trueMotion(getDeltaMovement(), position(), time);
        double closing = distance - body.distanceToSurface(here.add(moving), time + 1);
        double eta = gap < 2 ? 0 : closing > 1.0E-4 ? gap / closing : Double.POSITIVE_INFINITY;
        if (eta > ARRIVAL_LEAD) return;
        landingUntil = tickCount + 20;
        var target = level.getServer().getLevel(body.surfaceDimension());
        if (target == null) return;
        double lead = Math.min(eta, ARRIVAL_LEAD);
        Vec3 arrival = here.add(moving.scale(lead));
        preload(target, body.surfacePosition(arrival, SpaceTravel.data(this).getDouble(body.id() + "AnchorX"), body.exitAltitude() - 16, time + lead),
                eta <= AHEAD_IN_FULL ? ArrivalPreload.MAX_RADIUS : 4);
    }

    private void prepareLaunch(ServerLevel level, CelestialBody body, long time) {
        double climb = getDeltaMovement().y, gap = body.exitAltitude() - getY();
        double eta = gap <= 0 ? 0 : climb > 1.0E-3 ? gap / climb : Double.POSITIVE_INFINITY;
        if (eta > ARRIVAL_LEAD && gap > 48) return;
        var space = level.getServer().getLevel(CelestialBodies.SPACE);
        if (space == null) return;
        Vec3 exit = position().add(getDeltaMovement().scale(Double.isFinite(eta) ? Math.min(eta, ARRIVAL_LEAD) : 0));
        double then = time + (Double.isFinite(eta) ? Math.min(eta, ARRIVAL_LEAD) : 0);
        preload(space, SpaceFrame.of(body).toLocal(body.launchPosition(exit.x, exit.z, then), then), 0);
    }

    private void preload(ServerLevel target, Vec3 spot, int reach) {
        var chunk = new ChunkPos(BlockPos.containing(spot));
        boolean same = chunk.equals(arrivalChunk);
        if (tickCount - arrivalTick < (same ? reach > arrivalReach || reach > 0 && !aheadSent ? 10 : 40 : 10)) return;
        boolean settled = arrivalChunk != null && chunk.getChessboardDistance(arrivalChunk) <= SETTLED_CHUNKS;
        if (!same) aheadSent = false;
        arrivalChunk = chunk; arrivalTick = tickCount; arrivalReach = reach;
        SpaceTravel.prewarmArrival(target, spot, 3);
        if (reach > 0 && settled && target.isPositionEntityTicking(BlockPos.containing(spot))) {
            aheadSent = true;
            for (Entity rider : getPassengers())
                if (rider instanceof ServerPlayer player) ArrivalPreload.ahead(player, target, spot, reach);
        }
    }
    private static final double ARRIVAL_LEAD = 160, AHEAD_IN_FULL = 80;
    private static final int SETTLED_CHUNKS = 4;
    private int crossingWait;
    @Nullable private ChunkPos arrivalChunk;
    private int arrivalTick, arrivalReach, landingUntil = -1;
    private boolean aheadSent;
    public boolean landingSoon() { return tickCount <= landingUntil; }

    private record Nearest(CelestialBody body, double clearance) {
        double aboveShell() { return body == null ? clearance : clearance - body.entryClearance(); }
        double minClearance() {
            return body == null ? TURBO_MIN_CLEARANCE : TURBO_MIN_CLEARANCE * CelestialBodies.sizeFactor(body) / CelestialBody.OUTER_SIZE;
        }
        boolean clear() { return aboveShell() > minClearance(); }
    }
    private Nearest nearest() {
        CelestialBody closest = null;
        double best = Double.MAX_VALUE;
        long time = level().getGameTime();
        Vec3 place = truePlace(time);
        for (var body : CelestialBodies.ALL) {
            double distance = body.distanceToSurface(place, time);
            if (distance < best) { best = distance; closest = body; }
        }
        return new Nearest(closest, best);
    }

    private double speedLimit(double scale) {
        Nearest near = nearest();
        double entry = near.body() == null ? 0.05 : ENTRY_SURFACE_SPEED / near.body().surfaceScale();
        double approach = Math.max(entry, (near.clearance() - (near.body() == null ? 0 : near.body().entryClearance())) / 8);
        double cruise = (THRUST + CLIMB) * BOOST * scale / (1 - SPACE_DRAG);
        double limit = Math.min(Math.min(cruise, SPACE_TOP_SPEED), approach);
        if (turbo > 0) limit = Math.max(limit, Math.min(Math.min(approach, TURBO_TOP_SPEED), (near.aboveShell() - near.minClearance() * 0.8) / 15 * turbo));
        approachBound = limit >= approach - 1.0E-9 || near.aboveShell() < near.minClearance() * 2;
        return limit;
    }

    private void updateTurbo(boolean piloted) {
        Player pilot = getControllingPassenger() instanceof Player p ? p : null;
        boolean wants = piloted && inputBoost && inputForward > 0;
        Nearest near = nearest();
        boolean clear = near.clear();
        if (wants && clear) {
            if (turbo <= 0 && turboCharge < TURBO_COUNTDOWN) {
                if (turboCharge % 20 == 0) tell(pilot, Component.translatable("message.beyondthecosmos.turbo_countdown", 3 - turboCharge / 20));
                turboCharge++;
            } else {
                if (turbo <= 0) tell(pilot, Component.translatable("message.beyondthecosmos.turbo_engaged"));
                turboCharge = TURBO_COUNTDOWN;
                turbo = Math.min(1, turbo + TURBO_SPOOL);
            }
        } else {
            if (wants && !clear && (turboCharge > 0 || turbo > 0 || tickCount % 40 == 0))
                tell(pilot, Component.translatable("message.beyondthecosmos.turbo_too_close", near.body() == null ? "" :
                        Component.translatable("body.beyondthecosmos." + near.body().id())));
            else if (turbo > 0 && turboCharge == TURBO_COUNTDOWN) tell(pilot, Component.translatable("message.beyondthecosmos.turbo_disengaged"));
            turboCharge = 0;
            turbo = Math.max(0, turbo - TURBO_RELEASE);
        }
        if (Math.abs(entityData.get(TURBO) - turbo) > 1.0E-3 || (turbo == 0 && entityData.get(TURBO) != 0)) entityData.set(TURBO, (float) turbo);
    }
    private static void tell(@Nullable Player pilot, Component message) { if (pilot != null) pilot.displayClientMessage(message, true); }

    public float turboLevel() { return entityData.get(TURBO); }
    public double turbo() { return turbo; }
    public int turboCountdown() { return turboCharge; }

    private int hyperCharge, hyperCooldown, hyperFlash;
    private boolean hyperHeld;
    @Nullable private CelestialBody hyperBody;

    @Nullable public CelestialBody hyperdriveAim() {
        if (inAtmosphere() || getControllingPassenger() == null) return null;
        long time = level().getGameTime();
        Vec3 nose = nose();
        CelestialBody aimed = null;
        double best = HYPER_AIM;
        Vec3 place = truePlace(time);
        for (var body : CelestialBodies.ALL) {
            Vec3 to = body.center(time).subtract(place);
            double off = Math.acos(Math.clamp(nose.dot(to.normalize()), -1, 1)) - Math.atan(body.halfSize() / Math.max(1, to.length()));
            if (off < best) { best = off; aimed = body; }
        }
        return aimed;
    }
    public boolean hyperdriveInRange(CelestialBody target) {
        long time = level().getGameTime();
        return target.distanceToSurface(truePlace(time), time) > hyperMinDistance(target) && nearest().clear();
    }
    public static Vec3 hyperdriveArrival(CelestialBody target, Vec3 from, double time) {
        Vec3 center = target.center(time), direction = from.subtract(center).normalize();
        Vec3 body = target.toBodyDirection(direction, time);
        double surface = target.halfSize() / Math.max(Math.abs(body.x), Math.max(Math.abs(body.y), Math.abs(body.z)));
        double standoff = hyperStandoff(target), out = standoff, nearest = Double.MAX_VALUE;
        Vec3 at = center, kept = center;
        for (int i = 0; i < 40; i++) {
            at = center.add(direction.scale(surface + out));
            at = new Vec3(at.x, Math.clamp(at.y, -spaceCeiling() + 40, spaceCeiling() - 40), at.z);
            double off = standoff - target.distanceToSurface(at, time);
            if (Math.abs(off) < nearest) {
                nearest = Math.abs(off);
                kept = at;
            }
            if (Math.abs(off) < 1) break;
            out += off;
        }
        return kept;
    }
    public float hyperState() { return entityData.get(HYPER); }
    @Nullable public CelestialBody hyperdriveTarget() {
        int index = entityData.get(HYPER_TARGET);
        return index >= 0 && index < CelestialBodies.ALL.size() ? CelestialBodies.ALL.get(index) : null;
    }
    public static int hyperdriveJumps;
    public static double lastDropOut;

    private void updateHyperdrive(ServerLevel server) {
        Player pilot = getControllingPassenger() instanceof ServerPlayer p ? p : null;
        if (hyperFlash > 0) hyperFlash--;
        if (hyperCooldown > 0) hyperCooldown--;
        var target = pilot == null || flightComputer.active() ? null : hyperdriveAim();
        boolean holding = target != null && inputVertical > 0.5f;
        if (hyperCharge > 0 && (!holding || target != hyperBody)) {
            tell(pilot, Component.translatable("message.beyondthecosmos.hyperdrive_cancelled"));
            hyperCharge = 0;
        }
        if (holding && hyperCooldown > 0) {
            if (tickCount % 40 == 0) tell(pilot, Component.translatable("message.beyondthecosmos.hyperdrive_recharging", (hyperCooldown + 19) / 20));
        } else if (holding && !hyperdriveInRange(target)) {
            if (tickCount % 40 == 0) tell(pilot, Component.translatable("message.beyondthecosmos.hyperdrive_too_close", bodyName(nearest().clear() ? target : nearest().body())));
        } else if (holding) {
            hyperBody = target;
            long time = server.getGameTime();
            double then = time + Math.max(0, HYPER_COUNTDOWN - hyperCharge);
            Vec3 arrival = SpaceFrame.of(target).toLocal(hyperdriveArrival(target, truePlace(time), then), then);
            if (hyperCharge % 10 == 0) SpaceTravel.prewarm(server, arrival);
            if (hyperCharge < HYPER_COUNTDOWN && hyperCharge % 20 == 0)
                tell(pilot, Component.translatable("message.beyondthecosmos.hyperdrive_countdown", bodyName(target), 5 - hyperCharge / 20));
            hyperCharge++;
            if (hyperCharge >= HYPER_COUNTDOWN) {
                if (server.isPositionEntityTicking(BlockPos.containing(SpaceFrame.of(target).toLocal(hyperdriveArrival(target, truePlace(time), time), time)))) jump(server, target);
                else if (hyperCharge > HYPER_COUNTDOWN + HYPER_WAIT) {
                    tell(pilot, Component.translatable("message.beyondthecosmos.hyperdrive_no_lock"));
                    hyperCharge = 0;
                }
            }
        }
        float state = hyperFlash > 0 ? 1 + hyperFlash / (float) HYPER_FLASH : hyperCooldown > 0 ? -hyperCooldown / (float) HYPER_COOLDOWN
                : Math.min(1, hyperCharge / (float) HYPER_COUNTDOWN);
        if (Math.abs(entityData.get(HYPER) - state) > 1.0E-3) entityData.set(HYPER, state);
        int index = hyperBody == null || (hyperCharge == 0 && hyperFlash == 0) ? -1 : CelestialBodies.ALL.indexOf(hyperBody);
        if (entityData.get(HYPER_TARGET) != index) entityData.set(HYPER_TARGET, index);
    }

    private void jump(ServerLevel server, CelestialBody target) {
        long time = server.getGameTime();
        var slot = SpaceFrame.of(target);
        Vec3 from = truePlace(time), arrival = hyperdriveArrival(target, from, time), there = slot.toLocal(arrival, time);
        Player pilot = getControllingPassenger() instanceof Player p ? p : null;
        hyperCharge = 0; hyperCooldown = HYPER_COOLDOWN; hyperFlash = HYPER_FLASH;
        turbo = 0; turboCharge = 0;
        entityData.set(HYPER, 2f);
        var changes = entityData.packDirty();
        if (changes != null) server.getChunkSource().broadcast(this, new ClientboundSetEntityDataPacket(getId(), changes));
        teleportTo(there.x, there.y, there.z);
        Vec3 look = target.center(time).subtract(arrival).normalize();
        setAttitude(level((float) Math.toDegrees(Math.atan2(-look.x, look.z))).rotateX(Math.asin(Math.clamp(look.y, -1, 1))));
        setDeltaMovement(slot.localMotion(target.orbitalVelocity(time), time));
        if (pilot instanceof ServerPlayer player && player.getVehicle() == this)
            player.connection.send(new ClientboundMoveVehiclePacket(this));
        hyperdriveJumps++;
        tell(pilot, Component.translatable("message.beyondthecosmos.hyperdrive_arrived", bodyName(target)));
        Vec3 landed = truePlace(time);
        lastDropOut = target.distanceToSurface(landed, time);
        diagnostic("Pathfinder hyperdrive jump to {}: from {} to {}, {} blocks, clearance {}", target.id(), from, landed,
                from.distanceTo(landed), target.distanceToSurface(landed, time));
    }
    private static Component bodyName(@Nullable CelestialBody body) {
        return body == null ? Component.empty() : Component.translatable("body.beyondthecosmos." + body.id());
    }

    private void travel() {
        if (!(level() instanceof ServerLevel level) || !CosmosConfig.AUTOMATIC_TRAVEL.get() || SpaceTravel.coolingDown(this)
                || PlanetShape.pending()) return;
        long time = level.getGameTime();
        var surface = CelestialBodies.forSurface(level.dimension());
        if (surface.isPresent()) {
            var body = surface.get();
            if (getY() >= body.exitAltitude() - 256) prepareLaunch(level, body, time);
            if (getY() >= body.exitAltitude()) {
                var launched = CraftTravel.launch(this, body);
                if (launched == null) crossingWait++;
                else diagnostic("Pathfinder launched from {} at {} after waiting {} ticks: space clearance {} (launch {}, entry {}), velocity {}", body.id(), position(),
                        crossingWait, body.distanceToSurface(SpaceFrame.toTrue(launched.position(), time), time), body.launchClearance(), body.entryClearance(), launched.getDeltaMovement());
            }
        } else if (level.dimension().equals(CelestialBodies.SPACE)) {
            Vec3 place = truePlace(time);
            for (var body : CelestialBodies.ALL) {
                double distance = body.distanceToSurface(place, time);
                if (distance < body.entryClearance() + 400) prepareArrival(level, body, distance, time);
                if (distance <= body.entryClearance()) {
                    if (CraftTravel.land(this, body) == null) crossingWait++;
                    else diagnostic("Pathfinder landed on {} after waiting {} ticks: clearance {} (entry {}), velocity {}",
                            body.id(), crossingWait, distance, body.entryClearance(), getDeltaMovement());
                    return;
                }
            }
        }
    }

    @Override public void lerpTo(double x, double y, double z, float yRot, float xRot, int steps) {
        lerpX = x; lerpY = y; lerpZ = z; lerpSteps = 3;
    }
    @Override public double lerpTargetX() { return lerpSteps > 0 ? lerpX : getX(); }
    @Override public double lerpTargetY() { return lerpSteps > 0 ? lerpY : getY(); }
    @Override public double lerpTargetZ() { return lerpSteps > 0 ? lerpZ : getZ(); }

    @Override public boolean isControlledByLocalInstance() {
        if (getControllingPassenger() instanceof Player pilot)
            return level().isClientSide ? pilot.isLocalPlayer() : !(pilot instanceof ServerPlayer);
        return !level().isClientSide;
    }

    private boolean canEnter(Vec3 target) {
        var pos = BlockPos.containing(target);
        if (level() instanceof ServerLevel server) return ready(server, pos);
        if (readyMap == null || !PathfinderReady.isFresh(readyMapReceivedAt, System.nanoTime())) {
            clientBlocked(readyMap == null ? "no ready map" : "ready map " + (System.nanoTime() - readyMapReceivedAt) / 1_000_000 + " ms old");
            return false;
        }
        boolean allowed = inAtmosphere() ? readyMap.allowsHull(getBoundingBox().move(target.subtract(position())), level().getChunkSource()::hasChunk)
                : readyMap.allowsMove(pos.getX() >> 4, pos.getZ() >> 4,
                getBoundingBox().move(target.subtract(position())), level().getChunkSource()::hasChunk);
        if (!allowed) clientBlocked("origin "+(pos.getX()>>4)+","+(pos.getZ()>>4)
                +" permitted="+readyMap.allows(pos.getX()>>4,pos.getZ()>>4)+"; whole hull data required");
        return allowed;
    }
    private long clientBlockedLog;
    private void clientBlocked(String why) {
        long now = System.nanoTime();
        if (now - clientBlockedLog < 1_000_000_000L) return;
        clientBlockedLog = now;
        diagnostic("Pathfinder blocked on the pilot's side: {} (at {})", why, position());
    }

    private Vec3 truePlace(double time) { return inAtmosphere() ? position() : SpaceFrame.toTrue(position(), time); }
    private Vec3 carry() {
        long time = level().getGameTime();
        Vec3 place = truePlace(time), carry = Vec3.ZERO;
        double weight = 0;
        for (var body : CelestialBodies.ALL) {
            carry = carry.add(body.carryVelocity(place, time));
            weight += body.carryWeight(place, time);
        }
        return inAtmosphere() ? carry : SpaceFrame.localCarry(carry, weight, position(), time);
    }
    private Vec3 orbitMotion(double time) { return SpaceFrame.localMotion(orbit.motion(truePlace(time), time), position(), time); }
    private Vec3 frameMotion() { return orbit != null ? orbitMotion(level().getGameTime()) : carry(); }

    @Nullable private PathfinderOrbit orbit;
    private int handsOff;

    private Vec3 updateOrbit(boolean free, Vec3 velocity) {
        long time = level().getGameTime();
        handsOff = free ? handsOff + 1 : 0;
        Vec3 place = truePlace(time);
        if (orbit != null && (!free || !orbit.holds(place, time))) {
            if (free) {
                handsOff = 0;
                if (orbit.atEdge(place, time) && getControllingPassenger() instanceof Player pilot)
                    tell(pilot, Component.translatable("message.beyondthecosmos.orbit_edge"));
            }
            velocity = velocity.add(orbitMotion(time)).subtract(carry());
            setOrbit(null);
        } else if (orbit == null && handsOff >= PathfinderOrbit.SETTLE) {
            var start = PathfinderOrbit.start(place, time);
            if (start != null) {
                velocity = velocity.add(carry()).subtract(SpaceFrame.localMotion(start.motion(place, time), position(), time));
                setOrbit(start);
            }
        }
        return velocity;
    }
    private void setOrbit(@Nullable PathfinderOrbit next) {
        orbit = next;
        if (level().isClientSide) return;
        CompoundTag tag = new CompoundTag();
        if (next != null) {
            tag.putInt("Body", CelestialBodies.ALL.indexOf(next.body()));
            tag.putDouble("NX", next.normal().x); tag.putDouble("NY", next.normal().y); tag.putDouble("NZ", next.normal().z);
        }
        if (!tag.equals(entityData.get(ORBIT))) entityData.set(ORBIT, tag);
    }
    @Nullable public PathfinderOrbit orbit() {
        if (!level().isClientSide || isControlledByLocalInstance()) return orbit;
        CompoundTag tag = entityData.get(ORBIT);
        int index = tag.contains("Body") ? tag.getInt("Body") : -1;
        if (index < 0 || index >= CelestialBodies.ALL.size()) return null;
        return new PathfinderOrbit(CelestialBodies.ALL.get(index), new Vec3(tag.getDouble("NX"), tag.getDouble("NY"), tag.getDouble("NZ")));
    }

    public void acceptPilotState(Player sender, int epoch, Quaterniond reported, Vec3 velocity, int orbitBody, Vec3 orbitNormal) {
        acceptPilotState(sender, epoch, reported, velocity);
        if (sender != getControllingPassenger() || level().isClientSide || epoch != epoch()) return;
        boolean valid = !inAtmosphere() && orbitBody >= 0 && orbitBody < CelestialBodies.ALL.size()
                && Double.isFinite(orbitNormal.lengthSqr()) && Math.abs(orbitNormal.length() - 1) < 0.01;
        setOrbit(valid ? new PathfinderOrbit(CelestialBodies.ALL.get(orbitBody), orbitNormal.normalize()) : null);
    }
    public void acceptPilotState(Player sender, int epoch, Quaterniond reported, Vec3 velocity) {
        if (sender != getControllingPassenger() || level().isClientSide) return;
        if (epoch != epoch()) {
            if (tickCount - lastRefusalLog >= 20) {
                lastRefusalLog = tickCount;
                diagnostic("Pathfinder pilot report for epoch {} ignored; craft epoch {}", epoch, epoch());
            }
            return;
        }
        placedAt = null;
        if (Double.isFinite(reported.lengthSquared()) && reported.lengthSquared() > 0.5) {
            var nextAttitude=new Quaterniond(reported).normalize();
            flightRotationStep.set(attitude()).conjugate().mul(nextAttitude).normalize();
            if (flightRotationStep.w<0) flightRotationStep.set(-flightRotationStep.x,-flightRotationStep.y,-flightRotationStep.z,-flightRotationStep.w);
            if (flightRotationStep.angle()>Math.toRadians(20)) flightRotationStep.identity();
            attitude = nextAttitude;
            float yaw = continuous(heading(attitude, getYRot()));
            setYRot(yaw); appliedYaw = yaw;
            entityData.set(ATTITUDE, new Quaternionf(attitude));
        }
        if (Double.isFinite(velocity.lengthSqr())) {
            double speed = velocity.length();
            setDeltaMovement(speed > TURBO_TOP_SPEED * 2 ? velocity.scale(TURBO_TOP_SPEED * 2 / speed) : velocity);
        }
        setBoundingBox(makeBoundingBox());
    }

    @Override public void absMoveTo(double x, double y, double z, float yRot, float xRot) {
        if (level().isClientSide && isControlledByLocalInstance() && position().distanceToSqr(x,y,z) > 1.0E-6)
            clientPositionCorrections++;
        if (refusesPilotMove(new Vec3(x, y, z))) return;
        if (!level().isClientSide) { yRot = getYRot(); xRot = getXRot(); }
        super.absMoveTo(x, y, z, yRot, xRot);
        if (!level().isClientSide) {
            pilotMovedTime = level().getGameTime();
            setBoundingBox(makeBoundingBox());
            for (Entity rider : getPassengers()) positionRider(rider);
        }
    }

    @Override public void move(MoverType type, Vec3 delta) {
        if (type == MoverType.PLAYER && refusesPilotMove(position().add(delta))) return;
        super.move(type, delta);
    }

    private boolean refusesPilotMove(Vec3 target) {
        if (!(level() instanceof ServerLevel server) || !(getControllingPassenger() instanceof ServerPlayer)) return false;
        double reach = 32 + 4 * getDeltaMovement().length();
        long sincePlaced = server.getGameTime() - placedTime;
        boolean stale = target.distanceToSqr(position()) > reach * reach
                || (placedAt != null && sincePlaced < 20 && target.distanceTo(placedAt) > 4 + sincePlaced);
        boolean refused = stale || !ready(server, BlockPos.containing(target));
        if (refused) {
            refusedMoves++;
            if (tickCount - lastRefusalLog >= 20) {
                lastRefusalLog = tickCount;
                var pos = BlockPos.containing(target);
                int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
                var pilot = (ServerPlayer) getControllingPassenger();
                diagnostic("Pathfinder refused pilot move to {} from {}: stale={} ticking={} loaded={} entitiesLoaded={} tracked={} pending={} epoch={}",
                        target, position(), stale, server.isPositionEntityTicking(pos), server.getChunkSource().getChunkNow(cx, cz) != null,
                        server.areEntitiesLoaded(ChunkPos.asLong(cx, cz)), pilot.getChunkTrackingView().contains(cx, cz),
                        pilot.connection.chunkSender.isPending(ChunkPos.asLong(cx, cz)), epoch());
            }
        }
        return refused;
    }
    private int lastRefusalLog = -100;
    public static int refusedMoves;
    public static int clientPositionCorrections, clientStreamLimitedTicks, clientStreamStoppedTicks, crewTrackingHolds;
    private static void diagnostic(String message, Object... arguments) {
        BeyondTheCosmos.LOGGER.debug(message, arguments);
        if (Boolean.getBoolean("beyondthecosmos.stallwatch"))
            System.out.println("DIAG " + MessageFormatter.arrayFormat(message, arguments).getMessage());
    }

    @Nullable private PathfinderReady readyMap;
    private long readyMapReceivedAt;
    void acceptReadyMap(PathfinderReady map) { readyMap = map; readyMapReceivedAt = System.nanoTime(); }

    private void sendReadyMap(ServerLevel server, ServerPlayer pilot) {
        int cx = SectionPos.blockToSectionCoord(getBlockX()), cz = SectionPos.blockToSectionCoord(getBlockZ());
        long low = 0, high = 0;
        for (int dz = -PathfinderReady.RADIUS; dz <= PathfinderReady.RADIUS; dz++) for (int dx = -PathfinderReady.RADIUS; dx <= PathfinderReady.RADIUS; dx++) {
            if (!ready(server, new BlockPos((cx+dx)<<4,getBlockY(),(cz+dz)<<4))) continue;
            int bit = PathfinderReady.bit(dx, dz);
            if (bit < 64) low |= 1L << bit; else high |= 1L << (bit - 64);
        }
        PacketDistributor.sendToPlayer(pilot, new PathfinderReady(getId(), cx, cz, low, high));
    }
    private final Map<UUID,Set<Long>> flightSent=new HashMap<>();
    public void markFlightChunk(ServerPlayer player,ChunkPos chunk,boolean sent) {
        if (inAtmosphere() || player.level()!=level()) return;
        if (sent) flightSent.computeIfAbsent(player.getUUID(),id->new HashSet<>()).add(chunk.toLong());
        else { var known=flightSent.get(player.getUUID()); if(known!=null) known.remove(chunk.toLong()); }
    }
    private final Map<Long, Long> corridor = new HashMap<>();
    private int hiddenTicks;
    @Nullable private Vec3 pendingTeleport;
    public void recoverIfHidden(ServerPlayer rider) {
        if (!(level() instanceof ServerLevel server) || isRemoved()) return;
        if (server.getEntity(getUUID()) == this) { hiddenTicks = 0; return; }
        if (++hiddenTicks % 10 != 1) return;
        var chunk = new ChunkPos(blockPosition());
        server.getChunkSource().addRegionTicket(FLIGHT_TICKET, chunk, 2, chunk);
        for (Entity passenger : getPassengers()) {
            positionRider(passenger);
            if (passenger instanceof ServerPlayer player) server.getChunkSource().move(player);
        }
        if (hiddenTicks == 1) diagnostic("Pathfinder {} waiting for its crew's chunk at {}", getUUID(), position());
    }

    public void shiftedBetweenSlots(Vec3 by) {
        shiftBy = by;
        shiftedAt = level().getGameTime();
        setPos(getX() + by.x, getY() + by.y, getZ() + by.z);
        xo += by.x; yo += by.y; zo += by.z;
        xOld += by.x; yOld += by.y; zOld += by.z;
        if (pendingTeleport != null) pendingTeleport = pendingTeleport.add(by);
        setBoundingBox(makeBoundingBox());
        if (level() instanceof ServerLevel server) {
            for (Entity rider : getPassengers()) {
                positionRider(rider);
                if (rider instanceof ServerPlayer player) server.getChunkSource().move(player);
            }
            if (getControllingPassenger() instanceof ServerPlayer pilot) sendReadyMap(server, pilot);
        }
        slotMoves++;
    }
    public static int slotMoves, reportsFromBeforeMoves;
    @Nullable private Vec3 shiftBy;
    private long shiftedAt;
    public boolean fromBeforeShift(double x, double y, double z) {
        if (shiftBy == null || level().getGameTime() - shiftedAt > 100) return false;
        Vec3 at = new Vec3(x, y, z);
        if (at.add(shiftBy).distanceToSqr(position()) >= at.distanceToSqr(position())) return false;
        reportsFromBeforeMoves++;
        return true;
    }

    @Override public void teleportTo(double x, double y, double z) {
        if (!inAtmosphere()) y = Math.clamp(y, -spaceCeiling(), spaceCeiling());
        pendingTeleport = null;
        if (level() instanceof ServerLevel server && getControllingPassenger() instanceof ServerPlayer
                && position().distanceToSqr(x, y, z) > 64 * 64) {
            Vec3 destination = new Vec3(x, y, z);
            SpaceTravel.prewarm(server, destination);
            if (!server.isPositionEntityTicking(BlockPos.containing(destination))) {
                pendingTeleport = destination;
                return;
            }
            UUID pilot = pilotId();
            changeDimension(new DimensionTransition(server, new Vec3(x, y, z), getDeltaMovement(),
                    getYRot(), getXRot(), DimensionTransition.DO_NOTHING));
            restorePilot(pilot);
            for (Entity rider : getPassengers()) positionRider(rider);
            hold();
            return;
        }
        super.teleportTo(x, y, z);
        hold();
        if (getControllingPassenger() instanceof ServerPlayer pilot)
            pilot.connection.send(new ClientboundMoveVehiclePacket(this));
    }

    @Override protected AABB makeBoundingBox() {
        if (attitude == null) {
            double angle = Math.toRadians(getYRot());
            double x = (Math.abs(Math.cos(angle)) * WIDTH + Math.abs(Math.sin(angle)) * LENGTH) / 2;
            double z = (Math.abs(Math.sin(angle)) * WIDTH + Math.abs(Math.cos(angle)) * LENGTH) / 2;
            return new AABB(getX() - x, getY(), getZ() - z, getX() + x, getY() + HEIGHT, getZ() + z);
        }
        Quaterniond rotation = attitude();
        double minX = Double.MAX_VALUE, minY = Double.MAX_VALUE, minZ = Double.MAX_VALUE;
        double maxX = -Double.MAX_VALUE, maxY = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        for (int corner = 0; corner < 8; corner++) {
            Vector3d v = rotation.transform(new Vector3d((corner & 1) == 0 ? -WIDTH / 2 : WIDTH / 2,
                    (corner & 2) == 0 ? 0 : HEIGHT, (corner & 4) == 0 ? -LENGTH / 2 : LENGTH / 2));
            minX = Math.min(minX, v.x); minY = Math.min(minY, v.y); minZ = Math.min(minZ, v.z);
            maxX = Math.max(maxX, v.x); maxY = Math.max(maxY, v.y); maxZ = Math.max(maxZ, v.z);
        }
        return new AABB(getX() + snap(minX), getY() + snap(minY), getZ() + snap(minZ),
                getX() + snap(maxX), getY() + snap(maxY), getZ() + snap(maxZ));
    }
    private static double snap(double value) { return Math.abs(value - Math.rint(value * 16) / 16) < 1.0E-9 ? Math.rint(value * 16) / 16 : value; }

    @Override public boolean isPickable() { return !isRemoved(); }
    @Override public boolean isPushable() { return false; }
    @Override public ItemStack getPickResult() { return SpacecraftContent.PATHFINDER_ITEM.toStack(); }

    @Override public boolean hurt(DamageSource source, float amount) {
        if (source.getEntity() instanceof Player player && player.getAbilities().instabuild) {
            if (!level().isClientSide) { ejectPassengers(); discard(); }
            return true;
        }
        return false;
    }
}
