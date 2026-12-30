package com.beyondthecosmos.client.space;

import com.beyondthecosmos.BeyondTheCosmos;
import com.beyondthecosmos.client.rocketry.RocketControlClient;
import com.beyondthecosmos.client.space.sable.PilotHold;
import com.beyondthecosmos.client.space.sable.SableCrew;
import com.beyondthecosmos.client.space.sable.SableEva;
import com.beyondthecosmos.client.space.sable.SableGravity;
import com.beyondthecosmos.client.spacecraft.PathfinderControls;
import com.beyondthecosmos.client.suit.SuitFlight;
import com.beyondthecosmos.space.Atmosphere;
import com.beyondthecosmos.space.BeltSurfaces;
import com.beyondthecosmos.space.CelestialBodies;
import com.beyondthecosmos.space.OtherFlight;
import com.beyondthecosmos.space.RockPull;
import com.beyondthecosmos.space.SpaceEnvironment;
import com.beyondthecosmos.space.SpaceFrame;
import com.beyondthecosmos.space.TravelPose;
import com.beyondthecosmos.suit.Suit;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import org.jetbrains.annotations.Nullable;

/** Creative/spectator flight in space, plus riding along with the turning surface below. */
@EventBusSubscriber(modid = BeyondTheCosmos.MOD_ID, value = Dist.CLIENT)
public final class SpaceCarry {
    private static Vec3 flight = Vec3.ZERO, expected;
    private static float forward, strafe;
    private static boolean up, down, sprint;
    private static ResourceKey<Level> dimension;
    private static boolean wasPassenger;

    public static Vec3 velocity() { return flight; }
    public static Vec3 drift() { return drift; }
    public static boolean falling() { return lastFalling; }

    private static boolean active(Minecraft game) {
        return game.level != null && game.player != null && !game.player.isPassenger()
                && game.level.dimension().equals(CelestialBodies.SPACE) && flies(game.player);
    }
    public static boolean flies(Player player) {
        return player.getAbilities().flying || RocketControlClient.panel() == null
                && OtherFlight.flown(player);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST) public static void input(MovementInputUpdateEvent event) {
        var game = Minecraft.getInstance();
        if (event.getEntity() != game.player) return;
        if (!active(game)) {
            jumpWas = game.options.keyJump.isDown();
            jumpPressedAt = -100;
            return;
        }
        var input = event.getInput();
        boolean jump = input.jumping;
        if (jump && !jumpWas && game.player.getAbilities().flying && RocketControlClient.panel() == null) {
            if (game.player.tickCount - jumpPressedAt <= 7) {
                jumpPressedAt = -100;
                jumpWas = true;
                game.player.getAbilities().flying = false;
                game.player.onUpdateAbilities();
                forward = strafe = 0; up = down = false;
                input.forwardImpulse = 0; input.leftImpulse = 0; input.jumping = false; input.shiftKeyDown = false;
                return;
            }
            jumpPressedAt = game.player.tickCount;
        }
        jumpWas = jump;
        boolean controls = RocketControlClient.panel() != null;
        forward = controls ? 0 : input.forwardImpulse; strafe = controls ? 0 : input.leftImpulse; up = jump && !controls; down = input.shiftKeyDown && !controls;
        sprint = game.player.isSprinting() || game.options.keySprint.isDown();
        input.forwardImpulse = 0; input.leftImpulse = 0; input.jumping = false; input.shiftKeyDown = false;
    }
    private static int jumpPressedAt = -100;
    private static boolean jumpWas;

    private static Vec3 lastMotion = Vec3.ZERO, lastPosition = Vec3.ZERO;
    @Nullable private static Vec3 carried, carriedFalling;
    private static ResourceKey<Level> lastWorld;
    private static Vec3 drift = Vec3.ZERO;
    private static boolean lastFalling;
    private static int offCraft = 1000;
    private static Vec3 lastDrift = Vec3.ZERO;
    private static boolean wasFlying;

    @SubscribeEvent public static void crossing(ClientTickEvent.Pre event) {
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null) return;
        var player = game.player;
        var world = game.level.dimension();
        if (sable() && world.equals(CelestialBodies.SPACE)) {
            SableCrew.noteHold(player);
            SableEva.noteTracking(player);
        }
        if (sable()) PilotHold.note(player);
        boolean jump = jumpedAt != 0 && System.nanoTime() - jumpedAt < JUMP_WAIT;
        if (lastWorld != null && !world.equals(lastWorld) && jump) {
            jumpedAt = 0;
            carried = carriedFalling = null;
            player.setDeltaMovement(Vec3.ZERO);
            lastWorld = world;
            return;
        }
        if (lastWorld != null && !world.equals(lastWorld) && !player.isPassenger() && !aboardCraft(player)) {
            double time = game.level.getGameTime();
            var left = CelestialBodies.forSurface(lastWorld);
            var reached = CelestialBodies.forSurface(world);
            if (world.equals(CelestialBodies.SPACE) && left.isPresent()) {
                var body = left.get();
                Vec3 at = body.spacePosition(lastPosition, time);
                carried = body.frameAt(lastPosition.x, lastPosition.z, time).toSpace(body.surfaceToSpaceMotion(lastMotion, at, time));
                carriedFalling = SpaceFrame.of(body).localMotion(carried.add(body.pointVelocity(at, time)), time);
                player.setDeltaMovement(Vec3.ZERO);
            } else if (lastWorld.equals(CelestialBodies.SPACE) && reached.isPresent()) {
                var body = reached.get();
                Vec3 motion = lastFalling ? SpaceFrame.trueMotion(lastDrift, lastPosition, time)
                        .subtract(body.pointVelocity(SpaceFrame.toTrue(lastPosition, time), time)) : lastMotion;
                player.setDeltaMovement(body.spaceToSurfaceMotion(body.frameAt(player.getX(), player.getZ(), time).toSurface(motion),
                        body.spacePosition(player.position(), time), time));
            }
        }
        lastWorld = world;
    }

    private static long placeTick;
    private static boolean placeKnown;
    private static Vec3 follow = Vec3.ZERO;
    private static final long MOST_FOLLOWED = 400;
    public static int clockChangesFollowed;
    public static long clockTicksFollowed;

    static void shifted(Vec3 by, Vec3 dv) {
        if (expected != null) expected = expected.add(by);
        lastPosition = lastPosition.add(by);
        if (dv.lengthSqr() > 0) {
            drift = drift.add(dv);
            lastDrift = lastDrift.add(dv);
            var player = Minecraft.getInstance().player;
            if (player != null && !flies(player)) follow = follow.add(dv);
        }
    }

    @Nullable private static Vec3 arrivalPlace;
    private static long arrivalTick, arrivalTold;
    public static void expect(TravelPose pose) {
        boolean inSpace = pose.tick() != TravelPose.NO_TICK && pose.dimension().equals(CelestialBodies.SPACE.location());
        arrivalPlace = inSpace ? pose.position() : null;
        arrivalTick = pose.tick();
        arrivalTold = System.nanoTime();
    }

    private static long jumpedAt;
    private static final long JUMP_WAIT = 10_000_000_000L;
    public static void jumped() { jumpedAt = System.nanoTime(); }

    @Nullable private static Vec3 courseAt, courseMotion;
    private static long courseTold;
    private static final long COURSE_WAIT = 10_000_000_000L;
    public static volatile int courses;
    public static void course(Vec3 place, Vec3 motion) {
        courseAt = place;
        courseMotion = motion;
        courseTold = System.nanoTime();
    }
    static void arrivedFor(Vec3 place, long tick) {
        arrivalPlace = place;
        arrivalTick = tick;
        arrivalTold = System.nanoTime();
    }
    @Nullable static Vec3 arrivalAt(LocalPlayer player, Vec3 place, long tick) {
        if (arrivalPlace == null || !place.equals(arrivalPlace) || System.nanoTime() - arrivalTold > 10_000_000_000L
                || !flies(player) || Math.abs(tick - arrivalTick) > MOST_FOLLOWED) return null;
        return place.add(carryAt(place, arrivalTick).scale(tick - arrivalTick));
    }
    private static void takeArrival(LocalPlayer player, boolean first) {
        if (arrivalPlace == null) return;
        if (System.nanoTime() - arrivalTold > 10_000_000_000L) { arrivalPlace = null; return; }
        Vec3 at = player.position();
        if (placeKnown && at.equals(expected)) return;
        if (first ? at.distanceToSqr(arrivalPlace) > 1 : !at.equals(arrivalPlace)) return;
        if (PathfinderControls.ridingAlong() || aboardCraft(player)) return;
        expected = at;
        placeTick = arrivalTick;
        placeKnown = true;
        follow = flies(player) ? carryAt(at, arrivalTick) : drift;
    }

    private static Vec3 carryAt(Vec3 position, double time) { return SpaceFrame.carryAt(position, time); }

    public static long placeTick(ClientLevel level) {
        return placeKnown && level.dimension().equals(CelestialBodies.SPACE) && level.dimension().equals(dimension) ? placeTick : level.getGameTime() + 1;
    }

    private static boolean followClock(long ahead) {
        var game = Minecraft.getInstance();
        var level = game.level;
        var player = game.player;
        if (!placeKnown || level == null || player == null || !level.dimension().equals(CelestialBodies.SPACE) || !level.dimension().equals(dimension)) return false;
        long moved = level.getGameTime() + ahead - placeTick;
        if (moved == 0) return false;
        if (player.isPassenger() || expected == null || !player.position().equals(expected) || Math.abs(moved) > MOST_FOLLOWED) { placeKnown = false; return false; }
        Vec3 shift = follow.scale(moved);
        player.setPos(player.position().add(shift));
        player.xo += shift.x; player.yo += shift.y; player.zo += shift.z;
        player.xOld += shift.x; player.yOld += shift.y; player.zOld += shift.z;
        expected = player.position();
        placeTick += moved;
        clockChangesFollowed++;
        clockTicksFollowed += Math.abs(moved);
        return true;
    }
    @SubscribeEvent(priority = EventPriority.LOW) public static void followClock(ClientTickEvent.Pre event) { if (followClock(1)) OwnPlaceTeller.tell(); }
    @SubscribeEvent(priority = EventPriority.LOW) public static void followClock(RenderFrameEvent.Pre event) { if (followClock(1)) OwnPlaceTeller.tell(); }

    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null || game.isPaused()) return;
        var player = game.player;
        boolean arrived = !game.level.dimension().equals(dimension);
        if (arrived) {
            dimension = game.level.dimension();
            flight = !dimension.equals(CelestialBodies.SPACE) ? Vec3.ZERO : carried != null ? carried : player.getDeltaMovement();
            drift = !dimension.equals(CelestialBodies.SPACE) ? Vec3.ZERO : carriedFalling != null ? carriedFalling : player.getDeltaMovement();
            carried = null;
            carriedFalling = null;
            expected = null;
            placeKnown = false;
            floatingOff = false;
        }
        boolean outOfSeat = wasPassenger && !player.isPassenger();
        if (outOfSeat) flight = Vec3.ZERO;
        wasPassenger = player.isPassenger();
        if (player.isPassenger() || !dimension.equals(CelestialBodies.SPACE)) {
            placeKnown = false;
            floatingOff = false;
            if (sable()) {
                SableCrew.letGo();
                SableCrew.carriedFar(player);
                if (!dimension.equals(CelestialBodies.SPACE)) PilotHold.tick(player);
            }
            seatCraft = player.isPassenger() && sable() ? SableCrew.craftAboard(player) : null;
            seatTop = seatCraft != null ? SableCrew.seatTop(player, seatCraft) : null;
            wasFlying = flies(player);
            return;
        }
        if (outOfSeat && !arrived && sable()) {
            Vec3 goes = SableCrew.outOfSeat(player, seatCraft, seatTop);
            if (goes != null) {
                drift = goes;
                expected = null;
            }
        }
        seatCraft = null;
        seatTop = null;
        takeArrival(player, arrived);
        followClock(0);
        boolean eva = Suit.pack(player);
        boolean flying = flies(player);
        if (eva || flying || !sable()) floatingOff = false;
        boolean carriedByCraft = PathfinderControls.ridingAlong()
                || ((eva || floatingOff) && sable() ? SableCrew.carried(player) : aboardCraft(player));
        boolean keptByCraft = false;
        if (sable() && !carriedByCraft && !flying) {
            if (expected != null && (eva || floatingOff || offCraft == 0 || wasFlying) && !player.position().equals(expected)
                    && !RockPull.over(expected)
                    && SableEva.carriedAlong(player, expected, player.position())) player.setPos(expected);
            Vec3 sables = SableCrew.offCraft(player);
            if (wasFlying && !arrived) drift = drift.add(sables);
        }
        wasFlying = flying;
        if (expected != null && player.position().distanceToSqr(expected) > 4 + drift.lengthSqr()) {
            flight = drift = Vec3.ZERO;
            jumpedAt = 0;
        }
        if (courseAt != null && courseMotion != null) {
            if (System.nanoTime() - courseTold > COURSE_WAIT) courseAt = courseMotion = null;
            else if (player.position().distanceToSqr(courseAt) < 16 * 16) {
                flight = Vec3.ZERO;
                drift = courseMotion;
                courseAt = courseMotion = null;
                courses++;
                if (sable()) SableCrew.letGo();
            }
        }
        double time = game.level.getGameTime();
        Vec3 position = player.position(), carry = Vec3.ZERO;
        Vec3 place = SpaceFrame.toTrue(position, time);
        offCraft = carriedByCraft ? 0 : Math.min(offCraft + 1, 1000);
        if (!carriedByCraft && flying) carry = carryAt(position, time);
        if (flying) {
            float base = player.getAbilities().getFlyingSpeed(), speed = base * (sprint ? 2 : 1);
            Vec3 upward = localUp(position, time);
            double sink = down ? SpaceEnvironment.sinkSpeed(place, time, base) : base;
            double vertical = flight.dot(upward) + (up ? base * 3 : 0) - (down ? sink * 3 : 0);
            double length = Math.sqrt(forward * forward + strafe * strafe);
            double scale = length > 1 ? speed * 0.98 / length : speed * 0.98;
            double yaw = Math.toRadians(player.getYRot());
            Vec3 look = player.getLookAngle(), ahead = look.subtract(upward.scale(look.dot(upward)));
            if (ahead.lengthSqr() < 1.0E-8) ahead = new Vec3(-Math.sin(yaw), 0, Math.cos(yaw)).subtract(upward.scale(-Math.sin(yaw) * upward.x + Math.cos(yaw) * upward.z));
            ahead = ahead.lengthSqr() < 1.0E-8 ? Vec3.ZERO : ahead.normalize();
            Vec3 left = upward.cross(ahead);
            Vec3 across = flight.subtract(upward.scale(flight.dot(upward))).add(ahead.scale(forward * scale)).add(left.scale(strafe * scale));
            flight = across.add(upward.scale(vertical));
            player.setDeltaMovement(Vec3.ZERO);
            player.setPos(position.add(BeltSurfaces.held(position, flight.add(carry), time)));
            flight = across.scale(0.91).add(upward.scale(vertical * 0.6));
            forward = strafe = 0; up = down = false;
            drift = flight.add(carry);
        } else if (carriedByCraft) {
            flight = Vec3.ZERO;
            overRock = false;
            if (expected != null) drift = position.subtract(expected);
        } else if (RockPull.over(position)) {
            flight = Vec3.ZERO;
            if (!overRock) player.setDeltaMovement(drift);
            overRock = true;
            drift = player.getDeltaMovement();
        } else {
            flight = Vec3.ZERO;
            if (overRock) {
                overRock = false;
                drift = player.getDeltaMovement();
            }
            Vec3 pull = SpaceFrame.gravity(position, drift.scale(20), time).scale(1 / 400.0);
            drift = drift.add(pull);
            drift = drift.add(SuitFlight.push(player, position, drift, time));
            if (offCraft > 40) drift = Atmosphere.dragged(dimension, position, drift, time, Atmosphere.PLAYER);
            drift = BeltSurfaces.held(position, drift, time);
            player.setDeltaMovement(Vec3.ZERO);
            Vec3[] byCraft = (eva || floatingOff) && sable() ? SableEva.move(player, position, drift, pull) : null;
            if (byCraft != null) drift = byCraft[1];
            else floatingOff = false;
            keptByCraft = byCraft != null;
            player.setPos(byCraft != null ? byCraft[0] : position.add(drift));
        }
        if (sable()) SableCrew.holdToDeck(player);
        boolean onDeck = sable() && SableCrew.onDeck();
        boolean steppedOff = !onDeck && sable() && SableCrew.steppedOff(player);
        boolean moveKnown = deckMove != null && deckMove.lengthSqr() < 400 * 400;
        if (onDeck && wasOnDeck && expected != null) deckMove = player.position().subtract(expected);
        else if (!onDeck && eva && (steppedOff || wasOnDeck && moveKnown)) {
            Vec3 pulled = SableGravity.leftWith(player);
            Vec3 off = SuitFlight.rules() ? null : SableCrew.lastHeldUp(game.level);
            Vec3 push = pulled != null ? pulled : (off != null ? off : SuitFlight.above()).scale(PUSH_OFF);
            Vec3[] kept = SableEva.letGo(player, SableCrew.lastHeldCraft(),
                    SableCrew.lastHeldSpot(), push);
            if (kept != null) {
                player.setPos(kept[0]);
                drift = kept[1];
            } else if (wasOnDeck && moveKnown) {
                player.setPos(expected.add(deckMove));
                drift = deckMove.add(push);
            }
        } else if (steppedOff && !eva && !flying) {
            Vec3[] kept = SableEva.letGo(player, SableCrew.lastHeldCraft(),
                    SableCrew.lastHeldSpot(), SableCrew.walkedOff(player));
            if (kept != null) {
                player.setPos(kept[0]);
                drift = kept[1];
                floatingOff = true;
                SableCrew.offCraft(player);
            }
        }
        if (onDeck) {
            floatingOff = false;
            Vec3 deck = SableCrew.deckMotion(player);
            if (deck != null) drift = deck;
        }
        if (!onDeck) deckMove = null;
        wasOnDeck = onDeck;
        expected = player.position();
        placeTick = (long) time + 1;
        placeKnown = !carriedByCraft && !overRock && !keptByCraft;
        follow = flying ? carry : drift;
    }
    private static boolean overRock;
    @Nullable private static UUID seatCraft;
    @Nullable private static Vec3 seatTop;
    private static boolean wasOnDeck;
    private static boolean floatingOff;
    @Nullable private static Vec3 deckMove;
    public static final double PUSH_OFF = 0.06;
    public static Vec3 carryOf(Vec3 position, double time) { return carryAt(position, time); }
    public static Vec3 upAt(Vec3 position, double time) { return localUp(position, time); }
    @SubscribeEvent(priority = EventPriority.LOW) public static void remember(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (game.level == null || game.player == null) return;
        lastPosition = game.player.position();
        boolean space = game.level.dimension().equals(CelestialBodies.SPACE), dead = game.player.isDeadOrDying();
        lastMotion = dead ? Vec3.ZERO : space ? flight : game.player.getDeltaMovement();
        lastFalling = !dead && space && !flies(game.player) && !game.player.isPassenger();
        lastDrift = dead ? Vec3.ZERO : drift;
    }

    private static Boolean sable;
    private static boolean sable() {
        if (sable == null) sable = ModList.get().isLoaded("sable");
        return sable;
    }
    private static boolean aboardCraft(Player player) {
        return sable() && SableCrew.aboard(player);
    }

    static Vec3 localUp(Vec3 position, double time) {
        var frame = SpaceFrameCamera.frameAt(position, time);
        return frame == null ? new Vec3(0, 1, 0) : frame.up();
    }
    private SpaceCarry() {}
}
